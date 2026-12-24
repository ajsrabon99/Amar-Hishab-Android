package com.ajyra.amarhishab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.service.DataImportService
import com.ajyra.amarhishab.data.service.StatementExportService
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.utils.MoneyMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.OutputStream
import java.nio.charset.StandardCharsets

@Implements(PdfDocument::class)
class ShadowWorkingPdfDocument {
    private val pageList = mutableListOf<PdfDocument.Page>()
    private var closed = false

    companion object {
        val drawnTexts = mutableListOf<String>()
    }

    @Implementation
    fun __constructor__() {
        drawnTexts.clear()
        closed = false
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        check(!closed) { "document is closed!" }
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        ctor.isAccessible = true
        val canvas = object : Canvas() {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                drawnTexts.add(text)
            }
        }
        return ctor.newInstance(canvas, pageInfo).also { pageList.add(it) }
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        // Recorded in pageList
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        val summaryPayload = "%PDF-1.4\n" + drawnTexts.joinToString("\n") + "\n%%EOF"
        out.write(summaryPayload.toByteArray(StandardCharsets.UTF_8))
    }

    @Implementation
    fun close() {
        closed = true
    }

    @Implementation
    fun getPages(): List<PdfDocument.Page> = pageList
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
class StatementExportPrecisionTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        CategoryManager.resetForTesting()
    }

    @Test
    fun `MoneyMath precision avoids IEEE 754 float drift in CSV and PDF summary`() {
        val txs = listOf(
            Transaction(
                id = "t1",
                type = TransactionType.INCOME,
                amount = 100.33,
                category = "Sales",
                accountCode = "cash",
                date = "2026-12-01",
                periodId = "p1"
            ),
            Transaction(
                id = "t2",
                type = TransactionType.INCOME,
                amount = 200.33,
                category = "Sales",
                accountCode = "bkash",
                date = "2026-12-02",
                periodId = "p1"
            ),
            Transaction(
                id = "t3",
                type = TransactionType.INCOME,
                amount = 0.34,
                category = "Bonus",
                accountCode = "cash",
                date = "2026-12-03",
                periodId = "p1"
            ),
            Transaction(
                id = "e1",
                type = TransactionType.EXPENSE,
                amount = 19.99,
                category = "Food",
                accountCode = "cash",
                date = "2026-12-04",
                periodId = "p1"
            ),
            Transaction(
                id = "e2",
                type = TransactionType.EXPENSE,
                amount = 0.01,
                category = "Fee",
                accountCode = "bkash",
                date = "2026-12-05",
                periodId = "p1"
            )
        )

        val summary = StatementExportService.calculateSummary(txs)
        assertEquals(0.0, summary.openingBalance, 0.0)
        assertEquals(301.00, summary.earnedIncome, 0.0)
        assertEquals(20.00, summary.totalExpense, 0.0)
        assertEquals(281.00, summary.netSaved, 0.0)
        assertEquals(281.00, summary.availableBalance, 0.0)

        val csvText = StatementExportService.generateCsv(context, txs, "December 2026", isBengali = false)
            .readText(Charsets.UTF_8)
        assertTrue(csvText.contains("# Opening Balance,0.00"))
        assertTrue(csvText.contains("# Earned Income,301.00"))
        assertTrue(csvText.contains("# Total Expense,20.00"))
        assertTrue(csvText.contains("# Net Saved,281.00"))
        assertTrue(csvText.contains("# Available Balance,281.00"))

        val pdfFile = StatementExportService.generatePdf(
            context = context,
            transactions = txs,
            periodLabel = "December 2026",
            isBengali = false
        )
        assertTrue(pdfFile.exists() && pdfFile.length() > 0L)
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("Opening Bal."))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("Earned Income"))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("Total Expense"))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("Available Bal."))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.any { it.contains("301") })
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.any { it.contains("281") })
    }

    @Test
    fun `opening balance is exported separately from earned income and excluded from income totals`() {
        val txs = listOf(
            Transaction(
                id = "cf_p2",
                type = TransactionType.OPENING_BALANCE,
                amount = 1000.0,
                category = AccountingPeriodRepository.CARRY_FORWARD_CATEGORY,
                accountCode = AccountingPeriodRepository.CARRY_FORWARD_ACCOUNT,
                date = "2026-12-01",
                description = "Previous Month Balance Carry Forward",
                isSynced = false,
                syncStatus = SyncStatus.LOCAL_ONLY,
                periodId = "p2",
                isCarryForward = true,
                sourcePeriodId = "p1"
            ),
            Transaction(
                id = "inc1",
                type = TransactionType.INCOME,
                amount = 5000.0,
                category = "Salary",
                accountCode = "bank",
                date = "2026-12-05",
                description = "Monthly Salary",
                periodId = "p2"
            ),
            Transaction(
                id = "exp1",
                type = TransactionType.EXPENSE,
                amount = 1200.0,
                category = "Food",
                accountCode = "cash",
                date = "2026-12-08",
                description = "Groceries",
                periodId = "p2"
            )
        )

        val summary = StatementExportService.calculateSummary(txs)
        assertEquals(1000.0, summary.openingBalance, 0.001)
        assertEquals(5000.0, summary.earnedIncome, 0.001)
        assertEquals(1200.0, summary.totalExpense, 0.001)
        assertEquals(3800.0, summary.netSaved, 0.001)
        assertEquals(4800.0, summary.availableBalance, 0.001)

        // Compare against AccountingPeriodRepository formula to ensure 100% UI agreement
        val repoMetrics = AccountingPeriodRepository.computePeriodMetrics(txs)
        assertEquals(MoneyMath.toBdt(repoMetrics.openingPoisha), summary.openingBalance, 0.0)
        assertEquals(MoneyMath.toBdt(repoMetrics.earnedIncomePoisha), summary.earnedIncome, 0.0)
        assertEquals(MoneyMath.toBdt(repoMetrics.expensePoisha), summary.totalExpense, 0.0)
        assertEquals(MoneyMath.toBdt(repoMetrics.availableBalancePoisha), summary.availableBalance, 0.0)

        val csvText = StatementExportService.generateCsv(context, txs, "December 2026", isBengali = false)
            .readText(Charsets.UTF_8)
        assertTrue(csvText.contains("2026-12-01,Opening Balance,Opening Balance,ALL,1000.00,Previous Month Balance Carry Forward"))
        assertTrue(csvText.contains("# Opening Balance,1000.00"))
        assertTrue(csvText.contains("# Earned Income,5000.00"))
        assertTrue(csvText.contains("# Total Expense,1200.00"))
        assertTrue(csvText.contains("# Net Saved,3800.00"))
        assertTrue(csvText.contains("# Available Balance,4800.00"))

        val pdfFile = StatementExportService.generatePdf(
            context = context,
            transactions = txs,
            periodLabel = "December 2026",
            isBengali = false
        )
        assertTrue(pdfFile.exists() && pdfFile.length() > 0L)
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("1000.00"))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("5000.00"))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.contains("1200.00"))
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.any { it.contains("4,800") })
        assertTrue(ShadowWorkingPdfDocument.drawnTexts.any { it.contains("1,000") })
    }

    @Test
    fun `accounting period filter captures continued multi month period while calendar filter scopes dates`() {
        val continuedPeriodTxs = listOf(
            Transaction(
                id = "nov_1",
                type = TransactionType.INCOME,
                amount = 2000.0,
                category = "Freelance",
                accountCode = "bkash",
                date = "2026-11-28",
                periodId = "p_continued"
            ),
            Transaction(
                id = "dec_1",
                type = TransactionType.EXPENSE,
                amount = 450.50,
                category = "Bills",
                accountCode = "nagad",
                date = "2026-12-03",
                periodId = "p_continued"
            ),
            Transaction(
                id = "other_period",
                type = TransactionType.INCOME,
                amount = 9999.0,
                category = "Salary",
                accountCode = "bank",
                date = "2026-10-15",
                periodId = "p_archived_oct"
            )
        )

        val periodCsv = StatementExportService.generateCsv(
            context = context,
            transactions = continuedPeriodTxs,
            periodLabel = "Nov-Dec Continued",
            isBengali = false,
            periodId = "p_continued"
        ).readText(Charsets.UTF_8)

        assertTrue(periodCsv.contains("# Earned Income,2000.00"))
        assertTrue(periodCsv.contains("# Total Expense,450.50"))
        assertTrue(periodCsv.contains("# Available Balance,1549.50"))
        assertFalse(periodCsv.contains("9999.00"))

        val decOnlyCsv = StatementExportService.generateCsv(
            context = context,
            transactions = continuedPeriodTxs,
            periodLabel = "December 2026",
            isBengali = false,
            startDate = "2026-12-01",
            endDate = "2026-12-31"
        ).readText(Charsets.UTF_8)

        assertTrue(decOnlyCsv.contains("# Earned Income,0.00"))
        assertTrue(decOnlyCsv.contains("# Total Expense,450.50"))
        assertTrue(decOnlyCsv.contains("# Available Balance,-450.50"))
        assertFalse(decOnlyCsv.contains("2026-11-28"))
    }

    @Test
    fun `transfers and PENDING_DELETE excluded from totals while descriptions accounts and categories preserved`() {
        val txs = listOf(
            Transaction(
                id = "inc",
                type = TransactionType.INCOME,
                amount = 3000.0,
                category = "Salary",
                accountCode = "bank",
                date = "2026-12-01",
                description = "Main salary, Q4",
                periodId = "p1"
            ),
            Transaction(
                id = "trf",
                type = TransactionType.TRANSFER,
                amount = 1000.0,
                category = "Transfer",
                accountCode = "bank",
                toAccountCode = "bkash",
                date = "2026-12-02",
                description = "Cash out to bKash",
                periodId = "p1"
            ),
            Transaction(
                id = "del",
                type = TransactionType.EXPENSE,
                amount = 777.0,
                category = "Shopping",
                accountCode = "cash",
                date = "2026-12-03",
                description = "Deleted mistake",
                syncStatus = SyncStatus.PENDING_DELETE,
                periodId = "p1"
            ),
            Transaction(
                id = "exp",
                type = TransactionType.EXPENSE,
                amount = 500.0,
                category = "Food",
                accountCode = "bkash",
                date = "2026-12-04",
                description = "Dinner",
                periodId = "p1"
            )
        )

        val csvText = StatementExportService.generateCsv(context, txs, "December 2026", isBengali = false)
            .readText(Charsets.UTF_8)

        assertTrue(csvText.contains("# Earned Income,3000.00"))
        assertTrue(csvText.contains("# Total Expense,500.00"))
        assertTrue(csvText.contains("# Available Balance,2500.00"))

        assertFalse(csvText.contains("Deleted mistake"))
        assertTrue(csvText.contains("Cash out to bKash"))
        assertTrue(csvText.contains("\"Main salary, Q4\""))
        assertTrue("Expected row missing in CSV:\n$csvText", csvText.contains("2026-12-04,Expense,Food & Dining,bkash,500.00,Dinner"))

        // Also confirm summary footer lines are safely ignored as summary rows if CSV is fed to DataImportService
        csvText.lines().filter { it.startsWith("# ") }.forEach { line ->
            val cols = DataImportService.parseCsvLine(line)
            assertTrue("Summary footer line must be filtered on import: $line", DataImportService.isSummaryOrHeaderRow(cols))
        }
    }
}
