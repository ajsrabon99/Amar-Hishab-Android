package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.model.CategoryExpense
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.ExpenseRed
import com.ajyra.amarhishab.ui.theme.IncomeGreen
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.MoneyMath
import java.util.Locale

private val IncomeDonutPaletteLight = listOf(
    Color(0xFF0D9488), // Deep teal
    Color(0xFF10B981), // Emerald
    Color(0xFF0284C7), // Ocean blue
    Color(0xFF4F46E5), // Indigo
    Color(0xFFD97706)  // Warm amber (Others)
)

private val IncomeDonutPaletteDark = listOf(
    Color(0xFF2DD4BF), // Crisp teal
    Color(0xFF34D399), // Mint emerald
    Color(0xFF38BDF8), // Sky cyan
    Color(0xFF818CF8), // Soft indigo
    Color(0xFFFBBF24)  // Soft amber (Others)
)

private val ExpenseDonutPaletteLight = listOf(
    Color(0xFFE11D48), // Coral crimson
    Color(0xFFF97316), // Burnt orange
    Color(0xFF7C3AED), // Violet
    Color(0xFF2563EB), // Cobalt
    Color(0xFF64748B)  // Slate (Others)
)

private val ExpenseDonutPaletteDark = listOf(
    Color(0xFFFB7185), // Soft coral
    Color(0xFFFB923C), // Soft orange
    Color(0xFFA78BFA), // Soft violet
    Color(0xFF60A5FA), // Sky blue
    Color(0xFF94A3B8)  // Muted slate (Others)
)

internal data class DonutSliceUiModel(
    val label: String,
    val amount: Double,
    val percentage: Double,
    val color: Color
)

internal fun buildDonutSlices(
    categories: List<CategoryExpense>,
    isBengali: Boolean,
    resolveCategoryName: (String) -> String,
    palette: List<Color>,
    maxVisibleSlices: Int = 4
): List<DonutSliceUiModel> {
    if (categories.isEmpty() || palette.isEmpty()) return emptyList()
    val valid = categories.filter { MoneyMath.toPoisha(it.amount) > 0L }
    if (valid.isEmpty()) return emptyList()

    val totalPoisha = MoneyMath.sumToPoisha(valid.map { it.amount })
    if (totalPoisha <= 0L) return emptyList()

    val sorted = valid.sortedByDescending { MoneyMath.toPoisha(it.amount) }
    val grouped = if (sorted.size <= maxVisibleSlices) {
        sorted.mapIndexed { index, item ->
            val poisha = MoneyMath.toPoisha(item.amount)
            DonutSliceUiModel(
                label = resolveCategoryName(item.category),
                amount = MoneyMath.toBdt(poisha),
                percentage = (poisha.toDouble() / totalPoisha.toDouble()) * 100.0,
                color = palette[index % palette.size]
            )
        }
    } else {
        val topItems = sorted.take(maxVisibleSlices - 1)
        val remaining = sorted.drop(maxVisibleSlices - 1)
        val remainingPoisha = MoneyMath.sumToPoisha(remaining.map { it.amount })
        val topSlices = topItems.mapIndexed { index, item ->
            val poisha = MoneyMath.toPoisha(item.amount)
            DonutSliceUiModel(
                label = resolveCategoryName(item.category),
                amount = MoneyMath.toBdt(poisha),
                percentage = (poisha.toDouble() / totalPoisha.toDouble()) * 100.0,
                color = palette[index % palette.size]
            )
        }
        if (remainingPoisha > 0L) {
            topSlices + DonutSliceUiModel(
                label = if (isBengali) "অন্যান্য" else "Others",
                amount = MoneyMath.toBdt(remainingPoisha),
                percentage = (remainingPoisha.toDouble() / totalPoisha.toDouble()) * 100.0,
                color = palette[(maxVisibleSlices - 1) % palette.size]
            )
        } else {
            topSlices
        }
    }
    return grouped
}

