#!/bin/bash
# Nightly backup, run by cron at 03:00 (installed by the deploy workflow):
#   ~/backups/yours-sincerely-japan-<Weekday>.sql.gz   the database
#   ~/backups/media-<Weekday>.tar.gz                   the uploaded pictures
# One file of each per weekday, so the last 7 days are kept.
set -euo pipefail
umask 077
cd ~/yours-sincerely-japan
day=$(date +%a)

docker compose exec -T db sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines yours_sincerely_japan' \
  | gzip > ~/backups/yours-sincerely-japan-$day.sql.gz.part
mv ~/backups/yours-sincerely-japan-$day.sql.gz.part ~/backups/yours-sincerely-japan-$day.sql.gz

docker compose exec -T app tar czf - -C /data/media . > ~/backups/media-$day.tar.gz.part
mv ~/backups/media-$day.tar.gz.part ~/backups/media-$day.tar.gz

echo "$(date -Is) backup done: $(du -h ~/backups/yours-sincerely-japan-$day.sql.gz ~/backups/media-$day.tar.gz | awk '{print $2" "$1}' | tr '\n' ' ')"

# Encrypted copy to another place, once set up with ./offsite.sh setup.
if [ -f .offsite.env ]; then
  ./offsite.sh backup
else
  echo "$(date -Is) no off-server copy: not set up (./offsite.sh setup)"
fi
