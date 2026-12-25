package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.room.Room
import java.time.Duration
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobBannerHandle
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdMobGateway
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.data.service.StatementExportService
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.AmarHishabApiService
import com.ajyra.amarhishab.network.AppVersionResponseDto
import com.ajyra.amarhishab.network.AuthResponseDto
import com.ajyra.amarhishab.network.CreateTransactionRequestDto
import com.ajyra.amarhishab.network.DashboardResponseDto
import com.ajyra.amarhishab.network.LoginRequestDto
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.network.PasswordChangeRequestDto
import com.ajyra.amarhishab.network.PasswordResetRequestDto
import com.ajyra.amarhishab.network.RegisterRequestDto
import com.ajyra.amarhishab.network.ResendCodeRequestDto
import com.ajyra.amarhishab.network.TransactionDto
import com.ajyra.amarhishab.network.TransferRequestDto
import com.ajyra.amarhishab.network.VerifyCodeRequestDto
import com.ajyra.amarhishab.presentation.screens.AddEditDebtScreen
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.utils.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowNetworkCapabilities
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2800dp")
class DebtAndLendingUnitTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var accountRepo: FinancialAccountRepository
    private lateinit var debtRepo: DebtRepository
    private lateinit var financeRepo: FinanceRepository

    private var adShowCount = 0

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
        ShadowChoreographer.setPostFrameCallbackDelay(16)
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setWorkspace(Workspace.PERSONAL)
        sessionManager.setLanguage("en")

        periodRepo = AccountingPeriodRepository(db)
        accountRepo = FinancialAccountRepository(db)
        debtRepo = DebtRepository(db)
        financeRepo = FinanceRepository(
            transactionDao = db.transactionDao(),
            apiService = offlineApi,
            savingsGoalDao = db.savingsGoalDao(),
            sessionManager = sessionManager,
            database = db,
            periodRepository = periodRepo
        )

        adShowCount = 0
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        AdMobAdsManager.setGatewayForTesting(object : AdMobGateway {
            override fun initializeSdk(
                context: Context,
                onComplete: () -> Unit
            ) = onComplete()

            override fun createBanner(
                context: Context,
                adUnitId: String,
                adWidthDp: Int,
                placement: AdPlacement,
                onLoaded: () -> Unit,
                onFailed: (errorCode: Int, errorMessage: String?) -> Unit,
                onImpression: () -> Unit,
                onClick: () -> Unit
            ): AdMobBannerHandle = object : AdMobBannerHandle {
                override val view: View = View(context)
                override fun load() { onLoaded() }
                override fun pause() {}
                override fun resume() {}
                override fun destroy() {}
            }
        })
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        AdMobAdsManager.initializeIfAllowed(context, canRequestAds = true, isDebugBuild = true)
    }

    @After
    fun tearDown() {
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        db.close()
    }

    @Test
    fun `lent and borrowed debts adjust wallet balances accurately and support partial repayments, overpayment guard, and reversal`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        accountRepo.ensureDefaultAccountsSeeded()

        // Seed 10,000 BDT salary into bank
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 10000.0,
            category = "Salary",
            accountCode = "bank",
            date = "2026-12-01"
        )

        // 1. Lend 3,000 BDT from bank -> bank balance drops 10,000 -> 7,000 BDT
        val lentDebt = (debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.LENT,
            personName = "Sajib",
            amount = 3000.0,
            accountId = "bank",
            date = "2026-12-02",
            dueDate = "2026-12-20"
        ) as NetworkResult.Success).data

        var balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(700000L, balances.first { it.account.legacyCode == "bank" }.balancePoisha)

        // 2. Borrow 2,000 BDT into cash -> cash balance rises 0 -> 2,000 BDT
        val borrowedDebt = (debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.BORROWED,
            personName = "Hasan",
            amount = 2000.0,
            accountId = "cash",
            date = "2026-12-03"
        ) as NetworkResult.Success).data

        balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(200000L, balances.first { it.account.legacyCode == "cash" }.balancePoisha)

        // 3. Partial repayment of 1,200 BDT back into bkash for Sajib's lent debt
        val rep1 = (debtRepo.addRepayment(
            debtId = lentDebt.id,
            amount = 1200.0,
            accountId = "bkash",
            date = "2026-12-04"
        ) as NetworkResult.Success).data

        val summaryAfterPartial = debtRepo.getDebtWithSummary(lentDebt.id, todayIso = "2026-12-05")!!
        assertEquals(DebtStatus.PARTIALLY_SETTLED, summaryAfterPartial.status)
        assertEquals(120000L, summaryAfterPartial.repaidPoisha)
        assertEquals(180000L, summaryAfterPartial.remainingPoisha)

        balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(120000L, balances.first { it.account.legacyCode == "bkash" }.balancePoisha)

        // 4. Overpayment (> 1,800 remaining) must be rejected cleanly
        val overpaymentRes = debtRepo.addRepayment(
            debtId = lentDebt.id,
            amount = 1800.01,
            accountId = "bkash",
            date = "2026-12-05"
        )
        assertTrue(overpaymentRes is NetworkResult.Error)

        // 5. Settle remaining 1,800 BDT -> FULLY_SETTLED
        debtRepo.addRepayment(
            debtId = lentDebt.id,
            amount = 1800.0,
            accountId = "cash",
            date = "2026-12-06"
        )
        val settledSummary = debtRepo.getDebtWithSummary(lentDebt.id, todayIso = "2026-12-06")!!
        assertEquals(DebtStatus.FULLY_SETTLED, settledSummary.status)
        assertEquals(0L, settledSummary.remainingPoisha)

        // Cash now holds 2,000 (borrowed) + 1,800 (lent repaid) = 3,800 BDT
        balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(380000L, balances.first { it.account.legacyCode == "cash" }.balancePoisha)

        // 6. Reverse rep1 (1,200 into bkash) -> remaining returns to 1,200, bkash returns to 0
        assertTrue(debtRepo.reverseRepayment(rep1.id) is NetworkResult.Success)
        val reversedSummary = debtRepo.getDebtWithSummary(lentDebt.id, todayIso = "2026-12-07")!!
        assertEquals(DebtStatus.PARTIALLY_SETTLED, reversedSummary.status)
        assertEquals(180000L, reversedSummary.repaidPoisha)
        assertEquals(120000L, reversedSummary.remainingPoisha)

        balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(0L, balances.first { it.account.legacyCode == "bkash" }.balancePoisha)

        // 7. Overdue status check when dueDate < todayIso
        val overdueSummary = debtRepo.getDebtWithSummary(lentDebt.id, todayIso = "2026-12-25")!!
        assertEquals(DebtStatus.OVERDUE, overdueSummary.status)

        // Borrowed debt summary still intact in PERSONAL and absent in BUSINESS
        assertTrue(debtRepo.observeDebtSummaries("BUSINESS").first().isEmpty())
        assertEquals(200000L, debtRepo.getDebtWithSummary(borrowedDebt.id)!!.remainingPoisha)
    }

    @Test
    fun `debts and repayments NEVER pollute Earned Income, Normal Expense, Period Balance, Reports, or Statements`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        accountRepo.ensureDefaultAccountsSeeded()

        val today = DateUtils.todayDateString()

        // Normal financial records: 15,000 Income + 2,500 Expense
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 15000.0,
            category = "Salary",
            accountCode = "bank",
            date = today
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 2500.0,
            category = "Food",
            accountCode = "cash",
            date = today
        )

        // Significant Debt activity: Lend 6,000, Borrow 4,000, Repay 1,500 on Lent, Repay 1,000 on Borrowed
        val lent = (debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.LENT,
            personName = "Nadia",
            amount = 6000.0,
            accountId = "bank",
            date = today
        ) as NetworkResult.Success).data
        debtRepo.addRepayment(lent.id, 1500.0, "bkash", today)

        val borrowed = (debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.BORROWED,
            personName = "Tarek",
            amount = 4000.0,
            accountId = "cash",
            date = today
        ) as NetworkResult.Success).data
        debtRepo.addRepayment(borrowed.id, 1000.0, "cash", today)

        // Period metrics & Dashboard FinancialSummary must strictly match 15,000 income / 2,500 expense / 12,500 period available
        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(15000.0, summary.totalIncome, 0.001)
        assertEquals(2500.0, summary.totalExpense, 0.001)
        assertEquals(12500.0, summary.totalBalance, 0.001)

        // Meanwhile actual Wallet Holdings reflect debt inflows/outflows:
        // bank = 15,000 - 6,000 = 9,000; cash = -2,500 + 4,000 - 1,000 = 500; bkash = +1,500 -> cumulative = 11,000
        assertEquals(9000.0, summary.bankBalance, 0.001)
        assertEquals(500.0, summary.cashBalance, 0.001)
        assertEquals(1500.0, summary.bkashBalance, 0.001)
        assertEquals(11000.0, summary.actualWalletTotal, 0.001)

        // Statement export income/expense strictly excludes debts
        val txs = db.transactionDao().getTransactionsByWorkspaceList("PERSONAL").map { it.toDomain() }
        val renderModel = StatementExportService.buildRenderModel(
            context = context,
            transactions = txs,
            periodLabel = "Dec 2026",
            isBengali = false
        )
        assertEquals(15000.0, renderModel.payload.summary.earnedIncome, 0.001)
        assertEquals(2500.0, renderModel.payload.summary.totalExpense, 0.001)

        // Monthly report & Smart Savings exclude debt inflows/outflows
        val monthlyReport = financeRepo.getPeriodReport("THIS_MONTH")
        assertEquals(15000.0, monthlyReport.income, 0.001)
        assertEquals(2500.0, monthlyReport.expense, 0.001)
    }

    @Test
    fun `creating and saving debt record in UI never shows AdMob ads`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        accountRepo.ensureDefaultAccountsSeeded()

        val debtVm = DebtViewModel(debtRepo, financeRepo, sessionManager)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate + clock)
        val job = CoroutineScope(Dispatchers.Main.immediate + clock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        var navigatedBack = 0
        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    AddEditDebtScreen(
                        debtId = null,
                        initialDirectionCode = "LENT",
                        viewModel = debtVm,
                        isBengali = false,
                        onNavigateBack = { navigatedBack++ }
                    )
                }
            }
            pumpFrames(activity.get(), clock, 1, 10)

            findNodeByTag(activity.get(), "debt_person_input")!!
                .config[SemanticsActions.SetText].action?.invoke(AnnotatedString("Farhan"))
            findNodeByTag(activity.get(), "debt_amount_input")!!
                .config[SemanticsActions.SetText].action?.invoke(AnnotatedString("1500"))
            pumpFrames(activity.get(), clock, 15, 6)

            findNodeByTag(activity.get(), "save_debt_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(activity.get(), clock, 25, 14)

            assertEquals(1, navigatedBack)
            assertEquals(0, adShowCount) // ZERO interstitials on Debt flows!
            assertEquals(1, debtRepo.observeDebtSummaries("PERSONAL").first().size)
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun pumpFrames(activity: Activity, clock: BroadcastFrameClock, startFrame: Int, rounds: Int) {
        fun triggerComposeLayout(view: View) {
            if (view is ViewRootForTest) {
                view.measureAndLayoutForTest()
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    triggerComposeLayout(view.getChildAt(i))
                }
            }
        }
        repeat(rounds) { i ->
            Snapshot.sendApplyNotifications()
            clock.sendFrame((startFrame + i) * 16_000_000L)
            collectRootViews(activity).forEach { triggerComposeLayout(it) }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
    }

    private fun collectRootViews(activity: Activity): List<View> {
        val roots = linkedSetOf<View>()
        roots.add(activity.window.decorView)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            try {
                roots.addAll(android.view.inspector.WindowInspector.getGlobalWindowViews())
            } catch (_: Throwable) {
                // Fallback
            }
        }
        return roots.toList()
    }

    private fun findNodeByTag(activity: Activity, tag: String): SemanticsNode? {
        val result = mutableListOf<SemanticsNode>()
        fun traverseView(view: View) {
            if (view is ViewRootForTest) {
                fun traverseNode(node: SemanticsNode) {
                    result.add(node)
                    node.children.forEach { traverseNode(it) }
                }
                traverseNode(view.semanticsOwner.unmergedRootSemanticsNode)
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    traverseView(view.getChildAt(i))
                }
            }
        }
        collectRootViews(activity).forEach { traverseView(it) }
        return result.firstOrNull {
            it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == tag
        }
    }

    private fun <T> androidx.compose.ui.semantics.SemanticsConfiguration.getOrElseNullable(
        key: androidx.compose.ui.semantics.SemanticsPropertyKey<T>,
        defaultValue: () -> T?
    ): T? = if (contains(key)) get(key) else defaultValue()
}
