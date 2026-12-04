package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "gyms",
    indices = [Index(value = ["ownerId"])]
)
data class GymEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val city: String = "",
    val currency: String = "PKR",
    val subscriptionStatus: String = "trial",
    val currentPlanId: String? = null,
    val subscriptionBillingCycle: String = "monthly",
    val hasCompletedFirstPayment: Boolean = false,
    val lockedPlanName: String? = null,
    val lockedFirstPaymentAmount: String? = null,
    val lockedMonthlyFeeAmount: String? = null,
    val lockedAnnualAmount: String? = null,
    val lockedInviteCode: String? = null,
    val subscriptionStartedAt: String? = null,
    val subscriptionExpiresAt: String? = null,
    val suspensionReason: String? = null,
    val isBlocked: Boolean = false,
    val blockedReason: String? = null,
    val expiryAlertDays: Int = 7,
    val isDemo: Boolean = false,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "membership_plans",
    indices = [Index(value = ["gymId"])]
)
data class MembershipPlanEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val name: String,
    val durationDays: Int,
    val fee: String, // BigDecimal string
    val description: String = "",
    val isActive: Boolean = true,
    val isDemo: Boolean = false,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "gym_members",
    indices = [Index(value = ["gymId", "normalizedPhone"]), Index(value = ["gymId", "status"])]
)
data class MemberEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val fullName: String,
    val phone: String,
    val normalizedPhone: String,
    val email: String = "",
    val gender: String = "",
    val joinDate: String,
    val emergencyContact: String = "",
    val notes: String = "",
    val planId: String? = null,
    val planName: String = "",
    val membershipStartDate: String? = null,
    val membershipExpiryDate: String? = null,
    val feeAmount: String = "0.00",
    val discountAmount: String = "0.00",
    val admissionFee: String = "0.00",
    val admissionFeeReceived: Boolean = false,
    val photoUri: String = "",
    val status: String = "active", // active, expired, left, archived, paused
    val isArchived: Boolean = false,
    val isDemo: Boolean = false,
    val idempotencyKey: String? = null,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "member_memberships",
    indices = [Index(value = ["gymId", "memberId"])]
)
data class MemberMembershipEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val memberId: String,
    val planId: String? = null,
    val planName: String,
    val startDate: String,
    val expiryDate: String,
    val fee: String,
    val discount: String = "0.00",
    val netFee: String,
    val status: String = "active",
    val billingMonth: String = "",
    val isDemo: Boolean = false,
    val idempotencyKey: String? = null,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)


@Entity(
    tableName = "member_payments",
    indices = [Index(value = ["gymId", "paidAt"]), Index(value = ["gymId", "memberId"])]
)
data class MemberPaymentEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val memberId: String,
    val memberName: String = "",
    val membershipId: String? = null,
    val amount: String,
    val discountAmount: String = "0.00",
    val dueAmount: String = "0.00",
    val transactionType: String = "payment", // payment, partial, refund, adjustment
    val paymentMethod: String = "cash", // cash, bank_transfer, card, other
    val description: String = "",
    val notes: String = "",
    val remainingBalance: String = "0.00",
    val paidAt: String,
    val paidDate: String,
    val billingMonth: String = "",
    val recordedByUserId: String,
    val isDemo: Boolean = false,
    val idempotencyKey: String? = null,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["gymId", "expenseDate"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val category: String,
    val amount: String,
    val expenseDate: String,
    val description: String = "",
    val receiptNote: String = "",
    val recordedByUserId: String,
    val isDemo: Boolean = false,
    val idempotencyKey: String? = null,
    val version: Int = 1,
    val updatedAt: String = "",
    val deletedAt: String? = null,
    val syncStatus: String = "SYNCED"
)

@Entity(tableName = "platform_subscription_plans")
data class PlatformPlanEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val billingCycle: String = "monthly",
    val originalPrice: String = "8000.00",
    val firstPaymentAmount: String,
    val monthlyFeeAmount: String,
    val discountPercentage: String = "0.00",
    val applicableInviteCode: String? = null,
    val durationDays: Int = 30,
    val isPublic: Boolean = true,
    val isActive: Boolean = true,
    val description: String = "",
    val version: Int = 1,
    val updatedAt: String = ""
)

@Entity(
    tableName = "subscription_requests",
    indices = [Index(value = ["gymId", "status"])]
)
data class SubscriptionRequestEntity(
    @PrimaryKey val id: String,
    val gymId: String,
    val requesterUserId: String,
    val planId: String,
    val planName: String = "",
    val appliedInviteCode: String? = null,
    val expectedAmount: String,
    val monthlyFeeSnapshot: String,
    val billingCycle: String = "monthly",
    val originalAmount: String = "0.00",
    val discountPercentage: String = "0.00",
    val savingsAmount: String = "0.00",
    val durationDays: Int = 30,
    val isRenewal: Boolean = false,
    val payerName: String,
    val payerPhone: String,
    val paymentMethod: String = "bank_transfer",
    val receiptStoragePath: String? = null,
    val localReceiptUri: String? = null,
    val receiptMimeType: String? = null,
    val receiptFileSize: Long = 0L,
    val status: String = "pending", // pending, approved, rejected, resubmission_required, local_draft
    val reviewerNotes: String? = null,
    val reviewedAt: String? = null,
    val idempotencyKey: String,
    val createdAt: String,
    val updatedAt: String,
    val syncStatus: String = "SYNCED"
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val settingKey: String = "global",
    val bankName: String = "",
    val accountTitle: String = "",
    val accountNumberIban: String = "",
    val accountNumber: String = "",
    val iban: String = "",
    val branchName: String = "",
    val branchReferenceInstructions: String = "",
    val supportContact: String = "",
    val defaultLanguage: String = "en",
    val defaultExpiryAlertDays: Int = 7,
    val trialDays: Int = 14,
    val updatedAt: String = ""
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

    fun resolvedBranchName(): String = branchName
}

@Entity(
    tableName = "outbox_operations",
    indices = [Index(value = ["status", "nextRetryAt"]), Index(value = ["gymId"])]
)
data class OutboxOperationEntity(
    @PrimaryKey val operationId: String,
    val entityType: String, // GYM, PLAN, MEMBER, MEMBERSHIP, PAYMENT, EXPENSE, SUBSCRIPTION_REQUEST
    val entityId: String,
    val operationType: String, // UPSERT, DELETE
    val payloadJson: String,
    val gymId: String,
    val userId: String,
    val expectedVersion: Int = 1,
    val retryCount: Int = 0,
    val nextRetryAt: Long = 0L,
    val status: String = "PENDING", // PENDING, IN_FLIGHT, FAILED
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val gymId: String,
    val fieldSummary: String,
    val localJson: String,
    val cloudJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
