# Dictator Pharmacy — Project State

Last updated: 2026-11-28

## Repository and workflow
- Repository: `DictatorEG2/Dictator-Pharmacy`
- Active development branch: `feature/premium-pharmacy-refresh`
- Pull request: #1 (open, Draft). Do not merge or publish a final release without explicit approval and completed validation.
- Latest implementation commit at this checkpoint: `34de066e407575b1dfefaaf551cb3be93a9d4338`.
- Latest completed CI run verified during this continuation: `46170420720` on commit `fff7868c70a7546e5aa3e70e76d86945bf667708` (2026-11-28). Android Debug APK build and upload succeeded; backend JavaScript syntax check and `backend/tests/atomic_returns.py` succeeded. Worker deployment was skipped because this is a pull-request run. The later commit `9bc1a20916f0325f1080c6adcc50905839849715` contains a further Android-only stock reconciliation/pagination race fix and has not yet received a CI run.
- This confirms compile-time and current backend regression checks for the Room v13 and return reconciliation code. It does not replace real-device, live-D1, concurrency, or multi-device acceptance testing.
- Permanent Android signing secrets and the keystore were successfully validated by GitHub Actions run `46176624086`; its signed Release APK was built, signature-verified, and uploaded as a 7-day artifact. No public GitHub Release exists yet (`/releases/latest` currently returns 404 because the release list is empty).
- Current installed app baseline is version 0.2.0. Branch version has been bumped to 0.3.0 (versionCode 3) so the next signed Release can be detected as an upgrade.
- AppUpdater now treats GitHub's 404 response for an empty Releases list as “no release available” rather than showing an HTTP 404 failure.
- Medicine directory search now has a bounded typo-tolerant fallback: after no exact partial matches, it checks at most 250 candidates sharing the first three normalized characters and ranks close matches. This still requires a successful Android build and device acceptance test.
- The Worker deploy workflow now checks Cloudflare secrets as required, applies pending remote D1 migrations from the configured migrations directory, then deploys the Worker. It remains restricted to pushes to `main`; pull-request runs intentionally skip production deployment.
- User confirms `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` repository secrets are present. Production migration/deployment is not yet confirmed.
- The medicine reference dataset contains no package photos. Do not invent or misassociate product photos; a licensed/verified Egyptian medicine image source or a verified per-product image mapping is still required.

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
