-- ============================================================================
-- GYM SALES TRACKER — FINAL UPDATE MIGRATION (V3)
-- ============================================================================
-- Safe, idempotent migration:
--   1. Safely removes Attendance dependencies & table while preserving unrelated data.
--   2. Updates Standard Monthly & Standard Annual pricing + WAQAS 50 rules.
--   3. Adds locked subscription pricing, first-payment completion tracking,
--      paused/blocked/deleted account controls, and blocked_emails signup enforcement.
--   4. Updates Super Admin overview (8 metrics), account listing, payment history,
--      dynamic plan management, and full invite code management RPCs.
--   5. Preserves existing users, gyms, members, memberships, member_payments, expenses,
--      and financial/audit history.
-- ============================================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ----------------------------------------------------------------------------
-- 1. SAFELY REMOVE ATTENDANCE DEPENDENCIES & TABLE
-- ----------------------------------------------------------------------------

DROP POLICY IF EXISTS attendance_tenant_all ON public.attendance;
DROP TRIGGER IF EXISTS trg_attendance_version ON public.attendance;
DROP INDEX IF EXISTS public.idx_attendance_gym_date;
DROP INDEX IF EXISTS public.uq_attendance_idempotency;
DROP TABLE IF EXISTS public.attendance CASCADE;

ALTER TABLE public.gyms
    DROP COLUMN IF EXISTS allow_duplicate_attendance_per_day;

