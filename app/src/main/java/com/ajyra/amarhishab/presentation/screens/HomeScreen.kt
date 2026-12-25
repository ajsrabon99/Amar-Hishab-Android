package com.ajyra.amarhishab.presentation.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.R
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.CategoryExpense
import com.ajyra.amarhishab.presentation.components.AccountBalancePill
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.CarryForwardVarianceBanner
import com.ajyra.amarhishab.presentation.components.DashboardFinancialBreakdownCharts
import com.ajyra.amarhishab.presentation.components.DashboardSkeleton
import com.ajyra.amarhishab.presentation.components.EmptyStateView
import com.ajyra.amarhishab.presentation.components.HeroBalanceCard
import com.ajyra.amarhishab.presentation.components.SmartSpendingCard
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.presentation.components.TransactionRowItem
import com.ajyra.amarhishab.presentation.components.WalletHoldingsNoticeCard
import com.ajyra.amarhishab.presentation.components.WorkspaceSwitcher
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SmartSpendingViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.MoneyMath
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    dashboardViewModel: DashboardViewModel,
    isBengali: Boolean,
    unreadNotificationCount: Int = 0,
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToStatement: () -> Unit = {},
    onNavigateToImportData: () -> Unit = {},
    onNavigateToCustomCategories: () -> Unit = {},
    onNavigateToSavingsGoals: () -> Unit = {},
    smartSpendingViewModel: SmartSpendingViewModel? = null,
    onNavigateToSmartSpending: () -> Unit = {},
    onNavigateToAddTransaction: (isExpense: Boolean) -> Unit,
    onNavigateToTransfer: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToAccounts: () -> Unit = {},
    onNavigateToAccountDetail: (String) -> Unit = {},
    onNavigateToAddAccount: () -> Unit = {},
    onNavigateToDebtDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }
    val summary by dashboardViewModel.summary.collectAsState()
    val activeAccountBalances by dashboardViewModel.activeAccountBalances.collectAsState()
    val debtOverview by dashboardViewModel.debtOverview.collectAsState()
    val activePeriod by dashboardViewModel.activePeriod.collectAsState()
    val hasCarryForwardVariance by dashboardViewModel.hasCarryForwardVariance.collectAsState()
    val monthlyComparison by dashboardViewModel.monthlyComparison.collectAsState()
    val recentTransactions by dashboardViewModel.recentTransactions.collectAsState()
    val categoryIncomes by dashboardViewModel.categoryIncomes.collectAsState()
    val categoryExpenses by dashboardViewModel.categoryExpenses.collectAsState()
    val activeGoal by dashboardViewModel.activeSavingsGoal.collectAsState()
    val isRefreshing by dashboardViewModel.isRefreshing.collectAsState()
    val isInitialLoading by dashboardViewModel.isInitialLoading.collectAsState()
    val syncMessage by dashboardViewModel.syncMessage.collectAsState()
    val currentUser by dashboardViewModel.currentUser.collectAsState()
    val activeWorkspace by dashboardViewModel.activeWorkspace.collectAsState()
    val isBalanceHidden by dashboardViewModel.isBalanceHidden.collectAsState()
    val smartSpendingSummary by (smartSpendingViewModel?.summary ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.ajyra.amarhishab.model.SmartSpendingSummary()) }).collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showWorkspaceSwitchDialog by remember { mutableStateOf(false) }

    val avatarUri = currentUser?.avatarUri
    val avatarBitmap = remember(avatarUri) {
        if (!avatarUri.isNullOrBlank()) {
            try {
                val f = File(avatarUri)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            } catch (_: Exception) {
                null
            }
        } else null
    }

    LaunchedEffect(syncMessage) {
        syncMessage?.let {
            snackbarHostState.showSnackbar(it)
            dashboardViewModel.clearSyncMessage()
        }
    }

    val colors = AmarTheme.colors

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(AmarRadius.sm))
                                .clickable { showWorkspaceSwitchDialog = true }
                                .testTag("dashboard_profile_avatar")
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap.asImageBitmap(),
                                    contentDescription = "Profile Photo",
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.amar_hishab_icon),
                                    contentDescription = "Amar Hishab Logo",
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (activeWorkspace == com.ajyra.amarhishab.model.Workspace.BUSINESS) {
                                            if (isBengali) "ব্যবসায়িক হিসাব" else "Business Account"
                                        } else {
                                            currentUser?.displayName?.ifBlank { null } ?: (if (isBengali) "ব্যক্তিগত হিসাব" else "Personal Account")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Switch Account",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (activeWorkspace == com.ajyra.amarhishab.model.Workspace.BUSINESS) {
                                        if (isBengali) "ব্যবসায়িক ড্যাশবোর্ড" else "Business Dashboard"
                                    } else {
                                        if (isBengali) "ব্যক্তিগত ড্যাশবোর্ড" else "Personal Dashboard"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { dashboardViewModel.refresh() },
                            modifier = Modifier.testTag("dashboard_refresh_button")
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(19.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = if (isBengali) "রিফ্রেশ" else "Refresh",
                                    tint = colors.textSecondary
                                )
                            }
                        }

                        IconButton(
                            onClick = onNavigateToNotifications,
                            modifier = Modifier.testTag("dashboard_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotificationCount > 0) {
                                        Badge(
                                            containerColor = colors.primary,
                                            contentColor = Color.White
                                        ) {
                                            Text(text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = if (isBengali) "বিজ্ঞপ্তি" else "Notifications",
                                    tint = colors.textSecondary
                                )
                            }
                        }

                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.testTag("dashboard_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = if (isBengali) "সেটিংস" else "Settings",
                                tint = colors.textSecondary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCanvas
                    )
                )
                HorizontalDivider(
                    thickness = AmarBorderWidth.hairline,
                    color = colors.borderSubtle
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (isInitialLoading) {
            DashboardSkeleton(
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { dashboardViewModel.refresh() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_screen_scroll"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
            // Immediate One-Tap Personal / Business Workspace Switcher
            item {
                WorkspaceSwitcher(
                    activeWorkspace = activeWorkspace,
                    isBengali = isBengali,
                    onSelectWorkspace = { target -> dashboardViewModel.switchWorkspace(target) },
                    compact = true,
                    personalTestTag = "home_workspace_switch_personal",
                    businessTestTag = "home_workspace_switch_business"
                )
            }

            // Midnight Balance Card (100% Preserved Visual Design)
            item {
                HeroBalanceCard(
                    totalBalance = summary.totalBalance,
                    totalIncome = summary.totalIncome,
                    totalExpense = summary.totalExpense,
                    isBengali = isBengali,
                    isBalanceHidden = isBalanceHidden,
                    onToggleHideBalance = { dashboardViewModel.toggleBalanceVisibility() },
                    onIncomeClick = { onNavigateToAddTransaction(false) },
                    onExpenseClick = { onNavigateToAddTransaction(true) },
                    onTransferClick = onNavigateToTransfer,
                    openingBalance = summary.openingBalance,
                    activePeriodLabel = summary.activePeriodLabel,
                    periodStartDate = activePeriod?.startDate ?: "",
                    isMultiMonthContinued = summary.isMultiMonthContinued
                )
            }

            if (hasCarryForwardVariance) {
                item {
                    CarryForwardVarianceBanner(
                        varianceAmount = summary.carryForwardVariance,
                        isBengali = isBengali
                    )
                }
            }

            // Quick Tools Hub (Savings Goals, Statement, Import)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Savings Goals Tool
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable { onNavigateToSavingsGoals() }
                            .testTag("quick_tool_savings_goals"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(colors.primarySubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Savings,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBengali) "সঞ্চয় লক্ষ্য" else "Goals",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    // Statement Tool
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable { onNavigateToStatement() }
                            .testTag("quick_tool_statement"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(colors.accentTealSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = colors.accentTeal,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBengali) "স্টেটমেন্ট" else "Statement",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    // Import Tool
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable { onNavigateToImportData() }
                            .testTag("quick_tool_import"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(colors.infoSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FileUpload,
                                    contentDescription = null,
                                    tint = colors.info,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBengali) "ইমপোর্ট" else "Import",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Smart Spending Planner Card
            item {
                SmartSpendingCard(
                    summary = smartSpendingSummary,
                    isBengali = isBengali,
                    onViewDetails = onNavigateToSmartSpending
                )
            }

            // Dashboard Active Savings Goal Card
            activeGoal?.let { goal ->
                item {
                    val daysRemaining = goal.getDaysRemaining()
                    val isOverdue = daysRemaining < 0 && !goal.isCompleted
                    val progress = (goal.progressPercentage / 100.0).toFloat()

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable { onNavigateToSavingsGoals() }
                            .testTag("dashboard_active_savings_goal"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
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
                                            .clip(RoundedCornerShape(AmarRadius.md))
                                            .background(colors.primarySubtle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Savings,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = goal.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (goal.isCompleted) {
                                    Surface(
                                        shape = RoundedCornerShape(AmarRadius.sm),
                                        color = colors.positiveSubtle
                                    ) {
                                        Text(
                                            text = if (isBengali) "লক্ষ্য অর্জিত" else "Goal Completed",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positive,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    val percentStr = String.format("%.0f", goal.progressPercentage)
                                    Text(
                                        text = "${if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr}%",
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = if (goal.isCompleted) colors.positive else colors.primary,
                                trackColor = colors.surfaceSubtle
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${CurrencyFormatter.format(goal.savedAmount, isBengali)} / ${CurrencyFormatter.format(goal.targetAmount, isBengali)}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )

                                if (!goal.isCompleted) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val reqMonthly = goal.getRequiredMonthly(daysRemaining)
                                    Text(
                                        text = if (isOverdue) {
                                            if (isBengali) "তারিখ পার হয়েছে" else "Date passed"
                                        } else {
                                            if (isBengali) "মাসিক: ~${CurrencyFormatter.format(reqMonthly, true)}"
                                            else "Req: ~${CurrencyFormatter.format(reqMonthly, false)}/mo"
                                        },
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOverdue) colors.negative else colors.primary,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Accounts breakdown horizontal scroll
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBengali) "অ্যাকাউন্ট ব্যালেন্স" else "Accounts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = onNavigateToAddAccount,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("home_add_account_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = colors.primary
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isBengali) "নতুন" else "Add",
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = onNavigateToAccounts,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("home_manage_accounts_button")
                            ) {
                                Text(
                                    text = if (isBengali) "পরিচালনা" else "Manage",
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeAccountBalances.isNotEmpty()) {
                            activeAccountBalances.forEach { accSummary ->
                                AccountBalancePill(
                                    summary = accSummary,
                                    isBengali = isBengali,
                                    onClick = { onNavigateToAccountDetail(accSummary.account.id) }
                                )
                            }
                        } else {
                            AccountBalancePill(
                                accountType = AccountType.CASH,
                                balance = summary.cashBalance,
                                isBengali = isBengali
                            )
                            AccountBalancePill(
                                accountType = AccountType.BANK,
                                balance = summary.bankBalance,
                                isBengali = isBengali
                            )
                            AccountBalancePill(
                                accountType = AccountType.BKASH,
                                balance = summary.bkashBalance,
                                isBengali = isBengali
                            )
                            AccountBalancePill(
                                accountType = AccountType.NAGAD,
                                balance = summary.nagadBalance,
                                isBengali = isBengali
                            )
                        }
                    }
                    if (MoneyMath.toPoisha(summary.actualWalletTotal) != MoneyMath.toPoisha(summary.totalBalance)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        WalletHoldingsNoticeCard(
                            actualWalletTotal = summary.actualWalletTotal,
                            isBengali = isBengali
                        )
                    }
                }
            }

            // Debt & Lending quick overview banner
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AmarRadius.lg))
                        .clickable { onNavigateToDebtDashboard() }
                        .testTag("home_debt_overview_card"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(AmarRadius.md))
                                .background(colors.primarySubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Handshake,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBengali) "ধার ও পাওনা" else "Debt & Lending",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            val hasDebtActivity = MoneyMath.toPoisha(debtOverview.receivableRemaining) > 0L ||
                                MoneyMath.toPoisha(debtOverview.payableRemaining) > 0L
                            Text(
                                text = if (hasDebtActivity) {
                                    if (isBengali) {
                                        "পাওনা: ${CurrencyFormatter.format(debtOverview.receivableRemaining, true)} • দেনা: ${CurrencyFormatter.format(debtOverview.payableRemaining, true)}"
                                    } else {
                                        "Receivable: ${CurrencyFormatter.format(debtOverview.receivableRemaining, false)} • Payable: ${CurrencyFormatter.format(debtOverview.payableRemaining, false)}"
                                    }
                                } else {
                                    if (isBengali) "টাকা ধার দেওয়া ও নেওয়ার হিসাব আলাদাভাবে রাখুন" else "Track money lent and borrowed separately from income"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                }
            }

            // Net Cash Flow Health Card
            item {
                val netFlow = summary.totalSaved
                val savingsRate = summary.savingsRate.coerceIn(0.0, 100.0).toInt()

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBengali) "ক্যাশ ফ্লো স্ট্যাটাস" else "Cash Flow Overview",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(AmarRadius.sm),
                                color = if (netFlow >= 0) colors.positiveSubtle else colors.negativeSubtle
                            ) {
                                Text(
                                    text = if (netFlow >= 0) {
                                        if (isBengali) "+ উদ্ধৃত্ত" else "+ Surplus"
                                    } else {
                                        if (isBengali) "- ঘাটতি" else "- Deficit"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (netFlow >= 0) colors.positive else colors.negative,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "নিট ক্যাশ ফ্লো" else "Net Savings",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = CurrencyFormatter.format(netFlow, isBengali),
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (netFlow >= 0) colors.positive else colors.negative,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (summary.totalIncome > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isBengali) "সঞ্চয় হার: ${CurrencyFormatter.toBengaliDigits(savingsRate.toString())}%"
                                           else "Savings Rate: $savingsRate%",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textSecondary,
                                    softWrap = false
                                )
                            }
                        }

                        if (summary.totalIncome > 0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (savingsRate / 100f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = colors.primary,
                                trackColor = colors.surfaceSubtle
                            )
                        }
                    }
                }
            }

            // Side-by-Side Income & Expense Donut Breakdown Charts
            item {
                DashboardFinancialBreakdownCharts(
                    totalIncome = summary.totalIncome,
                    totalExpense = summary.totalExpense,
                    categoryIncomes = categoryIncomes,
                    categoryExpenses = categoryExpenses,
                    isBalanceHidden = isBalanceHidden,
                    isBengali = isBengali,
                    resolveCategoryName = { categoryKey ->
                        categoryManager.getCategoryDisplayName(categoryKey, isBengali)
                    }
                )
            }

            // Monthly Comparison Section (This Month vs Previous Month)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_monthly_comparison"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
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
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(AmarRadius.md))
                                        .background(colors.primarySubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBengali) "মাসিক তুলনা" else "Monthly Comparison",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isBengali) "চলতি বনাম পূর্ববর্তী মাস" else "This Month vs Previous Month",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (monthlyComparison.thisMonthTxCount > 0 || monthlyComparison.prevMonthTxCount > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(AmarRadius.sm),
                                    color = colors.surfaceSubtle
                                ) {
                                    Text(
                                        text = if (isBengali) "${monthlyComparison.thisMonthTxCount} টি লেনদেন" else "${monthlyComparison.thisMonthTxCount} txns",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        MonthlyComparisonRow(
                            title = if (isBengali) "আয়" else "Income",
                            thisMonthAmount = monthlyComparison.thisMonthIncome,
                            prevMonthAmount = monthlyComparison.prevMonthIncome,
                            changePct = monthlyComparison.incomeChangePct,
                            isIncome = true,
                            isBengali = isBengali
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = colors.borderSubtle)
                        Spacer(modifier = Modifier.height(10.dp))

                        MonthlyComparisonRow(
                            title = if (isBengali) "ব্যয়" else "Expense",
                            thisMonthAmount = monthlyComparison.thisMonthExpense,
                            prevMonthAmount = monthlyComparison.prevMonthExpense,
                            changePct = monthlyComparison.expenseChangePct,
                            isIncome = false,
                            isBengali = isBengali
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = colors.borderSubtle)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "অবশিষ্ট সঞ্চয়" else "Net Remaining",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = CurrencyFormatter.format(monthlyComparison.thisMonthNet, isBengali),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (monthlyComparison.thisMonthNet >= 0) colors.positive else colors.negative,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isBengali) "পূর্বের মাস: ${CurrencyFormatter.format(monthlyComparison.prevMonthNet, true)}"
                                    else "Prev Month: ${CurrencyFormatter.format(monthlyComparison.prevMonthNet, false)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary,
                                    softWrap = false
                                )
                                val netSign = if (monthlyComparison.netChangePct > 0) "+" else ""
                                val netColor = if (monthlyComparison.thisMonthNet >= monthlyComparison.prevMonthNet) colors.positive else colors.negative
                                Text(
                                    text = "$netSign${String.format("%.1f", monthlyComparison.netChangePct)}%",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = netColor,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Expense Summary by Category
            if (categoryExpenses.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_expense_summary_card"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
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
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(AmarRadius.md))
                                            .background(colors.negativeSubtle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PieChart,
                                            contentDescription = null,
                                            tint = colors.negative,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (isBengali) "ব্যয় বিবরণী" else "Expense Summary",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = CurrencyFormatter.format(summary.totalExpense, isBengali),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.negative,
                                    softWrap = false
                                )
                            }

                            categoryExpenses.take(5).forEach { catExpense ->
                                val percentStr = String.format("%.1f", catExpense.percentage)
                                val displayPercent = if (isBengali) CurrencyFormatter.toBengaliDigits(percentStr) else percentStr
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = catExpense.category,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${CurrencyFormatter.format(catExpense.amount, isBengali)} ($displayPercent%)",
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary,
                                            softWrap = false
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (catExpense.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = colors.negative,
                                        trackColor = colors.surfaceSubtle
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Transactions header
            item {
                AmarSectionHeader(
                    title = if (isBengali) "সাম্প্রতিক লেনদেন" else "Recent Transactions",
                    actionLabel = if (isBengali) "সব দেখুন" else "View All",
                    actionModifier = Modifier.testTag("home_view_all_transactions"),
                    onActionClick = onNavigateToTransactions
                )
            }

            // Recent Transactions List
            if (recentTransactions.isEmpty()) {
                item {
                    EmptyStateView(
                        title = if (isBengali) "কোনো লেনদেন নেই" else "No Recent Transactions",
                        subtitle = if (isBengali)
                            "নতুন আয় বা ব্যয় যোগ করে আপনার হিসাব শুরু করুন"
                        else
                            "Start managing your money by adding an income or expense",
                        actionLabel = if (isBengali) "+ লেনদেন যোগ করুন" else "+ Add Transaction",
                        onActionClick = { onNavigateToAddTransaction(true) }
                    )
                }
            } else {
                val accountList = activeAccountBalances.map { it.account }
                items(recentTransactions, key = { it.id }) { transaction ->
                    val accLabel = FinancialAccountRepository.resolveAccountDisplayName(
                        transaction.accountCode,
                        accountList,
                        isBengali
                    )
                    TransactionRowItem(
                        transaction = transaction,
                        isBengali = isBengali,
                        onClick = onNavigateToTransactions,
                        accountDisplayName = accLabel
                    )
                }
            }

            item {
                AdMobBanner(
                    placement = AdPlacement.HOME,
                    modifier = Modifier.testTag(AdPlacement.HOME.testTag)
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    }
}

    if (showWorkspaceSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showWorkspaceSwitchDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBengali) "হিসাবের ধরন পরিবর্তন" else "Switch Workspace",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isBengali)
                            "ব্যক্তিগত ও ব্যবসায়িক হিসাব সম্পূর্ণ আলাদা। প্রতিটি হিসাবের নিজস্ব ব্যালেন্স, রিপোর্ট ও লেনদেন সুরক্ষিত থাকে।"
                        else
                            "Personal and Business accounts remain strictly separate. Each workspace maintains its own isolated balances and records.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val isPersonalSelected = activeWorkspace == com.ajyra.amarhishab.model.Workspace.PERSONAL
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable {
                                dashboardViewModel.switchWorkspace(com.ajyra.amarhishab.model.Workspace.PERSONAL)
                                showWorkspaceSwitchDialog = false
                            }
                            .testTag("switch_to_personal_workspace"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isPersonalSelected) colors.primarySubtle else colors.surfaceElevated
                        ),
                        border = if (isPersonalSelected) BorderStroke(AmarBorderWidth.focused, colors.primary) else BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(if (isPersonalSelected) colors.primary else colors.surfaceSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (isPersonalSelected) Color.White else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "ব্যক্তিগত হিসাব" else "Personal Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPersonalSelected) colors.primary else colors.textPrimary
                                )
                                Text(
                                    text = if (isBengali) "দৈনন্দিন খরচ, ব্যক্তিগত সঞ্চয় ও বাজেট" else "Personal expenses, savings & daily budget",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (isPersonalSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Active",
                                    tint = colors.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    val isBusinessSelected = activeWorkspace == com.ajyra.amarhishab.model.Workspace.BUSINESS
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AmarRadius.lg))
                            .clickable {
                                dashboardViewModel.switchWorkspace(com.ajyra.amarhishab.model.Workspace.BUSINESS)
                                showWorkspaceSwitchDialog = false
                            }
                            .testTag("switch_to_business_workspace"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isBusinessSelected) colors.accentTealSubtle else colors.surfaceElevated
                        ),
                        border = if (isBusinessSelected) BorderStroke(AmarBorderWidth.focused, colors.accentTeal) else BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .background(if (isBusinessSelected) colors.accentTeal else colors.surfaceSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Business,
                                    contentDescription = null,
                                    tint = if (isBusinessSelected) Color.White else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "ব্যবসায়িক হিসাব" else "Business Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBusinessSelected) colors.accentTeal else colors.textPrimary
                                )
                                Text(
                                    text = if (isBengali) "ব্যবসায়ের নগদ প্রবাহ, আয় ও বাণিজ্যিক খরচ" else "Business cashflow, revenues & trade expenses",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (isBusinessSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Active",
                                    tint = colors.accentTeal,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWorkspaceSwitchDialog = false
                        onNavigateToProfile()
                    }
                ) {
                    Text(
                        text = if (isBengali) "প্রোফাইল পরিচালনা" else "Manage Profile",
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showWorkspaceSwitchDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun MonthlyComparisonRow(
    title: String,
    thisMonthAmount: Double,
    prevMonthAmount: Double,
    changePct: Double,
    isIncome: Boolean,
    isBengali: Boolean
) {
    val colors = AmarTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${if (isBengali) "চলতি মাস: " else "This Month: "}${CurrencyFormatter.format(thisMonthAmount, isBengali)}",
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (isIncome) colors.positive else colors.negative
            )
            Text(
                text = "${if (isBengali) "পূর্বের মাস: " else "Prev Month: "}${CurrencyFormatter.format(prevMonthAmount, isBengali)}",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        val sign = if (changePct > 0) "+" else ""
        val pctStr = "$sign${String.format("%.1f", changePct)}%"
        val displayPct = if (isBengali) CurrencyFormatter.toBengaliDigits(pctStr) else pctStr

        val badgeColor = if (isIncome) {
            if (changePct >= 0) colors.positive else colors.negative
        } else {
            if (changePct <= 0) colors.positive else colors.negative
        }

        Surface(
            shape = RoundedCornerShape(AmarRadius.sm),
            color = badgeColor.copy(alpha = 0.13f)
        ) {
            Text(
                text = displayPct,
                style = MaterialTheme.typography.labelMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

