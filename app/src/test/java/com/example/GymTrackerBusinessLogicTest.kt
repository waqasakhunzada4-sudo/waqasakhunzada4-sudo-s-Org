package com.example

import androidx.compose.ui.graphics.Color
import com.example.config.SupabaseConfig
import com.example.data.local.*
import com.example.data.remote.AppSettingsDto
import com.example.data.remote.InviteValidationResultDto
import com.example.data.sync.SyncState
import com.example.data.sync.SyncStatusBadge
import com.example.domain.*
import com.example.localization.EnglishStrings
import com.example.localization.UrduStrings
import com.example.ui.theme.*
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import kotlin.math.max
import kotlin.math.min

class GymTrackerBusinessLogicTest {

    @Test
    fun `supabase public config uses exact new project url and non-privileged anon key`() {
        assertEquals("https://gesuejakaujocdfnufmn.supabase.co", SupabaseConfig.SUPABASE_URL)
        assertTrue(SupabaseConfig.SUPABASE_ANON_KEY.isNotBlank())
        assertEquals("payment-receipts", SupabaseConfig.RECEIPTS_BUCKET)

        val payloadB64 = SupabaseConfig.SUPABASE_ANON_KEY.split(".")[1]
        val payloadJson = String(java.util.Base64.getUrlDecoder().decode(payloadB64), Charsets.UTF_8)
        assertTrue(payloadJson.contains("\"ref\":\"gesuejakaujocdfnufmn\""))
        assertTrue(payloadJson.contains("\"role\":\"anon\""))
        assertFalse(payloadJson.contains("service_role"))
    }

    @Test
    fun `secure token store invalidates sessions from old supabase project urls`() {
        assertFalse(SecureTokenStore.isProjectUrlCompatible(null, SupabaseConfig.SUPABASE_URL))
        assertFalse(SecureTokenStore.isProjectUrlCompatible("", SupabaseConfig.SUPABASE_URL))
        assertFalse(
            SecureTokenStore.isProjectUrlCompatible(
                "https://previous-project.supabase.co",
                SupabaseConfig.SUPABASE_URL
            )
        )
        assertTrue(
            SecureTokenStore.isProjectUrlCompatible(
                "https://gesuejakaujocdfnufmn.supabase.co",
                SupabaseConfig.SUPABASE_URL
            )
        )
        assertTrue(
            SecureTokenStore.isProjectUrlCompatible(
                "https://gesuejakaujocdfnufmn.supabase.co/",
                SupabaseConfig.SUPABASE_URL
            )
        )
    }

    @Test
    fun `money util uses decimal-safe arithmetic and signed PKR formatting`() {
        assertEquals("Rs. 8,000", MoneyUtil.formatRs("8000.00"))
        assertEquals("Rs. 3,000", MoneyUtil.formatRs("3000"))
        assertEquals("Rs. 1,500", MoneyUtil.formatRs("1500.00"))
        assertEquals("-Rs. 2,500", MoneyUtil.formatRs("-2500.00"))
        assertEquals("2500.50", MoneyUtil.add("1000.25", "1500.25"))
        assertEquals("0.00", MoneyUtil.subtractNonNegative("500.00", "900.00"))
        assertTrue(MoneyUtil.parse("0.10").add(MoneyUtil.parse("0.20")) == BigDecimal("0.30"))
    }

    @Test
    fun `phone normalization handles Pakistan local and country code prefixes`() {
        assertEquals("03001112233", DateUtil.normalizePhone("+92 300-1112233"))
        assertEquals("03001112233", DateUtil.normalizePhone("00923001112233"))
        assertEquals("03001112233", DateUtil.normalizePhone("0300 111 2233"))
    }

    @Test
    fun `sync state badge prioritizes syncing, offline, failed, pending, then online`() {
        assertEquals(SyncStatusBadge.SYNCING, SyncState(isOnline = true, isSyncing = true, pendingCount = 2).badge)
        assertEquals(SyncStatusBadge.OFFLINE, SyncState(isOnline = false, isSyncing = false, pendingCount = 2).badge)
        assertEquals(SyncStatusBadge.SYNC_FAILED, SyncState(isOnline = true, failedCount = 1, pendingCount = 1).badge)
        assertEquals(SyncStatusBadge.PENDING_SYNC, SyncState(isOnline = true, pendingCount = 3).badge)
        assertEquals(SyncStatusBadge.ONLINE, SyncState(isOnline = true).badge)
    }

