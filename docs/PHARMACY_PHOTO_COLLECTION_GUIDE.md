# Pharmacy photo collection — operator guide

## Run the collection

1. Open **Actions → Collect and match pharmacy medicine photos → Run workflow** on the `feature/pharmacy-photo-collection` branch.
2. Keep the default medication category URL and page ceiling for the first run.
3. Wait for the job and download the `pharmacy-medicine-photo-audit` artifact.
4. Review `pharmacy_assets/catalogue_image_match_review.csv` alongside the downloaded images.

## Manual approval is mandatory

The matching score is only a shortlist. Before approving any image, verify the exact trade name, active ingredient where available, strength, dosage form, pack size, and manufacturer. Similar names or matching active ingredients do not prove that two commercial packages are identical.

The workflow does not modify Android assets or automatically approve matches. Only manually verified entries may be added to the package-image manifest. Record the source URL and reuse permission/licence for every image before bundling it in the APK. The pharmacy website/CDN images must not be redistributed in the app unless the rights holder permits that use. Wikimedia Commons is a separate supplementary source and requires its own per-image licence checks.

## Catalogue data note

The workflow downloads the Egyptian drug catalogue only into the temporary GitHub Actions runner to create the review report. It does not commit the catalogue file or package candidate photos into the repository.
