package com.example.localization

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val displayLabel: String) {
    ENGLISH("en", "English"),
    URDU("ur", "اردو");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            if (code == "ur") URDU else ENGLISH
    }
}

data class GeneralAuthStrings(
    val appName: String,
    val tagline: String,
    val languageEnglish: String,
    val languageUrdu: String,
    val switchLanguage: String,
    val signIn: String,
    val signUp: String,
    val email: String,
    val password: String,
    val fullName: String,
    val phoneNumber: String,
    val gymName: String,
    val city: String,
    val createAccount: String,
    val setupYourGym: String,
    val setupGymSubtitle: String,
    val continueToDashboard: String,
    val offlineCachedSession: String,
    val authErrorInvalid: String,
    val signOut: String,
    val signOutConfirmTitle: String,
    val signOutConfirmBody: String,
    val cancel: String,
    val confirm: String,
    val save: String,
    val delete: String,
    val edit: String,
    val close: String,
    val retry: String,
    val refresh: String,
    val syncNow: String,
    val roleGymAdmin: String,
    val roleSuperAdmin: String,
    val navDashboard: String,
    val navMembers: String,
    val navFee: String,
    val navExpenses: String,
    val navPlans: String,
    val navSubscription: String,
    val navSettings: String,
    val navOverview: String,
    val navGyms: String,
    val navPayRequests: String,
    val navPlansInvites: String,
    val navPlatformSettings: String,
    val statusOnline: String,
    val statusOffline: String,
    val statusSyncing: String,
    val statusPendingSync: String,
    val statusSyncFailed: String,
    val pendingCountSuffix: String,
    val lastSyncedPrefix: String,
    val neverSynced: String,
    val savedLocallyPendingSync: String,
    val offlinePrivilegedBlocked: String,
    val demoBannerTitle: String,
    val demoBannerBody: String,
    val demoDataSetting: String,
    val loadDemoData: String,
    val deleteDemoData: String,
    val deleteDemoConfirm: String,
    val accountBlockedNotice: String,
    val accountPausedNotice: String,
    val navFeeExpense: String,
    val subTabFee: String,
    val subTabExpenses: String,
    val subTabPlans: String
)

data class DashboardStrings(
    val totalMembers: String,
    val activeMembers: String,
    val expiredMemberships: String,
    val expiringSoon: String,
    val totalCollectedFees: String,
    val totalExpensesLabel: String,
    val netProfit: String,
    val monthlyCollections: String,
    val pendingDues: String,
    val keyExpenses: String,
    val filterToday: String,
    val filterWeek: String,
    val filterMonth: String,
    val filterCustom: String,
    val addMember: String,
    val recordPayment: String,
    val addExpense: String,
    val subscriptionNoticeSuspended: String,
    val subscriptionNoticeTrial: String,
    val noDashboardDataYet: String,
    val newThisMonth: String,
    val monthlyRevenue: String,
    val totalRegistered: String,
    val subscriptionUsage: String,
    val upgradeRenew: String,
    val activeMembersPreview: String,
    val recentPaymentsPreview: String,
    val viewAll: String,
    val feesLabel: String,
    val noPaymentsYet: String
)

data class MemberUiStrings(
    val searchMembersHint: String,
    val filterAll: String,
    val filterActive: String,
    val filterExpired: String,
    val filterArchived: String,
    val memberDetails: String,
    val editMember: String,
    val archiveMember: String,
    val restoreMember: String,
    val joinDate: String,
    val startDate: String,
    val expiryDate: String,
    val membershipPlan: String,
    val feeAmount: String,
    val discountAmount: String,
    val emergencyContact: String,
    val gender: String,
    val notes: String,
    val duplicatePhoneWarning: String,
    val familyMemberOverride: String,
    val noMembersTitle: String,
    val noMembersBody: String,
    val paidLabel: String,
    val pendingLabel: String,
    val overdueLabel: String,
    val leftLabel: String,
    val sortLabel: String,
    val sortName: String,
    val sortExpiry: String,
    val sortJoinDate: String,
    val sortDueAmount: String,
    val profilePhoto: String,
    val choosePhoto: String,
    val removePhoto: String,
    val admissionFee: String,
    val admissionFeeReceived: String,
    val initialPayment: String,
    val membershipHistory: String,
    val financialSummary: String,
    val totalMembershipFees: String,
    val totalPaid: String,
    val outstandingBalance: String,
    val nextDueDate: String,
    val paymentStatus: String,
    val remainingBalance: String,
    val renewMembership: String,
    val markAsLeft: String,
    val markAsLeftConfirm: String,
    val memberIdLabel: String,
    val collectFee: String,
    val memberLeftSaved: String,
    val renewalSaved: String,
    val paidForMonthLabel: String,
    val unpaidForMonthLabel: String,
    val alreadyPaidMonthLabel: String
)

data class OperationsUiStrings(
    val tabPlans: String,
    val tabPayments: String,
    val tabExpenses: String,
    val tabReports: String,
    val addPlan: String,
    val planName: String,
    val durationDays: String,
    val planFee: String,
    val paymentMethod: String,
    val cash: String,
    val bankTransfer: String,
    val card: String,
    val otherMethod: String,
    val transactionType: String,
    val fullPayment: String,
    val partialPayment: String,
    val refund: String,
    val adjustment: String,
    val dueAmount: String,
    val expenseCategory: String,
    val description: String,
    val dailySummary: String,
    val monthlySummary: String,
    val collectionsReport: String,
    val expensesReport: String,
    val outstandingDuesReport: String,
    val collectedThisMonth: String,
    val dueAndOverdue: String,
    val totalCollected: String,
    val overdueMembersCount: String,
    val tabDueAndOverdue: String,
    val tabPaymentHistory: String,
    val selectMember: String,
    val selectMembership: String,
    val totalDueLabel: String,
    val paymentDate: String,
    val payFullDue: String,
    val noDueMembers: String,
    val editExpense: String,
    val deleteExpense: String,
    val deleteExpenseConfirm: String,
    val expenseDeleted: String,
    val noExpensesYet: String,
    val noPlansYet: String,
    val categoryFilterAll: String,
    val customCategoryHint: String,
    val duplicateMonthPaymentBlocked: String,
    val startNewMonthCycleLabel: String
)

data class SubscriptionUiStrings(
    val currentSubscription: String,
    val statusLabel: String,
    val renewalDate: String,
    val availablePlans: String,
    val firstPaymentLabel: String,
    val monthlyFeeLabel: String,
    val inviteCodeLabel: String,
    val inviteCodeHint: String,
    val applyCode: String,
    val removeCode: String,
    val finalAmountDue: String,
    val bankTransferDetails: String,
    val bankName: String,
    val accountTitle: String,
    val accountIban: String,
    val transferInstructions: String,
    val supportContact: String,
    val payerNameLabel: String,
    val payerPhoneLabel: String,
    val copyGymProfileDetails: String,
    val selectReceiptImage: String,
    val receiptAttached: String,
    val submitPaymentRequest: String,
    val pendingUploadSubmission: String,
    val manualApprovalNotice: String,
    val paymentHistory: String,
    val accountNumber: String,
    val ibanLabel: String,
    val branchName: String,
    val copiedSuccessfully: String,
    val copyLabel: String,
    val memberLimitUsage: String,
    val unlimitedMembers: String,
    val firstPayment: String,
    val monthlyRenewal: String,
    val originalPrice: String,
    val finalPrice: String,
    val discountBadge: String,
    val youSave: String,
    val oneTimeAnnualNote: String,
    val monthlyRenewalOnlyNote: String,
    val activeAnnualUntil: String,
    val monthlyCycleLabel: String,
    val annualCycleLabel: String,
    val customCycleLabel: String,
    val freePlanBadge: String,
    val freeLimitUsagePrefix: String,
    val freeLimitReachedMessage: String,
    val subscriptionExpiredTitle: String,
    val subscriptionExpiredMessage: String,
    val readOnlyExpiredNotice: String
)

