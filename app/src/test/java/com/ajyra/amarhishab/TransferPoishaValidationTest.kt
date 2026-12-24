package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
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
import com.ajyra.amarhishab.presentation.viewmodel.SaveState
import com.ajyra.amarhishab.presentation.viewmodel.TransferViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
class TransferPoishaValidationTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository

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
        periodRepo = AccountingPeriodRepository(db, { "2026-10" }, { "2026-10-15" })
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

    @Test
    fun `rejects invalid inputs same account zero balance and overdraw by 1 poisha while allowing exact poisha transfers`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 101.00,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-05",
            description = "Cash deposit"
        )

        val vm = TransferViewModel(financeRepo)

        // Invalid account codes
        vm.transferMoneySuspending("crypto", AccountType.BKASH.code, "10.00", "2026-10-10")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Same source & destination
        vm.resetState()
        vm.transferMoneySuspending(AccountType.CASH.code, AccountType.CASH.code, "10.00", "2026-10-10")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Zero / negative / > 2 decimal places / invalid date
        for (badAmt in listOf("0", "-10", "10.123", "abc")) {
            vm.resetState()
            vm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, badAmt, "2026-10-10")
            assertTrue("Expected error for amount $badAmt", vm.saveState.value is SaveState.Error)
        }
        vm.resetState()
        vm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, "10.00", "2026-02-30")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Zero-balance source account (bKash has 0)
        vm.resetState()
        vm.transferMoneySuspending(AccountType.BKASH.code, AccountType.NAGAD.code, "1.00", "2026-10-10")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Overdraw by 1 poisha (101.01 > 101.00)
        vm.resetState()
        vm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, "101.01", "2026-10-10")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Exact fractional poisha transfers draining Cash to 0.00
        vm.resetState()
        vm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, "100.33", "2026-10-10", "First leg")
        assertTrue(vm.saveState.value is SaveState.Success)

        vm.resetState()
        vm.transferMoneySuspending(AccountType.CASH.code, AccountType.NAGAD.code, "0.67", "2026-10-10", "Drain final 67 poisha")
        assertTrue(vm.saveState.value is SaveState.Success)

        val sum = financeRepo.getFinancialSummary().first()
        assertEquals(0.0, sum.cashBalance, 0.0001)
        assertEquals(100.33, sum.bkashBalance, 0.0001)
        assertEquals(0.67, sum.nagadBalance, 0.0001)
        // Transfers must never alter earned income or expense
        assertEquals(101.0, sum.totalIncome, 0.0001)
        assertEquals(0.0, sum.totalExpense, 0.0001)
        assertEquals(101.0, sum.totalBalance, 0.0001)
    }
}
