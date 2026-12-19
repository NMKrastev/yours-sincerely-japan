#!/bin/bash
# The off-server copies, with a storage server of its own (MinIO) and the keys and policy that README.md describes:
# copies are made, listed and restored, the server's keys can't delete them, and damaged ones can be rescued.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"

# Built from its source, which Go checks: there are no ready-made downloads of it any more.
for program in github.com/minio/minio@RELEASE.2025-04-22T22-12-26Z github.com/minio/mc@RELEASE.2025-04-16T18-13-26Z; do
  GOPATH="$RUNNER_TEMP/go" GOBIN="$HOME/bin" GOFLAGS=-modcacherw go install "$program" 2> "$HOME/build" \
    || { tail -20 "$HOME/build"; wrong "$program couldn't be built"; }
done
MINIO_ROOT_USER=owner-key MINIO_ROOT_PASSWORD=owner-secret minio server "$HOME/storage" --address :9000 > "$HOME/storage.log" 2>&1 &
storage=$!
trap 'kill $storage 2> /dev/null || true; docker volume rm -f ysj-test-media yours-sincerely-japan-restic-cache > /dev/null 2>&1 || true' EXIT
for _ in $(seq 30); do curl -fs -o /dev/null http://localhost:9000/minio/health/live && break; sleep 1; done
# The address under which the server, restic and rclone all reach it.
ENDPOINT="http://$(docker network inspect bridge -f '{{(index .IPAM.Config 0).Gateway}}'):9000"
mc() { command mc --quiet "$@"; }
mc alias set s http://localhost:9000 owner-key owner-secret > /dev/null
mc mb s/copies > /dev/null
mc admin user add s server-key server-secret > /dev/null
# OVHcloud knows PutBucketAcl, MinIO doesn't.
sed -e 's/CONTAINER/copies/' -e 's/, "s3:PutBucketAcl"//' "$REPO/deploy/offsite-policy.json" > "$HOME/policy.json"
mc admin policy create s server "$HOME/policy.json" > /dev/null
mc admin policy attach s server --user server-key > /dev/null

# What backup.sh leaves behind.
docker volume create ysj-test-media > /dev/null
export MEDIA_VOLUME=ysj-test-media
docker run --rm -v ysj-test-media:/m alpine:3 sh -c 'mkdir -p /m/articles/1 /m/backups/Mon && echo picture > /m/articles/1/original'
echo "INSERT the stories" | gzip > "$BACKUPS/yours-sincerely-japan-Mon.sql.gz"
setup() { printf '%s\n' "$ENDPOINT" copies "$1" "$2" a-long-backup-password a-long-backup-password | ./offsite.sh setup 2>&1; }

if output=$(setup server-key server-secret); then wrong "set up without versioning"; fi
[[ "$output" == *"turn on Versioning"* ]] || wrong "no word about versioning: $output"
mc version enable s/copies > /dev/null
if output=$(setup server-key server-secret); then wrong "set up without lifecycle rules"; fi
[[ "$output" == *"lifecycle rules"* ]] || wrong "no word about the rules: $output"
[ ! -f .offsite.env ] || wrong "settings were saved all the same"
ok "setup insists on versioning and the rules that delete old copies"

mc ilm rule add s/copies --expire-days 7 --noncurrent-expire-days 6 > /dev/null
if output=$(setup server-key server-secret); then wrong "set up with copies that are deleted too early"; fi
mc ilm rule remove --all --force s/copies > /dev/null
mc ilm rule add s/copies --expire-days 21 --noncurrent-expire-days 6 > /dev/null
if output=$(setup owner-key owner-secret); then wrong "set up with keys that can delete in a container that deletes by age"; fi
[[ "$output" == *"deletes files by age"* ]] || wrong "no word about the keys: $output"
if output=$(setup server-key wrong); then wrong "a wrong key was accepted"; fi
[ ! -f .offsite.env ] || wrong "wrong settings were saved"
ok "a wrong key is refused"

output=$(setup server-key server-secret) || wrong "setup: $output"
[[ "$output" == *"can't delete copies"*"after 21 days"*"6 days later"* ]] || wrong "setup says: $output"
./offsite.sh backup
./offsite.sh list | tee "$HOME/list"
grep -q "2 snapshots" "$HOME/list" || wrong "there should be two copies"
ok "copies are made"

echo "INSERT the stories and one more" | gzip > "$BACKUPS/yours-sincerely-japan-Mon.sql.gz"
./offsite.sh backup
./offsite.sh restore
grep -q "one more" "$HOME/restore/database/database.sql" || wrong "not the newest copy"
grep -q picture "$HOME/restore/media/articles/1/original" || wrong "no picture"
[ ! -e "$HOME/restore/media/backups" ] || wrong "the server's own days were copied too"
rm -rf "$HOME/restore"
id=$(awk '/a-long|yours-sincerely-japan/ {print $1; exit}' "$HOME/list")
./offsite.sh restore "$id"
if grep -q "one more" "$HOME/restore/database/database.sql"; then wrong "not the older copy"; fi
rm -rf "$HOME/restore"
ok "the newest copy and an older one come back"

