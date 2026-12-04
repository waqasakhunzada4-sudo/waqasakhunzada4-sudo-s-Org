# Offline-First & Synchronization Behavior

## 1. Offline vs. Online Capabilities

- **Works Fully Offline (backed by Room SQLite + durable Outbox Queue):**
  - Viewing cached gym profile, dashboard statistics, members, plans, attendance, payments, expenses, and subscription history.
  - Creating and editing members (including normalized duplicate-phone check with family override).
  - Creating and editing gym membership plans.
  - Recording attendance check-ins (with local same-day duplicate guard).
  - Recording member payments (full, partial, refunds, adjustments) and gym expenses.
  - Saving a local Bank Transfer payment draft with receipt image copied to private app storage (`Pending upload/submission`).
- **Requires Active Internet Connection:**
  - Account sign-up / initial login / gym creation.
  - Validating hidden invitation codes against Supabase (`validate_invite_code` RPC).
  - Uploading private receipt images and finalizing bank-transfer requests for Super Admin review.
  - All Super Admin privileged operations (approvals, rejections, suspensions, plan/code edits, bank settings, audit logs).

## 2. Outbox Queue, Ordering & Retry Policy

- Local mutations execute inside Room `withTransaction` blocks, atomically persisting the record (`syncStatus = "PENDING"`) and inserting an `OutboxOperationEntity` with a UUID `operationId`, `idempotencyKey`, `entityType`, `entityId`, and `expectedVersion`.
- `SyncEngine` flushes operations in strict dependency order:
  1. `GYM` -> `PLAN` -> `MEMBER` -> `MEMBERSHIP` -> `ATTENDANCE` -> `PAYMENT` -> `EXPENSE` -> `SUBSCRIPTION_REQUEST`
- **Triggers:** App launch, foreground resume (`ON_RESUME`), connectivity restoration (`ConnectivityManager.NetworkCallback`), after local mutations, and manual **Sync Now**.
- **Error Classification & Backoff:**
  - Transient network/server errors use exponential backoff (`2s, 4s, 8s, 16s, 32s`, up to 5 retries).
  - Validation/permission errors stop retrying and mark the item `FAILED` without deleting the pending local operation until resolved.
  - Idempotency keys (`uq_*_idempotency` partial unique indexes in PostgreSQL) ensure retries never create duplicate members, attendance, payments, or expenses.

## 3. Conflict Resolution & Dashboard Stability

- **Non-financial profile edits (`gym_members`, `membership_plans`):** Edits check `expectedVersion` via `PATCH ?id=eq.<id>&version=eq.<expectedVersion>`. On version mismatch (`409` / empty patch), `SyncEngine` creates a `SyncConflictEntity` and surfaces a resolution dialog (**Keep Device Version** vs **Use Cloud Version**).
- **Financial & subscription records (`member_payments`, `expenses`, `subscription_requests`):** Append-only / server-authoritative RPCs; never overwritten by blind last-write-wins.
- **Zero/Flicker Dashboard Fix:** Dashboard cards observe a single coherent `combine(...)` Room snapshot flow. During refresh or network errors, the last-known-good snapshot remains rendered with a small refresh indicator instead of resetting values to zero.
