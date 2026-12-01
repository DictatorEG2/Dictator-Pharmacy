#!/usr/bin/env python3
"""Smoke-test Al-Saeed Pharmacies' public WooCommerce Store API image fallback."""
import json
import urllib.parse
import urllib.request

QUERY = "PANADOL JOINT 24TAB"
ENDPOINT = "https://elsaeedpharmacyeg.com/wp-json/wc/store/v1/products?"
url = ENDPOINT + urllib.parse.urlencode({"search": "Panadol Joint", "per_page": 24})
request = urllib.request.Request(
    url,
    headers={
        "Accept": "application/json",
        "User-Agent": "DictatorPharmacy/0.4.3 (package photo validation)",
    },
)
with urllib.request.urlopen(request, timeout=20) as response:
    if response.status != 200:
        raise SystemExit(f"Al-Saeed Store API returned HTTP {response.status}")
    products = json.loads(response.read().decode("utf-8"))

if not isinstance(products, list):
    raise SystemExit("Al-Saeed Store API did not return a product list")

matches = []
for product in products:
    title = str(product.get("name", "")).casefold()
    if "panadol" not in title or "joint" not in title or "24" not in title:
        continue
    for image in product.get("images", []):
        if not isinstance(image, dict):
            continue
        image_url = image.get("src") or image.get("thumbnail")
        if isinstance(image_url, str) and image_url.startswith("https://elsaeedpharmacyeg.com/"):
            matches.append((title, image_url))

if not matches:
    raise SystemExit(
        "Al-Saeed Store API smoke test failed: no Panadol Joint 24 product with a pharmacy-hosted package image"
    )

image_url = matches[0][1]
image_request = urllib.request.Request(
    image_url,
    headers={"Accept": "image/*", "User-Agent": "DictatorPharmacy/0.4.3"},
)
with urllib.request.urlopen(image_request, timeout=20) as response:
    content_type = response.headers.get("Content-Type", "").lower()
    image_bytes = response.read(6 * 1024 * 1024 + 1)
    if response.status != 200 or not content_type.startswith("image/"):
        raise SystemExit(f"Al-Saeed package image failed: HTTP {response.status}, {content_type}")
    if len(image_bytes) < 512 or len(image_bytes) > 6 * 1024 * 1024:
        raise SystemExit(f"Al-Saeed package image size is invalid: {len(image_bytes)} bytes")

print(f"Al-Saeed Store API OK: {QUERY}")
print(f"Verified pharmacy-hosted package image: {image_url}")
print(f"Image download OK: {len(image_bytes)} bytes ({content_type})")
