package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.SupabaseConfig
import com.example.data.local.*
import com.example.data.remote.*
import com.example.data.repository.DashboardDateFilter
import com.example.data.repository.DashboardSnapshot
import com.example.data.repository.GymRepository
import com.example.data.repository.SuperAdminRepository
import com.example.data.sync.SyncEngine
import com.example.data.sync.SyncState
import com.example.domain.*
import com.example.localization.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.example.util.DateUtil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.UUID

sealed class AuthNavigationState {
    data object Loading : AuthNavigationState()
    data object Unauthenticated : AuthNavigationState()
    data class NeedsGymSetup(val session: AuthSession) : AuthNavigationState()
    data class AuthenticatedGymAdmin(val session: AuthSession, val gymId: String) : AuthNavigationState()
    data class AuthenticatedSuperAdmin(val session: AuthSession) : AuthNavigationState()
}

data class DashboardContainerState(
    val snapshot: DashboardSnapshot? = null,
    val isRefreshing: Boolean = false,
    val refreshError: String? = null
)

data class SuperAdminUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val overview: PlatformOverviewDto? = null,
    val gyms: List<GymDto> = emptyList(),
    val accounts: List<SuperAdminAccountDto> = emptyList(),
    val paymentRequests: List<SubscriptionRequestDto> = emptyList(),
    val plans: List<PlatformPlanDto> = emptyList(),
    val inviteCodes: List<InviteCodeDto> = emptyList(),
    val redemptions: List<InviteRedemptionDto> = emptyList(),
    val settings: AppSettingsDto? = null,
    val auditLogs: List<AuditLogDto> = emptyList(),
    val activeReceiptSignedUrl: String? = null,
    val isLoadingReceiptUrl: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val tokenStore = SecureTokenStore(application)
    private val prefs = AppPreferences(application)
    private val supabase = SupabaseClient(tokenStore)
    val syncEngine = SyncEngine(application, db, supabase, tokenStore, prefs)
    private val gymRepo = GymRepository(application, db, supabase, syncEngine, tokenStore, prefs)
    private val superRepo = SuperAdminRepository(supabase, syncEngine)

    private val initialThemeMode: AppThemeMode = runBlocking { prefs.themeModeFlow.first() }
    private val initialLanguage: AppLanguage = runBlocking { prefs.languageFlow.first() }

    val language: StateFlow<AppLanguage> = prefs.languageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialLanguage)

    val themeMode: StateFlow<AppThemeMode> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialThemeMode)

    val demoMode: StateFlow<Boolean> = prefs.demoModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val syncState: StateFlow<SyncState> = syncEngine.syncState

    private val _authState = MutableStateFlow<AuthNavigationState>(AuthNavigationState.Loading)
    val authState: StateFlow<AuthNavigationState> = _authState.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _dateFilter = MutableStateFlow(DashboardDateFilter.THIS_MONTH)
    val dateFilter: StateFlow<DashboardDateFilter> = _dateFilter.asStateFlow()

    private val _customStartIso = MutableStateFlow(DateUtil.startOfMonthIso())
    val customStartIso: StateFlow<String> = _customStartIso.asStateFlow()

    private val _customEndIso = MutableStateFlow(DateUtil.todayIso())
    val customEndIso: StateFlow<String> = _customEndIso.asStateFlow()

    private val _isDashboardRefreshing = MutableStateFlow(false)
    private val _dashboardRefreshError = MutableStateFlow<String?>(null)

    private val _superAdminState = MutableStateFlow(SuperAdminUiState())
    val superAdminState: StateFlow<SuperAdminUiState> = _superAdminState.asStateFlow()

    private val _inviteValidation = MutableStateFlow<InviteValidationResultDto?>(null)
    val inviteValidation: StateFlow<InviteValidationResultDto?> = _inviteValidation.asStateFlow()

    private val _validatingInvite = MutableStateFlow(false)
    val validatingInvite: StateFlow<Boolean> = _validatingInvite.asStateFlow()

    private val activeGymIdFlow: Flow<String?> = _authState.map { state ->
        (state as? AuthNavigationState.AuthenticatedGymAdmin)?.gymId
    }.distinctUntilChanged()

    private val activeOwnerIdFlow: Flow<String?> = _authState.map { state ->
        when (state) {
            is AuthNavigationState.AuthenticatedGymAdmin -> state.session.userId
            is AuthNavigationState.NeedsGymSetup -> state.session.userId
            else -> null
        }
    }.distinctUntilChanged()

    val primaryGym: StateFlow<GymEntity?> = activeOwnerIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(null) else gymRepo.observePrimaryGym(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val membershipPlans: StateFlow<List<MembershipPlanEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observePlans(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val members: StateFlow<List<MemberEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observeMembers(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memberMemberships: StateFlow<List<MemberMembershipEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observeMemberships(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payments: StateFlow<List<MemberPaymentEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observePayments(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observeExpenses(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memberSummaries: StateFlow<List<MemberFinancialSummary>> = combine(
        members,
        memberMemberships,
        payments,
        primaryGym.map { it?.expiryAlertDays ?: 7 }.distinctUntilChanged()
    ) { memberList, membershipList, paymentList, alertDays ->
        val today = DateUtil.todayIso()
        memberList.map { member ->
            GymDomainLogic.computeMemberFinancialSummary(
                member = member,
                allMemberships = membershipList,
                allPayments = paymentList,
                todayIso = today,
                expiryAlertDays = alertDays
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memberCounters: StateFlow<MemberCounters> = memberSummaries
        .map { GymDomainLogic.computeMemberCounters(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MemberCounters())

    val gymAccessState: StateFlow<GymAccessState> = combine(
        primaryGym,
        members,
        supabase.serverClockOffsetFlow
    ) { gym, memberList, offsetMs ->
        GymAccessPolicy.evaluate(
            gym = gym,
            members = memberList,
            todayIso = DateUtil.todayIso(),
            authoritativeNowMs = System.currentTimeMillis() + offsetMs
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GymAccessState())

    val feesMetrics: StateFlow<FeesDashboardMetrics> = combine(
        memberSummaries,
        payments
    ) { summaries, paymentList ->
        GymDomainLogic.computeFeesDashboardMetrics(summaries, paymentList, DateUtil.todayIso())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeesDashboardMetrics())

    val publicPlans: StateFlow<List<PlatformPlanEntity>> = gymRepo.observePublicPlans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appSettings: StateFlow<AppSettingsEntity?> = gymRepo.observeAppSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val subscriptionRequests: StateFlow<List<SubscriptionRequestEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observeSubscriptionRequests(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conflicts: StateFlow<List<SyncConflictEntity>> = activeGymIdFlow
        .flatMapLatest { gid -> if (gid == null) flowOf(emptyList()) else gymRepo.observeConflicts(gid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val liveSnapshotFlow: Flow<DashboardSnapshot?> = combine(
        activeGymIdFlow,
        primaryGym.map { it?.expiryAlertDays ?: 7 }.distinctUntilChanged(),
        _dateFilter,
        _customStartIso,
        _customEndIso
    ) { gymId, alertDays, filter, startIso, endIso ->
        Triple(gymId, alertDays, Triple(filter, startIso, endIso))
    }.flatMapLatest { (gymId, alertDays, filterTriple) ->
        if (gymId.isNullOrBlank()) {
            flowOf(null)
        } else {
            gymRepo.observeDashboardSnapshot(
                gymId = gymId,
                expiryAlertDays = alertDays,
                filter = filterTriple.first,
                customStartIso = filterTriple.second,
                customEndIso = filterTriple.third
            )
        }
    }

    val dashboardState: StateFlow<DashboardContainerState> = combine(
        liveSnapshotFlow,
        _isDashboardRefreshing,
        _dashboardRefreshError
    ) { snapshot, refreshing, err ->
        DashboardContainerState(snapshot, refreshing, err)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DashboardContainerState())

    init {
        viewModelScope.launch {
            supabase.initializeClockOffset(prefs.getServerClockOffsetMs())
        }
        viewModelScope.launch {
            supabase.serverClockOffsetFlow
                .drop(1)
                .collectLatest { offset -> prefs.setServerClockOffsetMs(offset) }
        }
        syncEngine.startMonitoring()
        restoreSession()
    }

    override fun onCleared() {
        syncEngine.stopMonitoring()
        super.onCleared()
    }

    fun observeMemberProfile(memberId: String): Flow<MemberProfileBundle?> =
        combine(
            activeGymIdFlow,
            primaryGym.map { it?.expiryAlertDays ?: 7 }.distinctUntilChanged()
        ) { gymId, alertDays ->
            gymId to alertDays
        }.flatMapLatest { (gymId, alertDays) ->
            if (gymId.isNullOrBlank() || memberId.isBlank()) {
                flowOf(null)
            } else {
                gymRepo.observeMemberProfile(gymId, memberId, alertDays)
            }
        }

    private fun restoreSession() {
        viewModelScope.launch {
            if (prefs.syncBackendUrlIfChanged(SupabaseConfig.SUPABASE_URL)) {
                db.subscriptionDao().clearPlans()
                db.subscriptionDao().clearSettings()
            }
            val cached = tokenStore.getSession()
            if (cached == null) {
                _authState.value = AuthNavigationState.Unauthenticated
                return@launch
            }
            if (cached.role != "super_admin" && syncEngine.isCurrentlyOnline()) {
                val accessRes = gymRepo.checkAccountAccessRemote()
                if (accessRes is ApiResult.Success && !accessRes.data.allowed) {
                    gymRepo.signOut(clearLocalCache = false)
                    _snackbarMessage.tryEmit(accessRes.data.reason.ifBlank { "Account access restricted." })
                    _authState.value = AuthNavigationState.Unauthenticated
                    return@launch
                }
            }
            if (cached.role == "super_admin") {
                _authState.value = AuthNavigationState.AuthenticatedSuperAdmin(cached)
                if (syncEngine.isCurrentlyOnline()) refreshSuperAdminData()
                return@launch
            }
            val localGym = db.gymDao().getPrimaryGym(cached.userId)
            if (localGym?.isBlocked == true) {
                gymRepo.signOut(clearLocalCache = false)
                _snackbarMessage.tryEmit(localGym.blockedReason?.ifBlank { "Account blocked." } ?: "Account blocked.")
                _authState.value = AuthNavigationState.Unauthenticated
                return@launch
            }
            val gymId = cached.activeGymId ?: localGym?.id
            if (!gymId.isNullOrBlank()) {
                tokenStore.updateActiveGymId(gymId)
                syncEngine.setActiveGymId(gymId)
                _authState.value = AuthNavigationState.AuthenticatedGymAdmin(cached.copy(activeGymId = gymId), gymId)
                syncEngine.triggerSync(manual = false)
            } else {
                _authState.value = AuthNavigationState.NeedsGymSetup(cached)
            }
        }
    }

    fun onAppForeground() {
        val current = _authState.value
        if (current is AuthNavigationState.AuthenticatedGymAdmin) {
            viewModelScope.launch {
                if (syncEngine.isCurrentlyOnline()) {
                    val access = gymRepo.checkAccountAccessRemote()
                    if (access is ApiResult.Success && !access.data.allowed) {
                        gymRepo.signOut(clearLocalCache = false)
                        _snackbarMessage.tryEmit(access.data.reason.ifBlank { "Account access restricted." })
                        _authState.value = AuthNavigationState.Unauthenticated
                        return@launch
                    }
                }
                syncEngine.triggerSync(manual = false)
            }
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { prefs.setLanguage(lang) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDashboardFilter(filter: DashboardDateFilter, startIso: String? = null, endIso: String? = null) {
        _dateFilter.value = filter
        if (startIso != null) _customStartIso.value = startIso
        if (endIso != null) _customEndIso.value = endIso
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            when (val res = gymRepo.signIn(email, password)) {
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
                is ApiResult.Success -> {
                    val session = res.data
                    if (session.role == "super_admin") {
                        _authState.value = AuthNavigationState.AuthenticatedSuperAdmin(session)
                        refreshSuperAdminData()
                    } else {
                        val updated = tokenStore.getSession() ?: session
                        val gymId = updated.activeGymId ?: db.gymDao().getPrimaryGym(updated.userId)?.id
                        if (!gymId.isNullOrBlank()) {
                            syncEngine.setActiveGymId(gymId)
                            _authState.value = AuthNavigationState.AuthenticatedGymAdmin(updated, gymId)
                        } else {
                            _authState.value = AuthNavigationState.NeedsGymSetup(updated)
                        }
                    }
                }
            }
            _authBusy.value = false
        }
    }

    fun signUp(email: String, password: String, fullName: String, phone: String) {
        viewModelScope.launch {
            _authBusy.value = true
            when (val res = gymRepo.signUp(email, password, fullName, phone)) {
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
                is ApiResult.Success -> {
                    val session = res.data
                    if (session == null) {
                        _snackbarMessage.tryEmit("Account created. Please check your email to confirm, then sign in.")
                    } else {
                        _authState.value = AuthNavigationState.NeedsGymSetup(session)
                    }
                }
            }
            _authBusy.value = false
        }
    }

    fun setupGym(name: String, phone: String, city: String) {
        viewModelScope.launch {
            _authBusy.value = true
            when (val res = gymRepo.createOrGetGym(name, phone, city)) {
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
                is ApiResult.Success -> {
                    val session = tokenStore.getSession()
                    if (session != null) {
                        _authState.value = AuthNavigationState.AuthenticatedGymAdmin(session, res.data.id)
                    }
                }
            }
            _authBusy.value = false
        }
    }

    fun refreshDashboardAndSync() {
        viewModelScope.launch {
            _isDashboardRefreshing.value = true
            _dashboardRefreshError.value = null
            if (syncEngine.isCurrentlyOnline()) {
                val access = gymRepo.checkAccountAccessRemote()
                if (access is ApiResult.Success && !access.data.allowed) {
                    gymRepo.signOut(clearLocalCache = false)
                    _snackbarMessage.tryEmit(access.data.reason.ifBlank { "Account access restricted." })
                    _authState.value = AuthNavigationState.Unauthenticated
                    _isDashboardRefreshing.value = false
                    return@launch
                }
            }
            val res = syncEngine.syncNow(manual = true)
            if (res.isFailure) {
                val msg = res.exceptionOrNull()?.message ?: "Offline: showing cached data"
                _dashboardRefreshError.value = msg
                _snackbarMessage.tryEmit(msg)
            }
            _isDashboardRefreshing.value = false
        }
    }

    suspend fun findDuplicatePhone(phone: String, excludeMemberId: String = ""): MemberEntity? {
        val gymId = (authState.value as? AuthNavigationState.AuthenticatedGymAdmin)?.gymId ?: return null
        return gymRepo.checkDuplicatePhone(gymId, phone, excludeMemberId)
    }

    fun saveMember(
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
        savedMessage: String,
        duplicateMessage: String = "Duplicate member phone detected.",
        onComplete: (Result<MemberEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin
            if (auth == null) {
                val err = Result.failure<MemberEntity>(IllegalStateException("Not authenticated"))
                _snackbarMessage.tryEmit("Unable to save: session not ready")
                onComplete(err)
                return@launch
            }
            val res = gymRepo.saveMember(
                gymId = auth.gymId,
                userId = auth.session.userId,
                existingId = existingId,
                fullName = fullName,
                phone = phone,
                email = email,
                gender = gender,
                joinDate = joinDate,
                emergencyContact = emergencyContact,
                notes = notes,
                plan = plan,
                startDate = startDate,
                expiryDate = expiryDate,
                feeAmount = feeAmount,
                discountAmount = discountAmount,
                admissionFee = admissionFee,
                admissionFeeReceived = admissionFeeReceived,
                initialPaymentAmount = initialPaymentAmount,
                paymentMethod = paymentMethod,
                paymentNotes = paymentNotes,
                photoSourceUri = photoSourceUri,
                existingPhotoUri = existingPhotoUri,
                allowDuplicatePhoneOverride = allowDuplicatePhoneOverride,
                status = status,
                isArchived = isArchived
            )
            res.onSuccess {
                _snackbarMessage.tryEmit(savedMessage)
            }.onFailure { err ->
                val msg = when (err.message) {
                    "DUPLICATE_MEMBER" -> duplicateMessage
                    "FREE_LIMIT_REACHED" -> GymAccessPolicy.FREE_LIMIT_REACHED_MESSAGE_EN
                    "SUBSCRIPTION_EXPIRED" -> GymAccessPolicy.SUBSCRIPTION_EXPIRED_MESSAGE_EN
                    else -> err.message ?: "Failed to save member"
                }
                _snackbarMessage.tryEmit(msg)
            }
            onComplete(res)
        }
    }

    fun renewMembership(
        member: MemberEntity,
        plan: MembershipPlanEntity?,
        startDate: String,
        expiryDate: String,
        feeAmount: String,
        discountAmount: String,
        paymentAmount: String,
        paymentMethod: String,
        notes: String,
        submissionKey: String = UUID.randomUUID().toString(),
        savedMessage: String,
        onComplete: (Result<MemberMembershipEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin
            if (auth == null) {
                val err = Result.failure<MemberMembershipEntity>(IllegalStateException("Not authenticated"))
                _snackbarMessage.tryEmit("Unable to renew: session not ready")
                onComplete(err)
                return@launch
            }
            val res = gymRepo.renewMembership(
                gymId = auth.gymId,
                userId = auth.session.userId,
                member = member,
                plan = plan,
                startDate = startDate,
                expiryDate = expiryDate,
                feeAmount = feeAmount,
                discountAmount = discountAmount,
                paymentAmount = paymentAmount,
                paymentMethod = paymentMethod,
                notes = notes,
                submissionKey = submissionKey
            )
            res.onSuccess {
                _snackbarMessage.tryEmit(savedMessage)
            }.onFailure { err ->
                val msg = when (err.message) {
                    "FREE_LIMIT_REACHED" -> GymAccessPolicy.FREE_LIMIT_REACHED_MESSAGE_EN
                    "SUBSCRIPTION_EXPIRED" -> GymAccessPolicy.SUBSCRIPTION_EXPIRED_MESSAGE_EN
                    else -> err.message ?: "Renewal failed"
                }
                _snackbarMessage.tryEmit(msg)
            }
            onComplete(res)
        }
    }

    fun markMemberAsLeft(
        member: MemberEntity,
        savedMessage: String,
        onComplete: (Result<MemberEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin
            if (auth == null) {
                val err = Result.failure<MemberEntity>(IllegalStateException("Not authenticated"))
                _snackbarMessage.tryEmit("Unable to update member: session not ready")
                onComplete(err)
                return@launch
            }
            val res = gymRepo.markMemberAsLeft(auth.gymId, auth.session.userId, member)
            res.onSuccess {
                _snackbarMessage.tryEmit(savedMessage)
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.message ?: "Failed to update member")
            }
            onComplete(res)
        }
    }

    fun saveMembershipPlan(
        existingId: String?,
        name: String,
        durationDays: Int,
        fee: String,
        description: String,
        savedMessage: String
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            gymRepo.saveMembershipPlan(auth.gymId, auth.session.userId, existingId, name, durationDays, fee, description)
            _snackbarMessage.tryEmit(savedMessage)
        }
    }

    fun recordPayment(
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
        startNewMonthCycleIfNeeded: Boolean = false,
        planForNewCycle: MembershipPlanEntity? = null,
        savedMessage: String,
        onComplete: (Result<MemberPaymentEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin
            if (auth == null) {
                val err = Result.failure<MemberPaymentEntity>(IllegalStateException("Not authenticated"))
                _snackbarMessage.tryEmit("Unable to record payment: session not ready")
                onComplete(err)
                return@launch
            }
            val res = gymRepo.recordPayment(
                gymId = auth.gymId,
                userId = auth.session.userId,
                member = member,
                membershipId = membershipId,
                amount = amount,
                discountAmount = discountAmount,
                transactionType = transactionType,
                paymentMethod = paymentMethod,
                paymentDate = paymentDate,
                description = description,
                notes = notes,
                submissionKey = submissionKey,
                startNewMonthCycleIfNeeded = startNewMonthCycleIfNeeded,
                planForNewCycle = planForNewCycle
            )
            res.onSuccess {
                _snackbarMessage.tryEmit(savedMessage)
            }.onFailure { err ->
                val msg = when (err.message) {
                    "DUPLICATE_MONTHLY_PAYMENT" -> "Fee for this month is already paid."
                    "FREE_LIMIT_REACHED" -> GymAccessPolicy.FREE_LIMIT_REACHED_MESSAGE_EN
                    "SUBSCRIPTION_EXPIRED" -> GymAccessPolicy.SUBSCRIPTION_EXPIRED_MESSAGE_EN
                    else -> err.message ?: "Failed to record payment"
                }
                _snackbarMessage.tryEmit(msg)
            }
            onComplete(res)
        }
    }

    fun saveExpense(
        existingId: String? = null,
        category: String,
        amount: String,
        expenseDate: String,
        description: String,
        receiptNote: String,
        savedMessage: String
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            gymRepo.saveExpense(
                gymId = auth.gymId,
                userId = auth.session.userId,
                existingId = existingId,
                category = category,
                amount = amount,
                expenseDate = expenseDate,
                description = description,
                receiptNote = receiptNote
            )
            _snackbarMessage.tryEmit(savedMessage)
        }
    }

    fun deleteExpense(
        expense: ExpenseEntity,
        deletedMessage: String
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            gymRepo.deleteExpense(auth.gymId, auth.session.userId, expense)
            _snackbarMessage.tryEmit(deletedMessage)
        }
    }

    fun validateInviteCode(code: String, planId: String? = null) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            _validatingInvite.value = true
            when (val res = gymRepo.validateInviteCode(code, auth.gymId, planId)) {
                is ApiResult.Success -> _inviteValidation.value = res.data
                is ApiResult.Error -> _inviteValidation.value = InviteValidationResultDto(valid = false, message = res.message)
            }
            _validatingInvite.value = false
        }
    }

    fun clearInviteValidation() {
        _inviteValidation.value = null
    }

    fun submitBankTransferRequest(
        plan: PlatformPlanEntity,
        payerName: String,
        payerPhone: String,
        receiptUri: Uri,
        appliedInviteCode: String?,
        pricing: SubscriptionPricingBreakdown,
        onComplete: (String) -> Unit
    ) {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            when (val res = gymRepo.submitBankTransferRequest(
                gymId = auth.gymId,
                userId = auth.session.userId,
                plan = plan,
                payerName = payerName,
                payerPhone = payerPhone,
                receiptContentUri = receiptUri,
                appliedInviteCode = appliedInviteCode,
                pricing = pricing
            )) {
                is ApiResult.Success -> {
                    _inviteValidation.value = null
                    val msg = if (res.data.syncStatus == "SYNCED") {
                        "Bank transfer request submitted for Super Admin review"
                    } else {
                        "Saved offline: Pending upload/submission"
                    }
                    onComplete(msg)
                    _snackbarMessage.tryEmit(msg)
                }
                is ApiResult.Error -> {
                    onComplete(res.message)
                    _snackbarMessage.tryEmit(res.message)
                }
            }
        }
    }

    fun updateGymSettings(
        name: String,
        phone: String,
        city: String,
        expiryAlertDays: Int,
        savedMessage: String
    ) {
        viewModelScope.launch {
            val gym = primaryGym.value ?: return@launch
            when (val res = gymRepo.updateGymProfile(gym, name, phone, city, expiryAlertDays)) {
                is ApiResult.Success -> _snackbarMessage.tryEmit(savedMessage)
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun resolveConflict(conflict: SyncConflictEntity, keepLocal: Boolean) {
        viewModelScope.launch {
            gymRepo.resolveMemberConflict(conflict, keepLocal)
            _snackbarMessage.tryEmit("Conflict resolved")
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            val gym = primaryGym.value ?: return@launch
            gymRepo.loadDemoData(gym, auth.session.userId)
            _snackbarMessage.tryEmit("Demo data added")
        }
    }

    fun deleteDemoDataOnly() {
        viewModelScope.launch {
            val auth = authState.value as? AuthNavigationState.AuthenticatedGymAdmin ?: return@launch
            gymRepo.deleteDemoDataOnly(auth.gymId)
            _snackbarMessage.tryEmit("Demo data removed; real records preserved")
        }
    }

    fun signOut(clearLocalCache: Boolean) {
        viewModelScope.launch {
            gymRepo.signOut(clearLocalCache)
            _superAdminState.value = SuperAdminUiState()
            _authState.value = AuthNavigationState.Unauthenticated
        }
    }

    // ---------------------- SUPER ADMIN ACTIONS ----------------------

    fun refreshSuperAdminData() {
        viewModelScope.launch {
            _superAdminState.update { it.copy(isLoading = true, error = null) }
            val ovRes = superRepo.loadOverview()
            if (ovRes is ApiResult.Error) {
                _superAdminState.update { it.copy(isLoading = false, error = ovRes.message) }
                return@launch
            }
            val gymsRes = superRepo.loadAllGyms()
            val accountsRes = superRepo.loadAccounts()
            val reqRes = superRepo.loadAllPaymentRequests()
            val plansRes = superRepo.loadPlatformPlans()
            val codesRes = superRepo.loadInviteCodes()
            val redemptionsRes = superRepo.loadInviteRedemptions()
            val settingsRes = superRepo.loadAppSettings()
            val auditRes = superRepo.loadAuditLogs()

            _superAdminState.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    overview = (ovRes as? ApiResult.Success)?.data ?: it.overview,
                    gyms = (gymsRes as? ApiResult.Success)?.data ?: it.gyms,
                    accounts = (accountsRes as? ApiResult.Success)?.data ?: it.accounts,
                    paymentRequests = (reqRes as? ApiResult.Success)?.data ?: it.paymentRequests,
                    plans = (plansRes as? ApiResult.Success)?.data ?: it.plans,
                    inviteCodes = (codesRes as? ApiResult.Success)?.data ?: it.inviteCodes,
                    redemptions = (redemptionsRes as? ApiResult.Success)?.data ?: it.redemptions,
                    settings = (settingsRes as? ApiResult.Success)?.data ?: it.settings,
                    auditLogs = (auditRes as? ApiResult.Success)?.data ?: it.auditLogs
                )
            }
        }
    }

    fun loadSignedReceiptUrl(storagePath: String) {
        viewModelScope.launch {
            _superAdminState.update { it.copy(isLoadingReceiptUrl = true, activeReceiptSignedUrl = null) }
            when (val res = superRepo.getShortLivedReceiptUrl(storagePath)) {
                is ApiResult.Success -> _superAdminState.update {
                    it.copy(isLoadingReceiptUrl = false, activeReceiptSignedUrl = res.data)
                }
                is ApiResult.Error -> {
                    _superAdminState.update { it.copy(isLoadingReceiptUrl = false) }
                    _snackbarMessage.tryEmit(res.message)
                }
            }
        }
    }

    fun clearSignedReceiptUrl() {
        _superAdminState.update { it.copy(activeReceiptSignedUrl = null) }
    }

    fun reviewPaymentRequest(requestId: String, decision: String, reason: String) {
        viewModelScope.launch {
            when (val res = superRepo.reviewPaymentRequest(requestId, decision, reason)) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Payment request marked $decision")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun setGymStatus(gymId: String, status: String, reason: String) {
        viewModelScope.launch {
            when (val res = superRepo.setGymStatus(gymId, status, reason)) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Account status updated to $status")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun blockAccount(gymId: String, block: Boolean, reason: String) {
        viewModelScope.launch {
            when (val res = superRepo.blockAccount(gymId, block, reason)) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit(if (block) "Account blocked" else "Account unblocked")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun deleteAccount(gymId: String, reason: String) {
        viewModelScope.launch {
            when (val res = superRepo.deleteAccount(gymId, reason)) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Account deleted")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun upsertPlatformPlan(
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
    ) {
        viewModelScope.launch {
            when (val res = superRepo.upsertPlatformPlan(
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
            )) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Plan saved")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun upsertInviteCode(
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
    ) {
        viewModelScope.launch {
            when (val res = superRepo.upsertInviteCode(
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
            )) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Invitation code saved")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }

    fun updateAppSettings(
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String,
        instructions: String,
        supportContact: String,
        defaultLang: String,
        expiryAlertDays: Int
    ) {
        viewModelScope.launch {
            when (val res = superRepo.updateAppSettings(
                bankName = bankName,
                accountTitle = accountTitle,
                accountNumber = accountNumber,
                iban = iban,
                branchName = branchName,
                instructions = instructions,
                supportContact = supportContact,
                defaultLang = defaultLang,
                expiryAlertDays = expiryAlertDays
            )) {
                is ApiResult.Success -> {
                    _snackbarMessage.tryEmit("Platform & bank settings updated")
                    refreshSuperAdminData()
                }
                is ApiResult.Error -> _snackbarMessage.tryEmit(res.message)
            }
        }
    }
}
