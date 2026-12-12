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
| A merge to `main` | `Deploy`: tests, then the image is built and pushed to `ghcr.io/nmkrastev/yours-sincerely-japan`, then the server pulls it and restarts the app |

Flyway migrates the server's database when the new version starts. The deploy step is skipped until the repository variable `DEPLOY_ENABLED` is `true` (step 6).

The app's secrets (passwords, API keys) live only in the `.env` file on the server. GitHub only holds the SSH key it uses to reach the server.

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
- **Other values:** the reCAPTCHA keys, `APIKEY` and the Gmail App Password, the same as in `run-local.sh`.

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

In GitHub, open the repository's **Settings → Secrets and variables → Actions**.

Under **Secrets**, add:

| Secret | Value |
|---|---|
| `DEPLOY_HOST` | the server's IP |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | the contents of `~/.ssh/ysj_deploy` (the private key) |
| `DEPLOY_KNOWN_HOSTS` | the output of `ssh-keyscan SERVER_IP` |

Under **Variables**, add:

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
- Roll back to an earlier version: set `APP_TAG` in `.env` to an older commit SHA, then `docker compose up -d`

## Prepared stories

The app can post prepared stories by itself, one at 09:00 and one at 18:00 (server time, `TZ`). It is off until `STORY_QUEUE_AUTHOR` in `.env` is the email of an existing account; the stories appear under that account's name.

Each story is a folder, and they are posted in name order (`01-...`, `02-...`). A folder holds its photos (JPEG or PNG, the first by name is the cover) and a `story.txt`:

```
Title: The station with no way out
Category: Travel

The story, as plain text.
```

Send a folder of prepared stories from your computer, not right at 09:00 or 18:00:

```bash
COPYFILE_DISABLE=1 tar cz -C drafts/queue . | ssh ubuntu@SERVER_IP 'cd ~/yours-sincerely-japan && docker compose exec -T app sh -c "mkdir -p /data/media/story-queue/waiting && tar xz -C /data/media/story-queue/waiting"'
```

Posted stories move to `story-queue/posted`. One that breaks the site's rules (a title over 50 characters, an unknown category) moves to `story-queue/failed`, and the app log says why. If no account has that email, the stories simply wait. To stop, empty `STORY_QUEUE_AUTHOR` and run `docker compose up -d`.

## Backups

The database lives only on the server. Add a nightly dump with `crontab -e`:

```
0 3 * * * cd ~/yours-sincerely-japan && docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction yours_sincerely_japan' | gzip > ~/backup-$(date +\%a).sql.gz
```

This keeps one backup per weekday. Copy them off the server now and then, for example with `scp ubuntu@SERVER_IP:backup-*.sql.gz .`
