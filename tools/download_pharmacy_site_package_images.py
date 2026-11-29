#!/usr/bin/env python3
"""Bundle approved package photos from the pharmacy's own product CDN."""
from __future__ import annotations
import hashlib, json, pathlib, re, time, urllib.parse, urllib.request
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
KOTLIN = ROOT / "app/src/main/java/eg/dictator/pharmacy/MedicinePackageImages.kt"
OUT = ROOT / "app/src/main/assets/pharmacy_site_images"
MANIFEST = ROOT / "app/src/main/assets/pharmacy-site-image-manifest.json"
HOST, PREFIX, EXPECTED = "cdn.supercommerce.io", "/tarshouby/uploads/", 23

def main() -> None:
    source = KOTLIN.read_text(encoding="utf-8")
    urls = sorted(set(re.findall(r'"(https://cdn\.supercommerce\.io/tarshouby/uploads/[^"]+)"', source)))
    if len(urls) != EXPECTED:
        raise SystemExit(f"Expected {EXPECTED} unique pharmacy-site image URLs, found {len(urls)}")
    OUT.mkdir(parents=True, exist_ok=True)
    rows = []
    for url in urls:
        parsed = urllib.parse.urlsplit(url)
        if parsed.hostname != HOST or not parsed.path.startswith(PREFIX):
            raise SystemExit(f"Rejected non-pharmacy image source: {url}")
        filename = pathlib.PurePosixPath(urllib.parse.unquote(parsed.path)).name
        if not filename or filename in {".", ".."}:
            raise SystemExit(f"Invalid image filename for {url}")
        destination = OUT / filename
        request = urllib.request.Request(url, headers={"User-Agent": "DictatorPharmacy-AuthorizedImageImporter/1.0"})
        last_error = None
        for attempt in range(4):
            try:
                with urllib.request.urlopen(request, timeout=40) as response:
                    content_type = response.headers.get("Content-Type", "").lower()
                    data = response.read()
                if not content_type.startswith("image/"):
                    raise ValueError(f"Non-image response: {content_type or 'unknown content type'}")
                destination.write_bytes(data)
                with Image.open(destination) as image:
                    image.verify()
                with Image.open(destination) as image:
                    width, height, image_format = image.width, image.height, image.format
                if width < 100 or height < 100:
                    raise ValueError(f"Suspiciously small image: {width}x{height}")
                rows.append({"source_url": url, "file": filename, "format": image_format,
                             "width": width, "height": height, "bytes": len(data),
                             "sha256": hashlib.sha256(data).hexdigest()})
                break
            except Exception as error:
                last_error = error
                if destination.exists():
                    destination.unlink()
                if attempt < 3:
                    time.sleep(2 ** attempt)
        else:
            raise SystemExit(f"Failed to download/verify {url}: {last_error}")
    if len(rows) != EXPECTED or len({row["file"] for row in rows}) != EXPECTED:
        raise SystemExit(f"Expected {EXPECTED} distinct verified image files; got {len(rows)}")
    MANIFEST.write_text(json.dumps({"source": "Al-Abdellatif Altarshouby Pharmacy approved product CDN",
        "source_host": HOST, "image_count": len(rows), "images": rows},
        ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Downloaded and verified {len(rows)} unique pharmacy-site package photos.")

if __name__ == "__main__":
    main()
