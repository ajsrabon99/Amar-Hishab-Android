package com.ajyra.amarhishab.presentation.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.service.DataImportService
import com.ajyra.amarhishab.data.service.ImportAnalysis
import com.ajyra.amarhishab.data.service.ImportResult
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.presentation.components.AmarMetricTile
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportDataScreen(
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onImportSuccess: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AmarHishabDatabase.getInstance(context) }
    val dao = remember { db.transactionDao() }
    val periodRepo = remember { AccountingPeriodRepository(db) }
    val sessionManager = remember { EncryptedSessionManager.getInstance(context) }
    val activeWorkspace by sessionManager.currentWorkspace.collectAsState()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    var analysisResult by remember { mutableStateOf<ImportAnalysis?>(null) }
    var skipDuplicates by remember { mutableStateOf(true) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var importResult by remember { mutableStateOf<ImportResult?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            var name = "import_file"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
            selectedFileName = name

            // Run analysis
            scope.launch {
                isAnalyzing = true
                analysisResult = null
                importResult = null
                try {
                    val activePeriod = periodRepo.ensureActivePeriod(activeWorkspace.id)
                    val analysis = DataImportService.analyzeFile(
                        context = context,
                        uri = uri,
                        fileName = name,
                        dao = dao,
                        workspace = activeWorkspace.id,
                        activePeriodId = activePeriod.id,
                        periodDao = db.accountingPeriodDao()
                    )
                    analysisResult = analysis
                } catch (e: Exception) {
                    Toast.makeText(context, "Error analyzing file: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isAnalyzing = false
                }
            }
        }
    }

    val colors = AmarTheme.colors

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "আর্থিক ডেটা ইমপোর্ট" else "Import Financial Data",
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AmarSpacing.screenHorizontal, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Step 1: File Picker Card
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.primarySubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isBengali) "ধাপ ১: ফাইল নির্বাচন করুন" else "Step 1: Select Data File",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali) "CSV, ZIP, Excel (.xlsx) অথবা PDF স্টেটমেন্ট সমর্থন করে" else "Supports CSV, ZIP, Excel (.xlsx), and Statement PDF",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (selectedFileName != null) {
                        val fileIcon = when {
                            selectedFileName?.endsWith(".zip", ignoreCase = true) == true -> Icons.Default.FolderZip
                            selectedFileName?.endsWith(".xlsx", ignoreCase = true) == true || selectedFileName?.endsWith(".xls", ignoreCase = true) == true -> Icons.Default.TableChart
                            selectedFileName?.endsWith(".pdf", ignoreCase = true) == true -> Icons.Default.PictureAsPdf
                            else -> Icons.Default.InsertDriveFile
                        }
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.md),
                            color = colors.surfaceSubtle,
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = fileIcon,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = selectedFileName ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/csv",
                                    "text/plain",
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "application/pdf",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_import_file_button"),
                        shape = RoundedCornerShape(AmarRadius.md),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White)
                    ) {
                        Icon(imageVector = Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedFileName == null)
                                (if (isBengali) "ফাইল বাছুন (CSV / ZIP / XLSX / PDF)" else "Choose File (CSV / ZIP / XLSX / PDF)")
                            else
                                (if (isBengali) "অন্য ফাইল বাছুন" else "Change File"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Loading state
            if (isAnalyzing) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = colors.primary)
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = if (isBengali) "ফাইল বিশ্লেষণ ও কলাম শনাক্ত করা হচ্ছে..." else "Analyzing file & detecting columns...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // Step 2 & 3: Analysis, Column Mapping & Preview
            analysisResult?.let { analysis ->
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
                        Text(
                            text = if (isBengali) "ধাপ ২: বিশ্লেষণ ও কলাম ম্যাপিং" else "Step 2: Analysis & Mapping",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        if (analysis.detectedFilesInsideZip.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(AmarRadius.md),
                                color = colors.primarySubtle,
                                border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (isBengali) "ZIP ফাইলে প্রাপ্ত ডেটা ফাইল:" else "Data files detected inside ZIP:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    analysis.detectedFilesInsideZip.forEach { f ->
                                        Text("• $f", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    }
                                }
                            }
                        }

                        // Column Mapping display
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isBengali) "শনাক্তকৃত কলাম:" else "Detected Columns & Mapping:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            )
                            analysis.rawHeaders.forEachIndexed { idx, header ->
                                val mappedField = when (idx) {
                                    analysis.detectedMapping.dateColIndex -> if (isBengali) "তারিখ (Date)" else "Date"
                                    analysis.detectedMapping.amountColIndex -> if (isBengali) "টাকার পরিমাণ (Amount)" else "Amount"
                                    analysis.detectedMapping.typeColIndex -> if (isBengali) "ধরন (Type)" else "Type"
                                    analysis.detectedMapping.categoryColIndex -> if (isBengali) "ক্যাটাগরি (Category)" else "Category"
                                    analysis.detectedMapping.accountColIndex -> if (isBengali) "অ্যাকাউন্ট (Account)" else "Account"
                                    analysis.detectedMapping.noteColIndex -> if (isBengali) "বিবরণ (Note)" else "Note"
                                    else -> if (isBengali) "বাদ দেওয়া হবে (Ignored)" else "Ignored"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "➔ $mappedField",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)

                        // Step 3: Verification / Validation Stats
                        Text(
                            text = if (isBengali) "ধাপ ৩: ডেটা যাচাই ও প্রিভিউ" else "Step 3: Verification & Preview",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmarMetricTile(
                                    label = if (isBengali) "মোট" else "Total",
                                    value = "${analysis.totalRowsCount}",
                                    modifier = Modifier.weight(1f),
                                    valueColor = colors.textPrimary
                                )
                                AmarMetricTile(
                                    label = if (isBengali) "সঠিক" else "Valid",
                                    value = "${analysis.validRows.size}",
                                    modifier = Modifier.weight(1f),
                                    valueColor = colors.positive,
                                    containerColor = colors.positiveSubtle,
                                    borderColor = colors.positive.copy(alpha = 0.25f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmarMetricTile(
                                    label = if (isBengali) "ডুপ্লিকেট" else "Duplicates",
                                    value = "${analysis.duplicateRows.size}",
                                    modifier = Modifier.weight(1f),
                                    valueColor = if (analysis.duplicateRows.isNotEmpty()) colors.warning else colors.textSecondary,
                                    containerColor = if (analysis.duplicateRows.isNotEmpty()) colors.warningSubtle else colors.surfaceSubtle,
                                    borderColor = if (analysis.duplicateRows.isNotEmpty()) colors.warning.copy(alpha = 0.28f) else colors.borderSubtle
                                )
                                AmarMetricTile(
                                    label = if (isBengali) "ত্রুটি" else "Errors",
                                    value = "${analysis.invalidRows.size}",
                                    modifier = Modifier.weight(1f),
                                    valueColor = if (analysis.invalidRows.isNotEmpty()) colors.negative else colors.textSecondary,
                                    containerColor = if (analysis.invalidRows.isNotEmpty()) colors.negativeSubtle else colors.surfaceSubtle,
                                    borderColor = if (analysis.invalidRows.isNotEmpty()) colors.negative.copy(alpha = 0.28f) else colors.borderSubtle
                                )
                            }
                        }

                        // Duplicate handling option
                        if (analysis.duplicateRows.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(AmarRadius.sm))
                                    .clickable { skipDuplicates = !skipDuplicates }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = skipDuplicates,
                                    onCheckedChange = { skipDuplicates = it },
                                    colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (isBengali) "পূর্বের ডুপ্লিকেট লেনদেন বাদ দিন (সুপারিশকৃত)" else "Skip duplicate transactions (Recommended)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isBengali) "একই তারিখ, পরিমাণ ও খাতের লেনদেন পুনরায় যুক্ত হবে না" else "Transactions matching existing date, amount and category won't be duplicated",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        // Detected new categories
                        if (analysis.newCategories.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(AmarRadius.md),
                                color = colors.surfaceSubtle,
                                border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isBengali) "নতুন ক্যাটাগরি শনাক্ত হয়েছে (${analysis.newCategories.size} টি):" else "New categories detected (${analysis.newCategories.size}):",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = analysis.newCategories.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (isBengali) "ইমপোর্ট নিশ্চিত করলে এগুলি স্বয়ংক্রিয়ভাবে কাস্টম খাত হিসেবে তৈরি হবে।" else "These will be automatically created as custom categories upon confirmation.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        // Sample Preview Rows
                        if (analysis.sampleRows.isNotEmpty()) {
                            Text(
                                text = if (isBengali) "নমুনা ডেটা প্রিভিউ:" else "Sample Records Preview:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                analysis.sampleRows.forEach { row ->
                                    val rowContainer = when {
                                        row.isDuplicate -> colors.warningSubtle
                                        !row.isValid -> colors.negativeSubtle
                                        else -> colors.surfaceSubtle
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        color = rowContainer,
                                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${row.date} • ${row.category}",
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                                if (row.note != null) {
                                                    Text(row.note, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                                }
                                                if (row.errorReason != null) {
                                                    Text(row.errorReason, style = MaterialTheme.typography.labelSmall, color = colors.negative)
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${if (row.type == TransactionType.INCOME) "+" else "-"} ৳${row.amount}",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                fontWeight = FontWeight.Bold,
                                                color = if (row.type == TransactionType.INCOME) colors.positive else colors.negative
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Import Action Button
                        Button(
                            onClick = { showConfirmDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("confirm_import_button"),
                            enabled = analysis.validRows.isNotEmpty() && !isImporting,
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White)
                        ) {
                            if (isImporting) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                val toImportCount = if (skipDuplicates) analysis.validRows.size else (analysis.validRows.size + analysis.duplicateRows.size)
                                Text(
                                    text = if (isBengali) "$toImportCount টি লেনদেন ইমপোর্ট করুন" else "Import $toImportCount Transactions",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Step 5: Final Result Summary
            importResult?.let { res ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.positiveSubtle),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.positive.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = colors.positive)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBengali) "ইমপোর্ট সফলভাবে সম্পন্ন হয়েছে!" else "Import Completed Successfully!",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.positive
                            )
                        }

                        Text(
                            text = "• ${if (isBengali) "সফলভাবে ইমপোর্ট হয়েছে:" else "Successfully Imported:"} ${res.importedCount} ${if (isBengali) "টি" else "records"}",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = colors.textPrimary
                        )
                        if (res.skippedDuplicates > 0) {
                            Text(
                                text = "• ${if (isBengali) "ডুপ্লিকেট হওয়ায় বাদ দেওয়া হয়েছে:" else "Skipped Duplicates:"} ${res.skippedDuplicates} ${if (isBengali) "টি" else "records"}",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = colors.textSecondary
                            )
                        }
                        if (res.skippedErrors > 0) {
                            Text(
                                text = "• ${if (isBengali) "ত্রুটিযুক্ত হওয়ায় বাদ দেওয়া হয়েছে:" else "Skipped Errors:"} ${res.skippedErrors} ${if (isBengali) "টি" else "records"}",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = colors.textSecondary
                            )
                        }
                        if (res.newCategoriesCreated > 0) {
                            Text(
                                text = "• ${if (isBengali) "নতুন কাস্টম খাত তৈরি হয়েছে:" else "New Categories Created:"} ${res.newCategoriesCreated} ${if (isBengali) "টি" else "categories"}",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White)
                        ) {
                            Text(if (isBengali) "ড্যাশবোর্ডে ফিরে যান" else "Return to Dashboard", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            AdMobBanner(
                placement = AdPlacement.IMPORT_DATA,
                modifier = Modifier.testTag(AdPlacement.IMPORT_DATA.testTag)
            )
        }
    }

    // Confirmation Dialog
    if (showConfirmDialog) {
        val analysis = analysisResult
        val count = if (analysis != null) {
            if (skipDuplicates) analysis.validRows.size else (analysis.validRows.size + analysis.duplicateRows.size)
        } else 0

        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "ইমপোর্ট নিশ্চিত করুন" else "Confirm Data Import",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isBengali)
                            "আপনি কি নিশ্চিত যে $count টি লেনদেন লোকাল ডেটাবেজে যুক্ত করতে চান? পূর্বের কোনো লেনদেন মুছে যাবে না।"
                        else
                            "Are you sure you want to import $count transactions into your local database? Existing transactions will remain completely intact.",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = colors.textSecondary
                    )
                    if (skipDuplicates && (analysis?.duplicateRows?.size ?: 0) > 0) {
                        Text(
                            text = if (isBengali)
                                "(${analysis?.duplicateRows?.size} টি ডুপ্লিকেট লেনদেন বাদ দেওয়া হবে)"
                            else
                                "(${analysis?.duplicateRows?.size} duplicate records will be skipped)",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = colors.textTertiary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isImporting) return@Button
                        val curAnalysis = analysisResult
                        showConfirmDialog = false
                        if (curAnalysis != null && curAnalysis.validRows.isNotEmpty()) {
                            isImporting = true
                            scope.launch {
                                try {
                                    val activePeriod = periodRepo.ensureActivePeriod(activeWorkspace.id)
                                    val res = DataImportService.executeImport(
                                        context = context,
                                        analysis = curAnalysis,
                                        skipDuplicates = skipDuplicates,
                                        dao = dao,
                                        workspace = activeWorkspace.id,
                                        activePeriodId = activePeriod.id,
                                        database = db
                                    )
                                    importResult = res
                                    onImportSuccess?.invoke()
                                    Toast.makeText(
                                        context,
                                        if (isBengali) "${res.importedCount} টি লেনদেন যুক্ত হয়েছে" else "${res.importedCount} transactions imported",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isImporting = false
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                    modifier = Modifier.testTag("dialog_confirm_import_button")
                ) {
                    Text(if (isBengali) "ইমপোর্ট নিশ্চিত করুন" else "Confirm Import", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
