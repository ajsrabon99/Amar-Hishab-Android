package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTransactionScreen(
    viewModel: AddTransactionViewModel,
    initialIsExpense: Boolean = true,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }
    val sessionManager = remember { com.ajyra.amarhishab.data.local.EncryptedSessionManager.getInstance(context) }
    val activeWorkspace by sessionManager.currentWorkspace.collectAsState()
    val updateTrigger by categoryManager.categoriesUpdateTrigger.collectAsState()

    var isExpense by remember { mutableStateOf(initialIsExpense) }
    var amountText by remember { mutableStateOf("") }

    val currentType = if (isExpense) TransactionType.EXPENSE else TransactionType.INCOME
    val activeCategories = remember(updateTrigger, currentType, activeWorkspace) {
        categoryManager.getAllCategories(currentType, activeWorkspace.id)
    }

    var selectedCategory by remember {
        mutableStateOf(activeCategories.firstOrNull()?.id ?: "uncategorized")
    }

    // Ensure selected category is valid within active categories
    LaunchedEffect(activeCategories) {
        if (activeCategories.none { it.id.equals(selectedCategory, ignoreCase = true) || it.nameEn.equals(selectedCategory, ignoreCase = true) }) {
            selectedCategory = activeCategories.firstOrNull()?.id ?: "uncategorized"
        }
    }

    val activeAccounts by viewModel.activeAccounts.collectAsState()
    var selectedAccount by remember { mutableStateOf(AccountType.CASH.code) }
    var dateText by remember { mutableStateOf(DateUtils.todayDateString()) }
    var descriptionText by remember { mutableStateOf("") }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeAccounts) {
        if (activeAccounts.isNotEmpty() &&
            FinancialAccountRepository.resolveAccount(selectedAccount, activeAccounts) == null
        ) {
            selectedAccount = FinancialAccountRepository.storageIdentifierForAccount(activeAccounts.first())
        }
    }

    val saveState by viewModel.saveState.collectAsState()
    val reconciliationState by viewModel.reconciliationState.collectAsState()
    val activePeriod by viewModel.activePeriod.collectAsState()

    val amountInlineError = remember(amountText, isBengali) {
        PeriodUiFormatter.validateAmountInlineError(amountText, isBengali)
    }
    val dateInlineError = remember(dateText, isBengali) {
        PeriodUiFormatter.validateDateInlineError(dateText, isBengali)
    }

    LaunchedEffect(Unit) {
        viewModel.resetState()
    }

    LaunchedEffect(saveState) {
        if (saveState is SaveState.Success) {
            viewModel.resetState()
            onNavigateBack()
        }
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
                            text = if (isExpense) {
                                if (isBengali) "ব্যয় যোগ করুন" else "Add Expense"
                            } else {
                                if (isBengali) "আয় যোগ করুন" else "Add Income"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("add_back_button")) {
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
                period = activePeriod,
                isBengali = isBengali,
                testTag = "add_tx_period_badge"
            )

            // Segmented pill switch for Expense vs Income (OPENING_BALANCE cannot be added manually)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceCard,
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val txTabs = listOf(
                        true to (if (isBengali) "ব্যয় (Expense)" else "Expense"),
                        false to (if (isBengali) "আয় (Income)" else "Income")
                    )
                    txTabs.forEach { (expenseTab, label) ->
                        val isTabSelected = isExpense == expenseTab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .semantics { selected = isTabSelected }
                                .clickable {
                                    isExpense = expenseTab
                                    val newCategories = categoryManager.getAllCategories(
                                        if (expenseTab) TransactionType.EXPENSE else TransactionType.INCOME,
                                        activeWorkspace.id
                                    )
                                    selectedCategory = newCategories.firstOrNull()?.id ?: "uncategorized"
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isTabSelected) colors.primarySubtle else Color.Transparent,
                            border = if (isTabSelected) BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.45f)) else null
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isTabSelected) colors.primary else colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Error display if any
            if (saveState is SaveState.Error) {
                val err = saveState as SaveState.Error
                AmarInfoBanner(
                    title = if (isBengali) "ত্রুটি" else "Unable to Save",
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_amount_input"),
                        textStyle = MaterialTheme.typography.headlineSmall.tabular().copy(fontWeight = FontWeight.Bold),
                        placeholder = { Text("0.00", fontSize = 24.sp, style = MaterialTheme.typography.headlineSmall.tabular()) },
                        leadingIcon = {
                            Text(
                                text = "৳",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isExpense) colors.negative else colors.positive,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        },
                        isError = amountInlineError != null,
                        supportingText = {
                            Text(
                                text = amountInlineError
                                    ?: if (isBengali) "সর্বোচ্চ ২ দশমিক স্থান (যেমন: 250.50)" else "Up to 2 decimal places (e.g., 250.50)",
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

            // Account selection
            Column {
                Text(
                    text = if (isBengali) "অ্যাকাউন্ট / পেমেন্ট মাধ্যম" else "Account / Payment Method",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeAccounts.isNotEmpty()) {
                        activeAccounts.forEach { acc ->
                            val storageCode = FinancialAccountRepository.storageIdentifierForAccount(acc)
                            val isSelected = selectedAccount.equals(storageCode, ignoreCase = true) ||
                                selectedAccount.equals(acc.id, ignoreCase = true) ||
                                (!acc.legacyCode.isNullOrBlank() && selectedAccount.equals(acc.legacyCode, ignoreCase = true))
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedAccount = storageCode },
                                label = {
                                    Text(
                                        FinancialAccountRepository.resolveAccountDisplayName(
                                            storageCode,
                                            activeAccounts,
                                            isBengali
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("add_account_chip_$storageCode"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = Color.White,
                                    containerColor = colors.surfaceCard,
                                    labelColor = colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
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
                                onClick = { selectedAccount = acc.code },
                                label = {
                                    Text(if (isBengali) acc.displayNameBn else acc.displayNameEn)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = Color.White,
                                    containerColor = colors.surfaceCard,
                                    labelColor = colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = colors.borderSubtle,
                                    selectedBorderColor = colors.primary
                                )
                            )
                        }
                    }
                }
            }

            // Category Selection with "+ Add Custom Category" integrated into the grid/flow
            Column {
                Text(
                    text = if (isBengali) "ক্যাটেগরি / খাত" else "Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeCategories.forEach { cat ->
                        val isSelected = selectedCategory.equals(cat.id, ignoreCase = true)
                        val activeChipColor = if (isExpense) colors.negative else colors.positive
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = cat.id },
                            label = {
                                Text(if (isBengali) cat.nameBn else cat.nameEn)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = activeChipColor,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = colors.borderSubtle,
                                selectedBorderColor = activeChipColor
                            )
                        )
                    }

                    // Direct "+ Add Custom Category" button at the end of the list/grid
                    SuggestionChip(
                        onClick = { showAddCategoryDialog = true },
                        label = {
                            Text(
                                text = if (isBengali) "নতুন খাত যোগ করুন" else "Add Custom Category",
                                fontWeight = FontWeight.Medium
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = colors.primarySubtle,
                            labelColor = colors.primary,
                            iconContentColor = colors.primary
                        ),
                        border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag("add_custom_category_chip")
                    )
                }
            }

            // Date & Description
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.lg),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_date_input"),
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "তারিখ (YYYY-MM-DD)" else "Date (YYYY-MM-DD)") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null, tint = colors.primary)
                        },
                        isError = dateInlineError != null,
                        supportingText = dateInlineError?.let {
                            { Text(text = it, color = colors.negative) }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = descriptionText,
                        onValueChange = { descriptionText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_desc_input"),
                        label = { Text(if (isBengali) "বিবরণ (ঐচ্ছিক)" else "Description (Optional)") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = colors.textSecondary)
                        },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Submit Button
            Button(
                onClick = {
                    viewModel.saveTransaction(
                        type = if (isExpense) TransactionType.EXPENSE else TransactionType.INCOME,
                        amountStr = amountText,
                        category = selectedCategory,
                        accountCode = selectedAccount,
                        dateStr = dateText,
                        description = descriptionText.ifBlank { null }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_transaction_button"),
                enabled = saveState !is SaveState.Saving,
                shape = RoundedCornerShape(AmarRadius.md),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isExpense) colors.negative else colors.positive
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
                        text = if (isBengali) "সংরক্ষণ করুন" else "Save Transaction",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Direct Add Custom Category Dialog
    if (showAddCategoryDialog) {
        var categoryNameInput by remember { mutableStateOf("") }
        var categoryInputError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isExpense) {
                        if (isBengali) "নতুন ব্যয় খাত যোগ করুন" else "Add Custom Expense Category"
                    } else {
                        if (isBengali) "নতুন আয় খাত যোগ করুন" else "Add Custom Income Category"
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBengali)
                            "খাতের নাম লিখুন (যেমন: ${if (isExpense) "Medicine, Gym, Family" else "Freelancing, Tuition, Gift"}):"
                        else
                            "Enter category name (e.g., ${if (isExpense) "Medicine, Gym, Family" else "Freelancing, Tuition, Gift"}):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )

                    OutlinedTextField(
                        value = categoryNameInput,
                        onValueChange = {
                            categoryNameInput = it
                            categoryInputError = null
                        },
                        label = { Text(if (isBengali) "খাতের নাম" else "Category Name") },
                        placeholder = {
                            Text(if (isExpense) "e.g. Medicine" else "e.g. Freelancing")
                        },
                        singleLine = true,
                        isError = categoryInputError != null,
                        supportingText = categoryInputError?.let { { Text(it, color = colors.negative) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_category_name_input"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = categoryNameInput.trim()
                        if (trimmed.isEmpty()) {
                            categoryInputError = if (isBengali) "খাতের নাম খালি হতে পারে না" else "Category name cannot be empty"
                            return@Button
                        }
                        if (categoryManager.isDuplicateName(trimmed, currentType)) {
                            categoryInputError = if (isBengali) "এই নামের খাত ইতিমধ্যে রয়েছে" else "Category with this name already exists"
                            return@Button
                        }

                        // Add category persistently
                        val newCategory = categoryManager.addCategory(
                            name = trimmed,
                            type = currentType
                        )

                        // Immediately select newly created category and dismiss dialog
                        selectedCategory = newCategory.id
                        showAddCategoryDialog = false
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isExpense) colors.negative else colors.positive
                    ),
                    modifier = Modifier.testTag("confirm_add_category_button")
                ) {
                    Text(if (isBengali) "যুক্ত করুন" else "Add Category", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddCategoryDialog = false },
                    modifier = Modifier.testTag("cancel_add_category_button")
                ) {
                    Text(if (isBengali) "বাতিল" else "Cancel")
                }
            }
        )
    }

    ArchivedReconciliationDialog(
        state = reconciliationState,
        isBengali = isBengali,
        onConfirm = { mode -> viewModel.confirmReconciliation(mode) },
        onCancel = { viewModel.cancelReconciliation() }
    )
}

