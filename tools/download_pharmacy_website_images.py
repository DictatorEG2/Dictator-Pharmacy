#!/usr/bin/env python3
"""Collect product-page images and JSON API responses for manual pharmacy-catalogue review.

This is an acquisition/audit tool. It never writes images into the Android app.
"""
import asyncio
import csv
import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlparse, urldefrag

from PIL import Image
from playwright.async_api import async_playwright

BASE = "https://alabdellatif-tarshouby.com"
DEFAULT_START = f"{BASE}/en/product/medications"
MAX_PAGES = 60
MAX_IMAGE_BYTES = 15 * 1024 * 1024
MAX_JSON_BYTES = 8 * 1024 * 1024
OUT = Path("pharmacy_assets")
IMG_DIR = OUT / "images"


def safe(value, default="item", limit=90):
    value = re.sub(r'[\\/:*?"<>|\n\r\t]+', " ", value or "").strip()
    value = re.sub(r"\s+", " ", value)[:limit].strip(" .-_")
    return value or default


def slug(value):
    value = safe(value, "image").lower()
    value = re.sub(r"[^a-z0-9\u0600-\u06ff]+", "-", value).strip("-")
    return value[:90] or "image"


def page_category(url, heading=""):
    # Prefer a visible category heading/breadcrumb; URL is only a fallback.
    if heading and len(heading.strip()) < 100:
        return safe(heading.strip(), "uncategorized")
    parts = [p for p in urlparse(url).path.split("/") if p]
    if len(parts) >= 3 and parts[-2] == "product":
        return safe(parts[-1])
    return safe(parts[-1] if parts else "home")


async def scroll_all(page):
    previous = 0
    for _ in range(30):
        height = await page.evaluate("document.body.scrollHeight")
        await page.evaluate("window.scrollTo(0, document.body.scrollHeight)")
        await page.wait_for_timeout(900)
        for label in ("Load more", "Show more", "عرض المزيد", "المزيد"):
            try:
                button = page.get_by_text(label, exact=False).first
                if await button.count() and await button.is_visible():
                    await button.click(timeout=1200)
                    await page.wait_for_timeout(900)
            except Exception:
                pass
        current = await page.evaluate("document.body.scrollHeight")
        if current == previous and current == height:
            break
        previous = current


