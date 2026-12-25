package com.tracex.app.data.prefs

import android.content.Context

class SpeedServerPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tracex_speed_server", Context.MODE_PRIVATE)

    fun loadSelectedServerId(): String = prefs.getString("selected_server_id", "auto_cf") ?: "auto_cf"

    fun saveSelectedServerId(id: String) {
        prefs.edit().putString("selected_server_id", id).apply()
    }
}