data class AdminThemeUiStrings(
    val platformOverview: String,
    val totalGyms: String,
    val activePaidGyms: String,
    val trialGyms: String,
    val suspendedGyms: String,
    val expiredSubscriptions: String,
    val pausedAccounts: String,
    val blockedAccounts: String,
    val monthlyRevenueLabel: String,
    val annualRevenueLabel: String,
    val pendingRequests: String,
    val totalMembersPlatform: String,
    val approve: String,
    val reject: String,
    val requestResubmission: String,
    val decisionReason: String,
    val suspendGym: String,
    val activateGym: String,
    val viewReceipt: String,
    val hiddenInviteCodes: String,
    val createInviteCode: String,
    val maxUses: String,
    val auditLogsTitle: String,
    val conflictTitle: String,
    val keepLocal: String,
    val useCloud: String,
    val expiryAlertDays: String,
    val appearanceTitle: String,
    val appearanceSubtitle: String,
    val themeObsidianTitle: String,
    val themeObsidianDesc: String,
    val themeRoyalLightTitle: String,
    val themeRoyalLightDesc: String,
    val themeBlackWhiteTitle: String,
    val themeBlackWhiteDesc: String,
    val themeSelectedBadge: String,
    val userNameLabel: String,
    val emailLabel: String,
    val registrationDateLabel: String,
    val selectedPlanLabel: String,
    val appliedCodeLabel: String,
    val paymentStatusLabel: String,
    val viewPaymentHistory: String,
    val pauseAccount: String,
    val resumeAccount: String,
    val blockAccount: String,
    val unblockAccount: String,
    val deleteAccount: String,
    val deleteAccountConfirm: String,
    val billingCycleLabel: String,
    val applicableInviteCode: String,
    val annualOriginalPrice: String,
    val annualFinalPrice: String,
    val expiryDateOptional: String,
    val accountPausedLabel: String,
    val accountBlockedLabel: String
)

