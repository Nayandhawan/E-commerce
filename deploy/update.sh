#!/usr/bin/env bash
# Installs the newest version. Backs up first, and goes back if the new one doesn't start.
# With --if-new, it does nothing unless there is a new version. The server runs that every 5 minutes.
set -euo pipefail
cd "$(dirname "$0")"
image=ghcr.io/nayandhawan/e-commerce/shopkart:latest

exec 9> .update.lock
flock -n 9 || { echo "Another update is running." >&2; exit 1; }

old="$(sudo docker inspect --format '{{.Image}}' "$(sudo docker compose ps -q app)")"
if [ "${1:-}" = --if-new ]; then
  sudo docker compose pull -q app 2>/dev/null
  new="$(sudo docker image inspect --format '{{.Id}}' "$image")"
  [ "$new" != "$old" ] || exit 0
  if [ "$new" = "$(cat .failed-version 2>/dev/null)" ]; then
    # This one didn't start last time, so wait for the next
    sudo docker tag "$old" "$image"
    exit 0
  fi
  echo "$(date -u +%FT%TZ) installing a new version"
else
  sudo docker compose pull -q
  new="$(sudo docker image inspect --format '{{.Id}}' "$image")"
fi

./backup.sh
if sudo docker compose up -d --wait --wait-timeout 420; then
  rm -f .failed-version
  sudo docker image prune -f >/dev/null
  echo "The newest version is running."
else
  sudo docker compose logs --tail 40 app
  echo "The new version didn't start, so the old one is coming back..." >&2
  echo "$new" > .failed-version
  sudo docker tag "$old" "$image"
  sudo docker compose up -d --wait --wait-timeout 420
  echo "The old version is running again." >&2
  exit 1
fi
