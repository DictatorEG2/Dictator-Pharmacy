# Dictator Pharmacy — Project State

## Checkpoint — 2026-11-29 (expanded package-image sources)
- Expanded the curated package image resolver from 14 to 17 mapped products by adding Egyptian-market pack photos for Spiromide 50/20 mg (10 tablets) and Visceralgine 5 mg/2 ml ampoules from SEDICO's manufacturer product pages, plus Toco 1000 (20 softgel capsules) from Pharma eMarket's product catalogue.
- The new mappings require the product brand plus matching strength/pack/form text; ingredient-only matching is not allowed. Existing 14 Commons mappings remain unchanged.
- The three added images are loaded remotely from their source hosts; no image search API or private image API was introduced. Their source pages do not state a public reuse license, so URLs are recorded transparently in `docs/MEDICINE_IMAGE_ATTRIBUTION.md`; they are not copied into the repository. Prefer licensed/manufacturer-authorized images in future additions and remove any source if its rights holder objects.
- Latest image resolver commit: `fd45190d1dc39a9cb98069dbb96b20f78d8c906f`; attribution commit: `bc4566a3f0673e881259cd1ffbe79ec1a0f7a5dc`.
- CI/build for these latest image additions is pending. Do not claim the new mappings are build-verified or device-tested until Actions passes and the images are checked on a phone. No new APK release was published.
- Keep the neutral placeholder for unmatched medicines; never attach a generic or uncertain package photo to a drug.

Last updated: 2026-11-29

# Dictator Pharmacy — Project State

## Current verified checkpoint — 2026-11-28 20:07 UTC
This checkpoint supersedes conflicting status statements in older historical checkpoints below.

- Repository: `DictatorEG2/Dictator-Pharmacy`; active branch: `main`. PR #1 is merged.
- Latest workflow commit: `d3a9bca48dd596a67403361398754d96c03f0af4`. Workflow run `46184431609` completed successfully across backend checks, Debug APK build, signing validation, production D1 migration, Worker deployment, and release publication.
- Production D1 migrations `0001_initial.sql` through `0006_atomic_sale_returns.sql` are applied. For migration 0002, the remote schema was inspected first: the three `pharmacy_id` columns, their foreign keys, required indexes, `pharmacies`, and `registration_limits` matched the migration. Only the missing migration-tracker row was reconciled. No business rows or schema objects were deleted.
- Verified data before reconciliation: 4 devices, 1 invitation, 24 audit-log rows.
- Cloudflare Worker `dictator-pharmacy` deployed successfully; deployed version ID: `56ad495e-69b0-4b89-813a-f9576af8b80b`.
- Official GitHub Release `v0.3.0` is published: https://github.com/DictatorEG2/Dictator-Pharmacy/releases/tag/v0.3.0
- Release asset: `app-release.apk`, 13,877,968 bytes, SHA-256 `7a35c9ba547fdd1fe032c81f7bde1458ed57a849fb58f10263a54fe95302199f`. GitHub release metadata exposes this digest, satisfying the updater's integrity check.
- The permanent signing secrets/keystore passed validation; the signed APK built and passed `apksigner verify`. The Debug APK and signed APK artifacts also uploaded successfully.
- Still outstanding: install the signed APK on a physical device, test the first update flow over an earlier build with the same signing identity, and run real-device/multi-device acceptance tests. Do not describe the app as production-ready until these pass.
- The medicine reference dataset has no verified package photos. Never invent or misassociate medicine images.


Last updated: 2026-11-28

## Repository and workflow
- Repository: `DictatorEG2/Dictator-Pharmacy`; active branch: `main`.
- PR #1 was merged. Current production branch commit before diagnostics: `a63bdb3b5699b7a22a480bd2c1596941896be42c`.
- Current diagnostic-workflow commit: `7bce1727ad7fcab206997b8b81ceb4ab7c58b020` (2026-11-28). Workflow run `46183055266` is running; it adds read-only remote D1 schema/migration diagnostics before the existing migration step.
- Latest production deployment attempt `46180383280`, attempt 3: Android Debug build, signing validation and backend checks succeeded. Cloudflare authentication succeeded and D1 access was authorized. Production migration failed at `0002_multi_pharmacy.sql` with `duplicate column name: pharmacy_id`; Worker deployment was skipped.
- Migration 0001 is reported successful by Wrangler; 0002 is pending but attempts to add `pharmacy_id` to `devices`, `invitations`, and `audit_log`. At least one such column already exists remotely. The precise schema and migration-tracker state must be read before any repair.
- The diagnostic workflow queries `d1_migrations` and `PRAGMA table_info` for `devices`, `invitations`, `audit_log`, and `pharmacies`. These are read-only. Do not delete/recreate the database, drop columns/tables, fake migration records, or apply a guessed repair.
- Cloudflare Worker `dictator-pharmacy` has not been confirmed deployed with the current code. No official GitHub Release/tag `v0.3.0` has been published.
- Permanent Android signing secrets and the stable keystore have passed GitHub Actions validation. Preserve the exact signing identity for all future upgrades. The signed APK artifact is for private validation only until the release gates pass.
- The medicine reference dataset contains no package photos. Do not invent or misassociate product photos; use a licensed/verified source or neutral placeholder.