@Composable
fun DashboardFinancialBreakdownCharts(
    totalIncome: Double,
    totalExpense: Double,
    categoryIncomes: List<CategoryExpense>,
    categoryExpenses: List<CategoryExpense>,
    isBalanceHidden: Boolean,
    isBengali: Boolean,
    resolveCategoryName: (String) -> String,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val incomePalette = if (isDark) IncomeDonutPaletteDark else IncomeDonutPaletteLight
    val expensePalette = if (isDark) ExpenseDonutPaletteDark else ExpenseDonutPaletteLight

    val incomeSlices = remember(categoryIncomes, isBengali, isDark) {
        buildDonutSlices(categoryIncomes, isBengali, resolveCategoryName, incomePalette)
    }
    val expenseSlices = remember(categoryExpenses, isBengali, isDark) {
        buildDonutSlices(categoryExpenses, isBengali, resolveCategoryName, expensePalette)
    }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_breakdown_charts")
    ) {
        val useSideBySide = maxWidth >= 320.dp && density.fontScale < 1.45f

        if (useSideBySide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BreakdownDonutCard(
                    title = if (isBengali) "আয়ের বিবরণী" else "Income Breakdown",
                    emptyMessage = if (isBengali) "কোনো আয় নেই" else "No income yet",
                    totalAmount = totalIncome,
                    accentColor = if (isDark) Color(0xFF2DD4BF) else IncomeGreen,
                    slices = incomeSlices,
                    isBalanceHidden = isBalanceHidden,
                    isBengali = isBengali,
                    cardTestTag = "income_donut_chart_card",
                    canvasTestTag = "income_donut_canvas",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                BreakdownDonutCard(
                    title = if (isBengali) "ব্যয়ের বিবরণী" else "Expense Breakdown",
                    emptyMessage = if (isBengali) "কোনো ব্যয় নেই" else "No expenses yet",
                    totalAmount = totalExpense,
                    accentColor = if (isDark) Color(0xFFFB7185) else ExpenseRed,
                    slices = expenseSlices,
                    isBalanceHidden = isBalanceHidden,
                    isBengali = isBengali,
                    cardTestTag = "expense_donut_chart_card",
                    canvasTestTag = "expense_donut_canvas",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BreakdownDonutCard(
                    title = if (isBengali) "আয়ের বিবরণী" else "Income Breakdown",
                    emptyMessage = if (isBengali) "কোনো আয় নেই" else "No income yet",
                    totalAmount = totalIncome,
                    accentColor = if (isDark) Color(0xFF2DD4BF) else IncomeGreen,
                    slices = incomeSlices,
                    isBalanceHidden = isBalanceHidden,
                    isBengali = isBengali,
                    cardTestTag = "income_donut_chart_card",
                    canvasTestTag = "income_donut_canvas",
                    modifier = Modifier.fillMaxWidth()
                )
                BreakdownDonutCard(
                    title = if (isBengali) "ব্যয়ের বিবরণী" else "Expense Breakdown",
                    emptyMessage = if (isBengali) "কোনো ব্যয় নেই" else "No expenses yet",
                    totalAmount = totalExpense,
                    accentColor = if (isDark) Color(0xFFFB7185) else ExpenseRed,
                    slices = expenseSlices,
                    isBalanceHidden = isBalanceHidden,
                    isBengali = isBengali,
                    cardTestTag = "expense_donut_chart_card",
                    canvasTestTag = "expense_donut_canvas",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun BreakdownDonutCard(
    title: String,
    emptyMessage: String,
    totalAmount: Double,
    accentColor: Color,
    slices: List<DonutSliceUiModel>,
    isBalanceHidden: Boolean,
    isBengali: Boolean,
    cardTestTag: String,
    canvasTestTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    val trackColor = colors.surfaceSubtle
    val formattedTotal = if (isBalanceHidden) "••••" else CurrencyFormatter.format(totalAmount, isBengali)

    Card(
        modifier = modifier
            .testTag(cardTestTag)
            .semantics {
                contentDescription = "$title: $formattedTotal"
            },
        shape = RoundedCornerShape(AmarRadius.lg),
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Donut Ring + Centered Total Metric
            Box(
                modifier = Modifier.size(104.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(canvasTestTag)
                ) {
                    val strokeWidthPx = 13.dp.toPx()
                    val strokeStyle = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt)

                    // Neutral base ring
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = strokeStyle
                    )

                    if (slices.isNotEmpty()) {
                        val gapAngle = if (slices.size > 1) 2.5f else 0f
                        val totalGap = gapAngle * slices.size
                        val availableSweep = (360f - totalGap).coerceAtLeast(180f)
                        var currentStart = -90f

                        for (slice in slices) {
                            val rawSweep = ((slice.percentage / 100.0).toFloat() * availableSweep)
                                .coerceIn(0f, availableSweep)
                            if (rawSweep > 0.5f) {
                                drawArc(
                                    color = slice.color,
                                    startAngle = currentStart,
                                    sweepAngle = rawSweep,
                                    useCenter = false,
                                    style = strokeStyle
                                )
                            }
                            currentStart += rawSweep + gapAngle
                        }
                    }
                }

                // Center Text
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isBengali) "মোট" else "Total",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    val centerFontSize = when {
                        formattedTotal.length <= 7 -> 13.sp
                        formattedTotal.length <= 10 -> 11.5.sp
                        else -> 10.sp
                    }
                    Text(
                        text = formattedTotal,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = centerFontSize,
                            letterSpacing = (-0.2).sp
                        ).tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (slices.isEmpty()) colors.textTertiary else accentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Category Legend / Empty State
            if (slices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    slices.forEach { slice ->
                        val pctStr = String.format(Locale.US, "%.0f", slice.percentage)
                        val displayPct = if (isBengali) CurrencyFormatter.toBengaliDigits(pctStr) else pctStr
                        val displayAmt = if (isBalanceHidden) "••••" else CurrencyFormatter.format(slice.amount, isBengali)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(slice.color)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$displayAmt · $displayPct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp).tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
