package com.ajyra.amarhishab.presentation.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.ajyra.amarhishab.analytics.AnalyticsManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import com.ajyra.amarhishab.presentation.components.AmarSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.service.BackupAnalysis
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.data.service.RestoreResult
import com.ajyra.amarhishab.notifications.ExpenseReminderScheduler
import com.ajyra.amarhishab.ui.theme.ExpenseRed
import com.ajyra.amarhishab.ui.theme.IncomeGreen
import kotlinx.coroutines.launch
import com.ajyra.amarhishab.BuildConfig
import com.ajyra.amarhishab.R
import android.app.Activity
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdMobRewardedManager
import com.ajyra.amarhishab.ads.RewardedPlacement
import com.ajyra.amarhishab.ads.RewardedShowResult
import com.ajyra.amarhishab.presentation.components.RewardedOptInDialog
import androidx.compose.material.icons.filled.PrivacyTip
import com.ajyra.amarhishab.data.local.ReleaseNotesRepository
import com.ajyra.amarhishab.data.repository.GitHubUpdateRepository
import com.ajyra.amarhishab.model.AppUpdateInfo
import com.ajyra.amarhishab.presentation.components.AmarInfoBanner
import com.ajyra.amarhishab.presentation.components.AmarSectionHeader
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.presentation.viewmodel.UpdateCheckState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarElevation
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.EmeraldPrimary
import com.ajyra.amarhishab.ui.theme.FintechPrimary
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.BiometricHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToStatement: () -> Unit = {},
    onNavigateToImportData: () -> Unit = {},
    onNavigateToCustomCategories: () -> Unit = {},
    onNavigateToNotificationCenter: () -> Unit = {},
    onDataRestored: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val language by viewModel.language.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val dailyReminder by viewModel.expenseReminders.collectAsState()
    val monthlyRecap by viewModel.monthlySummary.collectAsState()
    val biometricLock by viewModel.appLock.collectAsState()
    val updateCheckState by viewModel.updateCheckState.collectAsState()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showReleaseNotesDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showDonationDialog by remember { mutableStateOf(false) }
    var isChecking3DUpdate by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = AmarTheme.colors
    var isCreatingBackup by remember { mutableStateOf(false) }
    var isAnalyzingBackup by remember { mutableStateOf(false) }
    var isRestoringBackup by remember { mutableStateOf(false) }
    var backupAnalysis by remember { mutableStateOf<BackupAnalysis?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoreResult by remember { mutableStateOf<RestoreResult?>(null) }
    var backupError by remember { mutableStateOf<String?>(null) }
    var showGuardianRewardOptIn by remember { mutableStateOf(false) }
    var isLoadingGuardianReward by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(ExpenseReminderScheduler.areAppNotificationsAllowed(context))
    }
    var canExactAlarm by remember {
        mutableStateOf(ExpenseReminderScheduler.canScheduleExactAlarms(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ExpenseReminderScheduler.areAppNotificationsAllowed(context)
                canExactAlarm = ExpenseReminderScheduler.canScheduleExactAlarms(context)
                viewModel.refreshNotificationToggles()
                ExpenseReminderScheduler.syncSchedule(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val openNotificationSettings: () -> Unit = {
        val appSettingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        try {
            context.startActivity(appSettingsIntent)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            } catch (_: Exception) {}
        }
    }

    val openExactAlarmSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val exactIntent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            )
            try {
                context.startActivity(exactIntent)
            } catch (_: Exception) {
                try {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                } catch (_: Exception) {}
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted && ExpenseReminderScheduler.areAppNotificationsAllowed(context)
        canExactAlarm = ExpenseReminderScheduler.canScheduleExactAlarms(context)
        viewModel.toggleNotifications(granted)
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context as? android.app.Activity
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
            if (!shouldShowRationale) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (isBengali) "বিজ্ঞপ্তি চালু করতে সিস্টেম সেটিংস থেকে অনুমতি দিন"
                        else "Enable notifications in System Settings to receive reminders"
                    )
                }
            }
        }
    }

    val requestOrOpenNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ExpenseReminderScheduler.hasPostNotificationsPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!ExpenseReminderScheduler.areAppNotificationsAllowed(context)) {
            openNotificationSettings()
        }
    }

    val restoreFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingRestoreUri = uri
            scope.launch {
                isAnalyzingBackup = true
                backupAnalysis = null
                restoreResult = null
                try {
                    val analysis = DataBackupService.analyzeBackup(context, uri)
                    if (analysis.isValid) {
                        backupAnalysis = analysis
                    } else {
                        backupError = analysis.errorReason ?: (if (isBengali) "অবৈধ ব্যাকআপ ফাইল" else "Invalid backup file")
                    }
                } catch (e: Exception) {
                    backupError = e.message ?: (if (isBengali) "ফাইল বিশ্লেষণে ত্রুটি" else "Error analyzing backup file")
                } finally {
                    isAnalyzingBackup = false
                }
            }
        }
    }

    fun performBackup() {
        scope.launch {
            isCreatingBackup = true
            backupError = null
            try {
                val db = AmarHishabDatabase.getInstance(context)
                val ws = com.ajyra.amarhishab.data.local.EncryptedSessionManager.getInstance(context).getSavedWorkspace().id.lowercase()
                val zipFile = DataBackupService.createBackup(
                    context = context,
                    dao = db.transactionDao(),
                    goalDao = db.savingsGoalDao(),
                    periodDao = db.accountingPeriodDao(),
                    accountDao = db.financialAccountDao(),
                    debtDao = db.debtDao()
                )
                DataBackupService.shareBackupFile(context, zipFile, isBengali)
                AnalyticsManager.logEvent(
                    AnalyticsManager.EVENT_BACKUP_CREATED,
                    mapOf(AnalyticsManager.PARAM_WORKSPACE to ws)
                )
                snackbarHostState.showSnackbar(
                    if (isBengali) "ব্যাকআপ ফাইল সফলভাবে তৈরি হয়েছে" else "Backup .ZIP created successfully"
                )
            } catch (e: Exception) {
                backupError = e.message ?: (if (isBengali) "ব্যাকআপ তৈরিতে ত্রুটি" else "Error creating backup")
            } finally {
                isCreatingBackup = false
            }
        }
    }

    fun performRestore(uri: Uri) {
        scope.launch {
            isRestoringBackup = true
            backupError = null
            try {
                val db = AmarHishabDatabase.getInstance(context)
                val ws = com.ajyra.amarhishab.data.local.EncryptedSessionManager.getInstance(context).getSavedWorkspace().id.lowercase()
                val result = DataBackupService.restoreBackup(
                    context = context,
                    uri = uri,
                    dao = db.transactionDao(),
                    goalDao = db.savingsGoalDao(),
                    database = db,
                    periodDao = db.accountingPeriodDao(),
                    accountDao = db.financialAccountDao(),
                    debtDao = db.debtDao()
                )
                backupAnalysis = null
                pendingRestoreUri = null
                restoreResult = result
                if (result.success) {
                    AnalyticsManager.logEvent(
                        AnalyticsManager.EVENT_RESTORE_COMPLETED,
                        mapOf(AnalyticsManager.PARAM_WORKSPACE to ws)
                    )
                    onDataRestored()
                }
            } catch (e: Exception) {
                backupError = e.message ?: (if (isBengali) "রিস্টোর প্রক্রিয়ায় ত্রুটি" else "Error during restore")
            } finally {
                isRestoringBackup = false
            }
        }
    }

    val infinite3DTransition = rememberInfiniteTransition(label = "3d_spin")
    val rotX by infinite3DTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rx"
    )
    val rotY by infinite3DTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ry"
    )
    val pulseScale by infinite3DTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    var isOpeningTelegram by remember { mutableStateOf(false) }
    val telegramScaleTransition = rememberInfiniteTransition(label = "tg_scale")
    val tgScale by telegramScaleTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tg_scale_val"
    )

    LaunchedEffect(isOpeningTelegram) {
        if (isOpeningTelegram) {
            kotlinx.coroutines.delay(650L)
            isOpeningTelegram = false
            val telegramUrl = "https://t.me/amarhishab"
            try {
                // Try open directly in Telegram app
                val tgIntent = Intent(Intent.ACTION_VIEW, Uri.parse(telegramUrl)).apply {
                    setPackage("org.telegram.messenger")
                }
                context.startActivity(tgIntent)
            } catch (e: Exception) {
                try {
                    // Try open in browser / chooser
                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(telegramUrl))
                    context.startActivity(browserIntent)
                } catch (e2: Exception) {
                    // Safe fallback
                }
            }
        }
    }

    LaunchedEffect(isChecking3DUpdate) {
        if (isChecking3DUpdate) {
            kotlinx.coroutines.delay(4000L)
            isChecking3DUpdate = false
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://amar-hisab.onrender.com/app/"))
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    if (isChecking3DUpdate) {
        AlertDialog(
            onDismissRequest = { isChecking3DUpdate = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            confirmButton = {},
            title = {
                Text(
                    text = if (isBengali) "আপডেট সার্ভার অনুসন্ধান..." else "Checking for Updates...",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                rotationX = rotX
                                rotationY = rotY
                                scaleX = pulseScale
                                scaleY = pulseScale
                                cameraDistance = 14f * density
                            }
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(FintechPrimary, EmeraldPrimary, Color(0xFF0F172A))
                                ),
                                shape = RoundedCornerShape(AmarRadius.lg)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AmarSpacing.md))
                    Text(
                        text = if (isBengali) "সার্ভারের সাথে সংযোগ স্থাপন করা হচ্ছে..." else "Connecting to live update server...",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "amar-hisab.onrender.com/app",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    // Theme selector dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "থিম নির্বাচন করুন" else "Choose Theme",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column {
                    listOf(
                        Triple("system", if (isBengali) "সিস্টেম ডিফল্ট" else "System Default", Icons.Default.Brightness4),
                        Triple("light", if (isBengali) "লাইট থিম" else "Light Mode", Icons.Default.LightMode),
                        Triple("dark", if (isBengali) "ডার্ক থিম" else "Dark Mode", Icons.Default.DarkMode)
                    ).forEach { (mode, label, icon) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AmarRadius.md))
                                .clickable {
                                    viewModel.setTheme(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    viewModel.setTheme(mode)
                                    showThemeDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = colors.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(imageVector = icon, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Release Notes dialog
    if (showReleaseNotesDialog) {
        val notes = ReleaseNotesRepository.releaseNotes
        AlertDialog(
            onDismissRequest = { showReleaseNotesDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "রিলিজ নোটস" else "Release Notes",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    for (note in notes) {
                        Text(
                            text = "v${note.versionName} (${note.releaseDate})",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val feats = if (isBengali) note.featuresBn else note.featuresEn
                        for (feat in feats) {
                            Text(
                                text = "• $feat",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReleaseNotesDialog = false }) {
                    Text(if (isBengali) "ঠিক আছে" else "Close", color = colors.primary)
                }
            }
        )
    }

    // Help & Support dialog
    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "সহায়তা ও তথ্য" else "Help & Support",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isBengali)
                            "আমার হিসাব একটি সম্পূর্ণ অফলাইন-সক্ষম, ব্যক্তিগত আর্থিক হিসাব ব্যবস্থাপনা অ্যাপ্লিকেশন।"
                        else
                            "Amar Hishab is a complete offline-first personal finance tracking application.",
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Developer: AJ SRABON\nEmail: ashrafuzzamansrabon@gmail.com\nGitHub: github.com/${GitHubUpdateRepository.GITHUB_OWNER}/${GitHubUpdateRepository.GITHUB_REPO}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text(if (isBengali) "ঠিক আছে" else "Close", color = colors.primary)
                }
            }
        )
    }

    if (showDonationDialog) {
        val donationNumber = "01327206804"
        AlertDialog(
            onDismissRequest = { showDonationDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "অনুদান" else "Donation",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Option 1: Donate in bKash
                    Surface(
                        onClick = {
                            showDonationDialog = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Donation Number", donationNumber))

                            val pm = context.packageManager
                            val packages = listOf("com.bKash.customerapp", "com.bkash.customerapp")
                            var launched = false
                            for (pkg in packages) {
                                val intent = pm.getLaunchIntentForPackage(pkg)
                                if (intent != null) {
                                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    try {
                                        context.startActivity(intent)
                                        launched = true
                                        break
                                    } catch (_: Exception) {}
                                }
                            }

                            scope.launch {
                                if (launched) {
                                    snackbarHostState.showSnackbar(
                                        if (isBengali) "বিকাশ নম্বর কপি হয়েছে" else "bKash number copied"
                                    )
                                } else {
                                    snackbarHostState.showSnackbar(
                                        if (isBengali) "বিকাশ অ্যাপ ইনস্টল করা নেই। নম্বর $donationNumber কপি করা হয়েছে।" else "bKash is not installed. Number $donationNumber copied."
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFE2136E).copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color(0xFFE2136E).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBengali) "বিকাশে অনুদান পাঠান" else "Donate in bKash",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = Color(0xFFE2136E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Option 2: Donate in Nagad
                    Surface(
                        onClick = {
                            showDonationDialog = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Donation Number", donationNumber))

                            val pm = context.packageManager
                            val packages = listOf("com.konasl.nagad", "com.konasl.nagad.customer")
                            var launched = false
                            for (pkg in packages) {
                                val intent = pm.getLaunchIntentForPackage(pkg)
                                if (intent != null) {
                                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    try {
                                        context.startActivity(intent)
                                        launched = true
                                        break
                                    } catch (_: Exception) {}
                                }
                            }

                            scope.launch {
                                if (launched) {
                                    snackbarHostState.showSnackbar(
                                        if (isBengali) "নগদ নম্বর কপি হয়েছে" else "Nagad number copied"
                                    )
                                } else {
                                    snackbarHostState.showSnackbar(
                                        if (isBengali) "নগদ অ্যাপ ইনস্টল করা নেই। নম্বর $donationNumber কপি করা হয়েছে।" else "Nagad is not installed. Number $donationNumber copied."
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF7941D).copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color(0xFFF7941D).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBengali) "নগদে অনুদান পাঠান" else "Donate in Nagad",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = Color(0xFFF7941D),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDonationDialog = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Update Result Dialog
    when (val state = updateCheckState) {
        is UpdateCheckState.Checking -> {
            AlertDialog(
                onDismissRequest = { /* Loading state */ },
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                confirmButton = {},
                text = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.width(AmarSpacing.md))
                        Text(
                            text = if (isBengali) "আপডেট চেক করা হচ্ছে..." else "Checking for updates...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }
            )
        }
        is UpdateCheckState.UpdateAvailable -> {
            val info = state.info
            AlertDialog(
                onDismissRequest = { viewModel.dismissUpdateDialog() },
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                title = {
                    Text(
                        text = if (isBengali) "নতুন আপডেট উপলব্ধ" else "New update available",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Amar Hishab v${info.latestVersion}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceSubtle),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none),
                            shape = RoundedCornerShape(AmarRadius.md)
                        ) {
                            Column(modifier = Modifier.padding(AmarSpacing.sm)) {
                                Text(
                                    text = if (isBengali) "পরিবর্তনসমূহ:" else "What's new:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = info.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.dismissUpdateDialog()
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                // Fallback
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                        shape = RoundedCornerShape(AmarRadius.md)
                    ) {
                        Text(if (isBengali) "এখনই আপডেট করুন" else "Update Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text(if (isBengali) "এখন নয়" else "Not Now", color = colors.textSecondary)
                    }
                }
            )
        }
        is UpdateCheckState.UpToDate -> {
            AlertDialog(
                onDismissRequest = { viewModel.dismissUpdateDialog() },
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                title = {
                    Text(
                        text = if (isBengali) "অ্যাপ আপ-টু-ডেট" else "You're up to date",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = if (isBengali)
                            "আপনি আমার হিসাব এর সর্বশেষ সংস্করণ ব্যবহার করছেন।"
                        else
                            "You're using the latest version of Amar Hishab.",
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text(if (isBengali) "ঠিক আছে" else "OK", color = colors.primary)
                    }
                }
            )
        }
        is UpdateCheckState.Error -> {
            AlertDialog(
                onDismissRequest = { viewModel.dismissUpdateDialog() },
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                title = {
                    Text(
                        text = if (isBengali) "আপডেট চেক করা সম্ভব হয়নি" else "Couldn't check for updates",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = if (isBengali) state.messageBn else state.messageEn,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text(if (isBengali) "ঠিক আছে" else "OK", color = colors.primary)
                    }
                }
            )
        }
        else -> {}
    }

    if (isOpeningTelegram) {
        AlertDialog(
            onDismissRequest = { isOpeningTelegram = false },
            confirmButton = {},
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                scaleX = tgScale
                                scaleY = tgScale
                            }
                            .clip(CircleShape)
                            .background(Color(0xFF229ED9).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_telegram),
                            contentDescription = "Telegram",
                            tint = Color.Unspecified,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AmarSpacing.md))
                    Text(
                        text = if (isBengali) "টেলিগ্রাম কমিউনিটিতে যুক্ত হচ্ছে..." else "Opening Telegram Community...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "t.me/amarhishab",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF229ED9),
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(AmarSpacing.md))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFF229ED9),
                        trackColor = colors.surfaceSubtle
                    )
                }
            }
        )
    }

    // Backup & Restore Dialogs
    if (isCreatingBackup) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            confirmButton = {},
            title = {
                Text(
                    text = if (isBengali) "ব্যাকআপ ফাইল তৈরি হচ্ছে..." else "Creating Backup .ZIP...",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AmarSpacing.md),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    CircularProgressIndicator(color = colors.primary, strokeWidth = 3.dp)
                    Text(
                        text = if (isBengali) "অনুগ্রহ করে অপেক্ষা করুন, সমস্ত হিসাব সুরক্ষিত জিপ ফাইলে সাজানো হচ্ছে" else "Please wait while your data is safely packaged into a .ZIP archive",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        )
    }

    if (isAnalyzingBackup || isRestoringBackup) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            confirmButton = {},
            title = {
                Text(
                    text = if (isBengali) "ব্যাকআপ প্রক্রিয়াধীন..." else "Processing Backup...",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AmarSpacing.md),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    CircularProgressIndicator(color = colors.primary, strokeWidth = 3.dp)
                    Text(
                        text = if (isBengali) "ব্যাকআপ ফাইলটি যাচাই ও প্রস্তুত করা হচ্ছে..." else "Validating and restoring backup data...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        )
    }

    backupAnalysis?.let { analysis ->
        AlertDialog(
            onDismissRequest = {
                backupAnalysis = null
                pendingRestoreUri = null
            },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            icon = {
                Icon(
                    imageVector = Icons.Default.FolderZip,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = if (isBengali) "ব্যাকআপ ডেটা পুনরুদ্ধার" else "Restore Backup Archive",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AmarSpacing.sm)) {
                    Text(
                        text = if (isBengali) "নির্বাচিত ব্যাকআপ ফাইলের বিবরণ:" else "Backup file summary:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(AmarRadius.md),
                        color = colors.surfaceSubtle,
                        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(AmarSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBengali) "ব্যাকআপের তারিখ:" else "Backup Date:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = analysis.backupDate,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBengali) "মোট লেনদেন:" else "Total Transactions:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${analysis.transactionCount} (${if (isBengali) "ব্যক্তিগত: ${analysis.personalTransactionCount}, ব্যবসায়িক: ${analysis.businessTransactionCount}" else "Personal: ${analysis.personalTransactionCount}, Business: ${analysis.businessTransactionCount}"})",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBengali) "কাস্টম খাত:" else "Custom Categories:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${analysis.categoryCount}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBengali) "সঞ্চয় লক্ষ্য (Goals):" else "Savings Goals:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${analysis.goalCount}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End
                                )
                            }
                            if (analysis.accountCount > 0 || analysis.debtCount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "অ্যাকাউন্ট ও ধার রেকর্ড:" else "Accounts & Debts:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBengali) "${analysis.accountCount} অ্যাকাউন্ট, ${analysis.debtCount} ধার"
                                        else "${analysis.accountCount} accounts, ${analysis.debtCount} debts",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            if (analysis.hasProfileData) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "প্রোফাইল ও ছবি:" else "Profile & Photo:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (analysis.hasProfilePhoto) "${analysis.profileName} (ছবি সহ)" else analysis.profileName.ifBlank { "সংযুক্ত" },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (analysis.hasSettings || analysis.hasSmartSpending) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "অ্যাপ সেটিংস ও লিমিট:" else "Settings & Planner Limits:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBengali) "অন্তর্ভুক্ত" else "Included",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.positive,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = if (isBengali)
                            "রিস্টোর প্রক্রিয়ায় পূর্ববর্তী কোনো হিসাব মুছে যাবে না। নতুন রেকর্ডগুলো বিদ্যমান তথ্যের সাথে নিরাপদে যুক্ত করা হবে।"
                        else
                            "Existing data will not be erased. Compatible records will be merged safely without duplicates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isRestoringBackup) return@Button
                        val uri = pendingRestoreUri
                        backupAnalysis = null
                        pendingRestoreUri = null
                        if (uri != null) {
                            isRestoringBackup = true
                            performRestore(uri)
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_restore_now_button")
                ) {
                    Text(if (isBengali) "রিস্টোর করুন" else "Restore Now", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    backupAnalysis = null
                    pendingRestoreUri = null
                }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    restoreResult?.let { result ->
        AlertDialog(
            onDismissRequest = { restoreResult = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            icon = {
                Icon(
                    imageVector = if (result.success) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (result.success) colors.positive else colors.negative,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = if (result.success) {
                        if (isBengali) "রিস্টোর সফলভাবে সম্পন্ন হয়েছে" else "Restore Successful"
                    } else {
                        if (isBengali) "রিস্টোর ব্যর্থ হয়েছে" else "Restore Failed"
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                if (result.success) {
                    Column(verticalArrangement = Arrangement.spacedBy(AmarSpacing.xs)) {
                        Text(
                            text = if (isBengali)
                                "আপনার ব্যাকআপ ফাইল থেকে নিম্নোক্ত তথ্য সফলভাবে যুক্ত ও হালনাগাদ করা হয়েছে:"
                            else
                                "The following records have been safely restored and merged into your application:",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.md),
                            color = colors.surfaceSubtle,
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AmarSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "পুনরুদ্ধারকৃত লেনদেন:" else "Transactions Restored:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${result.transactionsRestored} (${if (isBengali) "ব্যক্তিগত: ${result.personalTransactionsRestored}, ব্যবসায়িক: ${result.businessTransactionsRestored}" else "Personal: ${result.personalTransactionsRestored}, Business: ${result.businessTransactionsRestored}"})",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "কাস্টম খাত:" else "Categories Restored:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${result.categoriesRestored}",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isBengali) "সঞ্চয় লক্ষ্য:" else "Savings Goals Restored:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${result.goalsRestored}",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End
                                    )
                                }
                                if (result.accountsRestored > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isBengali) "অ্যাকাউন্ট পুনরুদ্ধার:" else "Accounts Restored:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${result.accountsRestored}",
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                                if (result.debtsRestored > 0 || result.repaymentsRestored > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isBengali) "ধার ও পরিশোধ:" else "Debts & Repayments:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${result.debtsRestored} (${result.repaymentsRestored})",
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                                if (result.profileRestored) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isBengali) "প্রোফাইল ও ছবি:" else "Profile & Photo:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isBengali) "পুনরুদ্ধারকৃত" else "Restored",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positive,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                                if (result.settingsRestored) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isBengali) "ব্যবহারকারী সেটিংস:" else "User Settings:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isBengali) "হালনাগাদকৃত" else "Restored",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positive,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                                if (result.smartSpendingRestored) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isBengali) "স্মার্ট স্পেন্ডিং সীমা:" else "Smart Spending Limits:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isBengali) "হালনাগাদকৃত" else "Restored",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positive,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = result.errorMessage
                            ?: (if (isBengali) "অপ্রত্যাশিত কোনো ত্রুটি ঘটেছে" else "An unexpected error occurred during restore."),
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wasSuccess = result.success
                        restoreResult = null
                        if (wasSuccess && AdMobRewardedManager.canOfferOptIn(context, RewardedPlacement.BACKUP_RESTORE)) {
                            showGuardianRewardOptIn = true
                        }
                    },
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White)
                ) {
                    Text(if (isBengali) "ঠিক আছে" else "Done", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Optional, strictly opt-in non-monetary Rewarded Ad AFTER backup restore has already completed.
    if (showGuardianRewardOptIn) {
        RewardedOptInDialog(
            placement = RewardedPlacement.BACKUP_RESTORE,
            isBengali = isBengali,
            isLoading = isLoadingGuardianReward,
            onWatchAd = {
                val activity = AdMobRewardedManager.findActivity(context)
                if (activity == null) {
                    showGuardianRewardOptIn = false
                    return@RewardedOptInDialog
                }
                isLoadingGuardianReward = true
                AdMobRewardedManager.loadAndShowOptIn(
                    activity = activity,
                    placement = RewardedPlacement.BACKUP_RESTORE
                ) { rewardResult ->
                    isLoadingGuardianReward = false
                    showGuardianRewardOptIn = false
                    scope.launch {
                        when (rewardResult) {
                            is RewardedShowResult.RewardEarned -> snackbarHostState.showSnackbar(
                                if (isBengali) {
                                    "ডেটা গার্ডিয়ান ব্যাজ অর্জিত! (মোট পয়েন্ট: ${rewardResult.totalBadgePoints})"
                                } else {
                                    "Data Guardian Badge earned! (Total points: ${rewardResult.totalBadgePoints})"
                                }
                            )
                            is RewardedShowResult.DismissedWithoutReward -> snackbarHostState.showSnackbar(
                                if (isBengali) "বিজ্ঞাপন সম্পূর্ণ হয়নি — ব্যাজ যোগ করা হয়নি।" else "Ad closed before completion — badge not awarded."
                            )
                            is RewardedShowResult.Unavailable -> snackbarHostState.showSnackbar(
                                if (isBengali) "এই মুহূর্তে কোনো বিজ্ঞাপন উপলব্ধ নেই।" else "No rewarded ad available right now."
                            )
                        }
                    }
                }
            },
            onSkip = {
                showGuardianRewardOptIn = false
            }
        )
    }

    backupError?.let { err ->
        AlertDialog(
            onDismissRequest = { backupError = null },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            icon = {
                Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = null,
                    tint = colors.negative,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = if (isBengali) "ত্রুটি" else "Error",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(text = err, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            },
            confirmButton = {
                TextButton(onClick = { backupError = null }) {
                    Text(if (isBengali) "ঠিক আছে" else "OK", color = colors.primary)
                }
            }
        )
    }

    Scaffold(
        containerColor = colors.surfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(colors.surfaceCard)) {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isBengali) "সেটিংস" else "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBengali) "পেছনে যান" else "Back",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )
                HorizontalDivider(
                    thickness = AmarBorderWidth.hairline,
                    color = colors.borderSubtle
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_screen_scroll"),
            contentPadding = PaddingValues(horizontal = AmarSpacing.md, vertical = AmarSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AmarSpacing.md)
        ) {
            // Appearance Section
            item {
                SettingsSectionHeader(if (isBengali) "অ্যাপের রূপ (Appearance)" else "Appearance")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = when (themeMode) {
                                "dark" -> Icons.Default.DarkMode
                                "light" -> Icons.Default.LightMode
                                else -> Icons.Default.DarkMode
                            },
                            title = if (isBengali) "থিম" else "Theme",
                            subtitle = when (themeMode) {
                                "dark" -> if (isBengali) "ডার্ক মোড" else "Dark Mode"
                                "light" -> if (isBengali) "লাইট মোড" else "Light Mode"
                                else -> if (isBengali) "সিস্টেম ডিফল্ট" else "System Default"
                            },
                            onClick = { showThemeDialog = true }
                        )
                    }
                }
            }

            // Language Section
            item {
                SettingsSectionHeader(if (isBengali) "ভাষা (Language)" else "Language")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    SettingsOptionRow(
                        icon = Icons.Default.Language,
                        title = if (isBengali) "অ্যাপের ভাষা" else "App Language",
                        subtitle = if (isBengali) "বর্তমান ভাষা: বাংলা" else "Current: English",
                        trailingContent = {
                            Button(
                                onClick = { viewModel.setLanguage(if (isBengali) "en" else "bn") },
                                shape = RoundedCornerShape(AmarRadius.md),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color.White),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("settings_language_button")
                            ) {
                                Text(
                                    text = if (isBengali) "English" else "বাংলা",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    )
                }
            }

            // Notifications Section
            item {
                SettingsSectionHeader(if (isBengali) "বিজ্ঞপ্তি ও রিমাইন্ডার" else "Notifications & Reminders")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.NotificationsActive,
                            title = if (isBengali) "সব বিজ্ঞপ্তি" else "Push Notifications",
                            subtitle = when {
                                !notificationsEnabled ->
                                    if (isBengali) "সিস্টেম ও রিমাইন্ডার বিজ্ঞপ্তি বন্ধ আছে" else "System and reminder alerts turned off"
                                !hasNotifPermission ->
                                    if (isBengali) "বিজ্ঞপ্তির সিস্টেম অনুমতি প্রয়োজন" else "System notification permission required"
                                else ->
                                    if (isBengali) "সিস্টেম ও অ্যাপ বিজ্ঞপ্তি চালু আছে" else "Allow in-app and system alerts"
                            },
                            trailingContent = {
                                AmarSwitch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = { enable ->
                                        if (enable &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !ExpenseReminderScheduler.hasPostNotificationsPermission(context)
                                        ) {
                                            viewModel.toggleNotifications(true)
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.toggleNotifications(enable)
                                        }
                                    },
                                    modifier = Modifier.testTag("switch_push_notifications")
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        val reminderSubtitle = when {
                            !notificationsEnabled || !dailyReminder ->
                                if (isBengali) "রিমাইন্ডার বন্ধ আছে" else "Reminder disabled"
                            !hasNotifPermission ->
                                if (isBengali) "রাত ৯টা — বিজ্ঞপ্তির অনুমতি প্রয়োজন" else "9:00 PM — Notification permission required"
                            canExactAlarm ->
                                if (isBengali) "প্রতিদিন রাত ৯টায় নির্ধারিত" else "Scheduled daily at 9:00 PM"
                            else ->
                                if (isBengali) "রাত ৯টার দিকে নির্ধারিত (সঠিক সময় অনুমতি নেই)" else "Scheduled around 9:00 PM (inexact mode)"
                        }
                        SettingsOptionRow(
                            icon = Icons.Default.Alarm,
                            title = if (isBengali) "দৈনিক খরচ এন্ট্রি রিমাইন্ডার" else "Daily Expense Reminder",
                            subtitle = reminderSubtitle,
                            trailingContent = {
                                AmarSwitch(
                                    checked = dailyReminder,
                                    onCheckedChange = { enable ->
                                        viewModel.toggleExpenseReminders(enable)
                                        if (enable &&
                                            notificationsEnabled &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !ExpenseReminderScheduler.hasPostNotificationsPermission(context)
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    modifier = Modifier.testTag("switch_daily_expense_reminder")
                                )
                            }
                        )
                        if (notificationsEnabled && dailyReminder && !hasNotifPermission) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AmarSpacing.md, vertical = AmarSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmarInfoBanner(
                                    title = if (isBengali) "বিজ্ঞপ্তি অনুমতি অনুপস্থিত" else "Notification permission disabled",
                                    message = if (isBengali)
                                        "প্রতিদিন রাত ৯টার রিমাইন্ডার পেতে বিজ্ঞপ্তির অনুমতি দিন।"
                                    else
                                        "Allow notifications so your 9:00 PM expense reminder can be displayed.",
                                    icon = Icons.Default.Warning,
                                    accentColor = colors.warning
                                )
                                OutlinedButton(
                                    onClick = requestOrOpenNotificationPermission,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_grant_notification_permission")
                                ) {
                                    Text(
                                        text = if (isBengali) "বিজ্ঞপ্তির অনুমতি দিন" else "Allow Notifications",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else if (notificationsEnabled && dailyReminder && !canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AmarSpacing.md, vertical = AmarSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmarInfoBanner(
                                    title = if (isBengali) "সঠিক সময়ে অ্যালার্ম অনুমতি বন্ধ" else "Exact alarm permission off",
                                    message = if (isBengali)
                                        "ঠিক রাত ৯:০০ টায় রিমাইন্ডার পেতে 'Alarms & reminders' অনুমতি দিন।"
                                    else
                                        "Grant 'Alarms & reminders' permission for exact 9:00 PM delivery.",
                                    icon = Icons.Default.Alarm,
                                    accentColor = colors.primary
                                )
                                OutlinedButton(
                                    onClick = openExactAlarmSettings,
                                    shape = RoundedCornerShape(AmarRadius.md),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_allow_exact_alarm")
                                ) {
                                    Text(
                                        text = if (isBengali) "সঠিক সময়ের অনুমতি দিন" else "Allow Exact Time",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.Assessment,
                            title = if (isBengali) "মাসিক সারসংক্ষেপ রিপোর্ট" else "Monthly Summary Report",
                            subtitle = if (isBengali) "মাসের শুরুতে আগের মাসের হিসাব" else "Monthly financial recap",
                            trailingContent = {
                                AmarSwitch(
                                    checked = monthlyRecap,
                                    onCheckedChange = { viewModel.toggleMonthlySummary(it) }
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        Box(modifier = Modifier.testTag("settings_notification_center_row")) {
                            SettingsOptionRow(
                                icon = Icons.Default.Tune,
                                title = if (isBengali) "বিজ্ঞপ্তি ও অটোমেশন সেন্টার" else "Notification & Automation Center",
                                subtitle = if (isBengali) "বাজেট, ধার, সঞ্চয় ও নীরব সময় নিয়ন্ত্রণ" else "Quiet hours, budget, debt & goal rules",
                                onClick = onNavigateToNotificationCenter,
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textTertiary
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Security & Privacy Section
            item {
                SettingsSectionHeader(if (isBengali) "নিরাপত্তা ও গোপনীয়তা" else "Security & Privacy")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    val isPrivacyOptionsRequired by AdMobConsentManager.isPrivacyOptionsRequiredFlow.collectAsState()
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.Fingerprint,
                            title = if (isBengali) "বায়োমেট্রিক অ্যাপ লক" else "Biometric App Lock",
                            subtitle = if (isBengali) "অ্যাপ খোলার সময় ফিঙ্গারপ্রিন্ট বা ডিভাইস লক চাইবে" else "Require fingerprint or PIN to open app",
                            trailingContent = {
                                AmarSwitch(
                                    checked = biometricLock,
                                    onCheckedChange = { enable ->
                                        if (enable) {
                                            if (BiometricHelper.isBiometricAvailable(context)) {
                                                val activity = context as? FragmentActivity
                                                if (activity != null) {
                                                    BiometricHelper.showBiometricPrompt(
                                                        activity = activity,
                                                        title = if (isBengali) "বায়োমেট্রিক লক নিশ্চিতকরণ" else "Confirm Biometric Lock",
                                                        subtitle = if (isBengali) "অ্যাপ সুরক্ষায় বায়োমেট্রিক সক্রিয় করতে প্রমাণীকরণ করুন" else "Authenticate to enable local app privacy lock",
                                                        onSuccess = {
                                                            viewModel.toggleAppLock(true)
                                                        },
                                                        onError = {}
                                                    )
                                                } else {
                                                    viewModel.toggleAppLock(true)
                                                }
                                            } else {
                                                viewModel.toggleAppLock(true)
                                            }
                                        } else {
                                            viewModel.toggleAppLock(false)
                                        }
                                    }
                                )
                            }
                        )
                        if (isPrivacyOptionsRequired) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = AmarSpacing.md),
                                thickness = AmarBorderWidth.hairline,
                                color = colors.borderSubtle
                            )
                            SettingsOptionRow(
                                icon = Icons.Default.PrivacyTip,
                                title = if (isBengali) "বিজ্ঞাপন গোপনীয়তা সেটিংস" else "Ad Privacy Options",
                                subtitle = if (isBengali) "আপনার বিজ্ঞাপন সম্মতি ও গোপনীয়তা পছন্দ পরিবর্তন করুন" else "Manage your ad consent and privacy choices",
                                onClick = {
                                    val activity = context as? Activity
                                    if (activity != null) {
                                        AdMobConsentManager.showPrivacyOptionsForm(activity) { errorMessage ->
                                            if (AdMobConsentManager.canRequestAds()) {
                                                AdMobAdsManager.initializeIfAllowed(activity)
                                            }
                                            if (errorMessage != null) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (isBengali) "গোপনীয়তা ফর্ম খোলা যায়নি" else "Unable to open privacy options"
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Dedicated Data Backup & Restore Section
            item {
                SettingsSectionHeader(if (isBengali) "ডেটা ব্যাকআপ ও রিস্টোর" else "Data Backup & Restore")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.FolderZip,
                            iconTint = colors.positive,
                            title = if (isBengali) "ব্যাকআপ (.ZIP)" else "Backup",
                            subtitle = if (isBengali) "ব্যক্তিগত ও বাণিজ্যিক সব লেনদেন, প্রোফাইল ও সেটিংস ZIP ফাইলে সংরক্ষণ করুন" else "Create a complete .ZIP backup of user data, profile, and settings",
                            onClick = { performBackup() }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.SettingsBackupRestore,
                            iconTint = colors.primary,
                            title = if (isBengali) "রিস্টোর (.ZIP)" else "Restore",
                            subtitle = if (isBengali) "পূর্ববর্তী ZIP ব্যাকআপ ফাইল থেকে ডেটা, প্রোফাইল ও সেটিংস পুনরুদ্ধার করুন" else "Restore data, profile, and preferences safely from an Amar Hishab .ZIP backup",
                            onClick = {
                                restoreFilePickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                            }
                        )
                    }
                }
            }

            // Statements & Data Management Section
            item {
                SettingsSectionHeader(if (isBengali) "স্টেটমেন্ট ও অন্যান্য" else "Statements & Management")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.PictureAsPdf,
                            title = if (isBengali) "স্টেটমেন্ট ডাউনলোড (PDF / CSV)" else "Download Statement (PDF / CSV)",
                            subtitle = if (isBengali) "ফিল্টার ও তারিখ অনুসারে হিসাব এক্সপোর্ট করুন" else "Export statements with custom filters",
                            onClick = onNavigateToStatement
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.FileUpload,
                            title = if (isBengali) "ডেটা ইমপোর্ট (CSV / ZIP)" else "Import Transactions (CSV / ZIP)",
                            subtitle = if (isBengali) "বাইরের ফাইল থেকে হিসাব যোগ করুন" else "Import data with preview & duplicate protection",
                            onClick = onNavigateToImportData
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.Category,
                            title = if (isBengali) "কাস্টম খাত পরিচালনা" else "Manage Custom Categories",
                            subtitle = if (isBengali) "নিজের তৈরি আয় ও ব্যয়ের খাত দেখুন ও পরিমার্জন করুন" else "Create, edit, and manage custom categories",
                            onClick = onNavigateToCustomCategories
                        )
                    }
                }
            }

            // App Updates Section
            item {
                SettingsSectionHeader(if (isBengali) "অ্যাপ আপডেট" else "App Updates")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.SystemUpdate,
                            title = if (isBengali) "আপডেট চেক করুন" else "Check for Updates",
                            subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            trailingContent = {
                                TextButton(
                                    onClick = {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://amarhish.netlify.app/"))
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    if (isBengali) "ওয়েবসাইট খোলার মতো কোনো ব্রাউজার পাওয়া যায়নি" else "No browser available to open updates website"
                                                )
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = if (isBengali) "চেক করুন" else "Check Now",
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            },
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://amarhish.netlify.app/"))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (isBengali) "ওয়েবসাইট খোলার মতো কোনো ব্রাউজার পাওয়া যায়নি" else "No browser available to open updates website"
                                        )
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.NewReleases,
                            title = if (isBengali) "রিলিজ নোটস" else "Release Notes",
                            subtitle = if (isBengali) "ভার্সন ${BuildConfig.VERSION_NAME} এর নতুন ফিচারসমূহ" else "See what is new in version ${BuildConfig.VERSION_NAME}",
                            onClick = { showReleaseNotesDialog = true }
                        )
                    }
                }
            }

            // About & Developer Section
            item {
                SettingsSectionHeader(if (isBengali) "ডেভেলপার ও সহায়তা" else "About & Developer")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column {
                        SettingsOptionRow(
                            icon = Icons.Default.Person,
                            title = if (isBengali) "ডেভেলপার" else "Developer",
                            subtitle = "AJ SRABON",
                            onClick = null
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.Email,
                            title = if (isBengali) "সাপোর্ট ইমেইল" else "Support Email",
                            subtitle = "ashrafuzzamansrabon@gmail.com",
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:ashrafuzzamansrabon@gmail.com")
                                        putExtra(Intent.EXTRA_SUBJECT, "Amar Hishab App Support")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    try {
                                        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("mailto:ashrafuzzamansrabon@gmail.com"))
                                        context.startActivity(fallback)
                                    } catch (e2: Exception) {
                                        // Ignore
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            painter = painterResource(id = R.drawable.ic_facebook),
                            iconTint = Color.Unspecified,
                            title = "Facebook Profile",
                            subtitle = "Connect with AJ SRABON on Facebook",
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("fb://facewebmodal/f?href=https://www.facebook.com/ashrafuzzaman.srabon")).apply {
                                        setPackage("com.facebook.katana")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.facebook.com/ashrafuzzaman.srabon"))
                                        context.startActivity(intent)
                                    } catch (e2: Exception) {
                                        // Fallback
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            painter = painterResource(id = R.drawable.ic_telegram),
                            iconTint = Color.Unspecified,
                            title = if (isBengali) "আমার হিসাব কমিউনিটি" else "Amar Hishab Community",
                            subtitle = if (isBengali) "সর্বশেষ আপডেট ও খবরের জন্য" else "For latest updates & news",
                            onClick = {
                                isOpeningTelegram = true
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = AmarSpacing.md),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )
                        SettingsOptionRow(
                            icon = Icons.Default.Favorite,
                            iconTint = colors.negative,
                            title = if (isBengali) "অনুদান ও সহায়তা (Donation)" else "Donation",
                            subtitle = if (isBengali) "বিকাশ ও নগদে অ্যাপের উন্নয়ন কাজে সহযোগিতা করুন" else "Support continuous app development via bKash or Nagad",
                            onClick = { showDonationDialog = true }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(AmarSpacing.md))
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    AmarSectionHeader(title = title)
}

@Composable
private fun SettingsOptionRow(
    icon: ImageVector? = null,
    painter: Painter? = null,
    iconTint: Color? = null,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = AmarTheme.colors
    val modifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AmarSpacing.md, vertical = 14.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AmarSpacing.md, vertical = 14.dp)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(AmarRadius.md))
                .background(colors.surfaceSubtle),
            contentAlignment = Alignment.Center
        ) {
            if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = iconTint ?: colors.primary,
                    modifier = Modifier.size(22.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = colors.textSecondary
            )
        }

        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(AmarSpacing.xs))
            trailingContent()
        }
    }
}

@Composable
private fun DonationNumberRow(
    provider: String,
    number: String,
    brandColor: Color,
    context: Context,
    isBengali: Boolean
) {
    val colors = AmarTheme.colors
    Surface(
        shape = RoundedCornerShape(AmarRadius.md),
        color = brandColor.copy(alpha = 0.08f),
        border = BorderStroke(AmarBorderWidth.hairline, brandColor.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AmarSpacing.sm, vertical = AmarSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(AmarRadius.sm),
                    color = brandColor,
                    modifier = Modifier.padding(end = AmarSpacing.xs)
                ) {
                    Text(
                        text = provider,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = number,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("$provider Number", number))
                    android.widget.Toast.makeText(
                        context,
                        if (isBengali) "$provider নম্বর কপি হয়েছে: $number" else "$provider number copied: $number",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy $provider number",
                    tint = brandColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