## Product and UX decisions
- Android app: Kotlin, Jetpack Compose, application ID `eg.dictator.pharmacy`.
- Arabic-first interface with full RTL support, clear bottom navigation, and separate screens for major workflows.
- Approved visual direction: warm ivory, deep navy, petroleum green, and restrained champagne-gold accents.
- Medicine directory opens as a browsable catalogue without requiring a search query.
- Catalogue paging is 20 records per page with a “show more” action.
- Medicine search supports Arabic/English trade names and relevant metadata (active ingredient, manufacturer, usage, barcode), including Arabic normalization.
- Reference catalogue is the Egyptian `eg-drugs` dataset (27,617+ records), licensed CC BY 4.0. Attribution must remain visible.
- The source catalogue does not provide package photos. Never fabricate or attach unrelated medicine images. Use a verified real image when available, otherwise a neutral placeholder; allow managers to add a real photo.
- Reference prices are informational and may be outdated. The pharmacy manager sets the actual selling price and stock quantity.

## Implemented or present in the codebase
- Medicine catalogue, local Room storage, catalogue refresh, and Room migrations through version 12 (8→9 catalogue metadata, 9→10 remote invoice-line IDs, 10→11 durable pending-return operation IDs, 11→12 local return-operation idempotency).
- Search and 20-item catalogue pagination.
- Add a catalogue medicine to the pharmacy's own stock, with pharmacy-specific price and quantity.
- Cloud sync backend with pharmacy/device identity, manager/staff enrollment and approval, medicine/inventory/customer/sales APIs.
- Sales detail batch endpoint `GET /v1/sales/details?ids=...` (maximum 20 IDs), scoped to the authenticated pharmacy.
- Cloud sale returns: migration `0006_atomic_sale_returns.sql` adds a tenant-scoped return ledger, idempotency table, validation triggers, discount-aware refund-credit calculation, and an atomic stock-return/stock-movement trigger for the original unexpired batch.
- `POST /v1/sales/{id}/returns` is manager-only, accepts up to 20 invoice lines, prevents cumulative over-return, rejects expired-batch restocking, and replays matching operation IDs safely.
- Sale creation now allocates invoice discounts down to sale-item rows so later partial returns calculate the net refund credit correctly.
- Sales history/details and reports expose net invoice totals after returns; further payments are limited by the net outstanding balance.
- Android return flow calls the cloud return endpoint before changing local stock. Remote invoice-line IDs are retained in Room, and pending return operation IDs plus completed local return IDs survive app restarts to avoid duplicate stock/refund application.
- Cross-device return-history reconciliation: batch sale details now include stable return-row IDs; Room v13 imports cloud return rows idempotently after invoice lines are synchronized. Returned invoices are included in the history refresh selection even when no balance remains.
- Cloud refresh no longer deletes invoice lines that may have local return records.
- Android batch client and `refreshCloudDebts()` batching in groups of 20 to avoid one HTTP request per sale.
- Cloud catalogue and sales refresh now consume bounded 20-record pages instead of materializing every remote record in one list. Medicine sync fetches existing local rows once per page and writes each page in a batch.
- Sales/debt refresh now uses batched local lookups for existing sales, debts, and medicine rows rather than repeated single-row reads.
- Authenticated device last-seen timestamps are throttled to one update per minute per device.
- GitHub Releases update-check/download/install flow via FileProvider is present in `AppUpdater.kt`.
- Updater hardening validates each HTTPS GitHub release asset redirect, requires a bounded asset size and SHA-256 digest, verifies the downloaded bytes and ZIP/APK header, writes to a temporary file before promotion, and uses semantic-version ordering. Update checks retry when validated internet returns. Authenticated API clients do not follow redirects.
- Backend medicine image URLs now require HTTPS and reject embedded URL credentials.
- Android installer handoff requests the Android unknown-app install permission when needed; Android still requires user confirmation.
- Pending verified APK path is retained in app-private preferences when Android asks for install permission; on returning to the app after granting permission, the installer opens automatically. The path is constrained to the app-private Downloads directory and cleared when installer hand-off succeeds.
- Manual stock adjustment now has explicit Add, Deduct, and Return modes. A manual return is recorded as a positive stock adjustment with a distinct movement reason and does not require a customer or sale invoice.
- Automatic update checks now run when a pharmacy session is active and validated internet becomes available, including after reconnecting from offline mode.

