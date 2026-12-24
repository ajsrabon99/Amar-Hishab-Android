package com.ajyra.amarhishab

import android.content.Context
import android.net.Uri
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.service.DataImportService
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ImportPeriodAssignmentTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun createCsvFile(name: String, content: String): Uri {
        val file = File(tempFolder.root, name)
        file.writeText(content)
        return Uri.fromFile(file)
    }

    @Test
    fun `explicit workspace targeting assigns BUSINESS imports strictly to BUSINESS and active periodId`() = runBlocking {
        val repo = AccountingPeriodRepository(db, clockYearMonth = { "2026-12" })
        val personalActive = repo.ensureActivePeriod(Workspace.PERSONAL.id)
        val businessActive = repo.ensureActivePeriod(Workspace.BUSINESS.id)

        val csvUri = createCsvFile(
            "business_import.csv",
            """
            Date,Type,Category,Account,Note,Amount
            2026-12-03,Income,Client Payment,Bank,Invoice 42,12500.75
            2026-12-04,Expense,Office,Cash,Printer Ink,850.25
            """.trimIndent()
        )

        val analysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "business_import.csv",
            dao = db.transactionDao(),
            workspace = Workspace.BUSINESS.id,
            activePeriodId = businessActive.id,
            periodDao = db.accountingPeriodDao()
        )

        assertEquals(Workspace.BUSINESS.id, analysis.targetWorkspace)
        assertEquals(businessActive.id, analysis.targetPeriodId)
        assertEquals(2, analysis.validRows.size)

        val res = DataImportService.executeImport(
            context = context,
            analysis = analysis,
            skipDuplicates = true,
            dao = db.transactionDao(),
            workspace = Workspace.BUSINESS.id,
            activePeriodId = businessActive.id,
            database = db
        )

        assertEquals(2, res.importedCount)
        assertTrue(db.transactionDao().getTransactionsByWorkspaceList(Workspace.PERSONAL.id).isEmpty())
        val bizTxs = db.transactionDao().getTransactionsByWorkspaceList(Workspace.BUSINESS.id)
        assertEquals(2, bizTxs.size)
        assertTrue(bizTxs.all { it.periodId == businessActive.id && it.periodId != personalActive.id })
        assertTrue(bizTxs.all { !it.isCarryForward && it.syncStatus == SyncStatus.PENDING_CREATE.name })
    }

    @Test
    fun `duplicate detection scopes strictly by workspace so PERSONAL tx does not block BUSINESS import`() = runBlocking {
        val repo = AccountingPeriodRepository(db, clockYearMonth = { "2026-12" })
        val personalActive = repo.ensureActivePeriod(Workspace.PERSONAL.id)
        val businessActive = repo.ensureActivePeriod(Workspace.BUSINESS.id)

        db.transactionDao().insert(
            TransactionEntity(
                id = "personal_lunch",
                type = TransactionType.EXPENSE.value,
                amount = 250.0,
                category = "Food",
                accountCode = "cash",
                date = "2026-12-05",
                workspace = Workspace.PERSONAL.id,
                periodId = personalActive.id
            )
        )

        val csvUri = createCsvFile(
            "same_row.csv",
            """
            Date,Type,Category,Account,Note,Amount
            2026-12-05,Expense,Food,Cash,Client lunch,250.00
            """.trimIndent()
        )

        // Personal analysis flags it duplicate
        val personalAnalysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "same_row.csv",
            dao = db.transactionDao(),
            workspace = Workspace.PERSONAL.id,
            activePeriodId = personalActive.id
        )
        assertEquals(1, personalAnalysis.duplicateRows.size)
        assertEquals(0, personalAnalysis.validRows.size)

        // Business analysis does NOT flag it duplicate
        val businessAnalysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "same_row.csv",
            dao = db.transactionDao(),
            workspace = Workspace.BUSINESS.id,
            activePeriodId = businessActive.id
        )
        assertEquals(0, businessAnalysis.duplicateRows.size)
        assertEquals(1, businessAnalysis.validRows.size)
    }

    @Test
    fun `duplicate detection scopes by periodId so archived period tx does not block active period import`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val archivedNov = AccountingPeriodEntity(
            id = "p_nov_arch",
            workspace = Workspace.PERSONAL.id,
            periodKey = "2026-11",
            startDate = "2026-11-01",
            endDate = "2026-11-30",
            status = AccountingPeriodEntity.STATUS_ARCHIVED,
            lastEvaluatedCalendarMonth = "2026-11"
        )
        val activeDec = AccountingPeriodEntity(
            id = "p_dec_act",
            workspace = Workspace.PERSONAL.id,
            periodKey = "2026-12",
            startDate = "2026-12-01",
            status = AccountingPeriodEntity.STATUS_ACTIVE,
            lastEvaluatedCalendarMonth = "2026-12",
            previousPeriodId = archivedNov.id
        )
        periodDao.insertAll(listOf(archivedNov, activeDec))

        db.transactionDao().insert(
            TransactionEntity(
                id = "nov_salary",
                type = TransactionType.INCOME.value,
                amount = 45000.0,
                category = "Salary",
                accountCode = "bank",
                date = "2026-12-01",
                workspace = Workspace.PERSONAL.id,
                periodId = archivedNov.id
            )
        )

        val csvUri = createCsvFile(
            "dec_import.csv",
            """
            Date,Type,Category,Account,Note,Amount
            2026-12-01,Income,Salary,Bank,Dec Salary,45000.00
            """.trimIndent()
        )

        val analysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "dec_import.csv",
            dao = db.transactionDao(),
            workspace = Workspace.PERSONAL.id,
            activePeriodId = activeDec.id
        )
        assertEquals(0, analysis.duplicateRows.size)
        assertEquals(1, analysis.validRows.size)
    }

    @Test
    fun `carry forward and OPENING_BALANCE rows are excluded from duplicate detection`() = runBlocking {
        val repo = AccountingPeriodRepository(db, clockYearMonth = { "2026-12" })
        val activeDec = repo.ensureActivePeriod(Workspace.PERSONAL.id)

        db.transactionDao().insert(
            TransactionEntity(
                id = "cf_${activeDec.id}",
                type = TransactionType.OPENING_BALANCE.value,
                amount = 5000.0,
                category = "carry_forward",
                accountCode = "ALL",
                date = "2026-12-01",
                description = AccountingPeriodRepository.CARRY_FORWARD_DESCRIPTION,
                isSynced = false,
                syncStatus = SyncStatus.LOCAL_ONLY.name,
                workspace = Workspace.PERSONAL.id,
                periodId = activeDec.id,
                isCarryForward = true,
                sourcePeriodId = "p_prev"
            )
        )

        val csvUri = createCsvFile(
            "income_same_amount.csv",
            """
            Date,Type,Category,Account,Note,Amount
            2026-12-01,Income,carry_forward,Cash,Client advance,5000.00
            """.trimIndent()
        )

        val analysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "income_same_amount.csv",
            dao = db.transactionDao(),
            workspace = Workspace.PERSONAL.id,
            activePeriodId = activeDec.id
        )
        assertEquals(0, analysis.duplicateRows.size)
        assertEquals(1, analysis.validRows.size)
        assertFalse(analysis.validRows.first().type == TransactionType.OPENING_BALANCE)
    }

    @Test
    fun `executeImport rejects blank or missing periodId without database fallback`() = runBlocking {
        val repo = AccountingPeriodRepository(db, clockYearMonth = { "2026-12" })
        val active = repo.ensureActivePeriod(Workspace.PERSONAL.id)

        val csvUri = createCsvFile(
            "guard.csv",
            """
            Date,Type,Category,Account,Note,Amount
            2026-12-06,Expense,Food,Cash,Snack,120.00
            """.trimIndent()
        )

        val analysis = DataImportService.analyzeFile(
            context = context,
            uri = csvUri,
            fileName = "guard.csv",
            dao = db.transactionDao(),
            workspace = Workspace.PERSONAL.id,
            activePeriodId = active.id
        )

        var threwOnBlank = false
        try {
            DataImportService.executeImport(
                context = context,
                analysis = analysis,
                skipDuplicates = true,
                dao = db.transactionDao(),
                workspace = Workspace.PERSONAL.id,
                activePeriodId = "   ",
                database = db
            )
        } catch (_: IllegalArgumentException) {
            threwOnBlank = true
        }
        assertTrue("Blank periodId must be rejected", threwOnBlank)

        var threwOnNullWithoutDb = false
        try {
            DataImportService.executeImport(
                context = context,
                analysis = analysis.copy(targetPeriodId = null),
                skipDuplicates = true,
                dao = db.transactionDao(),
                workspace = Workspace.PERSONAL.id,
                activePeriodId = null,
                database = null
            )
        } catch (_: IllegalArgumentException) {
            threwOnNullWithoutDb = true
        }
        assertTrue("Missing periodId without database must be rejected", threwOnNullWithoutDb)
        assertTrue("No transactions should have been inserted on rejected imports", db.transactionDao().getAllTransactionsList().isEmpty())
    }
}
