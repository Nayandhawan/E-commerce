#!/usr/bin/env bash
# Turns a new Ubuntu server into a running shop. Safe to run again.
# Usage: ./setup.sh <admin email> [domain]
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env ] && [ $# -lt 1 ]; then
  echo "Usage: ./setup.sh <admin email> [domain]" >&2
  exit 1
fi

# 1 GB of memory is tight, so give it room for short peaks
if [ ! -f /swapfile ]; then
  echo "Adding 2 GB of swap..."
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile >/dev/null
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

if ! command -v docker >/dev/null; then
  echo "Installing Docker..."
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq docker.io docker-compose-v2 >/dev/null
  sudo usermod -aG docker "$USER"
fi

if [ ! -f .env ]; then
  echo "Creating .env with new random passwords..."
  # sslip.io is a free service that points this name at the IP address in it
  domain="${2:-$(curl -4fsS https://checkip.amazonaws.com | tr . -).sslip.io}"
  (
    umask 077
    cat > .env <<EOF
DOMAIN='$domain'
DB_PASSWORD='$(openssl rand -hex 24)'
DB_ROOT_PASSWORD='$(openssl rand -hex 24)'
JWT_SECRET='$(openssl rand -hex 64)'
ADMIN_EMAIL='$1'
ADMIN_PASSWORD='$(openssl rand -hex 12)'
RAZORPAY_KEY_ID=''
RAZORPAY_KEY_SECRET=''
RAZORPAY_WEBHOOK_SECRET='$(openssl rand -hex 24)'
MAIL_USERNAME=''
MAIL_PASSWORD=''
EOF
  )
fi

echo "Starting the shop..."
sudo docker compose pull -q
sudo docker compose up -d --wait --wait-timeout 420

# Back up every night at 02:30 server time, and look for a new version every 5 minutes
sudo tee /etc/cron.d/shopkart >/dev/null <<EOF
30 2 * * * $USER cd $PWD && ./backup.sh >> backup.log 2>&1
*/5 * * * * $USER cd $PWD && ./update.sh --if-new >> update.log 2>&1
EOF
sudo rm -f /etc/cron.d/shopkart-backup

. ./.env
echo
echo "The shop is running at https://$DOMAIN"
echo "Admin login: $ADMIN_EMAIL. To see its first password: grep ADMIN_PASSWORD .env"
echo "Next: ./configure.sh to add Razorpay and email"
