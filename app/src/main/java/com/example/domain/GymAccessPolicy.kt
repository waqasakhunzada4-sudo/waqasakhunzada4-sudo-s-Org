package com.example.domain

import com.example.data.local.GymEntity
import com.example.data.local.MemberEntity
import com.example.util.DateUtil

enum class GymAccessTier {
    FREE,
    PAID_ACTIVE,
    EXPIRED,
    PAUSED,
    BLOCKED
}

data class GymAccessState(
    val tier: GymAccessTier = GymAccessTier.FREE,
    val activeRealMemberCount: Int = 0,
    val memberLimit: Int? = GymAccessPolicy.FREE_MEMBER_LIMIT,
    val remainingFreeSlots: Int? = GymAccessPolicy.FREE_MEMBER_LIMIT,
    val isFreeLimitReached: Boolean = false,
    val canAddNewMember: Boolean = true,
    val canCollectFees: Boolean = true,
    val canRenewMemberships: Boolean = true,
    val canMutateMemberRecords: Boolean = true,
    val expiresAtEpochMs: Long? = null,
    val authoritativeNowMs: Long = System.currentTimeMillis()
) {
    val isExpired: Boolean get() = tier == GymAccessTier.EXPIRED
    val isPausedOrBlocked: Boolean get() = tier == GymAccessTier.PAUSED || tier == GymAccessTier.BLOCKED
    val isReadOnlyRestricted: Boolean get() = isExpired || isPausedOrBlocked
    val isPaidActive: Boolean get() = tier == GymAccessTier.PAID_ACTIVE
    val isFreePlan: Boolean get() = tier == GymAccessTier.FREE
    val isBlocked: Boolean get() = tier == GymAccessTier.BLOCKED
}

object GymAccessPolicy {
    const val FREE_MEMBER_LIMIT = 15
    const val ANNUAL_PLAN_DURATION_DAYS = 365

    const val FREE_LIMIT_REACHED_MESSAGE_EN =
        "You have reached your 15-member limit on the Free Plan. Upgrade your subscription to add unlimited members."

    const val SUBSCRIPTION_EXPIRED_MESSAGE_EN =
        "Your subscription has expired. Upgrade or renew your subscription to add members, collect fees, or renew memberships."

    fun isActiveRealMember(
        member: MemberEntity,
        todayIso: String = DateUtil.todayIso()
    ): Boolean {
        if (member.deletedAt != null || member.isDemo) return false
        if (GymDomainLogic.isLeftOrArchived(member)) return false
        if (!member.status.equals("active", ignoreCase = true)) return false
        val expiry = member.membershipExpiryDate?.take(10)
        return expiry.isNullOrBlank() || expiry >= todayIso
    }

    fun countActiveRealMembers(
        members: List<MemberEntity>,
        todayIso: String = DateUtil.todayIso(),
        excludeMemberId: String? = null
    ): Int = members.count { member ->
        (excludeMemberId == null || member.id != excludeMemberId) && isActiveRealMember(member, todayIso)
    }

    fun resolveTier(
        gym: GymEntity?,
        authoritativeNowMs: Long = System.currentTimeMillis()
    ): GymAccessTier {
        if (gym == null) return GymAccessTier.FREE
        if (gym.isBlocked || gym.subscriptionStatus.equals("blocked", ignoreCase = true)) {
            return GymAccessTier.BLOCKED
        }
        val status = gym.subscriptionStatus.lowercase()
        if (status == "paused" || status == "suspended") {
            return GymAccessTier.PAUSED
        }
        val expiresMs = DateUtil.parseIsoTimestampToEpochMs(gym.subscriptionExpiresAt)
        if (status == "active") {
            return if (expiresMs != null && expiresMs < authoritativeNowMs) {
                GymAccessTier.EXPIRED
            } else {
                GymAccessTier.PAID_ACTIVE
            }
        }
        if (status == "expired" || (gym.hasCompletedFirstPayment && status != "active")) {
            return GymAccessTier.EXPIRED
        }
        return GymAccessTier.FREE
    }

