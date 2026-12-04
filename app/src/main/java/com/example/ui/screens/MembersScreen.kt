package com.example.ui.screens

import android.net.Uri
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
import com.example.data.local.MembershipPlanEntity
import com.example.domain.*
import com.example.localization.LocalAppStrings
import com.example.ui.components.MemberAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.semanticColors
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal

private enum class MemberFilter { ALL, ACTIVE, EXPIRED, LEFT }
private enum class MemberSort { NAME, EXPIRY_DATE, JOIN_DATE, DUE_AMOUNT }

@Composable
fun MembersScreen(
    summaries: List<MemberFinancialSummary>,
    counters: MemberCounters,
    plans: List<MembershipPlanEntity>,
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    onNavigateSubscription: () -> Unit = {},
    onCheckDuplicatePhone: suspend (String, String) -> MemberEntity?,
    onSaveMember: (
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
        admissionFee: String,
        admissionFeeReceived: Boolean,
        initialPaymentAmount: String,
        paymentMethod: String,
        paymentNotes: String,
        photoUri: Uri?,
        existingPhotoUri: String,
        allowDuplicateOverride: Boolean,
        status: String,
        isArchived: Boolean,
        done: (Boolean) -> Unit
    ) -> Unit,
    onOpenMemberProfile: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(MemberFilter.ALL) }
    var sortBy by remember { mutableStateOf(MemberSort.NAME) }
    var showFormFor by remember { mutableStateOf<MemberEntity?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var restrictionTitle by remember { mutableStateOf("") }
    var restrictionMessage by remember { mutableStateOf<String?>(null) }

    val attemptAddMember: () -> Unit = {
        when {
            gymAccessState.isReadOnlyRestricted -> {
                restrictionTitle = strings.subscriptionExpiredTitle
                restrictionMessage = strings.subscriptionExpiredMessage
            }
            gymAccessState.isFreeLimitReached -> {
                restrictionTitle = strings.freePlanBadge
                restrictionMessage = strings.freeLimitReachedMessage
            }
            else -> {
                isCreatingNew = true
                showFormFor = null
            }
        }
    }

    val filteredMembers = remember(summaries, search, filter, sortBy) {
        val q = search.trim().lowercase()
        val matched = summaries.filter { s ->
            val m = s.member
            val matchesQuery = q.isEmpty() ||
                m.fullName.lowercase().contains(q) ||
                m.phone.lowercase().contains(q)
            val matchesFilter = when (filter) {
                MemberFilter.ALL -> s.effectiveStatus != EffectiveMemberStatus.LEFT
                MemberFilter.ACTIVE -> s.effectiveStatus == EffectiveMemberStatus.ACTIVE || s.effectiveStatus == EffectiveMemberStatus.EXPIRING_SOON
                MemberFilter.EXPIRED -> s.effectiveStatus == EffectiveMemberStatus.EXPIRED
                MemberFilter.LEFT -> s.effectiveStatus == EffectiveMemberStatus.LEFT
            }
            matchesQuery && matchesFilter
        }
        when (sortBy) {
            MemberSort.NAME -> matched.sortedBy { it.member.fullName.lowercase() }
            MemberSort.EXPIRY_DATE -> matched.sortedBy { it.member.membershipExpiryDate ?: "9999-99-99" }
            MemberSort.JOIN_DATE -> matched.sortedByDescending { it.member.joinDate }
            MemberSort.DUE_AMOUNT -> matched.sortedByDescending { it.outstandingBalance }
        }
    }

    Scaffold(
        containerColor = c.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = attemptAddMember,
                containerColor = if (gymAccessState.canAddNewMember) c.primary else c.surface,
                contentColor = if (gymAccessState.canAddNewMember) c.onPrimary else c.textMuted,
                modifier = Modifier.testTag("add_member_fab")
            ) {
                Icon(
                    if (gymAccessState.canAddNewMember) Icons.Filled.PersonAdd else Icons.Filled.Lock,
                    contentDescription = strings.addMember
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            if (gymAccessState.isFreePlan || gymAccessState.isReadOnlyRestricted) {
                val isBlockedCard = gymAccessState.isReadOnlyRestricted || gymAccessState.isFreeLimitReached
                Surface(
                    onClick = onNavigateSubscription,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBlockedCard) c.errorContainer else c.primaryContainer,
                    border = BorderStroke(1.dp, if (isBlockedCard) c.error else c.primary),
                    modifier = Modifier.fillMaxWidth().testTag("members_plan_limit_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (isBlockedCard) Icons.Filled.Lock else Icons.Filled.Info,
                            contentDescription = null,
                            tint = if (isBlockedCard) c.error else c.primaryGlow,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                gymAccessState.isReadOnlyRestricted -> strings.subscriptionExpiredMessage
                                gymAccessState.isFreeLimitReached -> strings.freeLimitReachedMessage
                                else -> "${strings.freePlanBadge}: ${gymAccessState.activeRealMemberCount} / ${GymAccessPolicy.FREE_MEMBER_LIMIT} ${strings.freeLimitUsagePrefix}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onNavigateSubscription) {
                            Text(strings.upgradeRenew, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Real DB counters strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val stats = listOf(
                    Triple(strings.filterAll, counters.total, c.primaryGlow to c.primaryContainer),
                    Triple(strings.filterActive, counters.active, sem.active to sem.activeContainer),
                    Triple(strings.paidLabel, counters.paid, sem.paid to sem.paidContainer),
                    Triple(strings.pendingLabel, counters.pending, sem.pending to sem.pendingContainer),
                    Triple(strings.overdueLabel, counters.overdue, sem.overdue to sem.overdueContainer),
                    Triple(strings.expiredMemberships, counters.expired, sem.expired to sem.expiredContainer),
                    Triple(strings.leftLabel, counters.left, sem.left to sem.leftContainer)
                )
                items(stats) { (label, count, pair) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            Text(
                                count.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = pair.first
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(strings.searchMembersHint) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_members_input")
                )
                Button(
                    onClick = attemptAddMember,
                    modifier = Modifier.height(52.dp).testTag("add_member_top_btn")
                ) {
                    Icon(
                        if (gymAccessState.canAddNewMember) Icons.Filled.PersonAdd else Icons.Filled.Lock,
                        contentDescription = strings.addMember,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(strings.addMember, maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(
                    MemberFilter.ALL to "${strings.filterAll} (${counters.total - counters.left})",
                    MemberFilter.ACTIVE to "${strings.filterActive} (${counters.active})",
                    MemberFilter.EXPIRED to "${strings.filterExpired} (${counters.expired})",
                    MemberFilter.LEFT to "${strings.leftLabel} (${counters.left})"
                )
                items(tabs) { (item, label) ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(label) },
                        modifier = Modifier.testTag("member_filter_${item.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text("${strings.sortLabel}:", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                }
                val sorts = listOf(
                    MemberSort.NAME to strings.sortName,
                    MemberSort.EXPIRY_DATE to strings.sortExpiry,
                    MemberSort.JOIN_DATE to strings.sortJoinDate,
                    MemberSort.DUE_AMOUNT to strings.sortDueAmount
                )
                items(sorts) { (s, label) ->
                    AssistChip(
                        onClick = { sortBy = s },
                        label = { Text(label) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (sortBy == s) c.primaryContainer else c.surface,
                            labelColor = if (sortBy == s) c.onPrimaryContainer else c.textSecondary
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (filteredMembers.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.GroupOff, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(strings.noMembersTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(strings.noMembersBody, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filteredMembers, key = { it.member.id }) { s ->
                        val member = s.member
                        val isExpired = s.effectiveStatus == EffectiveMemberStatus.EXPIRED
                        val (badgeText, badgeColor, badgeBg) = when (s.effectiveStatus) {
                            EffectiveMemberStatus.LEFT -> Triple(strings.leftLabel, sem.left, sem.leftContainer)
                            EffectiveMemberStatus.EXPIRED -> Triple(strings.expiredMemberships, sem.expired, sem.expiredContainer)
                            EffectiveMemberStatus.EXPIRING_SOON -> Triple("${strings.expiringSoon} (${s.daysLeft ?: 0}d)", c.warning, c.warningContainer)
                            EffectiveMemberStatus.ACTIVE -> Triple(strings.filterActive, sem.active, sem.activeContainer)
                        }
                        val (payText, payColor, payBg) = when (s.paymentStatus) {
                            MemberPaymentStatus.PAID -> Triple(strings.paidLabel, sem.paid, sem.paidContainer)
                            MemberPaymentStatus.PENDING -> Triple(strings.pendingLabel, sem.pending, sem.pendingContainer)
                            MemberPaymentStatus.OVERDUE -> Triple(strings.overdueLabel, sem.overdue, sem.overdueContainer)
                        }

                        Surface(
                            onClick = { onOpenMemberProfile(member.id) },
                            shape = RoundedCornerShape(16.dp),
                            color = c.card,
                            shadowElevation = c.cardElevation,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("member_card_${member.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MemberAvatar(fullName = member.fullName, photoUri = member.photoUri, size = 44.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                        Text(member.phone.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        StatusPill(badgeText, badgeColor, badgeBg)
                                        StatusPill(payText, payColor, payBg)
                                        if (s.effectiveStatus != EffectiveMemberStatus.LEFT) {
                                            val monthText = DateUtil.formatBillingMonthDisplay(s.currentBillingMonth)
                                            val isMonthPaid = s.monthlyFeeStatus == MonthlyFeeStatus.PAID
                                            StatusPill(
                                                "${if (isMonthPaid) strings.paidForMonthLabel else strings.unpaidForMonthLabel} • $monthText",
                                                if (isMonthPaid) sem.paid else sem.pending,
                                                if (isMonthPaid) sem.paidContainer else sem.pendingContainer
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${member.planName.ifBlank { "-" }} • ${strings.expiryDate}: ${member.membershipExpiryDate ?: "-"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isExpired) sem.expired else c.textSecondary
                                        )
                                        if (s.outstandingBalance > BigDecimal.ZERO) {
                                            Text(
                                                text = "${strings.dueAndOverdue}: ${MoneyUtil.formatRs(MoneyUtil.toDbString(s.outstandingBalance))}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                                color = if (s.paymentStatus == MemberPaymentStatus.OVERDUE) sem.overdue else sem.pending
                                            )
                                        }
                                    }
                                    Icon(Icons.Filled.ChevronRight, contentDescription = strings.memberDetails, tint = c.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCreatingNew || showFormFor != null) {
        MemberFormDialog(
            existing = showFormFor,
            plans = plans,
            onCheckDuplicatePhone = onCheckDuplicatePhone,
            onDismiss = {
                isCreatingNew = false
                showFormFor = null
            },
            onSubmit = { fullName, phone, email, gender, joinDate, emergency, notes, plan, start, expiry, fee, discount, admFee, admRec, initPay, method, payNotes, photoUri, existingPhoto, dupOverride, status, archived, done ->
                onSaveMember(
                    showFormFor?.id,
                    fullName, phone, email, gender, joinDate, emergency, notes,
                    plan, start, expiry, fee, discount, admFee, admRec, initPay, method, payNotes,
                    photoUri, existingPhoto, dupOverride, status, archived, done
                )
            }
        )
    }

    restrictionMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { restrictionMessage = null },
            containerColor = c.elevatedCard,
            title = { Text(restrictionTitle, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.testTag("member_limit_or_expiry_message")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        restrictionMessage = null
                        onNavigateSubscription()
                    },
                    modifier = Modifier.testTag("upgrade_from_limit_dialog_btn")
                ) { Text(strings.upgradeRenew) }
            },
            dismissButton = {
                TextButton(onClick = { restrictionMessage = null }) { Text(strings.close) }
            }
        )
    }
}
