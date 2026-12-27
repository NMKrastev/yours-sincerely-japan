#!/usr/bin/env bash
# Starts a separate copy of the site with made-up stories and sends it more and more visitors (BusyDay.java).
# GitHub runs this (.github/workflows/busy-day.yml) with the site's image built as ysj:busy-day.
# Never point it at the live site.
set -euo pipefail
cd "$(dirname "$0")"

secret() { openssl rand -hex 16; }
cp ../deploy/Caddyfile ../deploy/docker-compose.yml "${RUNNER_TEMP:?Run this on GitHub}/"
# Only on this computer's own address: on some of GitHub's, a program of theirs has port 443 on another one.
sed -i -E 's/^( +- ")(80|443):/\1127.0.0.1:\2:/' "$RUNNER_TEMP/docker-compose.yml"
cp docker-compose.yml "$RUNNER_TEMP/busy-day.yml"
cat > "$RUNNER_TEMP/.env" <<ENV
SITE_DOMAIN=localhost
TZ=Europe/Sofia
MYSQL_ROOT_PASSWORD=$(secret)
DB_DEFAULT_ADMIN=ysj
DB_DEFAULT_ADMIN_PASS=$(secret)
ADMIN_FULL_NAME=Busy Day
ADMIN_EMAIL=busy@example.com
ADMIN_PASSWORD=$(secret)
RECAPTCHA_SITE_KEY=none
RECAPTCHA_SECRET_KEY=none
APIKEY=none
EMAIL_HOST=localhost
EMAIL_PORT=2525
EMAIL_USERNAME=busy@example.com
EMAIL_PASSWORD=none
STORY_QUEUE_AUTHOR=busy@example.com
ENV

site() { docker compose --project-directory "$RUNNER_TEMP" -f "$RUNNER_TEMP/docker-compose.yml" -f "$RUNNER_TEMP/busy-day.yml" "$@"; }
site up -d --wait --wait-timeout 180

# The stories are made up, so GitHub may show these to everyone.
errors() { site logs --no-color app | grep -A3 ' ERROR ' | head -40 || true; }
say() { echo "$1" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"; }

javac -d "$RUNNER_TEMP/classes" BusyDay.java
java -cp "$RUNNER_TEMP/classes" BusyDay stories "$RUNNER_TEMP/queue" 30
tar cz -C "$RUNNER_TEMP/queue" . | site exec -T app sh -c \
    'mkdir -p /data/media/story-queue/new && tar xz -C /data/media/story-queue/new && mv /data/media/story-queue/new /data/media/story-queue/waiting'
for _ in $(seq 90); do
    [ "$(site exec -T app sh -c 'ls /data/media/story-queue/waiting | wc -l' < /dev/null)" = 0 ] && break
    sleep 2
done
# A story is in "posted" while it is being saved, so wait before counting.
sleep 15
posted=$(site exec -T app sh -c 'ls /data/media/story-queue/posted | wc -l' < /dev/null) || posted="an unknown number"
echo "Stories posted: $posted of 30"
if [ "$posted" != 30 ]; then
    # A site with fewer stories has less to do, so its numbers would look too good.
    say "Failed: $posted of the 30 made-up stories were posted, so no visitors were sent."
    errors
    exit 1
fi

site cp caddy:/data/caddy/pki/authorities/local/root.crt "$RUNNER_TEMP/copy.crt"

# Which part of the site works hardest, every 20 seconds.
(while sleep 20; do docker stats --no-stream --format '{{.Name}} {{.CPUPerc}}' | grep temp- | tr '\n' ' ' || true; echo; done) &
watcher=$!

result=0
taskset -c 2,3 java -cp "$RUNNER_TEMP/classes" BusyDay visit https://localhost "$RUNNER_TEMP/copy.crt" || result=1
kill "$watcher" || true

restarts=$(docker inspect -f '{{.RestartCount}}' "$(site ps -aq app)") || restarts="unknown"

{
    echo
    echo "Memory afterwards:"
    echo '```'
    docker stats --no-stream --format '{{.Name}}  {{.MemUsage}}' || true
    echo '```'
    echo "Errors in the app's log: $(site logs --no-color app | grep -c ' ERROR ' || true). App restarts: $restarts."
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
# However many visitors there were, the app must never crash.
if [ "$restarts" != 0 ]; then
    say "Failed: the app restarted."
    result=1
fi

# After a reboot of the server the app can be up before the database: it has to wait, not crash.
echo "The app starts first, the database 15 seconds later"
site stop app db
docker start "$(site ps -aq app)"
sleep 15
docker start "$(site ps -aq db)"
for _ in $(seq 60); do
    waited=$(docker inspect -f '{{.State.Health.Status}}' "$(site ps -aq app)")
    [ "$waited" = healthy ] && break
    sleep 2
done
if [ "$waited" != healthy ]; then
    say "Failed: the app didn't start after waiting for the database."
    result=1
fi
# Started by hand, the app counts its restarts from 0 again.
if [ "$(docker inspect -f '{{.RestartCount}}' "$(site ps -aq app)")" != 0 ]; then
    say "Failed: the app crashed while it waited for the database."
    result=1
fi

errors
exit $result
