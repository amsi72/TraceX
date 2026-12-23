package com.tracex.app.engine

import android.content.Context
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.LanDeviceEntity
import com.tracex.app.data.oui.OuiLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class LanHostResult(
    val ip: String,
    val hostname: String,
    val mac: String,
    val vendor: String,
    val isGateway: Boolean,
    val respondedPing: Boolean,
    val hasWeb: Boolean,
    val hasBonjour: Boolean,
    val hasIpv6: Boolean,
    val openPorts: List<Int>
)

data class LanScanProgress(
    val currentIp: String,
    val remainingCount: Int,
    val totalCount: Int,
    val hosts: List<LanHostResult>,
    val isFinished: Boolean
)

class LanScannerEngine(private val context: Context) {

    private val probePorts = listOf(80, 443, 22, 23, 21, 445, 554, 8080, 8443)

    fun scanSubnetFlow(localIp: String, gatewayIp: String, gatewayBssid: String): Flow<LanScanProgress> {
        val prefix = localIp.substringBeforeLast(".", "192.168.1")
        return scanCidrFlow("$prefix.0/24", localIp, gatewayIp, gatewayBssid)
    }

    fun scanCidrFlow(
        cidr: String,
        localIp: String = "",
        gatewayIp: String = "",
        gatewayBssid: String = ""
    ): Flow<LanScanProgress> = flow {
        val targets = expandCidr(cidr).take(512)
        val found = mutableListOf<LanHostResult>()
        val sem = Semaphore(48)
        var scanned = 0
        val dao = runCatching { AppDatabase.getInstance(context).lanDeviceDao() }.getOrNull()

        emit(LanScanProgress(localIp.ifBlank { cidr }, targets.size, targets.size, emptyList(), false))

        targets.chunked(24).forEach { chunk ->
            val chunkHits = coroutineScope {
                chunk.map { ip ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            probeHost(ip, ip == gatewayIp, gatewayBssid)
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            scanned += chunk.size
            found.addAll(chunkHits)
            chunkHits.forEach { h ->
                runCatching {
                    dao?.upsert(
                        LanDeviceEntity(
                            macOrIp = if (h.mac != "N/A") h.mac else h.ip,
                            ip = h.ip,
                            hostname = h.hostname,
                            vendor = h.vendor,
                            lastSeen = System.currentTimeMillis()
                        )
                    )
                }
            }
            val sorted = found.sortedBy { ipToLong(it.ip) }
            emit(
                LanScanProgress(
                    currentIp = localIp.ifBlank { cidr },
                    remainingCount = (targets.size - scanned).coerceAtLeast(0),
                    totalCount = targets.size,
                    hosts = sorted,
                    isFinished = scanned >= targets.size
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun probeHost(ip: String, isGateway: Boolean, gatewayBssid: String): LanHostResult? {
        val pingOk = runCatching {
            val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
                .start()
            p.inputStream.use { it.readBytes() }
            p.waitFor() == 0
        }.getOrDefault(false)

        val openPorts = mutableListOf<Int>()
        for (port in probePorts) {
            val open = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 160)
                    true
                }
            }.getOrDefault(false)
            if (open) openPorts.add(port)
        }

        if (!pingOk && openPorts.isEmpty() && !isGateway) return null

        val hostName = runCatching {
            val canonical = InetAddress.getByName(ip).canonicalHostName
            if (canonical != ip) canonical else ""
        }.getOrDefault("")

        val mac = if (isGateway && gatewayBssid.contains(":")) gatewayBssid else "N/A"
        val vendor = if (mac != "N/A") OuiLookup.lookup(mac) else "N/A"

        return LanHostResult(
            ip = ip,
            hostname = hostName,
            mac = mac,
            vendor = vendor,
            isGateway = isGateway,
            respondedPing = pingOk,
            hasWeb = openPorts.contains(80) || openPorts.contains(443) || openPorts.contains(8080) || openPorts.contains(8443),
            hasBonjour = hostName.endsWith(".local", ignoreCase = true) || openPorts.contains(5353),
            hasIpv6 = isGateway,
            openPorts = openPorts
        )
    }

    private fun expandCidr(cidr: String): List<String> {
        val parts = cidr.trim().split("/")
        val baseIp = parts.getOrNull(0).orEmpty()
        val prefix = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(22, 30) ?: 24
        val octets = baseIp.split(".").mapNotNull { it.toIntOrNull()?.coerceIn(0, 255) }
        if (octets.size != 4) return (1..254).map { "192.168.1.$it" }
        val ipInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val mask = -0x1 shl (32 - prefix)
        val network = ipInt and mask
        val broadcast = network or mask.inv()
        val list = mutableListOf<String>()
        var cur = network + 1
        while (cur < broadcast && list.size < 512) {
            list.add("${(cur ushr 24) and 0xFF}.${(cur ushr 16) and 0xFF}.${(cur ushr 8) and 0xFF}.${cur and 0xFF}")
            cur++
        }
        return list
    }

    private fun ipToLong(ip: String): Long {
        val p = ip.split(".").mapNotNull { it.toLongOrNull() }
        if (p.size != 4) return Long.MAX_VALUE
        return (p[0] shl 24) or (p[1] shl 16) or (p[2] shl 8) or p[3]
    }
}
