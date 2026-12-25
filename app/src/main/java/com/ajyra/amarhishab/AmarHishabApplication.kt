package com.ajyra.amarhishab

import android.app.Application
import com.ajyra.amarhishab.notifications.NotificationScheduler

class AmarHishabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationScheduler.syncAll(this)
    }
}