CREATE OR REPLACE FUNCTION public.delete_demo_data_for_gym(p_gym_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT (public.is_gym_owner(p_gym_id) OR public.is_super_admin()) THEN
        RAISE EXCEPTION 'Unauthorized' USING ERRCODE = '42501';
    END IF;

    DELETE FROM public.member_payments WHERE gym_id = p_gym_id AND is_demo = TRUE;
    DELETE FROM public.expenses WHERE gym_id = p_gym_id AND is_demo = TRUE;
    DELETE FROM public.member_memberships WHERE gym_id = p_gym_id AND is_demo = TRUE;
    DELETE FROM public.gym_members WHERE gym_id = p_gym_id AND is_demo = TRUE;
    DELETE FROM public.membership_plans WHERE gym_id = p_gym_id AND is_demo = TRUE;
END;
$$;

-- ----------------------------------------------------------------------------
-- 2. SCHEMA ADDITIONS FOR PLANS, INVITE CODES, GYMS, REQUESTS, & BLOCKED EMAILS
-- ----------------------------------------------------------------------------

-- 2.1 platform_subscription_plans dynamic pricing & cycle fields
ALTER TABLE public.platform_subscription_plans
    ADD COLUMN IF NOT EXISTS billing_cycle TEXT NOT NULL DEFAULT 'monthly',
    ADD COLUMN IF NOT EXISTS original_price NUMERIC(12, 2) NOT NULL DEFAULT 8000.00,
    ADD COLUMN IF NOT EXISTS discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS applicable_invite_code TEXT;

ALTER TABLE public.platform_subscription_plans
    DROP CONSTRAINT IF EXISTS platform_plans_billing_cycle_check;
ALTER TABLE public.platform_subscription_plans
    ADD CONSTRAINT platform_plans_billing_cycle_check
    CHECK (billing_cycle IN ('monthly', 'annual', 'custom'));

-- 2.2 invite_codes monthly + annual + discount fields
ALTER TABLE public.invite_codes
    ADD COLUMN IF NOT EXISTS annual_original_price NUMERIC(12, 2) NOT NULL DEFAULT 36000.00,
    ADD COLUMN IF NOT EXISTS annual_final_price NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00;

-- 2.3 gyms locked subscription pricing, pause/block support, first-payment completion
ALTER TABLE public.gyms
    ADD COLUMN IF NOT EXISTS subscription_billing_cycle TEXT NOT NULL DEFAULT 'monthly',
    ADD COLUMN IF NOT EXISTS has_completed_first_payment BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS locked_plan_name TEXT,
    ADD COLUMN IF NOT EXISTS locked_first_payment_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS locked_monthly_fee_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS locked_annual_amount NUMERIC(12, 2),
    ADD COLUMN IF NOT EXISTS locked_invite_code TEXT,
    ADD COLUMN IF NOT EXISTS is_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS blocked_reason TEXT,
    ADD COLUMN IF NOT EXISTS blocked_at TIMESTAMPTZ;

ALTER TABLE public.gyms
    DROP CONSTRAINT IF EXISTS gyms_subscription_status_check;
ALTER TABLE public.gyms
    ADD CONSTRAINT gyms_subscription_status_check
    CHECK (subscription_status IN ('trial', 'pending', 'active', 'expired', 'paused', 'blocked', 'suspended'));

-- 2.4 subscription_requests full audit/pricing snapshot fields
ALTER TABLE public.subscription_requests
    ADD COLUMN IF NOT EXISTS billing_cycle TEXT NOT NULL DEFAULT 'monthly',
    ADD COLUMN IF NOT EXISTS original_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS savings_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS duration_days INTEGER NOT NULL DEFAULT 30,
    ADD COLUMN IF NOT EXISTS is_renewal BOOLEAN NOT NULL DEFAULT FALSE;

-- 2.5 blocked_emails table to prevent blocked accounts from re-registering
CREATE TABLE IF NOT EXISTS public.blocked_emails (
    email_normalized TEXT PRIMARY KEY,
    reason TEXT NOT NULL DEFAULT '',
    blocked_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    blocked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.blocked_emails ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.blocked_emails FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.blocked_emails TO authenticated;

DROP POLICY IF EXISTS blocked_emails_super_only ON public.blocked_emails;
CREATE POLICY blocked_emails_super_only ON public.blocked_emails
    FOR SELECT USING (public.is_super_admin());

-- ----------------------------------------------------------------------------
-- 3. EXACT PRICING SEED & BACKFILL OF EXISTING ACTIVE GYMS
-- ----------------------------------------------------------------------------

-- Standard Monthly (Rs. 8,000 first / Rs. 3,000 monthly renewal)
INSERT INTO public.platform_subscription_plans (
    code, name, billing_cycle, original_price, first_payment_amount, monthly_fee_amount,
    discount_percentage, duration_days, is_public, is_active, description
) VALUES (
    'standard_plan',
    'Monthly Plan',
    'monthly',
    8000.00,
    8000.00,
    3000.00,
    0.00,
    30,
    TRUE,
    TRUE,
    'First Payment Rs. 8,000 • Monthly Renewal Rs. 3,000'
)
ON CONFLICT (code) DO UPDATE
    SET name = EXCLUDED.name,
        billing_cycle = EXCLUDED.billing_cycle,
        original_price = EXCLUDED.original_price,
        first_payment_amount = EXCLUDED.first_payment_amount,
        monthly_fee_amount = EXCLUDED.monthly_fee_amount,
        discount_percentage = EXCLUDED.discount_percentage,
        duration_days = EXCLUDED.duration_days,
        is_public = TRUE,
        is_active = TRUE,
        description = EXCLUDED.description;

-- Standard Annual (Original Rs. 36,000 -> Final Rs. 25,000, 30.56% discount, 12 months)
INSERT INTO public.platform_subscription_plans (
    code, name, billing_cycle, original_price, first_payment_amount, monthly_fee_amount,
    discount_percentage, duration_days, is_public, is_active, description
) VALUES (
    'standard_annual',
    'Annual Plan',
    'annual',
    36000.00,
    25000.00,
    0.00,
    30.56,
    365,
    TRUE,
    TRUE,
    '12 Months Advance • Save Rs. 11,000 (30.56% off)'
)
ON CONFLICT (code) DO UPDATE
    SET name = EXCLUDED.name,
        billing_cycle = EXCLUDED.billing_cycle,
        original_price = EXCLUDED.original_price,
        first_payment_amount = EXCLUDED.first_payment_amount,
        monthly_fee_amount = EXCLUDED.monthly_fee_amount,
        discount_percentage = EXCLUDED.discount_percentage,
        duration_days = EXCLUDED.duration_days,
        is_public = TRUE,
        is_active = TRUE,
        description = EXCLUDED.description;

-- Exact WAQAS 50 invite code (Monthly: 4,000 first / 1,500 renewal; Annual: 36,000 -> 12,000 / 66.67%)
INSERT INTO public.invite_codes (
    code, normalized_code, plan_id, first_payment_amount, monthly_fee_amount,
    annual_original_price, annual_final_price, discount_percentage, is_active, notes
) VALUES (
    'WAQAS 50',
    'WAQAS50',
    NULL,
    4000.00,
    1500.00,
    36000.00,
    12000.00,
    66.67,
    TRUE,
    'Official partner code: Monthly Rs. 4,000 first / Rs. 1,500 renewal; Annual Rs. 12,000 (66.67% off)'
)
ON CONFLICT (normalized_code) DO UPDATE
    SET plan_id = NULL,
        first_payment_amount = 4000.00,
        monthly_fee_amount = 1500.00,
        annual_original_price = 36000.00,
        annual_final_price = 12000.00,
        discount_percentage = 66.67,
        is_active = TRUE,
        notes = EXCLUDED.notes,
        version = public.invite_codes.version + 1;

-- Backfill existing gyms that already completed an approved subscription payment
-- so they never get charged or shown the first-payment amount again!
UPDATE public.gyms g
SET has_completed_first_payment = TRUE,
    subscription_billing_cycle = COALESCE(
        (SELECT CASE WHEN sr.duration_days >= 360 OR p.billing_cycle = 'annual' THEN 'annual' ELSE 'monthly' END
         FROM public.subscription_requests sr
         JOIN public.platform_subscription_plans p ON p.id = sr.plan_id
         WHERE sr.gym_id = g.id AND sr.status = 'approved'
         ORDER BY COALESCE(sr.reviewed_at, sr.created_at) DESC
         LIMIT 1),
        g.subscription_billing_cycle
    ),
    locked_plan_name = COALESCE(
        g.locked_plan_name,
        (SELECT p.name
         FROM public.subscription_requests sr
         JOIN public.platform_subscription_plans p ON p.id = sr.plan_id
         WHERE sr.gym_id = g.id AND sr.status = 'approved'
         ORDER BY COALESCE(sr.reviewed_at, sr.created_at) DESC
         LIMIT 1)
    ),
    locked_monthly_fee_amount = COALESCE(
        g.locked_monthly_fee_amount,
        (SELECT sr.monthly_fee_snapshot
         FROM public.subscription_requests sr
         WHERE sr.gym_id = g.id AND sr.status = 'approved'
         ORDER BY COALESCE(sr.reviewed_at, sr.created_at) DESC
         LIMIT 1)
    ),
    locked_invite_code = COALESCE(
        g.locked_invite_code,
        (SELECT sr.applied_invite_code
         FROM public.subscription_requests sr
         WHERE sr.gym_id = g.id AND sr.status = 'approved' AND sr.applied_invite_code IS NOT NULL
         ORDER BY COALESCE(sr.reviewed_at, sr.created_at) DESC
         LIMIT 1)
    )
WHERE g.subscription_status = 'active'
   OR EXISTS (SELECT 1 FROM public.subscription_requests sr WHERE sr.gym_id = g.id AND sr.status = 'approved');

-- ----------------------------------------------------------------------------
-- 4. SECURITY GUARDS & BLOCKED ACCOUNT ENFORCEMENT
-- ----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.is_user_blocked()
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        auth.uid() IS NOT NULL AND (
            EXISTS (
                SELECT 1 FROM public.profiles p
                WHERE p.id = auth.uid() AND p.is_active = FALSE
            )
            OR EXISTS (
                SELECT 1 FROM public.blocked_emails b
                WHERE b.email_normalized = LOWER(TRIM(COALESCE(auth.jwt() ->> 'email', '')))
            )
            OR EXISTS (
                SELECT 1 FROM public.gyms g
                WHERE g.owner_id = auth.uid()
                  AND g.deleted_at IS NULL
                  AND (g.is_blocked = TRUE OR g.subscription_status = 'blocked')
            )
        );
$$;

CREATE OR REPLACE FUNCTION public.is_gym_owner(p_gym_id UUID)
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.gyms g
        WHERE g.id = p_gym_id
          AND g.owner_id = auth.uid()
          AND g.deleted_at IS NULL
          AND g.is_blocked = FALSE
          AND g.subscription_status <> 'blocked'
          AND NOT public.is_user_blocked()
    );
$$;

-- Prevent blocked emails from registering again via auth.users signup
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_email_norm TEXT := LOWER(TRIM(COALESCE(NEW.email, '')));
    v_block_reason TEXT;
BEGIN
    SELECT reason INTO v_block_reason
    FROM public.blocked_emails
    WHERE email_normalized = v_email_norm
    LIMIT 1;

    IF FOUND THEN
        RAISE EXCEPTION 'ACCOUNT_BLOCKED: This email address is blocked from registration. %', COALESCE(v_block_reason, '')
            USING ERRCODE = '42501';
    END IF;

    INSERT INTO public.profiles (id, full_name, phone, email)
    VALUES (
        NEW.id,
        COALESCE(NEW.raw_user_meta_data ->> 'full_name', ''),
        COALESCE(NEW.raw_user_meta_data ->> 'phone', ''),
        COALESCE(NEW.email, '')
    )
    ON CONFLICT (id) DO UPDATE
        SET email = EXCLUDED.email,
            updated_at = NOW();

    INSERT INTO public.user_roles (user_id, role)
    VALUES (NEW.id, 'gym_admin')
    ON CONFLICT (user_id) DO NOTHING;

    RETURN NEW;
END;
$$;

-- Check account access after login / session restore
CREATE OR REPLACE FUNCTION public.check_my_account_access()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_email TEXT := LOWER(TRIM(COALESCE(auth.jwt() ->> 'email', '')));
    v_profile public.profiles;
    v_blocked_row public.blocked_emails;
    v_blocked_gym public.gyms;
    v_active_gym_count INTEGER := 0;
    v_deleted_gym_count INTEGER := 0;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('allowed', FALSE, 'is_blocked', FALSE, 'is_deleted', FALSE, 'reason', 'Not authenticated');
    END IF;

    IF public.is_super_admin() THEN
        RETURN jsonb_build_object('allowed', TRUE, 'is_blocked', FALSE, 'is_deleted', FALSE, 'reason', '');
    END IF;

    SELECT * INTO v_blocked_row FROM public.blocked_emails WHERE email_normalized = v_email LIMIT 1;
    IF FOUND THEN
        RETURN jsonb_build_object('allowed', FALSE, 'is_blocked', TRUE, 'is_deleted', FALSE, 'reason', COALESCE(NULLIF(v_blocked_row.reason, ''), 'Your account has been blocked by the administrator.'));
    END IF;

    SELECT * INTO v_blocked_gym
    FROM public.gyms
    WHERE owner_id = v_uid AND deleted_at IS NULL AND (is_blocked = TRUE OR subscription_status = 'blocked')
    LIMIT 1;
    IF FOUND THEN
        RETURN jsonb_build_object('allowed', FALSE, 'is_blocked', TRUE, 'is_deleted', FALSE, 'reason', COALESCE(NULLIF(v_blocked_gym.blocked_reason, ''), 'Your account has been blocked by the administrator.'));
    END IF;

    SELECT * INTO v_profile FROM public.profiles WHERE id = v_uid LIMIT 1;
    SELECT COUNT(*) INTO v_active_gym_count FROM public.gyms WHERE owner_id = v_uid AND deleted_at IS NULL;
    SELECT COUNT(*) INTO v_deleted_gym_count FROM public.gyms WHERE owner_id = v_uid AND deleted_at IS NOT NULL;

    IF (v_profile.id IS NOT NULL AND v_profile.is_active = FALSE) OR (v_active_gym_count = 0 AND v_deleted_gym_count > 0) THEN
        RETURN jsonb_build_object('allowed', FALSE, 'is_blocked', FALSE, 'is_deleted', TRUE, 'reason', 'Your account has been deactivated by the administrator.');
    END IF;

    RETURN jsonb_build_object('allowed', TRUE, 'is_blocked', FALSE, 'is_deleted', FALSE, 'reason', '');
END;
$$;

-- Protect all privileged gym columns
CREATE OR REPLACE FUNCTION public.guard_gym_privileged_columns()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_super_admin() THEN
        IF NEW.owner_id IS DISTINCT FROM OLD.owner_id
           OR NEW.subscription_status IS DISTINCT FROM OLD.subscription_status
           OR NEW.current_plan_id IS DISTINCT FROM OLD.current_plan_id
           OR NEW.subscription_billing_cycle IS DISTINCT FROM OLD.subscription_billing_cycle
           OR NEW.has_completed_first_payment IS DISTINCT FROM OLD.has_completed_first_payment
           OR NEW.locked_plan_name IS DISTINCT FROM OLD.locked_plan_name
           OR NEW.locked_first_payment_amount IS DISTINCT FROM OLD.locked_first_payment_amount
           OR NEW.locked_monthly_fee_amount IS DISTINCT FROM OLD.locked_monthly_fee_amount
           OR NEW.locked_annual_amount IS DISTINCT FROM OLD.locked_annual_amount
           OR NEW.locked_invite_code IS DISTINCT FROM OLD.locked_invite_code
           OR NEW.subscription_started_at IS DISTINCT FROM OLD.subscription_started_at
           OR NEW.subscription_expires_at IS DISTINCT FROM OLD.subscription_expires_at
           OR NEW.suspension_reason IS DISTINCT FROM OLD.suspension_reason
           OR NEW.suspended_at IS DISTINCT FROM OLD.suspended_at
           OR NEW.is_blocked IS DISTINCT FROM OLD.is_blocked
           OR NEW.blocked_reason IS DISTINCT FROM OLD.blocked_reason
           OR NEW.blocked_at IS DISTINCT FROM OLD.blocked_at THEN
            RAISE EXCEPTION 'Forbidden: Only Super Admin can modify gym subscription, lock, block, or ownership state'
                USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

-- ----------------------------------------------------------------------------
-- 5. SUBSCRIPTION PRICING, INVITE VALIDATION, SUBMISSION, & APPROVAL RPCs
-- ----------------------------------------------------------------------------

DROP FUNCTION IF EXISTS public.validate_invite_code(TEXT, UUID);
DROP FUNCTION IF EXISTS public.validate_invite_code(TEXT, UUID, UUID);

CREATE OR REPLACE FUNCTION public.validate_invite_code(
    p_code TEXT,
    p_gym_id UUID,
    p_plan_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_norm TEXT := public.normalize_invite_code(p_code);
    v_invite public.invite_codes;
    v_plan public.platform_subscription_plans;
    v_gym public.gyms;
    v_is_renewal BOOLEAN := FALSE;
    v_orig NUMERIC(12, 2);
    v_final NUMERIC(12, 2);
    v_monthly NUMERIC(12, 2);
    v_savings NUMERIC(12, 2);
    v_discount_pct NUMERIC(5, 2);
BEGIN
    IF v_uid IS NULL OR NOT public.is_gym_owner(p_gym_id) THEN
        RAISE EXCEPTION 'Unauthorized gym access' USING ERRCODE = '42501';
    END IF;

    IF v_norm = '' THEN
        RETURN jsonb_build_object('valid', FALSE, 'message', 'Please enter an invitation code');
    END IF;

    SELECT * INTO v_invite
    FROM public.invite_codes
    WHERE normalized_code = v_norm
    LIMIT 1;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('valid', FALSE, 'message', 'Invalid invitation code');
    END IF;

    IF NOT v_invite.is_active THEN
        RETURN jsonb_build_object('valid', FALSE, 'message', 'This invitation code is disabled');
    END IF;

    IF v_invite.expires_at IS NOT NULL AND v_invite.expires_at < NOW() THEN
        RETURN jsonb_build_object('valid', FALSE, 'message', 'This invitation code has expired');
    END IF;

    IF v_invite.max_uses IS NOT NULL AND v_invite.used_count >= v_invite.max_uses THEN
        IF NOT EXISTS (
            SELECT 1 FROM public.invite_redemptions r
            WHERE r.invite_code_id = v_invite.id AND r.gym_id = p_gym_id
        ) THEN
            RETURN jsonb_build_object('valid', FALSE, 'message', 'This invitation code has reached its usage limit');
        END IF;
    END IF;

    SELECT * INTO v_gym FROM public.gyms WHERE id = p_gym_id;

    IF p_plan_id IS NOT NULL THEN
        SELECT * INTO v_plan FROM public.platform_subscription_plans WHERE id = p_plan_id;
        IF FOUND AND v_invite.plan_id IS NOT NULL AND v_invite.plan_id <> v_plan.id THEN
            RETURN jsonb_build_object('valid', FALSE, 'message', 'This invitation code is not applicable to the selected plan');
        END IF;
    END IF;

    v_is_renewal := COALESCE(v_gym.has_completed_first_payment, FALSE)
        AND COALESCE(v_plan.billing_cycle, 'monthly') = 'monthly';

    IF COALESCE(v_plan.billing_cycle, 'monthly') = 'annual' THEN
        v_orig := COALESCE(NULLIF(v_plan.original_price, 0), v_invite.annual_original_price, 36000.00);
        v_final := COALESCE(
            v_invite.annual_final_price,
            ROUND(v_orig * (1.0 - COALESCE(v_invite.discount_percentage, 0) / 100.0), 2)
        );
        v_monthly := 0.00;
        v_savings := GREATEST(v_orig - v_final, 0.00);
        v_discount_pct := CASE
            WHEN v_orig > 0 THEN ROUND((v_savings / v_orig) * 100.0, 2)
            ELSE COALESCE(v_invite.discount_percentage, 0.00)
        END;
    ELSE
        v_orig := CASE
            WHEN v_is_renewal THEN COALESCE(NULLIF(v_plan.monthly_fee_amount, 0), 3000.00)
            ELSE COALESCE(NULLIF(v_plan.original_price, 0), 8000.00)
        END;
        v_monthly := v_invite.monthly_fee_amount;
        v_final := CASE WHEN v_is_renewal THEN v_monthly ELSE v_invite.first_payment_amount END;
        v_savings := GREATEST(v_orig - v_final, 0.00);
        v_discount_pct := CASE
            WHEN v_orig > 0 THEN ROUND((v_savings / v_orig) * 100.0, 2)
            ELSE COALESCE(v_invite.discount_percentage, 0.00)
        END;
    END IF;

    RETURN jsonb_build_object(
        'valid', TRUE,
        'invite_code_id', v_invite.id,
        'code', v_invite.code,
        'plan_id', v_invite.plan_id,
        'first_payment_amount', v_final,
        'monthly_fee_amount', v_monthly,
        'monthly_first_payment', v_invite.first_payment_amount,
        'monthly_renewal_amount', v_invite.monthly_fee_amount,
        'annual_original_price', v_invite.annual_original_price,
        'annual_final_price', COALESCE(v_invite.annual_final_price, ROUND(v_invite.annual_original_price * (1.0 - COALESCE(v_invite.discount_percentage, 0) / 100.0), 2)),
        'discount_percentage', v_discount_pct,
        'savings_amount', v_savings,
        'message', 'Invitation code ' || v_invite.code || ' applied'
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.submit_subscription_request(
    p_gym_id UUID,
    p_plan_id UUID,
    p_payer_name TEXT,
    p_payer_phone TEXT,
    p_receipt_storage_path TEXT,
    p_receipt_mime_type TEXT DEFAULT 'image/jpeg',
    p_receipt_file_size BIGINT DEFAULT 0,
    p_invite_code TEXT DEFAULT NULL,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS public.subscription_requests
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_gym public.gyms;
    v_plan public.platform_subscription_plans;
    v_invite public.invite_codes;
    v_expected_amount NUMERIC(12, 2);
    v_monthly_fee NUMERIC(12, 2);
    v_original_amount NUMERIC(12, 2);
    v_discount_pct NUMERIC(5, 2) := 0.00;
    v_savings_amount NUMERIC(12, 2) := 0.00;
    v_duration_days INTEGER := 30;
    v_billing_cycle TEXT := 'monthly';
    v_is_renewal BOOLEAN := FALSE;
    v_invite_id UUID := NULL;
    v_applied_code TEXT := NULL;
    v_norm_code TEXT := public.normalize_invite_code(p_invite_code);
    v_req public.subscription_requests;
BEGIN
    IF v_uid IS NULL OR NOT public.is_gym_owner(p_gym_id) THEN
        RAISE EXCEPTION 'Unauthorized gym access' USING ERRCODE = '42501';
    END IF;

    IF p_idempotency_key IS NOT NULL THEN
        SELECT * INTO v_req FROM public.subscription_requests WHERE idempotency_key = p_idempotency_key LIMIT 1;
        IF FOUND THEN
            RETURN v_req;
        END IF;
    END IF;

    IF LENGTH(TRIM(COALESCE(p_payer_name, ''))) < 2 THEN
        RAISE EXCEPTION 'Payer name is required' USING ERRCODE = '22023';
    END IF;

    IF LENGTH(TRIM(COALESCE(p_payer_phone, ''))) < 6 THEN
        RAISE EXCEPTION 'Valid payer phone number is required' USING ERRCODE = '22023';
    END IF;

    IF COALESCE(p_receipt_storage_path, '') NOT LIKE ('gyms/' || p_gym_id::TEXT || '/%') THEN
        RAISE EXCEPTION 'Invalid private receipt storage path' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_gym FROM public.gyms WHERE id = p_gym_id FOR UPDATE;
    IF NOT FOUND OR v_gym.deleted_at IS NOT NULL OR v_gym.is_blocked OR v_gym.subscription_status = 'blocked' THEN
        RAISE EXCEPTION 'Account unavailable or blocked' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_plan
    FROM public.platform_subscription_plans
    WHERE id = p_plan_id AND is_active = TRUE
    LIMIT 1;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Selected subscription plan is unavailable' USING ERRCODE = '22023';
    END IF;

    v_billing_cycle := COALESCE(v_plan.billing_cycle, 'monthly');
    v_duration_days := COALESCE(v_plan.duration_days, 30);

    -- Active 12-month Annual subscribers do not pay monthly fees during active 12 months
    IF v_gym.subscription_billing_cycle = 'annual'
       AND v_gym.subscription_status = 'active'
       AND v_gym.subscription_expires_at IS NOT NULL
       AND v_gym.subscription_expires_at > NOW()
       AND v_billing_cycle = 'monthly' THEN
        RAISE EXCEPTION 'Your 12-month Annual plan is active until %; monthly payments are not required.', v_gym.subscription_expires_at::DATE
            USING ERRCODE = '22023';
    END IF;

    v_is_renewal := COALESCE(v_gym.has_completed_first_payment, FALSE) AND v_billing_cycle = 'monthly';

    -- If gym owner already locked an invite code via previous approved subscription, preserve it for monthly renewals unless a new code is explicitly supplied
    IF v_norm_code = '' AND v_is_renewal AND NULLIF(TRIM(COALESCE(v_gym.locked_invite_code, '')), '') IS NOT NULL THEN
        v_applied_code := v_gym.locked_invite_code;
    END IF;

    IF v_norm_code <> '' THEN
        SELECT * INTO v_invite
        FROM public.invite_codes
        WHERE normalized_code = v_norm_code
          AND is_active = TRUE
          AND (expires_at IS NULL OR expires_at >= NOW())
        LIMIT 1;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Invalid or expired invitation code' USING ERRCODE = '22023';
        END IF;

        IF v_invite.max_uses IS NOT NULL AND v_invite.used_count >= v_invite.max_uses THEN
            IF NOT EXISTS (
                SELECT 1 FROM public.invite_redemptions r
                WHERE r.invite_code_id = v_invite.id AND r.gym_id = p_gym_id
            ) THEN
                RAISE EXCEPTION 'Invitation code has reached its usage limit' USING ERRCODE = '22023';
            END IF;
        END IF;

        IF v_invite.plan_id IS NOT NULL AND v_invite.plan_id <> v_plan.id THEN
            RAISE EXCEPTION 'Invitation code does not apply to the selected plan' USING ERRCODE = '22023';
        END IF;

        v_invite_id := v_invite.id;
        v_applied_code := v_invite.code;

        IF v_billing_cycle = 'annual' THEN
            v_original_amount := COALESCE(NULLIF(v_plan.original_price, 0), v_invite.annual_original_price, 36000.00);
            v_expected_amount := COALESCE(
                v_invite.annual_final_price,
                ROUND(v_original_amount * (1.0 - COALESCE(v_invite.discount_percentage, 0) / 100.0), 2)
            );
            v_monthly_fee := 0.00;
        ELSE
            v_original_amount := CASE
                WHEN v_is_renewal THEN COALESCE(NULLIF(v_plan.monthly_fee_amount, 0), 3000.00)
                ELSE COALESCE(NULLIF(v_plan.original_price, 0), v_plan.first_payment_amount)
            END;
            v_monthly_fee := v_invite.monthly_fee_amount;
            v_expected_amount := CASE WHEN v_is_renewal THEN v_monthly_fee ELSE v_invite.first_payment_amount END;
        END IF;
    ELSE
        -- Check plan-configured invite code restriction if any
        IF v_plan.applicable_invite_code IS NOT NULL AND TRIM(v_plan.applicable_invite_code) <> '' THEN
            RAISE EXCEPTION 'Plan requires invitation code %', v_plan.applicable_invite_code USING ERRCODE = '22023';
        END IF;

        IF v_billing_cycle = 'annual' THEN
            v_original_amount := COALESCE(NULLIF(v_plan.original_price, 0), 36000.00);
            v_expected_amount := v_plan.first_payment_amount;
            v_monthly_fee := 0.00;
        ELSIF v_is_renewal THEN
            -- Existing paid customer renewing: NEVER charge first_payment again; preserve locked monthly fee if same gym lock applies
            v_monthly_fee := COALESCE(
                CASE WHEN v_gym.locked_monthly_fee_amount IS NOT NULL AND (v_gym.current_plan_id = v_plan.id OR v_gym.locked_invite_code IS NOT NULL)
                     THEN v_gym.locked_monthly_fee_amount ELSE NULL END,
                v_plan.monthly_fee_amount
            );
            v_original_amount := COALESCE(NULLIF(v_plan.monthly_fee_amount, 0), v_monthly_fee);
            v_expected_amount := v_monthly_fee;
        ELSE
            v_original_amount := COALESCE(NULLIF(v_plan.original_price, 0), v_plan.first_payment_amount);
            v_expected_amount := v_plan.first_payment_amount;
            v_monthly_fee := v_plan.monthly_fee_amount;
        END IF;
    END IF;

    v_savings_amount := GREATEST(COALESCE(v_original_amount, v_expected_amount) - v_expected_amount, 0.00);
    v_discount_pct := CASE
        WHEN COALESCE(v_original_amount, 0) > 0 THEN ROUND((v_savings_amount / v_original_amount) * 100.0, 2)
        ELSE COALESCE(v_plan.discount_percentage, 0.00)
    END;

    INSERT INTO public.subscription_requests (
        gym_id, requester_user_id, plan_id, invite_code_id, applied_invite_code,
        expected_amount, monthly_fee_snapshot, billing_cycle, original_amount,
        discount_percentage, savings_amount, duration_days, is_renewal,
        payer_name, payer_phone, payment_method, receipt_storage_path,
        receipt_mime_type, receipt_file_size, status, idempotency_key
    ) VALUES (
        p_gym_id, v_uid, v_plan.id, v_invite_id, v_applied_code,
        v_expected_amount, v_monthly_fee, v_billing_cycle, v_original_amount,
        v_discount_pct, v_savings_amount, v_duration_days, v_is_renewal,
        TRIM(p_payer_name), TRIM(p_payer_phone), 'bank_transfer', p_receipt_storage_path,
        p_receipt_mime_type, p_receipt_file_size, 'pending', p_idempotency_key
    )
    RETURNING * INTO v_req;

    INSERT INTO public.subscription_events (
        subscription_request_id, gym_id, actor_user_id, previous_status, new_status, decision_reason, metadata
    ) VALUES (
        v_req.id, p_gym_id, v_uid, NULL, 'pending',
        CASE WHEN v_is_renewal THEN 'Submitted monthly renewal payment receipt' ELSE 'Submitted subscription payment receipt' END,
        jsonb_build_object(
            'expected_amount', v_expected_amount,
            'monthly_fee', v_monthly_fee,
            'billing_cycle', v_billing_cycle,
            'applied_invite_code', v_applied_code,
            'is_renewal', v_is_renewal
        )
    );

    RETURN v_req;
END;
$$;

CREATE OR REPLACE FUNCTION public.review_subscription_request(
    p_request_id UUID,
    p_decision TEXT,
    p_reason TEXT DEFAULT ''
)
RETURNS public.subscription_requests
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_req public.subscription_requests;
    v_plan public.platform_subscription_plans;
    v_prev_status TEXT;
    v_days INTEGER := 30;
    v_cycle TEXT := 'monthly';
    v_new_expiry TIMESTAMPTZ;
    v_already_redeemed BOOLEAN := FALSE;
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    IF p_decision NOT IN ('approved', 'rejected', 'resubmission_required') THEN
        RAISE EXCEPTION 'Invalid decision state' USING ERRCODE = '22023';
    END IF;

    SELECT * INTO v_req
    FROM public.subscription_requests
    WHERE id = p_request_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Subscription request not found' USING ERRCODE = 'P0002';
    END IF;

    v_prev_status := v_req.status;
    IF v_prev_status = 'approved' AND p_decision = 'approved' THEN
        RETURN v_req;
    END IF;

    UPDATE public.subscription_requests
    SET status = p_decision,
        reviewer_user_id = v_uid,
        reviewer_notes = COALESCE(p_reason, ''),
        reviewed_at = NOW(),
        version = version + 1
    WHERE id = p_request_id
    RETURNING * INTO v_req;

    IF p_decision = 'approved' THEN
        SELECT * INTO v_plan FROM public.platform_subscription_plans WHERE id = v_req.plan_id;
        v_days := COALESCE(NULLIF(v_req.duration_days, 0), v_plan.duration_days, 30);
        v_cycle := COALESCE(NULLIF(v_req.billing_cycle, ''), v_plan.billing_cycle, 'monthly');

        SELECT CASE
            WHEN v_cycle = 'annual' OR v_days >= 360
                THEN GREATEST(COALESCE(subscription_expires_at, NOW()), NOW()) + INTERVAL '12 months'
            ELSE GREATEST(COALESCE(subscription_expires_at, NOW()), NOW()) + MAKE_INTERVAL(days => v_days)
        END INTO v_new_expiry
        FROM public.gyms WHERE id = v_req.gym_id;

        UPDATE public.gyms
        SET subscription_status = 'active',
            current_plan_id = v_req.plan_id,
            subscription_billing_cycle = v_cycle,
            has_completed_first_payment = TRUE,
            locked_plan_name = COALESCE(v_plan.name, locked_plan_name),
            locked_first_payment_amount = CASE
                WHEN v_req.is_renewal THEN COALESCE(locked_first_payment_amount, v_req.expected_amount)
                ELSE v_req.expected_amount
            END,
            locked_monthly_fee_amount = CASE
                WHEN v_cycle = 'monthly' THEN v_req.monthly_fee_snapshot
                ELSE locked_monthly_fee_amount
            END,
            locked_annual_amount = CASE
                WHEN v_cycle = 'annual' THEN v_req.expected_amount
                ELSE locked_annual_amount
            END,
            locked_invite_code = COALESCE(NULLIF(v_req.applied_invite_code, ''), locked_invite_code),
            subscription_started_at = COALESCE(subscription_started_at, NOW()),
            subscription_expires_at = v_new_expiry,
            suspension_reason = NULL,
            suspended_at = NULL
        WHERE id = v_req.gym_id;

        IF v_req.invite_code_id IS NOT NULL THEN
            SELECT EXISTS (
                SELECT 1 FROM public.invite_redemptions
                WHERE invite_code_id = v_req.invite_code_id AND gym_id = v_req.gym_id
            ) INTO v_already_redeemed;

            IF NOT v_already_redeemed THEN
                INSERT INTO public.invite_redemptions (
                    invite_code_id, code_snapshot, gym_id, redeemed_by_user_id, payment_request_id
                ) VALUES (
                    v_req.invite_code_id, COALESCE(v_req.applied_invite_code, ''), v_req.gym_id, v_req.requester_user_id, v_req.id
                )
                ON CONFLICT (invite_code_id, gym_id) DO NOTHING;

                UPDATE public.invite_codes
                SET used_count = used_count + 1
                WHERE id = v_req.invite_code_id;
            END IF;
        END IF;
    END IF;

    INSERT INTO public.subscription_events (
        subscription_request_id, gym_id, actor_user_id, previous_status, new_status, decision_reason
    ) VALUES (
        v_req.id, v_req.gym_id, v_uid, v_prev_status, p_decision, COALESCE(p_reason, '')
    );

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, gym_id, reason, details
    ) VALUES (
        v_uid, 'super_admin', 'subscription_request_' || p_decision, 'subscription_request', v_req.id::TEXT, v_req.gym_id,
        COALESCE(p_reason, ''),
        jsonb_build_object(
            'amount', v_req.expected_amount,
            'billing_cycle', v_cycle,
            'is_renewal', v_req.is_renewal,
            'payer_name', v_req.payer_name
        )
    );

    RETURN v_req;
END;
$$;

-- ----------------------------------------------------------------------------
-- 6. SUPER ADMIN DASHBOARD OVERVIEW, ACCOUNTS, PLANS, & INVITE CODE RPCs
-- ----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.get_platform_overview()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    RETURN jsonb_build_object(
        'total_gyms', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE),
        'active_paid_gyms', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND subscription_status = 'active' AND is_blocked = FALSE),
        'trial_gyms', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND subscription_status = 'trial' AND is_blocked = FALSE),
        'expired_subscriptions', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND is_blocked = FALSE AND (subscription_status = 'expired' OR (subscription_status = 'active' AND subscription_expires_at IS NOT NULL AND subscription_expires_at < NOW()))),
        'paused_accounts', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND is_blocked = FALSE AND subscription_status IN ('paused', 'suspended')),
        'blocked_accounts', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND (is_blocked = TRUE OR subscription_status = 'blocked')),
        'pending_payment_requests', (SELECT COUNT(*) FROM public.subscription_requests WHERE status IN ('pending', 'resubmission_required')),
        'monthly_revenue', COALESCE((SELECT SUM(expected_amount) FROM public.subscription_requests WHERE status = 'approved' AND billing_cycle = 'monthly'), 0),
        'annual_revenue', COALESCE((SELECT SUM(expected_amount) FROM public.subscription_requests WHERE status = 'approved' AND billing_cycle = 'annual'), 0),
        'total_members_aggregate', (SELECT COUNT(*) FROM public.gym_members WHERE deleted_at IS NULL AND is_demo = FALSE)
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.super_admin_list_accounts()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    RETURN COALESCE((
        SELECT jsonb_agg(row_obj ORDER BY created_at DESC)
        FROM (
            SELECT
                g.created_at,
                jsonb_build_object(
                    'gym_id', g.id,
                    'owner_id', g.owner_id,
                    'user_name', COALESCE(NULLIF(p.full_name, ''), g.name),
                    'email', COALESCE(p.email, ''),
                    'phone', COALESCE(NULLIF(p.phone, ''), g.phone),
                    'gym_name', g.name,
                    'city', g.city,
                    'registration_date', g.created_at,
                    'selected_plan_name', COALESCE(g.locked_plan_name, pl.name, lr.plan_name, 'Trial'),
                    'applied_invite_code', COALESCE(g.locked_invite_code, lr.applied_invite_code),
                    'latest_payment_status', COALESCE(lr.status, CASE WHEN g.has_completed_first_payment THEN 'approved' ELSE 'none' END),
                    'subscription_status', g.subscription_status,
                    'billing_cycle', g.subscription_billing_cycle,
                    'expiry_date', g.subscription_expires_at,
                    'is_blocked', g.is_blocked,
                    'blocked_reason', COALESCE(g.blocked_reason, g.suspension_reason),
                    'has_completed_first_payment', g.has_completed_first_payment,
                    'locked_monthly_fee', g.locked_monthly_fee_amount,
                    'locked_annual_amount', g.locked_annual_amount
                ) AS row_obj
            FROM public.gyms g
            LEFT JOIN public.profiles p ON p.id = g.owner_id
            LEFT JOIN public.platform_subscription_plans pl ON pl.id = g.current_plan_id
            LEFT JOIN LATERAL (
                SELECT sr.status, sr.applied_invite_code, spl.name AS plan_name
                FROM public.subscription_requests sr
                LEFT JOIN public.platform_subscription_plans spl ON spl.id = sr.plan_id
                WHERE sr.gym_id = g.id
                ORDER BY sr.created_at DESC
                LIMIT 1
            ) lr ON TRUE
            WHERE g.deleted_at IS NULL AND g.is_demo = FALSE
        ) sub
    ), '[]'::JSONB);
