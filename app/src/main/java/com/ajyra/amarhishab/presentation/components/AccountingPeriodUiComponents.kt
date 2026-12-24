package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.presentation.viewmodel.InputValidation
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils

internal object PeriodUiFormatter {
    fun formatPeriodRangeLabel(period: AccountingPeriodEntity): String {
        return if (period.continuedMonthsCount > 0 &&
            period.lastEvaluatedCalendarMonth.isNotBlank() &&
            period.lastEvaluatedCalendarMonth != period.periodKey
        ) {
            "${period.periodKey}–${period.lastEvaluatedCalendarMonth}"
        } else {
            period.periodKey
        }
    }

    fun formatPeriodChipTitle(period: AccountingPeriodEntity, isBengali: Boolean): String {
        val base = formatPeriodRangeLabel(period)
        val statusLabel = if (period.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            if (isBengali) "আর্কাইভ" else "Archived"
        } else {
            if (isBengali) "চলতি" else "Active"
        }
        return "$base · $statusLabel"
    }

    fun formatPeriodSubheadline(period: AccountingPeriodEntity, isBengali: Boolean): String {
        val start = DateUtils.formatDisplayDate(period.startDate, isBengali)
        val base = if (period.endDate != null) {
            val end = DateUtils.formatDisplayDate(period.endDate, isBengali)
            if (isBengali) "$start – $end" else "$start – $end"
        } else {
            if (isBengali) "শুরু: $start" else "Started $start"
        }
        return if (period.continuedMonthsCount > 0) {
            val countStr = if (isBengali) {
                CurrencyFormatter.toBengaliDigits(period.continuedMonthsCount.toString())
            } else {
                period.continuedMonthsCount.toString()
            }
            if (isBengali) "$base · চলমান ($countStr মাস বর্ধিত)" else "$base · Continued (+$countStr mo)"
        } else {
            base
        }
    }

    fun validateAmountInlineError(amountStr: String, isBengali: Boolean): String? {
        if (amountStr.isBlank()) return null
        val trimmed = amountStr.trim()
        if (InputValidation.hasExcessiveDecimals(trimmed)) {
            return if (isBengali) "সর্বোচ্চ ২ দশমিক স্থান অনুমোদিত (যেমন: 100.50)" else "Maximum 2 decimal places allowed (e.g., 100.50)"
        }
        if (InputValidation.parsePositivePoishaOrNull(trimmed) == null) {
            return if (isBengali) "শূন্যের বেশি সঠিক পরিমাণ লিখুন" else "Enter a valid positive amount"
        }
        return null
    }

    fun validateDateInlineError(dateStr: String, isBengali: Boolean): String? {
        if (dateStr.isBlank()) return null
        if (InputValidation.validateIsoDateOrNull(dateStr) == null) {
            return if (isBengali) "YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন" else "Use valid YYYY-MM-DD format (e.g., 2026-10-15)"
        }
        return null
    }
}