    @Test
    fun `urdu and english localization strings include V3 navigation, finance, and subscription labels`() {
        assertEquals("Gym Sales Tracker", EnglishStrings.appName)
        assertEquals("Subscription", EnglishStrings.navSubscription)
        assertEquals("Fee", EnglishStrings.navFee)
        assertEquals("Expenses", EnglishStrings.navExpenses)
        assertEquals("Plans", EnglishStrings.navPlans)
        assertEquals("Net Profit", EnglishStrings.netProfit)
        assertEquals("Total Fees Collected", EnglishStrings.totalCollectedFees)
        assertEquals("Total Expenses", EnglishStrings.totalExpensesLabel)

        assertTrue(UrduStrings.appName.isNotBlank())
        assertTrue(UrduStrings.navSubscription.isNotBlank())
        assertTrue(UrduStrings.navFee.isNotBlank())
        assertTrue(UrduStrings.navExpenses.isNotBlank())
        assertTrue(UrduStrings.navPlans.isNotBlank())
        assertTrue(UrduStrings.netProfit.isNotBlank())
        assertTrue(UrduStrings.editExpense.isNotBlank())
        assertTrue(UrduStrings.deleteExpense.isNotBlank())
    }

    @Test
    fun `three themes restore from storage key and maintain distinct identities`() {
        assertEquals(AppThemeMode.OBSIDIAN_BLUE, AppThemeMode.fromKey(null))
        assertEquals(AppThemeMode.OBSIDIAN_BLUE, AppThemeMode.fromKey("unknown"))
        assertEquals(AppThemeMode.OBSIDIAN_BLUE, AppThemeMode.fromKey("obsidian_blue"))
        assertEquals(AppThemeMode.ROYAL_LIGHT, AppThemeMode.fromKey("royal_light"))
        assertEquals(AppThemeMode.BLACK_AND_WHITE, AppThemeMode.fromKey("black_and_white"))

        val t1 = themeColorsFor(AppThemeMode.OBSIDIAN_BLUE)
        val t2 = themeColorsFor(AppThemeMode.ROYAL_LIGHT)
        val t3 = themeColorsFor(AppThemeMode.BLACK_AND_WHITE)

        assertTrue(t1.isDark)
        assertEquals(Color(0xFF070B14), t1.background)
        assertEquals(Color(0xFF2E90FA), t1.primary)

        assertFalse(t2.isDark)
        assertEquals(Color(0xFFF4F7FC), t2.background)
        assertEquals(Color(0xFF155EEF), t2.primary)

        assertFalse(t3.isDark)
        assertEquals(Color(0xFF0A0A0A), t3.primary)
        assertEquals(Color(0xFFFFFFFF), t3.onPrimary)
        assertEquals(Color(0xFFFFFFFF), t3.card)
        assertEquals(Color(0xFFFFFFFF), t3.secondaryButtonBg)
        assertEquals(Color(0xFF0A0A0A), t3.secondaryButtonBorder)
    }

    @Test
    fun `black and white theme remains strictly monochrome without blue green or red accents`() {
        val bw = themeColorsFor(AppThemeMode.BLACK_AND_WHITE)
        val palette = listOf(
            bw.background, bw.surface, bw.card, bw.elevatedCard,
            bw.border, bw.strongBorder, bw.divider,
            bw.primary, bw.onPrimary, bw.primaryGlow, bw.primaryDeep,
            bw.primaryContainer, bw.onPrimaryContainer,
            bw.textPrimary, bw.textSecondary, bw.textMuted,
            bw.success, bw.successContainer, bw.warning, bw.warningContainer,
            bw.error, bw.errorContainer, bw.info, bw.infoContainer,
            bw.secondaryButtonBg, bw.secondaryButtonText, bw.secondaryButtonBorder
        )
        palette.forEach { color ->
            val maxChannel = max(color.red, max(color.green, color.blue))
            val minChannel = min(color.red, min(color.green, color.blue))
            assertTrue(
                "Expected neutral monochrome color, found RGB(${color.red}, ${color.green}, ${color.blue})",
                (maxChannel - minChannel) <= 0.03f
            )
        }
    }

