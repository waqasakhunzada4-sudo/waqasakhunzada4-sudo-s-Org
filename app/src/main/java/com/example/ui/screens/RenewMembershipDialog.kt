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
import com.example.data.local.MembershipPlanEntity
import com.example.domain.EffectiveMemberStatus
import com.example.domain.GymAccessPolicy
import com.example.domain.GymAccessState
import com.example.domain.GymAccessTier
import com.example.domain.GymDomainLogic
import com.example.domain.MemberFinancialSummary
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
fun RenewMembershipDialog(
    member: MemberEntity,
    summary: MemberFinancialSummary,
    plans: List<MembershipPlanEntity>,
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    onNavigateSubscription: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirmRenew: (
        plan: MembershipPlanEntity?,
        startDate: String,
        expiryDate: String,
        feeAmount: String,
        discountAmount: String,
        paymentAmount: String,
        paymentMethod: String,
        notes: String,
        submissionKey: String,
        done: (Boolean) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()

    var selectedPlan by remember {
        mutableStateOf(plans.firstOrNull { it.id == member.planId } ?: plans.firstOrNull())
    }
    var startDate by remember {
        mutableStateOf(GymDomainLogic.computeRenewalStartDate(member.membershipExpiryDate))
    }
    var expiryDate by remember {
        mutableStateOf(DateUtil.addDaysToIso(startDate, selectedPlan?.durationDays ?: 30))
    }
    var feeAmount by remember {
        mutableStateOf(selectedPlan?.fee ?: member.feeAmount.ifBlank { "3000.00" })
    }
    var discountAmount by remember { mutableStateOf("0.00") }
    var paymentAmount by remember {
        mutableStateOf(selectedPlan?.fee ?: member.feeAmount.ifBlank { "3000.00" })
    }
    var paymentMethod by remember { mutableStateOf("cash") }
    var notes by remember { mutableStateOf("") }
    val submissionKey = remember { UUID.randomUUID().toString() }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val feeBd = MoneyUtil.parse(feeAmount)
    val discBd = MoneyUtil.parse(discountAmount)
    val netRenewal = feeBd.subtract(discBd).coerceAtLeast(BigDecimal.ZERO)
    val priorOutstanding = summary.outstandingBalance
    val totalDueIncludingRenewal = priorOutstanding.add(netRenewal)
    val payBd = MoneyUtil.parse(paymentAmount)
    val remainingAfter = totalDueIncludingRenewal.subtract(payBd).coerceAtLeast(BigDecimal.ZERO)

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = c.elevatedCard,
        title = {
            Column {
                Text(strings.renewMembership, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text(member.fullName, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val reactivationBlockedByLimit = gymAccessState.isFreePlan &&
                    gymAccessState.isFreeLimitReached &&
                    !GymAccessPolicy.isActiveRealMember(member)
                val renewalBlocked = gymAccessState.isReadOnlyRestricted || reactivationBlockedByLimit

                if (renewalBlocked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.errorContainer,
                        border = BorderStroke(1.dp, c.error)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (gymAccessState.isReadOnlyRestricted) strings.subscriptionExpiredMessage else strings.freeLimitReachedMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.error
                            )
                            if (onNavigateSubscription != null) {
                                TextButton(onClick = { onDismiss(); onNavigateSubscription() }) {
                                    Text(strings.upgradeRenew)
                                }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.statusLabel, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            val (stText, stColor, stBg) = when (summary.effectiveStatus) {
                                EffectiveMemberStatus.EXPIRED -> Triple(strings.expiredMemberships, sem.expired, sem.expiredContainer)
                                EffectiveMemberStatus.LEFT -> Triple(strings.leftLabel, sem.left, sem.leftContainer)
                                else -> Triple(strings.filterActive, sem.active, sem.activeContainer)
                            }
                            StatusPill(stText, stColor, stBg)
                        }
                        if (priorOutstanding > BigDecimal.ZERO) {
                            Text(
                                "${strings.outstandingBalance}: ${MoneyUtil.formatRs(MoneyUtil.toDbString(priorOutstanding))}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = sem.overdue
                            )
                        }
                    }
                }

                if (plans.isNotEmpty()) {
                    Text(strings.membershipPlan, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(plans, key = { it.id }) { plan ->
                            FilterChip(
                                selected = selectedPlan?.id == plan.id,
                                onClick = {
                                    selectedPlan = plan
                                    feeAmount = plan.fee
                                    paymentAmount = plan.fee
                                    expiryDate = DateUtil.addDaysToIso(startDate, plan.durationDays)
                                },
                                label = { Text("${plan.name} (${MoneyUtil.formatRs(plan.fee)})") }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsoDatePickerField(
                        label = strings.startDate,
                        value = startDate,
                        onDateSelected = { newStart ->
                            startDate = newStart
                            selectedPlan?.let { p ->
                                expiryDate = DateUtil.addDaysToIso(newStart, p.durationDays)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        fieldTestTag = "renew_start_date"
                    )
                    IsoDatePickerField(
                        label = strings.expiryDate,
                        value = expiryDate,
                        onDateSelected = { expiryDate = it },
                        modifier = Modifier.weight(1f),
                        fieldTestTag = "renew_expiry_date"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = feeAmount,
                        onValueChange = { feeAmount = it },
                        label = { Text(strings.feeAmount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("renew_fee_input")
                    )
                    OutlinedTextField(
                        value = discountAmount,
                        onValueChange = { discountAmount = it },
                        label = { Text(strings.discountAmount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = paymentAmount,
                        onValueChange = { paymentAmount = it },
                        label = { Text(strings.initialPayment) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("renew_payment_input")
                    )
                    FilledTonalButton(
                        onClick = { paymentAmount = MoneyUtil.toDbString(totalDueIncludingRenewal) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(strings.payFullDue, maxLines = 1)
                    }
                }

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

                Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val methods = listOf(
                        "cash" to strings.cash,
                        "bank_transfer" to strings.bankTransfer,
                        "card" to strings.card,
                        "other" to strings.otherMethod
                    )
                    items(methods) { (key, label) ->
                        FilterChip(
                            selected = paymentMethod == key,
                            onClick = { paymentMethod = key },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(validationError!!, color = c.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            val reactivationBlocked = gymAccessState.isFreePlan &&
                gymAccessState.isFreeLimitReached &&
                !GymAccessPolicy.isActiveRealMember(member)
            val renewalBlocked = gymAccessState.isReadOnlyRestricted || reactivationBlocked
            Button(
                enabled = !isSubmitting && !renewalBlocked,
                onClick = {
                    if (!MoneyUtil.isValidNonNegative(feeAmount) ||
                        !MoneyUtil.isValidNonNegative(discountAmount) ||
                        !MoneyUtil.isValidNonNegative(paymentAmount) ||
                        expiryDate < startDate
                    ) {
                        validationError = strings.authErrorInvalid
                        return@Button
                    }
                    validationError = null
                    isSubmitting = true
                    onConfirmRenew(
                        selectedPlan, startDate, expiryDate, feeAmount, discountAmount,
                        paymentAmount, paymentMethod, notes, submissionKey
                    ) { ok ->
                        isSubmitting = false
                        if (ok) onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_renew_membership_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onPrimary)
                } else {
                    Text(strings.renewMembership)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
