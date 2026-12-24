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
import com.ajyra.amarhishab.data.repository.ReconciliationMode
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.SyncStatus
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
import com.ajyra.amarhishab.presentation.viewmodel.ArchivedReconciliationUiState
import com.ajyra.amarhishab.presentation.viewmodel.SortOption
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class TransactionsPeriodFilterTest {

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
    fun `transactions screen defaults to active period excludes PENDING_DELETE preserves statements allTransactions and protects CF`() = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 2000.0,
            category = "salary",
            accountCode = "bank",
            date = "2026-10-05",
            description = "Oct income"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 500.0,
            category = "food",
            accountCode = "cash",
            date = "2026-10-09",
            description = "Oct lunch"
        )

        fakeMonth = "2026-11"
        fakeToday = "2026-11-05"
        val novStart = periodRepo.startNewMonth("PERSONAL")
        val novPeriod = periodRepo.acceptCarryForward("PERSONAL")

        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 300.0,
            category = "shopping",
            accountCode = "bkash",
            date = "2026-11-04",
            description = "Nov shirt"
        )
        // Pending delete row in active period must be hidden
        db.transactionDao().insert(
            TransactionEntity(
                id = "nov-pending-del",
                type = TransactionType.EXPENSE.value,
                amount = 100.0,
                category = "misc",
                accountCode = AccountType.CASH.code,
                date = "2026-11-05",
                workspace = "PERSONAL",
                periodId = novPeriod.id,
                syncStatus = SyncStatus.PENDING_DELETE.name
            )
        )

        val vm = TransactionsViewModel(financeRepo)
        val activeList = awaitValue(vm.filteredTransactions) { it.size == 2 }
        assertTrue(activeList.all { it.periodId == novPeriod.id })
        assertFalse(activeList.any { it.id == "nov-pending-del" })

        // allTransactions (used by StatementScreen) keeps full workspace history
        val statementList = vm.allTransactions.first()
        assertEquals(4, statementList.size) // 2 Oct + 1 CF + 1 Nov active (non-pending-delete)

        // Carry-forward row protection
        val cfTx = activeList.first { vm.isOpeningBalanceEntry(it) }
        assertFalse(vm.canModifyTransaction(cfTx))
        vm.deleteTransactionSuspending(cfTx.id)
        assertNotNull(db.transactionDao().getTransactionById(cfTx.id))
        assertTrue(vm.actionMessage.value?.contains("Carry-forward", ignoreCase = true) == true)

        // Filter preservation inside active period
        vm.setFilterType(TransactionType.EXPENSE)
        vm.setFilterAccount("bkash")
        vm.setSearchQuery("shirt")
        vm.setDateRange("2026-11-01", "2026-11-30")
        vm.setSortOption(SortOption.AMOUNT_DESC)
        val filtered = awaitValue(vm.filteredTransactions) { it.size == 1 && it.first().category == "shopping" }
        assertEquals("Nov shirt", filtered.first().description)

        // Switch to archived October period
        vm.setFilterType(null)
        vm.setFilterAccount(null)
        vm.setSearchQuery("")
        vm.setDateRange(null, null)
        vm.selectPeriod(octPeriod.id)

        val archivedList = awaitValue(vm.filteredTransactions) { list ->
            list.size == 2 && list.all { it.periodId == octPeriod.id }
        }
        assertTrue(awaitValue(vm.isViewingArchivedPeriod) { it })
        assertFalse(awaitValue(vm.isSelectedPeriodUnlocked) { !it })

        val octExpense = archivedList.first { it.type == TransactionType.EXPENSE }
        assertFalse(vm.canModifyTransaction(octExpense))
        // Delete rejected while locked
        vm.deleteTransactionSuspending(octExpense.id)
        assertNotNull(db.transactionDao().getTransactionById(octExpense.id))
        assertTrue(vm.reconciliationState.value is ArchivedReconciliationUiState.Idle)

        // Unlock archived period -> preview -> cancel changes nothing -> confirm syncs child
        vm.unlockArchivedPeriod(octPeriod.id)
        assertTrue(awaitValue(vm.isSelectedPeriodUnlocked) { it })
        awaitValue(vm.periods) { it.any { p -> p.id == octPeriod.id } }
        assertTrue(vm.canModifyTransaction(octExpense))

        vm.previewArchivedDeleteSuspending(octExpense)
        val confirmState = vm.reconciliationState.value as? ArchivedReconciliationUiState.Confirming
        assertNotNull(confirmState)
        assertEquals(2000.0, confirmState!!.preview.newTargetBalance, 0.001)
        assertEquals(1, confirmState.preview.impactedPeriods.size)

        vm.cancelArchivedMutation()
        assertTrue(vm.reconciliationState.value is ArchivedReconciliationUiState.Idle)
        assertNotNull(db.transactionDao().getTransactionById(octExpense.id))

        // Re-preview & confirm SYNC_FOLLOWING_MONTHS
        vm.previewArchivedDeleteSuspending(octExpense)
        vm.confirmArchivedMutationSuspending(ReconciliationMode.SYNC_FOLLOWING_MONTHS)
        assertTrue(vm.reconciliationState.value is ArchivedReconciliationUiState.Completed)
        assertNull(db.transactionDao().getTransactionById(octExpense.id))
        val updatedNov = db.accountingPeriodDao().getPeriodById(novStart.newActivePeriod.id)!!
        assertEquals(2000.0, updatedNov.carryForwardAmount, 0.001)
        assertEquals(0.0, updatedNov.carryForwardVariance, 0.001)

        // Switching workspace clears period selection & unlocks
        sessionManager.setWorkspace(Workspace.BUSINESS)
        awaitValue(vm.selectedPeriodId) { it == null }
        assertTrue(vm.unlockedPeriodIds.value.isEmpty())
    }
}
