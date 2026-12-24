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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.presentation.viewmodel.NotificationViewModel
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(
    viewModel: NotificationViewModel,
    isBengali: Boolean,
    onNavigateBack: () -> Unit,
    onOpenNotificationCenter: () -> Unit = {},
    onNavigateToDestination: (String) -> Unit = {}
) {
    val colors = AmarTheme.colors
    val notifications by viewModel.filteredNotifications.collectAsState()
    val allNotifications by viewModel.notifications.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(AmarRadius.xl),
            title = {
                Text(
                    text = if (isBengali) "সব বিজ্ঞপ্তি মুছে ফেলবেন?" else "Clear All Notifications?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isBengali)
                        "বিজ্ঞপ্তির ইতিহাস থেকে সব বার্তা মুছে যাবে।"
                    else
                        "This removes all entries from your notification history.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAll()
                        showClearConfirm = false
                    },
                    modifier = Modifier.testTag("confirm_clear_all_notifications")
                ) {
                    Text(
                        text = if (isBengali) "সব মুছুন" else "Clear All",
                        color = colors.negative,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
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
                                text = if (isBengali) "বিজ্ঞপ্তি" else "Notifications",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            if (unreadCount > 0) {
                                Text(
                                    text = if (isBengali) "$unreadCount টি নতুন বিজ্ঞপ্তি" else "$unreadCount unread",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = colors.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("notification_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBengali) "পেছনে যান" else "Back",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenNotificationCenter,
                            modifier = Modifier.testTag("btn_open_notification_center")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = if (isBengali) "বিজ্ঞপ্তি সেটিংস" else "Notification Center",
                                tint = colors.primary
                            )
                        }
                        if (unreadCount > 0) {
                            IconButton(
                                onClick = { viewModel.markAllAsRead() },
                                modifier = Modifier.testTag("mark_all_read_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = if (isBengali) "সব পঠিত হিসেবে চিহ্নিত করুন" else "Mark all read",
                                    tint = colors.primary
                                )
                            }
                        }
                        if (allNotifications.isNotEmpty()) {
                            IconButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier.testTag("clear_all_notifications_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ClearAll,
                                    contentDescription = if (isBengali) "সব মুছুন" else "Clear all",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceCard
                    )
                )

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = AmarSpacing.screenHorizontal, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { viewModel.selectCategory(null) },
                            label = { Text(if (isBengali) "সব" else "All", maxLines = 1) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("chip_notif_filter_all"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary
                            )
                        )
                    }
                    items(NotificationCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = {
                                Text(
                                    text = if (isBengali) cat.labelBn else cat.labelEn,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("chip_notif_filter_${cat.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary
                            )
                        )
                    }
                }

                HorizontalDivider(thickness = AmarBorderWidth.hairline, color = colors.borderSubtle)
            }
        }
    ) { innerPadding ->
        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = colors.textTertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (isBengali) "কোনো বিজ্ঞপ্তি নেই" else "No Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isBengali)
                            "সবকিছু আপ-টু-ডেট! গুরুত্বপূর্ণ রিমাইন্ডার ও সতর্কতা এখানে দেখা যাবে।"
                        else
                            "You're all caught up! Alerts and reminders will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(AmarSpacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications, key = { it.id }) { item ->
                    NotificationCard(
                        item = item,
                        isBengali = isBengali,
                        onClick = {
                            viewModel.markAsRead(item.id)
                            item.actionUrl?.let { dest ->
                                if (dest.startsWith("amarhishab://settings")) {
                                    onNavigateToDestination("settings")
                                } else if (!dest.startsWith("http")) {
                                    onNavigateToDestination(dest)
                                }
                            }
                        },
                        onDelete = { viewModel.deleteNotification(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: AppNotification,
    isBengali: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AmarTheme.colors
    val title = if (isBengali) item.titleBn else item.titleEn
    val message = if (isBengali) item.messageBn else item.messageEn
    val timeFormatted = formatTime(item.timestamp, isBengali)

    val icon = when (item.category) {
        NotificationCategory.DAILY_EXPENSE_REMINDER -> Icons.Default.Alarm
        NotificationCategory.MONTHLY_BUDGET_ALERT -> Icons.Default.Assessment
        NotificationCategory.OVERDUE_DEBT_REMINDER -> Icons.Default.RequestQuote
        NotificationCategory.SAVINGS_GOAL_ALERT -> Icons.Default.Savings
        NotificationCategory.UNUSUAL_SPENDING_ALERT -> Icons.Default.TrendingUp
        NotificationCategory.BACKUP_REMINDER -> Icons.Default.Backup
        NotificationCategory.ACCOUNT_ACTIVITY_ALERT -> Icons.Default.AccountBalanceWallet
        NotificationCategory.SYSTEM_GENERAL -> Icons.Default.SystemUpdate
    }

    val iconBgColor = when (item.category) {
        NotificationCategory.DAILY_EXPENSE_REMINDER,
        NotificationCategory.OVERDUE_DEBT_REMINDER -> colors.warningSubtle
        NotificationCategory.MONTHLY_BUDGET_ALERT,
        NotificationCategory.UNUSUAL_SPENDING_ALERT -> colors.infoSubtle
        NotificationCategory.SAVINGS_GOAL_ALERT -> colors.positive.copy(alpha = 0.14f)
        NotificationCategory.BACKUP_REMINDER,
        NotificationCategory.ACCOUNT_ACTIVITY_ALERT,
        NotificationCategory.SYSTEM_GENERAL -> colors.primarySubtle
    }

    val iconTint = when (item.category) {
        NotificationCategory.DAILY_EXPENSE_REMINDER,
        NotificationCategory.OVERDUE_DEBT_REMINDER -> colors.warning
        NotificationCategory.MONTHLY_BUDGET_ALERT,
        NotificationCategory.UNUSUAL_SPENDING_ALERT -> colors.info
        NotificationCategory.SAVINGS_GOAL_ALERT -> colors.positive
        NotificationCategory.BACKUP_REMINDER,
        NotificationCategory.ACCOUNT_ACTIVITY_ALERT,
        NotificationCategory.SYSTEM_GENERAL -> colors.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(AmarRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = if (!item.isRead) colors.primarySubtle else colors.surfaceCard
        ),
        border = BorderStroke(
            AmarBorderWidth.hairline,
            if (!item.isRead) colors.primary.copy(alpha = 0.35f) else colors.borderSubtle
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(AmarRadius.pill),
                        color = colors.surfaceSubtle
                    ) {
                        Text(
                            text = if (isBengali) item.category.labelBn else item.category.labelEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (!item.workspace.isNullOrBlank()) {
                        val ws = Workspace.fromId(item.workspace)
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.pill),
                            color = colors.surfaceSubtle
                        ) {
                            Text(
                                text = if (isBengali) ws.titleBn else ws.titleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (!item.isRead) FontWeight.Bold else FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeFormatted,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = colors.textTertiary
                    )

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = if (isBengali) "মুছুন" else "Delete",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(millis: Long, isBengali: Boolean): String {
    val diff = System.currentTimeMillis() - millis
    return when {
        diff < 60000 -> if (isBengali) "এখনই" else "Just now"
        diff < 3600000 -> {
            val mins = diff / 60000
            if (isBengali) "$mins মিনিট আগে" else "$mins min ago"
        }
        diff < 86400000 -> {
            val hours = diff / 3600000
            if (isBengali) "$hours ঘণ্টা আগে" else "$hours hr ago"
        }
        else -> {
            val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
            sdf.format(Date(millis))
        }
    }
}
