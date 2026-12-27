# Hosting on an OVHcloud VPS

The site runs on one OVHcloud **VPS-1** (2 vCores, 4 GB RAM, Intel/AMD) in Docker:

- **db**: MySQL 8.4. Its data lives in a Docker volume on the server.
- **app**: the image that GitHub Actions builds from `main`.
- **caddy**: HTTPS, with a free Let's Encrypt certificate.

Local development doesn't change: `./run-local.sh` with your own MySQL works as before.

## How deploys work

| When | What runs |
|---|---|
| A pull request is opened or updated | `CI`: all tests, plus a check that the Docker image still builds |
| A merge to `main` that changes the app or the server | `Deploy`: tests, then the image is built and pushed to `ghcr.io/nmkrastev/yours-sincerely-japan`, then the server pulls it and restarts the app |

If the new version isn't healthy within three minutes, `update.sh` goes back to the one before by itself. The deploy then fails, so GitHub emails you, and the app's log is in `~/backups/failed-update.log` on the server. What the new version already changed in the database stays changed.

`update.sh` runs on the server by itself: if GitHub's connection breaks, it still gets to its end, and the deploy asks afterwards how it went. What it said is in `~/backups/update.log`. Pressing Ctrl+C while it runs only stops the showing, not the update.

Flyway migrates the server's database when the new version starts. The deploy step is skipped until the repository variable `DEPLOY_ENABLED` is `true` (step 6).

The app's secrets (passwords, API keys) live only in the `.env` file on the server. GitHub only holds the SSH key it uses to reach the server. The app gets only the settings it uses, listed in `docker-compose.yml`, never the whole `.env`: it doesn't see the database's root password.

## One-time setup

### 1. Order the VPS

In the OVHcloud VPS configurator, choose:

| Setting | Choice |
|---|---|
| Model | **VPS-1** |
| Commitment | **No commitment** to start. Move to 6 or 12 months later for 5% or 15% off. |
| Location | **Europe → France** (or another European location that offers VPS-1). It can't be changed later. |
| Image | **Distribution only → Ubuntu** (24.04 or 26.04 LTS) |
| Password | Leave empty. OVHcloud emails you a generated one. |
| Snapshot, Premium backup, additional storage | **None**. The free daily backup is included, and the Backups section below adds nightly database dumps. |

OVHcloud then emails you the server's **IP address** and the login (`ubuntu` plus the password).

### 2. Sign in with an SSH key

On your Mac, create a key if you don't have one:

```bash
ls ~/.ssh/id_ed25519.pub || ssh-keygen -t ed25519 -C "ovh-server"
```

Copy it to the server. This asks for the password from the email once:

```bash
ssh-copy-id ubuntu@SERVER_IP
```

Then sign in with the key, and turn off password logins so nobody can guess one:

```bash
ssh ubuntu@SERVER_IP
sudo sed -i 's/^#\?PasswordAuthentication .*/PasswordAuthentication no/' /etc/ssh/sshd_config
sudo find /etc/ssh/sshd_config.d -name '*.conf' -exec sed -i 's/^PasswordAuthentication .*/PasswordAuthentication no/' {} +
sudo systemctl restart ssh
```

Check that `ssh ubuntu@SERVER_IP` still works from a new terminal before closing the old one.

### 3. Firewall and updates

On the server, allow only SSH and the web ports, and install security updates automatically:

```bash
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw allow 443/udp
sudo ufw --force enable
sudo apt update && sudo apt -y upgrade && sudo apt install -y unattended-upgrades
```

MySQL isn't published outside Docker, so it can't be reached from the internet.

Give the server 2 GB of swap, so a busy moment slows the site down instead of stopping a program. After the first deploy has copied the server files:

```bash
sudo ~/yours-sincerely-japan/swap.sh
```

Each service also has a memory ceiling in `docker-compose.yml`: the database 1 GB, the app 2 GB, Caddy 512 MB.

### 4. Get a hostname

HTTPS needs a hostname, not a bare IP address.

