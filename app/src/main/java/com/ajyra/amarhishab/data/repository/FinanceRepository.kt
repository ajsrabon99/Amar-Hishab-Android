package com.ajyra.amarhishab.data.repository

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.ajyra.amarhishab.analytics.AnalyticsManager
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.DebtDao
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.DebtRepaymentEntity
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.FinancialAccountDao
import com.ajyra.amarhishab.data.local.FinancialAccountEntity
import com.ajyra.amarhishab.data.local.SavingsGoalDao
import com.ajyra.amarhishab.data.local.SavingsGoalEntity
import com.ajyra.amarhishab.data.local.TransactionDao
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.model.AccountBalanceSummary
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.AccountExpense
import com.ajyra.amarhishab.model.AppUpdateInfo
import com.ajyra.amarhishab.model.CategoryExpense
import com.ajyra.amarhishab.model.DebtOverviewSummary
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.FinancialSummary
import com.ajyra.amarhishab.model.MonthlyComparison
import com.ajyra.amarhishab.model.MonthlyReport
import com.ajyra.amarhishab.model.SavingsGoal
import com.ajyra.amarhishab.model.SmartSavingSuggestion
import com.ajyra.amarhishab.model.SmartSavingsPlan
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.AmarHishabApiService
import com.ajyra.amarhishab.network.CreateTransactionRequestDto
import com.ajyra.amarhishab.network.NetworkErrorParser
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.network.TransferRequestDto
import com.ajyra.amarhishab.notifications.NotificationEventProcessor
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

