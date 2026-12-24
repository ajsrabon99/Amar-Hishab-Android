package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.NotificationRepository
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
import com.ajyra.amarhishab.presentation.components.AmarBottomNavigationBar
import com.ajyra.amarhishab.presentation.components.HeroBalanceCard
import com.ajyra.amarhishab.presentation.components.WorkspaceSwitcher
import com.ajyra.amarhishab.presentation.navigation.Screen
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.SavingsGoalsScreen
import com.ajyra.amarhishab.presentation.screens.SettingsScreen
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SavingsGoalsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.DarkAmarColors
import com.ajyra.amarhishab.ui.theme.LightAmarColors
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
@Config(sdk = [36], qualifiers = "w412dp-h2400dp")
class EnterpriseDesignUiTest {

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
        var seq = 1730000000000L
        periodRepo = AccountingPeriodRepository(db, { "2026-10" }, { "2026-10-15" }, { ++seq })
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
    fun `theme provides LightAmarColors and DarkAmarColors tokens accurately`() {
        var observedLightDarkFlag: Boolean? = null
        var observedLightCanvas: Long? = null
        var observedDarkFlag: Boolean? = null
        var observedDarkCanvas: Long? = null

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    observedLightDarkFlag = AmarTheme.colors.isDark
                    observedLightCanvas = AmarTheme.colors.surfaceCanvas.value.toLong()
                    Text("Light", modifier = Modifier.testTag("theme_probe_light"))
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 1, rounds = 6)

