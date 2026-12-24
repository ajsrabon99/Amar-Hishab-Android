package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.ReconciliationMode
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
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ArchivedReconciliationUiState
import com.ajyra.amarhishab.presentation.viewmodel.SaveState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class AddTransactionPeriodAssignmentTest {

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

    @Test
    fun `rejects invalid amounts invalid dates manual opening balance and enforces period assignment`() = runBlocking {
        val activePeriod = periodRepo.ensureActivePeriod("PERSONAL")
        val vm = AddTransactionViewModel(financeRepo)

        // Manual OPENING_BALANCE & UNKNOWN rejected
        vm.saveTransactionSuspending(TransactionType.OPENING_BALANCE, "100", "carry_forward", "cash", "2026-10-10")
        assertTrue(vm.saveState.value is SaveState.Error)

        // Invalid amounts (zero, negative, > 2 decimal places, non-numeric)
        for (badAmount in listOf("", "0", "0.00", "-50", "12.345", "abc", "1e4")) {
            vm.resetState()
            vm.saveTransactionSuspending(TransactionType.EXPENSE, badAmount, "food", "cash", "2026-10-10")
            assertTrue("Expected error for amount '$badAmount'", vm.saveState.value is SaveState.Error)
        }

        // Invalid calendar dates
        for (badDate in listOf("2026-02-30", "2026/10/10", "2026-13-01", "not-a-date")) {
            vm.resetState()
            vm.saveTransactionSuspending(TransactionType.EXPENSE, "100.50", "food", "cash", badDate)
            assertTrue("Expected error for date '$badDate'", vm.saveState.value is SaveState.Error)
        }

        // Valid save assigns active workspace and active periodId
        vm.resetState()
        sessionManager.setWorkspace(Workspace.BUSINESS)
        val bizPeriod = periodRepo.ensureActivePeriod("BUSINESS")
        vm.saveTransactionSuspending(
            type = TransactionType.INCOME,
            amountStr = "250.75",
            category = "sales",
            accountCode = AccountType.BKASH.code,
            dateStr = "2026-10-14",
            description = "Client retainer"
        )
        assertTrue(vm.saveState.value is SaveState.Success)

        val savedList = db.transactionDao().getTransactionsByPeriodList(bizPeriod.id)
        assertEquals(1, savedList.size)
        assertEquals(250.75, savedList.first().amount, 0.001)
        assertEquals("BUSINESS", savedList.first().workspace)
        assertEquals(bizPeriod.id, savedList.first().periodId)

        // PERSONAL active period stays untouched
        assertEquals(0, db.transactionDao().getTransactionsByPeriodList(activePeriod.id).size)
    }

    @Test
    fun `edit preserves periodId protects carry forward and routes archived mutations via reconciliation preview`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 1500.0, "salary", "bank", "2026-10-05", "Oct pay")
        val octTx = db.transactionDao().getTransactionsByPeriodList(octPeriod.id).first()

        fakeMonth = "2026-11"
        fakeToday = "2026-11-05"
        val novStart = periodRepo.startNewMonth("PERSONAL")
        val novPeriod = periodRepo.acceptCarryForward("PERSONAL")

        val vm = AddTransactionViewModel(financeRepo)

        // Carry-forward row cannot be edited
        val cfRow = db.transactionDao().getCarryForwardForPeriod(novPeriod.id)!!
        vm.updateTransactionSuspending(
            id = cfRow.id,
            type = TransactionType.INCOME,
            amountStr = "9999",
            category = "salary",
            accountCode = "cash",
            dateStr = "2026-11-01"
        )
        assertTrue(vm.saveState.value is SaveState.Error)
        assertEquals(1500.0, db.transactionDao().getTransactionById(cfRow.id)!!.amount, 0.001)

        // Active period transaction edit preserves novPeriod.id even if date changes within active period
        vm.resetState()
        vm.saveTransactionSuspending(TransactionType.EXPENSE, "200.00", "food", "cash", "2026-11-05", "Dinner")
        val activeTx = db.transactionDao().getTransactionsByPeriodList(novPeriod.id).first { !it.isCarryForward }
        vm.resetState()
        vm.updateTransactionSuspending(
            id = activeTx.id,
            type = TransactionType.EXPENSE,
            amountStr = "250.25",
            category = "food",
            accountCode = "cash",
            dateStr = "2026-11-06",
            description = "Dinner updated"
        )
        assertTrue(vm.saveState.value is SaveState.Success)
        val afterActiveEdit = db.transactionDao().getTransactionById(activeTx.id)!!
        assertEquals(novPeriod.id, afterActiveEdit.periodId)
        assertEquals(250.25, afterActiveEdit.amount, 0.001)

        // Backdated add targeting archived October date triggers reconciliation preview instead of silent insert
        vm.resetState()
        vm.saveTransactionSuspending(TransactionType.EXPENSE, "100.00", "transport", "cash", "2026-10-18", "Backdated Oct expense")
        val confirmAdd = vm.reconciliationState.value as? ArchivedReconciliationUiState.Confirming
        assertNotNull(confirmAdd)
        assertEquals(octPeriod.id, confirmAdd!!.preview.targetPeriodId)
        assertEquals(1400.0, confirmAdd.preview.newTargetBalance, 0.001)

        // Canceling leaves October untouched
        vm.cancelReconciliation()
        assertEquals(1, db.transactionDao().getTransactionsByPeriodList(octPeriod.id).size)

        // Editing existing archived Oct transaction opens reconciliation -> confirming SYNC updates Nov carry-forward
        vm.resetState()
        vm.updateTransactionSuspending(
            id = octTx.id,
            type = TransactionType.INCOME,
            amountStr = "2000.00",
            category = "salary",
            accountCode = "bank",
            dateStr = "2026-10-05",
            description = "Oct pay adjusted"
        )
        val confirmEdit = vm.reconciliationState.value as? ArchivedReconciliationUiState.Confirming
        assertNotNull(confirmEdit)
        assertEquals(2000.0, confirmEdit!!.preview.newTargetBalance, 0.001)

        vm.confirmReconciliationSuspending(ReconciliationMode.SYNC_FOLLOWING_MONTHS)
        assertTrue(vm.saveState.value is SaveState.Success)
        val syncedNov = db.accountingPeriodDao().getPeriodById(novStart.newActivePeriod.id)!!
        assertEquals(2000.0, syncedNov.carryForwardAmount, 0.001)
        assertEquals(2000.0, db.transactionDao().getCarryForwardForPeriod(novPeriod.id)!!.amount, 0.001)
    }
}
