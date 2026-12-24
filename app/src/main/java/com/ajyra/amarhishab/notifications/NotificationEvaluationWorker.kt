package com.ajyra.amarhishab.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class NotificationEvaluationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            NotificationEventProcessor.runPeriodicChecks(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Periodic notification check failed", e)
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "NotificationEvalWorker"
        const val WORK_NAME = "amar_hishab_periodic_notifications"
    }
}
