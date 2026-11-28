# Medicine package image attribution

The app currently uses a curated set of static image URLs from Wikimedia Commons and selected
Egyptian manufacturer/catalogue product pages. No image-search API or private image API is used.
Coil loads the static image URL when the catalogue row is displayed. An internet connection is
required for these remote photos; the catalogue remains usable offline with its existing neutral
placeholder. Manufacturer/catalogue-hosted images are linked remotely and are not copied into
the repository; their source pages are recorded below. A public reuse license was not stated for
those hosted images, so remove or replace an entry if its rights holder requests it.

The mapping in `MedicinePackageImages.kt` is deliberately conservative. It matches commercial
brand names, and applies strength/form checks where the available photo identifies a specific
variant. A photo is a visual reference, not proof that the Egyptian-market pack or current
manufacturer presentation is identical. Never use it to determine strength, formulation,
authenticity, or dispensing suitability; verify the physical pack/barcode.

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
