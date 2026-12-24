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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Locale

data class LanHostResult(
    val ip: String,
    val hostname: String,
    val mac: String,
    val macSource: String = "",
    val vendor: String,
    val latencyMs: Long = 0L,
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
        val localMac = resolveLocalDeviceMac(localIp)
        val neighCache = mutableMapOf<String, String>()
        neighCache.putAll(readSafeNeighborTable())

        emit(LanScanProgress(localIp.ifBlank { cidr }, targets.size, targets.size, emptyList(), false))

        targets.chunked(24).forEach { chunk ->
            val chunkHits = coroutineScope {
                chunk.map { ip ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            probeHost(
                                ip = ip,
                                isLocal = ip == localIp,
                                localMac = localMac,
                                isGateway = ip == gatewayIp,
                                gatewayBssid = gatewayBssid,
                                neighMap = neighCache
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            // Refresh neighbor table safely once newly pinged hosts appear
            val updatedNeigh = readSafeNeighborTable()
            if (updatedNeigh.isNotEmpty()) {
                neighCache.putAll(updatedNeigh)
            }

            val enrichedHits = chunkHits.map { h ->
                if (h.mac == "N/D" && neighCache.containsKey(h.ip)) {
                    val m = neighCache[h.ip]!!
                    h.copy(mac = m, macSource = "Neighbor Cache", vendor = OuiLookup.lookup(m))
                } else {
                    h
                }
            }

            scanned += chunk.size
            found.addAll(enrichedHits)
            enrichedHits.forEach { h ->
                runCatching {
                    dao?.upsert(
                        LanDeviceEntity(
                            macOrIp = if (h.mac.contains(":")) h.mac else h.ip,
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

    private fun probeHost(
        ip: String,
        isLocal: Boolean,
        localMac: String?,
        isGateway: Boolean,
        gatewayBssid: String,
        neighMap: Map<String, String>
    ): LanHostResult? {
        val rttRegex = Regex("""time=([0-9.]+)""")
        var parsedRttMs: Long? = null
        val t0 = System.nanoTime()
        val pingOk = if (isLocal) {
            true
        } else {
            runCatching {
                val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                    .redirectErrorStream(true)
                    .start()
                try {
                    val out = p.inputStream.bufferedReader().readText()
                    val exit = p.waitFor()
                    if (exit == 0) {
                        parsedRttMs = rttRegex.find(out)?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()?.coerceAtLeast(1L)
                        true
                    } else false
                } finally {
                    runCatching { p.destroy() }
                }
            }.getOrDefault(false)
        }
        val latencyMs = parsedRttMs ?: ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)

        val portsToCheck = if (pingOk || isGateway || isLocal) probePorts else listOf(80, 443, 22, 445)
        val openPorts = mutableListOf<Int>()
        for (port in portsToCheck) {
            val open = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 140)
                    true
                }
            }.getOrDefault(false)
            if (open) openPorts.add(port)
        }

        if (!pingOk && openPorts.isEmpty() && !isGateway && !isLocal) return null

        // Multi-protocol real MAC & hostname resolution (zero /proc/net/arp usage)
        val nbResult = queryNetBiosNbstat(ip)
        val dnsName = runCatching {
            val canonical = InetAddress.getByName(ip).canonicalHostName
            if (canonical != ip) canonical else ""
        }.getOrDefault("")

        val hostName = when {
            !nbResult?.first.isNullOrBlank() -> nbResult!!.first
            dnsName.isNotBlank() -> dnsName
            isLocal -> android.os.Build.MODEL ?: "Este dispositivo"
            isGateway -> "Gateway"
            else -> ""
        }

        val normalizedBssid = gatewayBssid.trim().uppercase(Locale.US)
        val (resolvedMac, macSource) = when {
            isGateway && isValidMac(normalizedBssid) -> normalizedBssid to "Wi-Fi BSSID"
            isLocal && !localMac.isNullOrBlank() -> localMac to "Interface Local"
            !nbResult?.second.isNullOrBlank() -> nbResult!!.second to "NetBIOS NBSTAT"
            neighMap.containsKey(ip) -> neighMap[ip]!! to "Neighbor Cache"
            else -> "N/D" to "Android 11+ OS"
        }

        val vendor = if (isValidMac(resolvedMac)) OuiLookup.lookup(resolvedMac) else "N/D"

        return LanHostResult(
            ip = ip,
            hostname = hostName,
            mac = resolvedMac,
            macSource = macSource,
            vendor = vendor,
            latencyMs = latencyMs,
            isGateway = isGateway,
            respondedPing = pingOk,
            hasWeb = openPorts.contains(80) || openPorts.contains(443) || openPorts.contains(8080) || openPorts.contains(8443),
            hasBonjour = hostName.endsWith(".local", ignoreCase = true),
            hasIpv6 = isLocal,
            openPorts = openPorts
        )
    }

    private fun queryNetBiosNbstat(ip: String): Pair<String, String>? {
        return runCatching {
            val request = byteArrayOf(
                0x81.toByte(), 0x94.toByte(), 0x00, 0x00,
                0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x20,
                0x43, 0x4B,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x00,
                0x00, 0x21,
                0x00, 0x01
            )
            DatagramSocket().use { socket ->
                socket.soTimeout = 240
                val addr = InetAddress.getByName(ip)
                socket.send(DatagramPacket(request, request.size, addr, 137))
                val buf = ByteArray(512)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                val len = resp.length
                if (len < 63) return@runCatching null
                val numNames = buf[56].toInt() and 0xFF
                var name = ""
                if (numNames > 0 && 57 + 15 <= len) {
                    name = String(buf, 57, 15, Charsets.US_ASCII).trim()
                }
                val macOffset = 57 + numNames * 18
                val mac = if (macOffset + 6 <= len) {
                    val m = (0 until 6).joinToString(":") { i ->
                        "%02X".format(buf[macOffset + i].toInt() and 0xFF)
                    }
                    if (isValidMac(m)) m else ""
                } else ""
                if (name.isBlank() && mac.isBlank()) null else Pair(name, mac)
            }
        }.getOrNull()
    }

    private fun readSafeNeighborTable(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val proc = ProcessBuilder("/system/bin/ip", "neigh", "show")
                .redirectErrorStream(true)
                .start()
            val out = try {
                val t = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                t
            } finally {
                runCatching { proc.destroy() }
            }
            val macRegex = Regex("""([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})""")
            val ipRegex = Regex("""^(\d{1,3}(?:\.\d{1,3}){3})\s""")
            out.lines().forEach { line ->
                val ipMatch = ipRegex.find(line.trim()) ?: return@forEach
                val macMatch = macRegex.find(line) ?: return@forEach
                val mac = macMatch.groupValues[1].uppercase(Locale.US)
                if (isValidMac(mac)) {
                    map[ipMatch.groupValues[1]] = mac
                }
            }
        }
        return map
    }

    private fun resolveLocalDeviceMac(localIp: String): String? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses.toList()
                val matchesIp = localIp.isBlank() || addrs.any { it.hostAddress == localIp }
                if (!matchesIp && !iface.name.startsWith("wlan")) continue
                val hw = iface.hardwareAddress
                if (hw != null && hw.size == 6) {
                    val m = hw.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
                    if (isValidMac(m)) return@runCatching m
                }
                for (a in addrs) {
                    if (a is Inet6Address && a.isLinkLocalAddress) {
                        val b = a.address
                        if (b.size == 16 && (b[11].toInt() and 0xFF) == 0xFF && (b[12].toInt() and 0xFF) == 0xFE) {
                            val macBytes = byteArrayOf(
                                (b[8].toInt() xor 0x02).toByte(),
                                b[9], b[10], b[13], b[14], b[15]
                            )
                            val m = macBytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
                            if (isValidMac(m)) return@runCatching m
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun isValidMac(mac: String): Boolean {
        val u = mac.trim().uppercase(Locale.US)
        if (!Regex("""^([0-9A-F]{2}:){5}[0-9A-F]{2}$""").matches(u)) return false
        return u != "00:00:00:00:00:00" && u != "02:00:00:00:00:00" && u != "FF:FF:FF:FF:FF:FF"
    }

    private fun expandCidr(cidr: String): List<String> {
        val parts = cidr.trim().split("/")
        val baseIp = parts.getOrNull(0).orEmpty()
        val prefix = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(16, 32) ?: 24
        val octets = baseIp.split(".").mapNotNull { it.toLongOrNull()?.coerceIn(0L, 255L) }
        if (octets.size != 4) return (1..254).map { "192.168.1.$it" }
        val ipLong = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        if (prefix == 32) return listOf(baseIp)
        val mask = (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val network = ipLong and mask
        val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
        val list = mutableListOf<String>()
        var cur = if (prefix == 31) network else network + 1L
        val limit = if (prefix == 31) broadcast else broadcast - 1L
        while (cur <= limit && list.size < 512) {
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
