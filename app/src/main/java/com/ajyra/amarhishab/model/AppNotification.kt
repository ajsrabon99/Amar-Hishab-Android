package com.ajyra.amarhishab.model

import java.util.UUID

enum class NotificationType {
    SYSTEM,
    UPDATE,
    EXPENSE_REMINDER,
    MONTHLY_SUMMARY,
    TRANSACTION
}

enum class NotificationCategory(
    val id: String,
    val labelEn: String,
    val labelBn: String,
    val channelId: String
) {
    DAILY_EXPENSE_REMINDER(
        id = "daily_expense_reminder",
        labelEn = "Daily Expense Reminder",
        labelBn = "দৈনিক খরচ রিমাইন্ডার",
        channelId = "amar_hishab_expense_reminders"
    ),
    MONTHLY_BUDGET_ALERT(
        id = "monthly_budget_alert",
        labelEn = "Monthly Budget Alert",
        labelBn = "মাসিক বাজেট সতর্কতা",
        channelId = "amar_hishab_budget_alerts"
    ),
    OVERDUE_DEBT_REMINDER(
        id = "overdue_debt_reminder",
        labelEn = "Overdue Debt Reminder",
        labelBn = "মেয়াদোত্তীর্ণ ধার রিমাইন্ডার",
        channelId = "amar_hishab_debt_reminders"
    ),
    SAVINGS_GOAL_ALERT(
        id = "savings_goal_alert",
        labelEn = "Savings Goal Progress",
        labelBn = "সঞ্চয় লক্ষ্য অগ্রগতি",
        channelId = "amar_hishab_savings_goals"
    ),
    UNUSUAL_SPENDING_ALERT(
        id = "unusual_spending_alert",
        labelEn = "Unusual Spending Alert",
        labelBn = "অস্বাভাবিক খরচের সতর্কতা",
        channelId = "amar_hishab_unusual_spending"
    ),
    BACKUP_REMINDER(
        id = "backup_reminder",
        labelEn = "Backup Reminder",
        labelBn = "ব্যাকআপ রিমাইন্ডার",
        channelId = "amar_hishab_backup_reminders"
    ),
    ACCOUNT_ACTIVITY_ALERT(
        id = "account_activity_alert",
        labelEn = "Account Activity Alert",
        labelBn = "অ্যাকাউন্ট লেনদেন সতর্কতা",
        channelId = "amar_hishab_account_activity"
    ),
    SYSTEM_GENERAL(
        id = "system_general",
        labelEn = "Updates & System",
        labelBn = "আপডেট ও সিস্টেম",
        channelId = "amar_hishab_channel_general"
    );

    companion object {
        fun fromIdOrNull(id: String?): NotificationCategory? {
            if (id.isNullOrBlank()) return null
            val clean = id.trim()
            return entries.firstOrNull {
                it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true)
            }
        }

        fun fromLegacyType(type: NotificationType): NotificationCategory = when (type) {
            NotificationType.EXPENSE_REMINDER -> DAILY_EXPENSE_REMINDER
            NotificationType.MONTHLY_SUMMARY -> MONTHLY_BUDGET_ALERT
            NotificationType.TRANSACTION -> ACCOUNT_ACTIVITY_ALERT
            NotificationType.SYSTEM, NotificationType.UPDATE -> SYSTEM_GENERAL
        }
    }
}

enum class NotificationPriorityLevel(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    HIGH("HIGH", "High", "উচ্চ"),
    DEFAULT("DEFAULT", "Balanced", "সাধারণ"),
    LOW("LOW", "Quiet / Low", "কম গুরুত্ব");

    companion object {
        fun fromKey(key: String?): NotificationPriorityLevel =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

enum class QuietHoursBehavior(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    DEFER_UNTIL_MORNING("DEFER", "Defer until morning", "সকাল পর্যন্ত অপেক্ষা"),
    SUPPRESS("SUPPRESS", "Mute / Skip silently", "নীরবে বাদ দিন");

    companion object {
        fun fromKey(key: String?): QuietHoursBehavior =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DEFER_UNTIL_MORNING
    }
}

data class AppNotification(
    val id: String = UUID.randomUUID().toString(),
    val titleEn: String,
    val titleBn: String,
    val messageEn: String,
    val messageBn: String,
    val timestamp: Long = System.currentTimeMillis(),
    val type: NotificationType = NotificationType.SYSTEM,
    val isRead: Boolean = false,
    val actionUrl: String? = null,
    val category: NotificationCategory = NotificationCategory.fromLegacyType(type),
    val workspace: String? = null,
    val referenceType: String? = null,
    val referenceId: String? = null,
    val dedupKey: String? = null,
    val priority: NotificationPriorityLevel = NotificationPriorityLevel.DEFAULT,
    val redactedSummaryEn: String? = null,
    val redactedSummaryBn: String? = null
)
