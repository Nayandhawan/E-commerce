#!/usr/bin/env python3
"""Call every API endpoint of a running ShopKart as a visitor, two customers and an admin.

Usage: ADMIN_PASSWORD=... python3 scripts/smoke_test.py [http://localhost:8080]
It creates test data, so use a throwaway database. Seed it with seed_demo.py first.
Orders need a real payment, so paid orders are covered by PaymentFlowTest instead.
"""
import json
import os
import re
import struct
import sys
import time
import urllib.error
import urllib.request
import uuid
import zlib
from pathlib import Path

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")
ROOT = Path(__file__).resolve().parent.parent
failures, called = [], set()


cookies = {}  # filled from the latest answer that set one


def call(expected, method, path, body=None, token=None, form=None, cookie=None):
    headers, data = {}, None
    if form is not None:
        boundary, parts = uuid.uuid4().hex, []
        for name, value in form.items():
            if isinstance(value, bytes):
                parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"; filename="a.png"\r\n'
                             f"Content-Type: image/png\r\n\r\n".encode() + value + b"\r\n")
            else:
                parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
        data = b"".join(parts) + f"--{boundary}--\r\n".encode()
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
    elif body is not None:
        data, headers["Content-Type"] = json.dumps(body).encode(), "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if cookie is not None:
        headers["Cookie"] = f"shopkart_refresh={cookie}"
    try:
        with urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers, method=method)) as r:
            status, raw, sent = r.status, r.read(), r.headers.get("Set-Cookie", "")
    except urllib.error.HTTPError as e:
        status, raw, sent = e.code, e.read(), ""
    if sent.startswith("shopkart_refresh="):
        cookies["refresh"] = sent.split(";")[0].split("=", 1)[1]
    called.add((method, path.split("?")[0]))
    if status != expected:
        failures.append(f"{method} {path}: expected {expected}, got {status} {raw[:150]!r}")
    try:
        return json.loads(raw)
    except ValueError:
        return raw


def check(what, ok):
    if not ok:
        failures.append(what)


def png():
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"\0\xff\0\0")) + chunk(b"IEND", b""))


def customer():
    email = f"smoke-{uuid.uuid4().hex}@example.com"
    call(201, "POST", "/api/auth/signup", {"name": "Smoke Test", "email": email, "password": "password1"})
    call(409, "POST", "/api/auth/signup", {"name": "Smoke Test", "email": email.upper(), "password": "password1"})
    login = call(200, "POST", "/api/auth/login", {"username": email, "password": "password1"})
    return login["userId"], login["token"], email


# ── Visitors ────────────────────────────────────────────────────────────────
for page in ("/", "/login", "/signup", "/order", "/customer/cart", "/help/contact", "/admin/orders", "/no-such-page"):
    check(f"{page} serves the app", b"app-root" in bytes(call(200, "GET", page)))
call(200, "GET", "/v3/api-docs")
call(200, "GET", "/actuator/health")
call(401, "GET", "/actuator/metrics")
for private in ("/api/customer/cart/1", "/api/admin/orders", "/api/customer/coupons"):
    call(401, "GET", private)
call(401, "POST", "/api/customer/cart/merge", [])
call(401, "POST", "/api/auth/refresh")
call(401, "POST", "/api/auth/logout-all")
call(204, "POST", "/api/auth/logout")
call(400, "POST", "/api/auth/signup", {"name": "A", "email": "nope", "password": "x"})
call(401, "POST", "/api/auth/login", {"username": "nobody@example.com", "password": "wrong-password"})
call(400, "POST", "/api/auth/login", {})
call(200, "POST", "/api/auth/forgot-password?email=nobody@example.com")
call(400, "POST", "/api/auth/verify-otp?email=nobody@example.com&otp=000000")
call(400, "POST", "/api/auth/reset-password", {"email": "nobody@example.com", "otp": "000000", "newPassword": "password1"})
call(400, "POST", "/api/contact", {"name": "A", "email": "nope", "message": "Hello"})
# The test server has no email account, so the shop must say that nothing was sent
call(503, "POST", "/api/contact", {"name": "A", "email": "a@example.com", "message": "Hello"})
call(404, "GET", f"/api/customer/cart/track/{uuid.uuid4()}")
call(400, "GET", "/api/customer/cart/track/not-an-id")
call(404, "GET", "/api/images/products/missing.png")
call(401, "POST", "/api/payment/webhook", {"event": "payment.captured"})

# ── Admin: catalogue ────────────────────────────────────────────────────────
admin = call(200, "POST", "/api/auth/login", {"username": os.environ.get("ADMIN_EMAIL", "admin@test.com"),
                                              "password": os.environ["ADMIN_PASSWORD"]})["token"]