END;
$$;

CREATE OR REPLACE FUNCTION public.super_admin_set_gym_status(
    p_gym_id UUID,
    p_status TEXT,
    p_reason TEXT DEFAULT ''
)
RETURNS public.gyms
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_gym public.gyms;
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    IF p_status NOT IN ('active', 'trial', 'expired', 'paused', 'suspended') THEN
        RAISE EXCEPTION 'Invalid gym subscription status' USING ERRCODE = '22023';
    END IF;

    UPDATE public.gyms
    SET subscription_status = p_status,
        suspension_reason = CASE WHEN p_status IN ('paused', 'suspended') THEN NULLIF(TRIM(p_reason), '') ELSE NULL END,
        suspended_at = CASE WHEN p_status IN ('paused', 'suspended') THEN NOW() ELSE NULL END
    WHERE id = p_gym_id AND deleted_at IS NULL
    RETURNING * INTO v_gym;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Gym not found' USING ERRCODE = 'P0002';
    END IF;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, gym_id, reason
    ) VALUES (
        v_uid, 'super_admin', 'gym_status_' || p_status, 'gym', p_gym_id::TEXT, p_gym_id, COALESCE(p_reason, '')
    );

    RETURN v_gym;
END;
$$;

CREATE OR REPLACE FUNCTION public.super_admin_block_account(
    p_gym_id UUID,
    p_block BOOLEAN,
    p_reason TEXT DEFAULT ''
)
RETURNS public.gyms
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_gym public.gyms;
    v_email TEXT;
    v_restored_status TEXT;
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_gym FROM public.gyms WHERE id = p_gym_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Gym not found' USING ERRCODE = 'P0002';
    END IF;

    SELECT LOWER(TRIM(COALESCE(email, ''))) INTO v_email FROM public.profiles WHERE id = v_gym.owner_id LIMIT 1;

    IF p_block THEN
        UPDATE public.gyms
        SET is_blocked = TRUE,
            subscription_status = 'blocked',
            blocked_reason = NULLIF(TRIM(p_reason), ''),
            blocked_at = NOW(),
            suspension_reason = NULLIF(TRIM(p_reason), ''),
            suspended_at = NOW()
        WHERE id = p_gym_id
        RETURNING * INTO v_gym;

        UPDATE public.profiles SET is_active = FALSE WHERE id = v_gym.owner_id;

        IF v_email <> '' THEN
            INSERT INTO public.blocked_emails (email_normalized, reason, blocked_by)
            VALUES (v_email, COALESCE(p_reason, ''), v_uid)
            ON CONFLICT (email_normalized) DO UPDATE
                SET reason = EXCLUDED.reason,
                    blocked_by = EXCLUDED.blocked_by,
                    blocked_at = NOW();
        END IF;
    ELSE
        v_restored_status := CASE
            WHEN v_gym.has_completed_first_payment AND v_gym.subscription_expires_at IS NOT NULL AND v_gym.subscription_expires_at > NOW() THEN 'active'
            WHEN v_gym.has_completed_first_payment THEN 'expired'
            ELSE 'trial'
        END;

        UPDATE public.gyms
        SET is_blocked = FALSE,
            subscription_status = v_restored_status,
            blocked_reason = NULL,
            blocked_at = NULL,
            suspension_reason = NULL,
            suspended_at = NULL
        WHERE id = p_gym_id
        RETURNING * INTO v_gym;

        UPDATE public.profiles SET is_active = TRUE WHERE id = v_gym.owner_id;

        IF v_email <> '' THEN
            DELETE FROM public.blocked_emails WHERE email_normalized = v_email;
        END IF;
    END IF;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, gym_id, reason, details
    ) VALUES (
        v_uid, 'super_admin', CASE WHEN p_block THEN 'block_account' ELSE 'unblock_account' END,
        'gym', p_gym_id::TEXT, p_gym_id, COALESCE(p_reason, ''), jsonb_build_object('email', v_email)
    );

    RETURN v_gym;
