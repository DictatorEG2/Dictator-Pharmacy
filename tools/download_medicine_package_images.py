#!/usr/bin/env python3
"""Download exact-match CC BY 4.0 medicine package photos into Android assets."""
import csv
import io
import json
import pathlib
import re
import time
import urllib.parse
import urllib.request
from urllib.error import HTTPError, URLError

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "app/src/main/assets/medicine-package-image-map.csv"
ASSET_DIR = ROOT / "app/src/main/assets/medicine_images"
CREDITS = ROOT / "app/src/main/assets/medicine-image-credits.txt"
BASE = "https://data.mendeley.com/public-api"
DATASET_ID = "bjy2svvmn8"
VERSION = 1
HEADERS = {
    "User-Agent": "DictatorPharmacyImageAssets/1.0",
    "Accept": "application/vnd.mendeley-public-dataset.1+json",
}


def open_with_retry(url, headers, timeout):
    last_error = None
    for attempt in range(6):
        try:
            request = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(request, timeout=timeout) as response:
                return response.read()
        except (HTTPError, URLError, TimeoutError) as error:
            last_error = error
            if attempt == 5:
                break
            delay = min(30, 2 ** attempt)
            print(f"Temporary source error: {error}; retrying in {delay}s", flush=True)
            time.sleep(delay)
    raise RuntimeError(f"Source request failed after retries: {url}: {last_error}")


def get_json(url):
    return json.loads(open_with_retry(url, HEADERS, 90))


def safe_filename(label):
    value = re.sub(r"[^A-Za-z0-9]+", "-", label).strip("-").lower()
    return (value[:80] or "package") + ".jpg"


def main():
    if not MANIFEST.is_file():
        raise FileNotFoundError(f"Missing image map: {MANIFEST}")
    with MANIFEST.open("r", encoding="utf-8-sig", newline="") as source:
        mappings = list(csv.DictReader(source))
    if not mappings:
        raise RuntimeError("The package image map is empty.")

    folders = get_json(f"{BASE}/datasets/{DATASET_ID}/folders/{VERSION}")
    folders_by_name = {folder["name"]: folder for folder in folders}
    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    # Remove only previously generated JPEGs, never other app assets.
    for old in ASSET_DIR.glob("*.jpg"):
        old.unlink()

    downloaded = 0
    for index, mapping in enumerate(mappings, 1):
        label = mapping["package_label"].strip()
        folder = folders_by_name.get(label)
        if folder is None:
            raise RuntimeError(f"Dataset package folder not found: {label}")

        query = urllib.parse.urlencode({
            "folder_id": folder["id"],
            "version": VERSION,
            "$start": 0,
            "$limit": 1000,
        })
        files = get_json(f"{BASE}/datasets/{DATASET_ID}/files?{query}")
        images = [
            item for item in files
            if item.get("content_details", {}).get("content_type", "").startswith("image/")
            or item.get("filename", "").lower().endswith((".jpg", ".jpeg", ".png", ".webp"))
        ]
        images.sort(key=lambda item: item.get("filename", ""))
        if not images:
            raise RuntimeError(f"No package photo found for: {label}")

        saved = False
        for item in images:
            details = item.get("content_details", {})
            url = details.get("download_url")
            if not url:
                continue
            raw = open_with_retry(url, {"User-Agent": "DictatorPharmacyImageAssets/1.0"}, 120)
            try:
                photo = Image.open(io.BytesIO(raw)).convert("RGB")
                photo.thumbnail((850, 850))
                output = ASSET_DIR / safe_filename(label)
                photo.save(output, "JPEG", quality=88, optimize=True)
                saved = True
                downloaded += 1
                break
            except Exception as error:
                print(f"Skipping unreadable sample for {label}: {error}", flush=True)
        if not saved:
            raise RuntimeError(f"Could not decode any package photo for: {label}")
        if index % 10 == 0 or index == len(mappings):
            print(f"Downloaded {downloaded}/{len(mappings)} exact-match package photos", flush=True)
        time.sleep(0.04)

    CREDITS.write_text(
        "Package photos: Esraa Abdelmaksoud, Ahmed Gadallah, and Ahmed Asad, "
        "“Mobile-Captured Pharmaceutical Medication Packages” (2022), "
        "Mendeley Data, Version 1, DOI: 10.17632/bjy2svvmn8.1. "
        "Licensed under Creative Commons Attribution 4.0 International (CC BY 4.0): "
        "https://creativecommons.org/licenses/by/4.0/. "
        "Changes: selected package photos were resized to a maximum of 850 px and "
        "recompressed as JPEG. The pharmacy seal is rendered as an app overlay; "
        "the downloaded source photo is not overwritten with the seal.\n",
        encoding="utf-8",
    )
    print(f"Package image download complete: {downloaded} photos", flush=True)


if __name__ == "__main__":
    main()
