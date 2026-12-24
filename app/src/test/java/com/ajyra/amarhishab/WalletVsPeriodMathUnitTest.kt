package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.AmarHishabApiService
import com.ajyra.amarhishab.network.AppVersionResponseDto
import com.ajyra.amarhishab.network.AuthResponseDto
import com.ajyra.amarhishab.network.CreateTransactionRequestDto
import com.ajyra.amarhishab.network.DashboardResponseDto
import com.ajyra.amarhishab.network.LoginRequestDto
import com.ajyra.amarhishab.network.PasswordChangeRequestDto
import com.ajyra.amarhishab.network.PasswordResetRequestDto
import com.ajyra.amarhishab.network.RegisterRequestDto
import com.ajyra.amarhishab.network.ResendCodeRequestDto
import com.ajyra.amarhishab.network.TransactionDto
import com.ajyra.amarhishab.network.TransferRequestDto
import com.ajyra.amarhishab.network.VerifyCodeRequestDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WalletVsPeriodMathUnitTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository
    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"

    private val offlineApi = object : AmarHishabApiService {
        override suspend fun loginWithPassword(req: LoginRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun logout(): Response<Unit> = Response.success(Unit)
        override suspend fun getMe(): AuthResponseDto = throw IOException("offline")
        override suspend fun register(req: RegisterRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun verifyEmail(req: VerifyCodeRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun resendCode(req: ResendCodeRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun changePassword(req: PasswordChangeRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun resetPassword(req: PasswordResetRequestDto): AuthResponseDto = throw IOException("offline")
        override suspend fun getDashboard(): DashboardResponseDto = throw IOException("offline")
        override suspend fun getTransactions(type: String?, category: String?, account: String?, search: String?, limit: Int?): List<TransactionDto> = throw IOException("offline")
        override suspend fun createTransaction(req: CreateTransactionRequestDto): TransactionDto = throw IOException("offline")
        override suspend fun updateTransaction(id: String, req: CreateTransactionRequestDto): TransactionDto = throw IOException("offline")
        override suspend fun deleteTransaction(id: String): Response<Unit> = throw IOException("offline")
        override suspend fun transferMoney(req: TransferRequestDto): TransactionDto = throw IOException("offline")
        override suspend fun checkAppVersion(): AppVersionResponseDto = throw IOException("offline")
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setWorkspace(Workspace.PERSONAL)
        fakeMonth = "2026-10"
        fakeToday = "2026-10-15"
        periodRepo = AccountingPeriodRepository(db, { fakeMonth }, { fakeToday })
        financeRepo = FinanceRepository(
            transactionDao = db.transactionDao(),
            apiService = offlineApi,
            savingsGoalDao = db.savingsGoalDao(),
            sessionManager = sessionManager,
            database = db,
            periodRepository = periodRepo
        )
        SpendingPlannerManager.resetForTesting()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `declining carry forward separates cumulative wallet holdings from fresh active period balance`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 400.0, "salary", AccountType.CASH.code, date = "2026-10-05")
        financeRepo.addTransaction(TransactionType.INCOME, 600.0, "freelance", AccountType.BKASH.code, date = "2026-10-06")

        // Start November and select "No, Start Fresh"
        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        periodRepo.startNewMonth("PERSONAL")
        periodRepo.declineCarryForward("PERSONAL")

        val freshSummary = financeRepo.getFinancialSummary().first()
        assertEquals(1000.0, freshSummary.actualWalletTotal, 0.0)
        assertEquals(400.0, freshSummary.cashBalance, 0.0)
        assertEquals(600.0, freshSummary.bkashBalance, 0.0)
        assertEquals(0.0, freshSummary.openingBalance, 0.0)
        assertEquals(0.0, freshSummary.totalIncome, 0.0)
        assertEquals(0.0, freshSummary.totalExpense, 0.0)
        assertEquals(0.0, freshSummary.totalBalance, 0.0)

        // Add activity in November + transfer between wallets
        financeRepo.addTransaction(TransactionType.EXPENSE, 150.0, "food", AccountType.CASH.code, date = "2026-11-02")
        financeRepo.addTransaction(TransactionType.INCOME, 500.0, "salary", AccountType.BANK.code, date = "2026-11-03")
        financeRepo.transferMoney(AccountType.BKASH.code, AccountType.NAGAD.code, 200.0, "2026-11-04", "Move to Nagad")

        val updated = financeRepo.getFinancialSummary().first()
        // Cumulative wallets: Cash = 400 - 150 = 250; bKash = 600 - 200 = 400; Nagad = 200; Bank = 500; Total = 1350
        assertEquals(250.0, updated.cashBalance, 0.0)
        assertEquals(400.0, updated.bkashBalance, 0.0)
        assertEquals(200.0, updated.nagadBalance, 0.0)
        assertEquals(500.0, updated.bankBalance, 0.0)
        assertEquals(1350.0, updated.actualWalletTotal, 0.0)

        // Active period: Opening 0 + Earned 500 - Expense 150 = 350; Transfers have zero net effect
        assertEquals(0.0, updated.openingBalance, 0.0)
        assertEquals(500.0, updated.totalIncome, 0.0)
        assertEquals(150.0, updated.totalExpense, 0.0)
        assertEquals(350.0, updated.totalBalance, 0.0)
        assertEquals(350.0, updated.totalSaved, 0.0)
        assertEquals(70.0, updated.savingsRate, 0.001)
    }

    @Test
    fun `accepted carry forward excludes opening balance from earned income wallets and savings rate`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 400.0, "salary", AccountType.CASH.code, date = "2026-10-05")
        financeRepo.addTransaction(TransactionType.INCOME, 600.0, "freelance", AccountType.BKASH.code, date = "2026-10-06")

        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        periodRepo.startNewMonth("PERSONAL")
        val novPeriod = periodRepo.acceptCarryForward("PERSONAL")

        // Spend 200 in Nov before any new earned income
        financeRepo.addTransaction(TransactionType.EXPENSE, 200.0, "food", AccountType.CASH.code, date = "2026-11-02")

        val s1 = financeRepo.getFinancialSummary().first()
        assertEquals(1000.0, s1.openingBalance, 0.0)
        assertEquals(0.0, s1.totalIncome, 0.0) // Carry-forward NOT counted as earned income
        assertEquals(200.0, s1.totalExpense, 0.0)
        assertEquals(800.0, s1.totalBalance, 0.0) // 1000 + 0 - 200
        assertEquals(-200.0, s1.totalSaved, 0.0) // Earned (0) - Expense (200)
        assertEquals(0.0, s1.savingsRate, 0.0) // 0 earned income -> 0% savings rate
        // Wallets NOT double-counted by carry-forward
        assertEquals(200.0, s1.cashBalance, 0.0)
        assertEquals(600.0, s1.bkashBalance, 0.0)
        assertEquals(800.0, s1.actualWalletTotal, 0.0)

        // Earn 1000 new income in Nov -> savings rate uses earned income (1000), NOT opening balance (1000)
        financeRepo.addTransaction(TransactionType.INCOME, 1000.0, "salary", AccountType.BANK.code, date = "2026-11-03")
        val s2 = financeRepo.getFinancialSummary().first()
        assertEquals(1000.0, s2.openingBalance, 0.0)
        assertEquals(1000.0, s2.totalIncome, 0.0)
        assertEquals(200.0, s2.totalExpense, 0.0)
        assertEquals(1800.0, s2.totalBalance, 0.0)
        assertEquals(800.0, s2.totalSaved, 0.0)
        assertEquals(80.0, s2.savingsRate, 0.001) // (800 / 1000) * 100 = 80%, NOT 800 / 2000 = 40%
        assertEquals(1800.0, s2.actualWalletTotal, 0.0)

        val report = financeRepo.getAccountingPeriodReport(novPeriod.id)
        assertEquals(1000.0, report.openingBalance, 0.0)
        assertEquals(1000.0, report.income, 0.0)
        assertEquals(200.0, report.expense, 0.0)
        assertEquals(800.0, report.saved, 0.0)
        assertEquals(80.0, report.savingsRate, 0.001)
    }

    @Test
    fun `spending planner uses active period expenses only and ignores carry forward and opening balance`() = runBlocking {
        val m1 = periodRepo.ensureActivePeriod("PERSONAL")
        // Archived month expense in same calendar month (or prior month)
        db.transactionDao().insert(
            TransactionEntity(
                id = "tx-m1-exp",
                type = TransactionType.EXPENSE.value,
                amount = 5000.0,
                category = "Shopping",
                accountCode = "cash",
                date = "2026-11-01",
                workspace = "PERSONAL",
                periodId = m1.id
            )
        )
        financeRepo.addTransaction(TransactionType.INCOME, 8000.0, "salary", AccountType.BANK.code, date = "2026-11-01")

        // Start M2 mid-month & accept carry-forward
        fakeMonth = "2026-11"
        fakeToday = "2026-11-10"
        periodRepo.startNewMonth("PERSONAL")
        val m2 = periodRepo.acceptCarryForward("PERSONAL")

        // Active M2 expense = 1200.0; carry-forward row = 3000.0
        db.transactionDao().insert(
            TransactionEntity(
                id = "tx-m2-exp",
                type = TransactionType.EXPENSE.value,
                amount = 1200.0,
                category = "Food",
                accountCode = "cash",
                date = "2026-11-10",
                workspace = "PERSONAL",
                periodId = m2.id
            )
        )

        val planner = SpendingPlannerManager.getInstance(context)
        planner.clearLimitsForTesting()
        planner.setMonthlyLimit(Workspace.PERSONAL, 4000.0)

        val allTxs = financeRepo.getAllTransactions().first()
        val summary = planner.computeSmartSpending(
            allTransactions = allTxs,
            workspace = Workspace.PERSONAL,
            isBengali = false,
            activePeriodId = m2.id
        )

        // Only M2's 1200 expense counts (archived 5000 and carry-forward 3000 excluded)
        assertEquals(1200.0, summary.totalSpent, 0.0)
        assertEquals(2800.0, summary.remainingBudget, 0.0)
    }
}
