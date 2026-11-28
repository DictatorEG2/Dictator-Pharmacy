# Security Review

Date: 2026-11-28
Scope: Static review of the Android application, update flow, and Cloudflare Worker source on `feature/premium-pharmacy-refresh`.

## Confirmed controls observed
- Device tokens are stored server-side as SHA-256 hashes, not plaintext.
- Android session tokens are encrypted with an Android Keystore AES-GCM key.
- The manifest disables Android backup for the app.
- Authenticated database queries reviewed in this pass scope pharmacy-owned rows using the authenticated `pharmacy_id`.
- Manager-only checks exist for medicine writes, inventory changes, device management, and reports.
- Request JSON bodies are capped at 8 KiB; sale item count and sale-detail batch size are bounded.
- Sale operation IDs are idempotent and bound to a payload hash.
- SQL values are parameter-bound; generated placeholder lists are bounded by validated IDs.

## Findings fixed in this pass
### Redirect handling on authenticated API calls
Authenticated Android API clients previously relied on the HTTP library's default redirect behavior. A compromised or misconfigured endpoint could potentially redirect a request carrying a bearer token.

Fix: the Android API clients now reject redirects on authenticated requests. The updater handles its public GitHub asset redirects separately with a strict HTTPS host allow-list.

### Unbounded device-token input
The authentication path previously hashed any bearer value of at least 32 characters. This accepted unnecessarily large or malformed inputs.

Fix: server and Android session validation now require the exact 64-character lowercase hexadecimal format used by issued device tokens.

### Update download redirect validation
The updater validated the initial GitHub asset URL but followed HTTP redirects automatically. That meant the final redirect destination was not checked against the allowed GitHub asset hosts.

Fix: redirects are now followed manually, with HTTPS and host allow-list validation at every hop, and a maximum of five redirects.

### Update integrity was optional
The updater previously accepted a release asset even when GitHub did not provide a SHA-256 digest.

Fix: the updater now fails closed if a valid SHA-256 digest or bounded positive asset size is missing. It hashes the downloaded bytes, checks the exact size, validates the ZIP/APK header, writes to a temporary file, and only then promotes the file for installation.

### Cleartext network traffic
The Android app now explicitly disables cleartext HTTP traffic. The API and update endpoints use HTTPS, and medicine image URLs are also restricted to HTTPS.

### Insecure medicine image URLs
The API previously accepted plain HTTP image URLs. Those URLs could be modified in transit and expose users to untrusted image content.

Fix: medicine image URLs must now use HTTPS and cannot include URL credentials.

### Version ordering
The old version comparator split strings into numeric pieces and could incorrectly order prereleases relative to stable releases.

Fix: version comparison now validates semantic version syntax and applies prerelease ordering.

## Return and financial integrity
- Added a tenant-scoped, idempotent cloud return operation. The D1 migration validates sale/item ownership and cumulative returned quantity in a trigger, computes refund credit from the line's net amount after allocated discount, and updates the original unexpired inventory batch plus stock movement in the same transaction.
- The Android return flow now sends the cloud return before updating local stock and persists the operation ID locally so retries after app restarts replay the same cloud operation. Room also stores the remote invoice-line ID, imports cloud return rows by unique remote return ID across devices, and avoids deleting returned invoice rows during refresh.
- This is not yet full cash-refund settlement: actual cash payout recording, cross-device return-history reconciliation, and automated offline retry remain incomplete.

## Performance hardening
- Device last-seen timestamps are now updated at most once per minute per device, avoiding a database write on every authenticated API request.

## Risks still requiring work or runtime validation
- This is a source-level review, not a full penetration test. No production attack, credential guessing, or destructive testing was performed.
- Android's installer enforces package signing identity, but the app has not yet been tested with a real signed release installed over a prior build.
- The permanent Android signing keystore and GitHub signing secrets are not confirmed configured.
- The API currently has broad staff access to customer CRUD, sales reads, and payment recording. Confirm the intended staff permission matrix before tightening these permissions; the current role model is not yet a configurable fine-grained permission system.
- Sale/refund and stock operations still need concurrency, failure-injection, and end-to-end financial reconciliation tests.
- Production Worker deployment, secret configuration, and D1 migration state have not been verified in this review.
- Rate limiting currently protects pharmacy creation and enrollment; broader per-device API abuse controls and monitoring remain future work.
- No runtime test was performed against real pharmacy data. Do not use the current build for live pharmacy transactions until the outstanding tests pass.

## Verification
- GitHub Actions run `46162422352` for commit `e6d48a0`: Android Debug APK build succeeded and artifact upload succeeded; backend JavaScript syntax check succeeded; Worker deploy was skipped for this pull-request run.
