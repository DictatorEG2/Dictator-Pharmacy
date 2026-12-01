
## Checkpoint — 2026-11-29 (first 150-label comparison completed)
- Candidate comparison run 46204025332 succeeded.
- Compared 150 source package labels with 27,617 Egyptian catalogue records.
- Generated 750 ranked candidates (top 5 per source label). Top-ranked scores: 70 labels >=90, 47 labels 80–89.99, 33 labels below 80. These are fuzzy text similarity scores only, not verified package matches.
- Downloaded and inspected the report artifact locally; no image files were obtained, and no new images were mapped or added to the app.
- The dataset audit workflow was extended to capture both Mendeley landing-page HTML files, because its public dataset API returned 401. This may reveal a public download route or embedded file metadata. New run will verify.


## Checkpoint — 2026-11-29 (public image files located; sample extraction running)
- Verified anonymous public Mendeley file API access through the public web app route. The 3,900-image dataset root index exposes 150 product folders and a root `drug list.xlsx`.
- Added the recovered 150 package labels to data/open-package-dataset-class-names.txt.
- Strict brand-prefix comparison against 27,617 Egyptian medicine records found candidate catalogue entries for 141/150 source labels; 9 labels had no direct prefix candidate. These are brand-level candidates only, not confirmed package variants. The previous fuzzy-score distribution is exploratory and superseded.
- Added .github/workflows/medicine-package-photo-samples.yml to download two representative CC BY 4.0 images per product folder, the drug-list spreadsheet, and contact sheets for visual review. Latest run 46204575132 was still in progress at this checkpoint; no image files have yet been committed or mapped into the app.
- Android workflow run 46204575131 completed successfully: Debug build, signed Release build and signing validation, backend tests, and Cloudflare Worker deployment all passed. The publish-release step correctly skipped because v0.3.0 already exists; no new release was created.
- Dataset photo capture country is not explicitly stated on the source page. Do not claim Egyptian-market identity until the actual package and its variant are checked.

Last updated: 2026-11-29


## Checkpoint — 2026-11-29 (exact package-photo integration)

- Added an exact-match manifest for 83 medicine package photos from the CC BY 4.0 Mendeley dataset.
- Added a build-time downloader that fetches one representative photo for each approved package folder, resizes it to 850 px maximum, and bundles it under Android assets.
- Added a verifier that checks every manifest catalogue record ID and exact English product name against the 27K Egyptian catalogue, and confirms the corresponding image file exists.
- The medicine catalogue, add-medicine preview, and stock list now resolve exact local package images before falling back to the older curated remote images. The image stamp remains a separate render-time overlay.
- Visible image attribution and full credit/license information are included. Remaining dataset labels stay unmapped unless an exact catalogue match is verified.
- The build workflow downloads and validates assets in both debug and signed-validation jobs. No release is published by this change.


## 2026-11-29 — catalogue-wide online package-photo lookup

- Search results now always render the medicine image component, even when no local/curated image exists.
- Stock cards and the add-medicine dialog also attempt online lookup by medicine name.
- Added a Wikimedia Commons fallback that searches English and Arabic medicine names and accepts only image titles containing a meaningful name token.
- Successful image URLs are cached in app preferences; Coil retains image bytes in its disk cache for repeat/offline display.
- Lookup order: exact local CC BY package photo → existing exact brand/strength mappings → online Commons title match → no-image placeholder.
- No APK was manually built or published, and no GitHub Release was created. Push workflows may run their existing automated checks.
- Limitation: online fallback is lazy and triggered as each medicine appears in search/stock/add screens; it does not bulk-download every one of the 27K catalogue records in the background. A title match is a candidate visual, not proof of exact pack size/manufacturer; the app must retain a neutral fallback when no relevant file is found.



## 2026-11-29 — name-only medicine catalogue search
- Catalogue search matches commercial medicine names in Arabic or English only; scientific/active ingredient, manufacturer, barcode, and uses are not search keys.
- Removed scientific name, drug-class, and use snippets from medicine catalogue cards so the browse view is product-name-led.
- Kept reference fields in the data model for a future dedicated product-details page; they are not deleted from stored records.
- Next UI phase: product detail page inspired by Al-Abdellatif Tarshouby (large package image, product name, price, pack/form/strength and product metadata), then expandable catalogue categories. Image acquisition remains a separate batch task; no claim that all catalogue products have photos.


