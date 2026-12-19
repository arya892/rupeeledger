package com.personal.rupeeledger.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.personal.rupeeledger.data.local.entity.AllocationRuleEntity
import com.personal.rupeeledger.data.local.entity.BankAccountEntity
import com.personal.rupeeledger.data.local.entity.DetectedNotificationEntity
import com.personal.rupeeledger.data.local.entity.LedgerTransactionEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningEntryEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningSourceEntity
import com.personal.rupeeledger.data.local.entity.SavingsGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {
    @Query("SELECT * FROM bank_accounts ORDER BY isPrimary DESC, createdAt ASC")
    fun observeAll(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts ORDER BY isPrimary DESC, createdAt ASC")
    suspend fun getAll(): List<BankAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BankAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<BankAccountEntity>)

    @Update
    suspend fun update(entity: BankAccountEntity)

    @Delete
    suspend fun delete(entity: BankAccountEntity)

    @Query("DELETE FROM bank_accounts")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM ledger_transactions ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<LedgerTransactionEntity>>

    @Query("SELECT * FROM ledger_transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getAll(): List<LedgerTransactionEntity>

    @Query("SELECT * FROM ledger_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LedgerTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LedgerTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<LedgerTransactionEntity>)

    @Update
    suspend fun update(entity: LedgerTransactionEntity)

    @Delete
    suspend fun delete(entity: LedgerTransactionEntity)

    @Query("DELETE FROM ledger_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ledger_transactions")
    suspend fun deleteAll()
}

@Dao
interface MicroEarningDao {
    @Query("SELECT * FROM micro_earning_sources ORDER BY name ASC")
    fun observeSources(): Flow<List<MicroEarningSourceEntity>>

    @Query("SELECT * FROM micro_earning_sources ORDER BY name ASC")
    suspend fun getSources(): List<MicroEarningSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSource(entity: MicroEarningSourceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSources(entities: List<MicroEarningSourceEntity>)

    @Update
    suspend fun updateSource(entity: MicroEarningSourceEntity)

    @Delete
    suspend fun deleteSource(entity: MicroEarningSourceEntity)

    @Query("DELETE FROM micro_earning_sources")
    suspend fun deleteAllSources()

    @Query("SELECT * FROM micro_earning_entries ORDER BY timestamp DESC, id DESC")
    fun observeEntries(): Flow<List<MicroEarningEntryEntity>>

    @Query("SELECT * FROM micro_earning_entries ORDER BY timestamp DESC, id DESC")
    suspend fun getEntries(): List<MicroEarningEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entity: MicroEarningEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllEntries(entities: List<MicroEarningEntryEntity>)

    @Update
    suspend fun updateEntry(entity: MicroEarningEntryEntity)

    @Delete
    suspend fun deleteEntry(entity: MicroEarningEntryEntity)

    @Query("DELETE FROM micro_earning_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    @Query("DELETE FROM micro_earning_entries WHERE sourceId = :sourceId")
    suspend fun deleteEntriesBySource(sourceId: Long)

    @Query("DELETE FROM micro_earning_entries")
    suspend fun deleteAllEntries()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY createdAt ASC")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<SavingsGoalEntity>)

    @Update
    suspend fun update(entity: SavingsGoalEntity)

    @Delete
    suspend fun delete(entity: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface AllocationRuleDao {
    @Query("SELECT * FROM allocation_rules ORDER BY priority DESC, id ASC")
    fun observeAll(): Flow<List<AllocationRuleEntity>>

    @Query("SELECT * FROM allocation_rules ORDER BY priority DESC, id ASC")
    suspend fun getAll(): List<AllocationRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AllocationRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AllocationRuleEntity>)

    @Update
    suspend fun update(entity: AllocationRuleEntity)

    @Delete
    suspend fun delete(entity: AllocationRuleEntity)

    @Query("DELETE FROM allocation_rules")
    suspend fun deleteAll()
}

@Dao
interface DetectedNotificationDao {
    @Query("SELECT * FROM detected_notifications WHERE status = 'PENDING_REVIEW' ORDER BY timestamp DESC")
    fun observePending(): Flow<List<DetectedNotificationEntity>>

    @Query("SELECT * FROM detected_notifications ORDER BY timestamp DESC")
    suspend fun getAll(): List<DetectedNotificationEntity>

    @Query("SELECT * FROM detected_notifications WHERE status = 'PENDING_REVIEW'")
    suspend fun getPending(): List<DetectedNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DetectedNotificationEntity): Long

    @Query("UPDATE detected_notifications SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM detected_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM detected_notifications")
    suspend fun deleteAll()
}
