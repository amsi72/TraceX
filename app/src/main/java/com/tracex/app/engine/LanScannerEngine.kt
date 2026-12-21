package com.tracex.app.engine

import android.content.Context
import android.net.wifi.WifiManager
import com.tracex.app.data.db.LanDeviceEntity
import com.tracex.app.data.oui.OuiLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class LanHostResult(
    val ip: String,
    val macAddress: String,
    val hostname: String,
    val vendor: String,
    val latencyMs: Long,
    val openPorts: List<Int>
)

object LanScannerEngine {
    private val probePorts = listOf(80, 443, 22, 445, 8080)

    suspend fun scanSubnet(
        cidrBaseIp: String,
        prefixLength: Int = 24,
        gatewayIp: String = "",
        gatewayBssid: String = "",
        localIp: String = "",
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        onHostFound: (LanHostResult) -> Unit = {}
    ): List<LanHostResult> = withContext(Dispatchers.IO) {
        val ips = generateHostIps(cidrBaseIp, prefixLength.coerceIn(22, 30))
        val total = ips.size
        if (total == 0) return@withContext emptyList()

        val semaphore = Semaphore(64)
        var scanned = 0
        val found = mutableListOf<LanHostResult>()

        coroutineScope {
            ips.map { ip ->
                async {
                    semaphore.withPermit {
                        val host = probeSingleIp(ip)
                        synchronized(found) {
                            scanned++
                            onProgress(scanned, total)
                            if (host != null) {
                                found.add(host)
                                onHostFound(host)
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        val arpMap = readArpAndNeighCache()
        val validGwMac = gatewayBssid.uppercase().takeIf { it.length == 17 && it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00" }

        found.map { h ->
            val nb = queryNetBiosInfo(h.ip)
            val resolvedMac = when {
                h.ip == gatewayIp && validGwMac != null -> validGwMac
                !nb?.second.isNullOrBlank() -> nb!!.second
                arpMap[h.ip] != null -> arpMap[h.ip]!!
                h.ip == localIp -> "Este dispositivo"
                else -> "Oculto pelo Android (sem ARP/NetBIOS)"
            }
            val resolvedName = when {
                !nb?.first.isNullOrBlank() -> nb!!.first
                h.ip == gatewayIp -> "Roteador / Gateway"
                h.ip == localIp -> "Este dispositivo"
                else -> h.hostname
            }
            val vendor = if (resolvedMac.length == 17 && resolvedMac.contains(":")) {
                OuiLookup.lookupVendor(resolvedMac)
            } else if (h.ip == localIp) {
                "Android local"
            } else {
                ""
            }
            h.copy(macAddress = resolvedMac, hostname = resolvedName, vendor = vendor)
        }.sortedBy { ipToLong(it.ip) }
    }

    // NetBIOS NBSTAT (UDP 137) extracts real MAC + Hostname even on Android 11-15
    private fun queryNetBiosInfo(ip: String): Pair<String, String>? {
        return runCatching {
            val req = byteArrayOf(
                0xA2.toByte(), 0x48, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x20, 0x43, 0x4B, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x00, 0x00, 0x21,
                0x00, 0x01
            )
            DatagramSocket().use { sock ->
                sock.soTimeout = 220
                val addr = InetAddress.getByName(ip)
                sock.send(DatagramPacket(req, req.size, addr, 137))
                val respBuf = ByteArray(512)
                val respPkt = DatagramPacket(respBuf, respBuf.size)
                sock.receive(respPkt)
                val len = respPkt.length
                if (len < 57) return@use null
                val numNames = respBuf[56].toInt() and 0xFF
                val name = if (numNames > 0 && len >= 57 + 15) {
                    String(respBuf, 57, 15, Charsets.US_ASCII).trim()
                } else ""
                val macOffset = 57 + (numNames * 18)
                val mac = if (len >= macOffset + 6) {
                    (0 until 6).joinToString(":") { i -> String.format("%02X", respBuf[macOffset + i].toInt() and 0xFF) }
                } else ""
                val cleanMac = if (mac == "00:00:00:00:00:00") "" else mac
                if (name.isBlank() && cleanMac.isBlank()) null else (name to cleanMac)
            }
        }.getOrNull()
    }

    private fun readArpAndNeighCache(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val arpFile = File("/proc/net/arp")
            if (arpFile.exists() && arpFile.canRead()) {
                arpFile.readLines().drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("""\s+"""))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3].uppercase()
                        if (mac != "00:00:00:00:00:00" && mac.length == 17) map[ip] = mac
                    }
                }
            }
        }
        if (map.isEmpty()) {
            runCatching {
                val proc = ProcessBuilder("ip", "neigh", "show").redirectErrorStream(true).start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                val macRegex = Regex("""([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}""")
                val ipRegex = Regex("""(\d{1,3}\.){3}\d{1,3}""")
                out.lineSequence().forEach { line ->
                    val ip = ipRegex.find(line)?.value
                    val mac = macRegex.find(line)?.value?.uppercase()
                    if (ip != null && mac != null && mac != "00:00:00:00:00:00") map[ip] = mac
                }
            }
        }
        return map
    }

    private fun probeSingleIp(ip: String): LanHostResult? {
        val start = System.currentTimeMillis()
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val reachable = runCatching { addr.isReachable(300) }.getOrDefault(false)
        val openPorts = mutableListOf<Int>()

        for (port in probePorts) {
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 160)
                    true
                }
            }.getOrDefault(false)
            if (ok) openPorts.add(port)
        }

        if (!reachable && openPorts.isEmpty()) return null
        val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        val hostName = runCatching { addr.canonicalHostName }.getOrDefault(ip)
        return LanHostResult(
            ip = ip,
            macAddress = "--",
            hostname = if (hostName == ip) "Dispositivo LAN" else hostName,
            vendor = "",
            latencyMs = latency,
            openPorts = openPorts
        )
    }

    fun toEntity(host: LanHostResult): LanDeviceEntity = LanDeviceEntity(
        macOrIp = if (host.macAddress.length == 17 && host.macAddress.contains(":")) host.macAddress else host.ip,
        ip = host.ip,
        hostname = host.hostname,
        vendor = host.vendor.ifBlank { "LAN" },
        lastSeen = System.currentTimeMillis(),
        isFavorite = false
    )

    fun generateHostIps(baseIp: String, prefix: Int): List<String> {
        val parts = baseIp.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return emptyList()
        val ipInt = (parts[0] shl 24) or (parts[1] shl 16) or (parts[2] shl 8) or parts[3]
        val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
        val network = ipInt and mask
        val broadcast = network or mask.inv()
        val maxHosts = (broadcast - network - 1).coerceAtMost(1022)
        if (maxHosts <= 0) return emptyList()
        return (1..maxHosts).map { offset ->
            val v = network + offset
            "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"
        }
    }

    private fun ipToLong(ip: String): Long {
        val p = ip.split(".").mapNotNull { it.toLongOrNull() }
        if (p.size != 4) return 0L
        return (p[0] shl 24) or (p[1] shl 16) or (p[2] shl 8) or p[3]
    }
}
