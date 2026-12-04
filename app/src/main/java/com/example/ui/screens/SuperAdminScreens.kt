package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.*
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.SuperAdminUiState
import com.example.util.MoneyUtil

private enum class AccountFilter { ALL, ACTIVE, PAUSED, BLOCKED, EXPIRED }

@Composable
fun SuperAdminOverviewScreen(
    state: SuperAdminUiState,
    isOnline: Boolean,
    onRefresh: () -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val ov = state.overview

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isOnline) {
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = c.warningContainer, border = BorderStroke(1.dp, c.warning)) {
                    Text(strings.offlinePrivilegedBlocked, color = c.warning, modifier = Modifier.padding(12.dp))
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.platformOverview, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                IconButton(onClick = onRefresh, enabled = isOnline, modifier = Modifier.minimumInteractiveComponentSize()) {
                    if (state.isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Refresh, contentDescription = strings.refresh, tint = c.primaryGlow)
                }
            }
        }
        if (state.error != null) {
            item { Text(state.error, color = c.error, style = MaterialTheme.typography.bodySmall) }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShinyStatCard(strings.totalGyms, (ov?.totalGyms ?: 0).toString(), Icons.Filled.Store, c.primaryGlow, modifier = Modifier.weight(1f))
                    ShinyStatCard(strings.activePaidGyms, (ov?.activePaidGyms ?: 0).toString(), Icons.Filled.Verified, c.success, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShinyStatCard(strings.pendingRequests, (ov?.pendingPaymentRequests ?: 0).toString(), Icons.Filled.PendingActions, c.warning, modifier = Modifier.weight(1f))
                    ShinyStatCard(strings.expiredSubscriptions, (ov?.expiredSubscriptions ?: 0).toString(), Icons.Filled.EventBusy, c.error, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShinyStatCard(strings.pausedAccounts, (ov?.pausedAccounts ?: 0).toString(), Icons.Filled.PauseCircle, c.warning, modifier = Modifier.weight(1f))
                    ShinyStatCard(strings.blockedAccounts, (ov?.blockedAccounts ?: 0).toString(), Icons.Filled.Block, c.error, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShinyStatCard(
                        strings.monthlyRevenueLabel,
                        MoneyUtil.formatRs(ov?.monthlyRevenue ?: "0.00"),
                        Icons.Filled.TrendingUp,
                        c.success,
                        isMonospaceValue = true,
                        modifier = Modifier.weight(1f)
                    )
                    ShinyStatCard(
                        strings.annualRevenueLabel,
                        MoneyUtil.formatRs(ov?.annualRevenue ?: "0.00"),
                        Icons.Filled.AccountBalance,
                        c.primaryGlow,
                        isMonospaceValue = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShinyStatCard(strings.trialGyms, (ov?.trialGyms ?: 0).toString(), Icons.Filled.HourglassBottom, c.info, modifier = Modifier.weight(1f))
                    ShinyStatCard(strings.totalMembersPlatform, (ov?.totalMembersAggregate ?: 0).toString(), Icons.Filled.Groups, c.primary, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun SuperAdminGymsScreen(
    state: SuperAdminUiState,
    isOnline: Boolean,
    onSetStatus: (gymId: String, status: String, reason: String) -> Unit,
    onBlockAccount: (gymId: String, block: Boolean, reason: String) -> Unit,
    onDeleteAccount: (gymId: String, reason: String) -> Unit,
    onViewReceipt: (String) -> Unit,
    onClearReceipt: () -> Unit,
    onReviewRequest: (requestId: String, decision: String, reason: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AccountFilter.ALL) }

    var actionTarget by remember { mutableStateOf<Pair<SuperAdminAccountDto, String>?>(null) }
    var reasonInput by remember { mutableStateOf("") }
    var historyAccount by remember { mutableStateOf<SuperAdminAccountDto?>(null) }
    var deleteTarget by remember { mutableStateOf<SuperAdminAccountDto?>(null) }
    var deleteReason by remember { mutableStateOf("") }

    val accountList = remember(state.accounts, state.gyms) {
        if (state.accounts.isNotEmpty()) state.accounts
        else state.gyms.map { g ->
            SuperAdminAccountDto(
                gymId = g.id,
                ownerId = g.ownerId,
                userName = g.name,
                phone = g.phone,
                gymName = g.name,
                city = g.city,
                registrationDate = g.updatedAt.take(10),
                selectedPlanName = g.lockedPlanName ?: "-",
                appliedInviteCode = g.lockedInviteCode,
                subscriptionStatus = g.subscriptionStatus,
                billingCycle = g.subscriptionBillingCycle,
                expiryDate = g.subscriptionExpiresAt,
                isBlocked = g.isBlocked,
                blockedReason = g.blockedReason,
                hasCompletedFirstPayment = g.hasCompletedFirstPayment,
                lockedMonthlyFee = g.lockedMonthlyFeeAmount,
                lockedAnnualAmount = g.lockedAnnualAmount
            )
        }
    }

    val filtered = remember(accountList, query, filter) {
        val q = query.trim().lowercase()
        accountList.filter { acc ->
            val matchesQuery = q.isEmpty() ||
                acc.userName.lowercase().contains(q) ||
                acc.email.lowercase().contains(q) ||
                acc.gymName.lowercase().contains(q) ||
                acc.phone.lowercase().contains(q) ||
                acc.city.lowercase().contains(q)
            val matchesFilter = when (filter) {
                AccountFilter.ALL -> true
                AccountFilter.ACTIVE -> acc.subscriptionStatus == "active" && !acc.isBlocked
                AccountFilter.PAUSED -> acc.subscriptionStatus == "paused" || acc.subscriptionStatus == "suspended"
                AccountFilter.BLOCKED -> acc.isBlocked
                AccountFilter.EXPIRED -> acc.subscriptionStatus == "expired"
            }
            matchesQuery && matchesFilter
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(strings.searchMembersHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chips = listOf(
                AccountFilter.ALL to strings.filterAll,
                AccountFilter.ACTIVE to strings.filterActive,
                AccountFilter.PAUSED to strings.pauseAccount,
                AccountFilter.BLOCKED to strings.blockAccount,
                AccountFilter.EXPIRED to strings.filterExpired
            )
            items(chips) { (item, label) ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(label) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(filtered, key = { it.gymId }) { acc ->
                val isPaused = acc.subscriptionStatus == "paused" || acc.subscriptionStatus == "suspended"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, if (acc.isBlocked) c.error else c.border)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.userName.ifBlank { acc.gymName }, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                Text("${acc.gymName} • ${acc.city.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (acc.isBlocked) {
                                    StatusPill(strings.accountBlockedLabel, c.error, c.errorContainer)
                                }
                                StatusPill(
                                    acc.subscriptionStatus.uppercase(),
                                    if (isPaused || acc.subscriptionStatus == "expired") c.error else c.success,
                                    if (isPaused || acc.subscriptionStatus == "expired") c.errorContainer else c.successContainer
                                )
                            }
                        }

                        HorizontalDivider(color = c.divider)
                        AccountMetaRow(strings.emailLabel, acc.email.ifBlank { "-" })
                        AccountMetaRow(strings.registrationDateLabel, acc.registrationDate.take(10).ifBlank { "-" })
                        AccountMetaRow(strings.selectedPlanLabel, "${acc.selectedPlanName.ifBlank { "-" }} (${acc.billingCycle})")
                        if (!acc.appliedInviteCode.isNullOrBlank()) {
                            AccountMetaRow(strings.appliedCodeLabel, acc.appliedInviteCode)
                        }
                        AccountMetaRow(strings.paymentStatusLabel, acc.latestPaymentStatus.uppercase())
                        AccountMetaRow(strings.expiryDate, acc.expiryDate?.take(10) ?: "-")

                        if (!acc.blockedReason.isNullOrBlank()) {
                            Text(acc.blockedReason, style = MaterialTheme.typography.bodySmall, color = c.error)
                        }

                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                OutlinedButton(
                                    onClick = { historyAccount = acc },
                                    colors = secondaryButtonColors(),
                                    border = secondaryButtonBorder()
                                ) { Text(strings.viewPaymentHistory) }
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        actionTarget = acc to (if (isPaused) "active" else "paused")
                                        reasonInput = ""
                                    },
                                    enabled = isOnline,
                                    colors = secondaryButtonColors(),
                                    border = secondaryButtonBorder()
                                ) { Text(if (isPaused) strings.resumeAccount else strings.pauseAccount) }
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        actionTarget = acc to (if (acc.isBlocked) "unblock" else "block")
                                        reasonInput = ""
                                    },
                                    enabled = isOnline,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = c.secondaryButtonBg,
                                        contentColor = if (acc.isBlocked) c.success else c.error
                                    ),
                                    border = secondaryButtonBorder()
                                ) { Text(if (acc.isBlocked) strings.unblockAccount else strings.blockAccount) }
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        deleteTarget = acc
                                        deleteReason = ""
                                    },
                                    enabled = isOnline,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = c.secondaryButtonBg,
                                        contentColor = c.error
                                    ),
                                    border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.secondaryButtonBorder else c.error.copy(alpha = 0.6f))
                                ) { Text(strings.delete) }
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { (acc, action) ->
        val label = when (action) {
            "active" -> strings.resumeAccount
            "paused" -> strings.pauseAccount
            "block" -> strings.blockAccount
            else -> strings.unblockAccount
        }
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            containerColor = c.elevatedCard,
            title = { Text("$label: ${acc.gymName}", color = c.textPrimary) },
            text = {
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    label = { Text(strings.decisionReason) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    when (action) {
                        "block" -> onBlockAccount(acc.gymId, true, reasonInput)
                        "unblock" -> onBlockAccount(acc.gymId, false, reasonInput)
                        else -> onSetStatus(acc.gymId, action, reasonInput)
                    }
                    actionTarget = null
                }) { Text(strings.confirm) }
            },
            dismissButton = { TextButton(onClick = { actionTarget = null }) { Text(strings.cancel) } }
        )
    }

    deleteTarget?.let { acc ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = c.elevatedCard,
            title = { Text("${strings.deleteAccount}: ${acc.gymName}", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.deleteAccountConfirm, color = c.textSecondary)
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text(strings.decisionReason) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAccount(acc.gymId, deleteReason)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onPrimary)
                ) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(strings.cancel) } }
        )
    }

    historyAccount?.let { acc ->
        val reqs = remember(state.paymentRequests, acc.gymId) {
            state.paymentRequests.filter { it.gymId == acc.gymId }
        }
        AlertDialog(
            onDismissRequest = { historyAccount = null },
            containerColor = c.elevatedCard,
            title = { Text("${strings.viewPaymentHistory}: ${acc.gymName}", color = c.textPrimary) },
            text = {
                if (reqs.isEmpty()) {
                    Text(strings.noPaymentsYet, color = c.textSecondary)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        reqs.forEach { req ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.card,
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(MoneyUtil.formatRs(req.expectedAmount), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = c.textPrimary)
                                        StatusPill(req.status.uppercase(), c.primaryGlow, c.primaryContainer)
                                    }
                                    Text("${req.billingCycle.uppercase()} • ${req.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                    Text("${req.payerName} • ${req.payerPhone}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                                    if (!req.appliedInviteCode.isNullOrBlank()) {
                                        Text("Code: ${req.appliedInviteCode}", style = MaterialTheme.typography.labelSmall, color = c.info)
                                    }
                                    if (!req.receiptStoragePath.isNullOrBlank()) {
                                        TextButton(onClick = { onViewReceipt(req.receiptStoragePath) }) {
                                            Text(strings.viewReceipt)
                                        }
                                    }
                                    if (req.status == "pending" || req.status == "resubmission_required") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { onReviewRequest(req.id, "approved", "Verified") }) {
                                                Text(strings.approve)
                                            }
                                            OutlinedButton(onClick = { onReviewRequest(req.id, "rejected", "Rejected") }) {
                                                Text(strings.reject)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyAccount = null }) { Text(strings.close) } }
        )
    }

    if (state.isLoadingReceiptUrl || state.activeReceiptSignedUrl != null) {
        AlertDialog(
            onDismissRequest = onClearReceipt,
            containerColor = c.elevatedCard,
            title = { Text(strings.viewReceipt, color = c.textPrimary) },
            text = {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp), contentAlignment = Alignment.Center) {
                    if (state.isLoadingReceiptUrl) {
                        CircularProgressIndicator()
                    } else if (state.activeReceiptSignedUrl != null) {
                        AsyncImage(
                            model = state.activeReceiptSignedUrl,
                            contentDescription = strings.viewReceipt,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClearReceipt) { Text(strings.close) } }
        )
    }
}

