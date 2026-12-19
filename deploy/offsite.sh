#!/bin/bash
# Encrypted off-server copies of the backups, in OVHcloud Object Storage (any S3 storage works).
#
#   ./offsite.sh setup            ask for the storage keys and a backup password, then make the first copy (if there is none)
#   ./offsite.sh backup           copy the newest database backup and the pictures (backup.sh runs this nightly)
#   ./offsite.sh list             show the copies
#   ./offsite.sh restore [id]     put a copy (default: the newest) in ~/restore; the live site isn't touched
#
# Uses restic (https://restic.net) from its Docker image. Everything is encrypted on this server before it
# leaves, so without the backup password nobody, OVHcloud included, can read it. Copies are kept for up to 30 days.
#
# With keys that can't delete (see README.md), someone who breaks into the server can't remove the copies. The server
# can't remove old ones either, so it starts a new set every week, and the storage deletes each file after 21 days.
# With keys that can delete, there is one set, and this script removes what is older than 30 days.
set -euo pipefail
umask 077
cd "$(dirname "$0")"

CONFIG="$PWD/.offsite.env"
BACKUPS="$HOME/backups"
MEDIA_VOLUME="${MEDIA_VOLUME:-yours-sincerely-japan_media}"
IMAGE="restic/restic:0.20.0"
STAGING="$BACKUPS/offsite"
DOCKER_ARGS=()
WEEK=""   # the set to use, such as week-2026-51, with keys that can't delete

restic() {
  local set=()
  if [ -n "$WEEK" ]; then set=(-e "RESTIC_REPOSITORY=$(setting RESTIC_REPOSITORY)/$WEEK"); fi
  timeout -k 60 "${RESTIC_TIMEOUT:-3600}" docker run --rm --init --memory 768m --hostname yours-sincerely-japan --env-file "$CONFIG" \
    -v yours-sincerely-japan-restic-cache:/root/.cache/restic ${DOCKER_ARGS[@]+"${DOCKER_ARGS[@]}"} \
    ${set[@]+"${set[@]}"} "$IMAGE" "$@"
}

setting() { sed -n "s/^$1=//p" "$CONFIG"; }
add_only() { [ "$(setting OFFSITE_ADD_ONLY)" = yes ]; }

this_week() { date +week-%G-%V; }
# The sets that may still be there, the newest first. One with a "b" was made because the first couldn't be started.
weeks() { local ago; for ago in 0 7 14 21; do date -d "-$ago days" +week-%G-%V; date -d "-$ago days" +week-%G-%Vb; done; }

# Finds or starts this week's set. If the connection breaks while a set is being started, a part of it stays behind and
# it can't be started again, and these keys can't remove that part. Then the week gets a second set.
open_week() {
  for WEEK in "$(this_week)" "$(this_week)b"; do if set_exists; then return 0; fi; done
  for WEEK in "$(this_week)" "$(this_week)b"; do if restic init --quiet; then return 0; fi; done
  echo "This week's set of copies couldn't be started" >&2
  return 1
}

# Whether the set in WEEK exists. Stops if the storage can't be reached, which must not look like "no copies".
set_exists() {
  local code=0 output
  output=$(RESTIC_TIMEOUT="${1:-600}" restic cat config 2>&1) || code=$?
  case $code in
    0)  return 0 ;;
    10) return 1 ;;
    12) echo "These copies were made with a different password (or they are just being deleted, if they are three weeks old)." >&2; exit 1 ;;
    *)  echo "Couldn't open the storage. Check the endpoint, container name and both keys." >&2
        grep -v '^$' <<< "$output" | tail -3 >&2; exit 1 ;;
  esac
}

need_config() {
  if [ ! -f "$CONFIG" ]; then echo "Off-server backups aren't set up yet. Run: ./offsite.sh setup" >&2; exit 1; fi
}