name = f"Smoke {uuid.uuid4().hex[:8]}"
category = call(201, "POST", "/api/admin/categories", {"name": name, "description": "d"}, admin)["id"]
call(400, "POST", "/api/admin/categories", {"name": " "}, admin)
call(200, "PUT", f"/api/admin/categories/{category}", {"name": name, "description": "changed"}, admin)
check("category is listed", any(c["id"] == category for c in call(200, "GET", "/api/admin/categories", token=admin)))
fields = {"name": name, "description": "A lamp", "price": "500", "stockQuantity": "3", "categoryId": str(category)}
product = call(201, "POST", "/api/admin/products", token=admin, form={**fields, "img": png()})
pid = product["id"]
call(400, "POST", "/api/admin/products", token=admin, form=fields)
call(400, "POST", "/api/admin/products", token=admin, form={**fields, "price": "-1", "img": png()})
check("image is served", bytes(call(200, "GET", product["imgUrl"])) == png())
call(200, "GET", "/api/admin/products", token=admin)
check("product is found by name", len(call(200, "GET", f"/api/admin/products/search?name={name.replace(' ', '%20')}", token=admin)) == 1)
call(200, "GET", f"/api/admin/products/{pid}", token=admin)
call(404, "GET", "/api/admin/products/999999", token=admin)
call(200, "PUT", f"/api/admin/products/{pid}", token=admin, form={**fields, "description": "A brighter lamp"})
call(200, "PATCH", f"/api/admin/products/{pid}/stock", {"stockQuantity": 2}, admin)
call(400, "PATCH", f"/api/admin/products/{pid}/stock", {"stockQuantity": -2}, admin)
image = call(201, "POST", f"/api/admin/products/{pid}/images", token=admin, form={"file": png()})[0]["id"]
call(200, "GET", f"/api/admin/products/{pid}/images", token=admin)
call(204, "DELETE", f"/api/admin/products/{pid}/images/{image}", token=admin)
call(201, "POST", "/api/admin/faq", {"productId": pid, "question": "Bright?", "answer": "Yes"}, admin)
sized = call(201, "POST", "/api/admin/products", token=admin, form={**fields, "name": name + " shirt", "img": png()})["id"]
size = call(201, "POST", f"/api/admin/products/{sized}/variants", {"size": "L", "colour": "Red", "stockQuantity": 1}, admin)["id"]
spare = call(201, "POST", f"/api/admin/products/{sized}/variants", {"size": "S", "stockQuantity": 1}, admin)["id"]
check("both options are listed", len(call(200, "GET", f"/api/admin/products/{sized}/variants", token=admin)) == 2)
call(204, "DELETE", f"/api/admin/variants/{spare}", token=admin)

# ── Admin: coupons and reports ──────────────────────────────────────────────
code = uuid.uuid4().hex[:10].upper()
year = time.gmtime().tm_year + 1
coupon = {"name": "Smoke", "code": code, "discount": 10, "couponType": "PERCENTAGE", "minOrderAmount": 900,
          "expirationDate": f"{year}-01-15", "applicableCategoryIds": [category]}
coupon_id = call(200, "POST", "/api/admin/coupons", coupon, admin)["id"]
call(400, "POST", "/api/admin/coupons", coupon, admin)
call(400, "POST", "/api/admin/coupons", {**coupon, "code": code + "X", "discount": 100}, admin)
call(200, "PUT", f"/api/admin/coupons/{coupon_id}", {**coupon, "discount": 20}, admin)
check("coupon is listed", any(c["code"] == code for c in call(200, "GET", "/api/admin/coupons", token=admin)))
check("coupon is found by month", any(c["code"] == code for c in call(200, "GET", f"/api/admin/coupons?month=1&year={year}", token=admin)))
call(200, "GET", "/api/admin/orders", token=admin)
call(200, "GET", "/api/admin/orders/analytics", token=admin)
call(200, "GET", "/api/admin/customers", token=admin)
call(200, "GET", f"/api/admin/sales-chart?fromYear={year - 3}&toYear={year - 1}", token=admin)
for query in ("type=YEARLY", "type=MONTHLY&month=1", "type=QUARTERLY&quarter=4"):
    check("report is an Excel file", bytes(call(200, "GET", f"/api/admin/sales-report?year={year - 1}&{query}", token=admin))[:2] == b"PK")
call(400, "GET", f"/api/admin/sales-report?year={year}&type=MONTHLY", token=admin)
call(400, "PATCH", "/api/admin/orders/999999/Shipped", {}, admin)
call(400, "PATCH", "/api/admin/orders/999999/return?action=approve", {}, admin)
call(200, "POST", "/api/admin/migrate-images", {}, admin)

