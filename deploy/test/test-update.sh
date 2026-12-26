#!/bin/bash
# A deploy leaves the database and Caddy running, refuses server files with mistakes, and goes back completely.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
# As a server from before 25 December 2026: everything on one network. The first deploy brings the others.
sed -i '/^    networks: /d' docker-compose.yml
start_server
app_reaches_db() { docker compose exec -T app nc -z -w 5 db 3306 < /dev/null || wrong "the app doesn't reach the database"; }
db=$(container db); caddy=$(container caddy)

# As the deploy does it: the files go to .new, and update.sh runs from there.
deploy() { rm -rf .new; mkdir .new; cp "$REPO"/deploy/*.sh "$REPO"/deploy/docker-compose.yml "$REPO"/deploy/Caddyfile .new/; own_ports .new/docker-compose.yml; }
runs() { docker inspect -f '{{.Config.Image}}' "$(container app)" | grep -q ":$1$" || wrong "the app isn't $1"; site_answers || wrong "the site doesn't answer"; }
untouched() { [ "$(container db)" = "$db" ] && [ "$(container caddy)" = "$caddy" ] || wrong "the database or Caddy was replaced"; }

for age in 1 2 3 4 5 6 20; do touch -d "$age days ago" "$BACKUPS/before-update-$age.sql.gz"; done
deploy
sed -i 's/mem_limit: 1g/mem_limit: 900m/; s/mem_limit: 512m/mem_limit: 500m/' .new/docker-compose.yml
sed -i 's/lb_try_duration 45s/lb_try_duration 29s/' .new/Caddyfile
bash .new/update.sh good2 | tee "$HOME/said"
runs good2; untouched; app_reaches_db
grep -q "changed settings that wait" "$HOME/said" || wrong "the deploy doesn't say that settings wait"
grep -q 900m docker-compose.yml || wrong "the new docker-compose.yml isn't in place"
docker compose exec -T caddy grep -q 29s /etc/caddy/Caddyfile || wrong "Caddy doesn't see the new Caddyfile"
[ -x update.sh ] || wrong "update.sh can't be run"
[ "$(docker inspect -f '{{.HostConfig.CapDrop}}' "$(container app)")" = "[ALL]" ] || wrong "the app has special rights"
ok "a deploy changes the app, not the database or Caddy"

[ -f "$BACKUPS/before-update-6.sql.gz" ] || wrong "a copy of this week was deleted"
[ ! -f "$BACKUPS/before-update-20.sql.gz" ] || wrong "an older copy than the newest five stays"
rm "$BACKUPS"/before-update-?.sql.gz
ok "the copies from before the updates of the last week are kept"

docker compose exec -T caddy sh -c 'mkdir -p /data/sites && cat > /data/sites/other.caddy' <<< $'other.localhost {\n\trespond "another site"\n}'
docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile < /dev/null
another=$(curl -fsSk -m 10 --retry 5 --retry-all-errors --resolve other.localhost:443:127.0.0.1 https://other.localhost/) || true
[ "$another" = "another site" ] || wrong "the other site doesn't answer: $another"
runs good2; untouched
ok "Caddy serves another site on this server too"

deploy
echo '{ broken' >> .new/Caddyfile
if bash .new/update.sh good1; then wrong "a Caddyfile with a mistake was accepted"; fi
runs good2; untouched
grep -q broken Caddyfile && wrong "the Caddyfile with a mistake is in place"
ok "a Caddyfile with a mistake stops the deploy and changes nothing"

deploy
echo '  nonsense: [' >> .new/docker-compose.yml
if bash .new/update.sh good1; then wrong "a docker-compose.yml with a mistake was accepted"; fi
runs good2; untouched
ok "a docker-compose.yml with a mistake stops the deploy and changes nothing"

deploy
sed -i 's/lb_try_duration 45s/lb_try_duration 11s/' .new/Caddyfile
if MAX_WAIT_SECONDS=20 bash .new/update.sh broken; then wrong "a broken version was accepted"; fi
runs good2; untouched
grep -q 29s Caddyfile || wrong "the Caddyfile before didn't come back"
grep -q 900m docker-compose.yml || wrong "the docker-compose.yml before didn't come back"
ok "a version that doesn't start is taken back, with its files"

# As when the connection to the server breaks while the new version starts.
make_app broken 'sleep 1; exit 1'   # the update before deleted it
deploy
MAX_WAIT_SECONDS=20 setsid bash .new/update.sh broken > "$HOME/said-before" 2>&1 &
started=$!
for _ in $(seq 60); do grep -q "^APP_TAG=broken" .env && break; sleep 0.5; done
# Everything that the connection started.
kill -HUP -- "-$started"; sleep 0.5; kill -9 -- "-$started" 2> /dev/null || true
if ./update.sh good1 > "$HOME/said" 2>&1; then wrong "two updates ran at once"; fi
grep -q "still running" "$HOME/said" || wrong "it says: $(cat "$HOME/said")"
flock -w 120 "$BACKUPS/update.lock" true || wrong "the update didn't end"
runs good2; untouched
[ "$(cat "$BACKUPS/update.result")" = "broken 1" ] || wrong "the result is: $(cat "$BACKUPS/update.result")"
grep -q "runs version good2 again" "$BACKUPS/update.log" || wrong "the log doesn't say how it ended"
ok "an update whose connection broke still goes back to the version before"

# Its log keeps the name it was shown under. The next update deletes it, once it is an hour old.
[ "$(find "$BACKUPS" -name 'update.log.*' | wc -l)" = 1 ] || wrong "other logs were left behind"
find "$BACKUPS" -name 'update.log.*' -exec touch -d '2 hours ago' {} +

# Nobody reads what it says any more.
{ ./update.sh good1; echo "$?" > "$HOME/code"; } | head -n 1 > /dev/null || true
[ "$(cat "$HOME/code")" = 0 ] || wrong "it ended with $(cat "$HOME/code")"
[ "$(cat "$BACKUPS/update.result")" = "good1 0" ] || wrong "the result is: $(cat "$BACKUPS/update.result")"
runs good1; untouched
./update.sh good1 > "$HOME/said" 2>&1
cmp "$HOME/said" "$BACKUPS/update.log" || wrong "not everything it said was shown"
[ -z "$(find "$BACKUPS" -name 'update.log.*')" ] || wrong "a log was left behind"
ok "going to another version by hand works"

./check.sh show > "$HOME/report" || true
grep -q "settings of db .* wait" "$HOME/report" || wrong "the morning check doesn't say that settings wait"
if output=$(./update-services.sh 2>&1); then wrong "waiting settings were not reported"; fi
[[ "$output" == *"changed settings wait for: db caddy"* ]] || wrong "it says: $output"
runs good1; untouched
flock "$BACKUPS/update.lock" sleep 20 &
sleep 1
if output=$(MAX_LOCK_SECONDS=2 ./update-services.sh 2>&1); then wrong "MySQL and Caddy were updated during a deploy"; fi
[[ "$output" == *"still running"* ]] || wrong "it says: $output"
wait
ok "the monthly update waits for a deploy"
ok "the monthly update leaves changed settings alone and reports them"

# Settings that MySQL doesn't start with.
cp docker-compose.yml good.yml
sed -i -e '/^    command:/d' -e 's/^    image: mysql:8.4$/&\n    command: ["--no-such-setting"]/' docker-compose.yml
if output=$(MAX_WAIT_SECONDS=40 ./update-services.sh settings 2>&1); then wrong "settings that don't work were accepted"; fi
[[ "$output" == *"runs with the ones before"* ]] || wrong "it says: $output"
runs good1; app_reaches_db
mv good.yml docker-compose.yml
ok "settings that don't work are taken back"
db=$(container db); caddy=$(container caddy)

./update-services.sh settings
[ "$(container db)" != "$db" ] || wrong "the changed database settings were not applied"
[ "$(docker inspect -f '{{.HostConfig.Memory}}' "$(container db)")" = $((900 * 1024 * 1024)) ] || wrong "the database has the old ceiling"
runs good1; app_reaches_db
db=$(container db); caddy=$(container caddy)
./update-services.sh
untouched
[ ! -f "$BACKUPS/services-failed" ] || wrong "still reported"
./check.sh show > "$HOME/report" || true
if grep "settings of .* wait" "$HOME/report"; then wrong "the morning check still says that settings wait"; fi
ok "update-services.sh applies changed settings, once"

on_network() { docker run --rm --network "yours-sincerely-japan_$1" alpine:3 nc -z -w 5 "$2" "$3" 2> /dev/null; }
on_network sites caddy 80 || wrong "another site and Caddy can't reach each other"
if on_network sites db 3306 || on_network sites app 8080; then wrong "another site reaches the database or the app"; fi
if on_network default db 3306; then wrong "the database is reached without the app"; fi
ok "another site on this server reaches neither the app nor the database"

docker compose down --timeout 5 2> /dev/null
find . -mindepth 1 -maxdepth 1 ! -name .env -exec rm -rf {} +
deploy
bash .new/update.sh good2
runs good2
[ ! -e '*' ] || wrong "a file called * was made"
ok "everything starts from nothing, as on a new server"