- **If you have a domain:** in its DNS zone, point the `A` records for the domain itself (`@`) and for `www` to the server's IP, and delete any `AAAA` records for them. `www` redirects to the main address.
- **If you don't:** use a free DuckDNS name. Sign in at https://www.duckdns.org, create a name such as `yours-sincerely-japan`, and set its IP to the server's IP. Your hostname is then `yours-sincerely-japan.duckdns.org`.

### 5. Install Docker and add the settings

On the server:

```bash
sudo apt update && sudo apt install -y docker.io docker-compose-v2
sudo usermod -aG docker $USER   # then sign out and back in
mkdir -p ~/yours-sincerely-japan
```

Copy `deploy/.env.example` from this repo to `~/yours-sincerely-japan/.env` on the server, then fill it in:

- **`SITE_DOMAIN`:** the hostname from step 4.
- **Passwords:** use new strong ones for `MYSQL_ROOT_PASSWORD`, `DB_DEFAULT_ADMIN_PASS` and `ADMIN_PASSWORD`. Don't reuse your local ones.
- **Other values:** the reCAPTCHA keys and `APIKEY`, the same as in `run-local.sh`; the Brevo login and SMTP key (see the comments in `.env`).

Then make the file readable only by you:

```bash
chmod 600 ~/yours-sincerely-japan/.env
```

In the [reCAPTCHA console](https://www.google.com/recaptcha/admin), add the hostname to your key's domains.

### 6. Give GitHub a deploy key

On your Mac:

```bash
ssh-keygen -t ed25519 -f ~/.ssh/ysj_deploy -N "" -C "github-deploy"
ssh-copy-id -i ~/.ssh/ysj_deploy.pub ubuntu@SERVER_IP
ssh-keyscan SERVER_IP
```

Deploys run in the **production** environment, and only `main` may use it. In GitHub, open the repository's **Settings → Environments → production** (create it if it isn't there). Under **Deployment branches and tags**, choose **Selected branches and tags** and add a rule for the branch `main`.

On the same page, under **Environment secrets**, add these four. Not under the repository's own secrets: a workflow on any branch can read those.

| Secret | Value |
|---|---|
| `DEPLOY_HOST` | the server's IP |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | the contents of `~/.ssh/ysj_deploy` (the private key) |
| `DEPLOY_KNOWN_HOSTS` | the output of `ssh-keyscan SERVER_IP` |

Then open **Settings → Secrets and variables → Actions → Variables**, and add these two for the repository, not for the environment, because they are also read outside it:

| Variable | Value |
|---|---|
| `SITE_URL` | `https://` plus your hostname |
| `DEPLOY_ENABLED` | `true` |

### 7. First deploy

In GitHub, go to **Actions → Deploy → Run workflow**. On the first start, MySQL creates the database, Flyway creates the tables, and the app creates the admin account from `.env`.

## Everyday use

All of these run on the server, in `~/yours-sincerely-japan`.

- App logs: `docker compose logs -f app`
- Restart: `docker compose restart app`
- Go back to an earlier version: `./update.sh <commit SHA>`, for a commit whose `Deploy` ran. Versions no longer on the server need `docker login ghcr.io` first.

## Updates

