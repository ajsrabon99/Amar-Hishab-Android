package com.ajyra.amarhishab.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.QuietHoursBehavior
import com.ajyra.amarhishab.notifications.BudgetAlertFrequency
import com.ajyra.amarhishab.notifications.DailyReminderFrequency
import com.ajyra.amarhishab.notifications.NotificationPermissionManager
import com.ajyra.amarhishab.notifications.NotificationPermissionStatus
import com.ajyra.amarhishab.notifications.NotificationPreferenceRepository
import com.ajyra.amarhishab.notifications.NotificationPreferencesState
import com.ajyra.amarhishab.notifications.NotificationScheduler
import com.ajyra.amarhishab.notifications.OverdueDebtInterval
import com.ajyra.amarhishab.notifications.SavingsDeadlineMode
import com.ajyra.amarhishab.notifications.UnusualSpendingSensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NotificationCenterViewModel(
    private val appContext: Context,
    private val preferenceRepository: NotificationPreferenceRepository = NotificationPreferenceRepository.getInstance(appContext),
    private val notificationRepository: NotificationRepository = NotificationRepository.getInstance(appContext)
) : ViewModel() {

    val preferences: StateFlow<NotificationPreferencesState> = preferenceRepository.state
    val unreadCount: StateFlow<Int> = notificationRepository.unreadCount

    private val _permissionStatus = MutableStateFlow(NotificationPermissionManager.getStatus(appContext))
    val permissionStatus: StateFlow<NotificationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _lastVerifiedBackupMillis = MutableStateFlow(DataBackupService.getVerifiedLastBackupTime(appContext))
    val lastVerifiedBackupMillis: StateFlow<Long> = _lastVerifiedBackupMillis.asStateFlow()

    fun refreshStatus() {
        preferenceRepository.refresh()
        _permissionStatus.value = NotificationPermissionManager.getStatus(appContext)
        _lastVerifiedBackupMillis.value = DataBackupService.getVerifiedLastBackupTime(appContext)
        NotificationScheduler.syncAll(appContext)
    }

    fun onPostNotificationsPermissionResult(granted: Boolean) {
        if (granted) {
            preferenceRepository.setMasterEnabled(true)
        }
        refreshStatus()
    }

    fun setMasterEnabled(enabled: Boolean) {
        preferenceRepository.setMasterEnabled(enabled)
        NotificationScheduler.syncAll(appContext)
    }

    fun setSoundEnabled(enabled: Boolean) = preferenceRepository.setSoundEnabled(enabled)

    fun setLockScreenPrivacyEnabled(enabled: Boolean) = preferenceRepository.setLockScreenPrivacyEnabled(enabled)

    fun setPriorityLevel(level: NotificationPriorityLevel) = preferenceRepository.setPriorityLevel(level)

    fun setQuietHoursEnabled(enabled: Boolean) {
        preferenceRepository.setQuietHoursEnabled(enabled)
        NotificationScheduler.syncPeriodicWorker(appContext)
    }

    fun setQuietHoursStart(hour: Int, minute: Int) = preferenceRepository.setQuietHoursStart(hour, minute)

    fun setQuietHoursEnd(hour: Int, minute: Int) = preferenceRepository.setQuietHoursEnd(hour, minute)

    fun setQuietHoursBehavior(behavior: QuietHoursBehavior) = preferenceRepository.setQuietHoursBehavior(behavior)

    fun setDailyReminderEnabled(enabled: Boolean) {
        preferenceRepository.setDailyReminderEnabled(enabled)
        NotificationScheduler.syncAll(appContext)
    }

    fun setDailyReminderTime(hour: Int, minute: Int) {
        preferenceRepository.setDailyReminderTime(hour, minute)
        NotificationScheduler.syncAll(appContext)
    }

    fun setDailyReminderFrequency(frequency: DailyReminderFrequency) {
        preferenceRepository.setDailyReminderFrequency(frequency)
        NotificationScheduler.syncAll(appContext)
    }

    fun setDailyReminderSkipIfLoggedToday(skip: Boolean) =
        preferenceRepository.setDailyReminderSkipIfLoggedToday(skip)

    fun setBudgetAlertsEnabled(enabled: Boolean) = preferenceRepository.setBudgetAlertsEnabled(enabled)

    fun setBudgetAlertFrequency(frequency: BudgetAlertFrequency) =
        preferenceRepository.setBudgetAlertFrequency(frequency)

    fun setOverdueDebtEnabled(enabled: Boolean) {
        preferenceRepository.setOverdueDebtEnabled(enabled)
        NotificationScheduler.syncPeriodicWorker(appContext)
    }

    fun setOverdueDebtInterval(interval: OverdueDebtInterval) =
        preferenceRepository.setOverdueDebtInterval(interval)

    fun setSavingsGoalAlertsEnabled(enabled: Boolean) {
        preferenceRepository.setSavingsGoalAlertsEnabled(enabled)
        NotificationScheduler.syncPeriodicWorker(appContext)
    }

    fun setSavingsMilestonesEnabled(enabled: Boolean) =
        preferenceRepository.setSavingsMilestonesEnabled(enabled)

    fun setSavingsDeadlineMode(mode: SavingsDeadlineMode) =
        preferenceRepository.setSavingsDeadlineMode(mode)

    fun setUnusualSpendingEnabled(enabled: Boolean) = preferenceRepository.setUnusualSpendingEnabled(enabled)

    fun setUnusualSpendingSensitivity(sensitivity: UnusualSpendingSensitivity) =
        preferenceRepository.setUnusualSpendingSensitivity(sensitivity)

    fun setBackupReminderEnabled(enabled: Boolean) {
        preferenceRepository.setBackupReminderEnabled(enabled)
        NotificationScheduler.syncPeriodicWorker(appContext)
    }

    fun setBackupReminderIntervalDays(days: Int) =
        preferenceRepository.setBackupReminderIntervalDays(days)

    fun snoozeBackupReminder7Days() = preferenceRepository.snoozeBackupReminderForDays(7)

    fun setAccountActivityEnabled(enabled: Boolean) = preferenceRepository.setAccountActivityEnabled(enabled)

    fun setLargeTransactionThresholdBdt(amount: Double) =
        preferenceRepository.setLargeTransactionThresholdBdt(amount)

    fun setLowBalanceThresholdBdt(amount: Double) =
        preferenceRepository.setLowBalanceThresholdBdt(amount)

    fun setAlertOnLargeExpense(enabled: Boolean) = preferenceRepository.setAlertOnLargeExpense(enabled)
    fun setAlertOnLargeIncome(enabled: Boolean) = preferenceRepository.setAlertOnLargeIncome(enabled)
    fun setAlertOnLargeTransfer(enabled: Boolean) = preferenceRepository.setAlertOnLargeTransfer(enabled)
    fun setAlertOnLowBalance(enabled: Boolean) = preferenceRepository.setAlertOnLowBalance(enabled)
}