## Important incomplete work / known limitations
- Automatic update flow still requires end-to-end verification with a published, permanently signed Release installed over an earlier build. The permission-return hand-off and automatic check-on-connect logic are implemented, but permanent signing secrets are not confirmed configured.
- Permanent signing keystore/secrets are configured and passed automated validation. Preserve this exact signing identity for all future updates.
- The current Actions workflow builds a Debug APK on PRs. Latest completed build `46165527770` passed on current branch head `0bbd4102afd4e88e46bf9979cb111be70e47b3ba`, including Android Debug APK, backend syntax, and atomic-return SQLite regression tests. The Worker deploy job was skipped in the PR run.
- Cloudflare production Worker deployment and production D1 migration state are not confirmed. Production migrations 0001–0004 were previously verified as applied; migrations `0005_sale_discounts.sql` and `0006_atomic_sale_returns.sql` are pending verification/application, in that order. Do not rerun migrations 0001–0004.
- Medicine refresh still performs page-by-page synchronization and needs failure-injection tests to confirm recovery after a partial network interruption.
- General offline outbox/retry is still incomplete. Return operation IDs are persisted, but sale creation, stock mutations, customer/debt payments and their automatic retry still depend on connectivity.
- Encrypted backup/restore is incomplete.
- PDF, Excel, and Word export is incomplete.
- Cloud return recording and stock-ledger updates are now atomic and idempotent at the D1 layer, but actual cash payout/disbursement tracking for overpaid invoices, cross-device return-history reconciliation, and failure/retry tests remain incomplete. Do not use real pharmacy transactions until those paths are tested.
- Full real-device workflow tests, multi-device sync tests, and signed update installation tests remain outstanding. Manual stock return currently adds stock as a new adjustment batch; it does not model supplier credit or invoice-based cash refunds.
- The permanent Android signing keystore/secrets passed validation. Never switch signing identities.
- No complete, verified coverage of all medicine package photos exists.

- Added `DICTATOR_ENGINEERING_STANDARD.md` as the durable source for Dictator project, security, code-quality, and release rules.
- Added `speed-rules.md` with the five mandatory performance rules and bounded-work requirements.
- Split the pharmacy UI dialogs and ViewModel into `PharmacyDialogs.kt` and `PharmacyViewModel.kt` to keep the activity file focused and reduce the original monolithic source file.
- Added `SECURITY_REVIEW.md` with reviewed controls, fixed findings, and remaining risks.

## Required engineering standards
1. Add database indexes for frequent filters, joins, and search fields.
2. Avoid N+1 queries and network calls; use joins or bounded batch APIs.
3. Never use `SELECT *` in production queries.
4. Paginate large lists at 20 items and provide “show more”.
5. Cache static/reference data where appropriate.
6. Preserve tenant isolation: every pharmacy-owned read/write must be scoped by authenticated `pharmacy_id`.
7. Keep Android update credentials/secrets out of the APK. Use GitHub Releases metadata/assets; verify downloaded APK integrity when a digest is published.
8. Preserve the same permanent signing identity for every upgrade of this application.

## Next work, in priority order
1. Complete cash payout/refund settlement; add backend failure-injection, concurrency and cross-device acceptance tests.
2. Implement a durable general offline outbox/retry pipeline for sales, stock, customers and debt payments.
3. Add a configurable server-enforced staff permission matrix and manager UI.
4. Complete encrypted backup/restore and PDF/Excel/Word exports.
5. Verify permanent signing key continuity and test a signed Release update over an installed prior version.
6. Verify D1 migration state privately, apply 0005 then 0006 only after review and approval, then deploy the Worker and test authenticated flows.
7. Run consolidated real-device and multi-device acceptance tests before asking the user to install a new test APK.

