package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtRepayment
import com.ajyra.amarhishab.model.DebtStatus
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.presentation.viewmodel.DebtActionState
import com.ajyra.amarhishab.presentation.viewmodel.DebtViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebtDetailScreen(
    debtId: String,
    viewModel: DebtViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToEditDebt: (String) -> Unit
) {
    val allDebts by viewModel.allDebtSummaries.collectAsState()
    val allAccounts by viewModel.allAccounts.collectAsState()
    val activeAccounts by viewModel.activeAccounts.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    val summary = remember(allDebts, debtId) {
        allDebts.firstOrNull { it.debt.id == debtId }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    var showRepaymentDialog by remember { mutableStateOf(false) }
    var repaymentToReverse by remember { mutableStateOf<DebtRepayment?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.resetActionState()
    }

    LaunchedEffect(actionState) {
        when (val state = actionState) {
            is DebtActionState.RepaymentRecorded -> {
                showRepaymentDialog = false
                snackbarHostState.showSnackbar(
                    if (isBengali) "পরিশোধ সফলভাবে যুক্ত হয়েছে" else "Repayment recorded"
                )
                viewModel.resetActionState()
            }
            is DebtActionState.RepaymentReversed -> {
                repaymentToReverse = null
                snackbarHostState.showSnackbar(
                    if (isBengali) "পরিশোধ বাতিল করে ব্যালেন্স সমন্বয় করা হয়েছে" else "Repayment reversed & wallet adjusted"
                )
                viewModel.resetActionState()
            }
            is DebtActionState.ArchivedToggled -> {
                snackbarHostState.showSnackbar(
                    if (isBengali) "ধারের অবস্থা হালনাগাদ হয়েছে" else "Debt archive status updated"
                )
                viewModel.resetActionState()
            }
            is DebtActionState.Deleted -> {
                viewModel.resetActionState()
                onNavigateBack()
            }
            is DebtActionState.Error -> {
                snackbarHostState.showSnackbar(if (isBengali) state.messageBn else state.messageEn)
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

    if (showRepaymentDialog && summary != null) {
        var repAmountStr by remember { mutableStateOf("") }
        var repAccountId by remember {
            mutableStateOf(
                activeAccounts.firstOrNull {
                    FinancialAccountRepository.storageIdentifierForAccount(it) == summary.debt.accountId ||
                        it.id == summary.debt.accountId
                }?.let { FinancialAccountRepository.storageIdentifierForAccount(it) }
                    ?: activeAccounts.firstOrNull()?.let { FinancialAccountRepository.storageIdentifierForAccount(it) }
                    ?: "cash"
            )
        }
        var repDateStr by remember { mutableStateOf(DateUtils.todayDateString()) }
        var repNoteStr by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = {
                showRepaymentDialog = false
                viewModel.resetActionState()
            },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            modifier = Modifier.testTag("record_repayment_dialog"),
            title = {
                Text(
                    text = if (isBengali) "পরিশোধ / আদায় যুক্ত করুন" else "Record Repayment",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isBengali) {
                            "অবশিষ্ট: ${CurrencyFormatter.format(summary.remainingAmount, true)}"
                        } else {
                            "Remaining Balance: ${CurrencyFormatter.format(summary.remainingAmount, false)}"
                        },
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = colors.primary,
                        fontWeight = FontWeight.Bold
                    )

                    if (actionState is DebtActionState.Error) {
                        val err = actionState as DebtActionState.Error
                        Text(
                            text = if (isBengali) err.messageBn else err.messageEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negative,
                            modifier = Modifier.testTag("repayment_error_text")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = repAmountStr,
                            onValueChange = { repAmountStr = it },
                            textStyle = MaterialTheme.typography.bodyLarge.tabular().copy(fontWeight = FontWeight.Bold),
                            label = { Text(if (isBengali) "পরিমাণ" else "Amount") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("repayment_amount_input")
                        )
                        TextButton(
                            onClick = { repAmountStr = summary.remainingAmount.toString() },
                            modifier = Modifier.testTag("repayment_full_chip")
                        ) {
                            Text(if (isBengali) "সম্পূর্ণ" else "Full", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = if (isBengali) "অ্যাকাউন্ট নির্বাচন" else "Select Account",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeAccounts.forEach { acc ->
                            val resolved = FinancialAccountRepository.resolveAccount(repAccountId, activeAccounts)
                            val isSel = resolved?.id == acc.id
                            FilterChip(
                                selected = isSel,
                                onClick = { repAccountId = FinancialAccountRepository.storageIdentifierForAccount(acc) },
                                label = { Text(acc.displayTitle) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = Color.White,
                                    containerColor = colors.surfaceCanvas,
                                    labelColor = colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = colors.borderSubtle,
                                    selectedBorderColor = colors.primary
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = repDateStr,
                        onValueChange = { repDateStr = it },
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        label = { Text(if (isBengali) "তারিখ (YYYY-MM-DD)" else "Date (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repayment_date_input")
                    )

                    OutlinedTextField(
                        value = repNoteStr,
                        onValueChange = { repNoteStr = it },
                        label = { Text(if (isBengali) "নোট (ঐচ্ছিক)" else "Note (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repayment_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addRepayment(
                            debtId = summary.debt.id,
                            amountStr = repAmountStr,
                            accountId = repAccountId,
                            dateStr = repDateStr,
                            note = repNoteStr.ifBlank { null }
                        )
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("confirm_repayment_btn")
                ) {
                    Text(if (isBengali) "সংরক্ষণ করুন" else "Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRepaymentDialog = false
                        viewModel.resetActionState()
                    }
                ) {
                    Text(if (isBengali) "বাতিল" else "Cancel")
                }
            }
        )
    }

    repaymentToReverse?.let { rep ->
        AlertDialog(
            onDismissRequest = { repaymentToReverse = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = { Text(if (isBengali) "পরিশোধ বাতিল করবেন?" else "Reverse Repayment?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Text(
                    if (isBengali) {
                        "${CurrencyFormatter.format(rep.amount, true)} পরিমাণ পরিশোধ মুছে ফেলা হবে এবং ওয়ালেট ব্যালেন্স পূর্বের অবস্থায় সমন্বয় হবে।"
                    } else {
                        "This removes the ${CurrencyFormatter.format(rep.amount, false)} repayment and restores your account balance accordingly."
                    },
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.reverseRepayment(rep.id) },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.negative),
                    modifier = Modifier.testTag("confirm_reverse_repayment_btn")
                ) {
                    Text(if (isBengali) "বাতিল করুন" else "Reverse", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { repaymentToReverse = null }) {
                    Text(if (isBengali) "থাকুক" else "Cancel")
                }
            }
        )
    }

    if (showDeleteConfirmDialog && summary != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = { Text(if (isBengali) "ধার রেকর্ড মুছবেন?" else "Delete Debt Record?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Text(
                    if (isBengali) {
                        "এটি এই ধার রেকর্ড ও এর সব পরিশোধ মুছে ফেলবে এবং সংশ্লিষ্ট ওয়ালেট ব্যালেন্স পূর্বাবস্থায় ফিরিয়ে নেবে।"
                    } else {
                        "This permanently deletes the debt record and its ${summary.repayments.size} repayment(s), reversing all associated wallet balance impacts."
                    },
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        viewModel.deleteDebtAndReverseEntries(summary.debt.id)
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.negative),
                    modifier = Modifier.testTag("confirm_delete_debt_btn")
                ) {
                    Text(if (isBengali) "মুছে ফেলুন" else "Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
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
                            text = summary?.debt?.personName ?: if (isBengali) "ধার বিবরণ" else "Debt Details",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("debt_detail_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                    },
                    actions = {
                        summary?.let {
                            IconButton(
                                onClick = { onNavigateToEditDebt(it.debt.id) },
                                modifier = Modifier.testTag("edit_debt_btn")
                            ) {
                                Icon(imageVector = Icons.Default.Edit, contentDescription = if (isBengali) "সম্পাদনা" else "Edit Debt", tint = colors.primary)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isBengali) "রেকর্ড পাওয়া যায়নি" else "Debt record not found", color = colors.textSecondary)
            }
        } else {
            val debt = summary.debt
            val isLent = debt.direction == DebtDirection.LENT
            val accent = if (isLent) colors.positive else colors.negative
            val statusColor = when (summary.status) {
                DebtStatus.ACTIVE -> colors.primary
                DebtStatus.PARTIALLY_SETTLED -> colors.info
                DebtStatus.FULLY_SETTLED -> colors.positive
                DebtStatus.OVERDUE -> colors.negative
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("debt_detail_scroll"),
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
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AmarStatusBadge(
                                    text = if (isBengali) debt.direction.actionLabelBn else debt.direction.actionLabelEn,
                                    accentColor = accent
                                )
                                AmarStatusBadge(
                                    text = if (isBengali) summary.status.labelBn else summary.status.labelEn,
                                    accentColor = statusColor
                                )
                            }

                            Text(
                                text = CurrencyFormatter.format(summary.remainingAmount, isBengali),
                                style = MaterialTheme.typography.headlineMedium.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = if (isBengali) {
                                    "মূল পরিমাণ: ${CurrencyFormatter.format(debt.originalAmount, true)} • পরিশোধিত: ${CurrencyFormatter.format(summary.repaidAmount, true)}"
                                } else {
                                    "Original: ${CurrencyFormatter.format(debt.originalAmount, false)} • Repaid: ${CurrencyFormatter.format(summary.repaidAmount, false)}"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary
                            )

                            LinearProgressIndicator(
                                progress = { summary.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = accent,
                                trackColor = colors.surfaceSubtle
                            )

                            Text(
                                text = if (isBengali) {
                                    "অ্যাকাউন্ট: ${summary.accountDisplayName} • তারিখ: ${DateUtils.formatDisplay(debt.date, true)}"
                                } else {
                                    "Account: ${summary.accountDisplayName} • Date: ${DateUtils.formatDisplay(debt.date, false)}"
                                },
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = colors.textSecondary
                            )

                            if (!debt.dueDate.isNullOrBlank()) {
                                Text(
                                    text = if (isBengali) {
                                        "পরিশোধের শেষ তারিখ: ${DateUtils.formatDisplay(debt.dueDate, true)}"
                                    } else {
                                        "Due Date: ${DateUtils.formatDisplay(debt.dueDate, false)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (summary.status == DebtStatus.OVERDUE) colors.negative else colors.textPrimary
                                )
                            }
                            if (!debt.personPhone.isNullOrBlank()) {
                                Text(
                                    text = if (isBengali) "ফোন: ${debt.personPhone}" else "Phone: ${debt.personPhone}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = colors.textSecondary
                                )
                            }
                            if (!debt.note.isNullOrBlank()) {
                                Text(
                                    text = debt.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (summary.remainingPoisha > 0L) {
                                    Button(
                                        onClick = { showRepaymentDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("record_repayment_btn")
                                    ) {
                                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isBengali) "পরিশোধ যোগ" else "Record Repayment",
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setDebtArchived(debt.id, !debt.isArchived) },
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("archive_debt_btn")
                                ) {
                                    Icon(
                                        imageVector = if (debt.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                        contentDescription = if (debt.isArchived) "Unarchive Debt" else "Archive Debt",
                                        tint = colors.textSecondary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showDeleteConfirmDialog = true },
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.negative),
                                    border = BorderStroke(AmarBorderWidth.hairline, colors.negative.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("delete_debt_btn")
                                ) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = if (isBengali) "মুছুন" else "Delete Debt")
                                }
                            }
                        }
                    }
                }

                item {
                    AmarSectionHeader(
                        title = if (isBengali) {
                            "পরিশোধের ইতিহাস (${summary.repayments.size})"
                        } else {
                            "Repayment History (${summary.repayments.size})"
                        }
                    )
                }

                if (summary.repayments.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = if (isBengali) "এখনো কোনো পরিশোধ যুক্ত করা হয়নি।" else "No repayments recorded yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(summary.repayments, key = { it.id }) { rep ->
                        val repAccountName = FinancialAccountRepository.resolveAccountDisplayName(
                            codeOrId = rep.accountId,
                            accounts = allAccounts,
                            isBengali = isBengali
                        )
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = CurrencyFormatter.format(rep.amount, isBengali),
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                    Text(
                                        text = "$repAccountName • ${DateUtils.formatDisplay(rep.date, isBengali)}",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = colors.textSecondary
                                    )
                                    if (!rep.note.isNullOrBlank()) {
                                        Text(
                                            text = rep.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { repaymentToReverse = rep },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("reverse_repayment_${rep.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Restore,
                                        contentDescription = if (isBengali) "পরিশোধ বাতিল" else "Reverse Repayment",
                                        tint = colors.negative
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
