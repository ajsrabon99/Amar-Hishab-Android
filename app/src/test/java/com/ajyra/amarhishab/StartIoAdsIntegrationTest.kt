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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.room.Room
import com.ajyra.amarhishab.ads.SafeBannerWebViewClient
import com.ajyra.amarhishab.ads.StartIoAdsManager
import com.ajyra.amarhishab.ads.StartIoBannerViewHandle
import com.ajyra.amarhishab.ads.StartIoGateway
import com.ajyra.amarhishab.ads.TeardownWebViewClient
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
import com.ajyra.amarhishab.presentation.components.StartIoBanner
import com.ajyra.amarhishab.presentation.screens.AddTransactionScreen
import com.ajyra.amarhishab.presentation.screens.AppLockScreen
import com.ajyra.amarhishab.presentation.screens.EditTransactionScreen
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.ImportDataScreen
import com.ajyra.amarhishab.presentation.screens.ProfileScreen
import com.ajyra.amarhishab.presentation.screens.ReportsScreen
import com.ajyra.amarhishab.presentation.screens.SavingsGoalsScreen
import com.ajyra.amarhishab.presentation.screens.SettingsScreen
import com.ajyra.amarhishab.presentation.screens.StatementScreen
import com.ajyra.amarhishab.presentation.screens.TransactionsScreen
import com.ajyra.amarhishab.presentation.screens.TransferScreen
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ProfileViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SavingsGoalsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransferViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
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
class StartIoAdsIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository

    private class FakeStartIoGateway : StartIoGateway {
        var initCalls = 0
        var lastAppId: String? = null
        var lastDebugFlag: Boolean? = null

        var bannerCreateCalls = 0
        var bannerLoadCalls = 0
        var bannerPauseCalls = 0
        var bannerResumeCalls = 0
        var bannerCloseCalls = 0
        var bannerReceiveCallbacks = 0
        var bannerImpressionCallbacks = 0
        var bannerClickCallbacks = 0
        var failBannerOnLoad = false
        var lastImpressionTrigger: (() -> Unit)? = null
        var lastClickTrigger: (() -> Unit)? = null

        var deferInitCallback = false
        var pendingInitComplete: (() -> Unit)? = null

        override fun initializeSdk(
            context: Context,
            appId: String,
            isDebugBuild: Boolean,
            onComplete: () -> Unit
        ) {
            initCalls++
            lastAppId = appId
            lastDebugFlag = isDebugBuild
            if (deferInitCallback) {
                pendingInitComplete = onComplete
            } else {
                onComplete()
            }
        }

        override fun createBanner(
            context: Context,
            onReceive: () -> Unit,
            onFail: () -> Unit,
            onImpression: () -> Unit,
            onClick: () -> Unit
        ): StartIoBannerViewHandle {
            bannerCreateCalls++
            lastImpressionTrigger = {
                bannerImpressionCallbacks++
                onImpression()
            }
            lastClickTrigger = {
                bannerClickCallbacks++
                onClick()
            }
            val view = View(context)
            return object : StartIoBannerViewHandle {
                override val view: View get() = view
                override fun load() {
                    bannerLoadCalls++
                    if (failBannerOnLoad) {
                        onFail()
                    } else {
                        bannerReceiveCallbacks++
                        onReceive()
                    }
                }
                override fun pause() { bannerPauseCalls++ }
                override fun resume() { bannerResumeCalls++ }
                override fun close() { bannerCloseCalls++ }
            }
        }
    }

    private lateinit var fakeGateway: FakeStartIoGateway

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
        StartIoAdsManager.resetForTesting(resetInitialized = true)
        fakeGateway = FakeStartIoGateway()
        StartIoAdsManager.setGatewayForTesting(fakeGateway)
        setNetworkOnline(true)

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
        StartIoAdsManager.resetForTesting(resetInitialized = true)
        db.close()
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val caps = ShadowNetworkCapabilities.newInstance()
        if (online) {
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    private fun pumpUi(rounds: Int = 45) {
        repeat(rounds) {
            Snapshot.sendApplyNotifications()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
        Snapshot.sendApplyNotifications()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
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

    private fun collectTestTags(activity: Activity): Set<String> {
        val tags = mutableSetOf<String>()
        fun traverseView(view: View) {
            if (view is ViewRootForTest) {
                fun traverseNode(node: SemanticsNode) {
                    val tag = node.config.getOrElseNullable(SemanticsProperties.TestTag) { null }
                    if (tag != null) tags.add(tag)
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
        traverseView(activity.window.decorView)
        return tags
    }

    @Test
    fun `sdk initializes once with app id 211226167 and sets explicit debug vs release test mode`() {
        StartIoAdsManager.initialize(context, isDebugBuild = false)
        StartIoAdsManager.initialize(context, isDebugBuild = true)

        assertEquals(1, fakeGateway.initCalls)
        assertEquals("211226167", fakeGateway.lastAppId)
        assertEquals(false, fakeGateway.lastDebugFlag)
        assertFalse(StartIoAdsManager.isTestModeEnabled())
        assertTrue(StartIoAdsManager.isInitialized())
        assertTrue(StartIoAdsManager.isSdkCallbackCompleted())

        // Reset and verify debug flag propagation
        StartIoAdsManager.resetForTesting(resetInitialized = true)
        fakeGateway = FakeStartIoGateway()
        StartIoAdsManager.setGatewayForTesting(fakeGateway)
        StartIoAdsManager.initialize(context, isDebugBuild = true)
        assertEquals(1, fakeGateway.initCalls)
        assertEquals(true, fakeGateway.lastDebugFlag)
        assertTrue(StartIoAdsManager.isTestModeEnabled())

        val app = RuntimeEnvironment.getApplication()
        assertTrue(app is AmarHishabApplication)
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun `banner renders on approved screens when online and collapses offline or on load failure`(): Unit = runBlocking {
        StartIoAdsManager.initialize(context, isDebugBuild = false)
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.createSavingsGoal(
            name = "Emergency Fund",
            targetAmount = 5000.0,
            targetDate = "2026-12-31",
            workspace = "PERSONAL"
        )

        val dashboardVm = DashboardViewModel(financeRepo, sessionManager)
        awaitState(dashboardVm.isInitialLoading) { !it }
        val txVm = TransactionsViewModel(financeRepo)
        val reportsVm = ReportsViewModel(financeRepo)
        val goalsVm = SavingsGoalsViewModel(financeRepo)
        awaitState(goalsVm.goals) { it.isNotEmpty() }
        val profileVm = ProfileViewModel(financeRepo, sessionManager)

        fun runWithComposeFrames(
            screenContent: @androidx.compose.runtime.Composable () -> Unit,
            assertions: (ComponentActivity) -> Unit
        ) {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val frameClock = BroadcastFrameClock()
            val recomposeContext = Dispatchers.Main.immediate + frameClock
            val recomposer = Recomposer(recomposeContext)
            val recomposeJob = CoroutineScope(recomposeContext).launch {
                recomposer.runRecomposeAndApplyChanges()
            }
            fun triggerComposeLayout(view: View) {
                if (view is ViewRootForTest) {
                    view.measureAndLayoutForTest()
                }
                if (view is ViewGroup) {
                    for (idx in 0 until view.childCount) {
                        triggerComposeLayout(view.getChildAt(idx))
                    }
                }
            }
            try {
                c.get().window.decorView.compositionContext = recomposer
                c.get().setContent {
                    AmarHishabTheme { screenContent() }
                }
                repeat(35) { i ->
                    Snapshot.sendApplyNotifications()
                    frameClock.sendFrame((i + 1) * 16_000_000L)
                    triggerComposeLayout(c.get().window.decorView)
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                }
                Snapshot.sendApplyNotifications()
                frameClock.sendFrame(36 * 16_000_000L)
                triggerComposeLayout(c.get().window.decorView)
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                assertions(c.get())
            } finally {
                recomposer.cancel()
                recomposeJob.cancel()
                c.destroy()
            }
        }

        // 1. HomeScreen
        runWithComposeFrames(
            screenContent = {
                HomeScreen(
                    dashboardViewModel = dashboardVm,
                    isBengali = false,
                    onNavigateToAddTransaction = {},
                    onNavigateToTransfer = {},
                    onNavigateToTransactions = {}
                )
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_home"))
        }
        assertEquals(1, fakeGateway.bannerLoadCalls)

        // 2. TransactionsScreen
        runWithComposeFrames(
            screenContent = {
                TransactionsScreen(
                    transactionsViewModel = txVm,
                    isBengali = false,
                    onNavigateToAddTransaction = {},
                    onNavigateToEditTransaction = {}
                )
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_transactions"))
        }
        assertEquals(2, fakeGateway.bannerLoadCalls)

        // 3. ReportsScreen
        runWithComposeFrames(
            screenContent = {
                ReportsScreen(reportsViewModel = reportsVm, isBengali = false)
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_reports"))
        }
        assertEquals(3, fakeGateway.bannerLoadCalls)

        // 4. SavingsGoalsScreen
        runWithComposeFrames(
            screenContent = {
                SavingsGoalsScreen(viewModel = goalsVm, isBengali = false, onNavigateBack = {})
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_savings_goals"))
        }
        assertEquals(4, fakeGateway.bannerLoadCalls)

        // 5. ProfileScreen
        runWithComposeFrames(
            screenContent = {
                ProfileScreen(profileViewModel = profileVm, isBengali = false, onNavigateToSettings = {})
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_profile"))
        }
        assertEquals(5, fakeGateway.bannerLoadCalls)

        // 6. ImportDataScreen
        runWithComposeFrames(
            screenContent = {
                ImportDataScreen(isBengali = false, onNavigateBack = {})
            }
        ) { activity ->
            assertTrue(collectTestTags(activity).contains("startio_banner_import_data"))
        }
        assertEquals(6, fakeGateway.bannerLoadCalls)

        // Offline collapse: zero banner creation/loads and no banner tag rendered
        setNetworkOnline(false)
        runWithComposeFrames(
            screenContent = {
                TransactionsScreen(
                    transactionsViewModel = txVm,
                    isBengali = false,
                    onNavigateToAddTransaction = {},
                    onNavigateToEditTransaction = {}
                )
            }
        ) { activity ->
            assertFalse(collectTestTags(activity).contains("startio_banner_transactions"))
        }
        assertEquals(6, fakeGateway.bannerLoadCalls)

        // Load failure collapse
        setNetworkOnline(true)
        fakeGateway.failBannerOnLoad = true
        run {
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
                        TransactionsScreen(
                            transactionsViewModel = txVm,
                            isBengali = false,
                            onNavigateToAddTransaction = {},
                            onNavigateToEditTransaction = {}
                        )
                    }
                }
                repeat(25) { i ->
                    Snapshot.sendApplyNotifications()
                    frameClock.sendFrame((i + 1) * 16_000_000L)
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                }
                assertEquals(7, fakeGateway.bannerLoadCalls)
                assertFalse(collectTestTags(c.get()).contains("startio_banner_transactions"))
            } finally {
                recomposer.cancel()
                recomposeJob.cancel()
                c.destroy()
            }
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun `banner defers mount until dwell completes unclipped and pauses when hidden`() {
        StartIoAdsManager.initialize(context, isDebugBuild = false)

        // 1. Clipped vertically below 50dp -> zero creates/loads
        run {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                c.get().setContent {
                    AmarHishabTheme {
                        Box(
                            modifier = Modifier
                                .width(360.dp)
                                .height(32.dp)
                                .clipToBounds()
                        ) {
                            StartIoBanner()
                        }
                    }
                }
                pumpUi()
                assertEquals(0, fakeGateway.bannerCreateCalls)
                assertEquals(0, fakeGateway.bannerLoadCalls)
            } finally {
                c.destroy()
            }
        }

        // 2. Positioned offscreen below ancestor bounds -> zero creates/loads
        run {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                c.get().setContent {
                    AmarHishabTheme {
                        Box(
                            modifier = Modifier
                                .width(360.dp)
                                .height(200.dp)
                                .clipToBounds()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(220.dp))
                                StartIoBanner()
                            }
                        }
                    }
                }
                pumpUi()
                assertEquals(0, fakeGateway.bannerCreateCalls)
                assertEquals(0, fakeGateway.bannerLoadCalls)
            } finally {
                c.destroy()
            }
        }

        // 2b. Clipped horizontally below 320dp -> zero creates/loads
        run {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                c.get().setContent {
                    AmarHishabTheme {
                        Box(
                            modifier = Modifier
                                .width(288.dp)
                                .height(80.dp)
                                .clipToBounds()
                        ) {
                            StartIoBanner()
                        }
                    }
                }
                pumpUi()
                assertEquals(0, fakeGateway.bannerCreateCalls)
                assertEquals(0, fakeGateway.bannerLoadCalls)
            } finally {
                c.destroy()
            }
        }

        // 2c. Destroyed before 250ms dwell completes -> cancels dwell, zero loads
        run {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                c.get().setContent {
                    AmarHishabTheme {
                        Box(
                            modifier = Modifier
                                .width(360.dp)
                                .height(80.dp)
                        ) {
                            StartIoBanner()
                        }
                    }
                }
                pumpUi(rounds = 5)
                c.destroy()
                pumpUi(rounds = 25)
                assertEquals(0, fakeGateway.bannerCreateCalls)
                assertEquals(0, fakeGateway.bannerLoadCalls)
            } finally {
                if (c.get().lifecycle.currentState != androidx.lifecycle.Lifecycle.State.DESTROYED) {
                    c.destroy()
                }
            }
        }

        // 3. Visible unclipped 320x50 container mounts & loads once, fires callbacks, pauses offscreen, resumes onscreen
        run {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val frameClock = BroadcastFrameClock()
            val recomposeContext = Dispatchers.Main.immediate + frameClock
            val recomposer = Recomposer(recomposeContext)
            val recomposeJob = CoroutineScope(recomposeContext).launch {
                recomposer.runRecomposeAndApplyChanges()
            }
            val pushOffscreen = mutableStateOf(false)
            try {
                c.get().window.decorView.compositionContext = recomposer
                c.get().setContent {
                    AmarHishabTheme {
                        Box(
                            modifier = Modifier
                                .width(360.dp)
                                .height(100.dp)
                                .clipToBounds()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(if (pushOffscreen.value) 150.dp else 0.dp))
                                StartIoBanner()
                            }
                        }
                    }
                }
                fun pumpFrames(startIdx: Int) {
                    fun triggerComposeLayout(view: View) {
                        if (view is ViewRootForTest) {
                            view.measureAndLayoutForTest()
                        }
                        if (view is ViewGroup) {
                            for (idx in 0 until view.childCount) {
                                triggerComposeLayout(view.getChildAt(idx))
                            }
                        }
                    }
                    repeat(25) { i ->
                        Snapshot.sendApplyNotifications()
                        frameClock.sendFrame((startIdx + i) * 16_000_000L)
                        triggerComposeLayout(c.get().window.decorView)
                        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                    }
                }
                pumpFrames(1)
                assertEquals(1, fakeGateway.bannerCreateCalls)
                assertEquals(1, fakeGateway.bannerLoadCalls)
                assertEquals(1, fakeGateway.bannerReceiveCallbacks)
                assertEquals(0, fakeGateway.bannerPauseCalls)

                fakeGateway.lastImpressionTrigger?.invoke()
                fakeGateway.lastClickTrigger?.invoke()
                assertEquals(1, fakeGateway.bannerImpressionCallbacks)
                assertEquals(1, fakeGateway.bannerClickCallbacks)

                // Scroll offscreen -> pauses banner
                pushOffscreen.value = true
                pumpFrames(30)
                assertEquals(1, fakeGateway.bannerLoadCalls)
                assertEquals(1, fakeGateway.bannerPauseCalls)

                // Scroll back onscreen -> resumes without duplicate load
                pushOffscreen.value = false
                pumpFrames(60)
                assertEquals(1, fakeGateway.bannerLoadCalls)
                assertEquals(1, fakeGateway.bannerResumeCalls)

                // Activity lifecycle pause/resume
                c.pause()
                assertEquals(2, fakeGateway.bannerPauseCalls)
                c.resume()
                assertEquals(2, fakeGateway.bannerResumeCalls)
            } finally {
                recomposer.cancel()
                recomposeJob.cancel()
                c.destroy()
            }
        }
    }

    @Test
    fun `banner never renders on excluded screens and gateway enforces banner only monetization`(): Unit = runBlocking {
        StartIoAdsManager.initialize(context, isDebugBuild = false)
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 200.0,
            category = "food",
            accountCode = AccountType.CASH.code,
            date = "2026-10-12",
            description = "Lunch",
            workspace = "PERSONAL"
        )
        val savedTxId = db.transactionDao().getAllTransactionsList().first().id

        val addVm = AddTransactionViewModel(financeRepo)
        val transferVm = TransferViewModel(financeRepo)
        val txVm = TransactionsViewModel(financeRepo)
        val settingsVm = SettingsViewModel(sessionManager, NotificationRepository.getInstance(context))

        fun assertExcludedScreenHasNoBanner(screenContent: @androidx.compose.runtime.Composable () -> Unit) {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                c.get().setContent { AmarHishabTheme { screenContent() } }
                pumpUi()
                val tags = collectTestTags(c.get())
                assertTrue(tags.none { it.startsWith("startio_banner_") })
            } finally {
                c.destroy()
            }
        }

        assertExcludedScreenHasNoBanner { AddTransactionScreen(viewModel = addVm, isBengali = false, onNavigateBack = {}) }
        assertExcludedScreenHasNoBanner { EditTransactionScreen(transactionId = savedTxId, viewModel = addVm, isBengali = false, onNavigateBack = {}) }
        assertExcludedScreenHasNoBanner { TransferScreen(viewModel = transferVm, isBengali = false, onNavigateBack = {}) }
        assertExcludedScreenHasNoBanner { StatementScreen(transactionsViewModel = txVm, isBengali = false, onNavigateBack = {}) }
        assertExcludedScreenHasNoBanner { SettingsScreen(viewModel = settingsVm, isBengali = false, onNavigateBack = {}) }
        assertExcludedScreenHasNoBanner { AppLockScreen(isBengali = false, onUnlockClick = {}) }
        assertEquals(0, fakeGateway.bannerCreateCalls)
        assertEquals(0, fakeGateway.bannerLoadCalls)

        // Gateway interface must expose only banner + init methods (no interstitial methods)
        val gatewayMethods = StartIoGateway::class.java.methods.map { it.name }
        assertFalse(gatewayMethods.any { it.contains("Interstitial", ignoreCase = true) })
    }

    @Test
    fun `safe banner webview client delegates callbacks and handles renderer process termination unconditionally`() {
        var delegatePageFinished = 0
        val delegate = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                delegatePageFinished++
            }

            override fun onRenderProcessGone(
                view: android.webkit.WebView?,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean = false
        }

        var crashCallbacks = 0
        val wrapper = SafeBannerWebViewClient(delegate) {
            crashCallbacks++
        }

        assertTrue(wrapper.onRenderProcessGone(null, null))
        assertEquals(1, crashCallbacks)

        wrapper.onPageFinished(null, "https://example.com")
        assertEquals(1, delegatePageFinished)

        assertTrue(TeardownWebViewClient.onRenderProcessGone(null, null))
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun `banner waits for async sdk init callback even after visible layout and loads once callback completes`() {
        fakeGateway.deferInitCallback = true
        StartIoAdsManager.initialize(context, isDebugBuild = false)
        assertTrue(StartIoAdsManager.isInitialized())
        assertFalse(StartIoAdsManager.isSdkCallbackCompleted())
        assertFalse(StartIoAdsManager.isTestModeEnabled())
        assertEquals("AmarHishab-StartIO", StartIoAdsManager.LOG_TAG)

        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposeContext = Dispatchers.Main.immediate + frameClock
        val recomposer = Recomposer(recomposeContext)
        val recomposeJob = CoroutineScope(recomposeContext).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        fun pumpFrames(startIdx: Int, count: Int = 25) {
            fun triggerComposeLayout(view: View) {
                if (view is ViewRootForTest) {
                    view.measureAndLayoutForTest()
                }
                if (view is ViewGroup) {
                    for (idx in 0 until view.childCount) {
                        triggerComposeLayout(view.getChildAt(idx))
                    }
                }
            }
            repeat(count) { i ->
                Snapshot.sendApplyNotifications()
                frameClock.sendFrame((startIdx + i) * 16_000_000L)
                triggerComposeLayout(c.get().window.decorView)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            }
        }

        try {
            c.get().window.decorView.compositionContext = recomposer
            c.get().setContent {
                AmarHishabTheme {
                    Box(modifier = Modifier.width(360.dp).height(80.dp)) {
                        StartIoBanner(modifier = Modifier.testTag("startio_banner_async_test"))
                    }
                }
            }
            // Wait 320ms (< 1500ms fallback) while SDK callback is still pending: banner should not load prematurely.
            pumpFrames(1, count = 20)
            assertEquals(0, fakeGateway.bannerCreateCalls)
            assertEquals(0, fakeGateway.bannerLoadCalls)

            // Complete SDK initialization callback -> banner must schedule dwell and load once cleanly.
            fakeGateway.pendingInitComplete?.invoke()
            assertTrue(StartIoAdsManager.isSdkCallbackCompleted())
            pumpFrames(30, count = 30)
            assertEquals(1, fakeGateway.bannerCreateCalls)
            assertEquals(1, fakeGateway.bannerLoadCalls)
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }

    @Test
    fun `failure classification distinguishes no-fill, network, render, and sdk errors cleanly`() {
        assertEquals(
            com.ajyra.amarhishab.ads.StartIoFailureCategory.NO_FILL,
            StartIoAdsManager.classifyFailureReason("Empty response: NO FILL (204)")
        )
        assertEquals(
            com.ajyra.amarhishab.ads.StartIoFailureCategory.NETWORK_ERROR,
            StartIoAdsManager.classifyFailureReason("Unable to resolve host: timeout")
        )
        assertEquals(
            com.ajyra.amarhishab.ads.StartIoFailureCategory.RENDER_ERROR,
            StartIoAdsManager.classifyFailureReason("Banner cannot be displayed (not enough room)")
        )
        assertEquals(
            com.ajyra.amarhishab.ads.StartIoFailureCategory.SDK_ERROR,
            StartIoAdsManager.classifyFailureReason("App not approved for live inventory")
        )
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun `banner waits for attached non-zero layout dimensions before calling load`() {
        StartIoAdsManager.initialize(context, isDebugBuild = false)
        var capturedLoadWidth = -1
        var capturedLoadHeight = -1
        var capturedAttached = false

        val measuringGateway = object : StartIoGateway {
            override fun initializeSdk(
                context: Context,
                appId: String,
                isDebugBuild: Boolean,
                onComplete: () -> Unit
            ) = onComplete()

            override fun createBanner(
                context: Context,
                onReceive: () -> Unit,
                onFail: () -> Unit,
                onImpression: () -> Unit,
                onClick: () -> Unit
            ): StartIoBannerViewHandle {
                val view = View(context)
                return object : StartIoBannerViewHandle {
                    override val view: View get() = view
                    override fun load() {
                        capturedLoadWidth = view.width
                        capturedLoadHeight = view.height
                        capturedAttached = view.isAttachedToWindow
                        onReceive()
                    }
                    override fun pause() {}
                    override fun resume() {}
                    override fun close() {}
                }
            }
        }
        StartIoAdsManager.setGatewayForTesting(measuringGateway)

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
                    Box(modifier = Modifier.width(360.dp).height(80.dp)) {
                        StartIoBanner(modifier = Modifier.testTag("startio_banner_layout_guard"))
                    }
                }
            }
            repeat(25) { i ->
                Snapshot.sendApplyNotifications()
                frameClock.sendFrame((i + 1) * 16_000_000L)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            }
            assertTrue("Banner should attach before load()", capturedAttached)
            assertTrue("Banner width should be >= 320px at load(), was $capturedLoadWidth", capturedLoadWidth >= 320)
            assertTrue("Banner height should be >= 50px at load(), was $capturedLoadHeight", capturedLoadHeight >= 50)
        } finally {
            recomposer.cancel()
            recomposeJob.cancel()
            c.destroy()
        }
    }
}