## 2026-11-29 — expandable medicine catalogue categories
- Added an expandable, horizontally browsable medicine-category selector inspired by Al-Abdellatif Altarshouby Pharmacy's medication taxonomy.
- Initial categories include cardiovascular/blood/pressure, neurological, digestive, diabetes, respiratory/asthma, allergy, cold/cough, antimicrobials, eye/ear, dermatology, women's health/hormones, urinary, bone/joints, oncology/immunity, vitamins/supplements, and other medicines.
- Category selection uses the reference catalogue's existing drugClass/uses text and loads results from Room in pages of 20. It does not change commercial-name-only search matching.
- Categories without matching source classification text may show no results; no medicine is assigned based only on guesswork. A verified category mapping/import is still needed for comprehensive coverage.
- The product detail dialog and category navigation are implementation work on PR #4; no release has been created.


## 2026-11-29 — pharmacy website image/API collector
- Added `.github/workflows/collect-pharmacy-website-images.yml`, a manually runnable GitHub Actions workflow that installs Playwright Chromium on an Ubuntu runner; no local Android/Termux setup is needed.
- Added `tools/download_pharmacy_website_images.py` to browse the pharmacy's English medication category route, scroll/load more, follow category links (up to 60 pages), download valid image files into category folders, and record image metadata in `pharmacy_assets/images.csv`.
- JSON responses from fetch/XHR requests are saved to `pharmacy_assets/api_dump.jsonl`; a summary is written to `pharmacy_assets/summary.json`; the workflow uploads a ZIP/artifact.
- This collector is for acquisition and review only. It does not add any downloaded photo to Android assets or approve product mappings. Each package must be checked for commercial name, strength, dosage form, pack size, and manufacturer before app integration.
- The workflow is configured for manual dispatch and also runs on a push that changes the collector or workflow. The initial push will trigger the first collection attempt; inspect its Actions run and artifact before claiming success.



## 2026-11-29 — structured pharmacy API product extraction (next collection run)
- Improved the collector to preserve safe request diagnostics (HTTP method and POST body) while deliberately excluding cookies and authorization headers.
- Extracts unique product records from successful API JSON responses into `products.jsonl` and `products.csv`, including Arabic/English commercial names, brand, category, price, stock state, product ID, and exact product image candidates.
- Downloads product-linked CDN image candidates into `pharmacy_assets/product_images/` and writes a per-image audit CSV; page-level decorative/ambiguous images are kept separate under `images/`.
- Deduplicates API products by product ID and image URLs per product. No candidate is automatically approved or copied into Android assets.
- Previous collection found only 24 product records in one search response; the API's reported total was a placeholder and is not treated as a verified catalogue count. The new run will expose request parameters so pagination/search behavior can be investigated from observed traffic rather than guessed.

Last updated: 2026-11-29


## 2026-11-29 — CI compile correction and collector diagnostics
- The Android Actions run at the previous branch head failed in both Debug and Release Kotlin compilation at MainActivity.kt:678 because a nullable English commercial name was passed to non-null UI parameters. Corrected the detail dialog to pass an empty-string fallback; rebuild validation is pending.
- Backend checks passed in that run. No APK or release was produced.
- The structured pharmacy collector is running on the updated branch head; wait for its artifact and inspect the product/image counts before treating collection as complete.


## Build follow-up — 2026-11-29
- Android build run `46303213137` failed in both Debug and Release compilation at `MainActivity.kt:678`: nullable `commercialNameEn` used as the fallback for `ifBlank`.
- Next fix: normalize that fallback with `orEmpty()`; rerun Android CI and verify both APK artifacts before considering a build ready.
- Reference photo download step completed successfully for all 83 approved exact-match CC BY 4.0 package-photo mappings; the build did not complete, so no APK is available from this run.

## 2026-11-29 — second nullable-name compile correction
- The latest Android CI run `46303582370` confirmed that the first correction was incomplete: `commercialNameAr` itself is nullable, so calling `ifBlank` directly still failed in both Debug and Release builds.
- Updated the detail-dialog title fallback to `commercialNameAr.orEmpty().ifBlank { commercialNameEn.orEmpty() }`.
- The 83 approved CC BY 4.0 package photos downloaded and passed manifest/file validation in both CI build jobs; Kotlin compilation failed afterward, so no APK was produced by run `46303582370`.
- Backend checks passed. The corrected commit is `dd13012fa07be554589e070128313075637a93c4`; a fresh Android CI run must verify Debug and signed Release before any APK is shared.
- The structured pharmacy website collector remains in progress; its product/image artifact is not yet available.

Last updated: 2026-11-29


