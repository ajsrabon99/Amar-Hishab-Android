package com.ajyra.amarhishab.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ajyra.amarhishab.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class EncryptedSessionManager(private val context: Context) {

    // Dedicated encrypted storage for sensitive authentication tokens and session credentials.
    // Strictly NO fallback to plaintext SharedPreferences for security credentials.
    private val securePrefs: SharedPreferences? by lazy {
        try {
            createEncryptedPrefs()
        } catch (e: Exception) {
            Log.e(TAG, "Secure storage initialization failed, attempting single recovery: ${e.message}")
            try {
                // Remove potentially corrupted encrypted pref file and recreate
                context.deleteSharedPreferences(PREF_FILE_SECURE)
                createEncryptedPrefs()
            } catch (recoveryEx: Exception) {
                Log.e(TAG, "Secure storage recovery failed. Plaintext fallback is strictly prohibited: ${recoveryEx.message}")
                null
            }
        }
    }

    // Standard SharedPreferences used EXCLUSIVELY for non-sensitive local UI preferences (language, theme)
    private val settingsPrefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREF_FILE_SETTINGS, Context.MODE_PRIVATE)
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREF_FILE_SECURE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _isAuthenticated = MutableStateFlow(hasValidSession())
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private val _language = MutableStateFlow(getSavedLanguage())
    val language: StateFlow<String> = _language.asStateFlow()

    private val _themeMode = MutableStateFlow(getSavedTheme())
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _currentUser = MutableStateFlow(getSavedUser())
    val currentUser: StateFlow<User> = _currentUser.asStateFlow()

    fun hasValidSession(): Boolean {
        val prefs = securePrefs ?: return false
        val token = prefs.getString(KEY_AUTH_TOKEN, null)
        val sessionId = prefs.getString(KEY_SESSION_ID, null)
        return (!token.isNullOrBlank()) || (!sessionId.isNullOrBlank())
    }

    fun saveAuthSession(
        token: String? = null,
        sessionId: String? = null,
        user: User? = null
    ) {
        val prefs = securePrefs
            ?: throw SecurityException("Encrypted storage unavailable. Storing credentials in unencrypted storage is prohibited.")

        prefs.edit().apply {
            if (!token.isNullOrBlank()) putString(KEY_AUTH_TOKEN, token) else remove(KEY_AUTH_TOKEN)
            if (!sessionId.isNullOrBlank()) putString(KEY_SESSION_ID, sessionId) else remove(KEY_SESSION_ID)
            if (user != null) {
                putString(KEY_USER_ID, user.id)
                putString(KEY_USER_EMAIL, user.email)
                putString(KEY_USER_NAME, user.displayName.ifBlank { user.username.ifBlank { user.email } })
                putString(KEY_USER_USERNAME, user.username)
                if (user.avatarUrl != null) {
                    putString(KEY_USER_AVATAR, user.avatarUrl)
                }
            }
            apply()
        }
        _isAuthenticated.value = true
    }

    fun getAuthToken(): String? = securePrefs?.getString(KEY_AUTH_TOKEN, null)

    fun getSessionId(): String? = securePrefs?.getString(KEY_SESSION_ID, null)

    fun getCurrentUser(): User? {
        val prefs = securePrefs ?: return null
        val email = prefs.getString(KEY_USER_EMAIL, null) ?: return null
        val username = prefs.getString(KEY_USER_USERNAME, null) ?: email.substringBefore("@")
        val displayName = prefs.getString(KEY_USER_NAME, "") ?: username
        return User(
            id = prefs.getString(KEY_USER_ID, "") ?: "",
            email = email,
            username = username,
            displayName = displayName,
            avatarUrl = prefs.getString(KEY_USER_AVATAR, null),
            isVerified = true
        )
    }

    fun getSavedUser(): User {
        val name = settingsPrefs.getString(KEY_USER_NAME, "AJ SRABON") ?: "AJ SRABON"
        val email = settingsPrefs.getString(KEY_USER_EMAIL, "ashrafuzzamansrabon@gmail.com") ?: "ashrafuzzamansrabon@gmail.com"
        val phone = settingsPrefs.getString(KEY_USER_PHONE, "+8801XXXXXXXXX") ?: "+8801XXXXXXXXX"
        val avatarUri = settingsPrefs.getString(KEY_USER_AVATAR_URI, null)
        return User(
            id = "local_user_1",
            displayName = name,
            email = email,
            phone = phone,
            username = "ajsrabon",
            avatarUri = avatarUri,
            avatarUrl = null
        )
    }

    fun saveUserProfile(name: String, email: String, phone: String, avatarUri: String? = null) {
        val current = _currentUser.value
        val updatedAvatarUri = avatarUri ?: current.avatarUri
        settingsPrefs.edit().apply {
            putString(KEY_USER_NAME, name)
            putString(KEY_USER_EMAIL, email)
            putString(KEY_USER_PHONE, phone)
            if (updatedAvatarUri != null) {
                putString(KEY_USER_AVATAR_URI, updatedAvatarUri)
            }
            apply()
        }
        _currentUser.value = current.copy(
            displayName = name,
            email = email,
            phone = phone,
            avatarUri = updatedAvatarUri
        )
    }

    fun updateProfileAvatar(avatarUri: String?) {
        val current = _currentUser.value
        if (avatarUri != null) {
            settingsPrefs.edit().putString(KEY_USER_AVATAR_URI, avatarUri).apply()
        } else {
            settingsPrefs.edit().remove(KEY_USER_AVATAR_URI).apply()
        }
        _currentUser.value = current.copy(avatarUri = avatarUri)
    }

    fun clearSession() {
        securePrefs?.edit()?.apply {
            remove(KEY_AUTH_TOKEN)
            remove(KEY_SESSION_ID)
            remove(KEY_USER_ID)
            remove(KEY_USER_EMAIL)
            remove(KEY_USER_NAME)
            remove(KEY_USER_USERNAME)
            remove(KEY_USER_AVATAR)
            apply()
        }
        _isAuthenticated.value = false
    }

    fun setLanguage(lang: String) {
        settingsPrefs.edit().putString(KEY_LANGUAGE, lang).apply()
        _language.value = lang
    }

    fun getSavedLanguage(): String = settingsPrefs.getString(KEY_LANGUAGE, "bn") ?: "bn"

    fun setTheme(theme: String) {
        settingsPrefs.edit().putString(KEY_THEME, theme).apply()
        _themeMode.value = theme
    }

    fun getSavedTheme(): String = settingsPrefs.getString(KEY_THEME, "system") ?: "system"

    fun setNotificationsEnabled(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
    }

    fun areNotificationsEnabled(): Boolean = settingsPrefs.getBoolean(KEY_NOTIFICATIONS, true)

    fun setExpenseReminders(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_REMINDERS, enabled).apply()
    }

    fun areExpenseRemindersEnabled(): Boolean = settingsPrefs.getBoolean(KEY_REMINDERS, true)

    fun getLastReminderDeliveredDate(): String? =
        settingsPrefs.getString(KEY_LAST_REMINDER_DELIVERED_DATE, null)

    fun setLastReminderDeliveredDate(isoDate: String?) {
        settingsPrefs.edit().apply {
            if (isoDate.isNullOrBlank()) remove(KEY_LAST_REMINDER_DELIVERED_DATE)
            else putString(KEY_LAST_REMINDER_DELIVERED_DATE, isoDate)
            apply()
        }
    }

    fun getLastReminderScheduledTriggerMillis(): Long =
        settingsPrefs.getLong(KEY_LAST_REMINDER_TRIGGER_MILLIS, 0L)

    fun setLastReminderScheduledTriggerMillis(triggerMillis: Long) {
        settingsPrefs.edit().putLong(KEY_LAST_REMINDER_TRIGGER_MILLIS, triggerMillis).apply()
    }

    private val _isBalanceHidden = MutableStateFlow(isBalanceHidden())
    val isBalanceHidden: StateFlow<Boolean> = _isBalanceHidden.asStateFlow()

    fun isBalanceHidden(): Boolean = settingsPrefs.getBoolean(KEY_BALANCE_HIDDEN, false)

    fun setBalanceHidden(hidden: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_BALANCE_HIDDEN, hidden).apply()
        _isBalanceHidden.value = hidden
    }

    fun setMonthlySummaryEnabled(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_MONTHLY_SUMMARY, enabled).apply()
    }

    fun isMonthlySummaryEnabled(): Boolean = settingsPrefs.getBoolean(KEY_MONTHLY_SUMMARY, true)

    fun setAppLockEnabled(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
    }

    fun isAppLockEnabled(): Boolean = settingsPrefs.getBoolean(KEY_APP_LOCK, false)

    private val _currentWorkspace = MutableStateFlow(getSavedWorkspace())
    val currentWorkspace: StateFlow<com.ajyra.amarhishab.model.Workspace> = _currentWorkspace.asStateFlow()

    fun getSavedWorkspace(): com.ajyra.amarhishab.model.Workspace {
        val id = settingsPrefs.getString(KEY_ACTIVE_WORKSPACE, com.ajyra.amarhishab.model.Workspace.PERSONAL.id)
        return com.ajyra.amarhishab.model.Workspace.fromId(id)
    }

    fun setWorkspace(workspace: com.ajyra.amarhishab.model.Workspace) {
        settingsPrefs.edit().putString(KEY_ACTIVE_WORKSPACE, workspace.id).apply()
        _currentWorkspace.value = workspace
    }

    companion object {
        private const val TAG = "EncryptedSessionManager"
        private const val PREF_FILE_SECURE = "amar_hishab_secure_prefs"
        private const val PREF_FILE_SETTINGS = "amar_hishab_settings"

        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_USERNAME = "user_username"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_PHONE = "user_phone"
        private const val KEY_USER_AVATAR = "user_avatar"
        private const val KEY_USER_AVATAR_URI = "user_avatar_uri"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme"
        private const val KEY_NOTIFICATIONS = "notifications"
        private const val KEY_REMINDERS = "reminders"
        private const val KEY_LAST_REMINDER_DELIVERED_DATE = "last_expense_reminder_date"
        private const val KEY_LAST_REMINDER_TRIGGER_MILLIS = "last_expense_reminder_trigger_millis"
        private const val KEY_MONTHLY_SUMMARY = "monthly_summary"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_BALANCE_HIDDEN = "balance_hidden"
        private const val KEY_ACTIVE_WORKSPACE = "active_workspace"

        @Volatile
        private var INSTANCE: EncryptedSessionManager? = null

        fun getInstance(context: Context): EncryptedSessionManager {
            return INSTANCE ?: synchronized(this) {
                val instance = EncryptedSessionManager(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}
