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
            NetworkStats.Bucket.UID_REMOVED -> return "Apps removidos" to "Pacote desinstalado"
            NetworkStats.Bucket.UID_TETHERING -> return "Roteador Wi-Fi / Tethering" to "Compartilhamento de rede"
            NetworkStats.Bucket.UID_ALL -> return "Todo o tráfego" to "Agregado"
            Process.SYSTEM_UID, 1000 -> return "Sistema Android" to "android.uid.system"
            0 -> return "Kernel / Root do sistema" to "uid.0"
            1001 -> return "Telefonia / Rádio" to "android.uid.phone"
            1010 -> return "Serviço Wi-Fi" to "android.uid.wifi"
            1013 -> return "Servidor de mídia" to "android.uid.media"
            1017 -> return "Segurança / Keystore" to "android.uid.keystore"
            1021 -> return "Serviço GPS" to "android.uid.gps"
            1051 -> return "Resolvedor DNS do sistema" to "android.uid.dns"
            1073 -> return "Conectividade de rede" to "android.uid.networkstack"
        }

        val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
        if (!pkgs.isNullOrEmpty()) {
            val resolvedLabels = pkgs.mapNotNull { pkg ->
                runCatching {
                    val info = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                    val label = pm.getApplicationLabel(info).toString().trim()
                    if (label.isNotBlank()) label to pkg else null
                }.getOrNull()
            }
            val primary = resolvedLabels.firstOrNull { it.first != it.second } ?: resolvedLabels.firstOrNull()
            if (primary != null) {
                val extraCount = pkgs.size - 1
                val sub = if (extraCount > 0) "${primary.second} (+$extraCount)" else primary.second
                return primary.first to sub
            }
            val firstPkg = pkgs.first()
            val readable = firstPkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            return readable to firstPkg
        }

        val nameForUid = runCatching { pm.getNameForUid(uid) }.getOrNull()
        if (!nameForUid.isNullOrBlank()) {
            val clean = nameForUid.substringBefore(':')
            val readable = clean.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            return readable to clean
        }

        return if (uid < 10000) "Serviço interno do sistema" to "UID $uid" else "App não identificado" to "UID $uid"
    }

    suspend fun queryLast30Days(
        context: Context,
        wifi: Boolean
    ): List<AppNetworkUsage> {
        val end = System.currentTimeMillis()
        val start = end - (30L * 24L * 60L * 60L * 1000L)
        return queryRange(context, wifi, start, end)
    }

    suspend fun queryRange(
        context: Context,
        wifi: Boolean,
        startMs: Long,
        endMs: Long
    ): List<AppNetworkUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess(context)) return@withContext emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext emptyList()
        val pm = context.packageManager

        val end = endMs.coerceAtLeast(startMs + 60_000L)
        val start = startMs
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
