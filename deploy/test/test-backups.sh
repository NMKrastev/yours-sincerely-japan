#!/bin/bash
# Backups run one at a time, and an update of Caddy that had to be taken back is reported for three days only.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
start_server

./backup.sh
gzip -t "$BACKUPS/yours-sincerely-japan-$(date +%a).sql.gz"
ok "a backup runs"

touch -d '30 days ago' "$BACKUPS/before-update-old.sql.gz" "$BACKUPS/failed-update.log" "$BACKUPS/other-old.log"
touch -d '28 days ago' "$BACKUPS/before-update-new.sql.gz"
./backup.sh
[ ! -f "$BACKUPS/before-update-old.sql.gz" ] || wrong "a copy from before an update stays longer than a month"
[ ! -f "$BACKUPS/failed-update.log" ] || wrong "the log of a failed update stays longer than a month"
[ -f "$BACKUPS/before-update-new.sql.gz" ] && [ -f "$BACKUPS/other-old.log" ] || wrong "the backup deleted too much"
rm "$BACKUPS/before-update-new.sql.gz" "$BACKUPS/other-old.log"
ok "copies from before an update are deleted after a month"

# Without the app the pictures can't be saved. The rest still is, and the backup says that something failed.
docker compose stop --timeout 2 app 2> /dev/null
printf '#!/bin/bash\ntouch "$HOME/offsite-ran"\n' > "$HOME/offsite.sh"
mv offsite.sh offsite-real.sh; install -m 700 "$HOME/offsite.sh" offsite.sh; touch .offsite.env
rm -f "$BACKUPS/media-last-success"
if output=$(./backup.sh 2>&1); then wrong "a backup without the pictures counts as good"; fi
[[ "$output" == *"the pictures FAILED"* ]] || wrong "it says: $output"
[ -f "$HOME/offsite-ran" ] || wrong "no off-server copy was made"
[ ! -f "$BACKUPS/media-last-success" ] || wrong "the morning check wouldn't notice"
mv offsite-real.sh offsite.sh; rm .offsite.env
docker compose up -d --wait app 2> /dev/null
ok "the off-server copy is made even when the pictures can't be saved"

# In a terminal, as when a person starts it.
timeout 60 script -qec ./backup.sh /dev/null < /dev/null || wrong "a backup started by hand doesn't finish"
ok "a backup started by hand runs"

flock "$BACKUPS/.lock" sleep 8 &
sleep 1
before=$(date +%s)
./backup.sh
[ $(( $(date +%s) - before )) -ge 5 ] || wrong "the backup didn't wait for the one before"
ok "a second backup waits for the first"
wait

flock "$BACKUPS/.lock" sleep 8 &
sleep 1
if output=$(BACKUP_WAIT_SECONDS=1 ./backup.sh 2>&1); then wrong "the backup ran beside another one"; fi
[[ "$output" == *"Another backup is still running"* ]] || wrong "no reason given: $output"
ok "it gives up with a reason if the other one doesn't end"
wait

# The "new version" of Caddy doesn't start.
docker tag caddy:2 caddy:before
docker build -q -t caddy:broken - > /dev/null <<< $'FROM caddy:2\nCMD ["false"]'
needs_attention() { [[ "$(sed -n '/^Needs attention/,/^$/p' "$HOME/report")" == *"$1"* ]]; }
services() { echo "--- $(./check.sh show | grep 'MySQL and Caddy' || true)"; }
if ON_PULL='[ "${*: -1}" != caddy ] || "$REAL_DOCKER" tag caddy:broken caddy:2' MAX_WAIT_SECONDS=20 ./update-services.sh; then
  wrong "the broken update was not noticed"
fi
site_answers || wrong "the site doesn't work after going back"
[ -f "$BACKUPS/services-rolled-back" ] || wrong "going back was not written down"
[ ! -f "$BACKUPS/services-failed" ] || wrong "going back counts as a failure"
./check.sh show > "$HOME/report" || true
needs_attention "the one before runs again" || wrong "the check doesn't report it: $(services)"
touch -d '4 days ago' "$BACKUPS/services-rolled-back"
./check.sh show > "$HOME/report" || true
if needs_attention "MySQL and Caddy"; then wrong "still reported after four days"; fi
grep -q "MySQL and Caddy" "$HOME/report" || wrong "the check says nothing about MySQL and Caddy"
ok "an update that was taken back is reported for three days"

touch -d '40 days ago' "$BACKUPS/services-rolled-back"
./check.sh show > "$HOME/report" || true
needs_attention "MySQL and Caddy" || wrong "no update for 40 days isn't reported"
ok "updates that stopped running are reported"

./update-services.sh
[ ! -f "$BACKUPS/services-rolled-back" ] || wrong "the next good update didn't clear the note"
ok "the next good update clears it"