data class AppStrings(
    val general: GeneralAuthStrings,
    val dashboard: DashboardStrings,
    val members: MemberUiStrings,
    val operations: OperationsUiStrings,
    val subscription: SubscriptionUiStrings,
    val adminTheme: AdminThemeUiStrings
) {
    // General & Auth
    val appName: String get() = general.appName
    val tagline: String get() = general.tagline
    val languageEnglish: String get() = general.languageEnglish
    val languageUrdu: String get() = general.languageUrdu
    val switchLanguage: String get() = general.switchLanguage
    val signIn: String get() = general.signIn
    val signUp: String get() = general.signUp
    val email: String get() = general.email
    val password: String get() = general.password
    val fullName: String get() = general.fullName
    val phoneNumber: String get() = general.phoneNumber
    val gymName: String get() = general.gymName
    val city: String get() = general.city
    val createAccount: String get() = general.createAccount
    val setupYourGym: String get() = general.setupYourGym
    val setupGymSubtitle: String get() = general.setupGymSubtitle
    val continueToDashboard: String get() = general.continueToDashboard
    val offlineCachedSession: String get() = general.offlineCachedSession
    val authErrorInvalid: String get() = general.authErrorInvalid
    val signOut: String get() = general.signOut
    val signOutConfirmTitle: String get() = general.signOutConfirmTitle
    val signOutConfirmBody: String get() = general.signOutConfirmBody
    val cancel: String get() = general.cancel
    val confirm: String get() = general.confirm
    val save: String get() = general.save
    val delete: String get() = general.delete
    val edit: String get() = general.edit
    val close: String get() = general.close
    val retry: String get() = general.retry
    val refresh: String get() = general.refresh
    val syncNow: String get() = general.syncNow
    val roleGymAdmin: String get() = general.roleGymAdmin
    val roleSuperAdmin: String get() = general.roleSuperAdmin
    val navDashboard: String get() = general.navDashboard
    val navMembers: String get() = general.navMembers
    val navFee: String get() = general.navFee
    val navExpenses: String get() = general.navExpenses
    val navPlans: String get() = general.navPlans
    val navSubscription: String get() = general.navSubscription
    val navSettings: String get() = general.navSettings
    val navOverview: String get() = general.navOverview
    val navGyms: String get() = general.navGyms
    val navPayRequests: String get() = general.navPayRequests
    val navPlansInvites: String get() = general.navPlansInvites
    val navPlatformSettings: String get() = general.navPlatformSettings
    val statusOnline: String get() = general.statusOnline
    val statusOffline: String get() = general.statusOffline
    val statusSyncing: String get() = general.statusSyncing
    val statusPendingSync: String get() = general.statusPendingSync
    val statusSyncFailed: String get() = general.statusSyncFailed
    val pendingCountSuffix: String get() = general.pendingCountSuffix
    val lastSyncedPrefix: String get() = general.lastSyncedPrefix
    val neverSynced: String get() = general.neverSynced
    val savedLocallyPendingSync: String get() = general.savedLocallyPendingSync
    val offlinePrivilegedBlocked: String get() = general.offlinePrivilegedBlocked
    val demoBannerTitle: String get() = general.demoBannerTitle
    val demoBannerBody: String get() = general.demoBannerBody
    val demoDataSetting: String get() = general.demoDataSetting
    val loadDemoData: String get() = general.loadDemoData
    val deleteDemoData: String get() = general.deleteDemoData
    val deleteDemoConfirm: String get() = general.deleteDemoConfirm
    val accountBlockedNotice: String get() = general.accountBlockedNotice
    val accountPausedNotice: String get() = general.accountPausedNotice
    val navFeeExpense: String get() = general.navFeeExpense
    val subTabFee: String get() = general.subTabFee
    val subTabExpenses: String get() = general.subTabExpenses
    val subTabPlans: String get() = general.subTabPlans

    // Dashboard
    val totalMembers: String get() = dashboard.totalMembers
    val activeMembers: String get() = dashboard.activeMembers
    val expiredMemberships: String get() = dashboard.expiredMemberships
    val expiringSoon: String get() = dashboard.expiringSoon
    val totalCollectedFees: String get() = dashboard.totalCollectedFees
    val totalExpensesLabel: String get() = dashboard.totalExpensesLabel
    val netProfit: String get() = dashboard.netProfit
    val monthlyCollections: String get() = dashboard.monthlyCollections
    val pendingDues: String get() = dashboard.pendingDues
    val keyExpenses: String get() = dashboard.keyExpenses
    val filterToday: String get() = dashboard.filterToday
    val filterWeek: String get() = dashboard.filterWeek
    val filterMonth: String get() = dashboard.filterMonth
    val filterCustom: String get() = dashboard.filterCustom
    val addMember: String get() = dashboard.addMember
    val recordPayment: String get() = dashboard.recordPayment
    val addExpense: String get() = dashboard.addExpense
    val subscriptionNoticeSuspended: String get() = dashboard.subscriptionNoticeSuspended
    val subscriptionNoticeTrial: String get() = dashboard.subscriptionNoticeTrial
    val noDashboardDataYet: String get() = dashboard.noDashboardDataYet
    val newThisMonth: String get() = dashboard.newThisMonth
    val monthlyRevenue: String get() = dashboard.monthlyRevenue
    val totalRegistered: String get() = dashboard.totalRegistered
    val subscriptionUsage: String get() = dashboard.subscriptionUsage
    val upgradeRenew: String get() = dashboard.upgradeRenew
    val activeMembersPreview: String get() = dashboard.activeMembersPreview
    val recentPaymentsPreview: String get() = dashboard.recentPaymentsPreview
    val viewAll: String get() = dashboard.viewAll
    val feesLabel: String get() = dashboard.feesLabel
    val noPaymentsYet: String get() = dashboard.noPaymentsYet

    // Members
    val searchMembersHint: String get() = members.searchMembersHint
    val filterAll: String get() = members.filterAll
    val filterActive: String get() = members.filterActive
    val filterExpired: String get() = members.filterExpired
    val filterArchived: String get() = members.filterArchived
    val memberDetails: String get() = members.memberDetails
    val editMember: String get() = members.editMember
    val archiveMember: String get() = members.archiveMember
    val restoreMember: String get() = members.restoreMember
    val joinDate: String get() = members.joinDate
    val startDate: String get() = members.startDate
    val expiryDate: String get() = members.expiryDate
    val membershipPlan: String get() = members.membershipPlan
    val feeAmount: String get() = members.feeAmount
    val discountAmount: String get() = members.discountAmount
    val emergencyContact: String get() = members.emergencyContact
    val gender: String get() = members.gender
    val notes: String get() = members.notes
    val duplicatePhoneWarning: String get() = members.duplicatePhoneWarning
    val familyMemberOverride: String get() = members.familyMemberOverride
    val noMembersTitle: String get() = members.noMembersTitle
    val noMembersBody: String get() = members.noMembersBody
    val paidLabel: String get() = members.paidLabel
    val pendingLabel: String get() = members.pendingLabel
    val overdueLabel: String get() = members.overdueLabel
    val leftLabel: String get() = members.leftLabel
    val sortLabel: String get() = members.sortLabel
    val sortName: String get() = members.sortName
    val sortExpiry: String get() = members.sortExpiry
    val sortJoinDate: String get() = members.sortJoinDate
    val sortDueAmount: String get() = members.sortDueAmount
    val profilePhoto: String get() = members.profilePhoto
    val choosePhoto: String get() = members.choosePhoto
    val removePhoto: String get() = members.removePhoto
    val admissionFee: String get() = members.admissionFee
    val admissionFeeReceived: String get() = members.admissionFeeReceived
    val initialPayment: String get() = members.initialPayment
    val membershipHistory: String get() = members.membershipHistory
    val financialSummary: String get() = members.financialSummary
    val totalMembershipFees: String get() = members.totalMembershipFees
    val totalPaid: String get() = members.totalPaid
    val outstandingBalance: String get() = members.outstandingBalance
    val nextDueDate: String get() = members.nextDueDate
    val paymentStatus: String get() = members.paymentStatus
    val remainingBalance: String get() = members.remainingBalance
    val renewMembership: String get() = members.renewMembership
    val markAsLeft: String get() = members.markAsLeft
    val markAsLeftConfirm: String get() = members.markAsLeftConfirm
    val memberIdLabel: String get() = members.memberIdLabel
    val collectFee: String get() = members.collectFee
    val memberLeftSaved: String get() = members.memberLeftSaved
    val renewalSaved: String get() = members.renewalSaved
    val paidForMonthLabel: String get() = members.paidForMonthLabel
    val unpaidForMonthLabel: String get() = members.unpaidForMonthLabel
    val alreadyPaidMonthLabel: String get() = members.alreadyPaidMonthLabel

    // Operations
    val tabPlans: String get() = operations.tabPlans
    val tabPayments: String get() = operations.tabPayments
    val tabExpenses: String get() = operations.tabExpenses
    val tabReports: String get() = operations.tabReports
    val addPlan: String get() = operations.addPlan
    val planName: String get() = operations.planName
    val durationDays: String get() = operations.durationDays
    val planFee: String get() = operations.planFee
    val paymentMethod: String get() = operations.paymentMethod
    val cash: String get() = operations.cash
    val bankTransfer: String get() = operations.bankTransfer
    val card: String get() = operations.card
    val otherMethod: String get() = operations.otherMethod
    val transactionType: String get() = operations.transactionType
    val fullPayment: String get() = operations.fullPayment
    val partialPayment: String get() = operations.partialPayment
    val refund: String get() = operations.refund
    val adjustment: String get() = operations.adjustment
    val dueAmount: String get() = operations.dueAmount
    val expenseCategory: String get() = operations.expenseCategory
    val description: String get() = operations.description
    val dailySummary: String get() = operations.dailySummary
    val monthlySummary: String get() = operations.monthlySummary
    val collectionsReport: String get() = operations.collectionsReport
    val expensesReport: String get() = operations.expensesReport
    val outstandingDuesReport: String get() = operations.outstandingDuesReport
    val collectedThisMonth: String get() = operations.collectedThisMonth
    val dueAndOverdue: String get() = operations.dueAndOverdue
    val totalCollected: String get() = operations.totalCollected
    val overdueMembersCount: String get() = operations.overdueMembersCount
    val tabDueAndOverdue: String get() = operations.tabDueAndOverdue
    val tabPaymentHistory: String get() = operations.tabPaymentHistory
    val selectMember: String get() = operations.selectMember
    val selectMembership: String get() = operations.selectMembership
    val totalDueLabel: String get() = operations.totalDueLabel
    val paymentDate: String get() = operations.paymentDate
    val payFullDue: String get() = operations.payFullDue
    val noDueMembers: String get() = operations.noDueMembers
    val editExpense: String get() = operations.editExpense
    val deleteExpense: String get() = operations.deleteExpense
    val deleteExpenseConfirm: String get() = operations.deleteExpenseConfirm
    val expenseDeleted: String get() = operations.expenseDeleted
    val noExpensesYet: String get() = operations.noExpensesYet
    val noPlansYet: String get() = operations.noPlansYet
    val categoryFilterAll: String get() = operations.categoryFilterAll
    val customCategoryHint: String get() = operations.customCategoryHint
    val duplicateMonthPaymentBlocked: String get() = operations.duplicateMonthPaymentBlocked
    val startNewMonthCycleLabel: String get() = operations.startNewMonthCycleLabel

    // Subscription
    val currentSubscription: String get() = subscription.currentSubscription
    val statusLabel: String get() = subscription.statusLabel
    val renewalDate: String get() = subscription.renewalDate
    val availablePlans: String get() = subscription.availablePlans
    val firstPaymentLabel: String get() = subscription.firstPaymentLabel
    val monthlyFeeLabel: String get() = subscription.monthlyFeeLabel
    val inviteCodeLabel: String get() = subscription.inviteCodeLabel
    val inviteCodeHint: String get() = subscription.inviteCodeHint
    val applyCode: String get() = subscription.applyCode
    val removeCode: String get() = subscription.removeCode
    val finalAmountDue: String get() = subscription.finalAmountDue
    val bankTransferDetails: String get() = subscription.bankTransferDetails
    val bankName: String get() = subscription.bankName
    val accountTitle: String get() = subscription.accountTitle
    val accountIban: String get() = subscription.accountIban
    val transferInstructions: String get() = subscription.transferInstructions
    val supportContact: String get() = subscription.supportContact
    val payerNameLabel: String get() = subscription.payerNameLabel
    val payerPhoneLabel: String get() = subscription.payerPhoneLabel
    val copyGymProfileDetails: String get() = subscription.copyGymProfileDetails
    val selectReceiptImage: String get() = subscription.selectReceiptImage
    val receiptAttached: String get() = subscription.receiptAttached
    val submitPaymentRequest: String get() = subscription.submitPaymentRequest
    val pendingUploadSubmission: String get() = subscription.pendingUploadSubmission
    val manualApprovalNotice: String get() = subscription.manualApprovalNotice
    val paymentHistory: String get() = subscription.paymentHistory
    val accountNumber: String get() = subscription.accountNumber
    val ibanLabel: String get() = subscription.ibanLabel
    val branchName: String get() = subscription.branchName
    val copiedSuccessfully: String get() = subscription.copiedSuccessfully
    val copyLabel: String get() = subscription.copyLabel
    val memberLimitUsage: String get() = subscription.memberLimitUsage
    val unlimitedMembers: String get() = subscription.unlimitedMembers
    val firstPayment: String get() = subscription.firstPayment
    val monthlyRenewal: String get() = subscription.monthlyRenewal
    val originalPrice: String get() = subscription.originalPrice
    val finalPrice: String get() = subscription.finalPrice
    val discountBadge: String get() = subscription.discountBadge
    val youSave: String get() = subscription.youSave
    val oneTimeAnnualNote: String get() = subscription.oneTimeAnnualNote
    val monthlyRenewalOnlyNote: String get() = subscription.monthlyRenewalOnlyNote
    val activeAnnualUntil: String get() = subscription.activeAnnualUntil
    val monthlyCycleLabel: String get() = subscription.monthlyCycleLabel
    val annualCycleLabel: String get() = subscription.annualCycleLabel
    val customCycleLabel: String get() = subscription.customCycleLabel
    val freePlanBadge: String get() = subscription.freePlanBadge
    val freeLimitUsagePrefix: String get() = subscription.freeLimitUsagePrefix
    val freeLimitReachedMessage: String get() = subscription.freeLimitReachedMessage
    val subscriptionExpiredTitle: String get() = subscription.subscriptionExpiredTitle
    val subscriptionExpiredMessage: String get() = subscription.subscriptionExpiredMessage
    val readOnlyExpiredNotice: String get() = subscription.readOnlyExpiredNotice

    // Admin & Themes
    val platformOverview: String get() = adminTheme.platformOverview
    val totalGyms: String get() = adminTheme.totalGyms
    val activePaidGyms: String get() = adminTheme.activePaidGyms
    val trialGyms: String get() = adminTheme.trialGyms
    val suspendedGyms: String get() = adminTheme.suspendedGyms
    val expiredSubscriptions: String get() = adminTheme.expiredSubscriptions
    val pausedAccounts: String get() = adminTheme.pausedAccounts
    val blockedAccounts: String get() = adminTheme.blockedAccounts
    val monthlyRevenueLabel: String get() = adminTheme.monthlyRevenueLabel
    val annualRevenueLabel: String get() = adminTheme.annualRevenueLabel
    val pendingRequests: String get() = adminTheme.pendingRequests
    val totalMembersPlatform: String get() = adminTheme.totalMembersPlatform
    val approve: String get() = adminTheme.approve
    val reject: String get() = adminTheme.reject
    val requestResubmission: String get() = adminTheme.requestResubmission
    val decisionReason: String get() = adminTheme.decisionReason
    val suspendGym: String get() = adminTheme.suspendGym
    val activateGym: String get() = adminTheme.activateGym
    val viewReceipt: String get() = adminTheme.viewReceipt
    val hiddenInviteCodes: String get() = adminTheme.hiddenInviteCodes
    val createInviteCode: String get() = adminTheme.createInviteCode
    val maxUses: String get() = adminTheme.maxUses
    val auditLogsTitle: String get() = adminTheme.auditLogsTitle
    val conflictTitle: String get() = adminTheme.conflictTitle
    val keepLocal: String get() = adminTheme.keepLocal
    val useCloud: String get() = adminTheme.useCloud
    val expiryAlertDays: String get() = adminTheme.expiryAlertDays
    val appearanceTitle: String get() = adminTheme.appearanceTitle
    val appearanceSubtitle: String get() = adminTheme.appearanceSubtitle
    val themeObsidianTitle: String get() = adminTheme.themeObsidianTitle
    val themeObsidianDesc: String get() = adminTheme.themeObsidianDesc
    val themeRoyalLightTitle: String get() = adminTheme.themeRoyalLightTitle
    val themeRoyalLightDesc: String get() = adminTheme.themeRoyalLightDesc
    val themeBlackWhiteTitle: String get() = adminTheme.themeBlackWhiteTitle
    val themeBlackWhiteDesc: String get() = adminTheme.themeBlackWhiteDesc
    val themeSelectedBadge: String get() = adminTheme.themeSelectedBadge
    val userNameLabel: String get() = adminTheme.userNameLabel
    val emailLabel: String get() = adminTheme.emailLabel
    val registrationDateLabel: String get() = adminTheme.registrationDateLabel
    val selectedPlanLabel: String get() = adminTheme.selectedPlanLabel
    val appliedCodeLabel: String get() = adminTheme.appliedCodeLabel
    val paymentStatusLabel: String get() = adminTheme.paymentStatusLabel
    val viewPaymentHistory: String get() = adminTheme.viewPaymentHistory
    val pauseAccount: String get() = adminTheme.pauseAccount
    val resumeAccount: String get() = adminTheme.resumeAccount
    val blockAccount: String get() = adminTheme.blockAccount
    val unblockAccount: String get() = adminTheme.unblockAccount
    val deleteAccount: String get() = adminTheme.deleteAccount
    val deleteAccountConfirm: String get() = adminTheme.deleteAccountConfirm
    val billingCycleLabel: String get() = adminTheme.billingCycleLabel
    val applicableInviteCode: String get() = adminTheme.applicableInviteCode
    val annualOriginalPrice: String get() = adminTheme.annualOriginalPrice
    val annualFinalPrice: String get() = adminTheme.annualFinalPrice
    val expiryDateOptional: String get() = adminTheme.expiryDateOptional
    val accountPausedLabel: String get() = adminTheme.accountPausedLabel
    val accountBlockedLabel: String get() = adminTheme.accountBlockedLabel
}