## 2026-11-29 — full pharmacy taxonomy and paginated catalogue collection
- Root cause confirmed from the captured API traffic: the previous collector visited category URLs but only parsed the first product-search response (24 products, page_size=24). It did not request subsequent pages or query each category/group/subcategory.
- The category API response contains the original Arabic/English category tree, including 10 top-level departments and nested groups/subcategories (for example pain/fever/inflammation, cough/cold, heart/blood/hypertension, diabetes, and other departments).
- Updated `tools/download_pharmacy_website_images.py` to reuse the observed product-search request schema and query every top-level category, each group, and each subcategory; requests use page_size=100 and continue page-by-page until an empty/short page or repeated page IDs, rather than trusting the API's placeholder total=999999.
- Product records are deduplicated by product ID while retaining the category/group/subcategory filters that surfaced each product. The original category tree is exported to `categories.json`; product records, image candidates, and CSV audit exports remain separate.
- Images remain unverified candidates. No website photo is auto-approved or mapped to a medicine without exact package identity review (commercial name, strength, form, pack size, manufacturer).
- Commit: `91b1238e67418d36e3fcf3f3d2923903a766bbab`. Android CI was triggered by the PR update; inspect its status separately. The collector workflow should trigger from the collector-script push; inspect its actual run and artifact before reporting catalogue totals.


## 2026-11-29 — pagination guard refinement
- Tightened the new API pagination loop: it no longer stops merely because a response contains fewer than 100 rows, since the server may cap page_size. It now continues until the API returns an empty page or the same page IDs repeat, with a 1,000-page safety ceiling per filter.
- Collector script refinement commit: `e47e314883e6e759822708d4839f735d2517379d`. The earlier collector run is superseded by the concurrency-cancelled rerun on this commit; use only the latest completed run/artifact for counts.

## 2026-11-29 — approved Dictator pharmacy watermark on medicine photos
- Corrected the medicine-image overlay to match the supplied approved sample mark: circular double blue ring, curved “Ahmed Fouly”, pharmacy bowl-and-serpent emblem, stars, “pharmacy &”, and crimson “Dictator_EG”.
- The mark is rendered as a translucent overlay at image-display time on the existing medicine image component; source package images are not edited or overwritten.
- Manufacturer/product branding printed on the medicine packaging is preserved. The overlay is centered and scaled to remain visible on small catalogue thumbnails as well as the detail image.
- No app layout, catalogue behavior, inventory behavior, or data model was intentionally changed for this watermark task.
- Latest build failure at commit 7935614 was a nullable commercialNameAr passed to the detail-image content description; normalized it with orEmpty().
- Watermark implementation commit: 48fee4e. Nullable-description build fix commit: 0c1c549. Fresh Android CI validation is pending; no APK should be considered ready until both debug and signed release jobs pass.
- The full pharmacy-site collector run 46306761845 was still running at last check; its artifact and category/product/image counts must be inspected before claiming collection success.


## 2026-11-30 — pharmacy website product-photo mappings
- Reviewed the saved website collector artifact. The product API export is empty because the site's product/API requests were blocked; the artifact contains 27 named medicine-package photo candidates from rendered category pages, plus 23 top-level medication groups and 103 subcategories in the captured category tree.
- Added strict brand + strength/form/pack-size constrained image mappings for the identified website photos (Panadol, Augmentin variants, Otrivin variants, Voltaren sizes, Zyrtec, Linex, Controloc, Epirizine, and others). These use the pharmacy CDN URLs and retain the app's separate pharmacy-seal overlay; no packaging branding is edited.
- Excluded non-medicine page graphics and ambiguous placeholders from medicine matching.
- Important limitation: these are website-derived online image mappings, not a bulk offline image import. Product prices and the full 23-group/103-subcategory website taxonomy are not yet integrated. Existing app categories remain the current broad catalogue filters; do not claim exact category parity with the website.
- Next validation: Android debug build, signed release build/signature validation, and backend checks. Do not publish a release until all required checks pass.


## 2026-11-30 — pharmacy website taxonomy integration
- Added the exact 23 main Arabic medication groups and 103 subcategory labels captured from the pharmacy website as a dedicated Android taxonomy source.
- Replaced the old 15 generic catalogue chips with the full 23-group selector and expandable subcategory chips. Existing screen layout and medicine-card behavior remain intact.
- Added 23 broad reference-catalogue filters using available drugClass/uses text. The current Egyptian reference dataset does not contain the pharmacy website's product-to-subcategory IDs, so subgroup chips are explicitly navigation labels and currently filter only by their parent group; no individual medicine is falsely assigned to a website subgroup.
- Kept catalogue search by commercial Arabic/English name and 20-item pagination. No database schema migration was required.
- Updated the package-photo note to reflect that some verified package mappings exist while many catalogue entries still have no confirmed photo.
- Branch: `integrate-full-pharmacy-taxonomy`. Android Debug, signed Release/signature, backend, and Worker checks must pass before merge. No release is to be published as part of this PR.


