package com.ajyra.amarhishab.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.model.CategoryItem
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.presentation.components.AmarStatusBadge
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCategoriesScreen(
    isBengali: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val categoryManager = remember { CategoryManager.getInstance(context) }
    val sessionManager = remember { EncryptedSessionManager.getInstance(context) }
    val activeWorkspace by sessionManager.currentWorkspace.collectAsState()
    val updateTrigger by categoryManager.categoriesUpdateTrigger.collectAsState()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTabIsExpense by remember { mutableStateOf(true) }
    var showAddDialog by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<CategoryItem?>(null) }
    var categoryToDelete by remember { mutableStateOf<CategoryItem?>(null) }
    var isDeletingCategory by remember { mutableStateOf(false) }

    val currentType = if (selectedTabIsExpense) TransactionType.EXPENSE else TransactionType.INCOME
    val displayedCategories = remember(updateTrigger, selectedTabIsExpense, activeWorkspace) {
        categoryManager.getAllCategories(currentType, activeWorkspace.id)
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
    val segmentedColors = SegmentedButtonDefaults.colors(
        activeContainerColor = colors.primarySubtle,
        activeContentColor = colors.primary,
        activeBorderColor = colors.primary.copy(alpha = 0.45f),
        inactiveContainerColor = colors.surfaceCard,
        inactiveContentColor = colors.textSecondary,
        inactiveBorderColor = colors.borderSubtle
    )

    Scaffold(
        containerColor = colors.surfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "ক্যাটাগরি ব্যবস্থাপনা" else "Category Management",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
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
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = colors.primary,
                contentColor = Color.White,
                shape = RoundedCornerShape(AmarRadius.lg),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("add_custom_category_fab")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Category")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = AmarSpacing.screenHorizontal)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Income / Expense selector (responsive pill tabs for wide EN/BN labels)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AmarRadius.md),
                color = colors.surfaceCard,
                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        true to (if (isBengali) "ব্যয় খাত" else "Expense Categories"),
                        false to (if (isBengali) "আয় খাত" else "Income Categories")
                    )
                    tabs.forEach { (isExpenseTab, label) ->
                        val isSelected = selectedTabIsExpense == isExpenseTab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(AmarRadius.sm))
                                .semantics { selected = isSelected }
                                .clickable { selectedTabIsExpense = isExpenseTab },
                            shape = RoundedCornerShape(AmarRadius.sm),
                            color = if (isSelected) colors.primarySubtle else Color.Transparent,
                            border = if (isSelected) BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.45f)) else null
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
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) colors.primary else colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (displayedCategories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Category,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = if (isBengali) "কোনো খাত অবশিষ্ট নেই" else "No categories available",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isBengali) "নিচের '+' বাটনে চাপ দিয়ে আপনার নতুন খাত যোগ করুন" else "Tap '+' button below to create a new category",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedCategories, key = { it.id }) { cat ->
                        val isCustomCategory = categoryManager.isCustom(cat.id)
                        val typeAccent = if (cat.type == TransactionType.EXPENSE) colors.negative else colors.positive
                        val typeSubtle = if (cat.type == TransactionType.EXPENSE) colors.negativeSubtle else colors.positiveSubtle

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("category_card_${cat.id}"),
                            shape = RoundedCornerShape(AmarRadius.lg),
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
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(typeSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Category,
                                        contentDescription = null,
                                        tint = typeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (isBengali) cat.nameBn else cat.nameEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    AmarStatusBadge(
                                        text = if (isCustomCategory) {
                                            if (isBengali) "কাস্টম খাত" else "Custom"
                                        } else {
                                            if (isBengali) "ডিফল্ট খাত" else "Default"
                                        },
                                        accentColor = if (isCustomCategory) colors.primary else colors.textSecondary
                                    )
                                }

                                if (isCustomCategory) {
                                    IconButton(
                                        onClick = { categoryToEdit = cat },
                                        modifier = Modifier.testTag("edit_category_${cat.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit",
                                            tint = colors.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { categoryToDelete = cat },
                                    modifier = Modifier.testTag("delete_category_${cat.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = colors.negative,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Category Dialog
    if (showAddDialog) {
        var newCatName by remember { mutableStateOf("") }
        var isExpenseType by remember { mutableStateOf(selectedTabIsExpense) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "নতুন খাত যুক্ত করুন" else "Add Own Category",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = isExpenseType,
                            onClick = {
                                isExpenseType = true
                                errorMessage = null
                            },
                            shape = RoundedCornerShape(topStart = AmarRadius.sm, bottomStart = AmarRadius.sm),
                            colors = segmentedColors
                        ) {
                            Text(
                                text = if (isBengali) "ব্যয়" else "Expense",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        SegmentedButton(
                            selected = !isExpenseType,
                            onClick = {
                                isExpenseType = false
                                errorMessage = null
                            },
                            shape = RoundedCornerShape(topEnd = AmarRadius.sm, bottomEnd = AmarRadius.sm),
                            colors = segmentedColors
                        ) {
                            Text(
                                text = if (isBengali) "আয়" else "Income",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newCatName,
                        onValueChange = {
                            newCatName = it
                            errorMessage = null
                        },
                        label = { Text(if (isBengali) "খাতের নাম লিখুন" else "Category Name") },
                        singleLine = true,
                        isError = errorMessage != null,
                        supportingText = errorMessage?.let { { Text(it, color = colors.negative) } },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("add_category_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newCatName.trim()
                        if (trimmed.isEmpty()) {
                            errorMessage = if (isBengali) "খাতের নাম খালি হতে পারে না" else "Category name cannot be empty"
                            return@Button
                        }
                        val type = if (isExpenseType) TransactionType.EXPENSE else TransactionType.INCOME
                        if (categoryManager.isDuplicateName(trimmed, type)) {
                            errorMessage = if (isBengali) "এই নামের খাত ইতিমধ্যে রয়েছে" else "Category already exists"
                            return@Button
                        }
                        categoryManager.addCategory(trimmed, type, workspace = activeWorkspace.id)
                        showAddDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isBengali) "'$trimmed' খাত সফলভাবে যুক্ত হয়েছে" else "'$trimmed' category added successfully"
                            )
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                    modifier = Modifier.testTag("save_new_category_button")
                ) {
                    Text(if (isBengali) "সংরক্ষণ" else "Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Edit Category Dialog
    categoryToEdit?.let { cat ->
        var editName by remember { mutableStateOf(cat.nameEn) }
        var editError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { categoryToEdit = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "খাত সম্পাদনা করুন" else "Edit Category",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = {
                            editName = it
                            editError = null
                        },
                        label = { Text(if (isBengali) "খাতের নাম" else "Category Name") },
                        singleLine = true,
                        isError = editError != null,
                        supportingText = editError?.let { { Text(it, color = colors.negative) } },
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_category_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editName.trim()
                        if (trimmed.isEmpty()) {
                            editError = if (isBengali) "খাতের নাম খালি হতে পারে না" else "Category name cannot be empty"
                            return@Button
                        }
                        val success = categoryManager.editCategory(cat.id, trimmed)
                        if (!success) {
                            editError = if (isBengali) "একই নামের খাত ইতিমধ্যে রয়েছে" else "Category with this name already exists"
                        } else {
                            categoryToEdit = null
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (isBengali) "খাত হালনাগাদ করা হয়েছে" else "Category updated"
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                    modifier = Modifier.testTag("update_category_confirm_button")
                ) {
                    Text(if (isBengali) "সংরক্ষণ" else "Update", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToEdit = null }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Delete Confirmation Dialog
    categoryToDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "খাতটি মুছে ফেলতে চান?" else "Delete Category?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isBengali)
                        "'${cat.nameBn}' খাতটি তালিকা থেকে মুছে ফেলা হবে। পূর্বের সংরক্ষিত লেনদেনসমূহের তথ্য অক্ষুণ্ণ থাকবে।"
                    else
                        "Category '${cat.nameEn}' will be removed from future selection. Historical transactions using this category will remain safe.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isDeletingCategory) return@Button
                        isDeletingCategory = true
                        val targetCat = cat
                        val targetWorkspaceId = activeWorkspace.id
                        val isCustomTarget = categoryManager.isCustom(targetCat.id)
                        categoryToDelete = null

                        val executeDelete: () -> Unit = {
                            val deleted = categoryManager.deleteCategory(targetCat.id, targetWorkspaceId)
                            isDeletingCategory = false
                            if (deleted) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (isBengali) "খাত মুছে ফেলা হয়েছে" else "Category deleted"
                                    )
                                }
                            }
                        }

                        executeDelete()
                    },
                    enabled = !isDeletingCategory,
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.negative, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_category_button")
                ) {
                    Text(if (isBengali) "মুছে ফেলুন" else "Delete", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { categoryToDelete = null },
                    modifier = Modifier.testTag("cancel_delete_category_button")
                ) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
