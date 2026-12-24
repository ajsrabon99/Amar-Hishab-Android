package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.model.AccountDependencySummary
import com.ajyra.amarhishab.model.AccountHistoryEntry
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.AccountOperationState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountDetailScreen(
    accountId: String,
    viewModel: AccountManagementViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToEditAccount: (String) -> Unit,
    onNavigateToTransfer: () -> Unit
) {
    val context = LocalContext.current
    val categoryManager = remember(context) { CategoryManager.getInstance(context) }
    val coroutineScope = rememberCoroutineScope()

    val allAccountBalances by viewModel.allAccountBalances.collectAsState()
    val accountSummary = remember(allAccountBalances, accountId) {
        allAccountBalances.firstOrNull { it.account.id == accountId }
    }
    val history by viewModel.observeAccountHistory(accountId).collectAsState(initial = emptyList())
    val operationState by viewModel.operationState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showConfirmArchiveDialog by remember { mutableStateOf(false) }
    var showConfirmPermanentDeleteDialog by remember { mutableStateOf(false) }
    var blockedDeleteSummary by remember { mutableStateOf<AccountDependencySummary?>(null) }

    LaunchedEffect(Unit) {
        viewModel.resetOperationState()
    }

    LaunchedEffect(operationState) {
        when (val state = operationState) {
            is AccountOperationState.PermanentlyDeleted -> {
                viewModel.resetOperationState()
                onNavigateBack()
            }
            is AccountOperationState.DeleteBlocked -> {
                blockedDeleteSummary = state.summary
                viewModel.resetOperationState()
            }
            is AccountOperationState.ArchivedToggled -> {
                snackbarHostState.showSnackbar(
                    if (state.archived) {
                        if (isBengali) "অ্যাকাউন্ট আর্কাইভ করা হয়েছে" else "Account archived"
                    } else {
                        if (isBengali) "অ্যাকাউন্ট পুনরায় সক্রিয় হয়েছে" else "Account restored to active"
                    }
                )
                viewModel.resetOperationState()
            }
            is AccountOperationState.Error -> {
                snackbarHostState.showSnackbar(if (isBengali) state.messageBn else state.messageEn)
                viewModel.resetOperationState()
            }
            else -> Unit
        }
    }

    val colors = AmarTheme.colors

    // Blocked Permanent Delete -> Offer Archive Dialog (NO ad shown)
    blockedDeleteSummary?.let { deps ->
        AlertDialog(
            onDismissRequest = { blockedDeleteSummary = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            modifier = Modifier.testTag("account_delete_blocked_dialog"),
            title = {
                Text(
                    text = if (isBengali) "স্থায়ীভাবে মুছে ফেলা যাবে না" else "Cannot Permanently Delete",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBengali) {
                            "এই অ্যাকাউন্টটির সাথে ইতিহাস ও হিসাবের তথ্য যুক্ত রয়েছে। ঐতিহাসিক ব্যালেন্স ও রিপোর্ট সঠিক রাখতে এটি সম্পূর্ণ মুছে না ফেলে আর্কাইভ করতে পারেন।"
                        } else {
                            "This account has existing financial records. To preserve historical reports and past balances, archive it instead of deleting it."
                        },
                        color = colors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(AmarRadius.md),
                        color = colors.warningSubtle,
                        border = BorderStroke(AmarBorderWidth.hairline, colors.warning.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isBengali) {
                                    "• লেনদেন: ${deps.transactionCount} | ট্রান্সফার: ${deps.transferInCount + deps.transferOutCount}\n• ধার/পাওনা: ${deps.debtCount} | পরিশোধ: ${deps.repaymentCount}"
                                } else {
                                    "• Transactions: ${deps.transactionCount} | Transfers: ${deps.transferInCount + deps.transferOutCount}\n• Debts: ${deps.debtCount} | Repayments: ${deps.repaymentCount}"
                                },
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = colors.textPrimary
                            )
                            if (deps.hasOpeningBalance) {
                                Text(
                                    text = if (isBengali) "• প্রারম্ভিক জের সংরক্ষিত আছে" else "• Non-zero opening balance recorded",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        blockedDeleteSummary = null
                        accountSummary?.let { viewModel.setAccountArchived(it.account.id, true) }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("blocked_delete_archive_btn")
                ) {
                    Text(if (isBengali) "আর্কাইভ করুন" else "Archive Account", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { blockedDeleteSummary = null }) {
                    Text(if (isBengali) "বন্ধ করুন" else "Cancel")
                }
            }
        )
    }

    // Confirm Permanent Delete Dialog (zero dependencies)
    if (showConfirmPermanentDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmPermanentDeleteDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            modifier = Modifier.testTag("confirm_permanent_delete_account_dialog"),
            title = {
                Text(
                    text = if (isBengali) "অ্যাকাউন্ট স্থায়ীভাবে মুছবেন?" else "Delete Account Permanently?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isBengali) {
                        "এই অ্যাকাউন্টের কোনো লেনদেন বা ধারের ইতিহাস নেই। আপনি কি নিশ্চিতভাবে এটি স্থায়ীভাবে মুছে ফেলতে চান?"
                    } else {
                        "This account has zero transactions, transfers, debt records, or opening balance. Permanently delete this account?"
                    },
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmPermanentDeleteDialog = false
                        viewModel.attemptPermanentDelete(accountId)
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.negative),
                    modifier = Modifier.testTag("confirm_delete_account_yes_btn")
                ) {
                    Text(if (isBengali) "মুছে ফেলুন" else "Delete Permanently", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmPermanentDeleteDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel")
                }
            }
        )
    }

    // Confirm Archive / Unarchive Dialog (NO ad shown)
    if (showConfirmArchiveDialog && accountSummary != null) {
        val currentlyArchived = accountSummary.account.isArchived
        AlertDialog(
            onDismissRequest = { showConfirmArchiveDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (currentlyArchived) {
                        if (isBengali) "অ্যাকাউন্ট সক্রিয় করবেন?" else "Restore Account?"
                    } else {
                        if (isBengali) "অ্যাকাউন্ট আর্কাইভ করবেন?" else "Archive Account?"
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (currentlyArchived) {
                        if (isBengali) "অ্যাকাউন্টটি পুনরায় নতুন লেনদেনের জন্য দৃশ্যমান হবে।"
                        else "This account will be available again for new transactions, transfers, and debts."
                    } else {
                        if (isBengali) "আর্কাইভ করলে পুরনো সব হিসাব সুরক্ষিত থাকবে, কিন্তু নতুন লেনদেনে দেখাবে না।"
                        else "Archiving keeps all historical records and balances intact while hiding it from new entry pickers."
                    },
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmArchiveDialog = false
                        viewModel.setAccountArchived(accountId, !currentlyArchived)
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("confirm_archive_toggle_btn")
                ) {
                    Text(
                        if (currentlyArchived) {
                            if (isBengali) "সক্রিয় করুন" else "Restore"
                        } else {
                            if (isBengali) "আর্কাইভ করুন" else "Archive"
                        },
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmArchiveDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = accountSummary?.account?.displayTitle
                                ?: if (isBengali) "অ্যাকাউন্ট বিবরণ" else "Account Details",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("account_detail_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onNavigateToEditAccount(accountId) },
                            modifier = Modifier.testTag("account_detail_edit_btn")
                        ) {
                            Icon(imageVector = Icons.Default.Edit, contentDescription = if (isBengali) "সম্পাদনা" else "Edit Account", tint = colors.primary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (accountSummary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isBengali) "অ্যাকাউন্ট খুঁজে পাওয়া যায়নি" else "Account not found", color = colors.textSecondary)
            }
        } else {
            val acc = accountSummary.account
            val accentColor = Color(acc.effectiveColorHex)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("account_detail_scroll"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AmarStatusBadge(
                                    text = if (isBengali) acc.categoryType.titleBn else acc.categoryType.titleEn,
                                    accentColor = accentColor
                                )
                                if (acc.isArchived) {
                                    AmarStatusBadge(
                                        text = if (isBengali) "আর্কাইভড" else "Archived",
                                        accentColor = colors.warning
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = acc.displayTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = acc.subtitleLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isBengali) "বর্তমান ব্যালেন্স" else "Current Balance",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            Text(
                                text = CurrencyFormatter.format(accountSummary.balance, isBengali),
                                style = MaterialTheme.typography.headlineMedium.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = if (accountSummary.balancePoisha < 0L) colors.negative else accentColor
                            )
                            if (acc.openingBalance != 0.0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isBengali) {
                                        "প্রারম্ভিক ব্যালেন্স: ${CurrencyFormatter.format(acc.openingBalance, true)}"
                                    } else {
                                        "Initial Opening Balance: ${CurrencyFormatter.format(acc.openingBalance, false)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!acc.isArchived) {
                                    OutlinedButton(
                                        onClick = onNavigateToTransfer,
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("account_detail_transfer_btn")
                                    ) {
                                        Icon(imageVector = Icons.Default.SyncAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.primary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isBengali) "ট্রান্সফার" else "Transfer",
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showConfirmArchiveDialog = true },
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("account_detail_archive_btn")
                                ) {
                                    Icon(
                                        imageVector = if (acc.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = colors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (acc.isArchived) {
                                            if (isBengali) "সক্রিয় করুন" else "Restore"
                                        } else {
                                            if (isBengali) "আর্কাইভ" else "Archive"
                                        },
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            val deps = viewModel.getAccountDependencies(accountId)
                                            if (deps.hasDependencies) {
                                                blockedDeleteSummary = deps
                                            } else {
                                                showConfirmPermanentDeleteDialog = true
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.negative),
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.negative.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("account_detail_delete_btn")
                                ) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = if (isBengali) "মুছুন" else "Delete Account")
                                }
                            }
                        }
                    }
                }

                item {
                    AmarSectionHeader(
                        title = if (isBengali) "অ্যাকাউন্ট লেনদেনের ইতিহাস (${history.size})" else "Account Activity History (${history.size})"
                    )
                }

                if (history.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.lg),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = if (isBengali) "এই অ্যাকাউন্টে এখনো কোনো লেনদেন নেই।" else "No transactions, transfers, or debt movements yet for this account.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(history, key = { it.id }) { entry ->
                        AccountHistoryRow(entry = entry, categoryManager = categoryManager, isBengali = isBengali)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountHistoryRow(
    entry: AccountHistoryEntry,
    categoryManager: CategoryManager,
    isBengali: Boolean
) {
    val colors = AmarTheme.colors
    val isPositive = entry.isPositiveForAccount
    val amountColor = if (isPositive) colors.positive else colors.negative
    val prefix = if (isPositive) "+ " else "- "

    val (icon, title, subtitle) = when (entry) {
        is AccountHistoryEntry.TransactionEntry -> {
            val tx = entry.transaction
            val label = if (tx.type == com.ajyra.amarhishab.model.TransactionType.TRANSFER) {
                if (isBengali) "অভ্যন্তরীণ ট্রান্সফার" else "Internal Transfer"
            } else {
                categoryManager.getCategoryDisplayName(tx.category, isBengali)
            }
            val sub = tx.description?.takeIf { it.isNotBlank() } ?: DateUtils.formatDisplay(tx.date, isBengali)
            val ic = when (tx.type) {
                com.ajyra.amarhishab.model.TransactionType.TRANSFER -> Icons.Default.SyncAlt
                com.ajyra.amarhishab.model.TransactionType.INCOME -> Icons.Default.ArrowDownward
                else -> Icons.Default.ArrowUpward
            }
            Triple(ic, label, sub)
        }
        is AccountHistoryEntry.DebtPrincipalEntry -> {
            val d = entry.debt
            val label = if (d.direction == DebtDirection.LENT) {
                if (isBengali) "ধার দেওয়া: ${d.personName}" else "Money Lent: ${d.personName}"
            } else {
                if (isBengali) "ধার নেওয়া: ${d.personName}" else "Money Borrowed: ${d.personName}"
            }
            Triple(Icons.Default.Handshake, label, d.note ?: DateUtils.formatDisplay(d.date, isBengali))
        }
        is AccountHistoryEntry.DebtRepaymentEntry -> {
            val label = if (entry.direction == DebtDirection.LENT) {
                if (isBengali) "পাওনা আদায়: ${entry.personName}" else "Loan Repaid In: ${entry.personName}"
            } else {
                if (isBengali) "দেনা পরিশোধ: ${entry.personName}" else "Debt Paid Out: ${entry.personName}"
            }
            Triple(Icons.Default.Handshake, label, entry.repayment.note ?: DateUtils.formatDisplay(entry.date, isBengali))
        }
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(AmarRadius.sm + 2.dp))
                    .background(
                        if (entry is AccountHistoryEntry.DebtPrincipalEntry || entry is AccountHistoryEntry.DebtRepaymentEntry) {
                            colors.accentTealSubtle
                        } else {
                            colors.infoSubtle
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = amountColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = prefix + CurrencyFormatter.format(entry.amount, isBengali),
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = amountColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = DateUtils.formatDisplay(entry.date, isBengali),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
