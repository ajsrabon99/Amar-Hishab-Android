package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.presentation.components.AccountingPeriodSelector
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.components.EmptyStateView
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.presentation.viewmodel.ReportMode
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import com.ajyra.amarhishab.ui.theme.AccountBkash
import com.ajyra.amarhishab.ui.theme.AccountNagad
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.EmeraldPrimary
import com.ajyra.amarhishab.ui.theme.ExpenseRed
import com.ajyra.amarhishab.ui.theme.FintechPrimary
import com.ajyra.amarhishab.ui.theme.IncomeGreen
import com.ajyra.amarhishab.ui.theme.TransferBlue
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    reportsViewModel: ReportsViewModel,
    isBengali: Boolean,
    onNavigateToDebtDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }

    val report by reportsViewModel.report.collectAsState()
    val reportMode by reportsViewModel.reportMode.collectAsState()
    val periods by reportsViewModel.periods.collectAsState()
    val selectedAccountingPeriodId by reportsViewModel.selectedAccountingPeriodId.collectAsState()
    val selectedYear by reportsViewModel.selectedYear.collectAsState()
    val selectedMonth by reportsViewModel.selectedMonth.collectAsState()
    val accounts by reportsViewModel.accounts.collectAsState()
    val debtOverview by reportsViewModel.debtOverview.collectAsState()

    val monthName = DateUtils.monthName(selectedMonth, isBengali)
    val yearString = if (isBengali) CurrencyFormatter.toBengaliDigits(selectedYear.toString()) else selectedYear.toString()

    val activePeriod = remember(periods) {
        periods.firstOrNull { it.status == AccountingPeriodEntity.STATUS_ACTIVE }
    }
    val selectedPeriodEntity = remember(periods, selectedAccountingPeriodId, activePeriod) {
        periods.firstOrNull { it.id == selectedAccountingPeriodId } ?: activePeriod ?: periods.firstOrNull()
    }

    val colors = AmarTheme.colors

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "আর্থিক রিপোর্ট" else "Financial Reports",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("reports_scroll_view"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Report Mode Selector (Accounting Period, Calendar Month, Calendar Year)
            item {
                val fontScale = LocalDensity.current.fontScale
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_period_selector"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    color = colors.surfaceCard,
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                ) {
                    val modes = listOf(
                        Triple(ReportMode.ACCOUNTING_PERIOD, "report_mode_accounting_period", if (isBengali) ReportMode.ACCOUNTING_PERIOD.titleBn else ReportMode.ACCOUNTING_PERIOD.titleEn),
                        Triple(ReportMode.CALENDAR_MONTH, "report_mode_calendar_month", if (isBengali) ReportMode.CALENDAR_MONTH.titleBn else ReportMode.CALENDAR_MONTH.titleEn),
                        Triple(ReportMode.CALENDAR_YEAR, "report_mode_calendar_year", if (isBengali) ReportMode.CALENDAR_YEAR.titleBn else ReportMode.CALENDAR_YEAR.titleEn)
                    )
                    BoxWithConstraints(modifier = Modifier.padding(4.dp)) {
                        val useFlowTabs = maxWidth < 310.dp || fontScale >= 1.3f
                        if (useFlowTabs) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                modes.forEach { (mode, tag, label) ->
                                    val isModeSelected = reportMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(AmarRadius.md))
                                            .clickable { reportsViewModel.setReportMode(mode) }
                                            .semantics { selected = isModeSelected }
                                            .testTag(tag),
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        color = if (isModeSelected) colors.primary else colors.surfaceSubtle
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isModeSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isModeSelected) Color.White else colors.textPrimary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                modes.forEach { (mode, tag, label) ->
                                    val isModeSelected = reportMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(AmarRadius.md))
                                            .clickable { reportsViewModel.setReportMode(mode) }
                                            .semantics { selected = isModeSelected }
                                            .testTag(tag),
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        color = if (isModeSelected) colors.primary else Color.Transparent
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isModeSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isModeSelected) Color.White else colors.textPrimary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Mode-Specific Selector
            item {
                when (reportMode) {
                    ReportMode.ACCOUNTING_PERIOD -> {
                        AccountingPeriodSelector(
                            periods = periods,
                            selectedPeriod = selectedPeriodEntity,
                            isBengali = isBengali,
                            onSelectPeriod = { reportsViewModel.selectAccountingPeriod(it.id) },
                            onSelectActivePeriod = { reportsViewModel.selectAccountingPeriod(null) },
                            testTagPrefix = "report_period_selector"
                        )
                    }
                    ReportMode.CALENDAR_MONTH -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_calendar_month_stepper"),
                            shape = RoundedCornerShape(AmarRadius.lg),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        if (selectedMonth <= 1) {
                                            reportsViewModel.setSelectedYear(selectedYear - 1)
                                            reportsViewModel.setSelectedMonth(12)
                                        } else {
                                            reportsViewModel.setSelectedMonth(selectedMonth - 1)
                                        }
                                    },
                                    modifier = Modifier.testTag("report_prev_month_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = if (isBengali) "পূর্ববর্তী মাস" else "Previous Month",
                                        tint = colors.textPrimary
                                    )
                                }
                                Text(
                                    text = "$monthName $yearString",
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                IconButton(
                                    onClick = {
                                        if (selectedMonth >= 12) {
                                            reportsViewModel.setSelectedYear(selectedYear + 1)
                                            reportsViewModel.setSelectedMonth(1)
                                        } else {
                                            reportsViewModel.setSelectedMonth(selectedMonth + 1)
                                        }
                                    },
                                    modifier = Modifier.testTag("report_next_month_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = if (isBengali) "পরবর্তী মাস" else "Next Month",
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                    ReportMode.CALENDAR_YEAR -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_calendar_year_stepper"),
                            shape = RoundedCornerShape(AmarRadius.lg),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { reportsViewModel.setSelectedYear(selectedYear - 1) },
                                    modifier = Modifier.testTag("report_prev_year_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = if (isBengali) "পূর্ববর্তী বছর" else "Previous Year",
                                        tint = colors.textPrimary
                                    )
                                }
                                Text(
                                    text = yearString,
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                IconButton(
                                    onClick = { reportsViewModel.setSelectedYear(selectedYear + 1) },
                                    modifier = Modifier.testTag("report_next_year_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = if (isBengali) "পরবর্তী বছর" else "Next Year",
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                AdMobBanner(
                    placement = AdPlacement.REPORTS,
                    modifier = Modifier.testTag(AdPlacement.REPORTS.testTag)
                )
            }

            // 3. Period Header Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(AmarRadius.sm))
                                    .background(colors.primarySubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val modeTitle = when (reportMode) {
                                    ReportMode.ACCOUNTING_PERIOD -> if (isBengali) "হিসাবকাল রিপোর্ট" else "Accounting Period"
                                    ReportMode.CALENDAR_MONTH -> if (isBengali) "ক্যালেন্ডার মাস ($monthName)" else "Calendar Month ($monthName)"
                                    ReportMode.CALENDAR_YEAR -> if (isBengali) "ক্যালেন্ডার বছর ($yearString)" else "Calendar Year ($yearString)"
                                }
                                Text(
                                    text = modeTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = report.periodLabel.ifBlank { "$monthName $yearString" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        AmarStatusBadge(
                            text = if (isBengali) "${report.transactionCount} টি লেনদেন" else "${report.transactionCount} txns",
                            accentColor = colors.textSecondary
                        )
                    }
                }
            }

            // 4. Overview Summary Card (Opening Balance clearly separated from Earned Income)
            item {
                val showOpeningSection = reportMode == ReportMode.ACCOUNTING_PERIOD ||
                    MoneyMath.toPoisha(report.openingBalance) != 0L

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Text(
                            text = when (reportMode) {
                                ReportMode.ACCOUNTING_PERIOD -> if (isBengali) "হিসাবকালের সারসংক্ষেপ" else "Period Financial Overview"
                                ReportMode.CALENDAR_MONTH -> if (isBengali) "মাসিক সারসংক্ষেপ" else "Calendar Month Overview"
                                ReportMode.CALENDAR_YEAR -> if (isBengali) "বার্ষিক সারসংক্ষেপ" else "Calendar Year Overview"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        if (showOpeningSection) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_opening_balance"),
                                shape = RoundedCornerShape(AmarRadius.md),
                                color = colors.infoSubtle,
                                border = BorderStroke(AmarBorderWidth.hairline, colors.info.copy(alpha = 0.30f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = colors.info,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (isBengali) "প্রারম্ভিক জের (Opening Balance)" else "Opening Balance (Carry Forward)",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = if (isBengali) "নতুন অর্জিত আয়ে যুক্ত হয় না" else "Tracked separately from earned income",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = CurrencyFormatter.format(report.openingBalance, isBengali),
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.info,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        val reportFontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val savingsColor = if (report.saved >= 0) colors.positive else colors.negative
                            if (maxWidth < 325.dp || reportFontScale >= 1.3f) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ReportMetricItem(
                                            title = if (isBengali) "অর্জিত আয়" else "Earned Income",
                                            amount = CurrencyFormatter.format(report.income, isBengali),
                                            icon = Icons.Default.ArrowDownward,
                                            color = colors.positive,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ReportMetricItem(
                                            title = if (isBengali) "মোট ব্যয়" else "Total Expense",
                                            amount = CurrencyFormatter.format(report.expense, isBengali),
                                            icon = Icons.Default.ArrowUpward,
                                            color = colors.negative,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    ReportMetricItem(
                                        title = if (isBengali) "নিট সঞ্চয়" else "Net Savings",
                                        amount = CurrencyFormatter.format(report.saved, isBengali),
                                        icon = Icons.Default.Savings,
                                        color = savingsColor,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReportMetricItem(
                                        title = if (isBengali) "অর্জিত আয়" else "Earned Income",
                                        amount = CurrencyFormatter.format(report.income, isBengali),
                                        icon = Icons.Default.ArrowDownward,
                                        color = colors.positive,
                                        modifier = Modifier.weight(1f)
                                    )

                                    ReportMetricItem(
                                        title = if (isBengali) "মোট ব্যয়" else "Total Expense",
                                        amount = CurrencyFormatter.format(report.expense, isBengali),
                                        icon = Icons.Default.ArrowUpward,
                                        color = colors.negative,
                                        modifier = Modifier.weight(1f)
                                    )

                                    ReportMetricItem(
                                        title = if (isBengali) "নিট সঞ্চয়" else "Net Savings",
                                        amount = CurrencyFormatter.format(report.saved, isBengali),
                                        icon = Icons.Default.Savings,
                                        color = savingsColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isBengali) "সঞ্চয়ের হার" else "Savings Rate (Earned)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                val rateStr = String.format("%.1f", report.savingsRate)
                                Text(
                                    text = "${if (isBengali) CurrencyFormatter.toBengaliDigits(rateStr) else rateStr}%",
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (report.savingsRate >= 0.0) colors.positive else colors.negative
                                )
                            }

                            if (showOpeningSection) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    modifier = Modifier.testTag("report_available_balance")
                                ) {
                                    Text(
                                        text = if (isBengali) "উপলব্ধ ব্যালেন্স" else "Available Balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                    Text(
                                        text = CurrencyFormatter.format(report.availableBalance, isBengali),
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = if (report.availableBalance >= 0.0) colors.accentTeal else colors.negative,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (MoneyMath.toPoisha(report.income) == 0L &&
                MoneyMath.toPoisha(report.expense) == 0L &&
                MoneyMath.toPoisha(report.openingBalance) == 0L &&
                report.transactionCount == 0
            ) {
                item {
                    EmptyStateView(
                        title = if (isBengali) "এই সময়কালে কোনো লেনদেন নেই" else "No Data for Selected Period",
                        subtitle = if (isBengali)
                            "অন্য সময়কাল পরীক্ষা করুন অথবা নতুন লেনদেন যুক্ত করুন"
                        else
                            "Try selecting a different period or record a transaction"
                    )
                }
            } else {
                // Category breakdown section (Expense)
                if (report.categoryBreakdown.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isBengali) "খাতভিত্তিক ব্যয়ের বিশ্লেষণ" else "Expense by Category",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    items(report.categoryBreakdown) { cat ->
                        val catDisplayName = categoryManager.getCategoryDisplayName(cat.category, isBengali)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = catDisplayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val percentStr = String.format("%.1f", cat.percentage)
                                    val displayPercent = if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr
                                    Text(
                                        text = "${CurrencyFormatter.format(cat.amount, isBengali)} ($displayPercent%)",
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.negative,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (cat.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = colors.negative,
                                    trackColor = colors.negativeSubtle
                                )
                            }
                        }
                    }
                }

                // Income Source breakdown section
                if (report.incomeBreakdown.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isBengali) "খাতভিত্তিক আয়ের বিশ্লেষণ" else "Income by Source",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    items(report.incomeBreakdown) { inc ->
                        val incDisplayName = categoryManager.getCategoryDisplayName(inc.category, isBengali)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = incDisplayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val percentStr = String.format("%.1f", inc.percentage)
                                    val displayPercent = if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr
                                    Text(
                                        text = "${CurrencyFormatter.format(inc.amount, isBengali)} ($displayPercent%)",
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.positive,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (inc.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = colors.positive,
                                    trackColor = colors.positiveSubtle
                                )
                            }
                        }
                    }
                }

                // Payment method breakdown section
                if (report.paymentMethodBreakdown.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isBengali) "পেমেন্ট মাধ্যম অনুযায়ী ব্যয়" else "Expense by Payment Method",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    items(report.paymentMethodBreakdown) { accExpense ->
                        val matchedAccount = FinancialAccountRepository.resolveAccount(accExpense.accountCode, accounts)
                        val accColor = if (matchedAccount != null) {
                            Color(matchedAccount.effectiveColorHex)
                        } else {
                            when (AccountType.fromCode(accExpense.accountCode)) {
                                AccountType.BKASH -> AccountBkash
                                AccountType.NAGAD -> AccountNagad
                                AccountType.BANK -> TransferBlue
                                AccountType.CASH -> IncomeGreen
                            }
                        }
                        val accName = FinancialAccountRepository.resolveAccountDisplayName(
                            accExpense.accountCode,
                            accounts,
                            isBengali
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(accColor)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = accName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val percentStr = String.format("%.1f", accExpense.percentage)
                                    val displayPercent = if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr
                                    Text(
                                        text = "${CurrencyFormatter.format(accExpense.amount, isBengali)} ($displayPercent%)",
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = accColor,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (accExpense.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = accColor,
                                    trackColor = accColor.copy(alpha = 0.14f)
                                )
                            }
                        }
                    }
                }
            }

            // Separate Debt & Lending Overview Section (strictly isolated from Earned Income & Normal Expense)
            if (MoneyMath.toPoisha(debtOverview.totalLent) > 0L ||
                MoneyMath.toPoisha(debtOverview.totalBorrowed) > 0L ||
                debtOverview.activeCount > 0 ||
                debtOverview.settledCount > 0
            ) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_debt_overview_card"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(AmarRadius.sm))
                                            .background(colors.accentTealSubtle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Handshake,
                                            contentDescription = null,
                                            tint = colors.accentTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBengali) "ধার ও পাওনা সারসংক্ষেপ" else "Debt & Lending Overview",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isBengali) "আয় ও ব্যয়ের হিসাব থেকে সম্পূর্ণ আলাদা" else "Tracked separately from Earned Income & Expense",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(onClick = onNavigateToDebtDashboard) {
                                    Text(
                                        text = if (isBengali) "বিস্তারিত" else "Open",
                                        color = colors.primary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    color = colors.positiveSubtle,
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.positive.copy(alpha = 0.25f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = if (isBengali) "পাওনা বাকি (Lent)" else "Receivable Left",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.positive
                                        )
                                        Text(
                                            text = CurrencyFormatter.format(debtOverview.receivableRemaining, isBengali),
                                            style = MaterialTheme.typography.titleSmall.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positive
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    color = colors.negativeSubtle,
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.negative.copy(alpha = 0.25f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = if (isBengali) "দেনা বাকি (Borrowed)" else "Payable Left",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.negative
                                        )
                                        Text(
                                            text = CurrencyFormatter.format(debtOverview.payableRemaining, isBengali),
                                            style = MaterialTheme.typography.titleSmall.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.negative
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isBengali) "চলমান: ${debtOverview.activeCount}" else "Active: ${debtOverview.activeCount}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary,
                                    softWrap = false
                                )
                                Text(
                                    text = if (isBengali) "মেয়াদোত্তীর্ণ: ${debtOverview.overdueCount}" else "Overdue: ${debtOverview.overdueCount}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = if (debtOverview.overdueCount > 0) colors.negative else colors.textSecondary,
                                    fontWeight = if (debtOverview.overdueCount > 0) FontWeight.Bold else FontWeight.Normal,
                                    softWrap = false
                                )
                                Text(
                                    text = if (isBengali) "পরিশোধিত: ${debtOverview.settledCount}" else "Settled: ${debtOverview.settledCount}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReportMetricItem(
    title: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = AmarTheme.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = amount,
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = color,
            softWrap = false
        )
    }
}
