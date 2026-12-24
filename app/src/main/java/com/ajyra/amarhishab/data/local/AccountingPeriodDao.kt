package com.ajyra.amarhishab.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountingPeriodDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(period: AccountingPeriodEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(period: AccountingPeriodEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(periods: List<AccountingPeriodEntity>)

    @Update
    suspend fun update(period: AccountingPeriodEntity)

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace AND status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    fun observeActivePeriod(workspace: String): Flow<AccountingPeriodEntity?>

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace AND status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getActivePeriod(workspace: String): AccountingPeriodEntity?

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace AND carryForwardStatus = 'PENDING' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getPendingCarryForwardPeriod(workspace: String): AccountingPeriodEntity?

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace AND status = 'ARCHIVED' ORDER BY startDate DESC, createdAt DESC")
    fun observeArchivedPeriods(workspace: String): Flow<List<AccountingPeriodEntity>>

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace AND status = 'ARCHIVED' ORDER BY startDate DESC, createdAt DESC")
    suspend fun getArchivedPeriods(workspace: String): List<AccountingPeriodEntity>

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace ORDER BY startDate DESC, createdAt DESC")
    fun observePeriodsByWorkspace(workspace: String): Flow<List<AccountingPeriodEntity>>

    @Query("SELECT * FROM accounting_periods WHERE workspace = :workspace ORDER BY startDate DESC, createdAt DESC")
    suspend fun getPeriodsByWorkspace(workspace: String): List<AccountingPeriodEntity>

    @Query("SELECT * FROM accounting_periods ORDER BY createdAt ASC")
    suspend fun getAllPeriodsList(): List<AccountingPeriodEntity>

    @Query("SELECT * FROM accounting_periods WHERE id = :id LIMIT 1")
    suspend fun getPeriodById(id: String): AccountingPeriodEntity?

    @Query("SELECT * FROM accounting_periods WHERE previousPeriodId = :previousPeriodId LIMIT 1")
    suspend fun getChildPeriod(previousPeriodId: String): AccountingPeriodEntity?

    @Query("SELECT COUNT(*) FROM accounting_periods WHERE workspace = :workspace AND status = 'ACTIVE'")
    suspend fun getActiveCountByWorkspace(workspace: String): Int

    @Query("DELETE FROM accounting_periods WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM accounting_periods")
    suspend fun deleteAll()
}
