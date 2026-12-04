# Data Model & Role / Permission Matrix

## 1. PostgreSQL & Room Schema Summary

- **`profiles`** (`id` PK -> `auth.users`, `full_name`, `phone`, `email`, `preferred_language`)
- **`user_roles`** (`id` PK, `user_id` UNIQUE -> `auth.users`, `role` IN `gym_admin | super_admin`) — read-only for clients; written only by `handle_new_user()` trigger (`gym_admin`) or one-time SQL bootstrap (`super_admin`).
- **`gyms`** (`id`, `owner_id`, `name`, `phone`, `city`, `currency='PKR'`, `subscription_status`, `subscription_expires_at`, `expiry_alert_days`, `allow_duplicate_attendance_per_day`, `is_demo`, `version`, `deleted_at`) — protected by `guard_gym_privileged_columns()` trigger.
- **`membership_plans`** (`id`, `gym_id`, `name`, `duration_days`, `fee NUMERIC(12,2)`, `is_active`, `is_demo`, `version`, `deleted_at`)
- **`gym_members`** (`id`, `gym_id`, `full_name`, `phone`, `normalized_phone`, `join_date`, `plan_id`, `membership_start_date`, `membership_expiry_date`, `fee_amount NUMERIC(12,2)`, `discount_amount NUMERIC(12,2)`, `status`, `is_archived`, `is_demo`, `idempotency_key`, `version`, `deleted_at`)
- **`member_memberships`** (`id`, `gym_id`, `member_id`, `plan_id`, `start_date`, `expiry_date`, `fee`, `discount`, `net_fee`, `status`, `is_demo`, `idempotency_key`, `version`)
- **`attendance`** (`id`, `gym_id`, `member_id`, `recorded_at`, `attendance_date`, `recorded_by_user_id`, `device_id`, `session_label`, `is_demo`, `idempotency_key`)
- **`member_payments`** (`id`, `gym_id`, `member_id`, `amount NUMERIC(12,2)`, `discount_amount`, `due_amount`, `transaction_type`, `payment_method`, `paid_at`, `is_demo`, `idempotency_key`)
- **`expenses`** (`id`, `gym_id`, `category`, `amount NUMERIC(12,2)`, `expense_date`, `description`, `receipt_note`, `is_demo`, `idempotency_key`)
- **`platform_subscription_plans`** (`id`, `code`, `name`, `first_payment_amount`, `monthly_fee_amount`, `duration_days`, `is_public`, `is_active`) — seeded with `Standard plan` (`Rs. 8,000` / `Rs. 3,000`).
- **`invite_codes`** (`id`, `code`, `normalized_code`, `first_payment_amount`, `monthly_fee_amount`, `max_uses`, `used_count`, `expires_at`, `is_active`) — seeded with `GYM BODY 50`, `GYM BODY60`, `WAQAS 50`. RLS blocks all non-Super-Admin `SELECT` queries.
- **`invite_redemptions`** (`id`, `invite_code_id`, `code_snapshot`, `gym_id`, `redeemed_by_user_id`, `payment_request_id`, `redeemed_at`)
- **`subscription_requests` & `subscription_events`** — manual `bank_transfer` requests, `receipt_storage_path`, `status` (`pending | approved | rejected | resubmission_required`), and immutable decision history.
- **`app_settings`** — bank transfer instructions, support contact, language & expiry defaults.
- **`audit_logs`** — immutable log of role bootstrap, gym suspensions, plan/code edits, bank settings updates, and payment approvals/rejections.
- **Private Storage Bucket:** `payment-receipts` (`public = false`, 5 MB limit, `image/jpeg`, `image/png`, `image/webp`).

## 2. Role & Permission Matrix

| Capability | Gym Admin (`gym_admin`) | Super Admin (`super_admin`) |
|---|---|---|
| Own gym profile, members, plans, attendance, payments, expenses | Full CRUD (RLS `is_gym_owner(gym_id)`) | No direct private member/receipt browsing (privacy-safe counts via `get_platform_overview()`) |
| Another gym's members, financials, or receipts | **Blocked by PostgreSQL RLS** | N/A |
| View public subscription plans & bank instructions | Allowed (`is_public = true`) | Full read/write via RPC |
| View active hidden invite codes list | **Blocked by RLS** (can only validate single entered code via `validate_invite_code` RPC) | Full CRUD + redemption history |
| Submit manual bank-transfer payment request | Allowed via `submit_subscription_request` RPC (server computes amount) | N/A |
| Approve / reject payment requests & activate paid gym subscription | **Blocked** (trigger + RPC enforce `is_super_admin()`) | Allowed via `review_subscription_request` RPC + audit log |
| Suspend / activate gyms | **Blocked** | Allowed via `super_admin_set_gym_status` RPC + audit log |
| View private payment receipts | Own gym's uploaded receipts only | All receipts via short-lived (120s) signed URL |
| Promote self or others to `super_admin` | **Blocked** (`user_roles` has no client write policies) | One-time SQL Editor bootstrap only |