@Composable
private fun AccountMetaRow(label: String, value: String) {
    val c = AppTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = c.textPrimary)
    }
}

@Composable
fun SuperAdminPaymentsScreen(
    state: SuperAdminUiState,
    isOnline: Boolean,
    onViewReceipt: (String) -> Unit,
    onClearReceipt: () -> Unit,
    onReviewRequest: (requestId: String, decision: String, reason: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var reviewingReq by remember { mutableStateOf<SubscriptionRequestDto?>(null) }
    var decision by remember { mutableStateOf("approved") }
    var reason by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(state.paymentRequests, key = { it.id }) { req ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(MoneyUtil.formatRs(req.expectedAmount), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily), color = c.textPrimary)
                        val (statusColor, statusBg) = when (req.status) {
                            "approved" -> c.success to c.successContainer
                            "rejected" -> c.error to c.errorContainer
                            "resubmission_required" -> c.warning to c.warningContainer
                            else -> c.primaryGlow to c.primaryContainer
                        }
                        StatusPill(req.status.uppercase(), statusColor, statusBg)
                    }
                    Text("${req.billingCycle.uppercase()} • ${req.payerName} • ${req.payerPhone}", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    if (!req.appliedInviteCode.isNullOrBlank()) {
                        Text("Invite Code: ${req.appliedInviteCode}", style = MaterialTheme.typography.labelSmall, color = c.info)
                    }
                    if (!req.receiptStoragePath.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onViewReceipt(req.receiptStoragePath) },
                            enabled = isOnline,
                            colors = secondaryButtonColors(),
                            border = secondaryButtonBorder()
                        ) {
                            Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.viewReceipt)
                        }
                    }
                    if (req.status == "pending" || req.status == "resubmission_required") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { reviewingReq = req; decision = "approved"; reason = "" },
                                enabled = isOnline,
                                colors = ButtonDefaults.buttonColors(containerColor = c.success, contentColor = c.onPrimary)
                            ) { Text(strings.approve) }
                            OutlinedButton(
                                onClick = { reviewingReq = req; decision = "rejected"; reason = "" },
                                enabled = isOnline,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = c.secondaryButtonBg,
                                    contentColor = c.error
                                ),
                                border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.secondaryButtonBorder else c.error.copy(alpha = 0.6f))
                            ) { Text(strings.reject) }
                            OutlinedButton(
                                onClick = { reviewingReq = req; decision = "resubmission_required"; reason = "" },
                                enabled = isOnline,
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder()
                            ) { Text(strings.requestResubmission) }
                        }
                    }
                }
            }
        }
    }

    if (state.isLoadingReceiptUrl || state.activeReceiptSignedUrl != null) {
        AlertDialog(
            onDismissRequest = onClearReceipt,
            containerColor = c.elevatedCard,
            title = { Text(strings.viewReceipt, color = c.textPrimary) },
            text = {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp), contentAlignment = Alignment.Center) {
                    if (state.isLoadingReceiptUrl) {
                        CircularProgressIndicator()
                    } else if (state.activeReceiptSignedUrl != null) {
                        AsyncImage(
                            model = state.activeReceiptSignedUrl,
                            contentDescription = strings.viewReceipt,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClearReceipt) { Text(strings.close) } }
        )
    }

    reviewingReq?.let { req ->
        AlertDialog(
            onDismissRequest = { reviewingReq = null },
            containerColor = c.elevatedCard,
            title = { Text("${decision.uppercase()} — ${req.payerName}", color = c.textPrimary) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(strings.decisionReason) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onReviewRequest(req.id, decision, reason)
                    reviewingReq = null
                }) { Text(strings.confirm) }
            },
            dismissButton = { TextButton(onClick = { reviewingReq = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun SuperAdminPlansAndInvitesScreen(
    state: SuperAdminUiState,
    isOnline: Boolean,
    onSavePlan: (
        id: String?,
        code: String,
        name: String,
        firstPay: String,
        monthly: String,
        days: Int,
        isPublic: Boolean,
        isActive: Boolean,
        description: String,
        billingCycle: String,
        originalPrice: String,
        discountPercentage: String,
        applicableInviteCode: String?
    ) -> Unit,
    onSaveInviteCode: (
        id: String?,
        code: String,
        firstPay: String,
        monthly: String,
        maxUses: Int?,
        isActive: Boolean,
        notes: String,
        annualOriginalPrice: String,
        annualFinalPrice: String,
        discountPercentage: String,
        expiresAt: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var editingPlan by remember { mutableStateOf<PlatformPlanDto?>(null) }
    var showPlanModal by remember { mutableStateOf(false) }
    var editingCode by remember { mutableStateOf<InviteCodeDto?>(null) }
    var showCodeModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings.availablePlans, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                OutlinedButton(
                    onClick = { editingPlan = null; showPlanModal = true },
                    enabled = isOnline,
                    colors = secondaryButtonColors(),
                    border = secondaryButtonBorder()
                ) {
                    Text(strings.addPlan)
                }
            }
        }
        items(state.plans, key = { it.id }) { plan ->
            Surface(
                onClick = { editingPlan = plan; showPlanModal = true },
                shape = RoundedCornerShape(14.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${plan.name} (${plan.billingCycle})", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            "${strings.originalPrice}: ${MoneyUtil.formatRs(plan.originalPrice)} -> ${MoneyUtil.formatRs(plan.firstPaymentAmount)} • ${strings.monthlyRenewal}: ${MoneyUtil.formatRs(plan.monthlyFeeAmount)} (${plan.discountPercentage}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    StatusPill(
                        if (plan.isActive) "ACTIVE" else "INACTIVE",
                        if (plan.isActive) c.success else c.textMuted,
                        if (plan.isActive) c.successContainer else c.elevatedCard
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings.hiddenInviteCodes, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                OutlinedButton(
                    onClick = { editingCode = null; showCodeModal = true },
                    enabled = isOnline,
                    colors = secondaryButtonColors(),
                    border = secondaryButtonBorder()
                ) {
                    Text(strings.createInviteCode)
                }
            }
        }
        items(state.inviteCodes, key = { it.id }) { code ->
            Surface(
                onClick = { editingCode = code; showCodeModal = true },
                shape = RoundedCornerShape(14.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(code.code, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = c.primaryGlow)
                        Text(
                            "Monthly: ${MoneyUtil.formatRs(code.firstPaymentAmount)} / ${MoneyUtil.formatRs(code.monthlyFeeAmount)} mo",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        Text(
                            "Annual: ${MoneyUtil.formatRs(code.annualFinalPrice ?: "-")} (${code.discountPercentage}%) • Used: ${code.usedCount}${code.maxUses?.let { "/$it" } ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textMuted
                        )
                    }
                    StatusPill(
                        if (code.isActive) "ACTIVE" else "DISABLED",
                        if (code.isActive) c.success else c.error,
                        if (code.isActive) c.successContainer else c.errorContainer
                    )
                }
            }
        }

        if (state.redemptions.isNotEmpty()) {
            item { Text("Recent Redemptions", style = MaterialTheme.typography.titleSmall, color = c.textSecondary) }
            items(state.redemptions, key = { it.id }) { r ->
                Text("${r.codeSnapshot} • Gym ${r.gymId.take(8)} • ${r.redeemedAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }
        }
    }

    if (showPlanModal) {
        var code by remember { mutableStateOf(editingPlan?.code ?: "") }
        var name by remember { mutableStateOf(editingPlan?.name ?: "") }
        var cycle by remember { mutableStateOf(editingPlan?.billingCycle ?: "monthly") }
        var days by remember { mutableStateOf((editingPlan?.durationDays ?: 30).toString()) }
        var originalPrice by remember { mutableStateOf(editingPlan?.originalPrice ?: "8000") }
        var firstPay by remember { mutableStateOf(editingPlan?.firstPaymentAmount ?: "8000") }
        var monthly by remember { mutableStateOf(editingPlan?.monthlyFeeAmount ?: "3000") }
        var discountPct by remember { mutableStateOf(editingPlan?.discountPercentage ?: "0") }
        var appCode by remember { mutableStateOf(editingPlan?.applicableInviteCode ?: "") }
        var desc by remember { mutableStateOf(editingPlan?.description ?: "") }
        var isPublic by remember { mutableStateOf(editingPlan?.isPublic ?: true) }
        var active by remember { mutableStateOf(editingPlan?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = { showPlanModal = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.availablePlans, color = c.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, enabled = editingPlan == null)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.planName) })
                    Text(strings.billingCycleLabel, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("monthly", "annual", "custom").forEach { item ->
                            FilterChip(
                                selected = cycle == item,
                                onClick = {
                                    cycle = item
                                    if (item == "annual" && (days.toIntOrNull() ?: 30) < 360) days = "365"
                                    if (item == "monthly" && (days.toIntOrNull() ?: 365) >= 360) days = "30"
                                },
                                label = { Text(item.replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text(strings.durationDays) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = originalPrice, onValueChange = { originalPrice = it }, label = { Text(strings.originalPrice) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = firstPay, onValueChange = { firstPay = it }, label = { Text(strings.finalPrice) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text(strings.monthlyFeeLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = discountPct, onValueChange = { discountPct = it }, label = { Text("Discount %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = appCode, onValueChange = { appCode = it }, label = { Text(strings.applicableInviteCode) })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.description) })
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = isPublic, onCheckedChange = { isPublic = it }); Spacer(Modifier.width(8.dp)); Text("Public", color = c.textPrimary) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = active, onCheckedChange = { active = it }); Spacer(Modifier.width(8.dp)); Text("Active", color = c.textPrimary) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePlan(
                        editingPlan?.id,
                        code,
                        name,
                        firstPay,
                        monthly,
                        days.toIntOrNull() ?: 30,
                        isPublic,
                        active,
                        desc,
                        cycle,
                        originalPrice,
                        discountPct,
                        appCode.trim().ifBlank { null }
                    )
                    showPlanModal = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showPlanModal = false }) { Text(strings.cancel) } }
        )
    }

    if (showCodeModal) {
        var code by remember { mutableStateOf(editingCode?.code ?: "") }
        var firstPay by remember { mutableStateOf(editingCode?.firstPaymentAmount ?: "4000") }
        var monthly by remember { mutableStateOf(editingCode?.monthlyFeeAmount ?: "1500") }
        var annualOrig by remember { mutableStateOf(editingCode?.annualOriginalPrice ?: "36000") }
        var annualFinal by remember { mutableStateOf(editingCode?.annualFinalPrice ?: "12000") }
        var discountPct by remember { mutableStateOf(editingCode?.discountPercentage ?: "50") }
        var maxUses by remember { mutableStateOf(editingCode?.maxUses?.toString() ?: "") }
        var expiresAt by remember { mutableStateOf(editingCode?.expiresAt?.take(10) ?: "") }
        var active by remember { mutableStateOf(editingCode?.isActive ?: true) }
        var notes by remember { mutableStateOf(editingCode?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCodeModal = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.hiddenInviteCodes, color = c.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, enabled = editingCode == null)
                    OutlinedTextField(value = firstPay, onValueChange = { firstPay = it }, label = { Text(strings.firstPaymentLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text(strings.monthlyFeeLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = annualOrig, onValueChange = { annualOrig = it }, label = { Text(strings.annualOriginalPrice) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = annualFinal, onValueChange = { annualFinal = it }, label = { Text(strings.annualFinalPrice) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = discountPct, onValueChange = { discountPct = it }, label = { Text("Discount %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = maxUses, onValueChange = { maxUses = it }, label = { Text(strings.maxUses) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    IsoDatePickerField(label = strings.expiryDateOptional, value = expiresAt, onDateSelected = { expiresAt = it })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(strings.notes) })
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = active, onCheckedChange = { active = it }); Spacer(Modifier.width(8.dp)); Text("Active", color = c.textPrimary) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveInviteCode(
                        editingCode?.id,
                        code,
                        firstPay,
                        monthly,
                        maxUses.toIntOrNull(),
                        active,
                        notes,
                        annualOrig,
                        annualFinal,
                        discountPct,
                        expiresAt.trim().takeIf { it.isNotBlank() }?.let { "${it}T23:59:59Z" }
                    )
                    showCodeModal = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCodeModal = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun SuperAdminSettingsAndAuditScreen(
    state: SuperAdminUiState,
    currentLanguage: AppLanguage,
    currentTheme: AppThemeMode,
    isOnline: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onSaveBankSettings: (
        bank: String,
        title: String,
        accountNumber: String,
        iban: String,
        branchName: String,
        instructions: String,
        support: String,
        lang: String,
        alertDays: Int
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val s = state.settings
    var bankName by remember(s) { mutableStateOf(s?.bankName ?: "") }
    var accountTitle by remember(s) { mutableStateOf(s?.accountTitle ?: "") }
    var accountNumber by remember(s) { mutableStateOf(s?.resolvedAccountNumber() ?: "") }
    var iban by remember(s) { mutableStateOf(s?.resolvedIban() ?: "") }
    var branchName by remember(s) { mutableStateOf(s?.branchName ?: "") }
    var instructions by remember(s) { mutableStateOf(s?.branchReferenceInstructions ?: "") }
    var supportContact by remember(s) { mutableStateOf(s?.supportContact ?: "") }
    var alertDays by remember(s) { mutableStateOf((s?.defaultExpiryAlertDays ?: 7).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ThemeAppearanceSection(
                currentTheme = currentTheme,
                onSelectTheme = onThemeChange
            )
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.switchLanguage, color = c.textPrimary)
                    LanguageSelectorPill(currentLanguage = currentLanguage, onSelect = onLanguageChange)
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.bankTransferDetails, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text(strings.bankName) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = accountTitle, onValueChange = { accountTitle = it }, label = { Text(strings.accountTitle) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = accountNumber, onValueChange = { accountNumber = it }, label = { Text(strings.accountNumber) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = iban, onValueChange = { iban = it }, label = { Text(strings.ibanLabel) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = branchName, onValueChange = { branchName = it }, label = { Text(strings.branchName) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text(strings.transferInstructions) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = supportContact, onValueChange = { supportContact = it }, label = { Text(strings.supportContact) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = alertDays,
                        onValueChange = { alertDays = it },
                        label = { Text(strings.expiryAlertDays) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSaveBankSettings(
                                bankName,
                                accountTitle,
                                accountNumber,
                                iban,
                                branchName,
                                instructions,
                                supportContact,
                                currentLanguage.code,
                                alertDays.toIntOrNull() ?: 7
                            )
                        },
                        enabled = isOnline,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.save) }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = c.secondaryButtonBg,
                    contentColor = c.error
                ),
                border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.secondaryButtonBorder else c.error.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("super_admin_sign_out")
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
        item {
            Text(strings.auditLogsTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        }
        items(state.auditLogs, key = { it.id }) { log ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = c.surface,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${log.action} (${log.targetType})", style = MaterialTheme.typography.labelLarge, color = c.primaryGlow)
                    if (!log.reason.isNullOrBlank()) {
                        Text(log.reason, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    }
                    Text(log.createdAt.take(19).replace("T", " "), style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                }
            }
        }
    }
}