## 2026-11-30 — release version 0.3.6
- Bumped Android versionCode from 8 to 9 and versionName from 0.3.5 to 0.3.6 so the merged 23-group/103-subcategory taxonomy can be distributed as a proper in-place update.
- Release must be published only by `.github/workflows/publish-release.yml` after the signed APK and all 83 bundled package photos pass validation. Existing releases v0.3.0–v0.3.5 remain unchanged.
- This change does not alter app UI, data, or backend behavior.


## 2026-11-30 — correction: use only the approved pharmacy website photos
- Confirmed that the previously published v0.3.6 workflow bundled 83 Mendeley research-dataset photos. This was not the requested source and must not be represented as pharmacy-site image work.
- The website collector artifact from run 46306761845 contains the actual rendered-page images. It reports 65 page-image captures, including duplicate files and non-product graphics; the product API export is empty. Among the named captures are the approved medicine package candidates.
- The app's curated resolver contains 23 unique product-photo URLs on the pharmacy's own CDN, matching the 23 product variants listed in docs/MEDICINE_IMAGE_ATTRIBUTION.md. The 83-image Mendeley path is being removed from app integration and release validation.
- New build-time downloader: tools/download_pharmacy_site_package_images.py. It extracts only the 23 approved CDN URLs from the Kotlin resolver, downloads and validates each image, rejects any other host, and writes a SHA-256 manifest.
- MedicinePackageImages.kt now resolves only these pharmacy CDN matches to local Android assets under pharmacy_site_images. All non-pharmacy manufacturer/Commons mappings and the online Commons image-search fallback were removed; unmatched products use the neutral no-image state. The separate seal overlay remains.
- Android debug and signed-release workflows now require exactly 23 pharmacy-site image assets inside the APK; release notes no longer claim 83 third-party images.
- Version advanced to 0.3.7 / versionCode 10 for the corrective release. Do not publish until debug, signed APK, signature, backend, and 23-image-in-APK checks pass.
- The existing v0.3.6 release remains published and is not overwritten. It must be treated as superseded by the corrected v0.3.7 release.


## 2026-11-30 — automatic online photo fallback (0.3.8)
- Restored automatic Wikimedia Commons lookup only when a medicine has no bundled/curated package photo; the existing pharmacy-site image mappings remain first priority.
- Search uses the medicine's commercial display name, downloads/displays a candidate through Coil, and stores the successful URL in app preferences for later use. Coil handles image byte caching.
- This is on-demand lookup when a medicine card/detail is displayed, not a bulk download of every medicine. Commons title matches are candidates and may not represent the exact Egyptian strength, pack size, or manufacturer; do not label them as verified package matches.
- No screen layout, inventory, or database behavior was changed. The existing pharmacy seal overlay is retained.
- Bumped versionName to 0.3.8 and versionCode to 11 so the GitHub Releases updater can offer this build as an in-place update after the PR is merged and the signed release workflow succeeds.
- Validate Android debug build, signed APK build/signature, and the existing 23 pharmacy-site bundled image checks before publishing. No release is claimed until the main-branch publish workflow completes.


## 2026-11-30 — photo fallback and subcategory filtering repair (validation pending)
- Fixed Wikimedia cache-key collisions for Arabic medicine names using a Unicode-aware versioned key.
- Added one-time online fallback when a curated/cached image URL fails in Coil; stale lookup cache is cleared before a fresh Commons request.
- Commons lookup now checks HTTP status and image MIME type and ranks title matches by meaningful medicine-name token overlap.
- Subcategory chips now issue a Room catalogue query instead of only changing their selected appearance. Results are paginated in groups of 20.
- Limitation: the reference catalogue has no verified product-to-website-subcategory mapping. The new filter uses literal matches in drugClass/uses; empty results remain possible and no medicine is assigned by guesswork. A verified mapping import is needed for broad coverage.
- No screen layout or inventory, sales, return, customer, employee, or invoice behavior was intentionally changed.
- Validation pending: Android debug build, signed release/signature checks, backend checks, and APK bundled-image validation. No release until required checks pass.


