package com.fpsmonitor.app

import android.app.Application
import com.fpsmonitor.app.crash.CrashHandler

class FpsApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
    }
}
