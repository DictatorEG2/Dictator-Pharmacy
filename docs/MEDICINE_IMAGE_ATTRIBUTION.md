# Medicine package image attribution

The app now bundles 83 exact-match package photos from a CC BY 4.0 research dataset as Android
assets, alongside a curated set of static remote fallback images from Wikimedia Commons and selected
Egyptian manufacturer/catalogue product pages. No image-search API or private image API is used.
The 83 bundled photos are available offline after installation; remote fallback photos still require
internet. Manufacturer/catalogue-hosted fallback images remain linked remotely and are not copied
into the repository; their source pages are recorded below. A public reuse license was not stated
for those hosted images, so remove or replace an entry if its rights holder requests it.

The local package-photo map is keyed by exact catalogue record ID and English commercial name.
The older remote fallback list remains deliberately conservative and applies brand/strength/form
checks. A photo is a visual reference, not proof that the physical pack or current manufacturer
presentation is identical. Never use it to determine strength, formulation, authenticity, or
dispensing suitability; verify the physical pack/barcode.

| Medicine | Commons file | Author / license | Source |
|---|---|---|---|
| Atarax | Atarax.JPG | ZngZng / Public domain | https://commons.wikimedia.org/wiki/File:Atarax.JPG |
| Bactroban 20 mg ointment | Bactroban.JPG | Bestiasonica / CC BY 3.0 | https://commons.wikimedia.org/wiki/File:Bactroban.JPG |
| Betadine solution | Betadine.jpg | Aneta Crsová / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Betadine.jpg |
| Canesten cream | Canesten.jpg | Editor182 / Public domain | https://commons.wikimedia.org/wiki/File:Canesten.jpg |
| Augmentin 875/125 mg (1 g) tablets | Augmentin 1 g tbl.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Augmentin_1_g_tbl.jpg |
| Betaserc 24 mg tablets | Betaserc 24 mg tbl.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Betaserc_24_mg_tbl.jpg |
| Buspar | Buspar.jpg | Editor182 / Public domain | https://commons.wikimedia.org/wiki/File:Buspar.jpg |
| Avodart 0.5 mg | Avodart.jpg | Editor182 / Public domain | https://commons.wikimedia.org/wiki/File:Avodart.jpg |
| Ciproxine 500 mg | Ciproxine 500.JPG | Abxbay / Public domain dedication (also CC BY-SA options on Commons) | https://commons.wikimedia.org/wiki/File:Ciproxine_500.JPG |
| Amlator 10/5 mg | Amlator 10-5 mg tbl.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Amlator_10-5_mg_tbl.jpg |
| Duphalac 200 ml | Duphalac 200 ml.jpg | Pavel Dušek / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Duphalac_200_ml.jpg |
| Fucicort 20 g cream | Fucicort 20 g crm.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Fucicort_20_g_crm.jpg |
| Fromilid 500 mg tablets | Fromilid 500 mg tbl.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Fromilid_500_mg_tbl.jpg |
| Ebixa 20 mg tablets | Ebixa 20 mg tbl.jpg | Tomino de WS / CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Ebixa_20_mg_tbl.jpg |
| Spiromide 50/20 mg, 10 tablets | SEDICO-hosted product image | SEDICO product page; remote image URL, reuse license not stated | https://sedicopharma.com/products/spiromide-50-mg |
| Visceralgine 5 mg/2 ml, 6 ampoules | SEDICO-hosted product image | SEDICO product page; remote image URL, reuse license not stated | https://sedicopharma.com/products/visceralgine-ampoules |
| Toco 1000, 20 softgel capsules | Pharma eMarket product image | Product catalogue page; remote image URL, reuse license not stated | https://shop.pharmaemarket.com/pharma/ar/EGP/product/000000000000006278/توكو%201000%20مجم%2020%20كبسولة/ |

For CC BY 3.0 and CC BY-SA 4.0 works, attribution and license links are retained above.
CC BY-SA adaptations, if any, must remain under the same or a compatible license. Public-domain
items are marked as such by their contributors on Commons. Trademarks remain the property of
their respective owners; inclusion does not imply endorsement.

To add more photos, verify the depicted product, strength/form and source page, then add a
constrained mapping and a row here. Prefer manufacturer-owned pages or explicitly licensed files.
Do not map ingredient-only matches or substitute another brand's packaging.


