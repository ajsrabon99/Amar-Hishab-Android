package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.AccountOperationState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditAccountScreen(
    accountId: String?,
    viewModel: AccountManagementViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val isEditMode = !accountId.isNullOrBlank()

    val allAccounts by viewModel.allAccountBalances.collectAsState()
    val existingAccount = remember(allAccounts, accountId) {
        accountId?.let { id -> allAccounts.firstOrNull { it.account.id == id }?.account }
    }
    val operationState by viewModel.operationState.collectAsState()

    var selectedCategory by remember(existingAccount) {
        mutableStateOf(existingAccount?.categoryType ?: AccountCategoryType.BANK)
    }
    var providerName by remember(existingAccount) {
        mutableStateOf(existingAccount?.providerName ?: "BRAC Bank")
    }
    var accountName by remember(existingAccount) {
        mutableStateOf(existingAccount?.name ?: "")
    }
    var nickname by remember(existingAccount) {
        mutableStateOf(existingAccount?.nickname ?: "")
    }
    var lastDigits by remember(existingAccount) {
        mutableStateOf(existingAccount?.lastDigits ?: "")
    }
    var openingBalanceStr by remember(existingAccount) {
        mutableStateOf(
            if (existingAccount != null && existingAccount.openingBalance != 0.0) {
                existingAccount.openingBalance.toString()
            } else {
                ""
            }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.resetOperationState()
    }

    LaunchedEffect(operationState) {
        when (operationState) {
            is AccountOperationState.Created,
            is AccountOperationState.Updated -> {
                viewModel.resetOperationState()
                onNavigateBack()
            }
            else -> Unit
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
                            text = if (isEditMode) {
                                if (isBengali) "অ্যাকাউন্ট সম্পাদনা" else "Edit Financial Account"
                            } else {
                                if (isBengali) "নতুন অ্যাকাউন্ট যোগ করুন" else "Add Financial Account"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("add_edit_account_back_btn")
                        ) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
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
            if (operationState is AccountOperationState.Error) {
                val err = operationState as AccountOperationState.Error
                AmarInfoBanner(
                    title = if (isBengali) "ত্রুটি" else "Validation Error",
                    message = if (isBengali) err.messageBn else err.messageEn,
                    icon = Icons.Default.ErrorOutline,
                    accentColor = colors.negative,
                    modifier = Modifier.testTag("account_form_error_banner")
                )
            }

            // Category Selection
            Text(
                text = if (isBengali) "অ্যাকাউন্টের ধরন" else "Account Category",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccountCategoryType.entries.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategory = cat
                            val suggested = cat.suggestedProviders()
                            if (suggested.isNotEmpty() && !suggested.contains(providerName) && !isEditMode) {
                                providerName = suggested.first()
                            }
                        },
                        label = { Text(if (isBengali) cat.titleBn else cat.titleEn) },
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
                        ),
                        modifier = Modifier.testTag("account_category_${cat.code}")
                    )
                }
            }

            // Suggested Provider Quick-Picks + Custom Provider
            val suggestions = selectedCategory.suggestedProviders()
            if (suggestions.isNotEmpty()) {
                Text(
                    text = if (isBengali) "প্রোভাইডার / ব্যাংক নির্বাচন" else "Suggested Institutions / Providers",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = {
                                if (suggestion != "Other") {
                                    providerName = suggestion
                                    if (accountName.isBlank()) accountName = suggestion
                                } else {
                                    providerName = ""
                                }
                            },
                            label = { Text(suggestion) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textPrimary
                            ),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            modifier = Modifier.testTag("provider_suggestion_${suggestion.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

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
                        value = providerName,
                        onValueChange = { providerName = it },
                        label = { Text(if (isBengali) "প্রতিষ্ঠান / প্রোভাইডার নাম" else "Institution / Provider Name") },
                        placeholder = { Text(if (isBengali) "যেমন: BRAC Bank, Rocket" else "e.g., BRAC Bank, Rocket, Cash") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_provider_input")
                    )

                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text(if (isBengali) "অ্যাকাউন্টের নাম *" else "Account Name *") },
                        placeholder = { Text(if (isBengali) "যেমন: BRAC Savings, bKash Personal" else "e.g., BRAC Savings, bKash Personal") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_name_input")
                    )

                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { nickname = it },
                        label = { Text(if (isBengali) "ডাকনাম / নোট লেবেল (ঐচ্ছিক)" else "Nickname / Label (Optional)") },
                        placeholder = { Text(if (isBengali) "যেমন: Salary, Business" else "e.g., Salary, Savings, Business") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_nickname_input")
                    )

                    OutlinedTextField(
                        value = lastDigits,
                        onValueChange = { if (it.length <= 6) lastDigits = it },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "শেষ ৪ ডিজিট / মাস্কড নোট (ঐচ্ছিক)" else "Last 4 Digits / Masked Ref (Optional)") },
                        placeholder = { Text("4821") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = colors.primary)
                        },
                        supportingText = {
                            Text(
                                text = if (isBengali) {
                                    "নিরাপত্তার জন্য কখনোই সম্পূর্ণ অ্যাকাউন্ট নম্বর বা পিন/পাসওয়ার্ড দেবেন না।"
                                } else {
                                    "For security, never enter full account numbers, PINs, or passwords."
                                },
                                color = colors.textSecondary
                            )
                        },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_digits_input")
                    )

                    OutlinedTextField(
                        value = openingBalanceStr,
                        onValueChange = { openingBalanceStr = it },
                        textStyle = MaterialTheme.typography.titleMedium.tabular().copy(fontWeight = FontWeight.Bold),
                        label = { Text(if (isBengali) "প্রারম্ভিক ব্যালেন্স (ঐচ্ছিক)" else "Initial Opening Balance (Optional)") },
                        placeholder = { Text("0.00") },
                        leadingIcon = { Text("৳", fontWeight = FontWeight.Bold, color = colors.primary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_opening_balance_input")
                    )
                }
            }

            AmarInfoBanner(
                title = if (isBengali) "প্রারম্ভিক ব্যালেন্স নীতি" else "Opening Balance Policy",
                message = if (isBengali) {
                    "অ্যাকাউন্টের প্রারম্ভিক ব্যালেন্স শুধুমাত্র ওয়ালেট ব্যালেন্স নির্ধারণ করে — এটি অর্জিত আয় হিসেবে গণ্য হবে না।"
                } else {
                    "Opening balance initializes this wallet's holdings only — it is never counted as Earned Income."
                },
                icon = Icons.Default.Info,
                accentColor = colors.info
            )

            Button(
                onClick = {
                    if (isEditMode && existingAccount != null) {
                        viewModel.updateAccount(
                            accountId = existingAccount.id,
                            name = accountName,
                            categoryType = selectedCategory,
                            providerName = providerName,
                            nickname = nickname,
                            lastDigits = lastDigits,
                            openingBalanceStr = openingBalanceStr
                        )
                    } else {
                        viewModel.createAccount(
                            name = accountName,
                            categoryType = selectedCategory,
                            providerName = providerName,
                            nickname = nickname,
                            lastDigits = lastDigits,
                            openingBalanceStr = openingBalanceStr
                        )
                    }
                },
                enabled = operationState !is AccountOperationState.Processing,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                shape = RoundedCornerShape(AmarRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("save_account_button")
            ) {
                Text(
                    text = if (isEditMode) {
                        if (isBengali) "পরিবর্তন সংরক্ষণ করুন" else "Save Changes"
                    } else {
                        if (isBengali) "অ্যাকাউন্ট তৈরি করুন" else "Create Account"
                    },
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
