# Dictator Engineering Standard

This document is the working source of truth for engineering decisions across Dictator projects. Product-specific decisions already approved by the owner remain authoritative for that product.

## 1. Project continuity
- Maintain `PROJECT_STATE.md` in every substantial project.
- Record final decisions, approved design, completed work, remaining work, known defects, migrations, test results, current branch/PR, and the exact stopping point.
- Read the state file before continuing work. Update it in the same change set when implementation status changes.
- Never claim a feature, deployment, migration, test, or release is complete without evidence.

## 2. Product and interface quality
- Build usable product interfaces, not mockups or decorative screens.
- Preserve the approved product palette and identity. Global Dictator brand colors are dark crimson, black, and dark electric blue; an explicitly approved product palette takes precedence inside that product.
- Arabic-first products must support proper RTL, readable typography, consistent spacing, and correct mixed Arabic/Latin layout.
- Keep navigation predictable and each major workflow on its own screen.
- Avoid childish visuals, generic template layouts, excessive gradients, decorative clutter, and fake functionality.
- Do not fabricate images, data, prices, reviews, or completed capabilities.

## 3. Performance requirements
1. Add indexes for frequently searched, filtered, sorted, and joined database columns.
2. Prevent N+1 database queries and network requests; use joins or bounded batch operations.
3. Never use `SELECT *` in application queries.
4. Paginate large lists at 20 records and provide an explicit load-more action.
5. Cache static/reference data and invalidate it deliberately.
6. Avoid loading entire remote datasets into memory when a paged query is available.
7. Bound request bodies, batch sizes, page sizes, downloads, and other user-controlled work.

## 4. Security and data integrity
- Enforce authentication and server-side authorization for every protected operation.
- Scope every tenant-owned read, update, and delete by the authenticated tenant ID; never trust a tenant ID supplied by the client.
- Use prepared SQL parameters. Dynamic SQL fragments may contain only application-generated placeholders or fixed allow-listed fragments.
- Validate type, range, length, format, and ownership of every external input.
- Store only hashes of server-side device tokens. Encrypt local session tokens with Android Keystore.
- Never put API keys, signing passwords, bootstrap secrets, or private credentials in source code or APK files.
- Use HTTPS for all application API and update traffic.
- Make money and stock changes atomic, idempotent, auditable, and safe against concurrent requests.
- Do not treat a successful HTTP response as proof of a successful multi-step financial operation; verify affected rows and invariants.
- Do not expose sensitive records in logs or error responses.
- Do not run destructive migrations against production without reviewing the exact migration state and obtaining approval.

## 5. Android update standard
- Use GitHub Releases; do not require a private VPS or application-owned update server.
- Keep one permanent signing identity per Android application and preserve it for every update.
- Never ship signing credentials or GitHub tokens in the APK.
- Validate release version, APK asset URL, redirects, file size, SHA-256 digest, and APK structure before handing the file to Android.
- Android's package installer must verify package identity/signature and obtain the user's installation confirmation. Never claim silent installation.
- Do not publish a release until the permanent signing key is backed up and the update path has been tested over an installed prior version.

## 6. Code quality and maintenance
- Prefer clear names, small cohesive functions, consistent formatting, and straightforward control flow.
- Remove dead code, duplicate logic, stale comments, debug output, and unexplained magic values.
- Comments should explain non-obvious constraints or reasons, not narrate each line.
- Do not add generic AI-sounding filler, fake documentation, artificial abstractions, or comments that merely repeat the code.
- Preserve meaningful history and accurate authorship; never rewrite history to disguise how work was produced.
- Add tests for security boundaries, financial calculations, migrations, and regression-prone behavior.
- Fix root causes rather than masking errors or silently swallowing failures.

## 7. Release discipline
- Keep work on the approved development branch and PR until review gates pass.
- Separate Android build status, backend syntax/tests, Worker deployment, D1 migration status, and real-device acceptance testing.
- Never merge, deploy production changes, or publish a final release without the required validation and explicit approval.
