#!/usr/bin/env bash
# Installs the newest version. Backs up first, and goes back if the new one doesn't start.
set -euo pipefail
cd "$(dirname "$0")"
image=ghcr.io/nayandhawan/e-commerce/shopkart:latest

./backup.sh
old="$(sudo docker inspect --format '{{.Image}}' "$(sudo docker compose ps -q app)")"
sudo docker compose pull -q
if sudo docker compose up -d --wait --wait-timeout 420; then
  sudo docker image prune -f >/dev/null
  echo "The newest version is running."
else
  sudo docker compose logs --tail 40 app
  echo "The new version didn't start, so the old one is coming back..." >&2
  sudo docker tag "$old" "$image"
  sudo docker compose up -d --wait --wait-timeout 420
  echo "The old version is running again." >&2
  exit 1
fi
