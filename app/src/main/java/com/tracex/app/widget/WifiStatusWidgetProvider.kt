package com.tracex.app.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.widget.RemoteViews
import com.tracex.app.MainActivity
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine

class WifiStatusWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.tracex.app.ACTION_REFRESH_WIDGET"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, WifiStatusWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(context, mgr, id) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_tracex_wifi)
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val info = runCatching { wm?.connectionInfo }.getOrNull()
        val ssid = info?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            ?: context.getString(R.string.wifi_disconnected)
        val rssi = info?.rssi ?: -127
        val freq = info?.frequency ?: 0
        val ch = NetworkInfoEngine.frequencyToChannel(freq)
        val speed = info?.linkSpeed ?: 0
        val ip = info?.ipAddress?.takeIf { it != 0 }?.let { NetworkInfoEngine.intToIp(it) } ?: "--"

        views.setTextViewText(R.id.widget_ssid, "TraceX • $ssid")
        views.setTextViewText(R.id.widget_dbm, if (rssi in -115..-15) "$rssi dBm" else "-- dBm")
        views.setTextViewText(R.id.widget_meta, "Ch $ch • $speed Mbps • IP $ip")

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPi)

        val refreshIntent = Intent(context, WifiStatusWidgetProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            1,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh, refreshPi)

        mgr.updateAppWidget(widgetId, views)
    }
}