## 2026-11-30 — release version 0.3.9
- Bumped versionCode to 12 and versionName to 0.3.9 for the photo fallback and live subcategory-filter fixes merged in PR #14.
- PR #14 CI passed: Android debug build, signed release APK build/signature validation, backend checks, and pharmacy website image asset validation.
- Release publication is pending the main-branch workflow. The 0.3.9 APK must not be treated as available until the release workflow confirms the signed artifact is published.
- Subcategory filters are now operational against literal drugClass/uses text; comprehensive subgroup coverage still requires a verified product-to-subcategory mapping.


## 2026-11-30 — Restore exact package photos and improve subcategory matching

- Restored the 83-photo CC BY 4.0 Mendeley package set, indexed by exact Egyptian catalogue record ID and exact English catalogue name. Build jobs download, verify, and bundle all 83 photos; APK verification checks the embedded count.
- Retained the 23 approved Al-Abdellatif pharmacy CDN package photos and bundle them offline as Android assets.
- The image resolver prioritizes exact catalogue package photos over stale saved remote URLs while preserving user-selected local content/file images.
- Replaced Arabic-label literal subcategory search with specific English therapeutic-class fragments matched against the reference catalogue classification and use fields. Pagination remains 20 records. Unsupported categories remain empty rather than inventing assignments.
- Physical-device verification of the new APK is still required; no claim is made that every medicine has a photo or every website subgroup has matching records.


## 2026-11-30 — automatic online package-photo lookup update (v0.4.0)
- Medicine search cards and medicine details now try an online image lookup when no verified bundled/local package photo is available; both English and Arabic commercial names are attempted separately.
- The lookup is lazy per visible medicine, not a bulk download of the full catalogue. Coil handles image loading/cache; successful lookup URLs are also retained in app preferences.
- Online candidates must match the leading product-name token and a majority of meaningful name/strength tokens in the Commons file title. This reduces unrelated matches but cannot prove exact Egyptian pack identity; no candidate is guaranteed for every medicine.
- Existing user-selected local photos remain preferred. Exact bundled package photos remain preferred over generic online candidates.
- Android version bumped to 0.4.0 (versionCode 13). CI APK verification now counts only actual files under the bundled pharmacy-site image directory, avoiding a directory-entry false count.
- Physical-device testing is still required to confirm network lookup and image rendering on-device. Do not claim every catalogue item has a verified package photo.

## 2026-11-30 — v0.4.1: review fixes and guaranteed medicine images
- AndroidManifest.xml contained a stray literal `\n` after the `<manifest>` tag; removed.
- MedicineReferenceImporter: the bundled `egyptian-drugs.csv` is downloaded by CI and is absent from the repository. If the asset was missing the importer returned silently and the catalogue stayed empty; it now falls back to the network. Optional columns (for example `units`) no longer throw when absent from the CSV.
- MedicineDao website-category query: `LIKE '%ear%'` also matched "heart"/"clear", `%renal%` matched "adrenal", `%oral%` matched every oral-route drug. Replaced with whole-word GLOB matches and specific mouth-care terms.
- Images: `MedicineImageWithSeal` now never leaves a blank box. Order is: user photo -> bundled exact photos -> bulk photos (`medicine-bulk-image-map.tsv`) -> online Wikimedia Commons lookup -> generated illustrative pack (`MedicineIllustration.kt`, shape chosen from the dosage form, labelled "صورة توضيحية"). The generated pack is NOT a real photograph.
- Online lookup is limited to 3 concurrent requests, uses a SHA-1 cache key, and caches misses for 3 days (network errors are not cached).
- New `tools/bulk_fetch_medicine_images.py` and workflow `collect-medicine-package-photos.yml`: run from the Actions tab (GitHub has internet) to download photos in bulk, with licence/author/source recorded per photo, and commit them to branch `bulk-medicine-photos`. Not run yet; no bulk photos are bundled in this version.
- Not verified: the Kotlin changes were not compiled in the authoring sandbox (no Android SDK or network). The Android CI run must pass before any release.


## 2026-12-01 — v0.4.2 (versionCode 15): offline photos and exact sections
- Photos found online are saved permanently on the phone (MedicineImageStore) and an in-app card pre-downloads them (MedicineImagePrefetcher). Display order: user photo -> bundled assets -> saved photo -> Commons lookup (then saved) -> labelled illustration.
- Sections: MedicineClassifier classifies every catalogue drug once at import (whole-word matching of the therapeutic class; `uses` text only when the class matches nothing). Results are stored in the new table `medicine_reference_class` (Room DB version 14, migration 13->14). Added a "vitamins" and an "other" section. Bump MedicineClassifier.VERSION whenever the rules or taxonomy order change.
- Fixed: catalogue "show 20 more" replaced the list instead of extending it (offset paging); import now falls back to the network when the bundled CSV is missing/unreadable and tolerates missing optional columns and multi-line quoted fields.
- NOT verified: this version was written without an Android SDK or internet. It has not been compiled or run. Push to a feature branch and wait for the Android CI to pass before merging.
- The real drug-class text of the 27k catalogue could not be inspected, so section coverage must be checked on a device (open each section and look for empty or odd ones), then adjust the term lists in WebsiteMedicineTaxonomy.kt / MedicineClassifier.kt.

