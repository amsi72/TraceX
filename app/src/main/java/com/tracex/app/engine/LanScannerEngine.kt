package com.tracex.app.engine

import android.content.Context
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.LanDeviceEntity
import com.tracex.app.data.oui.OuiLookup
import com.tracex.app.shizuku.NeighborEntry
import com.tracex.app.shizuku.ShizukuManager
import com.tracex.app.shizuku.ShizukuStatus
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
    val hasUpnp: Boolean = false,
    val hasBonjour: Boolean,
    val hasIpv6: Boolean,
    val openPorts: List<Int>
)

data class LanScanProgress(
    val currentIp: String,
    val remainingCount: Int,
    val totalCount: Int,
    val hosts: List<LanHostResult>,
    val isFinished: Boolean,
    val shizukuUsed: Boolean = false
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
        val targetSet = targets.toSet()
        val foundByIp = linkedMapOf<String, LanHostResult>()
        val sem = Semaphore(48)
        var scanned = 0
        val dao = runCatching { AppDatabase.getInstance(context).lanDeviceDao() }.getOrNull()

        val shizukuReady = ShizukuManager.refreshStatus(context) == ShizukuStatus.READY
        val shizukuLinkMacs = if (shizukuReady) ShizukuManager.queryLocalInterfaceMacs(context) else emptyMap()
        val localMac = shizukuLinkMacs.entries
            .firstOrNull { it.key.startsWith("wlan") || it.key.startsWith("eth") }?.value
            ?: resolveLocalDeviceMac(localIp)

        val neighEntries = mutableMapOf<String, NeighborEntry>()
        if (shizukuReady) {
            neighEntries.putAll(ShizukuManager.queryNeighbors(context))
        }
        readSafeNeighborTable().forEach { (ip, mac) ->
            neighEntries.putIfAbsent(ip, NeighborEntry(ip, mac, "wlan0", "REACHABLE"))
        }
        var shizukuUsed = shizukuReady && (neighEntries.isNotEmpty() || shizukuLinkMacs.isNotEmpty())

        // Fast parallel discovery for Net Analyzer badges: U (UPnP/SSDP), B (Bonjour/mDNS), 6 (IPv6)
        val (upnpIps, bonjourIps, ipv6Macs) = coroutineScope {
            val uDef = async(Dispatchers.IO) { discoverUpnpIps() }
            val bDef = async(Dispatchers.IO) { discoverMdnsIps() }
            val v6Def = async(Dispatchers.IO) { readIpv6NeighborMacs() }
            Triple(uDef.await(), bDef.await(), v6Def.await())
        }

        emit(
            LanScanProgress(
                currentIp = localIp.ifBlank { cidr },
                remainingCount = targets.size,
                totalCount = targets.size,
                hosts = emptyList(),
                isFinished = false,
                shizukuUsed = shizukuUsed
            )
        )

        targets.chunked(24).forEach { chunk ->
            // Fire quick UDP/137 nudges first to force kernel ARP resolution on silent LAN devices
            coroutineScope {
                chunk.map { ip ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            triggerArpNudge(ip)
                        }
                    }
                }.awaitAll()
            }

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
                                neighMap = neighEntries,
                                shizukuActive = shizukuReady,
                                upnpIps = upnpIps,
                                bonjourIps = bonjourIps,
                                ipv6Macs = ipv6Macs
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            // Refresh Shizuku + local neighbor table after probing this chunk
            if (shizukuReady) {
                val fresh = ShizukuManager.queryNeighbors(context)
                if (fresh.isNotEmpty()) {
                    neighEntries.putAll(fresh)
                    shizukuUsed = true
                }
            }
            readSafeNeighborTable().forEach { (ip, mac) ->
                neighEntries.putIfAbsent(ip, NeighborEntry(ip, mac, "wlan0", "REACHABLE"))
            }

            chunkHits.forEach { h ->
                val enriched = enrichWithNeighbor(h, neighEntries, shizukuReady).let { eh ->
                    eh.copy(
                        hasIpv6 = eh.hasIpv6 || (eh.mac.contains(":") && eh.mac.uppercase(Locale.US) in ipv6Macs)
                    )
                }
                foundByIp[enriched.ip] = enriched
            }

            // Include silent LAN devices present in the kernel ARP/neighbor table (firewalled phones/TVs/IoT)
            neighEntries.values
                .filter { it.ip in targetSet && it.state != "FAILED" && it.state != "INCOMPLETE" }
                .forEach { entry ->
                    val existing = foundByIp[entry.ip]
                    if (existing == null) {
                        val dnsName = runCatching {
                            val c = InetAddress.getByName(entry.ip).canonicalHostName
                            if (c != entry.ip) c else ""
                        }.getOrDefault("")
                        val isGw = entry.ip == gatewayIp
                        val isLoc = entry.ip == localIp
                        val mac = if (isGw && isValidMac(gatewayBssid)) gatewayBssid.uppercase(Locale.US) else entry.mac
                        val src = if (shizukuReady) "Shizuku ARP (${entry.state})" else "Neighbor Cache"
                        foundByIp[entry.ip] = LanHostResult(
                            ip = entry.ip,
                            hostname = dnsName.ifBlank { if (isGw) "Gateway" else if (isLoc) android.os.Build.MODEL ?: "Este dispositivo" else "" },
                            mac = mac,
                            macSource = src,
                            vendor = OuiLookup.lookup(mac),
                            latencyMs = 1L,
                            isGateway = isGw,
                            respondedPing = false,
                            hasWeb = false,
                            hasUpnp = entry.ip in upnpIps,
                            hasBonjour = entry.ip in bonjourIps || dnsName.endsWith(".local", ignoreCase = true),
                            hasIpv6 = isLoc || mac.uppercase(Locale.US) in ipv6Macs,
                            openPorts = emptyList()
                        )
                    } else if (!existing.mac.contains(":")) {
                        foundByIp[entry.ip] = enrichWithNeighbor(existing, neighEntries, shizukuReady)
                    }
                }

            // Re-enrich all previously found hosts if newly resolved in neighbor cache
            foundByIp.keys.toList().forEach { ip ->
                val cur = foundByIp[ip] ?: return@forEach
                if (!cur.mac.contains(":") && neighEntries.containsKey(ip)) {
                    foundByIp[ip] = enrichWithNeighbor(cur, neighEntries, shizukuReady)
                }
            }

            scanned += chunk.size
            val sorted = foundByIp.values.sortedBy { ipToLong(it.ip) }
            sorted.forEach { h ->
                runCatching {
                    val key = if (h.mac.contains(":")) h.mac else h.ip
                    val existing = dao?.getByKey(key) ?: if (key != h.ip) dao?.getByKey(h.ip) else null
                    dao?.upsert(
                        LanDeviceEntity(
                            macOrIp = key,
                            ip = h.ip,
                            hostname = h.hostname.ifBlank { existing?.hostname.orEmpty() },
                            vendor = h.vendor.takeIf { it != "Desconhecido" && it != "N/D" } ?: existing?.vendor ?: h.vendor,
                            lastSeen = System.currentTimeMillis(),
                            isFavorite = existing?.isFavorite ?: false,
                            customName = existing?.customName,
                            customIcon = existing?.customIcon
                        )
                    )
                }
            }
            emit(
                LanScanProgress(
                    currentIp = localIp.ifBlank { cidr },
                    remainingCount = (targets.size - scanned).coerceAtLeast(0),
                    totalCount = targets.size,
                    hosts = sorted,
                    isFinished = scanned >= targets.size,
                    shizukuUsed = shizukuUsed
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun enrichWithNeighbor(
        host: LanHostResult,
        neighMap: Map<String, NeighborEntry>,
        shizukuReady: Boolean
    ): LanHostResult {
        if (host.mac.contains(":")) return host
        val entry = neighMap[host.ip] ?: return host
        return host.copy(
            mac = entry.mac,
            macSource = if (shizukuReady) "Shizuku ARP" else "Neighbor Cache",
            vendor = OuiLookup.lookup(entry.mac)
        )
    }

    private fun triggerArpNudge(ip: String) {
        runCatching {
            DatagramSocket().use { s ->
                val addr = InetAddress.getByName(ip)
                val tiny = byteArrayOf(0x00)
                s.send(DatagramPacket(tiny, tiny.size, addr, 137))
            }
        }
    }

    private fun probeHost(
        ip: String,
        isLocal: Boolean,
        localMac: String?,
        isGateway: Boolean,
        gatewayBssid: String,
        neighMap: Map<String, NeighborEntry>,
        shizukuActive: Boolean,
        upnpIps: Set<String> = emptySet(),
        bonjourIps: Set<String> = emptySet(),
        ipv6Macs: Set<String> = emptySet()
    ): LanHostResult? {
        val rttRegex = Regex("""time=([0-9.]+)""")
        var parsedRttMs: Long? = null
        val pingOk = if (isLocal) {
            parsedRttMs = 1L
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

        val portsToCheck = if (pingOk || isGateway || isLocal || neighMap.containsKey(ip)) probePorts else listOf(80, 443, 22, 445)
        val openPorts = mutableListOf<Int>()
        var fastestTcpMs: Long? = null
        for (port in portsToCheck) {
            val tTcp = System.nanoTime()
            val open = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 140)
                    true
                }
            }.getOrDefault(false)
            if (open) {
                val elapsed = ((System.nanoTime() - tTcp) / 1_000_000L).coerceAtLeast(1L)
                if (fastestTcpMs == null || elapsed < fastestTcpMs!!) fastestTcpMs = elapsed
                openPorts.add(port)
            }
        }

        val inNeigh = neighMap.containsKey(ip) && neighMap[ip]?.state !in setOf("FAILED", "INCOMPLETE")

        // Filter VPN phantom hosts: if Shizuku ARP table is active with real entries,
        // a host that failed ICMP ping AND is absent from the kernel ARP table is a VPN artifact
        if (!pingOk && !isGateway && !isLocal && !inNeigh) {
            if (openPorts.isEmpty()) return null
            if (shizukuActive && neighMap.isNotEmpty()) return null
        }

        val latencyMs = parsedRttMs ?: fastestTcpMs ?: 1L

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
        val neighEntry = neighMap[ip]
        val (resolvedMac, macSource) = when {
            isGateway && isValidMac(normalizedBssid) -> normalizedBssid to "Wi-Fi BSSID"
            isLocal && !localMac.isNullOrBlank() -> localMac to if (shizukuActive) "Shizuku Link" else "Interface Local"
            neighEntry != null && isValidMac(neighEntry.mac) -> neighEntry.mac to (if (shizukuActive) "Shizuku ARP" else "Neighbor Cache")
            !nbResult?.second.isNullOrBlank() -> nbResult!!.second to "NetBIOS NBSTAT"
            else -> "N/D" to "Android 11+ (Ative Shizuku)"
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
            hasUpnp = ip in upnpIps,
            hasBonjour = ip in bonjourIps || hostName.endsWith(".local", ignoreCase = true),
            hasIpv6 = isLocal || (isValidMac(resolvedMac) && resolvedMac.uppercase(Locale.US) in ipv6Macs),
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
                socket.soTimeout = 220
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

    private fun discoverUpnpIps(): Set<String> {
        val found = mutableSetOf<String>()
        runCatching {
            val query = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\n" +
                    "ST: ssdp:all\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
            DatagramSocket().use { socket ->
                socket.soTimeout = 350
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(query, query.size, group, 1900))
                val buf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + 950L
                while (System.currentTimeMillis() < deadline) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(pkt)
                        pkt.address?.hostAddress?.let { found.add(it) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
        return found
    }

    private fun discoverMdnsIps(): Set<String> {
        val found = mutableSetOf<String>()
        runCatching {
            // Minimal DNS-SD PTR query for _services._dns-sd._udp.local
            val query = byteArrayOf(
                0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                9, '_'.code.toByte(), 's'.code.toByte(), 'e'.code.toByte(), 'r'.code.toByte(),
                'v'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(),
                7, '_'.code.toByte(), 'd'.code.toByte(), 'n'.code.toByte(), 's'.code.toByte(),
                '-'.code.toByte(), 's'.code.toByte(), 'd'.code.toByte(),
                4, '_'.code.toByte(), 'u'.code.toByte(), 'd'.code.toByte(), 'p'.code.toByte(),
                5, 'l'.code.toByte(), 'o'.code.toByte(), 'c'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(),
                0x00, 0x00, 0x0C, 0x00, 0x01
            )
            DatagramSocket().use { socket ->
                socket.soTimeout = 350
                val group = InetAddress.getByName("224.0.0.251")
                socket.send(DatagramPacket(query, query.size, group, 5353))
                val buf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + 850L
                while (System.currentTimeMillis() < deadline) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(pkt)
                        pkt.address?.hostAddress?.let { found.add(it) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
        return found
    }

    private fun readIpv6NeighborMacs(): Set<String> {
        val macs = mutableSetOf<String>()
        runCatching {
            val proc = ProcessBuilder("/system/bin/ip", "-6", "neigh", "show")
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
            out.lines().forEach { line ->
                if (!line.contains("FAILED") && !line.contains("INCOMPLETE")) {
                    macRegex.find(line)?.groupValues?.get(1)?.uppercase(Locale.US)?.let { m ->
                        if (isValidMac(m)) macs.add(m)
                    }
                }
            }
        }
        return macs
    }
}
