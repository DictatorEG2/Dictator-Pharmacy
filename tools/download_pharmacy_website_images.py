#!/usr/bin/env python3
"""Collect auditable product records and package-image candidates from the approved pharmacy site.

Nothing is imported into Android automatically. Product/API images remain review candidates
until commercial name, strength, dosage form, pack size and manufacturer are checked.
"""
import asyncio, csv, hashlib, io, json, os, re
from pathlib import Path
from urllib.parse import urlparse, urldefrag
from PIL import Image
from playwright.async_api import async_playwright

BASE = "https://alabdellatif-tarshouby.com"
API_HOST = "api.alabdellatif-tarshouby.com"
CDN_HOST = "cdn.supercommerce.io"
DEFAULT_START = f"{BASE}/en/product/medications"
MAX_PAGES = 60
MAX_IMAGE_BYTES = 15 * 1024 * 1024
MAX_JSON_BYTES = 8 * 1024 * 1024
OUT = Path("pharmacy_assets")
IMG_DIR = OUT / "images"
PRODUCT_IMG_DIR = OUT / "product_images"

def safe(value, default="item", limit=100):
    value = re.sub(r'[\\/:*?"<>|\n\r\t]+', " ", str(value or "")).strip()
    value = re.sub(r"\s+", " ", value)[:limit].strip(" .-_")
    return value or default

def slug(value):
    value = safe(value, "item").lower()
    value = re.sub(r"[^a-z0-9\u0600-\u06ff]+", "-", value).strip("-")
    return value[:90] or "item"

def image_urls(product):
    urls = [product.get("image")]
    for item in product.get("images") or []:
        if isinstance(item, dict): urls.extend([item.get("url"), item.get("thumbnail")])
    for variant in product.get("product_variants") or []:
        if isinstance(variant, dict):
            urls.append(variant.get("image"))
            for item in variant.get("images") or []:
                if isinstance(item, dict): urls.extend([item.get("url"), item.get("thumbnail")])
    result, seen = [], set()
    for url in urls:
        if not isinstance(url, str) or not url.startswith("https://"): continue
        if urlparse(url).netloc != CDN_HOST or url in seen: continue
        seen.add(url); result.append(url)
    return result

def find_products(node, found):
    if isinstance(node, dict):
        if node.get("id") is not None and (node.get("name") or node.get("name_en") or node.get("name_ar")) and (node.get("image") or node.get("images")) and ("price" in node or "product_variants" in node):
            found.setdefault(str(node["id"]), node)
        for value in node.values(): find_products(value, found)
    elif isinstance(node, list):
        for value in node: find_products(value, found)

async def download_image(request, url, referer, target):
    try:
        response = await request.get(url, timeout=30000, headers={"Referer": referer})
        if not response.ok: return False, "http_" + str(response.status)
        raw = await response.body()
        if not raw or len(raw) > MAX_IMAGE_BYTES: return False, "invalid_size"
        im = Image.open(io.BytesIO(raw)); im.verify()
        im = Image.open(io.BytesIO(raw))
        width, height = im.size
        if width < 96 or height < 96: return False, "too_small"
        im = im.convert("RGB"); im.thumbnail((1200, 1200))
        target.parent.mkdir(parents=True, exist_ok=True)
        im.save(target, "JPEG", quality=91, optimize=True)
        return True, f"{width}x{height}"
    except Exception as exc: return False, type(exc).__name__

