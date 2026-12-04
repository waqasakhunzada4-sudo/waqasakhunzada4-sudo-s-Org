-- ============================================================================
-- GYM SALES TRACKER — ADDITIVE MIGRATION V4
-- Free Plan 15-Member Limit, Authoritative Expiry Enforcement, 365-Day Annual
-- Duration & Monthly Billing-Month Fee Deduplication
-- ============================================================================
-- Safe & Idempotent: safe to run on already-initialized Supabase databases.
-- Does NOT drop any tables or delete any existing member/payment records.
-- ============================================================================

BEGIN;

-- 1. Allow 'free' in gyms.subscription_status check constraint
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.gyms'::regclass
          AND conname = 'gyms_subscription_status_check'
    ) THEN
        ALTER TABLE public.gyms DROP CONSTRAINT gyms_subscription_status_check;
    END IF;
    ALTER TABLE public.gyms
        ADD CONSTRAINT gyms_subscription_status_check
        CHECK (subscription_status IN ('free', 'trial', 'pending', 'active', 'expired', 'paused', 'blocked', 'suspended'));
END $$;

ALTER TABLE public.gyms ALTER COLUMN subscription_status SET DEFAULT 'free';

DROP POLICY IF EXISTS gyms_insert_owner ON public.gyms;
CREATE POLICY gyms_insert_owner ON public.gyms
    FOR INSERT WITH CHECK (owner_id = auth.uid() AND subscription_status IN ('free', 'trial', 'pending'));

-- 2. Add billing_month column on member_memberships and member_payments & backfill
ALTER TABLE public.member_memberships
    ADD COLUMN IF NOT EXISTS billing_month TEXT NOT NULL DEFAULT '';

UPDATE public.member_memberships
SET billing_month = TO_CHAR(COALESCE(start_date, CURRENT_DATE), 'YYYY-MM')
WHERE NULLIF(TRIM(COALESCE(billing_month, '')), '') IS NULL;

ALTER TABLE public.member_payments
    ADD COLUMN IF NOT EXISTS billing_month TEXT NOT NULL DEFAULT '';

UPDATE public.member_payments mp
SET billing_month = COALESCE(
    (SELECT NULLIF(TRIM(mm.billing_month), '') FROM public.member_memberships mm WHERE mm.id = mp.membership_id),
    TO_CHAR(COALESCE(mp.paid_at, NOW()) AT TIME ZONE 'UTC', 'YYYY-MM')
)
WHERE NULLIF(TRIM(COALESCE(mp.billing_month, '')), '') IS NULL;

CREATE INDEX IF NOT EXISTS idx_memberships_billing_month
    ON public.member_memberships(gym_id, member_id, billing_month)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_payments_billing_month
    ON public.member_payments(gym_id, member_id, billing_month)
    WHERE deleted_at IS NULL;

-- 3. Server-authoritative access & member limit functions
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

-- 4. Enforcement triggers on gym_members, member_memberships, and member_payments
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

-- 5. Update RPCs for clean Free Plan bootstrap and exact 365-day Annual duration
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

NOTIFY pgrst, 'reload schema';

COMMIT;
