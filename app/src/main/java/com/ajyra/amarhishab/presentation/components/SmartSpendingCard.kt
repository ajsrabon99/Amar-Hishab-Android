package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.model.DailySpendingStatus
import com.ajyra.amarhishab.model.SmartSpendingSummary
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter

@Composable
fun SmartSpendingCard(
    summary: SmartSpendingSummary,
    isBengali: Boolean,
    onViewDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    val statusColor = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> colors.positive
        DailySpendingStatus.ORANGE_WARNING -> colors.warning
        DailySpendingStatus.RED_ALERT -> colors.negative
    }

    val statusIcon = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> Icons.Default.CheckCircle
        DailySpendingStatus.ORANGE_WARNING -> Icons.Default.Warning
        DailySpendingStatus.RED_ALERT -> Icons.Default.Error
    }

    val statusLabel = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> if (isBengali) "বাজেট সঠিক" else "On Track"
        DailySpendingStatus.ORANGE_WARNING -> if (isBengali) "সতর্কতা" else "Warning"
        DailySpendingStatus.RED_ALERT -> if (isBengali) "উচ্চ ব্যয়" else "High Alert"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_spending_dashboard_card"),
        shape = RoundedCornerShape(AmarRadius.lg),
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(AmarRadius.md))
                            .background(colors.primarySubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoGraph,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isBengali) "স্মার্ট ব্যয় পরিকল্পনা" else "Smart Spending",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isBengali) "দৈনিক প্রস্তাবিত বাজেট" else "Daily Spending Planner",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                TextButton(
                    onClick = onViewDetails,
                    modifier = Modifier.testTag("smart_spending_view_details_btn")
                ) {
                    Text(
                        text = if (isBengali) "বিস্তারিত" else "Details",
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (isBengali) "মাসিক বাজেট" else "Monthly Limit",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (summary.isConfigured && summary.monthlyLimit > 0.0)
                            CurrencyFormatter.format(summary.monthlyLimit, isBengali)
                        else
                            (if (isBengali) "নির্ধারিত নয়" else "Not Set"),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isConfigured && summary.monthlyLimit > 0.0) colors.textPrimary else colors.textTertiary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isBengali) "মোট খরচ" else "Spent",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.format(summary.totalSpent, isBengali),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isConfigured && summary.percentageUsed >= 90) colors.negative else colors.textPrimary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isBengali) "অবশিষ্ট বাজেট" else "Remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (summary.isConfigured && summary.monthlyLimit > 0.0)
                            CurrencyFormatter.format(summary.remainingBudget, isBengali)
                        else
                            "—",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isConfigured && summary.remainingBudget > 0) colors.positive else colors.negative
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val progressFraction = if (summary.isConfigured && summary.monthlyLimit > 0.0)
                (summary.percentageUsed / 100.0).toFloat().coerceIn(0f, 1f)
            else
                0f
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = when {
                    summary.percentageUsed >= 90.0 -> colors.negative
                    summary.percentageUsed >= 75.0 -> colors.warning
                    else -> colors.primary
                },
                trackColor = colors.surfaceSubtle
            )

            Spacer(modifier = Modifier.height(14.dp))

            val isConfigured = summary.isConfigured && summary.monthlyLimit > 0.0
            val effectiveStatusColor = if (isConfigured) statusColor else colors.primary
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.md),
                color = effectiveStatusColor.copy(alpha = 0.08f),
                border = BorderStroke(AmarBorderWidth.hairline, effectiveStatusColor.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isConfigured) {
                        Column {
                            Text(
                                text = if (isBengali) "আজকের খরচ / প্রস্তাবিত দৈনিক" else "Today / Daily Recommended",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = CurrencyFormatter.format(summary.todayActualSpending, isBengali),
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                                Text(
                                    text = " / ${CurrencyFormatter.format(summary.recommendedDailySpending, isBengali)}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = colors.textSecondary
                                )
                            }
                        }

                        // Status Pill
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = statusColor.copy(alpha = 0.18f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBengali) "বাজেট সক্রিয় নয়" else "Budget Not Configured",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (summary.suggestedLimit > 0.0) {
                                    if (isBengali)
                                        "বিগত খরচের ভিত্তিতে প্রস্তাবিত: ${CurrencyFormatter.format(summary.suggestedLimit, true)}"
                                    else
                                        "Suggested: ${CurrencyFormatter.format(summary.suggestedLimit, false)}"
                                } else {
                                    if (isBengali) "মাসিক বাজেট নির্ধারণ করতে ট্যাপ করুন" else "Tap details to configure your limit"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.pill),
                            color = colors.primarySubtle
                        ) {
                            Text(
                                text = if (isBengali) "বাজেট সেট করুন" else "Set Limit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