## 2026-12-01 — correction: pharmacy website photos load online, not from APK assets

- Corrected the v0.4.2 integration after review: the 23 Al-Abdellatif Altarshouby entries are curated product-variant CDN URL mappings, not a set of 23 files that should be bundled into the app.
- `MedicinePackageImages.Match.url` now returns the original HTTPS CDN URL instead of converting it to `file:///android_asset/pharmacy_site_images/...`.
- `MedicineImageWithSeal` already routes HTTPS models through `MedicineImageStore.obtain`: it downloads the image on demand, resizes it, and stores a private on-device copy. This is not a build-time download and does not put the image in the APK.
- Updated `isPharmacySiteImage` to recognize the pharmacy CDN URL so source labels remain accurate.
- Removed the build-time 23-photo download step from both debug and signed-release jobs, removed the requirement to package exactly 23 images, and changed signed-APK validation to fail if pharmacy-site image files are bundled.
- Deleted the obsolete `tools/download_pharmacy_site_package_images.py` bundler and corrected `docs/MEDICINE_IMAGE_ATTRIBUTION.md`.
- The 23 URLs cover only mapped product variants; they do not represent all medicines on the website or the whole catalogue. Unmapped products continue through the existing online fallback and labelled illustration behavior.
- Current branch: `integrate/pharmacy-0.4.2-upload`. Verify Android debug build, signed release build, signature, and backend checks on the latest commit before any merge or update. No APK is approved for installation until those checks pass.

## 2026-12-01 — improve main medicine-section classification

- Updated `MedicineClassifier.VERSION` from 1 to 2 so existing installs recompute stored section assignments automatically after the next catalogue import/classification check.
- Main sections and sub-sections now use both the catalogue's therapeutic-class (`description`) field and its stated `uses` field, merging matching results. A broad class such as "antibiotic" no longer prevents a medicine with a specific eye/urinary indication from also appearing in the relevant section.
- Expanded neurological matching to include brain/CNS/cerebral/nootropic/cognitive/memory/dementia/stroke terms and Arabic "المخ"/"الدماغ". Expanded cardiovascular matching for antianginal and antiarrhythmic class variants.
- Existing section filters still query precomputed classification rows, so browsing does not scan all catalogue text on every tap. Reclassification runs once after the classifier version changes.
- Android CI must confirm compilation. Actual catalogue coverage still requires reviewing the rendered results on a device; no claim is made that every mapping is now clinically perfect.



## 2026-12-01 — 0.4.2 integration merged
- PR #17 was squash-merged to main as `4222517fbb3d92fc838bb4e4c96b33558c8ce22c`; follow-up cleanup commit `a6ac8db33ab959e744cb17fea8cf54d61328c100` removed the obsolete standalone release workflow, which still expected the retired bundled pharmacy-photo downloader.
- Removed the one-time archive extraction workflow and its trigger file after the uploaded ZIP had already been extracted; this prevents recurring false failures when the ZIP is absent.
- The Android workflow's production D1 migration/Worker deployment and GitHub Release jobs now require manual `workflow_dispatch` on main. A normal merge/push runs validation only; it does not intentionally publish a release or deploy through that workflow.
- Latest main Android validation run: 46625713777 (pending at checkpoint). Earlier run 46621687349 on the same application code passed debug build, signed APK validation and backend tests; exact latest main commit still needs final green checks.
- Cloudflare's separate Workers Builds GitHub App reported a failed build (build ID `d19b9646-91b2-4aec-a47e-fc38522f419d`). Its detailed build log is not exposed through GitHub checks; inspect the Cloudflare build page before changing that integration. Do not infer that the GitHub Worker deployment job failed; it was skipped by design on PR/push.
- No APK Release has been published by this integration. Do not ask the user to install an APK until the latest signed validation completes and the release is intentionally dispatched.
- Category matching now combines the reference catalogue's therapeutic class and uses fields and stores results in Room. This remains text-based catalogue classification, not a clinically verified classification of every drug; audit real catalogue samples and section counts before claiming complete accuracy.


