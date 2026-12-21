package com.tracex.app

import android.app.Application
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.prefs.SettingsStore

class TraceXApp : Application() {
    lateinit var database: AppDatabase
        private set

    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
    }
}