# A copy from last week is in another set.
mc cp --recursive "s/copies/$(date +week-%G-%V)/" "s/copies/$(date -d '-7 days' +week-%G-%V)/" > /dev/null
[ "$(./offsite.sh list | grep -c '^== week-')" = 2 ] || wrong "last week's set isn't listed"
rm .offsite.env
output=$(setup server-key server-secret) || wrong "setup again: $output"
[[ "$output" == *"There are copies here already"* ]] || wrong "a new server didn't see the copies: $output"
ok "last week's copies are found, also by a new server"

# Someone with the server's keys tries to destroy the copies.
before=$(date -u '+%Y-%m-%d %H:%M:%S'); sleep 2
mc alias set thief http://localhost:9000 server-key server-secret > /dev/null
if mc rm --recursive --force thief/copies > "$HOME/thief" 2>&1; then wrong "the server's keys can delete copies"; fi
if mc rm --recursive --force --versions thief/copies > "$HOME/thief" 2>&1; then wrong "the server's keys can delete old versions"; fi
if mc version suspend thief/copies > "$HOME/thief" 2>&1; then wrong "the server's keys can turn off versioning"; fi
rules=$(mc ilm rule export s/copies)
mc ilm rule remove --all --force thief/copies > "$HOME/thief" 2>&1 || true
mc ilm rule add thief/copies --expire-days 1 >> "$HOME/thief" 2>&1 || true
[ "$(mc ilm rule export s/copies)" = "$rules" ] || wrong "the server's keys can change the rules: $(cat "$HOME/thief") $(mc ilm rule export s/copies)"
./offsite.sh restore > /dev/null; rm -rf "$HOME/restore"
ok "the server's keys can't delete the copies"

# Overwriting them does work, so the versions before must come back.
for file in $(mc find "s/copies/$(date +week-%G-%V)" | sed 's|^s/||'); do echo garbage | mc pipe "thief/$file" > /dev/null; done
if ./offsite.sh restore > /dev/null 2>&1; then wrong "the garbage didn't damage the copies"; fi
rm -rf "$HOME/restore"
docker pull -q mirror.gcr.io/rclone/rclone > /dev/null && docker tag mirror.gcr.io/rclone/rclone rclone/rclone
awk '/^\*\*If someone damaged the copies/ {f=1} f && /^```$/ {exit} f && b {print} f && /^```bash$/ {b=1}' "$REPO/deploy/README.md" \
  | sed -e "s|^endpoint=.*|endpoint=$ENDPOINT region=us-east-1|" -e "s|^before=.*|before=\"$before\"|" > "$HOME/rescue.sh"
grep -q version-at "$HOME/rescue.sh" || wrong "the steps were not found in README.md"
printf '%s\n' owner-key owner-secret copies a-long-backup-password | bash -euo pipefail "$HOME/rescue.sh"
grep -q "one more" "$HOME/restore/database/database.sql" || wrong "the rescue didn't bring back the newest copy"
ok "copies that were overwritten can be rescued with the README's steps"

# The connection broke while this week's set was being started: only its key is there.
week=$(date +week-%G-%V)
mc rm --recursive --force --versions s/copies > /dev/null
echo '{}' | mc pipe "s/copies/$week/keys/$(printf '%064d' 1)" > /dev/null
./offsite.sh backup
./offsite.sh backup
./offsite.sh list > "$HOME/list"
grep -q "^== ${week}b" "$HOME/list" && grep -q "2 snapshots" "$HOME/list" || wrong "no second set: $(cat "$HOME/list")"
rm -rf "$HOME/restore"
./offsite.sh restore
ok "a set that was only half started doesn't stop the copies"

# The first copy of the week never finished, so its set is empty: the newest copy is last week's.
last=$(date -d '-7 days' +week-%G-%V)
mc cp --recursive "s/copies/${week}b/" "s/copies/$last/" > /dev/null
mc rm --recursive --force --versions "s/copies/${week}b/snapshots/" > /dev/null
docker volume rm -f yours-sincerely-japan-restic-cache > /dev/null
rm -rf "$HOME/restore"
./offsite.sh restore | tee "$HOME/said"
grep -q "From $last" "$HOME/said" || wrong "not from last week's set"
ok "an empty set doesn't hide last week's copies"

# Keys that can delete, as before: one set, and the script removes old copies itself.
mc mb s/simple > /dev/null
rm -rf .offsite.env "$HOME/restore"
output=$(printf '%s\n' "$ENDPOINT" simple owner-key owner-secret a-long-backup-password a-long-backup-password | ./offsite.sh setup 2>&1) || wrong "setup: $output"
[[ "$output" == *"can delete copies"* ]] || wrong "setup doesn't warn: $output"
sed -i '/^OFFSITE_ADD_ONLY/d' .offsite.env
./offsite.sh backup
./offsite.sh list > "$HOME/list"
grep -q "2 snapshots" "$HOME/list" || wrong "there should be two copies"
./offsite.sh restore
ok "settings made before this change keep working"