# ── Customer: browsing ──────────────────────────────────────────────────────
old_user, old_token, _ = customer()
renewed = call(200, "POST", "/api/auth/refresh", cookie=cookies["refresh"])["token"]
call(200, "GET", f"/api/customer/profile/{old_user}", token=renewed)
call(204, "POST", "/api/auth/logout", cookie=cookies["refresh"])
call(401, "GET", f"/api/customer/profile/{old_user}", token=renewed)
old_user, old_token, _ = customer()
call(204, "POST", "/api/auth/logout-all", token=old_token)
call(401, "GET", f"/api/customer/profile/{old_user}", token=old_token)
uid, token, email = customer()
other, other_token, _ = customer()
call(403, "GET", "/api/admin/orders", token=token)
check("visitors see the products", len(call(200, "GET", "/api/customer/products")) >= 2)
check("search works", len(call(200, "GET", f"/api/customer/products/search?name={name.replace(' ', '%20')}", token=token)) == 2)
detail = call(200, "GET", f"/api/customer/products/{pid}")
check("question and answer are shown", detail["faqDtoList"][0]["answer"] == "Yes")
call(404, "GET", "/api/customer/products/999999", token=token)
check("related product is shown", len(call(200, "GET", f"/api/customer/products/{pid}/related?category={name.replace(' ', '%20')}", token=token)) == 1)
call(200, "GET", f"/api/customer/products/{pid}/images", token=token)
check("coupon is offered", any(c["code"] == code for c in call(200, "GET", "/api/customer/coupons", token=token)))

# ── Customer: cart and coupon ───────────────────────────────────────────────
line = {"productId": pid}
call(201, "POST", "/api/customer/cart", line, token)
call(409, "POST", "/api/customer/cart", line, token)
call(404, "POST", "/api/customer/cart", {"productId": 999999}, token)
call(400, "POST", "/api/customer/cart", {"productId": sized}, token)
check("a visitor's cart moves over once", call(200, "POST", "/api/customer/cart/merge", [{"productId": pid, "quantity": 1}], token) == [])
check("an unsold item is reported", len(call(200, "POST", "/api/customer/cart/merge", [{"productId": 999999, "quantity": 1}], token)) == 1)
call(201, "POST", "/api/customer/cart", {"productId": sized, "variantId": size}, token)
call(200, "DELETE", f"/api/customer/cart/{uid}/{sized}", token=token)
call(400, "POST", f"/api/customer/cart/{uid}/coupon?code={code}", token=token)
call(200, "PUT", "/api/customer/cart/increase", line, token)
call(400, "PUT", "/api/customer/cart/increase", line, token)
call(200, "POST", f"/api/customer/cart/{uid}/coupon?code={code}", token=token)
check("20% off 1000 is 800", call(200, "GET", f"/api/customer/cart/{uid}", token=token)["amount"] == 800)
call(200, "DELETE", "/api/customer/cart/coupon", token=token)
call(200, "PUT", "/api/customer/cart/decrease", line, token)
check("cart is back to 500", call(200, "GET", f"/api/customer/cart/{uid}", token=token)["amount"] == 500)
call(400, "POST", "/api/payment/create-order", {"street": ""}, token)
call(400, "POST", "/api/customer/cart/place-order", {"razorpayOrderId": "o", "razorpayPaymentId": "p", "razorpaySignature": "s"}, token)
check("nothing was ordered", call(200, "GET", f"/api/customer/cart/{uid}/orders", token=token) == [])
call(404, "GET", "/api/customer/cart/order/999999", token=token)
call(404, "PATCH", f"/api/customer/cart/order/999999/cancel?userId={uid}", {}, token)
call(404, "PATCH", f"/api/customer/cart/order/999999/return?userId={uid}&reason=x", {}, token)
call(400, "POST", "/api/customer/reviews", token=token, form={"productId": str(pid), "rating": "5", "description": "Good"})

