# Medicine package image sources and attribution

The app uses two approved package-photo sources. These are partial verified mappings, not a promise that every medicine in the 27,617-record catalogue has a photograph.

## 1. Al-Abdellatif Altarshouby Pharmacy website

- Product site: https://alabdellatif-tarshouby.com/en/product/medications
- Image host: https://cdn.supercommerce.io/tarshouby/uploads/
- The pharmacy owner authorized use of these images for this app, as confirmed by the app owner.
- 23 unique package-photo mappings are retained from the website collection.

The build-time downloader accepts only the approved CDN host, verifies each image, and packages the photos under `assets/pharmacy_site_images/`. The resolver uses the bundled Android assets so these images do not require a network connection at display time.

## 2. CC BY 4.0 pharmaceutical package dataset

The app also bundles 83 package photos from:

Esraa Abdelmaksoud, Ahmed Gadallah, and Ahmed Asad, “Mobile-Captured Pharmaceutical Medication Packages” (2022), Mendeley Data, Version 1, DOI: 10.17632/bjy2svvmn8.1.

License: Creative Commons Attribution 4.0 International (CC BY 4.0): https://creativecommons.org/licenses/by/4.0/

The 83 mappings are indexed by exact Egyptian catalogue record ID and exact English catalogue name. The verification script checks every ID/name pair against the current 27,617-record catalogue and checks that every corresponding image asset exists. Images are resized to a maximum of 850 px and recompressed as JPEG for Android. The source photo is not altered by the separate pharmacy seal overlay.

## App behavior and limits

- Exact catalogue-indexed offline photos are preferred over stale saved remote URLs.
- User-selected local content/file images are preserved.
- The pharmacy website photos are bundled offline as well.
- Unmapped medicines do not receive a guessed package photo. They may show a conservative online candidate or the neutral no-image state.
- The 83 dataset mappings and 23 pharmacy-site mappings may overlap; they are not necessarily 106 unique medicines.

The Android build downloads and verifies both sources before compilation. Signed-APK verification checks for all 23 pharmacy-site images, the image-map CSV, and all 83 dataset images. The approved pharmacy seal remains a separate UI overlay and does not replace the medicine manufacturer's printed branding.
