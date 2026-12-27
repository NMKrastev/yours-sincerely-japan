#!/bin/bash
# Starts a version of the site, and goes back to the one before if it doesn't work. The deploy workflow runs this:
#
#   ./update.sh <version>     a commit SHA of main, as in https://github.com/NMKrastev/yours-sincerely-japan/commits
#                             whose Deploy ran: a change of only the instructions has no version of its own
#
# The deploy first copies the newest server files (this script, docker-compose.yml, Caddyfile and the others) to the
# folder .new and runs the script from there. They are checked, then put in place, and the ones before come back too
# if the new version doesn't work. Changed settings of MySQL or Caddy in docker-compose.yml wait for
# "./update-services.sh settings", so a deploy never restarts the database.
#
# It can't undo what the new version already changed in the database, so it saves the database first: see
# "Going back after a bad update" in README.md.
#
# It runs on its own, away from the terminal or connection that started it, so it always gets to its end: with the new
# version, or back with the one before. What it says goes to ~/backups/update.log and is shown from there. Stopping
# this command or losing the connection only stops the showing.
set -euo pipefail
cd "$(dirname "$0")"
BACKUPS="${BACKUPS:-$HOME/backups}"
new="${1:?Which version? ./update.sh <commit SHA>}"
mkdir -p "$BACKUPS"

if [ "${UPDATE_ON_ITS_OWN:-}" != yes ]; then
  log=$(umask 077; mktemp "$BACKUPS/update.log.XXXXXX")
  UPDATE_ON_ITS_OWN=yes UPDATE_LOG="$log" setsid bash "$PWD/$(basename "$0")" "$new" > "$log" 2>&1 < /dev/null &
  update=$!
  # By name: Ubuntu's tail doesn't follow a file that it gets already open.
  tail -n +1 -f --pid="$update" "$log" || true
  result=0; wait "$update" || result=$?
  rm -f "$log"   # it stays as update.log
  exit "$result"
fi

# One at a time, also with update-services.sh: the deploy waits for this lock before it copies its files (deploy.yml).
exec 8> "$BACKUPS/update.lock"
if ! flock -n 8; then
  echo "Another update is still running. See $BACKUPS/update.log or services.log" >&2
  exit 1
fi
# A second name for the same file, which is still being shown under the first one.
ln -f "$UPDATE_LOG" "$BACKUPS/update.log"
# First names left behind by updates whose connection broke.
find "$BACKUPS" -maxdepth 1 -name 'update.log.*' ! -samefile "$UPDATE_LOG" -mmin +60 -delete
rm -f "$BACKUPS/update.result"
# The deploy reads it if its connection broke. Being stopped, as when the server restarts, doesn't count as success.
trap 'exit 143' TERM HUP INT
trap 'echo "$new $?" > "$BACKUPS/update.result"' EXIT

new_files=""
if [ "$(basename "$PWD")" = .new ]; then new_files="$PWD"; cd ..; fi

IMAGE="${IMAGE:-ghcr.io/nmkrastev/yours-sincerely-japan}"
# Normally it takes about half a minute until the app answers and reaches the database.
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-180}"
FAILED_LOG="${FAILED_LOG:-$BACKUPS/failed-update.log}"
# Copies of the database made just before an update. The newest five are kept, and all of the last week: after several
# updates in a day, the one needed must still be there. backup.sh deletes them after a month.
KEEP_BEFORE_UPDATE=5
KEEP_BEFORE_UPDATE_DAYS=7

# Starts the version and waits until the app is healthy. The database and Caddy are only started if they don't run.
start() {
  sed -i "s/^APP_TAG=.*/APP_TAG=$1/" .env
  up --no-recreate db && up app && up --no-recreate caddy
}
up() { docker compose up -d --no-deps --wait --wait-timeout "$MAX_WAIT_SECONDS" "$@" < /dev/null; }

running() { [ -f docker-compose.yml ] && [ -n "$(docker compose ps -q --status running "$1")" ]; }

# Whether MySQL or Caddy runs with other settings than the ones in docker-compose.yml.
settings_wait() {
  local service container
  for service in db caddy; do
    container=$(docker compose ps -q "$service")
    [ -n "$container" ] || continue
    [ "$(docker inspect -f '{{index .Config.Labels "com.docker.compose.config-hash"}}' "$container")" \
      = "$(docker compose config --hash "$service" | cut -d' ' -f2)" ] || return 0
  done
  return 1
}

# Stops the update, with nothing changed, if there is a mistake in the new docker-compose.yml or Caddyfile.
check_new_files() {
  docker compose --project-directory . -f "$new_files/docker-compose.yml" config --quiet
  if running caddy; then
    docker compose exec -T caddy caddy validate --adapter caddyfile --config - < "$new_files/Caddyfile" > /dev/null
  fi
}

