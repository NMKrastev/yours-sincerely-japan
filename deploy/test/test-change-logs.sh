#!/bin/bash
# MySQL keeps no log of every change.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
start_server

# shellcheck disable=SC2016
in_db() { docker compose exec -T db sh -c "$1" 2> /dev/null; }
# shellcheck disable=SC2016
[ "$(in_db 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "SELECT @@log_bin"')" = 0 ] || wrong "MySQL writes a log of every change"
[ "$(in_db 'ls /var/lib/mysql | grep -c "^binlog" || true')" = 0 ] || wrong "there are change logs"
./backup.sh
ok "no change logs, and backups work without them"
