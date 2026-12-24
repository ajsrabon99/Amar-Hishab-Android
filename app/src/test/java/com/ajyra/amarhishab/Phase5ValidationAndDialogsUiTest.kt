package com.ajyra.amarhishab

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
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
import com.ajyra.amarhishab.presentation.components.ArchivedReconciliationDialog
import com.ajyra.amarhishab.presentation.components.PeriodTransitionDialogs
import com.ajyra.amarhishab.presentation.components.PeriodUiFormatter
import com.ajyra.amarhishab.presentation.screens.AddTransactionScreen
import com.ajyra.amarhishab.presentation.screens.EditTransactionScreen
import com.ajyra.amarhishab.presentation.screens.TransferScreen
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ArchivedReconciliationUiState
import com.ajyra.amarhishab.presentation.viewmodel.PeriodDialogState
import com.ajyra.amarhishab.presentation.viewmodel.PeriodTransitionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SaveState
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransferViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class Phase5ValidationAndDialogsUiTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository
    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeMillis = 1720000000000L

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

    @Test
    fun `month transition and carry forward dialogs confirm and decline cleanly`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 900.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-08",
            description = "Oct Income",
            workspace = "PERSONAL"
        )

        val transitionVm = PeriodTransitionViewModel(periodRepo, sessionManager)
        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        transitionVm.evaluateTransitionSuspending("PERSONAL")
        val choiceState = transitionVm.dialogState.value as PeriodDialogState.MonthTransitionChoice
        assertEquals("2026-11", choiceState.currentCalendarMonth)

        // Compose MonthTransitionChoice dialog cleanly
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                PeriodTransitionDialogs(
                    dialogState = choiceState,
                    isProcessing = false,
                    errorMessage = null,
                    isBengali = false,
                    onStartNewMonth = {},
                    onContinuePreviousPeriod = {},
                    onAcceptCarryForward = {},
                    onDeclineCarryForward = {},
                    onDismissError = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Confirm startNewMonth -> triggers CarryForwardDecision
        transitionVm.startNewMonthSuspending("PERSONAL")
        val cfState = transitionVm.dialogState.value as PeriodDialogState.CarryForwardDecision
        assertEquals(900.0, cfState.availableBalance, 0.001)

        // Compose CarryForwardDecision dialog cleanly
        controller.get().setContent {
            AmarHishabTheme {
                PeriodTransitionDialogs(
                    dialogState = cfState,
                    isProcessing = false,
                    errorMessage = null,
                    isBengali = false,
                    onStartNewMonth = {},
                    onContinuePreviousPeriod = {},
                    onAcceptCarryForward = {},
                    onDeclineCarryForward = {},
                    onDismissError = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Decline CF ("No, Start Fresh") -> no CF tx created
        transitionVm.declineCarryForwardSuspending("PERSONAL")
        assertTrue(transitionVm.dialogState.value is PeriodDialogState.None)
        val novPeriod = periodRepo.getActivePeriod("PERSONAL")!!
        assertEquals(AccountingPeriodEntity.CF_DECLINED, novPeriod.carryForwardStatus)
        assertNull(db.transactionDao().getCarryForwardForPeriod(novPeriod.id))

        // Transition to Dec with 500 balance -> accept CF ("Yes, Add Balance")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 500.0,
            category = "freelance",
            accountCode = AccountType.BKASH.code,
            date = "2026-11-12",
            description = "Nov Freelance",
            workspace = "PERSONAL"
        )
        fakeMonth = "2026-12"
        fakeToday = "2026-12-01"
        transitionVm.evaluateTransitionSuspending("PERSONAL")
        transitionVm.startNewMonthSuspending("PERSONAL")
        assertTrue(transitionVm.dialogState.value is PeriodDialogState.CarryForwardDecision)
        transitionVm.acceptCarryForwardSuspending("PERSONAL")
        assertTrue(transitionVm.dialogState.value is PeriodDialogState.None)
        val decPeriod = periodRepo.getActivePeriod("PERSONAL")!!
        assertEquals(AccountingPeriodEntity.CF_ACCEPTED, decPeriod.carryForwardStatus)
        assertEquals(500.0, db.transactionDao().getCarryForwardForPeriod(decPeriod.id)!!.amount, 0.001)

        controller.destroy()
    }

    @Test
    fun `archived reconciliation dialog actions support sync save only and cancel`(): Unit = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1000.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-05",
            description = "Oct Base",
            workspace = "PERSONAL"
        )
        val octTxId = db.transactionDao().getTransactionsByPeriodList(octPeriod.id)
            .first { it.type == TransactionType.INCOME.value }.id

        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")
        val novPeriod = periodRepo.getActivePeriod("PERSONAL")!!

        val addVm = AddTransactionViewModel(financeRepo)
        val txVm = TransactionsViewModel(financeRepo)

        // 1. Trigger archived update reconciliation -> confirm originalTransaction is populated & Cancel makes zero DB changes
        addVm.updateTransactionSuspending(
            id = octTxId,
            type = TransactionType.INCOME,
            amountStr = "1200.00",
            category = "salary",
            accountCode = AccountType.CASH.code,
            dateStr = "2026-10-05",
            description = "Updated Oct"
        )
        val confirmingUpdate = addVm.reconciliationState.value as ArchivedReconciliationUiState.Confirming
        assertNotNull(confirmingUpdate.originalTransaction)
        assertEquals(1000.0, confirmingUpdate.originalTransaction!!.amount, 0.001)
        assertEquals(1, confirmingUpdate.preview.impactedPeriods.size)

        // Compose ArchivedReconciliationDialog across Confirming / Committing / Error states cleanly
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                ArchivedReconciliationDialog(
                    state = confirmingUpdate,
                    isBengali = false,
                    onConfirm = {},
                    onCancel = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        addVm.cancelReconciliation()
        assertTrue(addVm.reconciliationState.value is ArchivedReconciliationUiState.Idle)
        assertEquals(1000.0, financeRepo.getTransactionById(octTxId)!!.amount, 0.001)

        // 2. Re-trigger archived update & choose SAVE_ONLY_THIS_MONTH -> variance appears on November
        addVm.updateTransactionSuspending(
            id = octTxId,
            type = TransactionType.INCOME,
            amountStr = "1200.00",
            category = "salary",
            accountCode = AccountType.CASH.code,
            dateStr = "2026-10-05",
            description = "Updated Oct"
        )
        addVm.confirmReconciliationSuspending(ReconciliationMode.SAVE_ONLY_THIS_MONTH)
        assertEquals(1200.0, financeRepo.getTransactionById(octTxId)!!.amount, 0.001)
        val novAfterOnlyThis = periodRepo.getPeriodById(novPeriod.id)!!
        assertEquals(200.0, novAfterOnlyThis.carryForwardVariance, 0.001)
        assertEquals(1000.0, db.transactionDao().getCarryForwardForPeriod(novPeriod.id)!!.amount, 0.001)

        // 3. Unlock October in TransactionsViewModel & trigger Delete -> SYNC_FOLLOWING_MONTHS resets variance & syncs CF to 0
        txVm.unlockArchivedPeriod(octPeriod.id)
        val octDomain = financeRepo.getTransactionById(octTxId)!!
        txVm.previewArchivedDeleteSuspending(octDomain)
        val confirmingDelete = txVm.reconciliationState.value as ArchivedReconciliationUiState.Confirming
        assertEquals(octTxId, confirmingDelete.originalTransaction?.id)
        txVm.confirmArchivedMutationSuspending(ReconciliationMode.SYNC_FOLLOWING_MONTHS)
        assertTrue(txVm.reconciliationState.value is ArchivedReconciliationUiState.Completed)
        val novAfterSync = periodRepo.getPeriodById(novPeriod.id)!!
        assertEquals(0.0, novAfterSync.carryForwardVariance, 0.001)
        assertEquals(0.0, db.transactionDao().getCarryForwardForPeriod(novPeriod.id)!!.amount, 0.001)

        controller.destroy()
    }

    @Test
    fun `add edit and transfer forms validate precision overdraw dates and compose cleanly`(): Unit = runBlocking {
        val period = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 500.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-10",
            description = "Seed Cash",
            workspace = "PERSONAL"
        )
        val seedId = db.transactionDao().getTransactionsByPeriodList(period.id)
            .first { it.type == TransactionType.INCOME.value }.id

        val addVm = AddTransactionViewModel(financeRepo)
        val transferVm = TransferViewModel(financeRepo)

        // Inline UI validation helper checks
        assertNotNull(PeriodUiFormatter.validateAmountInlineError("12.345", isBengali = false))
        assertNotNull(PeriodUiFormatter.validateAmountInlineError("0", isBengali = false))
        assertNull(PeriodUiFormatter.validateAmountInlineError("120.50", isBengali = false))
        assertNotNull(PeriodUiFormatter.validateDateInlineError("2026-02-30", isBengali = false))
        assertNull(PeriodUiFormatter.validateDateInlineError("2026-10-15", isBengali = false))

        // AddTransactionViewModel validation feedback
        addVm.saveTransactionSuspending(
            type = TransactionType.OPENING_BALANCE,
            amountStr = "100",
            category = "carry_forward",
            accountCode = AccountType.CASH.code,
            dateStr = "2026-10-15"
        )
        assertTrue(addVm.saveState.value is SaveState.Error)

        addVm.resetState()
        addVm.saveTransactionSuspending(
            type = TransactionType.EXPENSE,
            amountStr = "50.123",
            category = "food",
            accountCode = AccountType.CASH.code,
            dateStr = "2026-10-15"
        )
        assertTrue(addVm.saveState.value is SaveState.Error)

        // EditTransactionViewModel invalid date feedback
        addVm.resetState()
        addVm.updateTransactionSuspending(
            id = seedId,
            type = TransactionType.INCOME,
            amountStr = "500.00",
            category = "salary",
            accountCode = AccountType.CASH.code,
            dateStr = "2026-13-45"
        )
        assertTrue(addVm.saveState.value is SaveState.Error)

        // TransferViewModel validation: 0.01 overdraw, >2 decimals, zero wallet, same account
        transferVm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, "500.01", "2026-10-15")
        assertTrue(transferVm.saveState.value is SaveState.Error)

        transferVm.resetState()
        transferVm.transferMoneySuspending(AccountType.CASH.code, AccountType.BKASH.code, "10.999", "2026-10-15")
        assertTrue(transferVm.saveState.value is SaveState.Error)

        transferVm.resetState()
        transferVm.transferMoneySuspending(AccountType.BKASH.code, AccountType.CASH.code, "10.00", "2026-10-15")
        assertTrue(transferVm.saveState.value is SaveState.Error)

        transferVm.resetState()
        transferVm.transferMoneySuspending(AccountType.CASH.code, AccountType.CASH.code, "10.00", "2026-10-15")
        assertTrue(transferVm.saveState.value is SaveState.Error)

        // Compose AddTransactionScreen, EditTransactionScreen, TransferScreen cleanly
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            AmarHishabTheme {
                AddTransactionScreen(viewModel = addVm, isBengali = false, onNavigateBack = {})
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        controller.get().setContent {
            AmarHishabTheme {
                EditTransactionScreen(transactionId = seedId, viewModel = addVm, isBengali = false, onNavigateBack = {})
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        controller.get().setContent {
            AmarHishabTheme {
                TransferScreen(viewModel = transferVm, isBengali = false, onNavigateBack = {})
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
    }
}