val EnglishStrings = AppStrings(
    general = GeneralAuthStrings(
        appName = "Gym Sales Tracker",
        tagline = "Offline-first gym operations & sales",
        languageEnglish = "English",
        languageUrdu = "اردو",
        switchLanguage = "Language",
        signIn = "Sign In",
        signUp = "Create Owner Account",
        email = "Email Address",
        password = "Password",
        fullName = "Full Name",
        phoneNumber = "Phone Number",
        gymName = "Gym Name",
        city = "City",
        createAccount = "Sign Up",
        setupYourGym = "Set Up Your Gym",
        setupGymSubtitle = "Create your gym profile to start tracking members, fees, and expenses.",
        continueToDashboard = "Continue to Dashboard",
        offlineCachedSession = "Offline session restored from encrypted device storage",
        authErrorInvalid = "Please enter valid credentials",
        signOut = "Sign Out",
        signOutConfirmTitle = "Sign Out?",
        signOutConfirmBody = "Unsynced pending operations remain protected until synced, or you can clear local session cache.",
        cancel = "Cancel",
        confirm = "Confirm",
        save = "Save",
        delete = "Delete",
        edit = "Edit",
        close = "Close",
        retry = "Retry",
        refresh = "Refresh",
        syncNow = "Sync Now",
        roleGymAdmin = "Gym Admin",
        roleSuperAdmin = "Super Admin",
        navDashboard = "Dashboard",
        navMembers = "Members",
        navFee = "Fee",
        navExpenses = "Expenses",
        navPlans = "Plans",
        navSubscription = "Subscription",
        navSettings = "Settings",
        navOverview = "Overview",
        navGyms = "Accounts",
        navPayRequests = "Payments",
        navPlansInvites = "Plans & Codes",
        navPlatformSettings = "Platform",
        statusOnline = "Online",
        statusOffline = "Offline",
        statusSyncing = "Syncing",
        statusPendingSync = "Pending Sync",
        statusSyncFailed = "Sync Failed",
        pendingCountSuffix = "pending",
        lastSyncedPrefix = "Last synced:",
        neverSynced = "Not synced yet",
        savedLocallyPendingSync = "Saved locally. Queued for cloud sync.",
        offlinePrivilegedBlocked = "Internet connection required for Super Admin privileged actions.",
        demoBannerTitle = "DEMO MODE ACTIVE",
        demoBannerBody = "Sample records are tagged separately and will never overwrite real members or payments.",
        demoDataSetting = "Demo Data Tools",
        loadDemoData = "Add Sample Demo Data",
        deleteDemoData = "Delete Demo Data Only",
        deleteDemoConfirm = "Only records tagged as Demo Data will be deleted. Real gym records remain untouched.",
        accountBlockedNotice = "This account has been blocked by the platform administrator.",
        accountPausedNotice = "This gym subscription is currently paused.",
        navFeeExpense = "Fee + Expense",
        subTabFee = "Fee",
        subTabExpenses = "Expenses",
        subTabPlans = "Plans"
    ),
    dashboard = DashboardStrings(
        totalMembers = "Total Members",
        activeMembers = "Active Members",
        expiredMemberships = "Expired",
        expiringSoon = "Expiring Soon",
        totalCollectedFees = "Total Fees Collected",
        totalExpensesLabel = "Total Expenses",
        netProfit = "Net Profit",
        monthlyCollections = "Collections",
        pendingDues = "Pending Fees",
        keyExpenses = "Expenses",
        filterToday = "Today",
        filterWeek = "This Week",
        filterMonth = "This Month",
        filterCustom = "Custom",
        addMember = "Add Member",
        recordPayment = "Record Payment",
        addExpense = "Add Expense",
        subscriptionNoticeSuspended = "Gym account paused or suspended. Contact support or submit renewal.",
        subscriptionNoticeTrial = "Trial active — choose a Subscription via Bank Transfer.",
        noDashboardDataYet = "Start by adding your first gym member or membership plan.",
        newThisMonth = "New This Month",
        monthlyRevenue = "Monthly Revenue",
        totalRegistered = "Total Registered",
        subscriptionUsage = "Subscription & Usage",
        upgradeRenew = "Subscription / Renew",
        activeMembersPreview = "Active Members",
        recentPaymentsPreview = "Recent Payments",
        viewAll = "View All",
        feesLabel = "Fee",
        noPaymentsYet = "No payments recorded yet."
    ),
    members = MemberUiStrings(
        searchMembersHint = "Search by name or phone...",
        filterAll = "All",
        filterActive = "Active",
        filterExpired = "Expired",
        filterArchived = "Archived",
        memberDetails = "Member Details",
        editMember = "Edit Member",
        archiveMember = "Archive",
        restoreMember = "Restore",
        joinDate = "Join Date",
        startDate = "Start Date",
        expiryDate = "Expiry Date",
        membershipPlan = "Membership Plan",
        feeAmount = "Fee (PKR)",
        discountAmount = "Discount (PKR)",
        emergencyContact = "Emergency Contact",
        gender = "Gender",
        notes = "Notes",
        duplicatePhoneWarning = "Another member in this gym uses this phone number.",
        familyMemberOverride = "Allow shared family phone number",
        noMembersTitle = "No members found",
        noMembersBody = "Tap + to register a member even while offline.",
        paidLabel = "Paid",
        pendingLabel = "Pending",
        overdueLabel = "Overdue",
        leftLabel = "Left",
        sortLabel = "Sort",
        sortName = "Name",
        sortExpiry = "Expiry Date",
        sortJoinDate = "Join Date",
        sortDueAmount = "Due Amount",
        profilePhoto = "Profile Photo",
        choosePhoto = "Choose Photo",
        removePhoto = "Remove",
        admissionFee = "Admission Fee (PKR)",
        admissionFeeReceived = "Admission Fee Received",
        initialPayment = "Initial Payment (PKR)",
        membershipHistory = "Membership History",
        financialSummary = "Financial Summary",
        totalMembershipFees = "Total Membership Fees",
        totalPaid = "Total Paid",
        outstandingBalance = "Outstanding Balance",
        nextDueDate = "Next Due Date",
        paymentStatus = "Payment Status",
        remainingBalance = "Remaining Balance",
        renewMembership = "Renew Membership",
        markAsLeft = "Mark as Left",
        markAsLeftConfirm = "Mark this member as left? All historical membership and payment records will remain preserved.",
        memberIdLabel = "Member ID",
        collectFee = "Collect Fee",
        memberLeftSaved = "Member marked as left. History preserved.",
        renewalSaved = "Membership renewed and saved to history.",
        paidForMonthLabel = "Paid",
        unpaidForMonthLabel = "Unpaid",
        alreadyPaidMonthLabel = "Fee already paid for this month"
    ),
    operations = OperationsUiStrings(
        tabPlans = "Plans",
        tabPayments = "Fee",
        tabExpenses = "Expenses",
        tabReports = "Reports",
        addPlan = "Add Plan",
        planName = "Plan Name",
        durationDays = "Duration (Days)",
        planFee = "Plan Fee (PKR)",
        paymentMethod = "Payment Method",
        cash = "Cash",
        bankTransfer = "Bank Transfer",
        card = "Card",
        otherMethod = "Other",
        transactionType = "Transaction Type",
        fullPayment = "Payment",
        partialPayment = "Partial",
        refund = "Refund",
        adjustment = "Adjustment",
        dueAmount = "Pending Due (PKR)",
        expenseCategory = "Category",
        description = "Description",
        dailySummary = "Daily Summary",
        monthlySummary = "Monthly Summary",
        collectionsReport = "Collections Report",
        expensesReport = "Expenses Report",
        outstandingDuesReport = "Outstanding Dues",
        collectedThisMonth = "Collected This Month",
        dueAndOverdue = "Due & Overdue",
        totalCollected = "Total Collected",
        overdueMembersCount = "Overdue Members",
        tabDueAndOverdue = "Due & Overdue",
        tabPaymentHistory = "Payment History",
        selectMember = "Select Member",
        selectMembership = "Related Membership",
        totalDueLabel = "Total Due",
        paymentDate = "Payment Date",
        payFullDue = "Full Due",
        noDueMembers = "No members with due or overdue balances.",
        editExpense = "Edit Expense",
        deleteExpense = "Delete Expense",
        deleteExpenseConfirm = "Delete this expense record? This will update total expenses and net profit.",
        expenseDeleted = "Expense deleted.",
        noExpensesYet = "No expenses recorded yet.",
        noPlansYet = "No membership plans yet. Tap Add Plan to create one.",
        categoryFilterAll = "All Categories",
        customCategoryHint = "Or enter custom category",
        duplicateMonthPaymentBlocked = "Fee for this month has already been paid. Duplicate charge prevented.",
        startNewMonthCycleLabel = "Collect & Start New Month"
    ),
    subscription = SubscriptionUiStrings(
        currentSubscription = "Subscription Status",
        statusLabel = "Status",
        renewalDate = "Expiry / Next Payment",
        availablePlans = "Subscription Plans",
        firstPaymentLabel = "First Payment",
        monthlyFeeLabel = "Monthly Renewal",
        inviteCodeLabel = "Invitation Code (Optional)",
        inviteCodeHint = "Enter private code if provided",
        applyCode = "Apply",
        removeCode = "Remove",
        finalAmountDue = "Final Payable Now",
        bankTransferDetails = "Official Bank Account Details",
        bankName = "Bank Name",
        accountTitle = "Account Title",
        accountIban = "Account / IBAN",
        transferInstructions = "Reference Instructions",
        supportContact = "Support Contact",
        payerNameLabel = "Your Payer Name (Sender)",
        payerPhoneLabel = "Your Payer Phone Number",
        copyGymProfileDetails = "Copy my gym profile details",
        selectReceiptImage = "Attach Bank Receipt Screenshot",
        receiptAttached = "Receipt attached",
        submitPaymentRequest = "Submit Bank Transfer Request",
        pendingUploadSubmission = "Pending upload/submission (awaiting online approval)",
        manualApprovalNotice = "Manual Bank Transfer only. Paid status activates only after Super Admin verification.",
        paymentHistory = "Payment Request History",
        accountNumber = "Account Number",
        ibanLabel = "IBAN",
        branchName = "Branch Name",
        copiedSuccessfully = "Copied successfully",
        copyLabel = "Copy",
        memberLimitUsage = "Members Registered",
        unlimitedMembers = "Unlimited",
        firstPayment = "First Payment",
        monthlyRenewal = "Monthly Renewal",
        originalPrice = "Original Price",
        finalPrice = "Final Price",
        discountBadge = "OFF",
        youSave = "You Save",
        oneTimeAnnualNote = "12 months access — one advance payment only (no monthly charges until expiry).",
        monthlyRenewalOnlyNote = "First payment completed — only monthly renewal fee applies now.",
        activeAnnualUntil = "Active 12-Month Annual Plan valid until",
        monthlyCycleLabel = "Monthly",
        annualCycleLabel = "Annual (12 Months)",
        customCycleLabel = "Custom",
        freePlanBadge = "Free Plan",
        freeLimitUsagePrefix = "Active Members",
        freeLimitReachedMessage = "You have reached your 15-member limit on the Free Plan. Upgrade your subscription to add unlimited members.",
        subscriptionExpiredTitle = "Subscription Expired",
        subscriptionExpiredMessage = "Your subscription has expired. Existing records remain safe in read-only mode. Upgrade or renew to add members or collect fees.",
        readOnlyExpiredNotice = "Read-only mode while subscription is expired"
    ),
    adminTheme = AdminThemeUiStrings(
        platformOverview = "Platform Overview",
        totalGyms = "Total Registered Accounts",
        activePaidGyms = "Active Subscriptions",
        trialGyms = "Trial Accounts",
        suspendedGyms = "Suspended Accounts",
        expiredSubscriptions = "Expired Subscriptions",
        pausedAccounts = "Paused Accounts",
        blockedAccounts = "Blocked Accounts",
        monthlyRevenueLabel = "Monthly Revenue",
        annualRevenueLabel = "Annual Revenue",
        pendingRequests = "Pending Payments",
        totalMembersPlatform = "Total Members (All Gyms)",
        approve = "Approve",
        reject = "Reject",
        requestResubmission = "Resubmit",
        decisionReason = "Decision Reason / Note",
        suspendGym = "Suspend",
        activateGym = "Activate",
        viewReceipt = "View Private Receipt",
        hiddenInviteCodes = "Hidden Invitation Codes",
        createInviteCode = "Save Invitation Code",
        maxUses = "Max Uses (Optional)",
        auditLogsTitle = "Security & Audit Log",
        conflictTitle = "Sync Conflict Detected",
        keepLocal = "Keep Device Version",
        useCloud = "Use Cloud Version",
        expiryAlertDays = "Expiry Alert Window (Days)",
        appearanceTitle = "Appearance",
        appearanceSubtitle = "Choose your preferred visual theme (saved offline)",
        themeObsidianTitle = "Obsidian Blue",
        themeObsidianDesc = "Dark slate interface with shiny blue accent",
        themeRoyalLightTitle = "Royal Blue Light",
        themeRoyalLightDesc = "Clean light surface with royal blue accent",
        themeBlackWhiteTitle = "Black & White",
        themeBlackWhiteDesc = "Minimal monochrome white, charcoal, and black",
        themeSelectedBadge = "Active",
        userNameLabel = "Owner Name",
        emailLabel = "Email",
        registrationDateLabel = "Registered",
        selectedPlanLabel = "Selected Plan",
        appliedCodeLabel = "Invite Code",
        paymentStatusLabel = "Payment Status",
        viewPaymentHistory = "Payment History",
        pauseAccount = "Pause",
        resumeAccount = "Resume",
        blockAccount = "Block",
        unblockAccount = "Unblock",
        deleteAccount = "Delete Account",
        deleteAccountConfirm = "Soft-delete this account and revoke access? Historical payment records remain archived for auditing.",
        billingCycleLabel = "Billing Cycle",
        applicableInviteCode = "Applicable Invite Code (Optional)",
        annualOriginalPrice = "Annual Original Price (PKR)",
        annualFinalPrice = "Annual Final Price (PKR)",
        expiryDateOptional = "Expiry Date (Optional YYYY-MM-DD)",
        accountPausedLabel = "PAUSED",
        accountBlockedLabel = "BLOCKED"
    )
)

