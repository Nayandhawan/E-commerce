#!/usr/bin/env bash
# Replaces the shop's data with a backup. Usage: ./restore.sh backups/<file>.tar.gz
set -euo pipefail
cd "$(dirname "$0")"
file="${1:?Usage: ./restore.sh backups/<file>.tar.gz}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
tar -xzf "$file" -C "$tmp" database.sql uploads.tar

read -rp "This replaces every order, customer and product with $file. Type RESTORE to continue: " answer
[ "$answer" = RESTORE ] || { echo "Nothing changed."; exit 1; }

echo "Saving the current data first..."
./backup.sh
sudo docker compose exec -T app sh -c 'find /app/uploads -mindepth 1 -delete && tar -xf - -C /app/uploads' < "$tmp/uploads.tar"
sudo docker compose stop app
sudo docker compose exec -T mysql sh -c \
  'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot -e "DROP DATABASE ecom; CREATE DATABASE ecom"'
sudo docker compose exec -T mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot ecom' < "$tmp/database.sql"
sudo docker compose up -d --wait --wait-timeout 420
echo "Restored $file"