## Additional open image datasets reviewed — 2026-11-29

The following research datasets are openly licensed under CC BY 4.0 and may be processed as supplementary visual references. Their image counts are not counts of unique products, and the available dataset descriptions do not establish a direct product-name-to-image index. Do not attach these images to catalogue medicines until each package identity, brand, strength, form, and pack size has been independently verified.

| Dataset | Images | Distinct packages / market | License | Source |
|---|---:|---|---|---|
| Mobile-Captured Pharmaceutical Medication Packages | 3,900 | 150 packages; market identity needs inspection | CC BY 4.0 | https://data.mendeley.com/datasets/bjy2svvmn8/1 |
| Mobile-Captured Drug Packs | 2,000 | 166 packages; market identity needs inspection | CC BY 4.0 | https://data.mendeley.com/datasets/bsmy5jjysy/3 |
| MedPackID | 1,444 | Indonesia-market clinical images; no OCR/text ground truth stated | CC BY 4.0 | https://data.mendeley.com/datasets/d23kndp3sv/1 |

The first two collections contain multiple camera angles per package, so the raw image count must not be reported as product coverage. MedPackID is from Indonesia and must not be assumed to depict Egyptian-market packaging. These are research candidates, not currently integrated catalogue images.

Other reviewed references:
- eg-drugs provides 27K+ Egyptian drug records but no package-photo field: https://github.com/mahmoudfalous/eg-drugs
- Pharapi provides an Egypt-market public product guide, but no public bulk image feed was established: https://db.pharapi.com/en/guide
- Dawaa Reference exposes an Egyptian medicines catalogue, but its reviewed brand index did not establish a reusable image dataset or a documented bulk image API: https://dawaareference.com/drugs/all
- The Egyptian Drug Authority database is an official registration lookup, not a verified bulk package-image feed: https://edaegypt.gov.eg/

No image from the research datasets above has been mapped to a medicine yet. Keep unmatched catalogue items on the neutral placeholder until an exact package match and permitted reuse are verified.


## 150-package open image dataset — label index recovered (2026-11-29)

A public research mirror contains the class-label index for the Mendeley dataset **Mobile-Captured Pharmaceutical Medication Packages** (DOI 10.17632/bjy2svvmn8.1). The source dataset page reports 3,900 captured package images, 150 distinct packages, and 26 images per package, under CC BY 4.0. A public GitHub mirror of a project using this dataset exposes the 150 package labels in `turkish_pill/models/classification/class_names.txt`; the exact label list is preserved in `data/open-package-dataset-class-names.txt`.

Important provenance and usage notes:
- The dataset page does not state the country where the package photos were captured. Some recovered labels correspond to products also marketed in Egypt, but this does not establish that the photographed packaging is the Egyptian-market variant.
- The first anonymous Mendeley API attempt returned HTTP 401. A later public file endpoint allowed build-time retrieval; as of 2026-11-29, 83 exact-match representative photos are bundled in Android assets. Earlier audit notes above describe the state before that endpoint was identified.
- The class labels are being compared against the Egyptian medicine catalogue to produce ranked candidate matches. Similarity is for triage only; it does not prove the photographed pack matches the catalogue record's strength, dosage form, manufacturer, or pack size.
- No dataset image may be assigned to a medicine record or shown in the app until the actual package image has been inspected and the exact product/variant verified.
- Credit: Esraa Abdelmaksoud, Ahmed Gadallah, and Ahmed Asad, “Mobile-Captured Pharmaceutical Medication Packages” (2022), Mendeley Data, V1, DOI 10.17632/bjy2svvmn8.1, CC BY 4.0. Label mirror: https://github.com/code-alchemist01/PharmaAPP/blob/main/turkish_pill/models/classification/class_names.txt

Automated comparison workflow: `.github/workflows/medicine-image-dataset-audit.yml`. It downloads the public Egyptian catalogue and emits a CSV with the top five candidate records for each of the 150 source labels. The output is a review queue, not an approved image map.


## Egyptian catalogue comparison results — 2026-11-29

The automated comparison workflow completed successfully (run 46204025332). It compared 150 package labels against all 27,617 records in the Egyptian catalogue and generated 750 ranked rows (five candidates per source label).

