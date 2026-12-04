package com.example.domain

import com.example.data.local.GymEntity
import com.example.data.local.PlatformPlanEntity
import com.example.data.remote.InviteValidationResultDto
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal
import java.math.RoundingMode

data class SubscriptionPricingBreakdown(
    val planId: String,
    val planCode: String,
    val planName: String,
    val billingCycle: String, // "monthly", "annual", "custom"
    val durationDays: Int,
    val isRenewalMode: Boolean,
    val showFirstPaymentSection: Boolean,
    val originalPrice: BigDecimal,
    val finalPayableNow: BigDecimal,
    val originalMonthlyRenewal: BigDecimal,
    val effectiveMonthlyRenewal: BigDecimal,
    val discountPercentage: BigDecimal,
    val savingsAmount: BigDecimal,
    val appliedInviteCode: String?,
    val isAnnualOneTimeOnly: Boolean
)

object SubscriptionPricingEngine {

    private val ONE_HUNDRED = BigDecimal("100")

    fun computeNetProfit(
        totalCollectedFees: BigDecimal,
        totalExpenses: BigDecimal
    ): BigDecimal = totalCollectedFees.subtract(totalExpenses).setScale(2, RoundingMode.HALF_UP)

    fun computeNetProfitString(
        totalCollectedFees: String?,
        totalExpenses: String?
    ): String = MoneyUtil.toDbString(
        computeNetProfit(MoneyUtil.parse(totalCollectedFees), MoneyUtil.parse(totalExpenses))
    )

    fun isActiveAnnualPlan(
        gym: GymEntity?,
        nowIso: String = DateUtil.nowIsoTimestamp()
    ): Boolean {
        if (gym == null) return false
        if (!gym.subscriptionStatus.equals("active", ignoreCase = true)) return false
        if (!gym.subscriptionBillingCycle.equals("annual", ignoreCase = true)) return false
        val expiresAt = gym.subscriptionExpiresAt?.trim().orEmpty()
        if (expiresAt.isBlank()) return false
        // Compare ISO date/timestamp cleanly
        return expiresAt.take(10) >= nowIso.take(10)
    }

    fun calculatePricing(
        plan: PlatformPlanEntity,
        gym: GymEntity?,
        invite: InviteValidationResultDto?
    ): SubscriptionPricingBreakdown {
        val cycle = plan.billingCycle.lowercase().ifBlank {
            if (plan.durationDays >= 360 || plan.code.contains("annual", ignoreCase = true)) "annual" else "monthly"
        }
        val isAnnual = cycle == "annual"
        val validInvite = invite?.takeIf { it.valid && (it.planId == null || it.planId == plan.id) }
        val hasCompletedFirst = gym?.hasCompletedFirstPayment == true
        val isRenewalMode = hasCompletedFirst && !isAnnual

        val planOriginalFirst = MoneyUtil.parse(plan.originalPrice).let {
            if (it > BigDecimal.ZERO) it else MoneyUtil.parse(plan.firstPaymentAmount)
        }
        val planFirst = MoneyUtil.parse(plan.firstPaymentAmount)
        val planMonthly = MoneyUtil.parse(plan.monthlyFeeAmount)

        if (isAnnual) {
            val baseOriginalAnnual = if (planOriginalFirst > BigDecimal.ZERO) {
                planOriginalFirst
            } else {
                MoneyUtil.parse(validInvite?.annualOriginalPrice ?: "36000.00")
            }
            val finalAnnual = if (validInvite != null) {
                val explicitAnnual = validInvite.annualFinalPrice?.let { MoneyUtil.parse(it) }
                val pct = MoneyUtil.parse(validInvite.discountPercentage)
                when {
                    explicitAnnual != null && explicitAnnual > BigDecimal.ZERO -> explicitAnnual
                    pct > BigDecimal.ZERO -> baseOriginalAnnual.multiply(ONE_HUNDRED.subtract(pct))
                        .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP)
                        .coerceAtLeast(BigDecimal.ZERO)
                    else -> planFirst
                }
            } else {
                planFirst
            }
            val savings = baseOriginalAnnual.subtract(finalAnnual).coerceAtLeast(BigDecimal.ZERO)
            val discountPct = if (baseOriginalAnnual > BigDecimal.ZERO && savings > BigDecimal.ZERO) {
                savings.multiply(ONE_HUNDRED).divide(baseOriginalAnnual, 2, RoundingMode.HALF_UP)
            } else {
                MoneyUtil.parse(plan.discountPercentage)
            }
            return SubscriptionPricingBreakdown(
                planId = plan.id,
                planCode = plan.code,
                planName = plan.name,
                billingCycle = "annual",
                durationDays = plan.durationDays.coerceAtLeast(365),
                isRenewalMode = false,
                showFirstPaymentSection = false,
                originalPrice = baseOriginalAnnual,
                finalPayableNow = finalAnnual,
                originalMonthlyRenewal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                effectiveMonthlyRenewal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                discountPercentage = discountPct,
                savingsAmount = savings,
                appliedInviteCode = validInvite?.code,
                isAnnualOneTimeOnly = true
            )
        }

        // Monthly or Custom recurring plan
        val lockedMonthly = gym?.lockedMonthlyFeeAmount?.let { MoneyUtil.parse(it) }
        val lockedCode = gym?.lockedInviteCode?.takeIf { it.isNotBlank() }

        val effectiveMonthly = when {
            validInvite != null -> MoneyUtil.parse(validInvite.monthlyRenewalAmount ?: validInvite.monthlyFeeAmount)
            isRenewalMode && lockedMonthly != null && (gym?.currentPlanId == plan.id || lockedCode != null) -> lockedMonthly
            else -> planMonthly
        }

        val effectiveFirst = when {
            validInvite != null -> MoneyUtil.parse(validInvite.monthlyFirstPayment ?: validInvite.firstPaymentAmount)
            else -> planFirst
        }

        val originalTarget = if (isRenewalMode) planMonthly else planOriginalFirst
        val finalPayableNow = if (isRenewalMode) effectiveMonthly else effectiveFirst
        val savings = originalTarget.subtract(finalPayableNow).coerceAtLeast(BigDecimal.ZERO)
        val discountPct = if (originalTarget > BigDecimal.ZERO && savings > BigDecimal.ZERO) {
            savings.multiply(ONE_HUNDRED).divide(originalTarget, 2, RoundingMode.HALF_UP)
        } else if (!isRenewalMode) {
            MoneyUtil.parse(plan.discountPercentage)
        } else {
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        }

        return SubscriptionPricingBreakdown(
            planId = plan.id,
            planCode = plan.code,
            planName = plan.name,
            billingCycle = cycle,
            durationDays = plan.durationDays,
            isRenewalMode = isRenewalMode,
            showFirstPaymentSection = !isRenewalMode,
            originalPrice = originalTarget,
            finalPayableNow = finalPayableNow,
            originalMonthlyRenewal = planMonthly,
            effectiveMonthlyRenewal = effectiveMonthly,
            discountPercentage = discountPct,
            savingsAmount = savings,
            appliedInviteCode = validInvite?.code ?: if (isRenewalMode) lockedCode else null,
            isAnnualOneTimeOnly = false
        )
    }

    fun formatPercent(pct: BigDecimal): String {
        val scaled = pct.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return "${scaled.toPlainString()}%"
    }
}
