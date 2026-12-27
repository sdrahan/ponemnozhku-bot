#!/usr/bin/env bash
# Dumps the bot's database and keeps two weeks of dumps. Run by ponemnozhku-backup.service.
set -euo pipefail

DIR=/var/lib/ponemnozhku-bot
FILE="$DIR/ponemnozhku-$(date +%Y-%m-%d-%H%M%S).sql.gz"

# The dump gets its final name only once it is complete.
MYSQL_PWD="$DB_PASSWORD" mysqldump --user="$DB_USERNAME" --host=127.0.0.1 \
  --single-transaction --no-tablespaces ponemnozhku | gzip > "$FILE.part"
mv "$FILE.part" "$FILE"

find "$DIR" -name 'ponemnozhku-*.sql.gz' -mtime +14 -delete
find "$DIR" -name 'ponemnozhku-*.part' -mtime +1 -delete
echo "Saved $FILE ($(stat -c %s "$FILE") bytes)"
