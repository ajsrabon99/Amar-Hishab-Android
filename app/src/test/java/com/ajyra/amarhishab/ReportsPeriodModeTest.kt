package com.ajyra.amarhishab

import android.content.Context
import android.os.Looper
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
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
import com.ajyra.amarhishab.presentation.viewmodel.ReportMode
import com.ajyra.amarhishab.presentation.viewmodel.ReportPeriod
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportsPeriodModeTest {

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
        SpendingPlannerManager.resetForTesting()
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
    fun `reports react accurately to accounting period calendar month calendar year and exclude carry forward`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 2000.0,
            category = "salary",
            accountCode = "bank",
            date = "2026-10-05",
            description = "Oct pay"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 600.0,
            category = "food",
            accountCode = "cash",
            date = "2026-10-12",
            description = "Oct food"
        )

        // Close Oct -> Nov and accept carry-forward (1400.0)
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        val novStart = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")

        // Continue Nov active period into Dec ("2026-11–2026-12")
        fakeMonth = "2026-12"
        fakeToday = "2026-12-03"
        val continuedNov = periodRepo.continuePreviousPeriod("PERSONAL")

        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1000.0,
            category = "freelance",
            accountCode = "bkash",
            date = "2026-11-10",
            description = "Nov gig"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 250.0,
            category = "rent",
            accountCode = "cash",
            date = "2026-12-02",
            description = "Dec rent"
        )

        val vm = ReportsViewModel(financeRepo)

        // 1. Default ACCOUNTING_PERIOD shows continued Nov+Dec period excluding 1400 CF from income
        val activeReport = awaitValue(vm.report) {
            it.periodId == continuedNov.id && it.income == 1000.0 && it.expense == 250.0
        }
        assertEquals(1400.0, activeReport.openingBalance, 0.001)
        assertEquals(1000.0, activeReport.income, 0.001)
        assertEquals(250.0, activeReport.expense, 0.001)
        assertEquals(750.0, activeReport.saved, 0.001)
        assertEquals(2150.0, activeReport.availableBalance, 0.001)
        assertEquals(2, activeReport.transactionCount)

        // 2. Select archived October accounting period
        vm.selectAccountingPeriod(octPeriod.id)
        val octPeriodReport = awaitValue(vm.report) {
            it.periodId == octPeriod.id && it.income == 2000.0
        }
        assertEquals(600.0, octPeriodReport.expense, 0.001)
        assertEquals(0.0, octPeriodReport.openingBalance, 0.001)

        // 3. CALENDAR_MONTH reacts dynamically to selectedYear + selectedMonth (fixes previously ignored filters)
        vm.setSelectedYear(2026)
        vm.setSelectedMonth(11)
        assertEquals(ReportMode.CALENDAR_MONTH, vm.reportMode.value)
        val novCalendar = awaitValue(vm.report) {
            it.year == 2026 && it.month == 11 && it.income == 1000.0 && it.expense == 0.0
        }
        assertEquals(1, novCalendar.transactionCount) // CF excluded from calendar month income/tx count

        vm.setSelectedMonth(12)
        val decCalendar = awaitValue(vm.report) {
            it.year == 2026 && it.month == 12 && it.income == 0.0 && it.expense == 250.0
        }
        assertEquals(1, decCalendar.transactionCount)

        // 4. CALENDAR_YEAR aggregates across all periods in 2026 and still excludes CF
        vm.setReportMode(ReportMode.CALENDAR_YEAR)
        val year2026 = awaitValue(vm.report) {
            it.periodLabel == "2026" && it.income == 3000.0 && it.expense == 850.0
        }
        assertEquals(2150.0, year2026.saved, 0.001)
        assertEquals(4, year2026.transactionCount)

        // 5. Workspace switch resets selectedAccountingPeriodId and scopes to BUSINESS
        val businessPeriod = periodRepo.ensureActivePeriod("BUSINESS")
        db.transactionDao().insert(
            TransactionEntity(
                id = "biz-tx",
                type = TransactionType.INCOME.value,
                amount = 5000.0,
                category = "sales",
                accountCode = AccountType.BANK.code,
                date = "2026-12-03",
                workspace = "BUSINESS",
                periodId = businessPeriod.id
            )
        )
        vm.selectAccountingPeriod(octPeriod.id)
        sessionManager.setWorkspace(Workspace.BUSINESS)
        awaitValue(vm.periods) { it.any { p -> p.id == businessPeriod.id } }
        assertNull(vm.selectedAccountingPeriodId.value)
        val bizReport = awaitValue(vm.report) { it.periodId == businessPeriod.id && it.income == 5000.0 }
        assertEquals(1, bizReport.transactionCount)
        assertEquals(ReportPeriod.THIS_MONTH, vm.selectedPeriod.value)
    }
}