async def main():
    import os
    start_url = os.environ.get("PHARMACY_START_URL", DEFAULT_START).strip()
    if not start_url.startswith(BASE + "/"):
        raise SystemExit("PHARMACY_START_URL must be a path on the approved pharmacy domain.")
    IMG_DIR.mkdir(parents=True, exist_ok=True)
    (OUT / "api_dump.jsonl").write_text("", encoding="utf-8")
    rows, seen_images, seen_pages = [], set(), set()
    queue = [start_url]
    api_tasks = []

    async with async_playwright() as p:
        browser = await p.chromium.launch(headless=True)
        context = await browser.new_context(
            viewport={"width": 1440, "height": 1000},
            locale="en-US",
            user_agent="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/128 Safari/537.36",
        )
        page = await context.new_page()

        async def capture_json(response):
            try:
                content_type = (await response.all_headers()).get("content-type", "")
                if "json" not in content_type.lower():
                    return
                if response.request.resource_type not in ("fetch", "xhr"):
                    return
                body = await response.body()
                if len(body) > MAX_JSON_BYTES:
                    return
                data = json.loads(body.decode("utf-8", errors="replace"))
                record = {"url": response.url, "status": response.status, "data": data}
                with (OUT / "api_dump.jsonl").open("a", encoding="utf-8") as stream:
                    stream.write(json.dumps(record, ensure_ascii=False) + "\n")
            except Exception:
                pass

        def on_response(response):
            task = asyncio.create_task(capture_json(response))
            api_tasks.append(task)

        page.on("response", on_response)

        while queue and len(seen_pages) < MAX_PAGES:
            url = urldefrag(queue.pop(0))[0]
            if url in seen_pages:
                continue
            parsed = urlparse(url)
            if parsed.netloc != urlparse(BASE).netloc or not parsed.path.startswith("/en/product/"):
                continue
            seen_pages.add(url)
            print(f"[page {len(seen_pages)}/{MAX_PAGES}] {url}", flush=True)
            try:
                await page.goto(url, wait_until="domcontentloaded", timeout=60000)
                try:
                    await page.wait_for_load_state("networkidle", timeout=15000)
                except Exception:
                    pass
                await page.wait_for_timeout(1800)
                await scroll_all(page)
            except Exception as error:
                print(f"[skip] {url}: {error}", flush=True)
                continue

            page_data = await page.evaluate("""() => {
              const clean = s => (s || '').replace(/\\\\s+/g, ' ').trim();
              const headings = [...document.querySelectorAll('h1,h2,[aria-current="page"],nav a')]
                .map(e => clean(e.innerText)).filter(Boolean);
              const heading = clean(document.querySelector('h1')?.innerText) ||
                headings.slice(-1)[0] || document.title || '';
              const images = [...document.images].map(img => {
                const card = img.closest('a,li,article,[class*=card],[class*=product],[class*=item]');
                const srcset = (img.getAttribute('srcset') || '').split(',')
                  .map(x => x.trim().split(/\\\\s+/)[0]).filter(Boolean);
                return {
                  src: img.currentSrc || img.src || '',
                  candidates: srcset,
                  alt: img.alt || '',
                  text: card ? clean(card.innerText).slice(0,180) : '',
                  width: img.naturalWidth || img.width || 0,
                  height: img.naturalHeight || img.height || 0
                };
              });
              const links = [...document.querySelectorAll('a[href]')].map(a => a.href);
              return {heading, images, links};
            }""")
            category = page_category(url, page_data.get("heading", ""))
            folder = IMG_DIR / slug(category)
            folder.mkdir(parents=True, exist_ok=True)

            for link in page_data.get("links", []):
                link = urldefrag(link)[0]
                lp = urlparse(link)
                if lp.netloc == urlparse(BASE).netloc and lp.path.startswith("/en/product/") and link not in seen_pages and link not in queue:
                    queue.append(link)

            for item in page_data.get("images", []):
                candidates = [item.get("src", "")] + item.get("candidates", [])
                src = next((s for s in candidates if s.startswith("http") and urlparse(s).netloc in (urlparse(BASE).netloc, "cdn.supercommerce.io")), "")
                if not src or src in seen_images:
                    continue
                seen_images.add(src)
                try:
                    response = await context.request.get(src, timeout=30000, headers={"Referer": url})
                    if not response.ok:
                        continue
                    raw = await response.body()
                    if not raw or len(raw) > MAX_IMAGE_BYTES:
                        continue
                    try:
                        image = Image.open(__import__("io").BytesIO(raw))
                        image.verify()
                        image = Image.open(__import__("io").BytesIO(raw))
                        width, height = image.size
                        if width < 96 or height < 96:
                            continue
                        image = image.convert("RGB")
                        image.thumbnail((1200, 1200))
                    except Exception:
                        continue
                    label = safe(item.get("alt") or item.get("text") or Path(urlparse(src).path).stem, "product")
                    filename = slug(label) + "-" + hashlib.sha1(src.encode()).hexdigest()[:8] + ".jpg"
                    target = folder / filename
                    image.save(target, "JPEG", quality=90, optimize=True)
                    rows.append({
                        "category": category,
                        "name": label,
                        "source_page": url,
                        "source_url": src,
                        "width": width,
                        "height": height,
                        "file": str(target),
                        "review_status": "UNVERIFIED_REVIEW_BEFORE_APP_USE",
                    })
                    print(f"  [image] {target}", flush=True)
                except Exception as error:
                    print(f"  [image-failed] {src}: {error}", flush=True)

        if api_tasks:
            await asyncio.gather(*api_tasks, return_exceptions=True)
        await browser.close()

    with (OUT / "images.csv").open("w", newline="", encoding="utf-8-sig") as stream:
        fields = ["category", "name", "source_page", "source_url", "width", "height", "file", "review_status"]
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)

    summary = {
        "start_url": start_url,
        "pages_visited": len(seen_pages),
        "unique_image_urls_seen": len(seen_images),
        "images_saved": len(rows),
        "api_dump": str(OUT / "api_dump.jsonl"),
        "warning": "Downloaded images are unverified candidates. Review package name, strength, dosage form, pack size and manufacturer before mapping into the Android app."
    }
    (OUT / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2), flush=True)


if __name__ == "__main__":
    asyncio.run(main())
