package com.ajyra.amarhishab.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ajyra.amarhishab.MainActivity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.NotificationType
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.presentation.navigation.Screen
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ReminderScheduleOutcome {
    SCHEDULED_EXACT,
    SCHEDULED_INEXACT_FALLBACK,
    CANCELLED
}

object ExpenseReminderScheduler {

    private const val TAG = "ExpenseReminderScheduler"

    const val ACTION_DAILY_EXPENSE_REMINDER = "com.ajyra.amarhishab.action.DAILY_EXPENSE_REMINDER"
    const val CHANNEL_ID = "amar_hishab_expense_reminders"
    const val NOTIFICATION_ID = 1009
    const val ALARM_REQUEST_CODE = 9001
    const val EXPENSE_ENTRY_REQUEST_CODE = 9002
    const val EXTRA_DESTINATION = "destination"

    const val REMINDER_HOUR = 21
    const val REMINDER_MINUTE = 0

    // Bangladesh work week: Sunday–Thursday weekdays, Friday–Saturday weekends
    private val BANGLADESH_WEEKDAYS = setOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY
    )
    private val BANGLADESH_WEEKENDS = setOf(
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY
    )

    fun isEligibleDay(date: LocalDate, frequency: DailyReminderFrequency): Boolean {
        return when (frequency) {
            DailyReminderFrequency.EVERY_DAY -> true
            DailyReminderFrequency.WEEKDAYS -> date.dayOfWeek in BANGLADESH_WEEKDAYS
            DailyReminderFrequency.WEEKENDS -> date.dayOfWeek in BANGLADESH_WEEKENDS
        }
    }

    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        frequency: DailyReminderFrequency = DailyReminderFrequency.EVERY_DAY,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        for (offsetDays in 0L..8L) {
            val candidate = now
                .plusDays(offsetDays)
                .withHour(hour.coerceIn(0, 23))
                .withMinute(minute.coerceIn(0, 59))
                .withSecond(0)
                .withNano(0)
            if (candidate.isAfter(now) && isEligibleDay(candidate.toLocalDate(), frequency)) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return now.plusDays(1).withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59))
            .withSecond(0).withNano(0).toInstant().toEpochMilli()
    }

    fun computeNext9PmTriggerMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return computeNextTriggerMillis(
            hour = REMINDER_HOUR,
            minute = REMINDER_MINUTE,
            frequency = DailyReminderFrequency.EVERY_DAY,
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    fun hasPostNotificationsPermission(context: Context): Boolean =
        NotificationPermissionManager.hasPostNotificationsPermission(context)

    fun areAppNotificationsAllowed(context: Context): Boolean =
        hasPostNotificationsPermission(context) &&
            NotificationPermissionManager.areAppNotificationsEnabledInOs(context)

    fun canScheduleExactAlarms(context: Context): Boolean =
        NotificationPermissionManager.canScheduleExactAlarms(context)

    fun buildAlarmPendingIntent(
        context: Context,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context, ExpenseReminderReceiver::class.java).apply {
            action = ACTION_DAILY_EXPENSE_REMINDER
        }
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
    }

    fun buildExpenseEntryPendingIntent(context: Context): PendingIntent {
        val route = Screen.AddTransaction.createRoute(true)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DESTINATION, route)
        }
        return PendingIntent.getActivity(
            context,
            EXPENSE_ENTRY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ensureNotificationChannel(context: Context) {
        NotificationDispatcher.ensureAllChannels(context)
    }

    fun syncSchedule(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ReminderScheduleOutcome {
        val appContext = context.applicationContext
        val session = EncryptedSessionManager.getInstance(appContext)
        val prefState = NotificationPreferenceRepository.getInstance(appContext).refresh()
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val shouldSchedule = prefState.masterEnabled && prefState.dailyReminderEnabled

        if (!shouldSchedule) {
            val existingPi = buildAlarmPendingIntent(appContext)
            if (alarmManager != null && existingPi != null) {
                try {
                    alarmManager.cancel(existingPi)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to cancel expense reminder alarm", e)
                }
            }
            session.setLastReminderScheduledTriggerMillis(0L)
            return ReminderScheduleOutcome.CANCELLED
        }

        val resolvedTodayIso = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().toString()
        val effectiveBaseMillis = if (session.getLastReminderDeliveredDate() == resolvedTodayIso) {
            val startOfTomorrow = Instant.ofEpochMilli(nowMillis)
                .atZone(zoneId)
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
            maxOf(nowMillis, startOfTomorrow)
        } else {
            nowMillis
        }

        val triggerAtMillis = computeNextTriggerMillis(
            hour = prefState.dailyReminderHour,
            minute = prefState.dailyReminderMinute,
            frequency = prefState.dailyReminderFrequency,
            nowMillis = effectiveBaseMillis,
            zoneId = zoneId
        )
        val alarmIntent = buildAlarmPendingIntent(appContext) ?: return ReminderScheduleOutcome.CANCELLED
        session.setLastReminderScheduledTriggerMillis(triggerAtMillis)

        if (alarmManager == null) {
            return ReminderScheduleOutcome.SCHEDULED_INEXACT_FALLBACK
        }

        return if (canScheduleExactAlarms(appContext)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, alarmIntent)
                ReminderScheduleOutcome.SCHEDULED_EXACT
            } catch (sec: SecurityException) {
                Log.w(TAG, "Exact alarm permission revoked; falling back to inexact allow-while-idle", sec)
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, alarmIntent)
                ReminderScheduleOutcome.SCHEDULED_INEXACT_FALLBACK
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, alarmIntent)
            ReminderScheduleOutcome.SCHEDULED_INEXACT_FALLBACK
        }
    }

    fun deliverDailyReminderIfEligible(
        context: Context,
        todayDateIso: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val appContext = context.applicationContext
        val session = EncryptedSessionManager.getInstance(appContext)
        val prefState = NotificationPreferenceRepository.getInstance(appContext).refresh()
        var delivered = false

        try {
            if (!prefState.masterEnabled || !prefState.dailyReminderEnabled) {
                return false
            }

            if (!areAppNotificationsAllowed(appContext)) {
                return false
            }

            val resolvedDate = todayDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val resolvedToday = todayDateIso ?: resolvedDate.toString()

            if (!isEligibleDay(resolvedDate, prefState.dailyReminderFrequency)) {
                return false
            }

            if (session.getLastReminderDeliveredDate() == resolvedToday) {
                return false
            }

            if (prefState.dailyReminderSkipIfLoggedToday && hasExpenseLoggedOnDate(appContext, resolvedToday)) {
                session.setLastReminderDeliveredDate(resolvedToday)
                return false
            }

            val notification = AppNotification(
                id = "expense_reminder_$resolvedToday",
                titleEn = "Time to log today's expenses",
                titleBn = "আজকের খরচ হিসাব রাখার সময় হয়েছে",
                messageEn = "Take a quick moment to add today's spending in Amar Hishab.",
                messageBn = "আজকের সারাদিনের খরচ আমার হিসেবে লিখে রাখুন যাতে হিসাব নির্ভুল থাকে।",
                timestamp = nowMillis,
                type = NotificationType.EXPENSE_REMINDER,
                isRead = false,
                actionUrl = Screen.AddTransaction.createRoute(true),
                category = NotificationCategory.DAILY_EXPENSE_REMINDER,
                dedupKey = "daily_reminder_$resolvedToday",
                priority = NotificationPriorityLevel.HIGH,
                redactedSummaryEn = "Daily expense reminder",
                redactedSummaryBn = "দৈনিক খরচ রিমাইন্ডার"
            )

            val outcome = NotificationDispatcher.dispatch(
                context = appContext,
                notification = notification,
                cooldownMillis = 12L * 3600_000L,
                nowMillis = nowMillis,
                zoneId = zoneId,
                systemNotificationId = NOTIFICATION_ID,
                saveToHistory = true
            )

            if (outcome == DispatchOutcome.DELIVERED || outcome == DispatchOutcome.SAVED_INBOX_ONLY) {
                session.setLastReminderDeliveredDate(resolvedToday)
            }
            delivered = (outcome == DispatchOutcome.DELIVERED)
        } catch (sec: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS missing during reminder delivery", sec)
            delivered = false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post daily expense reminder notification", e)
            delivered = false
        } finally {
            val nextBaseMillis = nowMillis + 60_000L
            syncSchedule(appContext, nowMillis = nextBaseMillis, zoneId = zoneId)
        }

        return delivered
    }

    private fun hasExpenseLoggedOnDate(context: Context, dateIso: String): Boolean {
        return runCatching {
            val dao = AmarHishabDatabase.getInstance(context).transactionDao()
            runBlocking {
                dao.getAllTransactionsList().any {
                    it.type == TransactionType.EXPENSE.value &&
                        !it.isCarryForward &&
                        it.date == dateIso
                }
            }
        }.getOrDefault(false)
    }
}
