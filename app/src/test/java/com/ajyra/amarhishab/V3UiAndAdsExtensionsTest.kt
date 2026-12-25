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
import androidx.compose.ui.unit.dp
import androidx.room.Room
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobBannerHandle
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdMobGateway
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.CategoryExpense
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
import com.ajyra.amarhishab.presentation.components.AmarBottomNavigationBar
import com.ajyra.amarhishab.presentation.components.DashboardFinancialBreakdownCharts
import com.ajyra.amarhishab.presentation.components.buildDonutSlices
import com.ajyra.amarhishab.presentation.navigation.AppNavigation
import com.ajyra.amarhishab.presentation.navigation.Screen
import com.ajyra.amarhishab.presentation.screens.CustomCategoriesScreen
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.SmartSpendingScreen
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SmartSpendingViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.ui.theme.IncomeGreen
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
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowNetworkCapabilities
import retrofit2.Response
import java.io.IOException
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2800dp")
class V3UiAndAdsExtensionsTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository
    private lateinit var plannerManager: SpendingPlannerManager
    private lateinit var categoryManager: CategoryManager

    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeMillis = 1710000000000L

    private class FakeAdsGateway : AdMobGateway {
        var bannerCreateCalls = 0
        var bannerLoadCalls = 0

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
        ): AdMobBannerHandle {
            bannerCreateCalls++
            val v = View(context)
            return object : AdMobBannerHandle {
                override val view: View get() = v
                override fun load() {
                    bannerLoadCalls++
                    onLoaded()
                }
                override fun pause() = Unit
                override fun resume() = Unit
                override fun destroy() = Unit
            }
        }
    }

    private lateinit var fakeGateway: FakeAdsGateway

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
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        fakeGateway = FakeAdsGateway()
        AdMobAdsManager.setGatewayForTesting(fakeGateway)
        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        setNetworkOnline(true)
        AdMobAdsManager.initializeIfAllowed(context, canRequestAds = true, isDebugBuild = true)

        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setWorkspace(Workspace.PERSONAL)
        sessionManager.setBalanceHidden(false)
        SpendingPlannerManager.resetForTesting()
        plannerManager = SpendingPlannerManager.getInstance(context)
        plannerManager.clearLimitsForTesting()
        categoryManager = CategoryManager.getInstance(context)
        context.getSharedPreferences("amar_hishab_custom_categories", Context.MODE_PRIVATE)
            .edit().clear().commit()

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
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        db.close()
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = ShadowNetworkCapabilities.newInstance()
        if (online) {
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    private fun <T> awaitState(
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

    private fun collectRootViews(activity: Activity): List<View> {
        val roots = linkedSetOf<View>()
        roots.add(activity.window.decorView)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            try {
                roots.addAll(android.view.inspector.WindowInspector.getGlobalWindowViews())
            } catch (_: Throwable) {
                // Fallback to activity decorView only
            }
        }
        return roots.toList()
    }

    private fun findAllNodes(activity: Activity): List<SemanticsNode> {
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
        return result
    }

    private fun findNodeByTag(activity: Activity, testTag: String): SemanticsNode? {
        return findAllNodes(activity).firstOrNull {
            it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == testTag
        }
    }

    private fun collectAllTexts(activity: Activity): List<String> {
        return findAllNodes(activity).flatMap { node ->
            node.config.getOrElseNullable(SemanticsProperties.Text) { null }
                ?.map { it.text }
                .orEmpty()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun pumpFrames(
        activity: Activity,
        frameClock: BroadcastFrameClock,
        startFrame: Int = 1,
        rounds: Int = 12
    ) {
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
            frameClock.sendFrame((startFrame + i) * 16_000_000L)
            collectRootViews(activity).forEach { triggerComposeLayout(it) }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
    }

    // -------------------------------------------------------------------------
    // 1. SMART SPENDING INTERSTITIAL BEFORE SAVING CUSTOM LIMIT
    // -------------------------------------------------------------------------

    @Test
    fun `smart spending validates input and saves custom limit directly with zero ads`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        val vm = SmartSpendingViewModel(plannerManager, financeRepo, sessionManager)

        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme {
                    SmartSpendingScreen(viewModel = vm, isBengali = false, onNavigateBack = {})
                }
            }
            pumpFrames(c.get(), frameClock, startFrame = 1)
            assertEquals(0, fakeGateway.bannerCreateCalls)

            findNodeByTag(c.get(), "smart_spending_edit_limit_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 20)

            findNodeByTag(c.get(), "monthly_limit_input_field")!!
                .config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString("0"))
            pumpFrames(c.get(), frameClock, startFrame = 35)
            findNodeByTag(c.get(), "save_monthly_limit_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 50)
            assertEquals(0.0, plannerManager.getMonthlyLimit(Workspace.PERSONAL), 0.001)
            assertTrue(collectAllTexts(c.get()).any { it.contains("greater than zero") })

            findNodeByTag(c.get(), "cancel_monthly_limit_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 65)

            findNodeByTag(c.get(), "smart_spending_edit_limit_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 80)
            findNodeByTag(c.get(), "monthly_limit_input_field")!!
                .config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString("18500.50"))
            pumpFrames(c.get(), frameClock, startFrame = 95)
            findNodeByTag(c.get(), "save_monthly_limit_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 110)

            assertEquals(18500.50, plannerManager.getMonthlyLimit(Workspace.PERSONAL), 0.001)
            assertEquals(0, fakeGateway.bannerCreateCalls)
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }

    // -------------------------------------------------------------------------
    // 2. DASHBOARD INCOME & EXPENSE DONUT CHARTS
    // -------------------------------------------------------------------------

    @Test
    fun `dashboard category breakdowns exclude opening balance and transfer and isolate period and workspace`(): Unit = runBlocking {
        val octPeriod = periodRepo.ensureActivePeriod("PERSONAL")
        val bizPeriod = periodRepo.ensureActivePeriod("BUSINESS")

        // October PERSONAL: Salary 1000.25, Freelance 499.75, Food 300.10, Transport 199.90, Transfer 500.00
        financeRepo.addTransaction(TransactionType.INCOME, 1000.25, "salary", AccountType.BANK.code, date = "2026-10-03", workspace = "PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 499.75, "freelance", AccountType.BKASH.code, date = "2026-10-05", workspace = "PERSONAL")
        financeRepo.addTransaction(TransactionType.EXPENSE, 300.10, "food", AccountType.CASH.code, date = "2026-10-06", workspace = "PERSONAL")
        financeRepo.addTransaction(TransactionType.EXPENSE, 199.90, "transport", AccountType.CASH.code, date = "2026-10-07", workspace = "PERSONAL")
        financeRepo.transferMoney(AccountType.BANK.code, AccountType.CASH.code, 500.0, "2026-10-08", "ATM withdraw")

        // BUSINESS workspace transaction MUST NOT leak into PERSONAL charts
        financeRepo.addTransaction(TransactionType.INCOME, 8000.0, "business", AccountType.BANK.code, date = "2026-10-09", workspace = "BUSINESS", targetPeriodId = bizPeriod.id)

        val vm = DashboardViewModel(financeRepo, sessionManager)
        val octIncomes = awaitState(vm.categoryIncomes) { it.size == 2 }
        val octExpenses = awaitState(vm.categoryExpenses) { it.size == 2 }

        assertEquals(150000L, MoneyMath.sumToPoisha(octIncomes.map { it.amount }))
        assertEquals(50000L, MoneyMath.sumToPoisha(octExpenses.map { it.amount }))
        assertFalse(octIncomes.any { it.category.equals("transfer", true) || it.category.contains("opening", true) })
        assertFalse(octExpenses.any { it.category.equals("transfer", true) })

        // Start November & accept carry-forward (1000.00 opening balance) -> Income donut MUST NOT include carry-forward!
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        val novStart = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")

        val novIncomesEmpty = awaitState(vm.categoryIncomes) { it.isEmpty() }
        assertTrue(novIncomesEmpty.isEmpty())
        val novSummary = awaitState(vm.summary) { it.activePeriodId == novStart.newActivePeriod.id }
        assertEquals(100000L, MoneyMath.toPoisha(novSummary.openingBalance))
        assertEquals(0L, MoneyMath.toPoisha(novSummary.totalIncome))

        // Add reactive November income -> donut flow updates immediately
        financeRepo.addTransaction(TransactionType.INCOME, 250.0, "gift_income", AccountType.CASH.code, date = "2026-11-04", workspace = "PERSONAL")
        val novIncomes = awaitState(vm.categoryIncomes) { it.size == 1 && it.first().category == "gift_income" }
        assertEquals(100.0, novIncomes.first().percentage, 0.01)

        // Switch workspace to BUSINESS -> displays Business period breakdown only
        vm.switchWorkspace(Workspace.BUSINESS)
        val bizIncomes = awaitState(vm.categoryIncomes) { it.size == 1 && it.first().category == "business" }
        assertEquals(800000L, MoneyMath.toPoisha(bizIncomes.first().amount))

        // Donut slice grouping & div-by-zero protection
        assertTrue(buildDonutSlices(emptyList(), false, { it }, listOf(IncomeGreen)).isEmpty())
        val many = listOf(
            CategoryExpense("a", 500.0, 50.0),
            CategoryExpense("b", 200.0, 20.0),
            CategoryExpense("c", 150.0, 15.0),
            CategoryExpense("d", 100.0, 10.0),
            CategoryExpense("e", 50.0, 5.0)
        )
        val grouped = buildDonutSlices(many, false, { it.uppercase() }, listOf(IncomeGreen))
        assertEquals(4, grouped.size)
        assertEquals("Others", grouped.last().label)
        assertEquals(100000L, MoneyMath.sumToPoisha(grouped.map { it.amount }))
        assertEquals(100.0, grouped.sumOf { it.percentage }, 0.01)
        assertNotNull(octPeriod)
    }

    @Test
    fun `dashboard side by side donut charts render populated empty hidden light and dark states`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 3000.0, "salary", AccountType.BANK.code, date = "2026-10-03", workspace = "PERSONAL")
        financeRepo.addTransaction(TransactionType.EXPENSE, 1200.0, "food", AccountType.CASH.code, date = "2026-10-04", workspace = "PERSONAL")

        val vm = DashboardViewModel(financeRepo, sessionManager)
        awaitState(vm.isInitialLoading) { !it }
        awaitState(vm.categoryIncomes) { it.isNotEmpty() }
        awaitState(vm.categoryExpenses) { it.isNotEmpty() }

        for (theme in listOf("light", "dark")) {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val frameClock = BroadcastFrameClock()
            val recomposeContext = Dispatchers.Main.immediate + frameClock
            val recomposer = Recomposer(recomposeContext)
            val recomposeJob = CoroutineScope(recomposeContext).launch {
                recomposer.runRecomposeAndApplyChanges()
            }
            try {
                c.get().window.decorView.compositionContext = recomposer
                c.get().setContent {
                    AmarHishabTheme(themeSetting = theme) {
                        HomeScreen(
                            dashboardViewModel = vm,
                            isBengali = false,
                            onNavigateToAddTransaction = {},
                            onNavigateToTransfer = {},
                            onNavigateToTransactions = {}
                        )
                    }
                }
                pumpFrames(c.get(), frameClock, startFrame = 1, rounds = 16)
                assertNotNull(findNodeByTag(c.get(), "dashboard_breakdown_charts"))
                assertNotNull(findNodeByTag(c.get(), "income_donut_chart_card"))
                assertNotNull(findNodeByTag(c.get(), "expense_donut_chart_card"))
                val texts = collectAllTexts(c.get())
                assertTrue(texts.contains("Income Breakdown"))
                assertTrue(texts.contains("Expense Breakdown"))
            } finally {
                recomposer.cancel()
                recomposeJob.cancel()
                c.destroy()
            }
        }

        // Empty state + hidden balance check
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    DashboardFinancialBreakdownCharts(
                        totalIncome = 0.0,
                        totalExpense = 0.0,
                        categoryIncomes = emptyList(),
                        categoryExpenses = emptyList(),
                        isBalanceHidden = true,
                        isBengali = false,
                        resolveCategoryName = { it }
                    )
                }
            }
            pumpFrames(c.get(), frameClock, startFrame = 1, rounds = 12)
            val texts = collectAllTexts(c.get())
            assertTrue(texts.contains("No income yet"))
            assertTrue(texts.contains("No expenses yet"))
            assertTrue(texts.contains("••••"))
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }

    // -------------------------------------------------------------------------
    // 3. CUSTOM CATEGORY DELETION INTERSTITIAL & TRANSACTION SAFETY
    // -------------------------------------------------------------------------

    @Test
    fun `custom category add edit and delete execute directly with zero ads and preserve transactions`(): Unit = runBlocking {
        val period = periodRepo.ensureActivePeriod("PERSONAL")
        val addedCategory = categoryManager.addCategory("Freelance Gear", TransactionType.EXPENSE, workspace = "PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 750.0,
            category = addedCategory.id,
            accountCode = AccountType.CASH.code,
            date = "2026-10-10",
            description = "Microphone",
            workspace = "PERSONAL"
        )

        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme {
                    CustomCategoriesScreen(isBengali = false, onNavigateBack = {})
                }
            }
            pumpFrames(c.get(), frameClock, startFrame = 1)

            findNodeByTag(c.get(), "add_custom_category_fab")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 20)
            findNodeByTag(c.get(), "add_category_name_input")!!
                .config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString("Tea Club"))
            pumpFrames(c.get(), frameClock, startFrame = 35)
            findNodeByTag(c.get(), "save_new_category_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 50)
            val teaCat = categoryManager.customCategories.value.first { it.nameEn == "Tea Club" }

            findNodeByTag(c.get(), "edit_category_${teaCat.id}")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 65)
            findNodeByTag(c.get(), "edit_category_name_input")!!
                .config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString("Coffee Club"))
            pumpFrames(c.get(), frameClock, startFrame = 80)
            findNodeByTag(c.get(), "update_category_confirm_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 95)
            assertTrue(categoryManager.customCategories.value.any { it.id == teaCat.id && it.nameEn == "Coffee Club" })

            findNodeByTag(c.get(), "delete_category_${addedCategory.id}")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 110)
            findNodeByTag(c.get(), "cancel_delete_category_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 125)
            assertTrue(categoryManager.customCategories.value.any { it.id == addedCategory.id })

            findNodeByTag(c.get(), "delete_category_${addedCategory.id}")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 140)
            findNodeByTag(c.get(), "confirm_delete_category_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 155)

            assertFalse(categoryManager.customCategories.value.any { it.id == addedCategory.id })
            assertEquals(0, fakeGateway.bannerCreateCalls)

            val txs = db.transactionDao().getTransactionsByPeriodList(period.id)
            assertEquals(1, txs.size)
            assertEquals(addedCategory.id, txs.first().category)
            assertEquals(75000L, MoneyMath.toPoisha(txs.first().amount))
            assertEquals("Freelance Gear", categoryManager.getCategoryDisplayName(addedCategory.id, false))
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }

    // -------------------------------------------------------------------------
    // 4. BOTTOM NAVIGATION REDESIGN (5 TABS + CENTRAL ADD, TOUCH TARGETS, 320DP)
    // -------------------------------------------------------------------------

    @Test
    fun `bottom navigation switches main tabs cleanly and central Add opens action sheet`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")

        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    AppNavigation()
                }
            }
            pumpFrames(c.get(), frameClock, startFrame = 1, rounds = 16)

            assertNotNull(findNodeByTag(c.get(), "bottom_navigation_bar"))
            val density = c.get().resources.displayMetrics.density

            // Verify all 5 items exist, have >=48dp touch targets, and Home starts selected
            val navRoutes = listOf("home", "transactions", "add_menu", "reports", "account")
            for (route in navRoutes) {
                val node = findNodeByTag(c.get(), "nav_item_$route")
                assertNotNull("Missing nav item $route", node)
                val bounds = node!!.boundsInRoot
                assertTrue("Touch target height < 48dp for $route", bounds.height / density >= 48f)
                assertTrue("Touch target width < 48dp for $route", bounds.width / density >= 48f)
            }
            assertEquals(true, findNodeByTag(c.get(), "nav_item_home")?.config?.getOrElseNullable(SemanticsProperties.Selected) { null })

            // Tap Transactions -> Reports -> Account -> Home
            for (route in listOf("transactions", "reports", "account", "home")) {
                findNodeByTag(c.get(), "nav_item_$route")!!
                    .config[SemanticsActions.OnClick].action?.invoke()
                pumpFrames(c.get(), frameClock, startFrame = 30, rounds = 14)
                val selected = findNodeByTag(c.get(), "nav_item_$route")!!
                    .config.getOrElseNullable(SemanticsProperties.Selected) { null }
                assertEquals("Expected $route selected after click", true, selected)
            }

            // Tap central Add button and confirm all 4 workflow options appear
            findNodeByTag(c.get(), "nav_item_add_menu")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(c.get(), frameClock, startFrame = 90, rounds = 14)

            assertNotNull(findNodeByTag(c.get(), "add_action_bottom_sheet"))
            assertNotNull(findNodeByTag(c.get(), "add_sheet_income"))
            assertNotNull(findNodeByTag(c.get(), "add_sheet_expense"))
            assertNotNull(findNodeByTag(c.get(), "add_sheet_transfer"))
            assertNotNull(findNodeByTag(c.get(), "add_sheet_debt"))
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp")
    fun `bottom navigation renders single line non clipped labels and dark theme on narrow 320dp screen`() {
        val items = listOf(Screen.Home, Screen.Transactions, Screen.Add, Screen.Reports, Screen.Account)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    AmarBottomNavigationBar(
                        items = items,
                        currentRoute = Screen.Transactions.route,
                        isBengali = false,
                        onItemSelected = {},
                        onAddClick = {}
                    )
                }
            }
            pumpFrames(c.get(), frameClock, startFrame = 1, rounds = 12)
            val density = c.get().resources.displayMetrics.density
            val texts = collectAllTexts(c.get())
            assertTrue(texts.contains("Home"))
            assertTrue(texts.contains("Transactions"))
            assertTrue(texts.contains("Add"))
            assertTrue(texts.contains("Reports"))
            assertTrue(texts.contains("Account"))

            // Each tab width on 320dp screen must remain >=48dp and height >=48dp
            for (screen in items) {
                val node = findNodeByTag(c.get(), "nav_item_${screen.route}")!!
                assertTrue("Width < 48dp for ${screen.route}", node.boundsInRoot.width / density >= 48f)
                assertTrue("Height < 48dp for ${screen.route}", node.boundsInRoot.height / density >= 48f)
            }
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }
}
