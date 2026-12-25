package com.ajyra.amarhishab.presentation.screens

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.model.GoalStatus
import com.ajyra.amarhishab.model.SavingsGoal
import com.ajyra.amarhishab.model.SmartSavingsPlan
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.components.EmptyStateView
import androidx.compose.ui.platform.LocalContext
import com.ajyra.amarhishab.ads.AdMobRewardedManager
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.ads.RewardedPlacement
import com.ajyra.amarhishab.ads.RewardedShowResult
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.presentation.components.RewardedOptInDialog
import com.ajyra.amarhishab.presentation.viewmodel.SavingsGoalsViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarElevation
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.EmeraldPrimary
import com.ajyra.amarhishab.ui.theme.ExpenseRed
import com.ajyra.amarhishab.ui.theme.FintechPrimary
import com.ajyra.amarhishab.ui.theme.IncomeGreen
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SavingsGoalsScreen(
    viewModel: SavingsGoalsViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val goals by viewModel.goals.collectAsState()
    val activeGoal by viewModel.activeGoal.collectAsState()
    val selectedGoal by viewModel.selectedGoal.collectAsState()
    val smartPlan by viewModel.smartSavingsPlan.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showCreateDialog by remember { mutableStateOf(false) }
    var goalToEdit by remember { mutableStateOf<SavingsGoal?>(null) }
    var goalToDelete by remember { mutableStateOf<SavingsGoal?>(null) }
    var goalToAddMoney by remember { mutableStateOf<SavingsGoal?>(null) }
    val context = LocalContext.current
    var showSaverRewardOptIn by remember { mutableStateOf(false) }
    var isLoadingSaverReward by remember { mutableStateOf(false) }
    val colors = AmarTheme.colors

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column(modifier = Modifier.background(colors.surfaceCard)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isBengali) "সঞ্চয় লক্ষ্য" else "Savings Goals",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali) "স্বপ্নের জন্য সঞ্চয় পরিকল্পনা" else "Plan & Track Your Financial Goals",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("savings_goals_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBengali) "পেছনে যান" else "Back",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { showCreateDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("create_goal_top_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isBengali) "নতুন লক্ষ্য" else "Goal",
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )
                HorizontalDivider(
                    thickness = AmarBorderWidth.hairline,
                    color = colors.borderSubtle
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = colors.primary,
                contentColor = Color.White,
                shape = RoundedCornerShape(AmarRadius.lg),
                modifier = Modifier.testTag("create_goal_fab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = AmarSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(AmarSpacing.xs))
                    Text(
                        text = if (isBengali) "লক্ষ্য যোগ করুন" else "Create Goal",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (goals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("savings_goals_empty_view")
            ) {
                EmptyStateView(
                    title = if (isBengali) "কোনো সঞ্চয় লক্ষ্য তৈরি করা হয়নি" else "No Savings Goals Yet",
                    subtitle = if (isBengali)
                        "ল্যাপটপ, ফোন, ভ্রমণ বা ইমার্জেন্সি ফান্ডের মতো আর্থিক লক্ষ্য তৈরি করে সঞ্চয় শুরু করুন।"
                    else
                        "Create goals for a laptop, vacation, new phone, or emergency fund to plan your savings.",
                    actionLabel = if (isBengali) "+ নতুন লক্ষ্য তৈরি করুন" else "+ Create First Goal",
                    onActionClick = { showCreateDialog = true }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("savings_goals_list"),
                contentPadding = PaddingValues(
                    start = AmarSpacing.md,
                    top = AmarSpacing.md,
                    end = AmarSpacing.md,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(AmarSpacing.md)
            ) {
                // Active Dashboard Goal Section / Banner
                item {
                    val currentActive = activeGoal ?: goals.firstOrNull()
                    if (currentActive != null) {
                        ActiveGoalHighlightCard(
                            goal = currentActive,
                            isBengali = isBengali,
                            onAddMoney = { goalToAddMoney = currentActive },
                            onSelect = { viewModel.selectGoal(currentActive) }
                        )
                    }
                }

                // Smart Savings Suggestions Plan Section
                if (smartPlan != null && smartPlan!!.suggestions.isNotEmpty()) {
                    item {
                        SmartSavingsPlanCard(
                            plan = smartPlan!!,
                            isBengali = isBengali
                        )
                    }
                }

                // Banner Ad
                item {
                    AdMobBanner(
                        placement = AdPlacement.SAVINGS_GOALS,
                        modifier = Modifier.testTag(AdPlacement.SAVINGS_GOALS.testTag)
                    )
                }

                // Header for All Goals
                item {
                    AmarSectionHeader(
                        title = if (isBengali) "সকল সঞ্চয় লক্ষ্য (${goals.size})" else "All Goals (${goals.size})"
                    )
                }

                // Goal Cards
                items(goals, key = { it.id }) { goal ->
                    val isActive = goal.id == activeGoal?.id
                    SavingsGoalItemCard(
                        goal = goal,
                        isActive = isActive,
                        isBengali = isBengali,
                        onAddMoney = { goalToAddMoney = goal },
                        onEdit = { goalToEdit = goal },
                        onDelete = { goalToDelete = goal },
                        onSetAsActive = { viewModel.setActiveDashboardGoal(goal.id) },
                        onSelectForPlan = { viewModel.selectGoal(goal) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Create Goal Dialog
    if (showCreateDialog) {
        GoalFormDialog(
            isBengali = isBengali,
            title = if (isBengali) "নতুন সঞ্চয় লক্ষ্য" else "Create Savings Goal",
            confirmButtonLabel = if (isBengali) "সংরক্ষণ করুন" else "Save Goal",
            initialGoal = null,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, amountStr, targetDate, desc ->
                viewModel.createGoal(
                    name = name,
                    targetAmountStr = amountStr,
                    targetDate = targetDate,
                    description = desc
                ) { success, errorBn, errorEn ->
                    if (success) {
                        showCreateDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "সঞ্চয় লক্ষ্য সফলভাবে তৈরি হয়েছে!" else "Savings goal created successfully!"
                            )
                        }
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                (if (isBengali) errorBn else errorEn) ?: "Validation error"
                            )
                        }
                    }
                }
            }
        )
    }

    // Edit Goal Dialog
    goalToEdit?.let { goal ->
        GoalFormDialog(
            isBengali = isBengali,
            title = if (isBengali) "লক্ষ্য সম্পাদনা" else "Edit Savings Goal",
            confirmButtonLabel = if (isBengali) "আপডেট করুন" else "Update Goal",
            initialGoal = goal,
            onDismiss = { goalToEdit = null },
            onConfirm = { name, amountStr, targetDate, desc ->
                viewModel.updateGoal(
                    goal = goal,
                    name = name,
                    targetAmountStr = amountStr,
                    targetDate = targetDate,
                    description = desc
                ) { success, errorBn, errorEn ->
                    if (success) {
                        goalToEdit = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "লক্ষ্য সফলভাবে আপডেট হয়েছে!" else "Goal updated successfully!"
                            )
                        }
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                (if (isBengali) errorBn else errorEn) ?: "Validation error"
                            )
                        }
                    }
                }
            }
        )
    }

    // Add Money Dialog
    goalToAddMoney?.let { goal ->
        AddMoneyToGoalDialog(
            goal = goal,
            isBengali = isBengali,
            onDismiss = { goalToAddMoney = null },
            onConfirm = { amountStr ->
                viewModel.addMoneyToGoal(goal.id, amountStr) { success, errorBn, errorEn ->
                    if (success) {
                        goalToAddMoney = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "টাকা সফলভাবে জমা হয়েছে!" else "Money saved toward goal!"
                            )
                        }
                        if (AdMobRewardedManager.canOfferOptIn(context, RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY)) {
                            showSaverRewardOptIn = true
                        }
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                (if (isBengali) errorBn else errorEn) ?: "Error adding money"
                            )
                        }
                    }
                }
            }
        )
    }

    // Optional, strictly opt-in non-monetary Rewarded Ad AFTER savings deposit has already succeeded.
    if (showSaverRewardOptIn) {
        RewardedOptInDialog(
            placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
            isBengali = isBengali,
            isLoading = isLoadingSaverReward,
            onWatchAd = {
                val activity = AdMobRewardedManager.findActivity(context)
                if (activity == null) {
                    showSaverRewardOptIn = false
                    return@RewardedOptInDialog
                }
                isLoadingSaverReward = true
                AdMobRewardedManager.loadAndShowOptIn(
                    activity = activity,
                    placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY
                ) { result ->
                    isLoadingSaverReward = false
                    showSaverRewardOptIn = false
                    scope.launch {
                        when (result) {
                            is RewardedShowResult.RewardEarned -> snackbarHostState.showSnackbar(
                                if (isBengali) {
                                    "সেভার মাইলস্টোন ব্যাজ অর্জিত! (মোট পয়েন্ট: ${result.totalBadgePoints})"
                                } else {
                                    "Saver Milestone Badge earned! (Total points: ${result.totalBadgePoints})"
                                }
                            )
                            is RewardedShowResult.DismissedWithoutReward -> snackbarHostState.showSnackbar(
                                if (isBengali) "বিজ্ঞাপন সম্পূর্ণ হয়নি — ব্যাজ যোগ করা হয়নি।" else "Ad closed before completion — badge not awarded."
                            )
                            is RewardedShowResult.Unavailable -> snackbarHostState.showSnackbar(
                                if (isBengali) "এই মুহূর্তে কোনো বিজ্ঞাপন উপলব্ধ নেই।" else "No rewarded ad available right now."
                            )
                        }
                    }
                }
            },
            onSkip = {
                showSaverRewardOptIn = false
            }
        )
    }

    // Delete Confirmation Dialog
    goalToDelete?.let { goal ->
        AlertDialog(
            onDismissRequest = { goalToDelete = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "লক্ষ্য মুছে ফেলতে চান?" else "Delete Goal?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isBengali)
                        "\"${goal.name}\" সঞ্চয় লক্ষ্যটি মুছে ফেললে এর অগ্রগতি মুছে যাবে। আপনার মূল আয়/ব্যয় লেনদেন অক্ষত থাকবে।"
                    else
                        "Deleting \"${goal.name}\" will remove this goal. Your actual income/expense transactions will remain safe.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteGoal(goal.id)
                        goalToDelete = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "লক্ষ্য মুছে ফেলা হয়েছে" else "Goal deleted"
                            )
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.negative, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_goal_btn")
                ) {
                    Text(text = if (isBengali) "মুছে ফেলুন" else "Delete", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { goalToDelete = null }) {
                    Text(text = if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

// -------------------------------------------------------------------------
// ACTIVE GOAL HIGHLIGHT CARD
// -------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveGoalHighlightCard(
    goal: SavingsGoal,
    isBengali: Boolean,
    onAddMoney: () -> Unit,
    onSelect: () -> Unit
) {
    val colors = AmarTheme.colors
    val daysRemaining = goal.getDaysRemaining()
    val isOverdue = daysRemaining < 0 && !goal.isCompleted
    val progress = (goal.progressPercentage / 100.0).toFloat()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("active_savings_goal_card"),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
    ) {
        Column(modifier = Modifier.padding(AmarSpacing.md)) {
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(AmarRadius.md))
                            .background(colors.primarySubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Savings,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(AmarSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = goal.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            AmarStatusBadge(
                                text = if (isBengali) "ড্যাশবোর্ড লক্ষ্য" else "Active Goal",
                                accentColor = colors.primary,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (goal.isCompleted) {
                                if (isBengali) "লক্ষ্য সম্পূর্ণ অর্জিত!" else "Goal Completed!"
                            } else {
                                if (isBengali) "টার্গেট তারিখ: ${DateUtils.formatFriendlyDate(goal.targetDate, true)}"
                                else "Target: ${DateUtils.formatFriendlyDate(goal.targetDate, false)}"
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = if (goal.isCompleted) colors.positive else colors.textSecondary
                        )
                    }
                }

                if (!goal.isCompleted) {
                    Spacer(modifier = Modifier.width(AmarSpacing.xs))
                    Button(
                        onClick = onAddMoney,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("active_goal_add_money_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBengali) "জমা" else "Save",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.md))

            // Amount summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (isBengali) "জমা হয়েছে" else "Saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = CurrencyFormatter.format(goal.savedAmount, isBengali),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (goal.isCompleted) colors.positive else colors.primary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isBengali) "টার্গেট: ${CurrencyFormatter.format(goal.targetAmount, true)}"
                               else "Target: ${CurrencyFormatter.format(goal.targetAmount, false)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (goal.isCompleted) {
                            if (isBengali) "১০০% অর্জিত" else "100% Completed"
                        } else {
                            val percentStr = String.format("%.1f", goal.progressPercentage)
                            val displayPercent = if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr
                            "$displayPercent%"
                        },
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (goal.isCompleted) colors.positive else colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.xs))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = if (goal.isCompleted) colors.positive else colors.primary,
                trackColor = colors.surfaceSubtle
            )

            if (!goal.isCompleted) {
                Spacer(modifier = Modifier.height(AmarSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isBengali) "অবশিষ্ট: ${CurrencyFormatter.format(goal.remainingAmount, true)}"
                               else "Remaining: ${CurrencyFormatter.format(goal.remainingAmount, false)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )

                    val reqMonthly = goal.getRequiredMonthly(daysRemaining)
                    Text(
                        text = if (isOverdue) {
                            if (isBengali) "তারিখ উত্তীর্ণ" else "Target date passed"
                        } else {
                            if (isBengali) "প্রয়োজন: ~${CurrencyFormatter.format(reqMonthly, true)}/মাস"
                            else "Req: ~${CurrencyFormatter.format(reqMonthly, false)}/mo"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOverdue) colors.negative else colors.primary
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------
// SMART SAVINGS PLAN CARD
// -------------------------------------------------------------------------

@Composable
private fun SmartSavingsPlanCard(
    plan: SmartSavingsPlan,
    isBengali: Boolean
) {
    val colors = AmarTheme.colors

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_savings_plan_card"),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
    ) {
        Column(modifier = Modifier.padding(AmarSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(AmarRadius.md))
                        .background(colors.positiveSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = colors.positive,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AmarSpacing.sm))
                Column {
                    Text(
                        text = if (isBengali) "কীভাবে লক্ষ্য পূরণ করবেন? (স্মার্ট সেভিংস)" else "How to Reach Your Goal (Smart Plan)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isBengali)
                            "${plan.goalName} এর জন্য মাসিক প্রয়োজন ~${CurrencyFormatter.format(plan.requiredMonthly, true)}"
                        else
                            "Monthly needed for ${plan.goalName}: ~${CurrencyFormatter.format(plan.requiredMonthly, false)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.md))

            Text(
                text = if (isBengali) "ঐচ্ছিক ব্যয় কমিয়ে সম্ভাব্য সঞ্চয়:" else "Suggested savings from discretionary expenses:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(AmarSpacing.xs))

            plan.suggestions.forEach { sug ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(AmarRadius.md),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AmarSpacing.sm, vertical = AmarSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBengali) sug.reasonBn else sug.reasonEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali)
                                    "চলতি মাসে খরচ: ${CurrencyFormatter.format(sug.currentMonthlyExpense, true)}"
                                else
                                    "Spent this month: ${CurrencyFormatter.format(sug.currentMonthlyExpense, false)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        AmarStatusBadge(
                            text = "+${CurrencyFormatter.format(sug.potentialMonthlySavings, isBengali)}",
                            accentColor = colors.positive
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.sm))

            // Potential Total summary
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.md),
                color = colors.positiveSubtle,
                border = BorderStroke(AmarBorderWidth.hairline, colors.positive.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(AmarSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBengali) "মোট সম্ভাব্য অতিরিক্ত সঞ্চয়" else "Total Potential Extra Savings",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "+${CurrencyFormatter.format(plan.totalPotentialMonthlySavings, isBengali)} / ${if (isBengali) "মাস" else "mo"}",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = colors.positive
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = if (isBengali) "বাকি মাসিক প্রয়োজন" else "Remaining Monthly Need",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${CurrencyFormatter.format(plan.remainingRequiredMonthly, isBengali)} / ${if (isBengali) "মাস" else "mo"}",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = if (plan.remainingRequiredMonthly <= 0.0) colors.positive else colors.primary
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------
// INDIVIDUAL SAVINGS GOAL ITEM CARD
// -------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsGoalItemCard(
    goal: SavingsGoal,
    isActive: Boolean,
    isBengali: Boolean,
    onAddMoney: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetAsActive: () -> Unit,
    onSelectForPlan: () -> Unit
) {
    val colors = AmarTheme.colors
    val daysRemaining = goal.getDaysRemaining()
    val isOverdue = daysRemaining < 0 && !goal.isCompleted
    val progress = (goal.progressPercentage / 100.0).toFloat()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("goal_card_${goal.id}"),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(
            AmarBorderWidth.hairline,
            if (isActive) colors.primary.copy(alpha = 0.45f) else colors.borderSubtle
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
    ) {
        Column(modifier = Modifier.padding(AmarSpacing.md)) {
            // Header Row: Goal Name, Active Chip, Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = goal.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        if (isActive) {
                            AmarStatusBadge(
                                text = if (isBengali) "সক্রিয়" else "Active",
                                accentColor = colors.primary,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                    }

                    if (!goal.description.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = goal.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = colors.negative.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.sm))

            // Amount Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (isBengali) "জমা হয়েছে" else "Saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = CurrencyFormatter.format(goal.savedAmount, isBengali),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (goal.isCompleted) colors.positive else colors.primary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isBengali) "টার্গেট: ${CurrencyFormatter.format(goal.targetAmount, true)}"
                               else "Target: ${CurrencyFormatter.format(goal.targetAmount, false)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.textSecondary
                    )
                    Text(
                        text = if (goal.isCompleted) {
                            if (isBengali) "১০০% সম্পন্ন" else "100% Completed"
                        } else {
                            val pStr = String.format("%.1f", goal.progressPercentage)
                            "${if (isBengali) CurrencyFormatter.toBengaliDigits(pStr) else pStr}%"
                        },
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (goal.isCompleted) colors.positive else colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.xs))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = if (goal.isCompleted) colors.positive else colors.primary,
                trackColor = colors.surfaceSubtle
            )

            Spacer(modifier = Modifier.height(AmarSpacing.sm))

            // Target Date & Calculation Breakdown
            if (goal.isCompleted) {
                Surface(
                    shape = RoundedCornerShape(AmarRadius.md),
                    color = colors.positiveSubtle,
                    border = BorderStroke(AmarBorderWidth.hairline, colors.positive.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AmarSpacing.sm, vertical = AmarSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.positive,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AmarSpacing.xs))
                        Text(
                            text = if (isBengali) "লক্ষ্য অর্জিত হয়েছে! অবশিষ্ট: ৳০" else "Goal Completed! Remaining: ৳0",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.positive
                        )
                    }
                }
            } else {
                // Time & Required Breakdown
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.md),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                ) {
                    Column(modifier = Modifier.padding(AmarSpacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isBengali) "টার্গেট তারিখ: ${DateUtils.formatFriendlyDate(goal.targetDate, true)}"
                                       else "Target Date: ${DateUtils.formatFriendlyDate(goal.targetDate, false)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isBengali) "অবশিষ্ট: ${CurrencyFormatter.format(goal.remainingAmount, true)}"
                                       else "Remaining: ${CurrencyFormatter.format(goal.remainingAmount, false)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                softWrap = false
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (isOverdue) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = colors.negative, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isBengali) "টার্গেট তারিখ পার হয়ে গেছে। নতুন তারিখ নির্ধারণ করুন।"
                                           else "Target date has passed. Please update target date.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.negative,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        } else {
                            // Daily, Weekly, Monthly Breakdown
                            val reqDaily = goal.getRequiredDaily(daysRemaining)
                            val reqWeekly = goal.getRequiredWeekly(daysRemaining)
                            val reqMonthly = goal.getRequiredMonthly(daysRemaining)

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isBengali) "দৈনিক: ~${CurrencyFormatter.format(reqDaily, true)}"
                                           else "Daily: ~${CurrencyFormatter.format(reqDaily, false)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (isBengali) "সাপ্তাহিক: ~${CurrencyFormatter.format(reqWeekly, true)}"
                                           else "Weekly: ~${CurrencyFormatter.format(reqWeekly, false)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (isBengali) "মাসিক: ~${CurrencyFormatter.format(reqMonthly, true)}"
                                           else "Monthly: ~${CurrencyFormatter.format(reqMonthly, false)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AmarSpacing.sm))

            // Responsive Action Buttons FlowRow (prevents single-word mid-line wrapping on narrow screens/large font scales)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!goal.isCompleted) {
                    Button(
                        onClick = onAddMoney,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("goal_add_money_btn_${goal.id}"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White)
                    ) {
                        Icon(imageVector = Icons.Default.Paid, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBengali) "টাকা জমা" else "Save Money",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!isActive) {
                    OutlinedButton(
                        onClick = onSetAsActive,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("goal_active_btn_${goal.id}"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong)
                    ) {
                        Icon(imageVector = Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBengali) "ড্যাশবোর্ডে রাখুন" else "Show on Dash",
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSelectForPlan,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("goal_plan_btn_${goal.id}"),
                    shape = RoundedCornerShape(AmarRadius.md),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong)
                ) {
                    Icon(imageVector = Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBengali) "পরিকল্পনা" else "Plan",
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------
// ADD MONEY TO GOAL DIALOG
// -------------------------------------------------------------------------

@Composable
private fun AddMoneyToGoalDialog(
    goal: SavingsGoal,
    isBengali: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amountStr: String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val colors = AmarTheme.colors
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.borderSubtle,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    val presetAmounts = listOf("500", "1000", "2000", "5000", "10000")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        shape = RoundedCornerShape(AmarRadius.xl),
        title = {
            Text(
                text = if (isBengali) "${goal.name} এ টাকা যোগ করুন" else "Save Money for ${goal.name}",
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = if (isBengali)
                        "টার্গেট: ${CurrencyFormatter.format(goal.targetAmount, true)} | বর্তমানে আছে: ${CurrencyFormatter.format(goal.savedAmount, true)}"
                    else
                        "Target: ${CurrencyFormatter.format(goal.targetAmount, false)} | Saved: ${CurrencyFormatter.format(goal.savedAmount, false)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(AmarSpacing.sm))

                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        errorMessage = null
                    },
                    label = { Text(if (isBengali) "টাকার পরিমাণ (৳)" else "Amount (৳)") },
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it, color = colors.negative) } },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_money_amount_input"),
                    shape = RoundedCornerShape(AmarRadius.md)
                )

                Spacer(modifier = Modifier.height(AmarSpacing.xs))

                // Quick chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AmarSpacing.xs)) {
                    items(presetAmounts) { p ->
                        val isSelected = amount == p
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.sm),
                            color = if (isSelected) colors.primarySubtle else colors.surfaceSubtle,
                            border = BorderStroke(
                                AmarBorderWidth.hairline,
                                if (isSelected) colors.primary.copy(alpha = 0.5f) else colors.borderSubtle
                            ),
                            modifier = Modifier.clickable { amount = p }
                        ) {
                            Text(
                                text = "৳$p",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) colors.primary else colors.textPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val num = amount.toDoubleOrNull()
                    if (num == null || num <= 0.0) {
                        errorMessage = if (isBengali) "সঠিক টাকার পরিমাণ দিন" else "Enter a valid amount > 0"
                    } else {
                        onConfirm(amount)
                    }
                },
                shape = RoundedCornerShape(AmarRadius.md),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_add_money_btn")
            ) {
                Text(text = if (isBengali) "জমা করুন" else "Save Money", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
            }
        }
    )
}

