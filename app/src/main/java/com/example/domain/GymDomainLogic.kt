package com.example.domain

import com.example.data.local.MemberEntity
import com.example.data.local.MemberMembershipEntity
import com.example.data.local.MemberPaymentEntity
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal
import java.math.RoundingMode

enum class EffectiveMemberStatus {
    ACTIVE,
    EXPIRING_SOON,
    EXPIRED,
    LEFT
}

enum class MemberPaymentStatus {
    PAID,
    PENDING,
    OVERDUE
}

enum class MonthlyFeeStatus {
    PAID,
    UNPAID
}

data class PaymentValidationResult(
    val allowed: Boolean,
    val reasonCode: String? = null
)

data class MemberFinancialSummary(
    val member: MemberEntity,
    val effectiveStatus: EffectiveMemberStatus,
    val paymentStatus: MemberPaymentStatus,
    val daysLeft: Int?,
    val isExpiringSoon: Boolean,
    val grossMembershipFees: BigDecimal,
    val totalMembershipDiscounts: BigDecimal,
    val totalMembershipFees: BigDecimal,
    val admissionFee: BigDecimal,
    val admissionFeeReceived: Boolean,
    val totalCharges: BigDecimal,
    val totalPaid: BigDecimal,
    val totalSettlementDiscounts: BigDecimal,
    val outstandingBalance: BigDecimal,
    val nextDueDate: String?,
    val currentBillingMonth: String = DateUtil.todayIso().take(7),
    val monthlyFeeStatus: MonthlyFeeStatus = MonthlyFeeStatus.UNPAID,
    val paidBillingMonths: Set<String> = emptySet(),
    val needsNewMonthCycle: Boolean = false
)

data class FeesDashboardMetrics(
    val collectedThisMonth: BigDecimal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
    val totalCollected: BigDecimal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
    val totalDueAndOverdue: BigDecimal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
    val overdueMembersCount: Int = 0,
    val pendingMembersCount: Int = 0,
    val paidMembersCount: Int = 0
)

data class MemberCounters(
    val total: Int = 0,
    val active: Int = 0,
    val paid: Int = 0,
    val pending: Int = 0,
    val overdue: Int = 0,
    val expired: Int = 0,
    val left: Int = 0
)

data class MemberProfileBundle(
    val member: MemberEntity,
    val summary: MemberFinancialSummary,
    val memberships: List<MemberMembershipEntity>,
    val payments: List<MemberPaymentEntity>
)

object GymDomainLogic {

    fun isLeftOrArchived(member: MemberEntity): Boolean =
        member.status.equals("left", ignoreCase = true) ||
            member.status.equals("archived", ignoreCase = true) ||
            member.isArchived

    fun computeEffectiveStatus(
        member: MemberEntity,
        todayIso: String = DateUtil.todayIso(),
        expiryAlertDays: Int = 7
    ): EffectiveMemberStatus {
        if (isLeftOrArchived(member)) return EffectiveMemberStatus.LEFT
        val expiry = member.membershipExpiryDate?.take(10)
        val daysLeft = daysBetween(todayIso, expiry)
        if (member.status.equals("expired", ignoreCase = true) || (daysLeft != null && daysLeft < 0)) {
            return EffectiveMemberStatus.EXPIRED
        }
        if (daysLeft != null && daysLeft in 0..expiryAlertDays) {
            return EffectiveMemberStatus.EXPIRING_SOON
        }
        return EffectiveMemberStatus.ACTIVE
    }

    fun daysBetween(fromIso: String, toIso: String?): Int? {
        if (toIso.isNullOrBlank()) return null
        return DateUtil.daysBetweenIsoDates(fromIso.take(10), toIso.take(10))
    }

