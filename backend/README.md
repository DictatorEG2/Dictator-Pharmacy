# Dictator Pharmacy Sync API

Cloudflare Worker + D1 API for independent pharmacies (multi-tenant).

## Tenant and security model
- Every pharmacy registers itself with `POST /v1/pharmacies`; the first device is automatically its manager.
- Each pharmacy receives a unique `pharmacyId`. Every manager/staff device and invitation is scoped to that pharmacy.
- Device tokens are returned only once at issuance; only SHA-256 hashes are stored in D1.
- Pharmacy creation is limited to five attempts per client IP per hour, and staff enrollment to 20 attempts per client IP per hour; only salted IP hashes are stored. Configure the Worker secret `RATE_LIMIT_SALT` (at least 32 random characters).
- Staff join using a one-time invitation valid for 10 minutes and require manager approval.
- Manager approval/revocation and device listings are constrained by the authenticated manager's pharmacy ID.
- The old global `PHARMACY_BOOTSTRAP_SECRET` setup route is disabled. Never embed service secrets in the APK.
- The Android app must store device tokens in Android Keystore-backed encrypted storage.

## Required database migrations
The production database was last verified with migrations `0001_initial.sql` through `0004_walk_in_sale_payments.sql` applied. Migrations `0005_sale_discounts.sql` and `0006_atomic_sale_returns.sql` are newer and are **not confirmed applied**. Apply `0005` first, then `0006`, only after checking the live D1 migration ledger. Never rerun migrations `0001`–`0004`.

## Deploy
1. Confirm the D1 binding is named `DB` and points to `dictator-pharmacy`.
2. Verify the live D1 migration ledger. Migrations 0001–0004 are already applied; apply 0005 and then 0006 exactly once if absent. Do not rerun 0001–0004.
3. Configure the `RATE_LIMIT_SALT` Worker secret.
4. Deploy this Worker from the `backend` directory with `npx wrangler deploy`.

## API
- `GET /health`
- `POST /v1/pharmacies` JSON: `{"pharmacyName":"My Pharmacy","deviceName":"Manager phone"}`; creates an independent pharmacy and returns its manager token once.
- `POST /v1/invites` (manager bearer token; returns a 10-minute one-use code)
- `POST /v1/enroll` JSON: `{"code":"...","deviceName":"Staff phone"}`; returns a pending device scoped to the invitation's pharmacy.
- `GET /v1/manager/devices` (manager bearer token; current pharmacy only)
- `POST /v1/manager/devices/{id}/approve` (manager bearer token; same pharmacy only; returns staff token once)
- `POST /v1/manager/devices/{id}/revoke` (manager bearer token; same pharmacy only)
- `GET /v1/me` (device bearer token)
- `GET /v1/medicines?q=part&category=...` (device bearer token; tenant-scoped search, 20 rows per page; optional `page` parameter)
- `POST /v1/medicines` (manager bearer token only; create a medicine using `name`, optional `category`, `barcode`, `imageUrl`, `unit`, `salePriceMinor`, and `lowStockThreshold`)
- `PUT /v1/medicines/{id}` (manager bearer token only; update an active medicine; send `name`, `salePriceMinor`, and `lowStockThreshold`, with optional metadata)
- `DELETE /v1/medicines/{id}` (manager bearer token only; soft-deactivate the medicine without deleting its history)
- `GET /v1/inventory/batches?medicineId=...&page=1` (device bearer token; pharmacy-scoped batch listing ordered by nearest expiry, 20 rows per page)
- `POST /v1/inventory/batches` (manager bearer token only; receive stock for an active medicine; JSON fields: `medicineId`, positive integer `quantity`, optional `batchNumber`, optional ISO `expiryDate`, optional integer `purchasePriceMinor`; batch and purchase movement are written together)
- `GET /v1/customers?q=...&page=1` (device bearer token; tenant-scoped customer search, 20 rows per page)
- `POST /v1/customers` JSON: `{\"name\":\"Customer name\",\"phone\":\"optional\",\"notes\":\"optional\"}`
- `PUT /v1/customers/{id}` (device bearer token; update a customer in the current pharmacy only)
- `GET /v1/sales?page=1&from=...&to=...` (device bearer token; paginated sale history with paid and remaining balances)
- `GET /v1/sales/{id}` (device bearer token; sale details, item snapshots, payment history and return history; includes net total, remaining balance and overpayment due)
- `POST /v1/sales/{id}/returns` (manager bearer token only; JSON: `{"operationId":"stable-client-id","reason":"customer return","items":[{"saleItemId":"invoice-line-uuid","quantity":1,"restock":true}]}`; records up to 20 invoice lines in one idempotent D1 batch, computes the net refund after line-level discount, prevents over-returning, and returns stock to the original unexpired batch with a stock movement. Set `restock:false` for returned goods that must not re-enter sellable stock.)
- `POST /v1/sales/{id}/payments` JSON: `{\"amountMinor\":2500,\"paymentMethod\":\"cash\",\"notes\":\"optional\"}`; atomically records a partial payment only when it does not exceed the net outstanding balance after returns.
- `GET /v1/reports/summary?from=...&to=...` (manager bearer token only; summary totals and top ten medicines for a Unix-seconds time range)
- `POST /v1/sales` (device bearer token; creates a sale and deducts stock FEFO in one D1 batch). JSON: `{"operationId":"client-generated-stable-id","items":[{"medicineId":"uuid","quantity":2}],"customerId":null,"paymentAmountMinor":5000,"paymentMethod":"cash","discountMinor":250}`. `operationId` is required (16–80 URL-safe characters) and makes retries idempotent; reusing it with a different payload returns 409. Item quantities are positive integers; the server reads active medicine prices and calculates totals itself. Optional `customerId` supports walk-in sales; `paymentAmountMinor` defaults to zero and may be partial, while payment methods are `cash`, `card`, `transfer`, or `other`.

## Current limitations
- The Worker implements pharmacy registration, device enrollment, tenant-scoped customers and medicine catalog, inventory batch receiving/listing, sale creation/history/details/payments, atomic idempotent sale returns, and date-range sales summaries. Staff devices may perform sales and customer operations; catalog writes, stock receiving, and reports require the manager role. Sale creation allocates unexpired stock by FEFO, conditionally decrements every selected batch, and writes the sale, item snapshots, stock movements, optional payment, idempotency record, and audit entry in one D1 batch. A stale stock allocation fails closed; insufficient stock returns HTTP 409. Repeated operation IDs with the same payload return the original result.
- Cash payout/disbursement tracking for an overpaid returned invoice is not yet implemented; `refundMinor` is the invoice credit value and `refundDueMinor` reports the amount owed back after payments.
- Offline outbox/retry, encrypted backup/restore and PDF/Excel/Word exports are not implemented yet. The Android app still needs durable queued mutations and complete multi-device reconciliation.
- Do not use real pharmacy data until those features and tenant-isolation tests are complete.
- Before production launch, add stronger abuse protection (for example Turnstile), monitoring, retention policies, and automated tests for cross-tenant access.
