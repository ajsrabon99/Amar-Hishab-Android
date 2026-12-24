package com.ajyra.amarhishab.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FinancialAccountDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: FinancialAccountEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(accounts: List<FinancialAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<FinancialAccountEntity>)

    @Update
    suspend fun update(account: FinancialAccountEntity)

    @Query("SELECT * FROM financial_accounts WHERE workspace = :workspace ORDER BY isArchived ASC, isLegacyDefault DESC, createdAt ASC")
    fun observeAccountsByWorkspace(workspace: String): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts WHERE workspace = :workspace AND isArchived = 0 ORDER BY isLegacyDefault DESC, createdAt ASC")
    fun observeActiveAccountsByWorkspace(workspace: String): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts WHERE workspace = :workspace ORDER BY isArchived ASC, isLegacyDefault DESC, createdAt ASC")
    suspend fun getAccountsByWorkspaceList(workspace: String): List<FinancialAccountEntity>

    @Query("SELECT * FROM financial_accounts ORDER BY workspace ASC, isArchived ASC, isLegacyDefault DESC, createdAt ASC")
    suspend fun getAllAccountsList(): List<FinancialAccountEntity>

    @Query("SELECT * FROM financial_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): FinancialAccountEntity?

    @Query("SELECT * FROM financial_accounts WHERE workspace = :workspace AND LOWER(legacyCode) = LOWER(:legacyCode) LIMIT 1")
    suspend fun getAccountByLegacyCode(workspace: String, legacyCode: String): FinancialAccountEntity?

    @Query("SELECT COUNT(*) FROM financial_accounts WHERE workspace = :workspace")
    suspend fun getCountByWorkspace(workspace: String): Int

    @Query("UPDATE financial_accounts SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM financial_accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM financial_accounts")
    suspend fun deleteAll()
}
