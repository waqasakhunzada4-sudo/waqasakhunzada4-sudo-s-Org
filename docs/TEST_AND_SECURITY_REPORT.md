# Test & Security Review Report

## 1. Safeguards Verified

- **Tenant Isolation & Role Boundaries:** PostgreSQL RLS enforces `is_gym_owner(gym_id)` on all gym operational tables. `user_roles` has zero client insert/update/delete policies, and `guard_gym_privileged_columns()` prevents gym owners from modifying `subscription_status`, `subscription_expires_at`, or `owner_id` via direct REST calls.
- **Hidden Invitation Codes & Server-Authoritative Pricing:** `invite_codes` has no `SELECT` policy for `gym_admin`. Codes are validated exclusively through `validate_invite_code` RPC, and `submit_subscription_request` recomputes `expected_amount` and `monthly_fee_snapshot` server-side.
- **Private Payment Receipts:** Stored in private bucket `payment-receipts` (`public = false`) under `gyms/<gym_id>/<request_id>.<ext>`. Only the owning gym owner and verified Super Admins can access receipts, and Super Admin previews use short-lived (120s) signed URLs.
- **Encrypted Token Storage & Least-Privilege Permissions:** Supabase JWTs are encrypted at rest with Android Keystore AES-256-GCM (`SecureTokenStore.kt`). Receipt selection uses the zero-permission Android Photo Picker (`PickVisualMedia`). No `service_role` key or DB password is present in the app.

## 2. Automated Test Cases (JVM / Robolectric)

- `ExampleRobolectricTest`: Verifies localized app name (`Gym Sales Tracker`).
- `GymTrackerBusinessLogicTest`:
  - Decimal-safe `BigDecimal` money arithmetic and `Rs.` PKR formatting (`8000.00` -> `Rs. 8,000`).
  - Phone normalization (`+92 300-1112233` -> `03001112233`).
  - Offline member + plan creation, outbox enqueueing, duplicate same-day attendance guard, partial payment + expense persistence, and coherent dashboard aggregate calculation.
  - Demo Data tagging & `deleteDemoDataOnly()` leaving real gym records untouched.

## 3. Known Environment Limitations

- Live Supabase SQL execution (`supabase_setup.sql`) and live device E2E testing against `gesuejakaujocdfnufmn.supabase.co` cannot be executed from this offline build sandbox; the user must paste and run `supabase_setup.sql` in the Supabase SQL Editor, run the one-time Super Admin bootstrap UUID block, and configure real bank details in Super Admin Settings.
- This workspace builds a native Android Kotlin/Compose APK (not Flutter/Dart).
