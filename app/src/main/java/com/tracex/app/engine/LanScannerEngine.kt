package com.tracex.app.engine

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
import java.net.NetworkInterface
import java.net.Socket

data class LanHostResult(
    val ip: String,
    val macAddress: String,
    val macSource: String,
    val hostname: String,
    val vendor: String,
    val latencyMs: Long,
    val openPorts: List<Int>
)

object LanScannerEngine {
    private val probePorts = listOf(80, 443, 22, 445, 8080, 53, 554, 9100)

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
        val localMac = readLocalInterfaceMac(localIp)
        val validGwMac = gatewayBssid.uppercase().takeIf { isValidMac(it) }

        coroutineScope {
            found.map { h ->
                async(Dispatchers.IO) {
                    val nb = queryNetBiosInfo(h.ip)
                    val snmpMac = if (nb?.second.isNullOrBlank() && arpMap[h.ip] == null && h.ip != gatewayIp) {
                        querySnmpMac(h.ip)
                    } else null

                    val (resolvedMac, source) = when {
                        h.ip == gatewayIp && validGwMac != null -> validGwMac to "BSSID"
                        !nb?.second.isNullOrBlank() && isValidMac(nb!!.second) -> nb.second to "NetBIOS"
                        snmpMac != null && isValidMac(snmpMac) -> snmpMac to "SNMP"
                        arpMap[h.ip] != null && isValidMac(arpMap[h.ip]!!) -> arpMap[h.ip]!! to "ARP"
                        h.ip == localIp && localMac != null -> localMac to "Local"
                        h.ip == localIp -> "Interface local" to "Android"
                        else -> "Bloqueado pelo Android 11+" to "Política SO"
                    }

                    val resolvedName = when {
                        !nb?.first.isNullOrBlank() -> nb!!.first
                        h.ip == gatewayIp -> "Roteador / Gateway"
                        h.ip == localIp -> "Este dispositivo"
                        h.hostname != "Dispositivo LAN" -> h.hostname
                        h.openPorts.contains(9100) -> "Impressora de Rede"
                        h.openPorts.contains(554) -> "Câmera IP / NVR"
                        h.openPorts.contains(445) -> "Computador / NAS (SMB)"
                        h.openPorts.contains(22) -> "Servidor Linux / SSH"
                        h.openPorts.contains(80) || h.openPorts.contains(443) -> "Dispositivo Web / IoT"
                        else -> "Dispositivo LAN"
                    }

                    val vendor = if (isValidMac(resolvedMac)) {
                        OuiLookup.lookupVendor(resolvedMac)
                    } else if (h.ip == localIp) {
                        android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
                    } else {
                        ""
                    }

                    h.copy(
                        macAddress = resolvedMac,
                        macSource = source,
                        hostname = resolvedName,
                        vendor = vendor
                    )
                }
            }.awaitAll()
        }.sortedBy { ipToLong(it.ip) }
    }

    private fun isValidMac(mac: String): Boolean {
        val m = mac.uppercase()
        return m.length == 17 && m.contains(":") && m != "00:00:00:00:00:00" && m != "02:00:00:00:00:00"
    }

    private fun readLocalInterfaceMac(localIp: String): String? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                val addrs = nif.inetAddresses
                var match = false
                while (addrs.hasMoreElements()) {
                    if (addrs.nextElement().hostAddress == localIp) {
                        match = true
                        break
                    }
                }
                if (match) {
                    val hw = nif.hardwareAddress ?: return null
                    if (hw.size == 6) {
                        val mac = hw.joinToString(":") { b -> String.format("%02X", b.toInt() and 0xFF) }
                        if (isValidMac(mac)) return mac
                    }
                }
            }
            null
        }.getOrNull()
    }

    // NetBIOS NBSTAT (UDP 137) — extracts real MAC + Hostname on Android 10-15 without root
    private fun queryNetBiosInfo(ip: String): Pair<String, String>? {
        val req = byteArrayOf(
            0xA2.toByte(), 0x48, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x20, 0x43, 0x4B, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x00, 0x00, 0x21,
            0x00, 0x01
        )
        repeat(2) {
            val res = runCatching {
                DatagramSocket().use { sock ->
                    sock.soTimeout = 350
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
                    val cleanMac = if (isValidMac(mac)) mac else ""
                    if (name.isBlank() && cleanMac.isBlank()) null else (name to cleanMac)
                }
            }.getOrNull()
            if (res != null) return res
        }
        return null
    }

    // SNMP v1 GETNEXT for ifPhysAddress (1.3.6.1.2.1.2.2.1.6) using community "public"
    private fun querySnmpMac(ip: String): String? {
        return runCatching {
            val pkt = byteArrayOf(
                0x30, 0x29, 0x02, 0x01, 0x00, 0x04, 0x06,
                0x70, 0x75, 0x62, 0x6C, 0x69, 0x63, // "public"
                0xA1.toByte(), 0x1C, 0x02, 0x04, 0x01, 0x02, 0x03, 0x04,
                0x02, 0x01, 0x00, 0x02, 0x01, 0x00, 0x30, 0x0E, 0x30, 0x0C,
                0x06, 0x08, 0x2B, 0x06, 0x01, 0x02, 0x01, 0x02, 0x02, 0x01, 0x06, 0x05, 0x00
            )
            DatagramSocket().use { sock ->
                sock.soTimeout = 250
                sock.send(DatagramPacket(pkt, pkt.size, InetAddress.getByName(ip), 161))
                val buf = ByteArray(256)
                val rp = DatagramPacket(buf, buf.size)
                sock.receive(rp)
                val len = rp.length
                for (i in 0 until len - 7) {
                    if (buf[i] == 0x04.toByte() && buf[i + 1] == 0x06.toByte()) {
                        val candidate = (0 until 6).joinToString(":") { j ->
                            String.format("%02X", buf[i + 2 + j].toInt() and 0xFF)
                        }
                        if (isValidMac(candidate)) return@use candidate
                    }
                }
                null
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
                        if (isValidMac(mac)) map[ip] = mac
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
                    if (ip != null && mac != null && isValidMac(mac)) map[ip] = mac
                }
            }
        }
        return map
    }

    private fun probeSingleIp(ip: String): LanHostResult? {
        val start = System.currentTimeMillis()
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val reachable = runCatching { addr.isReachable(280) }.getOrDefault(false)
        val openPorts = mutableListOf<Int>()

        for (port in probePorts) {
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 140)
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
            macSource = "",
            hostname = if (hostName == ip) "Dispositivo LAN" else hostName,
            vendor = "",
            latencyMs = latency,
            openPorts = openPorts
        )
    }

    fun toEntity(host: LanHostResult): LanDeviceEntity = LanDeviceEntity(
        macOrIp = if (isValidMac(host.macAddress)) host.macAddress else host.ip,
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
