package com.ajyra.amarhishab.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.DebtDao
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.DebtRepaymentEntity
import com.ajyra.amarhishab.data.local.FinancialAccountDao
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtOverviewSummary
import com.ajyra.amarhishab.model.DebtRecord
import com.ajyra.amarhishab.model.DebtRecordWithSummary
import com.ajyra.amarhishab.model.DebtRepayment
import com.ajyra.amarhishab.model.DebtStatus
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.notifications.NotificationEventProcessor
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID

class DebtRepository(
    private val database: AmarHishabDatabase,
    private val debtDao: DebtDao = database.debtDao(),
    private val accountDao: FinancialAccountDao = database.financialAccountDao(),
    private val appContext: Context? = null
) {

    fun observeDebtSummaries(
        workspace: String,
        todayIsoProvider: () -> String = { DateUtils.todayDateString() }
    ): Flow<List<DebtRecordWithSummary>> {
        val ws = Workspace.fromId(workspace).id
        return combine(
            debtDao.observeDebtsByWorkspace(ws),
            debtDao.observeRepaymentsByWorkspace(ws),
            accountDao.observeAccountsByWorkspace(ws)
        ) { debts, repayments, accounts ->
            val domainAccounts = accounts.map { it.toDomain() }
            val domainDebts = debts.map { it.toDomain() }
            val domainRepayments = repayments.map { it.toDomain() }
            buildDebtSummaries(
                debts = domainDebts,
                repayments = domainRepayments,
                accounts = domainAccounts,
                todayIso = todayIsoProvider()
            )
        }
    }

    fun observeDebtOverview(
        workspace: String,
        todayIsoProvider: () -> String = { DateUtils.todayDateString() }
    ): Flow<DebtOverviewSummary> {
        return observeDebtSummaries(workspace, todayIsoProvider).combine(
            kotlinx.coroutines.flow.flowOf(Unit)
        ) { list, _ ->
            computeOverview(list)
        }
    }

    suspend fun getDebtWithSummary(
        debtId: String,
        todayIso: String = DateUtils.todayDateString()
    ): DebtRecordWithSummary? = withContext(Dispatchers.IO) {
        val entity = debtDao.getDebtById(debtId) ?: return@withContext null
        val repayments = debtDao.getRepaymentsForDebtList(debtId).map { it.toDomain() }
        val accounts = accountDao.getAccountsByWorkspaceList(entity.workspace).map { it.toDomain() }
        buildDebtSummaries(
            debts = listOf(entity.toDomain()),
            repayments = repayments,
            accounts = accounts,
            todayIso = todayIso
        ).firstOrNull()
    }

    suspend fun createDebt(
        workspace: String,
        direction: DebtDirection,
        personName: String,
        amount: Double,
        accountId: String,
        date: String,
        dueDate: String? = null,
        personPhone: String? = null,
        note: String? = null
    ): NetworkResult<DebtRecord> = withContext(Dispatchers.IO) {
        val ws = Workspace.fromId(workspace).id
        val cleanName = personName.trim()
        if (cleanName.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter the person's name.",
                messageBn = "অনুগ্রহ করে ব্যক্তির নাম লিখুন।"
            )
        }
        val amountPoisha = MoneyMath.toPoishaOrNull(amount)
        if (amountPoisha == null || amountPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid positive amount.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি সঠিক টাকার পরিমাণ লিখুন।"
            )
        }
        if (date.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid date.",
                messageBn = "অনুগ্রহ করে সঠিক তারিখ দিন।"
            )
        }
        val cleanDueDate = dueDate?.trim()?.takeIf { it.isNotBlank() }
        if (cleanDueDate != null && cleanDueDate < date) {
            return@withContext NetworkResult.Error(
                messageEn = "Due date cannot be earlier than the record date.",
                messageBn = "পরিশোধের শেষ তারিখ লেনদেনের তারিখের আগে হতে পারবে না।"
            )
        }

        val wsAccounts = accountDao.getAccountsByWorkspaceList(ws).map { it.toDomain() }
        val resolvedAccount = FinancialAccountRepository.resolveAccount(accountId, wsAccounts)
            ?: return@withContext NetworkResult.Error(
                messageEn = "Please select a valid account in the active workspace.",
                messageBn = "সক্রিয় ওয়ার্কস্পেস থেকে একটি সঠিক অ্যাকাউন্ট নির্বাচন করুন।"
            )
        if (resolvedAccount.isArchived) {
            return@withContext NetworkResult.Error(
                messageEn = "Archived accounts cannot be selected for new debt records.",
                messageBn = "আর্কাইভ করা অ্যাকাউন্ট নতুন ধার রেকর্ডে নির্বাচন করা যাবে না।"
            )
        }

        val now = System.currentTimeMillis()
        val id = "debt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val record = DebtRecord(
            id = id,
            workspace = ws,
            direction = direction,
            personName = cleanName,
            personPhone = personPhone?.trim()?.takeIf { it.isNotBlank() },
            originalAmount = MoneyMath.toBdt(amountPoisha),
            accountId = FinancialAccountRepository.storageIdentifierForAccount(resolvedAccount),
            date = date.trim(),
            dueDate = cleanDueDate,
            note = note?.trim()?.takeIf { it.isNotBlank() },
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        debtDao.insertDebt(DebtRecordEntity.fromDomain(record))
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateOverdueDebts(ctx) } }
        NetworkResult.Success(record)
    }

    suspend fun updateDebt(
        debtId: String,
        direction: DebtDirection,
        personName: String,
        amount: Double,
        accountId: String,
        date: String,
        dueDate: String? = null,
        personPhone: String? = null,
        note: String? = null
    ): NetworkResult<DebtRecord> = withContext(Dispatchers.IO) {
        val cleanName = personName.trim()
        if (cleanName.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter the person's name.",
                messageBn = "অনুগ্রহ করে ব্যক্তির নাম লিখুন।"
            )
        }
        val amountPoisha = MoneyMath.toPoishaOrNull(amount)
        if (amountPoisha == null || amountPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid positive amount.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি সঠিক টাকার পরিমাণ লিখুন।"
            )
        }
        val cleanDueDate = dueDate?.trim()?.takeIf { it.isNotBlank() }
        if (cleanDueDate != null && cleanDueDate < date.trim()) {
            return@withContext NetworkResult.Error(
                messageEn = "Due date cannot be earlier than the record date.",
                messageBn = "পরিশোধের শেষ তারিখ লেনদেনের তারিখের আগে হতে পারবে না।"
            )
        }

        val result = database.withTransaction {
            val existing = debtDao.getDebtById(debtId) ?: return@withTransaction NetworkResult.Error(
                messageEn = "Debt record not found.",
                messageBn = "ধারের রেকর্ড পাওয়া যায়নি।"
            )
            val existingRepayments = debtDao.getRepaymentsForDebtList(debtId)
            val repaidPoisha = MoneyMath.sumToPoisha(existingRepayments.map { it.amount })
            if (amountPoisha < repaidPoisha) {
                return@withTransaction NetworkResult.Error(
                    messageEn = "Amount cannot be less than total already repaid (${MoneyMath.toBdt(repaidPoisha)}).",
                    messageBn = "ইতিমধ্যে পরিশোধিত টাকার (${MoneyMath.toBdt(repaidPoisha)}) চেয়ে কম মূল পরিমাণ নির্ধারণ করা যাবে না।"
                )
            }
            if (existingRepayments.isNotEmpty() && existing.direction != direction.code) {
                return@withTransaction NetworkResult.Error(
                    messageEn = "Cannot change Lent/Borrowed direction after repayments have been recorded. Reverse repayments first.",
                    messageBn = "পরিশোধ যুক্ত থাকার পর ধার দেওয়া বা নেওয়ার ধরন পরিবর্তন করা যাবে না। আগে পরিশোধ বাতিল করুন।"
                )
            }

            val wsAccounts = accountDao.getAccountsByWorkspaceList(existing.workspace).map { it.toDomain() }
            val resolvedAccount = FinancialAccountRepository.resolveAccount(accountId, wsAccounts)
                ?: return@withTransaction NetworkResult.Error(
                    messageEn = "Selected account was not found in this workspace.",
                    messageBn = "নির্বাচিত অ্যাকাউন্টটি এই ওয়ার্কস্পেসে পাওয়া যায়নি।"
                )

            val updated = existing.copy(
                direction = direction.code,
                personName = cleanName,
                personPhone = personPhone?.trim()?.takeIf { it.isNotBlank() },
                originalAmount = MoneyMath.toBdt(amountPoisha),
                accountId = FinancialAccountRepository.storageIdentifierForAccount(resolvedAccount),
                date = date.trim(),
                dueDate = cleanDueDate,
                note = note?.trim()?.takeIf { it.isNotBlank() },
                updatedAt = System.currentTimeMillis()
            )
            debtDao.updateDebt(updated)
            NetworkResult.Success(updated.toDomain())
        }
        if (result is NetworkResult.Success) {
            appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateOverdueDebts(ctx) } }
        }
        result
    }

    suspend fun addRepayment(
        debtId: String,
        amount: Double,
        accountId: String,
        date: String,
        note: String? = null
    ): NetworkResult<DebtRepayment> = withContext(Dispatchers.IO) {
        val repaymentPoisha = MoneyMath.toPoishaOrNull(amount)
        if (repaymentPoisha == null || repaymentPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid positive repayment amount.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি সঠিক পরিশোধের পরিমাণ লিখুন।"
            )
        }
        if (date.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid repayment date.",
                messageBn = "অনুগ্রহ করে পরিশোধের সঠিক তারিখ দিন।"
            )
        }

        val result = database.withTransaction {
            val debt = debtDao.getDebtById(debtId) ?: return@withTransaction NetworkResult.Error(
                messageEn = "Debt record not found.",
                messageBn = "ধারের রেকর্ড পাওয়া যায়নি।"
            )
            val existingRepayments = debtDao.getRepaymentsForDebtList(debtId)
            val originalPoisha = MoneyMath.toPoisha(debt.originalAmount)
            val repaidPoisha = MoneyMath.sumToPoisha(existingRepayments.map { it.amount })
            val remainingPoisha = (originalPoisha - repaidPoisha).coerceAtLeast(0L)

            if (remainingPoisha <= 0L) {
                return@withTransaction NetworkResult.Error(
                    messageEn = "This debt is already fully settled.",
                    messageBn = "এই ধারটি ইতিমধ্যেই সম্পূর্ণ পরিশোধিত হয়েছে।"
                )
            }
            if (repaymentPoisha > remainingPoisha) {
                val remainingBdt = MoneyMath.toBdt(remainingPoisha)
                return@withTransaction NetworkResult.Error(
                    messageEn = "Repayment exceeds remaining balance (৳$remainingBdt). Overpayment is not permitted.",
                    messageBn = "পরিশোধের পরিমাণ অবশিষ্ট টাকার (৳$remainingBdt) চেয়ে বেশি হতে পারবে না।"
                )
            }

            val wsAccounts = accountDao.getAccountsByWorkspaceList(debt.workspace).map { it.toDomain() }
            val resolvedAccount = FinancialAccountRepository.resolveAccount(accountId, wsAccounts)
                ?: return@withTransaction NetworkResult.Error(
                    messageEn = "Please select a valid account.",
                    messageBn = "অনুগ্রহ করে একটি সঠিক অ্যাকাউন্ট নির্বাচন করুন।"
                )
            if (resolvedAccount.isArchived) {
                return@withTransaction NetworkResult.Error(
                    messageEn = "Archived accounts cannot be used for new repayments.",
                    messageBn = "আর্কাইভ করা অ্যাকাউন্ট দিয়ে নতুন পরিশোধ করা যাবে না।"
                )
            }

            val now = System.currentTimeMillis()
            val repayment = DebtRepayment(
                id = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                debtId = debt.id,
                workspace = debt.workspace,
                amount = MoneyMath.toBdt(repaymentPoisha),
                accountId = FinancialAccountRepository.storageIdentifierForAccount(resolvedAccount),
                date = date.trim(),
                note = note?.trim()?.takeIf { it.isNotBlank() },
                createdAt = now
            )
            debtDao.insertRepayment(DebtRepaymentEntity.fromDomain(repayment))
            debtDao.updateDebt(debt.copy(updatedAt = now))
            NetworkResult.Success(repayment)
        }
        if (result is NetworkResult.Success) {
            appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateOverdueDebts(ctx) } }
        }
        result
    }

    suspend fun reverseRepayment(repaymentId: String): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        database.withTransaction {
            val rep = debtDao.getRepaymentById(repaymentId) ?: return@withTransaction NetworkResult.Error(
                messageEn = "Repayment record not found.",
                messageBn = "পরিশোধের রেকর্ড পাওয়া যায়নি।"
            )
            debtDao.deleteRepaymentById(repaymentId)
            val parent = debtDao.getDebtById(rep.debtId)
            if (parent != null) {
                debtDao.updateDebt(parent.copy(updatedAt = System.currentTimeMillis()))
            }
            NetworkResult.Success(Unit)
        }
    }

    suspend fun setDebtArchived(debtId: String, archived: Boolean): NetworkResult<Unit> =
        withContext(Dispatchers.IO) {
            val debt = debtDao.getDebtById(debtId) ?: return@withContext NetworkResult.Error(
                messageEn = "Debt record not found.",
                messageBn = "ধারের রেকর্ড পাওয়া যায়নি।"
            )
            debtDao.setDebtArchived(debt.id, archived, System.currentTimeMillis())
            NetworkResult.Success(Unit)
        }

    suspend fun deleteDebtAndReverseEntries(debtId: String): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        database.withTransaction {
            val debt = debtDao.getDebtById(debtId) ?: return@withTransaction NetworkResult.Error(
                messageEn = "Debt record not found.",
                messageBn = "ধারের রেকর্ড পাওয়া যায়নি।"
            )
            debtDao.deleteRepaymentsForDebt(debt.id)
            debtDao.deleteDebtById(debt.id)
            NetworkResult.Success(Unit)
        }
    }

    companion object {
        fun computeStatus(
            originalPoisha: Long,
            repaidPoisha: Long,
            dueDate: String?,
            todayIso: String
        ): DebtStatus {
            val remainingPoisha = (originalPoisha - repaidPoisha).coerceAtLeast(0L)
            if (remainingPoisha == 0L && originalPoisha > 0L) {
                return DebtStatus.FULLY_SETTLED
            }
            if (!dueDate.isNullOrBlank() && dueDate < todayIso && remainingPoisha > 0L) {
                return DebtStatus.OVERDUE
            }
            if (repaidPoisha > 0L && remainingPoisha > 0L) {
                return DebtStatus.PARTIALLY_SETTLED
            }
            return DebtStatus.ACTIVE
        }

        fun buildDebtSummaries(
            debts: List<DebtRecord>,
            repayments: List<DebtRepayment>,
            accounts: List<FinancialAccount>,
            todayIso: String = DateUtils.todayDateString(),
            isBengali: Boolean = false
        ): List<DebtRecordWithSummary> {
            val repaymentsByDebt = repayments.groupBy { it.debtId }
            return debts.map { debt ->
                val reps = repaymentsByDebt[debt.id].orEmpty()
                    .sortedWith(compareByDescending<DebtRepayment> { it.date }.thenByDescending { it.createdAt })
                val origPoisha = MoneyMath.toPoisha(debt.originalAmount)
                val repPoisha = MoneyMath.sumToPoisha(reps.map { it.amount })
                val remPoisha = (origPoisha - repPoisha).coerceAtLeast(0L)
                val status = computeStatus(origPoisha, repPoisha, debt.dueDate, todayIso)
                val accountName = FinancialAccountRepository.resolveAccountDisplayName(
                    codeOrId = debt.accountId,
                    accounts = accounts,
                    isBengali = isBengali
                )
                DebtRecordWithSummary(
                    debt = debt,
                    repayments = reps,
                    accountDisplayName = accountName,
                    repaidAmount = MoneyMath.toBdt(repPoisha),
                    repaidPoisha = repPoisha,
                    remainingAmount = MoneyMath.toBdt(remPoisha),
                    remainingPoisha = remPoisha,
                    status = status
                )
            }
        }

        fun computeOverview(summaries: List<DebtRecordWithSummary>): DebtOverviewSummary {
            val nonArchived = summaries.filter { !it.debt.isArchived }
            var totalLentPoisha = 0L
            var totalBorrowedPoisha = 0L
            var receivableRemPoisha = 0L
            var payableRemPoisha = 0L
            var overdueRecPoisha = 0L
            var overdueRecCount = 0
            var overduePayPoisha = 0L
            var overduePayCount = 0
            var activeCount = 0
            var settledCount = 0
            var overdueCount = 0

            for (item in nonArchived) {
                val orig = item.originalPoisha
                val rem = item.remainingPoisha
                if (item.debt.direction == DebtDirection.LENT) {
                    totalLentPoisha = MoneyMath.addPoisha(totalLentPoisha, orig)
                    receivableRemPoisha = MoneyMath.addPoisha(receivableRemPoisha, rem)
                    if (item.status == DebtStatus.OVERDUE) {
                        overdueRecPoisha = MoneyMath.addPoisha(overdueRecPoisha, rem)
                        overdueRecCount++
                    }
                } else {
                    totalBorrowedPoisha = MoneyMath.addPoisha(totalBorrowedPoisha, orig)
                    payableRemPoisha = MoneyMath.addPoisha(payableRemPoisha, rem)
                    if (item.status == DebtStatus.OVERDUE) {
                        overduePayPoisha = MoneyMath.addPoisha(overduePayPoisha, rem)
                        overduePayCount++
                    }
                }
                when (item.status) {
                    DebtStatus.FULLY_SETTLED -> settledCount++
                    DebtStatus.OVERDUE -> overdueCount++
                    DebtStatus.ACTIVE, DebtStatus.PARTIALLY_SETTLED -> activeCount++
                }
            }

            return DebtOverviewSummary(
                totalLent = MoneyMath.toBdt(totalLentPoisha),
                totalBorrowed = MoneyMath.toBdt(totalBorrowedPoisha),
                receivableRemaining = MoneyMath.toBdt(receivableRemPoisha),
                payableRemaining = MoneyMath.toBdt(payableRemPoisha),
                overdueReceivableAmount = MoneyMath.toBdt(overdueRecPoisha),
                overdueReceivableCount = overdueRecCount,
                overduePayableAmount = MoneyMath.toBdt(overduePayPoisha),
                overduePayableCount = overduePayCount,
                activeCount = activeCount,
                settledCount = settledCount,
                overdueCount = overdueCount
            )
        }
    }
}