            activity.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    observedDarkFlag = AmarTheme.colors.isDark
                    observedDarkCanvas = AmarTheme.colors.surfaceCanvas.value.toLong()
                    Text("Dark", modifier = Modifier.testTag("theme_probe_dark"))
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 8, rounds = 6)
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }

        assertEquals(false, observedLightDarkFlag)
        assertEquals(LightAmarColors.surfaceCanvas.value.toLong(), observedLightCanvas)
        assertEquals(true, observedDarkFlag)
        assertEquals(DarkAmarColors.surfaceCanvas.value.toLong(), observedDarkCanvas)
    }

    @Test
    fun `workspace switcher renders EN and BN labels and switches directly without modal dropdown`() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }

        var selectedWorkspace by mutableStateOf(Workspace.PERSONAL)
        var isBengali by mutableStateOf(false)

        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    WorkspaceSwitcher(
                        activeWorkspace = selectedWorkspace,
                        isBengali = isBengali,
                        onSelectWorkspace = { selectedWorkspace = it }
                    )
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 1, rounds = 10)

            val personalNode = findNodeByTag(activity.get(), "workspace_switch_personal")!!
            val businessNode = findNodeByTag(activity.get(), "workspace_switch_business")!!
            assertTrue(personalNode.config.getOrElseNullable(SemanticsProperties.Selected) { false } == true)
            assertFalse(businessNode.config.getOrElseNullable(SemanticsProperties.Selected) { true } == true)
            assertTrue(collectTexts(personalNode).contains("Personal"))
            assertTrue(collectTexts(businessNode).contains("Business"))

            // Direct click switches to Business
            businessNode.config[SemanticsActions.OnClick].action?.invoke()
            isBengali = true
            pumpFrames(activity.get(), frameClock, startFrame = 12, rounds = 10)

            assertEquals(Workspace.BUSINESS, selectedWorkspace)
            val personalBn = findNodeByTag(activity.get(), "workspace_switch_personal")!!
            val businessBn = findNodeByTag(activity.get(), "workspace_switch_business")!!
            assertTrue(businessBn.config.getOrElseNullable(SemanticsProperties.Selected) { false } == true)
            assertTrue(collectTexts(personalBn).contains("ব্যক্তিগত"))
            assertTrue(collectTexts(businessBn).contains("ব্যবসায়িক"))
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }
    }

    @Test
    fun `home screen exposes direct workspace switcher, preserved midnight balance card, and dark mode parity`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 4500.0,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-10",
            description = "Monthly Salary",
            workspace = "PERSONAL"
        )
        val dashboardVm = DashboardViewModel(financeRepo, sessionManager)

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }

        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    Column {
                        HomeScreen(
                            dashboardViewModel = dashboardVm,
                            isBengali = false,
                            onNavigateToAddTransaction = {},
                            onNavigateToTransfer = {},
                            onNavigateToTransactions = {},
                            onNavigateToAccounts = {},
                            onNavigateToDebtDashboard = {}
                        )
                    }
                }
            }

            assertNotNull(waitForNodeByTag(activity.get(), frameClock, startFrame = 1, tag = "workspace_segmented_switcher"))
            assertNotNull(findNodeByTag(activity.get(), "home_workspace_switch_personal"))
            assertNotNull(findNodeByTag(activity.get(), "home_workspace_switch_business"))
            assertNotNull(findNodeByTag(activity.get(), "hero_balance_card"))
            assertNotNull(findNodeByTag(activity.get(), "toggle_hide_balance_button"))
            assertNotNull(findNodeByTag(activity.get(), "hero_income_btn"))
            assertNotNull(findNodeByTag(activity.get(), "hero_expense_btn"))
            assertNotNull(findNodeByTag(activity.get(), "hero_transfer_btn"))

            // Direct workspace switch from HomeScreen updates EncryptedSessionManager immediately
            findNodeByTag(activity.get(), "home_workspace_switch_business")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(activity.get(), frameClock, startFrame = 30, rounds = 10)
            assertEquals(Workspace.BUSINESS, sessionManager.getSavedWorkspace())
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }
    }

    @Test
    fun `bottom navigation bar, preserved hero balance card, settings and savings goals compose in light and dark`() = runBlocking {
        val notifRepo = NotificationRepository(context)
        val settingsVm = SettingsViewModel(sessionManager, notifRepo)
        val goalsVm = SavingsGoalsViewModel(financeRepo)

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }

        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    Column {
                        HeroBalanceCard(
                            totalBalance = 12500.0,
                            totalIncome = 15000.0,
                            totalExpense = 2500.0,
                            isBengali = false,
                            onIncomeClick = {},
                            onExpenseClick = {},
                            onTransferClick = {},
                            isBalanceHidden = false,
                            onToggleHideBalance = {}
                        )
                        AmarBottomNavigationBar(
                            items = listOf(
                                Screen.Home,
                                Screen.Transactions,
                                Screen.Add,
                                Screen.Reports,
                                Screen.Account
                            ),
                            currentRoute = Screen.Home.route,
                            isBengali = false,
                            onItemSelected = {},
                            onAddClick = {}
                        )
                    }
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 1, rounds = 12)
            assertNotNull(findNodeByTag(activity.get(), "hero_balance_card"))
            assertNotNull(findNodeByTag(activity.get(), "bottom_navigation_bar"))
            assertNotNull(findNodeByTag(activity.get(), "nav_item_home"))
            assertNotNull(findNodeByTag(activity.get(), "nav_item_add_menu"))
            assertNotNull(findNodeByTag(activity.get(), "nav_item_account"))

            // SettingsScreen in dark mode
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    SettingsScreen(
                        viewModel = settingsVm,
                        isBengali = false,
                        onNavigateBack = {}
                    )
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 14, rounds = 12)
            assertNotNull(findNodeByTag(activity.get(), "settings_screen_scroll"))
            assertNotNull(findNodeByTag(activity.get(), "settings_back_button"))

            // SavingsGoalsScreen in dark mode
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    SavingsGoalsScreen(
                        viewModel = goalsVm,
                        isBengali = false,
                        onNavigateBack = {}
                    )
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 28, rounds = 12)
            assertNotNull(findNodeByTag(activity.get(), "create_goal_fab"))
            assertNotNull(findNodeByTag(activity.get(), "savings_goals_back_btn"))
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun pumpFrames(
        activity: Activity,
        clock: BroadcastFrameClock,
        startFrame: Int,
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

    private fun findNodeByTag(activity: Activity, tag: String): SemanticsNode? {
        return findAllNodes(activity).firstOrNull {
            it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == tag
        }
    }

    private fun waitForNodeByTag(
        activity: Activity,
        clock: BroadcastFrameClock,
        startFrame: Int,
        tag: String,
        timeoutMs: Long = 3000L
    ): SemanticsNode? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var frame = startFrame
        while (System.currentTimeMillis() < deadline) {
            pumpFrames(activity, clock, startFrame = frame, rounds = 2)
            frame += 2
            findNodeByTag(activity, tag)?.let { return it }
            Thread.sleep(15)
        }
        return findNodeByTag(activity, tag)
    }

    private fun collectTexts(node: SemanticsNode): List<String> {
        val out = mutableListOf<String>()
        node.config.getOrElseNullable(SemanticsProperties.Text) { emptyList() }
            ?.forEach { out.add(it.text) }
        node.children.forEach { out.addAll(collectTexts(it)) }
        return out
    }
}
