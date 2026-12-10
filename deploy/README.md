# Hosting on an Oracle Cloud Always Free server

The site runs on one Oracle Cloud Arm server in Docker:

- **db**: MySQL 8.4. Its data lives in a Docker volume on the server.
- **app**: the image that GitHub Actions builds from `main`.
- **caddy**: HTTPS, with a free Let's Encrypt certificate.

Local development doesn't change: `./run-local.sh` with your own MySQL works as before.

## How deploys work

| When | What runs |
|---|---|
| A pull request is opened or updated | `CI`: all tests, plus a check that the Docker image still builds |
| A merge to `main` | `Deploy`: tests, then the image is built and pushed to `ghcr.io/nmkrastev/yours-sincerely-japan`, then the server pulls it and restarts the app |

Flyway migrates the server's database when the new version starts. The deploy step is skipped until the repository variable `DEPLOY_ENABLED` is `true` (step 7).

The app's secrets (passwords, API keys) live only in the `.env` file on the server. GitHub only holds the SSH key it uses to reach the server.

## One-time setup

### 1. Create the Oracle Cloud account

1. Sign up at https://signup.cloud.oracle.com. A card is required for identity checks; Always Free resources aren't charged.
2. Pick a **home region** close to your visitors. You can't change it later, and Always Free servers can only be created there.
3. Optional but recommended: upgrade the account to **Pay As You Go** and set a budget alert of 1 (any currency). Oracle may reclaim Always Free servers that look idle, and a quiet site can look idle. Pay As You Go accounts aren't reclaimed, and they're still free within the Always Free limits.

### 2. Create the server

In the Oracle Cloud console, go to **Compute → Instances → Create instance**:

- **Image:** Canonical Ubuntu 24.04 (the aarch64 build).
- **Shape:** Ampere `VM.Standard.A1.Flex`, with 2 OCPUs and 12 GB memory (the whole Always Free allowance).
- **Networking:** a public subnet, and assign a public IPv4 address.
- **SSH keys:** upload your own public key (for example `~/.ssh/id_ed25519.pub`).

If you get "Out of capacity", try another availability domain or try again later.

Note the server's **public IP address**.

### 3. Open ports 80 and 443

**In the console:** go to **Networking → Virtual cloud networks →** your VCN **→ Security Lists → Default**. Add two ingress rules: source `0.0.0.0/0`, TCP, destination ports `80` and `443`.

**On the server:** Oracle's Ubuntu images also block these ports in the firewall. Run:

```bash
ssh ubuntu@SERVER_IP
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p udp --dport 443 -j ACCEPT
sudo netfilter-persistent save
```

### 4. Get a hostname

HTTPS needs a hostname, not a bare IP address.

- **If you have a domain:** add an `A` record pointing to the server's IP.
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

## Backups

The database lives only on the server. Add a nightly dump with `crontab -e`:

```
0 3 * * * cd ~/yours-sincerely-japan && docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction yours_sincerely_japan' | gzip > ~/backup-$(date +\%a).sql.gz
```

This keeps one backup per weekday. Copy them off the server now and then, for example with `scp ubuntu@SERVER_IP:backup-*.sql.gz .`
