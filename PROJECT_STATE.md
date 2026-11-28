# Dictator Pharmacy — Project State

## Checkpoint — 2026-11-29 (image-source collection and build repair)
- Reviewed additional open CC BY 4.0 research datasets: 3,900 photos across 150 packages (Mobile-Captured Pharmaceutical Medication Packages), 2,000 photos across 166 packages (Mobile-Captured Drug Packs), and 1,444 Indonesian-market images (MedPackID).
- These are source candidates only: image counts include multiple angles per package; the first two datasets' product identities/market require inspection, and MedPackID is Indonesian-market with no OCR/text ground-truth stated. No images have been linked to catalogue entries from these datasets. Do not count these raw image totals as medicine coverage or attach an image without exact brand/strength/form/pack verification.
- Reviewed Egyptian data/catalogue sources: eg-drugs (27K+ data, no package image field), Pharapi public product guide, Dawaa Reference medicines index, and EDA registration lookup. No reusable bulk Egyptian package-photo feed/API was verified.
- CI run 46195720347: backend checks and Cloudflare Worker deployment succeeded, but Android Debug and signed Release builds failed due Kotlin trailing-lambda binding in MedicinePackageImages.kt. The mapping's accepts lambda is not the final constructor parameter because externalUrl follows it. This checkpoint applies the explicit named argument accepts = { ... } to the 14 Commons mappings. New CI run must verify the repair; no release was published.
- Existing 17 curated image mappings remain the only images currently wired to catalogue entries. Research candidates are not integrated yet.
- Attribution/research source register updated in docs/MEDICINE_IMAGE_ATTRIBUTION.md.
- Preserve the existing permanent signing key and v0.3.0 release; do not publish another release without explicit approval.

Last updated: 2026-11-29


## Checkpoint — 2026-11-29 (150 package labels recovered)
- Recovered all 150 product class labels from a public GitHub mirror of a project using the Mendeley Mobile-Captured Pharmaceutical Medication Packages dataset. The source Mendeley page reports 3,900 package photos / 150 distinct packages / 26 angles per package, CC BY 4.0.
- Added the exact 150 class labels to data/open-package-dataset-class-names.txt.
- Mendeley public dataset API returned HTTP 401 from the automated runner, so the actual image archive was not downloaded. Do not claim these 3,900 images are present in this repository or app.
- Added an Actions workflow to compare each label with the 27K+ Egyptian medicine CSV and output top-five candidate catalogue matches. Candidates require visual confirmation of exact strength/form/pack/manufacturer; no auto-mapping is allowed.
- The dataset page does not explicitly identify the package-photo capture country. Some labels overlap with Egyptian brands, but packaging-market identity must be confirmed before display.
- Previous build repair is verified: run 46199316159 completed successfully for assemble, signing-validation, backend-check, worker-deploy, and publish-release. The existing v0.3.0 release remains protected; no new release was authorized or created.
- Latest dataset candidate comparison run: 46204025332 (in progress at checkpoint time).
