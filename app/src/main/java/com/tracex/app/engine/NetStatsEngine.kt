package com.tracex.app.engine

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppNetworkUsage(
    val uid: Int,
    val appName: String,
    val packageName: String,
    val rxBytes: Long,
    val txBytes: Long
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

object NetStatsEngine {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun resolveFriendlyUid(pm: PackageManager, uid: Int): Pair<String, String> {
        when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> return "Apps removidos" to "removed"
            NetworkStats.Bucket.UID_TETHERING -> return "Roteador Wi-Fi / Tethering" to "tethering"
            NetworkStats.Bucket.UID_ALL -> return "Todo o tráfego" to "all"
            Process.SYSTEM_UID, 1000 -> return "Sistema Android" to "android.system"
            0 -> return "Kernel / Root do sistema" to "system.root"
            1001 -> return "Telefonia / Rádio" to "android.phone"
            1010 -> return "Serviço Wi-Fi" to "android.wifi"
            1013 -> return "Servidor de mídia" to "android.media"
            1017 -> return "Segurança / Keystore" to "android.keystore"
            1021 -> return "Serviço GPS" to "android.gps"
            1051 -> return "Resolvedor DNS do sistema" to "android.dns"
            1073 -> return "Conectividade de rede" to "android.networkstack"
        }
        val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
        if (!pkgs.isNullOrEmpty()) {
            val bestLabel = pkgs.firstNotNullOfOrNull { pkg ->
                runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() && it != pkg }
                }.getOrNull()
            }
            val firstPkg = pkgs.first()
            if (bestLabel != null) return bestLabel to firstPkg
            val fallbackName = firstPkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            return "$fallbackName ($firstPkg)" to firstPkg
        }
        return if (uid < 10000) "Serviço interno do sistema" to "uid.$uid" else "Aplicativo do sistema" to "uid.$uid"
    }

    suspend fun queryLast30Days(
        context: Context,
        wifi: Boolean
    ): List<AppNetworkUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess(context)) return@withContext emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext emptyList()
        val pm = context.packageManager

        val end = System.currentTimeMillis()
        val start = end - (30L * 24L * 60L * 60L * 1000L)
        @Suppress("DEPRECATION")
        val type = if (wifi) ConnectivityManager.TYPE_WIFI else ConnectivityManager.TYPE_MOBILE

        val totals = mutableMapOf<Int, Pair<Long, Long>>()
        runCatching {
            val stats = nsm.querySummary(type, null, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val prev = totals[uid] ?: (0L to 0L)
                totals[uid] = (prev.first + bucket.rxBytes) to (prev.second + bucket.txBytes)
            }
            stats.close()
        }

        totals.entries
            .filter { it.value.first + it.value.second > 0L }
            .map { (uid, rxTx) ->
                val (label, pkg) = resolveFriendlyUid(pm, uid)
                AppNetworkUsage(
                    uid = uid,
                    appName = label,
                    packageName = pkg,
                    rxBytes = rxTx.first,
                    txBytes = rxTx.second
                )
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
