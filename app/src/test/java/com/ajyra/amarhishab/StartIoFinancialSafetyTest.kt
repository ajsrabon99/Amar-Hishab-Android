package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.room.Room
import com.ajyra.amarhishab.ads.StartIoAdsManager
import com.ajyra.amarhishab.ads.StartIoBannerViewHandle
import com.ajyra.amarhishab.ads.StartIoGateway
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.data.service.DataImportService
import com.ajyra.amarhishab.data.service.StatementExportService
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
import com.ajyra.amarhishab.presentation.screens.StatementScreen
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.utils.MoneyMath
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
import java.io.File
import java.io.IOException
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp")
class StartIoFinancialSafetyTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var financeRepo: FinanceRepository

    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeMillis = 1710000000000L

    private class SafetyStartIoGateway : StartIoGateway {
        var bannerCalls = 0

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
            bannerCalls++
            val view = View(context)
            return object : StartIoBannerViewHandle {
                override val view: View get() = view
                override fun load() { onReceive() }
                override fun pause() = Unit
                override fun resume() = Unit
                override fun close() = Unit
            }
        }
    }

    private lateinit var fakeGateway: SafetyStartIoGateway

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
        fakeGateway = SafetyStartIoGateway()
        StartIoAdsManager.setGatewayForTesting(fakeGateway)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        StartIoAdsManager.initialize(context, isDebugBuild = false)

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
        StartIoAdsManager.resetForTesting(resetInitialized = true)
        db.close()
    }

    private fun pumpUi(rounds: Int = 6) {
        repeat(rounds) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
    }

    private fun findNodeByTag(activity: Activity, testTag: String): SemanticsNode? {
        var found: SemanticsNode? = null
        fun traverseView(view: View) {
            if (found != null) return
            if (view is ViewRootForTest) {
                fun traverseNode(node: SemanticsNode) {
                    if (found != null) return
                    val tag = node.config.getOrElseNullable(SemanticsProperties.TestTag) { null }
                    if (tag == testTag) {
                        found = node
                        return
                    }
                    node.children.forEach { traverseNode(it) }
                }
                traverseNode(view.semanticsOwner.unmergedRootSemanticsNode)
            }
            if (view is ViewGroup && found == null) {
                for (i in 0 until view.childCount) {
                    traverseView(view.getChildAt(i))
                }
            }
        }
        traverseView(activity.window.decorView)
        return found
    }

    @Test
    fun `backup creation and restore execute with zero ads and preserve poisha math`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1500.25,
            category = "salary",
            accountCode = AccountType.BANK.code,
            date = "2026-10-05",
            description = "Salary",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 250.15,
            category = "food",
            accountCode = AccountType.CASH.code,
            date = "2026-10-06",
            description = "Dinner",
            workspace = "PERSONAL"
        )
        financeRepo.createSavingsGoal(
            name = "Backup Goal",
            targetAmount = 5000.0,
            targetDate = "2026-12-31",
            workspace = "PERSONAL"
        )

        val zipFile = DataBackupService.createBackup(
            context = context,
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            periodDao = db.accountingPeriodDao()
        )
        assertTrue(zipFile.exists())
        assertEquals(0, fakeGateway.bannerCalls)

        val zipUri = Uri.fromFile(zipFile)
        val analysis = DataBackupService.analyzeBackup(context, zipUri)
        assertTrue(analysis.isValid)
        assertEquals(2, analysis.transactionCount)

        db.transactionDao().deleteAll()
        assertEquals(0, db.transactionDao().getCount())

        val restoreResult = DataBackupService.restoreBackup(
            context = context,
            uri = zipUri,
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db
        )
        assertTrue(restoreResult.success)
        assertEquals(0, fakeGateway.bannerCalls)
        val restoredTxs = db.transactionDao().getAllTransactionsList()
        assertEquals(2, restoredTxs.size)
        val totalPoisha = restoredTxs.sumOf {
            val p = MoneyMath.toPoisha(it.amount)
            if (it.type == TransactionType.INCOME.value) p else -p
        }
        assertEquals(125010L, totalPoisha)
        zipFile.delete()
    }

    @Test
    fun `statement screen executes exports directly with zero ads and preserves MoneyMath summary`(): Unit = runBlocking {
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 1000.10,
            category = "salary",
            accountCode = AccountType.CASH.code,
            date = "2026-10-03",
            description = "Oct Salary",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 200.20,
            category = "transport",
            accountCode = AccountType.BKASH.code,
            date = "2026-10-04",
            description = "Bus",
            workspace = "PERSONAL"
        )

        val txVm = TransactionsViewModel(financeRepo)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            c.get().setContent {
                AmarHishabTheme {
                    StatementScreen(
                        transactionsViewModel = txVm,
                        isBengali = false,
                        onNavigateBack = {}
                    )
                }
            }
            pumpUi()
            assertEquals(0, fakeGateway.bannerCalls)

            val csvBtn = findNodeByTag(c.get(), "download_csv_button")!!
            csvBtn.config[SemanticsActions.OnClick].action?.invoke()
            pumpUi()
            assertEquals(0, fakeGateway.bannerCalls)

            val txs = db.transactionDao().getAllTransactionsList().map { it.toDomain() }
            val summary = StatementExportService.calculateSummary(txs)
            assertEquals(100010L, MoneyMath.toPoisha(summary.earnedIncome))
            assertEquals(20020L, MoneyMath.toPoisha(summary.totalExpense))
            assertEquals(79990L, MoneyMath.toPoisha(summary.availableBalance))
        } finally {
            c.destroy()
        }
    }

    @Test
    fun `import flow skips invalid files and executes valid imports without ads`(): Unit = runBlocking {
        val activePeriod = periodRepo.ensureActivePeriod("PERSONAL")

        val badFile = File(context.cacheDir, "invalid_import.csv").apply {
            writeText("foo,bar\nbad,data\n")
        }
        val badAnalysis = DataImportService.analyzeFile(
            context = context,
            uri = Uri.fromFile(badFile),
            fileName = badFile.name,
            dao = db.transactionDao(),
            workspace = "PERSONAL",
            activePeriodId = activePeriod.id,
            periodDao = db.accountingPeriodDao()
        )
        assertTrue(badAnalysis.validRows.isEmpty())
        badFile.delete()

        val goodFile = File(context.cacheDir, "valid_import.csv").apply {
            writeText("Date,Type,Category,Amount,Account,Note\n2026-10-10,Income,salary,450.75,Cash,Freelance\n2026-10-11,Expense,food,120.25,bKash,Snacks\n")
        }
        val goodAnalysis = DataImportService.analyzeFile(
            context = context,
            uri = Uri.fromFile(goodFile),
            fileName = goodFile.name,
            dao = db.transactionDao(),
            workspace = "PERSONAL",
            activePeriodId = activePeriod.id,
            periodDao = db.accountingPeriodDao()
        )
        assertEquals(2, goodAnalysis.validRows.size)

        val importResult = DataImportService.executeImport(
            context = context,
            analysis = goodAnalysis,
            skipDuplicates = true,
            dao = db.transactionDao(),
            workspace = "PERSONAL",
            activePeriodId = activePeriod.id,
            database = db
        )
        assertEquals(2, importResult.importedCount)
        val rows = db.transactionDao().getAllTransactionsList()
        assertEquals(2, rows.size)
        val netPoisha = rows.sumOf {
            val p = MoneyMath.toPoisha(it.amount)
            if (it.type == TransactionType.INCOME.value) p else -p
        }
        assertEquals(33050L, netPoisha)
        goodFile.delete()
    }

    @Test
    fun `active and archived period metrics and carry forward invariants stay exact`(): Unit = runBlocking {
        val m1 = periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 2000.50,
            category = "salary",
            accountCode = AccountType.BANK.code,
            date = "2026-10-02",
            description = "M1 Salary",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 500.25,
            category = "rent",
            accountCode = AccountType.CASH.code,
            date = "2026-10-08",
            description = "M1 Rent",
            workspace = "PERSONAL"
        )

        fakeMonth = "2026-11"
        fakeToday = "2026-11-01"
        val startM2 = periodRepo.startNewMonth("PERSONAL")
        periodRepo.acceptCarryForward("PERSONAL")

        val archivedM1 = db.accountingPeriodDao().getPeriodById(m1.id)!!
        assertEquals(150025L, MoneyMath.toPoisha(archivedM1.archivedBalance))
        val m2Txs = db.transactionDao().getTransactionsByPeriodList(startM2.newActivePeriod.id).map { it.toDomain() }
        val m2Metrics = AccountingPeriodRepository.computePeriodMetrics(m2Txs)
        assertEquals(150025L, m2Metrics.openingPoisha)
        assertEquals(0L, m2Metrics.earnedIncomePoisha)
        assertEquals(150025L, m2Metrics.availableBalancePoisha)
    }
}
