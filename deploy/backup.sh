#!/bin/bash
# Nightly backup, run by cron at 03:00 (installed by the deploy workflow):
#   ~/backups/yours-sincerely-japan-<Weekday>.sql.gz   the database
#   backups/<Weekday> on the picture volume            the pictures of that day (see below)
# One of each per weekday, so the last 7 days are kept.
set -euo pipefail
umask 077
cd ~/yours-sincerely-japan
day=$(date +%a)

# One backup at a time: the monthly update and a backup started by hand wait for the nightly one.
mkdir -p ~/backups
if [ -z "${BACKUP_LOCKED:-}" ]; then
  exec 9> ~/backups/.lock
  if ! flock -w "${BACKUP_WAIT_SECONDS:-7200}" 9; then
    echo "$(date -Is) Another backup is still running, so this one didn't start" >&2
    exit 1
  fi
  export BACKUP_LOCKED=yes   # for offsite.sh below
fi

# With a time limit, because a dump that hangs would keep the next backups waiting too. Without /dev/null
# it would stop when started by hand: timeout runs it in the background, where it may not read from the terminal.
timeout -k 60 1800 docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines yours_sincerely_japan' \
  < /dev/null | gzip > ~/backups/yours-sincerely-japan-$day.sql.gz.part
mv ~/backups/yours-sincerely-japan-$day.sql.gz.part ~/backups/yours-sincerely-japan-$day.sql.gz

# An update keeps the copies of the database from before the last updates, but without updates they would stay for good.
# The privacy policy says that backups are gone after 31 days, and the log of a failed update may name members too.
find ~/backups -maxdepth 1 -type f \( -name 'before-update-*' -o -name failed-update.log \) -mtime +29 -delete \
  || echo "$(date -Is) Old copies from before an update couldn't be deleted" >&2

# The pictures of a day are second names (hard links) for the same files, so they take almost no space: a picture's
# file never changes, and it stays on the disk until no day has a name for it any more. This is for a picture deleted
# by mistake. If the disk itself breaks, only the off-server copy below helps. That one is made even if this fails:
# it takes the pictures from the volume itself, and without it the database would have no copy elsewhere either.
pictures_failed=0
pictures=$(timeout -k 60 1800 docker compose exec -T app sh -s "$day" <<'SCRIPT'
set -eu
cd /data/media
save() {
  rm -rf backups/.new && mkdir -p backups/.new || return 1
  for entry in *; do
    [ "$entry" = backups ] || cp -al -- "$entry" backups/.new/ || return 1
  done
}
# Someone may delete a picture at this very moment: then start again.
save || { sleep 5; save; } || { sleep 30; save; }
count=$(find backups/.new -type f | wc -l)
[ "$count" -gt 0 ] || { echo "There are no pictures in /data/media" >&2; exit 1; }
rm -rf "backups/$1"
mv backups/.new "backups/$1"
echo "$count picture files"
SCRIPT
) || pictures_failed=1
if [ "$pictures_failed" = 0 ]; then
  date -Is > ~/backups/media-last-success
else
  pictures="the pictures FAILED"
fi

echo "$(date -Is) backup done: database $(du -h ~/backups/yours-sincerely-japan-$day.sql.gz | cut -f1), $pictures"

# Encrypted copy to another place, once set up with ./offsite.sh setup.
if [ -f .offsite.env ]; then
  ./offsite.sh backup
else
  echo "$(date -Is) no off-server copy: not set up (./offsite.sh setup)"
fi
exit "$pictures_failed"
