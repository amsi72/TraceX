package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.random.Random

enum class DnsReputationStatus {
    SUCCESS,
    BLOCKED,
    ERROR
}

data class DnsReputationService(
    val name: String,
    val badge: String,
    val badgeColorHex: Long,
    val serverIp: String,
    val webUrl: String
)

data class DnsReputationResult(
    val service: DnsReputationService,
    val status: DnsReputationStatus,
    val resolvedIp: String = "",
    val detail: String = ""
)

object DnsReputationEngine {
    val services = listOf(
        DnsReputationService("AdGuard DNS (Default)", "AG", 0xFF67B279, "94.140.14.14", "https://adguard-dns.io/"),
        DnsReputationService("AdGuard DNS (Family)", "AG", 0xFF4CAF50, "94.140.14.15", "https://adguard-dns.io/"),
        DnsReputationService("CleanBrowsing (Security)", "CB", 0xFFE67E22, "185.228.168.9", "https://cleanbrowsing.org/"),
        DnsReputationService("CleanBrowsing (Family)", "CB", 0xFFD35400, "185.228.168.168", "https://cleanbrowsing.org/"),
        DnsReputationService("Comodo Secure DNS", "C", 0xFFE53935, "8.26.56.26", "https://www.comodo.com/secure-dns/"),
        DnsReputationService("Quad9", "Q9", 0xFF2196F3, "9.9.9.9", "https://www.quad9.net/"),
        DnsReputationService("Cloudflare Security", "CF", 0xFFF38020, "1.1.1.2", "https://one.one.one.one/"),
        DnsReputationService("Cloudflare Family", "CF", 0xFFFF9800, "1.1.1.3", "https://one.one.one.one/"),
        DnsReputationService("OpenDNS", "O", 0xFFFF6D00, "208.67.222.222", "https://www.opendns.com/"),
        DnsReputationService("OpenDNS FamilyShield", "OF", 0xFFEF6C00, "208.67.222.123", "https://www.opendns.com/"),
        DnsReputationService("NeuStar Ultra DNS (Threat)", "NS", 0xFF607D8B, "156.154.70.2", "https://www.home.neustar/"),
        DnsReputationService("NeuStar Ultra DNS (Family)", "NS", 0xFF455A64, "156.154.70.3", "https://www.home.neustar/"),
        DnsReputationService("Yandex Safe", "Y", 0xFFD50000, "77.88.8.88", "https://dns.yandex.com/"),
        DnsReputationService("Yandex Family", "Y", 0xFFC51162, "77.88.8.7", "https://dns.yandex.com/"),
        DnsReputationService("Control D Malware", "CD", 0xFF7E57C2, "76.76.2.1", "https://controld.com/free-dns")
    )

    private val knownBlockIps = setOf(
        "0.0.0.0", "127.0.0.1", "127.0.0.2",
        "94.140.14.33", "94.140.14.35",
        "185.228.168.10", "185.228.168.11",
        "146.112.61.104", "146.112.61.105", "146.112.61.106", "146.112.61.107", "146.112.61.108", "146.112.61.109", "146.112.61.110",
        "213.180.193.250", "93.158.134.250",
        "156.154.112.1", "156.154.113.1"
    )

    suspend fun checkDomain(rawDomain: String): List<DnsReputationResult> = withContext(Dispatchers.IO) {
        val domain = rawDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
        if (domain.isBlank()) return@withContext emptyList()

        coroutineScope {
            services.map { svc ->
                async {
                    querySingleServer(domain, svc)
                }
            }.awaitAll()
        }
    }

    private fun querySingleServer(domain: String, svc: DnsReputationService): DnsReputationResult {
        return runCatching {
            val packet = buildDnsAQuery(domain)
            DatagramSocket().use { socket ->
                socket.soTimeout = 2600
                val addr = InetAddress.getByName(svc.serverIp)
                socket.send(DatagramPacket(packet, packet.size, addr, 53))
                val recvBuf = ByteArray(512)
                val recv = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(recv)
                parseDnsAResponse(recvBuf, recv.length, svc)
            }
        }.getOrElse { err ->
            DnsReputationResult(
                service = svc,
                status = DnsReputationStatus.ERROR,
                detail = err.localizedMessage ?: "Timeout"
            )
        }
    }

