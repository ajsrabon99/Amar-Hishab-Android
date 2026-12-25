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
import com.ajyra.amarhishab.data.repository.DeleteAccountOutcome
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountCategoryType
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
import com.ajyra.amarhishab.presentation.screens.AddEditAccountScreen
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.AccountOperationState
import com.ajyra.amarhishab.presentation.viewmodel.ProfileViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2800dp")
class MultipleAccountsAndNavUnitTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var accountRepo: FinancialAccountRepository
    private lateinit var debtRepo: DebtRepository
    private lateinit var financeRepo: FinanceRepository
    private lateinit var accountVm: AccountManagementViewModel

    private class FakeGateway : AdMobGateway {
        var bannerCalls = 0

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
            bannerCalls++
            return object : AdMobBannerHandle {
                override val view: View = View(context)
                override fun load() { onLoaded() }
                override fun pause() {}
                override fun resume() {}
                override fun destroy() {}
            }
        }
    }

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

    private lateinit var fakeGateway: FakeGateway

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
        accountVm = AccountManagementViewModel(accountRepo, debtRepo, financeRepo, sessionManager)

        fakeGateway = FakeGateway()
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        AdMobAdsManager.setGatewayForTesting(fakeGateway)
        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        setNetworkOnline(true)
        AdMobAdsManager.initializeIfAllowed(context, canRequestAds = true, isDebugBuild = true)
    }

    @After
    fun tearDown() {
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        db.close()
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        if (online) {
            val caps = ShadowNetworkCapabilities.newInstance()
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
        } else {
            shadowCm.setNetworkCapabilities(cm.activeNetwork, null)
        }
    }

    @Test
    fun `multiple accounts at same bank, workspace isolation, and masked digits security rules work accurately`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        periodRepo.ensureActivePeriod("BUSINESS")

        val bracSavings = accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "BRAC Bank Savings",
            categoryType = AccountCategoryType.BANK,
            providerName = "BRAC Bank",
            nickname = "Salary",
            lastDigits = "4821",
            openingBalance = 25000.0
        ) as NetworkResult.Success

        val bracCurrent = accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "BRAC Bank Current",
            categoryType = AccountCategoryType.BANK,
            providerName = "BRAC Bank",
            nickname = "Family",
            lastDigits = "9104",
            openingBalance = 5000.0
        ) as NetworkResult.Success

        // Security validation rejects PINs, passwords, and full bank account numbers (>=5 digits)
        assertTrue(
            accountRepo.createAccount(
                workspace = "PERSONAL",
                name = "Unsafe Bank",
                categoryType = AccountCategoryType.BANK,
                providerName = "City Bank",
                lastDigits = "1234567890"
            ) is NetworkResult.Error
        )
        assertTrue(
            accountRepo.createAccount(
                workspace = "PERSONAL",
                name = "Pin Account",
                categoryType = AccountCategoryType.MOBILE_BANKING,
                providerName = "bKash",
                lastDigits = "pin44"
            ) is NetworkResult.Error
        )

        // Personal accounts remain completely isolated from Business workspace
        val personalAccounts = accountRepo.getWorkspaceAccountsList("PERSONAL")
        val businessAccounts = accountRepo.getWorkspaceAccountsList("BUSINESS")
        assertTrue(personalAccounts.any { it.id == bracSavings.data.id })
        assertTrue(personalAccounts.any { it.id == bracCurrent.data.id })
        assertFalse(businessAccounts.any { it.id == bracSavings.data.id })

        // Opening balances NEVER inflate Earned Income or Period Available Balance
        val summaryBeforeTransfer = financeRepo.getFinancialSummary().first()
        assertEquals(0L, MoneyMath.toPoisha(summaryBeforeTransfer.totalIncome))
        assertEquals(0L, MoneyMath.toPoisha(summaryBeforeTransfer.totalBalance))
        assertEquals(3000000L, MoneyMath.toPoisha(summaryBeforeTransfer.actualWalletTotal))

        // Transferring 4000 BDT from BRAC Savings -> BRAC Current updates only those two account balances
        financeRepo.transferMoney(
            fromAccount = bracSavings.data.id,
            toAccount = bracCurrent.data.id,
            amount = 4000.0,
            date = "2026-12-05",
            description = "Internal bank rebalance"
        )
        val balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
        assertEquals(2100000L, balances.first { it.account.id == bracSavings.data.id }.balancePoisha)
        assertEquals(900000L, balances.first { it.account.id == bracCurrent.data.id }.balancePoisha)

        // Income/Expense still 0 after internal transfer
        val summaryAfterTransfer = financeRepo.getFinancialSummary().first()
        assertEquals(0L, MoneyMath.toPoisha(summaryAfterTransfer.totalIncome))
        assertEquals(0L, MoneyMath.toPoisha(summaryAfterTransfer.totalExpense))
    }

    @Test
    fun `dependency-checked permanent delete blocks used accounts and allows archive or unused deletion`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")

        val usedByTx = (accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "Rocket Wallet",
            categoryType = AccountCategoryType.MOBILE_BANKING,
            providerName = "Rocket"
        ) as NetworkResult.Success).data

        val usedByDebt = (accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "City Bank",
            categoryType = AccountCategoryType.BANK,
            providerName = "City Bank"
        ) as NetworkResult.Success).data

        val unusedZero = (accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "Temp Box",
            categoryType = AccountCategoryType.OTHER,
            providerName = "Other"
        ) as NetworkResult.Success).data

        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 250.0,
            category = "Food",
            accountCode = usedByTx.id,
            date = "2026-12-06"
        )

        debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.LENT,
            personName = "Rahim",
            amount = 500.0,
            accountId = usedByDebt.id,
            date = "2026-12-06"
        )

        // Permanent delete blocked when referenced by transaction or debt
        val txBlocked = (accountRepo.permanentlyDeleteAccountIfUnused(usedByTx.id) as NetworkResult.Success).data
        assertTrue(txBlocked is DeleteAccountOutcome.BlockedByDependencies)
        assertEquals(1, (txBlocked as DeleteAccountOutcome.BlockedByDependencies).summary.transactionCount)

        val debtBlocked = (accountRepo.permanentlyDeleteAccountIfUnused(usedByDebt.id) as NetworkResult.Success).data
        assertTrue(debtBlocked is DeleteAccountOutcome.BlockedByDependencies)
        assertEquals(1, (debtBlocked as DeleteAccountOutcome.BlockedByDependencies).summary.debtCount)

        // Archiving preserves account & hides it from active selector list
        assertTrue(accountRepo.setAccountArchived(usedByTx.id, true) is NetworkResult.Success)
        val activeIds = accountRepo.observeActiveAccounts("PERSONAL").first().map { it.id }
        assertFalse(activeIds.contains(usedByTx.id))
        assertTrue(accountRepo.getAccountById(usedByTx.id)!!.isArchived)

        // Account with zero dependencies & zero opening balance can be permanently deleted
        val unusedOutcome = (accountRepo.permanentlyDeleteAccountIfUnused(unusedZero.id) as NetworkResult.Success).data
        assertTrue(unusedOutcome is DeleteAccountOutcome.PermanentlyDeleted)
        assertEquals(null, accountRepo.getAccountById(unusedZero.id))
    }

    @Test
    fun `account creation edit archive and zero-dependency deletion execute cleanly with zero ads`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        assertEquals(0, fakeGateway.bannerCalls)

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate + frameClock)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        var navigatedBackCount = 0
        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    AddEditAccountScreen(
                        accountId = null,
                        viewModel = accountVm,
                        isBengali = false,
                        onNavigateBack = { navigatedBackCount++ }
                    )
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 1, rounds = 10)

            findNodeByTag(activity.get(), "save_account_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(activity.get(), frameClock, startFrame = 12, rounds = 8)
            assertNotNull(findNodeByTag(activity.get(), "account_form_error_banner"))

            findNodeByTag(activity.get(), "account_name_input")!!
                .config[SemanticsActions.SetText].action?.invoke(AnnotatedString("EBL Payroll"))
            pumpFrames(activity.get(), frameClock, startFrame = 22, rounds = 6)
            findNodeByTag(activity.get(), "save_account_button")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(activity.get(), frameClock, startFrame = 30, rounds = 14)

            assertEquals(1, navigatedBackCount)
            assertEquals(0, fakeGateway.bannerCalls)
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }

        val createdAcc = accountRepo.getWorkspaceAccountsList("PERSONAL").first { it.name == "EBL Payroll" }
        val editRes = accountVm.updateAccountSuspending(
            accountId = createdAcc.id,
            name = "EBL Payroll Primary",
            categoryType = AccountCategoryType.BANK,
            providerName = "Eastern Bank",
            nickname = "Salary",
            lastDigits = "1122",
            openingBalanceStr = "0"
        )
        assertTrue(editRes is AccountOperationState.Updated)

        val detailAct = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val detailClock = BroadcastFrameClock()
        val detailRecomposer = Recomposer(Dispatchers.Main.immediate + detailClock)
        val detailJob = CoroutineScope(Dispatchers.Main.immediate + detailClock).launch {
            detailRecomposer.runRecomposeAndApplyChanges()
        }
        var detailBackCount = 0
        try {
            detailAct.get().window.decorView.compositionContext = detailRecomposer
            detailAct.get().setContent {
                AmarHishabTheme(themeSetting = "dark") {
                    AccountDetailScreen(
                        accountId = createdAcc.id,
                        viewModel = accountVm,
                        isBengali = false,
                        onNavigateBack = { detailBackCount++ },
                        onNavigateToEditAccount = {},
                        onNavigateToTransfer = {}
                    )
                }
            }
            pumpFrames(detailAct.get(), detailClock, startFrame = 1, rounds = 14)

            findNodeByTag(detailAct.get(), "account_detail_archive_btn")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(detailAct.get(), detailClock, startFrame = 16, rounds = 8)
            findNodeByTag(detailAct.get(), "confirm_archive_toggle_btn")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(detailAct.get(), detailClock, startFrame = 25, rounds = 10)

            findNodeByTag(detailAct.get(), "account_detail_delete_btn")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            val confirmDeleteNode = waitForNodeByTag(detailAct.get(), detailClock, startFrame = 36, tag = "confirm_delete_account_yes_btn")
                ?: throw AssertionError("confirm_delete_account_yes_btn did not appear")
            confirmDeleteNode.config[SemanticsActions.OnClick].action?.invoke()

            val deletedDeadline = System.currentTimeMillis() + 3000L
            var frameIdx = 80
            while (System.currentTimeMillis() < deletedDeadline && detailBackCount < 1) {
                pumpFrames(detailAct.get(), detailClock, startFrame = frameIdx, rounds = 2)
                frameIdx += 2
                Thread.sleep(15)
            }
            pumpFrames(detailAct.get(), detailClock, startFrame = frameIdx, rounds = 6)

            assertEquals(1, detailBackCount)
            assertEquals(0, fakeGateway.bannerCalls)
            assertEquals(null, accountRepo.getAccountById(createdAcc.id))
        } finally {
            detailRecomposer.cancel()
            detailJob.cancel()
            detailAct.destroy()
        }
    }

    @Test
    fun `account hub preserves settings profile categories statement and debt access`() = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        accountRepo.ensureDefaultAccountsSeeded()

        val profileVm = ProfileViewModel(financeRepo, sessionManager)
        var settingsClicks = 0
        var debtClicks = 0
        var statementClicks = 0

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate + frameClock)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    AccountHubScreen(
                        accountViewModel = accountVm,
                        profileViewModel = profileVm,
                        isBengali = false,
                        onNavigateToAddAccount = {},
                        onNavigateToAccountDetail = {},
                        onNavigateToTransfer = {},
                        onNavigateToDebtDashboard = { debtClicks++ },
                        onNavigateToProfile = {},
                        onNavigateToSettings = { settingsClicks++ },
                        onNavigateToStatement = { statementClicks++ },
                        onNavigateToImportData = {},
                        onNavigateToCustomCategories = {},
                        onNavigateToSavingsGoals = {}
                    )
                }
            }
            pumpFrames(activity.get(), frameClock, startFrame = 1, rounds = 16)

            assertNotNull(findNodeByTag(activity.get(), "add_account_button"))
            findNodeByTag(activity.get(), "account_to_debts_card")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            findNodeByTag(activity.get(), "account_tool_settings")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            findNodeByTag(activity.get(), "account_tool_statement")!!
                .config[SemanticsActions.OnClick].action?.invoke()
            pumpFrames(activity.get(), frameClock, startFrame = 20, rounds = 8)

            assertEquals(1, debtClicks)
            assertEquals(1, settingsClicks)
            assertEquals(1, statementClicks)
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
                // Fallback to decorView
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

    private fun <T> androidx.compose.ui.semantics.SemanticsConfiguration.getOrElseNullable(
        key: androidx.compose.ui.semantics.SemanticsPropertyKey<T>,
        defaultValue: () -> T?
    ): T? = if (contains(key)) get(key) else defaultValue()
}
