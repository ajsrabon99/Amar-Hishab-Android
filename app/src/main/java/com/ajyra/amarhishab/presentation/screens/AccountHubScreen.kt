package com.ajyra.amarhishab.presentation.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Wallet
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.model.AccountBalanceSummary
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.presentation.components.WorkspaceSwitcher
import com.ajyra.amarhishab.presentation.viewmodel.AccountManagementViewModel
import com.ajyra.amarhishab.presentation.viewmodel.ProfileViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountHubScreen(
    accountViewModel: AccountManagementViewModel,
    profileViewModel: ProfileViewModel,
    isBengali: Boolean,
    onNavigateToAddAccount: () -> Unit,
    onNavigateToAccountDetail: (String) -> Unit,
    onNavigateToTransfer: () -> Unit,
    onNavigateToDebtDashboard: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToStatement: () -> Unit,
    onNavigateToImportData: () -> Unit,
    onNavigateToCustomCategories: () -> Unit,
    onNavigateToSavingsGoals: () -> Unit
) {
    val context = LocalContext.current
    val activeWorkspace by accountViewModel.activeWorkspace.collectAsState()
    val activeAccountBalances by accountViewModel.activeAccountBalances.collectAsState()
    val archivedAccountBalances by accountViewModel.archivedAccountBalances.collectAsState()
    val totalAccountsBalance by accountViewModel.totalAccountsBalance.collectAsState()
    val debtOverview by accountViewModel.debtOverview.collectAsState()

    val currentUser by profileViewModel.currentUser.collectAsState()
    val snackbarMessage by profileViewModel.snackbarMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showArchivedAccounts by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            profileViewModel.clearSnackbar()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            profileViewModel.updateProfilePhoto(context, uri)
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

    if (showEditProfileDialog) {
        var editName by remember { mutableStateOf(currentUser.displayName.ifBlank { "AJ SRABON" }) }
        var editEmail by remember { mutableStateOf(currentUser.email.ifBlank { "ashrafuzzamansrabon@gmail.com" }) }
        var editPhone by remember { mutableStateOf(currentUser.phone.ifBlank { "+8801XXXXXXXXX" }) }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "প্রোফাইল সম্পাদনা" else "Edit Profile",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(if (isBengali) "পুরো নাম" else "Full Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_edit_profile_name")
                    )
                    OutlinedTextField(
                        value = editEmail,
                        onValueChange = { editEmail = it },
                        label = { Text(if (isBengali) "ইমেইল এড্রেস" else "Email Address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_edit_profile_email")
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text(if (isBengali) "ফোন নম্বর" else "Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_edit_profile_phone")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        profileViewModel.updateProfile(editName, editEmail, editPhone)
                        showEditProfileDialog = false
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("account_save_profile_button")
                ) {
                    Text(if (isBengali) "সংরক্ষণ" else "Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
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
                        Column {
                            Text(
                                text = if (isBengali) "অ্যাকাউন্ট ও প্রোফাইল" else "Accounts & Profile",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isBengali) activeWorkspace.titleBn else activeWorkspace.titleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onNavigateToDebtDashboard,
                            modifier = Modifier.testTag("account_topbar_debts_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Handshake,
                                contentDescription = if (isBengali) "ধার ও পাওনা" else "Debt & Lending",
                                tint = colors.accentTeal
                            )
                        }
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.testTag("account_to_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = if (isBengali) "সেটিংস" else "Settings",
                                tint = colors.textSecondary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("account_hub_scroll"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. User Profile + Workspace Switcher Card (preserves complete Profile functionality)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_profile_card"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clickable {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("account_avatar_picker"),
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                val avatarUri = currentUser.avatarUri
                                val bitmap = remember(avatarUri) {
                                    if (avatarUri != null) {
                                        try {
                                            val f = File(avatarUri)
                                            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                                        } catch (_: Exception) {
                                            null
                                        }
                                    } else null
                                }
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Profile Photo",
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .background(colors.primarySubtle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = "Profile Avatar",
                                            tint = colors.primary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = if (isBengali) "ছবি পরিবর্তন" else "Change photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentUser.displayName.ifBlank { "AJ SRABON" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = currentUser.email.ifBlank { "ashrafuzzamansrabon@gmail.com" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentUser.phone.isNotBlank()) {
                                    Text(
                                        text = currentUser.phone,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("account_edit_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = if (isBengali) "প্রোফাইল সম্পাদনা" else "Edit Profile",
                                    tint = colors.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        Spacer(modifier = Modifier.height(10.dp))

                        // Workspace Switcher
                        Text(
                            text = if (isBengali) "সক্রিয় ওয়ার্কস্পেস (পৃথক হিসাব)" else "Active Workspace (Isolated Data)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        WorkspaceSwitcher(
                            activeWorkspace = activeWorkspace,
                            isBengali = isBengali,
                            onSelectWorkspace = { accountViewModel.switchWorkspace(it) },
                            personalTestTag = "workspace_switch_personal",
                            businessTestTag = "workspace_switch_business"
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = onNavigateToProfile,
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("account_view_full_profile_btn")
                        ) {
                            Text(
                                text = if (isBengali) "সম্পূর্ণ প্রোফাইল দেখুন" else "Open Full Profile",
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 2. Total Financial Accounts Banner + Action Row
            item {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBengali) "মোট ওয়ালেট ও ব্যাংক ব্যালেন্স" else "Total Wallet & Bank Holdings",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = CurrencyFormatter.format(totalAccountsBalance, isBengali),
                                    style = MaterialTheme.typography.headlineSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            AmarStatusBadge(
                                text = if (isBengali) {
                                    "${CurrencyFormatter.toBengaliDigits(activeAccountBalances.size.toString())}টি সক্রিয়"
                                } else {
                                    "${activeAccountBalances.size} Active"
                                },
                                accentColor = colors.accentTeal
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onNavigateToAddAccount,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                shape = RoundedCornerShape(AmarRadius.md),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("add_account_button")
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isBengali) "নতুন অ্যাকাউন্ট" else "Add Account",
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = onNavigateToTransfer,
                                shape = RoundedCornerShape(AmarRadius.md),
                                border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("account_hub_transfer_btn")
                            ) {
                                Icon(imageVector = Icons.Default.SyncAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isBengali) "ট্রান্সফার" else "Transfer",
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Debt & Lending Hub Entry Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AmarRadius.lg))
                        .clickable { onNavigateToDebtDashboard() }
                        .testTag("account_to_debts_card"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(AmarRadius.md))
                                .background(colors.accentTealSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Handshake,
                                contentDescription = if (isBengali) "ধার ও পাওনা" else "Debt & Lending",
                                tint = colors.accentTeal,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isBengali) "ধার ও পাওনা ব্যবস্থাপনা" else "Debt & Lending Hub",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (debtOverview.overdueCount > 0) {
                                    AmarStatusBadge(
                                        text = if (isBengali) "${debtOverview.overdueCount} মেয়াদোত্তীর্ণ" else "${debtOverview.overdueCount} Overdue",
                                        accentColor = colors.negative
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isBengali) {
                                    "পাওনা: ${CurrencyFormatter.format(debtOverview.receivableRemaining, true)} • দেনা: ${CurrencyFormatter.format(debtOverview.payableRemaining, true)}"
                                } else {
                                    "Receivable: ${CurrencyFormatter.format(debtOverview.receivableRemaining, false)} • Payable: ${CurrencyFormatter.format(debtOverview.payableRemaining, false)}"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = colors.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // 4. Active Financial Accounts List
            item {
                AmarSectionHeader(
                    title = if (isBengali) "সক্রিয় আর্থিক অ্যাকাউন্টসমূহ" else "Active Financial Accounts"
                )
            }

            items(activeAccountBalances, key = { it.account.id }) { summary ->
                FinancialAccountCard(
                    summary = summary,
                    isBengali = isBengali,
                    onClick = { onNavigateToAccountDetail(summary.account.id) }
                )
            }

            // 5. Archived Accounts Toggle & Section
            if (archivedAccountBalances.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AmarRadius.md))
                            .clickable { showArchivedAccounts = !showArchivedAccounts }
                            .padding(vertical = 8.dp)
                            .testTag("toggle_archived_accounts_btn"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBengali) {
                                    "আর্কাইভ করা অ্যাকাউন্ট (${archivedAccountBalances.size})"
                                } else {
                                    "Archived Accounts (${archivedAccountBalances.size})"
                                },
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (showArchivedAccounts) {
                                if (isBengali) "লুকান" else "Hide"
                            } else {
                                if (isBengali) "দেখুন" else "Show"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.Bold,
                            softWrap = false
                        )
                    }
                }

                if (showArchivedAccounts) {
                    items(archivedAccountBalances, key = { "arch_${it.account.id}" }) { summary ->
                        FinancialAccountCard(
                            summary = summary,
                            isBengali = isBengali,
                            onClick = { onNavigateToAccountDetail(summary.account.id) },
                            onUnarchiveClick = {
                                accountViewModel.setAccountArchived(summary.account.id, false)
                            }
                        )
                    }
                }
            }

            // 6. Tools & Preferences Navigation Section (Preserves every tool shortcut from Settings/Profile)
            item {
                AmarSectionHeader(
                    title = if (isBengali) "অ্যাপ টুলস ও সেটিংস" else "Tools & Settings"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column {
                        AccountToolRow(
                            icon = Icons.Default.Settings,
                            tint = colors.accentTeal,
                            title = if (isBengali) "অ্যাপ সেটিংস ও ব্যাকআপ" else "All Settings & Backup",
                            subtitle = if (isBengali) "থিম, ভাষা, নিরাপত্তা, ব্যাকআপ/রিস্টোর, আপডেট" else "Theme, Language, Security, Backup & Restore, Updates",
                            testTag = "account_tool_settings",
                            onClick = onNavigateToSettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        AccountToolRow(
                            icon = Icons.Default.PictureAsPdf,
                            tint = colors.primary,
                            title = if (isBengali) "আর্থিক স্টেটমেন্ট" else "Download Statement",
                            subtitle = if (isBengali) "হিসাবকাল অনুযায়ী PDF / CSV রিপোর্ট" else "Export PDF / CSV financial statements",
                            testTag = "account_tool_statement",
                            onClick = onNavigateToStatement
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        AccountToolRow(
                            icon = Icons.Default.FileUpload,
                            tint = colors.info,
                            title = if (isBengali) "ডেটা ইমপোর্ট" else "Import Data",
                            subtitle = if (isBengali) "CSV / Excel / SMS থেকে লেনদেন যুক্ত করুন" else "Import transactions cleanly into active periods",
                            testTag = "account_tool_import",
                            onClick = onNavigateToImportData
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        AccountToolRow(
                            icon = Icons.Default.Category,
                            tint = colors.warning,
                            title = if (isBengali) "কাস্টম ক্যাটাগরি" else "Custom Categories",
                            subtitle = if (isBengali) "আয় ও ব্যয়ের নিজস্ব খাত পরিচালনা করুন" else "Manage personal & business categories",
                            testTag = "account_tool_categories",
                            onClick = onNavigateToCustomCategories
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                        AccountToolRow(
                            icon = Icons.Default.Savings,
                            tint = colors.positive,
                            title = if (isBengali) "সঞ্চয় লক্ষ্য" else "Savings Goals",
                            subtitle = if (isBengali) "আপনার আর্থিক লক্ষ্য ও অগ্রগতি দেখুন" else "Track and update savings goals",
                            testTag = "account_tool_goals",
                            onClick = onNavigateToSavingsGoals
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                AdMobBanner(
                    placement = AdPlacement.ACCOUNT,
                    modifier = Modifier.testTag(AdPlacement.ACCOUNT.testTag)
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinancialAccountCard(
    summary: AccountBalanceSummary,
    isBengali: Boolean,
    onClick: () -> Unit,
    onUnarchiveClick: (() -> Unit)? = null
) {
    val account = summary.account
    val accentColor = Color(account.effectiveColorHex)
    val colors = AmarTheme.colors
    val icon = when (account.categoryType) {
        AccountCategoryType.CASH -> Icons.Default.Payments
        AccountCategoryType.MOBILE_BANKING -> Icons.Default.Smartphone
        AccountCategoryType.BANK -> Icons.Default.AccountBalance
        AccountCategoryType.OTHER -> Icons.Default.Wallet
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AmarRadius.lg))
            .clickable(onClick = onClick)
            .testTag("account_card_${account.id}"),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(
            width = AmarBorderWidth.hairline,
            color = colors.borderSubtle
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(AmarRadius.md))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = account.displayTitle,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AmarStatusBadge(
                        text = if (isBengali) account.categoryType.titleBn else account.categoryType.titleEn,
                        accentColor = accentColor
                    )
                    Text(
                        text = account.subtitleLabel,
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
                    text = CurrencyFormatter.format(summary.balance, isBengali),
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = if (summary.balancePoisha < 0L) colors.negative else colors.textPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                if (account.isArchived && onUnarchiveClick != null) {
                    TextButton(
                        onClick = onUnarchiveClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("unarchive_account_${account.id}")
                    ) {
                        Icon(imageVector = Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBengali) "সক্রিয় করুন" else "Restore",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Text(
                        text = if (isBengali) "${summary.transactionCount}টি এন্ট্রি" else "${summary.transactionCount} entries",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = AmarTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(AmarRadius.sm))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(14.dp)
        )
    }
}