END;
$$;

CREATE OR REPLACE FUNCTION public.super_admin_delete_account(
    p_gym_id UUID,
    p_reason TEXT DEFAULT 'Deleted by Super Admin'
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_gym public.gyms;
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_gym FROM public.gyms WHERE id = p_gym_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Gym not found' USING ERRCODE = 'P0002';
    END IF;

    -- Soft delete preserves financial records & audit logs permanently
    UPDATE public.gyms
    SET deleted_at = NOW(),
        subscription_status = 'suspended',
        suspension_reason = NULLIF(TRIM(p_reason), ''),
        suspended_at = NOW()
    WHERE id = p_gym_id;

    IF NOT EXISTS (
        SELECT 1 FROM public.gyms WHERE owner_id = v_gym.owner_id AND deleted_at IS NULL
    ) THEN
        UPDATE public.profiles SET is_active = FALSE WHERE id = v_gym.owner_id;
    END IF;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, gym_id, reason
    ) VALUES (
        v_uid, 'super_admin', 'delete_account', 'gym', p_gym_id::TEXT, p_gym_id, COALESCE(p_reason, '')
    );
END;
$$;

DROP FUNCTION IF EXISTS public.super_admin_upsert_plan(UUID, TEXT, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, BOOLEAN, TEXT);
CREATE OR REPLACE FUNCTION public.super_admin_upsert_plan(
    p_id UUID DEFAULT NULL,
    p_code TEXT DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_first_payment_amount NUMERIC DEFAULT 8000,
    p_monthly_fee_amount NUMERIC DEFAULT 3000,
    p_duration_days INTEGER DEFAULT 30,
    p_is_public BOOLEAN DEFAULT TRUE,
    p_is_active BOOLEAN DEFAULT TRUE,
    p_description TEXT DEFAULT '',
    p_billing_cycle TEXT DEFAULT 'monthly',
    p_original_price NUMERIC DEFAULT 8000,
    p_discount_percentage NUMERIC DEFAULT 0,
    p_applicable_invite_code TEXT DEFAULT NULL
)
RETURNS public.platform_subscription_plans
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_plan public.platform_subscription_plans;
    v_cycle TEXT := LOWER(TRIM(COALESCE(p_billing_cycle, 'monthly')));
    v_norm_code TEXT := NULLIF(public.normalize_invite_code(p_applicable_invite_code), '');
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    IF v_cycle NOT IN ('monthly', 'annual', 'custom') THEN
        v_cycle := 'monthly';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.platform_subscription_plans
        SET name = COALESCE(p_name, name),
            billing_cycle = v_cycle,
            original_price = p_original_price,
            first_payment_amount = p_first_payment_amount,
            monthly_fee_amount = p_monthly_fee_amount,
            discount_percentage = p_discount_percentage,
            applicable_invite_code = v_norm_code,
            duration_days = p_duration_days,
            is_public = p_is_public,
            is_active = p_is_active,
            description = COALESCE(p_description, description),
            version = version + 1
        WHERE id = p_id
        RETURNING * INTO v_plan;
    ELSE
        INSERT INTO public.platform_subscription_plans (
            code, name, billing_cycle, original_price, first_payment_amount, monthly_fee_amount,
            discount_percentage, applicable_invite_code, duration_days, is_public, is_active, description
        ) VALUES (
            LOWER(REGEXP_REPLACE(TRIM(COALESCE(NULLIF(p_code, ''), p_name)), '\s+', '_', 'g')),
            TRIM(p_name),
            v_cycle,
            p_original_price,
            p_first_payment_amount,
            p_monthly_fee_amount,
            p_discount_percentage,
            v_norm_code,
            p_duration_days,
            p_is_public,
            p_is_active,
            COALESCE(p_description, '')
        )
        ON CONFLICT (code) DO UPDATE
            SET name = EXCLUDED.name,
                billing_cycle = EXCLUDED.billing_cycle,
                original_price = EXCLUDED.original_price,
                first_payment_amount = EXCLUDED.first_payment_amount,
                monthly_fee_amount = EXCLUDED.monthly_fee_amount,
                discount_percentage = EXCLUDED.discount_percentage,
                applicable_invite_code = EXCLUDED.applicable_invite_code,
                duration_days = EXCLUDED.duration_days,
                is_public = EXCLUDED.is_public,
                is_active = EXCLUDED.is_active,
                description = EXCLUDED.description,
                version = public.platform_subscription_plans.version + 1
        RETURNING * INTO v_plan;
    END IF;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, details
    ) VALUES (
        v_uid, 'super_admin', 'upsert_platform_plan', 'platform_subscription_plan', v_plan.id::TEXT,
        jsonb_build_object(
            'code', v_plan.code,
            'billing_cycle', v_plan.billing_cycle,
            'original_price', v_plan.original_price,
            'first_payment', v_plan.first_payment_amount,
            'monthly_fee', v_plan.monthly_fee_amount,
            'discount_percentage', v_plan.discount_percentage
        )
    );

    RETURN v_plan;
