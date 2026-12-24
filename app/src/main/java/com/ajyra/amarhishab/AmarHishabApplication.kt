package com.ajyra.amarhishab

import android.app.Application
import com.ajyra.amarhishab.ads.StartIoAdsManager
import com.ajyra.amarhishab.notifications.NotificationScheduler

class AmarHishabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        StartIoAdsManager.initialize(this)
        NotificationScheduler.syncAll(this)
    }
}