    @Test
    fun `subscription pricing engine enforces exact standard and WAQAS 50 monthly and annual rules`() {
        val monthlyPlan = PlatformPlanEntity(
            id = "p_monthly",
            code = "standard_plan",
            name = "Standard Monthly",
            billingCycle = "monthly",
            originalPrice = "8000.00",
            firstPaymentAmount = "8000.00",
            monthlyFeeAmount = "3000.00",
            discountPercentage = "0.00",
            durationDays = 30
        )
        val annualPlan = PlatformPlanEntity(
            id = "p_annual",
            code = "standard_annual",
            name = "Standard Annual",
            billingCycle = "annual",
            originalPrice = "36000.00",
            firstPaymentAmount = "25000.00",
            monthlyFeeAmount = "0.00",
            discountPercentage = "30.56",
            durationDays = 365
        )
        val waqas50 = InviteValidationResultDto(
            valid = true,
            code = "WAQAS 50",
            planId = null,
            firstPaymentAmount = "4000.00",
            monthlyFeeAmount = "1500.00",
            monthlyFirstPayment = "4000.00",
            monthlyRenewalAmount = "1500.00",
            annualOriginalPrice = "36000.00",
            annualFinalPrice = "12000.00",
            discountPercentage = "50.00",
            savingsAmount = "4000.00"
        )

        // 1. Standard Monthly (No Code): 8,000 first, 3,000 renewal
        val stdMo = SubscriptionPricingEngine.calculatePricing(monthlyPlan, null, null)
        assertEquals(BigDecimal("8000.00"), stdMo.finalPayableNow)
        assertEquals(BigDecimal("3000.00"), stdMo.effectiveMonthlyRenewal)
        assertTrue(stdMo.showFirstPaymentSection)
        assertFalse(stdMo.isAnnualOneTimeOnly)

        // 2. Standard Annual (No Code): 36,000 -> 25,000, 30.56% off, 11,000 saved
        val stdAn = SubscriptionPricingEngine.calculatePricing(annualPlan, null, null)
        assertEquals(BigDecimal("36000.00"), stdAn.originalPrice)
        assertEquals(BigDecimal("25000.00"), stdAn.finalPayableNow)
        assertEquals(BigDecimal("30.56"), stdAn.discountPercentage)
        assertEquals(BigDecimal("11000.00"), stdAn.savingsAmount)
        assertEquals(BigDecimal("0.00"), stdAn.effectiveMonthlyRenewal)
        assertTrue(stdAn.isAnnualOneTimeOnly)

        // 3. WAQAS 50 Monthly: 8,000 -> 4,000 first, 3,000 -> 1,500 renewal, 50% off
        val wqMo = SubscriptionPricingEngine.calculatePricing(monthlyPlan, null, waqas50)
        assertEquals(BigDecimal("8000.00"), wqMo.originalPrice)
        assertEquals(BigDecimal("4000.00"), wqMo.finalPayableNow)
        assertEquals(BigDecimal("1500.00"), wqMo.effectiveMonthlyRenewal)
        assertEquals(BigDecimal("50.00"), wqMo.discountPercentage)
        assertEquals(BigDecimal("4000.00"), wqMo.savingsAmount)
        assertEquals("WAQAS 50", wqMo.appliedInviteCode)

        // 4. Switching Monthly -> Annual keeps WAQAS 50 applied & recalculates: 36,000 -> 12,000, 66.67% off, 24,000 saved
        val wqAn = SubscriptionPricingEngine.calculatePricing(annualPlan, null, waqas50)
        assertEquals(BigDecimal("36000.00"), wqAn.originalPrice)
        assertEquals(BigDecimal("12000.00"), wqAn.finalPayableNow)
        assertEquals(BigDecimal("66.67"), wqAn.discountPercentage)
        assertEquals(BigDecimal("24000.00"), wqAn.savingsAmount)
        assertEquals(BigDecimal("0.00"), wqAn.effectiveMonthlyRenewal)
        assertEquals("WAQAS 50", wqAn.appliedInviteCode)

        // 5. Returning monthly customer after first payment hides First Payment & uses locked 1,500 renewal
        val renewedGym = GymEntity(
            id = "g1",
            ownerId = "u1",
            name = "Iron Gym",
            subscriptionStatus = "active",
            currentPlanId = "p_monthly",
            subscriptionBillingCycle = "monthly",
            hasCompletedFirstPayment = true,
            lockedMonthlyFeeAmount = "1500.00",
            lockedInviteCode = "WAQAS 50",
            subscriptionExpiresAt = "2027-01-01T00:00:00Z"
        )
        val renewalBreakdown = SubscriptionPricingEngine.calculatePricing(monthlyPlan, renewedGym, null)
        assertTrue(renewalBreakdown.isRenewalMode)
        assertFalse(renewalBreakdown.showFirstPaymentSection)
        assertEquals(BigDecimal("1500.00"), renewalBreakdown.finalPayableNow)
        assertEquals(BigDecimal("1500.00"), renewalBreakdown.effectiveMonthlyRenewal)
        assertEquals("WAQAS 50", renewalBreakdown.appliedInviteCode)

        // 6. Active Annual plan suppresses monthly prompts until expiry
        val annualGym = GymEntity(
            id = "g2",
            ownerId = "u2",
            name = "Annual Gym",
            subscriptionStatus = "active",
            subscriptionBillingCycle = "annual",
            hasCompletedFirstPayment = true,
            subscriptionExpiresAt = "2027-06-01T00:00:00Z"
        )
        assertTrue(SubscriptionPricingEngine.isActiveAnnualPlan(annualGym, nowIso = "2026-12-03T00:00:00Z"))
        assertFalse(SubscriptionPricingEngine.isActiveAnnualPlan(annualGym, nowIso = "2027-06-02T00:00:00Z"))
        assertFalse(SubscriptionPricingEngine.isActiveAnnualPlan(annualGym.copy(subscriptionStatus = "paused"), nowIso = "2026-12-03T00:00:00Z"))

        // 7. GYM BODY 50 (6,000 first / 1,500 monthly) & GYM BODY60 (3,000 first / 1,500 monthly)
        val gymBody50 = InviteValidationResultDto(
            valid = true,
            code = "GYM BODY 50",
            firstPaymentAmount = "6000.00",
            monthlyFeeAmount = "1500.00",
            monthlyFirstPayment = "6000.00",
            monthlyRenewalAmount = "1500.00",
            annualOriginalPrice = "36000.00",
            annualFinalPrice = null,
            discountPercentage = "0.00"
        )
        val gb50Mo = SubscriptionPricingEngine.calculatePricing(monthlyPlan, null, gymBody50)
        assertEquals(BigDecimal("6000.00"), gb50Mo.finalPayableNow)
        assertEquals(BigDecimal("1500.00"), gb50Mo.effectiveMonthlyRenewal)
        val gb50An = SubscriptionPricingEngine.calculatePricing(annualPlan, null, gymBody50)
        assertEquals(BigDecimal("25000.00"), gb50An.finalPayableNow)

        val gymBody60 = InviteValidationResultDto(
            valid = true,
            code = "GYM BODY60",
            firstPaymentAmount = "3000.00",
            monthlyFeeAmount = "1500.00",
            monthlyFirstPayment = "3000.00",
            monthlyRenewalAmount = "1500.00",
            annualOriginalPrice = "36000.00",
            annualFinalPrice = null,
            discountPercentage = "0.00"
        )
        val gb60Mo = SubscriptionPricingEngine.calculatePricing(monthlyPlan, null, gymBody60)
        assertEquals(BigDecimal("3000.00"), gb60Mo.finalPayableNow)
        assertEquals(BigDecimal("1500.00"), gb60Mo.effectiveMonthlyRenewal)
    }

