#!/usr/bin/env python3
"""Collect medication product-card images as unverified candidates for manual review."""
from __future__ import annotations
import asyncio, csv, hashlib, io, json, os, re
from pathlib import Path
from urllib.parse import urlparse, urldefrag
from PIL import Image
from playwright.async_api import async_playwright

BASE = "https://alabdellatif-tarshouby.com"
START = os.getenv("PHARMACY_START_URL", BASE + "/en/category/medications")
LIMIT = max(1, min(int(os.getenv("PHARMACY_MAX_PAGES", "1500")), 1500))
OUT = Path("pharmacy_assets")
IMAGES = OUT / "website_product_images"
HOSTS = {"alabdellatif-tarshouby.com", "cdn.supercommerce.io"}

def valid_page(url):
    p = urlparse(url)
    return p.scheme in ("http", "https") and p.hostname == "alabdellatif-tarshouby.com" and (
        p.path.startswith("/en/category/medications") or p.path.startswith("/en/product/medications"))

def clean(s, n=240):
    return re.sub(r"\\s+", " ", str(s or "")).strip()[:n]

async def main():
    if not valid_page(START):
        raise SystemExit("Start URL must be a medication page on alabdellatif-tarshouby.com")
    OUT.mkdir(exist_ok=True); IMAGES.mkdir(parents=True, exist_ok=True)
    queue, seen, image_urls, rows, errors = [START], set(), set(), [], []
    async with async_playwright() as p:
        browser = await p.chromium.launch(headless=True)
        context = await browser.new_context(locale="en-US")
        page = await context.new_page()
        while queue and len(seen) < LIMIT:
            url = urldefrag(queue.pop(0))[0]
            if url in seen or not valid_page(url): continue
            seen.add(url)
            try:
                await page.goto(url, wait_until="domcontentloaded", timeout=60000)
                try: await page.wait_for_load_state("networkidle", timeout=10000)
                except Exception: pass
                data = await page.evaluate("""() => {
                  const tidy = x => (x || '').replace(/\\s+/g, ' ').trim();
                  const links = [...document.querySelectorAll('a[href]')].map(a => a.href);
                  const products = [...document.images].map(img => {
                    const card = img.closest('article,li,[class*=product],[class*=Product],[class*=card],a');
                    return {src:img.currentSrc || img.src || img.dataset.src || '',
                      alt:tidy(img.alt), text:tidy(card?.innerText || ''),
                      link:img.closest('a[href]')?.href || card?.querySelector('a[href]')?.href || ''};
                  });
                  return {links,products};
                }""")
                for link in data["links"]:
                    link = urldefrag(link)[0]
                    if valid_page(link) and link not in seen and link not in queue: queue.append(link)
                for item in data["products"]:
                    src = item["src"]; host = urlparse(src).hostname
                    if host not in HOSTS or src in image_urls: continue
                    name = clean(item["alt"] or item["text"] or Path(urlparse(src).path).stem)
                    if len(re.sub(r"[^A-Za-z0-9\\u0600-\\u06ff]", "", name)) < 4: continue
                    image_urls.add(src); digest = hashlib.sha1(src.encode()).hexdigest()[:12]
                    filename = re.sub(r"[^A-Za-z0-9._-]+", "-", name).strip("-._")[:70] or "product"
                    target = IMAGES / f"{filename}-{digest}.jpg"
                    status = "download_failed"
                    try:
                        response = await context.request.get(src, timeout=30000, headers={"Referer":url})
                        raw = await response.body()
                        if response.ok and 0 < len(raw) <= 15*1024*1024:
                            im = Image.open(io.BytesIO(raw)); im.verify()
                            im = Image.open(io.BytesIO(raw))
                            if min(im.size) >= 100:
                                dims = im.size; im = im.convert("RGB"); im.thumbnail((1000,1000))
                                im.save(target, "JPEG", quality=88, optimize=True)
                                status = f"downloaded_{dims[0]}x{dims[1]}"
                    except Exception as e: status = type(e).__name__
                    rows.append({"product_name_candidate":name,"image_alt":item["alt"],"product_page":item["link"],
                      "source_page":url,"source_image_url":src,"file":str(target) if status.startswith("downloaded_") else "",
                      "download_status":status,"review_status":"UNVERIFIED_CANDIDATE"})
            except Exception as e: errors.append({"url":url,"error":type(e).__name__+": "+str(e)[:200]})
            print(f"Visited {len(seen)}/{LIMIT}: {url}", flush=True)
        await browser.close()
    fields = ["product_name_candidate","image_alt","product_page","source_page","source_image_url","file","download_status","review_status"]
    with (OUT/"website_product_image_candidates.csv").open("w",newline="",encoding="utf-8-sig") as f:
        w=csv.DictWriter(f,fieldnames=fields); w.writeheader(); w.writerows(rows)
    summary={"source":BASE,"start_url":START,"pages_visited":len(seen),"unique_image_urls":len(image_urls),
      "image_rows":len(rows),"images_downloaded":sum(bool(r["file"]) for r in rows),"page_errors":len(errors),
      "max_pages":LIMIT,"approval":"No image match is automatically approved."}
    (OUT/"website_collection_summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2)+"\\n",encoding="utf-8")
    (OUT/"website_page_errors.json").write_text(json.dumps(errors,ensure_ascii=False,indent=2)+"\\n",encoding="utf-8")
    print(json.dumps(summary,ensure_ascii=False),flush=True)
    if not rows: raise SystemExit("No candidate product images captured; inspect the site markup and page errors.")

if __name__ == "__main__": asyncio.run(main())
