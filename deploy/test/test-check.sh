#!/bin/bash
# The checks notice errors and crashes of a version that was replaced since, and a site that stops answering.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"

# Emails go to a folder instead. The certificate of this server is its own.
mkdir -p "$HOME/mails"
REAL_CURL=$(command -v curl)
export REAL_CURL
cat > "$HOME/bin/curl" <<'SHIM'
#!/bin/bash
[[ " $* " == *" smtp://"* ]] || exec "$REAL_CURL" -k "$@"
cat > /dev/null
[ ! -f "$HOME/no-mail" ] || exit 7
cp "${*: -1}" "$HOME/mails/$(($(ls "$HOME/mails" | wc -l) + 1))"
SHIM
chmod +x "$HOME/bin/curl"
mails() { find "$HOME/mails" -type f | wc -l; }

# It crashes once, and writes an error each time it starts.
make_app good1 '[ -f /tmp/was-here ] && again=yes; touch /tmp/was-here; echo "$(date -u +%FT%TZ) ERROR 1 --- [main] c.y.Story : It broke"; httpd -p 8080 -h /www; if [ "$again" = yes ]; then exec sleep 100000; fi; sleep 3; exit 1'
# Caddy gives up on the app at once, so the failures below don't take long.
sed -i 's/lb_try_duration 45s/lb_try_duration 1s/' Caddyfile
start_server
for _ in $(seq 30); do [ "$(docker inspect -f '{{.RestartCount}}' "$(container app)")" = 0 ] || break; sleep 1; done
for _ in $(seq 30); do site_answers && break; sleep 1; done

report() { ./check.sh show > "$HOME/report" || true; }
reports() { grep -q -- "$1" "$HOME/report" || wrong "$2: $(cat "$HOME/report")"; }
report
reports "App log: 2 error(s) in the last 24 hours. The newest: It broke" "the errors aren't counted"
reports "app restarted by itself" "the crash isn't reported"
ok "errors and crashes of the running app are reported"

./update.sh good1   # nothing changes, so the same app goes on running
report
reports "App log: 2 error(s)" "errors were counted twice"
./update.sh good2
report
reports "App log: 2 error(s) in the last 24 hours. The newest: It broke" "the errors before the update are lost"
reports "the app restarted by itself before the last update" "the crash before the update is lost"
[ "$(stat -c %a "$BACKUPS"/old-app-*.log)" = 600 ] || wrong "others can read the errors"
ok "they are still reported after an update"

sed -i -E 's/^[^ ]+ /2020-01-01T00:00:00Z /' "$BACKUPS"/old-app-*.log
report
reports "App log: no errors" "old errors are still reported"
reports "Restarts: none in the last day" "an old crash is still reported"
touch -d '8 days ago' "$BACKUPS"/old-app-*.log
./check.sh > /dev/null || true
[ -z "$(find "$BACKUPS" -name 'old-app-*')" ] || wrong "the errors of old versions stay for good"
ok "but only for a day, and they are deleted after a week"

rm -f "$HOME"/mails/*
./check.sh site
[ "$(mails)" = 0 ] && [ ! -f "$BACKUPS/site-down" ] || wrong "a site that answers is reported"
docker compose stop app 2> /dev/null
if ./check.sh site; then wrong "a site that doesn't answer isn't noticed"; fi
[ "$(mails)" = 0 ] || wrong "one failure alone is reported"
touch "$HOME/no-mail"
./check.sh site || true
rm "$HOME/no-mail"
./check.sh site || true
./check.sh site || true
[ "$(mails)" = 1 ] || wrong "$(mails) emails instead of one"
grep -q "Subject: Your site doesn't answer" "$HOME/mails/1" || wrong "it says: $(cat "$HOME/mails/1")"
grep -q "^app: Exited" "$HOME/mails/1" || wrong "it doesn't say what runs: $(cat "$HOME/mails/1")"
docker compose start app 2> /dev/null
for _ in $(seq 30); do site_answers && break; sleep 1; done
./check.sh site; ./check.sh site
[ "$(mails)" = 2 ] && grep -q "Subject: Your site is back" "$HOME/mails/2" || wrong "no email that the site is back"
[ -z "$(find "$BACKUPS" -name 'site-down*')" ] || wrong "it still thinks that the site is down"
ok "a site that stops answering is reported once, and once more when it is back"

echo STORY_QUEUE_AUTHOR=writer@example.com >> .env
docker compose exec -T app sh -c 'cd /data/media && mkdir -p story-queue/waiting/03 story-queue/posted/01 story-queue/posted/02 && cd story-queue &&
  touch waiting/03/story.txt posted/01/story.txt posted/02/story.txt posted/02/a.jpg posted/02/b.jpg' < /dev/null
report
reports "Prepared stories: stopped halfway" "a story that stopped halfway isn't reported"
docker compose exec -T app rm /data/media/story-queue/posted/02/a.jpg /data/media/story-queue/posted/02/b.jpg < /dev/null
report
if grep "halfway" "$HOME/report"; then wrong "a posted story is reported"; fi
ok "a prepared story that stopped halfway is reported"
