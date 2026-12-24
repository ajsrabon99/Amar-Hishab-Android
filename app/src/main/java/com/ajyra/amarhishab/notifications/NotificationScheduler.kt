package com.ajyra.amarhishab.notifications

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object NotificationScheduler {

    private const val TAG = "NotificationScheduler"

    fun syncAll(context: Context): ReminderScheduleOutcome {
        val appContext = context.applicationContext
        NotificationDispatcher.ensureAllChannels(appContext)
        val outcome = ExpenseReminderScheduler.syncSchedule(appContext)
        syncPeriodicWorker(appContext)
        return outcome
    }

    fun syncPeriodicWorker(context: Context) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        runCatching {
            val workManager = WorkManager.getInstance(appContext)
            val shouldRunPeriodic = prefs.masterEnabled && (
                prefs.overdueDebtEnabled ||
                    prefs.savingsGoalAlertsEnabled ||
                    prefs.backupReminderEnabled ||
                    prefs.quietHoursEnabled
                )
            if (shouldRunPeriodic) {
                val request = PeriodicWorkRequestBuilder<NotificationEvaluationWorker>(12, TimeUnit.HOURS)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    NotificationEvaluationWorker.WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } else {
                workManager.cancelUniqueWork(NotificationEvaluationWorker.WORK_NAME)
            }
        }.onFailure { err ->
            Log.d(TAG, "WorkManager not initialized in current context: ${err.message}")
        }
    }
}
