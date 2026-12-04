-- ============================================================================
-- GYM SALES TRACKER — ADDITIVE MIGRATION v2 (MEMBER HISTORY, FEES & BANK DETAILS)
-- ============================================================================
-- Run this script once in your Supabase Dashboard -> SQL Editor.
-- Safety:
--   - 100% additive & idempotent (NO DROP TABLE, NO TRUNCATE, NO RLS weakening)
--   - Preserves all existing gyms, members, memberships, payments, attendance,
--     plans, invite codes, and Super Admin permissions.
-- ============================================================================

BEGIN;

-- 1. Separate official bank fields on app_settings
ALTER TABLE public.app_settings
    ADD COLUMN IF NOT EXISTS account_number TEXT NOT NULL DEFAULT '';

ALTER TABLE public.app_settings
    ADD COLUMN IF NOT EXISTS iban TEXT NOT NULL DEFAULT '';

ALTER TABLE public.app_settings
    ADD COLUMN IF NOT EXISTS branch_name TEXT NOT NULL DEFAULT '';

-- 2. Member status 'left' + admission fee tracking + optional photo reference
ALTER TABLE public.gym_members
    DROP CONSTRAINT IF EXISTS gym_members_status_check;

ALTER TABLE public.gym_members
    ADD CONSTRAINT gym_members_status_check
    CHECK (status IN ('active', 'expired', 'archived', 'paused', 'left'));

ALTER TABLE public.gym_members
    ADD COLUMN IF NOT EXISTS admission_fee NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (admission_fee >= 0);

ALTER TABLE public.gym_members
    ADD COLUMN IF NOT EXISTS admission_fee_received BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE public.gym_members
    ADD COLUMN IF NOT EXISTS photo_url TEXT NOT NULL DEFAULT '';

-- 3. Optional description & remaining balance snapshot on member_payments
ALTER TABLE public.member_payments
    ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '';

ALTER TABLE public.member_payments
    ADD COLUMN IF NOT EXISTS remaining_balance NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (remaining_balance >= 0);

-- 4. Update super_admin_update_settings RPC to store separate bank fields
--    while keeping account_number_iban synchronized for backward compatibility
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
        jsonb_build_object(
            'bank_name', p_bank_name,
            'branch_name', p_branch_name,
            'default_language', p_default_language
        )
    );

    RETURN v_settings;
END;
$$;

GRANT EXECUTE ON FUNCTION public.super_admin_update_settings(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, INTEGER, TEXT, TEXT, TEXT) TO authenticated;

-- Reload PostgREST schema cache
NOTIFY pgrst, 'reload schema';

COMMIT;
