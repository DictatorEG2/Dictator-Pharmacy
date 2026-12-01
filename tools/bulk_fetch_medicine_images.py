#!/usr/bin/env python3
"""Collect medicine package photos for the Egyptian catalogue and bundle them as Android assets.

Source: Wikimedia Commons (every file carries its own licence; licence, author and source URL
are recorded for each saved photo). A candidate is accepted only when its file title contains the
leading brand token and at least half of the meaningful name/strength tokens, the same rule the
app uses for its on-demand lookup. Nothing is guessed: medicines without a match get no photo here
and the app then shows its generated "illustrative" pack instead.

Output
  app/src/main/assets/medicine_images_bulk/<record_id>.jpg   (max 400 px, JPEG q80)
  app/src/main/assets/medicine-bulk-image-map.tsv            (id, name_en, file, source_url, license, artist)
  app/src/main/assets/medicine-bulk-image-credits.txt

The script is resumable: ids already present in the map are skipped, and a "misses" cache avoids
re-querying names that already failed. Run it repeatedly (or raise --limit) to grow the set.

Usage
  python tools/bulk_fetch_medicine_images.py --limit 3000 --max-total-mb 60
"""
from __future__ import annotations

import argparse
import csv
import html
import io
import json
import pathlib
import re
import sys
import time
import urllib.parse
import urllib.request
from urllib.error import HTTPError, URLError

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
CATALOGUE = ASSETS / "egyptian-drugs.csv"
OUT_DIR = ASSETS / "medicine_images_bulk"
MAP_FILE = ASSETS / "medicine-bulk-image-map.tsv"
MISSES_FILE = ROOT / "tools" / ".bulk_image_misses.json"
CREDITS = ASSETS / "medicine-bulk-image-credits.txt"
API = "https://commons.wikimedia.org/w/api.php"
UA = "DictatorPharmacy-ImageCollector/1.0 (https://github.com; medicine package photo lookup)"
HEADER = ["id", "name_en", "file", "source_url", "license", "artist"]
IGNORED = {"medicine", "medicines", "tablet", "tablets", "capsule", "capsules", "package",
           "packaging", "photo", "image", "drug", "drugs", "mg", "ml", "tab", "tabs", "cap",
           "caps", "cream", "syrup", "gel", "amp", "vial", "drops", "sachet", "gm"}
ALLOWED_LICENCES = ("cc0", "cc by", "cc-by", "public domain", "pd")


def fetch(url: str, timeout: int = 40) -> bytes:
    last = None
    for attempt in range(5):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=timeout) as response:
                return response.read()
        except (HTTPError, URLError, TimeoutError) as error:
            last = error
            if isinstance(error, HTTPError) and error.code == 404:
                break
            time.sleep(min(30, 2 ** attempt))
    raise RuntimeError(f"request failed: {url}: {last}")


def clean(value: str) -> str:
    value = html.unescape(re.sub(r"<[^>]+>", "", value or ""))
    return re.sub(r"[\t\r\n]+", " ", value).strip()


def tokens_of(name: str) -> list[str]:
    toks = [t for t in re.split(r"[^a-z0-9]+", name.lower()) if len(t) >= 3 and t not in IGNORED]
    return toks


def licence_ok(licence: str) -> bool:
    low = licence.lower()
    if "nc" in re.findall(r"[a-z]+", low) or "nd" in re.findall(r"[a-z]+", low):
        return False  # keep only licences that allow resizing and use inside an app
    return any(low.startswith(a) or a in low for a in ALLOWED_LICENCES)


def search_commons(name: str):
    toks = tokens_of(name)
    if not toks:
        return None
    query = urllib.parse.urlencode({
        "action": "query", "generator": "search", "gsrnamespace": 6, "gsrlimit": 30,
        "gsrsearch": f"{name} medicine", "prop": "imageinfo",
        "iiprop": "url|mime|extmetadata", "iiurlwidth": 640, "format": "json",
    })
    data = json.loads(fetch(f"{API}?{query}"))
    pages = (data.get("query") or {}).get("pages") or {}
    brand = toks[0]
    required = len(toks) if len(toks) <= 2 else (len(toks) + 1) // 2
    best = None
    for page in pages.values():
        title = (page.get("title") or "").lower()
        info = (page.get("imageinfo") or [{}])[0]
        thumb = info.get("thumburl") or ""
        mime = info.get("mime") or ""
        meta = info.get("extmetadata") or {}
        licence = clean((meta.get("LicenseShortName") or {}).get("value", ""))
        if not thumb.startswith("https://") or not mime.startswith("image/") or mime == "image/svg+xml":
            continue
        if brand not in title:
            continue
        matched = sum(1 for t in toks if t in title)
        if matched < required or not licence_ok(licence):
            continue
        artist = clean((meta.get("Artist") or {}).get("value", "")) or "Unknown"
        score = (matched, -len(title))
        if best is None or score > best[0]:
            best = (score, thumb, info.get("descriptionurl") or thumb, licence, artist[:120])
    return best[1:] if best else None


