package com.ajyra.amarhishab.notifications

import android.content.Context
import android.content.SharedPreferences
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.NotificationType
import com.ajyra.amarhishab.model.QuietHoursBehavior
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class DailyReminderFrequency(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    EVERY_DAY("EVERY_DAY", "Every day", "প্রতিদিন"),
    WEEKDAYS("WEEKDAYS", "Weekdays (Sun–Thu)", "কর্মদিবস (রবি–বৃহঃ)"),
    WEEKENDS("WEEKENDS", "Weekends (Fri–Sat)", "সাপ্তাহিক ছুটি (শুক্র–শনি)");

    companion object {
        fun fromKey(key: String?): DailyReminderFrequency =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EVERY_DAY
    }
}

enum class BudgetAlertFrequency(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    THRESHOLD_MILESTONES("MILESTONES", "50%, 80%, 95% & Exceeded", "৫০%, ৮০%, ৯৫% ও অতিক্রম"),
    DAILY_DIGEST_OVER_80("DAILY_DIGEST", "Once daily over 80%", "৮০% পেরোলে দিনে একবার"),
    EXCEEDED_ONLY("EXCEEDED_ONLY", "Only when 100% exceeded", "শুধু ১০০% অতিক্রম করলে");

    companion object {
        fun fromKey(key: String?): BudgetAlertFrequency =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: THRESHOLD_MILESTONES
    }
}

enum class OverdueDebtInterval(
    val key: String,
    val days: Int,
    val labelEn: String,
    val labelBn: String
) {
    DAILY("DAILY", 1, "Every day", "প্রতিদিন"),
    EVERY_3_DAYS("EVERY_3_DAYS", 3, "Every 3 days", "প্রতি ৩ দিনে"),
    WEEKLY("WEEKLY", 7, "Weekly", "সাপ্তাহিক");

    companion object {
        fun fromKey(key: String?): OverdueDebtInterval =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EVERY_3_DAYS
    }
}

enum class SavingsDeadlineMode(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    SEVEN_THREE_ONE("7_3_1", "7d, 3d, 1d & due date", "৭ দিন, ৩ দিন, ১ দিন ও শেষ তারিখ"),
    THREE_DAYS_BEFORE("3_DAYS", "3 days before deadline", "শেষ তারিখের ৩ দিন আগে"),
    DAILY_LAST_3_DAYS("DAILY_3", "Daily in final 3 days", "শেষ ৩ দিন প্রতিদিন");

    companion object {
        fun fromKey(key: String?): SavingsDeadlineMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SEVEN_THREE_ONE
    }
}

enum class UnusualSpendingSensitivity(
    val key: String,
    val multiplier: Double,
    val labelEn: String,
    val labelBn: String
) {
    CONSERVATIVE_2_5X("CONSERVATIVE", 2.5, "Low (2.5× average)", "কম সংবেদনশীল (২.৫×)"),
    BALANCED_2_0X("BALANCED", 2.0, "Balanced (2.0× average)", "সাধারণ (২.০× গড়)"),
    SENSITIVE_1_5X("SENSITIVE", 1.5, "Sensitive (1.5× average)", "উচ্চ সংবেদনশীল (১.৫×)");

    companion object {
        fun fromKey(key: String?): UnusualSpendingSensitivity =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: BALANCED_2_0X
    }
}

