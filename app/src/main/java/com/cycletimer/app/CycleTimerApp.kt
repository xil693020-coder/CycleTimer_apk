package com.cycletimer.app

import android.app.Application
import com.cycletimer.app.alarm.NotificationHelper
import com.cycletimer.app.data.TimelineStore

class CycleTimerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TimelineStore.init(this)
        NotificationHelper.ensureChannels(this)
    }
}