    fun computeMemberFinancialSummary(
        member: MemberEntity,
        allMemberships: List<MemberMembershipEntity>,
        allPayments: List<MemberPaymentEntity>,
        todayIso: String = DateUtil.todayIso(),
        expiryAlertDays: Int = 7
    ): MemberFinancialSummary {
        val memberships = allMemberships
            .filter { it.memberId == member.id && it.deletedAt == null }
        val nonCancelledMemberships = memberships.filter { !it.status.equals("cancelled", ignoreCase = true) }

        val payments = allPayments
            .filter { it.memberId == member.id && it.deletedAt == null }

        var grossMembershipFees = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        var totalMembershipDiscounts = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        var totalMembershipFees = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)

        if (nonCancelledMemberships.isNotEmpty()) {
            for (ms in nonCancelledMemberships) {
                grossMembershipFees = grossMembershipFees.add(MoneyUtil.parse(ms.fee))
                totalMembershipDiscounts = totalMembershipDiscounts.add(MoneyUtil.parse(ms.discount))
                totalMembershipFees = totalMembershipFees.add(MoneyUtil.parse(ms.netFee))
            }
        } else if (!isLeftOrArchived(member)) {
            val fee = MoneyUtil.parse(member.feeAmount)
            val disc = MoneyUtil.parse(member.discountAmount)
            val net = fee.subtract(disc).coerceAtLeast(BigDecimal.ZERO)
            grossMembershipFees = fee
            totalMembershipDiscounts = disc
            totalMembershipFees = net
        }

        val admissionFee = MoneyUtil.parse(member.admissionFee)
        val totalCharges = totalMembershipFees.add(admissionFee)

        var totalPaid = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        var totalSettlementDiscounts = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        for (p in payments) {
            val amt = MoneyUtil.parse(p.amount)
            val disc = MoneyUtil.parse(p.discountAmount)
            if (p.transactionType.equals("refund", ignoreCase = true)) {
                totalPaid = totalPaid.subtract(amt)
            } else {
                totalPaid = totalPaid.add(amt)
                totalSettlementDiscounts = totalSettlementDiscounts.add(disc)
            }
        }
        val netPaidAndCredited = totalPaid.add(totalSettlementDiscounts)
        val outstandingBalance = totalCharges.subtract(netPaidAndCredited).coerceAtLeast(BigDecimal.ZERO)

        val effectiveStatus = computeEffectiveStatus(member, todayIso, expiryAlertDays)
        val daysLeft = daysBetween(todayIso, member.membershipExpiryDate)
        val isExpiringSoon = effectiveStatus == EffectiveMemberStatus.EXPIRING_SOON

        // Determine FIFO earliest unpaid cycle to accurately distinguish Pending vs Overdue
        val nextDueDate = resolveNextDueDate(
            member = member,
            nonCancelledMemberships = nonCancelledMemberships,
            admissionFee = admissionFee,
            netPaidAndCredited = netPaidAndCredited,
            outstandingBalance = outstandingBalance
        )

        val zeroScaled = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        val paymentStatus = when {
            outstandingBalance <= zeroScaled -> MemberPaymentStatus.PAID
            effectiveStatus == EffectiveMemberStatus.EXPIRED -> MemberPaymentStatus.OVERDUE
            nextDueDate != null && nextDueDate < todayIso -> MemberPaymentStatus.OVERDUE
            else -> MemberPaymentStatus.PENDING
        }

        val currentBillingMonth = DateUtil.billingMonthFromIso(todayIso)
        val positivePaidMonths = payments
            .filter { !it.transactionType.equals("refund", ignoreCase = true) && (MoneyUtil.parse(it.amount) > BigDecimal.ZERO || MoneyUtil.parse(it.discountAmount) > BigDecimal.ZERO) }
            .map { p ->
                p.billingMonth.ifBlank {
                    memberships.firstOrNull { it.id == p.membershipId }?.let { ms ->
                        ms.billingMonth.ifBlank { DateUtil.billingMonthFromIso(ms.startDate) }
                    } ?: DateUtil.billingMonthFromIso(p.paidDate.ifBlank { p.paidAt })
                }
            }
            .toSet()

