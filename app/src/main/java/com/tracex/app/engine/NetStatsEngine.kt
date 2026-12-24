package com.tracex.app.engine

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUsageEntry(
    val appName: String,
    val packageName: String,
    val rxBytes: Long,
    val txBytes: Long
)

class NetStatsEngine(private val context: Context) {

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getTotalTrafficBytes(): Pair<Long, Long> {
        return Pair(TrafficStats.getTotalRxBytes().coerceAtLeast(0L), TrafficStats.getTotalTxBytes().coerceAtLeast(0L))
    }

    suspend fun queryTopAppsLast24h(): List<AppUsageEntry> = queryTopApps(days = 1)

    suspend fun queryTopApps(days: Int = 5): List<AppUsageEntry> = withContext(Dispatchers.IO) {
        if (!hasUsagePermission()) return@withContext emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager ?: return@withContext emptyList()
        val pm = context.packageManager
        val end = System.currentTimeMillis()
        val start = end - days.coerceIn(1, 30).toLong() * 24L * 3600L * 1000L
        val totals = HashMap<Int, Pair<Long, Long>>()

        val types = listOf(
            @Suppress("DEPRECATION") ConnectivityManager.TYPE_WIFI,
            @Suppress("DEPRECATION") ConnectivityManager.TYPE_MOBILE
        )
        types.forEach { netType ->
            runCatching {
                val stats = nsm.querySummary(netType, null, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val prev = totals[bucket.uid] ?: Pair(0L, 0L)
                    totals[bucket.uid] = Pair(prev.first + bucket.rxBytes, prev.second + bucket.txBytes)
                }
                stats.close()
            }
        }

        totals.entries.mapNotNull { (uid, pair) ->
            if (pair.first + pair.second <= 0L) return@mapNotNull null
            val pkgs = pm.getPackagesForUid(uid) ?: return@mapNotNull null
            val pkg = pkgs.firstOrNull() ?: return@mapNotNull null
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            AppUsageEntry(label, pkg, pair.first, pair.second)
        }.sortedByDescending { it.rxBytes + it.txBytes }.take(40)
    }
}
