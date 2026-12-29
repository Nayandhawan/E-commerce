#!/usr/bin/env python3
"""Fill an empty ShopKart with the demo catalogue in docs/SEED_DATA.md.

Usage: ADMIN_PASSWORD=... python3 scripts/seed_demo.py [http://localhost:8080]
Needs only Python 3. Refuses to run if the shop already has categories.
"""
import json
import os
import re
import sys
import urllib.request
import uuid
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")
TOKEN = None


def call(method, path, body=None, content_type="application/json"):
    data = json.dumps(body).encode() if content_type == "application/json" and body is not None else body
    headers = {"Content-Type": content_type}
    if TOKEN:
        headers["Authorization"] = f"Bearer {TOKEN}"
    with urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers, method=method)) as response:
        return json.loads(response.read() or "null")


def multipart(fields, image):
    boundary = uuid.uuid4().hex
    parts = [f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k, v in fields.items()]
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="img"; filename="{image.name}"\r\n'
                 "Content-Type: image/webp\r\n\r\n".encode() + image.read_bytes() + b"\r\n")
    return b"".join(parts) + f"--{boundary}--\r\n".encode(), f"multipart/form-data; boundary={boundary}"


def slug(name):
    return re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-")


def rows(text):
    for line in text.splitlines():
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if line.startswith("|") and not set(line) <= set("|-: ") and cells[0] not in ("#", "Name"):
            yield cells


login = call("POST", "/api/auth/login", {"username": os.environ.get("ADMIN_EMAIL", "admin@test.com"),
                                         "password": os.environ["ADMIN_PASSWORD"]})
TOKEN = login["token"]
if call("GET", "/api/admin/categories"):
    sys.exit("This shop already has categories, so nothing was added.")

text = (ROOT / "docs/SEED_DATA.md").read_text()
category_text, product_text = text.split("## Products", 1)
categories = {}
for _, name, description in rows(category_text):
    categories[name] = call("POST", "/api/admin/categories", {"name": name, "description": description})["id"]

count = 0
for section in product_text.split("\n### ")[1:]:
    title = section.splitlines()[0].strip()
    if title not in categories:
        continue
    for name, description, price, stock in rows(section):
        body, content_type = multipart({"name": name, "description": description, "price": price, "stockQuantity": stock,
                                        "categoryId": categories[title]}, ROOT / f"docs/demo-images/products/{slug(name)}.webp")
        call("POST", "/api/admin/products", body, content_type)
        count += 1

call("POST", "/api/admin/coupons", {"name": "Welcome offer", "code": "WELCOME10", "discount": 10,
                                    "couponType": "CAPPED_PERCENTAGE", "maxDiscount": 500, "minOrderAmount": 999,
                                    "expirationDate": f"{date.today().year + 1}-12-31"})
print(f"Added {len(categories)} categories, {count} products and coupon WELCOME10.")
