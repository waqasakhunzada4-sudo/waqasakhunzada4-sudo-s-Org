package com.example

import android.content.Context
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.localization.*
import com.example.ui.components.BrandLogoMark
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.components.StatusPill
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.AuthNavigationState
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

private data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private const val NAV_ANIM_DURATION_MS = 175

private fun areAnimationsEnabled(context: Context): Boolean {
    return try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    } catch (_: Exception) {
        true
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val language by vm.language.collectAsStateWithLifecycle()
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val authState by vm.authState.collectAsStateWithLifecycle()
            val authBusy by vm.authBusy.collectAsStateWithLifecycle()
            val syncState by vm.syncState.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        vm.onAppForeground()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val strings = if (language == AppLanguage.URDU) UrduStrings else EnglishStrings
            val layoutDirection = if (language == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                vm.snackbarMessage.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            var showLaunchSplash by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                delay(450L)
                showLaunchSplash = false
            }

            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalLayoutDirection provides layoutDirection
            ) {
                GymSalesTrackerTheme(
                    themeMode = themeMode,
                    isUrdu = language == AppLanguage.URDU
                ) {
                    val c = AppTheme.colors
                    if (showLaunchSplash || authState is AuthNavigationState.Loading) {
                        BrandedSplashScreen()
                    } else when (val auth = authState) {
                        AuthNavigationState.Loading -> BrandedSplashScreen()

                        AuthNavigationState.Unauthenticated -> {
                            Scaffold(
                                containerColor = c.background,
                                snackbarHost = { SnackbarHost(snackbarHostState) }
                            ) { inner ->
                                Box(Modifier.padding(inner)) {
                                    AuthScreen(
                                        isBusy = authBusy,
                                        currentLanguage = language,
                                        onLanguageChange = vm::setLanguage,
                                        onSignIn = vm::signIn,
                                        onSignUp = vm::signUp
                                    )
                                }
                            }
                        }

                        is AuthNavigationState.NeedsGymSetup -> {
                            Scaffold(
                                containerColor = c.background,
                                snackbarHost = { SnackbarHost(snackbarHostState) }
                            ) { inner ->
                                Box(Modifier.padding(inner)) {
                                    GymSetupScreen(
                                        isBusy = authBusy,
                                        currentLanguage = language,
                                        onLanguageChange = vm::setLanguage,
                                        onSubmitGym = vm::setupGym,
                                        onSignOut = { vm.signOut(clearLocalCache = true) }
                                    )
                                }
                            }
                        }

                        is AuthNavigationState.AuthenticatedGymAdmin -> {
                            GymAdminShell(
                                vm = vm,
                                userEmail = auth.session.email,
                                language = language,
                                themeMode = themeMode,
                                snackbarHostState = snackbarHostState
                            )
                        }

                        is AuthNavigationState.AuthenticatedSuperAdmin -> {
                            SuperAdminShell(
                                vm = vm,
                                language = language,
                                themeMode = themeMode,
                                isOnline = syncState.isOnline,
                                snackbarHostState = snackbarHostState
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBottomNavStrip(
    tabs: List<NavTabItem>,
    currentRoute: String,
    onSelect: (String) -> Unit
) {
    val c = AppTheme.colors
    val isMono = c.mode == AppThemeMode.BLACK_AND_WHITE
    val selectedBg = if (isMono) c.primary else c.primaryContainer
    val selectedFg = if (isMono) c.onPrimary else c.onPrimaryContainer

    Surface(
        color = c.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            HorizontalDivider(color = c.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) selectedBg else Color.Transparent)
                            .clickable { onSelect(tab.route) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("nav_${tab.route}")
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) selectedFg else c.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) selectedFg else c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun appNavRailItemColors(): NavigationRailItemColors {
    val c = AppTheme.colors
    val isMono = c.mode == AppThemeMode.BLACK_AND_WHITE
    return NavigationRailItemDefaults.colors(
        selectedIconColor = if (isMono) c.onPrimary else c.onPrimaryContainer,
        selectedTextColor = c.textPrimary,
        indicatorColor = if (isMono) c.primary else c.primaryContainer,
        unselectedIconColor = c.textSecondary,
        unselectedTextColor = c.textSecondary
    )
}

@Composable
private fun BrandedSplashScreen() {
    val c = AppTheme.colors
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BrandLogoMark(
                size = 148.dp,
                cornerRadius = 32.dp,
                modifier = Modifier.testTag("splash_brand_logo")
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = c.primary,
                strokeWidth = 2.5.dp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GymAdminShell(
    vm: MainViewModel,
    userEmail: String,
    language: AppLanguage,
    themeMode: AppThemeMode,
    snackbarHostState: SnackbarHostState
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val context = LocalContext.current
    val animEnabled = remember(context) { areAnimationsEnabled(context) }
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "dashboard"

    val primaryGym by vm.primaryGym.collectAsStateWithLifecycle()
    val dashboardState by vm.dashboardState.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val demoMode by vm.demoMode.collectAsStateWithLifecycle()
    val conflicts by vm.conflicts.collectAsStateWithLifecycle()
    val dateFilter by vm.dateFilter.collectAsStateWithLifecycle()
    val customStartIso by vm.customStartIso.collectAsStateWithLifecycle()
    val customEndIso by vm.customEndIso.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val memberSummaries by vm.memberSummaries.collectAsStateWithLifecycle()
    val memberCounters by vm.memberCounters.collectAsStateWithLifecycle()
    val memberMemberships by vm.memberMemberships.collectAsStateWithLifecycle()
    val feesMetrics by vm.feesMetrics.collectAsStateWithLifecycle()
    val plans by vm.membershipPlans.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val publicPlans by vm.publicPlans.collectAsStateWithLifecycle()
    val appSettings by vm.appSettings.collectAsStateWithLifecycle()
    val subRequests by vm.subscriptionRequests.collectAsStateWithLifecycle()
    val inviteValidation by vm.inviteValidation.collectAsStateWithLifecycle()
    val validatingInvite by vm.validatingInvite.collectAsStateWithLifecycle()
    val gymAccessState by vm.gymAccessState.collectAsStateWithLifecycle()

    LaunchedEffect(primaryGym?.isBlocked) {
        if (primaryGym?.isBlocked == true) {
            vm.signOut(clearLocalCache = false)
        }
    }

    var selectedProfileMemberId by remember { mutableStateOf<String?>(null) }
    var editingMemberFromProfile by remember { mutableStateOf<com.example.data.local.MemberEntity?>(null) }
    var renewTarget by remember { mutableStateOf<Pair<com.example.data.local.MemberEntity, com.example.domain.MemberFinancialSummary>?>(null) }
    var collectFeeTarget by remember { mutableStateOf<Triple<com.example.data.local.MemberEntity, com.example.domain.MemberFinancialSummary, String?>?>(null) }
    var feeExpenseSubTab by remember { mutableStateOf(FeeExpenseSubTab.FEE) }

    val tabs = listOf(
        NavTabItem("dashboard", strings.navDashboard, Icons.Filled.Dashboard),
        NavTabItem("members", strings.navMembers, Icons.Filled.Groups),
        NavTabItem("fee_expense", strings.navFeeExpense, Icons.Filled.Payments),
        NavTabItem("subscription", strings.navSubscription, Icons.Filled.WorkspacePremium),
        NavTabItem("settings", strings.navSettings, Icons.Filled.Settings)
    )

    val navigateTo: (String) -> Unit = { route ->
        selectedProfileMemberId = null
        navController.navigate(route) {
            popUpTo("dashboard") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val slideSpecInt = remember(animEnabled) {
        if (animEnabled) tween<IntOffset>(NAV_ANIM_DURATION_MS, easing = FastOutSlowInEasing) else tween(0)
    }
    val fadeSpecFloat = remember(animEnabled) {
        if (animEnabled) tween<Float>(NAV_ANIM_DURATION_MS, easing = FastOutSlowInEasing) else tween(0)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        Scaffold(
            containerColor = c.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surface),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BrandLogoMark(
                                    size = 38.dp,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.testTag("header_brand_logo")
                                )
                                Column {
                                    Text(
                                        text = strings.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = primaryGym?.name ?: strings.roleGymAdmin,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.primaryGlow,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            LanguageSelectorPill(
                                currentLanguage = language,
                                onSelect = vm::setLanguage,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    )
                    HorizontalDivider(color = c.divider)
                }
            },
            bottomBar = {
                if (!useRail && selectedProfileMemberId == null) {
                    CompactBottomNavStrip(
                        tabs = tabs,
                        currentRoute = currentRoute,
                        onSelect = navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail && selectedProfileMemberId == null) {
                    NavigationRail(
                        containerColor = c.surface,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        header = {
                            BrandLogoMark(
                                size = 44.dp,
                                cornerRadius = 12.dp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    ) {
                        val railColors = appNavRailItemColors()
                        tabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTo(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = railColors
                            )
                        }
                    }
                    VerticalDivider(color = c.divider)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = selectedProfileMemberId,
                        transitionSpec = {
                            (fadeIn(fadeSpecFloat) + slideInHorizontally(slideSpecInt) { it / 6 })
                                .togetherWith(fadeOut(fadeSpecFloat) + slideOutHorizontally(slideSpecInt) { -it / 10 })
                        },
                        label = "member_profile_transition"
                    ) { activeProfileId ->
                        if (activeProfileId != null) {
                            val profileBundle by remember(activeProfileId) {
                                vm.observeMemberProfile(activeProfileId)
                            }.collectAsStateWithLifecycle(initialValue = null)

                            MemberProfileScreen(
                                bundle = profileBundle,
                                gymAccessState = gymAccessState,
                                onNavigateSubscription = { navigateTo("subscription") },
                                onBack = { selectedProfileMemberId = null },
                                onCollectFee = { m, summary, mshipId ->
                                    collectFeeTarget = Triple(m, summary, mshipId)
                                },
                                onRenew = { m, summary ->
                                    renewTarget = m to summary
                                },
                                onMarkAsLeft = { m ->
                                    vm.markMemberAsLeft(m, savedMessage = strings.memberLeftSaved)
                                },
                                onEdit = { m ->
                                    editingMemberFromProfile = m
                                }
                            )
                        } else {
                            NavHost(
                                navController = navController,
                                startDestination = "dashboard",
                                enterTransition = {
                                    fadeIn(fadeSpecFloat) + slideInHorizontally(slideSpecInt) { it / 10 }
                                },
                                exitTransition = {
                                    fadeOut(fadeSpecFloat) + slideOutHorizontally(slideSpecInt) { -it / 14 }
                                },
                                popEnterTransition = {
                                    fadeIn(fadeSpecFloat) + slideInHorizontally(slideSpecInt) { -it / 10 }
                                },
                                popExitTransition = {
                                    fadeOut(fadeSpecFloat) + slideOutHorizontally(slideSpecInt) { it / 14 }
                                }
                            ) {
                                composable("dashboard") {
                                    AdminDashboardScreen(
                                        gym = primaryGym,
                                        gymAccessState = gymAccessState,
                                        dashboardState = dashboardState,
                                        syncState = syncState,
                                        demoMode = demoMode,
                                        conflicts = conflicts,
                                        memberSummaries = memberSummaries,
                                        recentPayments = payments,
                                        dateFilter = dateFilter,
                                        customStartIso = customStartIso,
                                        customEndIso = customEndIso,
                                        onFilterSelected = vm::setDashboardFilter,
                                        onRefresh = vm::refreshDashboardAndSync,
                                        onNavigateMembers = { navigateTo("members") },
                                        onNavigateFees = {
                                            feeExpenseSubTab = FeeExpenseSubTab.FEE
                                            navigateTo("fee_expense")
                                        },
                                        onNavigateExpenses = {
                                            feeExpenseSubTab = FeeExpenseSubTab.EXPENSES
                                            navigateTo("fee_expense")
                                        },
                                        onNavigateSubscription = { navigateTo("subscription") },
                                        onOpenMemberProfile = { memberId -> selectedProfileMemberId = memberId },
                                        onResolveConflict = vm::resolveConflict
                                    )
                                }
                                composable("members") {
                                    MembersScreen(
                                        summaries = memberSummaries,
                                        counters = memberCounters,
                                        plans = plans,
                                        gymAccessState = gymAccessState,
                                        onNavigateSubscription = { navigateTo("subscription") },
                                        onCheckDuplicatePhone = vm::findDuplicatePhone,
                                        onSaveMember = { id, name, phone, email, gender, join, emerg, notes, plan, start, expiry, fee, disc, admFee, admRec, initPay, method, payNotes, photoUri, existingPhoto, dupOverride, status, archived, done ->
                                            vm.saveMember(
                                                existingId = id,
                                                fullName = name,
                                                phone = phone,
                                                email = email,
                                                gender = gender,
                                                joinDate = join,
                                                emergencyContact = emerg,
                                                notes = notes,
                                                plan = plan,
                                                startDate = start,
                                                expiryDate = expiry,
                                                feeAmount = fee,
                                                discountAmount = disc,
                                                admissionFee = admFee,
                                                admissionFeeReceived = admRec,
                                                initialPaymentAmount = initPay,
                                                paymentMethod = method,
                                                paymentNotes = payNotes,
                                                photoSourceUri = photoUri,
                                                existingPhotoUri = existingPhoto,
                                                allowDuplicatePhoneOverride = dupOverride,
                                                status = status,
                                                isArchived = archived,
                                                savedMessage = strings.savedLocallyPendingSync,
                                                duplicateMessage = strings.duplicatePhoneWarning,
                                                onComplete = { res -> done(res.isSuccess) }
                                            )
                                        },
                                        onOpenMemberProfile = { memberId -> selectedProfileMemberId = memberId }
                                    )
                                }
                                composable("fee_expense") {
                                    FeeAndExpenseScreen(
                                        selectedTab = feeExpenseSubTab,
                                        onSelectTab = { feeExpenseSubTab = it },
                                        memberSummaries = memberSummaries,
                                        memberships = memberMemberships,
                                        feesMetrics = feesMetrics,
                                        payments = payments,
                                        expenses = expenses,
                                        plans = plans,
                                        gymAccessState = gymAccessState,
                                        onNavigateSubscription = { navigateTo("subscription") },
                                        onRecordPayment = { m, membershipId, amt, disc, type, method, payDate, desc, notes, subKey, startNewCycle, planForCycle, done ->
                                            vm.recordPayment(
                                                member = m,
                                                membershipId = membershipId,
                                                amount = amt,
                                                discountAmount = disc,
                                                transactionType = type,
                                                paymentMethod = method,
                                                paymentDate = payDate,
                                                description = desc,
                                                notes = notes,
                                                submissionKey = subKey,
                                                startNewMonthCycleIfNeeded = startNewCycle,
                                                planForNewCycle = planForCycle,
                                                savedMessage = strings.savedLocallyPendingSync,
                                                onComplete = { res -> done(res.isSuccess) }
                                            )
                                        },
                                        onSaveExpense = { existingId, cat, amt, date, desc, note ->
                                            vm.saveExpense(existingId, cat, amt, date, desc, note, strings.savedLocallyPendingSync)
                                        },
                                        onDeleteExpense = { exp ->
                                            vm.deleteExpense(exp, strings.expenseDeleted)
                                        },
                                        onSavePlan = { id, name, days, fee, desc ->
                                            vm.saveMembershipPlan(id, name, days, fee, desc, strings.savedLocallyPendingSync)
                                        },
                                        onOpenMemberProfile = { memberId -> selectedProfileMemberId = memberId }
                                    )
                                }
                                composable("subscription") {
                                    SubscriptionScreen(
                                        gym = primaryGym,
                                        totalRegisteredMembers = members.size,
                                        gymAccessState = gymAccessState,
                                        publicPlans = publicPlans,
                                        appSettings = appSettings,
                                        requests = subRequests,
                                        inviteValidation = inviteValidation,
                                        validatingInvite = validatingInvite,
                                        isOnline = syncState.isOnline,
                                        onApplyInviteCode = vm::validateInviteCode,
                                        onClearInviteCode = vm::clearInviteValidation,
                                        onSubmitBankTransfer = vm::submitBankTransferRequest
                                    )
                                }
                                composable("settings") {
                                    AdminSettingsScreen(
                                        gym = primaryGym,
                                        userEmail = userEmail,
                                        currentLanguage = language,
                                        currentTheme = themeMode,
                                        syncState = syncState,
                                        demoMode = demoMode,
                                        conflicts = conflicts,
                                        onLanguageChange = vm::setLanguage,
                                        onThemeChange = vm::setThemeMode,
                                        onSyncNow = vm::refreshDashboardAndSync,
                                        onSaveGymSettings = { name, phone, city, alertDays ->
                                            vm.updateGymSettings(name, phone, city, alertDays, strings.savedLocallyPendingSync)
                                        },
                                        onLoadDemoData = vm::loadDemoData,
                                        onDeleteDemoDataOnly = vm::deleteDemoDataOnly,
                                        onResolveConflict = vm::resolveConflict,
                                        onSignOut = vm::signOut
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingMemberFromProfile?.let { m ->
        MemberFormDialog(
            existing = m,
            plans = plans,
            onCheckDuplicatePhone = vm::findDuplicatePhone,
            onDismiss = { editingMemberFromProfile = null },
            onSubmit = { name, phone, email, gender, join, emerg, notes, plan, start, expiry, fee, disc, admFee, admRec, initPay, method, payNotes, photoUri, existingPhoto, dupOverride, status, archived, done ->
                vm.saveMember(
                    existingId = m.id,
                    fullName = name,
                    phone = phone,
                    email = email,
                    gender = gender,
                    joinDate = join,
                    emergencyContact = emerg,
                    notes = notes,
                    plan = plan,
                    startDate = start,
                    expiryDate = expiry,
                    feeAmount = fee,
                    discountAmount = disc,
                    admissionFee = admFee,
                    admissionFeeReceived = admRec,
                    initialPaymentAmount = initPay,
                    paymentMethod = method,
                    paymentNotes = payNotes,
                    photoSourceUri = photoUri,
                    existingPhotoUri = existingPhoto,
                    allowDuplicatePhoneOverride = dupOverride,
                    status = status,
                    isArchived = archived,
                    savedMessage = strings.savedLocallyPendingSync,
                    duplicateMessage = strings.duplicatePhoneWarning,
                    onComplete = { res -> done(res.isSuccess) }
                )
            }
        )
    }

    renewTarget?.let { (m, summary) ->
        RenewMembershipDialog(
            member = m,
            summary = summary,
            plans = plans,
            gymAccessState = gymAccessState,
            onNavigateSubscription = { navigateTo("subscription") },
            onDismiss = { renewTarget = null },
            onConfirmRenew = { plan, start, expiry, fee, disc, payAmt, method, notes, subKey, done ->
                vm.renewMembership(
                    member = m,
                    plan = plan,
                    startDate = start,
                    expiryDate = expiry,
                    feeAmount = fee,
                    discountAmount = disc,
                    paymentAmount = payAmt,
                    paymentMethod = method,
                    notes = notes,
                    submissionKey = subKey,
                    savedMessage = strings.renewalSaved,
                    onComplete = { res -> done(res.isSuccess) }
                )
            }
        )
    }

    collectFeeTarget?.let { (m, _, preMembershipId) ->
        RecordPaymentDialog(
            summaries = memberSummaries,
            memberships = memberMemberships,
            plans = plans,
            gymAccessState = gymAccessState,
            preselectedMemberId = m.id,
            preselectedMembershipId = preMembershipId,
            onNavigateSubscription = { navigateTo("subscription") },
            onDismiss = { collectFeeTarget = null },
            onSubmit = { member, mshipId, amt, disc, type, method, payDate, desc, notes, subKey, startNewCycle, planForCycle, done ->
                vm.recordPayment(
                    member = member,
                    membershipId = mshipId,
                    amount = amt,
                    discountAmount = disc,
                    transactionType = type,
                    paymentMethod = method,
                    paymentDate = payDate,
                    description = desc,
                    notes = notes,
                    submissionKey = subKey,
                    startNewMonthCycleIfNeeded = startNewCycle,
                    planForNewCycle = planForCycle,
                    savedMessage = strings.savedLocallyPendingSync,
                    onComplete = { res -> done(res.isSuccess) }
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuperAdminShell(
    vm: MainViewModel,
    language: AppLanguage,
    themeMode: AppThemeMode,
    isOnline: Boolean,
    snackbarHostState: SnackbarHostState
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val context = LocalContext.current
    val animEnabled = remember(context) { areAnimationsEnabled(context) }
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "sa_overview"
    val saState by vm.superAdminState.collectAsStateWithLifecycle()

    val tabs = listOf(
        NavTabItem("sa_overview", strings.navOverview, Icons.Filled.Dashboard),
        NavTabItem("sa_gyms", strings.navGyms, Icons.Filled.Store),
        NavTabItem("sa_payments", strings.navPayRequests, Icons.Filled.VerifiedUser),
        NavTabItem("sa_plans_invites", strings.navPlansInvites, Icons.Filled.ConfirmationNumber),
        NavTabItem("sa_settings", strings.navPlatformSettings, Icons.Filled.AdminPanelSettings)
    )

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo("sa_overview") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val slideSpecInt = remember(animEnabled) {
        if (animEnabled) tween<IntOffset>(NAV_ANIM_DURATION_MS, easing = FastOutSlowInEasing) else tween(0)
    }
    val fadeSpecFloat = remember(animEnabled) {
        if (animEnabled) tween<Float>(NAV_ANIM_DURATION_MS, easing = FastOutSlowInEasing) else tween(0)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        Scaffold(
            containerColor = c.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surface),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BrandLogoMark(
                                    size = 36.dp,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.testTag("super_admin_header_logo")
                                )
                                Column {
                                    Text(
                                        text = strings.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    StatusPill(strings.roleSuperAdmin, c.primaryGlow, c.primaryContainer)
                                }
                            }
                        },
                        actions = {
                            LanguageSelectorPill(
                                currentLanguage = language,
                                onSelect = vm::setLanguage,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    )
                    HorizontalDivider(color = c.divider)
                }
            },
            bottomBar = {
                if (!useRail) {
                    CompactBottomNavStrip(
                        tabs = tabs,
                        currentRoute = currentRoute,
                        onSelect = navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = c.surface,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        header = {
                            BrandLogoMark(
                                size = 44.dp,
                                cornerRadius = 12.dp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    ) {
                        val railColors = appNavRailItemColors()
                        tabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTo(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = railColors
                            )
                        }
                    }
                    VerticalDivider(color = c.divider)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = "sa_overview",
                        enterTransition = {
                            fadeIn(fadeSpecFloat) + slideInHorizontally(slideSpecInt) { it / 10 }
                        },
                        exitTransition = {
                            fadeOut(fadeSpecFloat) + slideOutHorizontally(slideSpecInt) { -it / 14 }
                        },
                        popEnterTransition = {
                            fadeIn(fadeSpecFloat) + slideInHorizontally(slideSpecInt) { -it / 10 }
                        },
                        popExitTransition = {
                            fadeOut(fadeSpecFloat) + slideOutHorizontally(slideSpecInt) { it / 14 }
                        }
                    ) {
                        composable("sa_overview") {
                            SuperAdminOverviewScreen(saState, isOnline, vm::refreshSuperAdminData)
                        }
                        composable("sa_gyms") {
                            SuperAdminGymsScreen(
                                state = saState,
                                isOnline = isOnline,
                                onSetStatus = vm::setGymStatus,
                                onBlockAccount = vm::blockAccount,
                                onDeleteAccount = vm::deleteAccount,
                                onViewReceipt = vm::loadSignedReceiptUrl,
                                onClearReceipt = vm::clearSignedReceiptUrl,
                                onReviewRequest = vm::reviewPaymentRequest
                            )
                        }
                        composable("sa_payments") {
                            SuperAdminPaymentsScreen(
                                state = saState,
                                isOnline = isOnline,
                                onViewReceipt = vm::loadSignedReceiptUrl,
                                onClearReceipt = vm::clearSignedReceiptUrl,
                                onReviewRequest = vm::reviewPaymentRequest
                            )
                        }
                        composable("sa_plans_invites") {
                            SuperAdminPlansAndInvitesScreen(
                                state = saState,
                                isOnline = isOnline,
                                onSavePlan = vm::upsertPlatformPlan,
                                onSaveInviteCode = vm::upsertInviteCode
                            )
                        }
                        composable("sa_settings") {
                            SuperAdminSettingsAndAuditScreen(
                                state = saState,
                                currentLanguage = language,
                                currentTheme = themeMode,
                                isOnline = isOnline,
                                onLanguageChange = vm::setLanguage,
                                onThemeChange = vm::setThemeMode,
                                onSaveBankSettings = vm::updateAppSettings,
                                onSignOut = { vm.signOut(clearLocalCache = true) }
                            )
                        }
                    }
                }
            }
        }
    }
}
