package com.ajyra.amarhishab.data.service

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.MoneyMath
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StatementSummary(
    val openingBalance: Double,
    val earnedIncome: Double,
    val totalExpense: Double,
    val netSaved: Double,
    val availableBalance: Double
)

data class StatementExportPayload(
    val visibleTransactions: List<Transaction>,
    val summary: StatementSummary,
    val periodLabel: String
)

data class StatementExportRow(
    val date: String,
    val csvTypeLabel: String,
    val pdfTypeLabel: String,
    val categoryName: String,
    val accountCode: String,
    val formattedAmount: String,
    val note: String,
    val isOpeningBalance: Boolean,
    val transactionType: TransactionType
)

data class PdfStatementSummaryCard(
    val title: String,
    val formattedValue: String,
    val rawAmount: Double
)

data class StatementRenderModel(
    val periodLabel: String,
    val subtitle: String,
    val summaryCards: List<PdfStatementSummaryCard>,
    val rows: List<StatementExportRow>,
    val payload: StatementExportPayload
)

object StatementExportService {

    fun calculateSummary(transactions: List<Transaction>): StatementSummary {
        val metrics = AccountingPeriodRepository.computePeriodMetrics(transactions)
        return StatementSummary(
            openingBalance = MoneyMath.toBdt(metrics.openingPoisha),
            earnedIncome = MoneyMath.toBdt(metrics.earnedIncomePoisha),
            totalExpense = MoneyMath.toBdt(metrics.expensePoisha),
            netSaved = MoneyMath.toBdt(metrics.savedPoisha),
            availableBalance = MoneyMath.toBdt(metrics.availableBalancePoisha)
        )
    }

    fun filterForCalendarRange(
        transactions: List<Transaction>,
        startDate: String,
        endDate: String
    ): List<Transaction> {
        return transactions.filter { tx ->
            tx.syncStatus != SyncStatus.PENDING_DELETE &&
                tx.date >= startDate &&
                tx.date <= endDate
        }
    }

    fun filterForAccountingPeriod(
        transactions: List<Transaction>,
        periodId: String
    ): List<Transaction> {
        return transactions.filter { tx ->
            tx.syncStatus != SyncStatus.PENDING_DELETE &&
                tx.periodId == periodId
        }
    }

    fun prepareExportPayload(
        transactions: List<Transaction>,
        periodLabel: String,
        periodId: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): StatementExportPayload {
        val filtered = when {
            !periodId.isNullOrBlank() -> filterForAccountingPeriod(transactions, periodId)
            !startDate.isNullOrBlank() && !endDate.isNullOrBlank() ->
                filterForCalendarRange(transactions, startDate, endDate)
            else -> transactions.filter { it.syncStatus != SyncStatus.PENDING_DELETE }
        }
        val summary = calculateSummary(filtered)
        return StatementExportPayload(
            visibleTransactions = filtered,
            summary = summary,
            periodLabel = periodLabel
        )
    }