- **The app:** every merge to `main` that changes the app or the server. The server files (`docker-compose.yml`, `Caddyfile` and the scripts) come along and are checked first. If the new version doesn't work, the server goes back to the version and the files before.
- **Ubuntu:** installs its security updates by itself.
- **MySQL and Caddy:** `update-services.sh`, on the 1st of every month at 03:30 (the server's clock is UTC). It makes a backup first, stays on MySQL 8.4 and Caddy 2, and goes back to the version before if the site doesn't work with the new one. The morning check emails you about it for three days; if an update stopped halfway, every day until one works. To run it yourself: `./update-services.sh`.
- **Settings of MySQL and Caddy in `docker-compose.yml`:** a deploy never restarts these two, so a change to their settings waits. The deploy and the morning check say so. To apply it, at a quiet time: `./update-services.sh settings`. If the site doesn't work with the new settings, it goes back to the ones before. After an update of Docker itself the check may say this although nothing was changed; the same command settles it.

## Another site on this server

Caddy also reads the files `/data/sites/*.caddy` in its volume. They stay there through deploys, and are not in this repository. To add or change one, in `~/yours-sincerely-japan`:

1. `docker compose exec caddy mkdir -p /data/sites`
2. `docker compose cp name.caddy caddy:/data/sites/name.caddy`
3. `docker compose exec caddy caddy validate --config /etc/caddy/Caddyfile`. If it reports a mistake, fix or remove the file right away: with a mistake in it, deploys stop and Caddy can't restart.
4. `docker compose exec caddy caddy reload --config /etc/caddy/Caddyfile`

The other site runs in its own containers, with a memory limit, on the network `yours-sincerely-japan_sites`. Caddy can reach it there, and it can reach neither the app nor the database. Don't name its service `app`: Caddy could send this site's visitors to it.

To take back the change that gave the database its own network (25 December 2026), put MySQL on the shared network too before that deploy, or the older app can't find it. Afterwards run `./update-services.sh settings`:

```bash
docker network connect --alias db yours-sincerely-japan_default "$(docker compose ps -q db)"
```

## Prepared stories

The app can post prepared stories by itself, one at 10:00 and one at 22:00 (server time, `TZ`). It is off until `STORY_QUEUE_AUTHOR` in `.env` is the email of an existing account; the stories appear under that account's name.

Each story is a folder, and they are posted in name order (`01-...`, `02-...`). A folder holds its photos (JPEG, PNG or WebP, the first by name is the cover) and a `story.txt`:

```
Title: The station with no way out
Category: Travel

The story, as plain text.
```

The lines `Place:` (a prefecture), `Tags:` and, for people who can't see the photos, `Photo 1:`, `Photo 2:`... (what each one shows, up to 200 characters) can stand under `Category:` too.

Send a folder of prepared stories from your computer, not right at 10:00 or 22:00:

```bash
COPYFILE_DISABLE=1 tar cz -C drafts/queue . | ssh ubuntu@SERVER_IP 'cd ~/yours-sincerely-japan && docker compose exec -T app sh -c "mkdir -p /data/media/story-queue/waiting && tar xz -C /data/media/story-queue/waiting"'
```

Posted stories move to `story-queue/posted`, without their photos: the site keeps those with the story. One that breaks the site's rules (a title over 50 characters, an unknown category, a photo that isn't .jpg, .png or .webp, a `Photo 3:` line without a third photo) moves to `story-queue/failed`, and the app log says why. If the site is restarting at 10:00 or 22:00, the story is posted right after the start (up to 6 hours later). After a passing problem, such as a busy database, it is tried again every five minutes, also for up to 6 hours. If no account has that email, the stories simply wait. To stop, empty `STORY_QUEUE_AUTHOR` and run `docker compose up -d --no-deps app`.

## Monitoring

Two checks, because the server can't tell you that it is down itself.

**1. The server checks itself** every morning at 06:30 (the server's clock is UTC) with `check.sh`, which the deploy installs: backups, off-server copies, disk space, memory and swap, the HTTPS certificates of both addresses, that the site and its database answer, whether a program ran out of memory or was restarted, whether security updates wait for a server restart, prepared stories (when 8 or fewer are left, or one couldn't be posted), and errors in the app's log over the last day, also of versions that a deploy has replaced since. It emails the site's contact inbox if something is wrong, and on Mondays also when all is well. **No email on a Monday means the check itself needs a look.**

```bash
cd ~/yours-sincerely-japan && ./check.sh email
```

sends the result now; `./check.sh show` only prints it.

Every ten minutes `./check.sh site` looks only whether the site answers. After two failures in a row it sends one email, and another when the site is back. What it noticed is in `~/backups/site.log`. It runs on the server itself, so it can't tell you when the whole server is down.