    @Test
    fun `net profit equals total collected fees minus total expenses including signed negative loss`() {
        assertEquals(
            "15500.00",
            SubscriptionPricingEngine.computeNetProfitString("20000.00", "4500.00")
        )
        assertEquals(
            "-2500.00",
            SubscriptionPricingEngine.computeNetProfitString("5000.00", "7500.00")
        )
    }

    @Test
    fun `member financial summary accurately tracks admission fee partial payments and renewal dues without double counting`() {
        val member = MemberEntity(
            id = "m1",
            gymId = "g1",
            fullName = "Ali Raza",
            phone = "03001112233",
            normalizedPhone = "03001112233",
            joinDate = "2026-01-01",
            planName = "Monthly Standard",
            membershipStartDate = "2026-02-01",
            membershipExpiryDate = "2026-03-03",
            feeAmount = "3000.00",
            discountAmount = "0.00",
            admissionFee = "1000.00",
            admissionFeeReceived = true,
            status = "active"
        )
        val cycle1 = MemberMembershipEntity(
            id = "ms1", gymId = "g1", memberId = "m1", planName = "Monthly Standard",
            startDate = "2026-01-01", expiryDate = "2026-01-31",
            fee = "3000.00", discount = "500.00", netFee = "2500.00", status = "expired"
        )
        val cycle2 = MemberMembershipEntity(
            id = "ms2", gymId = "g1", memberId = "m1", planName = "Monthly Standard",
            startDate = "2026-02-01", expiryDate = "2026-03-03",
            fee = "3000.00", discount = "0.00", netFee = "3000.00", status = "active"
        )
        val payAdm = MemberPaymentEntity(
            id = "p1", gymId = "g1", memberId = "m1", amount = "1000.00",
            paidAt = "2026-01-01T10:00:00.000Z", paidDate = "2026-01-01", recordedByUserId = "u1"
        )
        val payCycle1Partial = MemberPaymentEntity(
            id = "p2", gymId = "g1", memberId = "m1", membershipId = "ms1", amount = "2000.00",
            transactionType = "partial", paidAt = "2026-01-01T10:05:00.000Z", paidDate = "2026-01-01", recordedByUserId = "u1"
        )

        val summary = GymDomainLogic.computeMemberFinancialSummary(
            member = member,
            allMemberships = listOf(cycle1, cycle2),
            allPayments = listOf(payAdm, payCycle1Partial),
            todayIso = "2026-02-10"
        )

        assertEquals(BigDecimal("5500.00"), summary.totalMembershipFees)
        assertEquals(BigDecimal("6500.00"), summary.totalCharges)
        assertEquals(BigDecimal("3000.00"), summary.totalPaid)
        assertEquals(BigDecimal("3500.00"), summary.outstandingBalance)
        assertEquals("2026-01-31", summary.nextDueDate)
        assertEquals(MemberPaymentStatus.OVERDUE, summary.paymentStatus)
        assertEquals(EffectiveMemberStatus.ACTIVE, summary.effectiveStatus)
    }