data class NotificationPreferencesState(
    val masterEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val lockScreenPrivacyEnabled: Boolean = true,
    val priorityLevel: NotificationPriorityLevel = NotificationPriorityLevel.DEFAULT,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursStartMinute: Int = 30,
    val quietHoursEndHour: Int = 7,
    val quietHoursEndMinute: Int = 0,
    val quietHoursBehavior: QuietHoursBehavior = QuietHoursBehavior.DEFER_UNTIL_MORNING,
    // Category 1: Daily Expense Reminder
    val dailyReminderEnabled: Boolean = true,
    val dailyReminderHour: Int = 21,
    val dailyReminderMinute: Int = 0,
    val dailyReminderFrequency: DailyReminderFrequency = DailyReminderFrequency.EVERY_DAY,
    val dailyReminderSkipIfLoggedToday: Boolean = false,
    // Category 2: Monthly Budget Alert
    val budgetAlertsEnabled: Boolean = true,
    val budgetAlertFrequency: BudgetAlertFrequency = BudgetAlertFrequency.THRESHOLD_MILESTONES,
    // Category 3: Overdue Debt Reminder
    val overdueDebtEnabled: Boolean = true,
    val overdueDebtInterval: OverdueDebtInterval = OverdueDebtInterval.EVERY_3_DAYS,
    // Category 4: Savings Goal Alert
    val savingsGoalAlertsEnabled: Boolean = true,
    val savingsMilestonesEnabled: Boolean = true,
    val savingsDeadlineMode: SavingsDeadlineMode = SavingsDeadlineMode.SEVEN_THREE_ONE,
    // Category 5: Unusual Spending Alert
    val unusualSpendingEnabled: Boolean = true,
    val unusualSpendingSensitivity: UnusualSpendingSensitivity = UnusualSpendingSensitivity.BALANCED_2_0X,
    // Category 6: Backup Reminder
    val backupReminderEnabled: Boolean = true,
    val backupReminderIntervalDays: Int = 14,
    val backupSnoozedUntilMillis: Long = 0L,
    // Category 7: Account Activity Alert
    val accountActivityEnabled: Boolean = true,
    val largeTransactionThresholdBdt: Double = 10000.0,
    val lowBalanceThresholdBdt: Double = 500.0,
    val alertOnLargeExpense: Boolean = true,
    val alertOnLargeIncome: Boolean = true,
    val alertOnLargeTransfer: Boolean = true,
    val alertOnLowBalance: Boolean = true
) {
    fun isCategoryEnabled(category: NotificationCategory): Boolean {
        if (!masterEnabled) return false
        return when (category) {
            NotificationCategory.DAILY_EXPENSE_REMINDER -> dailyReminderEnabled
            NotificationCategory.MONTHLY_BUDGET_ALERT -> budgetAlertsEnabled
            NotificationCategory.OVERDUE_DEBT_REMINDER -> overdueDebtEnabled
            NotificationCategory.SAVINGS_GOAL_ALERT -> savingsGoalAlertsEnabled
            NotificationCategory.UNUSUAL_SPENDING_ALERT -> unusualSpendingEnabled
            NotificationCategory.BACKUP_REMINDER -> backupReminderEnabled
            NotificationCategory.ACCOUNT_ACTIVITY_ALERT -> accountActivityEnabled
            NotificationCategory.SYSTEM_GENERAL -> true
        }
    }
}