    fun buildRenderModel(
        context: Context,
        transactions: List<Transaction>,
        periodLabel: String,
        isBengali: Boolean,
        totalIncomeOverride: Double? = null,
        totalExpenseOverride: Double? = null,
        netBalanceOverride: Double? = null,
        openingBalanceOverride: Double? = null,
        periodId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        accounts: List<FinancialAccount> = emptyList()
    ): StatementRenderModel {
        val payload = prepareExportPayload(
            transactions = transactions,
            periodLabel = periodLabel,
            periodId = periodId,
            startDate = startDate,
            endDate = endDate
        )
        val computed = payload.summary
        val resolvedOpening = openingBalanceOverride?.let { MoneyMath.normalizeBdt(it) } ?: computed.openingBalance
        val resolvedEarnedIncome = totalIncomeOverride?.let { MoneyMath.normalizeBdt(it) } ?: computed.earnedIncome
        val resolvedExpense = totalExpenseOverride?.let { MoneyMath.normalizeBdt(it) } ?: computed.totalExpense
        val resolvedAvailable = netBalanceOverride?.let { MoneyMath.normalizeBdt(it) } ?: computed.availableBalance

        val categoryManager = CategoryManager.getInstance(context)
        val rows = payload.visibleTransactions.map { tx ->
            val isOpening = tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE
            val csvType = when {
                isOpening -> if (isBengali) "প্রারম্ভিক স্থিতি" else "Opening Balance"
                tx.type == TransactionType.INCOME -> if (isBengali) "আয়" else "Income"
                tx.type == TransactionType.EXPENSE -> if (isBengali) "ব্যয়" else "Expense"
                tx.type == TransactionType.TRANSFER -> if (isBengali) "স্থানান্তর" else "Transfer"
                else -> if (isBengali) "অজানা" else "Unknown"
            }
            val pdfType = when {
                isOpening -> if (isBengali) "প্রারম্ভিক" else "Opening"
                tx.type == TransactionType.INCOME -> if (isBengali) "আয়" else "Income"
                tx.type == TransactionType.EXPENSE -> if (isBengali) "ব্যয়" else "Expense"
                tx.type == TransactionType.TRANSFER -> if (isBengali) "ট্রান্সফার" else "Transfer"
                else -> if (isBengali) "অজানা" else "Unknown"
            }
            val catName = if (isOpening) {
                if (isBengali) "প্রারম্ভিক স্থিতি" else "Opening Balance"
            } else {
                categoryManager.getCategoryDisplayName(tx.category, isBengali)
            }

            val accountLabel = if (isOpening) {
                tx.accountCode
            } else if (accounts.isNotEmpty()) {
                FinancialAccountRepository.resolveAccountDisplayName(tx.accountCode, accounts, isBengali)
            } else {
                tx.accountCode
            }

            StatementExportRow(
                date = tx.date,
                csvTypeLabel = csvType,
                pdfTypeLabel = pdfType,
                categoryName = catName,
                accountCode = accountLabel,
                formattedAmount = formatBdt(tx.amount),
                note = tx.description ?: "",
                isOpeningBalance = isOpening,
                transactionType = tx.type
            )
        }

        val cards = listOf(
            PdfStatementSummaryCard(
                title = if (isBengali) "প্রারম্ভিক স্থিতি" else "Opening Bal.",
                formattedValue = CurrencyFormatter.format(resolvedOpening, false),
                rawAmount = resolvedOpening
            ),
            PdfStatementSummaryCard(
                title = if (isBengali) "অর্জিত আয়" else "Earned Income",
                formattedValue = CurrencyFormatter.format(resolvedEarnedIncome, false),
                rawAmount = resolvedEarnedIncome
            ),
            PdfStatementSummaryCard(
                title = if (isBengali) "মোট ব্যয়" else "Total Expense",
                formattedValue = CurrencyFormatter.format(resolvedExpense, false),
                rawAmount = resolvedExpense
            ),
            PdfStatementSummaryCard(
                title = if (isBengali) "উপলব্ধ ব্যালেন্স" else "Available Bal.",
                formattedValue = CurrencyFormatter.format(resolvedAvailable, false),
                rawAmount = resolvedAvailable
            )
        )

        return StatementRenderModel(
            periodLabel = periodLabel,
            subtitle = if (isBengali) "আর্থিক হিসাব বিবরণী" else "Financial Statement",
            summaryCards = cards,
            rows = rows,
            payload = payload
        )
    }

    fun generateCsv(
        context: Context,
        transactions: List<Transaction>,
        periodLabel: String,
        isBengali: Boolean,
        periodId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        accounts: List<FinancialAccount> = emptyList()
    ): File {
        val model = buildRenderModel(
            context = context,
            transactions = transactions,
            periodLabel = periodLabel,
            isBengali = isBengali,
            periodId = periodId,
            startDate = startDate,
            endDate = endDate,
            accounts = accounts
        )
        val summary = model.payload.summary

        val fileName = "AmarHishab_Statement_${System.currentTimeMillis()}.csv"
        val file = File(context.cacheDir, fileName)

        FileOutputStream(file).use { fos ->
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.append("# Amar Hishab Financial Statement\n")
                writer.append("# Period: ").append(periodLabel).append("\n")
                writer.append("# Generated on: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())).append("\n\n")

                val headers = if (isBengali) {
                    listOf("তারিখ", "ধরন", "ক্যাটাগরি", "অ্যাকাউন্ট", "পরিমাণ (টাকা)", "বিবরণ")
                } else {
                    listOf("Date", "Type", "Category", "Account", "Amount (BDT)", "Note/Description")
                }
                writer.append(headers.joinToString(",") { escapeCsv(it) }).append("\n")

                for (row in model.rows) {
                    val csvRow = listOf(
                        row.date,
                        row.csvTypeLabel,
                        row.categoryName,
                        row.accountCode,
                        row.formattedAmount,
                        row.note
                    )
                    writer.append(csvRow.joinToString(",") { escapeCsv(it) }).append("\n")
                }

                writer.append("\n")
                writer.append(if (isBengali) "# প্রারম্ভিক স্থিতি," else "# Opening Balance,")
                    .append(formatBdt(summary.openingBalance)).append("\n")
                writer.append(if (isBengali) "# অর্জিত আয়," else "# Earned Income,")
                    .append(formatBdt(summary.earnedIncome)).append("\n")
                writer.append(if (isBengali) "# মোট ব্যয়," else "# Total Expense,")
                    .append(formatBdt(summary.totalExpense)).append("\n")
                writer.append(if (isBengali) "# নীট সঞ্চয়," else "# Net Saved,")
                    .append(formatBdt(summary.netSaved)).append("\n")
                writer.append(if (isBengali) "# উপলব্ধ ব্যালেন্স," else "# Available Balance,")
                    .append(formatBdt(summary.availableBalance)).append("\n")
            }
        }
        return file
    }