    @Test
    fun `left member preserves history while updating counters and excluding from active`() {
        val activePaid = MemberEntity(
            id = "m_active", gymId = "g1", fullName = "Active Paid", phone = "03000000001",
            normalizedPhone = "03000000001", joinDate = "2026-02-01",
            membershipStartDate = "2026-02-01", membershipExpiryDate = "2026-03-03",
            feeAmount = "3000.00", status = "active"
        )
        val leftMember = MemberEntity(
            id = "m_left", gymId = "g1", fullName = "Left Member", phone = "03000000002",
            normalizedPhone = "03000000002", joinDate = "2026-01-01",
            membershipStartDate = "2026-01-01", membershipExpiryDate = "2026-01-31",
            feeAmount = "3000.00", status = "left"
        )
        val msActive = MemberMembershipEntity(
            id = "ms_a", gymId = "g1", memberId = "m_active", planName = "Std",
            startDate = "2026-02-01", expiryDate = "2026-03-03",
            fee = "3000.00", discount = "0.00", netFee = "3000.00", status = "active"
        )
        val payActive = MemberPaymentEntity(
            id = "p_a", gymId = "g1", memberId = "m_active", membershipId = "ms_a",
            amount = "3000.00", paidAt = "2026-02-01T09:00:00.000Z", paidDate = "2026-02-01", recordedByUserId = "u1"
        )

        val s1 = GymDomainLogic.computeMemberFinancialSummary(activePaid, listOf(msActive), listOf(payActive), todayIso = "2026-02-10")
        val s2 = GymDomainLogic.computeMemberFinancialSummary(leftMember, emptyList(), emptyList(), todayIso = "2026-02-10")
        val counters = GymDomainLogic.computeMemberCounters(listOf(s1, s2))

        assertEquals(2, counters.total)
        assertEquals(1, counters.active)
        assertEquals(1, counters.paid)
        assertEquals(1, counters.left)
        assertEquals(0, counters.expired)
    }

