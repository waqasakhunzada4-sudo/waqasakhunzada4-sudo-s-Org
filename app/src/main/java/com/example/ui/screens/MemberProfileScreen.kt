package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.*
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal

@Composable
fun MemberProfileScreen(
    bundle: MemberProfileBundle?,
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    onNavigateSubscription: () -> Unit = {},
    onBack: () -> Unit,
    onCollectFee: (MemberEntity, MemberFinancialSummary, String?) -> Unit,
    onRenew: (MemberEntity, MemberFinancialSummary) -> Unit,
    onMarkAsLeft: (MemberEntity) -> Unit,
    onEdit: (MemberEntity) -> Unit
) {
    BackHandler { onBack() }

    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()
    var showLeftConfirm by remember { mutableStateOf(false) }

    if (bundle == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = c.textPrimary)
                }
                Text(strings.memberDetails, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.primary)
            }
        }
        return
    }

    val m = bundle.member
    val summary = bundle.summary
    val isLeft = summary.effectiveStatus == EffectiveMemberStatus.LEFT

    val (statusText, statusColor, statusBg) = when (summary.effectiveStatus) {
        EffectiveMemberStatus.ACTIVE -> Triple(strings.filterActive, sem.active, sem.activeContainer)
        EffectiveMemberStatus.EXPIRING_SOON -> Triple("${strings.expiringSoon} (${summary.daysLeft ?: 0}d)", c.warning, c.warningContainer)
        EffectiveMemberStatus.EXPIRED -> Triple(strings.expiredMemberships, sem.expired, sem.expiredContainer)
        EffectiveMemberStatus.LEFT -> Triple(strings.leftLabel, sem.left, sem.leftContainer)
    }

    val (payStatusText, payStatusColor, payStatusBg) = when (summary.paymentStatus) {
        MemberPaymentStatus.PAID -> Triple(strings.paidLabel, sem.paid, sem.paidContainer)
        MemberPaymentStatus.PENDING -> Triple(strings.pendingLabel, sem.pending, sem.pendingContainer)
        MemberPaymentStatus.OVERDUE -> Triple(strings.overdueLabel, sem.overdue, sem.overdueContainer)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = c.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = c.textPrimary)
                    }
                    Text(
                        text = m.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onEdit(m) },
                    enabled = !gymAccessState.isReadOnlyRestricted,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_edit_button")
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = strings.editMember,
                        tint = if (gymAccessState.isReadOnlyRestricted) c.textMuted else c.primaryGlow
                    )
                }
            }
        }
        HorizontalDivider(color = c.divider)

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (gymAccessState.isReadOnlyRestricted) {
                item {
                    Surface(
                        onClick = onNavigateSubscription,
                        shape = RoundedCornerShape(14.dp),
                        color = c.errorContainer,
                        border = BorderStroke(1.dp, c.error)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = c.error)
                            Text(
                                text = strings.subscriptionExpiredMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onNavigateSubscription) {
                                Text(strings.upgradeRenew)
                            }
                        }
                    }
                }
            }
            // A. Member Information
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MemberAvatar(fullName = m.fullName, photoUri = m.photoUri, size = 60.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(m.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                Text(m.phone.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                Text("${strings.memberIdLabel}: ${m.id.take(8).uppercase()}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = c.textMuted)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(statusText, statusColor, statusBg)
                                StatusPill(payStatusText, payStatusColor, payStatusBg)
                                if (!isLeft) {
                                    val isMonthPaid = summary.monthlyFeeStatus == MonthlyFeeStatus.PAID
                                    val monthText = DateUtil.formatBillingMonthDisplay(summary.currentBillingMonth)
                                    StatusPill(
                                        "${if (isMonthPaid) strings.paidForMonthLabel else strings.unpaidForMonthLabel} • $monthText",
                                        if (isMonthPaid) sem.paid else sem.pending,
                                        if (isMonthPaid) sem.paidContainer else sem.pendingContainer
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = c.divider)
                        ProfileInfoRow(strings.joinDate, m.joinDate)
                        ProfileInfoRow(strings.membershipPlan, m.planName.ifBlank { "-" })
                        ProfileInfoRow(strings.startDate, m.membershipStartDate ?: "-")
                        ProfileInfoRow(strings.expiryDate, m.membershipExpiryDate ?: "-")
                        if (m.emergencyContact.isNotBlank()) ProfileInfoRow(strings.emergencyContact, m.emergencyContact)
                        if (m.notes.isNotBlank()) ProfileInfoRow(strings.notes, m.notes)
                    }
                }
            }

            // Action Buttons Bar (Collect Fee, Renew Membership, Mark as Left)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onCollectFee(m, summary, null) },
                            enabled = !gymAccessState.isReadOnlyRestricted,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_collect_fee_btn")
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.collectFee, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onRenew(m, summary) },
                            enabled = !gymAccessState.isReadOnlyRestricted,
                            colors = secondaryButtonColors(),
                            border = secondaryButtonBorder(),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_renew_btn")
                        ) {
                            Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.renewMembership, maxLines = 1)
                        }
                    }
                    if (!isLeft) {
                        OutlinedButton(
                            onClick = { showLeftConfirm = true },
                            enabled = !gymAccessState.isReadOnlyRestricted,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = c.secondaryButtonBg,
                                contentColor = c.error
                            ),
                            border = secondaryButtonBorder(),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_mark_left_btn")
                        ) {
                            Icon(Icons.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.markAsLeft, maxLines = 1)
                        }
                    }
                }
            }

            // B. Financial Summary
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.financialSummary, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        HorizontalDivider(color = c.divider)
                        ProfileMoneyRow(strings.totalMembershipFees, MoneyUtil.formatRs(MoneyUtil.toDbString(summary.totalMembershipFees)), c.textPrimary)
                        if (summary.admissionFee > BigDecimal.ZERO) {
                            val admLabel = if (summary.admissionFeeReceived) "${strings.admissionFee} (${strings.paidLabel})" else "${strings.admissionFee} (${strings.pendingLabel})"
                            ProfileMoneyRow(admLabel, MoneyUtil.formatRs(MoneyUtil.toDbString(summary.admissionFee)), c.textSecondary)
                        }
                        ProfileMoneyRow(strings.totalPaid, MoneyUtil.formatRs(MoneyUtil.toDbString(summary.totalPaid)), sem.paid)
                        ProfileMoneyRow(
                            strings.outstandingBalance,
                            MoneyUtil.formatRs(MoneyUtil.toDbString(summary.outstandingBalance)),
                            if (summary.outstandingBalance > BigDecimal.ZERO) sem.overdue else sem.paid
                        )
                        ProfileInfoRow(strings.nextDueDate, summary.nextDueDate ?: "-")
                    }
                }
            }

            // C. Membership History
            item {
                Text("${strings.membershipHistory} (${bundle.memberships.size})", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            }
            if (bundle.memberships.isEmpty()) {
                item {
                    EmptySectionCard(strings.noMembersTitle)
                }
            } else {
                items(bundle.memberships, key = { it.id }) { ms ->
                    val (msColor, msBg) = when {
                        ms.status.equals("active", true) -> sem.active to sem.activeContainer
                        ms.status.equals("expired", true) -> sem.expired to sem.expiredContainer
                        ms.status.equals("cancelled", true) -> sem.left to sem.leftContainer
                        else -> c.info to c.infoContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(ms.planName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                StatusPill(ms.status.uppercase(), msColor, msBg)
                            }
                            Text("${ms.startDate} -> ${ms.expiryDate}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${strings.feeAmount}: ${MoneyUtil.formatRs(ms.fee)} • ${strings.discountAmount}: ${MoneyUtil.formatRs(ms.discount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                                Text(
                                    MoneyUtil.formatRs(ms.netFee),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = c.textPrimary
                                )
                            }
                            if (ms.updatedAt.isNotBlank()) {
                                Text(
                                    DateUtil.formatIsoTimestampDisplay(ms.updatedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // D. Payment History
            item {
                Text("${strings.tabPaymentHistory} (${bundle.payments.size})", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            }
            if (bundle.payments.isEmpty()) {
                item { EmptySectionCard(strings.noPaymentsYet) }
            } else {
                items(bundle.payments, key = { it.id }) { p ->
                    val rem = p.remainingBalance.ifBlank { p.dueAmount }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    MoneyUtil.formatRs(p.amount),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                    color = if (p.transactionType == "refund") sem.overdue else sem.paid
                                )
                                StatusPill(p.transactionType.uppercase(), c.info, c.infoContainer)
                            }
                            Text("${p.paidDate} (${DateUtil.formatIsoTimestampDisplay(p.paidAt)}) • ${p.paymentMethod}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            if (p.description.isNotBlank()) {
                                Text(p.description, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                            }
                            if (p.notes.isNotBlank()) {
                                Text(p.notes, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                            Text(
                                "${strings.remainingBalance}: ${MoneyUtil.formatRs(rem)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (MoneyUtil.parse(rem) > BigDecimal.ZERO) sem.pending else sem.paid
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLeftConfirm) {
        AlertDialog(
            onDismissRequest = { showLeftConfirm = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.markAsLeft, color = c.textPrimary) },
            text = { Text(strings.markAsLeftConfirm, color = c.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showLeftConfirm = false
                        onMarkAsLeft(m)
                    },
                    modifier = Modifier.testTag("confirm_mark_left_btn")
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showLeftConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    val c = AppTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = c.textPrimary)
    }
}

@Composable
private fun ProfileMoneyRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    val c = AppTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
            color = valueColor
        )
    }
}

@Composable
private fun EmptySectionCard(message: String) {
    val c = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = c.textMuted,
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        )
    }
}
