package com.example.data.repository

import com.example.data.remote.*
import com.example.data.sync.SyncEngine

class SuperAdminRepository(
    private val supabase: SupabaseClient,
    private val syncEngine: SyncEngine
) {
    private fun requireOnlineError(): ApiResult.Error =
        ApiResult.Error(ErrorKind.NETWORK, "Internet connection is required for Super Admin operations")

    suspend fun loadOverview(): ApiResult<PlatformOverviewDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchPlatformOverview()

    suspend fun loadAllGyms(): ApiResult<List<GymDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAllGymsSuperAdmin()

    suspend fun loadAccounts(): ApiResult<List<SuperAdminAccountDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAccountsSuperAdmin()

    suspend fun loadAllPaymentRequests(): ApiResult<List<SubscriptionRequestDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAllSubscriptionRequestsSuperAdmin()

    suspend fun getShortLivedReceiptUrl(storagePath: String): ApiResult<String> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.createSignedReceiptUrl(storagePath)

    suspend fun reviewPaymentRequest(
        requestId: String,
        decision: String,
        reason: String
    ): ApiResult<SubscriptionRequestDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.reviewSubscriptionRequest(requestId, decision, reason)

    suspend fun setGymStatus(gymId: String, status: String, reason: String): ApiResult<GymDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.setGymStatusSuperAdmin(gymId, status, reason)

    suspend fun blockAccount(gymId: String, block: Boolean, reason: String): ApiResult<GymDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.blockAccountSuperAdmin(gymId, block, reason)

    suspend fun deleteAccount(gymId: String, reason: String): ApiResult<Unit> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.deleteAccountSuperAdmin(gymId, reason)

    suspend fun loadPlatformPlans(): ApiResult<List<PlatformPlanDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchPublicPlans()

    suspend fun upsertPlatformPlan(
        id: String?,
        code: String,
        name: String,
        firstPayment: String,
        monthlyFee: String,
        durationDays: Int,
        isPublic: Boolean,
        isActive: Boolean,
        description: String = "",
        billingCycle: String = "monthly",
        originalPrice: String = firstPayment,
        discountPercentage: String = "0",
        applicableInviteCode: String? = null
    ): ApiResult<PlatformPlanDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.upsertPlatformPlanSuperAdmin(
            id = id,
            code = code,
            name = name,
            firstPayment = firstPayment,
            monthlyFee = monthlyFee,
            durationDays = durationDays,
            isPublic = isPublic,
            isActive = isActive,
            description = description,
            billingCycle = billingCycle,
            originalPrice = originalPrice,
            discountPercentage = discountPercentage,
            applicableInviteCode = applicableInviteCode
        )

    suspend fun loadInviteCodes(): ApiResult<List<InviteCodeDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAllInviteCodesSuperAdmin()

    suspend fun loadInviteRedemptions(): ApiResult<List<InviteRedemptionDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchInviteRedemptionsSuperAdmin()

    suspend fun upsertInviteCode(
        id: String?,
        code: String,
        firstPayment: String,
        monthlyFee: String,
        maxUses: Int?,
        isActive: Boolean,
        notes: String,
        annualOriginalPrice: String = "36000",
        annualFinalPrice: String = "12000",
        discountPercentage: String = "0",
        expiresAt: String? = null
    ): ApiResult<InviteCodeDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.upsertInviteCodeSuperAdmin(
            id = id,
            code = code,
            firstPayment = firstPayment,
            monthlyFee = monthlyFee,
            maxUses = maxUses,
            isActive = isActive,
            notes = notes,
            annualOriginalPrice = annualOriginalPrice,
            annualFinalPrice = annualFinalPrice,
            discountPercentage = discountPercentage,
            expiresAt = expiresAt
        )

    suspend fun loadAppSettings(): ApiResult<AppSettingsDto?> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAppSettings()

    suspend fun updateAppSettings(
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String,
        instructions: String,
        supportContact: String,
        defaultLang: String,
        expiryAlertDays: Int
    ): ApiResult<AppSettingsDto> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.updateAppSettingsSuperAdmin(
            bankName, accountTitle, accountNumber, iban, branchName,
            instructions, supportContact, defaultLang, expiryAlertDays
        )

    suspend fun loadAuditLogs(): ApiResult<List<AuditLogDto>> =
        if (!syncEngine.isCurrentlyOnline()) requireOnlineError()
        else supabase.fetchAuditLogsSuperAdmin()
}