## 2026-12-01 — v0.4.3: live Al-Abdellatif Tarshouby package photos

- Replaced the Wikimedia Commons image search with the pharmacy's observed public product-search API: `POST https://api.alabdellatif-tarshouby.com/api/customer/products/search?enable_search_side_filters=1`.
- The Android client sends the medicine's English and Arabic commercial names, accepts only strong product-name matches, requires matching numeric strength/pack tokens, and only accepts image URLs hosted under the pharmacy's own `cdn.supercommerce.io/tarshouby/uploads/` path.
- The product API's `image`, `images[].url`, and variant image fields are checked. The selected package image is fetched on demand and cached locally after it is first viewed; no full-catalogue image download is started.
- Removed the bulk image prefetch card, prefetcher, and generated illustrative package artwork. No Wikimedia, third-party manufacturer, or generated package fallback remains in the medicine image resolver. The pharmacy seal overlay was removed so the original pack remains unobscured.
- Changed the medicine-name image cache namespace so old Commons results and cached misses cannot suppress the new pharmacy lookup.
- Added `tools/test_tarshouby_product_api.py` and made backend validation run a live API smoke test for the exact Panadol Joint package and a real pharmacy CDN image before the APK can pass CI.
- Version advanced to 0.4.3 / versionCode 16. Do not publish unless the live API smoke test, Android debug build, signed release build, signature validation, and backend tests all pass.
- Physical-device verification is still required to confirm the pharmacy API and CDN both respond successfully from Android networks and the image renders in catalogue cards/details.


## 2026-12-01 — follow-up: medicine photo loading and lookup coverage

- Removed the visible “صورة العبوة غير متاحة على موقع الطرشوبي” message. While a lookup is running the card shows a small progress indicator; after a genuine miss it leaves the photo area quiet rather than displaying an error sentence.
- Increased bounded concurrent Tarshouby lookups from 3 to 6, shortened API connection/read timeouts, and increased the requested result page size from 24 to 48 to reduce queued waits and improve candidate coverage.
- Matching still requires the leading commercial brand token and all numeric strength/pack tokens, while tolerating attached units such as 500mg versus 500. The score threshold was relaxed from 0.70 to 0.60 only after those safeguards.
- The resolver now examines more supported image fields, ranks all matching package-image candidates, and tries up to three CDN images if an earlier file is broken. A found product with failed CDN downloads is not permanently recorded as a missing product.
- Reduced image-download timeouts and bumped the name-cache namespace so old negative lookup entries do not block the improved matcher.
- No third-party or generated images were introduced. A medicine absent from the Tarshouby catalogue, or whose exact strength/pack is not listed there, still needs another explicitly approved real-package source or a verified mapping; do not show a different medicine's pack merely to fill the space.
- Changes are on branch `fix/medicine-photo-coverage-speed`; Android build and signed-release validation must pass before merge or publication. Device testing remains necessary to measure actual speed and photo coverage on the user's network.


## 2026-12-01 — employee auto-activation and photo loading performance

- Fixed the missing Compose `size` import for the photo loading indicator; the previous PR workflow run had caught this compile error.
- Increased bounded image downloads from 3 to 6 and reduced package thumbnails from 640 px to 512 px with JPEG quality 82 to reduce transfer, decode and storage time. Connection/read waits were shortened.
- Employee enrollment now creates a device-specific random credential at the same time the invitation is redeemed. Only its hash is stored by the Worker; the credential is not accepted by normal API auth while the device is pending.
- Added a narrowly scoped `GET /v1/enrollment/status` endpoint that reveals only the status of the device associated with that credential. After manager approval, the same credential becomes active and the employee app polls until it can sign in and save the session automatically.
- Manager approval no longer rotates the device credential or returns a second code. Revocation still clears the token hash and blocks access.
- No database migration is needed because `devices.token_hash` already exists and is nullable for pending legacy devices. The updated Worker must be deployed after merge; do not deploy or migrate production before release approval.
- Existing pending requests created by older app versions have no pre-issued device credential and should be resubmitted using a fresh invitation on the updated app.
- Secondary-photo-source research: added Al-Saeed Pharmacies (Egypt) as a fallback through its public WooCommerce Store API. The resolver accepts only close product-title matches and image URLs hosted on the pharmacy's own domain; it checks strength/pack numbers through the same strict product-name matcher. A live CI smoke test checks that Panadol Joint 24 returns and downloads a real pharmacy-hosted image. The Egyptian Drug Authority's public EDDB and PharAPI were not used as image sources because their public documentation exposes product/package metadata but no general package-photo feed. If the Al-Saeed Store API smoke test fails, remove or revise the fallback rather than silently shipping an unverified source.
- Branch: `fix/medicine-photo-coverage-speed`; PR #19. Validation and signed APK build are pending.


