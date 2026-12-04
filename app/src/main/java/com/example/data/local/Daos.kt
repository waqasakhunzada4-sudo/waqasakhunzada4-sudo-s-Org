package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GymDao {
    @Query("SELECT * FROM gyms WHERE ownerId = :ownerId AND deletedAt IS NULL ORDER BY updatedAt ASC LIMIT 1")
    fun observePrimaryGym(ownerId: String): Flow<GymEntity?>

    @Query("SELECT * FROM gyms WHERE id = :gymId LIMIT 1")
    suspend fun getGymById(gymId: String): GymEntity?

    @Query("SELECT * FROM gyms WHERE ownerId = :ownerId AND deletedAt IS NULL LIMIT 1")
    suspend fun getPrimaryGym(ownerId: String): GymEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(gym: GymEntity)

    @Query("DELETE FROM gyms WHERE ownerId = :ownerId")
    suspend fun clearForOwner(ownerId: String)
}

@Dao
interface MembershipPlanDao {
    @Query("SELECT * FROM membership_plans WHERE gymId = :gymId AND deletedAt IS NULL ORDER BY durationDays ASC, name ASC")
    fun observePlans(gymId: String): Flow<List<MembershipPlanEntity>>

    @Query("SELECT * FROM membership_plans WHERE id = :planId LIMIT 1")
    suspend fun getById(planId: String): MembershipPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(plan: MembershipPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(plans: List<MembershipPlanEntity>)

    @Query("DELETE FROM membership_plans WHERE gymId = :gymId AND isDemo = 1")
    suspend fun deleteDemoPlans(gymId: String)

    @Query("DELETE FROM membership_plans WHERE gymId = :gymId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedForGym(gymId: String)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM gym_members WHERE gymId = :gymId AND deletedAt IS NULL ORDER BY fullName ASC")
    fun observeMembers(gymId: String): Flow<List<MemberEntity>>

    @Query("SELECT * FROM gym_members WHERE gymId = :gymId AND deletedAt IS NULL")
    suspend fun getMembersOnce(gymId: String): List<MemberEntity>

    @Query("SELECT * FROM gym_members WHERE id = :memberId LIMIT 1")
    suspend fun getById(memberId: String): MemberEntity?

    @Query("SELECT * FROM gym_members WHERE id = :memberId LIMIT 1")
    fun observeById(memberId: String): Flow<MemberEntity?>

    @Query("SELECT * FROM gym_members WHERE gymId = :gymId AND normalizedPhone = :normalizedPhone AND deletedAt IS NULL AND id != :excludeId LIMIT 1")
    suspend fun findDuplicatePhone(gymId: String, normalizedPhone: String, excludeId: String): MemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: MemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(members: List<MemberEntity>)

    @Query("DELETE FROM gym_members WHERE gymId = :gymId AND isDemo = 1")
    suspend fun deleteDemoMembers(gymId: String)
}

@Dao
interface MemberMembershipDao {
    @Query("SELECT * FROM member_memberships WHERE gymId = :gymId AND deletedAt IS NULL ORDER BY startDate DESC, updatedAt DESC")
    fun observeMemberships(gymId: String): Flow<List<MemberMembershipEntity>>

    @Query("SELECT * FROM member_memberships WHERE gymId = :gymId AND memberId = :memberId AND deletedAt IS NULL ORDER BY startDate DESC, updatedAt DESC")
    fun observeForMember(gymId: String, memberId: String): Flow<List<MemberMembershipEntity>>

    @Query("SELECT * FROM member_memberships WHERE gymId = :gymId AND memberId = :memberId AND deletedAt IS NULL ORDER BY startDate DESC, updatedAt DESC")
    suspend fun getForMemberOnce(gymId: String, memberId: String): List<MemberMembershipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(membership: MemberMembershipEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<MemberMembershipEntity>)

    @Query("DELETE FROM member_memberships WHERE gymId = :gymId AND isDemo = 1")
    suspend fun deleteDemoMemberships(gymId: String)
}


@Dao
interface PaymentDao {
    @Query("SELECT * FROM member_payments WHERE gymId = :gymId AND deletedAt IS NULL ORDER BY paidAt DESC")
    fun observePayments(gymId: String): Flow<List<MemberPaymentEntity>>

    @Query("SELECT * FROM member_payments WHERE gymId = :gymId AND memberId = :memberId AND deletedAt IS NULL ORDER BY paidAt DESC")
    fun observeForMember(gymId: String, memberId: String): Flow<List<MemberPaymentEntity>>

