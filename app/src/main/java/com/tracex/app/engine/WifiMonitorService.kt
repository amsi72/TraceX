package com.tracex.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tracex.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WifiMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            monitorJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        isRunning = true
        val initial = buildNotification("Monitoramento Wi-Fi ativo")
        startForeground(NOTIFICATION_ID, initial)

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            while (isActive) {
                val aps = WifiAnalyzerEngine.scanAccessPoints(this@WifiMonitorService, triggerNewScan = false)
                val openCount = aps.count { it.securityLabel == "Aberta" }
                val connected = aps.firstOrNull { it.isConnected }
                val summary = if (connected != null) {
                    "${connected.ssid} (${connected.rssiDbm} dBm) • ${aps.size} redes ($openCount abertas)"
                } else {
                    "${aps.size} redes Wi-Fi detectadas ($openCount abertas)"
                }
                nm?.notify(NOTIFICATION_ID, buildNotification(summary))
                delay(15_000L)
            }
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TraceX Wi-Fi Monitor",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("TraceX — Detector de Wi-Fi")
        .setContentText(text)
        .setOngoing(true)
        .build()

    override fun onDestroy() {
        isRunning = false
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.tracex.app.WIFI_MONITOR_STOP"
        private const val CHANNEL_ID = "tracex_wifi_monitor"
        private const val NOTIFICATION_ID = 2001

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
