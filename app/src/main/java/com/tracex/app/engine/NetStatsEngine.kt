package com.tracex.app.engine

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppDataUsageItem(
    val uid: Int,
    val appName: String,
    val packageName: String,
    val rxBytes: Long,
    val txBytes: Long
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

object NetStatsEngine {
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun loadUsageLast30Days(context: Context, wifiOnly: Boolean): List<AppDataUsageItem> =
        withContext(Dispatchers.IO) {
            if (!hasUsageStatsPermission(context)) return@withContext emptyList()
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
                ?: return@withContext emptyList()
            val pm = context.packageManager

            val end = System.currentTimeMillis()
            val start = end - 30L * 24L * 60L * 60L * 1000L
            val transport = if (wifiOnly) ConnectivityManager.TYPE_WIFI else ConnectivityManager.TYPE_MOBILE
            val byUid = mutableMapOf<Int, Pair<Long, Long>>()

            runCatching {
                @Suppress("DEPRECATION")
                val stats = nsm.querySummary(transport, null, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val prev = byUid[bucket.uid] ?: (0L to 0L)
                    byUid[bucket.uid] = (prev.first + bucket.rxBytes) to (prev.second + bucket.txBytes)
                }
                stats.close()
            }

            byUid.entries
                .filter { (it.value.first + it.value.second) > 0L }
                .map { (uid, bytes) ->
                    val pkgs = pm.getPackagesForUid(uid).orEmpty()
                    val pkg = pkgs.firstOrNull() ?: "uid.$uid"
                    val label = runCatching {
                        val ai = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrDefault(pkg)
                    AppDataUsageItem(uid, label, pkg, bytes.first, bytes.second)
                }
                .sortedByDescending { it.totalBytes }
        }

    fun formatBytes(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f GB", gb)
            mb >= 1.0 -> String.format("%.2f MB", mb)
            kb >= 1.0 -> String.format("%.1f KB", kb)
            else -> "$bytes B"
        }
    }
}