## Safety / release gate
- Do not merge PR #1, publish a production Release, deploy migrations, or represent the app as production-ready without explicit approval and passing the relevant tests.
- Do not ask the user to share secrets in chat.
- Keep this file updated whenever implementation status, decisions, known defects, or the stopping point changes.


## Checkpoint — 2026-11-28 (release pipeline hardening)
- Updated `.github/workflows/publish-release.yml` on `feature/premium-pharmacy-refresh`.
- Release workflow now uses strict shell validation, checks all four permanent signing secrets, decodes the keystore, validates the configured alias with `keytool`, and refuses to continue with an invalid keystore.
- After `assembleRelease`, the workflow now requires a non-empty APK and runs Android `apksigner verify --verbose --print-certs` before publishing. The APK SHA-256 is printed in the job log.
- This is pipeline hardening only. It does not configure the repository secrets, create or back up a signing key, prove continuity with any APK already installed on a device, or publish a Release.
- The update client remains implemented in `AppUpdater.kt`; its end-to-end installation over an earlier permanently signed build is still unverified.
- Latest change commit: `a47b9bd59cc4d05f6498be513c7469f76066e0b2`. CI for this commit is pending verification; do not claim this change passed until its Actions run completes.
- Keep PR #1 open and Draft. No merge, production Worker deployment, D1 migration, or release publication was performed.


## Checkpoint — 2026-11-28 (stock movement history)
- Fixed local stock ledger recording for successful server-backed manual adjustments: the local quantity update and movement insert now run in one Room transaction.
- Added a Room projection/query for the latest 100 stock movements joined to medicine names.
- Exposed the movement stream in `PharmacyViewModel` and displayed it in the Inventory screen.
- Initial quantities supplied when adding a medicine are now recorded as an opening-stock movement.
- No schema migration was needed; the existing `stock_movements` table and indexes are reused.
- CI for the latest code commit `ed242c317b372c84084ff1c35181a214a9c5d2d4` is pending as run `46169983800`; do not treat the changes as build-verified until it completes.
- Release workflow hardening remains in place. Permanent signing secrets are not configured or verified from this work; no release was published.
- PR #1 remains open and Draft. No merge, Worker deployment, or production D1 migration was performed.


## Checkpoint — 2026-11-28 (stock movement pagination)
- Replaced the fixed latest-100 movement query with a bounded Room page query using caller-supplied limit and offset.
- The Inventory screen now loads 20 local stock movements initially and exposes an explicit “عرض 20 حركة أخرى” action.
- The ViewModel refreshes the visible movement list after a manual stock adjustment, a sale return, or adding opening stock.
- The ledger remains device-local. It must not be described as a complete cross-device/cloud movement history; the backend has no confirmed authenticated read endpoint for the full stock ledger.
- Latest code commit: `34d6aa598a6d0d033303a49a924b9260b4eae674`. CI for this commit has not yet been confirmed; do not claim this pagination change is build-verified.
- The previously completed CI run `46170035064` passed Android Debug APK build/upload and backend syntax plus atomic-return regression tests on the preceding commit. Worker deployment was skipped.
- PR #1 remains open and Draft. No merge, production Worker deployment, D1 migration, or Release publication was performed.


## Final review checkpoint — 2026-11-28
- Verified the in-app update flow is wired to validated network availability: it checks Releases when the pharmacy screen has validated internet, prompts before download, validates the asset URL/redirect chain, size, SHA-256 and APK ZIP header, and hands installation to Android. Android install confirmation remains required.
- Verified pending installer handoff is retried on activity resume after the user grants Android's install-from-this-source permission.
- Verified manual stock adjustments are authorized server-side for manager devices and create cloud stock-movement records. Positive adjustments create a new inventory batch; negative adjustments allocate against eligible unexpired batches and reject insufficient stock.
- Fixed local stale-quantity risk after manual adjustment by refreshing the cloud catalogue after the immediate local update; this reconciles against the server total if another device changed stock concurrently.
- Hardened the local 20-row stock movement pagination against a refresh racing an in-flight page request by generation-guarding stale page responses.
- Sale-return flow remains idempotent: server return endpoint is called first, local transaction records the return/stock increase/movement with a stable operation ID, and cloud catalogue refresh reconciles final stock. Backend regression tests cover atomic return/ledger behavior.
- Local stock movement screen remains explicitly device-local; there is no confirmed authenticated cloud read endpoint for a complete cross-device movement ledger. Do not describe it as a full shared ledger.
- Latest code commit: `9bc1a20916f0325f1080c6adcc50905839849715`. The subsequent state-documentation commit is tracked separately in Git history.
- Latest confirmed green CI: `46170420720` on prior code commit `fff7868c70a7546e5aa3e70e76d86945bf667708`; the later Android-only fix above still requires CI verification.
- PR #1 remains open and Draft. No merge, production Worker deployment, D1 migration, signed Release, or production data change was performed.
- Release publication is still gated on the owner's permanent signing keystore and four GitHub Actions secrets. No permanent signing identity was created or embedded.
- Remaining acceptance gates: run CI on the latest commit; apply migration 0006 only after explicit approval and confirmed production migration state; test same-key update over an installed prior APK; real-device and multi-device concurrency/stock reconciliation tests.

