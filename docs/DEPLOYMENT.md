# Deployment

ShopKart ships as one Docker image. It needs MySQL 8 and a folder that survives restarts.

## Settings

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL` | Yes | `jdbc:mysql://host:3306/database` |
| `DB_USERNAME`, `DB_PASSWORD` | Yes | Database login |
| `JWT_SECRET` | Yes | Signs login tokens. Use `openssl rand -hex 64` |
| `ADMIN_PASSWORD` | First start | Creates the admin account |
| `ADMIN_EMAIL` | No | Defaults to `admin@test.com` |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | To take payments | Use test keys for a demo |
| `RAZORPAY_WEBHOOK_SECRET` | To take payments | The secret you type when adding the webhook |
| `UPLOAD_DIR` | No | Defaults to `/app/uploads` in Docker |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | No | Order and password reset emails |
| `SUPPORT_EMAIL` | No | Receives Contact Support messages. Defaults to `MAIL_USERNAME` |
| `PORT` | No | Defaults to `8080`. Most hosts set it for you |

## AWS Lightsail

The live shop runs on one $7 a month server: 1 GB of memory, Ubuntu 24.04. Three containers run on it, defined in [`deploy/docker-compose.yml`](../deploy/docker-compose.yml): Caddy for HTTPS, the app and MySQL. Only Caddy can be reached from the internet.

### First setup

1. In Lightsail, create an **Ubuntu 24.04** instance with 1 GB of memory.
2. Under **Networking**, attach a static IP and add a firewall rule for **HTTPS (443)**.
3. Copy the scripts over and run the setup, using your own IP and email address:
   ```bash
   scp -i <key> -r deploy ubuntu@<ip>:shopkart
   ssh -i <key> ubuntu@<ip>
   cd shopkart && ./setup.sh you@example.com
   ```
   It adds swap, installs Docker, creates random passwords in `.env`, starts the shop, and schedules nightly backups and automatic updates.
   Without a domain, the shop uses a free [sslip.io](https://sslip.io) address based on its IP.
4. Run `./configure.sh` to add the Razorpay keys, the Gmail app password and, later, your own domain.
5. Read the first admin password with `grep ADMIN_PASSWORD .env`, sign in, then choose your own through **Forgot password** on the login page. That needs email to be set up.
6. Optional demo products, from your own computer. Type the admin password when asked:
   ```bash
   read -rs ADMIN_PASSWORD && export ADMIN_PASSWORD
   ADMIN_EMAIL=you@example.com python3 scripts/seed_demo.py https://<your-domain>
   ```

### Your own domain

1. Where you bought the domain, delete any parking records, then add two **A** records with the server's static IP: one with an empty host, one for `www`.
2. When both names show that IP (`dig +short <your-domain>`), run `./configure.sh` and type the domain without `www`. Press Enter to skip the other questions.
3. Change the webhook address in the Razorpay dashboard to the one it prints.

Caddy gets the HTTPS certificates itself. `www` and the old address then forward to the new one.

### Everyday jobs

Run these on the server, in `~/shopkart`.

| Job | Command |
|---|---|
| Install the newest version now | `./update.sh` |
| See past updates | `cat update.log` |
| Back up now | `./backup.sh` |
| Restore a backup | `./restore.sh backups/<file>.tar.gz` |
| Read the logs | `sudo docker compose logs --tail 100 app` |
| Check memory | `sudo docker stats --no-stream` |

- **Updates** install themselves. Merging to `main` builds a new image in about 3 minutes, and the server looks for one every 5 minutes. It backs up first. If the new version doesn't start, it returns to the old one and doesn't try that version again. The shop is offline for under a minute during an update.
- **To pause updates**, put a `#` in front of the `update.sh` line in `/etc/cron.d/shopkart`.
- **Changes to the scripts in `deploy/`** are not installed this way. Copy the folder over again and run `./setup.sh`, which keeps your settings.
- **Backups** run nightly and the last 14 are kept on the server. They hold customer data, and they disappear with the server, so copy one to your own computer regularly:
  ```bash
  scp -i <key> 'ubuntu@<ip>:shopkart/backups/*.tar.gz' <a private folder>
  ```
- **The AWS free plan** ends after 6 months, or when its credit runs out. AWS then suspends the server, so upgrade before that date.

### Another host

Any host that runs Docker works. Check that it allows outgoing email on port 587: some cheap plans block it.

## Razorpay

1. In **test mode**, create API keys and set them as above.
2. Recommended: add a webhook for `https://<your-domain>/api/payment/webhook` with the event **payment.captured**.
   Without it, an unreported payment is still found, but takes up to about 8 minutes.
3. Leave automatic capture on. It is Razorpay's default, and orders count on it.
4. Buy something with a [test card](https://razorpay.com/docs/payments/payments/test-card-details/), then cancel the order and check that the refund appears in the dashboard.

## Before real customers

- Copy a backup off the server and practise restoring it.
- Set up email, or nobody can reset a password.
- Search the logs for `Refund for payment attempt`, which marks refunds waiting to be retried.
- Run only one copy of the app. See [Known limits](../README.md#-known-limits).
