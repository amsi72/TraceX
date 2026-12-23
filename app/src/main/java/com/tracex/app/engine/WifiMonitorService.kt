package com.tracex.app.engine

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tracex.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WifiMonitorService : Service() {

    companion object {
        const val CHANNEL_ID = "tracex_wifi_monitor"
        const val NOTIF_ID = 2001
        const val ACTION_STOP = "com.tracex.app.STOP_WIFI_MONITOR"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()
        val isRunning: Boolean
            get() = _isRunningFlow.value
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }
        createChannel()
        val started = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildNotification(getString(R.string.wifi_monitor_active)),
                type
            )
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        _isRunningFlow.value = true
        startMonitoringLoop()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        val wifiEngine = WifiAnalyzerEngine(applicationContext)
        val nm = getSystemService(NotificationManager::class.java)
        monitorJob = serviceScope.launch {
            while (isActive && _isRunningFlow.value) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val info = runCatching { wm.connectionInfo }.getOrNull()
                val ssid = info?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" } ?: "--"
                val rssi = info?.rssi ?: -127
                val aps = wifiEngine.scanNetworks()
                val openCount = aps.count { it.security.equals("Aberta", ignoreCase = true) || it.security.equals("Open", ignoreCase = true) }
                val summary = getString(R.string.wifi_monitor_summary, ssid, rssi, openCount)
                runCatching { nm?.notify(NOTIF_ID, buildNotification(summary)) }
                delay(15_000L)
            }
        }
    }

    private fun stopMonitoring() {
        _isRunningFlow.value = false
        monitorJob?.cancel()
        monitorJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        _isRunningFlow.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(content: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_about_logo)
            .setContentTitle(getString(R.string.wifi_monitor_title))
            .setContentText(content)
            .setOngoing(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.wifi_monitor_title), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