    @Test
    fun `app settings entity and dto resolve separate account number iban and branch cleanly`() {
        val legacyCombined = AppSettingsEntity(
            bankName = "Meezan Bank",
            accountTitle = "Gym Sales Tracker",
            accountNumberIban = "010293847561 / PK36MEZN00010293847561"
        )
        assertEquals("010293847561", legacyCombined.resolvedAccountNumber())
        assertEquals("PK36MEZN00010293847561", legacyCombined.resolvedIban())

        val explicitDto = AppSettingsDto(
            bankName = "HBL",
            accountTitle = "Alpha Gym",
            accountNumber = "1234567890",
            iban = "PK99HABB001234567890",
            branchName = "Gulberg Lahore"
        )
        assertEquals("1234567890", explicitDto.resolvedAccountNumber())
        assertEquals("PK99HABB001234567890", explicitDto.resolvedIban())
        assertEquals("Gulberg Lahore", explicitDto.branchName)
    }

    @Test
    fun `free plan strictly caps active real members at 15 and blocks 16th while freeing slots on left`() {
        val freeGym = GymEntity(
            id = "g_free",
            ownerId = "u1",
            name = "Starter Gym",
            subscriptionStatus = "free",
            hasCompletedFirstPayment = false
        )
        val today = "2026-12-03"
        val fifteenActive = (1..15).map { i ->
            MemberEntity(
                id = "m_$i",
                gymId = "g_free",
                fullName = "Member $i",
                phone = "0300000${1000 + i}",
                normalizedPhone = "0300000${1000 + i}",
                joinDate = "2026-11-01",
                membershipStartDate = "2026-12-01",
                membershipExpiryDate = "2026-12-31",
                status = "active"
            )
        }
        val extraDemoAndLeft = listOf(
            MemberEntity(
                id = "m_demo", gymId = "g_free", fullName = "Demo", phone = "03009999991",
                normalizedPhone = "03009999991", joinDate = "2026-11-01",
                membershipExpiryDate = "2026-12-31", status = "active", isDemo = true
            ),
            MemberEntity(
                id = "m_left", gymId = "g_free", fullName = "Left", phone = "03009999992",
                normalizedPhone = "03009999992", joinDate = "2026-11-01",
                membershipExpiryDate = "2026-12-31", status = "left"
            ),
            MemberEntity(
                id = "m_exp", gymId = "g_free", fullName = "Expired", phone = "03009999993",
                normalizedPhone = "03009999993", joinDate = "2026-10-01",
                membershipExpiryDate = "2026-11-15", status = "active"
            )
        )
        val allList = fifteenActive + extraDemoAndLeft

        val stateAt15 = GymAccessPolicy.evaluate(freeGym, allList, todayIso = today)
        assertEquals(GymAccessTier.FREE, stateAt15.tier)
        assertEquals(15, stateAt15.activeRealMemberCount)
        assertEquals(0, stateAt15.remainingFreeSlots)
        assertTrue(stateAt15.isFreeLimitReached)
        assertFalse(stateAt15.canAddNewMember)
        assertTrue(stateAt15.canCollectFees)

        // 16th active member is blocked
        assertEquals(
            "FREE_LIMIT_REACHED",
            GymAccessPolicy.canSaveMember(stateAt15, null, "active", false, "2026-12-31", allList, todayIso = today)
        )
        // Reactivating a Left member while at 15/15 is also blocked
        assertEquals(
            "FREE_LIMIT_REACHED",
            GymAccessPolicy.canSaveMember(
                stateAt15,
                extraDemoAndLeft[1],
                "active",
                false,
                "2026-12-31",
                allList,
                todayIso = today
            )
        )
        // Editing existing active member #1 is allowed
        assertNull(
            GymAccessPolicy.canSaveMember(
                stateAt15,
                fifteenActive.first(),
                "active",
                false,
                "2026-12-31",
                allList,
                todayIso = today
            )
        )

        // Marking member #1 as Left frees 1 slot -> adding 1 new active member succeeds
        val afterOneLeft = fifteenActive.mapIndexed { idx, m ->
            if (idx == 0) m.copy(status = "left") else m
        }
        val stateAt14 = GymAccessPolicy.evaluate(freeGym, afterOneLeft, todayIso = today)
        assertEquals(14, stateAt14.activeRealMemberCount)
        assertEquals(1, stateAt14.remainingFreeSlots)
        assertFalse(stateAt14.isFreeLimitReached)
        assertTrue(stateAt14.canAddNewMember)
        assertNull(GymAccessPolicy.canSaveMember(stateAt14, null, "active", false, "2026-12-31", afterOneLeft, todayIso = today))
    }

