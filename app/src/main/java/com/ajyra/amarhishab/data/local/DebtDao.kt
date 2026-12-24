package com.ajyra.amarhishab.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDebts(debts: List<DebtRecordEntity>)

    @Update
    suspend fun updateDebt(debt: DebtRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayment(repayment: DebtRepaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRepayments(repayments: List<DebtRepaymentEntity>)

    @Query("SELECT * FROM debt_records WHERE workspace = :workspace ORDER BY isArchived ASC, date DESC, createdAt DESC")
    fun observeDebtsByWorkspace(workspace: String): Flow<List<DebtRecordEntity>>

    @Query("SELECT * FROM debt_repayments WHERE workspace = :workspace ORDER BY date DESC, createdAt DESC")
    fun observeRepaymentsByWorkspace(workspace: String): Flow<List<DebtRepaymentEntity>>

    @Query("SELECT * FROM debt_records WHERE workspace = :workspace ORDER BY isArchived ASC, date DESC, createdAt DESC")
    suspend fun getDebtsByWorkspaceList(workspace: String): List<DebtRecordEntity>

    @Query("SELECT * FROM debt_repayments WHERE workspace = :workspace ORDER BY date DESC, createdAt DESC")
    suspend fun getRepaymentsByWorkspaceList(workspace: String): List<DebtRepaymentEntity>

    @Query("SELECT * FROM debt_records ORDER BY date DESC, createdAt DESC")
    suspend fun getAllDebtsList(): List<DebtRecordEntity>

    @Query("SELECT * FROM debt_repayments ORDER BY date DESC, createdAt DESC")
    suspend fun getAllRepaymentsList(): List<DebtRepaymentEntity>

    @Query("SELECT * FROM debt_records WHERE id = :id LIMIT 1")
    suspend fun getDebtById(id: String): DebtRecordEntity?

    @Query("SELECT * FROM debt_repayments WHERE debtId = :debtId ORDER BY date DESC, createdAt DESC")
    fun observeRepaymentsForDebt(debtId: String): Flow<List<DebtRepaymentEntity>>

    @Query("SELECT * FROM debt_repayments WHERE debtId = :debtId ORDER BY date DESC, createdAt DESC")
    suspend fun getRepaymentsForDebtList(debtId: String): List<DebtRepaymentEntity>

    @Query("SELECT * FROM debt_repayments WHERE id = :id LIMIT 1")
    suspend fun getRepaymentById(id: String): DebtRepaymentEntity?

    @Query("UPDATE debt_records SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :debtId")
    suspend fun setDebtArchived(debtId: String, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM debt_repayments WHERE id = :repaymentId")
    suspend fun deleteRepaymentById(repaymentId: String)

    @Query("DELETE FROM debt_repayments WHERE debtId = :debtId")
    suspend fun deleteRepaymentsForDebt(debtId: String)

    @Query("DELETE FROM debt_records WHERE id = :debtId")
    suspend fun deleteDebtById(debtId: String)

    @Query("DELETE FROM debt_repayments")
    suspend fun deleteAllRepayments()

    @Query("DELETE FROM debt_records")
    suspend fun deleteAllDebts()
}
