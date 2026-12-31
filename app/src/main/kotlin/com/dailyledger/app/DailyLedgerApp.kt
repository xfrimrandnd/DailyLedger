package com.dailyledger.app

import android.app.Application
import com.dailyledger.app.io.DailyWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DailyLedgerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DailyWorker.schedule(this)
    }
}