# ── Customer: wishlist, addresses, profile, alerts ──────────────────────────
call(201, "POST", f"/api/customer/wishlist/{uid}/{pid}", {}, token)
call(409, "POST", f"/api/customer/wishlist/{uid}/{pid}", {}, token)
check("wishlist has one product", len(call(200, "GET", f"/api/customer/wishlist/{uid}", token=token)) == 1)
call(204, "DELETE", f"/api/customer/wishlist/{uid}/{pid}", token=token)
address = {"label": "Home", "street": "1 Road", "city": "Pune", "state": "MH", "zipCode": "411001", "country": "India"}
home = call(201, "POST", f"/api/customer/addresses/{uid}", address, token)["id"]
work = call(201, "POST", f"/api/customer/addresses/{uid}", {**address, "label": "Work"}, token)["id"]
call(200, "PATCH", f"/api/customer/addresses/{uid}/{work}/default", {}, token)
call(204, "DELETE", f"/api/customer/addresses/{uid}/{work}", token=token)
left = call(200, "GET", f"/api/customer/addresses/{uid}", token=token)
check("remaining address becomes the default", len(left) == 1 and left[0]["id"] == home and left[0]["isDefault"])
call(404, "DELETE", f"/api/customer/addresses/{other}/{home}", token=other_token)
check("profile is updated", call(200, "PUT", f"/api/customer/profile/{uid}", {"phone": "123", "city": "Pune"}, token)["city"] == "Pune")
call(400, "PUT", f"/api/customer/profile/{other}", {"email": email}, other_token)
call(200, "GET", f"/api/customer/profile/{uid}", token=token)
call(200, "PATCH", f"/api/admin/products/{pid}/stock", {"stockQuantity": 0}, admin)
call(201, "POST", f"/api/customer/products/{pid}/notify/{uid}", {}, token)
check("alert is on", call(200, "GET", f"/api/customer/products/{pid}/notify/{uid}", token=token)["subscribed"])
call(204, "DELETE", f"/api/customer/products/{pid}/notify/{uid}", token=token)
call(201, "POST", f"/api/customer/products/{pid}/notify/{uid}", {}, token)
call(200, "PATCH", f"/api/admin/products/{pid}/stock", {"stockQuantity": 5}, admin)
check("back-in-stock message arrived", call(200, "GET", f"/api/customer/notifications/{uid}/unread-count", token=token)["count"] == 1)
check("message names the product", name in call(200, "GET", f"/api/customer/notifications/{uid}", token=token)[0]["message"])
call(200, "PATCH", f"/api/customer/notifications/{uid}/read-all", {}, token)
check("messages are read", call(200, "GET", f"/api/customer/notifications/{uid}/unread-count", token=token)["count"] == 0)

# ── One customer cannot touch another's data ────────────────────────────────
for method, path in (("GET", f"cart/{uid}"), ("GET", f"cart/{uid}/orders"), ("POST", f"cart/{uid}/coupon?code={code}"),
                     ("DELETE", f"cart/{uid}/{pid}"), ("GET", f"wishlist/{uid}"), ("POST", f"wishlist/{uid}/{pid}"),
                     ("DELETE", f"wishlist/{uid}/{pid}"), ("GET", f"addresses/{uid}"), ("DELETE", f"addresses/{uid}/{home}"),
                     ("GET", f"profile/{uid}"), ("GET", f"notifications/{uid}"), ("PATCH", f"notifications/{uid}/read-all"),
                     ("GET", f"notifications/{uid}/unread-count"), ("GET", f"products/{pid}/notify/{uid}"),
                     ("POST", f"products/{pid}/notify/{uid}"), ("DELETE", f"products/{pid}/notify/{uid}"),
                     ("PATCH", f"addresses/{uid}/{home}/default"), ("PATCH", f"cart/order/1/cancel?userId={uid}"),
                     ("PATCH", f"cart/order/1/return?userId={uid}&reason=x")):
    call(403, method, "/api/customer/" + path, token=other_token)
call(403, "PUT", f"/api/customer/profile/{uid}", {"name": "Hacked"}, other_token)

# ── Clean up through the API, which also tests deleting ─────────────────────
call(400, "DELETE", f"/api/admin/categories/{category}", token=admin)
call(204, "DELETE", f"/api/admin/coupons/{coupon_id}", token=admin)
call(204, "DELETE", f"/api/admin/products/{pid}", token=admin)
call(204, "DELETE", f"/api/admin/products/{sized}", token=admin)
call(204, "DELETE", f"/api/admin/categories/{category}", token=admin)
check("deleting a product empties it from carts", not call(200, "GET", f"/api/customer/cart/{uid}", token=token).get("amount"))

# ── Was any endpoint missed? ────────────────────────────────────────────────
patterns = [(m.upper(), re.compile("^" + re.sub(r"\{[^}]+\}", "[^/]+", p) + "$"), p)
            for p, methods in call(200, "GET", "/v3/api-docs")["paths"].items() for m in methods if p.startswith("/api/")]
missed = [f"{m} {p}" for m, pattern, p in patterns if not any(m == cm and pattern.match(cp) for cm, cp in called)]
check(f"endpoints never called: {missed}", not missed)

print(f"{len(patterns) - len(missed)} of {len(patterns)} API endpoints called.")
if failures:
    sys.exit("FAILED\n  " + "\n  ".join(failures))
print("All passed.")
