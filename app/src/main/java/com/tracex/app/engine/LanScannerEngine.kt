package com.tracex.app.engine

import android.content.Context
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

    private val probePorts = listOf(80, 443, 22, 23, 21, 445, 8080)

    fun scanSubnetFlow(localIp: String, gatewayIp: String, gatewayBssid: String): Flow<LanScanProgress> = flow {
        val prefix = localIp.substringBeforeLast(".", "192.168.1")
        val targets = (1..254).map { "$prefix.$it" }
        val found = mutableListOf<LanHostResult>()
        val sem = Semaphore(48)
        var scanned = 0

        emit(LanScanProgress(localIp, targets.size, targets.size, emptyList(), false))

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
            val sorted = found.sortedBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
            emit(
                LanScanProgress(
                    currentIp = localIp,
                    remainingCount = (targets.size - scanned).coerceAtLeast(0),
                    totalCount = targets.size,
                    hosts = sorted,
                    isFinished = scanned >= targets.size
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun probeHost(ip: String, isGateway: Boolean, gatewayBssid: String): LanHostResult? {
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val pingOk = runCatching { addr.isReachable(280) }.getOrDefault(false)
        val openPorts = mutableListOf<Int>()

        for (port in probePorts) {
            val open = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 180)
                    true
                }
            }.getOrDefault(false)
            if (open) openPorts.add(port)
        }

        if (!pingOk && openPorts.isEmpty() && !isGateway) return null

        val hostName = runCatching {
            val canonical = addr.canonicalHostName
            if (canonical != ip) canonical else ""
        }.getOrDefault("")

        val mac = if (isGateway && gatewayBssid.contains(":")) gatewayBssid else "N/A"
        val vendor = OuiLookup.lookup(mac)

        return LanHostResult(
            ip = ip,
            hostname = hostName,
            mac = mac,
            vendor = vendor,
            isGateway = isGateway,
            respondedPing = pingOk,
            hasWeb = openPorts.contains(80) || openPorts.contains(443) || openPorts.contains(8080),
            hasBonjour = hostName.endsWith(".local", ignoreCase = true),
            hasIpv6 = isGateway,
            openPorts = openPorts
        )
    }
}
