#!/usr/bin/env bash
# Prepares the server. Runs as root through "./deploy.sh setup" and can be repeated safely.
# Standard input: the bot token, then the allowed Telegram user IDs, one line each.
set -euo pipefail

SRC="$(cd "$(dirname "$0")" && pwd)"
APP=/opt/ponemnozhku-bot
ENV_FILE=/etc/ponemnozhku-bot.env
read -r TOKEN
read -r USER_IDS

id ponemnozhku >/dev/null 2>&1 || useradd --system --home-dir "$APP" --shell /usr/sbin/nologin ponemnozhku
install -d -o root -g ponemnozhku -m 0750 "$APP"
install -o root -g ponemnozhku -m 0750 "$SRC/backup.sh" "$APP/backup.sh"

# Keep the database password when the setup is repeated.
PASSWORD="$(sed -n 's/^DB_PASSWORD=//p' "$ENV_FILE" 2>/dev/null || true)"
[ -n "$PASSWORD" ] || PASSWORD="$(openssl rand -hex 24)"

mysql <<SQL
CREATE DATABASE IF NOT EXISTS ponemnozhku CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'ponemnozhku'@'localhost' IDENTIFIED BY '$PASSWORD';
ALTER USER 'ponemnozhku'@'localhost' IDENTIFIED BY '$PASSWORD';
GRANT ALL PRIVILEGES ON ponemnozhku.* TO 'ponemnozhku'@'localhost';
SQL

umask 077
cat > "$ENV_FILE" <<ENV
TELEGRAM_BOT_TOKEN=$TOKEN
BOT_ALLOWED_USER_IDS=$USER_IDS
DB_URL=jdbc:mysql://localhost:3306/ponemnozhku
DB_USERNAME=ponemnozhku
DB_PASSWORD=$PASSWORD
ENV

install -m 0644 "$SRC"/ponemnozhku-*.service "$SRC"/ponemnozhku-*.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --quiet ponemnozhku-bot.service
systemctl enable --quiet --now ponemnozhku-backup.timer
if [ -f "$APP/ponemnozhku-bot.jar" ]; then
  systemctl restart ponemnozhku-bot
fi
echo "Server is ready."
