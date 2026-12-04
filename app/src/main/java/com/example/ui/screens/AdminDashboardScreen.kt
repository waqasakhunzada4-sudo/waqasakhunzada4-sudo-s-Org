package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.DashboardDateFilter
import com.example.data.sync.SyncState
import com.example.domain.EffectiveMemberStatus
import com.example.domain.GymAccessPolicy
import com.example.domain.GymAccessState
import com.example.domain.GymAccessTier
import com.example.domain.MemberFinancialSummary
import com.example.domain.MemberPaymentStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.DashboardContainerState
import com.example.util.MoneyUtil
import java.math.BigDecimal

@Composable
fun AdminDashboardScreen(
    gym: GymEntity?,
    gymAccessState: GymAccessState = GymAccessPolicy.evaluateCount(gym, 0),
    dashboardState: DashboardContainerState,
    syncState: SyncState,
    demoMode: Boolean,
    conflicts: List<SyncConflictEntity>,
    memberSummaries: List<MemberFinancialSummary>,
    recentPayments: List<MemberPaymentEntity>,
    dateFilter: DashboardDateFilter,
    customStartIso: String,
    customEndIso: String,
    onFilterSelected: (DashboardDateFilter, String?, String?) -> Unit,
    onRefresh: () -> Unit,
    onNavigateMembers: () -> Unit,
    onNavigateFees: () -> Unit,
    onNavigateExpenses: () -> Unit,
    onNavigateSubscription: () -> Unit,
    onOpenMemberProfile: (String) -> Unit,
    onResolveConflict: (SyncConflictEntity, Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    var activeConflict by remember { mutableStateOf<SyncConflictEntity?>(null) }

    val snapshot = dashboardState.snapshot
    val activePreview = remember(memberSummaries) {
        memberSummaries
            .filter {
                it.effectiveStatus == EffectiveMemberStatus.ACTIVE ||
                    it.effectiveStatus == EffectiveMemberStatus.EXPIRING_SOON
            }
            .take(4)
    }
    val paymentsPreview = remember(recentPayments) {
        recentPayments.take(4)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SyncStatusBar(syncState = syncState, onSyncNow = onRefresh) }

        if (demoMode) {
            item { DemoModeBanner() }
        }

        if (gym != null && (gymAccessState.isReadOnlyRestricted || gymAccessState.isFreePlan)) {
            item {
                val isErrorCard = gymAccessState.isReadOnlyRestricted || gymAccessState.isFreeLimitReached
                val bannerText = when {
                    gymAccessState.tier == GymAccessTier.BLOCKED -> strings.accountBlockedNotice
                    gymAccessState.tier == GymAccessTier.PAUSED ->
                        "${strings.accountPausedNotice} ${gym.suspensionReason ?: ""}".trim()
                    gymAccessState.tier == GymAccessTier.EXPIRED -> strings.subscriptionExpiredMessage
                    gymAccessState.isFreeLimitReached -> strings.freeLimitReachedMessage
                    else -> "${strings.freePlanBadge}: ${gymAccessState.activeRealMemberCount} / ${GymAccessPolicy.FREE_MEMBER_LIMIT} ${strings.freeLimitUsagePrefix}"
                }
                Surface(
                    onClick = onNavigateSubscription,
                    shape = RoundedCornerShape(14.dp),
                    color = if (isErrorCard) c.errorContainer else c.primaryContainer,
                    border = BorderStroke(1.dp, if (isErrorCard) c.error else c.primary),
                    modifier = Modifier.testTag("dashboard_subscription_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isErrorCard) Icons.Filled.Lock else Icons.Filled.WorkspacePremium,
                            contentDescription = strings.currentSubscription,
                            tint = if (isErrorCard) c.error else c.primaryGlow
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = c.textSecondary)
                    }
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            item {
                Surface(
                    onClick = { activeConflict = conflicts.first() },
                    shape = RoundedCornerShape(12.dp),
                    color = c.warningContainer,
                    border = BorderStroke(1.dp, c.warning)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = strings.conflictTitle, tint = c.warning)
                        Spacer(Modifier.width(10.dp))
                        Text("${strings.conflictTitle} (${conflicts.size})", style = MaterialTheme.typography.labelLarge, color = c.warning)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    val filters = listOf(
                        DashboardDateFilter.TODAY to strings.filterToday,
                        DashboardDateFilter.THIS_WEEK to strings.filterWeek,
                        DashboardDateFilter.THIS_MONTH to strings.filterMonth,
                        DashboardDateFilter.CUSTOM to strings.filterCustom
                    )
                    items(filters) { (filter, label) ->
                        FilterChip(
                            selected = dateFilter == filter,
                            onClick = {
                                if (filter == DashboardDateFilter.CUSTOM) showCustomRangeDialog = true
                                else onFilterSelected(filter, null, null)
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_refresh_button")
                ) {
                    if (dashboardState.isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = strings.refresh, tint = c.primaryGlow)
                    }
                }
            }
        }

        if (snapshot == null) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.primary)
                }
            }
        } else {
            // Prominent Active Members Hero Card
            item {
                Surface(
                    onClick = onNavigateMembers,
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = c.cardElevation,
                    modifier = Modifier.fillMaxWidth().testTag("hero_active_members_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(sem.heroStart, sem.heroEnd)))
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.activeMembers,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = sem.heroOnText.copy(alpha = 0.9f)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = snapshot.activeMembers.toString(),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = sem.heroOnText
                                )
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = sem.heroBadgeBg
                                ) {
                                    Text(
                                        text = "${strings.totalRegistered}: ${snapshot.totalMembers}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = sem.heroOnText,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = sem.heroBadgeBg,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Groups,
                                        contentDescription = strings.activeMembers,
                                        tint = sem.heroOnText,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Core Financial Metrics: Total Fees Collected, Pending Fees, Total Expenses, Net Profit
            item {
                val netProfitValue = MoneyUtil.parse(snapshot.netProfit)
                val netProfitColor = if (netProfitValue >= BigDecimal.ZERO) sem.paid else sem.overdue
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShinyStatCard(
                            title = strings.totalCollectedFees,
                            value = MoneyUtil.formatRs(snapshot.totalCollectedFees),
                            icon = Icons.Filled.Payments,
                            accentColor = sem.paid,
                            isMonospaceValue = true,
                            modifier = Modifier.weight(1f).testTag("stat_total_collected_fees"),
                            onClick = onNavigateFees
                        )
                        ShinyStatCard(
                            title = strings.pendingDues,
                            value = MoneyUtil.formatRs(snapshot.pendingDues),
                            icon = Icons.Filled.AccountBalanceWallet,
                            accentColor = c.warning,
                            isMonospaceValue = true,
                            modifier = Modifier.weight(1f).testTag("stat_pending_dues"),
                            onClick = onNavigateFees
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShinyStatCard(
                            title = strings.totalExpensesLabel,
                            value = MoneyUtil.formatRs(snapshot.totalExpenses),
                            icon = Icons.Filled.ReceiptLong,
                            accentColor = c.error,
                            isMonospaceValue = true,
                            modifier = Modifier.weight(1f).testTag("stat_total_expenses"),
                            onClick = onNavigateExpenses
                        )
                        ShinyStatCard(
                            title = strings.netProfit,
                            value = MoneyUtil.formatRs(snapshot.netProfit),
                            icon = Icons.Filled.AccountBalance,
                            accentColor = netProfitColor,
                            isMonospaceValue = true,
                            modifier = Modifier.weight(1f).testTag("stat_net_profit"),
                            onClick = onNavigateFees
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShinyStatCard(
                            title = strings.newThisMonth,
                            value = snapshot.newThisMonth.toString(),
                            icon = Icons.Filled.PersonAddAlt1,
                            accentColor = c.primaryGlow,
                            modifier = Modifier.weight(1f).testTag("stat_new_this_month"),
                            onClick = onNavigateMembers
                        )
                        ShinyStatCard(
                            title = strings.monthlyRevenue,
                            value = MoneyUtil.formatRs(snapshot.monthlyRevenue),
                            icon = Icons.Filled.TrendingUp,
                            accentColor = sem.active,
                            isMonospaceValue = true,
                            modifier = Modifier.weight(1f).testTag("stat_monthly_revenue"),
                            onClick = onNavigateFees
                        )
                    }
                }
            }

            // Subscription Status & Usage + Subscription/Renew and Add Member actions
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.subscriptionUsage, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                val usageText = when {
                                    gymAccessState.isFreePlan ->
                                        "${gymAccessState.activeRealMemberCount} / ${GymAccessPolicy.FREE_MEMBER_LIMIT} ${strings.freeLimitUsagePrefix} (${strings.freePlanBadge})"
                                    gymAccessState.isPaidActive ->
                                        "${gymAccessState.activeRealMemberCount} (${strings.unlimitedMembers})"
                                    else ->
                                        "${snapshot.totalMembers} (${strings.readOnlyExpiredNotice})"
                                }
                                Text(
                                    text = usageText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary
                                )
                                Text(
                                    "${strings.renewalDate}: ${gym?.subscriptionExpiresAt?.take(10) ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                            val (pillLabel, pillColor, pillBg) = when (gymAccessState.tier) {
                                GymAccessTier.FREE -> Triple(strings.freePlanBadge.uppercase(), c.primaryGlow, c.primaryContainer)
                                GymAccessTier.PAID_ACTIVE -> Triple(strings.unlimitedMembers.uppercase(), sem.active, sem.activeContainer)
                                GymAccessTier.EXPIRED -> Triple("EXPIRED", c.error, c.errorContainer)
                                GymAccessTier.PAUSED -> Triple("PAUSED", c.error, c.errorContainer)
                                GymAccessTier.BLOCKED -> Triple("BLOCKED", c.error, c.errorContainer)
                            }
                            StatusPill(pillLabel, pillColor, pillBg)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onNavigateMembers,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("quick_add_member_btn")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.addMember, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onNavigateSubscription,
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder(),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_subscription_btn")
                            ) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.upgradeRenew, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Active Members Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.activeMembersPreview, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    TextButton(onClick = onNavigateMembers, modifier = Modifier.testTag("dashboard_view_all_members")) {
                        Text(strings.viewAll)
                    }
                }
            }
            if (activePreview.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.border)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = c.primaryGlow, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(strings.noDashboardDataYet, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                }
            } else {
                items(activePreview, key = { "dash_m_${it.member.id}" }) { s ->
                    val m = s.member
                    val (pText, pColor, pBg) = when (s.paymentStatus) {
                        MemberPaymentStatus.PAID -> Triple(strings.paidLabel, sem.paid, sem.paidContainer)
                        MemberPaymentStatus.PENDING -> Triple(strings.pendingLabel, sem.pending, sem.pendingContainer)
                        MemberPaymentStatus.OVERDUE -> Triple(strings.overdueLabel, sem.overdue, sem.overdueContainer)
                    }
                    Surface(
                        onClick = { onOpenMemberProfile(m.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MemberAvatar(fullName = m.fullName, photoUri = m.photoUri, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.fullName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text(
                                    "${m.planName.ifBlank { "-" }} • ${strings.expiryDate}: ${m.membershipExpiryDate ?: "-"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary
                                )
                            }
                            StatusPill(pText, pColor, pBg)
                        }
                    }
                }
            }

            // Recent Payments Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.recentPaymentsPreview, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    TextButton(onClick = onNavigateFees, modifier = Modifier.testTag("dashboard_view_all_fees")) {
                        Text("${strings.feesLabel} / ${strings.viewAll}")
                    }
                }
            }
            if (paymentsPreview.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.border)) {
                        Text(
                            text = strings.noPaymentsYet,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                }
            } else {
                items(paymentsPreview, key = { "dash_p_${it.id}" }) { p ->
                    Surface(
                        onClick = onNavigateFees,
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.memberName.ifBlank { p.memberId.take(8) }, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text("${p.paidDate} • ${p.paymentMethod}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            Text(
                                MoneyUtil.formatRs(p.amount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = if (p.transactionType == "refund") sem.overdue else sem.paid
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        var startInput by remember { mutableStateOf(customStartIso) }
        var endInput by remember { mutableStateOf(customEndIso) }
        AlertDialog(
            onDismissRequest = { showCustomRangeDialog = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.filterCustom, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IsoDatePickerField(label = strings.startDate, value = startInput, onDateSelected = { startInput = it })
                    IsoDatePickerField(label = strings.expiryDate, value = endInput, onDateSelected = { endInput = it })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onFilterSelected(DashboardDateFilter.CUSTOM, startInput.trim(), endInput.trim())
                    showCustomRangeDialog = false
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangeDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    activeConflict?.let { conflict ->
        ConflictResolutionDialog(
            conflict = conflict,
            onKeepLocal = {
                onResolveConflict(conflict, true)
                activeConflict = null
            },
            onUseCloud = {
                onResolveConflict(conflict, false)
                activeConflict = null
            },
            onDismiss = { activeConflict = null }
        )
    }
}
