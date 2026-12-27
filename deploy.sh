#!/usr/bin/env bash
# ./deploy.sh        tests, builds and deploys the bot
# ./deploy.sh setup  prepares the server, or applies changed settings (token, user IDs, services)
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f deploy.local.env ]; then
  echo "deploy.local.env is missing: copy deploy.local.env.example and fill it in." >&2
  exit 1
fi
source deploy.local.env

REMOTE=(ssh -i "$SSH_KEY" -p "$SSH_PORT" "$SSH_USER@$SSH_HOST")

if [ "${1:-}" = setup ]; then
  STAGE="$("${REMOTE[@]}" mktemp -d)"
  COPYFILE_DISABLE=1 tar --no-xattrs -c -C deploy . | "${REMOTE[@]}" "tar -x -C '$STAGE'"
  # Secrets go through standard input, so they never show up in a process list.
  printf '%s\n%s\n' "$(tr -d '\r\n' < "$BOT_TOKEN_FILE")" "$ALLOWED_USER_IDS" \
    | "${REMOTE[@]}" "sudo bash '$STAGE/setup-server.sh'; code=\$?; rm -rf '$STAGE'; exit \$code"
  exit
fi

./mvnw -q -B clean package

"${REMOTE[@]}" 'cat > /tmp/ponemnozhku-bot.jar.new' < target/ponemnozhku-bot-0.0.1-SNAPSHOT.jar
"${REMOTE[@]}" 'bash -s' <<'REMOTE_SCRIPT'
set -euo pipefail
APP=/opt/ponemnozhku-bot
if sudo test -f "$APP/ponemnozhku-bot.jar"; then
  sudo cp -p "$APP/ponemnozhku-bot.jar" "$APP/ponemnozhku-bot.previous.jar"
fi
sudo install -o root -g ponemnozhku -m 0640 /tmp/ponemnozhku-bot.jar.new "$APP/ponemnozhku-bot.jar"
rm /tmp/ponemnozhku-bot.jar.new
SINCE="$(date '+%Y-%m-%d %H:%M:%S')"
sudo systemctl restart ponemnozhku-bot
for _ in $(seq 60); do
  if sudo journalctl -u ponemnozhku-bot --since "$SINCE" --no-pager | grep 'Connected to Telegram'; then
    exit 0
  fi
  sleep 1
done
echo "The bot did not connect within a minute. Its log:" >&2
sudo journalctl -u ponemnozhku-bot --since "$SINCE" --no-pager | tail -40 >&2
echo "The version before is in $APP/ponemnozhku-bot.previous.jar" >&2
exit 1
REMOTE_SCRIPT