def load_map() -> dict[str, list[str]]:
    rows: dict[str, list[str]] = {}
    if MAP_FILE.is_file():
        for line in MAP_FILE.read_text(encoding="utf-8").splitlines()[1:]:
            cells = line.split("\t")
            if len(cells) >= 6:
                rows[cells[0]] = cells
    return rows


def save_map(rows: dict[str, list[str]]) -> None:
    lines = ["\t".join(HEADER)] + ["\t".join(r) for _, r in sorted(rows.items(), key=lambda kv: int(kv[0]))]
    MAP_FILE.write_text("\n".join(lines) + "\n", encoding="utf-8")
    CREDITS.write_text(
        "Medicine package photos were collected from Wikimedia Commons. Each file keeps its own\n"
        "licence; the per-photo licence, author and source page are listed in\n"
        "medicine-bulk-image-map.tsv. Photos were resized to at most 400 px and recompressed as JPEG.\n",
        encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--limit", type=int, default=2000, help="max NEW lookups in this run")
    ap.add_argument("--max-total-mb", type=float, default=60.0, help="stop when bulk folder exceeds this size")
    ap.add_argument("--delay", type=float, default=0.4, help="seconds between Commons requests")
    args = ap.parse_args()

    if not CATALOGUE.is_file():
        print(f"Missing catalogue: {CATALOGUE} (download eg_drugs.csv first)", file=sys.stderr)
        return 2
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    rows = load_map()
    misses = set(json.loads(MISSES_FILE.read_text())) if MISSES_FILE.is_file() else set()

    with CATALOGUE.open("r", encoding="utf-8-sig", newline="") as src:
        catalogue = [r for r in csv.DictReader(src) if (r.get("name") or "").strip()]
    # Lookup order: shortest/cleanest brand names first, they are the most likely to match.
    catalogue.sort(key=lambda r: (len(r["name"]), r["name"]))

    total_bytes = sum(f.stat().st_size for f in OUT_DIR.glob("*.jpg"))
    attempted = found = 0
    seen_names: set[str] = set()
    try:
        for record in catalogue:
            rid = str(record.get("id") or "").strip()
            name = record["name"].strip()
            key = re.sub(r"\s+", " ", name.lower())
            if not rid.isdigit() or rid in rows or key in misses or key in seen_names:
                continue
            if attempted >= args.limit or total_bytes > args.max_total_mb * 1024 * 1024:
                break
            seen_names.add(key)
            attempted += 1
            try:
                hit = search_commons(name)
            except Exception as error:  # network hiccup: do not record as a miss
                print(f"  ! {name}: {error}", flush=True)
                time.sleep(2)
                continue
            time.sleep(args.delay)
            if not hit:
                misses.add(key)
                continue
            thumb, page_url, licence, artist = hit
            try:
                raw = fetch(thumb, timeout=60)
                photo = Image.open(io.BytesIO(raw)).convert("RGB")
                photo.thumbnail((400, 400))
                target = OUT_DIR / f"{rid}.jpg"
                photo.save(target, "JPEG", quality=80, optimize=True)
            except Exception as error:
                print(f"  ! image for {name}: {error}", flush=True)
                continue
            total_bytes += target.stat().st_size
            rows[rid] = [rid, clean(name), f"{rid}.jpg", page_url, licence, clean(artist)]
            found += 1
            if found % 25 == 0:
                save_map(rows)
                MISSES_FILE.write_text(json.dumps(sorted(misses)), encoding="utf-8")
                print(f"{found} photos found / {attempted} lookups ({total_bytes/1048576:.1f} MB)", flush=True)
    finally:
        save_map(rows)
        MISSES_FILE.write_text(json.dumps(sorted(misses)), encoding="utf-8")
    print(f"Done: {found} new photos, {len(rows)} total mapped, {attempted} lookups, "
          f"{total_bytes/1048576:.1f} MB bundled.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