@Composable
fun AccountingPeriodSelector(
    periods: List<AccountingPeriodEntity>,
    selectedPeriod: AccountingPeriodEntity?,
    isBengali: Boolean,
    onSelectPeriod: (AccountingPeriodEntity) -> Unit,
    onSelectActivePeriod: () -> Unit,
    modifier: Modifier = Modifier,
    unlockedPeriodIds: Set<String> = emptySet(),
    testTagPrefix: String = "period_selector"
) {
    if (periods.isEmpty()) return

    val colors = AmarTheme.colors
    val activePeriod = periods.firstOrNull { it.status == AccountingPeriodEntity.STATUS_ACTIVE }
    val resolvedSelected = selectedPeriod ?: activePeriod ?: periods.first()
    val isViewingArchived = resolvedSelected.status == AccountingPeriodEntity.STATUS_ARCHIVED

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_container"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            periods.forEach { period ->
                val isSelected = resolvedSelected.id == period.id
                val isArchived = period.status == AccountingPeriodEntity.STATUS_ARCHIVED
                val isUnlocked = !isArchived || unlockedPeriodIds.contains(period.id)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isArchived) onSelectPeriod(period) else onSelectActivePeriod()
                    },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    leadingIcon = if (isArchived) {
                        {
                            Icon(
                                imageVector = if (isUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                contentDescription = if (isUnlocked) "Unlocked archived period" else "Locked archived period",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else {
                        {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Active accounting period",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = PeriodUiFormatter.formatPeriodChipTitle(period, isBengali),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        iconColor = colors.textSecondary,
                        selectedContainerColor = if (isArchived) colors.info else colors.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = colors.borderSubtle,
                        borderWidth = AmarBorderWidth.hairline
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_chip_${period.periodKey}")
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_status_strip"),
            shape = RoundedCornerShape(AmarRadius.md),
            color = colors.surfaceCard,
            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = PeriodUiFormatter.formatPeriodRangeLabel(resolvedSelected),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = PeriodUiFormatter.formatPeriodSubheadline(resolvedSelected, isBengali),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isViewingArchived && activePeriod != null) {
                    TextButton(
                        onClick = onSelectActivePeriod,
                        modifier = Modifier.testTag("${testTagPrefix}_back_to_active")
                    ) {
                        Text(
                            text = if (isBengali) "চলতি মাসে ফিরুন" else "Active Period",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CarryForwardVarianceBanner(
    varianceAmount: Double,
    isBengali: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    val formatted = CurrencyFormatter.format(varianceAmount, isBengali)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_variance_banner"),
        shape = RoundedCornerShape(AmarRadius.md),
        border = BorderStroke(AmarBorderWidth.hairline, colors.warning.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = colors.warningSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = if (isBengali) "ব্যালেন্স পার্থক্য" else "Carry-forward variance",
                tint = colors.warning,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBengali) "পূর্বের জের পার্থক্য" else "Carry-Forward Variance",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = colors.warning,
                        softWrap = false
                    )
                }
                Text(
                    text = if (isBengali)
                        "আর্কাইভ করা মাসের সমন্বয় না করা পরিবর্তনের কারণে প্রারম্ভিক জেরে এই পার্থক্য রয়েছে।"
                    else
                        "Previous archived month edits were not synced to this period's opening balance.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
fun WalletHoldingsNoticeCard(
    actualWalletTotal: Double,
    isBengali: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_total_in_wallets"),
        shape = RoundedCornerShape(AmarRadius.md),
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = if (isBengali) "ওয়ালেটে মোট জমা" else "Total in wallets",
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isBengali) "ওয়ালেটে মোট জমা" else "Total in Wallets",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isBengali)
                            "সব হিসাবকাল মিলিয়ে প্রকৃত ওয়ালেট ব্যালেন্স"
                        else
                            "Cumulative real-world holdings across all periods",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = CurrencyFormatter.format(actualWalletTotal, isBengali),
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                softWrap = false
            )
        }
    }
}

@Composable
fun WorkspacePeriodBadge(
    workspace: Workspace,
    period: AccountingPeriodEntity?,
    isBengali: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = "workspace_period_badge"
) {
    val colors = AmarTheme.colors
    val wsTitle = if (isBengali) workspace.titleBn else workspace.titleEn
    val periodText = period?.let {
        val status = if (it.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            if (isBengali) "আর্কাইভ" else "Archived"
        } else {
            if (isBengali) "চলতি" else "Active"
        }
        "${PeriodUiFormatter.formatPeriodRangeLabel(it)} ($status)"
    } ?: if (isBengali) "চলতি হিসাবকাল" else "Active Period"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(AmarRadius.md),
        color = colors.surfaceCard,
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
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
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = wsTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(AmarRadius.sm),
                color = colors.primarySubtle
            ) {
                Text(
                    text = periodText,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
