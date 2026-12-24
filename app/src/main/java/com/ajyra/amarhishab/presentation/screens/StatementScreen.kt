package com.ajyra.amarhishab.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.data.service.StatementExportService
import com.ajyra.amarhishab.presentation.components.AmarMetricTile
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatementFilterMode(val labelEn: String, val labelBn: String) {
    SPECIFIC_DATE("Specific Date", "নির্দিষ্ট তারিখ"),
    DATE_TO_DATE("Date-to-Date", "তারিখ থেকে তারিখ"),
    SPECIFIC_MONTH("Specific Month", "নির্দিষ্ট মাস"),
    MONTH_TO_MONTH("Month-to-Month", "মাস থেকে মাস"),
    SPECIFIC_YEAR("Specific Year", "নির্দিষ্ট বছর"),
    YEAR_TO_YEAR("Year-to-Year", "বছর থেকে বছর"),
    CUSTOM_RANGE("Custom Range", "কাস্টম রেঞ্জ")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatementScreen(
    transactionsViewModel: TransactionsViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allTransactions by transactionsViewModel.allTransactions.collectAsState(initial = emptyList())
    val accounts by transactionsViewModel.accounts.collectAsState()

    var selectedMode by remember { mutableStateOf(StatementFilterMode.SPECIFIC_MONTH) }

    val todayStr = remember { DateUtils.todayDateString() }
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val currentMonth = remember { Calendar.getInstance().get(Calendar.MONTH) + 1 }

    // Filter values state
    var specificDate by remember { mutableStateOf(todayStr) }
    var startDateText by remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time))
    }
    var endDateText by remember { mutableStateOf(todayStr) }

    var selectedYear by remember { mutableStateOf(currentYear.toString()) }
    var startYear by remember { mutableStateOf((currentYear - 1).toString()) }
    var endYear by remember { mutableStateOf(currentYear.toString()) }

    var selectedMonthNum by remember { mutableStateOf(currentMonth) }
    var startMonthNum by remember { mutableStateOf(1) }
    var endMonthNum by remember { mutableStateOf(currentMonth) }

    var isExportingPdf by remember { mutableStateOf(false) }
    var isExportingCsv by remember { mutableStateOf(false) }

    // Computed effective date range
    val (effectiveStartDate, effectiveEndDate, periodLabel) = remember(
        selectedMode, specificDate, startDateText, endDateText,
        selectedYear, startYear, endYear, selectedMonthNum, startMonthNum, endMonthNum
    ) {
        when (selectedMode) {
            StatementFilterMode.SPECIFIC_DATE -> {
                Triple(specificDate, specificDate, specificDate)
            }
            StatementFilterMode.DATE_TO_DATE, StatementFilterMode.CUSTOM_RANGE -> {
                Triple(startDateText, endDateText, "$startDateText to $endDateText")
            }
            StatementFilterMode.SPECIFIC_MONTH -> {
                val yr = selectedYear.toIntOrNull() ?: currentYear
                val mStr = if (selectedMonthNum < 10) "0$selectedMonthNum" else "$selectedMonthNum"
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, yr)
                    set(Calendar.MONTH, selectedMonthNum - 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val sDate = "$yr-$mStr-01"
                val eDate = "$yr-$mStr-$lastDay"
                Triple(sDate, eDate, SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time))
            }
            StatementFilterMode.MONTH_TO_MONTH -> {
                val yr = selectedYear.toIntOrNull() ?: currentYear
                val sMStr = if (startMonthNum < 10) "0$startMonthNum" else "$startMonthNum"
                val eMStr = if (endMonthNum < 10) "0$endMonthNum" else "$endMonthNum"

                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, yr)
                    set(Calendar.MONTH, endMonthNum - 1)
                }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val sDate = "$yr-$sMStr-01"
                val eDate = "$yr-$eMStr-$lastDay"
                Triple(sDate, eDate, "Months $startMonthNum - $endMonthNum, $yr")
            }
            StatementFilterMode.SPECIFIC_YEAR -> {
                val yr = selectedYear.toIntOrNull() ?: currentYear
                Triple("$yr-01-01", "$yr-12-31", "Year $yr")
            }
            StatementFilterMode.YEAR_TO_YEAR -> {
                val sYr = startYear.toIntOrNull() ?: (currentYear - 1)
                val eYr = endYear.toIntOrNull() ?: currentYear
                Triple("$sYr-01-01", "$eYr-12-31", "Years $sYr - $eYr")
            }
        }
    }

    // Filter transactions in range
    val filteredTransactions = remember(allTransactions, effectiveStartDate, effectiveEndDate) {
        allTransactions.filter { tx ->
            tx.date in effectiveStartDate..effectiveEndDate
        }
    }

    val statementSummary = remember(filteredTransactions) {
        StatementExportService.calculateSummary(filteredTransactions)
    }
    val totalIncome = statementSummary.earnedIncome
    val totalExpense = statementSummary.totalExpense
    val netBalance = statementSummary.availableBalance

    val colors = AmarTheme.colors
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.borderSubtle,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "স্টেটমেন্ট ডাউনলোড" else "Download Statement",
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode Selector Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isBengali) "ফিল্টার নির্বাচন করুন" else "Select Statement Period Filter",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatementFilterMode.entries.forEach { mode ->
                        val isSelected = selectedMode == mode
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedMode = mode },
                            label = { Text(if (isBengali) mode.labelBn else mode.labelEn) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = colors.borderSubtle,
                                selectedBorderColor = colors.primary
                            )
                        )
                    }
                }
            }

            // Input Fields Based on Filter Mode
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.lg),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedMode) {
                        StatementFilterMode.SPECIFIC_DATE -> {
                            OutlinedTextField(
                                value = specificDate,
                                onValueChange = { specificDate = it },
                                textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                label = { Text(if (isBengali) "তারিখ (YYYY-MM-DD)" else "Specific Date (YYYY-MM-DD)") },
                                leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, tint = colors.primary) },
                                singleLine = true,
                                shape = RoundedCornerShape(AmarRadius.md),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("filter_specific_date")
                            )
                        }

                        StatementFilterMode.DATE_TO_DATE, StatementFilterMode.CUSTOM_RANGE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = startDateText,
                                    onValueChange = { startDateText = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "শুরুর তারিখ" else "From Date") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("filter_start_date")
                                )
                                OutlinedTextField(
                                    value = endDateText,
                                    onValueChange = { endDateText = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "শেষের তারিখ" else "To Date") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("filter_end_date")
                                )
                            }
                        }

                        StatementFilterMode.SPECIFIC_MONTH -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = selectedMonthNum.toString(),
                                    onValueChange = { selectedMonthNum = it.toIntOrNull()?.coerceIn(1, 12) ?: 1 },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "মাস (১-১২)" else "Month (1-12)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("filter_month_num")
                                )
                                OutlinedTextField(
                                    value = selectedYear,
                                    onValueChange = { selectedYear = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "বছর" else "Year") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).testTag("filter_year_num")
                                )
                            }
                        }

                        StatementFilterMode.MONTH_TO_MONTH -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = startMonthNum.toString(),
                                        onValueChange = { startMonthNum = it.toIntOrNull()?.coerceIn(1, 12) ?: 1 },
                                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                        label = { Text(if (isBengali) "শুরুর মাস" else "From Month") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = endMonthNum.toString(),
                                        onValueChange = { endMonthNum = it.toIntOrNull()?.coerceIn(1, 12) ?: 12 },
                                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                        label = { Text(if (isBengali) "শেষের মাস" else "To Month") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = selectedYear,
                                    onValueChange = { selectedYear = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "বছর" else "Year") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        StatementFilterMode.SPECIFIC_YEAR -> {
                            OutlinedTextField(
                                value = selectedYear,
                                onValueChange = { selectedYear = it },
                                textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                label = { Text(if (isBengali) "বছর (YYYY)" else "Specific Year (YYYY)") },
                                leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.primary) },
                                singleLine = true,
                                shape = RoundedCornerShape(AmarRadius.md),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        StatementFilterMode.YEAR_TO_YEAR -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = startYear,
                                    onValueChange = { startYear = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "শুরুর বছর" else "From Year") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = endYear,
                                    onValueChange = { endYear = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                    label = { Text(if (isBengali) "শেষের বছর" else "To Year") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Summary Card Preview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.lg),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBengali) "নির্বাচিত সময়সীমা" else "Selected Period",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        AmarStatusBadge(
                            text = "${filteredTransactions.size} ${if (isBengali) "টি লেনদেন" else "Transactions"}",
                            accentColor = colors.primary
                        )
                    }

                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = colors.textSecondary
                    )

                    val stmtFontScale = LocalDensity.current.fontScale
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        if (maxWidth < 340.dp || stmtFontScale >= 1.3f) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AmarMetricTile(
                                        label = if (isBengali) "মোট আয়" else "Income",
                                        value = CurrencyFormatter.format(totalIncome, isBengali),
                                        valueColor = colors.positive,
                                        containerColor = colors.surfaceSubtle,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AmarMetricTile(
                                        label = if (isBengali) "মোট ব্যয়" else "Expense",
                                        value = CurrencyFormatter.format(totalExpense, isBengali),
                                        valueColor = colors.negative,
                                        containerColor = colors.surfaceSubtle,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                AmarMetricTile(
                                    label = if (isBengali) "নীট ব্যালেন্স" else "Net",
                                    value = CurrencyFormatter.format(netBalance, isBengali),
                                    valueColor = if (netBalance >= 0) colors.positive else colors.negative,
                                    containerColor = colors.surfaceSubtle,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmarMetricTile(
                                    label = if (isBengali) "মোট আয়" else "Income",
                                    value = CurrencyFormatter.format(totalIncome, isBengali),
                                    valueColor = colors.positive,
                                    containerColor = colors.surfaceSubtle,
                                    modifier = Modifier.weight(1f)
                                )
                                AmarMetricTile(
                                    label = if (isBengali) "মোট ব্যয়" else "Expense",
                                    value = CurrencyFormatter.format(totalExpense, isBengali),
                                    valueColor = colors.negative,
                                    containerColor = colors.surfaceSubtle,
                                    modifier = Modifier.weight(1f)
                                )
                                AmarMetricTile(
                                    label = if (isBengali) "নীট ব্যালেন্স" else "Net",
                                    value = CurrencyFormatter.format(netBalance, isBengali),
                                    valueColor = if (netBalance >= 0) colors.positive else colors.negative,
                                    containerColor = colors.surfaceSubtle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action Buttons
            Button(
                onClick = {
                    if (isExportingPdf || isExportingCsv) return@Button
                    isExportingPdf = true
                    scope.launch {
                        try {
                            val pdfFile = withContext(Dispatchers.IO) {
                                StatementExportService.generatePdf(
                                    context = context,
                                    transactions = filteredTransactions,
                                    periodLabel = periodLabel,
                                    totalIncome = statementSummary.earnedIncome,
                                    totalExpense = statementSummary.totalExpense,
                                    netBalance = statementSummary.availableBalance,
                                    isBengali = isBengali,
                                    openingBalance = statementSummary.openingBalance,
                                    accounts = accounts
                                )
                            }
                            StatementExportService.shareFile(
                                context = context,
                                file = pdfFile,
                                mimeType = "application/pdf",
                                title = "Amar Hishab PDF Statement"
                            )
                        } catch (e: Exception) {
                            Toast.makeText(context, "PDF generation failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            isExportingPdf = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("download_pdf_button"),
                enabled = !isExportingPdf && !isExportingCsv,
                shape = RoundedCornerShape(AmarRadius.md),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                if (isExportingPdf) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBengali) "PDF হিসেবে ডাউনলোড করুন" else "Download as PDF",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (isExportingPdf || isExportingCsv) return@OutlinedButton
                    isExportingCsv = true
                    scope.launch {
                        try {
                            val csvFile = withContext(Dispatchers.IO) {
                                StatementExportService.generateCsv(
                                    context = context,
                                    transactions = filteredTransactions,
                                    periodLabel = periodLabel,
                                    isBengali = isBengali,
                                    accounts = accounts
                                )
                            }
                            StatementExportService.shareFile(
                                context = context,
                                file = csvFile,
                                mimeType = "text/csv",
                                title = "Amar Hishab CSV Statement"
                            )
                        } catch (e: Exception) {
                            Toast.makeText(context, "CSV generation failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            isExportingCsv = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("download_csv_button"),
                enabled = !isExportingPdf && !isExportingCsv,
                shape = RoundedCornerShape(AmarRadius.md),
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong)
            ) {
                if (isExportingCsv) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
                } else {
                    Icon(imageVector = Icons.Default.Download, contentDescription = null, tint = colors.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBengali) "CSV হিসেবে ডাউনলোড করুন" else "Download as CSV",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
