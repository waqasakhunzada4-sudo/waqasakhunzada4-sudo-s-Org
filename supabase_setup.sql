-- ============================================================================
-- GYM SALES TRACKER — COMPLETE IDEMPOTENT SUPABASE SETUP SCRIPT
-- ============================================================================
-- Backend: Supabase (PostgreSQL + Auth + RLS + Storage)
-- Safety:
--   - Idempotent and non-destructive (NO DROP TABLE, NO TRUNCATE, NO GRANT ALL)
--   - Enforces multi-tenant isolation via PostgreSQL Row Level Security (RLS)
--   - Protects privileged columns and Super Admin roles server-side
--   - Keeps payment-receipts Storage bucket private (signed URL access only)
-- ============================================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ----------------------------------------------------------------------------
-- 1. CORE TABLES
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL DEFAULT '',
    phone TEXT NOT NULL DEFAULT '',
    email TEXT NOT NULL DEFAULT '',
    preferred_language TEXT NOT NULL DEFAULT 'en' CHECK (preferred_language IN ('en', 'ur')),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.user_roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES auth.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'gym_admin' CHECK (role IN ('gym_admin', 'super_admin')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.platform_subscription_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    billing_cycle TEXT NOT NULL DEFAULT 'monthly' CHECK (billing_cycle IN ('monthly', 'annual', 'custom')),
    original_price NUMERIC(12, 2) NOT NULL DEFAULT 8000.00 CHECK (original_price >= 0),
    first_payment_amount NUMERIC(12, 2) NOT NULL CHECK (first_payment_amount >= 0),
    monthly_fee_amount NUMERIC(12, 2) NOT NULL CHECK (monthly_fee_amount >= 0),
    discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00 CHECK (discount_percentage >= 0),
    applicable_invite_code TEXT,
    duration_days INTEGER NOT NULL DEFAULT 30 CHECK (duration_days > 0),
    is_public BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    description TEXT NOT NULL DEFAULT '',
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.gyms (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    city TEXT NOT NULL DEFAULT '',
    currency TEXT NOT NULL DEFAULT 'PKR',
    subscription_status TEXT NOT NULL DEFAULT 'free'
        CHECK (subscription_status IN ('free', 'trial', 'pending', 'active', 'expired', 'paused', 'blocked', 'suspended')),
    current_plan_id UUID REFERENCES public.platform_subscription_plans(id) ON DELETE SET NULL,
    subscription_billing_cycle TEXT NOT NULL DEFAULT 'monthly',
    has_completed_first_payment BOOLEAN NOT NULL DEFAULT FALSE,
    locked_plan_name TEXT,
    locked_first_payment_amount NUMERIC(12, 2),
    locked_monthly_fee_amount NUMERIC(12, 2),
    locked_annual_amount NUMERIC(12, 2),
    locked_invite_code TEXT,
    subscription_started_at TIMESTAMPTZ,
    subscription_expires_at TIMESTAMPTZ,
    suspension_reason TEXT,
    suspended_at TIMESTAMPTZ,
    is_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    blocked_reason TEXT,
    blocked_at TIMESTAMPTZ,
    expiry_alert_days INTEGER NOT NULL DEFAULT 7 CHECK (expiry_alert_days BETWEEN 1 AND 90),
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.membership_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    duration_days INTEGER NOT NULL CHECK (duration_days > 0),
    fee NUMERIC(12, 2) NOT NULL CHECK (fee >= 0),
    description TEXT NOT NULL DEFAULT '',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.gym_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    normalized_phone TEXT NOT NULL DEFAULT '',
    email TEXT NOT NULL DEFAULT '',
    gender TEXT NOT NULL DEFAULT '',
    join_date DATE NOT NULL DEFAULT CURRENT_DATE,
    emergency_contact TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    plan_id UUID REFERENCES public.membership_plans(id) ON DELETE SET NULL,
    plan_name TEXT NOT NULL DEFAULT '',
    membership_start_date DATE,
    membership_expiry_date DATE,
    fee_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (fee_amount >= 0),
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    admission_fee NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (admission_fee >= 0),
    admission_fee_received BOOLEAN NOT NULL DEFAULT FALSE,
    photo_url TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'active'
        CHECK (status IN ('active', 'expired', 'archived', 'paused', 'left')),
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    idempotency_key TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.member_memberships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES public.gym_members(id) ON DELETE CASCADE,
    plan_id UUID REFERENCES public.membership_plans(id) ON DELETE SET NULL,
    plan_name TEXT NOT NULL,
    start_date DATE NOT NULL,
    expiry_date DATE NOT NULL,
    fee NUMERIC(12, 2) NOT NULL CHECK (fee >= 0),
    discount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    net_fee NUMERIC(12, 2) NOT NULL CHECK (net_fee >= 0),
    status TEXT NOT NULL DEFAULT 'active'
        CHECK (status IN ('active', 'expired', 'cancelled', 'completed')),
    billing_month TEXT NOT NULL DEFAULT '',
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    idempotency_key TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);


CREATE TABLE IF NOT EXISTS public.member_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES public.gym_members(id) ON DELETE CASCADE,
    membership_id UUID REFERENCES public.member_memberships(id) ON DELETE SET NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    due_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (due_amount >= 0),
    transaction_type TEXT NOT NULL DEFAULT 'payment'
        CHECK (transaction_type IN ('payment', 'partial', 'refund', 'adjustment')),
    payment_method TEXT NOT NULL DEFAULT 'cash'
        CHECK (payment_method IN ('cash', 'bank_transfer', 'card', 'other')),
    description TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    remaining_balance NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (remaining_balance >= 0),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    billing_month TEXT NOT NULL DEFAULT '',
    recorded_by_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    idempotency_key TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.expenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    expense_date DATE NOT NULL DEFAULT CURRENT_DATE,
    description TEXT NOT NULL DEFAULT '',
    receipt_note TEXT NOT NULL DEFAULT '',
    recorded_by_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    idempotency_key TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.invite_codes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code TEXT NOT NULL UNIQUE,
    normalized_code TEXT NOT NULL UNIQUE,
    plan_id UUID REFERENCES public.platform_subscription_plans(id) ON DELETE SET NULL,
    first_payment_amount NUMERIC(12, 2) NOT NULL CHECK (first_payment_amount >= 0),
    monthly_fee_amount NUMERIC(12, 2) NOT NULL CHECK (monthly_fee_amount >= 0),
    annual_original_price NUMERIC(12, 2) NOT NULL DEFAULT 36000.00 CHECK (annual_original_price >= 0),
    annual_final_price NUMERIC(12, 2) CHECK (annual_final_price IS NULL OR annual_final_price >= 0),
    discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00 CHECK (discount_percentage >= 0),
    max_uses INTEGER CHECK (max_uses IS NULL OR max_uses > 0),
    used_count INTEGER NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    expires_at TIMESTAMPTZ,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    notes TEXT NOT NULL DEFAULT '',
    created_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.subscription_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    requester_user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    plan_id UUID NOT NULL REFERENCES public.platform_subscription_plans(id) ON DELETE RESTRICT,
    invite_code_id UUID REFERENCES public.invite_codes(id) ON DELETE SET NULL,
    applied_invite_code TEXT,
    expected_amount NUMERIC(12, 2) NOT NULL CHECK (expected_amount >= 0),
    monthly_fee_snapshot NUMERIC(12, 2) NOT NULL CHECK (monthly_fee_snapshot >= 0),
    billing_cycle TEXT NOT NULL DEFAULT 'monthly',
    original_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    savings_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    duration_days INTEGER NOT NULL DEFAULT 30,
    is_renewal BOOLEAN NOT NULL DEFAULT FALSE,
    payer_name TEXT NOT NULL CHECK (LENGTH(TRIM(payer_name)) >= 2),
    payer_phone TEXT NOT NULL CHECK (LENGTH(TRIM(payer_phone)) >= 6),
    payment_method TEXT NOT NULL DEFAULT 'bank_transfer' CHECK (payment_method = 'bank_transfer'),
    receipt_storage_path TEXT,
    receipt_mime_type TEXT,
    receipt_file_size BIGINT,
    status TEXT NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'approved', 'rejected', 'resubmission_required')),
    reviewer_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    reviewer_notes TEXT,
    reviewed_at TIMESTAMPTZ,
    idempotency_key TEXT UNIQUE,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.blocked_emails (
    email_normalized TEXT PRIMARY KEY,
    reason TEXT NOT NULL DEFAULT '',
    blocked_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    blocked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.invite_redemptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invite_code_id UUID NOT NULL REFERENCES public.invite_codes(id) ON DELETE CASCADE,
    code_snapshot TEXT NOT NULL,
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    redeemed_by_user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    payment_request_id UUID REFERENCES public.subscription_requests(id) ON DELETE SET NULL,
    redeemed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.subscription_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_request_id UUID NOT NULL REFERENCES public.subscription_requests(id) ON DELETE CASCADE,
    gym_id UUID NOT NULL REFERENCES public.gyms(id) ON DELETE CASCADE,
    actor_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    previous_status TEXT,
    new_status TEXT NOT NULL,
    decision_reason TEXT,
    metadata JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.app_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    setting_key TEXT NOT NULL UNIQUE DEFAULT 'global',
    bank_name TEXT NOT NULL DEFAULT 'Configure Bank Name in Super Admin Settings',
    account_title TEXT NOT NULL DEFAULT 'Configure Account Title in Super Admin Settings',
    account_number_iban TEXT NOT NULL DEFAULT 'Configure Account / IBAN in Super Admin Settings',
    account_number TEXT NOT NULL DEFAULT '',
    iban TEXT NOT NULL DEFAULT '',
    branch_name TEXT NOT NULL DEFAULT '',
    branch_reference_instructions TEXT NOT NULL DEFAULT 'Include Gym Name and Registered Phone in transfer reference',
    support_contact TEXT NOT NULL DEFAULT 'Configure Support Contact in Super Admin Settings',
    default_language TEXT NOT NULL DEFAULT 'en' CHECK (default_language IN ('en', 'ur')),
    default_expiry_alert_days INTEGER NOT NULL DEFAULT 7 CHECK (default_expiry_alert_days BETWEEN 1 AND 90),
    trial_days INTEGER NOT NULL DEFAULT 14 CHECK (trial_days BETWEEN 0 AND 90),
    updated_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    actor_role TEXT NOT NULL DEFAULT 'system',
    action TEXT NOT NULL,
    target_type TEXT NOT NULL,
    target_id TEXT NOT NULL,
    gym_id UUID REFERENCES public.gyms(id) ON DELETE SET NULL,
    reason TEXT,
    details JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 2. INDEXES & UNIQUE CONSTRAINTS (IDEMPOTENT)
-- ----------------------------------------------------------------------------

CREATE INDEX IF NOT EXISTS idx_gyms_owner_id ON public.gyms(owner_id);
CREATE INDEX IF NOT EXISTS idx_gyms_status ON public.gyms(subscription_status);
CREATE INDEX IF NOT EXISTS idx_plans_gym_id ON public.membership_plans(gym_id);
CREATE INDEX IF NOT EXISTS idx_members_gym_id ON public.gym_members(gym_id);
CREATE INDEX IF NOT EXISTS idx_members_norm_phone ON public.gym_members(gym_id, normalized_phone) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_memberships_gym_member ON public.member_memberships(gym_id, member_id);
CREATE INDEX IF NOT EXISTS idx_memberships_billing_month ON public.member_memberships(gym_id, member_id, billing_month) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_payments_gym_paid_at ON public.member_payments(gym_id, paid_at);
CREATE INDEX IF NOT EXISTS idx_payments_billing_month ON public.member_payments(gym_id, member_id, billing_month) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_expenses_gym_date ON public.expenses(gym_id, expense_date);
CREATE INDEX IF NOT EXISTS idx_sub_req_gym_status ON public.subscription_requests(gym_id, status);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at ON public.audit_logs(created_at DESC);

-- Prevent duplicate idempotency retries on client outbox operations
CREATE UNIQUE INDEX IF NOT EXISTS uq_members_idempotency ON public.gym_members(gym_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_memberships_idempotency ON public.member_memberships(gym_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_idempotency ON public.member_payments(gym_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_expenses_idempotency ON public.expenses(gym_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- Prevent duplicate invite redemption per gym for the same code
CREATE UNIQUE INDEX IF NOT EXISTS uq_invite_redemption_gym ON public.invite_redemptions(invite_code_id, gym_id);

-- ----------------------------------------------------------------------------
-- 3. SECURITY-CRITICAL HELPER FUNCTIONS & TRIGGERS
-- ----------------------------------------------------------------------------

-- Normalize invitation code: trim, strip internal spaces, uppercase
CREATE OR REPLACE FUNCTION public.normalize_invite_code(p_code TEXT)
RETURNS TEXT
LANGUAGE SQL
IMMUTABLE
AS $$
    SELECT UPPER(REGEXP_REPLACE(TRIM(COALESCE(p_code, '')), '\s+', '', 'g'));
$$;

-- Check if current authenticated user is Super Admin (reads trusted user_roles table)
CREATE OR REPLACE FUNCTION public.is_super_admin()
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.user_roles ur
        WHERE ur.user_id = auth.uid()
          AND ur.role = 'super_admin'
    );
$$;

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

-- Check if current authenticated user owns a specific gym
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

-- Automatic updated_at and version increment trigger
CREATE OR REPLACE FUNCTION public.set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION public.bump_version_and_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := NOW();
    IF OLD IS NOT NULL THEN
        NEW.version := COALESCE(OLD.version, 1) + 1;
    END IF;
    RETURN NEW;
END;
$$;

-- Prevent gym owners from escalating subscription_status, expiry, or owner_id via direct REST PATCH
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

-- Server-authoritative effective subscription access resolver
CREATE OR REPLACE FUNCTION public.resolve_gym_effective_access(p_gym_id UUID)
RETURNS TEXT
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_gym public.gyms;
BEGIN
    SELECT * INTO v_gym
    FROM public.gyms
    WHERE id = p_gym_id AND deleted_at IS NULL;

    IF NOT FOUND OR v_gym.is_blocked = TRUE OR v_gym.subscription_status = 'blocked' THEN
        RETURN 'blocked';
    END IF;

    IF v_gym.subscription_status IN ('paused', 'suspended') THEN
        RETURN 'paused';
    END IF;

    IF v_gym.subscription_status = 'active'
       AND (v_gym.subscription_expires_at IS NULL OR v_gym.subscription_expires_at >= NOW()) THEN
        RETURN 'paid_active';
    END IF;

    IF v_gym.subscription_status = 'expired'
       OR (v_gym.subscription_status = 'active' AND v_gym.subscription_expires_at IS NOT NULL AND v_gym.subscription_expires_at < NOW())
       OR (v_gym.has_completed_first_payment = TRUE AND v_gym.subscription_status <> 'active') THEN
        RETURN 'expired';
    END IF;

    RETURN 'free';
END;
$$;

-- Active non-demo member counter matching client MemberCounters.active
CREATE OR REPLACE FUNCTION public.count_active_real_members(
    p_gym_id UUID,
    p_exclude_member_id UUID DEFAULT NULL
)
RETURNS INTEGER
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT COUNT(*)::INTEGER
    FROM public.gym_members m
    WHERE m.gym_id = p_gym_id
      AND m.deleted_at IS NULL
      AND m.is_demo = FALSE
      AND m.is_archived = FALSE
      AND m.status = 'active'
      AND (m.membership_expiry_date IS NULL OR m.membership_expiry_date >= CURRENT_DATE)
      AND (p_exclude_member_id IS NULL OR m.id <> p_exclude_member_id);
$$;

-- Enforce Free Plan 15-member limit & subscription expiry read-only protection on gym_members
CREATE OR REPLACE FUNCTION public.enforce_gym_member_limits_and_expiry()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_gym public.gyms;
    v_access TEXT;
    v_new_is_active BOOLEAN;
    v_old_is_active BOOLEAN := FALSE;
    v_active_count INTEGER;
BEGIN
    IF NEW.is_demo = TRUE THEN
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' AND NEW.deleted_at IS NOT NULL THEN
        RETURN NEW;
    END IF;

    SELECT * INTO v_gym
    FROM public.gyms
    WHERE id = NEW.gym_id
    FOR UPDATE;

    v_access := public.resolve_gym_effective_access(NEW.gym_id);
    v_new_is_active := (
        NEW.deleted_at IS NULL
        AND NEW.is_archived = FALSE
        AND NEW.status = 'active'
        AND (NEW.membership_expiry_date IS NULL OR NEW.membership_expiry_date >= CURRENT_DATE)
    );

    IF TG_OP = 'UPDATE' THEN
        v_old_is_active := (
            OLD.deleted_at IS NULL
            AND OLD.is_archived = FALSE
            AND OLD.status = 'active'
            AND (OLD.membership_expiry_date IS NULL OR OLD.membership_expiry_date >= CURRENT_DATE)
        );
    END IF;

    IF v_access IN ('blocked', 'paused', 'expired') THEN
        IF TG_OP = 'INSERT' THEN
            RAISE EXCEPTION 'SUBSCRIPTION_EXPIRED: Your subscription has expired. Upgrade or renew to add new members.'
                USING ERRCODE = '42501';
        END IF;

        IF TG_OP = 'UPDATE' THEN
            -- Allow only passive active->expired rollover when no other member fields changed
            IF NOT (
                OLD.status = 'active'
                AND NEW.status = 'expired'
                AND NEW.full_name = OLD.full_name
                AND NEW.phone = OLD.phone
                AND NEW.fee_amount = OLD.fee_amount
                AND NEW.membership_expiry_date IS NOT DISTINCT FROM OLD.membership_expiry_date
                AND NEW.is_archived = OLD.is_archived
            ) THEN
                RAISE EXCEPTION 'SUBSCRIPTION_EXPIRED: Your subscription has expired. Existing records are read-only until you upgrade or renew.'
                    USING ERRCODE = '42501';
            END IF;
        END IF;
    END IF;

    IF v_access = 'free' AND v_new_is_active AND (TG_OP = 'INSERT' OR NOT v_old_is_active) THEN
        v_active_count := public.count_active_real_members(NEW.gym_id, NEW.id);
        IF v_active_count >= 15 THEN
            RAISE EXCEPTION 'FREE_LIMIT_REACHED: You have reached your 15-member limit on the Free Plan. Upgrade your subscription to add unlimited members.'
                USING ERRCODE = 'P0001';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

-- Enforce subscription expiry & billing_month normalization on member_memberships
CREATE OR REPLACE FUNCTION public.enforce_membership_rules()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_gym public.gyms;
    v_access TEXT;
    v_active_count INTEGER;
BEGIN
    IF NULLIF(TRIM(COALESCE(NEW.billing_month, '')), '') IS NULL THEN
        NEW.billing_month := TO_CHAR(COALESCE(NEW.start_date, CURRENT_DATE), 'YYYY-MM');
    END IF;

    IF NEW.is_demo = TRUE OR NEW.deleted_at IS NOT NULL THEN
        RETURN NEW;
    END IF;

    SELECT * INTO v_gym
    FROM public.gyms
    WHERE id = NEW.gym_id
    FOR UPDATE;

    v_access := public.resolve_gym_effective_access(NEW.gym_id);

    IF v_access IN ('blocked', 'paused', 'expired') THEN
        RAISE EXCEPTION 'SUBSCRIPTION_EXPIRED: Your subscription has expired. Upgrade or renew to add or renew memberships.'
            USING ERRCODE = '42501';
    END IF;

    IF v_access = 'free' AND NEW.status = 'active' THEN
        v_active_count := public.count_active_real_members(NEW.gym_id, NEW.member_id);
        IF v_active_count >= 15 THEN
            RAISE EXCEPTION 'FREE_LIMIT_REACHED: You have reached your 15-member limit on the Free Plan. Upgrade your subscription to add unlimited members.'
                USING ERRCODE = 'P0001';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

-- Enforce subscription expiry & duplicate monthly fee payment guard on member_payments
CREATE OR REPLACE FUNCTION public.enforce_payment_rules()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_gym public.gyms;
    v_member public.gym_members;
    v_access TEXT;
    v_membership_month TEXT;
    v_expected_total NUMERIC(12, 2) := 0;
    v_net_paid_before NUMERIC(12, 2) := 0;
    v_has_memberships BOOLEAN := FALSE;
BEGIN
    IF NULLIF(TRIM(COALESCE(NEW.billing_month, '')), '') IS NULL THEN
        IF NEW.membership_id IS NOT NULL THEN
            SELECT NULLIF(TRIM(billing_month), '') INTO v_membership_month
            FROM public.member_memberships
            WHERE id = NEW.membership_id;
        END IF;
        NEW.billing_month := COALESCE(
            v_membership_month,
            TO_CHAR(COALESCE(NEW.paid_at, NOW()) AT TIME ZONE 'UTC', 'YYYY-MM')
        );
    END IF;

    IF NEW.is_demo = TRUE OR NEW.deleted_at IS NOT NULL THEN
        RETURN NEW;
    END IF;

    SELECT * INTO v_gym
    FROM public.gyms
    WHERE id = NEW.gym_id
    FOR UPDATE;

    v_access := public.resolve_gym_effective_access(NEW.gym_id);

    IF v_access IN ('blocked', 'paused', 'expired') THEN
        RAISE EXCEPTION 'SUBSCRIPTION_EXPIRED: Your subscription has expired. Upgrade or renew your subscription to collect member fees.'
            USING ERRCODE = '42501';
    END IF;

    IF TG_OP = 'INSERT' AND NEW.transaction_type IN ('payment', 'partial') AND NEW.amount > 0 THEN
        SELECT * INTO v_member
        FROM public.gym_members
        WHERE id = NEW.member_id
        FOR UPDATE;

        SELECT EXISTS (
            SELECT 1
            FROM public.member_memberships mm
            WHERE mm.member_id = NEW.member_id
              AND mm.deleted_at IS NULL
              AND mm.status <> 'cancelled'
        ) INTO v_has_memberships;

        IF v_has_memberships THEN
            SELECT COALESCE(SUM(mm.net_fee), 0) INTO v_expected_total
            FROM public.member_memberships mm
            WHERE mm.member_id = NEW.member_id
              AND mm.deleted_at IS NULL
              AND mm.status <> 'cancelled';
        ELSIF FOUND THEN
            v_expected_total := GREATEST(v_member.fee_amount - v_member.discount_amount, 0)
                + CASE WHEN v_member.admission_fee_received THEN 0 ELSE v_member.admission_fee END;
        END IF;

        SELECT COALESCE(SUM(
            CASE
                WHEN mp.transaction_type IN ('payment', 'partial') THEN mp.amount + mp.discount_amount
                WHEN mp.transaction_type = 'refund' THEN -mp.amount
                WHEN mp.transaction_type = 'adjustment' THEN mp.amount
                ELSE 0
            END
        ), 0) INTO v_net_paid_before
        FROM public.member_payments mp
        WHERE mp.member_id = NEW.member_id
          AND mp.deleted_at IS NULL
          AND mp.id <> NEW.id;

        IF (v_expected_total - v_net_paid_before) <= 0 THEN
            RAISE EXCEPTION 'DUPLICATE_MONTHLY_PAYMENT: Fee for % has already been paid.', NEW.billing_month
                USING ERRCODE = 'P0001';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

-- Auto-create profile and default 'gym_admin' role on auth.users signup (rejecting blocked emails)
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

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- Attach updated_at / version triggers idempotently
DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'profiles', 'user_roles', 'app_settings', 'subscription_requests', 'invite_codes', 'platform_subscription_plans'
    ] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_%I_updated_at ON public.%I', tbl, tbl);
        EXECUTE format('CREATE TRIGGER trg_%I_updated_at BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.set_updated_at()', tbl, tbl);
    END LOOP;

    FOREACH tbl IN ARRAY ARRAY[
        'gyms', 'membership_plans', 'gym_members', 'member_memberships', 'member_payments', 'expenses'
    ] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_%I_version ON public.%I', tbl, tbl);
        EXECUTE format('CREATE TRIGGER trg_%I_version BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.bump_version_and_updated_at()', tbl, tbl);
    END LOOP;
END $$;

DROP TRIGGER IF EXISTS trg_guard_gym_privileged ON public.gyms;
CREATE TRIGGER trg_guard_gym_privileged
    BEFORE UPDATE ON public.gyms
    FOR EACH ROW EXECUTE FUNCTION public.guard_gym_privileged_columns();

DROP TRIGGER IF EXISTS trg_gym_members_limits_expiry ON public.gym_members;
CREATE TRIGGER trg_gym_members_limits_expiry
    BEFORE INSERT OR UPDATE ON public.gym_members
    FOR EACH ROW EXECUTE FUNCTION public.enforce_gym_member_limits_and_expiry();

DROP TRIGGER IF EXISTS trg_member_memberships_rules ON public.member_memberships;
CREATE TRIGGER trg_member_memberships_rules
    BEFORE INSERT OR UPDATE ON public.member_memberships
    FOR EACH ROW EXECUTE FUNCTION public.enforce_membership_rules();

DROP TRIGGER IF EXISTS trg_member_payments_rules ON public.member_payments;
CREATE TRIGGER trg_member_payments_rules
    BEFORE INSERT OR UPDATE ON public.member_payments
    FOR EACH ROW EXECUTE FUNCTION public.enforce_payment_rules();

-- ----------------------------------------------------------------------------
-- 4. ROW LEVEL SECURITY (RLS) & LEAST-PRIVILEGE GRANTS
-- ----------------------------------------------------------------------------

REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA public TO anon, authenticated;

-- Enable RLS on every table
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_subscription_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.gyms ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.membership_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.gym_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.member_memberships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.member_payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.invite_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.invite_redemptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscription_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscription_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocked_emails ENABLE ROW LEVEL SECURITY;

-- Least-privilege table grants for authenticated users (RLS still enforces row isolation)
GRANT SELECT, INSERT, UPDATE ON public.profiles TO authenticated;
GRANT SELECT ON public.user_roles TO authenticated;
GRANT SELECT ON public.platform_subscription_plans TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.gyms TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.membership_plans TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.gym_members TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.member_memberships TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.member_payments TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.expenses TO authenticated;
GRANT SELECT ON public.invite_codes TO authenticated; -- RLS limits to super_admin ONLY
GRANT SELECT ON public.invite_redemptions TO authenticated;
GRANT SELECT ON public.subscription_requests TO authenticated;
GRANT SELECT ON public.subscription_events TO authenticated;
GRANT SELECT ON public.app_settings TO authenticated;
GRANT SELECT ON public.audit_logs TO authenticated;
GRANT SELECT ON public.blocked_emails TO authenticated;

-- profiles policies
DROP POLICY IF EXISTS profiles_select_own_or_super ON public.profiles;
CREATE POLICY profiles_select_own_or_super ON public.profiles
    FOR SELECT USING (id = auth.uid() OR public.is_super_admin());

DROP POLICY IF EXISTS profiles_insert_own ON public.profiles;
CREATE POLICY profiles_insert_own ON public.profiles
    FOR INSERT WITH CHECK (id = auth.uid());

DROP POLICY IF EXISTS profiles_update_own_or_super ON public.profiles;
CREATE POLICY profiles_update_own_or_super ON public.profiles
    FOR UPDATE USING (id = auth.uid() OR public.is_super_admin())
    WITH CHECK (id = auth.uid() OR public.is_super_admin());

-- user_roles policies: read own role or Super Admin reads all; NO client insert/update/delete
DROP POLICY IF EXISTS user_roles_select_own_or_super ON public.user_roles;
CREATE POLICY user_roles_select_own_or_super ON public.user_roles
    FOR SELECT USING (user_id = auth.uid() OR public.is_super_admin());

-- platform_subscription_plans policies: public active plans visible to authenticated users; Super Admin sees all
DROP POLICY IF EXISTS plans_select_public_or_super ON public.platform_subscription_plans;
CREATE POLICY plans_select_public_or_super ON public.platform_subscription_plans
    FOR SELECT USING ((is_public = TRUE AND is_active = TRUE) OR public.is_super_admin());

-- gyms policies
DROP POLICY IF EXISTS gyms_select_owner_or_super ON public.gyms;
CREATE POLICY gyms_select_owner_or_super ON public.gyms
    FOR SELECT USING (owner_id = auth.uid() OR public.is_super_admin());

DROP POLICY IF EXISTS gyms_insert_owner ON public.gyms;
CREATE POLICY gyms_insert_owner ON public.gyms
    FOR INSERT WITH CHECK (owner_id = auth.uid() AND subscription_status IN ('free', 'trial', 'pending'));

DROP POLICY IF EXISTS gyms_update_owner_or_super ON public.gyms;
CREATE POLICY gyms_update_owner_or_super ON public.gyms
    FOR UPDATE USING (owner_id = auth.uid() OR public.is_super_admin())
    WITH CHECK (owner_id = auth.uid() OR public.is_super_admin());

-- Tenant operational tables: strictly owner-isolated (even Super Admin cannot browse private gym members directly)
DROP POLICY IF EXISTS membership_plans_tenant_all ON public.membership_plans;
CREATE POLICY membership_plans_tenant_all ON public.membership_plans
    FOR ALL USING (public.is_gym_owner(gym_id))
    WITH CHECK (public.is_gym_owner(gym_id));

DROP POLICY IF EXISTS gym_members_tenant_all ON public.gym_members;
CREATE POLICY gym_members_tenant_all ON public.gym_members
    FOR ALL USING (public.is_gym_owner(gym_id))
    WITH CHECK (public.is_gym_owner(gym_id));

DROP POLICY IF EXISTS member_memberships_tenant_all ON public.member_memberships;
CREATE POLICY member_memberships_tenant_all ON public.member_memberships
    FOR ALL USING (public.is_gym_owner(gym_id))
    WITH CHECK (public.is_gym_owner(gym_id));


DROP POLICY IF EXISTS member_payments_tenant_all ON public.member_payments;
CREATE POLICY member_payments_tenant_all ON public.member_payments
    FOR ALL USING (public.is_gym_owner(gym_id))
    WITH CHECK (public.is_gym_owner(gym_id));

DROP POLICY IF EXISTS expenses_tenant_all ON public.expenses;
CREATE POLICY expenses_tenant_all ON public.expenses
    FOR ALL USING (public.is_gym_owner(gym_id))
    WITH CHECK (public.is_gym_owner(gym_id));

-- invite_codes: STRICTLY Super Admin only (never exposed openly to gym owners!)
DROP POLICY IF EXISTS invite_codes_super_only ON public.invite_codes;
CREATE POLICY invite_codes_super_only ON public.invite_codes
    FOR SELECT USING (public.is_super_admin());

-- invite_redemptions: owner sees own gym redemptions; Super Admin sees all
DROP POLICY IF EXISTS invite_redemptions_select ON public.invite_redemptions;
CREATE POLICY invite_redemptions_select ON public.invite_redemptions
    FOR SELECT USING (public.is_gym_owner(gym_id) OR public.is_super_admin());

-- subscription_requests & subscription_events: read by owning gym or Super Admin; mutations only via secure RPCs
DROP POLICY IF EXISTS sub_requests_select ON public.subscription_requests;
CREATE POLICY sub_requests_select ON public.subscription_requests
    FOR SELECT USING (public.is_gym_owner(gym_id) OR public.is_super_admin());

DROP POLICY IF EXISTS sub_events_select ON public.subscription_events;
CREATE POLICY sub_events_select ON public.subscription_events
    FOR SELECT USING (public.is_gym_owner(gym_id) OR public.is_super_admin());

-- app_settings: readable by authenticated users (for bank transfer instructions), writable only via Super Admin RPC
DROP POLICY IF EXISTS app_settings_select_auth ON public.app_settings;
CREATE POLICY app_settings_select_auth ON public.app_settings
    FOR SELECT USING (auth.uid() IS NOT NULL);

-- audit_logs: Super Admin only
DROP POLICY IF EXISTS audit_logs_super_only ON public.audit_logs;
CREATE POLICY audit_logs_super_only ON public.audit_logs
    FOR SELECT USING (public.is_super_admin());

DROP POLICY IF EXISTS blocked_emails_super_only ON public.blocked_emails;
CREATE POLICY blocked_emails_super_only ON public.blocked_emails
    FOR SELECT USING (public.is_super_admin());

-- ----------------------------------------------------------------------------
-- 5. SECURE RPC FUNCTIONS (SERVER-AUTHORITATIVE)
-- ----------------------------------------------------------------------------

-- 5.1 Bootstrap or fetch owner's gym safely
CREATE OR REPLACE FUNCTION public.bootstrap_create_or_get_gym(
    p_name TEXT,
    p_phone TEXT DEFAULT '',
    p_city TEXT DEFAULT ''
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
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Not authenticated' USING ERRCODE = '28000';
    END IF;

    SELECT * INTO v_gym
    FROM public.gyms
    WHERE owner_id = v_uid AND deleted_at IS NULL
    ORDER BY created_at ASC
    LIMIT 1;

    IF FOUND THEN
        RETURN v_gym;
    END IF;

    IF LENGTH(TRIM(COALESCE(p_name, ''))) < 2 THEN
        RAISE EXCEPTION 'Gym name must be at least 2 characters' USING ERRCODE = '22023';
    END IF;

    INSERT INTO public.gyms (
        owner_id, name, phone, city, subscription_status, subscription_expires_at
    ) VALUES (
        v_uid,
        TRIM(p_name),
        TRIM(COALESCE(p_phone, '')),
        TRIM(COALESCE(p_city, '')),
        'free',
        NULL
    )
    RETURNING * INTO v_gym;

    RETURN v_gym;
END;
$$;

-- 5.1b Check account access (blocked / deleted)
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

-- 5.2 Server-side hidden invitation code validation (never exposes active codes list)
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
        v_final := CASE
            WHEN v_invite.annual_final_price IS NOT NULL AND v_invite.annual_final_price > 0 THEN v_invite.annual_final_price
            WHEN COALESCE(v_invite.discount_percentage, 0) > 0 THEN ROUND(v_orig * (1.0 - v_invite.discount_percentage / 100.0), 2)
            ELSE COALESCE(v_plan.first_payment_amount, v_orig)
        END;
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
        'annual_final_price', CASE
            WHEN v_invite.annual_final_price IS NOT NULL AND v_invite.annual_final_price > 0 THEN v_invite.annual_final_price
            WHEN COALESCE(v_invite.discount_percentage, 0) > 0 THEN ROUND(v_invite.annual_original_price * (1.0 - v_invite.discount_percentage / 100.0), 2)
            ELSE NULL
        END,
        'discount_percentage', v_discount_pct,
        'savings_amount', v_savings,
        'message', 'Invitation code ' || v_invite.code || ' applied'
    );
END;
$$;

-- 5.3 Server-authoritative manual bank-transfer payment request submission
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

    IF v_gym.subscription_billing_cycle = 'annual'
       AND v_gym.subscription_status = 'active'
       AND v_gym.subscription_expires_at IS NOT NULL
       AND v_gym.subscription_expires_at > NOW()
       AND v_billing_cycle = 'monthly' THEN
        RAISE EXCEPTION 'Your 12-month Annual plan is active until %; monthly payments are not required.', v_gym.subscription_expires_at::DATE
            USING ERRCODE = '22023';
    END IF;

    v_is_renewal := COALESCE(v_gym.has_completed_first_payment, FALSE) AND v_billing_cycle = 'monthly';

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
            v_expected_amount := CASE
                WHEN v_invite.annual_final_price IS NOT NULL AND v_invite.annual_final_price > 0 THEN v_invite.annual_final_price
                WHEN COALESCE(v_invite.discount_percentage, 0) > 0 THEN ROUND(v_original_amount * (1.0 - v_invite.discount_percentage / 100.0), 2)
                ELSE v_plan.first_payment_amount
            END;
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
        IF v_plan.applicable_invite_code IS NOT NULL AND TRIM(v_plan.applicable_invite_code) <> '' THEN
            RAISE EXCEPTION 'Plan requires invitation code %', v_plan.applicable_invite_code USING ERRCODE = '22023';
        END IF;

        IF v_billing_cycle = 'annual' THEN
            v_original_amount := COALESCE(NULLIF(v_plan.original_price, 0), 36000.00);
            v_expected_amount := v_plan.first_payment_amount;
            v_monthly_fee := 0.00;
        ELSIF v_is_renewal THEN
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

-- 5.4 Super Admin manual approval/rejection of payment request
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
                THEN GREATEST(COALESCE(subscription_expires_at, NOW()), NOW()) + MAKE_INTERVAL(days => GREATEST(v_days, 365))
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

-- 5.5 Super Admin account controls: pause/resume/activate/block/delete & list accounts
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

    IF p_status NOT IN ('free', 'active', 'trial', 'expired', 'paused', 'suspended') THEN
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

-- 5.6 Super Admin upsert platform subscription plan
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

-- 5.7 Super Admin upsert hidden invitation code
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

-- 5.8 Super Admin update bank transfer & platform settings
DROP FUNCTION IF EXISTS public.super_admin_update_settings(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, INTEGER);
CREATE OR REPLACE FUNCTION public.super_admin_update_settings(
    p_bank_name TEXT,
    p_account_title TEXT,
    p_account_number_iban TEXT,
    p_branch_reference_instructions TEXT,
    p_support_contact TEXT,
    p_default_language TEXT DEFAULT 'en',
    p_default_expiry_alert_days INTEGER DEFAULT 7,
    p_account_number TEXT DEFAULT '',
    p_iban TEXT DEFAULT '',
    p_branch_name TEXT DEFAULT ''
)
RETURNS public.app_settings
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_settings public.app_settings;
    v_combined_iban TEXT;
BEGIN
    IF NOT public.is_super_admin() THEN
        RAISE EXCEPTION 'Forbidden: Super Admin privileges required' USING ERRCODE = '42501';
    END IF;

    v_combined_iban := NULLIF(TRIM(COALESCE(p_account_number_iban, '')), '');
    IF v_combined_iban IS NULL THEN
        v_combined_iban := TRIM(BOTH ' / ' FROM CONCAT_WS(' / ', NULLIF(TRIM(p_account_number), ''), NULLIF(TRIM(p_iban), '')));
    END IF;

    INSERT INTO public.app_settings (
        setting_key, bank_name, account_title, account_number_iban,
        account_number, iban, branch_name,
        branch_reference_instructions, support_contact, default_language,
        default_expiry_alert_days, updated_by
    ) VALUES (
        'global', p_bank_name, p_account_title, COALESCE(v_combined_iban, ''),
        COALESCE(TRIM(p_account_number), ''), COALESCE(TRIM(p_iban), ''), COALESCE(TRIM(p_branch_name), ''),
        p_branch_reference_instructions, p_support_contact, p_default_language,
        p_default_expiry_alert_days, v_uid
    )
    ON CONFLICT (setting_key) DO UPDATE
        SET bank_name = EXCLUDED.bank_name,
            account_title = EXCLUDED.account_title,
            account_number_iban = EXCLUDED.account_number_iban,
            account_number = EXCLUDED.account_number,
            iban = EXCLUDED.iban,
            branch_name = EXCLUDED.branch_name,
            branch_reference_instructions = EXCLUDED.branch_reference_instructions,
            support_contact = EXCLUDED.support_contact,
            default_language = EXCLUDED.default_language,
            default_expiry_alert_days = EXCLUDED.default_expiry_alert_days,
            updated_by = v_uid
    RETURNING * INTO v_settings;

    INSERT INTO public.audit_logs (
        actor_user_id, actor_role, action, target_type, target_id, details
    ) VALUES (
        v_uid, 'super_admin', 'update_bank_and_app_settings', 'app_settings', v_settings.id::TEXT,
        jsonb_build_object('bank_name', p_bank_name, 'branch_name', p_branch_name, 'default_language', p_default_language)
    );

    RETURN v_settings;
END;
$$;

-- 5.9 Privacy-safe platform overview aggregates for Super Admin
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
        'active_paid_gyms', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND subscription_status = 'active' AND is_blocked = FALSE AND (subscription_expires_at IS NULL OR subscription_expires_at >= NOW())),
        'trial_gyms', (SELECT COUNT(*) FROM public.gyms WHERE deleted_at IS NULL AND is_demo = FALSE AND subscription_status IN ('free', 'trial') AND has_completed_first_payment = FALSE AND is_blocked = FALSE),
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

-- 5.10 Delete ONLY explicitly tagged demo data for a gym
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

GRANT EXECUTE ON FUNCTION public.bootstrap_create_or_get_gym(TEXT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.check_my_account_access() TO authenticated;
GRANT EXECUTE ON FUNCTION public.validate_invite_code(TEXT, UUID, UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.submit_subscription_request(UUID, UUID, TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.review_subscription_request(UUID, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_list_accounts() TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_set_gym_status(UUID, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_block_account(UUID, BOOLEAN, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_delete_account(UUID, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_upsert_plan(UUID, TEXT, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, BOOLEAN, TEXT, TEXT, NUMERIC, NUMERIC, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_upsert_invite_code(UUID, TEXT, NUMERIC, NUMERIC, INTEGER, BOOLEAN, TEXT, NUMERIC, NUMERIC, NUMERIC, TIMESTAMPTZ) TO authenticated;
GRANT EXECUTE ON FUNCTION public.super_admin_update_settings(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, INTEGER, TEXT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_platform_overview() TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_demo_data_for_gym(UUID) TO authenticated;

-- ----------------------------------------------------------------------------
-- 6. PRIVATE SUPABASE STORAGE BUCKET & POLICIES (payment-receipts)
-- ----------------------------------------------------------------------------

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'payment-receipts',
    'payment-receipts',
    FALSE,
    5242880,
    ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE
    SET public = FALSE,
        file_size_limit = 5242880,
        allowed_mime_types = ARRAY['image/jpeg', 'image/png', 'image/webp'];

-- Only owning gym owner can upload into gyms/<gym_id>/...
DROP POLICY IF EXISTS receipts_insert_owner ON storage.objects;
CREATE POLICY receipts_insert_owner ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'payment-receipts'
        AND (storage.foldername(name))[1] = 'gyms'
        AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
        AND public.is_gym_owner(((storage.foldername(name))[2])::UUID)
    );

-- Only owning gym owner OR verified Super Admin can read or sign receipt URLs
DROP POLICY IF EXISTS receipts_select_owner_or_super ON storage.objects;
CREATE POLICY receipts_select_owner_or_super ON storage.objects
    FOR SELECT TO authenticated
    USING (
        bucket_id = 'payment-receipts'
        AND (
            public.is_super_admin()
            OR (
                (storage.foldername(name))[1] = 'gyms'
                AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.is_gym_owner(((storage.foldername(name))[2])::UUID)
            )
        )
    );

-- ----------------------------------------------------------------------------
-- 7. IDEMPOTENT SEED DATA (LATEST PRICING & PLACEHOLDER SETTINGS)
-- ----------------------------------------------------------------------------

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

-- Hidden invitation codes (never displayed openly on public subscription screen)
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

INSERT INTO public.invite_codes (
    code, normalized_code, plan_id, first_payment_amount, monthly_fee_amount,
    annual_original_price, annual_final_price, discount_percentage, is_active, notes
) VALUES (
    'GYM BODY 50',
    'GYMBODY50',
    NULL,
    6000.00,
    1500.00,
    36000.00,
    NULL,
    0.00,
    TRUE,
    'Hidden partner code: Monthly Rs. 6,000 first / Rs. 1,500 renewal'
)
ON CONFLICT (normalized_code) DO UPDATE
    SET plan_id = NULL,
        first_payment_amount = 6000.00,
        monthly_fee_amount = 1500.00,
        annual_original_price = 36000.00,
        annual_final_price = NULL,
        discount_percentage = 0.00,
        is_active = TRUE,
        notes = EXCLUDED.notes,
        version = public.invite_codes.version + 1;

INSERT INTO public.invite_codes (
    code, normalized_code, plan_id, first_payment_amount, monthly_fee_amount,
    annual_original_price, annual_final_price, discount_percentage, is_active, notes
) VALUES (
    'GYM BODY60',
    'GYMBODY60',
    NULL,
    3000.00,
    1500.00,
    36000.00,
    NULL,
    0.00,
    TRUE,
    'Hidden partner code: Monthly Rs. 3,000 first / Rs. 1,500 renewal'
)
ON CONFLICT (normalized_code) DO UPDATE
    SET plan_id = NULL,
        first_payment_amount = 3000.00,
        monthly_fee_amount = 1500.00,
        annual_original_price = 36000.00,
        annual_final_price = NULL,
        discount_percentage = 0.00,
        is_active = TRUE,
        notes = EXCLUDED.notes,
        version = public.invite_codes.version + 1;

INSERT INTO public.app_settings (setting_key)
VALUES ('global')
ON CONFLICT (setting_key) DO NOTHING;

-- Notify PostgREST to reload schema cache
NOTIFY pgrst, 'reload schema';

COMMIT;

-- ============================================================================
-- 8. ONE-TIME SAFE SUPER ADMIN BOOTSTRAP (RUN SEPARATELY AFTER SIGNING UP)
-- ============================================================================
-- Instructions:
--   1. Sign up once in the Gym Sales Tracker app (or Supabase Auth Users).
--   2. Copy your Auth User UUID from Supabase Dashboard -> Authentication -> Users.
--   3. Replace 'REPLACE_WITH_YOUR_AUTH_USER_UUID' below and run ONLY this block.
--
-- DO $$
-- DECLARE
--     v_super_admin_uuid UUID := 'REPLACE_WITH_YOUR_AUTH_USER_UUID';
-- BEGIN
--     INSERT INTO public.user_roles (user_id, role)
--     VALUES (v_super_admin_uuid, 'super_admin')
--     ON CONFLICT (user_id) DO UPDATE SET role = 'super_admin', updated_at = NOW();
--
--     INSERT INTO public.audit_logs (actor_user_id, actor_role, action, target_type, target_id, reason)
--     VALUES (v_super_admin_uuid, 'system', 'bootstrap_super_admin', 'user_roles', v_super_admin_uuid::TEXT, 'One-time SQL bootstrap');
-- END $$;
--
-- Verification Queries (run after executing setup & bootstrap):
--   SELECT tablename, rowsecurity FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename;
--   SELECT id, name, public FROM storage.buckets WHERE id = 'payment-receipts';
--   SELECT code, name, first_payment_amount, monthly_fee_amount, is_public FROM public.platform_subscription_plans;
--   SELECT code, first_payment_amount, monthly_fee_amount, is_active FROM public.invite_codes;
--   SELECT ur.user_id, p.email, ur.role FROM public.user_roles ur LEFT JOIN public.profiles p ON p.id = ur.user_id;
