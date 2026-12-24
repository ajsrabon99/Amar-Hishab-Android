package com.ajyra.amarhishab.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ajyra.amarhishab.MainActivity
import com.ajyra.amarhishab.R
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.QuietHoursBehavior
import com.ajyra.amarhishab.presentation.navigation.Screen
import java.time.Instant
import java.time.ZoneId

enum class DispatchOutcome {
    DELIVERED,
    SAVED_INBOX_ONLY,
    SUPPRESSED_DISABLED,
    SUPPRESSED_DEDUP,
    SUPPRESSED_QUIET_HOURS,
    DEFERRED_QUIET_HOURS
}

object NotificationDispatcher {

    private const val TAG = "NotificationDispatcher"

    fun ensureAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val defs = listOf(
            Triple(NotificationCategory.DAILY_EXPENSE_REMINDER.channelId, "Daily Expense Reminders", NotificationManager.IMPORTANCE_HIGH),
            Triple(NotificationCategory.MONTHLY_BUDGET_ALERT.channelId, "Monthly Budget Alerts", NotificationManager.IMPORTANCE_HIGH),
            Triple(NotificationCategory.OVERDUE_DEBT_REMINDER.channelId, "Overdue Debt Reminders", NotificationManager.IMPORTANCE_HIGH),
            Triple(NotificationCategory.SAVINGS_GOAL_ALERT.channelId, "Savings Goal Progress", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(NotificationCategory.UNUSUAL_SPENDING_ALERT.channelId, "Unusual Spending Alerts", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(NotificationCategory.BACKUP_REMINDER.channelId, "Backup Reminders", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(NotificationCategory.ACCOUNT_ACTIVITY_ALERT.channelId, "Account Activity Alerts", NotificationManager.IMPORTANCE_HIGH),
            Triple(NotificationCategory.SYSTEM_GENERAL.channelId, "Amar Hishab Updates & System", NotificationManager.IMPORTANCE_DEFAULT)
        )
        for ((id, name, importance) in defs) {
            val existing = manager.getNotificationChannel(id)
            if (existing == null) {
                val channel = NotificationChannel(id, name, importance).apply {
                    description = "$name notifications from Amar Hishab"
                    enableLights(true)
                    enableVibration(importance >= NotificationManager.IMPORTANCE_DEFAULT)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun isWithinQuietHours(
        nowMillis: Long,
        zoneId: ZoneId,
        prefs: NotificationPreferencesState
    ): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val localTime = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalTime()
        val nowMinutes = localTime.hour * 60 + localTime.minute
        val startMinutes = prefs.quietHoursStartHour * 60 + prefs.quietHoursStartMinute
        val endMinutes = prefs.quietHoursEndHour * 60 + prefs.quietHoursEndMinute
        if (startMinutes == endMinutes) return false
        return if (startMinutes < endMinutes) {
            nowMinutes in startMinutes until endMinutes
        } else {
            // Spans across midnight (e.g., 22:30 -> 07:00)
            nowMinutes >= startMinutes || nowMinutes < endMinutes
        }
    }

    fun dispatch(
        context: Context,
        notification: AppNotification,
        cooldownMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        systemNotificationId: Int? = null,
        saveToHistory: Boolean = true
    ): DispatchOutcome {
        val appContext = context.applicationContext
        val prefRepo = NotificationPreferenceRepository.getInstance(appContext)
        val prefs = prefRepo.refresh()

        if (!prefs.isCategoryEnabled(notification.category)) {
            return DispatchOutcome.SUPPRESSED_DISABLED
        }

        val dedupKey = notification.dedupKey
        if (!dedupKey.isNullOrBlank() && cooldownMillis > 0L) {
            val lastSent = prefRepo.getDedupLastSentMillis(dedupKey)
            if (lastSent > 0L && (nowMillis - lastSent) < cooldownMillis) {
                return DispatchOutcome.SUPPRESSED_DEDUP
            }
        }

        if (isWithinQuietHours(nowMillis, zoneId, prefs)) {
            return when (prefs.quietHoursBehavior) {
                QuietHoursBehavior.SUPPRESS -> DispatchOutcome.SUPPRESSED_QUIET_HOURS
                QuietHoursBehavior.DEFER_UNTIL_MORNING -> {
                    prefRepo.enqueueDeferredNotification(notification)
                    DispatchOutcome.DEFERRED_QUIET_HOURS
                }
            }
        }

        if (!dedupKey.isNullOrBlank()) {
            prefRepo.markDedupSent(dedupKey, nowMillis)
        }

        if (saveToHistory) {
            NotificationRepository.getInstance(appContext).addNotification(
                notification = notification,
                showSystemNotification = false
            )
        }

        val posted = postSystemNotificationInternal(
            context = appContext,
            notification = notification,
            prefs = prefs,
            systemNotificationId = systemNotificationId
        )
        return if (posted) DispatchOutcome.DELIVERED else DispatchOutcome.SAVED_INBOX_ONLY
    }

    fun flushDeferredIfOutsideQuietHours(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val appContext = context.applicationContext
        val prefRepo = NotificationPreferenceRepository.getInstance(appContext)
        val prefs = prefRepo.refresh()
        if (!prefs.masterEnabled || isWithinQuietHours(nowMillis, zoneId, prefs)) {
            return 0
        }
        val deferred = prefRepo.popAllDeferredNotifications()
        var flushed = 0
        for (item in deferred) {
            if (!prefs.isCategoryEnabled(item.category)) continue
            val outcome = dispatch(
                context = appContext,
                notification = item.copy(timestamp = nowMillis),
                cooldownMillis = 0L,
                nowMillis = nowMillis,
                zoneId = zoneId,
                saveToHistory = true
            )
            if (outcome == DispatchOutcome.DELIVERED || outcome == DispatchOutcome.SAVED_INBOX_ONLY) {
                flushed++
            }
        }
        return flushed
    }

    fun postSystemNotificationOnly(
        context: Context,
        notification: AppNotification,
        systemNotificationId: Int? = null
    ): Boolean {
        val appContext = context.applicationContext
        val prefRepo = NotificationPreferenceRepository.getInstance(appContext)
        val prefs = prefRepo.refresh()
        if (!prefs.masterEnabled) return false
        return postSystemNotificationInternal(appContext, notification, prefs, systemNotificationId)
    }

    private fun postSystemNotificationInternal(
        context: Context,
        notification: AppNotification,
        prefs: NotificationPreferencesState,
        systemNotificationId: Int? = null
    ): Boolean {
        val status = NotificationPermissionManager.getStatus(context)
        if (!status.canDisplaySystemNotifications) {
            return false
        }
        ensureAllChannels(context)

        return try {
            val session = EncryptedSessionManager.getInstance(context)
            val isBengali = session.getSavedLanguage() == "bn"
            val title = if (isBengali) notification.titleBn else notification.titleEn
            val content = if (isBengali) notification.messageBn else notification.messageEn

            val effectivePriority = when (prefs.priorityLevel) {
                NotificationPriorityLevel.LOW -> NotificationCompat.PRIORITY_LOW
                NotificationPriorityLevel.HIGH -> NotificationCompat.PRIORITY_HIGH
                NotificationPriorityLevel.DEFAULT -> when (notification.priority) {
                    NotificationPriorityLevel.HIGH -> NotificationCompat.PRIORITY_HIGH
                    NotificationPriorityLevel.LOW -> NotificationCompat.PRIORITY_LOW
                    NotificationPriorityLevel.DEFAULT -> NotificationCompat.PRIORITY_DEFAULT
                }
            }

            val iconRes = if (notification.category == NotificationCategory.DAILY_EXPENSE_REMINDER) {
                R.drawable.ic_notification_reminder
            } else {
                R.mipmap.ic_launcher
            }

            val pendingIntent = buildContentPendingIntent(context, notification)

            val builder = NotificationCompat.Builder(context, notification.category.channelId)
                .setSmallIcon(iconRes)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(content))
                .setPriority(effectivePriority)
                .setCategory(
                    if (notification.category == NotificationCategory.DAILY_EXPENSE_REMINDER ||
                        notification.category == NotificationCategory.OVERDUE_DEBT_REMINDER
                    ) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS
                )
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            if (!prefs.soundEnabled) {
                builder.setSilent(true)
            }

            if (prefs.lockScreenPrivacyEnabled) {
                val redactedTitle = if (isBengali) "আমার হিসাব" else "Amar Hishab"
                val redactedText = if (isBengali) {
                    notification.redactedSummaryBn ?: "${notification.category.labelBn} — বিস্তারিত দেখতে আনলক করুন"
                } else {
                    notification.redactedSummaryEn ?: "${notification.category.labelEn} — unlock to view details"
                }
                val publicNotif = NotificationCompat.Builder(context, notification.category.channelId)
                    .setSmallIcon(iconRes)
                    .setContentTitle(redactedTitle)
                    .setContentText(redactedText)
                    .setAutoCancel(true)
                    .build()
                builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                builder.setPublicVersion(publicNotif)
            } else {
                builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            }

            val idToUse = systemNotificationId ?: notification.id.hashCode()
            NotificationManagerCompat.from(context).notify(idToUse, builder.build())
            true
        } catch (sec: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS missing during notification dispatch", sec)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post system notification", e)
            false
        }
    }

    private fun buildContentPendingIntent(context: Context, notification: AppNotification): PendingIntent {
        val actionUrl = notification.actionUrl
        val destination = when {
            actionUrl.isNullOrBlank() -> Screen.Notifications.route
            actionUrl.startsWith("amarhishab://settings") -> Screen.Settings.route
            else -> actionUrl
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ExpenseReminderScheduler.EXTRA_DESTINATION, destination)
            if (actionUrl != null && actionUrl.startsWith("amarhishab://")) {
                putExtra("section", "community")
                data = Uri.parse(actionUrl)
            }
        }
        return PendingIntent.getActivity(
            context,
            notification.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
