package com.ajyra.amarhishab.data.local

import android.content.Context
import android.content.SharedPreferences
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.NotificationType
import com.ajyra.amarhishab.notifications.NotificationDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class NotificationRepository(private val context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    init {
        NotificationDispatcher.ensureAllChannels(appContext)
        loadNotifications()
    }

    fun loadNotifications() {
        val jsonString = prefs.getString(KEY_NOTIFICATIONS_JSON, null)
        val hasSeeded = prefs.getBoolean(KEY_HAS_SEEDED_INITIAL, false)
        val list = mutableListOf<AppNotification>()
        if (jsonString != null) {
            try {
                val array = JSONArray(jsonString)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val legacyType = try {
                        NotificationType.valueOf(obj.getString("type"))
                    } catch (_: Exception) {
                        NotificationType.SYSTEM
                    }
                    val category = NotificationCategory.fromIdOrNull(obj.optString("category"))
                        ?: NotificationCategory.fromLegacyType(legacyType)
                    list.add(
                        AppNotification(
                            id = obj.getString("id"),
                            titleEn = obj.getString("titleEn"),
                            titleBn = obj.getString("titleBn"),
                            messageEn = obj.getString("messageEn"),
                            messageBn = obj.getString("messageBn"),
                            timestamp = obj.getLong("timestamp"),
                            type = legacyType,
                            isRead = obj.optBoolean("isRead", false),
                            actionUrl = obj.optString("actionUrl").takeIf { it.isNotBlank() },
                            category = category,
                            workspace = obj.optString("workspace").takeIf { it.isNotBlank() },
                            referenceType = obj.optString("referenceType").takeIf { it.isNotBlank() },
                            referenceId = obj.optString("referenceId").takeIf { it.isNotBlank() },
                            dedupKey = obj.optString("dedupKey").takeIf { it.isNotBlank() },
                            priority = NotificationPriorityLevel.fromKey(obj.optString("priority")),
                            redactedSummaryEn = obj.optString("redactedSummaryEn").takeIf { it.isNotBlank() },
                            redactedSummaryBn = obj.optString("redactedSummaryBn").takeIf { it.isNotBlank() }
                        )
                    )
                }
            } catch (_: Exception) {
                // Ignore corrupt entry
            }
        }

        if (list.isEmpty() && !hasSeeded && jsonString == null) {
            val initial = listOf(
                AppNotification(
                    id = "seed_1",
                    titleEn = "Welcome to Amar Hishab",
                    titleBn = "আমার হিসাবে স্বাগতম",
                    messageEn = "Your modern personal finance companion is ready. Track cash, bKash, Nagad, and bank transactions securely offline.",
                    messageBn = "আপনার আধুনিক ফিন্যান্স সঙ্গী এখন প্রস্তুত। ক্যাশ, বিকাশ, নগদ ও ব্যাংকের সব হিসাব নিরাপদে রাখুন।",
                    timestamp = System.currentTimeMillis() - 3600000L * 2,
                    type = NotificationType.SYSTEM,
                    isRead = false,
                    category = NotificationCategory.SYSTEM_GENERAL
                ),
                AppNotification(
                    id = "seed_2",
                    titleEn = "Daily Expense Reminder Enabled",
                    titleBn = "দৈনিক খরচ এন্ট্রি রিমাইন্ডার সক্রিয়",
                    messageEn = "Keep your finances accurate! Remember to record today's spending at the end of the day.",
                    messageBn = "প্রতিদিনের খরচ নিয়মিত যুক্ত করুন যাতে মাস শেষে সঠিক হিসাব পাওয়া যায়।",
                    timestamp = System.currentTimeMillis() - 3600000L * 24,
                    type = NotificationType.EXPENSE_REMINDER,
                    isRead = false,
                    actionUrl = "notification_center",
                    category = NotificationCategory.DAILY_EXPENSE_REMINDER
                )
            )
            prefs.edit().putBoolean(KEY_HAS_SEEDED_INITIAL, true).apply()
            list.addAll(initial)
            saveList(list)
        } else {
            _notifications.value = list
            _unreadCount.value = list.count { !it.isRead }
        }
    }

    private fun saveList(list: List<AppNotification>) {
        val array = JSONArray()
        for (item in list.take(250)) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("titleEn", item.titleEn)
                put("titleBn", item.titleBn)
                put("messageEn", item.messageEn)
                put("messageBn", item.messageBn)
                put("timestamp", item.timestamp)
                put("type", item.type.name)
                put("isRead", item.isRead)
                put("actionUrl", item.actionUrl ?: "")
                put("category", item.category.id)
                put("workspace", item.workspace ?: "")
                put("referenceType", item.referenceType ?: "")
                put("referenceId", item.referenceId ?: "")
                put("dedupKey", item.dedupKey ?: "")
                put("priority", item.priority.key)
                put("redactedSummaryEn", item.redactedSummaryEn ?: "")
                put("redactedSummaryBn", item.redactedSummaryBn ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_NOTIFICATIONS_JSON, array.toString()).apply()
        _notifications.value = list
        _unreadCount.value = list.count { !it.isRead }
    }

    fun addNotification(notification: AppNotification, showSystemNotification: Boolean = true) {
        val current = _notifications.value.toMutableList()
        current.removeAll { it.id == notification.id }
        current.add(0, notification)
        saveList(current)

        if (showSystemNotification) {
            postSystemNotification(notification)
        }
    }

    fun markAsRead(id: String) {
        val updated = _notifications.value.map {
            if (it.id == id) it.copy(isRead = true) else it
        }
        saveList(updated)
    }

    fun markAllAsRead() {
        val updated = _notifications.value.map { it.copy(isRead = true) }
        saveList(updated)
    }

    fun clearAll() {
        prefs.edit().putBoolean(KEY_HAS_SEEDED_INITIAL, true).apply()
        saveList(emptyList())
    }

    fun deleteNotification(id: String) {
        val updated = _notifications.value.filter { it.id != id }
        saveList(updated)
    }

    fun postSystemNotification(notification: AppNotification) {
        NotificationDispatcher.postSystemNotificationOnly(appContext, notification)
    }

    fun triggerFirstLaunchWelcomeNotificationOnce() {
        val hasPrompted = prefs.getBoolean(KEY_PROMPTED_WELCOME, false)
        if (!hasPrompted) {
            prefs.edit().putBoolean(KEY_PROMPTED_WELCOME, true).apply()
            val notification = AppNotification(
                id = "welcome_midnight_serenity",
                titleEn = "Welcome to Midnight Serenity 🌙",
                titleBn = "মিডনাইট সেরেনিটিতে স্বাগতম 🌙",
                messageEn = "A calmer new look for your daily finances. Explore the latest Amar Hishab experience and keep your finances organized, one day at a time.",
                messageBn = "আপনার প্রতিদিনের হিসাবের জন্য আরও পরিচ্ছন্ন অভিজ্ঞতা। প্রতিটি দিন গুছিয়ে রাখুন আমার হিসেবে।",
                timestamp = System.currentTimeMillis(),
                type = NotificationType.SYSTEM,
                isRead = false,
                category = NotificationCategory.SYSTEM_GENERAL,
                actionUrl = "notification_center"
            )
            addNotification(notification, showSystemNotification = true)
        }
    }

    fun triggerTelegramCommunityNotificationOnce() {
        val hasPrompted = prefs.getBoolean(KEY_PROMPTED_TELEGRAM, false)
        if (!hasPrompted) {
            prefs.edit().putBoolean(KEY_PROMPTED_TELEGRAM, true).apply()
            val notification = AppNotification(
                id = "telegram_community_invite",
                titleEn = "Join Amar Hishab Community",
                titleBn = "আমার হিসাব কমিউনিটিতে যুক্ত হন",
                messageEn = "Join our Telegram community for the latest updates & news.",
                messageBn = "সর্বশেষ আপডেট ও খবরের জন্য আমাদের টেলিগ্রাম কমিউনিটিতে যুক্ত হন।",
                timestamp = System.currentTimeMillis(),
                type = NotificationType.SYSTEM,
                isRead = false,
                category = NotificationCategory.SYSTEM_GENERAL,
                actionUrl = "amarhishab://settings/community"
            )
            addNotification(notification, showSystemNotification = true)
        }
    }

    fun resetForTesting() {
        prefs.edit().clear().commit()
        NotificationDispatcher.ensureAllChannels(appContext)
        loadNotifications()
    }

    companion object {
        const val CHANNEL_ID = "amar_hishab_channel_general"
        private const val PREF_NAME = "amar_hishab_notifications"
        private const val KEY_NOTIFICATIONS_JSON = "notifications_json"
        private const val KEY_HAS_SEEDED_INITIAL = "key_has_seeded_initial"
        private const val KEY_PROMPTED_TELEGRAM = "key_prompted_telegram_community"
        private const val KEY_PROMPTED_WELCOME = "key_prompted_welcome_midnight_serenity"

        @Volatile
        private var INSTANCE: NotificationRepository? = null

        fun getInstance(context: Context): NotificationRepository {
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
                    val instance = NotificationRepository(appCtx)
                    INSTANCE = instance
                    instance
                }
            }
        }
    }
}
