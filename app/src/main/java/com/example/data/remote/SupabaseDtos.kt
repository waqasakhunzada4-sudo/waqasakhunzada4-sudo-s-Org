package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val email: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long? = null,
    val user: AuthUserDto? = null
)

@JsonClass(generateAdapter = true)
data class UserRoleDto(
    @Json(name = "user_id") val userId: String,
    val role: String
)

@JsonClass(generateAdapter = true)
data class AccountAccessDto(
    val allowed: Boolean = true,
    @Json(name = "is_blocked") val isBlocked: Boolean = false,
    @Json(name = "is_deleted") val isDeleted: Boolean = false,
    val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class GymDto(
    val id: String,
    @Json(name = "owner_id") val ownerId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val city: String = "",
    val currency: String = "PKR",
    @Json(name = "subscription_status") val subscriptionStatus: String = "trial",
    @Json(name = "current_plan_id") val currentPlanId: String? = null,
    @Json(name = "subscription_billing_cycle") val subscriptionBillingCycle: String = "monthly",
    @Json(name = "has_completed_first_payment") val hasCompletedFirstPayment: Boolean = false,
    @Json(name = "locked_plan_name") val lockedPlanName: String? = null,
    @Json(name = "locked_first_payment_amount") val lockedFirstPaymentAmount: String? = null,
    @Json(name = "locked_monthly_fee_amount") val lockedMonthlyFeeAmount: String? = null,
    @Json(name = "locked_annual_amount") val lockedAnnualAmount: String? = null,
    @Json(name = "locked_invite_code") val lockedInviteCode: String? = null,
    @Json(name = "subscription_started_at") val subscriptionStartedAt: String? = null,
    @Json(name = "subscription_expires_at") val subscriptionExpiresAt: String? = null,
    @Json(name = "suspension_reason") val suspensionReason: String? = null,
    @Json(name = "is_blocked") val isBlocked: Boolean = false,
    @Json(name = "blocked_reason") val blockedReason: String? = null,
    @Json(name = "expiry_alert_days") val expiryAlertDays: Int = 7,
    @Json(name = "is_demo") val isDemo: Boolean = false,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MembershipPlanDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    val name: String,
    @Json(name = "duration_days") val durationDays: Int,
    val fee: String,
    val description: String = "",
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "is_demo") val isDemo: Boolean = false,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MemberDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "full_name") val fullName: String,
    val phone: String = "",
    @Json(name = "normalized_phone") val normalizedPhone: String = "",
    val email: String = "",
    val gender: String = "",
    @Json(name = "join_date") val joinDate: String,
    @Json(name = "emergency_contact") val emergencyContact: String = "",
    val notes: String = "",
    @Json(name = "plan_id") val planId: String? = null,
    @Json(name = "plan_name") val planName: String = "",
    @Json(name = "membership_start_date") val membershipStartDate: String? = null,
    @Json(name = "membership_expiry_date") val membershipExpiryDate: String? = null,
    @Json(name = "fee_amount") val feeAmount: String = "0.00",
    @Json(name = "discount_amount") val discountAmount: String = "0.00",
    @Json(name = "admission_fee") val admissionFee: String = "0.00",
    @Json(name = "admission_fee_received") val admissionFeeReceived: Boolean = false,
    @Json(name = "photo_url") val photoUrl: String = "",
    val status: String = "active",
    @Json(name = "is_archived") val isArchived: Boolean = false,
    @Json(name = "is_demo") val isDemo: Boolean = false,
    @Json(name = "idempotency_key") val idempotencyKey: String? = null,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MemberMembershipDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "member_id") val memberId: String,
    @Json(name = "plan_id") val planId: String? = null,
    @Json(name = "plan_name") val planName: String,
    @Json(name = "start_date") val startDate: String,
    @Json(name = "expiry_date") val expiryDate: String,
    val fee: String,
    val discount: String = "0.00",
    @Json(name = "net_fee") val netFee: String,
    val status: String = "active",
    @Json(name = "billing_month") val billingMonth: String = "",
    @Json(name = "is_demo") val isDemo: Boolean = false,
    @Json(name = "idempotency_key") val idempotencyKey: String? = null,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MemberPaymentDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "member_id") val memberId: String,
    @Json(name = "membership_id") val membershipId: String? = null,
    val amount: String,
    @Json(name = "discount_amount") val discountAmount: String = "0.00",
    @Json(name = "due_amount") val dueAmount: String = "0.00",
    @Json(name = "transaction_type") val transactionType: String = "payment",
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    val description: String = "",
    val notes: String = "",
    @Json(name = "remaining_balance") val remainingBalance: String = "0.00",
    @Json(name = "paid_at") val paidAt: String,
    @Json(name = "billing_month") val billingMonth: String = "",
    @Json(name = "recorded_by_user_id") val recordedByUserId: String? = null,
    @Json(name = "is_demo") val isDemo: Boolean = false,
    @Json(name = "idempotency_key") val idempotencyKey: String? = null,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ExpenseDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    val category: String,
    val amount: String,
    @Json(name = "expense_date") val expenseDate: String,
    val description: String = "",
    @Json(name = "receipt_note") val receiptNote: String = "",
    @Json(name = "recorded_by_user_id") val recordedByUserId: String? = null,
    @Json(name = "is_demo") val isDemo: Boolean = false,
    @Json(name = "idempotency_key") val idempotencyKey: String? = null,
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "deleted_at") val deletedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PlatformPlanDto(
    val id: String,
    val code: String,
    val name: String,
    @Json(name = "billing_cycle") val billingCycle: String = "monthly",
    @Json(name = "original_price") val originalPrice: String = "8000.00",
    @Json(name = "first_payment_amount") val firstPaymentAmount: String,
    @Json(name = "monthly_fee_amount") val monthlyFeeAmount: String,
    @Json(name = "discount_percentage") val discountPercentage: String = "0.00",
    @Json(name = "applicable_invite_code") val applicableInviteCode: String? = null,
    @Json(name = "duration_days") val durationDays: Int = 30,
    @Json(name = "is_public") val isPublic: Boolean = true,
    @Json(name = "is_active") val isActive: Boolean = true,
    val description: String = "",
    val version: Int = 1,
    @Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class InviteCodeDto(
    val id: String,
    val code: String,
    @Json(name = "normalized_code") val normalizedCode: String,
    @Json(name = "plan_id") val planId: String? = null,
    @Json(name = "first_payment_amount") val firstPaymentAmount: String,
    @Json(name = "monthly_fee_amount") val monthlyFeeAmount: String,
    @Json(name = "annual_original_price") val annualOriginalPrice: String = "36000.00",
    @Json(name = "annual_final_price") val annualFinalPrice: String? = null,
    @Json(name = "discount_percentage") val discountPercentage: String = "0.00",
    @Json(name = "max_uses") val maxUses: Int? = null,
    @Json(name = "used_count") val usedCount: Int = 0,
    @Json(name = "expires_at") val expiresAt: String? = null,
    @Json(name = "is_active") val isActive: Boolean = true,
    val notes: String = ""
)

@JsonClass(generateAdapter = true)
data class InviteValidationResultDto(
    val valid: Boolean = false,
    @Json(name = "invite_code_id") val inviteCodeId: String? = null,
    val code: String? = null,
    @Json(name = "plan_id") val planId: String? = null,
    @Json(name = "first_payment_amount") val firstPaymentAmount: String? = null,
    @Json(name = "monthly_fee_amount") val monthlyFeeAmount: String? = null,
    @Json(name = "monthly_first_payment") val monthlyFirstPayment: String? = null,
    @Json(name = "monthly_renewal_amount") val monthlyRenewalAmount: String? = null,
    @Json(name = "annual_original_price") val annualOriginalPrice: String? = null,
    @Json(name = "annual_final_price") val annualFinalPrice: String? = null,
    @Json(name = "discount_percentage") val discountPercentage: String? = null,
    @Json(name = "savings_amount") val savingsAmount: String? = null,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class SubscriptionRequestDto(
    val id: String,
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "requester_user_id") val requesterUserId: String,
    @Json(name = "plan_id") val planId: String,
    @Json(name = "invite_code_id") val inviteCodeId: String? = null,
    @Json(name = "applied_invite_code") val appliedInviteCode: String? = null,
    @Json(name = "expected_amount") val expectedAmount: String,
    @Json(name = "monthly_fee_snapshot") val monthlyFeeSnapshot: String,
    @Json(name = "billing_cycle") val billingCycle: String = "monthly",
    @Json(name = "original_amount") val originalAmount: String = "0.00",
    @Json(name = "discount_percentage") val discountPercentage: String = "0.00",
    @Json(name = "savings_amount") val savingsAmount: String = "0.00",
    @Json(name = "duration_days") val durationDays: Int = 30,
    @Json(name = "is_renewal") val isRenewal: Boolean = false,
    @Json(name = "payer_name") val payerName: String,
    @Json(name = "payer_phone") val payerPhone: String,
    @Json(name = "payment_method") val paymentMethod: String = "bank_transfer",
    @Json(name = "receipt_storage_path") val receiptStoragePath: String? = null,
    @Json(name = "receipt_mime_type") val receiptMimeType: String? = null,
    @Json(name = "receipt_file_size") val receiptFileSize: Long = 0L,
    val status: String = "pending",
    @Json(name = "reviewer_notes") val reviewerNotes: String? = null,
    @Json(name = "reviewed_at") val reviewedAt: String? = null,
    @Json(name = "idempotency_key") val idempotencyKey: String? = null,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AppSettingsDto(
    @Json(name = "setting_key") val settingKey: String = "global",
    @Json(name = "bank_name") val bankName: String = "",
    @Json(name = "account_title") val accountTitle: String = "",
    @Json(name = "account_number_iban") val accountNumberIban: String = "",
    @Json(name = "account_number") val accountNumber: String = "",
    val iban: String = "",
    @Json(name = "branch_name") val branchName: String = "",
    @Json(name = "branch_reference_instructions") val branchReferenceInstructions: String = "",
    @Json(name = "support_contact") val supportContact: String = "",
    @Json(name = "default_language") val defaultLanguage: String = "en",
    @Json(name = "default_expiry_alert_days") val defaultExpiryAlertDays: Int = 7,
    @Json(name = "trial_days") val trialDays: Int = 14,
    @Json(name = "updated_at") val updatedAt: String = ""
) {
    fun resolvedAccountNumber(): String {
        if (accountNumber.isNotBlank()) return accountNumber
        val parts = accountNumberIban.split("/").map { it.trim() }.filter { it.isNotBlank() }
        return parts.firstOrNull { !it.startsWith("PK", ignoreCase = true) } ?: accountNumberIban
    }

    fun resolvedIban(): String {
        if (iban.isNotBlank()) return iban
        val parts = accountNumberIban.split("/").map { it.trim() }.filter { it.isNotBlank() }
        return parts.firstOrNull { it.startsWith("PK", ignoreCase = true) } ?: ""
    }
}

@JsonClass(generateAdapter = true)
data class PlatformOverviewDto(
    @Json(name = "total_gyms") val totalGyms: Int = 0,
    @Json(name = "active_paid_gyms") val activePaidGyms: Int = 0,
    @Json(name = "trial_gyms") val trialGyms: Int = 0,
    @Json(name = "expired_subscriptions") val expiredSubscriptions: Int = 0,
    @Json(name = "paused_accounts") val pausedAccounts: Int = 0,
    @Json(name = "blocked_accounts") val blockedAccounts: Int = 0,
    @Json(name = "suspended_gyms") val suspendedGyms: Int = 0,
    @Json(name = "pending_payment_requests") val pendingPaymentRequests: Int = 0,
    @Json(name = "monthly_revenue") val monthlyRevenue: String = "0.00",
    @Json(name = "annual_revenue") val annualRevenue: String = "0.00",
    @Json(name = "total_members_aggregate") val totalMembersAggregate: Int = 0
)

@JsonClass(generateAdapter = true)
data class SuperAdminAccountDto(
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "owner_id") val ownerId: String,
    @Json(name = "user_name") val userName: String = "",
    val email: String = "",
    val phone: String = "",
    @Json(name = "gym_name") val gymName: String = "",
    val city: String = "",
    @Json(name = "registration_date") val registrationDate: String = "",
    @Json(name = "selected_plan_name") val selectedPlanName: String = "",
    @Json(name = "applied_invite_code") val appliedInviteCode: String? = null,
    @Json(name = "latest_payment_status") val latestPaymentStatus: String = "none",
    @Json(name = "subscription_status") val subscriptionStatus: String = "trial",
    @Json(name = "billing_cycle") val billingCycle: String = "monthly",
    @Json(name = "expiry_date") val expiryDate: String? = null,
    @Json(name = "is_blocked") val isBlocked: Boolean = false,
    @Json(name = "blocked_reason") val blockedReason: String? = null,
    @Json(name = "has_completed_first_payment") val hasCompletedFirstPayment: Boolean = false,
    @Json(name = "locked_monthly_fee") val lockedMonthlyFee: String? = null,
    @Json(name = "locked_annual_amount") val lockedAnnualAmount: String? = null
)

@JsonClass(generateAdapter = true)
data class AuditLogDto(
    val id: String,
    @Json(name = "actor_role") val actorRole: String = "",
    val action: String,
    @Json(name = "target_type") val targetType: String = "",
    @Json(name = "target_id") val targetId: String = "",
    @Json(name = "gym_id") val gymId: String? = null,
    val reason: String? = null,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class InviteRedemptionDto(
    val id: String,
    @Json(name = "code_snapshot") val codeSnapshot: String,
    @Json(name = "gym_id") val gymId: String,
    @Json(name = "redeemed_at") val redeemedAt: String
)

@JsonClass(generateAdapter = true)
data class SignedUrlResponseDto(
    @Json(name = "signedURL") val signedUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class SupabaseErrorDto(
    val message: String? = null,
    val error: String? = null,
    @Json(name = "error_description") val errorDescription: String? = null,
    val code: String? = null
)
