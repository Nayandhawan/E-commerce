# Architecture

ShopKart is one Spring Boot app. It serves the Angular front end and the API from the same address and stores everything in MySQL.

```mermaid
flowchart LR
    B[Browser<br>Angular 18 + NgRx] -->|JSON + login token| F[Token filter]
    F --> C[Controllers<br>ownership checks]
    C --> S[Services]
    S --> M[(MySQL)]
    S --> I[(Image folder)]
    S -->|create order, refund| R[Razorpay]
    R -->|signed webhook| C
    S -->|optional| E[Email]
```

## An order's life

```mermaid
stateDiagram-v2
    [*] --> PENDING: cart
    PENDING --> PLACED: payment verified
    PLACED --> SHIPPED: admin
    SHIPPED --> DELIVERED: admin
    PLACED --> CANCELLED: customer, refunded and restocked
    DELIVERED --> RETURN_REQUESTED: customer
    RETURN_REQUESTED --> RETURNED: approved, refunded and restocked
    RETURN_REQUESTED --> DELIVERED: rejected
```

A cart is an order in the `PENDING` state. Any other move is refused.

## Main tables

```mermaid
erDiagram
    users ||--o{ orders : places
    orders ||--|{ cart_items : contains
    product ||--o{ cart_items : "sold as"
    category ||--o{ product : groups
    product ||--o{ product_variants : "sizes and colours"
    orders ||--o{ payment_attempts : "paid by"
    coupons |o--o{ orders : discounts
    users ||--o{ user_sessions : "signed in on"
    users ||--o{ review : writes
    product ||--o{ review : receives
```

`payment_attempts` moves from `CREATED` to `PAID`, or to `REFUND_PENDING` and then `REFUNDED`.

## Decisions worth knowing

**Lock the cart first.** Every cart edit, payment and cancellation takes a row lock on the order before doing anything else. That is what makes double clicks and simultaneous webhooks safe. The database runs at `READ COMMITTED`, so whoever waited for the lock sees what the previous request saved.

**Take stock with one statement.** `UPDATE … SET stock = stock - n WHERE stock >= n` succeeds or changes nothing, so two buyers can't both take the last item. Lines are always processed in the same order, which avoids deadlocks.

**Write refunds down before sending them.** A cancellation and its pending refund are saved together. Razorpay is called afterwards and retried on failure. Before each attempt the app asks Razorpay whether the payment was already refunded.

**Work out prices in one place.** `CartPricing` holds every total and coupon rule. Amounts are whole rupees and are converted to paise only for Razorpay.

**Let visitors shop first.** A visitor's cart lives in their browser. Signing in sends only product ids, options and quantities to `/api/customer/cart/merge`, and the server sets the prices and checks the stock. For a product in both carts the larger quantity wins, so repeating the request changes nothing.

**Tie tokens to user ids.** An email address can move to another person. An id can't.

**Keep access tokens short and sessions revocable.** An access token lasts 15 minutes. A refresh cookie renews it for up to 30 days without a visit, and 90 days in total. Page scripts can't read the cookie, and it is replaced every time it is used. If an old one turns up again after more than a minute, someone may have copied it, so that session ends. Each access token names its session, and every request checks that the session still exists. That costs one small query, and in return logging out works at once.

**Let migrations own the schema.** Flyway applies the files in `db/migration`, and Hibernate only checks that they match the code. To change the schema, add a new `V5__…sql` file and never edit an old one.

## Access rules

| Path | Who |
|---|---|
| `/api/auth/**` (except `logout-all`), `/api/images/**`, `/api/customer/cart/track/**` | Everyone |
| `GET /api/customer/products/**`, except stock alerts | Everyone |
| `/api/payment/webhook` | Requests signed by Razorpay |
| `/api/admin/**`, `/actuator/**` (except health) | Admins |
| Every other `/api/**` | Logged-in users, for their own data only |

## Why one app and not microservices

An earlier version split the shop into seven services. It is kept on the `archive/microservices` branch, unfinished. One app won because:

- **Cost.** Seven Java programs need several times the memory of one, and small hosts bill for memory.
- **Correctness.** Placing an order, taking stock and recording a refund happen in one database transaction. Across services, that needs much more code to get right.
- **Size.** One person maintains this shop, so separate deployments would add work without a benefit.

If one part ever needs to grow by itself, payments are the easiest to split off, since they already sit behind `PaymentGateway`.
