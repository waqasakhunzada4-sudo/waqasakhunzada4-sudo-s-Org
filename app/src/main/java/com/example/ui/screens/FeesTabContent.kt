package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.MemberEntity
import com.example.data.local.MemberPaymentEntity
import com.example.domain.*
import com.example.localization.LocalAppStrings
import com.example.ui.components.MemberAvatar
import com.example.ui.components.ShinyStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.semanticColors
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal

private enum class FeesSubTab { DUE_OVERDUE, PAID_MONTH, PAYMENT_HISTORY }
private enum class HistoryDateFilter { ALL, TODAY, THIS_MONTH }

@Composable
fun FeesTabContent(
    summaries: List<MemberFinancialSummary>,
    feesMetrics: FeesDashboardMetrics,
    payments: List<MemberPaymentEntity>,
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    onNavigateSubscription: () -> Unit = {},
    onOpenRecordPayment: (MemberEntity?) -> Unit,
    onOpenMemberProfile: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()

    var subTab by remember { mutableStateOf(FeesSubTab.DUE_OVERDUE) }
    var search by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }

    val dueMembers = remember(summaries, search) {
        val q = search.trim().lowercase()
        summaries.filter { s ->
            val needsFee = s.outstandingBalance > BigDecimal.ZERO ||
                (s.needsNewMonthCycle && s.effectiveStatus != EffectiveMemberStatus.LEFT)
            val matchesQuery = q.isEmpty() ||
                s.member.fullName.lowercase().contains(q) ||
                s.member.phone.lowercase().contains(q)
            needsFee && matchesQuery
        }.sortedWith(
            compareByDescending<MemberFinancialSummary> { it.paymentStatus == MemberPaymentStatus.OVERDUE }
                .thenByDescending { it.outstandingBalance }
                .thenByDescending { it.needsNewMonthCycle }
        )
    }

    val paidMonthMembers = remember(summaries, search) {
        val q = search.trim().lowercase()
        summaries.filter { s ->
            val isPaid = s.monthlyFeeStatus == MonthlyFeeStatus.PAID &&
                s.effectiveStatus != EffectiveMemberStatus.LEFT
            val matchesQuery = q.isEmpty() ||
                s.member.fullName.lowercase().contains(q) ||
                s.member.phone.lowercase().contains(q)
            isPaid && matchesQuery
        }.sortedBy { it.member.fullName.lowercase() }
    }

    val filteredHistory = remember(payments, search, dateFilter) {
        val q = search.trim().lowercase()
        val today = DateUtil.todayIso()
        val monthStart = DateUtil.startOfMonthIso(today)
        payments.filter { p ->
            val paidDate = p.paidDate.ifBlank { p.paidAt.take(10) }
            val matchesDate = when (dateFilter) {
                HistoryDateFilter.ALL -> true
                HistoryDateFilter.TODAY -> paidDate == today
                HistoryDateFilter.THIS_MONTH -> paidDate in monthStart..today
            }
            val matchesQuery = q.isEmpty() ||
                p.memberName.lowercase().contains(q) ||
                p.description.lowercase().contains(q) ||
                p.paymentMethod.lowercase().contains(q)
            matchesDate && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (gymAccessState.isReadOnlyRestricted) {
            item {
                Surface(
                    onClick = onNavigateSubscription,
                    shape = RoundedCornerShape(14.dp),
                    color = c.errorContainer,
                    border = BorderStroke(1.dp, c.error),
                    modifier = Modifier.testTag("fees_expired_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = strings.subscriptionExpiredTitle, tint = c.error)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.subscriptionExpiredTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.error
                            )
                            Text(
                                text = strings.subscriptionExpiredMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textPrimary
                            )
                        }
                        FilledTonalButton(onClick = onNavigateSubscription) {
                            Text(strings.upgradeRenew, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 4 Financial Summary Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShinyStatCard(
                        title = strings.collectedThisMonth,
                        value = MoneyUtil.formatRs(MoneyUtil.toDbString(feesMetrics.collectedThisMonth)),
                        icon = Icons.Filled.TrendingUp,
                        accentColor = sem.paid,
                        isMonospaceValue = true,
                        modifier = Modifier.weight(1f).testTag("fees_collected_month")
                    )
                    ShinyStatCard(
                        title = strings.dueAndOverdue,
                        value = MoneyUtil.formatRs(MoneyUtil.toDbString(feesMetrics.totalDueAndOverdue)),
                        icon = Icons.Filled.WarningAmber,
                        accentColor = sem.overdue,
                        isMonospaceValue = true,
                        modifier = Modifier.weight(1f).testTag("fees_total_due")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShinyStatCard(
                        title = strings.totalCollected,
                        value = MoneyUtil.formatRs(MoneyUtil.toDbString(feesMetrics.totalCollected)),
                        icon = Icons.Filled.AccountBalanceWallet,
                        accentColor = c.primaryGlow,
                        isMonospaceValue = true,
                        modifier = Modifier.weight(1f).testTag("fees_total_collected")
                    )
                    ShinyStatCard(
                        title = strings.overdueMembersCount,
                        value = feesMetrics.overdueMembersCount.toString(),
                        icon = Icons.Filled.PersonOff,
                        accentColor = sem.overdue,
                        modifier = Modifier.weight(1f).testTag("fees_overdue_members")
                    )
                }
            }
        }

        item {
            Button(
                onClick = { onOpenRecordPayment(null) },
                enabled = summaries.isNotEmpty() && !gymAccessState.isReadOnlyRestricted,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("record_payment_button")
            ) {
                Icon(Icons.Filled.Payments, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.recordPayment)
            }
        }

        // Clear Sub-Tabs inside Fees: Due & Unpaid | Paid | Payment History
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = subTab == FeesSubTab.DUE_OVERDUE,
                        onClick = { subTab = FeesSubTab.DUE_OVERDUE },
                        label = { Text("${strings.unpaidForMonthLabel} / ${strings.tabDueAndOverdue} (${dueMembers.size})") },
                        modifier = Modifier.testTag("fees_subtab_due")
                    )
                }
                item {
                    FilterChip(
                        selected = subTab == FeesSubTab.PAID_MONTH,
                        onClick = { subTab = FeesSubTab.PAID_MONTH },
                        label = { Text("${strings.paidForMonthLabel} (${paidMonthMembers.size})") },
                        modifier = Modifier.testTag("fees_subtab_paid")
                    )
                }
                item {
                    FilterChip(
                        selected = subTab == FeesSubTab.PAYMENT_HISTORY,
                        onClick = { subTab = FeesSubTab.PAYMENT_HISTORY },
                        label = { Text("${strings.tabPaymentHistory} (${payments.size})") },
                        modifier = Modifier.testTag("fees_subtab_history")
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.searchMembersHint) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("fees_search_input")
            )
        }

        if (subTab == FeesSubTab.PAYMENT_HISTORY) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val options = listOf(
                        HistoryDateFilter.ALL to strings.filterAll,
                        HistoryDateFilter.TODAY to strings.filterToday,
                        HistoryDateFilter.THIS_MONTH to strings.filterMonth
                    )
                    items(options) { (opt, label) ->
                        FilterChip(
                            selected = dateFilter == opt,
                            onClick = { dateFilter = opt },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        when (subTab) {
            FeesSubTab.DUE_OVERDUE -> {
                if (dueMembers.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.border)) {
                            Text(
                                text = strings.noDueMembers,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(dueMembers, key = { "due_${it.member.id}" }) { s ->
                        val m = s.member
                        val isOverdue = s.paymentStatus == MemberPaymentStatus.OVERDUE
                        val dueAmountDisplay = if (s.outstandingBalance > BigDecimal.ZERO) {
                            MoneyUtil.formatRs(MoneyUtil.toDbString(s.outstandingBalance))
                        } else {
                            MoneyUtil.formatRs(m.feeAmount)
                        }
                        val monthLabel = DateUtil.formatBillingMonthDisplay(s.currentBillingMonth)
                        Surface(
                            onClick = { onOpenMemberProfile(m.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = c.card,
                            shadowElevation = c.cardElevation,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MemberAvatar(fullName = m.fullName, photoUri = m.photoUri, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(m.fullName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        StatusPill(
                                            when {
                                                isOverdue -> strings.overdueLabel
                                                s.needsNewMonthCycle -> "${strings.unpaidForMonthLabel} • $monthLabel"
                                                else -> strings.pendingLabel
                                            },
                                            if (isOverdue) sem.overdue else sem.pending,
                                            if (isOverdue) sem.overdueContainer else sem.pendingContainer
                                        )
                                    }
                                    Text(
                                        "${strings.nextDueDate}: ${s.nextDueDate ?: m.membershipExpiryDate ?: "-"} • $dueAmountDisplay",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (isOverdue) sem.overdue else sem.pending
                                    )
                                }
                                Button(
                                    onClick = { onOpenRecordPayment(m) },
                                    enabled = !gymAccessState.isReadOnlyRestricted,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("collect_fee_${m.id}")
                                ) {
                                    Text(strings.collectFee, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            FeesSubTab.PAID_MONTH -> {
                if (paidMonthMembers.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.border)) {
                            Text(
                                text = strings.noPaymentsYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(paidMonthMembers, key = { "paid_${it.member.id}" }) { s ->
                        val m = s.member
                        val monthLabel = DateUtil.formatBillingMonthDisplay(s.currentBillingMonth)
                        Surface(
                            onClick = { onOpenMemberProfile(m.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = c.card,
                            shadowElevation = c.cardElevation,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MemberAvatar(fullName = m.fullName, photoUri = m.photoUri, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(m.fullName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        StatusPill("${strings.paidForMonthLabel} • $monthLabel", sem.paid, sem.paidContainer)
                                    }
                                    Text(
                                        "${m.planName.ifBlank { "-" }} • ${strings.expiryDate}: ${m.membershipExpiryDate ?: "-"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FeesSubTab.PAYMENT_HISTORY -> {
                if (filteredHistory.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.border)) {
                            Text(
                                text = strings.noPaymentsYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(filteredHistory, key = { "hist_${it.id}" }) { p ->
                        val rem = p.remainingBalance.ifBlank { p.dueAmount }
                        val billingTag = if (p.billingMonth.isNotBlank()) " • ${DateUtil.formatBillingMonthDisplay(p.billingMonth)}" else ""
                        Surface(
                            onClick = { onOpenMemberProfile(p.memberId) },
                            shape = RoundedCornerShape(14.dp),
                            color = c.card,
                            shadowElevation = c.cardElevation,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.memberName.ifBlank { p.memberId.take(8) }, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text(
                                        "${p.transactionType.uppercase()} • ${p.paymentMethod} • ${p.paidDate}$billingTag",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                    if (p.description.isNotBlank()) {
                                        Text(p.description, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                                    }
                                    if (MoneyUtil.parse(rem) > BigDecimal.ZERO) {
                                        Text(
                                            "${strings.remainingBalance}: ${MoneyUtil.formatRs(rem)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = sem.pending
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        MoneyUtil.formatRs(p.amount),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                        color = if (p.transactionType == "refund") sem.overdue else sem.paid
                                    )
                                    if (p.syncStatus != "SYNCED") {
                                        StatusPill(p.syncStatus, c.info, c.infoContainer)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