        val latestNonCancelledExpiry = nonCancelledMemberships.maxOfOrNull { it.expiryDate.take(10) }
            ?: member.membershipExpiryDate?.take(10)
        val hasCoveringCurrentPeriod = latestNonCancelledExpiry != null && latestNonCancelledExpiry >= todayIso
        val needsNewMonthCycle = !isLeftOrArchived(member) &&
            outstandingBalance <= zeroScaled &&
            !hasCoveringCurrentPeriod &&
            currentBillingMonth !in positivePaidMonths

        val monthlyFeeStatus = if (outstandingBalance <= zeroScaled && !needsNewMonthCycle) {
            MonthlyFeeStatus.PAID
        } else {
            MonthlyFeeStatus.UNPAID
        }

        val paidMonthsFinal = if (outstandingBalance <= zeroScaled) {
            val activeCoveredMonths = nonCancelledMemberships.map {
                it.billingMonth.ifBlank { DateUtil.billingMonthFromIso(it.startDate) }
            }
            (positivePaidMonths + activeCoveredMonths).toSet()
        } else {
            positivePaidMonths - currentBillingMonth
        }

        return MemberFinancialSummary(
            member = member,
            effectiveStatus = effectiveStatus,
            paymentStatus = paymentStatus,
            daysLeft = daysLeft,
            isExpiringSoon = isExpiringSoon,
            grossMembershipFees = grossMembershipFees,
            totalMembershipDiscounts = totalMembershipDiscounts,
            totalMembershipFees = totalMembershipFees,
            admissionFee = admissionFee,
            admissionFeeReceived = member.admissionFeeReceived || (admissionFee > BigDecimal.ZERO && outstandingBalance == BigDecimal.ZERO),
            totalCharges = totalCharges,
            totalPaid = totalPaid.coerceAtLeast(BigDecimal.ZERO),
            totalSettlementDiscounts = totalSettlementDiscounts,
            outstandingBalance = outstandingBalance,
            nextDueDate = nextDueDate,
            currentBillingMonth = currentBillingMonth,
            monthlyFeeStatus = monthlyFeeStatus,
            paidBillingMonths = paidMonthsFinal,
            needsNewMonthCycle = needsNewMonthCycle
        )
    }

    fun validatePaymentAttempt(
        summary: MemberFinancialSummary,
        targetBillingMonth: String,
        transactionType: String,
        amount: BigDecimal,
        discount: BigDecimal = BigDecimal.ZERO
    ): PaymentValidationResult {
        if (amount <= BigDecimal.ZERO && discount <= BigDecimal.ZERO) {
            return PaymentValidationResult(allowed = false, reasonCode = "INVALID_PAYMENT_AMOUNT")
        }
        val normalizedType = transactionType.lowercase()
        if (normalizedType == "refund" || normalizedType == "adjustment") {
            return PaymentValidationResult(allowed = true)
        }
        val cleanMonth = DateUtil.billingMonthFromIso(targetBillingMonth)
        val isPaidAlready = summary.outstandingBalance <= BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) &&
            (!summary.needsNewMonthCycle || cleanMonth in summary.paidBillingMonths)
        if (isPaidAlready) {
            return PaymentValidationResult(allowed = false, reasonCode = "DUPLICATE_MONTHLY_PAYMENT")
        }
        return PaymentValidationResult(allowed = true)
    }

    private fun resolveNextDueDate(
        member: MemberEntity,
        nonCancelledMemberships: List<MemberMembershipEntity>,
        admissionFee: BigDecimal,
        netPaidAndCredited: BigDecimal,
        outstandingBalance: BigDecimal
    ): String? {
        if (outstandingBalance <= BigDecimal.ZERO) return null
        if (nonCancelledMemberships.isEmpty()) {
            return member.membershipExpiryDate?.take(10) ?: member.joinDate.take(10)
        }
        // Allocate paid amount FIFO across chronological memberships + admission fee
        val chronological = nonCancelledMemberships.sortedBy { it.startDate }
        var remainingCredit = netPaidAndCredited
        if (admissionFee > BigDecimal.ZERO) {
            if (member.admissionFeeReceived && remainingCredit >= admissionFee) {
                remainingCredit = remainingCredit.subtract(admissionFee)
            } else if (!member.admissionFeeReceived && chronological.isNotEmpty()) {
                // If admission fee wasn't marked received upfront, allocate credit after checking oldest cycles
            }
        }
        for (ms in chronological) {
            val net = MoneyUtil.parse(ms.netFee)
            if (remainingCredit >= net) {
                remainingCredit = remainingCredit.subtract(net)
            } else {
                return ms.expiryDate.take(10)
            }
        }
        return member.membershipExpiryDate?.take(10) ?: chronological.lastOrNull()?.expiryDate?.take(10)
    }

    fun computeFeesDashboardMetrics(
        summaries: List<MemberFinancialSummary>,
        payments: List<MemberPaymentEntity>,
        todayIso: String = DateUtil.todayIso()
    ): FeesDashboardMetrics {
        val monthStart = DateUtil.startOfMonthIso(todayIso)
        var collectedThisMonth = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        var totalCollected = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)

        for (p in payments.filter { it.deletedAt == null }) {
            val amt = MoneyUtil.parse(p.amount)
            val signed = if (p.transactionType.equals("refund", ignoreCase = true)) amt.negate() else amt
            totalCollected = totalCollected.add(signed)
            val paidDate = p.paidDate.ifBlank { p.paidAt.take(10) }
            if (paidDate in monthStart..todayIso) {
                collectedThisMonth = collectedThisMonth.add(signed)
            }
        }

        var totalDueAndOverdue = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        var overdueCount = 0
        var pendingCount = 0
        var paidCount = 0

        for (s in summaries) {
            if (s.effectiveStatus == EffectiveMemberStatus.LEFT && s.outstandingBalance <= BigDecimal.ZERO) {
                continue
            }
            if (s.outstandingBalance > BigDecimal.ZERO) {
                totalDueAndOverdue = totalDueAndOverdue.add(s.outstandingBalance)
            }
            when (s.paymentStatus) {
                MemberPaymentStatus.OVERDUE -> overdueCount++
                MemberPaymentStatus.PENDING -> pendingCount++
                MemberPaymentStatus.PAID -> if (s.effectiveStatus != EffectiveMemberStatus.LEFT) paidCount++
            }
        }

        return FeesDashboardMetrics(
            collectedThisMonth = collectedThisMonth.coerceAtLeast(BigDecimal.ZERO),
            totalCollected = totalCollected.coerceAtLeast(BigDecimal.ZERO),
            totalDueAndOverdue = totalDueAndOverdue,
            overdueMembersCount = overdueCount,
            pendingMembersCount = pendingCount,
            paidMembersCount = paidCount
        )
    }

    fun computeMemberCounters(summaries: List<MemberFinancialSummary>): MemberCounters {
        var total = 0
        var active = 0
        var paid = 0
        var pending = 0
        var overdue = 0
        var expired = 0
        var left = 0

        for (s in summaries) {
            total++
            when (s.effectiveStatus) {
                EffectiveMemberStatus.ACTIVE, EffectiveMemberStatus.EXPIRING_SOON -> active++
                EffectiveMemberStatus.EXPIRED -> expired++
                EffectiveMemberStatus.LEFT -> left++
            }
            if (s.effectiveStatus != EffectiveMemberStatus.LEFT) {
                when (s.paymentStatus) {
                    MemberPaymentStatus.PAID -> paid++
                    MemberPaymentStatus.PENDING -> pending++
                    MemberPaymentStatus.OVERDUE -> overdue++
                }
            } else if (s.outstandingBalance > BigDecimal.ZERO) {
                overdue++
            }
        }
        return MemberCounters(
            total = total,
            active = active,
            paid = paid,
            pending = pending,
            overdue = overdue,
            expired = expired,
            left = left
        )
    }

    fun computeRenewalStartDate(previousExpiryIso: String?, todayIso: String = DateUtil.todayIso()): String {
        val prev = previousExpiryIso?.take(10)
        return if (!prev.isNullOrBlank() && prev >= todayIso) {
            DateUtil.addDaysToIso(prev, 1)
        } else {
            todayIso
        }
    }
}
