package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import androidx.compose.material3.HorizontalDivider
import com.ajyra.amarhishab.presentation.components.AccountingPeriodSelector
import com.ajyra.amarhishab.presentation.components.AmarSearchField
import com.ajyra.amarhishab.presentation.components.ArchivedReconciliationDialog
import com.ajyra.amarhishab.presentation.components.EmptyStateView
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.presentation.components.TransactionRowItem
import com.ajyra.amarhishab.presentation.viewmodel.SortOption
import com.ajyra.amarhishab.presentation.viewmodel.TransactionsViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionsScreen(
    transactionsViewModel: TransactionsViewModel,
    isBengali: Boolean,
    onNavigateToAddTransaction: (isExpense: Boolean) -> Unit,
    onNavigateToEditTransaction: (transactionId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }

    val allPeriodTransactions by transactionsViewModel.periodTransactions.collectAsState()
    val transactions by transactionsViewModel.filteredTransactions.collectAsState()
    val filters by transactionsViewModel.filters.collectAsState()
    val actionMessage by transactionsViewModel.actionMessage.collectAsState()
    val periods by transactionsViewModel.periods.collectAsState()
    val selectedPeriod by transactionsViewModel.selectedPeriod.collectAsState()
    val unlockedPeriodIds by transactionsViewModel.unlockedPeriodIds.collectAsState()
    val isViewingArchived by transactionsViewModel.isViewingArchivedPeriod.collectAsState()
    val isSelectedUnlocked by transactionsViewModel.isSelectedPeriodUnlocked.collectAsState()
    val reconciliationState by transactionsViewModel.reconciliationState.collectAsState()
    val accounts by transactionsViewModel.accounts.collectAsState()

    val colors = AmarTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTransactionForAction by remember { mutableStateOf<Transaction?>(null) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }

    val openingEntries = remember(transactions) {
        transactions.filter { transactionsViewModel.isOpeningBalanceEntry(it) }
    }
    val regularTransactions = remember(transactions) {
        transactions.filterNot { transactionsViewModel.isOpeningBalanceEntry(it) }
    }
    val availableCategories = remember(allPeriodTransactions) {
        allPeriodTransactions
            .filterNot { transactionsViewModel.isOpeningBalanceEntry(it) || it.type == TransactionType.TRANSFER }
            .map { it.category }
            .distinct()
    }

    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            transactionsViewModel.clearActionMessage()
        }
    }

    // Transaction Details & Action Selection Dialog
    selectedTransactionForAction?.let { tx ->
        val isCarryForwardRow = transactionsViewModel.isOpeningBalanceEntry(tx)
        val canModify = transactionsViewModel.canModifyTransaction(tx)
        val categoryLabel = categoryManager.getCategoryDisplayName(tx.category, isBengali)
        val typeLabel = when (tx.type) {
            TransactionType.INCOME -> if (isBengali) "আয়" else "Income"
            TransactionType.EXPENSE -> if (isBengali) "ব্যয়" else "Expense"
            TransactionType.TRANSFER -> if (isBengali) "ট্রান্সফার" else "Transfer"
            TransactionType.OPENING_BALANCE -> if (isBengali) "প্রারম্ভিক জের" else "Opening Balance"
            TransactionType.UNKNOWN -> if (isBengali) "অন্যান্য" else "Other"
        }

        AlertDialog(
            onDismissRequest = { selectedTransactionForAction = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            modifier = Modifier.testTag("transaction_options_dialog"),
            title = {
                Text(
                    text = if (isCarryForwardRow) {
                        if (isBengali) "প্রারম্ভিক জের (Carry Forward)" else "Opening Balance Entry"
                    } else {
                        if (isBengali) "লেনদেন বিবরণ" else "Transaction Details"
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$categoryLabel · ${CurrencyFormatter.format(tx.amount, isBengali)}",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    val fromDisplay = FinancialAccountRepository.resolveAccountDisplayName(tx.accountCode, accounts, isBengali)
                    val toDisplay = tx.toAccountCode?.takeIf { it.isNotBlank() }?.let {
                        FinancialAccountRepository.resolveAccountDisplayName(it, accounts, isBengali)
                    }
                    Text(
                        text = "$typeLabel · ${DateUtils.formatDisplayDate(tx.date, isBengali)} · $fromDisplay" +
                            if (toDisplay != null) " -> $toDisplay" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    if (!tx.description.isNullOrBlank()) {
                        Text(
                            text = tx.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }

                    val helperMessage = when {
                        isCarryForwardRow -> if (isBengali)
                            "পূর্ববর্তী মাসের জের (Carry Forward) স্বয়ংক্রিয়ভাবে যুক্ত হয়েছে এবং এটি পরিবর্তন বা মুছে ফেলা যায় না।"
                        else
                            "System carry-forward opening balance is protected and read-only."
                        !canModify -> if (isBengali)
                            "আর্কাইভ করা মাসটি লক করা আছে। সম্পাদনা বা মুছে ফেলতে আগে আনলক করুন।"
                        else
                            "This archived month is locked. Unlock it first to edit or delete."
                        else -> if (isBengali)
                            "আপনি কি এই লেনদেনটি সম্পাদনা করতে চান নাকি মুছে ফেলতে চান?"
                        else
                            "Would you like to edit or delete this transaction?"
                    }
                    Text(
                        text = helperMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCarryForwardRow || !canModify) colors.warning else colors.textSecondary
                    )
                }
            },
            confirmButton = {
                if (!isCarryForwardRow) {
                    Button(
                        onClick = {
                            val id = tx.id
                            selectedTransactionForAction = null
                            onNavigateToEditTransaction(id)
                        },
                        enabled = canModify,
                        shape = RoundedCornerShape(AmarRadius.md),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("edit_transaction_action_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBengali) "সম্পাদনা" else "Edit", maxLines = 1, softWrap = false)
                    }
                } else {
                    TextButton(
                        onClick = { selectedTransactionForAction = null },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("close_carry_forward_details_btn")
                    ) {
                        Text(if (isBengali) "বন্ধ করুন" else "Close", color = colors.primary, maxLines = 1, softWrap = false)
                    }
                }
            },
            dismissButton = {
                if (!isCarryForwardRow) {
                    Button(
                        onClick = {
                            transactionToDelete = tx
                            selectedTransactionForAction = null
                        },
                        enabled = canModify,
                        shape = RoundedCornerShape(AmarRadius.md),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.negative, contentColor = Color.White),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("delete_transaction_action_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBengali) "মুছে ফেলুন" else "Delete", maxLines = 1, softWrap = false)
                    }
                }
            }
        )
    }

    if (transactionToDelete != null) {
        val item = transactionToDelete!!
        val itemCat = categoryManager.getCategoryDisplayName(item.category, isBengali)
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    if (isBengali) "লেনদেন মুছবেন?" else "Delete Transaction?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    if (isBengali)
                        "আপনি কি নিশ্চিত যে \"$itemCat\" এর ${CurrencyFormatter.format(item.amount, true)} লেনদেনটি মুছে ফেলতে চান?"
                    else
                        "Are you sure you want to delete \"$itemCat\" (${CurrencyFormatter.format(item.amount, false)})?",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        transactionsViewModel.deleteTransaction(item.id)
                        transactionToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_transaction_button")
                ) {
                    Text(if (isBengali) "মুছে ফেলুন" else "Delete", color = colors.negative, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { transactionToDelete = null }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    ArchivedReconciliationDialog(
        state = reconciliationState,
        isBengali = isBengali,
        onConfirm = { mode -> transactionsViewModel.confirmArchivedMutation(mode) },
        onCancel = { transactionsViewModel.cancelArchivedMutation() }
    )

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isBengali) "লেনদেনসমূহ" else "Transactions",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali) "${regularTransactions.size} টি লেনদেন পাওয়া গেছে" else "${regularTransactions.size} records found",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val nextSort = when (filters.sortOption) {
                                    SortOption.DATE_DESC -> SortOption.DATE_ASC
                                    SortOption.DATE_ASC -> SortOption.AMOUNT_DESC
                                    SortOption.AMOUNT_DESC -> SortOption.AMOUNT_ASC
                                    else -> SortOption.DATE_DESC
                                }
                                transactionsViewModel.setSortOption(nextSort)
                            },
                            modifier = Modifier.testTag("sort_transactions_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = "Sort Transactions",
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToAddTransaction(true) },
                shape = RoundedCornerShape(AmarRadius.lg),
                containerColor = colors.primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_add_transaction")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (isBengali) "লেনদেন যোগ করুন" else "Add Transaction"
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            AccountingPeriodSelector(
                periods = periods,
                selectedPeriod = selectedPeriod,
                isBengali = isBengali,
                onSelectPeriod = { transactionsViewModel.selectPeriod(it.id) },
                onSelectActivePeriod = { transactionsViewModel.selectActivePeriod() },
                unlockedPeriodIds = unlockedPeriodIds,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                testTagPrefix = "transactions_period"
            )

            if (isViewingArchived && selectedPeriod != null) {
                val period = selectedPeriod!!
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("archived_period_lock_banner"),
                    shape = RoundedCornerShape(AmarRadius.md),
                    border = BorderStroke(
                        AmarBorderWidth.hairline,
                        if (isSelectedUnlocked) colors.warning.copy(alpha = 0.55f)
                        else colors.borderSubtle
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelectedUnlocked) colors.warningSubtle else colors.surfaceCard
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isSelectedUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                contentDescription = if (isSelectedUnlocked) "Unlocked" else "Locked",
                                tint = if (isSelectedUnlocked) colors.warning else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSelectedUnlocked) {
                                    if (isBengali) "${period.periodKey} আনলক করা (পরিবর্তনে সমন্বয় প্রযোজ্য)" else "${period.periodKey} unlocked (edits require reconciliation)"
                                } else {
                                    if (isBengali) "${period.periodKey} আর্কাইভ (লক করা — শুধু পড়া যাবে)" else "${period.periodKey} archived (Read-only)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                if (isSelectedUnlocked) {
                                    transactionsViewModel.lockArchivedPeriod(period.id)
                                } else {
                                    transactionsViewModel.unlockArchivedPeriod(period.id)
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_toggle_archive_lock")
                        ) {
                            Text(
                                text = if (isSelectedUnlocked) {
                                    if (isBengali) "লক করুন" else "Lock"
                                } else {
                                    if (isBengali) "আনলক করুন" else "Unlock"
                                },
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            AmarSearchField(
                value = filters.searchQuery ?: "",
                onValueChange = { transactionsViewModel.setSearchQuery(it) },
                placeholder = if (isBengali) "লেনদেন খুঁজুন (খাত, বিবরণ, টাকা)..." else "Search transactions...",
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("transaction_search_input")
            )

            // Type filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filters.type == null,
                    onClick = { transactionsViewModel.setFilterType(null) },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    label = { Text(if (isBengali) "সব ধরন" else "All Types") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.type == null,
                        borderColor = colors.borderSubtle
                    )
                )
                FilterChip(
                    selected = filters.type == TransactionType.EXPENSE,
                    onClick = {
                        transactionsViewModel.setFilterType(
                            if (filters.type == TransactionType.EXPENSE) null else TransactionType.EXPENSE
                        )
                    },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    label = { Text(if (isBengali) "ব্যয়" else "Expense") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        selectedContainerColor = colors.negative,
                        selectedLabelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.type == TransactionType.EXPENSE,
                        borderColor = colors.borderSubtle
                    )
                )
                FilterChip(
                    selected = filters.type == TransactionType.INCOME,
                    onClick = {
                        transactionsViewModel.setFilterType(
                            if (filters.type == TransactionType.INCOME) null else TransactionType.INCOME
                        )
                    },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    label = { Text(if (isBengali) "আয়" else "Income") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        selectedContainerColor = colors.positive,
                        selectedLabelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.type == TransactionType.INCOME,
                        borderColor = colors.borderSubtle
                    )
                )
                FilterChip(
                    selected = filters.type == TransactionType.TRANSFER,
                    onClick = {
                        transactionsViewModel.setFilterType(
                            if (filters.type == TransactionType.TRANSFER) null else TransactionType.TRANSFER
                        )
                    },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    label = { Text(if (isBengali) "ট্রান্সফার" else "Transfer") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        selectedContainerColor = colors.info,
                        selectedLabelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.type == TransactionType.TRANSFER,
                        borderColor = colors.borderSubtle
                    )
                )
            }

            // Account filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filters.account == null,
                    onClick = { transactionsViewModel.setFilterAccount(null) },
                    shape = RoundedCornerShape(AmarRadius.sm),
                    label = { Text(if (isBengali) "সব অ্যাকাউন্ট" else "All Accounts") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceCard,
                        labelColor = colors.textSecondary,
                        selectedContainerColor = colors.primarySubtle,
                        selectedLabelColor = colors.primary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.account == null,
                        borderColor = colors.borderSubtle
                    )
                )
                if (accounts.isNotEmpty()) {
                    accounts.forEach { acc ->
                        val storageCode = FinancialAccountRepository.storageIdentifierForAccount(acc)
                        val isAccSelected = filters.account != null && (
                            filters.account.equals(storageCode, ignoreCase = true) ||
                                filters.account.equals(acc.id, ignoreCase = true)
                            )
                        val label = FinancialAccountRepository.resolveAccountDisplayName(storageCode, accounts, isBengali)
                        FilterChip(
                            selected = isAccSelected,
                            onClick = {
                                transactionsViewModel.setFilterAccount(
                                    if (isAccSelected) null else storageCode
                                )
                            },
                            shape = RoundedCornerShape(AmarRadius.sm),
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isAccSelected,
                                borderColor = colors.borderSubtle
                            )
                        )
                    }
                } else {
                    AccountType.entries.forEach { acc ->
                        val selectedAcc = filters.account.equals(acc.code, ignoreCase = true)
                        FilterChip(
                            selected = selectedAcc,
                            onClick = {
                                transactionsViewModel.setFilterAccount(
                                    if (selectedAcc) null else acc.code
                                )
                            },
                            shape = RoundedCornerShape(AmarRadius.sm),
                            label = { Text(if (isBengali) acc.displayNameBn else acc.displayNameEn) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedAcc,
                                borderColor = colors.borderSubtle
                            )
                        )
                    }
                }
            }

            if (availableCategories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filters.category == null,
                        onClick = { transactionsViewModel.setFilterCategory(null) },
                        shape = RoundedCornerShape(AmarRadius.sm),
                        label = { Text(if (isBengali) "সব খাত" else "All Categories") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surfaceCard,
                            labelColor = colors.textSecondary,
                            selectedContainerColor = colors.primarySubtle,
                            selectedLabelColor = colors.primary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filters.category == null,
                            borderColor = colors.borderSubtle
                        ),
                        modifier = Modifier.testTag("filter_category_all")
                    )
                    availableCategories.forEach { catId ->
                        val isCatSelected = filters.category.equals(catId, ignoreCase = true)
                        FilterChip(
                            selected = isCatSelected,
                            onClick = {
                                transactionsViewModel.setFilterCategory(if (isCatSelected) null else catId)
                            },
                            shape = RoundedCornerShape(AmarRadius.sm),
                            label = { Text(categoryManager.getCategoryDisplayName(catId, isBengali)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isCatSelected,
                                borderColor = colors.borderSubtle
                            ),
                            modifier = Modifier.testTag("filter_category_$catId")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            AdMobBanner(
                placement = AdPlacement.TRANSACTIONS,
                modifier = Modifier.testTag(AdPlacement.TRANSACTIONS.testTag)
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Transaction list with dedicated Carry-Forward / Opening Balance highlight section
            if (openingEntries.isEmpty() && regularTransactions.isEmpty()) {
                EmptyStateView(
                    title = if (isBengali) "কোনো লেনদেন মেলেনি" else "No Transactions Match",
                    subtitle = if (isBengali)
                        "ফিল্টার পরিবর্তন করুন অথবা নতুন লেনদেন যুক্ত করুন"
                    else
                        "Try changing the filters or add a new transaction",
                    actionLabel = if (isBengali) "+ লেনদেন যোগ করুন" else "+ Add Transaction",
                    onActionClick = { onNavigateToAddTransaction(true) }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("transactions_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (openingEntries.isNotEmpty()) {
                        items(openingEntries, key = { "cf_${it.id}" }) { openingTx ->
                            OpeningBalanceEntryCard(
                                transaction = openingTx,
                                isBengali = isBengali,
                                onClick = { selectedTransactionForAction = openingTx }
                            )
                        }
                    }

                    if (regularTransactions.isNotEmpty()) {
                        if (openingEntries.isNotEmpty()) {
                            item {
                                Text(
                                    text = if (isBengali) "হিসাবকালের লেনদেনসমূহ" else "Period Transactions",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                        items(regularTransactions, key = { it.id }) { transaction ->
                            val accLabel = FinancialAccountRepository.resolveAccountDisplayName(
                                transaction.accountCode,
                                accounts,
                                isBengali
                            )
                            TransactionRowItem(
                                transaction = transaction,
                                isBengali = isBengali,
                                onClick = { selectedTransactionForAction = transaction },
                                accountDisplayName = accLabel
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(96.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpeningBalanceEntryCard(
    transaction: Transaction,
    isBengali: Boolean,
    onClick: () -> Unit
) {
    val colors = AmarTheme.colors
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transactions_opening_balance_card"),
        shape = RoundedCornerShape(AmarRadius.md + 2.dp),
        border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = colors.primarySubtle),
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
                    contentDescription = if (isBengali) "প্রারম্ভিক জের" else "Opening balance carry-forward",
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isBengali) "পূর্ববর্তী মাসের জের" else "Opening Balance",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.xs),
                            color = colors.surfaceCard
                        ) {
                            Text(
                                text = if (isBengali) "সংরক্ষিত" else "Read-only",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = transaction.description?.takeIf { it.isNotBlank() }
                            ?: if (isBengali) "পূর্ববর্তী মাস থেকে স্থানান্তরিত" else "Previous Month Balance Carry Forward",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyFormatter.format(transaction.amount, isBengali),
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    softWrap = false
                )
                Text(
                    text = DateUtils.formatDisplayDate(transaction.date, isBengali),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.textSecondary
                )
            }
        }
    }
}