// -------------------------------------------------------------------------
// CREATE / EDIT GOAL DIALOG
// -------------------------------------------------------------------------

@Composable
private fun GoalFormDialog(
    isBengali: Boolean,
    title: String,
    confirmButtonLabel: String,
    initialGoal: SavingsGoal?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, amountStr: String, targetDate: String, description: String?) -> Unit
) {
    var name by remember { mutableStateOf(initialGoal?.name ?: "") }
    var targetAmountStr by remember { mutableStateOf(initialGoal?.targetAmount?.let { if (it > 0) it.toLong().toString() else "" } ?: "") }
    var targetDate by remember { mutableStateOf(initialGoal?.targetDate ?: DateUtils.daysFromNow(90)) }
    var description by remember { mutableStateOf(initialGoal?.description ?: "") }

    var validationError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val colors = AmarTheme.colors
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.borderSubtle,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    val quickGoals = listOf(
        if (isBengali) "ল্যাপটপ" else "Laptop",
        if (isBengali) "ফোন" else "Phone",
        if (isBengali) "ভ্রমণ" else "Tour",
        if (isBengali) "ক্যামেরা" else "Camera",
        if (isBengali) "ইমার্জেন্সি ফান্ড" else "Emergency Fund",
        if (isBengali) "শিক্ষা" else "Education",
        if (isBengali) "নতুন পিসি" else "New PC"
    )

    fun showDatePicker() {
        val cal = Calendar.getInstance()
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = sdf.parse(targetDate)
            if (d != null) cal.time = d
        } catch (_: Exception) {}

        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosenCal = Calendar.getInstance()
                chosenCal.set(year, month, dayOfMonth)
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                targetDate = sdf.format(chosenCal.time)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = System.currentTimeMillis() + (24 * 60 * 60 * 1000)
            show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        shape = RoundedCornerShape(AmarRadius.xl),
        title = { Text(text = title, fontWeight = FontWeight.Bold, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AmarSpacing.sm)) {
                // Quick chips
                if (initialGoal == null) {
                    Text(
                        text = if (isBengali) "জনপ্রিয় লক্ষ্য:" else "Quick Suggestions:",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickGoals) { q ->
                            val isSelected = name == q
                            Surface(
                                shape = RoundedCornerShape(AmarRadius.sm),
                                color = if (isSelected) colors.primarySubtle else colors.surfaceSubtle,
                                border = BorderStroke(
                                    AmarBorderWidth.hairline,
                                    if (isSelected) colors.primary.copy(alpha = 0.5f) else colors.borderSubtle
                                ),
                                modifier = Modifier.clickable { name = q }
                            ) {
                                Text(
                                    text = q,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.primary else colors.textPrimary
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(if (isBengali) "লক্ষ্যের নাম *" else "Goal Name *") },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_name_input"),
                    shape = RoundedCornerShape(AmarRadius.md)
                )

                OutlinedTextField(
                    value = targetAmountStr,
                    onValueChange = {
                        targetAmountStr = it
                        validationError = null
                    },
                    label = { Text(if (isBengali) "টার্গেট পরিমাণ (৳) *" else "Target Amount (৳) *") },
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_amount_input"),
                    shape = RoundedCornerShape(AmarRadius.md)
                )

                OutlinedTextField(
                    value = targetDate,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(if (isBengali) "টার্গেট তারিখ *" else "Target Date *") },
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker() }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Select Date", tint = colors.textSecondary)
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker() }
                        .testTag("goal_date_input"),
                    shape = RoundedCornerShape(AmarRadius.md)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isBengali) "বিবরণ (ঐচ্ছিক)" else "Description (Optional)") },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_desc_input"),
                    shape = RoundedCornerShape(AmarRadius.md)
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = colors.negative,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        validationError = if (isBengali) "লক্ষ্যের নাম লিখুন।" else "Please enter goal name."
                        return@Button
                    }
                    val amount = targetAmountStr.toDoubleOrNull()
                    if (amount == null || amount <= 0.0) {
                        validationError = if (isBengali) "সঠিক টার্গেট পরিমাণ দিন।" else "Enter a target amount greater than zero."
                        return@Button
                    }
                    val temp = SavingsGoal(id = "", name = name, targetAmount = amount, targetDate = targetDate)
                    if (temp.getDaysRemaining() <= 0) {
                        validationError = if (isBengali) "টার্গেট তারিখ ভবিষ্যতের হতে হবে।" else "Target date must be in the future."
                        return@Button
                    }
                    onConfirm(name.trim(), targetAmountStr.trim(), targetDate, description.ifBlank { null })
                },
                shape = RoundedCornerShape(AmarRadius.md),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                modifier = Modifier.testTag("save_goal_dialog_btn")
            ) {
                Text(text = confirmButtonLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
            }
        }
    )
}
