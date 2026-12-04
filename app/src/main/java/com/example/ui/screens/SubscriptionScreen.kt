package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.remote.InviteValidationResultDto
import com.example.domain.GymAccessPolicy
import com.example.domain.GymAccessState
import com.example.domain.GymAccessTier
import com.example.domain.SubscriptionPricingBreakdown
import com.example.domain.SubscriptionPricingEngine
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.MoneyUtil
import java.math.BigDecimal

@Composable
fun SubscriptionScreen(
    gym: GymEntity?,
    totalRegisteredMembers: Int,
    gymAccessState: GymAccessState = GymAccessPolicy.evaluateCount(gym, totalRegisteredMembers),
    publicPlans: List<PlatformPlanEntity>,
    appSettings: AppSettingsEntity?,
    requests: List<SubscriptionRequestEntity>,
    inviteValidation: InviteValidationResultDto?,
    validatingInvite: Boolean,
    isOnline: Boolean,
    onApplyInviteCode: (code: String, planId: String?) -> Unit,
    onClearInviteCode: () -> Unit,
    onSubmitBankTransfer: (
        plan: PlatformPlanEntity,
        payerName: String,
        payerPhone: String,
        receiptUri: Uri,
        appliedInviteCode: String?,
        pricing: SubscriptionPricingBreakdown,
        onComplete: (String) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val copySingleField: (String) -> Unit = { exactText ->
        clipboard.setText(AnnotatedString(exactText))
        Toast.makeText(context, strings.copiedSuccessfully, Toast.LENGTH_SHORT).show()
    }

    val effectivePlans = remember(publicPlans) {
        if (publicPlans.isNotEmpty()) publicPlans else listOf(
            PlatformPlanEntity(
                id = "standard_plan_cached",
                code = "standard_plan",
                name = "Standard Monthly",
                billingCycle = "monthly",
                originalPrice = "8000.00",
                firstPaymentAmount = "8000.00",
                monthlyFeeAmount = "3000.00",
                discountPercentage = "0.00",
                durationDays = 30,
                isPublic = true,
                isActive = true,
                description = "Standard monthly subscription"
            ),
            PlatformPlanEntity(
                id = "standard_annual_cached",
                code = "standard_annual",
                name = "Standard Annual",
                billingCycle = "annual",
                originalPrice = "36000.00",
                firstPaymentAmount = "25000.00",
                monthlyFeeAmount = "0.00",
                discountPercentage = "30.56",
                durationDays = 365,
                isPublic = true,
                isActive = true,
                description = "12 months advance payment"
            )
        )
    }

    var selectedPlanId by remember(effectivePlans, gym?.currentPlanId) {
        mutableStateOf(
            effectivePlans.firstOrNull { it.id == gym?.currentPlanId }?.id ?: effectivePlans.first().id
        )
    }
    val selectedPlan = effectivePlans.firstOrNull { it.id == selectedPlanId } ?: effectivePlans.first()

    var inviteCodeInput by remember { mutableStateOf("") }
    // CRITICAL RULE: Payer Name and Payer Phone start BLANK — never prefilled with Super Admin details.
    var payerName by remember { mutableStateOf("") }
    var payerPhone by remember { mutableStateOf("") }
    var selectedReceiptUri by remember { mutableStateOf<Uri?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) selectedReceiptUri = uri }
    )

    val pricing = remember(selectedPlan, gym, inviteValidation) {
        SubscriptionPricingEngine.calculatePricing(selectedPlan, gym, inviteValidation)
    }
    val isActiveAnnual = remember(gym) { SubscriptionPricingEngine.isActiveAnnualPlan(gym) }
    val lockedMonthlyDisplay = gym?.lockedMonthlyFeeAmount
        ?.takeIf { gym.hasCompletedFirstPayment }
        ?: selectedPlan.monthlyFeeAmount

    val currentPlanObj = effectivePlans.firstOrNull { it.id == gym?.currentPlanId } ?: selectedPlan

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Current subscription status & locked pricing / annual active card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.border else c.primary.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.currentSubscription, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                gym?.lockedPlanName?.takeIf { !it.isNullOrBlank() } ?: currentPlanObj.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.primaryGlow
                            )
                        }
                        val (statusLabel, color, bg) = when (gymAccessState.tier) {
                            GymAccessTier.FREE -> Triple(strings.freePlanBadge.uppercase(), c.primaryGlow, c.primaryContainer)
                            GymAccessTier.PAID_ACTIVE -> Triple("ACTIVE", sem.active, sem.activeContainer)
                            GymAccessTier.EXPIRED -> Triple("EXPIRED", c.error, c.errorContainer)
                            GymAccessTier.PAUSED -> Triple("PAUSED", c.error, c.errorContainer)
                            GymAccessTier.BLOCKED -> Triple("BLOCKED", c.error, c.errorContainer)
                        }
                        StatusPill(statusLabel, color, bg)
                    }
                    HorizontalDivider(color = c.divider)

                    if (isActiveAnnual) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = sem.paidContainer,
                            border = BorderStroke(1.dp, sem.paid)
                        ) {
                            Text(
                                text = "${strings.activeAnnualUntil} ${gym?.subscriptionExpiresAt?.take(10) ?: "-"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = sem.paid,
                                modifier = Modifier.fillMaxWidth().padding(10.dp)
                            )
                        }
                    } else if (gym?.hasCompletedFirstPayment == true) {
                        // First payment completed — NEVER show or charge First Payment again
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.monthlyRenewal, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Text(
                                MoneyUtil.formatRs(lockedMonthlyDisplay),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.firstPayment, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Text(MoneyUtil.formatRs(currentPlanObj.firstPaymentAmount), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = c.textPrimary)
                        }
                        if (MoneyUtil.parse(currentPlanObj.monthlyFeeAmount) > BigDecimal.ZERO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.monthlyRenewal, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                Text(MoneyUtil.formatRs(currentPlanObj.monthlyFeeAmount), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = c.textPrimary)
                            }
                        }
                    }

                    if (!gym?.lockedInviteCode.isNullOrBlank()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.appliedCodeLabel, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Text(gym!!.lockedInviteCode!!, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = sem.paid)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.renewalDate, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        Text(gym?.subscriptionExpiresAt?.take(10) ?: "-", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.memberLimitUsage, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        val limitUsageText = when {
                            gymAccessState.isFreePlan ->
                                "${gymAccessState.activeRealMemberCount} / ${GymAccessPolicy.FREE_MEMBER_LIMIT} (${strings.freePlanBadge})"
                            gymAccessState.isPaidActive ->
                                "${gymAccessState.activeRealMemberCount} (${strings.unlimitedMembers})"
                            else ->
                                "$totalRegisteredMembers (${strings.readOnlyExpiredNotice})"
                        }
                        Text(limitUsageText, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    }
                    Text(strings.manualApprovalNotice, style = MaterialTheme.typography.bodySmall, color = c.info)
                }
            }
        }

        // Active public plans selector (switching between Monthly & Annual recalculates WITHOUT clearing valid invite code)
        item {
            Text(strings.availablePlans, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        }
        items(effectivePlans, key = { it.id }) { plan ->
            val selected = selectedPlan.id == plan.id
            val cardPricing = remember(plan, gym, inviteValidation) {
                SubscriptionPricingEngine.calculatePricing(plan, gym, inviteValidation)
            }
            val cycleLabel = when (cardPricing.billingCycle) {
                "annual" -> strings.annualCycleLabel
                "custom" -> strings.customCycleLabel
                else -> strings.monthlyCycleLabel
            }

            Surface(
                onClick = { selectedPlanId = plan.id },
                shape = RoundedCornerShape(16.dp),
                color = if (selected) c.primaryContainer else c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.border),
                modifier = Modifier.testTag("subscription_plan_${plan.code}")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(plan.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                StatusPill(cycleLabel, c.primaryGlow, c.surface)
                                if (cardPricing.discountPercentage > BigDecimal.ZERO) {
                                    StatusPill(
                                        "${SubscriptionPricingEngine.formatPercent(cardPricing.discountPercentage)} ${strings.discountBadge}",
                                        sem.paid,
                                        sem.paidContainer
                                    )
                                }
                            }
                            if (plan.description.isNotBlank()) {
                                Text(plan.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                        }
                        RadioButton(selected = selected, onClick = { selectedPlanId = plan.id })
                    }

                    HorizontalDivider(color = c.divider)

                    if (cardPricing.isAnnualOneTimeOnly) {
                        if (cardPricing.savingsAmount > BigDecimal.ZERO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.originalPrice, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                Text(
                                    MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.originalPrice)),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    color = c.textMuted
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.finalPrice, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.finalPayableNow)),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = sem.paid
                            )
                        }
                        if (cardPricing.savingsAmount > BigDecimal.ZERO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.youSave, style = MaterialTheme.typography.labelMedium, color = sem.paid)
                                Text(
                                    MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.savingsAmount)),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                    color = sem.paid
                                )
                            }
                        }
                        Text(strings.oneTimeAnnualNote, style = MaterialTheme.typography.labelSmall, color = c.info)
                    } else if (cardPricing.isRenewalMode) {
                        if (cardPricing.savingsAmount > BigDecimal.ZERO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.originalPrice, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                Text(
                                    MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.originalPrice)),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    color = c.textMuted
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.monthlyRenewal, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.effectiveMonthlyRenewal)),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = sem.paid
                            )
                        }
                        Text(strings.monthlyRenewalOnlyNote, style = MaterialTheme.typography.labelSmall, color = c.info)
                    } else {
                        if (cardPricing.savingsAmount > BigDecimal.ZERO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.originalPrice, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                Text(
                                    MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.originalPrice)),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    color = c.textMuted
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.firstPaymentLabel, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.finalPayableNow)),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = sem.paid
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.monthlyFeeLabel, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            val monthlyText = if (cardPricing.originalMonthlyRenewal > cardPricing.effectiveMonthlyRenewal) {
                                "${MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.effectiveMonthlyRenewal))} (was ${MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.originalMonthlyRenewal))})"
                            } else {
                                MoneyUtil.formatRs(MoneyUtil.toDbString(cardPricing.effectiveMonthlyRenewal))
                            }
                            Text(
                                monthlyText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = c.textPrimary
                            )
                        }
                    }
                }
            }
        }

        // Hidden invitation code entry field (recalculates cleanly across Monthly/Annual switches)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.inviteCodeLabel, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = inviteCodeInput,
                            onValueChange = {
                                inviteCodeInput = it
                                if (inviteValidation != null) onClearInviteCode()
                            },
                            placeholder = { Text(strings.inviteCodeHint) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("invite_code_input")
                        )
                        Spacer(Modifier.width(8.dp))
                        if (inviteValidation?.valid == true) {
                            OutlinedButton(
                                onClick = {
                                    inviteCodeInput = ""
                                    onClearInviteCode()
                                },
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder(),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_invite_button")
                            ) { Text(strings.removeCode) }
                        } else {
                            Button(
                                onClick = { onApplyInviteCode(inviteCodeInput, selectedPlan.id) },
                                enabled = !validatingInvite && inviteCodeInput.isNotBlank() && isOnline,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("apply_invite_button")
                            ) {
                                if (validatingInvite) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = c.onPrimary, strokeWidth = 2.dp)
                                } else {
                                    Text(strings.applyCode)
                                }
                            }
                        }
                    }
                    if (inviteValidation != null) {
                        Text(
                            text = inviteValidation.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (inviteValidation.valid) sem.paid else c.error
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(strings.finalAmountDue, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            if (pricing.savingsAmount > BigDecimal.ZERO) {
                                Text(
                                    "${strings.youSave}: ${MoneyUtil.formatRs(MoneyUtil.toDbString(pricing.savingsAmount))} (${SubscriptionPricingEngine.formatPercent(pricing.discountPercentage)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.paid
                                )
                            }
                        }
                        Text(
                            MoneyUtil.formatRs(MoneyUtil.toDbString(pricing.finalPayableNow)),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                            color = sem.paid
                        )
                    }
                }
            }
        }

        // Official Bank Account Details Card
        item {
            val settings = appSettings ?: AppSettingsEntity()
            val acctNum = settings.resolvedAccountNumber()
            val iban = settings.resolvedIban()
            val branch = settings.resolvedBranchName()
            val hasAnyBankDetail = settings.bankName.isNotBlank() ||
                settings.accountTitle.isNotBlank() ||
                acctNum.isNotBlank() ||
                iban.isNotBlank()

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surface,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.testTag("official_bank_details_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = c.primaryGlow)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.bankTransferDetails, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                    }
                    if (!hasAnyBankDetail) {
                        Text(
                            text = strings.statusOffline,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    } else {
                        CopyableBankFieldRow(
                            label = strings.accountTitle,
                            value = settings.accountTitle,
                            copyContentDescription = "${strings.copyLabel} ${strings.accountTitle}",
                            testTagPrefix = "bank_account_title",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.bankName,
                            value = settings.bankName,
                            copyContentDescription = "${strings.copyLabel} ${strings.bankName}",
                            testTagPrefix = "bank_name",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.accountNumber,
                            value = acctNum,
                            copyContentDescription = "${strings.copyLabel} ${strings.accountNumber}",
                            isMonospace = true,
                            testTagPrefix = "bank_account_number",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.ibanLabel,
                            value = iban,
                            copyContentDescription = "${strings.copyLabel} ${strings.ibanLabel}",
                            isMonospace = true,
                            testTagPrefix = "bank_iban",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.branchName,
                            value = branch,
                            copyContentDescription = "${strings.copyLabel} ${strings.branchName}",
                            testTagPrefix = "bank_branch",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.transferInstructions,
                            value = settings.branchReferenceInstructions,
                            copyContentDescription = "${strings.copyLabel} ${strings.transferInstructions}",
                            testTagPrefix = "bank_instructions",
                            onCopy = copySingleField
                        )
                        CopyableBankFieldRow(
                            label = strings.supportContact,
                            value = settings.supportContact,
                            copyContentDescription = "${strings.copyLabel} ${strings.supportContact}",
                            isMonospace = true,
                            testTagPrefix = "bank_support",
                            onCopy = copySingleField
                        )
                    }
                }
            }
        }

        // Customer Payer Details & Receipt Upload Form (hidden if already on active 12-month Annual plan unless submitting renewal near expiry)
        if (!isActiveAnnual) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (gym != null && gym.phone.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    payerName = gym.name
                                    payerPhone = gym.phone
                                },
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.copyGymProfileDetails)
                            }
                        }

                        OutlinedTextField(
                            value = payerName,
                            onValueChange = { payerName = it },
                            label = { Text(strings.payerNameLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("payer_name_input")
                        )
                        OutlinedTextField(
                            value = payerPhone,
                            onValueChange = { payerPhone = it },
                            label = { Text(strings.payerPhoneLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("payer_phone_input")
                        )

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = secondaryButtonColors(),
                            border = secondaryButtonBorder(),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_receipt_button")
                        ) {
                            Icon(
                                if (selectedReceiptUri != null) Icons.Filled.CheckCircle else Icons.Filled.UploadFile,
                                contentDescription = null,
                                tint = if (selectedReceiptUri != null) sem.paid else c.primaryGlow
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (selectedReceiptUri != null) strings.receiptAttached else strings.selectReceiptImage)
                        }

                        if (formError != null) {
                            Text(formError!!, color = c.error, style = MaterialTheme.typography.bodySmall)
                        }

                        Button(
                            onClick = {
                                if (payerName.trim().length < 2 || payerPhone.trim().length < 6 || selectedReceiptUri == null) {
                                    formError = strings.authErrorInvalid
                                    return@Button
                                }
                                if (selectedPlan.id.endsWith("_cached")) {
                                    formError = "Sync online first to load active platform plan ID"
                                    return@Button
                                }
                                formError = null
                                submitting = true
                                onSubmitBankTransfer(
                                    selectedPlan,
                                    payerName,
                                    payerPhone,
                                    selectedReceiptUri!!,
                                    pricing.appliedInviteCode,
                                    pricing
                                ) {
                                    submitting = false
                                    payerName = ""
                                    payerPhone = ""
                                    selectedReceiptUri = null
                                    inviteCodeInput = ""
                                }
                            },
                            enabled = !submitting,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_bank_transfer_btn")
                        ) {
                            if (submitting) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = c.onPrimary, strokeWidth = 2.dp)
                            } else {
                                Text(strings.submitPaymentRequest)
                            }
                        }
                    }
                }
            }
        }

        // Payment Request History
        item {
            Text(strings.paymentHistory, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        }
        items(requests, key = { it.id }) { req ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            MoneyUtil.formatRs(req.expectedAmount),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = c.textPrimary
                        )
                        val (stText, stColor, stBg) = when (req.status) {
                            "approved" -> Triple("APPROVED", sem.paid, sem.paidContainer)
                            "rejected" -> Triple("REJECTED", c.error, c.errorContainer)
                            "resubmission_required" -> Triple("RESUBMIT", c.warning, c.warningContainer)
                            "local_draft" -> Triple(strings.pendingUploadSubmission, c.info, c.infoContainer)
                            else -> Triple("PENDING REVIEW", c.primaryGlow, c.primaryContainer)
                        }
                        StatusPill(stText, stColor, stBg)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${req.planName.ifBlank { req.billingCycle.uppercase() }} • ${req.payerName} • ${req.payerPhone}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    if (!req.appliedInviteCode.isNullOrBlank()) {
                        Text("${strings.appliedCodeLabel}: ${req.appliedInviteCode}", style = MaterialTheme.typography.labelSmall, color = c.info)
                    }
                    if (!req.reviewerNotes.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Note: ${req.reviewerNotes}", style = MaterialTheme.typography.bodySmall, color = c.warning)
                    }
                }
            }
        }
    }
}
