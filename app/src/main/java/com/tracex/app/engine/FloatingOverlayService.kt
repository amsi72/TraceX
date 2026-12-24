package com.tracex.app.engine

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tracex.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Compact draggable floating monitor pill (TraceX blue identity) showing live Wi-Fi dBm
 * and real-time RX/TX throughput over other apps. 100% offline & zero telemetry.
 */
class FloatingOverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "tracex_floating_overlay"
        const val NOTIF_ID = 2005
        const val ACTION_STOP = "com.tracex.app.STOP_FLOATING_OVERLAY"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()
    }

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var metricsText: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var prevRx = 0L
    private var prevTx = 0L
    private lateinit var wifiEngine: WifiAnalyzerEngine

    private val updater = object : Runnable {
        override fun run() {
            if (!_isRunningFlow.value) return
            val rssi = wifiEngine.getLiveRssi()
            val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            val rxKb = ((curRx - prevRx).coerceAtLeast(0L)) / 1024.0
            val txKb = ((curTx - prevTx).coerceAtLeast(0L)) / 1024.0
            prevRx = curRx
            prevTx = curTx

            val rssiStr = if (rssi in -115..-15) "${rssi}dBm" else "--dBm"
            val downStr = if (rxKb >= 1024.0) "%.1fM".format(rxKb / 1024.0) else "%.0fK".format(rxKb)
            val upStr = if (txKb >= 1024.0) "%.1fM".format(txKb / 1024.0) else "%.0fK".format(txKb)
            metricsText?.text = "TX  $rssiStr  ↓$downStr  ↑$upStr"
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopOverlay()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        wifiEngine = WifiAnalyzerEngine(applicationContext)
        prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

        createChannel()
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_about_logo)
            .setContentTitle(getString(R.string.tool_floating_overlay))
            .setContentText(getString(R.string.overlay_notif_active))
            .setOngoing(true)
            .build()

        val started = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else 0
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            showOverlayPill()
        }
        _isRunningFlow.value = true
        handler.removeCallbacks(updater)
        handler.post(updater)
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlayPill() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt() }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(Color.parseColor("#E80B1220"))
            setStroke(dp(1), Color.parseColor("#4FC3F7"))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(dp(10), dp(6), dp(8), dp(6))
        }

        val label = TextView(this).apply {
            text = "TX  --dBm  ↓0K  ↑0K"
            setTextColor(Color.parseColor("#E3F2FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = android.graphics.Typeface.MONOSPACE
        }
        metricsText = label

        val closeBtn = TextView(this).apply {
            text = "  ✕"
            setTextColor(Color.parseColor("#4FC3F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener { stopOverlay() }
        }

        container.addView(label)
        container.addView(closeBtn)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(90)
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            overlayView = container
        }
    }

    private fun stopOverlay() {
        _isRunningFlow.value = false
        handler.removeCallbacks(updater)
        runCatching {
            overlayView?.let { windowManager?.removeView(it) }
        }
        overlayView = null
        metricsText = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "TraceX Floating Monitor", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