# put_in_place <folder>: the server files from there become the ones in use.
put_in_place() {
  local file name
  for file in "$1"/*; do
    [ -f "$file" ] || continue   # on a new server there are no files before
    name=$(basename "$file")
    case "$name" in
      # A script that is running right now must not change under its feet: the new one gets the name instead.
      *.sh) cp "$file" "$name.part" && chmod 700 "$name.part" && mv "$name.part" "$name" ;;
      # Caddy sees the file itself, not its name, so it has to stay the same file.
      *) cat "$file" > "$name" ;;
    esac || return 1
  done
}

# Caddy reads its file only when told to, and keeps its settings if there is a mistake in it.
reload_caddy() {
  if running caddy; then
    docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile < /dev/null
  fi
}

# The files before the update, to go back to.
keep_old_files() {
  local file
  rm -rf .previous && mkdir .previous
  # The settings that MySQL and Caddy run with, for update-services.sh to go back to.
  if [ -f docker-compose.yml ] && ! settings_wait; then cp docker-compose.yml .services.yml; fi
  for file in "$new_files"/*; do
    if [ -f "$(basename "$file")" ]; then cp -p "$(basename "$file")" .previous/; fi
  done
}

old_files_back() {
  [ -n "$new_files" ] || return 0
  if ! put_in_place .previous || ! reload_caddy; then
    echo "The server files before the update couldn't be put back. They are in ~/yours-sincerely-japan/.previous" >&2
  fi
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
  ls -t "$BACKUPS"/before-update-*.sql.gz | tail -n +$((KEEP_BEFORE_UPDATE + 1)) \
    | xargs -r -I{} find {} -mtime +$((KEEP_BEFORE_UPDATE_DAYS - 1)) -delete \
    || echo "Old copies from before an update couldn't be deleted" >&2
}

# Docker throws the log of the app away with the version that wrote it. The morning check (check.sh) still wants to know
# about its errors of the last day, and whether it crashed. Each line starts with the time in UTC.
keep_app_errors() {
  local container count killed started file
  container=$(docker compose ps -aq app | head -1)
  [ -n "$container" ] || return 0
  file="$BACKUPS/old-app-${container:0:12}.log"
  read -r count killed started <<< "$(docker inspect -f '{{.RestartCount}} {{.State.OOMKilled}} {{.State.StartedAt}}' "$container")"
  (umask 077
   {
     if [ "$killed" = true ]; then echo "$(date -u +%FT%TZ) RESTART a program in the app before the last update ran out of memory"; fi
     if [ "$count" -gt 0 ]; then echo "$started RESTART the app restarted by itself before the last update, last at ${started%%.*} UTC"; fi
     timeout 60 docker compose logs --no-color --timestamps --since 24h app < /dev/null | grep -E '^[^|]*\|\s*\S+\s+\S+\s+ERROR ' | tail -n 1000 | sed -E 's/^[^|]*\|\s*//'
   } > "$file")
  [ -s "$file" ] || rm -f "$file"
}

# What runs now, whatever .env says.
before=""
container=""
# On a new server there is no docker-compose.yml yet.
if [ -f docker-compose.yml ]; then container=$(docker compose ps -q app); fi
if [ -n "$container" ]; then
  before=$(docker inspect -f '{{.Config.Image}}' "$container")
  before="${before##*:}"
fi

# Nothing has changed yet if one of these fails: the site keeps running.
if [ -n "$new_files" ]; then check_new_files; fi
APP_TAG="$new" docker compose --project-directory . -f "${new_files:-.}/docker-compose.yml" pull app < /dev/null
# Not on the very first start, when there is no database yet.
if running db; then
  save_database
else
  echo "The database isn't running, so no copy of it was made."
fi

if [ -n "$new_files" ]; then
  keep_old_files
  if ! put_in_place "$new_files" || ! reload_caddy; then
    echo "The new server files couldn't be put in place, so the update stopped. The site keeps running." >&2
    old_files_back
    exit 1
  fi
fi

keep_app_errors || echo "The errors in the app's log couldn't be kept for the morning check." >&2

if ! start "$new"; then
  # Kept on the server: it may name members, and GitHub shows the output of a deploy to everyone.
  mkdir -p "$(dirname "$FAILED_LOG")"
  (umask 077; docker compose logs --no-color --tail 500 app > "$FAILED_LOG" 2>&1 < /dev/null) || true
  echo "Version $new doesn't work. Its log is in $FAILED_LOG on the server." >&2

  old_files_back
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
if settings_wait; then echo "MySQL or Caddy has changed settings that wait. At a quiet time, run on the server: ./update-services.sh settings"; fi
rm -f "$FAILED_LOG"

# Keep this version and the one before, to go back quickly; every version also stays on GitHub.
# By name, not by age: versions that differ only in these server files are the same image under several names.
# A failed clean-up must not fail the deploy.
docker image prune -f > /dev/null || true
if [ -n "$before" ] && [ "$before" != "$new" ]; then
  docker images "$IMAGE" --format '{{.Repository}}:{{.Tag}}' \
    | grep -vxF -e "$IMAGE:$new" -e "$IMAGE:$before" -e "$IMAGE:<none>" | xargs -r docker rmi || true
fi