**2. An outside service watches the site**, for example the free plan of [UptimeRobot](https://uptimerobot.com), which looks every 5 minutes. Add two HTTP(s) monitors that alert you by email:

- `https://yourssincerelyjapan.com/`
- `https://yourssincerelyjapan.com/actuator/health` (also fails when the database can't be reached)

The **Uptime** workflow on GitHub does the same, but don't rely on it. It asks to run three times an hour, and GitHub starts it when it has time: in December 2026 that was about every six hours, once after 21.

## How busy can it get?

The **Busy day** workflow on GitHub (Actions → Busy day → Run workflow) starts a separate copy of the site with 30 made-up stories, on two processors like the server's, and sends it more and more visitors until pages get slow. It never touches the live site. The table in its summary shows how long pages took.

On 17 December 2026 it ran seven times. 200 visitors at once (about 1,750 pages a minute) were fine every time: 19 of 20 pages came within 0.8 seconds in the slowest run, and within 0.4 seconds in the other six. Pages got slow (more than 1 in 20 took over 2 seconds) at 300 visitors in two runs, at 400 in three and at 800 in two, because GitHub's computers are not equally fast. No page failed and the app never restarted. The test only reads pages, and it can't measure the server's own internet connection.

## Backups

Every night at 03:00 the server runs `backup.sh` (the deploy installs it). It saves, in `~/backups`:

- `yours-sincerely-japan-<Weekday>.sql.gz`: the database

And on the picture volume, in `/data/media/backups/<Weekday>`: the pictures as they were that night. These are second names for the same files, so seven days take hardly more space than one. Deleting a picture from the site leaves its name in the older days.

To bring back a picture's files, for example those of picture 15 from Monday (the night a picture was deleted no longer has it):

```bash
cd ~/yours-sincerely-japan
docker compose exec app ls /data/media/backups/Mon/articles/15
docker compose exec app cp -a /data/media/backups/Mon/articles/15 /data/media/articles/
```

The story or profile it belongs to is in the database backup of the same day.

Both keep the last 7 days, on the server only. The next section adds a copy somewhere else, in case the server itself is lost. The morning check (see [Monitoring](#monitoring)) emails you if a backup or an off-server copy is missing or old.

### Off-server copies (OVHcloud Object Storage)

Each night's backup is also encrypted on the server and copied to Object Storage.

The server's keys can add copies but not delete them, so someone who breaks into the server can't remove the copies too. The storage deletes them by itself: a file after 21 days, and a replaced or deleted file 6 days after that. So no copy is older than about 30 days, and you can always go back at least 14 days. **The copies also run out when no new ones are made:** if the server is lost, restore within two weeks.

**1. Create the storage** in the OVHcloud control panel, under **Public Cloud** (create a project if you have none), then **Storage → Object Storage**:

1. **Users** tab → **Create a user**, for example `backup`. This is the owner, who can delete everything. Save its access key and secret key in your password manager, and **never put them on the server**.
2. **Containers** tab → create a container:
   - **Container type:** S3-compatible API
   - **Region:** Paris (`eu-west-par`), which keeps the data in three data centres
   - **Offsite Replication:** off
   - **Versioning:** on (a copy that is overwritten or deleted stays for 6 more days)
   - **Object Lock:** off
   - **User:** the one from step 1
   - **Encryption:** either (the copies are already encrypted before they leave the server)
3. In the container's **Overview** tab, copy the **Endpoint**. If Versioning is off there, activate it.
4. In the container's **Lifecycle** tab, create two rules for the whole container (no prefix):
   - `delete-old-copies`: expire current versions after **21** days, permanently delete noncurrent versions after **6** days, and abort incomplete multipart uploads after **3** days
   - `tidy-up`: remove expired object delete markers
5. **Users** tab → create a second user, for example `backup-server`, for the server. Save its keys in your password manager too. Then **...** next to it → **Import a policy**: the file [offsite-policy.json](offsite-policy.json), with your container's name in place of every `CONTAINER`.
6. Import [offsite-owner-policy.json](offsite-owner-policy.json) for the **first** user in the same way. Without it, that user might not be able to read what the second one stored.

**Changing over from keys that can delete:** make a **new** container and two **new** users as above. Never add these lifecycle rules to a container that is already in use: its copies share files as old as the first one, so all of them would become unreadable. Then run `./offsite.sh setup` again with the new values, and look at `./offsite.sh list`. Nothing removes the copies in the old container any more, so **delete it, and its user, after 2 weeks**: by then the new one goes back far enough, and the privacy policy promises that no copy is older than 31 days. If copies have been made there for more than two weeks at the change, delete its oldest ones first.

**2. Make a backup password** of 16 characters or more in your password manager. **Without it the copies can't be opened, by anyone.** If it existed only on the server, losing the server would mean losing the backups too.

**3. Set it up** on the server:

```bash
cd ~/yours-sincerely-japan && ./offsite.sh setup
```

It asks for the values above, with the keys of the **second** user, checks them, and makes the first copy. It tries whether the keys can delete a copy, and says so if they can. They are saved in `.offsite.env`, readable only by you. If something is wrong it says so and saves nothing.

**See the copies:** `./offsite.sh list`

**If someone damaged the copies:** the files as they were stay in the storage for 6 days, so don't wait. On a new server, with the keys of the **first** user (the owner), get everything as it was at a time before the damage (UTC), and then restore from that:

```bash
read -rp "Access key: " RCLONE_S3_ACCESS_KEY_ID; read -rsp "Secret key: " RCLONE_S3_SECRET_ACCESS_KEY; echo
read -rp "Container name: " container; read -rsp "Backup password: " RESTIC_PASSWORD; echo
export RCLONE_S3_ACCESS_KEY_ID RCLONE_S3_SECRET_ACCESS_KEY RESTIC_PASSWORD
endpoint=https://s3.eu-west-par.io.cloud.ovh.net region=eu-west-par
before="2026-12-19 04:00:00"
docker run --rm -e RCLONE_S3_ACCESS_KEY_ID -e RCLONE_S3_SECRET_ACCESS_KEY -v ~/rescue:/rescue rclone/rclone copy --s3-provider Other --s3-endpoint "$endpoint" --s3-region "$region" --s3-version-at "$before" ":s3:$container" /rescue
week=$(sudo ls ~/rescue | grep '^week-' | tail -1)
docker run --rm -e RESTIC_PASSWORD -v ~/rescue:/rescue -v ~/restore:/restore restic/restic:0.20.0 -r "/rescue/$week" restore latest:/backup --target /restore
sudo chown -R "$(id -u):$(id -g)" ~/restore ~/rescue
```

Then go on under [Restoring](#restoring), and delete `~/rescue` afterwards.

### Restoring

Which copy to use:

| What happened | Use |
|---|---|
| A new version damaged the database | [Going back after a bad update](#going-back-after-a-bad-update) |
| Something was deleted or changed by mistake in the last 7 days | [The server's own copy](#from-the-servers-own-copy) |
| The server is lost, or the mistake is older | [The off-server copy](#from-the-off-server-copy) |

All of these **replace** the current database: whatever was posted or changed after the copy is lost. While the app is stopped, visitors get an error page, and after about ten minutes you get the "Your site doesn't answer" email. That is fine.

To be able to change your mind, first save the database as it is now. **Don't use `./backup.sh` for this:** it would replace last night's copy, which may be the one you need.

```bash
cd ~/yours-sincerely-japan
(umask 077; docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines yours_sincerely_japan' | gzip > ~/before-restore.sql.gz)
gunzip -c ~/before-restore.sql.gz | tail -1
```

The last line must say `Dump completed`.

Each block of commands below stops at the first mistake, before it touches the database if the copy is missing or damaged. Paste it whole, brackets included.

The database is emptied first, so tables that are newer than the copy don't stay behind and stop the app from starting. The app's database account keeps its rights, and the app brings an older copy up to date when it starts.

#### From the server's own copy

Choose the day (`Mon`, `Tue` and so on; the copies are made at 03:00):

```bash
(
set -euo pipefail
cd ~/yours-sincerely-japan
day=Mon
ls -l ~/backups/yours-sincerely-japan-$day.sql.gz
gzip -t ~/backups/yours-sincerely-japan-$day.sql.gz
docker compose stop app
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "DROP DATABASE yours_sincerely_japan; CREATE DATABASE yours_sincerely_japan"'
gunzip -c ~/backups/yours-sincerely-japan-$day.sql.gz | docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan'
docker compose start app
docker compose exec -T app sh -c "cd /data/media/backups/$day && tar cf - . | tar xf - --skip-old-files -C /data/media"
docker compose exec -T app sh -c 'cd /data/media/story-queue && for story in waiting/*; do rm -rf "posted/${story#waiting/}"; done'
)
```

The last two lines bring back the pictures deleted since, and let the prepared stories posted since that night be posted again.

#### From the off-server copy

`./offsite.sh restore` puts the newest copy in `~/restore` without touching the live site. Add an id from `list` for an older one: if the morning check reported the picture backup, the newest copies may lack pictures, so take one from before that.

**On a new server**, first do the setup steps at the top of this page, with the values of `.env` from your password manager. Then run `./offsite.sh setup` with the same keys and backup password. It finds the existing copies and doesn't add one, so the newest is still from the old server. Restore before 03:00, or pick the copy by its id: the nightly backup adds one of the new server.

To put the restored copy live:

```bash
(
set -euo pipefail
cd ~/yours-sincerely-japan
grep -q "Dump completed" ~/restore/database/database.sql
docker compose stop app
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "DROP DATABASE yours_sincerely_japan; CREATE DATABASE yours_sincerely_japan"'
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan' < ~/restore/database/database.sql
docker compose start app
tar cf - -C ~/restore/media . | docker compose exec -T app tar xf - -C /data/media
docker compose exec -T app sh -c 'cd /data/media/story-queue && for story in waiting/*; do rm -rf "posted/${story#waiting/}"; done'
)
```

The last line lets the prepared stories posted after the copy be posted again.

#### Afterwards

Open the site, sign in, and look at the newest story with its pictures. `./check.sh show` checks the rest. Then delete the unencrypted copies, which hold everyone's data: `rm -rf ~/restore ~/before-restore.sql.gz`.

### Going back after a bad update

Every deploy saves the database just before the new version starts, in `~/backups/before-update-<date>-<version>.sql.gz` (the newest five and all of the last week are kept, for 30 days at most). If a new version damaged the database, put that copy back and start the version before it. Pick the copy made by the bad version's deploy: the version in its name is the bad one. This **replaces** the current database, so anything posted after the update is lost:

```bash
ls -t ~/backups/before-update-*.sql.gz
```

```bash
(
set -euo pipefail
cd ~/yours-sincerely-japan
gzip -t ~/backups/before-update-<date>-<version>.sql.gz
docker compose stop app
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "DROP DATABASE yours_sincerely_japan; CREATE DATABASE yours_sincerely_japan"'
gunzip -c ~/backups/before-update-<date>-<version>.sql.gz | docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan'
./update.sh <the version before, the full commit SHA>
)
```

The database is emptied first, so tables the bad version added don't stay behind. The app's database account keeps its rights.

The copies don't include `.env`. Keep its values in your password manager too.

### After a failed migration

If a new version stops while Flyway changes the database, `update.sh` goes back to the version before, and normally the site keeps running. But Flyway has noted the failure, and the corrected version doesn't start while that note is there. MySQL also keeps what the migration had already done before it stopped. To see the note:

```bash
cd ~/yours-sincerely-japan
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan -e "SELECT version, description FROM flyway_schema_history WHERE success = 0"'
```

Before merging the corrected version, do one of these:

- **Nothing important was posted since:** put the copy from before the update back, as [above](#going-back-after-a-bad-update). It has neither the note nor the half-done change.
- **Otherwise:** undo by hand what the migration had already done (its statements before the one that failed), and then remove the note:

```bash
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan -e "DELETE FROM flyway_schema_history WHERE success = 0"'
```