setup() {
  local existing=no answer endpoint region bucket access secret password again
  if [ -f "$CONFIG" ]; then
    read -rp "Off-server backups are already set up. Replace the settings? [y/N] " answer
    [ "$answer" = y ] || exit 0
  fi

  read -rp "Endpoint (from the container's Overview tab) [https://s3.eu-west-par.io.cloud.ovh.net]: " endpoint
  endpoint="${endpoint:-https://s3.eu-west-par.io.cloud.ovh.net}"
  # The console may show https://<container>.s3.<region>...: keep only the region's own address.
  if [[ "$endpoint" =~ s3\.([a-z0-9-]+)\.io\.cloud\.ovh\.net ]]; then
    region="${BASH_REMATCH[1]}"
    endpoint="https://s3.$region.io.cloud.ovh.net"
  else
    region=us-east-1
    endpoint="${endpoint%/}"
  fi
  read -rp "Container name: " bucket
  read -rp "Access key: " access
  read -rsp "Secret key (not shown): " secret; echo
  echo
  echo "Choose a backup password of 16 characters or more, and save it in your password manager FIRST."
  echo "Without it the copies can't be opened by anyone, and it can't be reset."
  read -rsp "Backup password (not shown): " password; echo
  read -rsp "Same password again: " again; echo
  if [ -z "$bucket" ] || [ -z "$access" ] || [ -z "$secret" ]; then echo "Nothing saved: a value is missing." >&2; exit 1; fi
  if [ "$password" != "$again" ]; then echo "Nothing saved: the two passwords differ." >&2; exit 1; fi
  if [ ${#password} -lt 16 ]; then echo "Nothing saved: the password is shorter than 16 characters." >&2; exit 1; fi

  # Tried with a temporary file first, so a typo never replaces settings that work.
  local final="$CONFIG"
  CONFIG="$final.new"
  trap 'rm -f "$CONFIG"' EXIT
  # Can these keys delete a copy? Asked with a file that doesn't exist, so nothing is lost if they can.
  local add_only=no answer_code
  answer_code=$(s3 GET "/?list-type=2&max-keys=1" | tail -1)
  if [ "$answer_code" != 200 ]; then
    echo "Nothing saved: couldn't open the storage ($answer_code). Check the endpoint, container name, both keys and their policy." >&2; exit 1
  fi
  answer_code=$(s3 DELETE "/$(this_week)/data/can-this-be-deleted" | tail -1)
  case "$answer_code" in
    403) add_only=yes; check_storage_deletes ;;
    2??)
      echo "These keys can delete copies, so someone who breaks into this server could too. See README.md for keys that can't."
      # Then there is one set, with files as old as the first copy: deleting by age would make every copy unreadable.
      if s3 GET "/?lifecycle=" | grep "<Days>" > /dev/null; then
        echo "Nothing saved: this container deletes files by age, so it needs the keys that can't delete (the second user in README.md)." >&2; exit 1
      fi ;;
    *)   echo "Nothing saved: an unexpected answer from the storage ($answer_code)." >&2; exit 1 ;;
  esac

  printf '%s\n' "OFFSITE_ADD_ONLY=$add_only" "RESTIC_REPOSITORY=s3:$endpoint/$bucket" "RESTIC_PASSWORD=$password" \
    "AWS_ACCESS_KEY_ID=$access" "AWS_SECRET_ACCESS_KEY=$secret" "AWS_DEFAULT_REGION=$region" > "$CONFIG"

  echo "Connecting to $endpoint/$bucket ..."
  # restic retries quietly for 15 minutes; a minute is enough to tell that a key or name is wrong.
  if [ "$add_only" = yes ]; then
    for WEEK in $(weeks); do if set_exists 60; then existing=yes; break; fi; done
    WEEK=""
  elif set_exists 60; then existing=yes
  else RESTIC_TIMEOUT=60 restic init
  fi
  mv "$CONFIG" "$final"
  CONFIG="$final"
  trap - EXIT
  # On a replacement server the new, empty database must not become the newest copy.
  if [ "$existing" = yes ]; then
    echo "Settings saved. There are copies here already, so no new one was made now."
    echo "To get them back: ./offsite.sh restore. To add a copy of this server: ./offsite.sh backup"
    return
  fi
  echo "Settings saved. Making the first copy ..."
  backup
}

# s3 <method> <path>: asks the storage directly, and prints the answer with its status code on the last line.
s3() {
  curl -sS -m 30 --config - -X "$1" --aws-sigv4 "aws:amz:$region:s3" -w '\n%{http_code}\n' "$endpoint/$bucket$2" \
    <<< "user = \"$access:$secret\"" || true
}

