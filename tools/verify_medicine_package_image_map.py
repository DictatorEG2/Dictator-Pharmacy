#!/usr/bin/env python3
"""Verify every mapped photo points to the exact catalogue record and exists."""
import csv
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "app/src/main/assets/medicine-package-image-map.csv"
CATALOGUE = ROOT / "app/src/main/assets/egyptian-drugs.csv"
ASSET_DIR = ROOT / "app/src/main/assets/medicine_images"


def key(value):
    return re.sub(r"\\s+", " ", re.sub(r"[^a-z0-9]+", " ", value.lower())).strip()


with MANIFEST.open("r", encoding="utf-8-sig", newline="") as source:
    mappings = list(csv.DictReader(source))
with CATALOGUE.open("r", encoding="utf-8-sig", newline="") as source:
    catalogue = {row["id"]: row for row in csv.DictReader(source)}

if not mappings:
    raise SystemExit("Image map is empty.")
seen_ids = set()
for mapping in mappings:
    record_id = mapping["catalogue_record_id"].strip()
    if record_id in seen_ids:
        raise SystemExit(f"Duplicate catalogue record mapping: {record_id}")
    seen_ids.add(record_id)
    record = catalogue.get(record_id)
    if record is None:
        raise SystemExit(f"Catalogue record not found: {record_id} ({mapping['catalogue_name']})")
    if key(record["name"]) != key(mapping["catalogue_name"]):
        raise SystemExit(
            f"Catalogue name mismatch for ID {record_id}: "
            f"{record['name']} != {mapping['catalogue_name']}"
        )
    filename = re.sub(r"[^A-Za-z0-9]+", "-", mapping["package_label"]).strip("-").lower()[:80] + ".jpg"
    image = ASSET_DIR / filename
    if not image.is_file() or image.stat().st_size < 1024:
        raise SystemExit(f"Missing or invalid package image: {image}")

print(
    f"Verified {len(mappings)} exact catalogue mappings and "
    f"{len(mappings)} package photo assets."
)
