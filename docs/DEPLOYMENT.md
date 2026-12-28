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
| `PORT` | No | Defaults to `8080`. Most hosts set it for you |

## Railway

1. Create a project from this GitHub repo. Railway finds the `Dockerfile` by itself.
2. Add a **MySQL** database to the project.
3. In the app's variables, connect the two:
   ```
   DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?allowPublicKeyRetrieval=true
   DB_USERNAME=${{MySQL.MYSQLUSER}}
   DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}
   ```
4. Add the other settings from the table.
5. Attach a **volume** to the app at `/app/uploads`. The image doesn't run as root, so if uploads fail with "permission denied", check Railway's [volume documentation](https://docs.railway.com/reference/volumes) on non-root images.
6. Set the health check path to `/actuator/health`.
7. Generate a public domain under **Networking**.
8. Add demo products: `ADMIN_PASSWORD=<yours> python3 scripts/seed_demo.py https://<your-domain>`

## Razorpay

1. In **test mode**, create API keys and set them as above.
2. Recommended: add a webhook for `https://<your-domain>/api/payment/webhook` with the event **payment.captured**.
   Without it, an unreported payment is still found, but takes up to about 8 minutes.
3. Leave automatic capture on. It is Razorpay's default, and orders count on it.
4. Buy something with a [test card](https://razorpay.com/docs/payments/payments/test-card-details/), then cancel the order and check that the refund appears in the dashboard.

## Before real customers

- Take database backups and practise restoring one.
- Set up email, or nobody can reset a password.
- Search the logs for `Refund for payment attempt`, which marks refunds waiting to be retried.
- Run only one copy of the app. See [Known limits](../README.md#-known-limits).