    @Query("SELECT * FROM member_payments WHERE gymId = :gymId AND memberId = :memberId AND deletedAt IS NULL ORDER BY paidAt DESC")
    suspend fun getForMemberOnce(gymId: String, memberId: String): List<MemberPaymentEntity>

    @Query("SELECT * FROM member_payments WHERE gymId = :gymId AND idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findByIdempotencyKey(gymId: String, idempotencyKey: String): MemberPaymentEntity?

    @Query("SELECT * FROM member_payments WHERE gymId = :gymId AND deletedAt IS NULL")
    suspend fun getAllOnce(gymId: String): List<MemberPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(payment: MemberPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MemberPaymentEntity>)

    @Query("DELETE FROM member_payments WHERE gymId = :gymId AND isDemo = 1")
    suspend fun deleteDemoPayments(gymId: String)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE gymId = :gymId AND deletedAt IS NULL ORDER BY expenseDate DESC, updatedAt DESC")
    fun observeExpenses(gymId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE gymId = :gymId AND deletedAt IS NULL")
    suspend fun getAllOnce(gymId: String): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE gymId = :gymId AND isDemo = 1")
    suspend fun deleteDemoExpenses(gymId: String)
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM platform_subscription_plans WHERE isActive = 1 AND isPublic = 1 ORDER BY firstPaymentAmount ASC")
    fun observePublicPlans(): Flow<List<PlatformPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlans(plans: List<PlatformPlanEntity>)

    @Query("SELECT * FROM subscription_requests WHERE gymId = :gymId ORDER BY createdAt DESC")
    fun observeRequestsForGym(gymId: String): Flow<List<SubscriptionRequestEntity>>

    @Query("SELECT * FROM subscription_requests WHERE id = :id LIMIT 1")
    suspend fun getRequestById(id: String): SubscriptionRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRequest(request: SubscriptionRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRequests(requests: List<SubscriptionRequestEntity>)

    @Query("SELECT * FROM app_settings WHERE settingKey = 'global' LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AppSettingsEntity)

    @Query("DELETE FROM platform_subscription_plans")
    suspend fun clearPlans()

    @Query("DELETE FROM app_settings")
    suspend fun clearSettings()
}

@Dao
interface OutboxDao {
    @Query("SELECT * FROM outbox_operations WHERE gymId = :gymId OR :gymId = '' ORDER BY createdAt ASC")
    fun observeOutbox(gymId: String): Flow<List<OutboxOperationEntity>>

    @Query("SELECT COUNT(*) FROM outbox_operations WHERE (:gymId = '' OR gymId = :gymId)")
    fun observePendingCount(gymId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM outbox_operations WHERE status = 'FAILED' AND (:gymId = '' OR gymId = :gymId)")
    fun observeFailedCount(gymId: String): Flow<Int>

    @Query("SELECT * FROM outbox_operations WHERE nextRetryAt <= :nowMs ORDER BY createdAt ASC")
    suspend fun getDueOperations(nowMs: Long): List<OutboxOperationEntity>

    @Query("SELECT * FROM outbox_operations WHERE entityId = :entityId AND entityType = :entityType LIMIT 1")
    suspend fun findByEntity(entityType: String, entityId: String): OutboxOperationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(op: OutboxOperationEntity)

    @Query("DELETE FROM outbox_operations WHERE operationId = :operationId")
    suspend fun deleteById(operationId: String)

    @Query("UPDATE outbox_operations SET status = :status, retryCount = :retryCount, nextRetryAt = :nextRetryAt, lastError = :lastError WHERE operationId = :operationId")
    suspend fun updateRetryState(operationId: String, status: String, retryCount: Int, nextRetryAt: Long, lastError: String?)

    @Query("UPDATE outbox_operations SET status = 'PENDING', retryCount = 0, nextRetryAt = 0, lastError = NULL")
    suspend fun resetAllForRetry()

    @Query("DELETE FROM outbox_operations WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface ConflictDao {
    @Query("SELECT * FROM sync_conflicts WHERE gymId = :gymId ORDER BY createdAt DESC")
    fun observeConflicts(gymId: String): Flow<List<SyncConflictEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(conflict: SyncConflictEntity)

    @Query("DELETE FROM sync_conflicts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_conflicts WHERE gymId = :gymId")
    suspend fun clearForGym(gymId: String)
}