    private fun buildDnsAQuery(domain: String): ByteArray {
        val out = ByteArrayOutputStream()
        val id = Random.nextInt(1, 65535)
        out.write((id shr 8) and 0xFF)
        out.write(id and 0xFF)
        // Flags: RD = 1
        out.write(0x01); out.write(0x00)
        // QDCOUNT = 1
        out.write(0x00); out.write(0x01)
        // ANCOUNT, NSCOUNT, ARCOUNT = 0
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        for (label in domain.split(".")) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            if (bytes.isEmpty() || bytes.size > 63) continue
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // terminator
        // QTYPE = A (1)
        out.write(0x00); out.write(0x01)
        // QCLASS = IN (1)
        out.write(0x00); out.write(0x01)
        return out.toByteArray()
    }

    private fun parseDnsAResponse(buf: ByteArray, len: Int, svc: DnsReputationService): DnsReputationResult {
        if (len < 12) return DnsReputationResult(svc, DnsReputationStatus.ERROR, detail = "Short packet")
        val rcode = buf[3].toInt() and 0x0F
        val anCount = ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)

        if (rcode == 3 || rcode == 5) {
            return DnsReputationResult(svc, DnsReputationStatus.BLOCKED, detail = "RCODE $rcode")
        }
        if (rcode != 0) {
            return DnsReputationResult(svc, DnsReputationStatus.ERROR, detail = "RCODE $rcode")
        }
        if (anCount == 0) {
            return DnsReputationResult(svc, DnsReputationStatus.BLOCKED, detail = "No A record")
        }

        // Skip question section
        var idx = 12
        val qdCount = ((buf[4].toInt() and 0xFF) shl 8) or (buf[5].toInt() and 0xFF)
        repeat(qdCount) {
            while (idx < len) {
                val l = buf[idx].toInt() and 0xFF
                if (l == 0) {
                    idx++
                    break
                }
                if ((l and 0xC0) == 0xC0) {
                    idx += 2
                    break
                }
                idx += l + 1
            }
            idx += 4 // QTYPE + QCLASS
        }

        val ips = mutableListOf<String>()
        repeat(anCount) {
            if (idx >= len) return@repeat
            // Skip name
            while (idx < len) {
                val l = buf[idx].toInt() and 0xFF
                if (l == 0) {
                    idx++
                    break
                }
                if ((l and 0xC0) == 0xC0) {
                    idx += 2
                    break
                }
                idx += l + 1
            }
            if (idx + 10 > len) return@repeat
            val type = ((buf[idx].toInt() and 0xFF) shl 8) or (buf[idx + 1].toInt() and 0xFF)
            val rdLength = ((buf[idx + 8].toInt() and 0xFF) shl 8) or (buf[idx + 9].toInt() and 0xFF)
            idx += 10
            if (type == 1 && rdLength == 4 && idx + 4 <= len) {
                val ip = "${buf[idx].toInt() and 0xFF}.${buf[idx + 1].toInt() and 0xFF}.${buf[idx + 2].toInt() and 0xFF}.${buf[idx + 3].toInt() and 0xFF}"
                ips.add(ip)
            }
            idx += rdLength
        }

        val firstIp = ips.firstOrNull().orEmpty()
        val isBlockedIp = ips.any { ip ->
            ip in knownBlockIps || ip.startsWith("156.154.112.") || ip.startsWith("156.154.113.") || ip.startsWith("146.112.61.")
        }
        return when {
            isBlockedIp -> DnsReputationResult(svc, DnsReputationStatus.BLOCKED, firstIp, "Sinkhole $firstIp")
            ips.isNotEmpty() -> DnsReputationResult(svc, DnsReputationStatus.SUCCESS, firstIp, firstIp)
            else -> DnsReputationResult(svc, DnsReputationStatus.SUCCESS, "", "OK")
        }
    }
}
