package com.tracex.app.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder

class WifiMonitorService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_STOP = "com.tracex.app.WIFI_MONITOR_STOP"
    }
}
