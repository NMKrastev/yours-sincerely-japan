#!/bin/bash
# Runs the restore steps exactly as README.md gives them, on a database and pictures that changed after the backup.
# shellcheck source=common.sh
. "$(dirname "$0")/common.sh"
start_server

# shellcheck disable=SC2016
sql() { docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N yours_sincerely_japan' 2> /dev/null <<< "$1"; }
app() { docker compose exec -T app sh -c "$1" < /dev/null; }
# steps <heading>: the commands in the first box under that heading.
steps() { awk -v h="$1" '$0 == h {f=1} f && /^```$/ {exit} f && b {print} f && /^```bash$/ {b=1}' "$REPO/deploy/README.md"; }

# A database of an older version, an uploaded picture and a prepared story.
app 'cd /data/media && mkdir -p articles/2 story-queue/waiting/01-story && echo new > articles/2/original && echo text > story-queue/waiting/01-story/story.txt && echo photo > story-queue/waiting/01-story/photo.jpg'
./backup.sh
mkdir -p "$HOME/restore/database"
gunzip -c "$BACKUPS/yours-sincerely-japan-$(date +%a).sql.gz" > "$HOME/restore/database/database.sql"
docker compose cp app:/data/media "$HOME/restore/media" 2> /dev/null
rm -rf "$HOME/restore/media/backups"

# What happens after the backup: a newer version's table, a changed story, a deleted picture, a posted story.
damage() {
  sql "CREATE TABLE IF NOT EXISTS newer (id INT); UPDATE stories SET title = 'damaged' WHERE id = 1; DELETE FROM stories WHERE id = 2"
  app 'cd /data/media && rm -rf articles/1 && mkdir -p articles/2 story-queue/posted && echo new > articles/2/original \
    && mv story-queue/waiting/01-story story-queue/posted/ && rm story-queue/posted/01-story/photo.jpg'
}
restored() {
  [ "$(sql 'SELECT COUNT(*) FROM stories')" = 200 ] || wrong "stories are missing"
  [ "$(sql "SELECT COUNT(*) FROM stories WHERE title = 'damaged'")" = 0 ] || wrong "the damage is still there"
  [ -z "$(sql "SHOW TABLES LIKE 'newer'")" ] || wrong "a newer table stayed behind"
  app 'cd /data/media && grep -q picture articles/1/original && grep -q new articles/2/original' || wrong "a picture is missing"
  app 'cd /data/media/story-queue && [ -f waiting/01-story/photo.jpg ] && [ ! -e posted/01-story ]' || wrong "the story doesn't wait again"
  site_answers || wrong "the site doesn't answer"
}

# The owner pastes the steps into an ordinary shell, which goes on after a mistake.
steps "#### From the server's own copy" | sed "s/^day=Mon$/day=$(date +%a)/" > "$HOME/own.sh"
grep -q "gunzip" "$HOME/own.sh" || wrong "the steps were not found in README.md"
mv "$BACKUPS/yours-sincerely-japan-$(date +%a).sql.gz" "$HOME/copy.gz"
head -c 2000 "$HOME/copy.gz" > "$BACKUPS/yours-sincerely-japan-$(date +%a).sql.gz"
bash "$HOME/own.sh" > "$HOME/said" 2>&1 || true
restored
mv "$HOME/copy.gz" "$BACKUPS/yours-sincerely-japan-$(date +%a).sql.gz"
ok "a damaged copy changes nothing"

damage
bash "$HOME/own.sh"
sleep 5
restored
ok "the server's own copy"

awk '/^To put the restored copy live:$/ {f=1} f && /^```$/ {exit} f && b {print} f && /^```bash$/ {b=1}' "$REPO/deploy/README.md" > "$HOME/off.sh"
grep -q "restore/media" "$HOME/off.sh" || wrong "the steps were not found in README.md"
mv "$HOME/restore/database" "$HOME/restore/elsewhere"
bash "$HOME/off.sh" > "$HOME/said" 2>&1 || true
restored
mv "$HOME/restore/elsewhere" "$HOME/restore/database"
ok "a missing off-server copy changes nothing"

damage
bash "$HOME/off.sh"
sleep 5
restored
ok "the off-server copy"
