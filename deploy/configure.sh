#!/usr/bin/env bash
# Asks for the settings only you have, saves them on this server and restarts the shop.
# Press Enter to keep the current value. Secrets don't show while you type.
set -euo pipefail
cd "$(dirname "$0")"

ask() { # ask <setting> <question> [secret]
  local value
  if [ "${3:-}" = secret ]; then
    read -rsp "$2: " value; echo
  else
    read -rp "$2: " value
  fi
  value="${value//[[:space:]]/}"
  [ -n "$value" ] || return 0
  case "$value" in *\'*) echo "Quotes aren't allowed here" >&2; exit 1 ;; esac
  # Rewrite the file without passing the secret to another program
  local line new=""
  while IFS= read -r line; do
    [[ $line == "$1="* ]] && line="$1='$value'"
    new+="$line"$'\n'
  done < .env
  printf '%s' "$new" > .env
}

. ./.env
old_domain="$DOMAIN"

ask RAZORPAY_KEY_ID     "Razorpay key ID (starts with rzp_test_)"
ask RAZORPAY_KEY_SECRET "Razorpay key secret" secret
ask MAIL_USERNAME       "Gmail address that sends the shop's emails"
ask MAIL_PASSWORD       "Gmail app password (not your normal password)" secret
ask DOMAIN              "Domain name without www, once it and www both point to this server"

. ./.env
if [ "$DOMAIN" != "$old_domain" ]; then
  # Links to the old address keep working
  sed -i '/^REDIRECT_DOMAINS=/d' .env
  echo "REDIRECT_DOMAINS='www.$DOMAIN $old_domain'" >> .env
fi

sudo docker compose up -d --wait --wait-timeout 420
. ./.env
echo
echo "Saved. The shop is running at https://$DOMAIN"
case "$RAZORPAY_KEY_ID" in rzp_live_*) echo "WARNING: these are live keys, so customers will pay real money." ;; esac
echo "Razorpay webhook URL: https://$DOMAIN/api/payment/webhook (event: payment.captured)"
echo "To see its secret: grep WEBHOOK .env"