    private fun formatBdt(amount: Double): String =
        String.format(Locale.US, "%.2f", MoneyMath.normalizeBdt(amount))

    private fun escapeCsv(value: String): String {
        var str = value.replace("\"", "\"\"")
        if (str.contains(",") || str.contains("\"") || str.contains("\n") || str.contains("\r")) {
            str = "\"$str\""
        }
        return str
    }

    fun generatePdf(
        context: Context,
        transactions: List<Transaction>,
        periodLabel: String,
        totalIncome: Double? = null,
        totalExpense: Double? = null,
        netBalance: Double? = null,
        isBengali: Boolean,
        openingBalance: Double? = null,
        periodId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        accounts: List<FinancialAccount> = emptyList()
    ): File {
        val model = buildRenderModel(
            context = context,
            transactions = transactions,
            periodLabel = periodLabel,
            isBengali = isBengali,
            totalIncomeOverride = totalIncome,
            totalExpenseOverride = totalExpense,
            netBalanceOverride = netBalance,
            openingBalanceOverride = openingBalance,
            periodId = periodId,
            startDate = startDate,
            endDate = endDate,
            accounts = accounts
        )

        val document = PdfDocument()

        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        val titlePaint = Paint().apply {
            color = Color.rgb(32, 42, 69)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val subPaint = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9.5f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }

        val cardBgPaint = Paint().apply {
            color = Color.rgb(246, 247, 250)
            isAntiAlias = true
        }

        val textPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }

