package com.ajyra.amarhishab.presentation.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ajyra.amarhishab.presentation.components.AddActionBottomSheet
import com.ajyra.amarhishab.presentation.components.AmarBottomNavigationBar
import com.ajyra.amarhishab.presentation.components.PeriodTransitionDialogs
import com.ajyra.amarhishab.presentation.screens.AccountDetailScreen
import com.ajyra.amarhishab.presentation.screens.AccountHubScreen
import com.ajyra.amarhishab.presentation.screens.AddEditAccountScreen
import com.ajyra.amarhishab.presentation.screens.AddEditDebtScreen
import com.ajyra.amarhishab.presentation.screens.AddTransactionScreen
import com.ajyra.amarhishab.presentation.screens.CustomCategoriesScreen
import com.ajyra.amarhishab.presentation.screens.DebtDashboardScreen
import com.ajyra.amarhishab.presentation.screens.DebtDetailScreen
import com.ajyra.amarhishab.presentation.screens.EditTransactionScreen
import com.ajyra.amarhishab.presentation.screens.HomeScreen
import com.ajyra.amarhishab.presentation.screens.ImportDataScreen
import com.ajyra.amarhishab.presentation.screens.NotificationCenterScreen
import com.ajyra.amarhishab.presentation.screens.NotificationScreen
import com.ajyra.amarhishab.presentation.screens.ProfileScreen
import com.ajyra.amarhishab.presentation.screens.ReportsScreen
import com.ajyra.amarhishab.presentation.screens.SavingsGoalsScreen
import com.ajyra.amarhishab.presentation.screens.SettingsScreen
import com.ajyra.amarhishab.presentation.screens.SmartSpendingScreen
import com.ajyra.amarhishab.presentation.screens.StatementScreen
import com.ajyra.amarhishab.presentation.screens.TransactionsScreen
import com.ajyra.amarhishab.presentation.screens.TransferScreen
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.DashboardViewModel
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.presentation.viewmodel.NotificationCenterViewModel
import com.ajyra.amarhishab.presentation.viewmodel.NotificationViewModel
import com.ajyra.amarhishab.presentation.viewmodel.PeriodTransitionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ProfileViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ReportsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SavingsGoalsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SmartSpendingViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.TransferViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ViewModelFactory
import com.ajyra.amarhishab.ui.theme.AmarTheme

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    initialDestination: String? = null,
    deepLinkTrigger: Int = 0,
    onDeepLinkHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val factory = remember { ViewModelFactory(context) }

    LaunchedEffect(initialDestination, deepLinkTrigger) {
        if (!initialDestination.isNullOrBlank() && initialDestination != Screen.Home.route) {
            navController.navigate(initialDestination) {
                launchSingleTop = true
            }
            onDeepLinkHandled()
        }
    }

    val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
    val transactionsViewModel: TransactionsViewModel = viewModel(factory = factory)
    val addTransactionViewModel: AddTransactionViewModel = viewModel(factory = factory)
    val transferViewModel: TransferViewModel = viewModel(factory = factory)
    val reportsViewModel: ReportsViewModel = viewModel(factory = factory)
    val profileViewModel: ProfileViewModel = viewModel(factory = factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
    val notificationViewModel: NotificationViewModel = viewModel(factory = factory)
    val notificationCenterViewModel: NotificationCenterViewModel = viewModel(factory = factory)
    val savingsGoalsViewModel: SavingsGoalsViewModel = viewModel(factory = factory)
    val smartSpendingViewModel: SmartSpendingViewModel = viewModel(factory = factory)
    val periodTransitionViewModel: PeriodTransitionViewModel = viewModel(factory = factory)
    val accountViewModel: AccountManagementViewModel = viewModel(factory = factory)
    val debtViewModel: DebtViewModel = viewModel(factory = factory)

    val language by profileViewModel.language.collectAsState()
    val isBengali = language == "bn"
    val unreadCount by notificationViewModel.unreadCount.collectAsState()
    val activeWorkspace by dashboardViewModel.activeWorkspace.collectAsState()
    val periodDialogState by periodTransitionViewModel.dialogState.collectAsState()
    val isPeriodProcessing by periodTransitionViewModel.isProcessing.collectAsState()
    val periodErrorMessage by periodTransitionViewModel.errorMessage.collectAsState()
    val unlockedPeriodIds by transactionsViewModel.unlockedPeriodIds.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                periodTransitionViewModel.evaluateTransition()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(activeWorkspace) {
        periodTransitionViewModel.evaluateTransition(activeWorkspace.id)
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(currentRoute) {
        currentRoute?.let { route ->
            val cleanScreenName = when {
                route.startsWith("home") -> "home"
                route.startsWith("transactions") -> "transactions"
                route.startsWith("reports") -> {
                    com.ajyra.amarhishab.analytics.AnalyticsManager.logEvent(
                        com.ajyra.amarhishab.analytics.AnalyticsManager.EVENT_REPORT_VIEWED
                    )
                    "reports"
                }
                route.startsWith("profile") -> {
                    com.ajyra.amarhishab.analytics.AnalyticsManager.logEvent(
                        com.ajyra.amarhishab.analytics.AnalyticsManager.EVENT_PROFILE_OPENED
                    )
                    "profile"
                }
                route.startsWith("settings") -> {
                    com.ajyra.amarhishab.analytics.AnalyticsManager.logEvent(
                        com.ajyra.amarhishab.analytics.AnalyticsManager.EVENT_SETTINGS_OPENED
                    )
                    "settings"
                }
                route.startsWith("smart_spending") -> {
                    com.ajyra.amarhishab.analytics.AnalyticsManager.logEvent(
                        com.ajyra.amarhishab.analytics.AnalyticsManager.EVENT_SMART_SPENDING_VIEWED
                    )
                    "smart_spending"
                }
                route.startsWith("savings_goals") -> "savings_goals"
                route.startsWith("statement") -> "statement"
                route.startsWith("import_data") -> "import_data"
                route.startsWith("add_transaction") -> "add_transaction"
                route.startsWith("edit_transaction") -> "edit_transaction"
                route.startsWith("transfer") -> "transfer"
                route.startsWith("custom_categories") -> "custom_categories"
                route.startsWith("notification_center") -> "notification_center"
                route.startsWith("notifications") -> "notifications"
                route.startsWith("account_detail") -> "account_detail"
                route.startsWith("add_edit_account") -> "add_edit_account"
                route == "account" -> "account"
                route.startsWith("debts") -> "debts"
                route.startsWith("add_edit_debt") -> "add_edit_debt"
                route.startsWith("debt_detail") -> "debt_detail"
                else -> route.substringBefore("/")
            }
            com.ajyra.amarhishab.analytics.AnalyticsManager.logScreenView(cleanScreenName)
            if (route.startsWith("settings")) {
                settingsViewModel.refreshNotificationToggles()
            }
        }
    }

    val bottomNavItems = listOf(
        Screen.Home,
        Screen.Transactions,
        Screen.Add,
        Screen.Reports,
        Screen.Account
    )

    val bottomBarRoutes = setOf(
        Screen.Home.route,
        Screen.Transactions.route,
        Screen.Reports.route,
        Screen.Account.route
    )

    var showAddMenuSheet by remember { mutableStateOf(false) }

    val showBottomBar = currentRoute in bottomBarRoutes
    val density = LocalDensity.current
    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > WindowInsets.navigationBars.getBottom(density)

    Scaffold(
        containerColor = AmarTheme.colors.surfaceCanvas,
        bottomBar = {
            if (showBottomBar && !isKeyboardVisible) {
                AmarBottomNavigationBar(
                    items = bottomNavItems,
                    currentRoute = currentRoute,
                    isBengali = isBengali,
                    onItemSelected = { screen ->
                        if (screen == Screen.Add) {
                            showAddMenuSheet = true
                        } else if (currentRoute != screen.route) {
                            navController.navigate(screen.route) {
                                popUpTo(Screen.Home.route) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onAddClick = { showAddMenuSheet = true },
                    isAddMenuOpen = showAddMenuSheet
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            enterTransition = {
                fadeIn(animationSpec = tween(220))
            },
            exitTransition = {
                fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(220))
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(180))
            }
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    dashboardViewModel = dashboardViewModel,
                    isBengali = isBengali,
                    unreadNotificationCount = unreadCount,
                    onNavigateToNotifications = {
                        navController.navigate(Screen.Notifications.route)
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    },
                    onNavigateToProfile = {
                        navController.navigate(Screen.Profile.route)
                    },
                    onNavigateToStatement = {
                        navController.navigate(Screen.Statement.route)
                    },
                    onNavigateToImportData = {
                        navController.navigate(Screen.ImportData.route)
                    },
                    onNavigateToCustomCategories = {
                        navController.navigate(Screen.CustomCategories.route)
                    },
                    onNavigateToSavingsGoals = {
                        navController.navigate(Screen.SavingsGoals.route)
                    },
                    smartSpendingViewModel = smartSpendingViewModel,
                    onNavigateToSmartSpending = {
                        navController.navigate(Screen.SmartSpending.route)
                    },
                    onNavigateToAddTransaction = { isExpense ->
                        navController.navigate(Screen.AddTransaction.createRoute(isExpense))
                    },
                    onNavigateToTransfer = {
                        navController.navigate(Screen.Transfer.route)
                    },
                    onNavigateToTransactions = {
                        navController.navigate(Screen.Transactions.route)
                    },
                    onNavigateToAccounts = {
                        navController.navigate(Screen.Account.route) {
                            popUpTo(Screen.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToAccountDetail = { accountId ->
                        navController.navigate(Screen.AccountDetail.createRoute(accountId))
                    },
                    onNavigateToAddAccount = {
                        navController.navigate(Screen.AddEditAccount.createRoute())
                    },
                    onNavigateToDebtDashboard = {
                        navController.navigate(Screen.DebtDashboard.route)
                    }
                )
            }
            composable(Screen.Transactions.route) {
                TransactionsScreen(
                    transactionsViewModel = transactionsViewModel,
                    isBengali = isBengali,
                    onNavigateToAddTransaction = { isExpense ->
                        navController.navigate(Screen.AddTransaction.createRoute(isExpense))
                    },
                    onNavigateToEditTransaction = { transactionId ->
                        navController.navigate(Screen.EditTransaction.createRoute(transactionId))
                    }
                )
            }
            composable(Screen.Reports.route) {
                ReportsScreen(
                    reportsViewModel = reportsViewModel,
                    isBengali = isBengali,
                    onNavigateToDebtDashboard = {
                        navController.navigate(Screen.DebtDashboard.route)
                    }
                )
            }
            composable(Screen.Account.route) {
                AccountHubScreen(
                    accountViewModel = accountViewModel,
                    profileViewModel = profileViewModel,
                    isBengali = isBengali,
                    onNavigateToAddAccount = {
                        navController.navigate(Screen.AddEditAccount.createRoute())
                    },
                    onNavigateToAccountDetail = { accountId ->
                        navController.navigate(Screen.AccountDetail.createRoute(accountId))
                    },
                    onNavigateToTransfer = {
                        navController.navigate(Screen.Transfer.route)
                    },
                    onNavigateToDebtDashboard = {
                        navController.navigate(Screen.DebtDashboard.route)
                    },
                    onNavigateToProfile = {
                        navController.navigate(Screen.Profile.route)
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    },
                    onNavigateToStatement = {
                        navController.navigate(Screen.Statement.route)
                    },
                    onNavigateToImportData = {
                        navController.navigate(Screen.ImportData.route)
                    },
                    onNavigateToCustomCategories = {
                        navController.navigate(Screen.CustomCategories.route)
                    },
                    onNavigateToSavingsGoals = {
                        navController.navigate(Screen.SavingsGoals.route)
                    }
                )
            }
            composable(
                route = Screen.AccountDetail.route,
                arguments = listOf(navArgument("accountId") { type = NavType.StringType })
            ) { backStackEntry ->
                val accountId = backStackEntry.arguments?.getString("accountId") ?: ""
                AccountDetailScreen(
                    accountId = accountId,
                    viewModel = accountViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToEditAccount = { editId ->
                        navController.navigate(Screen.AddEditAccount.createRoute(editId))
                    },
                    onNavigateToTransfer = {
                        navController.navigate(Screen.Transfer.route)
                    }
                )
            }
            composable(
                route = Screen.AddEditAccount.route,
                arguments = listOf(
                    navArgument("accountId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val accountId = backStackEntry.arguments?.getString("accountId")
                AddEditAccountScreen(
                    accountId = accountId,
                    viewModel = accountViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.DebtDashboard.route) {
                DebtDashboardScreen(
                    viewModel = debtViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAddDebt = {
                        navController.navigate(Screen.AddEditDebt.createRoute())
                    },
                    onNavigateToDebtDetail = { debtId ->
                        navController.navigate(Screen.DebtDetail.createRoute(debtId))
                    }
                )
            }
            composable(
                route = Screen.AddEditDebt.route,
                arguments = listOf(
                    navArgument("debtId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("direction") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val debtId = backStackEntry.arguments?.getString("debtId")
                val direction = backStackEntry.arguments?.getString("direction")
                AddEditDebtScreen(
                    debtId = debtId,
                    initialDirectionCode = direction,
                    viewModel = debtViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.DebtDetail.route,
                arguments = listOf(navArgument("debtId") { type = NavType.StringType })
            ) { backStackEntry ->
                val debtId = backStackEntry.arguments?.getString("debtId") ?: ""
                DebtDetailScreen(
                    debtId = debtId,
                    viewModel = debtViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToEditDebt = { editDebtId ->
                        navController.navigate(Screen.AddEditDebt.createRoute(debtId = editDebtId))
                    }
                )
            }
            composable(Screen.Profile.route) {
                ProfileScreen(
                    profileViewModel = profileViewModel,
                    isBengali = isBengali,
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToStatement = {
                        navController.navigate(Screen.Statement.route)
                    },
                    onNavigateToImportData = {
                        navController.navigate(Screen.ImportData.route)
                    },
                    onNavigateToCustomCategories = {
                        navController.navigate(Screen.CustomCategories.route)
                    },
                    onNavigateToNotificationCenter = {
                        navController.navigate(Screen.NotificationCenter.route)
                    },
                    onDataRestored = {
                        dashboardViewModel.refresh()
                        periodTransitionViewModel.evaluateTransition()
                    }
                )
            }
            composable(Screen.Notifications.route) {
                NotificationScreen(
                    viewModel = notificationViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenNotificationCenter = {
                        navController.navigate(Screen.NotificationCenter.route)
                    },
                    onNavigateToDestination = { destRoute ->
                        val targetRoute = when (destRoute) {
                            Screen.Notifications.route -> null
                            else -> destRoute
                        }
                        if (!targetRoute.isNullOrBlank()) {
                            navController.navigate(targetRoute) {
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }
            composable(Screen.NotificationCenter.route) {
                NotificationCenterScreen(
                    viewModel = notificationCenterViewModel,
                    isBengali = isBengali,
                    onNavigateBack = {
                        settingsViewModel.refreshNotificationToggles()
                        navController.popBackStack()
                    },
                    onNavigateToHistory = {
                        navController.navigate(Screen.Notifications.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                route = Screen.AddTransaction.route,
                arguments = listOf(navArgument("isExpense") { type = NavType.BoolType })
            ) { backStackEntry ->
                val isExpense = backStackEntry.arguments?.getBoolean("isExpense") ?: true
                AddTransactionScreen(
                    viewModel = addTransactionViewModel,
                    initialIsExpense = isExpense,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.EditTransaction.route,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType })
            ) { backStackEntry ->
                val transactionId = backStackEntry.arguments?.getString("transactionId") ?: ""
                EditTransactionScreen(
                    transactionId = transactionId,
                    viewModel = addTransactionViewModel,
                    isBengali = isBengali,
                    unlockedPeriodIds = unlockedPeriodIds,
                    onUnlockArchivedPeriod = { periodId ->
                        transactionsViewModel.unlockArchivedPeriod(periodId)
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Transfer.route) {
                TransferScreen(
                    viewModel = transferViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Statement.route) {
                StatementScreen(
                    transactionsViewModel = transactionsViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.ImportData.route) {
                ImportDataScreen(
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() },
                    onImportSuccess = {
                        dashboardViewModel.refresh()
                        periodTransitionViewModel.evaluateTransition(activeWorkspace.id)
                    }
                )
            }
            composable(Screen.CustomCategories.route) {
                CustomCategoriesScreen(
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.SavingsGoals.route) {
                SavingsGoalsScreen(
                    viewModel = savingsGoalsViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.SmartSpending.route) {
                SmartSpendingScreen(
                    viewModel = smartSpendingViewModel,
                    isBengali = isBengali,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }

        PeriodTransitionDialogs(
            dialogState = periodDialogState,
            isProcessing = isPeriodProcessing,
            errorMessage = periodErrorMessage,
            isBengali = isBengali,
            onStartNewMonth = { periodTransitionViewModel.startNewMonth() },
            onContinuePreviousPeriod = { periodTransitionViewModel.continuePreviousPeriod() },
            onAcceptCarryForward = { periodTransitionViewModel.acceptCarryForward() },
            onDeclineCarryForward = { periodTransitionViewModel.declineCarryForward() },
            onDismissError = { periodTransitionViewModel.clearError() }
        )

        if (showAddMenuSheet) {
            AddActionBottomSheet(
                isBengali = isBengali,
                onDismiss = { showAddMenuSheet = false },
                onAddIncome = {
                    showAddMenuSheet = false
                    navController.navigate(Screen.AddTransaction.createRoute(false))
                },
                onAddExpense = {
                    showAddMenuSheet = false
                    navController.navigate(Screen.AddTransaction.createRoute(true))
                },
                onTransferMoney = {
                    showAddMenuSheet = false
                    navController.navigate(Screen.Transfer.route)
                },
                onAddDebtRecord = {
                    showAddMenuSheet = false
                    navController.navigate(Screen.AddEditDebt.createRoute())
                }
            )
        }
    }
}
