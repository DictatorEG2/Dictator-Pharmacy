# Pharmacy website package images

## Approved source and scope

The package photos used by the Android app are collected from the Al-Abdellatif Altarshouby Pharmacy website's own CDN:

- Product site: https://alabdellatif-tarshouby.com/en/product/medications
- Image host: https://cdn.supercommerce.io/tarshouby/uploads/
- The pharmacy owner has authorized use of these images for this app (as confirmed by the app owner).

The website collector artifact contained 27 named package-image candidates, including duplicate captures. The current curated app resolver contains **23 unique product-image URLs**. Decorative assets, placeholders, logos, and unrelated product images are not mapped to medicines.

## Offline bundling

`tools/download_pharmacy_site_package_images.py` reads the 23 approved CDN URLs directly from `MedicinePackageImages.kt`, rejects any other host, downloads the originals, verifies that each file is a readable image, and writes a SHA-256 manifest under `app/src/main/assets/pharmacy-site-image-manifest.json`.

The Android build and signed-release workflows run this downloader before compilation. The app resolver uses `file:///android_asset/pharmacy_site_images/...` for these pharmacy-hosted images, so the 23 mapped product photos are packaged inside the APK and do not require a network connection at display time.

The approved pharmacy seal remains a separate UI overlay. It does not alter, obscure, or replace the medicine manufacturer's printed branding.

## Current verified product mappings

- Panadol Joint 24 ER tablets
- Augmentin 62.5 mg/ml infant drops 20 ml
- Augmentin Duo 228 mg/5 ml 70 ml
- Panadol Cold & Flu 10 sachets
- Augmentin ES 600 mg/5 ml 75 ml
- Augmentin 312.5 mg/5 ml 80 ml
- Augmentin 625 mg 10 tablets
- Controloc 20 mg 14 tablets
- Augmentin 457 mg/5 ml 70 ml
- Augmentin 1 g 14 tablets
- Otrivin Baby saline 15 ml
- Panadol Cold & Flu Day 24 tablets
- Otrivin 0.05% infant drops 15 ml
- Otrivin 0.1% adult drops 15 ml
- Panadol Advance 500 mg 48 tablets
- Voltaren 1% Emulgel 25 g
- Voltaren 1% Emulgel 100 g
- Voltaren Emulgel 50 g
- Panadol Acute Head Cold 20 tablets
- Epirizine oral drops 10 ml
- Linex 10 sachets 1.5 g
- Zyrtec oral drops 10 ml
- Zyrtec 10 mg 20 tablets

## Important limits

Alongside the 23 website-derived package mappings, the app now bundles 83 additional photos mapped by exact catalogue record ID and exact English catalogue name from the CC BY 4.0 Mendeley Data dataset “Mobile-Captured Pharmaceutical Medication Packages” (2022), DOI 10.17632/bjy2svvmn8.1. These images are resized and recompressed for Android; the source package photo is not altered by the separate pharmacy seal overlay. The 83 mappings were individually checked against the current 27,617-record Egyptian catalogue. Some products may overlap between the two sources. This is a verified partial image set, not a claim that every medicine has a photo. Unmapped products retain the neutral no-image state or a conservative online candidate fallback.

The downloader verifies source host, image readability, dimensions, unique filenames, and exact count. The signed-release workflow additionally verifies that all 23 files are inside the final APK and checks the APK signature.
