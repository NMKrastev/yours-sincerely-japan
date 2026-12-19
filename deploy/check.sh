#!/bin/bash
# Looks after the server: backups, off-server copies, disk space, memory, HTTPS certificates, the site's health,
# restarts of the site's programs, a waiting server restart, the prepared stories and errors in the app's log.
#
#   ./check.sh          email the site's inbox if something is wrong (cron runs this every morning);
#                       on Mondays also when all is well, so silence never hides a broken check
#   ./check.sh email    the same, but always send the email
#   ./check.sh show     only print the result, send nothing
#
# Uses the email settings of the site, from .env. It can't report that the whole server is down:
# an outside monitoring service does that (see "Monitoring" in README.md).
set -uo pipefail
cd "$(dirname "$0")" || exit 1

BACKUPS="${BACKUPS:-$HOME/backups}"
ENV_FILE="${ENV_FILE:-.env}"
MAX_AGE_HOURS=26
MAX_DISK_PERCENT=85
# Memory still free for programs, and how much of the swap is in use.
MIN_FREE_MEMORY_PERCENT=15
MAX_SWAP_PERCENT=50
MIN_CERTIFICATE_DAYS=14
# Two are posted a day, so this is four days to write more.
MIN_STORIES=8

problems=()
fine=()

setting() {
  local value
  value=$(grep -m1 "^$1=" "$ENV_FILE" | cut -d= -f2-)
  value="${value%$'\r'}"
  # Quotes around a value are not part of it.
  if [[ "$value" =~ ^\"(.*)\"$ ]] || [[ "$value" =~ ^\'(.*)\'$ ]]; then value="${BASH_REMATCH[1]}"; fi
  printf '%s' "$value"
}

# check_age <name> <file or empty>
check_age() {
  local age
  if [ -z "$2" ] || [ ! -f "$2" ]; then problems+=("$1: none found"); return; fi
  age=$(( ($(date +%s) - $(stat -c %Y "$2")) / 3600 ))
  if [ "$age" -gt "$MAX_AGE_HOURS" ]; then
    problems+=("$1: the newest is $age hours old (see ~/backups/backup.log)")
  else
    fine+=("$1: $age hours old")
  fi
}

newest() { ls -t "$BACKUPS"/$1 2>/dev/null | head -1; }

check_everything() {
  local database used domain health

  database=$(newest 'yours-sincerely-japan-*.sql.gz')
  check_age "Database backup" "$database"
  if [ -n "$database" ] && ! gzip -t "$database" 2>/dev/null; then problems+=("Database backup: the file is damaged"); fi
  if [ -n "$database" ] && [ "$(stat -c %s "$database")" -lt 1000 ]; then problems+=("Database backup: the file is almost empty"); fi
  check_age "Picture backup" "$BACKUPS/media-last-success"
  if [ -f .offsite.env ]; then
    check_age "Off-server copy" "$BACKUPS/offsite-last-success"
  else
    problems+=("Off-server copy: not set up (./offsite.sh setup)")
  fi

  used=$(df --output=pcent / | tail -1 | tr -dc '0-9')
  if [ "$used" -gt "$MAX_DISK_PERCENT" ]; then problems+=("Disk: $used% full"); else fine+=("Disk: $used% full"); fi

  check_memory

  domain=$(setting SITE_DOMAIN)
  # www.<domain> has a certificate of its own, renewed separately.
  check_certificate "$domain"
  check_certificate "www.$domain"

  health=$(curl -s -m 20 --retry 2 --retry-all-errors "https://$domain/actuator/health")
  if [[ "$health" == *'"UP"'* ]]; then fine+=("Site and database: running"); else problems+=("Site or database: not answering properly"); fi

  check_restarts
  check_reboot
  check_services
  check_stories
  check_errors
}

# check_certificate <host>
check_certificate() {
  local end days
  end=$(echo | timeout 20 openssl s_client -servername "$1" -connect "$1:443" 2>/dev/null \
    | openssl x509 -noout -enddate 2>/dev/null | cut -d= -f2)
  if [ -z "$end" ]; then
    problems+=("HTTPS certificate of $1: couldn't be read")
    return
  fi
  days=$(( ($(date -d "$end" +%s) - $(date +%s)) / 86400 ))
  if [ "$days" -lt "$MIN_CERTIFICATE_DAYS" ]; then
    problems+=("HTTPS certificate of $1: $days days left; Caddy should have renewed it")
  else
    fine+=("HTTPS certificate of $1: $days days left")
  fi
}

# Memory free for programs right now, and the swap. Much swap in use means the server is short of memory.
check_memory() {
  local total available swap_total swap_free free_percent swap_percent
  read -r total available swap_total swap_free <<< "$(awk '
    /^MemTotal:/ {t=$2} /^MemAvailable:/ {a=$2} /^SwapTotal:/ {st=$2} /^SwapFree:/ {sf=$2}
    END {print t, a, st, sf}' /proc/meminfo)"
  free_percent=$(( available * 100 / total ))
  if [ "$free_percent" -lt "$MIN_FREE_MEMORY_PERCENT" ]; then
    problems+=("Memory: only $free_percent% free")
  else
    fine+=("Memory: $free_percent% free")
  fi
  if [ "$swap_total" -eq 0 ]; then
    problems+=("Swap: none (sudo ./swap.sh adds it)")
    return
  fi
  swap_percent=$(( (swap_total - swap_free) * 100 / swap_total ))
  if [ "$swap_percent" -gt "$MAX_SWAP_PERCENT" ]; then
    problems+=("Swap: $swap_percent% in use, the server is short of memory")
  else
    fine+=("Swap: $swap_percent% in use")
  fi
}

# A program that crashed is restarted by Docker, so the site works again and nothing else shows it. Only restarts in
# the last day are reported, so one crash isn't reported again every morning until the next deploy.
check_restarts() {
  local service container count killed started since notes=()
  since=$(( $(date +%s) - 24 * 3600 ))
  for service in app db caddy; do
    container=$(docker compose ps -q "$service" 2>/dev/null)
    if [ -z "$container" ]; then notes+=("$service isn't running"); continue; fi
    read -r count killed started <<< "$(docker inspect -f '{{.RestartCount}} {{.State.OOMKilled}} {{.State.StartedAt}}' "$container")"
    # Set while it runs when one of its programs (e.g. the app's WebP helper) was stopped for using too much memory.
    if [ "$killed" = true ]; then notes+=("a program in $service ran out of memory"); fi
    if [ "$count" -gt 0 ] && [ "$(date -d "$started" +%s 2>/dev/null || echo 0)" -ge "$since" ]; then
      notes+=("$service restarted by itself (${count} time(s) since the last deploy), last at ${started%%.*} UTC")
    fi
  done
  if [ ${#notes[@]} -gt 0 ]; then
    problems+=("Restarts: $(IFS=';'; echo "${notes[*]}" | sed 's/;/; /g') (see: docker compose logs <name>)")
  else
    fine+=("Restarts: none in the last day")
  fi
}

# Security updates install by themselves, but some (e.g. a new Linux kernel) only work after the server restarts.
check_reboot() {
  local packages
  if [ -f /var/run/reboot-required ]; then
    packages=$(sort -u /var/run/reboot-required.pkgs 2>/dev/null | head -5 | paste -sd, - | sed 's/,/, /g')
    problems+=("Server restart: needed to finish security updates${packages:+ ($packages)}. Restart it outside the story times: sudo reboot")
  else
    fine+=("Server restart: not needed")
  fi
}

# The monthly update of MySQL and Caddy. Before the first one there is nothing to report.
check_services() {
  local days
  local service container
  for service in db caddy; do
    container=$(docker compose ps -q "$service" 2> /dev/null)
    [ -n "$container" ] || continue
    if [ "$(docker inspect -f '{{index .Config.Labels "com.docker.compose.config-hash"}}' "$container")" \
        != "$(docker compose config --hash "$service" 2> /dev/null | cut -d' ' -f2)" ]; then
      problems+=("Changed settings of $service in docker-compose.yml wait. At a quiet time, run ./update-services.sh settings")
    fi
  done
  if [ -f "$BACKUPS/services-failed" ]; then
    problems+=("MySQL and Caddy: $(cut -d' ' -f2- "$BACKUPS/services-failed")")
  fi
  # Nothing is broken, so a few days of this are enough. The update tries again by itself next month.
  if [ -f "$BACKUPS/services-rolled-back" ]; then
    days=$(( ($(date +%s) - $(stat -c %Y "$BACKUPS/services-rolled-back")) / 86400 ))
    if [ "$days" -lt 3 ]; then
      problems+=("MySQL and Caddy: $(cut -d' ' -f2- "$BACKUPS/services-rolled-back"). It tries again on the 1st")
    elif [ "$days" -gt 35 ]; then
      problems+=("MySQL and Caddy: the last update was tried $days days ago (see ~/backups/services.log)")
    else
      fine+=("MySQL and Caddy: the version before still runs, since $days days ago")
    fi
    return
  fi
  [ -f "$BACKUPS/services-last-success" ] || return
  days=$(( ($(date +%s) - $(stat -c %Y "$BACKUPS/services-last-success")) / 86400 ))
  if [ "$days" -gt 35 ]; then problems+=("MySQL and Caddy: last updated $days days ago (see ~/backups/services.log)")
  else fine+=("MySQL and Caddy: updated $days days ago"); fi
}

# Prepared stories still to be posted, and any that couldn't be. Only when the site posts them (STORY_QUEUE_AUTHOR).
check_stories() {
  local counts waiting failed
  [ -n "$(setting STORY_QUEUE_AUTHOR)" ] || return
  counts=$(docker compose exec -T app sh -c 'cd /data/media/story-queue &&
    echo $(ls -d waiting/*/story.txt 2>/dev/null | wc -l) $(ls -d failed/*/ 2>/dev/null | wc -l)' 2>/dev/null </dev/null)
  read -r waiting failed <<< "$counts"
  if [ -z "$waiting" ]; then problems+=("Prepared stories: couldn't be counted"); return; fi
  if [ "$waiting" -eq 0 ]; then problems+=("Prepared stories: none left, nothing will be posted")
  elif [ "$waiting" -le "$MIN_STORIES" ]; then problems+=("Prepared stories: only $waiting left, two are posted a day")
  else fine+=("Prepared stories: $waiting left"); fi
  if [ "$failed" -gt 0 ]; then problems+=("Prepared stories: $failed couldn't be posted (see story-queue/failed)"); fi
}

# Errors in the app's log over the last 24 hours. Docker keeps the log, and a deploy starts a new one,
# so after a deploy it covers only the hours since then.
check_errors() {
  local container started hours span log count newest
  container=$(docker compose ps -q app 2>/dev/null)
  if [ -z "$container" ]; then problems+=("App log: couldn't be read (is the app running?)"); return; fi
  started=$(date -d "$(docker inspect -f '{{.State.StartedAt}}' "$container")" +%s 2>/dev/null || echo 0)
  hours=$(( ($(date +%s) - started) / 3600 ))
  if [ "$hours" -ge 24 ]; then span="in the last 24 hours"
  elif [ "$hours" -ge 1 ]; then span="in the $hours hour(s) since the app restarted"
  else span="since the app restarted, less than an hour ago"; fi

  log=$(docker compose logs --no-color --since 24h app 2>/dev/null | grep -E '^[^|]*\|\s*\S+\s+ERROR ')
  count=$(printf '%s' "$log" | grep -c . )
  if [ "$count" -eq 0 ]; then
    fine+=("App log: no errors $span")
  else
    # The newest one, without the date and the program part, so it fits on a line.
    newest=$(printf '%s\n' "$log" | tail -1 | sed -E 's/^.* ERROR [0-9]+ --- \[[^]]*\] *[^ ]+ *: //' | cut -c1-200)
    problems+=("App log: $count error(s) $span. The newest: $newest (see: docker compose logs --since 24h app | grep ERROR)")
  fi
}

report() {
  if [ ${#problems[@]} -gt 0 ]; then
    echo "Needs attention:"
    printf -- '- %s\n' "${problems[@]}"
    echo
  fi
  if [ ${#fine[@]} -gt 0 ]; then
    echo "Fine:"
    printf -- '- %s\n' "${fine[@]}"
  fi
}

# send <subject>, text on stdin
send() {
  local host port user password from to url escaped text
  host=$(setting EMAIL_HOST); port=$(setting EMAIL_PORT); user=$(setting EMAIL_USERNAME); password=$(setting EMAIL_PASSWORD)
  from=$(setting MAIL_FROM); from="${from:-$user}"
  to=$(setting MAIL_CONTACT_INBOX); to="${to:-$user}"
  if [ -z "$host" ] || [ -z "$user" ] || [ -z "$password" ]; then echo "No email sent: the email settings are missing in .env" >&2; return 1; fi
  # The part after the last slash is the name this server introduces itself with.
  if [ "$port" = 465 ]; then url="smtps://$host:$port"; else url="smtp://$host:$port"; fi

  text=$(mktemp) || return 1
  { printf 'From: "Yours sincerely, Japan server" <%s>\r\nTo: <%s>\r\nSubject: %s\r\nDate: %s\r\n' "$from" "$to" "$1" "$(date -R)"
    printf 'MIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n'
    sed 's/$/\r/'; } > "$text"

  # The password goes through stdin, so it never appears in the list of running commands.
  escaped=$(printf '%s:%s' "$user" "$password" | sed 's/[\\"]/\\&/g')
  printf 'user = "%s"\n' "$escaped" | curl -sS -K - --ssl-reqd --connect-timeout 20 -m 60 --retry 3 --retry-delay 20 \
    --url "$url/$(setting SITE_DOMAIN)" --mail-from "$from" --mail-rcpt "$to" --upload-file "$text"
  local code=$?
  rm -f "$text"
  return $code
}

mode="${1:-}"
case "$mode" in ''|email|show) ;; *) sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;; esac

check_everything
echo "$(date -Is) ${#problems[@]} problem(s)"
report

if [ "$mode" != show ]; then
  if [ ${#problems[@]} -gt 0 ]; then
    report | send "Your server needs attention" || { echo "The email could not be sent" >&2; exit 2; }
  elif [ "$mode" = email ] || [ "$(date +%u)" = 1 ]; then
    report | send "Your server is fine" || { echo "The email could not be sent" >&2; exit 2; }
  fi
fi
[ ${#problems[@]} -eq 0 ]