class NotificationPreferenceRepository(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }
    private val sessionManager: EncryptedSessionManager by lazy {
        EncryptedSessionManager.getInstance(appContext)
    }

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<NotificationPreferencesState> = _state.asStateFlow()

    fun refresh(): NotificationPreferencesState {
        val loaded = readState()
        _state.value = loaded
        return loaded
    }

    private fun readState(): NotificationPreferencesState {
        return NotificationPreferencesState(
            masterEnabled = sessionManager.areNotificationsEnabled(),
            soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true),
            lockScreenPrivacyEnabled = prefs.getBoolean(KEY_LOCK_SCREEN_PRIVACY, true),
            priorityLevel = NotificationPriorityLevel.fromKey(prefs.getString(KEY_PRIORITY, null)),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, false),
            quietHoursStartHour = prefs.getInt(KEY_QUIET_START_HOUR, 22).coerceIn(0, 23),
            quietHoursStartMinute = prefs.getInt(KEY_QUIET_START_MINUTE, 30).coerceIn(0, 59),
            quietHoursEndHour = prefs.getInt(KEY_QUIET_END_HOUR, 7).coerceIn(0, 23),
            quietHoursEndMinute = prefs.getInt(KEY_QUIET_END_MINUTE, 0).coerceIn(0, 59),
            quietHoursBehavior = QuietHoursBehavior.fromKey(prefs.getString(KEY_QUIET_BEHAVIOR, null)),
            dailyReminderEnabled = sessionManager.areExpenseRemindersEnabled(),
            dailyReminderHour = prefs.getInt(KEY_DAILY_HOUR, 21).coerceIn(0, 23),
            dailyReminderMinute = prefs.getInt(KEY_DAILY_MINUTE, 0).coerceIn(0, 59),
            dailyReminderFrequency = DailyReminderFrequency.fromKey(prefs.getString(KEY_DAILY_FREQ, null)),
            dailyReminderSkipIfLoggedToday = prefs.getBoolean(KEY_DAILY_SKIP_IF_LOGGED, false),
            budgetAlertsEnabled = prefs.getBoolean(KEY_BUDGET_ENABLED, true),
            budgetAlertFrequency = BudgetAlertFrequency.fromKey(prefs.getString(KEY_BUDGET_FREQ, null)),
            overdueDebtEnabled = prefs.getBoolean(KEY_DEBT_ENABLED, true),
            overdueDebtInterval = OverdueDebtInterval.fromKey(prefs.getString(KEY_DEBT_INTERVAL, null)),
            savingsGoalAlertsEnabled = prefs.getBoolean(KEY_SAVINGS_ENABLED, true),
            savingsMilestonesEnabled = prefs.getBoolean(KEY_SAVINGS_MILESTONES, true),
            savingsDeadlineMode = SavingsDeadlineMode.fromKey(prefs.getString(KEY_SAVINGS_DEADLINE_MODE, null)),
            unusualSpendingEnabled = prefs.getBoolean(KEY_UNUSUAL_ENABLED, true),
            unusualSpendingSensitivity = UnusualSpendingSensitivity.fromKey(prefs.getString(KEY_UNUSUAL_SENSITIVITY, null)),
            backupReminderEnabled = prefs.getBoolean(KEY_BACKUP_ENABLED, true),
            backupReminderIntervalDays = prefs.getInt(KEY_BACKUP_DAYS, 14).coerceIn(7, 30),
            backupSnoozedUntilMillis = prefs.getLong(KEY_BACKUP_SNOOZE_UNTIL, 0L),
            accountActivityEnabled = prefs.getBoolean(KEY_ACCOUNT_ACTIVITY_ENABLED, true),
            largeTransactionThresholdBdt = prefs.getString(KEY_LARGE_TX_THRESHOLD, "10000.0")?.toDoubleOrNull() ?: 10000.0,
            lowBalanceThresholdBdt = prefs.getString(KEY_LOW_BAL_THRESHOLD, "500.0")?.toDoubleOrNull() ?: 500.0,
            alertOnLargeExpense = prefs.getBoolean(KEY_ALERT_LARGE_EXPENSE, true),
            alertOnLargeIncome = prefs.getBoolean(KEY_ALERT_LARGE_INCOME, true),
            alertOnLargeTransfer = prefs.getBoolean(KEY_ALERT_LARGE_TRANSFER, true),
            alertOnLowBalance = prefs.getBoolean(KEY_ALERT_LOW_BALANCE, true)
        )
    }

    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = readState()
    }

    fun setMasterEnabled(enabled: Boolean) {
        sessionManager.setNotificationsEnabled(enabled)
        _state.value = readState()
    }

    fun setSoundEnabled(enabled: Boolean) = update { putBoolean(KEY_SOUND_ENABLED, enabled) }

    fun setLockScreenPrivacyEnabled(enabled: Boolean) = update { putBoolean(KEY_LOCK_SCREEN_PRIVACY, enabled) }

    fun setPriorityLevel(level: NotificationPriorityLevel) = update { putString(KEY_PRIORITY, level.key) }

    fun setQuietHoursEnabled(enabled: Boolean) = update { putBoolean(KEY_QUIET_HOURS_ENABLED, enabled) }

    fun setQuietHoursStart(hour: Int, minute: Int) = update {
        putInt(KEY_QUIET_START_HOUR, hour.coerceIn(0, 23))
        putInt(KEY_QUIET_START_MINUTE, minute.coerceIn(0, 59))
    }

    fun setQuietHoursEnd(hour: Int, minute: Int) = update {
        putInt(KEY_QUIET_END_HOUR, hour.coerceIn(0, 23))
        putInt(KEY_QUIET_END_MINUTE, minute.coerceIn(0, 59))
    }

    fun setQuietHoursBehavior(behavior: QuietHoursBehavior) = update { putString(KEY_QUIET_BEHAVIOR, behavior.key) }

    fun setDailyReminderEnabled(enabled: Boolean) {
        sessionManager.setExpenseReminders(enabled)
        _state.value = readState()
    }

    fun setDailyReminderTime(hour: Int, minute: Int) = update {
        putInt(KEY_DAILY_HOUR, hour.coerceIn(0, 23))
        putInt(KEY_DAILY_MINUTE, minute.coerceIn(0, 59))
    }

    fun setDailyReminderFrequency(freq: DailyReminderFrequency) = update { putString(KEY_DAILY_FREQ, freq.key) }

    fun setDailyReminderSkipIfLoggedToday(skip: Boolean) = update { putBoolean(KEY_DAILY_SKIP_IF_LOGGED, skip) }

    fun setBudgetAlertsEnabled(enabled: Boolean) = update { putBoolean(KEY_BUDGET_ENABLED, enabled) }

    fun setBudgetAlertFrequency(freq: BudgetAlertFrequency) = update { putString(KEY_BUDGET_FREQ, freq.key) }

    fun setOverdueDebtEnabled(enabled: Boolean) = update { putBoolean(KEY_DEBT_ENABLED, enabled) }

    fun setOverdueDebtInterval(interval: OverdueDebtInterval) = update { putString(KEY_DEBT_INTERVAL, interval.key) }

    fun setSavingsGoalAlertsEnabled(enabled: Boolean) = update { putBoolean(KEY_SAVINGS_ENABLED, enabled) }

    fun setSavingsMilestonesEnabled(enabled: Boolean) = update { putBoolean(KEY_SAVINGS_MILESTONES, enabled) }

    fun setSavingsDeadlineMode(mode: SavingsDeadlineMode) = update { putString(KEY_SAVINGS_DEADLINE_MODE, mode.key) }

    fun setUnusualSpendingEnabled(enabled: Boolean) = update { putBoolean(KEY_UNUSUAL_ENABLED, enabled) }

    fun setUnusualSpendingSensitivity(sensitivity: UnusualSpendingSensitivity) = update {
        putString(KEY_UNUSUAL_SENSITIVITY, sensitivity.key)
    }

    fun setBackupReminderEnabled(enabled: Boolean) = update { putBoolean(KEY_BACKUP_ENABLED, enabled) }

    fun setBackupReminderIntervalDays(days: Int) = update { putInt(KEY_BACKUP_DAYS, days.coerceIn(7, 30)) }

    fun snoozeBackupReminderForDays(days: Int, nowMillis: Long = System.currentTimeMillis()) = update {
        putLong(KEY_BACKUP_SNOOZE_UNTIL, nowMillis + days * 24L * 3600_000L)
    }

    fun clearBackupSnooze() = update { putLong(KEY_BACKUP_SNOOZE_UNTIL, 0L) }

    fun setAccountActivityEnabled(enabled: Boolean) = update { putBoolean(KEY_ACCOUNT_ACTIVITY_ENABLED, enabled) }

    fun setLargeTransactionThresholdBdt(amount: Double) = update {
        putString(KEY_LARGE_TX_THRESHOLD, amount.coerceAtLeast(100.0).toString())
    }

    fun setLowBalanceThresholdBdt(amount: Double) = update {
        putString(KEY_LOW_BAL_THRESHOLD, amount.coerceAtLeast(0.0).toString())
    }

    fun setAlertOnLargeExpense(enabled: Boolean) = update { putBoolean(KEY_ALERT_LARGE_EXPENSE, enabled) }
    fun setAlertOnLargeIncome(enabled: Boolean) = update { putBoolean(KEY_ALERT_LARGE_INCOME, enabled) }
    fun setAlertOnLargeTransfer(enabled: Boolean) = update { putBoolean(KEY_ALERT_LARGE_TRANSFER, enabled) }
    fun setAlertOnLowBalance(enabled: Boolean) = update { putBoolean(KEY_ALERT_LOW_BALANCE, enabled) }

    // --- Budget threshold high-water mark per (workspace, periodId) ---

    fun getLastBudgetThresholdCrossed(workspace: String, periodId: String): Int {
        val cleanPeriod = periodId.ifBlank { "default" }
        return prefs.getInt("budget_threshold_${workspace.uppercase()}_$cleanPeriod", 0)
    }

    fun setLastBudgetThresholdCrossed(workspace: String, periodId: String, thresholdPct: Int) {
        val cleanPeriod = periodId.ifBlank { "default" }
        prefs.edit().putInt("budget_threshold_${workspace.uppercase()}_$cleanPeriod", thresholdPct).apply()
    }

    // --- Deduplication log ---

    fun getDedupLastSentMillis(dedupKey: String): Long {
        if (dedupKey.isBlank()) return 0L
        return prefs.getLong("dedup_ts_$dedupKey", 0L)
    }

    fun markDedupSent(dedupKey: String, nowMillis: Long = System.currentTimeMillis()) {
        if (dedupKey.isBlank()) return
        prefs.edit().putLong("dedup_ts_$dedupKey", nowMillis).apply()
    }

    // --- Quiet hours deferred queue ---

    fun enqueueDeferredNotification(notification: AppNotification) {
        val list = getDeferredNotifications().toMutableList()
        list.removeAll { it.id == notification.id || (!it.dedupKey.isNullOrBlank() && it.dedupKey == notification.dedupKey) }
        list.add(notification)
        saveDeferredNotifications(list)
    }

    fun getDeferredNotifications(): List<AppNotification> {
        val raw = prefs.getString(KEY_DEFERRED_JSON, null) ?: return emptyList()
        val result = mutableListOf<AppNotification>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val legacyType = runCatching { NotificationType.valueOf(o.optString("type")) }
                    .getOrDefault(NotificationType.SYSTEM)
                val cat = NotificationCategory.fromIdOrNull(o.optString("category"))
                    ?: NotificationCategory.fromLegacyType(legacyType)
                result.add(
                    AppNotification(
                        id = o.getString("id"),
                        titleEn = o.getString("titleEn"),
                        titleBn = o.getString("titleBn"),
                        messageEn = o.getString("messageEn"),
                        messageBn = o.getString("messageBn"),
                        timestamp = o.getLong("timestamp"),
                        type = legacyType,
                        isRead = false,
                        actionUrl = o.optString("actionUrl").takeIf { it.isNotBlank() },
                        category = cat,
                        workspace = o.optString("workspace").takeIf { it.isNotBlank() },
                        referenceType = o.optString("referenceType").takeIf { it.isNotBlank() },
                        referenceId = o.optString("referenceId").takeIf { it.isNotBlank() },
                        dedupKey = o.optString("dedupKey").takeIf { it.isNotBlank() },
                        priority = NotificationPriorityLevel.fromKey(o.optString("priority")),
                        redactedSummaryEn = o.optString("redactedSummaryEn").takeIf { it.isNotBlank() },
                        redactedSummaryBn = o.optString("redactedSummaryBn").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return result
    }

    fun popAllDeferredNotifications(): List<AppNotification> {
        val items = getDeferredNotifications()
        if (items.isNotEmpty()) {
            prefs.edit().remove(KEY_DEFERRED_JSON).apply()
        }
        return items
    }

    private fun saveDeferredNotifications(list: List<AppNotification>) {
        val arr = JSONArray()
        for (n in list.takeLast(25)) {
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("titleEn", n.titleEn)
                put("titleBn", n.titleBn)
                put("messageEn", n.messageEn)
                put("messageBn", n.messageBn)
                put("timestamp", n.timestamp)
                put("type", n.type.name)
                put("actionUrl", n.actionUrl ?: "")
                put("category", n.category.id)
                put("workspace", n.workspace ?: "")
                put("referenceType", n.referenceType ?: "")
                put("referenceId", n.referenceId ?: "")
                put("dedupKey", n.dedupKey ?: "")
                put("priority", n.priority.key)
                put("redactedSummaryEn", n.redactedSummaryEn ?: "")
                put("redactedSummaryBn", n.redactedSummaryBn ?: "")
            })
        }
        prefs.edit().putString(KEY_DEFERRED_JSON, arr.toString()).apply()
    }

    fun resetForTesting() {
        prefs.edit().clear().commit()
        _state.value = readState()
    }

    companion object {
        const val PREF_NAME = "amar_hishab_notification_prefs"

        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_LOCK_SCREEN_PRIVACY = "lock_screen_privacy"
        private const val KEY_PRIORITY = "priority_level"
        private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_START_HOUR = "quiet_start_hour"
        private const val KEY_QUIET_START_MINUTE = "quiet_start_minute"
        private const val KEY_QUIET_END_HOUR = "quiet_end_hour"
        private const val KEY_QUIET_END_MINUTE = "quiet_end_minute"
        private const val KEY_QUIET_BEHAVIOR = "quiet_behavior"
        private const val KEY_DAILY_HOUR = "daily_reminder_hour"
        private const val KEY_DAILY_MINUTE = "daily_reminder_minute"
        private const val KEY_DAILY_FREQ = "daily_reminder_frequency"
        private const val KEY_DAILY_SKIP_IF_LOGGED = "daily_skip_if_logged"
        private const val KEY_BUDGET_ENABLED = "budget_alerts_enabled"
        private const val KEY_BUDGET_FREQ = "budget_alert_frequency"
        private const val KEY_DEBT_ENABLED = "debt_alerts_enabled"
        private const val KEY_DEBT_INTERVAL = "debt_alert_interval"
        private const val KEY_SAVINGS_ENABLED = "savings_alerts_enabled"
        private const val KEY_SAVINGS_MILESTONES = "savings_milestones_enabled"
        private const val KEY_SAVINGS_DEADLINE_MODE = "savings_deadline_mode"
        private const val KEY_UNUSUAL_ENABLED = "unusual_spending_enabled"
        private const val KEY_UNUSUAL_SENSITIVITY = "unusual_spending_sensitivity"
        private const val KEY_BACKUP_ENABLED = "backup_reminder_enabled"
        private const val KEY_BACKUP_DAYS = "backup_reminder_days"
        private const val KEY_BACKUP_SNOOZE_UNTIL = "backup_snoozed_until"
        private const val KEY_ACCOUNT_ACTIVITY_ENABLED = "account_activity_enabled"
        private const val KEY_LARGE_TX_THRESHOLD = "large_tx_threshold_bdt"
        private const val KEY_LOW_BAL_THRESHOLD = "low_bal_threshold_bdt"
        private const val KEY_ALERT_LARGE_EXPENSE = "alert_large_expense"
        private const val KEY_ALERT_LARGE_INCOME = "alert_large_income"
        private const val KEY_ALERT_LARGE_TRANSFER = "alert_large_transfer"
        private const val KEY_ALERT_LOW_BALANCE = "alert_low_balance"
        private const val KEY_DEFERRED_JSON = "deferred_notifications_json"

        @Volatile
        private var INSTANCE: NotificationPreferenceRepository? = null

        fun getInstance(context: Context): NotificationPreferenceRepository {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.appContext === appCtx) {
                return existing
            }
            return synchronized(this) {
                val cur = INSTANCE
                if (cur != null && cur.appContext === appCtx) {
                    cur
                } else {
                    val inst = NotificationPreferenceRepository(appCtx)
                    INSTANCE = inst
                    inst
                }
            }
        }
    }
}
