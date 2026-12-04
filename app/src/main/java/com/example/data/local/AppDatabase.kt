package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GymEntity::class,
        MembershipPlanEntity::class,
        MemberEntity::class,
        MemberMembershipEntity::class,
        MemberPaymentEntity::class,
        ExpenseEntity::class,
        PlatformPlanEntity::class,
        SubscriptionRequestEntity::class,
        AppSettingsEntity::class,
        OutboxOperationEntity::class,
        SyncConflictEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gymDao(): GymDao
    abstract fun membershipPlanDao(): MembershipPlanDao
    abstract fun memberDao(): MemberDao
    abstract fun memberMembershipDao(): MemberMembershipDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun outboxDao(): OutboxDao
    abstract fun conflictDao(): ConflictDao

    suspend fun clearAllUserScopedTables() {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            clearAllTables()
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE gym_members ADD COLUMN admissionFee TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE gym_members ADD COLUMN admissionFeeReceived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE gym_members ADD COLUMN photoUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE member_payments ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE member_payments ADD COLUMN remainingBalance TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN accountNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN iban TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN branchName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Safely remove attendance table & queued attendance outbox items
                db.execSQL("DROP TABLE IF EXISTS attendance")
                db.execSQL("DELETE FROM outbox_operations WHERE entityType = 'ATTENDANCE'")

                // 2. Rebuild gyms table without allowDuplicateAttendancePerDay and with V3 columns
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS gyms_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        ownerId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        address TEXT NOT NULL,
                        city TEXT NOT NULL,
                        currency TEXT NOT NULL,
                        subscriptionStatus TEXT NOT NULL,
                        currentPlanId TEXT,
                        subscriptionBillingCycle TEXT NOT NULL DEFAULT 'monthly',
                        hasCompletedFirstPayment INTEGER NOT NULL DEFAULT 0,
                        lockedPlanName TEXT,
                        lockedFirstPaymentAmount TEXT,
                        lockedMonthlyFeeAmount TEXT,
                        lockedAnnualAmount TEXT,
                        lockedInviteCode TEXT,
                        subscriptionStartedAt TEXT,
                        subscriptionExpiresAt TEXT,
                        suspensionReason TEXT,
                        isBlocked INTEGER NOT NULL DEFAULT 0,
                        blockedReason TEXT,
                        expiryAlertDays INTEGER NOT NULL DEFAULT 7,
                        isDemo INTEGER NOT NULL DEFAULT 0,
                        version INTEGER NOT NULL DEFAULT 1,
                        updatedAt TEXT NOT NULL,
                        deletedAt TEXT,
                        syncStatus TEXT NOT NULL DEFAULT 'SYNCED'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO gyms_new (
                        id, ownerId, name, phone, address, city, currency, subscriptionStatus,
                        currentPlanId, subscriptionStartedAt, subscriptionExpiresAt, suspensionReason,
                        expiryAlertDays, isDemo, version, updatedAt, deletedAt, syncStatus
                    )
                    SELECT
                        id, ownerId, name, phone, address, city, currency, subscriptionStatus,
                        currentPlanId, subscriptionStartedAt, subscriptionExpiresAt, suspensionReason,
                        expiryAlertDays, isDemo, version, updatedAt, deletedAt, syncStatus
                    FROM gyms
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE gyms")
                db.execSQL("ALTER TABLE gyms_new RENAME TO gyms")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_gyms_ownerId ON gyms(ownerId)")

                // 3. Extend platform_subscription_plans & subscription_requests
                db.execSQL("ALTER TABLE platform_subscription_plans ADD COLUMN billingCycle TEXT NOT NULL DEFAULT 'monthly'")
                db.execSQL("ALTER TABLE platform_subscription_plans ADD COLUMN originalPrice TEXT NOT NULL DEFAULT '8000.00'")
                db.execSQL("ALTER TABLE platform_subscription_plans ADD COLUMN discountPercentage TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE platform_subscription_plans ADD COLUMN applicableInviteCode TEXT")

                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN billingCycle TEXT NOT NULL DEFAULT 'monthly'")
                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN originalAmount TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN discountPercentage TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN savingsAmount TEXT NOT NULL DEFAULT '0.00'")
                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN durationDays INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE subscription_requests ADD COLUMN isRenewal INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE member_memberships ADD COLUMN billingMonth TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE member_payments ADD COLUMN billingMonth TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE member_memberships SET billingMonth = substr(startDate, 1, 7) WHERE billingMonth = '' AND length(startDate) >= 7")
                db.execSQL("UPDATE member_payments SET billingMonth = substr(COALESCE(NULLIF(paidDate, ''), paidAt), 1, 7) WHERE billingMonth = ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gym_sales_tracker.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