END;
$$;

DROP FUNCTION IF EXISTS public.super_admin_upsert_invite_code(UUID, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, TEXT);
CREATE OR REPLACE FUNCTION public.super_admin_upsert_invite_code(
    p_id UUID DEFAULT NULL,
    p_code TEXT DEFAULT NULL,
    p_first_payment_amount NUMERIC DEFAULT 4000,
    p_monthly_fee_amount NUMERIC DEFAULT 1500,
    p_max_uses INTEGER DEFAULT NULL,
    p_is_active BOOLEAN DEFAULT TRUE,
    p_notes TEXT DEFAULT '',
    p_annual_original_price NUMERIC DEFAULT 36000,
    p_annual_final_price NUMERIC DEFAULT 12000,
    p_discount_percentage NUMERIC DEFAULT 0,
    p_expires_at TIMESTAMPTZ DEFAULT NULL
)
RETURNS public.invite_codes
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_invite public.invite_codes;
    v_norm TEXT := public.normalize_invite_code(p_code);
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.invite_codes
        SET first_payment_amount = p_first_payment_amount,
            monthly_fee_amount = p_monthly_fee_amount,
            annual_original_price = p_annual_original_price,
            annual_final_price = p_annual_final_price,
            discount_percentage = p_discount_percentage,
            max_uses = p_max_uses,
            expires_at = p_expires_at,
            is_active = p_is_active,
            notes = COALESCE(p_notes, notes),
            version = version + 1
        WHERE id = p_id
        RETURNING * INTO v_invite;
    ELSE
        INSERT INTO public.invite_codes (
            code, normalized_code, plan_id, first_payment_amount, monthly_fee_amount,
            annual_original_price, annual_final_price, discount_percentage,
            max_uses, expires_at, is_active, notes, created_by
        ) VALUES (
            UPPER(TRIM(p_code)), v_norm, NULL, p_first_payment_amount, p_monthly_fee_amount,
            p_annual_original_price, p_annual_final_price, p_discount_percentage,
            p_max_uses, p_expires_at, p_is_active, COALESCE(p_notes, ''), v_uid
        )
        ON CONFLICT (normalized_code) DO UPDATE
            SET first_payment_amount = EXCLUDED.first_payment_amount,
                monthly_fee_amount = EXCLUDED.monthly_fee_amount,
                annual_original_price = EXCLUDED.annual_original_price,
                annual_final_price = EXCLUDED.annual_final_price,
                discount_percentage = EXCLUDED.discount_percentage,
                max_uses = EXCLUDED.max_uses,
                expires_at = EXCLUDED.expires_at,
                is_active = EXCLUDED.is_active,
                notes = EXCLUDED.notes,
                version = public.invite_codes.version + 1
        RETURNING * INTO v_invite;
    END IF;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, details
    ) VALUES (
        v_uid, 'super_admin', 'upsert_invite_code', 'invite_code', v_invite.id::TEXT,
        jsonb_build_object(
            'code', v_invite.code,
            'monthly_first', v_invite.first_payment_amount,
            'monthly_renewal', v_invite.monthly_fee_amount,
            'annual_final', v_invite.annual_final_price,
            'discount_pct', v_invite.discount_percentage,
            'active', v_invite.is_active
        )
    );

    RETURN v_invite;
END;
$$;

GRANT EXECUTE ON FUNCTION public.check_my_account_access() TO authenticated;
GRANT EXECUTE ON FUNCTION public.validate_invite_code(TEXT, UUID, UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.submit_subscription_request(UUID, UUID, TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.review_subscription_request(UUID, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_platform_overview() TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_list_accounts() TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_set_gym_status(UUID, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_block_account(UUID, BOOLEAN, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_delete_account(UUID, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_upsert_plan(UUID, TEXT, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, BOOLEAN, TEXT, TEXT, NUMERIC, NUMERIC, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_upsert_invite_code(UUID, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, TEXT, NUMERIC, NUMERIC, NUMERIC, TIMESTAMPTZ) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_demo_data_for_gym(UUID) TO authenticated;

NOTIFY pgrst, 'reload schema';

COMMIT;