    fun evaluate(
        gym: GymEntity?,
        members: List<MemberEntity>,
        todayIso: String = DateUtil.todayIso(),
        authoritativeNowMs: Long = System.currentTimeMillis()
    ): GymAccessState {
        val activeRealCount = countActiveRealMembers(members, todayIso)
        return evaluateCount(gym, activeRealCount, authoritativeNowMs)
    }

    fun evaluateCount(
        gym: GymEntity?,
        activeRealMemberCount: Int,
        authoritativeNowMs: Long = System.currentTimeMillis()
    ): GymAccessState {
        val tier = resolveTier(gym, authoritativeNowMs)
        val expiresMs = DateUtil.parseIsoTimestampToEpochMs(gym?.subscriptionExpiresAt)
        return when (tier) {
            GymAccessTier.FREE -> {
                val remaining = (FREE_MEMBER_LIMIT - activeRealMemberCount).coerceAtLeast(0)
                val limitReached = activeRealMemberCount >= FREE_MEMBER_LIMIT
                GymAccessState(
                    tier = tier,
                    activeRealMemberCount = activeRealMemberCount,
                    memberLimit = FREE_MEMBER_LIMIT,
                    remainingFreeSlots = remaining,
                    isFreeLimitReached = limitReached,
                    canAddNewMember = !limitReached,
                    canCollectFees = true,
                    canRenewMemberships = true,
                    canMutateMemberRecords = true,
                    expiresAtEpochMs = expiresMs,
                    authoritativeNowMs = authoritativeNowMs
                )
            }
            GymAccessTier.PAID_ACTIVE -> GymAccessState(
                tier = tier,
                activeRealMemberCount = activeRealMemberCount,
                memberLimit = null,
                remainingFreeSlots = null,
                isFreeLimitReached = false,
                canAddNewMember = true,
                canCollectFees = true,
                canRenewMemberships = true,
                canMutateMemberRecords = true,
                expiresAtEpochMs = expiresMs,
                authoritativeNowMs = authoritativeNowMs
            )
            GymAccessTier.EXPIRED, GymAccessTier.PAUSED, GymAccessTier.BLOCKED -> GymAccessState(
                tier = tier,
                activeRealMemberCount = activeRealMemberCount,
                memberLimit = if (gym?.hasCompletedFirstPayment == true) null else FREE_MEMBER_LIMIT,
                remainingFreeSlots = 0,
                isFreeLimitReached = false,
                canAddNewMember = false,
                canCollectFees = false,
                canRenewMemberships = false,
                canMutateMemberRecords = false,
                expiresAtEpochMs = expiresMs,
                authoritativeNowMs = authoritativeNowMs
            )
        }
    }

    fun canSaveMember(
        access: GymAccessState,
        existingMember: MemberEntity?,
        newStatus: String,
        newIsArchived: Boolean,
        newExpiryDate: String?,
        members: List<MemberEntity>,
        todayIso: String = DateUtil.todayIso(),
        isDemo: Boolean = false
    ): String? {
        if (isDemo) return null
        if (access.isBlocked) return "ACCOUNT_BLOCKED"
        if (access.isReadOnlyRestricted) return "SUBSCRIPTION_EXPIRED"

        val willBeActive = !newIsArchived &&
            newStatus.equals("active", ignoreCase = true) &&
            (newExpiryDate.isNullOrBlank() || newExpiryDate.take(10) >= todayIso)

        if (access.isFreePlan && willBeActive) {
            val wasAlreadyActive = existingMember != null && isActiveRealMember(existingMember, todayIso)
            if (existingMember == null || !wasAlreadyActive) {
                val otherActiveCount = countActiveRealMembers(members, todayIso, excludeMemberId = existingMember?.id)
                if (otherActiveCount >= FREE_MEMBER_LIMIT) {
                    return "FREE_LIMIT_REACHED"
                }
            }
        }
        return null
    }
}
