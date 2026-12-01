# Medicine package image sources and attribution

The app does not bundle the pharmacy website's package photos in the APK. The 23 entries in the resolver are URL mappings for known product variants, not 23 image files shipped with the app.

## 1. Al-Abdellatif Altarshouby Pharmacy website

- Product site: https://alabdellatif-tarshouby.com/en/product/medications
- Image CDN: https://cdn.supercommerce.io/tarshouby/uploads/
- The pharmacy owner authorized use of these images for this app, as confirmed by the app owner.
- There are currently 23 curated product-variant URL mappings. This is a partial mapping, not full coverage of the medicine catalogue.

When a mapped medicine is displayed, the app requests its HTTPS image from the pharmacy CDN. It does not download these images during GitHub Actions and does not place them in Android assets. After a successful request, `MedicineImageStore` resizes and saves a private on-device copy, allowing that medicine's image to remain available offline later. If the CDN request fails, the existing online fallback may be tried; if no suitable photo is found, the app shows a clearly labelled illustrative pack instead of inventing a real product photo.

## App behavior and limits

- User-selected local images are preserved.
- A matching pharmacy-site CDN URL is used online as the curated first-choice source for the mapped variants.
- Successful downloads are cached in the app's private files directory on the user's device, not inside the APK or shared app assets.
- The cache is created only as the user views or explicitly pre-downloads medicine photos; it is not a build-time or first-install bulk download.
- The 23 mappings do not mean every medicine in the 27,617-record catalogue has a pharmacy-site photo.
- No exact product/strength/pack mapping is guessed for unmatched medicines.
- If no suitable real photo is available, the app shows a generated pack illustration labelled "صورة توضيحية". It is not a photograph.

The Android workflow now fails validation if any file appears under `assets/pharmacy_site_images/` in the signed APK. The pharmacy seal is a separate display overlay and does not alter the original image.

## 2. Other online candidates

For medicines without a matching curated pharmacy-site URL, the app may use its existing online image lookup. Search results are candidates and cannot guarantee the exact Egyptian pack, strength, or manufacturer. Successful downloads are cached privately on the device.

## 3. Generated illustration

When no suitable photo exists, the app draws a generic pack (box, bottle, tube, ampoule, dropper or sachet) with the medicine's name and the caption "صورة توضيحية". It is an illustration, not a photo of the real package.
