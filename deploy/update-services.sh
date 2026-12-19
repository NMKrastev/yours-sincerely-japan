#!/bin/bash
# Updates MySQL and Caddy to the newest version of the line named in docker-compose.yml (MySQL 8.4, Caddy 2).
# Cron runs this on the 1st of every month at 03:30, half an hour after the nightly backup. It saves everything
# again first, updates one at a time, and goes back to the version before if the site doesn't work with the new one.
# The morning check reports it: for three days if the version before runs again, else every day until an update works.
set -euo pipefail
cd "$(dirname "$0")"

BACKUPS="${BACKUPS:-$HOME/backups}"
FAILED="$BACKUPS/services-failed"
ROLLED_BACK="$BACKUPS/services-rolled-back"
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-180}"

DOMAIN=$(grep -m1 '^SITE_DOMAIN=' .env | cut -d= -f2-)

say() { echo "$(date -Is) $*"; }
fail() { say "$*" | tee "$FAILED" >&2; reported=yes; exit 1; }
went_back() { rm -f "$FAILED"; say "$*" | tee "$ROLLED_BACK" >&2; reported=yes; exit 1; }
reported=
trap '[ $? = 0 ] || [ -n "$reported" ] || say "the update stopped halfway (see ~/backups/services.log)" | tee "$FAILED" >&2' EXIT

# A page that needs all three: Caddy, the app and the database.
site_works() {
  docker compose exec -T app curl -fsSk -m 10 -o /dev/null --connect-to ::caddy:443 "https://$DOMAIN/actuator/health" < /dev/null
}

# Replaces only this service, and waits until the site works with it.
start() {
  docker compose up -d --no-deps --wait --wait-timeout "$MAX_WAIT_SECONDS" "$1" < /dev/null || return 1
  local i
  for i in $(seq 12); do
    if site_works; then return 0; fi
    sleep 5
  done
  return 1
}

update() {
  local service=$1 container name old
  container=$(docker compose ps -q "$service")
  name=$(docker inspect -f '{{.Config.Image}}' "$container")
  old=$(docker inspect -f '{{.Image}}' "$container")

  docker compose pull --quiet "$service" < /dev/null
  if [ "$(docker image inspect -f '{{.Id}}' "$name")" = "$old" ]; then say "$service: already the newest"; return; fi

  if start "$service"; then say "$service: updated"; return; fi
  docker tag "$old" "$name"
  if start "$service"; then went_back "$service: the new version of $name doesn't work, so the one before runs again"; fi
  fail "$service: neither the new version of $name nor the one before works. The site may be DOWN"
}

./backup.sh
update db
update caddy
docker image prune -f > /dev/null
rm -f "$FAILED" "$ROLLED_BACK"
touch "$BACKUPS/services-last-success"
