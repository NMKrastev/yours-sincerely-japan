#!/bin/bash
# Caddy's log doesn't say who made a request that failed, and leaves out the secrets of links from emails.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
start_server

caddy_log() { docker compose logs --no-log-prefix --no-color caddy 2>&1; }

# A visitor who leaves in the middle of a big file.
docker compose exec -T app sh -c 'head -c 30000000 /dev/urandom > /www/big' < /dev/null
curl -sk --http1.1 -A secret-browser --limit-rate 10k -m 3 -o /dev/null "https://localhost/big?token=secret-link" || true
# And a request while the app is down: after 30 seconds Caddy gives up.
docker compose stop app > /dev/null 2>&1
curl -sk -A secret-browser -m 60 -o /dev/null "https://localhost/reset?token=secret-link" || true

caddy_log | grep '"uri":"/reset?\.\.\."' > /dev/null || { caddy_log | tail -20; wrong "the failed request isn't in the log"; }
caddy_log | grep '"uri":"/big?\.\.\."' > /dev/null || { caddy_log | tail -20; wrong "the visitor who left isn't in the log"; }
ok "requests that failed are in the log"

requests=$(caddy_log | grep '"request":')
for secret in secret-browser secret-link remote_ip remote_port client_ip X-Forwarded-For; do
  if [[ "$requests" == *"$secret"* ]]; then echo "$requests"; wrong "the log has $secret"; fi
done
if grep -E -- '->(\[|[0-9])' <<< "$requests"; then wrong "an error has the visitor's address"; fi
ok "the log doesn't say who made them"
