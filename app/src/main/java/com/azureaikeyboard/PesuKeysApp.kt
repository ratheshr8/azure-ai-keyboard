package com.azureaikeyboard

import android.app.Application
import com.azureaikeyboard.data.CrashReporter

class PesuKeysApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
