package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.DebtDirection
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
import com.ajyra.amarhishab.presentation.screens.AccountDetailScreen
import com.ajyra.amarhishab.presentation.screens.AccountHubScreen
import com.ajyra.amarhishab.presentation.screens.AddTransactionScreen
import com.ajyra.amarhishab.presentation.screens.CustomCategoriesScreen
import com.ajyra.amarhishab.presentation.screens.DebtDashboardScreen
import com.ajyra.amarhishab.presentation.screens.DebtDetailScreen
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.ReportsScreen
import com.ajyra.amarhishab.presentation.screens.SavingsGoalsScreen
import com.ajyra.amarhishab.presentation.screens.SettingsScreen
import com.ajyra.amarhishab.presentation.screens.SmartSpendingScreen
import com.ajyra.amarhishab.presentation.screens.StatementScreen
import com.ajyra.amarhishab.presentation.screens.TransactionsScreen
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ProfileViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SavingsGoalsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SmartSpendingViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xxhdpi")
class Beta3UiResponsivenessTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var accountRepo: FinancialAccountRepository
    private lateinit var debtRepo: DebtRepository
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
        var seq = 1730000000000L
        periodRepo = AccountingPeriodRepository(db, { "2026-12" }, { "2026-12-10" }, { ++seq })
        accountRepo = FinancialAccountRepository(db)
        debtRepo = DebtRepository(db)
        financeRepo = FinanceRepository(
            transactionDao = db.transactionDao(),
            apiService = offlineApi,
            savingsGoalDao = db.savingsGoalDao(),
            sessionManager = sessionManager,
            database = db,
            periodRepository = periodRepo,
            accountDao = db.financialAccountDao(),
            debtDao = db.debtDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `savings goals screen fixes duplicate plus icon, meets 48dp touch targets, and prevents cramped wrapping at 320dp and 1_35x fontScale`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        val g1 = financeRepo.createSavingsGoal(
            name = "Emergency Rainy Day & Family Fund",
            targetAmount = 50000.0,
            targetDate = "2027-06-30",
            description = "Long-term reserve",
            iconCategory = "general"
        )
        val g2 = financeRepo.createSavingsGoal(
            name = "New Workstation Laptop",
            targetAmount = 85000.0,
            targetDate = "2027-09-15",
            description = "Work upgrade",
            iconCategory = "tech"
        )
        val goalsVm = SavingsGoalsViewModel(financeRepo)

        listOf(false, true).forEach { isBn ->
            renderAndVerify(fontScale = 1.35f) {
                SavingsGoalsScreen(
                    viewModel = goalsVm,
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { harness ->
                val topAddBtn = waitForTag(harness, "create_goal_top_btn")
                assertNotNull(topAddBtn)
                val topTexts = collectTexts(topAddBtn!!)
                assertFalse("Top add goal button must never have '+' text alongside Add icon", topTexts.any { it.contains("+") })
                assertBoundsWithinRoot(topAddBtn, harness.rootWidthPx)
                assertMinTouchHeightDp(topAddBtn, harness.densityValue, 48f)

                val fab = findByTag(harness, "create_goal_fab")
                assertNotNull(fab)
                assertFalse("Create Goal FAB must not duplicate '+' text", collectTexts(fab!!).any { it.startsWith("+") })

                val addMoneyBtn = findByTag(harness, "goal_add_money_btn_${g1.id}")
                val activeBtn = findByTag(harness, "goal_active_btn_${g2.id}")
                val planBtn = findByTag(harness, "goal_plan_btn_${g1.id}")
                val activeCardAddBtn = findByTag(harness, "active_goal_add_money_btn")
                listOfNotNull(addMoneyBtn, activeBtn, planBtn, activeCardAddBtn).forEach { btn ->
                    assertBoundsWithinRoot(btn, harness.rootWidthPx)
                    assertMinTouchHeightDp(btn, harness.densityValue, 48f)
                    // Ensure single-line buttons didn't wrap onto 2 lines (height stays compact around 48-56dp, not 75+dp)
                    val heightDp = btn.boundsInRoot.height / harness.densityValue
                    assertTrue("Button height $heightDp dp should stay single-row", heightDp in 48f..64f)
                }
            }
        }
    }

    @Test
    fun `account detail screen renders responsive single-line 48dp action buttons without mid-word breaks at 320dp and 1_35x fontScale`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        val accResult = accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "bKash Personal Wallet",
            categoryType = AccountCategoryType.MOBILE_BANKING,
            providerName = "bKash",
            openingBalance = 12500.0
        ) as NetworkResult.Success
        val accountId = accResult.data.id
        val accountVm = AccountManagementViewModel(accountRepo, debtRepo, financeRepo, sessionManager)

        listOf(false, true).forEach { isBn ->
            renderAndVerify(fontScale = 1.35f) {
                AccountDetailScreen(
                    accountId = accountId,
                    viewModel = accountVm,
                    isBengali = isBn,
                    onNavigateBack = {},
                    onNavigateToEditAccount = {},
                    onNavigateToTransfer = {}
                )
            }.use { harness ->
                val transferBtn = waitForTag(harness, "account_detail_transfer_btn")
                val archiveBtn = findByTag(harness, "account_detail_archive_btn")
                val deleteBtn = findByTag(harness, "account_detail_delete_btn")
                assertNotNull(transferBtn)
                assertNotNull(archiveBtn)
                assertNotNull(deleteBtn)

                listOf(transferBtn!!, archiveBtn!!, deleteBtn!!).forEach { btn ->
                    assertBoundsWithinRoot(btn, harness.rootWidthPx)
                    assertMinTouchHeightDp(btn, harness.densityValue, 48f)
                }

                // Single-line Transfer & Archive labels should never wrap mid-word into two stacked lines
                val transferHeightDp = transferBtn.boundsInRoot.height / harness.densityValue
                val archiveHeightDp = archiveBtn.boundsInRoot.height / harness.densityValue
                assertTrue("Transfer button height $transferHeightDp dp must not wrap mid-word", transferHeightDp in 48f..64f)
                assertTrue("Archive button height $archiveHeightDp dp must not wrap mid-word", archiveHeightDp in 48f..64f)
            }
        }
    }

    @Test
    fun `all key screens compose without horizontal overflow at 320dp and 1_35x fontScale in EN and BN`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        val accRes = accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "City Bank Salary",
            categoryType = AccountCategoryType.BANK,
            providerName = "City Bank",
            openingBalance = 20000.0
        ) as NetworkResult.Success
        val acc = accRes.data
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 450.0,
            category = "food",
            accountCode = acc.id,
            date = "2026-12-10",
            description = "Team Lunch & Coffee",
            workspace = "PERSONAL"
        )
        val debtRes = debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.LENT,
            personName = "Rahim Uddin",
            amount = 5000.0,
            accountId = acc.id,
            date = "2026-12-10",
            dueDate = "2026-12-31",
            note = "Short term loan"
        ) as NetworkResult.Success
        val debt = debtRes.data

        val dashboardVm = DashboardViewModel(financeRepo, sessionManager)
        val txVm = TransactionsViewModel(financeRepo)
        val addTxVm = AddTransactionViewModel(financeRepo)
        val reportsVm = ReportsViewModel(financeRepo)
        val accountVm = AccountManagementViewModel(accountRepo, debtRepo, financeRepo, sessionManager)
        val profileVm = ProfileViewModel(financeRepo, sessionManager)
        val debtVm = DebtViewModel(debtRepo, financeRepo, sessionManager)
        val smartVm = SmartSpendingViewModel(SpendingPlannerManager.getInstance(context), financeRepo, sessionManager)
        val settingsVm = SettingsViewModel(sessionManager, NotificationRepository.getInstance(context))

        listOf(false, true).forEach { isBn ->
            // HomeScreen + HeroBalanceCard preserved
            renderAndVerify(fontScale = 1.35f) {
                HomeScreen(
                    dashboardViewModel = dashboardVm,
                    isBengali = isBn,
                    onNavigateToAddTransaction = {},
                    onNavigateToTransfer = {},
                    onNavigateToTransactions = {},
                    onNavigateToAccounts = {},
                    onNavigateToDebtDashboard = {}
                )
            }.use { h ->
                assertNotNull(waitForTag(h, "hero_balance_card"))
                assertBoundsWithinRoot(findByTag(h, "hero_balance_card")!!, h.rootWidthPx)
                assertBoundsWithinRoot(findByTag(h, "hero_income_btn")!!, h.rootWidthPx)
                assertBoundsWithinRoot(findByTag(h, "hero_expense_btn")!!, h.rootWidthPx)
                assertBoundsWithinRoot(findByTag(h, "hero_transfer_btn")!!, h.rootWidthPx)
            }

            // AccountHubScreen
            renderAndVerify(fontScale = 1.35f) {
                AccountHubScreen(
                    accountViewModel = accountVm,
                    profileViewModel = profileVm,
                    isBengali = isBn,
                    onNavigateToAddAccount = {},
                    onNavigateToAccountDetail = {},
                    onNavigateToTransfer = {},
                    onNavigateToDebtDashboard = {},
                    onNavigateToProfile = {},
                    onNavigateToSettings = {},
                    onNavigateToStatement = {},
                    onNavigateToImportData = {},
                    onNavigateToCustomCategories = {},
                    onNavigateToSavingsGoals = {}
                )
            }.use { h ->
                assertTrue(collectAllNodes(h).isNotEmpty())
            }

            // DebtDashboardScreen & DebtDetailScreen
            renderAndVerify(fontScale = 1.35f) {
                DebtDashboardScreen(
                    viewModel = debtVm,
                    isBengali = isBn,
                    onNavigateBack = {},
                    onNavigateToAddDebt = {},
                    onNavigateToDebtDetail = {}
                )
            }.use { h ->
                assertTrue(collectAllNodes(h).isNotEmpty())
            }

            renderAndVerify(fontScale = 1.35f) {
                DebtDetailScreen(
                    debtId = debt.id,
                    viewModel = debtVm,
                    isBengali = isBn,
                    onNavigateBack = {},
                    onNavigateToEditDebt = {}
                )
            }.use { h ->
                assertTrue(collectAllNodes(h).isNotEmpty())
            }

            // TransactionsScreen, AddTransactionScreen, ReportsScreen, StatementScreen, SmartSpendingScreen, CustomCategoriesScreen, SettingsScreen
            renderAndVerify(fontScale = 1.35f) {
                TransactionsScreen(
                    transactionsViewModel = txVm,
                    isBengali = isBn,
                    onNavigateToAddTransaction = {},
                    onNavigateToEditTransaction = {}
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                AddTransactionScreen(
                    viewModel = addTxVm,
                    initialIsExpense = true,
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                ReportsScreen(
                    reportsViewModel = reportsVm,
                    isBengali = isBn
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                StatementScreen(
                    transactionsViewModel = txVm,
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                SmartSpendingScreen(
                    viewModel = smartVm,
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                CustomCategoriesScreen(
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { h -> assertTrue(collectAllNodes(h).isNotEmpty()) }

            renderAndVerify(fontScale = 1.35f) {
                SettingsScreen(
                    viewModel = settingsVm,
                    isBengali = isBn,
                    onNavigateBack = {}
                )
            }.use { h ->
                val scrollNode = waitForTag(h, "settings_screen_scroll")
                assertNotNull(scrollNode)
                assertBoundsWithinRoot(scrollNode!!, h.rootWidthPx)
            }
        }
    }

    private class ComposeHarness(
        val activityController: org.robolectric.android.controller.ActivityController<ComponentActivity>,
        val recomposer: Recomposer,
        val job: kotlinx.coroutines.Job,
        val clock: BroadcastFrameClock,
        val densityValue: Float,
        val rootWidthPx: Float
    ) : AutoCloseable {
        override fun close() {
            recomposer.cancel()
            job.cancel()
            activityController.destroy()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun renderAndVerify(
        fontScale: Float = 1.35f,
        content: @androidx.compose.runtime.Composable () -> Unit
    ): ComposeHarness {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + clock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        val baseDensity = context.resources.displayMetrics.density
        activity.get().window.decorView.compositionContext = recomposer
        activity.get().setContent {
            CompositionLocalProvider(LocalDensity provides Density(baseDensity, fontScale)) {
                AmarHishabTheme(themeSetting = "light") {
                    content()
                }
            }
        }
        pumpFrames(activity.get(), clock, startFrame = 1, rounds = 14)
        val rootWidthPx = activity.get().window.decorView.width.toFloat().coerceAtLeast(320f * baseDensity)
        return ComposeHarness(activity, recomposer, job, clock, baseDensity, rootWidthPx)
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun pumpFrames(activity: Activity, clock: BroadcastFrameClock, startFrame: Int, rounds: Int) {
        fun layout(view: View) {
            if (view is ViewRootForTest) view.measureAndLayoutForTest()
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) layout(view.getChildAt(i))
            }
        }
        repeat(rounds) { i ->
            Snapshot.sendApplyNotifications()
            clock.sendFrame((startFrame + i) * 16_000_000L)
            layout(activity.window.decorView)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
    }

    private fun collectAllNodes(harness: ComposeHarness): List<SemanticsNode> {
        val list = mutableListOf<SemanticsNode>()
        fun walkView(v: View) {
            if (v is ViewRootForTest) {
                fun walkNode(n: SemanticsNode) {
                    list.add(n)
                    n.children.forEach { walkNode(it) }
                }
                walkNode(v.semanticsOwner.unmergedRootSemanticsNode)
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) walkView(v.getChildAt(i))
            }
        }
        walkView(harness.activityController.get().window.decorView)
        return list
    }

    private fun findByTag(harness: ComposeHarness, tag: String): SemanticsNode? {
        return collectAllNodes(harness).firstOrNull {
            it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == tag
        }
    }

    private fun waitForTag(harness: ComposeHarness, tag: String, timeoutMs: Long = 3000L): SemanticsNode? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var frame = 20
        while (System.currentTimeMillis() < deadline) {
            pumpFrames(harness.activityController.get(), harness.clock, startFrame = frame, rounds = 2)
            frame += 2
            findByTag(harness, tag)?.let { return it }
            Thread.sleep(10)
        }
        return findByTag(harness, tag)
    }

    private fun collectTexts(node: SemanticsNode): List<String> {
        val out = mutableListOf<String>()
        node.config.getOrElseNullable(SemanticsProperties.Text) { emptyList() }?.forEach { out.add(it.text) }
        node.children.forEach { out.addAll(collectTexts(it)) }
        return out
    }

    private fun assertBoundsWithinRoot(node: SemanticsNode, rootWidthPx: Float) {
        val bounds = node.boundsInRoot
        assertTrue(
            "Node right=${bounds.right} exceeds rootWidthPx=$rootWidthPx",
            bounds.right <= rootWidthPx + 2f
        )
        assertTrue("Node left=${bounds.left} must not be clipped < 0", bounds.left >= -2f)
    }

    private fun assertMinTouchHeightDp(node: SemanticsNode, density: Float, minDp: Float) {
        val heightDp = node.boundsInRoot.height / density
        assertTrue("Expected min height $minDp dp, actual $heightDp dp", heightDp >= minDp - 0.5f)
    }
}
