package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.components.ArchivedReconciliationDialog
import com.ajyra.amarhishab.presentation.components.PeriodUiFormatter
import com.ajyra.amarhishab.presentation.components.WorkspacePeriodBadge
import com.ajyra.amarhishab.presentation.viewmodel.AddTransactionViewModel
import com.ajyra.amarhishab.presentation.viewmodel.SaveState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.DateUtils
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTransactionScreen(
    transactionId: String,
    viewModel: AddTransactionViewModel,
    isBengali: Boolean,
    unlockedPeriodIds: Set<String> = emptySet(),
    onUnlockArchivedPeriod: (String) -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }
    val sessionManager = remember { EncryptedSessionManager.getInstance(context) }
    val activeWorkspace by sessionManager.currentWorkspace.collectAsState()
    val updateTrigger by categoryManager.categoriesUpdateTrigger.collectAsState()

    var loadedTransaction by remember { mutableStateOf<Transaction?>(null) }
    var transactionPeriod by remember { mutableStateOf<AccountingPeriodEntity?>(null) }
    var localArchivedUnlocked by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    var currentType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amountText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var selectedAccount by remember { mutableStateOf(AccountType.CASH.code) }
    var toAccount by remember { mutableStateOf(AccountType.BKASH.code) }
    var dateText by remember { mutableStateOf(DateUtils.todayDateString()) }
    var descriptionText by remember { mutableStateOf("") }

    val allAccounts by viewModel.allAccounts.collectAsState()
    val selectableAccounts = remember(allAccounts, selectedAccount, toAccount) {
        allAccounts.filter { acc ->
            !acc.isArchived ||
                acc.id.equals(selectedAccount, ignoreCase = true) ||
                (!acc.legacyCode.isNullOrBlank() && acc.legacyCode.equals(selectedAccount, ignoreCase = true)) ||
                acc.id.equals(toAccount, ignoreCase = true) ||
                (!acc.legacyCode.isNullOrBlank() && acc.legacyCode.equals(toAccount, ignoreCase = true))
        }
    }

    val saveState by viewModel.saveState.collectAsState()
    val reconciliationState by viewModel.reconciliationState.collectAsState()

    val amountInlineError = remember(amountText, isBengali) {
        PeriodUiFormatter.validateAmountInlineError(amountText, isBengali)
    }
    val dateInlineError = remember(dateText, isBengali) {
        PeriodUiFormatter.validateDateInlineError(dateText, isBengali)
    }

    // Fetch existing transaction details & period metadata cleanly
    LaunchedEffect(transactionId) {
        viewModel.resetState()
        val tx = viewModel.getTransactionById(transactionId)
        if (tx != null) {
            loadedTransaction = tx
            transactionPeriod = viewModel.getPeriodById(tx.periodId)
            currentType = tx.type
            val formattedAmt = BigDecimal.valueOf(tx.amount).stripTrailingZeros().toPlainString()
            amountText = formattedAmt
            selectedCategory = tx.category
            selectedAccount = tx.accountCode
            toAccount = tx.toAccountCode ?: AccountType.BKASH.code
            dateText = tx.date
            descriptionText = tx.description ?: ""
        }
        isLoading = false
    }

    LaunchedEffect(saveState) {
        if (saveState is SaveState.Success) {
            viewModel.resetState()
            onNavigateBack()
        }
    }

    val activeCategories = remember(updateTrigger, currentType, activeWorkspace) {
        if (currentType == TransactionType.TRANSFER) emptyList()
        else categoryManager.getAllCategories(currentType, activeWorkspace.id)
    }

    val colors = AmarTheme.colors
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.borderSubtle,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentType) {
                                TransactionType.EXPENSE -> if (isBengali) "ব্যয় পরিমার্জন" else "Edit Expense"
                                TransactionType.INCOME -> if (isBengali) "আয় পরিমার্জন" else "Edit Income"
                                TransactionType.TRANSFER -> if (isBengali) "ট্রান্সফার পরিমার্জন" else "Edit Transfer"
                                TransactionType.OPENING_BALANCE -> if (isBengali) "প্রারম্ভিক জের পরিমার্জন" else "Edit Opening Balance"
                                TransactionType.UNKNOWN -> if (isBengali) "লেনদেন পরিমার্জন" else "Edit Transaction"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("edit_transaction_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.textPrimary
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
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else if (loadedTransaction == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isBengali) "লেনদেনটি পাওয়া যায়নি" else "Transaction not found",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
            }
        } else {
            val isProtectedCarryForward = loadedTransaction?.let {
                it.isCarryForward || it.type == TransactionType.OPENING_BALANCE
            } == true
            val isArchivedPeriod = transactionPeriod?.status == AccountingPeriodEntity.STATUS_ARCHIVED
            val isArchivedUnlocked = !isArchivedPeriod ||
                localArchivedUnlocked ||
                (transactionPeriod?.id?.let { unlockedPeriodIds.contains(it) } == true)
            val isEditable = !isProtectedCarryForward && isArchivedUnlocked

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WorkspacePeriodBadge(
                    workspace = activeWorkspace,
                    period = transactionPeriod,
                    isBengali = isBengali,
                    testTag = "edit_tx_period_badge"
                )

                // If Expense or Income, allow switching between Expense and Income
                if (currentType != TransactionType.TRANSFER && !isProtectedCarryForward) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = currentType == TransactionType.EXPENSE,
                            enabled = isEditable,
                            onClick = {
                                currentType = TransactionType.EXPENSE
                                val newCategories = categoryManager.getAllCategories(TransactionType.EXPENSE, activeWorkspace.id)
                                selectedCategory = newCategories.firstOrNull()?.id ?: "uncategorized"
                            },
                            shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
                        ) {
                            Text(
                                text = if (isBengali) "ব্যয়" else "Expense",
                                fontWeight = if (currentType == TransactionType.EXPENSE) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        SegmentedButton(
                            selected = currentType == TransactionType.INCOME,
                            enabled = isEditable,
                            onClick = {
                                currentType = TransactionType.INCOME
                                val newCategories = categoryManager.getAllCategories(TransactionType.INCOME, activeWorkspace.id)
                                selectedCategory = newCategories.firstOrNull()?.id ?: "uncategorized"
                            },
                            shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)
                        ) {
                            Text(
                                text = if (isBengali) "আয়" else "Income",
                                fontWeight = if (currentType == TransactionType.INCOME) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                if (isProtectedCarryForward) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("carry_forward_readonly_banner"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceSubtle),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Text(
                            text = if (isBengali)
                                "পূর্ববর্তী মাসের জের (Carry Forward) স্বয়ংক্রিয়ভাবে তৈরি হয়েছে এবং এটি পরিবর্তন করা যায় না।"
                            else
                                "System carry-forward opening balance is read-only and cannot be modified.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                } else if (isArchivedPeriod && !isArchivedUnlocked) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_archived_unlock_gate"),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.warning.copy(alpha = 0.45f)),
                        colors = CardDefaults.cardColors(containerColor = colors.warningSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = if (isBengali) "আর্কাইভ লক" else "Archived period locked",
                                    tint = colors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isBengali)
                                        "আর্কাইভ করা মাস (${transactionPeriod?.periodKey ?: ""}) লক করা আছে"
                                    else
                                        "Archived Period (${transactionPeriod?.periodKey ?: ""}) is Locked",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            Text(
                                text = if (isBengali)
                                    "এই লেনদেনটি পরিবর্তন করতে আগে আর্কাইভ মাসটি আনলক করুন। সংরক্ষণের সময় পরবর্তী মাসের সাথে সমন্বয়ের অপশন দেখানো হবে।"
                                else
                                    "Explicitly unlock this archived period to edit. Saving changes will prompt archived reconciliation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Button(
                                onClick = {
                                    localArchivedUnlocked = true
                                    transactionPeriod?.id?.let { onUnlockArchivedPeriod(it) }
                                },
                                shape = RoundedCornerShape(AmarRadius.md),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                                modifier = Modifier.testTag("edit_unlock_archived_btn")
                            ) {
                                Text(
                                    text = if (isBengali) "সম্পাদনার জন্য আনলক করুন" else "Unlock to Edit",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Error display
                if (saveState is SaveState.Error) {
                    val err = saveState as SaveState.Error
                    AmarInfoBanner(
                        title = if (isBengali) "ত্রুটি" else "Unable to Update",
                        message = if (isBengali) err.messageBn else err.messageEn,
                        icon = Icons.Default.ErrorOutline,
                        accentColor = colors.negative
                    )
                }

                // Amount Input Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (isBengali) "টাকার পরিমাণ" else "Amount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            enabled = isEditable,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_transaction_amount_input"),
                            textStyle = MaterialTheme.typography.headlineSmall.tabular().copy(fontWeight = FontWeight.Bold),
                            placeholder = { Text("0.00", fontSize = 24.sp, style = MaterialTheme.typography.headlineSmall.tabular()) },
                            leadingIcon = {
                                Text(
                                    text = "৳",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (currentType) {
                                        TransactionType.EXPENSE -> colors.negative
                                        TransactionType.INCOME, TransactionType.OPENING_BALANCE -> colors.positive
                                        TransactionType.TRANSFER, TransactionType.UNKNOWN -> colors.info
                                    },
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp)
                                )
                            },
                            isError = amountInlineError != null,
                            supportingText = {
                                Text(
                                    text = amountInlineError
                                        ?: if (isBengali) "সর্বোচ্চ ২ দশমিক স্থান অনুমোদিত" else "Up to 2 decimal places",
                                    color = if (amountInlineError != null) colors.negative else colors.textSecondary
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = fieldColors
                        )
                    }
                }

                // Category Card (for Expense / Income)
                if (currentType != TransactionType.TRANSFER) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (currentType == TransactionType.EXPENSE) {
                                    if (isBengali) "ব্যয়ের খাত" else "Expense Category"
                                } else {
                                    if (isBengali) "আয়ের খাত" else "Income Source"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activeCategories.forEach { category ->
                                    val isSelected = selectedCategory.equals(category.id, ignoreCase = true) ||
                                            selectedCategory.equals(category.nameEn, ignoreCase = true)
                                    val categoryName = if (isBengali) category.nameBn else category.nameEn
                                    val activeColor = if (currentType == TransactionType.EXPENSE) colors.negative else colors.positive
                                    FilterChip(
                                        selected = isSelected,
                                        enabled = isEditable,
                                        onClick = { selectedCategory = category.id },
                                        label = { Text(categoryName) },
                                        modifier = Modifier.testTag("edit_category_chip_${category.id}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = activeColor,
                                            selectedLabelColor = Color.White,
                                            containerColor = colors.surfaceCanvas,
                                            labelColor = colors.textPrimary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = isEditable,
                                            selected = isSelected,
                                            borderColor = colors.borderSubtle,
                                            selectedBorderColor = activeColor
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Accounts Card
                if (currentType == TransactionType.TRANSFER) {
                    // Source Account
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (isBengali) "যে অ্যাকাউন্ট থেকে পাঠানো হচ্ছে (From)" else "From Account",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectableAccounts.isNotEmpty()) {
                                    selectableAccounts.forEach { acc ->
                                        val storageCode = FinancialAccountRepository.storageIdentifierForAccount(acc)
                                        val isSelected = selectedAccount.equals(storageCode, ignoreCase = true) ||
                                            selectedAccount.equals(acc.id, ignoreCase = true)
                                        val label = FinancialAccountRepository.resolveAccountDisplayName(storageCode, selectableAccounts, isBengali)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { selectedAccount = storageCode },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.info,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.info
                                            )
                                        )
                                    }
                                } else {
                                    AccountType.entries.forEach { acc ->
                                        val isSelected = selectedAccount.equals(acc.code, ignoreCase = true)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { selectedAccount = acc.code },
                                            label = { Text(if (isBengali) acc.displayNameBn else acc.displayNameEn) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.info,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.info
                                            )
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = if (isBengali) "যে অ্যাকাউন্টে জমা হবে (To)" else "To Destination Account",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectableAccounts.isNotEmpty()) {
                                    selectableAccounts.forEach { acc ->
                                        val storageCode = FinancialAccountRepository.storageIdentifierForAccount(acc)
                                        val isSelected = toAccount.equals(storageCode, ignoreCase = true) ||
                                            toAccount.equals(acc.id, ignoreCase = true)
                                        val label = FinancialAccountRepository.resolveAccountDisplayName(storageCode, selectableAccounts, isBengali)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { toAccount = storageCode },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.primary,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.primary
                                            )
                                        )
                                    }
                                } else {
                                    AccountType.entries.forEach { acc ->
                                        val isSelected = toAccount.equals(acc.code, ignoreCase = true)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { toAccount = acc.code },
                                            label = { Text(if (isBengali) acc.displayNameBn else acc.displayNameEn) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.primary,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.primary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Payment Method Card for Expense / Income
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AmarRadius.lg),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (isBengali) "পেমেন্ট মাধ্যম / অ্যাকাউন্ট" else "Payment Method",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectableAccounts.isNotEmpty()) {
                                    selectableAccounts.forEach { acc ->
                                        val storageCode = FinancialAccountRepository.storageIdentifierForAccount(acc)
                                        val isSelected = selectedAccount.equals(storageCode, ignoreCase = true) ||
                                            selectedAccount.equals(acc.id, ignoreCase = true)
                                        val label = FinancialAccountRepository.resolveAccountDisplayName(storageCode, selectableAccounts, isBengali)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { selectedAccount = storageCode },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("edit_account_chip_$storageCode"),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.primary,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.primary
                                            )
                                        )
                                    }
                                } else {
                                    AccountType.entries.forEach { acc ->
                                        val isSelected = selectedAccount.equals(acc.code, ignoreCase = true)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = isEditable,
                                            onClick = { selectedAccount = acc.code },
                                            label = { Text(if (isBengali) acc.displayNameBn else acc.displayNameEn) },
                                            modifier = Modifier.testTag("edit_account_chip_${acc.code}"),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.primary,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.surfaceCanvas,
                                                labelColor = colors.textPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isEditable,
                                                selected = isSelected,
                                                borderColor = colors.borderSubtle,
                                                selectedBorderColor = colors.primary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Date & Description Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Date Field
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it },
                            enabled = isEditable,
                            textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                            label = { Text(if (isBengali) "তারিখ (YYYY-MM-DD)" else "Date (YYYY-MM-DD)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Date",
                                    tint = colors.primary
                                )
                            },
                            isError = dateInlineError != null,
                            supportingText = dateInlineError?.let {
                                { Text(text = it, color = colors.negative) }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_transaction_date_input"),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = fieldColors
                        )

                        // Description Field
                        OutlinedTextField(
                            value = descriptionText,
                            onValueChange = { descriptionText = it },
                            enabled = isEditable,
                            label = { Text(if (isBengali) "বিবরণ বা নোট (ঐচ্ছিক)" else "Description / Note (Optional)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = "Description",
                                    tint = colors.textSecondary
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_transaction_description_input"),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = fieldColors
                        )
                    }
                }

                // Action Buttons
                Button(
                    onClick = {
                        val finalCategory = if (currentType == TransactionType.TRANSFER) "transfer" else selectedCategory
                        viewModel.updateTransaction(
                            id = transactionId,
                            type = currentType,
                            amountStr = amountText,
                            category = finalCategory,
                            accountCode = selectedAccount,
                            toAccountCode = if (currentType == TransactionType.TRANSFER) toAccount else null,
                            dateStr = dateText,
                            description = descriptionText.ifBlank { null }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("edit_transaction_save_button"),
                    enabled = isEditable && saveState !is SaveState.Saving,
                    shape = RoundedCornerShape(AmarRadius.md),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when (currentType) {
                            TransactionType.EXPENSE -> colors.negative
                            TransactionType.INCOME, TransactionType.OPENING_BALANCE -> colors.positive
                            TransactionType.TRANSFER, TransactionType.UNKNOWN -> colors.info
                        }
                    )
                ) {
                    if (saveState is SaveState.Saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = if (isBengali) "হালনাগাদ সংরক্ষণ করুন" else "Update Transaction",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    ArchivedReconciliationDialog(
        state = reconciliationState,
        isBengali = isBengali,
        onConfirm = { mode -> viewModel.confirmReconciliation(mode) },
        onCancel = { viewModel.cancelReconciliation() }
    )
}
