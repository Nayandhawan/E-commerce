<div align="center">

# 🛒 ShopKart

**A full-stack online store with real payment, refund and stock handling.**

### [Visit the live shop: getshopkart.com](https://getshopkart.com)

Payments run in Razorpay test mode, so no real money moves. Pay with the test card `4100 2800 0000 1007`, any future date, any CVV and any 4 to 10 digit OTP.

[![CI](https://github.com/Nayandhawan/E-commerce/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Nayandhawan/E-commerce/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Nayandhawan/E-commerce)](https://github.com/Nayandhawan/E-commerce/releases/latest)
![Java 17](https://img.shields.io/badge/Java-17-e76f00)
![Spring Boot 3.3](https://img.shields.io/badge/Spring_Boot-3.3-6db33f)
![Angular 18](https://img.shields.io/badge/Angular-18-dd0031)
![MySQL 8](https://img.shields.io/badge/MySQL-8-4479a1)
[![MIT](https://img.shields.io/badge/licence-MIT-blue)](LICENSE)

[Quick start](#-quick-start) · [How payment works](#-how-payment-works) · [Architecture](docs/ARCHITECTURE.md) · [Deploy](docs/DEPLOYMENT.md) · [Changelog](CHANGELOG.md)

<img src="docs/screenshots/store.png" alt="ShopKart store front with categories, deals and products" width="850">

</div>

## ✨ What it does

| Customers | Admins |
|---|---|
| Search, filter, sort and compare products | Manage products, photos, sizes, colours and stock |
| Fill a cart before signing in, then keep it in the account | Create coupons for chosen products or categories |
| Pay with Razorpay, using coupons with minimum spend and caps | Ship and deliver orders, approve or reject returns |
| Wishlist, saved addresses, order tracking and invoices | See sales charts and export Excel reports |
| Cancel or return, with an automatic refund | View customers and what they have spent |
| Review delivered products, get back-in-stock alerts | Answer common product questions |

<table>
<tr>
<td width="50%"><img src="docs/screenshots/cart.png" alt="Cart with a coupon applied"><p align="center">Cart and coupons</p></td>
<td width="50%"><img src="docs/screenshots/checkout.png" alt="Checkout form"><p align="center">Checkout</p></td>
</tr>
<tr>
<td><img src="docs/screenshots/orders.png" alt="Order history with delivery progress"><p align="center">Order history</p></td>
<td><img src="docs/screenshots/admin-analytics.png" alt="Admin sales analytics"><p align="center">Admin analytics</p></td>
</tr>
<tr>
<td colspan="2" align="center"><img src="docs/screenshots/login.png" alt="Sign-in page with the visitor's cart shown as a receipt" width="600"><p align="center">Signing in keeps the cart</p></td>
</tr>
</table>

## 🚀 Quick start

You need [Docker](https://docs.docker.com/get-docker/).

```bash
git clone https://github.com/Nayandhawan/E-commerce.git
cd E-commerce
cp .env.example .env      # then set DB_PASSWORD, JWT_SECRET and ADMIN_PASSWORD
docker compose up --build
```

Open <http://localhost:8080>. To add 48 demo products, run this in a second terminal:

```bash
ADMIN_PASSWORD=<yours> python3 scripts/seed_demo.py
```

Log in as `admin@test.com` to manage the shop, or register to buy something. Paying needs free [Razorpay test keys](https://razorpay.com/docs/payments/dashboard/account-settings/api-keys/) in `.env`.

<details>
<summary><b>Run it without Docker</b></summary>

You need Java 17+, Node 20 and MySQL 8.

```bash
mysql -uroot -p -e "CREATE DATABASE ecom"
cp .env.example .env      # then fill it in
./start.sh                # builds the front end and starts everything on :8080
```

`start.sh` stops whatever is already using port 8080. For live reload, keep it running and start `npm start` in `EcomUI`, which serves the front end on <http://localhost:4200>.

</details>

## 💳 How payment works

Never trusting the browser is the main idea. It can't set the price, and it can't claim to have paid.

```mermaid
sequenceDiagram
    actor C as Customer
    participant S as ShopKart
    participant R as Razorpay
    C->>S: Delivery address
    S->>S: Lock cart, price it, check stock
    S->>R: Create payment order for that exact amount
    C->>R: Pay
    par Whichever arrives first places the order
        R-->>C: Signed proof of payment
        C->>S: Send proof
    and
        R->>S: Signed webhook
    end
    S->>S: Check signature, take stock, place order once
    alt Sold out, or the cart changed
        S->>R: Refund in full, retry until accepted
    end
```

| What could go wrong | What happens |
|---|---|
| Someone edits the price in the browser | The server ignores it and prices the cart itself |
| A fake "I paid" request | The signature check fails and nothing is placed |
| Double click, or browser and webhook together | One order |
| Two people buy the last item | One gets it, the other is refunded |
| The browser closes right after paying | The webhook places the order |
| Neither the browser nor the webhook reports the payment | Every 5 minutes the shop asks Razorpay about unfinished payments |
| Razorpay is down during a refund | The refund is saved and retried every 10 minutes |

Each row has a test in [`PaymentFlowTest`](src/test/java/com/stack/ecom/checkout/PaymentFlowTest.java), with Razorpay's own systems replaced by a stand-in. Payment, recovery and refund were also run by hand against Razorpay's test mode.

## 🧪 Tests

```bash
./mvnw test                                                      # 51 server tests, no database needed
cd EcomUI && npx ng test --watch=false --browsers=ChromeHeadless # 18 front end tests
```

CI also runs the server tests on real MySQL with the real migrations. It then starts the Docker image, fills it with demo data and calls all 77 API endpoints with [`scripts/smoke_test.py`](scripts/smoke_test.py).

## 🗂 Project layout

```
src/main/java/com/stack/ecom/
├── controller/          REST API, split into customer and admin
├── services/checkout/   Pricing, payment, stock and refunds  ← start here
├── services/            Everything else
├── entity/ repository/  Database access
└── filters/ config/     Login tokens and access rules
src/main/resources/db/migration/   Database schema, one file per change
EcomUI/                  Angular front end
deploy/                  Scripts that run the live shop
docs/                    Architecture, deployment, demo data
```

The API is documented at `/swagger-ui.html` while the app is running.

An earlier microservices experiment is kept on the [`archive/microservices`](https://github.com/Nayandhawan/E-commerce/tree/archive/microservices) branch. It is unfinished and shouldn't go online.

## 🧭 Known limits

- Login limits and password reset codes are kept in memory, so run **one** copy of the app.
- Images are stored on disk, so the host needs a persistent volume.
- Refunds are always for the whole order.
- The cart holds one size or colour of each product at a time.

## 📄 Licence

[MIT](LICENSE)