        val boldTextPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val headerPaint = Paint().apply {
            color = Color.rgb(32, 42, 69)
            isAntiAlias = true
        }

        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val linePaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 0.8f
            isAntiAlias = true
        }

        val greenPaint = Paint().apply {
            color = Color.rgb(0, 137, 123)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val redPaint = Paint().apply {
            color = Color.rgb(229, 57, 53)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val openingPaint = Paint().apply {
            color = Color.rgb(30, 136, 229)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val rowHeight = 22f
        val colX = floatArrayOf(
            margin,
            margin + 65f,
            margin + 125f,
            margin + 225f,
            margin + 295f,
            pageWidth - margin - 85f
        )

        val rowsPerPageContinuation = 30
        val rowsPageOne = 18

        var pageIndex = 0
        var currentTxIndex = 0
        val totalTransactions = model.rows.size

        while (currentTxIndex < totalTransactions || pageIndex == 0) {
            pageIndex++
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex).create()
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var y = margin

            if (pageIndex == 1) {
                canvas.drawText("AMAR HISHAB", margin, y + 16f, titlePaint)
                canvas.drawText(model.subtitle, margin, y + 30f, subPaint)

                val genDate = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
                val genText = (if (isBengali) "তৈরি: " else "Generated: ") + genDate
                val genWidth = subPaint.measureText(genText)
                canvas.drawText(genText, pageWidth - margin - genWidth, y + 16f, subPaint)

                val periodText = (if (isBengali) "সময়সীমা: " else "Period: ") + periodLabel
                val periodWidth = subPaint.measureText(periodText)
                canvas.drawText(periodText, pageWidth - margin - periodWidth, y + 30f, subPaint)

                y += 45f

                // 4 Summary Cards separating Opening Balance from Earned Income
                val cardGap = 6f
                val cardWidth = (pageWidth - 2 * margin - 3 * cardGap) / 4f
                val cardHeight = 52f

                model.summaryCards.forEachIndexed { idx, card ->
                    val cx = margin + idx * (cardWidth + cardGap)
                    canvas.drawRoundRect(RectF(cx, y, cx + cardWidth, y + cardHeight), 8f, 8f, cardBgPaint)
                    canvas.drawText(card.title, cx + 8f, y + 18f, subPaint)
                    val valuePaint = when (idx) {
                        0 -> openingPaint
                        1 -> greenPaint
                        2 -> redPaint
                        else -> if (card.rawAmount >= 0.0) greenPaint else redPaint
                    }
                    canvas.drawText(card.formattedValue, cx + 8f, y + 38f, valuePaint)
                }

                y += cardHeight + 20f
            } else {
                canvas.drawText("Amar Hishab - Financial Statement (Continued)", margin, y + 12f, subPaint)
                canvas.drawText("Period: $periodLabel", pageWidth - margin - 150f, y + 12f, subPaint)
                y += 24f
            }

            // Table Header Bar
            canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 22f), 4f, 4f, headerPaint)
            val headerY = y + 14f
            canvas.drawText(if (isBengali) "তারিখ" else "Date", colX[0] + 4f, headerY, headerTextPaint)
            canvas.drawText(if (isBengali) "ধরন" else "Type", colX[1], headerY, headerTextPaint)
            canvas.drawText(if (isBengali) "খাত" else "Category", colX[2], headerY, headerTextPaint)
            canvas.drawText(if (isBengali) "অ্যাকাউন্ট" else "Account", colX[3], headerY, headerTextPaint)
            canvas.drawText(if (isBengali) "বিবরণ" else "Note", colX[4], headerY, headerTextPaint)
            canvas.drawText(if (isBengali) "টাকা" else "Amount", colX[5], headerY, headerTextPaint)

            y += 26f

            val maxRows = if (pageIndex == 1) rowsPageOne else rowsPerPageContinuation
            var rowsOnThisPage = 0

            if (totalTransactions == 0) {
                canvas.drawText(
                    if (isBengali) "নির্বাচিত সময়ে কোনো লেনদেন পাওয়া যায়নি।" else "No transactions found for the selected period.",
                    margin + 10f,
                    y + 18f,
                    subPaint
                )
            } else {
                while (currentTxIndex < totalTransactions && rowsOnThisPage < maxRows) {
                    val row = model.rows[currentTxIndex]
                    val rowY = y + 14f

                    if (rowsOnThisPage % 2 == 1) {
                        canvas.drawRect(RectF(margin, y, pageWidth - margin, y + rowHeight), cardBgPaint)
                    }

                    canvas.drawText(row.date, colX[0] + 4f, rowY, textPaint)

                    val typeP = when {
                        row.isOpeningBalance -> openingPaint
                        row.transactionType == TransactionType.INCOME -> greenPaint
                        row.transactionType == TransactionType.EXPENSE -> redPaint
                        else -> textPaint
                    }
                    canvas.drawText(row.pdfTypeLabel, colX[1], rowY, typeP)

                    val clippedCat = if (row.categoryName.length > 18) row.categoryName.substring(0, 16) + ".." else row.categoryName
                    canvas.drawText(clippedCat, colX[2], rowY, boldTextPaint)

                    canvas.drawText(row.accountCode, colX[3], rowY, textPaint)

                    val noteStr = row.note.ifBlank { "-" }
                    val clippedNote = if (noteStr.length > 22) noteStr.substring(0, 20) + ".." else noteStr
                    canvas.drawText(clippedNote, colX[4], rowY, subPaint)

                    canvas.drawText(row.formattedAmount, colX[5], rowY, typeP)

                    canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, linePaint)

                    y += rowHeight
                    currentTxIndex++
                    rowsOnThisPage++
                }
            }

            val footerY = pageHeight - margin + 10f
            canvas.drawLine(margin, footerY - 14f, pageWidth - margin, footerY - 14f, linePaint)
            canvas.drawText("Amar Hishab • amarhishab.app", margin, footerY, subPaint)

            val pageLabel = "Page $pageIndex"
            canvas.drawText(pageLabel, pageWidth - margin - subPaint.measureText(pageLabel), footerY, subPaint)

            document.finishPage(page)

            if (currentTxIndex >= totalTransactions) break
        }

        val fileName = "AmarHishab_Statement_${System.currentTimeMillis()}.pdf"
        val file = File(context.cacheDir, fileName)
        FileOutputStream(file).use { out ->
            document.writeTo(out)
        }
        document.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String = "Share Statement") {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
