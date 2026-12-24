package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.components.PeriodUiFormatter
import com.ajyra.amarhishab.presentation.components.WorkspacePeriodBadge
import com.ajyra.amarhishab.presentation.viewmodel.InputValidation
import com.ajyra.amarhishab.presentation.viewmodel.SaveState
import com.ajyra.amarhishab.presentation.viewmodel.TransferViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferScreen(
    viewModel: TransferViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { EncryptedSessionManager.getInstance(context) }
    val activeWorkspace by sessionManager.currentWorkspace.collectAsState()
    val activePeriod by viewModel.activePeriod.collectAsState()
    val summary by viewModel.summary.collectAsState()
    val activeAccountBalances by viewModel.activeAccountBalances.collectAsState()

    val selectableOptions = remember(activeAccountBalances, summary, isBengali) {
        if (activeAccountBalances.isNotEmpty()) {
            activeAccountBalances.map { bal ->
                val storageId = FinancialAccountRepository.storageIdentifierForAccount(bal.account)
                val label = FinancialAccountRepository.resolveAccountDisplayName(
                    storageId,
                    activeAccountBalances.map { it.account },
                    isBengali
                )
                Triple(storageId, label, bal.balance)
            }
        } else {
            AccountType.entries.map { acc ->
                val bal = when (acc) {
                    AccountType.CASH -> summary.cashBalance
                    AccountType.BKASH -> summary.bkashBalance
                    AccountType.NAGAD -> summary.nagadBalance
                    AccountType.BANK -> summary.bankBalance
                }
                Triple(acc.code, if (isBengali) acc.displayNameBn else acc.displayNameEn, bal)
            }
        }
    }

    var fromAccount by remember { mutableStateOf(AccountType.BANK.code) }
    var toAccount by remember { mutableStateOf(AccountType.BKASH.code) }
    var amountText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(DateUtils.todayDateString()) }
    var descriptionText by remember { mutableStateOf("") }

    LaunchedEffect(selectableOptions) {
        val currentOpt = selectableOptions.firstOrNull { it.first.equals(fromAccount, ignoreCase = true) }
        val curPoisha = currentOpt?.let { MoneyMath.toPoisha(it.third) } ?: 0L
        if (currentOpt == null || curPoisha <= 0L) {
            val valid = selectableOptions.firstOrNull { MoneyMath.toPoisha(it.third) > 0L }
                ?: selectableOptions.firstOrNull()
            if (valid != null) {
                fromAccount = valid.first
            }
        }
        val validTo = selectableOptions.firstOrNull { it.first.equals(toAccount, ignoreCase = true) }
        if (validTo == null || fromAccount.equals(toAccount, ignoreCase = true)) {
            toAccount = selectableOptions.firstOrNull { !it.first.equals(fromAccount, ignoreCase = true) }?.first
                ?: toAccount
        }
    }

    val currentFromBalance = selectableOptions
        .firstOrNull { it.first.equals(fromAccount, ignoreCase = true) }
        ?.third ?: viewModel.getAccountBalance(fromAccount)
    val currentFromPoisha = MoneyMath.toPoisha(currentFromBalance)
    val enteredPoisha = InputValidation.parsePositivePoishaOrNull(amountText)
    val isAmountOver = enteredPoisha != null && enteredPoisha > currentFromPoisha
    val isZeroBalance = currentFromPoisha <= 0L
    val isSameAccount = fromAccount.equals(toAccount, ignoreCase = true)

    val amountInlineError = remember(amountText, isAmountOver, currentFromBalance, isBengali) {
        when {
            amountText.isBlank() -> null
            PeriodUiFormatter.validateAmountInlineError(amountText, isBengali) != null ->
                PeriodUiFormatter.validateAmountInlineError(amountText, isBengali)
            isAmountOver -> if (isBengali) {
                "অপর্যাপ্ত ব্যালেন্স! আপনার নির্বাচিত অ্যাকাউন্টে আছে ${CurrencyFormatter.format(currentFromBalance, true)}।"
            } else {
                "Insufficient balance! Available in account: ${CurrencyFormatter.format(currentFromBalance, false)}."
            }
            else -> null
        }
    }
    val dateInlineError = remember(dateText, isBengali) {
        PeriodUiFormatter.validateDateInlineError(dateText, isBengali)
    }

    val saveState by viewModel.saveState.collectAsState()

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
                            text = if (isBengali) "অ্যাকাউন্ট ট্রান্সফার" else "Account Transfer",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("transfer_back_button")) {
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
                testTag = "transfer_period_badge"
            )

            // Non-Income / Non-Expense Transfer Clarification Banner
            AmarInfoBanner(
                title = if (isBengali) "অভ্যন্তরীণ ওয়ালেট ট্রান্সফার" else "Internal Wallet Transfer",
                message = if (isBengali) {
                    "অভ্যন্তরীণ ট্রান্সফার শুধুমাত্র ওয়ালেট ব্যালেন্স পরিবর্তন করে — এটি আয় বা ব্যয়ে যোগ হয় না।"
                } else {
                    "Internal transfer adjusts wallet balances only — it does not affect Income, Expense, or Period Balance."
                },
                icon = Icons.Default.Info,
                accentColor = colors.info,
                modifier = Modifier.testTag("transfer_accounting_note")
            )

            // Error display if any
            if (saveState is SaveState.Error) {
                val err = saveState as SaveState.Error
                AmarInfoBanner(
                    title = if (isBengali) "ট্রান্সফার ত্রুটি" else "Transfer Error",
                    message = if (isBengali) err.messageBn else err.messageEn,
                    icon = Icons.Default.Warning,
                    accentColor = colors.negative,
                    modifier = Modifier.testTag("transfer_error_banner")
                )
            }

            // Transfer Direction Card
            Card(
                modifier = Modifier.fillMaxWidth(),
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
                        Text(
                            text = if (isBengali) "উৎস অ্যাকাউন্ট (From)" else "From Account",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBengali) "ব্যালেন্স: ${CurrencyFormatter.format(currentFromBalance, true)}"
                            else "Balance: ${CurrencyFormatter.format(currentFromBalance, false)}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (isZeroBalance) colors.negative else colors.positive,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableOptions.forEach { (accId, accLabel, balance) ->
                            val isAccZero = MoneyMath.toPoisha(balance) <= 0L
                            val isSelected = fromAccount.equals(accId, ignoreCase = true)

                            Surface(
                                shape = RoundedCornerShape(AmarRadius.md),
                                color = when {
                                    isAccZero -> colors.negativeSubtle
                                    isSelected -> colors.info
                                    else -> colors.surfaceCanvas
                                },
                                border = BorderStroke(
                                    AmarBorderWidth.hairline,
                                    when {
                                        isAccZero -> colors.negative.copy(alpha = 0.45f)
                                        isSelected -> colors.info
                                        else -> colors.borderSubtle
                                    }
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AmarRadius.md))
                                    .clickable(enabled = !isAccZero) {
                                        fromAccount = accId
                                    }
                                    .testTag("transfer_from_$accId")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isAccZero) {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = null,
                                                tint = colors.negative,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = accLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                isAccZero -> colors.negative
                                                isSelected -> Color.White
                                                else -> colors.textPrimary
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (isAccZero) {
                                            if (isBengali) "৳০ (অনুপলব্ধ)" else "৳0 (Unavailable)"
                                        } else {
                                            CurrencyFormatter.format(balance, isBengali)
                                        },
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = when {
                                            isAccZero -> colors.negative
                                            isSelected -> Color.White.copy(alpha = 0.88f)
                                            else -> colors.textSecondary
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (isZeroBalance) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isBengali) "সতর্কতা: নির্বাচিত অ্যাকাউন্টে ব্যালেন্স ৳০। অনুগ্রহ করে অন্য সোর্স অ্যাকাউন্ট নির্বাচন করুন।"
                            else "Notice: Selected account has ৳0 balance. Please choose another source account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negative,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.infoSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SyncAlt,
                                contentDescription = null,
                                tint = colors.info,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = if (isBengali) "গন্তব্য অ্যাকাউন্ট (To)" else "To Account",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableOptions.forEach { (accId, accLabel, balance) ->
                            val isSelected = toAccount.equals(accId, ignoreCase = true)
                            val isSameAsFrom = fromAccount.equals(accId, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (!isSameAsFrom) {
                                        toAccount = accId
                                    }
                                },
                                label = {
                                    Column {
                                        Text(accLabel)
                                        Text(
                                            text = CurrencyFormatter.format(balance, isBengali),
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            fontSize = 10.sp
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = Color.White,
                                    containerColor = colors.surfaceCanvas,
                                    labelColor = colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = !isSameAsFrom,
                                    selected = isSelected,
                                    borderColor = colors.borderSubtle,
                                    selectedBorderColor = colors.primary
                                ),
                                enabled = !isSameAsFrom,
                                modifier = Modifier.testTag("transfer_to_$accId")
                            )
                        }
                    }

                    if (isSameAccount) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isBengali) "উৎস এবং গন্তব্য অ্যাকাউন্ট ভিন্ন হতে হবে।"
                            else "Source and destination accounts must be different.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negative,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBengali) "ট্রান্সফারের পরিমাণ" else "Transfer Amount",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBengali) "সর্বোচ্চ: ${CurrencyFormatter.format(currentFromBalance, true)}"
                            else "Max: ${CurrencyFormatter.format(currentFromBalance, false)}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = if (isAmountOver) colors.negative else colors.textSecondary,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_amount_input"),
                        textStyle = MaterialTheme.typography.headlineSmall.tabular().copy(fontWeight = FontWeight.Bold),
                        placeholder = { Text("0.00", fontSize = 24.sp, style = MaterialTheme.typography.headlineSmall.tabular()) },
                        leadingIcon = {
                            Text(
                                text = "৳",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.info,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        },
                        isError = amountInlineError != null,
                        supportingText = {
                            Text(
                                text = amountInlineError
                                    ?: if (isBengali) "সর্বোচ্চ ২ দশমিক স্থান (যেমন: 500.00)" else "Up to 2 decimal places (e.g., 500.00)",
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

            // Date & Note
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
                            .testTag("transfer_date_input"),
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
                            .testTag("transfer_note_input"),
                        label = { Text(if (isBengali) "ট্রান্সফার বিবরণ বা নোট (ঐচ্ছিক)" else "Note (Optional)") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = colors.textSecondary)
                        },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val isTransferAllowed = !isZeroBalance &&
                !isAmountOver &&
                !isSameAccount &&
                enteredPoisha != null &&
                enteredPoisha > 0L &&
                dateInlineError == null

            Button(
                onClick = {
                    viewModel.transferMoney(
                        fromAccount = fromAccount,
                        toAccount = toAccount,
                        amountStr = amountText,
                        dateStr = dateText,
                        description = descriptionText.ifBlank { null }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_transfer_button"),
                enabled = isTransferAllowed && saveState !is SaveState.Saving,
                shape = RoundedCornerShape(AmarRadius.md),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.info,
                    disabledContainerColor = colors.surfaceSubtle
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
                        text = if (isBengali) "ট্রান্সফার নিশ্চিত করুন" else "Confirm Transfer",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (isTransferAllowed) Color.White else colors.textTertiary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