val UrduStrings = AppStrings(
    general = GeneralAuthStrings(
        appName = "جم سیلز ٹریکر",
        tagline = "آف لائن فرسٹ جم مینجمنٹ اور سیلز",
        languageEnglish = "English",
        languageUrdu = "اردو",
        switchLanguage = "زبان",
        signIn = "سائن ان",
        signUp = "مالک اکاؤنٹ بنائیں",
        email = "ای میل ایڈریس",
        password = "پاس ورڈ",
        fullName = "پورا نام",
        phoneNumber = "فون نمبر",
        gymName = "جم کا نام",
        city = "شہر",
        createAccount = "اکاؤنٹ بنائیں",
        setupYourGym = "اپنا جم سیٹ اپ کریں",
        setupGymSubtitle = "ممبرز، فیس اور اخراجات کا ریکارڈ رکھنے کے لیے جم پروفائل بنائیں۔",
        continueToDashboard = "ڈیش بورڈ پر جائیں",
        offlineCachedSession = "آف لائن سیشن محفوظ اسٹوریج سے بحال کر دیا گیا",
        authErrorInvalid = "براہ کرم درست تفصیلات درج کریں",
        signOut = "سائن آؤٹ",
        signOutConfirmTitle = "سائن آؤٹ کریں؟",
        signOutConfirmBody = "غیر سنک شدہ ڈیٹا محفوظ رہے گا یا آپ لوکل سیشن صاف کر سکتے ہیں۔",
        cancel = "منسوخ کریں",
        confirm = "تصدیق کریں",
        save = "محفوظ کریں",
        delete = "حذف کریں",
        edit = "ترمیم",
        close = "بند کریں",
        retry = "دوبارہ کوشش",
        refresh = "ریفریش",
        syncNow = "ابھی سنک کریں",
        roleGymAdmin = "جم ایڈمن",
        roleSuperAdmin = "سپر ایڈمن",
        navDashboard = "ڈیش بورڈ",
        navMembers = "ممبرز",
        navFee = "فیس",
        navExpenses = "اخراجات",
        navPlans = "پلانز",
        navSubscription = "سبسکرپشن",
        navSettings = "سیٹنگز",
        navOverview = "جائزہ",
        navGyms = "اکاؤنٹس",
        navPayRequests = "ادائیگیاں",
        navPlansInvites = "پلانز اور کوڈز",
        navPlatformSettings = "پلیٹ فارم",
        statusOnline = "آن لائن",
        statusOffline = "آف لائن",
        statusSyncing = "سنک ہو رہا ہے",
        statusPendingSync = "سنک باقی ہے",
        statusSyncFailed = "سنک ناکام",
        pendingCountSuffix = "باقی",
        lastSyncedPrefix = "آخری سنک:",
        neverSynced = "ابھی سنک نہیں ہوا",
        savedLocallyPendingSync = "فون میں محفوظ ہو گیا۔ آن لائن ہونے پر سنک ہوگا۔",
        offlinePrivilegedBlocked = "سپر ایڈمن کارروائیوں کے لیے انٹرنیٹ ضروری ہے۔",
        demoBannerTitle = "ڈیمو موڈ فعال ہے",
        demoBannerBody = "نمونہ ریکارڈز الگ ٹیگ کیے گئے ہیں اور اصل ریکارڈز کو متاثر نہیں کریں گے۔",
        demoDataSetting = "ڈیمو ڈیٹا ٹولز",
        loadDemoData = "نمونہ ڈیمو ڈیٹا شامل کریں",
        deleteDemoData = "صرف ڈیمو ڈیٹا حذف کریں",
        deleteDemoConfirm = "صرف ڈیمو ٹیگ شدہ ریکارڈز حذف ہوں گے۔ اصل ڈیٹا محفوظ رہے گا۔",
        accountBlockedNotice = "یہ اکاؤنٹ پلیٹ فارم ایڈمنسٹریٹر کی جانب سے بلاک کر دیا گیا ہے۔",
        accountPausedNotice = "یہ جم سبسکرپشن فی الحال موقوف (Paused) ہے۔",
        navFeeExpense = "فیس اور اخراجات",
        subTabFee = "فیس",
        subTabExpenses = "اخراجات",
        subTabPlans = "پلانز"
    ),
    dashboard = DashboardStrings(
        totalMembers = "کل ممبرز",
        activeMembers = "فعال ممبرز",
        expiredMemberships = "ختم شدہ",
        expiringSoon = "جلد ختم ہونے والے",
        totalCollectedFees = "کل وصول شدہ فیس",
        totalExpensesLabel = "کل اخراجات",
        netProfit = "خالص منافع",
        monthlyCollections = "وصولیاں",
        pendingDues = "واجب الادا فیس",
        keyExpenses = "اخراجات",
        filterToday = "آج",
        filterWeek = "اس ہفتے",
        filterMonth = "اس ماہ",
        filterCustom = "مخصوص",
        addMember = "نیا ممبر",
        recordPayment = "فیس درج کریں",
        addExpense = "خرچ درج کریں",
        subscriptionNoticeSuspended = "جم اکاؤنٹ موقوف یا معطل ہے۔ سپورٹ سے رابطہ کریں یا تجدید بھیجیں۔",
        subscriptionNoticeTrial = "ٹرائل فعال ہے — بینک ٹرانسفر سے سبسکرپشن منتخب کریں۔",
        noDashboardDataYet = "شروع کرنے کے لیے اپنا پہلا ممبر یا ممبرشپ پلان شامل کریں۔",
        newThisMonth = "اس ماہ نئے ممبرز",
        monthlyRevenue = "ماہانہ آمدن",
        totalRegistered = "کل رجسٹرڈ",
        subscriptionUsage = "سبسکرپشن اور استعمال",
        upgradeRenew = "سبسکرپشن / تجدید",
        activeMembersPreview = "فعال ممبرز",
        recentPaymentsPreview = "حالیہ ادائیگیاں",
        viewAll = "سب دیکھیں",
        feesLabel = "فیس",
        noPaymentsYet = "ابھی تک کوئی ادائیگی درج نہیں ہوئی۔"
    ),
    members = MemberUiStrings(
        searchMembersHint = "نام یا فون سے تلاش کریں...",
        filterAll = "سب",
        filterActive = "فعال",
        filterExpired = "ختم شدہ",
        filterArchived = "آرکائیو",
        memberDetails = "ممبر کی تفصیلات",
        editMember = "ممبر میں ترمیم",
        archiveMember = "آرکائیو کریں",
        restoreMember = "بحال کریں",
        joinDate = "شمولیت کی تاریخ",
        startDate = "شروع کی تاریخ",
        expiryDate = "اختتامی تاریخ",
        membershipPlan = "ممبرشپ پلان",
        feeAmount = "فیس (روپے)",
        discountAmount = "رعایت (روپے)",
        emergencyContact = "ہنگامی رابطہ",
        gender = "جنس",
        notes = "نوٹس",
        duplicatePhoneWarning = "اس جم میں ایک اور ممبر کا یہی فون نمبر درج ہے۔",
        familyMemberOverride = "خاندانی ممبر کے لیے مشترک نمبر کی اجازت دیں",
        noMembersTitle = "کوئی ممبر نہیں ملا",
        noMembersBody = "آف لائن ہونے پر بھی نیا ممبر شامل کرنے کے لیے + دبائیں۔",
        paidLabel = "ادا شدہ",
        pendingLabel = "زیر التوا",
        overdueLabel = "تاخیر شدہ",
        leftLabel = "چھوڑ گئے",
        sortLabel = "ترتیب",
        sortName = "نام",
        sortExpiry = "اختتامی تاریخ",
        sortJoinDate = "شمولیت کی تاریخ",
        sortDueAmount = "واجب الادا رقم",
        profilePhoto = "پروفائل تصویر",
        choosePhoto = "تصویر منتخب کریں",
        removePhoto = "ہٹائیں",
        admissionFee = "داخلہ فیس (روپے)",
        admissionFeeReceived = "داخلہ فیس وصول ہو گئی",
        initialPayment = "ابتدائی ادائیگی (روپے)",
        membershipHistory = "ممبرشپ کی تاریخ",
        financialSummary = "مالی خلاصہ",
        totalMembershipFees = "کل ممبرشپ فیس",
        totalPaid = "کل ادا شدہ",
        outstandingBalance = "بقایا رقم",
        nextDueDate = "اگلی مقررہ تاریخ",
        paymentStatus = "ادائیگی کی حالت",
        remainingBalance = "باقی رقم",
        renewMembership = "ممبرشپ کی تجدید",
        markAsLeft = "جم چھوڑنے کا نشان لگائیں",
        markAsLeftConfirm = "کیا آپ اس ممبر کو چھوڑنے والا قرار دینا چاہتے ہیں؟ تمام پرانا ممبرشپ اور فیس کا ریکارڈ محفوظ رہے گا۔",
        memberIdLabel = "ممبر آئی ڈی",
        collectFee = "فیس وصول کریں",
        memberLeftSaved = "ممبر کو لیفٹ قرار دے دیا گیا۔ ریکارڈ محفوظ ہے۔",
        renewalSaved = "ممبرشپ کی تجدید محفوظ کر لی گئی۔",
        paidForMonthLabel = "ادا شدہ",
        unpaidForMonthLabel = "غیر ادا شدہ",
        alreadyPaidMonthLabel = "اس مہینے کی فیس پہلے ہی ادا ہو چکی ہے"
    ),
    operations = OperationsUiStrings(
        tabPlans = "پلانز",
        tabPayments = "فیس",
        tabExpenses = "اخراجات",
        tabReports = "رپورٹس",
        addPlan = "نیا پلان",
        planName = "پلان کا نام",
        durationDays = "مدت (دن)",
        planFee = "پلان فیس (روپے)",
        paymentMethod = "ادائیگی کا طریقہ",
        cash = "نقد",
        bankTransfer = "بینک ٹرانسفر",
        card = "کارڈ",
        otherMethod = "دیگر",
        transactionType = "لین دین کی قسم",
        fullPayment = "مکمل ادائیگی",
        partialPayment = "جزوی ادائیگی",
        refund = "واپسی",
        adjustment = "ایڈجسٹمنٹ",
        dueAmount = "بقایا رقم (روپے)",
        expenseCategory = "قسم",
        description = "تفصیل",
        dailySummary = "یومیہ خلاصہ",
        monthlySummary = "ماہانہ خلاصہ",
        collectionsReport = "وصولیوں کی رپورٹ",
        expensesReport = "اخراجات کی رپورٹ",
        outstandingDuesReport = "بقایا جات کی رپورٹ",
        collectedThisMonth = "اس ماہ کی وصولی",
        dueAndOverdue = "واجب الادا اور تاخیر",
        totalCollected = "کل وصولی",
        overdueMembersCount = "تاخیر والے ممبرز",
        tabDueAndOverdue = "واجب الادا فیس",
        tabPaymentHistory = "ادائیگیوں کی تاریخ",
        selectMember = "ممبر منتخب کریں",
        selectMembership = "متعلقہ ممبرشپ",
        totalDueLabel = "کل بقایا",
        paymentDate = "ادائیگی کی تاریخ",
        payFullDue = "مکمل بقایا",
        noDueMembers = "کسی ممبر کے ذمے بقایا رقم نہیں ہے۔",
        editExpense = "خرچ میں ترمیم",
        deleteExpense = "خرچ حذف کریں",
        deleteExpenseConfirm = "کیا آپ اس خرچ کو حذف کرنا چاہتے ہیں؟ کل اخراجات اور خالص منافع اپڈیٹ ہو جائیں گے۔",
        expenseDeleted = "خرچ حذف کر دیا گیا۔",
        noExpensesYet = "ابھی تک کوئی خرچ درج نہیں ہوا۔",
        noPlansYet = "ابھی تک کوئی پلان نہیں ہے۔ نیا پلان شامل کریں۔",
        categoryFilterAll = "تمام اقسام",
        customCategoryHint = "یا اپنی مرضی کی قسم لکھیں",
        duplicateMonthPaymentBlocked = "اس مہینے کی فیس پہلے ہی ادا ہو چکی ہے۔ ڈبل ادائیگی کی اجازت نہیں۔",
        startNewMonthCycleLabel = "نئے مہینے کی فیس وصول کریں"
    ),
    subscription = SubscriptionUiStrings(
        currentSubscription = "سبسکرپشن کی صورتحال",
        statusLabel = "حالت",
        renewalDate = "اختتام / اگلی ادائیگی",
        availablePlans = "سبسکرپشن پلانز",
        firstPaymentLabel = "پہلی ادائیگی",
        monthlyFeeLabel = "ماہانہ تجدید",
        inviteCodeLabel = "انویٹیشن کوڈ (اختیاری)",
        inviteCodeHint = "اگر کوڈ موجود ہو تو درج کریں",
        applyCode = "لاگو کریں",
        removeCode = "ہٹائیں",
        finalAmountDue = "حتمی واجب الادا رقم",
        bankTransferDetails = "آفیشل بینک اکاؤنٹ کی تفصیلات",
        bankName = "بینک کا نام",
        accountTitle = "اکاؤنٹ ٹائٹل",
        accountIban = "اکاؤنٹ نمبر / IBAN",
        transferInstructions = "ریفرنس کی ہدایات",
        supportContact = "سپورٹ رابطہ",
        payerNameLabel = "رقم بھیجنے والے کا نام",
        payerPhoneLabel = "رقم بھیجنے والے کا فون نمبر",
        copyGymProfileDetails = "میرے جم پروفائل کی تفصیلات کاپی کریں",
        selectReceiptImage = "بینک رسید کی تصویر منسلک کریں",
        receiptAttached = "رسید منسلک ہو گئی",
        submitPaymentRequest = "بینک ٹرانسفر کی درخواست جمع کریں",
        pendingUploadSubmission = "اپ لوڈ / تصدیق زیر التوا",
        manualApprovalNotice = "صرف بینک ٹرانسفر۔ سپر ایڈمن کی منظوری کے بعد ہی اکاؤنٹ فعال ہوگا۔",
        paymentHistory = "ادائیگی کی درخواستوں کی تاریخ",
        accountNumber = "اکاؤنٹ نمبر",
        ibanLabel = "آئی بی اے این (IBAN)",
        branchName = "برانچ کا نام",
        copiedSuccessfully = "کامیابی سے کاپی ہو گیا",
        copyLabel = "کاپی",
        memberLimitUsage = "رجسٹرڈ ممبرز",
        unlimitedMembers = "لامحدود",
        firstPayment = "پہلی ادائیگی",
        monthlyRenewal = "ماہانہ تجدید",
        originalPrice = "اصل قیمت",
        finalPrice = "حتمی قیمت",
        discountBadge = "رعایت",
        youSave = "آپ کی بچت",
        oneTimeAnnualNote = "12 ماہ کی رسائی — صرف ایک پیشگی ادائیگی (میعاد ختم ہونے تک کوئی ماہانہ فیس نہیں)۔",
        monthlyRenewalOnlyNote = "پہلی ادائیگی مکمل ہو چکی ہے — اب صرف ماہانہ تجدید لاگو ہے۔",
        activeAnnualUntil = "فعال 12 ماہ کا سالانہ پلان میعاد تک:",
        monthlyCycleLabel = "ماہانہ",
        annualCycleLabel = "سالانہ (12 ماہ)",
        customCycleLabel = "مخصوص",
        freePlanBadge = "مفت پلان",
        freeLimitUsagePrefix = "فعال ممبرز",
        freeLimitReachedMessage = "آپ فری پلان پر 15 ممبرز کی حد تک پہنچ چکے ہیں۔ لامحدود ممبرز شامل کرنے کے لیے اپنی سبسکرپشن اپ گریڈ کریں۔",
        subscriptionExpiredTitle = "سبسکرپشن ختم ہو چکی ہے",
        subscriptionExpiredMessage = "آپ کی سبسکرپشن ختم ہو چکی ہے۔ تمام پرانا ریکارڈ محفوظ اور پڑھنے کے لیے دستیاب ہے۔ نئے ممبر شامل کرنے یا فیس وصول کرنے کے لیے تجدید کریں۔",
        readOnlyExpiredNotice = "سبسکرپشن ختم ہونے کی وجہ سے صرف دیکھنے کی اجازت ہے"
    ),
    adminTheme = AdminThemeUiStrings(
        platformOverview = "پلیٹ فارم کا جائزہ",
        totalGyms = "کل رجسٹرڈ اکاؤنٹس",
        activePaidGyms = "فعال سبسکرپشنز",
        trialGyms = "ٹرائل اکاؤنٹس",
        suspendedGyms = "معطل اکاؤنٹس",
        expiredSubscriptions = "ختم شدہ سبسکرپشنز",
        pausedAccounts = "موقوف اکاؤنٹس",
        blockedAccounts = "بلاک شدہ اکاؤنٹس",
        monthlyRevenueLabel = "ماہانہ آمدن",
        annualRevenueLabel = "سالانہ آمدن",
        pendingRequests = "زیر التوا ادائیگیاں",
        totalMembersPlatform = "کل ممبرز (تمام جمز)",
        approve = "منظور کریں",
        reject = "مسترد کریں",
        requestResubmission = "دوبارہ جمع کرائیں",
        decisionReason = "فیصلے کی وجہ / نوٹ",
        suspendGym = "معطل کریں",
        activateGym = "فعال کریں",
        viewReceipt = "نجی رسید دیکھیں",
        hiddenInviteCodes = "خفیہ انویٹیشن کوڈز",
        createInviteCode = "انویٹیشن کوڈ محفوظ کریں",
        maxUses = "زیادہ سے زیادہ استعمال",
        auditLogsTitle = "سیکیورٹی اور آڈٹ لاگ",
        conflictTitle = "سنک تنازعہ",
        keepLocal = "فون والا ورژن رکھیں",
        useCloud = "کلاؤڈ ورژن استعمال کریں",
        expiryAlertDays = "میعاد ختم ہونے کی اطلاع (دن)",
        appearanceTitle = "ظاہری شکل",
        appearanceSubtitle = "اپنی پسندیدہ تھیم منتخب کریں (آف لائن محفوظ رہتی ہے)",
        themeObsidianTitle = "اوبسیڈین بلیو",
        themeObsidianDesc = "گہرا ڈارک انٹرفیس چمکدار نیلے رنگ کے ساتھ",
        themeRoyalLightTitle = "رائل بلیو لائٹ",
        themeRoyalLightDesc = "روشن سفید پس منظر شاہی نیلے رنگ کے ساتھ",
        themeBlackWhiteTitle = "بلیک اینڈ وائٹ",
        themeBlackWhiteDesc = "پروفیشنل مونوکروم سفید، چارکول اور سیاہ ڈیزائن",
        themeSelectedBadge = "فعال",
        userNameLabel = "مالک کا نام",
        emailLabel = "ای میل",
        registrationDateLabel = "رجسٹریشن کی تاریخ",
        selectedPlanLabel = "منتخب پلان",
        appliedCodeLabel = "انویٹیشن کوڈ",
        paymentStatusLabel = "ادائیگی کی حالت",
        viewPaymentHistory = "ادائیگیوں کی تاریخ",
        pauseAccount = "موقوف کریں",
        resumeAccount = "بحال کریں",
        blockAccount = "بلاک کریں",
        unblockAccount = "ان بلاک کریں",
        deleteAccount = "اکاؤنٹ حذف کریں",
        deleteAccountConfirm = "کیا آپ اس اکاؤنٹ کو حذف اور رسائی بند کرنا چاہتے ہیں؟ آڈٹ کے لیے پرانی ادائیگیوں کا ریکارڈ محفوظ رہے گا۔",
        billingCycleLabel = "بلنگ سائیکل",
        applicableInviteCode = "لاگو انویٹیشن کوڈ (اختیاری)",
        annualOriginalPrice = "سالانہ اصل قیمت (روپے)",
        annualFinalPrice = "سالانہ حتمی قیمت (روپے)",
        expiryDateOptional = "میعاد ختم ہونے کی تاریخ (اختیاری)",
        accountPausedLabel = "موقوف",
        accountBlockedLabel = "بلاک"
    )
)

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