    @Test
    fun `paid monthly and annual plans allow unlimited members and enforce server-authoritative expiry`() {
        assertEquals(365, GymAccessPolicy.ANNUAL_PLAN_DURATION_DAYS)

        val monthlyActiveGym = GymEntity(
            id = "g_paid_mo",
            ownerId = "u1",
            name = "Pro Fitness",
            subscriptionStatus = "active",
            subscriptionBillingCycle = "monthly",
            hasCompletedFirstPayment = true,
            subscriptionExpiresAt = "2026-12-31T23:59:59Z"
        )
        val nowBeforeExpiry = DateUtil.parseIsoTimestampToEpochMs("2026-12-15T12:00:00Z")!!
        val nowAfterExpiry = DateUtil.parseIsoTimestampToEpochMs("2027-01-01T00:00:01Z")!!

        val activeState = GymAccessPolicy.evaluateCount(monthlyActiveGym, 500, authoritativeNowMs = nowBeforeExpiry)
        assertEquals(GymAccessTier.PAID_ACTIVE, activeState.tier)
        assertNull(activeState.memberLimit)
        assertEquals(500, activeState.activeRealMemberCount)
        assertTrue(activeState.isPaidActive)
        assertTrue(activeState.canAddNewMember)
        assertTrue(activeState.canCollectFees)
        assertTrue(activeState.canRenewMemberships)
        assertFalse(activeState.isReadOnlyRestricted)

        // Once server-authoritative time passes subscriptionExpiresAt (even if status field wasn't updated yet), lock writes!
        val expiredState = GymAccessPolicy.evaluateCount(monthlyActiveGym, 500, authoritativeNowMs = nowAfterExpiry)
        assertEquals(GymAccessTier.EXPIRED, expiredState.tier)
        assertTrue(expiredState.isExpired)
        assertTrue(expiredState.isReadOnlyRestricted)
        assertFalse(expiredState.canAddNewMember)
        assertFalse(expiredState.canCollectFees)
        assertFalse(expiredState.canRenewMemberships)
        assertFalse(expiredState.canMutateMemberRecords)
        assertEquals(
            "SUBSCRIPTION_EXPIRED",
            GymAccessPolicy.canSaveMember(expiredState, null, "active", false, "2027-01-31", emptyList(), todayIso = "2027-01-01")
        )
    }