class FinanceRepository(
    private val transactionDao: TransactionDao,
    private val apiService: AmarHishabApiService,
    private val savingsGoalDao: SavingsGoalDao? = null,
    private val sessionManager: EncryptedSessionManager? = null,
    private val database: AmarHishabDatabase? = null,
    private val periodRepository: AccountingPeriodRepository? = null,
    private val accountDao: FinancialAccountDao? = null,
    private val debtDao: DebtDao? = null,
    private val appContext: Context? = null
) {

    private val effectivePeriodRepository: AccountingPeriodRepository? =
        periodRepository ?: database?.let { AccountingPeriodRepository(it) }

    private val effectiveAccountDao: FinancialAccountDao? =
        accountDao ?: database?.financialAccountDao()

    private val effectiveDebtDao: DebtDao? =
        debtDao ?: database?.debtDao()

    val activeWorkspace: StateFlow<Workspace> = sessionManager?.currentWorkspace
        ?: MutableStateFlow(Workspace.PERSONAL).asStateFlow()

    fun getActiveWorkspaceId(): String = activeWorkspace.value.id

    fun getPeriodRepository(): AccountingPeriodRepository? = effectivePeriodRepository

    suspend fun ensureDefaultAccountsSeeded() {
        effectiveAccountDao?.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllAccounts(): Flow<List<FinancialAccount>> {
        val dao = effectiveAccountDao ?: return flowOf(
            FinancialAccountEntity.defaultSeedEntities()
                .filter { it.workspace == getActiveWorkspaceId() }
                .map { it.toDomain() }
        )
        return activeWorkspace.flatMapLatest { ws ->
            dao.observeAccountsByWorkspace(ws.id).map { list ->
                if (list.isEmpty()) {
                    FinancialAccountEntity.defaultSeedEntities()
                        .filter { it.workspace == ws.id }
                        .map { it.toDomain() }
                } else {
                    list.map { it.toDomain() }
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActiveAccounts(): Flow<List<FinancialAccount>> {
        val dao = effectiveAccountDao ?: return flowOf(
            FinancialAccountEntity.defaultSeedEntities()
                .filter { it.workspace == getActiveWorkspaceId() }
                .map { it.toDomain() }
        )
        return activeWorkspace.flatMapLatest { ws ->
            dao.observeActiveAccountsByWorkspace(ws.id).map { list ->
                if (list.isEmpty()) {
                    FinancialAccountEntity.defaultSeedEntities()
                        .filter { it.workspace == ws.id }
                        .map { it.toDomain() }
                } else {
                    list.map { it.toDomain() }
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAccountsWithBalances(): Flow<List<AccountBalanceSummary>> {
        return getFinancialSummary().map { it.accountBalances }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDebtOverview(): Flow<DebtOverviewSummary> {
        return getFinancialSummary().map { it.debtOverview }
    }

    suspend fun resolveAccountStorageCode(
        rawCodeOrId: String,
        workspace: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val ws = Workspace.fromId(workspace ?: getActiveWorkspaceId()).id
        val dao = effectiveAccountDao
        if (dao != null) {
            dao.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities())
            val wsAccounts = dao.getAccountsByWorkspaceList(ws).map { it.toDomain() }
            val matched = FinancialAccountRepository.resolveAccount(rawCodeOrId, wsAccounts)
            if (matched != null && !matched.isArchived) {
                return@withContext FinancialAccountRepository.storageIdentifierForAccount(matched)
            }
        }
        com.ajyra.amarhishab.model.AccountType.fromCodeOrNull(rawCodeOrId)?.code
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActivePeriod(): Flow<AccountingPeriodEntity?> {
        val repo = effectivePeriodRepository ?: return flowOf(null)
        return activeWorkspace.flatMapLatest { ws ->
            repo.observeActivePeriod(ws.id)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePeriods(): Flow<List<AccountingPeriodEntity>> {
        val repo = effectivePeriodRepository ?: return flowOf(emptyList())
        return activeWorkspace.flatMapLatest { ws ->
            repo.observePeriods(ws.id)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeArchivedPeriods(): Flow<List<AccountingPeriodEntity>> {
        val repo = effectivePeriodRepository ?: return flowOf(emptyList())
        return activeWorkspace.flatMapLatest { ws ->
            repo.observeArchivedPeriods(ws.id)
        }
    }

    suspend fun getPeriodById(periodId: String): AccountingPeriodEntity? =
        effectivePeriodRepository?.getPeriodById(periodId)

    suspend fun getArchivedPeriods(workspace: String = getActiveWorkspaceId()): List<AccountingPeriodEntity> =
        effectivePeriodRepository?.getArchivedPeriods(workspace).orEmpty()

    suspend fun resolvePeriodForDate(dateIso: String, workspace: String? = null): AccountingPeriodEntity? {
        val ws = Workspace.fromId(workspace ?: getActiveWorkspaceId()).id
        return effectivePeriodRepository?.resolvePeriodForDate(ws, dateIso)
    }

    suspend fun evaluateMonthTransition(workspace: String = getActiveWorkspaceId()): MonthEvaluationResult? =
        effectivePeriodRepository?.evaluateMonthTransition(workspace)

    suspend fun continuePreviousPeriod(workspace: String = getActiveWorkspaceId()): AccountingPeriodEntity? =
        effectivePeriodRepository?.continuePreviousPeriod(workspace)

    suspend fun startNewMonth(workspace: String = getActiveWorkspaceId()): StartNewMonthResult? =
        effectivePeriodRepository?.startNewMonth(workspace)

    suspend fun acceptCarryForward(workspace: String = getActiveWorkspaceId()): AccountingPeriodEntity? =
        effectivePeriodRepository?.acceptCarryForward(workspace)

    suspend fun declineCarryForward(workspace: String = getActiveWorkspaceId()): AccountingPeriodEntity? =
        effectivePeriodRepository?.declineCarryForward(workspace)

    suspend fun previewArchivedMutation(mutation: ArchivedTransactionMutation): ReconciliationPreview? =
        effectivePeriodRepository?.previewArchivedMutation(mutation)

    suspend fun commitArchivedMutation(
        mutation: ArchivedTransactionMutation,
        mode: ReconciliationMode
    ): ReconciliationResult? = effectivePeriodRepository?.commitArchivedMutation(mutation, mode)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTransactionsByPeriod(periodId: String): Flow<List<Transaction>> {
        return activeWorkspace.flatMapLatest { ws ->
            transactionDao.getTransactionsByPeriod(ws.id, periodId).map { entities ->
                entities.map { it.toDomain() }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllTransactions(): Flow<List<Transaction>> {
        return activeWorkspace.flatMapLatest { ws ->
            transactionDao.getTransactionsByWorkspace(ws.id).map { entities ->
                entities.map { it.toDomain() }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getActivePeriodTransactions(): Flow<List<Transaction>> {
        return activeWorkspace.flatMapLatest { ws ->
            val periodFlow = effectivePeriodRepository?.observeActivePeriod(ws.id) ?: flowOf(null)
            combine(
                transactionDao.getTransactionsByWorkspace(ws.id),
                periodFlow
            ) { entities, activePeriod ->
                val domainTxs = entities.map { it.toDomain() }
                when {
                    activePeriod != null -> domainTxs.filter { it.periodId == activePeriod.id }
                    effectivePeriodRepository == null -> domainTxs
                    else -> emptyList()
                }
            }
        }
    }

    fun getAllTransactionsUnfiltered(): Flow<List<Transaction>> {
        return transactionDao.getAllTransactions().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getRecentTransactions(limit: Int = 10): Flow<List<Transaction>> {
        return activeWorkspace.flatMapLatest { ws ->
            transactionDao.getRecentTransactionsByWorkspace(ws.id, limit).map { entities ->
                entities.map { it.toDomain() }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getFinancialSummary(): Flow<FinancialSummary> {
        return activeWorkspace.flatMapLatest { ws ->
            val periodFlow = effectivePeriodRepository?.observeActivePeriod(ws.id) ?: flowOf(null)
            val accountsFlow = effectiveAccountDao?.observeAccountsByWorkspace(ws.id) ?: flowOf(emptyList())
            val debtsFlow = effectiveDebtDao?.observeDebtsByWorkspace(ws.id) ?: flowOf(emptyList())
            val repaymentsFlow = effectiveDebtDao?.observeRepaymentsByWorkspace(ws.id) ?: flowOf(emptyList())

            combine(
                transactionDao.getTransactionsByWorkspace(ws.id),
                periodFlow,
                accountsFlow,
                debtsFlow,
                repaymentsFlow
            ) { entities, activePeriod, accEntities, debtEntities, repaymentEntities ->
                val domainTxs = entities.map { it.toDomain() }
                val domainAccounts = if (accEntities.isEmpty()) {
                    FinancialAccountEntity.defaultSeedEntities()
                        .filter { it.workspace == ws.id }
                        .map { it.toDomain() }
                } else {
                    accEntities.map { it.toDomain() }
                }
                computeFinancialSummary(
                    allWorkspaceTransactions = domainTxs,
                    activePeriod = activePeriod,
                    accounts = domainAccounts,
                    debts = debtEntities,
                    repayments = repaymentEntities
                )
            }
        }
    }

    fun getMonthlyComparison(): Flow<MonthlyComparison> {
        return getAllTransactions().map { transactions ->
            computeMonthlyComparison(transactions)
        }
    }

    private fun computeMonthlyComparison(transactions: List<Transaction>): MonthlyComparison {
        val cal = Calendar.getInstance()
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH) + 1

        val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH) + 1

        val curMonthPrefix = String.format(Locale.US, "%04d-%02d", curYear, curMonth)
        val prevMonthPrefix = String.format(Locale.US, "%04d-%02d", prevYear, prevMonth)

        var thisIncomePoisha = 0L
        var thisExpensePoisha = 0L
        var thisCount = 0

        var prevIncomePoisha = 0L
        var prevExpensePoisha = 0L
        var prevCount = 0

        for (tx in transactions) {
            if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE || tx.type == TransactionType.UNKNOWN) {
                continue
            }
            val amtPoisha = MoneyMath.toPoisha(tx.amount)
            if (tx.date.startsWith(curMonthPrefix)) {
                thisCount++
                when (tx.type) {
                    TransactionType.INCOME -> thisIncomePoisha = MoneyMath.addPoisha(thisIncomePoisha, amtPoisha)
                    TransactionType.EXPENSE -> thisExpensePoisha = MoneyMath.addPoisha(thisExpensePoisha, amtPoisha)
                    TransactionType.TRANSFER, TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                }
            } else if (tx.date.startsWith(prevMonthPrefix)) {
                prevCount++
                when (tx.type) {
                    TransactionType.INCOME -> prevIncomePoisha = MoneyMath.addPoisha(prevIncomePoisha, amtPoisha)
                    TransactionType.EXPENSE -> prevExpensePoisha = MoneyMath.addPoisha(prevExpensePoisha, amtPoisha)
                    TransactionType.TRANSFER, TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                }
            }
        }

        val thisIncome = MoneyMath.toBdt(thisIncomePoisha)
        val thisExpense = MoneyMath.toBdt(thisExpensePoisha)
        val prevIncome = MoneyMath.toBdt(prevIncomePoisha)
        val prevExpense = MoneyMath.toBdt(prevExpensePoisha)
        val thisNet = MoneyMath.toBdt(MoneyMath.subtractPoisha(thisIncomePoisha, thisExpensePoisha))
        val prevNet = MoneyMath.toBdt(MoneyMath.subtractPoisha(prevIncomePoisha, prevExpensePoisha))

        val incomePct = when {
            prevIncome > 0.0 -> ((thisIncome - prevIncome) / prevIncome) * 100.0
            thisIncome > 0.0 -> 100.0
            else -> 0.0
        }

        val expensePct = when {
            prevExpense > 0.0 -> ((thisExpense - prevExpense) / prevExpense) * 100.0
            thisExpense > 0.0 -> 100.0
            else -> 0.0
        }

        val netPct = when {
            prevNet != 0.0 -> ((thisNet - prevNet) / abs(prevNet)) * 100.0
            thisNet != 0.0 -> 100.0
            else -> 0.0
        }

        return MonthlyComparison(
            thisMonthIncome = thisIncome,
            prevMonthIncome = prevIncome,
            incomeChangePct = incomePct,
            thisMonthExpense = thisExpense,
            prevMonthExpense = prevExpense,
            expenseChangePct = expensePct,
            thisMonthNet = thisNet,
            prevMonthNet = prevNet,
            netChangePct = netPct,
            thisMonthTxCount = thisCount,
            prevMonthTxCount = prevCount
        )
    }

    fun getCategoryExpenses(): Flow<List<CategoryExpense>> {
        return getActivePeriodTransactions().map { transactions ->
            computeCategoryExpenses(transactions)
        }
    }

    fun getCategoryIncomes(): Flow<List<CategoryExpense>> {
        return getActivePeriodTransactions().map { transactions ->
            computeCategoryIncomes(transactions)
        }
    }

    private fun computeCategoryExpenses(transactions: List<Transaction>): List<CategoryExpense> {
        val expenseTxs = transactions.filter {
            it.type == TransactionType.EXPENSE &&
                !it.isCarryForward &&
                it.syncStatus != SyncStatus.PENDING_DELETE &&
                MoneyMath.toPoisha(it.amount) > 0L
        }
        val totalExpensePoisha = MoneyMath.sumToPoisha(expenseTxs.map { it.amount })
        if (totalExpensePoisha <= 0L) return emptyList()

        val categoryMap = mutableMapOf<String, Long>()
        for (tx in expenseTxs) {
            val cat = tx.category.ifBlank { "Other Expense" }
            categoryMap[cat] = MoneyMath.addPoisha(categoryMap[cat] ?: 0L, MoneyMath.toPoisha(tx.amount))
        }

        return categoryMap.map { (cat, amtPoisha) ->
            val amt = MoneyMath.toBdt(amtPoisha)
            val pct = if (totalExpensePoisha > 0L) {
                (amtPoisha.toDouble() / totalExpensePoisha.toDouble()) * 100.0
            } else {
                0.0
            }
            CategoryExpense(category = cat, amount = amt, percentage = pct)
        }.sortedByDescending { it.amount }
    }

    private fun computeCategoryIncomes(transactions: List<Transaction>): List<CategoryExpense> {
        // Strictly earned income only: excludes OPENING_BALANCE, carry-forward entries, TRANSFER, EXPENSE, and deletes
        val incomeTxs = transactions.filter {
            it.type == TransactionType.INCOME &&
                !it.isCarryForward &&
                it.syncStatus != SyncStatus.PENDING_DELETE &&
                MoneyMath.toPoisha(it.amount) > 0L
        }
        val totalIncomePoisha = MoneyMath.sumToPoisha(incomeTxs.map { it.amount })
        if (totalIncomePoisha <= 0L) return emptyList()

        val categoryMap = mutableMapOf<String, Long>()
        for (tx in incomeTxs) {
            val cat = tx.category.ifBlank { "other_income" }
            categoryMap[cat] = MoneyMath.addPoisha(categoryMap[cat] ?: 0L, MoneyMath.toPoisha(tx.amount))
        }

        return categoryMap.map { (cat, amtPoisha) ->
            val amt = MoneyMath.toBdt(amtPoisha)
            val pct = if (totalIncomePoisha > 0L) {
                (amtPoisha.toDouble() / totalIncomePoisha.toDouble()) * 100.0
            } else {
                0.0
            }
            CategoryExpense(category = cat, amount = amt, percentage = pct)
        }.sortedByDescending { it.amount }
    }

    private fun computeFinancialSummary(
        allWorkspaceTransactions: List<Transaction>,
        activePeriod: AccountingPeriodEntity?,
        accounts: List<FinancialAccount> = emptyList(),
        debts: List<DebtRecordEntity> = emptyList(),
        repayments: List<DebtRepaymentEntity> = emptyList()
    ): FinancialSummary {
        // 1. Cumulative real-world wallet balances across ALL periods + accounts + debt cashflows
        val accountBalances = if (accounts.isNotEmpty()) {
            FinancialAccountRepository.computeAccountBalances(
                accounts = accounts,
                transactions = allWorkspaceTransactions,
                debts = debts,
                repayments = repayments
            )
        } else {
            emptyList()
        }

        val cashPoisha: Long
        val bkashPoisha: Long
        val nagadPoisha: Long
        val bankPoisha: Long
        val actualWalletTotalPoisha: Long

        if (accountBalances.isNotEmpty()) {
            var cashAcc = 0L
            var bkashAcc = 0L
            var nagadAcc = 0L
            var bankAcc = 0L
            var totalAcc = 0L

            for (item in accountBalances) {
                val acc = item.account
                totalAcc = MoneyMath.addPoisha(totalAcc, item.balancePoisha)
                when {
                    acc.legacyCode == "cash" || acc.categoryType == AccountCategoryType.CASH ->
                        cashAcc = MoneyMath.addPoisha(cashAcc, item.balancePoisha)
                    acc.legacyCode == "bkash" || acc.providerName.contains("bkash", ignoreCase = true) ->
                        bkashAcc = MoneyMath.addPoisha(bkashAcc, item.balancePoisha)
                    acc.legacyCode == "nagad" || acc.providerName.contains("nagad", ignoreCase = true) ->
                        nagadAcc = MoneyMath.addPoisha(nagadAcc, item.balancePoisha)
                    acc.legacyCode == "bank" || acc.categoryType == AccountCategoryType.BANK ->
                        bankAcc = MoneyMath.addPoisha(bankAcc, item.balancePoisha)
                }
            }
            cashPoisha = cashAcc
            bkashPoisha = bkashAcc
            nagadPoisha = nagadAcc
            bankPoisha = bankAcc
            actualWalletTotalPoisha = totalAcc
        } else {
            val walletTotals = AccountingPeriodRepository.computeWalletPoishaTotals(allWorkspaceTransactions)
            cashPoisha = walletTotals.cashPoisha
            bkashPoisha = walletTotals.bkashPoisha
            nagadPoisha = walletTotals.nagadPoisha
            bankPoisha = walletTotals.bankPoisha
            actualWalletTotalPoisha = walletTotals.totalPoisha
        }

        val debtOverview = if (debts.isNotEmpty()) {
            val summaries = DebtRepository.buildDebtSummaries(
                debts = debts.map { it.toDomain() },
                repayments = repayments.map { it.toDomain() },
                accounts = accounts
            )
            DebtRepository.computeOverview(summaries)
        } else {
            DebtOverviewSummary()
        }

        // 2. Active period metrics strictly from Earned Income & Normal Expense (never debt or transfers or account opening balance)
        val activePeriodTxs = when {
            activePeriod != null -> allWorkspaceTransactions.filter { it.periodId == activePeriod.id }
            effectivePeriodRepository == null -> allWorkspaceTransactions
            else -> emptyList()
        }
        val periodMetrics = AccountingPeriodRepository.computePeriodMetrics(activePeriodTxs)

        val earnedIncomeBdt = MoneyMath.toBdt(periodMetrics.earnedIncomePoisha)
        val expenseBdt = MoneyMath.toBdt(periodMetrics.expensePoisha)
        val openingBdt = MoneyMath.toBdt(periodMetrics.openingPoisha)
        val availableBalanceBdt = MoneyMath.toBdt(periodMetrics.availableBalancePoisha)
        val savedBdt = MoneyMath.toBdt(periodMetrics.savedPoisha)
        // Savings rate uses earned income ONLY (never opening balance)
        val savingsRate = if (periodMetrics.earnedIncomePoisha > 0L) {
            (savedBdt / earnedIncomeBdt) * 100.0
        } else {
            0.0
        }

        val periodLabel = when {
            activePeriod == null -> ""
            activePeriod.continuedMonthsCount > 0 && activePeriod.lastEvaluatedCalendarMonth != activePeriod.periodKey ->
                "${activePeriod.periodKey}–${activePeriod.lastEvaluatedCalendarMonth}"
            else -> activePeriod.periodKey
        }

        return FinancialSummary(
            totalBalance = availableBalanceBdt,
            cashBalance = MoneyMath.toBdt(cashPoisha),
            bkashBalance = MoneyMath.toBdt(bkashPoisha),
            nagadBalance = MoneyMath.toBdt(nagadPoisha),
            bankBalance = MoneyMath.toBdt(bankPoisha),
            totalIncome = earnedIncomeBdt,
            totalExpense = expenseBdt,
            totalSaved = savedBdt,
            savingsRate = savingsRate,
            openingBalance = openingBdt,
            actualWalletTotal = MoneyMath.toBdt(actualWalletTotalPoisha),
            activePeriodId = activePeriod?.id ?: "",
            activePeriodLabel = periodLabel,
            isMultiMonthContinued = (activePeriod?.continuedMonthsCount ?: 0) > 0,
            carryForwardVariance = activePeriod?.carryForwardVariance ?: 0.0,
            accountBalances = accountBalances,
            debtOverview = debtOverview
        )
    }

    suspend fun getPeriodReport(periodCode: String): MonthlyReport = withContext(Dispatchers.IO) {
        val all = getAllTransactions().firstOrNull().orEmpty()
        val cal = Calendar.getInstance()
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH) + 1

        val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH) + 1

        val curMonthPrefix = String.format(Locale.US, "%04d-%02d", curYear, curMonth)
        val prevMonthPrefix = String.format(Locale.US, "%04d-%02d", prevYear, prevMonth)
        val curYearPrefix = String.format(Locale.US, "%04d", curYear)

        val filteredTxs: List<Transaction>
        val label: String
        val repYear: Int
        val repMonth: Int

        when (periodCode) {
            "PREVIOUS_MONTH" -> {
                filteredTxs = all.filter { it.date.startsWith(prevMonthPrefix) }
                label = "Previous Month"
                repYear = prevYear
                repMonth = prevMonth
            }
            "THIS_YEAR" -> {
                filteredTxs = all.filter { it.date.startsWith(curYearPrefix) }
                label = "This Year"
                repYear = curYear
                repMonth = curMonth
            }
            else -> {
                filteredTxs = all.filter { it.date.startsWith(curMonthPrefix) }
                label = "This Month"
                repYear = curYear
                repMonth = curMonth
            }
        }

        buildReportFromTransactions(
            transactions = filteredTxs,
            year = repYear,
            month = repMonth,
            periodLabel = label
        )
    }

    suspend fun getMonthlyReport(year: Int, month: Int): MonthlyReport = withContext(Dispatchers.IO) {
        val all = getAllTransactions().firstOrNull().orEmpty()
        val monthStr = String.format(Locale.US, "%02d", month)
        val prefix = "$year-$monthStr"
        val monthTxs = all.filter { it.date.startsWith(prefix) }
        buildReportFromTransactions(
            transactions = monthTxs,
            year = year,
            month = month
        )
    }

    suspend fun getCalendarYearReport(year: Int): MonthlyReport = withContext(Dispatchers.IO) {
        val all = getAllTransactions().firstOrNull().orEmpty()
        val yearPrefix = String.format(Locale.US, "%04d-", year)
        val yearTxs = all.filter { it.date.startsWith(yearPrefix) }
        buildReportFromTransactions(
            transactions = yearTxs,
            year = year,
            month = 1,
            periodLabel = year.toString()
        )
    }

    suspend fun getAccountingPeriodReport(periodId: String): MonthlyReport = withContext(Dispatchers.IO) {
        val period = effectivePeriodRepository?.getPeriodById(periodId)
        val periodTxs = transactionDao.getTransactionsByPeriodList(periodId).map { it.toDomain() }
        val ym = period?.periodKey
        val year = ym?.substringBefore("-")?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = ym?.substringAfter("-")?.toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
        val label = when {
            period == null -> ""
            period.continuedMonthsCount > 0 && period.lastEvaluatedCalendarMonth != period.periodKey ->
                "${period.periodKey}–${period.lastEvaluatedCalendarMonth}"
            else -> period.periodKey
        }
        buildReportFromTransactions(
            transactions = periodTxs,
            year = year,
            month = month,
            periodLabel = label,
            periodId = periodId
        )
    }

    private fun buildReportFromTransactions(
        transactions: List<Transaction>,
        year: Int,
        month: Int,
        periodLabel: String = "",
        periodId: String = ""
    ): MonthlyReport {
        var openingPoisha = 0L
        var incomePoisha = 0L
        var expensePoisha = 0L
        var realTxCount = 0
        val categoryExpenseMap = mutableMapOf<String, Long>()
        val categoryIncomeMap = mutableMapOf<String, Long>()
        val accountMap = mutableMapOf<String, Long>()

        for (tx in transactions) {
            if (tx.syncStatus == SyncStatus.PENDING_DELETE) continue
            val amtPoisha = MoneyMath.toPoisha(tx.amount)
            if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE) {
                openingPoisha = MoneyMath.addPoisha(openingPoisha, amtPoisha)
                continue
            }
            when (tx.type) {
                TransactionType.INCOME -> {
                    realTxCount++
                    incomePoisha = MoneyMath.addPoisha(incomePoisha, amtPoisha)
                    categoryIncomeMap[tx.category] = MoneyMath.addPoisha(categoryIncomeMap[tx.category] ?: 0L, amtPoisha)
                }
                TransactionType.EXPENSE -> {
                    realTxCount++
                    expensePoisha = MoneyMath.addPoisha(expensePoisha, amtPoisha)
                    categoryExpenseMap[tx.category] = MoneyMath.addPoisha(categoryExpenseMap[tx.category] ?: 0L, amtPoisha)
                    accountMap[tx.accountCode] = MoneyMath.addPoisha(accountMap[tx.accountCode] ?: 0L, amtPoisha)
                }
                TransactionType.TRANSFER -> {
                    realTxCount++
                }
                TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
            }
        }

        val income = MoneyMath.toBdt(incomePoisha)
        val expense = MoneyMath.toBdt(expensePoisha)
        val saved = MoneyMath.toBdt(MoneyMath.subtractPoisha(incomePoisha, expensePoisha))

        val categoryBreakdown = categoryExpenseMap.map { (cat, amtPoisha) ->
            val amt = MoneyMath.toBdt(amtPoisha)
            val pct = if (expense > 0.0) (amt / expense) * 100.0 else 0.0
            CategoryExpense(category = cat, amount = amt, percentage = pct)
        }.sortedByDescending { it.amount }

        val incomeBreakdown = categoryIncomeMap.map { (cat, amtPoisha) ->
            val amt = MoneyMath.toBdt(amtPoisha)
            val pct = if (income > 0.0) (amt / income) * 100.0 else 0.0
            CategoryExpense(category = cat, amount = amt, percentage = pct)
        }.sortedByDescending { it.amount }

        val accountBreakdown = accountMap.map { (code, amtPoisha) ->
            val amt = MoneyMath.toBdt(amtPoisha)
            val pct = if (expense > 0.0) (amt / expense) * 100.0 else 0.0
            AccountExpense(accountCode = code, amount = amt, percentage = pct)
        }.sortedByDescending { it.amount }

        return MonthlyReport(
            month = month,
            year = year,
            income = income,
            expense = expense,
            saved = saved,
            categoryBreakdown = categoryBreakdown,
            paymentMethodBreakdown = accountBreakdown,
            transactionCount = realTxCount,
            incomeBreakdown = incomeBreakdown,
            periodLabel = periodLabel,
            openingBalance = MoneyMath.toBdt(openingPoisha),
            periodId = periodId
        )
    }

    suspend fun addTransaction(
        type: TransactionType,
        amount: Double,
        category: String,
        accountCode: String,
        toAccountCode: String? = null,
        date: String,
        description: String? = null,
        workspace: String? = null,
        targetPeriodId: String? = null
    ): NetworkResult<Transaction> = withContext(Dispatchers.IO) {
        if (type == TransactionType.OPENING_BALANCE || type == TransactionType.UNKNOWN) {
            return@withContext NetworkResult.Error(
                messageEn = "Unsupported transaction type: ${type.value}",
                messageBn = "এই লেনদেনের ধরন সমর্থিত নয়: ${type.value}"
            )
        }
        val amountPoisha = MoneyMath.toPoishaOrNull(amount)
        if (amountPoisha == null || amountPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Amount must be a finite positive number.",
                messageBn = "টাকার পরিমাণ শূন্যের বেশি সঠিক সংখ্যা হতে হবে।"
            )
        }
        val normalizedAmount = MoneyMath.toBdt(amountPoisha)
        val resolvedWorkspace = Workspace.fromId(workspace ?: getActiveWorkspaceId()).id

        val resolvedPeriodId = if (!targetPeriodId.isNullOrBlank()) {
            val targetPeriod = effectivePeriodRepository?.getPeriodById(targetPeriodId)
            if (targetPeriod != null) {
                if (targetPeriod.workspace != resolvedWorkspace) {
                    return@withContext NetworkResult.Error(
                        messageEn = "Selected accounting period belongs to a different workspace.",
                        messageBn = "নির্বাচিত হিসাবকাল অন্য ওয়ার্কস্পেসের অন্তর্ভুক্ত।"
                    )
                }
                if (targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
                    return@withContext NetworkResult.Error(
                        messageEn = "Archived accounting periods require reconciliation confirmation.",
                        messageBn = "আর্কাইভ করা হিসাবকালে লেনদেন যুক্ত করতে সমন্বয় নিশ্চিতকরণ প্রয়োজন।"
                    )
                }
            }
            targetPeriodId
        } else {
            effectivePeriodRepository?.ensureActivePeriod(resolvedWorkspace)?.id ?: ""
        }

        val localId = UUID.randomUUID().toString()
        val localTx = Transaction(
            id = localId,
            type = type,
            amount = normalizedAmount,
            category = category,
            accountCode = accountCode,
            toAccountCode = toAccountCode,
            date = date,
            description = description,
            createdAt = System.currentTimeMillis(),
            isSynced = false,
            syncStatus = SyncStatus.PENDING_CREATE,
            workspace = resolvedWorkspace,
            periodId = resolvedPeriodId,
            isCarryForward = false,
            sourcePeriodId = null
        )
        // Save immediately locally for zero-loss offline support
        transactionDao.insert(TransactionEntity.fromDomain(localTx))
        AnalyticsManager.logTransactionAction(action = "add", type = type.name, workspace = localTx.workspace)
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.onTransactionMutated(ctx, localTx) } }

        try {
            val req = CreateTransactionRequestDto(
                type = type.value,
                amount = normalizedAmount,
                category = category,
                account = accountCode,
                toAccount = toAccountCode,
                date = date,
                description = description
            )
            val remoteDto = apiService.createTransaction(req)
            val syncedTx = localTx.copy(
                id = remoteDto.id,
                isSynced = true,
                syncStatus = SyncStatus.SYNCED
            )
            if (remoteDto.id != localId) {
                transactionDao.deleteById(localId)
            }
            transactionDao.insert(TransactionEntity.fromDomain(syncedTx))
            NetworkResult.Success(syncedTx)
        } catch (e: Exception) {
            Log.w(TAG, "Online sync failed, preserved locally: ${e.message}")
            NetworkResult.Success(localTx)
        }
    }

    suspend fun getTransactionById(id: String): Transaction? = withContext(Dispatchers.IO) {
        transactionDao.getTransactionById(id)?.toDomain()
    }

    suspend fun updateTransaction(
        id: String,
        type: TransactionType,
        amount: Double,
        category: String,
        accountCode: String,
        toAccountCode: String? = null,
        date: String,
        description: String? = null,
        targetPeriodId: String? = null
    ): NetworkResult<Transaction> = withContext(Dispatchers.IO) {
        val existing = transactionDao.getTransactionById(id)
        if (existing != null && (existing.isCarryForward || existing.type == TransactionType.OPENING_BALANCE.value)) {
            return@withContext NetworkResult.Error(
                messageEn = "Carry-forward opening balance cannot be modified directly.",
                messageBn = "পূর্ববর্তী মাসের জের সরাসরি পরিবর্তন করা যাবে না।"
            )
        }
        if (type == TransactionType.OPENING_BALANCE || type == TransactionType.UNKNOWN) {
            return@withContext NetworkResult.Error(
                messageEn = "Unsupported transaction type: ${type.value}",
                messageBn = "এই লেনদেনের ধরন সমর্থিত নয়: ${type.value}"
            )
        }
        val amountPoisha = MoneyMath.toPoishaOrNull(amount)
        if (amountPoisha == null || amountPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Amount must be a finite positive number.",
                messageBn = "টাকার পরিমাণ শূন্যের বেশি সঠিক সংখ্যা হতে হবে।"
            )
        }

        val normalizedAmount = MoneyMath.toBdt(amountPoisha)
        val ws = Workspace.fromId(existing?.workspace ?: getActiveWorkspaceId()).id
        val existingPeriod = existing?.periodId?.takeIf { it.isNotBlank() }?.let {
            effectivePeriodRepository?.getPeriodById(it)
        }
        if (existingPeriod?.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            return@withContext NetworkResult.Error(
                messageEn = "Archived period transactions must be modified via reconciliation.",
                messageBn = "আর্কাইভ করা হিসাবকালের লেনদেন সমন্বয় প্রক্রিয়ার মাধ্যমে পরিবর্তন করতে হবে।"
            )
        }

        val resolvedPeriodId = if (!targetPeriodId.isNullOrBlank()) {
            val targetPeriod = effectivePeriodRepository?.getPeriodById(targetPeriodId)
            if (targetPeriod != null && (targetPeriod.workspace != ws || targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED)) {
                return@withContext NetworkResult.Error(
                    messageEn = "Selected target period is not permitted for direct edit.",
                    messageBn = "নির্বাচিত হিসাবকালে সরাসরি স্থানান্তর অনুমোদিত নয়।"
                )
            }
            targetPeriodId
        } else {
            existing?.periodId?.takeIf { it.isNotBlank() }
                ?: effectivePeriodRepository?.ensureActivePeriod(ws)?.id
                ?: ""
        }
        val nextSyncStatus = if (existing?.syncStatus == SyncStatus.PENDING_CREATE.name) {
            SyncStatus.PENDING_CREATE
        } else {
            SyncStatus.PENDING_UPDATE
        }
        val finalCategory = if (type == TransactionType.TRANSFER) "transfer" else category
        val updatedTx = Transaction(
            id = id,
            type = type,
            amount = normalizedAmount,
            category = finalCategory,
            accountCode = accountCode,
            toAccountCode = toAccountCode,
            date = date,
            description = description,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            isSynced = false,
            syncStatus = nextSyncStatus,
            workspace = ws,
            periodId = resolvedPeriodId,
            isCarryForward = false,
            sourcePeriodId = existing?.sourcePeriodId
        )
        transactionDao.update(TransactionEntity.fromDomain(updatedTx))
        AnalyticsManager.logTransactionAction(action = "edit", type = type.name, workspace = ws)
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.onTransactionMutated(ctx, updatedTx) } }

        try {
            val req = CreateTransactionRequestDto(
                type = type.value,
                amount = normalizedAmount,
                category = finalCategory,
                account = accountCode,
                toAccount = toAccountCode,
                date = date,
                description = description
            )
            apiService.updateTransaction(id, req)
            val syncedTx = updatedTx.copy(isSynced = true, syncStatus = SyncStatus.SYNCED)
            transactionDao.update(TransactionEntity.fromDomain(syncedTx))
            NetworkResult.Success(syncedTx)
        } catch (e: Exception) {
            Log.w(TAG, "Update sync failed, preserved locally: ${e.message}")
            NetworkResult.Success(updatedTx)
        }
    }

    suspend fun deleteTransaction(id: String): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        val existing = transactionDao.getTransactionById(id)
        if (existing != null && (existing.isCarryForward || existing.type == TransactionType.OPENING_BALANCE.value)) {
            return@withContext NetworkResult.Error(
                messageEn = "Carry-forward opening balance cannot be deleted directly.",
                messageBn = "পূর্ববর্তী মাসের জের সরাসরি মুছে ফেলা যাবে না।"
            )
        }
        val existingPeriod = existing?.periodId?.takeIf { it.isNotBlank() }?.let {
            effectivePeriodRepository?.getPeriodById(it)
        }
        if (existingPeriod?.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            return@withContext NetworkResult.Error(
                messageEn = "Archived period transactions must be deleted via reconciliation.",
                messageBn = "আর্কাইভ করা হিসাবকালের লেনদেন সমন্বয় প্রক্রিয়ার মাধ্যমে মুছতে হবে।"
            )
        }

        val workspaceId = existing?.workspace ?: getActiveWorkspaceId()
        AnalyticsManager.logTransactionAction(action = "delete", type = "transaction", workspace = workspaceId)

        if (existing == null) {
            try {
                apiService.deleteTransaction(id)
            } catch (e: Exception) {
                Log.w(TAG, "Delete remote call failed for missing local row: ${e.message}")
            }
            return@withContext NetworkResult.Success(Unit)
        }

        if (existing.syncStatus == SyncStatus.PENDING_CREATE.name ||
            existing.syncStatus == SyncStatus.LOCAL_ONLY.name
        ) {
            // Never synced remotely; safe to remove immediately.
            transactionDao.deleteById(id)
            return@withContext NetworkResult.Success(Unit)
        }

        // Mark tombstone first so offline deletes never resurrect on subsequent remote sync.
        transactionDao.markPendingDelete(id)
        try {
            apiService.deleteTransaction(id)
            transactionDao.deleteById(id)
        } catch (e: Exception) {
            Log.w(TAG, "Delete remote call failed, preserved PENDING_DELETE tombstone: ${e.message}")
        }
        NetworkResult.Success(Unit)
    }

    suspend fun transferMoney(
        fromAccount: String,
        toAccount: String,
        amount: Double,
        date: String,
        description: String?
    ): NetworkResult<Transaction> = withContext(Dispatchers.IO) {
        val amountPoisha = MoneyMath.toPoishaOrNull(amount)
        if (amountPoisha == null || amountPoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid transfer amount greater than zero.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি সঠিক পরিমাণ টাকা উল্লেখ করুন।"
            )
        }

        val ws = getActiveWorkspaceId()
        val wsTransactions = transactionDao.getTransactionsByWorkspaceList(ws).map { it.toDomain() }

        val resolvedFromCode: String
        val resolvedToCode: String
        val sourceNameEn: String
        val sourceNameBn: String
        val destLabel: String
        val sourceBalancePoisha: Long

        val accDao = effectiveAccountDao
        if (accDao != null) {
            accDao.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities())
            val wsAccounts = accDao.getAccountsByWorkspaceList(ws).map { it.toDomain() }
            val fromEntity = FinancialAccountRepository.resolveAccount(fromAccount, wsAccounts)
                ?: return@withContext NetworkResult.Error(
                    messageEn = "Invalid source account.",
                    messageBn = "সঠিক উৎস অ্যাকাউন্ট নির্বাচন করুন।"
                )
            val toEntity = FinancialAccountRepository.resolveAccount(toAccount, wsAccounts)
                ?: return@withContext NetworkResult.Error(
                    messageEn = "Invalid destination account.",
                    messageBn = "সঠিক গন্তব্য অ্যাকাউন্ট নির্বাচন করুন।"
                )
            if (fromEntity.isArchived || toEntity.isArchived) {
                return@withContext NetworkResult.Error(
                    messageEn = "Archived accounts cannot participate in new transfers.",
                    messageBn = "আর্কাইভ করা অ্যাকাউন্ট দিয়ে নতুন ট্রান্সফার করা যাবে না।"
                )
            }
            if (fromEntity.id == toEntity.id) {
                return@withContext NetworkResult.Error(
                    messageEn = "Source and destination accounts must be different.",
                    messageBn = "উৎস এবং গন্তব্য অ্যাকাউন্ট ভিন্ন হতে হবে।"
                )
            }

            val debts = effectiveDebtDao?.getDebtsByWorkspaceList(ws).orEmpty()
            val repayments = effectiveDebtDao?.getRepaymentsByWorkspaceList(ws).orEmpty()
            val balances = FinancialAccountRepository.computeAccountBalances(
                accounts = wsAccounts,
                transactions = wsTransactions,
                debts = debts,
                repayments = repayments
            )
            sourceBalancePoisha = balances.firstOrNull { it.account.id == fromEntity.id }?.balancePoisha ?: 0L
            resolvedFromCode = FinancialAccountRepository.storageIdentifierForAccount(fromEntity)
            resolvedToCode = FinancialAccountRepository.storageIdentifierForAccount(toEntity)
            sourceNameEn = fromEntity.displayTitle
            sourceNameBn = fromEntity.displayTitle
            destLabel = toEntity.displayTitle
        } else {
            val fromType = com.ajyra.amarhishab.model.AccountType.fromCodeOrNull(fromAccount)
                ?: return@withContext NetworkResult.Error(
                    messageEn = "Invalid source account.",
                    messageBn = "সঠিক উৎস অ্যাকাউন্ট নির্বাচন করুন।"
                )
            val toType = com.ajyra.amarhishab.model.AccountType.fromCodeOrNull(toAccount)
                ?: return@withContext NetworkResult.Error(
                    messageEn = "Invalid destination account.",
                    messageBn = "সঠিক গন্তব্য অ্যাকাউন্ট নির্বাচন করুন।"
                )
            if (fromType == toType) {
                return@withContext NetworkResult.Error(
                    messageEn = "Source and destination accounts must be different.",
                    messageBn = "উৎস এবং গন্তব্য অ্যাকাউন্ট ভিন্ন হতে হবে।"
                )
            }
            val walletTotals = AccountingPeriodRepository.computeWalletPoishaTotals(wsTransactions)
            sourceBalancePoisha = when (fromType) {
                com.ajyra.amarhishab.model.AccountType.CASH -> walletTotals.cashPoisha
                com.ajyra.amarhishab.model.AccountType.BKASH -> walletTotals.bkashPoisha
                com.ajyra.amarhishab.model.AccountType.NAGAD -> walletTotals.nagadPoisha
                com.ajyra.amarhishab.model.AccountType.BANK -> walletTotals.bankPoisha
            }
            resolvedFromCode = fromType.code
            resolvedToCode = toType.code
            sourceNameEn = fromType.displayNameEn
            sourceNameBn = fromType.displayNameBn
            destLabel = toType.displayNameEn
        }

        if (sourceBalancePoisha <= 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Selected source account has zero balance (৳0). Transfers cannot be made from an empty account.",
                messageBn = "নির্বাচিত অ্যাকাউন্টে কোনো ব্যালেন্স নেই (৳০)। শূন্য ব্যালেন্সের অ্যাকাউন্ট থেকে ট্রান্সফার করা যাবে না।"
            )
        }
        if (amountPoisha > sourceBalancePoisha) {
            return@withContext NetworkResult.Error(
                messageEn = "Insufficient balance in $sourceNameEn.",
                messageBn = "$sourceNameBn অ্যাকাউন্টে পর্যাপ্ত ব্যালেন্স নেই।"
            )
        }

        val normalizedAmount = MoneyMath.toBdt(amountPoisha)
        val activePeriod = effectivePeriodRepository?.ensureActivePeriod(ws)

        val localId = UUID.randomUUID().toString()
        val localTx = Transaction(
            id = localId,
            type = TransactionType.TRANSFER,
            amount = normalizedAmount,
            category = "transfer",
            accountCode = resolvedFromCode,
            toAccountCode = resolvedToCode,
            date = date,
            description = description ?: "Transfer from $sourceNameEn to $destLabel",
            createdAt = System.currentTimeMillis(),
            isSynced = false,
            syncStatus = SyncStatus.PENDING_CREATE,
            workspace = ws,
            periodId = activePeriod?.id ?: "",
            isCarryForward = false,
            sourcePeriodId = null
        )
        transactionDao.insert(TransactionEntity.fromDomain(localTx))
        AnalyticsManager.logTransactionAction(action = "add", type = "transfer", workspace = localTx.workspace)
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.onTransactionMutated(ctx, localTx) } }

        try {
            val req = TransferRequestDto(
                fromAccount = resolvedFromCode,
                toAccount = resolvedToCode,
                amount = normalizedAmount,
                date = date,
                description = description
            )
            val remoteDto = apiService.transferMoney(req)
            val syncedTx = localTx.copy(
                id = remoteDto.id,
                isSynced = true,
                syncStatus = SyncStatus.SYNCED
            )
            if (remoteDto.id != localId) {
                transactionDao.deleteById(localId)
            }
            transactionDao.insert(TransactionEntity.fromDomain(syncedTx))
            NetworkResult.Success(syncedTx)
        } catch (e: Exception) {
            Log.w(TAG, "Transfer remote sync failed, preserved locally: ${e.message}")
            NetworkResult.Success(localTx)
        }
    }

    suspend fun syncWithBackend(): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. Push queued offline deletes first so deleted records are not re-fetched
            val pendingDeletes = transactionDao.getPendingDeleteTransactions()
            for (deletedEntity in pendingDeletes) {
                if (deletedEntity.isCarryForward ||
                    deletedEntity.type == TransactionType.OPENING_BALANCE.value ||
                    deletedEntity.syncStatus == SyncStatus.LOCAL_ONLY.name
                ) {
                    continue
                }
                try {
                    apiService.deleteTransaction(deletedEntity.id)
                    transactionDao.deleteById(deletedEntity.id)
                } catch (e: Exception) {
                    Log.w(TAG, "Pending delete push failed for ${deletedEntity.id}: ${e.message}")
                }
            }

            // 2. Push pending creates/updates/failures (NEVER push LOCAL_ONLY or OPENING_BALANCE or carry-forward)
            val pendingQueue = transactionDao.getPendingSyncTransactions()
            for (entity in pendingQueue) {
                if (entity.syncStatus == SyncStatus.LOCAL_ONLY.name ||
                    entity.syncStatus == SyncStatus.PENDING_DELETE.name ||
                    entity.isCarryForward ||
                    entity.type == TransactionType.OPENING_BALANCE.value
                ) {
                    continue
                }
                try {
                    val txType = TransactionType.fromString(entity.type)
                    when {
                        txType == TransactionType.UNKNOWN -> continue
                        entity.syncStatus == SyncStatus.PENDING_UPDATE.name -> {
                            val req = CreateTransactionRequestDto(
                                type = txType.value,
                                amount = entity.amount,
                                category = entity.category,
                                account = entity.accountCode,
                                toAccount = entity.toAccountCode,
                                date = entity.date,
                                description = entity.description
                            )
                            apiService.updateTransaction(entity.id, req)
                            transactionDao.update(
                                entity.copy(isSynced = true, syncStatus = SyncStatus.SYNCED.name)
                            )
                        }
                        txType == TransactionType.TRANSFER -> {
                            val req = TransferRequestDto(
                                fromAccount = entity.accountCode,
                                toAccount = entity.toAccountCode ?: entity.accountCode,
                                amount = entity.amount,
                                date = entity.date,
                                description = entity.description
                            )
                            val remoteDto = apiService.transferMoney(req)
                            val synced = entity.copy(
                                id = remoteDto.id,
                                isSynced = true,
                                syncStatus = SyncStatus.SYNCED.name
                            )
                            if (remoteDto.id != entity.id) {
                                transactionDao.deleteById(entity.id)
                            }
                            transactionDao.insert(synced)
                        }
                        else -> {
                            val req = CreateTransactionRequestDto(
                                type = txType.value,
                                amount = entity.amount,
                                category = entity.category,
                                account = entity.accountCode,
                                toAccount = entity.toAccountCode,
                                date = entity.date,
                                description = entity.description
                            )
                            val remoteDto = apiService.createTransaction(req)
                            val synced = entity.copy(
                                id = remoteDto.id,
                                isSynced = true,
                                syncStatus = SyncStatus.SYNCED.name
                            )
                            if (remoteDto.id != entity.id) {
                                transactionDao.deleteById(entity.id)
                            }
                            transactionDao.insert(synced)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Pending push failed for ${entity.id}: ${e.message}")
                    if (entity.syncStatus == SyncStatus.PENDING_CREATE.name) {
                        transactionDao.update(entity.copy(syncStatus = SyncStatus.FAILED.name, isSynced = false))
                    }
                }
            }

            // 3. Pull remote transactions safely without overwriting protected local records or resurrecting deletes
            val remoteList = apiService.getTransactions()
            val personalActivePeriod = effectivePeriodRepository?.ensureActivePeriod(Workspace.PERSONAL.id)
            val businessActivePeriodCache = mutableMapOf<String, AccountingPeriodEntity?>()

            suspend fun resolveActivePeriodForWorkspace(ws: String): AccountingPeriodEntity? {
                if (ws == Workspace.PERSONAL.id) return personalActivePeriod
                return businessActivePeriodCache.getOrPut(ws) {
                    effectivePeriodRepository?.ensureActivePeriod(ws)
                }
            }

            val mergeBlock: suspend () -> Unit = {
                for (dto in remoteList) {
                    val parsedType = TransactionType.fromStringOrNull(dto.type)
                    if (parsedType == TransactionType.OPENING_BALANCE) {
                        continue
                    }

                    val existing = transactionDao.getTransactionById(dto.id)
                    if (existing != null) {
                        // Never resurrect PENDING_DELETE
                        if (existing.syncStatus == SyncStatus.PENDING_DELETE.name) {
                            continue
                        }
                        // Never overwrite LOCAL_ONLY, PENDING_UPDATE, PENDING_CREATE, FAILED, or carry-forward
                        if (existing.isCarryForward ||
                            existing.type == TransactionType.OPENING_BALANCE.value ||
                            existing.syncStatus in PROTECTED_SYNC_STATUSES
                        ) {
                            continue
                        }
                        // Preserve workspace & period metadata on existing SYNCED records
                        val preservedWs = Workspace.fromId(existing.workspace).id
                        val preservedPeriodId = existing.periodId.takeIf { it.isNotBlank() }
                            ?: resolveActivePeriodForWorkspace(preservedWs)?.id
                            ?: ""

                        transactionDao.insert(
                            existing.copy(
                                type = dto.type,
                                amount = MoneyMath.normalizeBdt(dto.amount),
                                category = dto.category,
                                accountCode = dto.account,
                                toAccountCode = dto.toAccount,
                                date = dto.date,
                                description = dto.description,
                                workspace = preservedWs,
                                periodId = preservedPeriodId,
                                isSynced = true,
                                syncStatus = SyncStatus.SYNCED.name
                            )
                        )
                    } else {
                        // New remote legacy DTO row -> assign to PERSONAL active period
                        transactionDao.insert(
                            TransactionEntity(
                                id = dto.id,
                                type = dto.type,
                                amount = MoneyMath.normalizeBdt(dto.amount),
                                category = dto.category,
                                accountCode = dto.account,
                                toAccountCode = dto.toAccount,
                                date = dto.date,
                                description = dto.description,
                                createdAt = System.currentTimeMillis(),
                                isSynced = true,
                                syncStatus = SyncStatus.SYNCED.name,
                                workspace = Workspace.PERSONAL.id,
                                periodId = personalActivePeriod?.id ?: "",
                                isCarryForward = false,
                                sourcePeriodId = null
                            )
                        )
                    }
                }
            }

            if (database != null) {
                database.withTransaction { mergeBlock() }
            } else {
                mergeBlock()
            }

            NetworkResult.Success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Backend sync deferred: ${e.message}")
            NetworkErrorParser.parse(e)
        }
    }

    suspend fun checkAppUpdate(): NetworkResult<AppUpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val dto = apiService.checkAppVersion()
            NetworkResult.Success(
                AppUpdateInfo(
                    latestVersion = dto.latestVersion ?: "1.0.0",
                    latestVersionCode = dto.latestVersionCode ?: 1,
                    minSupportedVersion = dto.minSupportedVersion ?: "1.0.0",
                    updateRequired = dto.updateRequired ?: false,
                    releaseNotes = dto.releaseNotes ?: "",
                    downloadUrl = dto.downloadUrl ?: ""
                )
            )
        } catch (e: Exception) {
            NetworkErrorParser.parse(e)
        }
    }

    suspend fun clearLocalData() = withContext(Dispatchers.IO) {
        transactionDao.deleteAll()
        database?.accountingPeriodDao()?.deleteAll()
        effectiveDebtDao?.deleteAllRepayments()
        effectiveDebtDao?.deleteAllDebts()
        effectiveAccountDao?.deleteAll()
        effectiveAccountDao?.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities())
    }

    // =========================================================================
    // SAVINGS GOALS & SMART SUGGESTIONS
    // =========================================================================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllSavingsGoals(): Flow<List<SavingsGoal>> {
        val dao = savingsGoalDao ?: return flowOf(emptyList())
        return activeWorkspace.flatMapLatest { ws ->
            dao.getGoalsByWorkspace(ws.id).map { entities ->
                entities.map { it.toDomain() }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getActiveSavingsGoal(): Flow<SavingsGoal?> {
        val dao = savingsGoalDao ?: return flowOf(null)
        return activeWorkspace.flatMapLatest { ws ->
            dao.getGoalsByWorkspace(ws.id).map { entities ->
                val active = entities.firstOrNull { it.isActiveOnDashboard }
                    ?: entities.firstOrNull { it.savedAmount < it.targetAmount }
                    ?: entities.firstOrNull()
                active?.toDomain()
            }
        }
    }

    suspend fun createSavingsGoal(
        name: String,
        targetAmount: Double,
        targetDate: String,
        description: String? = null,
        iconCategory: String? = "general",
        workspace: String? = null
    ): SavingsGoal = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val dao = savingsGoalDao ?: throw IllegalStateException("SavingsGoalDao not available")
        val isFirst = dao.getCount() == 0
        val entity = SavingsGoalEntity(
            id = id,
            name = name.trim(),
            targetAmount = targetAmount,
            savedAmount = 0.0,
            targetDate = targetDate,
            description = description?.trim(),
            iconCategory = iconCategory ?: "general",
            isActiveOnDashboard = isFirst,
            createdAt = System.currentTimeMillis(),
            workspace = workspace ?: getActiveWorkspaceId()
        )
        dao.insert(entity)
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateSavingsGoals(ctx) } }
        entity.toDomain()
    }

    suspend fun updateSavingsGoal(goal: SavingsGoal) = withContext(Dispatchers.IO) {
        val dao = savingsGoalDao ?: return@withContext
        dao.update(SavingsGoalEntity.fromDomain(goal))
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateSavingsGoals(ctx) } }
    }

    suspend fun deleteSavingsGoal(id: String) = withContext(Dispatchers.IO) {
        val dao = savingsGoalDao ?: return@withContext
        dao.deleteById(id)
    }

    suspend fun addMoneyToGoal(id: String, amount: Double) = withContext(Dispatchers.IO) {
        if (amount <= 0.0) return@withContext
        val dao = savingsGoalDao ?: return@withContext
        dao.addMoneyToGoal(id, amount)
        appContext?.let { ctx -> runCatching { NotificationEventProcessor.evaluateSavingsGoals(ctx) } }
    }

    suspend fun setActiveDashboardGoal(id: String) = withContext(Dispatchers.IO) {
        val dao = savingsGoalDao ?: return@withContext
        dao.setActiveDashboardGoal(id)
    }

    fun getSmartSavingsPlan(goal: SavingsGoal): Flow<SmartSavingsPlan> {
        return getActivePeriodTransactions().map { transactions ->
            computeSmartSavingsPlan(goal, transactions)
        }
    }

    private fun computeSmartSavingsPlan(goal: SavingsGoal, transactions: List<Transaction>): SmartSavingsPlan {
        val daysRemaining = goal.getDaysRemaining()
        val requiredMonthly = goal.getRequiredMonthly(daysRemaining)

        val expenseTxs = transactions.filter { it.type == TransactionType.EXPENSE && !it.isCarryForward }
        if (expenseTxs.isEmpty() || goal.isCompleted || requiredMonthly <= 0.0) {
            return SmartSavingsPlan(
                goalId = goal.id,
                goalName = goal.name,
                requiredMonthly = requiredMonthly,
                suggestions = emptyList(),
                totalPotentialMonthlySavings = 0.0,
                remainingRequiredMonthly = requiredMonthly
            )
        }

        val categoryExpensesPoisha = mutableMapOf<String, Long>()
        for (tx in expenseTxs) {
            val cat = tx.category.trim()
            if (cat.isNotBlank()) {
                categoryExpensesPoisha[cat] = MoneyMath.addPoisha(
                    categoryExpensesPoisha[cat] ?: 0L,
                    MoneyMath.toPoisha(tx.amount)
                )
            }
        }

        val essentialKeywords = setOf(
            "rent", "house_rent", "house rent", "বাড়ি ভাড়া", "ভাড়া",
            "electricity", "বিদ্যুৎ", "বিদ্যুৎ বিল",
            "gas", "গ্যাস", "গ্যাস বিল",
            "wifi", "internet", "ইন্টারনেট", "ওয়াইফাই",
            "bill", "bills", "utility", "utilities", "বিল", "ইউটিলিটি",
            "health", "medical", "medicine", "চিকিৎসা", "ঔষধ",
            "education", "tuition", "শিক্ষা", "স্কুল", "টিউশন"
        )

        fun isEssentialCategory(name: String): Boolean {
            val lower = name.lowercase().trim()
            return essentialKeywords.any { keyword -> lower.contains(keyword) }
        }

        val suggestions = mutableListOf<SmartSavingSuggestion>()

        categoryExpensesPoisha.forEach { (categoryName, totalSpentPoisha) ->
            val totalSpent = MoneyMath.toBdt(totalSpentPoisha)
            val isEssential = isEssentialCategory(categoryName)
            if (!isEssential && totalSpent >= 200.0) {
                val lower = categoryName.lowercase()
                val (reductionPct, enReason, bnReason) = when {
                    lower.contains("shopping") || lower.contains("কেনাকাটা") || lower.contains("শপিং") -> {
                        Triple(
                            15,
                            "Reducing discretionary shopping by 15% can accelerate your '${goal.name}' goal.",
                            "শপিং বা কেনাকাটায় ১৫% ব্যয় হ্রাস করলে '${goal.name}' লক্ষ্য দ্রুত অর্জন সম্ভব।"
                        )
                    }
                    lower.contains("entertainment") || lower.contains("বিনোদন") || lower.contains("movie") || lower.contains("cinema") -> {
                        Triple(
                            20,
                            "Trimming entertainment spending by 20% frees up significant savings.",
                            "বিনোদন খরচে ২০% সাশ্রয় করলে উল্লেখযোগ্য পরিমাণ টাকা সঞ্চয় করা যাবে।"
                        )
                    }
                    lower.contains("food") || lower.contains("dining") || lower.contains("restaurant") || lower.contains("খাবার") -> {
                        Triple(
                            10,
                            "Moderating dining out by 10% can contribute directly to your goal.",
                            "বাইরে খাওয়ার খরচ ১০% কমালে প্রতি মাসে একটি ভালো অঙ্কের অর্থ সঞ্চয় হবে।"
                        )
                    }
                    lower.contains("snack") || lower.contains("নাস্তা") || lower.contains("চা") || lower.contains("tea") -> {
                        Triple(
                            15,
                            "Cutting minor snacks and coffee runs by 15% adds up over time.",
                            "দৈনন্দিন চা-নাস্তার খরচ সামান্য ১৫% কমালেই বড় সাশ্রয় সম্ভব।"
                        )
                    }
                    lower.contains("electronics") || lower.contains("gadget") || lower.contains("গ্যাজেট") -> {
                        Triple(
                            15,
                            "Delaying non-urgent gadget purchases creates immediate savings headroom.",
                            "অনাবশ্যক গ্যাজেট কেনা পিছিয়ে দিলে তাৎক্ষণিক সঞ্চয় তহবিল গড়ে তোলা যায়।"
                        )
                    }
                    else -> {
                        Triple(
                            10,
                            "Saving 10% on $categoryName expenses helps build your target fund.",
                            "$categoryName খাতে ১০% ব্যয় সংকোচন আপনার সঞ্চয় তহবিলে গতি আনবে।"
                        )
                    }
                }

                val potentialSaving = round((totalSpent * (reductionPct / 100.0)) / 10.0) * 10.0
                if (potentialSaving >= 50.0) {
                    suggestions.add(
                        SmartSavingSuggestion(
                            category = categoryName,
                            currentMonthlyExpense = totalSpent,
                            suggestedReductionPercentage = reductionPct,
                            potentialMonthlySavings = potentialSaving,
                            reasonEn = enReason,
                            reasonBn = bnReason,
                            isEssential = false
                        )
                    )
                }
            }
        }

        suggestions.sortByDescending { it.potentialMonthlySavings }
        val topSuggestions = suggestions.take(4)
        val totalPotentialSavings = MoneyMath.sumBdt(topSuggestions.map { it.potentialMonthlySavings })
        val remainingRequired = max(0.0, MoneyMath.subtractBdt(requiredMonthly, totalPotentialSavings))

        return SmartSavingsPlan(
            goalId = goal.id,
            goalName = goal.name,
            requiredMonthly = requiredMonthly,
            suggestions = topSuggestions,
            totalPotentialMonthlySavings = totalPotentialSavings,
            remainingRequiredMonthly = remainingRequired
        )
    }

    companion object {
        private const val TAG = "FinanceRepository"
        private val PROTECTED_SYNC_STATUSES = setOf(
            SyncStatus.LOCAL_ONLY.name,
            SyncStatus.PENDING_CREATE.name,
            SyncStatus.PENDING_UPDATE.name,
            SyncStatus.FAILED.name,
            SyncStatus.PENDING_DELETE.name
        )
    }
}
