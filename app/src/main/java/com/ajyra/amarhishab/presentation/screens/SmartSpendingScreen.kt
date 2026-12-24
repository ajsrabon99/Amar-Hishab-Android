package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.model.DailySpendingStatus
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.components.AmarSwitch
import com.ajyra.amarhishab.presentation.viewmodel.SmartSpendingViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartSpendingScreen(
    viewModel: SmartSpendingViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }
    val summary by viewModel.summary.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEditLimitDialog by remember { mutableStateOf(false) }
    var limitInput by remember { mutableStateOf("") }
    var isSavingLimit by remember { mutableStateOf(false) }

    val colors = AmarTheme.colors
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.borderSubtle,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    val statusColor = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> colors.positive
        DailySpendingStatus.ORANGE_WARNING -> colors.warning
        DailySpendingStatus.RED_ALERT -> colors.negative
    }

    val statusTitle = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> if (isBengali) "আজকের খরচ সীমার মধ্যে রয়েছে" else "Today's spending is within budget"
        DailySpendingStatus.ORANGE_WARNING -> if (isBengali) "আজকের খরচ কিছুটা বেশি হয়েছে" else "Today's spending is slightly above recommended"
        DailySpendingStatus.RED_ALERT -> if (isBengali) "আজকের খরচ অনেক বেশি হয়েছে!" else "High Spending Alert: Significant Overspending"
    }

    val statusSubtitle = when (summary.todayStatus) {
        DailySpendingStatus.NORMAL -> if (isBengali)
            "আপনার দৈনিক খরচের গতি সন্তোষজনক। এভাবেই বাজেট নিয়ন্ত্রণ বজায় রাখুন।"
        else
            "Your spending pace is under control. Keep it up to protect your monthly savings."
        DailySpendingStatus.ORANGE_WARNING -> if (isBengali)
            "আজ একটু বেশি খরচ হয়েছে। আগামীকাল একটু কম খরচ করলে মাসিক বাজেট ঠিক রাখা যাবে।"
        else
            "Spending is slightly above the daily target. Cut back tomorrow to stay on plan."
        DailySpendingStatus.RED_ALERT -> if (isBengali)
            "আজ আপনার খরচ অনেক বেশি হয়েছে। আগামীকাল কম খরচ করুন যাতে মাসিক বাজেট ঠিক থাকে।"
        else
            "Spending has exceeded the safe daily target. Significantly reduce expenses tomorrow."
    }

    Scaffold(
        containerColor = colors.surfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "স্মার্ট ব্যয় পরিকল্পনাকারী" else "Smart Spending Planner",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("smart_spending_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                limitInput = if (summary.monthlyLimit % 1.0 == 0.0)
                                    summary.monthlyLimit.toLong().toString()
                                else
                                    summary.monthlyLimit.toString()
                                showEditLimitDialog = true
                            },
                            modifier = Modifier.testTag("smart_spending_edit_limit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = if (isBengali) "বাজেট পরিবর্তন" else "Edit Limit",
                                tint = colors.primary
                            )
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("smart_spending_scroll_view"),
            contentPadding = PaddingValues(horizontal = AmarSpacing.screenHorizontal, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // A. Monthly Overview Card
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
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.primarySubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isBengali) "মাসিক ব্যয়ের চিত্র" else "Monthly Spending Overview",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isBengali)
                                            "চলতি মাসে বাকি আছে ${CurrencyFormatter.toBengaliDigits(summary.remainingDays.toString())} দিন"
                                        else
                                            "${summary.remainingDays} days remaining this month",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            AmarStatusBadge(
                                text = if (summary.workspace.equals("BUSINESS", true))
                                    (if (isBengali) "ব্যবসা" else "Business")
                                else
                                    (if (isBengali) "ব্যক্তিগত" else "Personal"),
                                accentColor = if (summary.workspace.equals("BUSINESS", true)) colors.workspaceBusiness else colors.workspacePersonal
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Stats Grid (adaptive for narrow widths and large font scales)
                        val fontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val useCompactStack = maxWidth < 330.dp || fontScale >= 1.3f
                            val limitValColor = if (summary.isConfigured && summary.monthlyLimit > 0.0) colors.textPrimary else colors.textTertiary
                            val limitText = if (summary.isConfigured && summary.monthlyLimit > 0.0)
                                CurrencyFormatter.format(summary.monthlyLimit, isBengali)
                            else
                                (if (isBengali) "নির্ধারিত নয়" else "Not Set")
                            val remainingText = if (summary.isConfigured && summary.monthlyLimit > 0.0)
                                CurrencyFormatter.format(summary.remainingBudget, isBengali)
                            else
                                "—"
                            val remainingColor = if (summary.isConfigured && summary.remainingBudget > 0) colors.positive else colors.negative

                            if (useCompactStack) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isBengali) "নির্ধারিত বাজেট" else "Monthly Limit",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = limitText,
                                                style = MaterialTheme.typography.titleMedium.tabular(),
                                                fontWeight = FontWeight.Bold,
                                                color = limitValColor,
                                                softWrap = false
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = if (isBengali) "মোট ব্যয়" else "Total Spent",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = CurrencyFormatter.format(summary.totalSpent, isBengali),
                                                style = MaterialTheme.typography.titleMedium.tabular(),
                                                fontWeight = FontWeight.Bold,
                                                color = colors.negative,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isBengali) "অবশিষ্ট বাজেট" else "Remaining",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = remainingText,
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = remainingColor,
                                            softWrap = false
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBengali) "নির্ধারিত বাজেট" else "Monthly Limit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 2
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = limitText,
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = limitValColor,
                                            softWrap = false
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = if (isBengali) "মোট ব্যয়" else "Total Spent",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 2
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = CurrencyFormatter.format(summary.totalSpent, isBengali),
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.negative,
                                            softWrap = false
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isBengali) "অবশিষ্ট বাজেট" else "Remaining",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 2
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = remainingText,
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = remainingColor,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val pctFormatted = String.format("%.1f", summary.percentageUsed)
                        val displayPct = if (isBengali) CurrencyFormatter.toBengaliDigits(pctFormatted) else pctFormatted
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBengali) "বাজেটের ব্যবহার" else "Budget Consumed",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = if (summary.isConfigured && summary.monthlyLimit > 0.0) "$displayPct%" else "—",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = if (summary.percentageUsed >= 90) colors.negative else colors.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LinearProgressIndicator(
                            progress = { if (summary.isConfigured && summary.monthlyLimit > 0.0) (summary.percentageUsed / 100.0).toFloat().coerceIn(0f, 1f) else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = when {
                                summary.percentageUsed >= 90.0 -> colors.negative
                                summary.percentageUsed >= 75.0 -> colors.warning
                                else -> colors.primary
                            },
                            trackColor = colors.surfaceSubtle
                        )
                    }
                }
            }

            // Intelligent Suggestion / Setup Card (if not configured)
            if (!summary.isConfigured || summary.monthlyLimit <= 0.0) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.primarySubtle),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.35f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isBengali) "বাজেট নির্ধারণ করুন" else "Set Monthly Budget",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (summary.suggestedLimit > 0.0) {
                                            if (isBengali)
                                                "বিগত খরচের ভিত্তিতে প্রস্তাবিত: ${CurrencyFormatter.format(summary.suggestedLimit, true)}"
                                            else
                                                "Suggested from history: ${CurrencyFormatter.format(summary.suggestedLimit, false)}"
                                        } else {
                                            if (isBengali) "দৈনিক বাজেট ও সতর্কতার জন্য মাসিক সীমা সেট করুন" else "Set a limit to enable daily budget tracking & alerts"
                                        },
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (summary.suggestedLimit > 0.0) {
                                    Button(
                                        onClick = {
                                            viewModel.setMonthlyLimit(summary.suggestedLimit)
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                                        shape = RoundedCornerShape(AmarRadius.md)
                                    ) {
                                        Text(
                                            text = if (isBengali) "প্রস্তাবিত বাজেট গ্রহণ" else "Accept Suggestion",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        limitInput = if (summary.suggestedLimit > 0.0) summary.suggestedLimit.toInt().toString() else ""
                                        showEditLimitDialog = true
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = if (isBengali) "বাজেট লিখুন" else "Set Custom Limit",
                                        fontSize = 13.sp,
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // B. Daily Budget & Real-time Status Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, statusColor.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(statusColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Today,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isBengali) "দৈনিক বাজেট ও গতি" else "Daily Budget & Pace",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isBengali) "আজকের প্রস্তাবিত ব্যয়" else "Calculated for Today",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            AmarStatusBadge(
                                text = if (isBengali) summary.todayStatus.labelBn else summary.todayStatus.labelEn,
                                accentColor = statusColor
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "প্রস্তাবিত দৈনিক" else "Recommended Today",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = CurrencyFormatter.format(summary.recommendedDailySpending, isBengali),
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    softWrap = false
                                )
                            }

                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isBengali) "আজকের প্রকৃত ব্যয়" else "Actual Spent Today",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = CurrencyFormatter.format(summary.todayActualSpending, isBengali),
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    softWrap = false
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.md),
                            color = statusColor.copy(alpha = if (colors.isDark) 0.13f else 0.08f),
                            border = BorderStroke(AmarBorderWidth.hairline, statusColor.copy(alpha = 0.28f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = statusTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = statusSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // C. Data-Driven Financial Insight Card
            summary.financialInsight?.let { insightText ->
                item {
                    AmarInfoBanner(
                        title = if (isBengali) "আর্থিক পর্যবেক্ষণ ও টিপস" else "Financial Observation",
                        message = insightText,
                        icon = Icons.Default.Lightbulb,
                        accentColor = colors.primary
                    )
                }
            }

            // D. Dedicated Carry Forward Settings Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_spending_carry_forward_card"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.primarySubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "পরবর্তী মাসে স্বয়ংক্রিয়ভাবে বজায় রাখুন" else "Carry forward to next month",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isBengali)
                                        "প্রতি মাসের শুরুতে একই মাসিক বাজেট স্বয়ংক্রিয়ভাবে চালু থাকবে"
                                    else
                                        "Automatically renew this monthly limit at the start of every month",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        AmarSwitch(
                            checked = summary.isRecurringLimit,
                            onCheckedChange = { viewModel.toggleRecurringLimit(it) }
                        )
                    }
                }
            }

            // E. Category Breakdown Section
            item {
                AmarSectionHeader(
                    title = if (isBengali) "খাতভিত্তিক ব্যয়ের বিভাজন" else "Category Spending Breakdown"
                )
            }

            if (summary.categoryBreakdown.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBengali) "চলতি মাসে কোনো ব্যয়ের তথ্য নেই" else "No expenses recorded this month",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(summary.categoryBreakdown) { catItem ->
                    val displayName = categoryManager.getCategoryDisplayName(catItem.category, isBengali)
                    val pctStr = String.format("%.1f", catItem.percentage)
                    val displayPct = if (isBengali) CurrencyFormatter.toBengaliDigits(pctStr) else pctStr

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
                                    text = displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${CurrencyFormatter.format(catItem.amount, isBengali)} ($displayPct%)",
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.negative,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (catItem.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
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

            // F. Daily Spending History Section
            item {
                Spacer(modifier = Modifier.height(4.dp))
                AmarSectionHeader(
                    title = if (isBengali) "সাম্প্রতিক দিনের ব্যয়ের ইতিহাস" else "Daily Spending History"
                )
            }

            items(summary.dailyHistory) { record ->
                val dayColor = when (record.status) {
                    DailySpendingStatus.NORMAL -> colors.positive
                    DailySpendingStatus.ORANGE_WARNING -> colors.warning
                    DailySpendingStatus.RED_ALERT -> colors.negative
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = record.date,
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isBengali)
                                    "প্রস্তাবিত: ${CurrencyFormatter.format(record.recommendedAmount, true)}"
                                else
                                    "Budget: ${CurrencyFormatter.format(record.recommendedAmount, false)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = CurrencyFormatter.format(record.actualAmount, isBengali),
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = dayColor,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val diffText = if (record.difference <= 0.0) {
                                val under = -record.difference
                                if (isBengali) "${CurrencyFormatter.format(under, true)} কম" else "${CurrencyFormatter.format(under, false)} under"
                            } else {
                                if (isBengali) "${CurrencyFormatter.format(record.difference, true)} বেশি" else "${CurrencyFormatter.format(record.difference, false)} over"
                            }
                            Text(
                                text = diffText,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = dayColor,
                                fontWeight = FontWeight.SemiBold,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Configure Monthly Limit Dialog
    if (showEditLimitDialog) {
        var inputError by remember { mutableStateOf<String?>(null) }
        var recurringEnabled by remember { mutableStateOf(summary.isRecurringLimit) }

        AlertDialog(
            onDismissRequest = { showEditLimitDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "মাসিক ব্যয় বাজেট নির্ধারণ" else "Set Monthly Spending Limit",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isBengali)
                            "প্রতি মাসের জন্য আপনার কাঙ্ক্ষিত ব্যয়ের সর্বোচ্চ সীমা নির্ধারণ করুন। সিস্টেম স্বয়ংক্রিয়ভাবে প্রতিদিনের প্রস্তাবিত ব্যয় হিসাব করবে।"
                        else
                            "Specify your monthly spending limit. Amar Hishab will dynamically compute your daily recommended budget.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = {
                            limitInput = it
                            inputError = null
                        },
                        label = { Text(if (isBengali) "মাসিক বাজেট (টাকা)" else "Monthly Limit (৳)") },
                        leadingIcon = {
                            Text(
                                "৳",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = inputError != null,
                        supportingText = inputError?.let { { Text(it, color = colors.negative) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monthly_limit_input_field"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBengali) "পরবর্তী মাসে স্বয়ংক্রিয়ভাবে বজায় রাখুন" else "Carry forward to next month",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        AmarSwitch(
                            checked = recurringEnabled,
                            onCheckedChange = { recurringEnabled = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSavingLimit) return@Button
                        val num = limitInput.trim().toDoubleOrNull()
                        if (num == null || !num.isFinite() || num <= 0.0) {
                            inputError = if (isBengali) "অনুগ্রহ করে শূন্যের বেশি সঠিক পরিমাণ টাকা দিন" else "Please enter a valid amount greater than zero"
                            return@Button
                        }
                        isSavingLimit = true
                        val validatedLimit = num
                        val validatedRecurring = recurringEnabled
                        showEditLimitDialog = false
                        viewModel.setMonthlyLimit(validatedLimit)
                        viewModel.toggleRecurringLimit(validatedRecurring)
                        isSavingLimit = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "মাসিক ব্যয় বাজেট সংরক্ষিত হয়েছে" else "Monthly spending limit saved"
                            )
                        }
                    },
                    enabled = !isSavingLimit,
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                    modifier = Modifier.testTag("save_monthly_limit_button")
                ) {
                    Text(if (isBengali) "সংরক্ষণ করুন" else "Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditLimitDialog = false },
                    modifier = Modifier.testTag("cancel_monthly_limit_button")
                ) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
