package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.data.remote.*
import com.example.data.sync.SyncEngine
import com.example.data.sync.toEntity
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File
import com.example.domain.*
import java.math.BigDecimal
import java.util.UUID

enum class DashboardDateFilter {
    TODAY, THIS_WEEK, THIS_MONTH, CUSTOM
}

data class DashboardSnapshot(
    val totalMembers: Int = 0,
    val activeMembers: Int = 0,
    val expiredMembers: Int = 0,
    val expiringSoonMembers: Int = 0,
    val leftMembers: Int = 0,
    val newThisMonth: Int = 0,
    val totalCollectedFees: String = "0.00",
    val totalExpenses: String = "0.00",
    val netProfit: String = "0.00",
    val periodCollections: String = "0.00",
    val monthlyRevenue: String = "0.00",
    val pendingDues: String = "0.00",
    val periodExpenses: String = "0.00",
    val overdueMembersCount: Int = 0,
    val pendingMembersCount: Int = 0,
    val paidMembersCount: Int = 0,
    val hasAnyLocalData: Boolean = false
)

class GymRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val supabase: SupabaseClient,
    private val syncEngine: SyncEngine,
    private val tokenStore: SecureTokenStore,
    private val prefs: AppPreferences
) {
    fun currentSession(): AuthSession? = tokenStore.getSession()

    fun observePrimaryGym(ownerId: String): Flow<GymEntity?> = db.gymDao().observePrimaryGym(ownerId)
    fun observePlans(gymId: String): Flow<List<MembershipPlanEntity>> = db.membershipPlanDao().observePlans(gymId)
    fun observeMembers(gymId: String): Flow<List<MemberEntity>> = db.memberDao().observeMembers(gymId)
    fun observeMemberships(gymId: String): Flow<List<MemberMembershipEntity>> = db.memberMembershipDao().observeMemberships(gymId)
    fun observePayments(gymId: String): Flow<List<MemberPaymentEntity>> = db.paymentDao().observePayments(gymId)
    fun observeExpenses(gymId: String): Flow<List<ExpenseEntity>> = db.expenseDao().observeExpenses(gymId)
    fun observePublicPlans(): Flow<List<PlatformPlanEntity>> = db.subscriptionDao().observePublicPlans()
    fun observeAppSettings(): Flow<AppSettingsEntity?> = db.subscriptionDao().observeSettings()
    fun observeSubscriptionRequests(gymId: String): Flow<List<SubscriptionRequestEntity>> = db.subscriptionDao().observeRequestsForGym(gymId)
    fun observeConflicts(gymId: String): Flow<List<SyncConflictEntity>> = db.conflictDao().observeConflicts(gymId)

    fun observeMemberProfile(
        gymId: String,
        memberId: String,
        expiryAlertDays: Int
    ): Flow<MemberProfileBundle?> {
        return combine(
            db.memberDao().observeById(memberId),
            db.memberMembershipDao().observeForMember(gymId, memberId),
            db.paymentDao().observeForMember(gymId, memberId)
        ) { member, memberships, payments ->
            if (member == null || member.gymId != gymId || member.deletedAt != null) {
                null
            } else {
                val summary = GymDomainLogic.computeMemberFinancialSummary(
                    member = member,
                    allMemberships = memberships,
                    allPayments = payments,
                    todayIso = DateUtil.todayIso(),
                    expiryAlertDays = expiryAlertDays
                )
                MemberProfileBundle(
                    member = member,
                    summary = summary,
                    memberships = memberships.sortedByDescending { it.startDate },
                    payments = payments.sortedByDescending { it.paidAt }
                )
            }
        }
    }

    /**
     * Derives all dashboard aggregates from ONE coherent reactive snapshot window
     * backed by Room, preventing zero/flicker bugs on navigation or refresh errors.
     */
    fun observeDashboardSnapshot(
        gymId: String,
        expiryAlertDays: Int,
        filter: DashboardDateFilter,
        customStartIso: String,
        customEndIso: String
    ): Flow<DashboardSnapshot> {
        return combine(
            db.memberDao().observeMembers(gymId),
            db.memberMembershipDao().observeMemberships(gymId),
            db.paymentDao().observePayments(gymId),
            db.expenseDao().observeExpenses(gymId)
        ) { members, memberships, payments, expenses ->
            computeDashboardSnapshot(
                members = members,
                memberships = memberships,
                payments = payments,
                expenses = expenses,
                expiryAlertDays = expiryAlertDays,
                filter = filter,
                customStartIso = customStartIso,
                customEndIso = customEndIso
            )
        }.distinctUntilChanged()
    }

    fun computeDashboardSnapshot(
        members: List<MemberEntity>,
        memberships: List<MemberMembershipEntity> = emptyList(),
        payments: List<MemberPaymentEntity>,
        expenses: List<ExpenseEntity>,
        expiryAlertDays: Int,
        filter: DashboardDateFilter,
        customStartIso: String,
        customEndIso: String
    ): DashboardSnapshot {
        val today = DateUtil.todayIso()
        val monthStart = DateUtil.startOfMonthIso(today)
        val (startIso, endIso) = when (filter) {
            DashboardDateFilter.TODAY -> today to today
            DashboardDateFilter.THIS_WEEK -> DateUtil.startOfWeekIso() to today
            DashboardDateFilter.THIS_MONTH -> monthStart to today
            DashboardDateFilter.CUSTOM -> (customStartIso.ifBlank { today }) to (customEndIso.ifBlank { today })
        }

        val summaries = members.map { member ->
            GymDomainLogic.computeMemberFinancialSummary(
                member = member,
                allMemberships = memberships,
                allPayments = payments,
                todayIso = today,
                expiryAlertDays = expiryAlertDays
            )
        }
        val counters = GymDomainLogic.computeMemberCounters(summaries)
        val feesMetrics = GymDomainLogic.computeFeesDashboardMetrics(summaries, payments, today)
        val newThisMonthCount = members.count { it.joinDate.take(10) in monthStart..today }

        var collections = BigDecimal.ZERO
        for (p in payments.filter { it.deletedAt == null }) {
            val paidDate = p.paidDate.ifBlank { p.paidAt.take(10) }
            if (paidDate in startIso..endIso) {
                val amt = MoneyUtil.parse(p.amount)
                collections = if (p.transactionType == "refund") collections.subtract(amt) else collections.add(amt)
            }
        }

        var expenseTotalPeriod = BigDecimal.ZERO
        var totalExpensesAll = BigDecimal.ZERO
        for (e in expenses.filter { it.deletedAt == null }) {
            val amt = MoneyUtil.parse(e.amount)
            totalExpensesAll = totalExpensesAll.add(amt)
            if (e.expenseDate in startIso..endIso) {
                expenseTotalPeriod = expenseTotalPeriod.add(amt)
            }
        }

        val totalCollectedAll = feesMetrics.totalCollected
        val netProfitAll = SubscriptionPricingEngine.computeNetProfit(totalCollectedAll, totalExpensesAll)

        return DashboardSnapshot(
            totalMembers = counters.total,
            activeMembers = counters.active,
            expiredMembers = counters.expired,
            expiringSoonMembers = summaries.count { it.isExpiringSoon },
            leftMembers = counters.left,
            newThisMonth = newThisMonthCount,
            totalCollectedFees = MoneyUtil.toDbString(totalCollectedAll),
            totalExpenses = MoneyUtil.toDbString(totalExpensesAll),
            netProfit = MoneyUtil.toDbString(netProfitAll),
            periodCollections = MoneyUtil.toDbString(collections.coerceAtLeast(BigDecimal.ZERO)),
            monthlyRevenue = MoneyUtil.toDbString(feesMetrics.collectedThisMonth),
            pendingDues = MoneyUtil.toDbString(feesMetrics.totalDueAndOverdue),
            periodExpenses = MoneyUtil.toDbString(expenseTotalPeriod),
            overdueMembersCount = feesMetrics.overdueMembersCount,
            pendingMembersCount = feesMetrics.pendingMembersCount,
            paidMembersCount = feesMetrics.paidMembersCount,
            hasAnyLocalData = members.isNotEmpty() || payments.isNotEmpty() || expenses.isNotEmpty()
        )
    }

    suspend fun checkAccountAccessRemote(): ApiResult<AccountAccessDto> =
        supabase.checkMyAccountAccess()

    suspend fun signIn(email: String, password: String): ApiResult<AuthSession> {
        val res = supabase.signIn(email, password)
        if (res is ApiResult.Success) {
            val session = res.data
            if (session.role != "super_admin") {
                val gymsRes = supabase.fetchMyGyms(session.userId)
                if (gymsRes is ApiResult.Success) {
                    val primary = gymsRes.data.firstOrNull()
                    if (primary != null) {
                        tokenStore.updateActiveGymId(primary.id)
                        syncEngine.setActiveGymId(primary.id)
                        db.gymDao().upsert(primary.toEntity("SYNCED"))
                        syncEngine.pullGymData(primary.id, session.userId)
                    }
                }
                syncEngine.pullGlobalMetadata()
            }
        }
        return res
    }

    suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        phone: String
    ): ApiResult<AuthSession?> {
        return supabase.signUp(email, password, fullName, phone)
    }

    suspend fun createOrGetGym(name: String, phone: String, city: String): ApiResult<GymEntity> {
        val session = tokenStore.getSession()
            ?: return ApiResult.Error(ErrorKind.AUTH, "Not signed in")
        return when (val res = supabase.bootstrapCreateOrGetGym(name, phone, city)) {
            is ApiResult.Success -> {
                val gym = res.data.toEntity("SYNCED")
                db.gymDao().upsert(gym)
                tokenStore.updateActiveGymId(gym.id)
                syncEngine.setActiveGymId(gym.id)
                seedDefaultPlanIfEmpty(gym.id, session.userId)
                syncEngine.pullGlobalMetadata()
                syncEngine.triggerSync(manual = false)
                ApiResult.Success(gym)
            }
            is ApiResult.Error -> res
        }
    }

    private suspend fun seedDefaultPlanIfEmpty(gymId: String, userId: String) {
        val existing = db.membershipPlanDao().observePlans(gymId).first()
        if (existing.isEmpty()) {
            saveMembershipPlan(
                gymId = gymId,
                userId = userId,
                existingId = null,
                name = "Monthly Standard",
                durationDays = 30,
                fee = "3000.00",
                description = "30-day standard gym membership",
                isDemo = false
            )
        }
    }

    suspend fun saveMembershipPlan(
        gymId: String,
        userId: String,
        existingId: String?,
        name: String,
        durationDays: Int,
        fee: String,
        description: String,
        isDemo: Boolean = false
    ) {
        val existing = existingId?.let { db.membershipPlanDao().getById(it) }
        val id = existing?.id ?: UUID.randomUUID().toString()
        val version = existing?.version ?: 1
        val nowIso = DateUtil.nowIsoTimestamp()
        val formattedFee = MoneyUtil.toDbString(MoneyUtil.parse(fee))
        val entity = MembershipPlanEntity(
            id = id,
            gymId = gymId,
            name = name.trim(),
            durationDays = durationDays,
            fee = formattedFee,
            description = description.trim(),
            isActive = true,
            isDemo = isDemo,
            version = version,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )
        val dto = MembershipPlanDto(
            id = id,
            gymId = gymId,
            name = entity.name,
            durationDays = entity.durationDays,
            fee = entity.fee,
            description = entity.description,
            isActive = true,
            isDemo = isDemo,
            version = version,
            updatedAt = nowIso
        )
        val payload = supabase.moshi.adapter(MembershipPlanDto::class.java).toJson(dto)
        db.withTransaction {
            db.membershipPlanDao().upsert(entity)
            db.outboxDao().enqueue(
                OutboxOperationEntity(
                    operationId = UUID.randomUUID().toString(),
                    entityType = "PLAN",
                    entityId = id,
                    operationType = "UPSERT",
                    payloadJson = payload,
                    gymId = gymId,
                    userId = userId,
                    expectedVersion = if (existing == null) 1 else existing.version
                )
            )
        }
        syncEngine.triggerSync()
    }

    suspend fun checkDuplicatePhone(gymId: String, phone: String, excludeMemberId: String = ""): MemberEntity? {
        val norm = DateUtil.normalizePhone(phone)
        if (norm.length < 7) return null
        return db.memberDao().findDuplicatePhone(gymId, norm, excludeMemberId)
    }

    suspend fun copyMemberPhotoToInternalStorage(memberId: String, sourceUri: Uri): String =
        withContext(Dispatchers.IO) {
            val photosDir = File(context.filesDir, "member_photos").apply { mkdirs() }
            val destFile = File(photosDir, "${memberId}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }
            if (destFile.exists() && destFile.length() > 0L) destFile.absolutePath else ""
        }

    suspend fun saveMember(
        gymId: String,
        userId: String,
        existingId: String?,
        fullName: String,
        phone: String,
        email: String,
        gender: String,
        joinDate: String,
        emergencyContact: String,
        notes: String,
        plan: MembershipPlanEntity?,
        startDate: String?,
        expiryDate: String?,
        feeAmount: String,
        discountAmount: String,
        admissionFee: String = "0.00",
        admissionFeeReceived: Boolean = false,
        initialPaymentAmount: String = "0.00",
        paymentMethod: String = "cash",
        paymentNotes: String = "",
        photoSourceUri: Uri? = null,
        existingPhotoUri: String = "",
        allowDuplicatePhoneOverride: Boolean = false,
        status: String,
        isArchived: Boolean,
        isDemo: Boolean = false
    ): Result<MemberEntity> {
        val today = DateUtil.todayIso()
        val effectiveStatus = if (isArchived) "archived" else status
        val gym = db.gymDao().getGymById(gymId)
        val allMembers = db.memberDao().getMembersOnce(gymId)
        val existing = existingId?.let { id -> allMembers.firstOrNull { it.id == id } ?: db.memberDao().getById(id) }

        val access = GymAccessPolicy.evaluate(gym, allMembers, today, supabase.authoritativeNowMs())
        val blockReason = GymAccessPolicy.canSaveMember(
            access = access,
            existingMember = existing,
            newStatus = effectiveStatus,
            newIsArchived = isArchived,
            newExpiryDate = expiryDate ?: existing?.membershipExpiryDate,
            members = allMembers,
            todayIso = today,
            isDemo = isDemo
        )
        if (blockReason != null) {
            return Result.failure(IllegalStateException(blockReason))
        }

        val normPhone = DateUtil.normalizePhone(phone)
        if (existing == null && normPhone.length >= 7) {
            val dup = db.memberDao().findDuplicatePhone(gymId, normPhone, "")
            if (dup != null) {
                val identicalName = dup.fullName.trim().equals(fullName.trim(), ignoreCase = true)
                if (identicalName || !allowDuplicatePhoneOverride) {
                    return Result.failure(IllegalStateException("DUPLICATE_MEMBER"))
                }
            }
        }

        val id = existing?.id ?: UUID.randomUUID().toString()
        val resolvedPhotoPath = when {
            photoSourceUri != null -> copyMemberPhotoToInternalStorage(id, photoSourceUri).ifBlank { existingPhotoUri }
            else -> existingPhotoUri
        }
        val nowIso = DateUtil.nowIsoTimestamp()
        val idempotencyKey = existing?.idempotencyKey ?: UUID.randomUUID().toString()
        val feeClean = MoneyUtil.toDbString(MoneyUtil.parse(feeAmount))
        val discountClean = MoneyUtil.toDbString(MoneyUtil.parse(discountAmount))
        val admissionClean = MoneyUtil.toDbString(MoneyUtil.parse(admissionFee))

        val entity = MemberEntity(
            id = id,
            gymId = gymId,
            fullName = fullName.trim(),
            phone = phone.trim(),
            normalizedPhone = normPhone,
            email = email.trim(),
            gender = gender.trim(),
            joinDate = joinDate,
            emergencyContact = emergencyContact.trim(),
            notes = notes.trim(),
            planId = plan?.id ?: existing?.planId,
            planName = plan?.name ?: existing?.planName ?: "",
            membershipStartDate = startDate ?: existing?.membershipStartDate,
            membershipExpiryDate = expiryDate ?: existing?.membershipExpiryDate,
            feeAmount = feeClean,
            discountAmount = discountClean,
            admissionFee = admissionClean,
            admissionFeeReceived = admissionFeeReceived,
            photoUri = resolvedPhotoPath,
            status = effectiveStatus,
            isArchived = isArchived,
            isDemo = isDemo,
            idempotencyKey = idempotencyKey,
            version = existing?.version ?: 1,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )

        val dto = MemberDto(
            id = id,
            gymId = gymId,
            fullName = entity.fullName,
            phone = entity.phone,
            normalizedPhone = normPhone,
            email = entity.email,
            gender = entity.gender,
            joinDate = entity.joinDate,
            emergencyContact = entity.emergencyContact,
            notes = entity.notes,
            planId = entity.planId,
            planName = entity.planName,
            membershipStartDate = entity.membershipStartDate,
            membershipExpiryDate = entity.membershipExpiryDate,
            feeAmount = entity.feeAmount,
            discountAmount = entity.discountAmount,
            admissionFee = entity.admissionFee,
            admissionFeeReceived = entity.admissionFeeReceived,
            photoUrl = entity.photoUri,
            status = entity.status,
            isArchived = entity.isArchived,
            isDemo = isDemo,
            idempotencyKey = idempotencyKey,
            version = entity.version,
            updatedAt = nowIso
        )
        val payload = supabase.moshi.adapter(MemberDto::class.java).toJson(dto)

        try {
            db.withTransaction {
                db.memberDao().upsert(entity)
                db.outboxDao().enqueue(
                    OutboxOperationEntity(
                        operationId = UUID.randomUUID().toString(),
                        entityType = "MEMBER",
                        entityId = id,
                        operationType = "UPSERT",
                        payloadJson = payload,
                        gymId = gymId,
                        userId = userId,
                        expectedVersion = if (existing == null) 1 else existing.version
                    )
                )

                var createdMembershipId: String? = null
                val shouldCreateMembership = !startDate.isNullOrBlank() && !expiryDate.isNullOrBlank() &&
                    (existing == null || existing.planId != plan?.id || existing.membershipExpiryDate != expiryDate)
                if (shouldCreateMembership) {
                    val mshipId = UUID.randomUUID().toString()
                    createdMembershipId = mshipId
                    val mshipIdemp = UUID.randomUUID().toString()
                    val net = MoneyUtil.subtractNonNegative(feeClean, discountClean)
                    val today = DateUtil.todayIso()
                    val mshipStatus = if (expiryDate!! >= today) "active" else "expired"
                    val mshipBillingMonth = DateUtil.billingMonthFromIso(startDate)
                    val mshipEntity = MemberMembershipEntity(
                        id = mshipId,
                        gymId = gymId,
                        memberId = id,
                        planId = plan?.id,
                        planName = plan?.name ?: entity.planName.ifBlank { "Custom Plan" },
                        startDate = startDate!!,
                        expiryDate = expiryDate,
                        fee = feeClean,
                        discount = discountClean,
                        netFee = net,
                        status = mshipStatus,
                        billingMonth = mshipBillingMonth,
                        isDemo = isDemo,
                        idempotencyKey = mshipIdemp,
                        updatedAt = nowIso,
                        syncStatus = "PENDING"
                    )
                    val mshipDto = MemberMembershipDto(
                        id = mshipId,
                        gymId = gymId,
                        memberId = id,
                        planId = plan?.id,
                        planName = mshipEntity.planName,
                        startDate = startDate,
                        expiryDate = expiryDate,
                        fee = feeClean,
                        discount = discountClean,
                        netFee = net,
                        status = mshipStatus,
                        billingMonth = mshipBillingMonth,
                        isDemo = isDemo,
                        idempotencyKey = mshipIdemp,
                        updatedAt = nowIso
                    )
                    db.memberMembershipDao().upsert(mshipEntity)
                    db.outboxDao().enqueue(
                        OutboxOperationEntity(
                            operationId = UUID.randomUUID().toString(),
                            entityType = "MEMBERSHIP",
                            entityId = mshipId,
                            operationType = "UPSERT",
                            payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(mshipDto),
                            gymId = gymId,
                            userId = userId,
                            expectedVersion = 1
                        )
                    )
                }

                if (existing == null) {
                    val netFeeBd = MoneyUtil.parse(MoneyUtil.subtractNonNegative(feeClean, discountClean))
                    val admissionBd = MoneyUtil.parse(admissionClean)
                    val initialPayBd = MoneyUtil.parse(initialPaymentAmount)
                    val initialBillingMonth = DateUtil.billingMonthFromIso(startDate ?: joinDate.ifBlank { DateUtil.todayIso() })

                    if (admissionFeeReceived && admissionBd > BigDecimal.ZERO) {
                        val admDueAfter = netFeeBd.subtract(initialPayBd).coerceAtLeast(BigDecimal.ZERO)
                        insertPaymentInternal(
                            gymId = gymId,
                            userId = userId,
                            member = entity,
                            membershipId = createdMembershipId,
                            amount = MoneyUtil.toDbString(admissionBd),
                            discountAmount = "0.00",
                            dueAmount = MoneyUtil.toDbString(admDueAfter),
                            transactionType = "payment",
                            paymentMethod = paymentMethod,
                            description = "Admission Fee",
                            notes = "Admission fee collected at registration",
                            paidDate = joinDate.ifBlank { DateUtil.todayIso() },
                            paidAt = nowIso,
                            billingMonth = initialBillingMonth,
                            idempotencyKey = UUID.randomUUID().toString(),
                            isDemo = isDemo
                        )
                    }

                    if (initialPayBd > BigDecimal.ZERO) {
                        val unpaidAdmission = if (!admissionFeeReceived) admissionBd else BigDecimal.ZERO
                        val totalOwedForInitial = netFeeBd.add(unpaidAdmission)
                        val remainingAfter = totalOwedForInitial.subtract(initialPayBd).coerceAtLeast(BigDecimal.ZERO)
                        val txType = if (remainingAfter > BigDecimal.ZERO) "partial" else "payment"
                        insertPaymentInternal(
                            gymId = gymId,
                            userId = userId,
                            member = entity,
                            membershipId = createdMembershipId,
                            amount = MoneyUtil.toDbString(initialPayBd),
                            discountAmount = "0.00",
                            dueAmount = MoneyUtil.toDbString(remainingAfter),
                            transactionType = txType,
                            paymentMethod = paymentMethod,
                            description = "Initial Membership Fee (${entity.planName.ifBlank { "Plan" }})",
                            notes = paymentNotes.trim(),
                            paidDate = joinDate.ifBlank { DateUtil.todayIso() },
                            paidAt = nowIso,
                            billingMonth = initialBillingMonth,
                            idempotencyKey = UUID.randomUUID().toString(),
                            isDemo = isDemo
                        )
                    }
                }
            }
            syncEngine.triggerSync()
            return Result.success(entity)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun renewMembership(
        gymId: String,
        userId: String,
        member: MemberEntity,
        plan: MembershipPlanEntity?,
        startDate: String,
        expiryDate: String,
        feeAmount: String,
        discountAmount: String,
        paymentAmount: String,
        paymentMethod: String,
        notes: String,
        submissionKey: String = UUID.randomUUID().toString()
    ): Result<MemberMembershipEntity> {
        val nowIso = DateUtil.nowIsoTimestamp()
        val today = DateUtil.todayIso()
        val gym = db.gymDao().getGymById(gymId)
        val allMembers = db.memberDao().getMembersOnce(gymId)
        val access = GymAccessPolicy.evaluate(gym, allMembers, today, supabase.authoritativeNowMs())
        val blockReason = GymAccessPolicy.canSaveMember(
            access = access,
            existingMember = member,
            newStatus = if (expiryDate >= today) "active" else "expired",
            newIsArchived = false,
            newExpiryDate = expiryDate,
            members = allMembers,
            todayIso = today,
            isDemo = member.isDemo
        )
        if (blockReason != null) {
            return Result.failure(IllegalStateException(blockReason))
        }

        val feeClean = MoneyUtil.toDbString(MoneyUtil.parse(feeAmount))
        val discClean = MoneyUtil.toDbString(MoneyUtil.parse(discountAmount))
        val netClean = MoneyUtil.subtractNonNegative(feeClean, discClean)
        val payBd = MoneyUtil.parse(paymentAmount)
        val newStatus = if (expiryDate >= today) "active" else "expired"
        val resolvedPlanName = plan?.name ?: member.planName.ifBlank { "Custom Renewal" }
        val renewalBillingMonth = DateUtil.billingMonthFromIso(startDate)

        val newMembershipId = UUID.randomUUID().toString()
        val newMembership = MemberMembershipEntity(
            id = newMembershipId,
            gymId = gymId,
            memberId = member.id,
            planId = plan?.id ?: member.planId,
            planName = resolvedPlanName,
            startDate = startDate,
            expiryDate = expiryDate,
            fee = feeClean,
            discount = discClean,
            netFee = netClean,
            status = newStatus,
            billingMonth = renewalBillingMonth,
            isDemo = member.isDemo,
            idempotencyKey = UUID.randomUUID().toString(),
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )
        val updatedMember = member.copy(
            planId = plan?.id ?: member.planId,
            planName = resolvedPlanName,
            membershipStartDate = startDate,
            membershipExpiryDate = expiryDate,
            feeAmount = feeClean,
            discountAmount = discClean,
            status = newStatus,
            isArchived = false,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )

        return try {
            db.withTransaction {
                // Close out any previous active cycle status without deleting or overwriting prior history
                val priorMemberships = db.memberMembershipDao().getForMemberOnce(gymId, member.id)
                val updatedPriors = priorMemberships.mapNotNull { prev ->
                    if (prev.status.equals("active", ignoreCase = true)) {
                        val closedStatus = if (prev.expiryDate < today) "expired" else "completed"
                        prev.copy(status = closedStatus, updatedAt = nowIso, syncStatus = "PENDING")
                    } else {
                        null
                    }
                }
                for (closed in updatedPriors) {
                    db.memberMembershipDao().upsert(closed)
                    val closedDto = MemberMembershipDto(
                        id = closed.id, gymId = closed.gymId, memberId = closed.memberId,
                        planId = closed.planId, planName = closed.planName,
                        startDate = closed.startDate, expiryDate = closed.expiryDate,
                        fee = closed.fee, discount = closed.discount, netFee = closed.netFee,
                        status = closed.status, isDemo = closed.isDemo,
                        idempotencyKey = closed.idempotencyKey, version = closed.version, updatedAt = nowIso
                    )
                    db.outboxDao().enqueue(
                        OutboxOperationEntity(
                            operationId = UUID.randomUUID().toString(),
                            entityType = "MEMBERSHIP",
                            entityId = closed.id,
                            operationType = "UPSERT",
                            payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(closedDto),
                            gymId = gymId,
                            userId = userId,
                            expectedVersion = closed.version
                        )
                    )
                }

                db.memberMembershipDao().upsert(newMembership)
                val newMshipDto = MemberMembershipDto(
                    id = newMembership.id, gymId = gymId, memberId = member.id,
                    planId = newMembership.planId, planName = newMembership.planName,
                    startDate = startDate, expiryDate = expiryDate,
                    fee = feeClean, discount = discClean, netFee = netClean,
                    status = newStatus, billingMonth = renewalBillingMonth, isDemo = member.isDemo,
                    idempotencyKey = newMembership.idempotencyKey, updatedAt = nowIso
                )
                db.outboxDao().enqueue(
                    OutboxOperationEntity(
                        operationId = UUID.randomUUID().toString(),
                        entityType = "MEMBERSHIP",
                        entityId = newMembership.id,
                        operationType = "UPSERT",
                        payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(newMshipDto),
                        gymId = gymId,
                        userId = userId,
                        expectedVersion = 1
                    )
                )

                db.memberDao().upsert(updatedMember)
                val memberDto = MemberDto(
                    id = updatedMember.id, gymId = gymId, fullName = updatedMember.fullName,
                    phone = updatedMember.phone, normalizedPhone = updatedMember.normalizedPhone,
                    email = updatedMember.email, gender = updatedMember.gender, joinDate = updatedMember.joinDate,
                    emergencyContact = updatedMember.emergencyContact, notes = updatedMember.notes,
                    planId = updatedMember.planId, planName = updatedMember.planName,
                    membershipStartDate = startDate, membershipExpiryDate = expiryDate,
                    feeAmount = feeClean, discountAmount = discClean,
                    admissionFee = updatedMember.admissionFee,
                    admissionFeeReceived = updatedMember.admissionFeeReceived,
                    photoUrl = updatedMember.photoUri,
                    status = newStatus, isArchived = false, isDemo = updatedMember.isDemo,
                    idempotencyKey = updatedMember.idempotencyKey, version = updatedMember.version,
                    updatedAt = nowIso
                )
                db.outboxDao().enqueue(
                    OutboxOperationEntity(
                        operationId = UUID.randomUUID().toString(),
                        entityType = "MEMBER",
                        entityId = updatedMember.id,
                        operationType = "UPSERT",
                        payloadJson = supabase.moshi.adapter(MemberDto::class.java).toJson(memberDto),
                        gymId = gymId,
                        userId = userId,
                        expectedVersion = updatedMember.version
                    )
                )

                if (payBd > BigDecimal.ZERO && db.paymentDao().findByIdempotencyKey(gymId, submissionKey) == null) {
                    val allMemberships = (priorMemberships.filter { old -> updatedPriors.none { it.id == old.id } } + updatedPriors + newMembership)
                    val allPayments = db.paymentDao().getForMemberOnce(gymId, member.id)
                    val summaryBefore = GymDomainLogic.computeMemberFinancialSummary(
                        member = updatedMember,
                        allMemberships = allMemberships,
                        allPayments = allPayments,
                        todayIso = today
                    )
                    val remainingAfter = summaryBefore.outstandingBalance.subtract(payBd).coerceAtLeast(BigDecimal.ZERO)
                    val txType = if (remainingAfter > BigDecimal.ZERO) "partial" else "payment"
                    insertPaymentInternal(
                        gymId = gymId,
                        userId = userId,
                        member = updatedMember,
                        membershipId = newMembership.id,
                        amount = MoneyUtil.toDbString(payBd),
                        discountAmount = "0.00",
                        dueAmount = MoneyUtil.toDbString(remainingAfter),
                        transactionType = txType,
                        paymentMethod = paymentMethod,
                        description = "Renewal: $resolvedPlanName ($startDate -> $expiryDate)",
                        notes = notes.trim(),
                        paidDate = today,
                        paidAt = nowIso,
                        billingMonth = renewalBillingMonth,
                        idempotencyKey = submissionKey,
                        isDemo = updatedMember.isDemo
                    )
                }
            }
            syncEngine.triggerSync()
            Result.success(newMembership)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markMemberAsLeft(
        gymId: String,
        userId: String,
        member: MemberEntity
    ): Result<MemberEntity> {
        val nowIso = DateUtil.nowIsoTimestamp()
        if (!member.isDemo) {
            val gym = db.gymDao().getGymById(gymId)
            val access = GymAccessPolicy.evaluateCount(gym, 0, supabase.authoritativeNowMs())
            if (access.isBlocked) return Result.failure(IllegalStateException("ACCOUNT_BLOCKED"))
            if (access.isReadOnlyRestricted) return Result.failure(IllegalStateException("SUBSCRIPTION_EXPIRED"))
        }
        val updated = member.copy(
            status = "left",
            isArchived = false,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )
        return try {
            db.withTransaction {
                db.memberDao().upsert(updated)
                val memberDto = MemberDto(
                    id = updated.id, gymId = gymId, fullName = updated.fullName,
                    phone = updated.phone, normalizedPhone = updated.normalizedPhone,
                    email = updated.email, gender = updated.gender, joinDate = updated.joinDate,
                    emergencyContact = updated.emergencyContact, notes = updated.notes,
                    planId = updated.planId, planName = updated.planName,
                    membershipStartDate = updated.membershipStartDate,
                    membershipExpiryDate = updated.membershipExpiryDate,
                    feeAmount = updated.feeAmount, discountAmount = updated.discountAmount,
                    admissionFee = updated.admissionFee,
                    admissionFeeReceived = updated.admissionFeeReceived,
                    photoUrl = updated.photoUri,
                    status = "left", isArchived = false, isDemo = updated.isDemo,
                    idempotencyKey = updated.idempotencyKey, version = updated.version, updatedAt = nowIso
                )
                db.outboxDao().enqueue(
                    OutboxOperationEntity(
                        operationId = UUID.randomUUID().toString(),
                        entityType = "MEMBER",
                        entityId = updated.id,
                        operationType = "UPSERT",
                        payloadJson = supabase.moshi.adapter(MemberDto::class.java).toJson(memberDto),
                        gymId = gymId,
                        userId = userId,
                        expectedVersion = updated.version
                    )
                )

                val activeMemberships = db.memberMembershipDao().getForMemberOnce(gymId, member.id)
                    .filter { it.status.equals("active", ignoreCase = true) }
                for (ms in activeMemberships) {
                    val cancelled = ms.copy(status = "cancelled", updatedAt = nowIso, syncStatus = "PENDING")
                    db.memberMembershipDao().upsert(cancelled)
                    val msDto = MemberMembershipDto(
                        id = cancelled.id, gymId = cancelled.gymId, memberId = cancelled.memberId,
                        planId = cancelled.planId, planName = cancelled.planName,
                        startDate = cancelled.startDate, expiryDate = cancelled.expiryDate,
                        fee = cancelled.fee, discount = cancelled.discount, netFee = cancelled.netFee,
                        status = "cancelled", isDemo = cancelled.isDemo,
                        idempotencyKey = cancelled.idempotencyKey, version = cancelled.version, updatedAt = nowIso
                    )
                    db.outboxDao().enqueue(
                        OutboxOperationEntity(
                            operationId = UUID.randomUUID().toString(),
                            entityType = "MEMBERSHIP",
                            entityId = cancelled.id,
                            operationType = "UPSERT",
                            payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(msDto),
                            gymId = gymId,
                            userId = userId,
                            expectedVersion = cancelled.version
                        )
                    )
                }
            }
            syncEngine.triggerSync()
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun recordPayment(
        gymId: String,
        userId: String,
        member: MemberEntity,
        membershipId: String? = null,
        amount: String,
        discountAmount: String,
        transactionType: String,
        paymentMethod: String,
        paymentDate: String = DateUtil.todayIso(),
        description: String = "",
        notes: String = "",
        submissionKey: String = UUID.randomUUID().toString(),
        isDemo: Boolean = false,
        startNewMonthCycleIfNeeded: Boolean = false,
        planForNewCycle: MembershipPlanEntity? = null
    ): Result<MemberPaymentEntity> {
        val nowIso = DateUtil.nowIsoTimestamp()
        val today = DateUtil.todayIso()
        val amtBd = MoneyUtil.parse(amount)
        val discBd = MoneyUtil.parse(discountAmount)
        val cleanDate = paymentDate.take(10).ifBlank { today }
        val paidAtIso = if (cleanDate == today) nowIso else "${cleanDate}T12:00:00.000Z"

        return try {
            val saved = db.withTransaction {
                val existingDup = db.paymentDao().findByIdempotencyKey(gymId, submissionKey)
                if (existingDup != null) {
                    return@withTransaction existingDup
                }

                val gym = db.gymDao().getGymById(gymId)
                val allMembers = db.memberDao().getMembersOnce(gymId)
                val access = GymAccessPolicy.evaluate(gym, allMembers, today, supabase.authoritativeNowMs())
                if (!isDemo && !member.isDemo) {
                    if (access.isBlocked) throw IllegalStateException("ACCOUNT_BLOCKED")
                    if (access.isReadOnlyRestricted) throw IllegalStateException("SUBSCRIPTION_EXPIRED")
                }

                var memberships = db.memberMembershipDao().getForMemberOnce(gymId, member.id)
                val payments = db.paymentDao().getForMemberOnce(gymId, member.id)
                var summaryBefore = GymDomainLogic.computeMemberFinancialSummary(
                    member = member,
                    allMemberships = memberships,
                    allPayments = payments,
                    todayIso = today
                )

                var activeMembershipId = membershipId
                val normalizedTx = transactionType.lowercase()
                var targetBillingMonth = memberships.firstOrNull { it.id == membershipId }?.let {
                    it.billingMonth.ifBlank { DateUtil.billingMonthFromIso(it.startDate) }
                } ?: DateUtil.billingMonthFromIso(cleanDate)

                if (startNewMonthCycleIfNeeded &&
                    summaryBefore.needsNewMonthCycle &&
                    normalizedTx != "refund" &&
                    normalizedTx != "adjustment"
                ) {
                    val cycleStart = GymDomainLogic.computeRenewalStartDate(member.membershipExpiryDate, cleanDate)
                    val durationDays = planForNewCycle?.durationDays ?: 30
                    val cycleExpiry = DateUtil.addDaysToIso(cycleStart, durationDays)
                    val cycleFee = MoneyUtil.toDbString(MoneyUtil.parse(planForNewCycle?.fee ?: member.feeAmount.ifBlank { amount }))
                    val cycleBillingMonth = DateUtil.billingMonthFromIso(cleanDate)

                    if (!isDemo && !member.isDemo && access.isFreePlan &&
                        !GymAccessPolicy.isActiveRealMember(member, today) &&
                        GymAccessPolicy.countActiveRealMembers(allMembers, today, member.id) >= GymAccessPolicy.FREE_MEMBER_LIMIT
                    ) {
                        throw IllegalStateException("FREE_LIMIT_REACHED")
                    }

                    val updatedPriors = memberships.mapNotNull { prev ->
                        if (prev.status.equals("active", ignoreCase = true)) {
                            val closedStatus = if (prev.expiryDate < today) "expired" else "completed"
                            prev.copy(status = closedStatus, updatedAt = nowIso, syncStatus = "PENDING")
                        } else null
                    }
                    for (closed in updatedPriors) {
                        db.memberMembershipDao().upsert(closed)
                        val closedDto = MemberMembershipDto(
                            id = closed.id, gymId = closed.gymId, memberId = closed.memberId,
                            planId = closed.planId, planName = closed.planName,
                            startDate = closed.startDate, expiryDate = closed.expiryDate,
                            fee = closed.fee, discount = closed.discount, netFee = closed.netFee,
                            status = closed.status, billingMonth = closed.billingMonth, isDemo = closed.isDemo,
                            idempotencyKey = closed.idempotencyKey, version = closed.version, updatedAt = nowIso
                        )
                        db.outboxDao().enqueue(
                            OutboxOperationEntity(
                                operationId = UUID.randomUUID().toString(),
                                entityType = "MEMBERSHIP",
                                entityId = closed.id,
                                operationType = "UPSERT",
                                payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(closedDto),
                                gymId = gymId,
                                userId = userId,
                                expectedVersion = closed.version
                            )
                        )
                    }

                    val newMshipId = UUID.randomUUID().toString()
                    val newPlanName = planForNewCycle?.name ?: member.planName.ifBlank { "Monthly Fee" }
                    val newMembership = MemberMembershipEntity(
                        id = newMshipId,
                        gymId = gymId,
                        memberId = member.id,
                        planId = planForNewCycle?.id ?: member.planId,
                        planName = newPlanName,
                        startDate = cycleStart,
                        expiryDate = cycleExpiry,
                        fee = cycleFee,
                        discount = "0.00",
                        netFee = cycleFee,
                        status = if (cycleExpiry >= today) "active" else "expired",
                        billingMonth = cycleBillingMonth,
                        isDemo = member.isDemo,
                        idempotencyKey = UUID.randomUUID().toString(),
                        updatedAt = nowIso,
                        syncStatus = "PENDING"
                    )
                    db.memberMembershipDao().upsert(newMembership)
                    val newMshipDto = MemberMembershipDto(
                        id = newMembership.id, gymId = gymId, memberId = member.id,
                        planId = newMembership.planId, planName = newMembership.planName,
                        startDate = cycleStart, expiryDate = cycleExpiry,
                        fee = cycleFee, discount = "0.00", netFee = cycleFee,
                        status = newMembership.status, billingMonth = cycleBillingMonth, isDemo = member.isDemo,
                        idempotencyKey = newMembership.idempotencyKey, updatedAt = nowIso
                    )
                    db.outboxDao().enqueue(
                        OutboxOperationEntity(
                            operationId = UUID.randomUUID().toString(),
                            entityType = "MEMBERSHIP",
                            entityId = newMembership.id,
                            operationType = "UPSERT",
                            payloadJson = supabase.moshi.adapter(MemberMembershipDto::class.java).toJson(newMshipDto),
                            gymId = gymId,
                            userId = userId,
                            expectedVersion = 1
                        )
                    )

                    val renewedMember = member.copy(
                        planId = newMembership.planId,
                        planName = newPlanName,
                        membershipStartDate = cycleStart,
                        membershipExpiryDate = cycleExpiry,
                        feeAmount = cycleFee,
                        discountAmount = "0.00",
                        status = if (cycleExpiry >= today) "active" else "expired",
                        isArchived = false,
                        updatedAt = nowIso,
                        syncStatus = "PENDING"
                    )
                    db.memberDao().upsert(renewedMember)
                    val memberDto = MemberDto(
                        id = renewedMember.id, gymId = gymId, fullName = renewedMember.fullName,
                        phone = renewedMember.phone, normalizedPhone = renewedMember.normalizedPhone,
                        email = renewedMember.email, gender = renewedMember.gender, joinDate = renewedMember.joinDate,
                        emergencyContact = renewedMember.emergencyContact, notes = renewedMember.notes,
                        planId = renewedMember.planId, planName = renewedMember.planName,
                        membershipStartDate = cycleStart, membershipExpiryDate = cycleExpiry,
                        feeAmount = cycleFee, discountAmount = "0.00",
                        admissionFee = renewedMember.admissionFee,
                        admissionFeeReceived = renewedMember.admissionFeeReceived,
                        photoUrl = renewedMember.photoUri,
                        status = renewedMember.status, isArchived = false, isDemo = renewedMember.isDemo,
                        idempotencyKey = renewedMember.idempotencyKey, version = renewedMember.version,
                        updatedAt = nowIso
                    )
                    db.outboxDao().enqueue(
                        OutboxOperationEntity(
                            operationId = UUID.randomUUID().toString(),
                            entityType = "MEMBER",
                            entityId = renewedMember.id,
                            operationType = "UPSERT",
                            payloadJson = supabase.moshi.adapter(MemberDto::class.java).toJson(memberDto),
                            gymId = gymId,
                            userId = userId,
                            expectedVersion = renewedMember.version
                        )
                    )

                    memberships = (memberships.filter { old -> updatedPriors.none { it.id == old.id } } + updatedPriors + newMembership)
                    summaryBefore = GymDomainLogic.computeMemberFinancialSummary(
                        member = renewedMember,
                        allMemberships = memberships,
                        allPayments = payments,
                        todayIso = today
                    )
                    activeMembershipId = newMshipId
                    targetBillingMonth = cycleBillingMonth
                } else {
                    val validation = GymDomainLogic.validatePaymentAttempt(
                        summary = summaryBefore,
                        targetBillingMonth = targetBillingMonth,
                        transactionType = transactionType,
                        amount = amtBd,
                        discount = discBd
                    )
                    if (!validation.allowed) {
                        throw IllegalStateException(validation.reasonCode ?: "DUPLICATE_MONTHLY_PAYMENT")
                    }
                }

                val remainingAfter = if (normalizedTx == "refund") {
                    summaryBefore.outstandingBalance.add(amtBd)
                } else {
                    summaryBefore.outstandingBalance.subtract(amtBd).subtract(discBd).coerceAtLeast(BigDecimal.ZERO)
                }
                val effectiveType = if (transactionType == "payment" && remainingAfter > BigDecimal.ZERO) {
                    "partial"
                } else {
                    transactionType
                }
                val resolvedMembership = memberships.firstOrNull { it.id == activeMembershipId }
                val descFinal = description.trim().ifBlank {
                    resolvedMembership?.let { "Fee: ${it.planName} (${it.startDate} -> ${it.expiryDate})" }
                        ?: "Membership Fee (${member.planName.ifBlank { "General" }})"
                }

                insertPaymentInternal(
                    gymId = gymId,
                    userId = userId,
                    member = member,
                    membershipId = activeMembershipId,
                    amount = MoneyUtil.toDbString(amtBd),
                    discountAmount = MoneyUtil.toDbString(discBd),
                    dueAmount = MoneyUtil.toDbString(remainingAfter),
                    transactionType = effectiveType,
                    paymentMethod = paymentMethod,
                    description = descFinal,
                    notes = notes.trim(),
                    paidDate = cleanDate,
                    paidAt = paidAtIso,
                    billingMonth = targetBillingMonth,
                    idempotencyKey = submissionKey,
                    isDemo = isDemo
                )
            }
            syncEngine.triggerSync()
            Result.success(saved)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun insertPaymentInternal(
        gymId: String,
        userId: String,
        member: MemberEntity,
        membershipId: String?,
        amount: String,
        discountAmount: String,
        dueAmount: String,
        transactionType: String,
        paymentMethod: String,
        description: String,
        notes: String,
        paidDate: String,
        paidAt: String,
        billingMonth: String = DateUtil.billingMonthFromIso(paidDate),
        idempotencyKey: String,
        isDemo: Boolean
    ): MemberPaymentEntity {
        val id = UUID.randomUUID().toString()
        val nowIso = DateUtil.nowIsoTimestamp()
        val cleanMonth = billingMonth.ifBlank { DateUtil.billingMonthFromIso(paidDate) }
        val entity = MemberPaymentEntity(
            id = id,
            gymId = gymId,
            memberId = member.id,
            memberName = member.fullName,
            membershipId = membershipId,
            amount = amount,
            discountAmount = discountAmount,
            dueAmount = dueAmount,
            transactionType = transactionType,
            paymentMethod = paymentMethod,
            description = description,
            notes = notes,
            remainingBalance = dueAmount,
            paidAt = paidAt,
            paidDate = paidDate,
            billingMonth = cleanMonth,
            recordedByUserId = userId,
            isDemo = isDemo,
            idempotencyKey = idempotencyKey,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )
        val dto = MemberPaymentDto(
            id = id,
            gymId = gymId,
            memberId = member.id,
            membershipId = membershipId,
            amount = amount,
            discountAmount = discountAmount,
            dueAmount = dueAmount,
            transactionType = transactionType,
            paymentMethod = paymentMethod,
            description = description,
            notes = notes,
            remainingBalance = dueAmount,
            paidAt = paidAt,
            billingMonth = cleanMonth,
            recordedByUserId = userId,
            isDemo = isDemo,
            idempotencyKey = idempotencyKey,
            updatedAt = nowIso
        )
        val payload = supabase.moshi.adapter(MemberPaymentDto::class.java).toJson(dto)
        db.paymentDao().upsert(entity)
        db.outboxDao().enqueue(
            OutboxOperationEntity(
                operationId = UUID.randomUUID().toString(),
                entityType = "PAYMENT",
                entityId = id,
                operationType = "UPSERT",
                payloadJson = payload,
                gymId = gymId,
                userId = userId,
                expectedVersion = 1
            )
        )
        return entity
    }

    suspend fun saveExpense(
        gymId: String,
        userId: String,
        existingId: String? = null,
        category: String,
        amount: String,
        expenseDate: String,
        description: String,
        receiptNote: String,
        isDemo: Boolean = false
    ) {
        val existing = existingId?.let { db.expenseDao().getById(it) }
        val id = existing?.id ?: UUID.randomUUID().toString()
        val idempotencyKey = existing?.idempotencyKey ?: UUID.randomUUID().toString()
        val nowIso = DateUtil.nowIsoTimestamp()
        val amtClean = MoneyUtil.toDbString(MoneyUtil.parse(amount))
        val version = existing?.version ?: 1

        val entity = ExpenseEntity(
            id = id,
            gymId = gymId,
            category = category.trim(),
            amount = amtClean,
            expenseDate = expenseDate,
            description = description.trim(),
            receiptNote = receiptNote.trim(),
            recordedByUserId = existing?.recordedByUserId?.ifBlank { userId } ?: userId,
            isDemo = existing?.isDemo ?: isDemo,
            idempotencyKey = idempotencyKey,
            version = version,
            updatedAt = nowIso,
            deletedAt = null,
            syncStatus = "PENDING"
        )
        val dto = ExpenseDto(
            id = id,
            gymId = gymId,
            category = entity.category,
            amount = amtClean,
            expenseDate = expenseDate,
            description = entity.description,
            receiptNote = entity.receiptNote,
            recordedByUserId = entity.recordedByUserId,
            isDemo = entity.isDemo,
            idempotencyKey = idempotencyKey,
            version = version,
            updatedAt = nowIso
        )
        val payload = supabase.moshi.adapter(ExpenseDto::class.java).toJson(dto)
        db.withTransaction {
            db.expenseDao().upsert(entity)
            db.outboxDao().enqueue(
                OutboxOperationEntity(
                    operationId = UUID.randomUUID().toString(),
                    entityType = "EXPENSE",
                    entityId = id,
                    operationType = "UPSERT",
                    payloadJson = payload,
                    gymId = gymId,
                    userId = userId,
                    expectedVersion = if (existing == null) 1 else existing.version
                )
            )
        }
        syncEngine.triggerSync()
    }

    suspend fun deleteExpense(
        gymId: String,
        userId: String,
        expense: ExpenseEntity
    ) {
        val nowIso = DateUtil.nowIsoTimestamp()
        val deletedEntity = expense.copy(
            deletedAt = nowIso,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )
        val dto = ExpenseDto(
            id = deletedEntity.id,
            gymId = gymId,
            category = deletedEntity.category,
            amount = deletedEntity.amount,
            expenseDate = deletedEntity.expenseDate,
            description = deletedEntity.description,
            receiptNote = deletedEntity.receiptNote,
            recordedByUserId = deletedEntity.recordedByUserId.ifBlank { userId },
            isDemo = deletedEntity.isDemo,
            idempotencyKey = deletedEntity.idempotencyKey,
            version = deletedEntity.version,
            updatedAt = nowIso,
            deletedAt = nowIso
        )
        val payload = supabase.moshi.adapter(ExpenseDto::class.java).toJson(dto)
        db.withTransaction {
            db.expenseDao().upsert(deletedEntity)
            db.outboxDao().enqueue(
                OutboxOperationEntity(
                    operationId = UUID.randomUUID().toString(),
                    entityType = "EXPENSE",
                    entityId = deletedEntity.id,
                    operationType = "UPSERT",
                    payloadJson = payload,
                    gymId = gymId,
                    userId = userId,
                    expectedVersion = deletedEntity.version
                )
            )
        }
        syncEngine.triggerSync()
    }

    suspend fun validateInviteCode(
        code: String,
        gymId: String,
        planId: String? = null
    ): ApiResult<InviteValidationResultDto> {
        if (!syncEngine.isCurrentlyOnline()) {
            return ApiResult.Error(ErrorKind.NETWORK, "Internet connection required to verify invitation code")
        }
        return supabase.validateInviteCode(code, gymId, planId)
    }

    /**
     * Supports both online immediate bank-transfer submission and offline durable draft/queue.
     * Never activates paid status locally; paid status activates ONLY after Super Admin approval.
     */
    suspend fun submitBankTransferRequest(
        gymId: String,
        userId: String,
        plan: PlatformPlanEntity,
        payerName: String,
        payerPhone: String,
        receiptContentUri: Uri,
        appliedInviteCode: String?,
        pricing: SubscriptionPricingBreakdown
    ): ApiResult<SubscriptionRequestEntity> {
        val requestId = UUID.randomUUID().toString()
        val idempotencyKey = UUID.randomUUID().toString()
        val nowIso = DateUtil.nowIsoTimestamp()

        // Copy receipt bytes into private app storage so offline queue survives restarts
        val (mimeType, bytes, localFilePath) = withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(receiptContentUri) ?: "image/jpeg"
            val readBytes = context.contentResolver.openInputStream(receiptContentUri)?.use { it.readBytes() }
            if (readBytes == null) {
                Triple(mime, null, "")
            } else {
                val receiptsDir = File(context.filesDir, "pending_receipts").apply { mkdirs() }
                val localFile = File(receiptsDir, "$requestId.bin")
                localFile.writeBytes(readBytes)
                Triple(mime, readBytes, localFile.absolutePath)
            }
        }
        if (bytes == null) {
            return ApiResult.Error(ErrorKind.VALIDATION, "Unable to read selected receipt image")
        }

        val localDraft = SubscriptionRequestEntity(
            id = requestId,
            gymId = gymId,
            requesterUserId = userId,
            planId = plan.id,
            planName = plan.name,
            appliedInviteCode = appliedInviteCode?.takeIf { it.isNotBlank() },
            expectedAmount = MoneyUtil.toDbString(pricing.finalPayableNow),
            monthlyFeeSnapshot = MoneyUtil.toDbString(pricing.effectiveMonthlyRenewal),
            billingCycle = pricing.billingCycle,
            originalAmount = MoneyUtil.toDbString(pricing.originalPrice),
            discountPercentage = MoneyUtil.toDbString(pricing.discountPercentage),
            savingsAmount = MoneyUtil.toDbString(pricing.savingsAmount),
            durationDays = pricing.durationDays,
            isRenewal = pricing.isRenewalMode,
            payerName = payerName.trim(),
            payerPhone = payerPhone.trim(),
            paymentMethod = "bank_transfer",
            localReceiptUri = localFilePath,
            receiptMimeType = mimeType,
            receiptFileSize = bytes.size.toLong(),
            status = "local_draft",
            idempotencyKey = idempotencyKey,
            createdAt = nowIso,
            updatedAt = nowIso,
            syncStatus = "PENDING"
        )

        db.withTransaction {
            db.subscriptionDao().upsertRequest(localDraft)
            db.outboxDao().enqueue(
                OutboxOperationEntity(
                    operationId = UUID.randomUUID().toString(),
                    entityType = "SUBSCRIPTION_REQUEST",
                    entityId = requestId,
                    operationType = "UPSERT",
                    payloadJson = "{}",
                    gymId = gymId,
                    userId = userId,
                    expectedVersion = 1
                )
            )
        }

        if (syncEngine.isCurrentlyOnline()) {
            syncEngine.syncNow(manual = false)
            val synced = db.subscriptionDao().getRequestById(requestId)
            if (synced != null && synced.syncStatus == "SYNCED") {
                return ApiResult.Success(synced)
            }
        }
        return ApiResult.Success(localDraft)
    }

    suspend fun updateGymProfile(
        gym: GymEntity,
        name: String,
        phone: String,
        city: String,
        expiryAlertDays: Int
    ): ApiResult<GymEntity> {
        val updatedLocal = gym.copy(
            name = name.trim(),
            phone = phone.trim(),
            city = city.trim(),
            expiryAlertDays = expiryAlertDays.coerceIn(1, 90),
            updatedAt = DateUtil.nowIsoTimestamp(),
            syncStatus = if (syncEngine.isCurrentlyOnline()) "SYNCED" else "PENDING"
        )
        db.gymDao().upsert(updatedLocal)
        if (!syncEngine.isCurrentlyOnline()) return ApiResult.Success(updatedLocal)

        val remote = supabase.updateGymSettings(
            gym.id, updatedLocal.name, updatedLocal.phone, updatedLocal.city,
            updatedLocal.expiryAlertDays
        )
        if (remote is ApiResult.Success) {
            val synced = remote.data.toEntity("SYNCED")
            db.gymDao().upsert(synced)
            return ApiResult.Success(synced)
        }
        return remote.let {
            if (it is ApiResult.Error) it else ApiResult.Success(updatedLocal)
        }
    }

    suspend fun resolveMemberConflict(conflict: SyncConflictEntity, keepLocal: Boolean) {
        val adapter = supabase.moshi.adapter(MemberDto::class.java)
        val cloudDto = adapter.fromJson(conflict.cloudJson)
        val localDto = adapter.fromJson(conflict.localJson)
        if (keepLocal && localDto != null && cloudDto != null) {
            val session = tokenStore.getSession() ?: return
            val mergedDto = localDto.copy(version = cloudDto.version, updatedAt = DateUtil.nowIsoTimestamp())
            val mergedEntity = mergedDto.toEntity("PENDING")
            db.withTransaction {
                db.memberDao().upsert(mergedEntity)
                db.outboxDao().enqueue(
                    OutboxOperationEntity(
                        operationId = UUID.randomUUID().toString(),
                        entityType = "MEMBER",
                        entityId = mergedEntity.id,
                        operationType = "UPSERT",
                        payloadJson = adapter.toJson(mergedDto),
                        gymId = conflict.gymId,
                        userId = session.userId,
                        expectedVersion = cloudDto.version
                    )
                )
                db.conflictDao().deleteById(conflict.id)
            }
            syncEngine.triggerSync()
        } else if (cloudDto != null) {
            db.withTransaction {
                db.memberDao().upsert(cloudDto.toEntity("SYNCED"))
                db.conflictDao().deleteById(conflict.id)
            }
        }
    }

    suspend fun loadDemoData(gym: GymEntity, userId: String) {
        prefs.setDemoMode(true)
        val today = DateUtil.todayIso()
        val plan = MembershipPlanEntity(
            id = "demo_plan_${gym.id}",
            gymId = gym.id,
            name = "Demo Monthly Pro",
            durationDays = 30,
            fee = "3500.00",
            description = "Sample tagged demo plan",
            isDemo = true,
            updatedAt = DateUtil.nowIsoTimestamp(),
            syncStatus = "LOCAL_DEMO"
        )
        val demoMembers = listOf(
            MemberEntity(
                id = "demo_m1_${gym.id}", gymId = gym.id, fullName = "Hamza Tariq (Demo)",
                phone = "0300-1112233", normalizedPhone = "03001112233", joinDate = DateUtil.addDaysToIso(today, -25),
                planId = plan.id, planName = plan.name, membershipStartDate = DateUtil.addDaysToIso(today, -25),
                membershipExpiryDate = DateUtil.addDaysToIso(today, 5), feeAmount = "3500.00",
                status = "active", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            ),
            MemberEntity(
                id = "demo_m2_${gym.id}", gymId = gym.id, fullName = "Bilal Ahmed (Demo)",
                phone = "0321-4445566", normalizedPhone = "03214445566", joinDate = DateUtil.addDaysToIso(today, -40),
                planId = plan.id, planName = plan.name, membershipStartDate = DateUtil.addDaysToIso(today, -40),
                membershipExpiryDate = DateUtil.addDaysToIso(today, -10), feeAmount = "3500.00",
                status = "expired", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            ),
            MemberEntity(
                id = "demo_m3_${gym.id}", gymId = gym.id, fullName = "Zainab Raza (Demo)",
                phone = "0333-7778899", normalizedPhone = "03337778899", joinDate = DateUtil.addDaysToIso(today, -12),
                planId = plan.id, planName = plan.name, membershipStartDate = DateUtil.addDaysToIso(today, -12),
                membershipExpiryDate = DateUtil.addDaysToIso(today, 18), feeAmount = "3500.00",
                status = "active", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            )
        )
        val demoMemberships = listOf(
            MemberMembershipEntity(
                id = "demo_ms1_${gym.id}", gymId = gym.id, memberId = demoMembers[0].id,
                planId = plan.id, planName = plan.name,
                startDate = DateUtil.addDaysToIso(today, -25),
                expiryDate = DateUtil.addDaysToIso(today, 5),
                fee = "3500.00", discount = "0.00", netFee = "3500.00",
                status = "active", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            ),
            MemberMembershipEntity(
                id = "demo_ms2_${gym.id}", gymId = gym.id, memberId = demoMembers[1].id,
                planId = plan.id, planName = plan.name,
                startDate = DateUtil.addDaysToIso(today, -40),
                expiryDate = DateUtil.addDaysToIso(today, -10),
                fee = "3500.00", discount = "0.00", netFee = "3500.00",
                status = "expired", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            ),
            MemberMembershipEntity(
                id = "demo_ms3_${gym.id}", gymId = gym.id, memberId = demoMembers[2].id,
                planId = plan.id, planName = plan.name,
                startDate = DateUtil.addDaysToIso(today, -12),
                expiryDate = DateUtil.addDaysToIso(today, 18),
                fee = "3500.00", discount = "0.00", netFee = "3500.00",
                status = "active", isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            )
        )
        val demoPay = listOf(
            MemberPaymentEntity(
                id = "demo_pay1_${gym.id}", gymId = gym.id, memberId = demoMembers[2].id,
                memberName = demoMembers[2].fullName, membershipId = demoMemberships[2].id,
                amount = "2500.00", dueAmount = "1000.00", remainingBalance = "1000.00",
                transactionType = "partial", paymentMethod = "cash",
                description = "Initial Membership Fee (Demo Monthly Pro)",
                notes = "Sample partial demo payment",
                paidAt = DateUtil.nowIsoTimestamp(), paidDate = today, recordedByUserId = userId,
                isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            ),
            MemberPaymentEntity(
                id = "demo_pay2_${gym.id}", gymId = gym.id, memberId = demoMembers[0].id,
                memberName = demoMembers[0].fullName, membershipId = demoMemberships[0].id,
                amount = "3500.00", dueAmount = "0.00", remainingBalance = "0.00",
                transactionType = "payment", paymentMethod = "cash",
                description = "Initial Membership Fee (Demo Monthly Pro)",
                notes = "Sample full demo payment",
                paidAt = DateUtil.nowIsoTimestamp(), paidDate = today, recordedByUserId = userId,
                isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
            )
        )
        val demoExpense = ExpenseEntity(
            id = "demo_exp1_${gym.id}", gymId = gym.id, category = "Electricity",
            amount = "4500.00", expenseDate = today, description = "Sample demo utility bill",
            recordedByUserId = userId, isDemo = true, updatedAt = DateUtil.nowIsoTimestamp(), syncStatus = "LOCAL_DEMO"
        )
        db.withTransaction {
            db.membershipPlanDao().upsert(plan)
            db.memberDao().upsertAll(demoMembers)
            db.memberMembershipDao().upsertAll(demoMemberships)
            db.paymentDao().upsertAll(demoPay)
            db.expenseDao().upsert(demoExpense)
        }
    }

    /**
     * Deletes ONLY rows explicitly tagged with isDemo = true. Real gym records are never deleted.
     */
    suspend fun deleteDemoDataOnly(gymId: String) {
        db.withTransaction {
            db.paymentDao().deleteDemoPayments(gymId)
            db.expenseDao().deleteDemoExpenses(gymId)
            db.memberMembershipDao().deleteDemoMemberships(gymId)
            db.memberDao().deleteDemoMembers(gymId)
            db.membershipPlanDao().deleteDemoPlans(gymId)
        }
        prefs.setDemoMode(false)
        if (syncEngine.isCurrentlyOnline()) {
            supabase.deleteDemoDataRemote(gymId)
        }
    }

    suspend fun signOut(clearLocalCache: Boolean) = withContext(Dispatchers.IO) {
        if (syncEngine.isCurrentlyOnline()) {
            supabase.signOutRemote()
        }
        tokenStore.clearSession()
        syncEngine.setActiveGymId("")
        if (clearLocalCache) {
            db.clearAllUserScopedTables()
            prefs.setLastSyncAt(0L)
            prefs.setDemoMode(false)
        }
    }
}
