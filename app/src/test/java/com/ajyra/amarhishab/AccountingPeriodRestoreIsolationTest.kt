package com.ajyra.amarhishab

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.MonthEvaluationResult
import com.ajyra.amarhishab.data.service.DataBackupService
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
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountingPeriodRestoreIsolationTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private var fakeMonth = "2026-12"
    private var fakeToday = "2026-12-09"
    private var fakeMillis = 1796800000000L
    private val createdDbNames = mutableListOf<String>()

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
        fakeMonth = "2026-12"
        fakeToday = "2026-12-09"
    }

    @After
    fun tearDown() {
        db.close()
        createdDbNames.forEach { context.deleteDatabase(it) }
    }

    private fun newPeriodRepo(targetDb: AmarHishabDatabase = db): AccountingPeriodRepository {
        return AccountingPeriodRepository(
            database = targetDb,
            clockYearMonth = { fakeMonth },
            clockTodayIso = { fakeToday },
            clockMillis = { ++fakeMillis }
        )
    }

    private fun newFinanceRepo(
        targetDb: AmarHishabDatabase = db,
        periodRepo: AccountingPeriodRepository = newPeriodRepo(targetDb)
    ): FinanceRepository {
        return FinanceRepository(
            transactionDao = targetDb.transactionDao(),
            apiService = offlineApi,
            savingsGoalDao = targetDb.savingsGoalDao(),
            sessionManager = sessionManager,
            database = targetDb,
            periodRepository = periodRepo
        )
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

    private fun buildZipFromEntries(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun createNovemberBackupZip(version: String = "1.5"): ByteArray {
        val periods = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "nov_active_bak")
                put("workspace", "PERSONAL")
                put("periodKey", "2026-11")
                put("startDate", "2026-11-01")
                put("endDate", JSONObject.NULL)
                put("status", AccountingPeriodEntity.STATUS_ACTIVE)
                put("lastEvaluatedCalendarMonth", "2026-11")
                put("continuedMonthsCount", 0)
                put("previousPeriodId", JSONObject.NULL)
                put("carryForwardStatus", AccountingPeriodEntity.CF_NONE)
                put("carryForwardAmount", 0.0)
                put("carryForwardVariance", 0.0)
                put("archivedOpeningBalance", 0.0)
                put("archivedIncome", 0.0)
                put("archivedExpense", 0.0)
                put("archivedBalance", 0.0)
                put("createdAt", 1794000000000L)
            })
        }.toString()

        val txs = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "nov_inc_1")
                put("type", "income")
                put("amount", 20000.0)
                put("category", "Salary")
                put("accountCode", "bank")
                put("date", "2026-11-05")
                put("description", "November salary")
                put("createdAt", 1794001000000L)
                put("workspace", "PERSONAL")
                put("periodId", "nov_active_bak")
                put("isCarryForward", false)
            })
            put(JSONObject().apply {
                put("id", "nov_exp_1")
                put("type", "expense")
                put("amount", 8000.0)
                put("category", "Rent")
                put("accountCode", "cash")
                put("date", "2026-11-18")
                put("description", "November rent")
                put("createdAt", 1794501000000L)
                put("workspace", "PERSONAL")
                put("periodId", "nov_active_bak")
                put("isCarryForward", false)
            })
        }.toString()

        val meta = JSONObject().apply {
            put("backupFormatVersion", version)
            put("transactionCount", 2)
        }.toString()

        return buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to meta,
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )
    }

    @Test
    fun `01 restoring November v15 backup onto existing empty December placeholder keeps December active at zero`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val decPlaceholder = periodRepo.ensureActivePeriod("PERSONAL")
        assertEquals("2026-12", decPlaceholder.periodKey)

        val result = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(result.errorMessage ?: "", result.success)

        val active = db.accountingPeriodDao().getActivePeriod("PERSONAL")!!
        assertEquals(decPlaceholder.id, active.id)
        assertEquals("2026-12", active.periodKey)
        assertEquals(0.0, active.carryForwardAmount, 0.0)
        assertTrue(db.transactionDao().getTransactionsByPeriodList(active.id).isEmpty())

        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(0.0, summary.openingBalance, 0.001)
        assertEquals(12000.0, summary.actualWalletTotal, 0.001)

        val novArchived = db.accountingPeriodDao().getPeriodById("nov_active_bak")!!
        assertEquals(AccountingPeriodEntity.STATUS_ARCHIVED, novArchived.status)
        assertEquals("2026-11-30", novArchived.endDate)
        assertEquals(20000.0, novArchived.archivedIncome, 0.001)
        assertEquals(8000.0, novArchived.archivedExpense, 0.001)
        assertEquals(12000.0, novArchived.archivedBalance, 0.001)
    }

    @Test
    fun `02 restoring November v14_v15 backup onto clean database in December auto archives November and starts December at zero`() = runBlocking {
        val result = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.4")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(result.errorMessage ?: "", result.success)

        val active = db.accountingPeriodDao().getActivePeriod("PERSONAL")!!
        assertEquals("2026-12", active.periodKey)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(AccountingPeriodEntity.CF_PENDING, active.carryForwardStatus)
        assertEquals(0.0, active.carryForwardAmount, 0.0)

        val summary = newFinanceRepo().getFinancialSummary().first()
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(0.0, summary.openingBalance, 0.001)
    }

    @Test
    fun `03 restoring November v13 legacy backup in December isolates November into archived period and keeps December zero`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val decActive = periodRepo.ensureActivePeriod("PERSONAL")

        val legacyZip = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.3","transactionCount":2}""",
                "transactions.json" to JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "leg_nov_inc")
                        put("type", "income")
                        put("amount", 20000.0)
                        put("category", "Salary")
                        put("accountCode", "bank")
                        put("date", "2026-11-05")
                        put("workspace", "PERSONAL")
                    })
                    put(JSONObject().apply {
                        put("id", "leg_nov_exp")
                        put("type", "expense")
                        put("amount", 8000.0)
                        put("category", "Rent")
                        put("accountCode", "cash")
                        put("date", "2026-11-18")
                        put("workspace", "PERSONAL")
                    })
                }.toString()
            )
        )

        val result = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(legacyZip),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(result.errorMessage ?: "", result.success)

        val activeAfter = db.accountingPeriodDao().getActivePeriod("PERSONAL")!!
        assertEquals(decActive.id, activeAfter.id)
        assertEquals("2026-12", activeAfter.periodKey)

        val summary = newFinanceRepo(periodRepo = periodRepo).getFinancialSummary().first()
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(12000.0, summary.actualWalletTotal, 0.001)

        val archivedNov = db.accountingPeriodDao().getArchivedPeriods("PERSONAL").single()
        assertEquals("2026-11", archivedNov.periodKey)
        assertEquals(20000.0, archivedNov.archivedIncome, 0.001)
        assertEquals(8000.0, archivedNov.archivedExpense, 0.001)
        assertEquals(12000.0, archivedNov.archivedBalance, 0.001)
    }

    @Test
    fun `04 restored November transactions remain accessible in Transaction History and November Reports`() = runBlocking {
        DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )

        val financeRepo = newFinanceRepo()
        val txVm = TransactionsViewModel(financeRepo)
        txVm.selectPeriod("nov_active_bak")
        val novHistory = awaitValue(txVm.periodTransactions) { it.size == 2 }
        assertEquals(setOf("nov_inc_1", "nov_exp_1"), novHistory.map { it.id }.toSet())

        val novPeriodReport = financeRepo.getAccountingPeriodReport("nov_active_bak")
        assertEquals(20000.0, novPeriodReport.income, 0.001)
        assertEquals(8000.0, novPeriodReport.expense, 0.001)
        assertEquals(12000.0, novPeriodReport.saved, 0.001)

        val novCalendarReport = financeRepo.getMonthlyReport(2026, 11)
        assertEquals(20000.0, novCalendarReport.income, 0.001)
        assertEquals(8000.0, novCalendarReport.expense, 0.001)
        assertEquals(12000.0, novCalendarReport.saved, 0.001)

        val decCalendarReport = financeRepo.getMonthlyReport(2026, 12)
        assertEquals(0.0, decCalendarReport.income, 0.001)
        assertEquals(0.0, decCalendarReport.expense, 0.001)
        assertEquals(0.0, decCalendarReport.saved, 0.001)
    }

    @Test
    fun `05 adding December transaction does not mutate November totals or archived report`() = runBlocking {
        val periodRepo = newPeriodRepo()
        periodRepo.ensureActivePeriod("PERSONAL")
        DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )

        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 5000.0,
            category = "Freelance",
            accountCode = AccountType.BKASH.code,
            date = "2026-12-03",
            workspace = "PERSONAL"
        )
        financeRepo.addTransaction(
            type = TransactionType.EXPENSE,
            amount = 1500.0,
            category = "Food",
            accountCode = AccountType.CASH.code,
            date = "2026-12-04",
            workspace = "PERSONAL"
        )

        val decSummary = financeRepo.getFinancialSummary().first()
        assertEquals(5000.0, decSummary.totalIncome, 0.001)
        assertEquals(1500.0, decSummary.totalExpense, 0.001)
        assertEquals(3500.0, decSummary.totalBalance, 0.001)

        val novReport = financeRepo.getAccountingPeriodReport("nov_active_bak")
        assertEquals(20000.0, novReport.income, 0.001)
        assertEquals(8000.0, novReport.expense, 0.001)
        assertEquals(12000.0, novReport.saved, 0.001)
    }

    @Test
    fun `06 PERSONAL and BUSINESS workspaces remain isolated across restore and period switches`() = runBlocking {
        val periods = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "p_nov")
                put("workspace", "PERSONAL")
                put("periodKey", "2026-11")
                put("startDate", "2026-11-01")
                put("status", AccountingPeriodEntity.STATUS_ACTIVE)
                put("lastEvaluatedCalendarMonth", "2026-11")
                put("createdAt", 1794000000000L)
            })
            put(JSONObject().apply {
                put("id", "b_nov")
                put("workspace", "BUSINESS")
                put("periodKey", "2026-11")
                put("startDate", "2026-11-01")
                put("status", AccountingPeriodEntity.STATUS_ACTIVE)
                put("lastEvaluatedCalendarMonth", "2026-11")
                put("createdAt", 1794000001000L)
            })
        }.toString()
        val txs = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "p_tx")
                put("type", "income")
                put("amount", 10000.0)
                put("category", "Salary")
                put("accountCode", "cash")
                put("date", "2026-11-10")
                put("workspace", "PERSONAL")
                put("periodId", "p_nov")
            })
            put(JSONObject().apply {
                put("id", "b_tx")
                put("type", "income")
                put("amount", 45000.0)
                put("category", "Sales")
                put("accountCode", "bank")
                put("date", "2026-11-12")
                put("workspace", "BUSINESS")
                put("periodId", "b_nov")
            })
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.5"}""",
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(zipBytes),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(res.errorMessage ?: "", res.success)

        val financeRepo = newFinanceRepo()
        sessionManager.setWorkspace(Workspace.PERSONAL)
        val pSummary = financeRepo.getFinancialSummary().first()
        assertEquals(0.0, pSummary.totalBalance, 0.001)
        assertEquals(10000.0, pSummary.actualWalletTotal, 0.001)

        sessionManager.setWorkspace(Workspace.BUSINESS)
        val bSummary = financeRepo.getFinancialSummary().first()
        assertEquals(0.0, bSummary.totalBalance, 0.001)
        assertEquals(45000.0, bSummary.actualWalletTotal, 0.001)
    }

    @Test
    fun `07 multiple archived historical periods remain isolated from each other and from December active`() = runBlocking {
        val periods = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "p_sep")
                put("workspace", "PERSONAL")
                put("periodKey", "2026-09")
                put("startDate", "2026-09-01")
                put("endDate", "2026-09-30")
                put("status", AccountingPeriodEntity.STATUS_ARCHIVED)
                put("lastEvaluatedCalendarMonth", "2026-09")
                put("archivedIncome", 10000.0)
                put("archivedBalance", 10000.0)
                put("createdAt", 1790000000000L)
            })
            put(JSONObject().apply {
                put("id", "p_oct")
                put("workspace", "PERSONAL")
                put("periodKey", "2026-10")
                put("startDate", "2026-10-01")
                put("endDate", "2026-10-31")
                put("status", AccountingPeriodEntity.STATUS_ARCHIVED)
                put("lastEvaluatedCalendarMonth", "2026-10")
                put("previousPeriodId", "p_sep")
                put("archivedIncome", 15000.0)
                put("archivedExpense", 3000.0)
                put("archivedBalance", 12000.0)
                put("createdAt", 1792000000000L)
            })
            put(JSONObject().apply {
                put("id", "p_nov")
                put("workspace", "PERSONAL")
                put("periodKey", "2026-11")
                put("startDate", "2026-11-01")
                put("status", AccountingPeriodEntity.STATUS_ACTIVE)
                put("lastEvaluatedCalendarMonth", "2026-11")
                put("previousPeriodId", "p_oct")
                put("createdAt", 1794000000000L)
            })
        }.toString()
        val txs = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "t_sep")
                put("type", "income")
                put("amount", 10000.0)
                put("category", "Salary")
                put("accountCode", "cash")
                put("date", "2026-09-10")
                put("workspace", "PERSONAL")
                put("periodId", "p_sep")
            })
            put(JSONObject().apply {
                put("id", "t_oct_i")
                put("type", "income")
                put("amount", 15000.0)
                put("category", "Salary")
                put("accountCode", "cash")
                put("date", "2026-10-05")
                put("workspace", "PERSONAL")
                put("periodId", "p_oct")
            })
            put(JSONObject().apply {
                put("id", "t_oct_e")
                put("type", "expense")
                put("amount", 3000.0)
                put("category", "Food")
                put("accountCode", "cash")
                put("date", "2026-10-12")
                put("workspace", "PERSONAL")
                put("periodId", "p_oct")
            })
            put(JSONObject().apply {
                put("id", "t_nov")
                put("type", "income")
                put("amount", 20000.0)
                put("category", "Salary")
                put("accountCode", "bank")
                put("date", "2026-11-08")
                put("workspace", "PERSONAL")
                put("periodId", "p_nov")
            })
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.5"}""",
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )
        DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(zipBytes),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )

        val financeRepo = newFinanceRepo()
        assertEquals(0.0, financeRepo.getFinancialSummary().first().totalBalance, 0.001)
        assertEquals(10000.0, financeRepo.getAccountingPeriodReport("p_sep").income, 0.001)
        assertEquals(12000.0, financeRepo.getAccountingPeriodReport("p_oct").saved, 0.001)
        assertEquals(20000.0, financeRepo.getAccountingPeriodReport("p_nov").income, 0.001)
    }

    @Test
    fun `08 continue previous accounting merges months intentionally and preserves choice across backup`() = runBlocking {
        fakeMonth = "2026-11"
        fakeToday = "2026-11-15"
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 20000.0, "Salary", "bank", date = "2026-11-05")

        fakeMonth = "2026-12"
        fakeToday = "2026-12-02"
        assertTrue(periodRepo.evaluateMonthTransition("PERSONAL") is MonthEvaluationResult.NeedsMonthTransitionChoice)
        val continued = periodRepo.continuePreviousPeriod("PERSONAL")
        assertEquals(1, continued.continuedMonthsCount)
        assertEquals("2026-12", continued.lastEvaluatedCalendarMonth)

        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(20000.0, summary.totalIncome, 0.001)
        assertEquals("2026-11–2026-12", summary.activePeriodLabel)

        val backupFile = File.createTempFile("continued_", ".zip", context.cacheDir)
        val targetDb = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java).allowMainThreadQueries().build()
        try {
            DataBackupService.createBackup(
                context, db.transactionDao(), db.savingsGoalDao(), backupFile,
                db.accountingPeriodDao(), db.financialAccountDao(), db.debtDao()
            )
            val res = backupFile.inputStream().use {
                DataBackupService.restoreBackupStream(
                    context, it, targetDb.transactionDao(), targetDb.savingsGoalDao(), targetDb,
                    currentCalendarMonth = "2026-12"
                )
            }
            assertTrue(res.errorMessage ?: "", res.success)
            val restoredActive = targetDb.accountingPeriodDao().getActivePeriod("PERSONAL")!!
            assertEquals("2026-11", restoredActive.periodKey)
            assertEquals(1, restoredActive.continuedMonthsCount)
            assertEquals("2026-12", restoredActive.lastEvaluatedCalendarMonth)
        } finally {
            backupFile.delete()
            targetDb.close()
        }
    }

    @Test
    fun `09 start new month archives completed month cleanly and leaves new month at zero before CF decision`() = runBlocking {
        fakeMonth = "2026-11"
        fakeToday = "2026-11-15"
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 20000.0, "Salary", "bank", date = "2026-11-05")
        financeRepo.addTransaction(TransactionType.EXPENSE, 8000.0, "Rent", "cash", date = "2026-11-12")

        fakeMonth = "2026-12"
        fakeToday = "2026-12-01"
        val startResult = periodRepo.startNewMonth("PERSONAL")
        assertEquals("2026-11-30", startResult.archivedPeriod.endDate)
        assertEquals(12000.0, startResult.archivedPeriod.archivedBalance, 0.001)
        assertEquals("2026-12", startResult.newActivePeriod.periodKey)
        assertEquals(AccountingPeriodEntity.CF_PENDING, startResult.newActivePeriod.carryForwardStatus)

        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(0.0, summary.openingBalance, 0.001)
    }

    @Test
    fun `10 accepting carry forward sets openingBalance without inflating earned income`() = runBlocking {
        val periodRepo = newPeriodRepo()
        DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )

        val accepted = periodRepo.acceptCarryForward("PERSONAL")
        assertEquals(AccountingPeriodEntity.CF_ACCEPTED, accepted.carryForwardStatus)
        assertEquals(12000.0, accepted.carryForwardAmount, 0.001)

        val summary = newFinanceRepo(periodRepo = periodRepo).getFinancialSummary().first()
        assertEquals(12000.0, summary.openingBalance, 0.001)
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(12000.0, summary.totalBalance, 0.001)
    }

    @Test
    fun `11 declining carry forward sets CF_DECLINED and keeps December at zero`() = runBlocking {
        val periodRepo = newPeriodRepo()
        DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            currentCalendarMonth = "2026-12"
        )

        val declined = periodRepo.declineCarryForward("PERSONAL")
        assertEquals(AccountingPeriodEntity.CF_DECLINED, declined.carryForwardStatus)
        assertEquals(0.0, declined.carryForwardAmount, 0.001)

        val summary = newFinanceRepo(periodRepo = periodRepo).getFinancialSummary().first()
        assertEquals(0.0, summary.openingBalance, 0.001)
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertEquals(12000.0, summary.actualWalletTotal, 0.001)
    }

    @Test
    fun `12 full backup and restore roundtrip preserves periods transactions and balances`() = runBlocking {
        fakeMonth = "2026-11"
        fakeToday = "2026-11-15"
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        periodRepo.ensureActivePeriod("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 20000.0, "Salary", "bank", date = "2026-11-05")
        financeRepo.addTransaction(TransactionType.EXPENSE, 8000.0, "Rent", "cash", date = "2026-11-12")

        fakeMonth = "2026-12"
        fakeToday = "2026-12-03"
        periodRepo.startNewMonth("PERSONAL")
        periodRepo.declineCarryForward("PERSONAL")
        financeRepo.addTransaction(TransactionType.INCOME, 3000.0, "Bonus", "bkash", date = "2026-12-03")

        val zipFile = File.createTempFile("roundtrip_", ".zip", context.cacheDir)
        val targetDb = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java).allowMainThreadQueries().build()
        try {
            DataBackupService.createBackup(
                context, db.transactionDao(), db.savingsGoalDao(), zipFile,
                db.accountingPeriodDao(), db.financialAccountDao(), db.debtDao()
            )
            val res = zipFile.inputStream().use {
                DataBackupService.restoreBackupStream(
                    context, it, targetDb.transactionDao(), targetDb.savingsGoalDao(), targetDb,
                    currentCalendarMonth = "2026-12"
                )
            }
            assertTrue(res.errorMessage ?: "", res.success)

            val targetSummary = newFinanceRepo(targetDb, newPeriodRepo(targetDb)).getFinancialSummary().first()
            assertEquals(3000.0, targetSummary.totalIncome, 0.001)
            assertEquals(0.0, targetSummary.totalExpense, 0.001)
            assertEquals(3000.0, targetSummary.totalBalance, 0.001)
            assertEquals(15000.0, targetSummary.actualWalletTotal, 0.001)
        } finally {
            zipFile.delete()
            targetDb.close()
        }
    }

    @Test
    fun `13 repeated restore of identical v15 and v13 backups in December is completely idempotent`() = runBlocking {
        val novZip = createNovemberBackupZip("1.5")
        val r1 = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(novZip), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )
        val r2 = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(novZip), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(r1.success && r2.success)
        assertEquals(0, r2.periodsRestored)
        assertEquals(0, r2.transactionsRestored)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(2, db.accountingPeriodDao().getPeriodsByWorkspace("PERSONAL").size)
        assertEquals(2, db.transactionDao().getAllTransactionsList().size)

        val v13Zip = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.3"}""",
                "transactions.json" to """[{"id":"v13_oct_1","type":"income","amount":900.0,"category":"Gift","accountCode":"cash","date":"2026-10-15","workspace":"PERSONAL"}]"""
            )
        )
        val l1 = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(v13Zip), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )
        val l2 = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(v13Zip), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )
        assertTrue(l1.success && l2.success)
        assertEquals(1, l1.transactionsRestored)
        assertEquals(0, l2.periodsRestored)
        assertEquals(0, l2.transactionsRestored)
    }

    @Test
    fun `14 transfers move account balances without counting toward Dashboard income or expense`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        periodRepo.ensureActivePeriod("PERSONAL")

        financeRepo.addTransaction(TransactionType.INCOME, 10000.0, "Salary", "bank", date = "2026-12-01")
        financeRepo.addTransaction(TransactionType.TRANSFER, 4000.0, "Transfer", "bank", toAccountCode = "bkash", date = "2026-12-02")

        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(10000.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(10000.0, summary.totalBalance, 0.001)
        assertEquals(6000.0, summary.bankBalance, 0.001)
        assertEquals(4000.0, summary.bkashBalance, 0.001)
    }

    @Test
    fun `15 OPENING_BALANCE is excluded from earned income and included in opening and available balance`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        val active = periodRepo.ensureActivePeriod("PERSONAL")

        db.transactionDao().insert(
            TransactionEntity(
                id = "cf_${active.id}",
                type = TransactionType.OPENING_BALANCE.value,
                amount = 7500.0,
                category = "carry_forward",
                accountCode = "ALL",
                date = "2026-12-01",
                workspace = "PERSONAL",
                periodId = active.id,
                isCarryForward = true
            )
        )

        val summary = financeRepo.getFinancialSummary().first()
        assertEquals(7500.0, summary.openingBalance, 0.001)
        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(7500.0, summary.totalBalance, 0.001)
    }

    @Test
    fun `16 archived period transactions are excluded from active Dashboard summary and breakdown charts`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val financeRepo = newFinanceRepo(periodRepo = periodRepo)
        periodRepo.ensureActivePeriod("PERSONAL")

        DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(createNovemberBackupZip("1.5")), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )

        val summary = financeRepo.getFinancialSummary().first()
        val catExpenses = financeRepo.getCategoryExpenses().first()
        val catIncomes = financeRepo.getCategoryIncomes().first()
        val activeTxs = financeRepo.getActivePeriodTransactions().first()

        assertEquals(0.0, summary.totalIncome, 0.001)
        assertEquals(0.0, summary.totalExpense, 0.001)
        assertEquals(0.0, summary.totalBalance, 0.001)
        assertTrue(catExpenses.isEmpty())
        assertTrue(catIncomes.isEmpty())
        assertTrue(activeTxs.isEmpty())
    }

    @Test
    fun `17 mid restore failure rolls back all periods and transactions leaving clean December intact`() = runBlocking {
        val periodRepo = newPeriodRepo()
        val dec = periodRepo.ensureActivePeriod("PERSONAL")

        val corruptZip = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.5"}""",
                "accounting_periods.json" to """[{"id":"p_nov","workspace":"PERSONAL","periodKey":"2026-11","startDate":"2026-11-01","status":"ACTIVE","lastEvaluatedCalendarMonth":"2026-11","createdAt":1794000000000}]""",
                "transactions.json" to """[{"id":"bad_tx","type":"expense","amount":-200.0,"category":"Food","accountCode":"cash","date":"2026-11-05","workspace":"PERSONAL","periodId":"p_nov"}]"""
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(corruptZip), db.transactionDao(), db.savingsGoalDao(), db,
            currentCalendarMonth = "2026-12"
        )
        assertFalse(res.success)
        assertEquals(1, db.accountingPeriodDao().getAllPeriodsList().size)
        assertEquals(dec.id, db.accountingPeriodDao().getActivePeriod("PERSONAL")?.id)
        assertTrue(db.transactionDao().getAllTransactionsList().isEmpty())
    }

    @Test
    fun `18 Room v3 to v5 migration preserves schema and allows isolated November backup restore in December`() = runBlocking {
        val dbName = "period_mig_v3_v5_${UUID.randomUUID()}.db"
        createdDbNames.add(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `transactions` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `type` TEXT NOT NULL,
                            `amount` REAL NOT NULL,
                            `category` TEXT NOT NULL,
                            `accountCode` TEXT NOT NULL,
                            `toAccountCode` TEXT,
                            `date` TEXT NOT NULL,
                            `description` TEXT,
                            `createdAt` INTEGER NOT NULL,
                            `isSynced` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL,
                            `workspace` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `savings_goals` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `name` TEXT NOT NULL,
                            `targetAmount` REAL NOT NULL,
                            `savedAmount` REAL NOT NULL,
                            `targetDate` TEXT NOT NULL,
                            `description` TEXT,
                            `iconCategory` TEXT,
                            `isActiveOnDashboard` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            `workspace` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { it.writableDatabase }

        val migratedDb = Room.databaseBuilder(context, AmarHishabDatabase::class.java, dbName)
            .addMigrations(
                AmarHishabDatabase.MIGRATION_1_2,
                AmarHishabDatabase.MIGRATION_2_3,
                AmarHishabDatabase.MIGRATION_3_4,
                AmarHishabDatabase.MIGRATION_4_5,
                AmarHishabDatabase.MIGRATION_5_6,
                AmarHishabDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()

        try {
            val res = DataBackupService.restoreBackupStream(
                context = context,
                inputStream = ByteArrayInputStream(createNovemberBackupZip("1.5")),
                dao = migratedDb.transactionDao(),
                goalDao = migratedDb.savingsGoalDao(),
                database = migratedDb,
                currentCalendarMonth = "2026-12"
            )
            assertTrue(res.errorMessage ?: "", res.success)

            val summary = newFinanceRepo(migratedDb, newPeriodRepo(migratedDb)).getFinancialSummary().first()
            assertEquals(0.0, summary.totalIncome, 0.001)
            assertEquals(0.0, summary.totalExpense, 0.001)
            assertEquals(0.0, summary.totalBalance, 0.001)
            assertEquals(12000.0, summary.actualWalletTotal, 0.001)
            assertNotNull(migratedDb.accountingPeriodDao().getPeriodById("nov_active_bak"))
        } finally {
            migratedDb.close()
        }
    }
}
