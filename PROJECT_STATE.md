# Dictator Pharmacy — Project State

Last updated: 2026-11-28

## Repository and workflow
- Repository: `DictatorEG2/Dictator-Pharmacy`
- Active development branch: `feature/premium-pharmacy-refresh`
- Pull request: #1 (open, Draft). Do not merge or publish a final release without explicit approval and completed validation.
- Last commit included in the successful Actions run: `475889d4d8e500448f98ae9fc34b95e3f7763239`.
- Newer branch commits after that successful run: `b78b19110eee64b051c922189370dfd2d2ab4bff` (this state file) and `8400bc81f7595420745a6530015842e814fdc785` (updater hardening). Their build status was not yet available at the last check.
- Latest Actions run checked: `46160271925`.
  - Android `assembleDebug`: success; APK artifact uploaded.
  - Backend JavaScript syntax check: success.
  - Cloudflare Worker deployment: skipped because this run was for the PR branch, not a push to `main`.
- No production Worker deployment or production database migration is confirmed by this state file.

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
- Medicine catalogue, local Room storage, catalogue refresh, and Room migration 8→9 for barcode/uses.
- Search and 20-item catalogue pagination.
- Add a catalogue medicine to the pharmacy's own stock, with pharmacy-specific price and quantity.
- Cloud sync backend with pharmacy/device identity, manager/staff enrollment and approval, medicine/inventory/customer/sales APIs.
- Sales detail batch endpoint `GET /v1/sales/details?ids=...` (maximum 20 IDs), scoped to the authenticated pharmacy.
- Android batch client and `refreshCloudDebts()` batching in groups of 20 to avoid one HTTP request per sale.
- Cloud catalogue and sales refresh now consume bounded 20-record pages instead of materializing every remote record in one list. Medicine sync fetches existing local rows once per page and writes each page in a batch.
- Sales/debt refresh now uses batched local lookups for existing sales, debts, and medicine rows rather than repeated single-row reads.
- Authenticated device last-seen timestamps are throttled to one update per minute per device.
- GitHub Releases update-check/download/install flow via FileProvider is present in `AppUpdater.kt`.
- Updater hardening validates each HTTPS GitHub release asset redirect, requires a bounded asset size and SHA-256 digest, verifies the downloaded bytes and ZIP/APK header, writes to a temporary file before promotion, and uses semantic-version ordering. A GitHub Actions build for the hardening passed; a newer build covering reconnect checks is pending.
- Backend medicine image URLs now require HTTPS and reject embedded URL credentials.
- Android installer handoff requests the Android unknown-app install permission when needed; Android still requires user confirmation.
- Automatic update checks now run when a pharmacy session is active and validated internet becomes available, including after reconnecting from offline mode.

## Important incomplete work / known limitations
- Automatic update flow has not yet been verified end-to-end with a published, permanently signed Release installed over an earlier build.
- Permanent signing keystore/secrets are not confirmed configured. Do not publish a Release until the stable signing key is safely established and backed up.
- The current Actions workflow builds a Debug APK on PRs. The last fully confirmed Android build includes update reconnect handling and the paged-sync refactor; the newer batched DAO/token validation changes are still awaiting their Actions result. The Worker deploy job only runs on pushes to `main`; it was skipped in the latest PR run.
- Cloudflare production Worker deployment and production D1 migration state are not confirmed. Migration `0005_sale_discounts.sql` was previously identified as not yet applied; verify before deploying code that depends on it. Do not rerun migrations 0001–0004.
- Medicine refresh still performs page-by-page synchronization and needs failure-injection tests to confirm recovery after a partial network interruption.
- Offline outbox/retry is incomplete. Medicine catalogue browsing is local, but sales, stock mutations, and debts currently depend on server connectivity.
- Encrypted backup/restore is incomplete.
- PDF, Excel, and Word export is incomplete.
- Full refund/return settlement is not yet guaranteed atomic across stock and financial records; do not use real pharmacy transactions until reconciled and tested.
- Full real-device workflow tests, multi-device sync tests, and update installation tests remain outstanding.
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
1. Continue code review and test coverage for sales batch sync, inventory consistency, and return/refund settlement.
2. Harden and test the updater (release metadata, asset URL validation, SHA-256, APK integrity, FileProvider, permission flow, and signing continuity).
3. Complete encrypted backup/restore and verify restore safety.
4. Complete export workflows.
5. Verify Cloudflare secrets/configuration privately, deploy the Worker only after migration review, and test `/health` plus authenticated API flows.
6. Run a consolidated real-device acceptance test before asking the user to install a new test APK.

## Safety / release gate
- Do not merge PR #1, publish a production Release, deploy migrations, or represent the app as production-ready without explicit approval and passing the relevant tests.
- Do not ask the user to share secrets in chat.
- Keep this file updated whenever implementation status, decisions, known defects, or the stopping point changes.
