package com.tracex.app.engine

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUsageEntry(
    val uid: Int,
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

        fun accumulate(netType: Int, subscriberId: String?): Boolean {
            var readAny = false
            runCatching {
                val stats = nsm.querySummary(netType, subscriberId, start, end)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    readAny = true
                    val prev = totals[bucket.uid] ?: Pair(0L, 0L)
                    totals[bucket.uid] = Pair(prev.first + bucket.rxBytes, prev.second + bucket.txBytes)
                }
                stats.close()
            }
            return readAny
        }

        @Suppress("DEPRECATION")
        accumulate(ConnectivityManager.TYPE_WIFI, null)
        @Suppress("DEPRECATION")
        val mobOk = accumulate(ConnectivityManager.TYPE_MOBILE, null)
        if (!mobOk) {
            @Suppress("DEPRECATION")
            accumulate(ConnectivityManager.TYPE_MOBILE, "")
        }

        // Build UID -> (label, packageName) index from installed visible apps (enabled by <queries> MAIN/LAUNCHER)
        val uidAppMap = HashMap<Int, Pair<String, String>>()
        runCatching {
            val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            installed.forEach { ai ->
                if (!uidAppMap.containsKey(ai.uid)) {
                    val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName)
                    uidAppMap[ai.uid] = label to ai.packageName
                }
            }
        }

        totals.entries.mapNotNull { (uid, pair) ->
            if (pair.first + pair.second <= 0L) return@mapNotNull null
            when (uid) {
                NetworkStats.Bucket.UID_REMOVED -> AppUsageEntry(uid, "Apps removidos", "android.uid.removed", pair.first, pair.second)
                NetworkStats.Bucket.UID_TETHERING -> AppUsageEntry(uid, "Hotspot / Tethering", "android.uid.tethering", pair.first, pair.second)
                Process.SYSTEM_UID -> AppUsageEntry(uid, "Sistema Android", "android", pair.first, pair.second)
                0 -> AppUsageEntry(uid, "Kernel / OS", "android.kernel", pair.first, pair.second)
                else -> {
                    val fromMap = uidAppMap[uid]
                    if (fromMap != null) {
                        AppUsageEntry(uid, fromMap.first, fromMap.second, pair.first, pair.second)
                    } else {
                        val pkg = pm.getPackagesForUid(uid)?.firstOrNull()
                        if (pkg != null) {
                            val label = runCatching {
                                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                            }.getOrDefault(pkg)
                            AppUsageEntry(uid, label, pkg, pair.first, pair.second)
                        } else {
                            AppUsageEntry(uid, "App UID $uid", "uid.$uid", pair.first, pair.second)
                        }
                    }
                }
            }
        }.sortedByDescending { it.rxBytes + it.txBytes }.take(50)
    }
}
