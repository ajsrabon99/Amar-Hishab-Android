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
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
class DashboardPeriodIntegrationTest {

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
    fun `dashboard separates opening balance earned income cumulative wallets and active recents`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1000.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-05",
            description = "Oct salary",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 200.0,
            category = "food",
            accountCode = AccountType.BKASH.code,
            date = "2026-10-08",
            description = "Oct snack",
            workspace = "PERSONAL"
        )

        // Roll over to November and accept carry-forward (800.0)
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        val startRes = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")

        // Add November transactions (earned 500 to Bank, expense 150 from Cash)
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 500.0,
            category = "freelance",
            accountCode = AccountType.BANK.code,
            date = "2026-11-04",
            description = "Nov gig",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 150.0,
            category = "transport",
            accountCode = AccountType.CASH.code,
            date = "2026-11-05",
            description = "Nov bus",
            workspace = "PERSONAL"
        )

        val vm = DashboardViewModel(financeRepo, sessionManager)

        val summary = awaitValue(vm.summary) {
            it.activePeriodId == startRes.newActivePeriod.id && it.totalIncome == 500.0
        }
        assertEquals("2026-11", summary.activePeriodLabel)
        assertEquals(800.0, summary.openingBalance, 0.001)
        assertEquals(500.0, summary.totalIncome, 0.001) // excludes 800 CF
        assertEquals(150.0, summary.totalExpense, 0.001)
        assertEquals(1150.0, summary.totalBalance, 0.001) // 800 + 500 - 150
        assertEquals(350.0, summary.totalSaved, 0.001) // 500 - 150
        assertEquals(850.0, summary.cashBalance, 0.001) // 1000 - 150 cumulative
        assertEquals(-200.0, summary.bkashBalance, 0.001)
        assertEquals(500.0, summary.bankBalance, 0.001)
        assertEquals(1150.0, summary.actualWalletTotal, 0.001)
        assertFalse(summary.isMultiMonthContinued)

        val recents = awaitValue(vm.recentTransactions) { it.size == 3 }
        assertTrue(recents.all { it.periodId == startRes.newActivePeriod.id })
        assertFalse(recents.any { it.periodId == octPeriod.id })
    }

    @Test
    fun `dashboard reflects continued period variance and workspace switch isolation`() = runBlocking {
        val personalPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        val businessPeriod = periodRepo.ensureActivePeriod("BUSINESS")

        // Mark variance on PERSONAL active period & continue it into Nov
        db.accountingPeriodDao().update(
            personalPeriod.copy(
                lastEvaluatedCalendarMonth = "2026-11",
                continuedMonthsCount = 1,
                carryForwardVariance = 250.0
            )
        )
        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "p-inc",
                    type = TransactionType.INCOME.value,
                    amount = 3000.0,
                    category = "salary",
                    accountCode = AccountType.CASH.code,
                    date = "2026-10-10",
                    workspace = "PERSONAL",
                    periodId = personalPeriod.id
                ),
                TransactionEntity(
                    id = "b-inc",
                    type = TransactionType.INCOME.value,
                    amount = 9000.0,
                    category = "sales",
                    accountCode = AccountType.BANK.code,
                    date = "2026-10-12",
                    workspace = "BUSINESS",
                    periodId = businessPeriod.id
                )
            )
        )

        val vm = DashboardViewModel(financeRepo, sessionManager)
        val pSummary = awaitValue(vm.summary) { it.activePeriodId == personalPeriod.id && it.totalIncome == 3000.0 }
        assertTrue(pSummary.isMultiMonthContinued)
        assertEquals("2026-10–2026-11", pSummary.activePeriodLabel)
        assertEquals(250.0, pSummary.carryForwardVariance, 0.001)
        assertTrue(awaitValue(vm.hasCarryForwardVariance) { it })

        // Switch to BUSINESS workspace -> clean isolation
        vm.switchWorkspace(Workspace.BUSINESS)
        val bSummary = awaitValue(vm.summary) { it.activePeriodId == businessPeriod.id && it.totalIncome == 9000.0 }
        assertEquals(9000.0, bSummary.totalBalance, 0.001)
        assertFalse(bSummary.isMultiMonthContinued)
        assertEquals(0.0, bSummary.carryForwardVariance, 0.001)
        assertFalse(awaitValue(vm.hasCarryForwardVariance) { !it })
        val bRecents = awaitValue(vm.recentTransactions) { it.size == 1 && it.first().id == "b-inc" }
        assertEquals("BUSINESS", bRecents.first().workspace)
    }
}
