package com.example.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.room.withTransaction
import com.example.config.SupabaseConfig
import com.example.data.local.*
import com.example.data.remote.*
import com.example.util.DateUtil
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.io.File
import kotlin.math.min

enum class SyncStatusBadge {
    ONLINE,
    OFFLINE,
    SYNCING,
    PENDING_SYNC,
    SYNC_FAILED
}

data class SyncState(
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val lastSyncAt: Long = 0L,
    val lastError: String? = null
) {
    val badge: SyncStatusBadge
        get() = when {
            isSyncing -> SyncStatusBadge.SYNCING
            !isOnline -> SyncStatusBadge.OFFLINE
            failedCount > 0 -> SyncStatusBadge.SYNC_FAILED
            pendingCount > 0 -> SyncStatusBadge.PENDING_SYNC
            else -> SyncStatusBadge.ONLINE
        }
}

class SyncEngine(
    private val context: Context,
    private val db: AppDatabase,
    private val supabase: SupabaseClient,
    private val tokenStore: SecureTokenStore,
    private val prefs: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    private val _isSyncing = MutableStateFlow(false)
    private val _lastError = MutableStateFlow<String?>(null)
    private val _activeGymId = MutableStateFlow(tokenStore.getSession()?.activeGymId ?: "")

    val syncState: StateFlow<SyncState> = combine(
        combine(_isOnline, _isSyncing, _lastError) { online, syncing, err -> Triple(online, syncing, err) },
        _activeGymId.flatMapLatest { gymId -> db.outboxDao().observePendingCount(gymId) },
        _activeGymId.flatMapLatest { gymId -> db.outboxDao().observeFailedCount(gymId) },
        prefs.lastSyncAtFlow
    ) { (online, syncing, err), pending, failed, lastSync ->
        SyncState(online, syncing, pending, failed, lastSync, err)
    }.stateIn(scope, SharingStarted.Eagerly, SyncState(isOnline = _isOnline.value))

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun startMonitoring() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        if (networkCallback != null) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !_isOnline.value
                _isOnline.value = true
                if (wasOffline) {
                    triggerSync(manual = false)
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentConnectivity()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _isOnline.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        networkCallback = cb
        try {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
        } catch (_: Exception) {
            _isOnline.value = checkCurrentConnectivity()
        }
    }

    fun stopMonitoring() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkCallback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        networkCallback = null
    }

    fun setActiveGymId(gymId: String) {
        _activeGymId.value = gymId
    }

    fun isCurrentlyOnline(): Boolean {
        val online = checkCurrentConnectivity()
        _isOnline.value = online
        return online
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return try {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun triggerSync(manual: Boolean = false) {
        scope.launch {
            syncNow(manual)
        }
    }

    suspend fun syncNow(manual: Boolean = false): Result<Unit> {
        val session = tokenStore.getSession() ?: return Result.success(Unit)
        if (!isCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Offline"))
        }
        if (_isSyncing.value) return Result.success(Unit)

        _isSyncing.value = true
        if (manual) {
            db.outboxDao().resetAllForRetry()
            _lastError.value = null
        }

        return try {
            val gymId = tokenStore.getSession()?.activeGymId
            // 1. Flush outbox in deterministic dependency order
            val order = listOf(
                "GYM", "PLAN", "MEMBER", "MEMBERSHIP", "PAYMENT", "EXPENSE", "SUBSCRIPTION_REQUEST"
            )
            val nowMs = System.currentTimeMillis()
            val due = db.outboxDao().getDueOperations(nowMs)
                .filter { it.userId == session.userId }
                .sortedWith(compareBy({ order.indexOf(it.entityType).let { idx -> if (idx < 0) 99 else idx } }, { it.createdAt }))

            for (op in due) {
                if (!isCurrentlyOnline()) break
                val processRes = processOutboxOperation(op)
                if (processRes is ApiResult.Success) {
                    db.outboxDao().deleteById(op.operationId)
                } else if (processRes is ApiResult.Error) {
                    handleOutboxFailure(op, processRes)
                    if (processRes.kind == ErrorKind.AUTH || processRes.kind == ErrorKind.NETWORK) {
                        _lastError.value = processRes.message
                        break
                    }
                }
            }

            // 2. Pull cloud state for active gym & global plans/settings
            pullGlobalMetadata()
            if (!gymId.isNullOrBlank()) {
                pullGymData(gymId, session.userId)
            }
            prefs.setLastSyncAt(System.currentTimeMillis())
            _lastError.value = null
            Result.success(Unit)
        } catch (e: Exception) {
            _lastError.value = e.message ?: "Sync failed"
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun handleOutboxFailure(op: OutboxOperationEntity, err: ApiResult.Error) {
        if (err.kind == ErrorKind.VALIDATION || err.kind == ErrorKind.PERMISSION) {
            db.outboxDao().updateRetryState(
                op.operationId,
                status = "FAILED",
                retryCount = op.retryCount + 1,
                nextRetryAt = Long.MAX_VALUE,
                lastError = err.message
            )
            markEntitySyncStatus(op.entityType, op.entityId, "FAILED")
            _lastError.value = err.message
            return
        }

        if (err.kind == ErrorKind.CONFLICT) {
            db.outboxDao().deleteById(op.operationId)
            markEntitySyncStatus(op.entityType, op.entityId, "CONFLICT")
            _lastError.value = err.message
            return
        }

        val nextRetryCount = op.retryCount + 1
        if (nextRetryCount >= SupabaseConfig.MAX_SYNC_RETRIES) {
            db.outboxDao().updateRetryState(
                op.operationId,
                status = "FAILED",
                retryCount = nextRetryCount,
                nextRetryAt = Long.MAX_VALUE,
                lastError = err.message
            )
            markEntitySyncStatus(op.entityType, op.entityId, "FAILED")
        } else {
            val delayMs = SupabaseConfig.INITIAL_BACKOFF_MS * (1L shl min(nextRetryCount - 1, 5))
            db.outboxDao().updateRetryState(
                op.operationId,
                status = "PENDING",
                retryCount = nextRetryCount,
                nextRetryAt = System.currentTimeMillis() + delayMs,
                lastError = err.message
            )
        }
        _lastError.value = err.message
    }

    private suspend fun markEntitySyncStatus(entityType: String, entityId: String, status: String) {
        when (entityType) {
            "MEMBER" -> db.memberDao().getById(entityId)?.let { db.memberDao().upsert(it.copy(syncStatus = status)) }
            "PLAN" -> db.membershipPlanDao().getById(entityId)?.let { db.membershipPlanDao().upsert(it.copy(syncStatus = status)) }
            "SUBSCRIPTION_REQUEST" -> db.subscriptionDao().getRequestById(entityId)?.let {
                db.subscriptionDao().upsertRequest(it.copy(syncStatus = status))
            }
        }
    }

    private suspend fun processOutboxOperation(op: OutboxOperationEntity): ApiResult<Unit> {
        return when (op.entityType) {
            "PLAN" -> {
                val res = if (op.expectedVersion > 1) {
                    supabase.patchWithVersionCheck(
                        "membership_plans",
                        op.entityId,
                        op.expectedVersion,
                        op.payloadJson,
                        MembershipPlanDto::class.java
                    )
                } else {
                    supabase.upsertRow("membership_plans", op.payloadJson, MembershipPlanDto::class.java)
                }
                when (res) {
                    is ApiResult.Success -> {
                        db.membershipPlanDao().upsert(res.data.toEntity("SYNCED"))
                        ApiResult.Success(Unit)
                    }
                    is ApiResult.Error -> res
                }
            }

            "MEMBER" -> {
                var res = pushMemberPayload(op.expectedVersion, op.entityId, op.payloadJson)
                if (res is ApiResult.Error && isSchemaOrConstraintMismatch(res)) {
                    val v1Json = stripV2MemberFields(op.payloadJson)
                    res = pushMemberPayload(op.expectedVersion, op.entityId, v1Json)
                }
                when (res) {
                    is ApiResult.Success -> {
                        val existingPhoto = db.memberDao().getById(op.entityId)?.photoUri.orEmpty()
                        val existingStatus = db.memberDao().getById(op.entityId)?.status
                        val remoteEntity = res.data.toEntity("SYNCED", existingPhoto)
                        // Preserve local 'left' status if remote fallback mapped it to 'archived'
                        val finalEntity = if (existingStatus == "left" && remoteEntity.status == "archived") {
                            remoteEntity.copy(status = "left", isArchived = false)
                        } else {
                            remoteEntity
                        }
                        db.memberDao().upsert(finalEntity)
                        ApiResult.Success(Unit)
                    }
                    is ApiResult.Error -> {
                        if (res.kind == ErrorKind.CONFLICT) {
                            recordMemberConflict(op)
                        }
                        res
                    }
                }
            }

            "MEMBERSHIP" -> {
                var res = supabase.upsertRow("member_memberships", op.payloadJson, MemberMembershipDto::class.java)
                if (res is ApiResult.Error && isSchemaOrConstraintMismatch(res)) {
                    val v3Json = stripV4BillingMonthField(op.payloadJson)
                    res = supabase.upsertRow("member_memberships", v3Json, MemberMembershipDto::class.java)
                }
                when (res) {
                    is ApiResult.Success -> {
                        db.memberMembershipDao().upsert(res.data.toEntity("SYNCED"))
                        ApiResult.Success(Unit)
                    }
                    is ApiResult.Error -> res
                }
            }


            "PAYMENT" -> {
                var res = supabase.upsertRow("member_payments", op.payloadJson, MemberPaymentDto::class.java)
                if (res is ApiResult.Error && isSchemaOrConstraintMismatch(res)) {
                    val v1Json = stripV2PaymentFields(op.payloadJson)
                    res = supabase.upsertRow("member_payments", v1Json, MemberPaymentDto::class.java)
                }
                when (res) {
                    is ApiResult.Success -> {
                        val existingName = db.memberDao().getById(res.data.memberId)?.fullName ?: ""
                        val existingLocal = db.paymentDao().getForMemberOnce(res.data.gymId, res.data.memberId)
                            .firstOrNull { it.id == res.data.id }
                        val mapped = res.data.toEntity(existingName, "SYNCED")
                        db.paymentDao().upsert(
                            mapped.copy(
                                description = mapped.description.ifBlank { existingLocal?.description.orEmpty() },
                                remainingBalance = if (mapped.remainingBalance == "0.00" && !existingLocal?.remainingBalance.isNullOrBlank()) {
                                    existingLocal!!.remainingBalance
                                } else {
                                    mapped.remainingBalance
                                }
                            )
                        )
                        ApiResult.Success(Unit)
                    }
                    is ApiResult.Error -> res
                }
            }

            "EXPENSE" -> {
                when (val res = supabase.upsertRow("expenses", op.payloadJson, ExpenseDto::class.java)) {
                    is ApiResult.Success -> {
                        db.expenseDao().upsert(res.data.toEntity("SYNCED"))
                        ApiResult.Success(Unit)
                    }
                    is ApiResult.Error -> res
                }
            }

            "SUBSCRIPTION_REQUEST" -> processSubscriptionOutbox(op)
            else -> ApiResult.Success(Unit)
        }
    }

    private suspend fun processSubscriptionOutbox(op: OutboxOperationEntity): ApiResult<Unit> {
        val localReq = db.subscriptionDao().getRequestById(op.entityId)
            ?: return ApiResult.Success(Unit)

        val localFile = localReq.localReceiptUri?.let { File(it) }
        if (localFile == null || !localFile.exists()) {
            return ApiResult.Error(ErrorKind.VALIDATION, "Receipt file missing on device", 400)
        }

        val bytes = localFile.readBytes()
        val mime = localReq.receiptMimeType ?: "image/jpeg"
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
        val storagePath = "gyms/${localReq.gymId}/${localReq.id}.$ext"

        val uploadRes = supabase.uploadPrivateReceipt(storagePath, bytes, mime)
        if (uploadRes is ApiResult.Error) return uploadRes

        val submitRes = supabase.submitSubscriptionRequest(
            gymId = localReq.gymId,
            planId = localReq.planId,
            payerName = localReq.payerName,
            payerPhone = localReq.payerPhone,
            receiptPath = storagePath,
            mimeType = mime,
            fileSize = bytes.size.toLong(),
            inviteCode = localReq.appliedInviteCode,
            idempotencyKey = localReq.idempotencyKey
        )
        return when (submitRes) {
            is ApiResult.Error -> submitRes
            is ApiResult.Success -> {
                localFile.delete()
                db.subscriptionDao().upsertRequest(
                    submitRes.data.toEntity(localReq.planName, "SYNCED")
                )
                ApiResult.Success(Unit)
            }
        }
    }

    private suspend fun recordMemberConflict(op: OutboxOperationEntity) {
        val cloudListRes = supabase.fetchMembers(op.gymId)
        val cloudMember = (cloudListRes as? ApiResult.Success)?.data?.firstOrNull { it.id == op.entityId }
        val localMember = db.memberDao().getById(op.entityId)
        if (cloudMember != null && localMember != null) {
            val cloudJson = supabase.moshi.adapter(MemberDto::class.java).toJson(cloudMember)
            db.conflictDao().insert(
                SyncConflictEntity(
                    id = "conflict_${op.entityId}",
                    entityType = "MEMBER",
                    entityId = op.entityId,
                    gymId = op.gymId,
                    fieldSummary = "${localMember.fullName} (${localMember.phone})",
                    localJson = op.payloadJson,
                    cloudJson = cloudJson
                )
            )
        }
    }

    suspend fun pullGlobalMetadata() {
        val plansRes = supabase.fetchPublicPlans()
        if (plansRes is ApiResult.Success) {
            db.subscriptionDao().upsertPlans(plansRes.data.map { it.toEntity() })
        }
        val settingsRes = supabase.fetchAppSettings()
        if (settingsRes is ApiResult.Success && settingsRes.data != null) {
            db.subscriptionDao().upsertSettings(settingsRes.data.toEntity())
        }
    }

    suspend fun pullGymData(gymId: String, ownerId: String) {
        val gymsRes = supabase.fetchMyGyms(ownerId)
        if (gymsRes is ApiResult.Success) {
            gymsRes.data.firstOrNull { it.id == gymId }?.let { gymDto ->
                db.gymDao().upsert(gymDto.toEntity("SYNCED"))
            }
        }

        val plansRes = supabase.fetchPlans(gymId)
        val membersRes = supabase.fetchMembers(gymId)
        val membershipsRes = supabase.fetchMemberships(gymId)
        val paymentsRes = supabase.fetchPayments(gymId)
        val expensesRes = supabase.fetchExpenses(gymId)
        val subRequestsRes = supabase.fetchSubscriptionRequestsForGym(gymId)

        // Preserve any records that still have pending local outbox changes!
        val pendingIds = db.outboxDao().getDueOperations(Long.MAX_VALUE).map { it.entityId }.toSet()

        db.withTransaction {
            if (plansRes is ApiResult.Success) {
                val safe = plansRes.data.filter { it.id !in pendingIds }.map { it.toEntity("SYNCED") }
                db.membershipPlanDao().upsertAll(safe)
            }
            if (membersRes is ApiResult.Success) {
                val existingLocalMap = db.memberDao().getMembersOnce(gymId).associateBy { it.id }
                val safe = membersRes.data.filter { it.id !in pendingIds }.map { dto ->
                    val local = existingLocalMap[dto.id]
                    val mapped = dto.toEntity("SYNCED", local?.photoUri.orEmpty())
                    if (local?.status == "left" && mapped.status == "archived") {
                        mapped.copy(status = "left", isArchived = false)
                    } else {
                        mapped
                    }
                }
                db.memberDao().upsertAll(safe)
            }
            if (membershipsRes is ApiResult.Success) {
                val safe = membershipsRes.data.filter { it.id !in pendingIds }.map { it.toEntity("SYNCED") }
                db.memberMembershipDao().upsertAll(safe)
            }
            if (paymentsRes is ApiResult.Success) {
                val memberNames = db.memberDao().getMembersOnce(gymId).associate { it.id to it.fullName }
                val safe = paymentsRes.data.filter { it.id !in pendingIds }.map {
                    it.toEntity(memberNames[it.memberId] ?: "", "SYNCED")
                }
                db.paymentDao().upsertAll(safe)
            }
            if (expensesRes is ApiResult.Success) {
                val safe = expensesRes.data.filter { it.id !in pendingIds }.map { it.toEntity("SYNCED") }
                db.expenseDao().upsertAll(safe)
            }
            if (subRequestsRes is ApiResult.Success) {
                val safe = subRequestsRes.data.filter { it.id !in pendingIds }.map {
                    it.toEntity("", "SYNCED")
                }
                db.subscriptionDao().upsertRequests(safe)
            }
        }
    }

    private suspend fun pushMemberPayload(
        expectedVersion: Int,
        entityId: String,
        payloadJson: String
    ): ApiResult<MemberDto> = if (expectedVersion > 1) {
        supabase.patchWithVersionCheck("gym_members", entityId, expectedVersion, payloadJson, MemberDto::class.java)
    } else {
        supabase.upsertRow("gym_members", payloadJson, MemberDto::class.java)
    }

    private fun isSchemaOrConstraintMismatch(err: ApiResult.Error): Boolean {
        val msg = err.message
        return err.httpCode == 400 && (
            msg.contains("PGRST204") ||
                msg.contains("column", ignoreCase = true) ||
                msg.contains("gym_members_status_check", ignoreCase = true)
            )
    }

    private fun stripV2MemberFields(json: String): String = try {
        val obj = JSONObject(json)
        obj.remove("admission_fee")
        obj.remove("admission_fee_received")
        obj.remove("photo_url")
        if (obj.optString("status") == "left") {
            obj.put("status", "archived")
        }
        obj.toString()
    } catch (_: Exception) {
        json
    }

    private fun stripV2PaymentFields(json: String): String = try {
        val obj = JSONObject(json)
        obj.remove("description")
        obj.remove("remaining_balance")
        obj.remove("billing_month")
        obj.toString()
    } catch (_: Exception) {
        json
    }

    private fun stripV4BillingMonthField(json: String): String = try {
        val obj = JSONObject(json)
        obj.remove("billing_month")
        obj.toString()
    } catch (_: Exception) {
        json
    }
}

// ------------------------- MAPPERS -------------------------

fun GymDto.toEntity(syncStatus: String) = GymEntity(
    id = id,
    ownerId = ownerId,
    name = name,
    phone = phone,
    address = address,
    city = city,
    currency = currency,
    subscriptionStatus = subscriptionStatus,
    currentPlanId = currentPlanId,
    subscriptionBillingCycle = subscriptionBillingCycle,
    hasCompletedFirstPayment = hasCompletedFirstPayment,
    lockedPlanName = lockedPlanName,
    lockedFirstPaymentAmount = lockedFirstPaymentAmount,
    lockedMonthlyFeeAmount = lockedMonthlyFeeAmount,
    lockedAnnualAmount = lockedAnnualAmount,
    lockedInviteCode = lockedInviteCode,
    subscriptionStartedAt = subscriptionStartedAt,
    subscriptionExpiresAt = subscriptionExpiresAt,
    suspensionReason = suspensionReason,
    isBlocked = isBlocked,
    blockedReason = blockedReason,
    expiryAlertDays = expiryAlertDays,
    isDemo = isDemo,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)

fun MembershipPlanDto.toEntity(syncStatus: String) = MembershipPlanEntity(
    id = id,
    gymId = gymId,
    name = name,
    durationDays = durationDays,
    fee = fee,
    description = description,
    isActive = isActive,
    isDemo = isDemo,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)

fun MemberDto.toEntity(syncStatus: String, existingLocalPhotoUri: String = "") = MemberEntity(
    id = id,
    gymId = gymId,
    fullName = fullName,
    phone = phone,
    normalizedPhone = normalizedPhone.ifBlank { DateUtil.normalizePhone(phone) },
    email = email,
    gender = gender,
    joinDate = joinDate,
    emergencyContact = emergencyContact,
    notes = notes,
    planId = planId,
    planName = planName,
    membershipStartDate = membershipStartDate,
    membershipExpiryDate = membershipExpiryDate,
    feeAmount = feeAmount,
    discountAmount = discountAmount,
    admissionFee = admissionFee,
    admissionFeeReceived = admissionFeeReceived,
    photoUri = existingLocalPhotoUri.ifBlank { photoUrl },
    status = status,
    isArchived = isArchived,
    isDemo = isDemo,
    idempotencyKey = idempotencyKey,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)

fun MemberMembershipDto.toEntity(syncStatus: String) = MemberMembershipEntity(
    id = id,
    gymId = gymId,
    memberId = memberId,
    planId = planId,
    planName = planName,
    startDate = startDate,
    expiryDate = expiryDate,
    fee = fee,
    discount = discount,
    netFee = netFee,
    status = status,
    billingMonth = billingMonth.ifBlank { DateUtil.billingMonthFromIso(startDate) },
    isDemo = isDemo,
    idempotencyKey = idempotencyKey,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)


fun MemberPaymentDto.toEntity(memberName: String, syncStatus: String) = MemberPaymentEntity(
    id = id,
    gymId = gymId,
    memberId = memberId,
    memberName = memberName,
    membershipId = membershipId,
    amount = amount,
    discountAmount = discountAmount,
    dueAmount = dueAmount,
    transactionType = transactionType,
    paymentMethod = paymentMethod,
    description = description,
    notes = notes,
    remainingBalance = if (remainingBalance != "0.00") remainingBalance else dueAmount,
    paidAt = paidAt,
    paidDate = paidAt.take(10),
    billingMonth = billingMonth.ifBlank { DateUtil.billingMonthFromIso(paidAt) },
    recordedByUserId = recordedByUserId ?: "",
    isDemo = isDemo,
    idempotencyKey = idempotencyKey,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)

fun ExpenseDto.toEntity(syncStatus: String) = ExpenseEntity(
    id = id,
    gymId = gymId,
    category = category,
    amount = amount,
    expenseDate = expenseDate.take(10),
    description = description,
    receiptNote = receiptNote,
    recordedByUserId = recordedByUserId ?: "",
    isDemo = isDemo,
    idempotencyKey = idempotencyKey,
    version = version,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus
)

fun PlatformPlanDto.toEntity() = PlatformPlanEntity(
    id = id,
    code = code,
    name = name,
    billingCycle = billingCycle,
    originalPrice = originalPrice,
    firstPaymentAmount = firstPaymentAmount,
    monthlyFeeAmount = monthlyFeeAmount,
    discountPercentage = discountPercentage,
    applicableInviteCode = applicableInviteCode,
    durationDays = durationDays,
    isPublic = isPublic,
    isActive = isActive,
    description = description,
    version = version,
    updatedAt = updatedAt
)

fun SubscriptionRequestDto.toEntity(planNameFallback: String, syncStatus: String) = SubscriptionRequestEntity(
    id = id,
    gymId = gymId,
    requesterUserId = requesterUserId,
    planId = planId,
    planName = planNameFallback,
    appliedInviteCode = appliedInviteCode,
    expectedAmount = expectedAmount,
    monthlyFeeSnapshot = monthlyFeeSnapshot,
    billingCycle = billingCycle,
    originalAmount = originalAmount,
    discountPercentage = discountPercentage,
    savingsAmount = savingsAmount,
    durationDays = durationDays,
    isRenewal = isRenewal,
    payerName = payerName,
    payerPhone = payerPhone,
    paymentMethod = paymentMethod,
    receiptStoragePath = receiptStoragePath,
    localReceiptUri = null,
    receiptMimeType = receiptMimeType,
    receiptFileSize = receiptFileSize,
    status = status,
    reviewerNotes = reviewerNotes,
    reviewedAt = reviewedAt,
    idempotencyKey = idempotencyKey ?: id,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun AppSettingsDto.toEntity() = AppSettingsEntity(
    settingKey = settingKey,
    bankName = bankName,
    accountTitle = accountTitle,
    accountNumberIban = accountNumberIban,
    accountNumber = resolvedAccountNumber(),
    iban = resolvedIban(),
    branchName = branchName,
    branchReferenceInstructions = branchReferenceInstructions,
    supportContact = supportContact,
    defaultLanguage = defaultLanguage,
    defaultExpiryAlertDays = defaultExpiryAlertDays,
    trialDays = trialDays,
    updatedAt = updatedAt
)
