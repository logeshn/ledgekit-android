package com.ledgekit.app

import android.app.Application
import com.ledgekit.app.data.CrashReporter

class LedgeKitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
