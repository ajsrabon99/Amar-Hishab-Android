package com.ajyra.amarhishab.presentation.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.QuietHoursBehavior
import com.ajyra.amarhishab.notifications.BudgetAlertFrequency
import com.ajyra.amarhishab.notifications.DailyReminderFrequency
import com.ajyra.amarhishab.notifications.NotificationPermissionManager
import com.ajyra.amarhishab.notifications.OverdueDebtInterval
import com.ajyra.amarhishab.notifications.SavingsDeadlineMode
import com.ajyra.amarhishab.notifications.UnusualSpendingSensitivity
import com.ajyra.amarhishab.presentation.components.AmarSwitch
import com.ajyra.amarhishab.presentation.viewmodel.NotificationCenterViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarElevation
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TimePickerTarget {
    DAILY_REMINDER,
    QUIET_START,
    QUIET_END
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationCenterScreen(
    viewModel: NotificationCenterViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = AmarTheme.colors

    val prefs by viewModel.preferences.collectAsState()
    val permStatus by viewModel.permissionStatus.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    val lastBackupMs by viewModel.lastVerifiedBackupMillis.collectAsState()

    var expandedCategoryKey by remember { mutableStateOf<String?>("daily") }
    var activeTimePicker by remember { mutableStateOf<TimePickerTarget?>(null) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPostNotificationsPermissionResult(granted)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    activeTimePicker?.let { target ->
        val (initHour, initMin, dialogTitle) = when (target) {
            TimePickerTarget.DAILY_REMINDER -> Triple(
                prefs.dailyReminderHour,
                prefs.dailyReminderMinute,
                if (isBengali) "দৈনিক রিমাইন্ডারের সময়" else "Daily Reminder Time"
            )
            TimePickerTarget.QUIET_START -> Triple(
                prefs.quietHoursStartHour,
                prefs.quietHoursStartMinute,
                if (isBengali) "নীরব সময় শুরু" else "Quiet Hours Start"
            )
            TimePickerTarget.QUIET_END -> Triple(
                prefs.quietHoursEndHour,
                prefs.quietHoursEndMinute,
                if (isBengali) "নীরব সময় শেষ" else "Quiet Hours End"
            )
        }
        CompactTimePickerDialog(
            title = dialogTitle,
            initialHour = initHour,
            initialMinute = initMin,
            isBengali = isBengali,
            onDismiss = { activeTimePicker = null },
            onConfirm = { h, m ->
                when (target) {
                    TimePickerTarget.DAILY_REMINDER -> viewModel.setDailyReminderTime(h, m)
                    TimePickerTarget.QUIET_START -> viewModel.setQuietHoursStart(h, m)
                    TimePickerTarget.QUIET_END -> viewModel.setQuietHoursEnd(h, m)
                }
                activeTimePicker = null
            }
        )
    }

    Scaffold(
        containerColor = colors.surfaceCanvas,
        topBar = {
            Column(modifier = Modifier.background(colors.surfaceCard)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isBengali) "বিজ্ঞপ্তি ও অটোমেশন সেন্টার" else "Notification Center",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isBengali) "স্মার্ট রিমাইন্ডার, বাজেট ও নীরব সময়" else "Smart reminders, budgets & quiet hours",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = colors.textSecondary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("notification_center_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBengali) "পেছনে যান" else "Back",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
                )
                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(AmarSpacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(2.dp)) }

            // 1. Notification History Quick Link
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToHistory() }
                        .testTag("btn_open_notification_history"),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.primarySubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBengali) "বিজ্ঞপ্তির ইতিহাস দেখুন" else "Notification History",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (unreadCount > 0) {
                                    if (isBengali) "$unreadCount টি অপঠিত বিজ্ঞপ্তি রয়েছে" else "$unreadCount unread alert(s)"
                                } else {
                                    if (isBengali) "সব সাম্প্রতিক বিজ্ঞপ্তি ও ফিল্টার দেখুন" else "Browse all sent alerts by category"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        if (unreadCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(AmarRadius.pill),
                                color = colors.primary
                            ) {
                                Text(
                                    text = unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                }
            }

            // 2. Delivery Health & System Permissions
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (permStatus.canDisplaySystemNotifications) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (permStatus.canDisplaySystemNotifications) colors.positive else colors.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBengali) "ডেলিভারি স্বাস্থ্য ও অনুমতি" else "Delivery Health & Permissions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }

                        PermissionStatusRow(
                            label = if (isBengali) "বিজ্ঞপ্তি অনুমতি" else "Notifications Permission",
                            isHealthy = permStatus.canDisplaySystemNotifications,
                            healthyLabel = if (isBengali) "অনুমোদিত" else "Granted",
                            actionLabel = if (isBengali) "অনুমতি দিন" else "Allow",
                            testTag = "btn_nc_allow_notifications",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !permStatus.hasPostNotificationsPermission
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    NotificationPermissionManager.openAppNotificationSettings(context)
                                }
                            }
                        )

                        PermissionStatusRow(
                            label = if (isBengali) "সঠিক সময়ে অ্যালার্ম" else "Exact Alarm Delivery",
                            isHealthy = permStatus.canScheduleExactAlarms,
                            healthyLabel = if (isBengali) "চালু আছে" else "Exact",
                            actionLabel = if (isBengali) "ঠিক করুন" else "Enable",
                            testTag = "btn_nc_exact_alarm",
                            onAction = { NotificationPermissionManager.openExactAlarmSettings(context) }
                        )

                        PermissionStatusRow(
                            icon = Icons.Default.BatterySaver,
                            label = if (isBengali) "ব্যাটারি অপ্টিমাইজেশন" else "Background Reliability",
                            isHealthy = permStatus.isIgnoringBatteryOptimizations,
                            healthyLabel = if (isBengali) "বাধাহীন" else "Unrestricted",
                            actionLabel = if (isBengali) "ম্যানেজ" else "Manage",
                            testTag = "btn_nc_battery_opt",
                            onAction = { NotificationPermissionManager.openBatteryOptimizationSettings(context) }
                        )
                    }
                }
            }

            // 3. Global Notification & Privacy Controls
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (isBengali) "গ্লোবাল ও গোপনীয়তা নিয়ন্ত্রণ" else "Global & Privacy Controls",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        NotificationToggleRow(
                            icon = Icons.Default.NotificationsActive,
                            title = if (isBengali) "মাস্টার বিজ্ঞপ্তি" else "Master Notifications",
                            subtitle = if (isBengali) "সব অটোমেটেড অ্যালার্ট চালু বা বন্ধ করুন" else "Enable or pause all automated notifications",
                            checked = prefs.masterEnabled,
                            testTag = "switch_nc_master",
                            onCheckedChange = viewModel::setMasterEnabled
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )

                        NotificationToggleRow(
                            icon = Icons.Default.Lock,
                            title = if (isBengali) "লক স্ক্রিনে তথ্য গোপন রাখুন" else "Lock-Screen Privacy",
                            subtitle = if (isBengali) "লক স্ক্রিনে টাকার অঙ্ক ও বিবরণ লুকিয়ে রাখুন" else "Hide amounts and account details when screen is locked",
                            checked = prefs.lockScreenPrivacyEnabled,
                            testTag = "switch_nc_lockscreen_privacy",
                            onCheckedChange = viewModel::setLockScreenPrivacyEnabled
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            thickness = AmarBorderWidth.hairline,
                            color = colors.borderSubtle
                        )

                        NotificationToggleRow(
                            icon = Icons.Default.VolumeUp,
                            title = if (isBengali) "বিজ্ঞপ্তির শব্দ" else "Notification Sound",
                            subtitle = if (isBengali) "নতুন অ্যালার্টে শব্দ চালু রাখুন" else "Play alert tone for delivered notifications",
                            checked = prefs.soundEnabled,
                            testTag = "switch_nc_sound",
                            onCheckedChange = viewModel::setSoundEnabled
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isBengali) "বিজ্ঞপ্তির গুরুত্ব" else "Delivery Priority",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NotificationPriorityLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = prefs.priorityLevel == level,
                                    onClick = { viewModel.setPriorityLevel(level) },
                                    label = {
                                        Text(
                                            text = if (isBengali) level.labelBn else level.labelEn,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("chip_priority_${level.key}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primarySubtle,
                                        selectedLabelColor = colors.primary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 4. Quiet Hours Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AmarRadius.lg),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        NotificationToggleRow(
                            icon = Icons.Default.DoNotDisturbOn,
                            title = if (isBengali) "নীরব সময় (Quiet Hours)" else "Quiet Hours",
                            subtitle = if (isBengali)
                                "নির্দিষ্ট সময়ে শব্দহীন বিরতি বা সকালের জন্য স্থগিত রাখুন"
                            else
                                "Pause notifications during rest hours",
                            checked = prefs.quietHoursEnabled,
                            testTag = "switch_nc_quiet_hours",
                            onCheckedChange = viewModel::setQuietHoursEnabled
                        )

                        AnimatedVisibility(visible = prefs.quietHoursEnabled) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { activeTimePicker = TimePickerTarget.QUIET_START },
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_quiet_start_time")
                                    ) {
                                        Text(
                                            text = (if (isBengali) "শুরু: " else "From: ") +
                                                formatTime12h(prefs.quietHoursStartHour, prefs.quietHoursStartMinute),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge.tabular()
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { activeTimePicker = TimePickerTarget.QUIET_END },
                                        shape = RoundedCornerShape(AmarRadius.md),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_quiet_end_time")
                                    ) {
                                        Text(
                                            text = (if (isBengali) "শেষ: " else "To: ") +
                                                formatTime12h(prefs.quietHoursEndHour, prefs.quietHoursEndMinute),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge.tabular()
                                        )
                                    }
                                }

                                Text(
                                    text = if (isBengali) "নীরব সময়ের আচরণ" else "During Quiet Hours",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuietHoursBehavior.entries.forEach { behavior ->
                                        FilterChip(
                                            selected = prefs.quietHoursBehavior == behavior,
                                            onClick = { viewModel.setQuietHoursBehavior(behavior) },
                                            label = {
                                                Text(
                                                    text = if (isBengali) behavior.labelBn else behavior.labelEn,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("chip_quiet_${behavior.key}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. All 7 Notification Categories
            item {
                Text(
                    text = if (isBengali) "৭টি স্মার্ট রুল ও ক্যাটাগরি" else "Notification Rules & Categories",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Rule 1: Daily Expense Reminder
            item {
                CategoryRuleCard(
                    icon = Icons.Default.Alarm,
                    title = if (isBengali) "১. দৈনিক খরচ রিমাইন্ডার" else "1. Daily Expense Reminder",
                    summary = "${formatTime12h(prefs.dailyReminderHour, prefs.dailyReminderMinute)} • " +
                        (if (isBengali) prefs.dailyReminderFrequency.labelBn else prefs.dailyReminderFrequency.labelEn),
                    checked = prefs.dailyReminderEnabled,
                    expanded = expandedCategoryKey == "daily",
                    switchTag = "switch_cat_daily",
                    expandTag = "expand_cat_daily",
                    onToggle = viewModel::setDailyReminderEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "daily") null else "daily" }
                ) {
                    OutlinedButton(
                        onClick = { activeTimePicker = TimePickerTarget.DAILY_REMINDER },
                        shape = RoundedCornerShape(AmarRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_daily_reminder_time")
                    ) {
                        Text(
                            text = (if (isBengali) "নির্ধারিত সময়: " else "Reminder Time: ") +
                                formatTime12h(prefs.dailyReminderHour, prefs.dailyReminderMinute),
                            style = MaterialTheme.typography.labelLarge.tabular()
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DailyReminderFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = prefs.dailyReminderFrequency == freq,
                                onClick = { viewModel.setDailyReminderFrequency(freq) },
                                label = {
                                    Text(
                                        text = if (isBengali) freq.labelBn else freq.labelEn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_daily_freq_${freq.key}")
                            )
                        }
                    }
                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "আজ খরচ যোগ হলে বাদ দিন" else "Skip if expense logged today",
                        subtitle = if (isBengali) "আজ ইতিমধ্যেই খরচ লিখে থাকলে রিমাইন্ডার পাঠাবে না" else "Automatically skip if an active expense was logged today",
                        checked = prefs.dailyReminderSkipIfLoggedToday,
                        testTag = "switch_daily_skip_logged",
                        onCheckedChange = viewModel::setDailyReminderSkipIfLoggedToday
                    )
                }
            }

            // Rule 2: Monthly Budget Alert
            item {
                CategoryRuleCard(
                    icon = Icons.Default.PieChart,
                    title = if (isBengali) "২. মাসিক বাজেট সতর্কতা" else "2. Monthly Budget Alert",
                    summary = if (isBengali) prefs.budgetAlertFrequency.labelBn else prefs.budgetAlertFrequency.labelEn,
                    checked = prefs.budgetAlertsEnabled,
                    expanded = expandedCategoryKey == "budget",
                    switchTag = "switch_cat_budget",
                    expandTag = "expand_cat_budget",
                    onToggle = viewModel::setBudgetAlertsEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "budget") null else "budget" }
                ) {
                    Text(
                        text = if (isBengali) "স্মার্ট স্পেন্ডিং সীমা ও মাসিক হিসাবকাল অনুযায়ী সতর্কতা" else "Scoped to active workspace and monthly accounting period",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BudgetAlertFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = prefs.budgetAlertFrequency == freq,
                                onClick = { viewModel.setBudgetAlertFrequency(freq) },
                                label = {
                                    Text(
                                        text = if (isBengali) freq.labelBn else freq.labelEn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_budget_freq_${freq.key}")
                            )
                        }
                    }
                }
            }

            // Rule 3: Overdue Debt Reminder
            item {
                CategoryRuleCard(
                    icon = Icons.Default.RequestQuote,
                    title = if (isBengali) "৩. মেয়াদোত্তীর্ণ ধার রিমাইন্ডার" else "3. Overdue Debt Reminder",
                    summary = if (isBengali) prefs.overdueDebtInterval.labelBn else prefs.overdueDebtInterval.labelEn,
                    checked = prefs.overdueDebtEnabled,
                    expanded = expandedCategoryKey == "debt",
                    switchTag = "switch_cat_debt",
                    expandTag = "expand_cat_debt",
                    onToggle = viewModel::setOverdueDebtEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "debt") null else "debt" }
                ) {
                    Text(
                        text = if (isBengali) "বকেয়া পাওনা বা পরিশোধের তারিখ পেরিয়ে গেলে জানাবে" else "Reminds on past-due Lent or Borrowed records with remaining balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverdueDebtInterval.entries.forEach { interval ->
                            FilterChip(
                                selected = prefs.overdueDebtInterval == interval,
                                onClick = { viewModel.setOverdueDebtInterval(interval) },
                                label = {
                                    Text(
                                        text = if (isBengali) interval.labelBn else interval.labelEn,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_debt_interval_${interval.key}")
                            )
                        }
                    }
                }
            }

            // Rule 4: Savings Goal Progress & Deadline
            item {
                CategoryRuleCard(
                    icon = Icons.Default.Savings,
                    title = if (isBengali) "৪. সঞ্চয় লক্ষ্য ও সময়সীমা" else "4. Savings Goal Progress",
                    summary = if (isBengali) prefs.savingsDeadlineMode.labelBn else prefs.savingsDeadlineMode.labelEn,
                    checked = prefs.savingsGoalAlertsEnabled,
                    expanded = expandedCategoryKey == "savings",
                    switchTag = "switch_cat_savings",
                    expandTag = "expand_cat_savings",
                    onToggle = viewModel::setSavingsGoalAlertsEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "savings") null else "savings" }
                ) {
                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "মাইলফলক (২৫%, ৫০%, ৭৫%, ১০০%)" else "Progress Milestones (25/50/75/100%)",
                        subtitle = if (isBengali) "গুরুত্বপূর্ণ অগ্রগতি ও লক্ষ্য পূর্ণ হলে জানান" else "Celebrate milestone reach and completion",
                        checked = prefs.savingsMilestonesEnabled,
                        testTag = "switch_savings_milestones",
                        onCheckedChange = viewModel::setSavingsMilestonesEnabled
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SavingsDeadlineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.savingsDeadlineMode == mode,
                                onClick = { viewModel.setSavingsDeadlineMode(mode) },
                                label = {
                                    Text(
                                        text = if (isBengali) mode.labelBn else mode.labelEn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_savings_mode_${mode.key}")
                            )
                        }
                    }
                }
            }

            // Rule 5: Unusual Spending Alert
            item {
                CategoryRuleCard(
                    icon = Icons.Default.TrendingUp,
                    title = if (isBengali) "৫. অস্বাভাবিক খরচের সতর্কতা" else "5. Unusual Spending Alert",
                    summary = if (isBengali) prefs.unusualSpendingSensitivity.labelBn else prefs.unusualSpendingSensitivity.labelEn,
                    checked = prefs.unusualSpendingEnabled,
                    expanded = expandedCategoryKey == "unusual",
                    switchTag = "switch_cat_unusual",
                    expandTag = "expand_cat_unusual",
                    onToggle = viewModel::setUnusualSpendingEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "unusual") null else "unusual" }
                ) {
                    Text(
                        text = if (isBengali)
                            "একই খাতে কমপক্ষে ৫টি আগের লেনদেনের গড়ের সাথে তুলনা করে সতর্ক করে"
                        else
                            "Compares against at least 5 prior expenses in the same category and workspace",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnusualSpendingSensitivity.entries.forEach { sens ->
                            FilterChip(
                                selected = prefs.unusualSpendingSensitivity == sens,
                                onClick = { viewModel.setUnusualSpendingSensitivity(sens) },
                                label = {
                                    Text(
                                        text = if (isBengali) sens.labelBn else sens.labelEn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_unusual_sens_${sens.key}")
                            )
                        }
                    }
                }
            }

            // Rule 6: Backup Reminder
            item {
                val backupText = if (lastBackupMs > 0L) {
                    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(lastBackupMs))
                } else {
                    if (isBengali) "কোনো যাচাইকৃত ব্যাকআপ নেই" else "No verified backup yet"
                }
                CategoryRuleCard(
                    icon = Icons.Default.Backup,
                    title = if (isBengali) "৬. ব্যাকআপ রিমাইন্ডার" else "6. Backup Reminder",
                    summary = (if (isBengali) "প্রতি ${prefs.backupReminderIntervalDays} দিনে" else "Every ${prefs.backupReminderIntervalDays} days") + " • $backupText",
                    checked = prefs.backupReminderEnabled,
                    expanded = expandedCategoryKey == "backup",
                    switchTag = "switch_cat_backup",
                    expandTag = "expand_cat_backup",
                    onToggle = viewModel::setBackupReminderEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "backup") null else "backup" }
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(7, 14, 30).forEach { days ->
                            FilterChip(
                                selected = prefs.backupReminderIntervalDays == days,
                                onClick = { viewModel.setBackupReminderIntervalDays(days) },
                                label = {
                                    Text(
                                        text = if (isBengali) "$days দিন" else "$days days",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_backup_days_$days")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::snoozeBackupReminder7Days,
                        shape = RoundedCornerShape(AmarRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_backup_snooze_7d")
                    ) {
                        Text(
                            text = if (isBengali) "৭ দিনের জন্য স্থগিত করুন" else "Snooze Reminder 7 Days",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Rule 7: Account Activity Alert
            item {
                CategoryRuleCard(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = if (isBengali) "৭. অ্যাকাউন্ট লেনদেন সতর্কতা" else "7. Account Activity Alert",
                    summary = if (isBengali)
                        "বড় লেনদেন ≥ ৳${prefs.largeTransactionThresholdBdt.toInt()}"
                    else
                        "Large ≥ ৳${prefs.largeTransactionThresholdBdt.toInt()} • Low ≤ ৳${prefs.lowBalanceThresholdBdt.toInt()}",
                    checked = prefs.accountActivityEnabled,
                    expanded = expandedCategoryKey == "activity",
                    switchTag = "switch_cat_activity",
                    expandTag = "expand_cat_activity",
                    onToggle = viewModel::setAccountActivityEnabled,
                    onToggleExpand = { expandedCategoryKey = if (expandedCategoryKey == "activity") null else "activity" }
                ) {
                    Text(
                        text = if (isBengali) "বড় লেনদেনের সীমা (৳)" else "Large Transaction Threshold (৳)",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5000.0, 10000.0, 25000.0, 50000.0).forEach { threshold ->
                            FilterChip(
                                selected = prefs.largeTransactionThresholdBdt.toInt() == threshold.toInt(),
                                onClick = { viewModel.setLargeTransactionThresholdBdt(threshold) },
                                label = {
                                    Text(
                                        text = "৳${(threshold / 1000).toInt()}k",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_large_tx_${threshold.toInt()}")
                            )
                        }
                    }

                    Text(
                        text = if (isBengali) "কম ব্যালেন্স সীমা (৳)" else "Low Balance Warning Threshold (৳)",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(500.0, 1000.0, 2000.0, 5000.0).forEach { lowBal ->
                            FilterChip(
                                selected = prefs.lowBalanceThresholdBdt.toInt() == lowBal.toInt(),
                                onClick = { viewModel.setLowBalanceThresholdBdt(lowBal) },
                                label = {
                                    Text(
                                        text = "৳${lowBal.toInt()}",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("chip_low_bal_${lowBal.toInt()}")
                            )
                        }
                    }

                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "বড় খরচ সতর্কতা" else "Large Expense Alerts",
                        subtitle = null,
                        checked = prefs.alertOnLargeExpense,
                        testTag = "switch_act_expense",
                        onCheckedChange = viewModel::setAlertOnLargeExpense
                    )
                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "বড় আয় সতর্কতা" else "Large Income Alerts",
                        subtitle = null,
                        checked = prefs.alertOnLargeIncome,
                        testTag = "switch_act_income",
                        onCheckedChange = viewModel::setAlertOnLargeIncome
                    )
                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "বড় ট্রান্সফার সতর্কতা" else "Large Transfer Alerts",
                        subtitle = null,
                        checked = prefs.alertOnLargeTransfer,
                        testTag = "switch_act_transfer",
                        onCheckedChange = viewModel::setAlertOnLargeTransfer
                    )
                    NotificationToggleRow(
                        icon = null,
                        title = if (isBengali) "কম ব্যালেন্স সতর্কতা" else "Low Balance Alerts",
                        subtitle = null,
                        checked = prefs.alertOnLowBalance,
                        testTag = "switch_act_low_bal",
                        onCheckedChange = viewModel::setAlertOnLowBalance
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector? = null,
    label: String,
    isHealthy: Boolean,
    healthyLabel: String,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    val colors = AmarTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isHealthy) {
            Surface(
                shape = RoundedCornerShape(AmarRadius.pill),
                color = colors.positive.copy(alpha = 0.14f)
            ) {
                Text(
                    text = healthyLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.positive,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        } else {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(AmarRadius.md),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag(testTag)
            ) {
                Text(
                    text = actionLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    icon: ImageVector?,
    title: String,
    subtitle: String?,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AmarTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        AmarSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun CategoryRuleCard(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    expanded: Boolean,
    switchTag: String,
    expandTag: String,
    onToggle: (Boolean) -> Unit,
    onToggleExpand: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = AmarTheme.colors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = AmarElevation.none)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (checked) colors.primarySubtle else colors.surfaceSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (checked) colors.primary else colors.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onToggleExpand() }
                        .testTag(expandTag)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = colors.textSecondary
                    )
                }
                AmarSwitch(
                    checked = checked,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag(switchTag)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
                    content()
                }
            }
        }
    }
}

@Composable
private fun CompactTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    isBengali: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val colors = AmarTheme.colors
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        shape = RoundedCornerShape(AmarRadius.xl),
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = formatTime12h(hour, minute),
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(if (isBengali) "ঘণ্টা" else "Hour", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { hour = (hour + 23) % 24 },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Text("-") }
                            OutlinedButton(
                                onClick = { hour = (hour + 1) % 24 },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Text("+") }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(if (isBengali) "মিনিট" else "Minute", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { minute = (minute + 55) % 60 },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Text("-") }
                            OutlinedButton(
                                onClick = { minute = (minute + 5) % 60 },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Text("+") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(hour, minute) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isBengali) "সংরক্ষণ" else "Save", fontWeight = FontWeight.Bold, color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
            }
        }
    )
}

private fun formatTime12h(hour24: Int, minute: Int): String {
    val h = hour24.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val amPm = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
}
