#!/usr/bin/env bash
# Saves the database and uploaded pictures to backups/, keeping the last 14.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
mkdir -p backups
name="backups/shopkart-$(date -u +%Y%m%d-%H%M%S)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

sudo docker compose exec -T mysql sh -c \
  'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysqldump -uroot --single-transaction --no-tablespaces ecom' > "$tmp/database.sql"
# mysqldump writes this line last, so a cut-off copy is never kept
[[ "$(tail -1 "$tmp/database.sql")" == *"Dump completed"* ]]
sudo docker compose exec -T app tar -cf - -C /app/uploads . > "$tmp/uploads.tar"

tar -czf "$name.tmp" -C "$tmp" database.sql uploads.tar
mv "$name.tmp" "$name.tar.gz"
ls -1t backups/shopkart-*.tar.gz | tail -n +15 | xargs -r rm --
echo "$(date -u +%FT%TZ) saved $name.tar.gz ($(du -h "$name.tar.gz" | cut -f1))"
