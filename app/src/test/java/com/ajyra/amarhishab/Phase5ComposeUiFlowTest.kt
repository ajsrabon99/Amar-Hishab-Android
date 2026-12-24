package com.ajyra.amarhishab

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.AccountType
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
import com.ajyra.amarhishab.presentation.components.PeriodUiFormatter
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.ReportsScreen
import com.ajyra.amarhishab.presentation.screens.TransactionsScreen
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ReportMode
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ComposeUiFlowTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository
    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeMillis = 1710000000000L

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
        SpendingPlannerManager.resetForTesting()
        fakeMonth = "2026-10"
        fakeToday = "2026-10-15"
        periodRepo = AccountingPeriodRepository(db, { fakeMonth }, { fakeToday }, { ++fakeMillis })
        financeRepo = FinanceRepository(
            transactionDao = db.transactionDao(),
            apiService = offlineApi,
            savingsGoalDao = db.savingsGoalDao(),
            sessionManager = sessionManager,
            database = db,
            periodRepository = periodRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun <T> awaitValue(
        flow: StateFlow<T>,
        timeoutMs: Long = 3000L,
        predicate: (T) -> Boolean
    ): T {
        val collected = mutableListOf<T>()
        val job = CoroutineScope(Dispatchers.Main.immediate).launch {
            flow.collect { collected.add(it) }
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        try {
            while (System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                val match = collected.lastOrNull(predicate)
                if (match != null) return match
                Thread.sleep(10)
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val last = flow.value
            if (predicate(last)) return last
            throw AssertionError("Timed out waiting for StateFlow value; last=$last")
        } finally {
            job.cancel()
        }
    }

    @Test
    fun `dashboard UI presentation shows active period wallet divergence variance and composes cleanly`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1000.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-10",
            description = "Oct Income",
            workspace = "PERSONAL"
        )
        // Transition to November & decline carry-forward -> active balance = 0 while wallet total = 1000
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        val startNov = periodRepo.startNewMonth("PERSONAL")
        periodRepo.declineCarryForward("PERSONAL")
        // Also mark continued + variance on active period to verify presentation flags
        db.accountingPeriodDao().update(
            startNov.newActivePeriod.copy(
                lastEvaluatedCalendarMonth = "2026-12",
                continuedMonthsCount = 1,
                carryForwardVariance = 125.0
            )
        )

        val dashboardVm = DashboardViewModel(financeRepo, sessionManager)
        val summary = awaitValue(dashboardVm.summary) {
            it.activePeriodId == startNov.newActivePeriod.id && it.isMultiMonthContinued
        }

        // 1. Opening Balance & Earned Income separate; wallet holdings divergence detectable via MoneyMath
        assertEquals(0.0, summary.openingBalance, 0.001)
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(1000.0, summary.actualWalletTotal, 0.001)
        assertTrue(MoneyMath.toPoisha(summary.actualWalletTotal) != MoneyMath.toPoisha(summary.totalBalance))
        assertEquals("2026-11–2026-12", summary.activePeriodLabel)
        assertTrue(awaitValue(dashboardVm.hasCarryForwardVariance) { it })

        // Period formatter outputs clean range & continued subheadline
        val activePeriod = awaitValue(dashboardVm.activePeriod) { it?.id == startNov.newActivePeriod.id }!!
        assertEquals("2026-11–2026-12", PeriodUiFormatter.formatPeriodRangeLabel(activePeriod))
        assertTrue(PeriodUiFormatter.formatPeriodSubheadline(activePeriod, isBengali = false).contains("Continued"))
        assertEquals("Opening Balance (Carry Forward)", CategoryManager.getInstance(context).getCategoryDisplayName("carry_forward", false))

        // Compose HomeScreen cleanly inside Robolectric Activity
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                HomeScreen(
                    dashboardViewModel = dashboardVm,
                    isBengali = false,
                    onNavigateToAddTransaction = {},
                    onNavigateToTransfer = {},
                    onNavigateToTransactions = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
        assertNotNull(octPeriod)
    }

    @Test
    fun `transactions screen separates carry forward enforces archive lock and switches active vs archived`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1500.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-05",
            description = "Oct Salary",
            workspace = "PERSONAL"
        )
        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        val startNov = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 250.0,
            category = "food",
            accountCode = AccountType.BKASH.code,
            date = "2026-11-03",
            description = "Nov Dinner",
            workspace = "PERSONAL"
        )

        val txVm = TransactionsViewModel(financeRepo)
        val novTxs = awaitValue(txVm.filteredTransactions) { it.size == 2 }
        val openingEntries = novTxs.filter { txVm.isOpeningBalanceEntry(it) }
        val regularEntries = novTxs.filterNot { txVm.isOpeningBalanceEntry(it) }
        assertEquals(1, openingEntries.size)
        assertEquals(1, regularEntries.size)
        assertFalse(txVm.canModifyTransaction(openingEntries.first()))
        assertTrue(txVm.canModifyTransaction(regularEntries.first()))

        // Switch to archived October -> locked by default
        txVm.selectPeriod(octPeriod.id)
        assertTrue(awaitValue(txVm.isViewingArchivedPeriod) { it })
        assertFalse(awaitValue(txVm.isSelectedPeriodUnlocked) { !it })
        val octTxs = awaitValue(txVm.filteredTransactions) { it.any { tx -> tx.periodId == octPeriod.id } }
        assertFalse(txVm.canModifyTransaction(octTxs.first()))

        // Unlock archived October -> regular entry becomes modifiable
        txVm.unlockArchivedPeriod(octPeriod.id)
        assertTrue(awaitValue(txVm.isSelectedPeriodUnlocked) { it })
        assertTrue(txVm.canModifyTransaction(octTxs.first()))

        // Switch back to active November cleanly
        txVm.selectActivePeriod()
        assertFalse(awaitValue(txVm.isViewingArchivedPeriod) { !it })

        // Compose TransactionsScreen cleanly
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                TransactionsScreen(
                    transactionsViewModel = txVm,
                    isBengali = false,
                    onNavigateToAddTransaction = {},
                    onNavigateToEditTransaction = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
        assertNotNull(startNov)
    }

    @Test
    fun `reports screen integrates all 3 report modes and keeps opening balance separate from income`(): Unit = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 2000.0,
            category = "salary",
            accountCode = AccountType.BANK.code,
            date = "2026-10-10",
            description = "Oct Salary",
            workspace = "PERSONAL"
        )
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        val startNov = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 400.0,
            category = "groceries",
            accountCode = AccountType.CASH.code,
            date = "2026-11-04",
            description = "Nov Groceries",
            workspace = "PERSONAL"
        )

        val reportsVm = ReportsViewModel(financeRepo)
        val novPeriodReport = awaitValue(reportsVm.report) {
            it.periodId == startNov.newActivePeriod.id && it.openingBalance == 2000.0
        }
        assertEquals(0.0, novPeriodReport.income, 0.001)
        assertEquals(400.0, novPeriodReport.expense, 0.001)
        assertEquals(1600.0, novPeriodReport.availableBalance, 0.001)
        assertEquals(0.0, novPeriodReport.savingsRate, 0.001)

        // Select archived period in Accounting Period mode
        reportsVm.selectAccountingPeriod(octPeriod.id)
        val octReport = awaitValue(reportsVm.report) { it.periodId == octPeriod.id && it.income == 2000.0 }
        assertEquals(2000.0, octReport.income, 0.001)

        // Switch to Calendar Month mode (2026-10)
        reportsVm.setReportMode(ReportMode.CALENDAR_MONTH)
        reportsVm.setSelectedYear(2026)
        reportsVm.setSelectedMonth(10)
        val calMonthReport = awaitValue(reportsVm.report) {
            it.periodId.isBlank() && it.month == 10 && it.income == 2000.0
        }
        assertEquals(2000.0, calMonthReport.income, 0.001)

        // Switch to Calendar Year mode (2026)
        reportsVm.setReportMode(ReportMode.CALENDAR_YEAR)
        reportsVm.setSelectedYear(2026)
        val yearReport = awaitValue(reportsVm.report) { it.periodLabel == "2026" && it.income == 2000.0 }
        assertEquals(400.0, yearReport.expense, 0.001)
        assertEquals(2000.0, yearReport.openingBalance, 0.001)

        // Compose ReportsScreen cleanly
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                ReportsScreen(
                    reportsViewModel = reportsVm,
                    isBengali = false
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
    }
}
