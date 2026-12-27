# shellcheck shell=bash disable=SC2034
# For the tests of the server's scripts: makes a server of its own in a temporary folder, with the real MySQL and
# Caddy and a stand-in for the app. GitHub runs them (.github/workflows/server-scripts.yml).
set -euo pipefail
: "${RUNNER_TEMP:?Run this on GitHub, never on the server}"

REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
HOME=$(mktemp -d "$RUNNER_TEMP/server.XXXX")
export HOME
SITE="$HOME/yours-sincerely-japan"
BACKUPS="$HOME/backups"
APP_IMAGE=ghcr.io/nmkrastev/yours-sincerely-japan
mkdir -p "$SITE" "$BACKUPS" "$HOME/bin"
REAL_DOCKER=$(command -v docker)
export REAL_DOCKER

# Google's copy of Docker Hub, which often refuses GitHub's computers.
for image in mysql:8.4 caddy:2 alpine:3; do
  docker image inspect "$image" > /dev/null 2>&1 && continue
  docker pull -q "mirror.gcr.io/library/$image"
  docker tag "mirror.gcr.io/library/$image" "$image"
done

# make_app <version> <command>: a tiny web server in place of the app, with one picture. Like the app, it isn't root.
make_app() {
  docker build -q -t "$APP_IMAGE:$1" - > /dev/null <<DOCKERFILE
FROM alpine:3
RUN apk add --no-cache curl tar busybox-extras \
 && mkdir -p /www/actuator /data/media/articles/1 && echo '{"status":"UP"}' > /www/actuator/health \
 && echo $1 > /www/index.html && echo picture > /data/media/articles/1/original \\
 && adduser -S -D app && chown -R app /data/media /www
USER app
CMD $2
DOCKERFILE
}
make_app good1 'httpd -f -p 8080 -h /www'
make_app good2 'httpd -f -p 8080 -h /www'
make_app broken 'sleep 1; exit 1'

# Nothing is downloaded: "docker compose pull" runs $ON_PULL instead, which can put a "new version" in place.
cat > "$HOME/bin/docker" <<'SHIM'
#!/bin/bash
if [[ " $* " == " compose"*" pull "* ]]; then eval "${ON_PULL:-true}"; exit; fi
exec "$REAL_DOCKER" "$@"
SHIM
chmod +x "$HOME/bin/docker"
PATH="$HOME/bin:$PATH"

cp "$REPO"/deploy/*.sh "$REPO"/deploy/docker-compose.yml "$REPO"/deploy/Caddyfile "$SITE/"
# Only on this computer's own address: on some of GitHub's, a program of theirs has port 443 on another one.
own_ports() { sed -i -E 's/^( +- ")(80|443):/\1127.0.0.1:\2:/' "$1"; }
own_ports "$SITE/docker-compose.yml"
cat > "$SITE/.env" <<ENV
SITE_DOMAIN=localhost
APP_TAG=good1
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 16)
DB_DEFAULT_ADMIN=ysj
DB_DEFAULT_ADMIN_PASS=$(openssl rand -hex 16)
ENV
# The stand-in for the app needs none of these, but docker compose warns about each one that is missing.
for name in ADMIN_FULL_NAME ADMIN_EMAIL ADMIN_PASSWORD RECAPTCHA_SITE_KEY RECAPTCHA_SECRET_KEY APIKEY \
  EMAIL_HOST EMAIL_PORT EMAIL_USERNAME EMAIL_PASSWORD; do echo "$name=none" >> "$SITE/.env"; done
cd "$SITE"
export MAX_WAIT_SECONDS=60
trap 'docker compose down -v --timeout 2 > /dev/null 2>&1 || true' EXIT

start_server() {
  # Once more if it fails, for example when a port is still taken for a moment.
  docker compose up -d --wait --wait-timeout 180 2> "$HOME/start" || { sleep 20; docker compose up -d --wait --wait-timeout 180 2> "$HOME/start"; } || { cat "$HOME/start"; docker compose logs; wrong "the server didn't start"; }
  # On its very first start MySQL runs a temporary server for a moment, without a network, and then the real one.
  # shellcheck disable=SC2016
  for _ in $(seq 60); do
    docker compose exec -T db sh -c 'mysqladmin ping -h 127.0.0.1 -uroot -p"$MYSQL_ROOT_PASSWORD" --silent' > /dev/null 2>&1 < /dev/null && break
    sleep 1
  done
  # Enough stories that the scripts don't refuse the copy as almost empty.
  # shellcheck disable=SC2016
  docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yours_sincerely_japan' 2> "$HOME/start" <<'SQL' || { cat "$HOME/start"; docker compose logs db; wrong "the stories couldn't be added"; }
CREATE TABLE stories (id INT PRIMARY KEY, title VARCHAR(255));
INSERT INTO stories
  WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 200) SELECT i, SHA2(i, 256) FROM n;
SQL
}

ok() { echo "ok: $*"; }
wrong() { echo "WRONG: $*" >&2; exit 1; }
container() { docker compose ps -q "$1"; }
site_answers() { curl -fsSk -m 10 -o /dev/null https://localhost/actuator/health; }
