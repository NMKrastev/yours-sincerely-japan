#!/bin/bash
# Starts a version of the site, and goes back to the one before if it doesn't work. The deploy workflow runs this:
#
#   ./update.sh <version>     a commit SHA of main, as in https://github.com/NMKrastev/yours-sincerely-japan/commits
#
# It can't undo what the new version already changed in the database, so it saves the database first: see
# "Going back after a bad update" in README.md.
set -euo pipefail
cd "$(dirname "$0")"

IMAGE="${IMAGE:-ghcr.io/nmkrastev/yours-sincerely-japan}"
# Normally it takes about half a minute until the app answers and reaches the database.
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-180}"
BACKUPS="${BACKUPS:-$HOME/backups}"
FAILED_LOG="${FAILED_LOG:-$BACKUPS/failed-update.log}"
# Copies of the database made just before an update; the newest ones are kept.
# Five, because going back with ./update.sh <older version> makes one too, and must not push out the one needed.
KEEP_BEFORE_UPDATE=5

new="${1:?Which version? ./update.sh <commit SHA>}"

# Starts the version and waits until the app is healthy. The database and Caddy stay as they are.
start() {
  sed -i "s/^APP_TAG=.*/APP_TAG=$1/" .env
  docker compose up -d --remove-orphans --wait --wait-timeout "$MAX_WAIT_SECONDS" < /dev/null
}

# A copy of the database as it is just before the new version starts, which may change it. Without it the only way
# back would be the 03:00 backup, losing everything posted since. Fails, and so stops the update, if it can't be made.
save_database() {
  local file
  file="$BACKUPS/before-update-$(date +%Y-%m-%d-%H%M%S)-${new:0:7}.sql.gz"
  mkdir -p "$BACKUPS"
  dump() {
    (umask 077
     docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines yours_sincerely_japan' \
       < /dev/null | gzip > "$file.part") && [ "$(stat -c %s "$file.part")" -ge 1000 ]
  }
  # Right after MySQL starts it doesn't answer for a few seconds: try once more.
  if ! dump && ! { sleep 15; dump; }; then
    rm -f "$file.part"
    echo "The database couldn't be saved, so the update stopped. The site keeps running." >&2
    return 1
  fi
  mv "$file.part" "$file"
  echo "Database saved in $file"
  ls -t "$BACKUPS"/before-update-*.sql.gz | tail -n +$((KEEP_BEFORE_UPDATE + 1)) | xargs -r rm -f
}

# What runs now, whatever .env says.
container=$(docker compose ps -q app)
before=""
if [ -n "$container" ]; then
  before=$(docker inspect -f '{{.Config.Image}}' "$container")
  before="${before##*:}"
fi

# Nothing has changed yet if one of these fails: the site keeps running.
APP_TAG="$new" docker compose pull app < /dev/null
# Caddy reads its file only when told to, and keeps its settings if there is a mistake in it.
if [ -n "$(docker compose ps -q --status running caddy)" ]; then
  docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile < /dev/null
fi
# Not on the very first start, when there is no database yet.
if [ -n "$(docker compose ps -q --status running db)" ]; then
  save_database
else
  echo "The database isn't running, so no copy of it was made."
fi

if ! start "$new"; then
  # Kept on the server: it may name members, and GitHub shows the output of a deploy to everyone.
  mkdir -p "$(dirname "$FAILED_LOG")"
  (umask 077; docker compose logs --no-color --tail 500 app > "$FAILED_LOG" 2>&1 < /dev/null) || true
  echo "Version $new doesn't work. Its log is in $FAILED_LOG on the server." >&2

  if [ -z "$before" ] || [ "$before" = "$new" ]; then
    echo "There is no version before it to go back to." >&2
  elif start "$before"; then
    docker rmi "$IMAGE:$new" > /dev/null 2>&1 || true
    echo "The site runs version $before again." >&2
  else
    echo "Version $before doesn't start either: the site is DOWN." >&2
  fi
  exit 1
fi
echo "The site runs version $new."
rm -f "$FAILED_LOG"

# Keep this version and the one before, to go back quickly; every version also stays on GitHub.
# By name, not by age: versions that differ only in these server files are the same image under several names.
# A failed clean-up must not fail the deploy.
docker image prune -f > /dev/null || true
if [ -n "$before" ] && [ "$before" != "$new" ]; then
  docker images "$IMAGE" --format '{{.Repository}}:{{.Tag}}' \
    | grep -vxF -e "$IMAGE:$new" -e "$IMAGE:$before" -e "$IMAGE:<none>" | xargs -r docker rmi || true
fi
