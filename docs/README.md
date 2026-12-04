# Gym Sales Tracker — Setup & Handover Guide

> **Platform Note:** This workspace is a native Android project (**Kotlin + Jetpack Compose + Material 3 + Room + OkHttp/Supabase REST/Auth/Storage**) implementing every functional, security, offline-first, localization (English & Urdu RTL/LTR), and Supabase requirement from the specification.

---

## 1. Supabase Configuration

The app is pre-configured in `app/src/main/java/com/example/config/SupabaseConfig.kt` with your exact Supabase project URL and publishable/anon key:

- **Project URL:** `https://gesuejakaujocdfnufmn.supabase.co`
- **Publishable / Anon Key:** Included in `SupabaseConfig.kt` (client-safe).
- **Secrets Policy:** No `service_role` key, database password, or personal access token is embedded anywhere in the Android codebase, logs, or APK.

---

## 2. Executing `supabase_setup.sql` in Supabase Dashboard

Because this build environment cannot directly connect to your Supabase SQL instance, you must run `/supabase_setup.sql` once in your Supabase project:

1. Open [Supabase Dashboard](https://supabase.com/dashboard) and select project **`gesuejakaujocdfnufmn`**.
2. In the left sidebar, click **SQL Editor** -> **New query**.
3. Open `/supabase_setup.sql` from the workspace root, copy the entire script, paste it into the SQL Editor, and click **Run**.
4. Confirm the query completes without errors (`Success. No rows returned` or `COMMIT`).

---

## 3. One-Time Safe Super Admin Bootstrap

`super_admin` is **never** assignable from public sign-up or client forms. To promote your operator account:

1. Launch **Gym Sales Tracker** on Android and sign up once with your operator email/password (this creates a normal `gym_admin` user in `auth.users`).
2. In Supabase Dashboard -> **Authentication -> Users**, copy your user's **UUID**.
3. In **SQL Editor**, paste the bootstrap block from Section 8 of `supabase_setup.sql`, replace `'REPLACE_WITH_YOUR_AUTH_USER_UUID'` with your actual UUID, and run ONLY that block:

```sql
DO $$
DECLARE
    v_super_admin_uuid UUID := 'REPLACE_WITH_YOUR_AUTH_USER_UUID';
BEGIN
    INSERT INTO public.user_roles (user_id, role)
    VALUES (v_super_admin_uuid, 'super_admin')
    ON CONFLICT (user_id) DO UPDATE SET role = 'super_admin', updated_at = NOW();

    INSERT INTO public.audit_logs (actor_user_id, actor_role, action, target_type, target_id, reason)
    VALUES (v_super_admin_uuid, 'system', 'bootstrap_super_admin', 'user_roles', v_super_admin_uuid::TEXT, 'One-time SQL bootstrap');
END $$;
```

4. Sign out and sign back in inside the Android app—you will now enter the **Super Admin Control Panel**.

---

## 4. Verification Queries (Run in SQL Editor)

```sql
-- 1. Verify RLS is enabled on all public tables
SELECT tablename, rowsecurity FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename;

-- 2. Verify private receipt bucket (public MUST be false)
SELECT id, name, public, file_size_limit FROM storage.buckets WHERE id = 'payment-receipts';

-- 3. Verify seeded public plan & hidden invite codes
SELECT code, name, first_payment_amount, monthly_fee_amount, is_public FROM public.platform_subscription_plans;
SELECT code, first_payment_amount, monthly_fee_amount, is_active FROM public.invite_codes;

-- 4. Verify Super Admin assignment
SELECT ur.user_id, p.email, ur.role FROM public.user_roles ur LEFT JOIN public.profiles p ON p.id = ur.user_id;
```

---

## 5. Required Values You Still Need to Supply

1. **Super Admin Auth UUID:** Run the one-time SQL bootstrap after creating your first account.
2. **Real Bank Account Details:** Sign in as Super Admin -> **Platform** tab -> enter your real Bank Name, Account Title, Account/IBAN, Reference Instructions, and Support Contact (the database ships with clearly labelled placeholders).

---

## 6. Building & Installing the Android APK

```bash
# Debug APK
gradle :app:assembleDebug

# Release APK (with configured signing environment variables)
gradle :app:assembleRelease
```

APK output location: `app/build/outputs/apk/`
