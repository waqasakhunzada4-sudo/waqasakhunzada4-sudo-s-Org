package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.MemberEntity
import com.example.data.local.MemberMembershipEntity
import com.example.data.local.MembershipPlanEntity
import com.example.domain.GymAccessState
import com.example.domain.GymAccessTier
import com.example.domain.GymDomainLogic
import com.example.domain.MemberFinancialSummary
import com.example.domain.MonthlyFeeStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.StatusPill
import com.example.ui.components.semanticColors
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal
import java.util.UUID

@Composable
fun RecordPaymentDialog(
    summaries: List<MemberFinancialSummary>,
    memberships: List<MemberMembershipEntity>,
    plans: List<MembershipPlanEntity> = emptyList(),
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    preselectedMemberId: String? = null,
    preselectedMembershipId: String? = null,
    onNavigateSubscription: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        member: MemberEntity,
        membershipId: String?,
        amount: String,
        discountAmount: String,
        transactionType: String,
        paymentMethod: String,
        paymentDate: String,
        description: String,
        notes: String,
        submissionKey: String,
        startNewMonthCycleIfNeeded: Boolean,
        planForNewCycle: MembershipPlanEntity?,
        done: (Boolean) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()

    val selectableSummaries = remember(summaries) {
        summaries.filter { !it.member.isArchived && !GymDomainLogic.isLeftOrArchived(it.member) }
            .ifEmpty { summaries.filter { !it.member.isArchived } }
    }
    if (selectableSummaries.isEmpty()) return

    var selectedSummary by remember(selectableSummaries, preselectedMemberId) {
        mutableStateOf(
            selectableSummaries.firstOrNull { it.member.id == preselectedMemberId }
                ?: selectableSummaries.first()
        )
    }

    val memberMemberships = remember(memberships, selectedSummary) {
        memberships
            .filter { it.memberId == selectedSummary.member.id && it.deletedAt == null }
            .sortedByDescending { it.startDate }
    }

    var selectedMembershipId by remember(selectedSummary, preselectedMembershipId, memberMemberships) {
        mutableStateOf(
            preselectedMembershipId?.takeIf { id -> memberMemberships.any { it.id == id } }
                ?: memberMemberships.firstOrNull()?.id
        )
    }

    var selectedPlanForNewCycle by remember(selectedSummary, plans) {
        mutableStateOf(
            plans.firstOrNull { it.id == selectedSummary.member.planId } ?: plans.firstOrNull()
        )
    }

    val totalDueBd = selectedSummary.outstandingBalance
    val defaultSuggestedAmount: (MemberFinancialSummary, MembershipPlanEntity?) -> String = { s, plan ->
        when {
            s.outstandingBalance > BigDecimal.ZERO -> MoneyUtil.toDbString(s.outstandingBalance)
            s.needsNewMonthCycle -> {
                val baseFee = MoneyUtil.parse(plan?.fee ?: s.member.feeAmount.ifBlank { "3000.00" })
                MoneyUtil.toDbString(baseFee.coerceAtLeast(BigDecimal.ZERO))
            }
            else -> "0.00"
        }
    }

    var amount by remember(selectedSummary) {
        mutableStateOf(defaultSuggestedAmount(selectedSummary, selectedPlanForNewCycle))
    }
    var discount by remember { mutableStateOf("0.00") }
    var txType by remember { mutableStateOf("payment") }
    var method by remember { mutableStateOf("cash") }
    var paymentDate by remember { mutableStateOf(DateUtil.todayIso()) }
    var description by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val submissionKey = remember { UUID.randomUUID().toString() }
    var err by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val targetBillingMonth = DateUtil.billingMonthFromIso(paymentDate)
    val billingMonthDisplay = DateUtil.formatBillingMonthDisplay(targetBillingMonth)
    val amtBd = MoneyUtil.parse(amount)
    val discBd = MoneyUtil.parse(discount)

    val isPaymentOrPartial = txType == "payment" || txType == "partial"
    val effectiveDueBd = if (selectedSummary.needsNewMonthCycle && totalDueBd <= BigDecimal.ZERO) {
        MoneyUtil.parse(selectedPlanForNewCycle?.fee ?: selectedSummary.member.feeAmount.ifBlank { "0.00" })
    } else {
        totalDueBd
    }

    val duplicateCheck = remember(selectedSummary, targetBillingMonth, txType, amtBd, discBd) {
        GymDomainLogic.validatePaymentAttempt(
            summary = selectedSummary,
            targetBillingMonth = targetBillingMonth,
            transactionType = txType,
            amount = if (amtBd > BigDecimal.ZERO) amtBd else BigDecimal.ONE,
            discount = discBd
        )
    }
    val isDuplicateBlocked = isPaymentOrPartial && duplicateCheck.reasonCode == "DUPLICATE_MONTHLY_PAYMENT"

    val remainingAfter = if (txType == "refund") {
        effectiveDueBd.add(amtBd)
    } else {
        effectiveDueBd.subtract(amtBd).subtract(discBd).coerceAtLeast(BigDecimal.ZERO)
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = c.elevatedCard,
        title = { Text(strings.recordPayment, fontWeight = FontWeight.Bold, color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (gymAccessState.isReadOnlyRestricted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.errorContainer,
                        border = BorderStroke(1.dp, c.error)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.subscriptionExpiredMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.error
                            )
                            if (onNavigateSubscription != null) {
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onNavigateSubscription()
                                    }
                                ) {
                                    Text(strings.upgradeRenew)
                                }
                            }
                        }
                    }
                }

                Text(strings.selectMember, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(selectableSummaries, key = { it.member.id }) { item ->
                        val isPaidMonth = item.monthlyFeeStatus == MonthlyFeeStatus.PAID
                        FilterChip(
                            selected = selectedSummary.member.id == item.member.id,
                            onClick = {
                                selectedSummary = item
                                val nextPlan = plans.firstOrNull { it.id == item.member.planId } ?: plans.firstOrNull()
                                selectedPlanForNewCycle = nextPlan
                                amount = defaultSuggestedAmount(item, nextPlan)
                                err = null
                            },
                            label = {
                                Text("${item.member.fullName} (${if (isPaidMonth) strings.paidForMonthLabel else strings.unpaidForMonthLabel})")
                            }
                        )
                    }
                }

                if (selectedSummary.needsNewMonthCycle) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.primaryContainer,
                        border = BorderStroke(1.dp, c.primary)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${strings.startNewMonthCycleLabel} ($billingMonthDisplay)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = c.primaryGlow
                            )
                            if (plans.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(plans, key = { it.id }) { plan ->
                                        FilterChip(
                                            selected = selectedPlanForNewCycle?.id == plan.id,
                                            onClick = {
                                                selectedPlanForNewCycle = plan
                                                amount = plan.fee
                                            },
                                            label = { Text("${plan.name} (${MoneyUtil.formatRs(plan.fee)})") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (memberMemberships.isNotEmpty()) {
                    Text(strings.selectMembership, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(memberMemberships, key = { it.id }) { ms ->
                            FilterChip(
                                selected = selectedMembershipId == ms.id,
                                onClick = { selectedMembershipId = ms.id },
                                label = { Text("${ms.planName} (${ms.startDate})") }
                            )
                        }
                    }
                }

                if (isDuplicateBlocked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = sem.paidContainer,
                        border = BorderStroke(1.dp, sem.paid),
                        modifier = Modifier.testTag("duplicate_payment_guard_banner")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.alreadyPaidMonthLabel} ($billingMonthDisplay)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = sem.paid,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(strings.paidForMonthLabel, sem.paid, c.surface)
                            }
                            Text(
                                text = strings.duplicateMonthPaymentBlocked,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.totalDueLabel, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                        Text(
                            MoneyUtil.formatRs(MoneyUtil.toDbString(effectiveDueBd)),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                            color = if (effectiveDueBd > BigDecimal.ZERO) sem.overdue else sem.paid
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text(strings.feeAmount) },
                        enabled = !isDuplicateBlocked && !gymAccessState.isReadOnlyRestricted,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("payment_amount_input")
                    )
                    if (effectiveDueBd > BigDecimal.ZERO && !isDuplicateBlocked) {
                        FilledTonalButton(
                            onClick = { amount = MoneyUtil.toDbString(effectiveDueBd) },
                            enabled = !gymAccessState.isReadOnlyRestricted,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(strings.payFullDue, maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = discount,
                    onValueChange = { discount = it },
                    label = { Text(strings.discountAmount) },
                    enabled = !isDuplicateBlocked && !gymAccessState.isReadOnlyRestricted,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.remainingBalance, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                        Text(
                            MoneyUtil.formatRs(MoneyUtil.toDbString(remainingAfter)),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                            color = if (remainingAfter > BigDecimal.ZERO) sem.pending else sem.paid
                        )
                    }
                }

                IsoDatePickerField(
                    label = strings.paymentDate,
                    value = paymentDate,
                    onDateSelected = { paymentDate = it },
                    modifier = Modifier.fillMaxWidth(),
                    fieldTestTag = "payment_date_input"
                )

                Text(strings.transactionType, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf(
                        "payment" to strings.fullPayment,
                        "partial" to strings.partialPayment,
                        "refund" to strings.refund,
                        "adjustment" to strings.adjustment
                    )
                    items(types) { (key, label) ->
                        FilterChip(selected = txType == key, onClick = { txType = key }, label = { Text(label) })
                    }
                }

                Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val methods = listOf(
                        "cash" to strings.cash,
                        "bank_transfer" to strings.bankTransfer,
                        "card" to strings.card,
                        "other" to strings.otherMethod
                    )
                    items(methods) { (key, label) ->
                        FilterChip(selected = method == key, onClick = { method = key }, label = { Text(label) })
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.description) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (err != null) Text(err!!, color = c.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && !gymAccessState.isReadOnlyRestricted && !isDuplicateBlocked,
                onClick = {
                    if (gymAccessState.isReadOnlyRestricted) {
                        err = strings.subscriptionExpiredMessage
                        return@Button
                    }
                    if (isDuplicateBlocked) {
                        err = strings.duplicateMonthPaymentBlocked
                        return@Button
                    }
                    if (!MoneyUtil.isValidNonNegative(amount) || !MoneyUtil.isValidNonNegative(discount) || amtBd <= BigDecimal.ZERO) {
                        err = strings.authErrorInvalid
                        return@Button
                    }
                    err = null
                    isSubmitting = true
                    val shouldStartNewCycle = selectedSummary.needsNewMonthCycle && isPaymentOrPartial
                    onSubmit(
                        selectedSummary.member,
                        if (shouldStartNewCycle) null else selectedMembershipId,
                        amount,
                        discount,
                        txType,
                        method,
                        paymentDate,
                        description,
                        notes,
                        submissionKey,
                        shouldStartNewCycle,
                        if (shouldStartNewCycle) selectedPlanForNewCycle else null
                    ) { ok ->
                        isSubmitting = false
                        if (ok) onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_record_payment_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onPrimary)
                } else {
                    Text(strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

