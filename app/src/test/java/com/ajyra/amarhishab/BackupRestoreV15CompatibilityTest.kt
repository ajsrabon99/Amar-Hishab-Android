package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.TransactionType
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreV15CompatibilityTest {

    private lateinit var context: Context
    private lateinit var sourceDb: AmarHishabDatabase
    private lateinit var targetDb: AmarHishabDatabase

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
        sourceDb = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        targetDb = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
    }

    @Test
    fun `v1_5 backup roundtrips custom accounts, opening balances, debts, repayments, periods, and transactions`() = runBlocking {
        val periodRepo = AccountingPeriodRepository(sourceDb)
        val accountRepo = FinancialAccountRepository(sourceDb)
        val debtRepo = DebtRepository(sourceDb)
        val financeRepo = FinanceRepository(sourceDb.transactionDao(), offlineApi, sourceDb.savingsGoalDao(), database = sourceDb)

        periodRepo.ensureActivePeriod("PERSONAL")
        val brac = (accountRepo.createAccount(
            workspace = "PERSONAL",
            name = "BRAC Bank Savings",
            categoryType = AccountCategoryType.BANK,
            providerName = "BRAC Bank",
            nickname = "Salary",
            lastDigits = "4821",
            openingBalance = 12000.0,
            openingBalanceDate = "2026-12-01"
        ) as NetworkResult.Success).data

        financeRepo.addTransaction(
            type = TransactionType.INCOME,
            amount = 5000.0,
            category = "Salary",
            accountCode = brac.id,
            date = "2026-12-03",
            workspace = "PERSONAL"
        )

        val debt = (debtRepo.createDebt(
            workspace = "PERSONAL",
            direction = DebtDirection.LENT,
            personName = "Nabil",
            amount = 2000.0,
            accountId = brac.id,
            date = "2026-12-04",
            dueDate = "2026-12-28",
            note = "Short loan"
        ) as NetworkResult.Success).data
        debtRepo.addRepayment(debt.id, 750.0, "bkash", "2026-12-06")

        val tempZip = File.createTempFile("amar_v15_test_", ".zip", context.cacheDir)
        try {
            DataBackupService.createBackup(
                context = context,
                dao = sourceDb.transactionDao(),
                goalDao = sourceDb.savingsGoalDao(),
                customOutputFile = tempZip,
                periodDao = sourceDb.accountingPeriodDao(),
                accountDao = sourceDb.financialAccountDao(),
                debtDao = sourceDb.debtDao()
            )

            // Verify ZIP entries include v1.5 files
            val entryNames = mutableSetOf<String>()
            ZipInputStream(tempZip.inputStream()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    entryNames.add(e.name)
                    zis.closeEntry()
                    e = zis.nextEntry
                }
            }
            assertTrue(entryNames.contains("accounts.json"))
            assertTrue(entryNames.contains("debt_records.json"))
            assertTrue(entryNames.contains("debt_repayments.json"))

            val analysis = tempZip.inputStream().use { DataBackupService.analyzeBackupStream(it) }
            assertTrue(analysis.isValid)
            assertEquals(DataBackupService.BACKUP_FORMAT_V15, analysis.backupFormatVersion)
            assertEquals(9, analysis.accountCount) // 8 default + 1 BRAC custom
            assertEquals(1, analysis.debtCount)
            assertEquals(1, analysis.repaymentCount)

            val result = tempZip.inputStream().use { stream ->
                DataBackupService.restoreBackupStream(
                    context = context,
                    inputStream = stream,
                    dao = targetDb.transactionDao(),
                    goalDao = targetDb.savingsGoalDao(),
                    database = targetDb
                )
            }
            assertTrue(result.errorMessage ?: "", result.success)
            assertEquals(1, result.debtsRestored)
            assertEquals(1, result.repaymentsRestored)
            assertTrue(result.accountsRestored >= 1)

            // Verify restored balances in targetDb
            val targetAccRepo = FinancialAccountRepository(targetDb)
            val balances = targetAccRepo.observeAccountsWithBalances("PERSONAL").first()
            val restoredBrac = balances.first { it.account.id == brac.id }
            // Opening 12,000 + Income 5,000 - Lent 2,000 = 15,000 BDT
            assertEquals(1500000L, restoredBrac.balancePoisha)
            assertEquals("4821", restoredBrac.account.lastDigits)
            val restoredBkash = balances.first { it.account.legacyCode == "bkash" }
            assertEquals(75000L, restoredBkash.balancePoisha)

            val targetDebtSummary = DebtRepository(targetDb).getDebtWithSummary(debt.id)!!
            assertEquals(75000L, targetDebtSummary.repaidPoisha)
            assertEquals(125000L, targetDebtSummary.remainingPoisha)
        } finally {
            tempZip.delete()
        }
    }

    @Test
    fun `restore remains backward compatible with legacy v1_3 and v1_4 backups without accounts or debt json`() = runBlocking {
        // 1. Legacy v1.4 ZIP (periods + transactions, no accounts.json / debt_*.json)
        val v14ZipBytes = buildZipBytes(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.4","transactionCount":1,"periodCount":1}""",
                "accounting_periods.json" to """[{"id":"PERSONAL_2026-10","workspace":"PERSONAL","periodKey":"2026-10","startDate":"2026-10-01","status":"ACTIVE","lastEvaluatedCalendarMonth":"2026-10","continuedMonthsCount":0,"carryForwardStatus":"NONE","carryForwardAmount":0,"carryForwardVariance":0,"createdAt":1700000000000}]""",
                "transactions.json" to """[{"id":"tx_v14","type":"income","amount":8000.0,"category":"Salary","accountCode":"bank","date":"2026-10-05","createdAt":1700000001000,"workspace":"PERSONAL","periodId":"PERSONAL_2026-10","isCarryForward":false}]"""
            )
        )

        val analysisV14 = DataBackupService.analyzeBackupStream(ByteArrayInputStream(v14ZipBytes))
        assertTrue(analysisV14.isValid)
        assertEquals("1.4", analysisV14.backupFormatVersion)
        assertEquals(0, analysisV14.accountCount)

        val resV14 = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(v14ZipBytes),
            dao = targetDb.transactionDao(),
            goalDao = targetDb.savingsGoalDao(),
            database = targetDb
        )
        assertTrue(resV14.errorMessage ?: "", resV14.success)
        assertEquals(1, resV14.transactionsRestored)
        assertEquals(8, targetDb.financialAccountDao().getAllAccountsList().size)

        // 2. Legacy v1.3 ZIP into another clean DB
        val v13Db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val v13ZipBytes = buildZipBytes(
                mapOf(
                    "backup_metadata.json" to """{"backupFormatVersion":"1.3","transactionCount":1}""",
                    "transactions.json" to """[{"id":"tx_v13","type":"expense","amount":500.0,"category":"Food","accountCode":"cash","date":"2026-08-12","createdAt":1700000001000,"workspace":"PERSONAL"}]"""
                )
            )
            val resV13 = DataBackupService.restoreBackupStream(
                context = context,
                inputStream = ByteArrayInputStream(v13ZipBytes),
                dao = v13Db.transactionDao(),
                goalDao = v13Db.savingsGoalDao(),
                database = v13Db
            )
            assertTrue(resV13.errorMessage ?: "", resV13.success)
            assertEquals(1, resV13.transactionsRestored)
            assertEquals(8, v13Db.financialAccountDao().getAllAccountsList().size)
        } finally {
            v13Db.close()
        }
    }

    @Test
    fun `malformed v1_5 debt overpayment fails validation cleanly without mutating live database`() = runBlocking {
        val livePeriodRepo = AccountingPeriodRepository(targetDb)
        livePeriodRepo.ensureActivePeriod("PERSONAL")
        val liveTxCountBefore = targetDb.transactionDao().getAllTransactionsList().size

        val badZip = buildZipBytes(
            mapOf(
                "backup_metadata.json" to """{"backupFormatVersion":"1.5"}""",
                "accounting_periods.json" to """[{"id":"PERSONAL_2026-12","workspace":"PERSONAL","periodKey":"2026-12","startDate":"2026-12-01","status":"ACTIVE","lastEvaluatedCalendarMonth":"2026-12","continuedMonthsCount":0,"carryForwardStatus":"NONE","createdAt":1700000000000}]""",
                "transactions.json" to """[{"id":"tx_should_not_commit","type":"income","amount":999.0,"category":"Salary","accountCode":"cash","date":"2026-12-05","workspace":"PERSONAL","periodId":"PERSONAL_2026-12"}]""",
                "debt_records.json" to """[{"id":"d1","workspace":"PERSONAL","direction":"LENT","personName":"Test","originalAmount":1000.0,"accountId":"cash","date":"2026-12-05"}]""",
                "debt_repayments.json" to """[{"id":"r1","debtId":"d1","workspace":"PERSONAL","amount":1500.0,"accountId":"cash","date":"2026-12-06"}]"""
            )
        )

        val result = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(badZip),
            dao = targetDb.transactionDao(),
            goalDao = targetDb.savingsGoalDao(),
            database = targetDb
        )
        assertFalse(result.success)
        assertEquals(liveTxCountBefore, targetDb.transactionDao().getAllTransactionsList().size)
        assertEquals(0, targetDb.debtDao().getAllDebtsList().size)
    }

    private fun buildZipBytes(entries: Map<String, String>): ByteArray {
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
}