    @Test
    fun `monthly fee tracking prevents duplicate payment in paid month and opens next month when cycle expires`() {
        val member = MemberEntity(
            id = "m_fee",
            gymId = "g1",
            fullName = "Bilal Ahmed",
            phone = "03005556677",
            normalizedPhone = "03005556677",
            joinDate = "2026-12-01",
            planId = "plan_mo",
            planName = "Monthly Standard",
            membershipStartDate = "2026-12-01",
            membershipExpiryDate = "2026-12-31",
            feeAmount = "3000.00",
            discountAmount = "0.00",
            status = "active"
        )
        val decCycle = MemberMembershipEntity(
            id = "ms_dec",
            gymId = "g1",
            memberId = "m_fee",
            planId = "plan_mo",
            planName = "Monthly Standard",
            startDate = "2026-12-01",
            expiryDate = "2026-12-31",
            fee = "3000.00",
            discount = "0.00",
            netFee = "3000.00",
            status = "active",
            billingMonth = "2026-12"
        )
        val decPayment = MemberPaymentEntity(
            id = "pay_dec",
            gymId = "g1",
            memberId = "m_fee",
            membershipId = "ms_dec",
            amount = "3000.00",
            discountAmount = "0.00",
            transactionType = "payment",
            paidAt = "2026-12-02T10:00:00.000Z",
            paidDate = "2026-12-02",
            billingMonth = "2026-12",
            recordedByUserId = "u1"
        )

        // Same month (December): Paid -> duplicate payment blocked
        val decSummary = GymDomainLogic.computeMemberFinancialSummary(
            member = member,
            allMemberships = listOf(decCycle),
            allPayments = listOf(decPayment),
            todayIso = "2026-12-15"
        )
        assertEquals("2026-12", decSummary.currentBillingMonth)
        assertEquals(MonthlyFeeStatus.PAID, decSummary.monthlyFeeStatus)
        assertFalse(decSummary.needsNewMonthCycle)
        assertEquals(BigDecimal("0.00"), decSummary.outstandingBalance)

        val dupAttempt = GymDomainLogic.validatePaymentAttempt(
            summary = decSummary,
            targetBillingMonth = "2026-12-20",
            transactionType = "payment",
            amount = BigDecimal("3000.00")
        )
        assertFalse(dupAttempt.allowed)
        assertEquals("DUPLICATE_MONTHLY_PAYMENT", dupAttempt.reasonCode)

        // Refund remains permitted even during a paid month
        val refundAttempt = GymDomainLogic.validatePaymentAttempt(
            summary = decSummary,
            targetBillingMonth = "2026-12-20",
            transactionType = "refund",
            amount = BigDecimal("500.00")
        )
        assertTrue(refundAttempt.allowed)

        // Next month (January 2027) after Dec 31 expiry: Unpaid & needsNewMonthCycle = true -> payment allowed
        val janSummary = GymDomainLogic.computeMemberFinancialSummary(
            member = member,
            allMemberships = listOf(decCycle),
            allPayments = listOf(decPayment),
            todayIso = "2027-01-03"
        )
        assertEquals("2027-01", janSummary.currentBillingMonth)
        assertEquals(MonthlyFeeStatus.UNPAID, janSummary.monthlyFeeStatus)
        assertTrue(janSummary.needsNewMonthCycle)

        val janAttempt = GymDomainLogic.validatePaymentAttempt(
            summary = janSummary,
            targetBillingMonth = "2027-01-03",
            transactionType = "payment",
            amount = BigDecimal("3000.00")
        )
        assertTrue(janAttempt.allowed)
    }

    @Test
    fun `date util parses postgres timestamptz and computes billing month helpers`() {
        val msZ = DateUtil.parseIsoTimestampToEpochMs("2026-12-31T23:59:59Z")
        val msOffset = DateUtil.parseIsoTimestampToEpochMs("2026-12-31T23:59:59.123456+00:00")
        assertNotNull(msZ)
        assertNotNull(msOffset)
        assertTrue(msOffset!! >= msZ!!)

        assertEquals("2026-12", DateUtil.billingMonthFromIso("2026-12-03"))
        assertEquals("2027-01", DateUtil.nextBillingMonth("2026-12"))
        assertEquals("Dec 2026", DateUtil.formatBillingMonthDisplay("2026-12"))
    }

    @Test
    fun `localization strings support 5-tab navigation and free limit and expired messages`() {
        assertEquals("Fee + Expense", EnglishStrings.navFeeExpense)
        assertEquals(GymAccessPolicy.FREE_LIMIT_REACHED_MESSAGE_EN, EnglishStrings.freeLimitReachedMessage)
        assertTrue(EnglishStrings.subscriptionExpiredMessage.isNotBlank())
        assertTrue(EnglishStrings.duplicateMonthPaymentBlocked.isNotBlank())

        assertTrue(UrduStrings.navFeeExpense.isNotBlank())
        assertTrue(UrduStrings.freeLimitReachedMessage.isNotBlank())
        assertTrue(UrduStrings.subscriptionExpiredMessage.isNotBlank())
        assertTrue(UrduStrings.duplicateMonthPaymentBlocked.isNotBlank())
    }
}
