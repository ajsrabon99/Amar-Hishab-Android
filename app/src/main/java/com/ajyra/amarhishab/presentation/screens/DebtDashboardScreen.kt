package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtFilterType
import com.ajyra.amarhishab.model.DebtRecordWithSummary
import com.ajyra.amarhishab.model.DebtStatus
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.components.AmarSearchField
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebtDashboardScreen(
    viewModel: DebtViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToAddDebt: () -> Unit,
    onNavigateToDebtDetail: (String) -> Unit
) {
    val activeWorkspace by viewModel.activeWorkspace.collectAsState()
    val overview by viewModel.overview.collectAsState()
    val filteredDebts by viewModel.filteredDebts.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val showArchived by viewModel.showArchived.collectAsState()

    val colors = AmarTheme.colors

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isBengali) "ধার ও পাওনা" else "Debt & Lending",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali) activeWorkspace.titleBn else activeWorkspace.titleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("debt_dashboard_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { viewModel.setShowArchived(!showArchived) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("debt_toggle_archived_btn")
                        ) {
                            Text(
                                text = if (showArchived) {
                                    if (isBengali) "আর্কাইভ লুকান" else "Hide Archived"
                                } else {
                                    if (isBengali) "আর্কাইভ দেখুন" else "Show Archived"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToAddDebt,
                containerColor = colors.primary,
                contentColor = Color.White,
                shape = RoundedCornerShape(AmarRadius.lg),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("add_debt_button")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = if (isBengali) "নতুন ধার" else "Add Debt")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("debt_dashboard_scroll"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Overview Hero Card
            item {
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
                        val fontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackMetrics = maxWidth < 330.dp || fontScale >= 1.3f
                            if (stackMetrics) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    DebtSummaryMetricBox(
                                        title = if (isBengali) "পাবো (পাওনা বাকি)" else "Receivable Remaining",
                                        subtitle = if (isBengali) {
                                            "মোট ধার: ${CurrencyFormatter.format(overview.totalLent, true)}"
                                        } else {
                                            "Total Lent: ${CurrencyFormatter.format(overview.totalLent, false)}"
                                        },
                                        value = CurrencyFormatter.format(overview.receivableRemaining, isBengali),
                                        accent = colors.positive,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    DebtSummaryMetricBox(
                                        title = if (isBengali) "দেবো (দেনা বাকি)" else "Payable Remaining",
                                        subtitle = if (isBengali) {
                                            "মোট ঋণ: ${CurrencyFormatter.format(overview.totalBorrowed, true)}"
                                        } else {
                                            "Total Borrowed: ${CurrencyFormatter.format(overview.totalBorrowed, false)}"
                                        },
                                        value = CurrencyFormatter.format(overview.payableRemaining, isBengali),
                                        accent = colors.negative,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DebtSummaryMetricBox(
                                        title = if (isBengali) "পাবো (পাওনা বাকি)" else "Receivable Remaining",
                                        subtitle = if (isBengali) {
                                            "মোট ধার: ${CurrencyFormatter.format(overview.totalLent, true)}"
                                        } else {
                                            "Total Lent: ${CurrencyFormatter.format(overview.totalLent, false)}"
                                        },
                                        value = CurrencyFormatter.format(overview.receivableRemaining, isBengali),
                                        accent = colors.positive,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DebtSummaryMetricBox(
                                        title = if (isBengali) "দেবো (দেনা বাকি)" else "Payable Remaining",
                                        subtitle = if (isBengali) {
                                            "মোট ঋণ: ${CurrencyFormatter.format(overview.totalBorrowed, true)}"
                                        } else {
                                            "Total Borrowed: ${CurrencyFormatter.format(overview.totalBorrowed, false)}"
                                        },
                                        value = CurrencyFormatter.format(overview.payableRemaining, isBengali),
                                        accent = colors.negative,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        if (overview.overdueReceivableCount > 0 || overview.overduePayableCount > 0) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (overview.overdueReceivableCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(AmarRadius.sm + 2.dp),
                                        color = colors.warningSubtle,
                                        border = BorderStroke(AmarBorderWidth.hairline, colors.warning.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = if (isBengali) {
                                                "মেয়াদোত্তীর্ণ পাওনা (${overview.overdueReceivableCount}): ${CurrencyFormatter.format(overview.overdueReceivableAmount, true)}"
                                            } else {
                                                "Overdue Receivable (${overview.overdueReceivableCount}): ${CurrencyFormatter.format(overview.overdueReceivableAmount, false)}"
                                            },
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = colors.warning,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                if (overview.overduePayableCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(AmarRadius.sm + 2.dp),
                                        color = colors.negativeSubtle,
                                        border = BorderStroke(AmarBorderWidth.hairline, colors.negative.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = if (isBengali) {
                                                "মেয়াদোত্তীর্ণ দেনা (${overview.overduePayableCount}): ${CurrencyFormatter.format(overview.overduePayableAmount, true)}"
                                            } else {
                                                "Overdue Payable (${overview.overduePayableCount}): ${CurrencyFormatter.format(overview.overduePayableAmount, false)}"
                                            },
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = colors.negative,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AmarInfoBanner(
                            title = if (isBengali) "পৃথক লেজার হিসাব" else "Isolated Ledger Tracking",
                            message = if (isBengali) {
                                "ধার ও পরিশোধ শুধু পাওনা/দেনা ও ওয়ালেট ব্যালেন্স হালনাগাদ করে — এটি আয় বা ব্যয়ে যোগ হয় না।"
                            } else {
                                "Debt principal & repayments update wallet cash only — never counted as Earned Income or Expense."
                            },
                            icon = Icons.Default.Info,
                            accentColor = colors.info
                        )
                    }
                }
            }

            // 2. Search Bar
            item {
                AmarSearchField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = if (isBengali) "ব্যক্তি বা নোট খুঁজুন..." else "Search by person, account, or note...",
                    modifier = Modifier.testTag("debt_search_input")
                )
            }

            // 3. Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DebtFilterType.entries.forEach { filter ->
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setFilter(filter) },
                            label = { Text(if (isBengali) filter.labelBn else filter.labelEn) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.borderSubtle,
                                selectedBorderColor = colors.primary
                            ),
                            modifier = Modifier.testTag("debt_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // 4. Debt List
            if (filteredDebts.isEmpty()) {
                item {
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
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(colors.accentTealSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Handshake,
                                    contentDescription = null,
                                    tint = colors.accentTeal,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isBengali) "কোনো ধার/পাওনা রেকর্ড পাওয়া যায়নি" else "No debt records match your filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isBengali) "নিচের + বাটনে ট্যাপ করে ধার দেওয়া বা নেওয়া যোগ করুন" else "Tap the + button below to record money lent or borrowed",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredDebts, key = { it.debt.id }) { itemSummary ->
                    DebtSummaryCard(
                        summary = itemSummary,
                        isBengali = isBengali,
                        onClick = { onNavigateToDebtDetail(itemSummary.debt.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(96.dp)) }
        }
    }
}

@Composable
private fun DebtSummaryMetricBox(
    title: String,
    subtitle: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AmarRadius.md),
        color = accent.copy(alpha = if (colors.isDark) 0.13f else 0.08f),
        border = BorderStroke(AmarBorderWidth.hairline, accent.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = accent,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtSummaryCard(
    summary: DebtRecordWithSummary,
    isBengali: Boolean,
    onClick: () -> Unit
) {
    val colors = AmarTheme.colors
    val debt = summary.debt
    val isLent = debt.direction == DebtDirection.LENT
    val directionColor = if (isLent) colors.positive else colors.negative
    val statusColor = when (summary.status) {
        DebtStatus.ACTIVE -> colors.primary
        DebtStatus.PARTIALLY_SETTLED -> colors.info
        DebtStatus.FULLY_SETTLED -> colors.positive
        DebtStatus.OVERDUE -> colors.negative
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(AmarRadius.lg))
            .clickable(onClick = onClick)
            .testTag("debt_card_${debt.id}"),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(
            width = AmarBorderWidth.hairline,
            color = if (summary.status == DebtStatus.OVERDUE) colors.negative.copy(alpha = 0.45f)
            else colors.borderSubtle
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(AmarRadius.sm + 2.dp))
                        .background(directionColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLent) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = directionColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = debt.personName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isBengali) debt.direction.titleBn else debt.direction.titleEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = directionColor,
                            fontWeight = FontWeight.SemiBold,
                            softWrap = false
                        )
                        Text(
                            text = "• ${summary.accountDisplayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                AmarStatusBadge(
                    text = if (isBengali) summary.status.labelBn else summary.status.labelEn,
                    accentColor = statusColor
                )
            }

            LinearProgressIndicator(
                progress = { summary.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = directionColor,
                trackColor = colors.surfaceSubtle
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBengali) {
                        "বাকি: ${CurrencyFormatter.format(summary.remainingAmount, true)} / ${CurrencyFormatter.format(debt.originalAmount, true)}"
                    } else {
                        "Remaining: ${CurrencyFormatter.format(summary.remainingAmount, false)} / ${CurrencyFormatter.format(debt.originalAmount, false)}"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val dateInfo = if (!debt.dueDate.isNullOrBlank()) {
                    if (isBengali) "শেষ: ${DateUtils.formatDisplay(debt.dueDate, true)}"
                    else "Due: ${DateUtils.formatDisplay(debt.dueDate, false)}"
                } else {
                    DateUtils.formatDisplay(debt.date, isBengali)
                }
                Text(
                    text = dateInfo,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (summary.status == DebtStatus.OVERDUE) colors.negative else colors.textSecondary,
                    softWrap = false
                )
            }
        }
    }
}
