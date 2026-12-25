#!/bin/bash
# Caddy's log doesn't say who made a request that failed, and leaves out the secrets of links from emails.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
start_server

caddy_log() { docker compose logs --no-log-prefix --no-color caddy 2>&1; }

# Visitors who leave in the middle of a big file. What the error says depends on the moment, so a few of them.
docker compose exec -T app sh -c 'head -c 30000000 /dev/urandom > /www/big' < /dev/null
for _ in 1 2 3 4 5; do
  curl -sk --http1.1 -A secret-browser --limit-rate 10k -m 3 -o /dev/null "https://localhost/big?token=secret-link" || true
done
# What scanners ask for, which Caddy may log among its messages about certificates.
curl -s -A secret-browser -m 10 -o /dev/null "http://localhost/.well-known/acme-challenge/x?token=secret-link" || true
# And a request while the app is down: after 45 seconds Caddy gives up.
docker compose stop app > /dev/null 2>&1
curl -sk -A secret-browser -m 60 -o /dev/null "https://localhost/reset?token=secret-link" || true

log=$(caddy_log)
failed() { tail -20 <<< "$log"; wrong "$*"; }
[[ "$log" == *'"uri":"/reset?..."'* ]] || failed "the failed request isn't in the log"
[[ "$log" == *'"uri":"/big?..."'* ]] || failed "the visitors who left aren't in the log"
[[ "$log" == *'->(address)'* ]] || failed "no error had an address, so this test shows nothing about them"
ok "requests that failed are in the log"

for secret in secret-browser secret-link client_ip X-Forwarded-For remote_addr user_agent '"remote_ip"'; do
  [[ "$log" != *"$secret"* ]] || failed "the log has $secret"
done
if grep -E -- '->(\[|[0-9])' <<< "$log"; then wrong "an error has the visitor's address"; fi
ok "the log doesn't say who made them"
