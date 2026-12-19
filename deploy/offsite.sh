#!/bin/bash
# Encrypted off-server copies of the backups, in OVHcloud Object Storage (any S3 storage works).
#
#   ./offsite.sh setup            ask for the storage keys and a backup password, then make the first copy (if there is none)
#   ./offsite.sh backup           copy the newest database backup and the pictures (backup.sh runs this nightly)
#   ./offsite.sh list             show the copies
#   ./offsite.sh restore [id]     put a copy (default: the newest) in ~/restore; the live site isn't touched
#
# Uses restic (https://restic.net) from its Docker image. Everything is encrypted on this server before it
# leaves, so without the backup password nobody, OVHcloud included, can read it. Copies are kept for 30 days.
set -euo pipefail
umask 077
cd "$(dirname "$0")"

CONFIG="$PWD/.offsite.env"
BACKUPS="$HOME/backups"
MEDIA_VOLUME="${MEDIA_VOLUME:-yours-sincerely-japan_media}"
IMAGE="restic/restic:0.20.0"
STAGING="$BACKUPS/offsite"
DOCKER_ARGS=()

restic() {
  timeout -k 60 "${RESTIC_TIMEOUT:-3600}" docker run --rm --init --memory 768m --hostname yours-sincerely-japan --env-file "$CONFIG" \
    -v yours-sincerely-japan-restic-cache:/root/.cache/restic ${DOCKER_ARGS[@]+"${DOCKER_ARGS[@]}"} "$IMAGE" "$@"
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
  printf '%s\n' "RESTIC_REPOSITORY=s3:$endpoint/$bucket" "RESTIC_PASSWORD=$password" \
    "AWS_ACCESS_KEY_ID=$access" "AWS_SECRET_ACCESS_KEY=$secret" "AWS_DEFAULT_REGION=$region" > "$CONFIG"

  echo "Connecting to $endpoint/$bucket ..."
  # restic retries quietly for 15 minutes; a minute is enough to tell that a key or name is wrong.
  local code=0 output
  output=$(RESTIC_TIMEOUT=60 restic cat config 2>&1) || code=$?
  case $code in
    0)  existing=yes ;;
    10) RESTIC_TIMEOUT=60 restic init ;;
    12) echo "Nothing saved: this container holds copies made with a different password." >&2; exit 1 ;;
    *)  echo "Nothing saved: couldn't open the storage. Check the endpoint, container name and both keys." >&2
        grep -v '^$' <<< "$output" | tail -3 >&2; exit 1 ;;
  esac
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

  restic unlock --quiet   # only clears locks left behind by an interrupted run
  DOCKER_ARGS=(-v "$STAGING:/backup/database:ro" -v "$MEDIA_VOLUME:/backup/media:ro")
  # Without the server's own 7 days of pictures (backup.sh): the copies here keep 30 days themselves.
  restic backup --quiet --exclude /backup/media/backups /backup
  DOCKER_ARGS=()
  restic forget --quiet --keep-within 30d --prune
  # On Sundays, also check that the stored copies are complete and readable.
  if [ "$(date +%u)" = 7 ]; then restic check --quiet --read-data; fi

  rm -rf "$STAGING"
  trap - EXIT
  date -Is > "$BACKUPS/offsite-last-success"
  echo "$(date -Is) off-server copy done"
}

restore() {
  need_config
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
  list) need_config; restic snapshots ;;
  restore) restore "${2:-}" ;;
  *) sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