# Without these two settings the copies could be overwritten for good, or would be kept longer than the privacy policy says.
check_storage_deletes() {
  local versions rules
  versions=$(s3 GET "/?versioning=")
  if ! grep -q "<Status>Enabled</Status>" <<< "$versions"; then
    echo "Nothing saved: turn on Versioning for this container first (see README.md)." >&2; exit 1
  fi
  rules=$(s3 GET "/?lifecycle=")
  # Other numbers could delete copies too early, or keep them too long.
  if ! grep -q "<Days>21</Days>" <<< "$rules" || ! grep -q "<NoncurrentDays>6</NoncurrentDays>" <<< "$rules" \
      || grep -qE "<Status>Disabled|<Prefix>[^<]" <<< "$rules"; then
    echo "Nothing saved: the container first needs the lifecycle rules in README.md, switched on and for all files: 21 and 6 days." >&2; exit 1
  fi
  echo "These keys can't delete copies. The storage does it: files after 21 days, replaced or deleted ones 6 days later."
}

# One backup at a time (backup.sh may already hold the lock).
lock() {
  [ -z "${BACKUP_LOCKED:-}" ] || return 0
  mkdir -p "$BACKUPS"
  exec 9> "$BACKUPS/.lock"
  if ! flock -w "${BACKUP_WAIT_SECONDS:-7200}" 9; then
    echo "$(date -Is) Another backup is still running, so this one didn't start" >&2
    exit 1
  fi
}

backup() {
  need_config
  lock
  local newest
  newest=$(ls -t "$BACKUPS"/yours-sincerely-japan-*.sql.gz 2>/dev/null | head -1 || true)
  if [ -z "$newest" ]; then echo "No database backup in $BACKUPS; run ./backup.sh first" >&2; exit 1; fi
  # docker run would quietly create a missing volume and back up nothing.
  if ! docker volume inspect "$MEDIA_VOLUME" >/dev/null 2>&1; then echo "Picture volume $MEDIA_VOLUME not found" >&2; exit 1; fi

  # Unzipped, so restic can store only what changed since yesterday.
  mkdir -p "$STAGING"
  trap 'rm -rf "$STAGING"' EXIT
  gunzip -c "$newest" > "$STAGING/database.sql"

  if add_only; then
    open_week
  fi
  restic unlock --quiet   # only clears locks left behind by an interrupted run
  DOCKER_ARGS=(-v "$STAGING:/backup/database:ro" -v "$MEDIA_VOLUME:/backup/media:ro")
  # Without the server's own 7 days of pictures (backup.sh): the copies here keep 30 days themselves.
  restic backup --quiet --cleanup-cache --exclude /backup/media/backups /backup
  DOCKER_ARGS=()
  if ! add_only; then restic forget --quiet --keep-within 30d --prune; fi
  # On Sundays, also check that the stored copies are complete and readable.
  if [ "$(date +%u)" = 7 ]; then restic check --quiet --read-data; fi

  rm -rf "$STAGING"
  trap - EXIT
  date -Is > "$BACKUPS/offsite-last-success"
  echo "$(date -Is) off-server copy done"
}

list() {
  need_config
  if ! add_only; then restic snapshots; return; fi
  # One set that can't be read (the oldest is being deleted) must not hide the others.
  for WEEK in $(weeks); do if (set_exists); then echo "== $WEEK"; restic snapshots || true; fi; done
}

# Finds the set that has the copy: the one with this id, or the newest.
find_set() {
  local found
  add_only || return 0
  for WEEK in $(weeks); do
    if ! set_exists; then continue; fi
    # For the newest copy, a set that can't be read stops this: an older copy must not pass for the newest.
    if ! found=$(restic snapshots --quiet "${1:-latest}" 2>&1); then
      if [ -n "${1:-}" ] || grep -qiE "no snapshot (found|matched)" <<< "$found"; then continue; fi
      echo "The copies of $WEEK couldn't be read, so nothing was restored: $found" >&2
      exit 1
    fi
    if grep -q "yours-sincerely-japan" <<< "$found"; then echo "From $WEEK:"; echo "$found"; return 0; fi
  done
  echo "No such copy. See ./offsite.sh list" >&2
  exit 1
}

restore() {
  need_config
  find_set "${1:-}"
  local target="$HOME/restore"
  if [ -e "$target" ]; then echo "$target already exists; move or delete it first" >&2; exit 1; fi
  mkdir "$target"
  DOCKER_ARGS=(-v "$target:/restore")
  restic restore "${1:-latest}:/backup" --target /restore
  docker run --rm -v "$target:/restore" --entrypoint chown "$IMAGE" -R "$(id -u):$(id -g)" /restore
  echo "Restored to $target: database/database.sql and media/"
}

case "${1:-}" in
  setup) setup ;;
  backup) backup ;;
  list) list ;;
  restore) restore "${2:-}" ;;
  *) sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
