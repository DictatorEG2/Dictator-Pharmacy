#!/usr/bin/env python3
"""Smoke-test the anonymous Al-Abdellatif Tarshouby product search and package image API."""
import json
import urllib.request

ENDPOINT = (
    "https://api.alabdellatif-tarshouby.com/api/customer/products/search"
    "?enable_search_side_filters=1"
)
QUERY = "Panadol Joint 24 ER Tablets"
payload = {
    "q": QUERY,
    "search": QUERY,
    "brand_ids": [],
    "sub_categories": [],
    "sub_categories_slugs": [],
    "categories": [],
    "category_id": "",
    "category_slug": "medications",
    "price_from": None,
    "price_to": None,
    "page": 1,
    "page_size": "24",
    "sort": "",
    "attributes_ids": [],
    "vendor_ids": [],
    "options_values_ids": [],
    "group_id": [],
    "group_slugs": [],
    "list_ids": [],
    "list_slugs": [],
    "tags_slugs": [],
    "promotions": False,
    "in_stock": "",
    "disable_count": 1,
    "slug": [],
    "brand_slugs": [],
}
request = urllib.request.Request(
    ENDPOINT,
    data=json.dumps(payload).encode("utf-8"),
    headers={
        "Content-Type": "application/json; charset=utf-8",
        "Accept": "application/json",
        "Origin": "https://alabdellatif-tarshouby.com",
        "Referer": "https://alabdellatif-tarshouby.com/",
        "User-Agent": "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
    },
    method="POST",
)
with urllib.request.urlopen(request, timeout=20) as response:
    if response.status != 200:
        raise SystemExit(f"Tarshouby API returned HTTP {response.status}")
    result = json.loads(response.read().decode("utf-8"))

products = result.get("data", {}).get("products", [])
matches = []
for product in products:
    name = product.get("name_en") or product.get("name") or ""
    if name.casefold() == QUERY.casefold():
        candidates = [product.get("image", "")]
        candidates.extend(
            image.get("url", "")
            for image in product.get("images", [])
            if isinstance(image, dict)
        )
        for variant in product.get("product_variants", []):
            if isinstance(variant, dict):
                candidates.append(variant.get("image", ""))
                candidates.extend(
                    image.get("url", "")
                    for image in variant.get("images", [])
                    if isinstance(image, dict)
                )
        matches.extend(
            url for url in candidates
            if isinstance(url, str)
            and url.startswith("https://cdn.supercommerce.io/tarshouby/uploads/")
        )

if not matches:
    raise SystemExit(
        "Tarshouby API smoke test failed: exact Panadol Joint result or its pharmacy CDN image was not returned. "
        f"Products returned: {len(products)}"
    )
image_request = urllib.request.Request(
    matches[0],
    headers={
        "Accept": "image/*",
        "User-Agent": "DictatorPharmacy/0.4.3 (package image validation)",
    },
)
with urllib.request.urlopen(image_request, timeout=20) as image_response:
    content_type = image_response.headers.get("Content-Type", "").lower()
    image_bytes = image_response.read(6 * 1024 * 1024 + 1)
    if image_response.status != 200 or not content_type.startswith("image/"):
        raise SystemExit(
            f"Tarshouby CDN image fetch failed: HTTP {image_response.status}, {content_type}"
        )
    if len(image_bytes) < 512 or len(image_bytes) > 6 * 1024 * 1024:
        raise SystemExit(
            f"Tarshouby CDN image size is invalid: {len(image_bytes)} bytes"
        )
    signature = image_bytes[:16]
    recognized = (
        image_bytes[:3] == b"\\xff\\xd8\\xff"
        or image_bytes[:8] == b"\\x89PNG\\r\\n\\x1a\\n"
        or image_bytes[:4] == b"RIFF"
        or image_bytes[:6] in (b"GIF87a", b"GIF89a")
        or (len(image_bytes) >= 12 and image_bytes[4:8] == b"ftyp" and image_bytes[8:12] in (b"avif", b"avis", b"heic", b"heix"))
    )
    if not recognized:
        raise SystemExit(
            "Tarshouby CDN response is not a recognized raster image: "
            f"content-type={content_type}, prefix={signature.hex()}"
        )

print(f"Tarshouby API OK: {QUERY}")
print(f"Verified pharmacy CDN image: {matches[0]}")
print(f"Image download OK: {len(image_bytes)} bytes ({content_type})")