## Checkpoint — 2026-11-28 (safe signing validation)
- Added a dedicated `signing-validation` job to `.github/workflows/android-build.yml`.
- On same-repository PRs, the job validates all four Android signing secrets, decodes the keystore in the ephemeral runner, checks the configured alias/password with `keytool`, builds `assembleRelease`, verifies the APK with `apksigner`, prints its SHA-256, and uploads only the signed APK as a short-lived Actions artifact (7 days).
- This is deliberately a validation-only path: it does not create a GitHub Release, push a tag, publish an APK publicly, or deploy Cloudflare.
- The workflow change was committed to `feature/premium-pharmacy-refresh` as `5a0b4997d2ada0f15569494c331bb5eae4496682`. The PR update should trigger CI; the signing secrets are not considered verified until the signing-validation job reports success.
- Worker deployment remains restricted to a push on `main`; a PR run correctly skips it. Cloudflare credentials and the production D1 migration state are not verified here, so no production Worker deployment or database migration was attempted.
- PR #1 remains open and Draft. No production merge or release publication was performed.


## Checkpoint — 2026-11-28 (curated medicine package photos)
- Added `MedicinePackageImages.kt` with a curated set of 14 static Wikimedia Commons image mappings: Atarax, Bactroban 20 mg ointment, Betadine solution, Canesten cream, Augmentin 875/125 mg (1 g) tablets, Betaserc 24 mg tablets, Buspar, Avodart 0.5 mg, Ciproxine 500 mg, Amlator 10/5 mg, Duphalac 200 ml, Fucicort 20 g cream, Fromilid 500 mg tablets, and Ebixa 20 mg tablets.
- Catalogue cards and the inventory list now prefer a pharmacy's own saved image, then use a curated package image when the brand/strength/form constraints match, otherwise keep the neutral medicine placeholder.
- When a catalogue item with a curated image is added to local stock, the image URL is prefilled and saved with the medicine so it also appears in the inventory and sales lists.
- No search API or private image API was added. Static Wikimedia Commons file URLs are loaded through the app's existing Coil image dependency; therefore these curated images require internet access and are not yet bundled for offline use.
- Added `docs/MEDICINE_IMAGE_ATTRIBUTION.md` with source pages, authors and license details. The available images may show non-Egyptian market packaging; they are explicitly visual references only. Strength/form checks are applied where the source image identifies a specific variant. Do not use the image to identify the actual pack, confirm a dose, or make dispensing decisions.
- Coverage is intentionally partial. The Egyptian 27K+ catalogue still has no complete, verified image dataset. Unmatched entries continue to show the placeholder rather than an unrelated image.
- Commits: `f9bae2d` (resolver), `395263f` (catalogue), `ff34da4` (prefill stock image), `3774c37` (persist image to stock), `e893fbf` (Arabic/English match), `12ddf61` (more mappings), `9576f35`, `6fbee86`, `13a8123`, and `3655f14` (attribution and expanded image mappings).
- Build/CI status: not yet verified for this checkpoint. Do not publish a new APK or claim successful build until the latest GitHub Actions run is green and images are tested on-device.

- Additional verification checkpoint: app manifest already includes INTERNET permission and Coil Compose 2.7.0 is already installed, so no new runtime permission or dependency was introduced. Existing stock items also receive a read-only image fallback by exact product-name mapping; newly added catalogue items retain the chosen static image URL in their existing `imageUri` field.