async def main():
    start_url = os.environ.get("PHARMACY_START_URL", DEFAULT_START).strip()
    parsed_start = urlparse(start_url)
    if parsed_start.netloc != urlparse(BASE).netloc or not parsed_start.path.startswith("/en/product/"):
        raise SystemExit("PHARMACY_START_URL must be an /en/product/ path on the approved pharmacy domain.")
    OUT.mkdir(exist_ok=True); IMG_DIR.mkdir(exist_ok=True); PRODUCT_IMG_DIR.mkdir(exist_ok=True)
    for name in ("api_dump.jsonl", "products.jsonl"): (OUT / name).write_text("", encoding="utf-8")
    queue, seen_pages, api_records, page_rows, api_tasks = [start_url], set(), [], [], []
    async with async_playwright() as p:
        browser = await p.chromium.launch(headless=True)
        context = await browser.new_context(viewport={"width":1440,"height":1000}, locale="en-US",
          user_agent="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/128 Safari/537.36")
        page = await context.new_page()
        async def capture_json(response):
            try:
                req = response.request
                headers = await response.all_headers()
                if "json" not in headers.get("content-type", "").lower() or req.resource_type not in ("fetch","xhr"): return
                body = await response.body()
                if len(body) > MAX_JSON_BYTES: return
                data = json.loads(body.decode("utf-8", errors="replace"))
                record = {"url":response.url,"status":response.status,"method":req.method,
                          "post_data":req.post_data,"resource_type":req.resource_type,"data":data}
                with (OUT / "api_dump.jsonl").open("a",encoding="utf-8") as f:
                    f.write(json.dumps(record,ensure_ascii=False) + "\n")
                api_records.append(record)
            except Exception: pass
        def on_response(response): api_tasks.append(asyncio.create_task(capture_json(response)))
        page.on("response", on_response)

        while queue and len(seen_pages) < MAX_PAGES:
            url = urldefrag(queue.pop(0))[0]; parsed = urlparse(url)
            if parsed.netloc != urlparse(BASE).netloc or not parsed.path.startswith("/en/product/") or url in seen_pages: continue
            seen_pages.add(url); print(f"[page {len(seen_pages)}/{MAX_PAGES}] {url}", flush=True)
            try:
                await page.goto(url,wait_until="domcontentloaded",timeout=60000)
                try: await page.wait_for_load_state("networkidle",timeout=15000)
                except Exception: pass
                await page.wait_for_timeout(1600)
                data = await page.evaluate("""() => {
                  const clean=s=>(s||'').replace(/\\s+/g,' ').trim();
                  const images=[...document.images].map(img=>({src:img.currentSrc||img.src||'',alt:img.alt||'',
                    text:clean(img.closest('a,li,article,[class*=card],[class*=product]')?.innerText).slice(0,180)}));
                  return {links:[...document.querySelectorAll('a[href]')].map(a=>a.href),images};
                }""")
                for link in data.get("links",[]):
                    link=urldefrag(link)[0]; lp=urlparse(link)
                    if lp.netloc==urlparse(BASE).netloc and lp.path.startswith("/en/product/") and link not in seen_pages and link not in queue: queue.append(link)
                for item in data.get("images",[]):
                    src=item.get("src","")
                    if urlparse(src).netloc not in (urlparse(BASE).netloc,CDN_HOST): continue
                    name=safe(item.get("alt") or item.get("text") or Path(urlparse(src).path).stem)
                    target=IMG_DIR/(slug(name)+"-"+hashlib.sha1(src.encode()).hexdigest()[:8]+".jpg")
                    ok,detail=await download_image(context.request,src,url,target)
                    if ok: page_rows.append({"name":name,"source_page":url,"source_url":src,"dimensions":detail,"file":str(target),"review_status":"UNVERIFIED_PAGE_IMAGE"})
            except Exception as exc: print(f"[skip] {url}: {exc}",flush=True)
        if api_tasks: await asyncio.gather(*api_tasks,return_exceptions=True)

        products={}
        for record in api_records:
            if record["status"]==200 and urlparse(record["url"]).netloc==API_HOST: find_products(record["data"],products)
        product_rows=[]; product_image_rows=[]
        with (OUT/"products.jsonl").open("w",encoding="utf-8") as jf:
          for pid,prod in products.items():
            category=prod.get("category") or {}; subs=category.get("sub_categories") or []
            pdt={"id":pid,"sku":prod.get("sku"),"name":prod.get("name") or prod.get("name_en"),
              "name_en":prod.get("name_en"),"name_ar":prod.get("name_ar"),
              "category_en":category.get("name"),"category_ar":category.get("name_ar"),
              "subcategories_en":[x.get("name") for x in subs if isinstance(x,dict)],
              "subcategories_ar":[x.get("name_ar") for x in subs if isinstance(x,dict)],
              "brand_en":(prod.get("brand") or {}).get("name"),"brand_ar":(prod.get("brand") or {}).get("name_ar"),
              "price":prod.get("price"),"discount_price":prod.get("discount_price"),
              "in_stock":prod.get("in_stock"),"slug":prod.get("slug"),"share_link":prod.get("share_link"),
              "image_candidates":image_urls(prod),"review_status":"UNVERIFIED_EXACT_PACKAGE_MATCH"}
            jf.write(json.dumps(pdt,ensure_ascii=False)+"\n"); product_rows.append(pdt)
            for index,src in enumerate(pdt["image_candidates"],1):
              target=PRODUCT_IMG_DIR/(slug(pdt["name"] or pid)+"-"+safe(pid)+"-"+str(index)+".jpg")
              ok,detail=await download_image(context.request,src,BASE,target)
              product_image_rows.append({"product_id":pid,"name_en":pdt["name_en"],"name_ar":pdt["name_ar"],
                "brand_en":pdt["brand_en"],"category_en":pdt["category_en"],"price":pdt["price"],
                "source_url":src,"file":str(target) if ok else "","download_status":detail if ok else detail,
                "review_status":pdt["review_status"]})
              if ok: print(f"[product-image] {pid} {target}",flush=True)
        await browser.close()

    with (OUT/"products.csv").open("w",newline="",encoding="utf-8-sig") as f:
      fields=["id","sku","name_en","name_ar","brand_en","brand_ar","category_en","category_ar","price","discount_price","in_stock","share_link","image_candidates","review_status"]
      w=csv.DictWriter(f,fieldnames=fields); w.writeheader()
      for pdt in product_rows: w.writerow({**pdt,"image_candidates":";".join(pdt["image_candidates"])})
    with (OUT/"product_image_candidates.csv").open("w",newline="",encoding="utf-8-sig") as f:
      fields=["product_id","name_en","name_ar","brand_en","category_en","price","source_url","file","download_status","review_status"]
      w=csv.DictWriter(f,fieldnames=fields); w.writeheader(); w.writerows(product_image_rows)
    with (OUT/"page_images.csv").open("w",newline="",encoding="utf-8-sig") as f:
      fields=["name","source_page","source_url","dimensions","file","review_status"]
      w=csv.DictWriter(f,fieldnames=fields); w.writeheader(); w.writerows(page_rows)
    summary={"start_url":start_url,"pages_visited":len(seen_pages),"api_responses":len(api_records),
      "unique_product_records":len(products),"product_image_candidates":len(product_image_rows),
      "product_images_downloaded":sum(1 for x in product_image_rows if x["file"]),
      "page_images_saved":len(page_rows),"api_request_details":"method and POST body captured; auth headers/cookies excluded.",
      "warning":"All products/images are unverified candidates. Confirm commercial name, strength, form, pack size and manufacturer before app mapping."}
    (OUT/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps(summary,ensure_ascii=False,indent=2),flush=True)

if __name__=="__main__": asyncio.run(main())
