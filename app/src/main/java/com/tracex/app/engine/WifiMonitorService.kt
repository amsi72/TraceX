package com.tracex.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tracex.app.R

class WifiMonitorService : Service() {

    companion object {
        const val CHANNEL_ID = "tracex_wifi_monitor"
        const val NOTIF_ID = 2001
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_about_logo)
            .setContentTitle("TraceX Wi-Fi Monitor")
            .setContentText("Monitoramento local de sinal ativo")
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "TraceX Wi-Fi Monitor", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
