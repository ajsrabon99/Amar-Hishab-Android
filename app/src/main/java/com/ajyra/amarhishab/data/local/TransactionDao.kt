package com.ajyra.amarhishab.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    fun getAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    suspend fun getAllTransactionsList(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE workspace = :workspace AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    fun getTransactionsByWorkspace(workspace: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE workspace = :workspace AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    suspend fun getTransactionsByWorkspaceList(workspace: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE workspace = :workspace AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC LIMIT :limit")
    fun getRecentTransactionsByWorkspace(workspace: String, limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE workspace = :workspace AND syncStatus != 'PENDING_DELETE'")
    suspend fun getCountByWorkspace(workspace: String): Int

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC LIMIT :limit")
    fun getRecentTransactions(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE workspace = :workspace AND periodId = :periodId AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    fun getTransactionsByPeriod(workspace: String, periodId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE periodId = :periodId AND syncStatus != 'PENDING_DELETE' ORDER BY date DESC, createdAt DESC")
    suspend fun getTransactionsByPeriodList(periodId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE periodId = :periodId AND isCarryForward = 1 AND syncStatus != 'PENDING_DELETE' LIMIT 1")
    suspend fun getCarryForwardForPeriod(periodId: String): TransactionEntity?

    @Query("UPDATE transactions SET periodId = :newPeriodId WHERE periodId = :oldPeriodId")
    suspend fun reassignPeriod(oldPeriodId: String, newPeriodId: String)

    @Query("SELECT * FROM transactions WHERE syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'FAILED')")
    suspend fun getPendingSyncTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE syncStatus = 'PENDING_DELETE'")
    suspend fun getPendingDeleteTransactions(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE syncStatus != 'PENDING_DELETE'")
    suspend fun getCount(): Int

    @Query("UPDATE transactions SET syncStatus = 'PENDING_DELETE' WHERE id = :id")
    suspend fun markPendingDelete(id: String)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE workspace = :workspace AND syncStatus != 'PENDING_DELETE' AND " +
            "(LOWER(accountCode) IN (:accountRefs) OR LOWER(COALESCE(toAccountCode, '')) IN (:accountRefs))"
    )
    suspend fun countTransactionsUsingAccountRefs(workspace: String, accountRefs: List<String>): Int
}