Top-ranked fuzzy similarity distribution:
- 70 / 150 labels scored at least 90.
- 47 / 150 labels scored 80–89.99.
- 33 / 150 labels scored below 80.

These are text-similarity triage counts, not confirmed medicine/photo matches. Some high-scoring results still require concentration, dosage form, pack-size, and manufacturer checks. No new package photos have been approved or added to the app from this candidate list.

The same workflow now also preserves the public Mendeley dataset landing pages in its artifact so the downloadable file metadata can be inspected without relying on the authenticated API endpoint.


## Public image-file access verified — 2026-11-29

The public Mendeley Data web application's anonymous file API was identified from its published page bundle. The 3,900-image dataset's public root index returns 150 product folders plus a `drug list.xlsx` file. This confirms that the package images are individually addressable without an API token; it does not itself mean the images have been imported into this repository.

The strict brand-prefix comparison workflow returned:
- 150 source package labels compared against 27,617 Egyptian catalogue records.
- 141 labels have at least one catalogue record beginning with the extracted brand name.
- 9 labels have no direct brand-prefix candidate.
- Brand-prefix candidates are not exact medicine-variant approvals. Strength, dosage form, package size, manufacturer, and the actual photo must still agree.

The earlier fuzzy-score distribution recorded above was an exploratory ranking only and is superseded by this stricter brand-prefix report. Neither report is a count of photos currently displayed in the app.

The sample-extraction workflow is currently attempting to download two representative images per product folder, plus the dataset's `drug list.xlsx`, and create contact sheets for visual review. No images from this dataset have yet been committed or mapped into the app.


## Exact-match package photos bundled in the Android app — 2026-11-29

The Android build now downloads and bundles **83 package photos** from the public dataset
**Mobile-Captured Pharmaceutical Medication Packages** (Abdelmaksoud, Gadallah & Asad, 2022),
Mendeley Data V1, DOI [10.17632/bjy2svvmn8.1](https://data.mendeley.com/datasets/bjy2svvmn8/1),
licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

Each photo is connected to a specific Egyptian catalogue record by its exact catalogue record ID
and English commercial name. The build verifier rejects missing IDs, changed catalogue names,
or missing image files. The other candidate package labels remain unmapped until an exact
catalogue match is established; no ingredient-only or fuzzy-name assignment is allowed.

The build resizes selected photos to a maximum dimension of 850 pixels and recompresses them as
JPEG. They are bundled as Android assets, so the mapped photos are available offline after
installation. The app renders the circular pharmacy seal as a separate overlay; it does not
overwrite the downloaded source photo. The app also displays a short visible CC BY attribution
beside mapped package images.


## On-demand catalogue-wide image fallback — 2026-11-29

Medicine catalogue search, stock cards, and the add-medicine dialog now try image sources in this order:
1. Exact local package photo from the curated CC BY 4.0 manifest.
2. Existing brand/strength-constrained manufacturer or Wikimedia image mapping.
3. On-demand Wikimedia Commons file search using the medicine's displayed English or Arabic name.
4. Neutral empty image state when no title-matching Commons image is found.

Successful online lookup URLs are cached in app preferences, and Coil's normal image disk cache retains fetched image bytes for subsequent/offline display. This is lazy/on-demand rather than downloading tens of thousands of images at install time; it avoids shipping a huge APK or incorrectly assigning a different medicine's package. Commons matches are accepted only when the file title contains at least one meaningful token from the requested medicine name.


## Cetal 1000 mg tablets — official manufacturer image

- Product identity verified against EIPICO's official product page: https://www.eipico.com.eg/PRDSDetails.aspx?id=455
- Image: https://www.eipico.com.eg/DataImages/PRDS/Product_SmallImage455.png
- The mapping is constrained to Cetal 1000 mg tablets, 15-tablet pack labels; it does not match Cetal Extra, 500 mg, pediatric drops, syrup, or suppositories.
- The image is loaded remotely from the manufacturer host; the original is not copied into app assets. The approved pharmacy seal remains a separate on-screen overlay.
- This is a manufacturer product image, not confirmation that every local stock carton has identical artwork. Verify the physical pack/barcode at dispensing.