## 2026-12-01 — employee enrollment approval polling fix
- Physical-device report: after manager approval the manager device showed the employee device as active/connected, while the employee remained on the waiting screen indefinitely.
- Root cause found in `backend/src/index.js`: `/v1/enrollment/status` used an over-escaped Bearer-header regex (`\\\\s+`), so the literal Authorization header was not stripped and the status endpoint rejected the employee's polling requests. The Android client intentionally retries temporary status failures, making the screen appear to load forever.
- Corrected the regex to the same whitespace matcher used by the shared authentication path (`\\s+`). This is a Worker-only fix; no APK update is needed for this specific defect.
- Branch: `fix/enrollment-status-auth-header`; commit: `007b31c855ba04f6f1435a154bc313c426ee8cae`.
- Required validation: backend CI, then deploy the updated Cloudflare Worker. Verify the live `/v1/enrollment/status` endpoint accepts a standard `Authorization: Bearer <token>` header and returns the device status. Do not call this fixed in production until deployment and a real employee approval test pass.


## 2026-12-01 — Shared debts, staff catalogue additions, image sync, and refresh

### Implemented on branch `feat/shared-debts-staff-stock-refresh`
- Customer-linked sales are synchronized even when fully paid, so the manager can see customer name, purchased items, total, paid amount, remaining balance, and payment entries rather than silently omitting settled customer invoices.
- Sale and debt records carry the creating device name; manager invoice and debt views display who recorded the operation.
- Customer debt view supports name search.
- Adding medicines to an existing debt appends new sale items to the same remote invoice, updates its total and remaining balance, and deducts stock atomically; it does not create a second debt record.
- Staff can add a medicine from the medicine-reference catalogue and receive its opening stock; manual inventory adjustments remain manager-only.
- Medicine photos selected from a device are resized/compressed to JPEG (maximum 350 KB) and uploaded to the pharmacy's D1-backed image store. The resulting HTTPS image URL is synchronized to all devices. Public image reads are limited to unguessable medicine UUID paths; uploads require an authenticated pharmacy device.
- Added a small top-bar refresh control to synchronize the cloud medicine catalogue and customer sales/debts without restarting the app.
- Added Android Room migration 14→15 for sale/debt operator names and D1 migration `0007_shared_medicine_images.sql`.

### Deployment and verification
- This branch is not yet merged or deployed. Android APK build and Worker checks must pass before merge.
- After merge, run the repository's `android-build.yml` workflow on `main` with `deploy_worker=true` to apply D1 migration 0007 and deploy the Worker.
- Existing photos that were previously stored only as device-local `content://` URIs are not automatically uploaded by the migration; reselect them through the updated add-medicine flow when replacing/adding the medicine photo.
- Verify on two devices: employee creates a debt, manager refreshes and sees customer/items/paid/due/operator; append an item to the same debt and confirm total/stock; employee adds a catalogue medicine; upload a photo and confirm it loads on the manager device.


## 2026-12-01 — Global community medicine photos and Dictator Pharmacy watermark

- Added a global medicine-photo contribution catalogue shared across all pharmacies/users of the app, not just devices in one pharmacy.
- A contributor can add a photo from the medicine detail view only after the image resolver has failed to find an existing photo. The Worker uses a normalized medicine-name key and an insert-if-absent operation, so the first contribution wins and later uploads cannot silently replace it.
- Shared image reads are public and cached; uploads require an authenticated active pharmacy device. Image bytes are limited to 350 KB and accepted as JPEG only.
- Community photos are checked before external pharmacy catalogue lookups and cached locally for offline display after first download.
- User-selected photos are compressed and automatically branded before upload: “Dictator” at the top, a Rod of Asclepius pharmacy emblem in the center, and “pharmacy” at the bottom.
- Added D1 migration 0008_global_community_medicine_images.sql; it must be applied to production and the Worker redeployed after merge by running the Android workflow manually with deploy_worker=true.
- Android version bumped to 0.4.6 / versionCode 19. Release publication requires successful Android build, backend checks, and signed APK validation.
- Still required: CI validation, production migration/Worker deployment, and two-account/two-device test confirming a contribution from one pharmacy appears in another, with the watermark intact. Existing medicine photos are not retroactively rebranded.
