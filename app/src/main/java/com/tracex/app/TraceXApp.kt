package com.tracex.app

import android.app.Application
import org.osmdroid.config.Configuration

class TraceXApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().userAgentValue = packageName
    }
}
