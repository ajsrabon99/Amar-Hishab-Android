package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.viewmodel.DebtActionState
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditDebtScreen(
    debtId: String?,
    initialDirectionCode: String?,
    viewModel: DebtViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val isEditMode = !debtId.isNullOrBlank()
    val allDebts by viewModel.allDebtSummaries.collectAsState()
    val existingSummary = remember(allDebts, debtId) {
        debtId?.let { id -> allDebts.firstOrNull { it.debt.id == id } }
    }
    val activeAccounts by viewModel.activeAccounts.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    var direction by remember(existingSummary, initialDirectionCode) {
        mutableStateOf(
            existingSummary?.debt?.direction
                ?: DebtDirection.fromCodeOrNull(initialDirectionCode)
                ?: DebtDirection.LENT
        )
    }
    var personName by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.personName ?: "")
    }
    var amountStr by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.originalAmount?.toString() ?: "")
    }
    var selectedAccountId by remember(existingSummary, activeAccounts) {
        mutableStateOf(
            existingSummary?.debt?.accountId
                ?: activeAccounts.firstOrNull()?.let { FinancialAccountRepository.storageIdentifierForAccount(it) }
                ?: "cash"
        )
    }
    var dateStr by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.date ?: DateUtils.todayDateString())
    }
    var dueDateStr by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.dueDate ?: "")
    }
    var phoneStr by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.personPhone ?: "")
    }
    var noteStr by remember(existingSummary) {
        mutableStateOf(existingSummary?.debt?.note ?: "")
    }

    LaunchedEffect(activeAccounts) {
        if (activeAccounts.isNotEmpty() &&
            FinancialAccountRepository.resolveAccount(selectedAccountId, activeAccounts) == null
        ) {
            selectedAccountId = FinancialAccountRepository.storageIdentifierForAccount(activeAccounts.first())
        }
    }

    LaunchedEffect(Unit) {
        viewModel.resetActionState()
    }

    LaunchedEffect(actionState) {
        if (actionState is DebtActionState.Saved) {
            viewModel.resetActionState()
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
                            text = if (isEditMode) {
                                if (isBengali) "ধার রেকর্ড সম্পাদনা" else "Edit Debt Record"
                            } else {
                                if (isBengali) "ধার / পাওনা যোগ করুন" else "Add Debt / Lending"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("add_edit_debt_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (actionState is DebtActionState.Error) {
                val err = actionState as DebtActionState.Error
                AmarInfoBanner(
                    title = if (isBengali) "ত্রুটি" else "Validation Error",
                    message = if (isBengali) err.messageBn else err.messageEn,
                    icon = Icons.Default.ErrorOutline,
                    accentColor = colors.negative,
                    modifier = Modifier.testTag("debt_form_error_banner")
                )
            }

            // Direction Selector Cards (Bilingual)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DebtDirection.entries.forEach { dir ->
                    val selected = direction == dir
                    val color = if (dir == DebtDirection.LENT) colors.positive else colors.negative
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 64.dp)
                            .clip(RoundedCornerShape(AmarRadius.md))
                            .clickable { direction = dir }
                            .testTag("debt_dir_${dir.code.lowercase()}"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        color = if (selected) color else colors.surfaceCard,
                        border = BorderStroke(AmarBorderWidth.hairline, if (selected) color else colors.borderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = dir.actionLabelEn,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dir.actionLabelBn,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.White.copy(alpha = 0.9f) else colors.textSecondary
                            )
                        }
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
                        value = personName,
                        onValueChange = { personName = it },
                        label = { Text(if (isBengali) "ব্যক্তির নাম *" else "Person Name *") },
                        placeholder = { Text(if (isBengali) "যেমন: করিম ভাই" else "e.g., Karim Rahman") },
                        leadingIcon = { Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = colors.primary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_person_input")
                    )

                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        textStyle = MaterialTheme.typography.titleLarge.tabular().copy(fontWeight = FontWeight.Bold),
                        label = { Text(if (isBengali) "টাকার পরিমাণ *" else "Amount (BDT) *") },
                        placeholder = { Text("0.00") },
                        leadingIcon = {
                            Text(
                                text = "৳",
                                fontWeight = FontWeight.Bold,
                                color = if (direction == DebtDirection.LENT) colors.positive else colors.negative
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_amount_input")
                    )
                }
            }

            // Account Selection (Active Workspace Accounts)
            Column {
                Text(
                    text = if (direction == DebtDirection.LENT) {
                        if (isBengali) "যে অ্যাকাউন্ট থেকে টাকা দিয়েছেন" else "Disbursed From Account"
                    } else {
                        if (isBengali) "যে অ্যাকাউন্টে টাকা পেয়েছেন" else "Received Into Account"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeAccounts.forEach { acc ->
                        val resolvedSelected = FinancialAccountRepository.resolveAccount(selectedAccountId, activeAccounts)
                        val isSelected = resolvedSelected?.id == acc.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedAccountId = FinancialAccountRepository.storageIdentifierForAccount(acc)
                            },
                            label = { Text(acc.displayTitle) },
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
                            modifier = Modifier.testTag("debt_account_${acc.id}")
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
                        value = dateStr,
                        onValueChange = { dateStr = it },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "তারিখ (YYYY-MM-DD) *" else "Date (YYYY-MM-DD) *") },
                        leadingIcon = { Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null, tint = colors.primary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_date_input")
                    )

                    OutlinedTextField(
                        value = dueDateStr,
                        onValueChange = { dueDateStr = it },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "পরিশোধের শেষ তারিখ (ঐচ্ছিক)" else "Due Date (Optional YYYY-MM-DD)") },
                        placeholder = { Text("2026-12-31") },
                        leadingIcon = { Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null, tint = colors.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_due_date_input")
                    )

                    OutlinedTextField(
                        value = phoneStr,
                        onValueChange = { phoneStr = it },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "ফোন নম্বর (ঐচ্ছিক)" else "Phone Number (Optional)") },
                        leadingIcon = { Icon(imageVector = Icons.Default.Phone, contentDescription = null, tint = colors.textSecondary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_phone_input")
                    )

                    OutlinedTextField(
                        value = noteStr,
                        onValueChange = { noteStr = it },
                        label = { Text(if (isBengali) "নোট / বিবরণ (ঐচ্ছিক)" else "Note (Optional)") },
                        leadingIcon = { Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = colors.textSecondary) },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debt_note_input")
                    )
                }
            }

            AmarInfoBanner(
                title = if (isBengali) "ওয়ালেট সমন্বয়" else "Wallet Balance Impact",
                message = if (direction == DebtDirection.LENT) {
                    if (isBengali) "এই পরিমাণ নির্বাচিত অ্যাকাউন্ট থেকে কমবে, তবে ব্যয় হিসেবে যোগ হবে না।"
                    else "Deducts from the selected account balance; never counted as Expense."
                } else {
                    if (isBengali) "এই পরিমাণ নির্বাচিত অ্যাকাউন্টে যোগ হবে, তবে অর্জিত আয় হিসেবে গণ্য হবে না।"
                    else "Adds to the selected account balance; never counted as Earned Income."
                },
                icon = Icons.Default.Info,
                accentColor = colors.info
            )

            Button(
                onClick = {
                    if (isEditMode && existingSummary != null) {
                        viewModel.updateDebt(
                            debtId = existingSummary.debt.id,
                            direction = direction,
                            personName = personName,
                            amountStr = amountStr,
                            accountId = selectedAccountId,
                            dateStr = dateStr,
                            dueDateStr = dueDateStr.ifBlank { null },
                            personPhone = phoneStr.ifBlank { null },
                            note = noteStr.ifBlank { null }
                        )
                    } else {
                        viewModel.createDebt(
                            direction = direction,
                            personName = personName,
                            amountStr = amountStr,
                            accountId = selectedAccountId,
                            dateStr = dateStr,
                            dueDateStr = dueDateStr.ifBlank { null },
                            personPhone = phoneStr.ifBlank { null },
                            note = noteStr.ifBlank { null }
                        )
                    }
                },
                enabled = actionState !is DebtActionState.Processing,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                shape = RoundedCornerShape(AmarRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("save_debt_button")
            ) {
                Text(
                    text = if (isEditMode) {
                        if (isBengali) "আপডেট সংরক্ষণ করুন" else "Save Changes"
                    } else {
                        if (isBengali) "ধার রেকর্ড সংরক্ষণ করুন" else "Save Debt Record"
                    },
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
