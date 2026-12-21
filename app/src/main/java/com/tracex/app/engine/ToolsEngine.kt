package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

enum class PingProtocol { ICMP, TCP, HTTP, HTTPS }

data class PingSample(
    val seq: Int,
    val line: String,
    val latencyMs: Double?,
    val success: Boolean
)

data class TracerouteHop(
    val ttl: Int,
    val ip: String,
    val latencyMs: Double?,
    val city: String = "",
    val country: String = "",
    val lat: Double? = null,
    val lon: Double? = null
)

data class SubnetCalcResult(
    val network: String,
    val broadcast: String,
    val mask: String,
    val wildcard: String,
    val firstHost: String,
    val lastHost: String,
    val totalHosts: Long
)

object ToolsEngine {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun runPing(
        host: String,
        protocol: PingProtocol,
        count: Int,
        port: Int = 80,
        timeoutMs: Int = 1500
    ): Flow<PingSample> = flow {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@flow

        when (protocol) {
            PingProtocol.ICMP -> {
                val timeoutSec = (timeoutMs / 1000).coerceAtLeast(1)
                val proc = runCatching {
                    ProcessBuilder("/system/bin/ping", "-c", count.toString(), "-W", timeoutSec.toString(), cleanHost)
                        .redirectErrorStream(true)
                        .start()
                }.getOrNull()

                if (proc == null) {
                    emit(PingSample(1, "Erro ao executar /system/bin/ping", null, false))
                    return@flow
                }
                var seq = 0
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val l = line.orEmpty()
                        val timeMatch = Regex("""time=([0-9.]+)\s*ms""").find(l)
                        val ms = timeMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        if (ms != null) seq++
                        emit(PingSample(seq = seq, line = l, latencyMs = ms, success = ms != null))
                    }
                }
                proc.waitFor()
            }

            PingProtocol.TCP -> {
                for (i in 1..count) {
                    val start = System.nanoTime()
                    val ok = runCatching {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                            true
                        }
                    }.getOrDefault(false)
                    val ms = (System.nanoTime() - start) / 1_000_000.0
                    val msg = if (ok) {
                        "TCP #$i $cleanHost:$port -> ${String.format("%.2f", ms)} ms"
                    } else {
                        "TCP #$i $cleanHost:$port -> Timeout / Falha"
                    }
                    emit(PingSample(i, msg, if (ok) ms else null, ok))
                    if (i < count) delay(500L)
                }
            }

            PingProtocol.HTTP, PingProtocol.HTTPS -> {
                val scheme = if (protocol == PingProtocol.HTTPS) "https" else "http"
                val url = if (cleanHost.startsWith("http://") || cleanHost.startsWith("https://")) {
                    cleanHost
                } else {
                    "$scheme://$cleanHost"
                }
                for (i in 1..count) {
                    val start = System.nanoTime()
                    val code = runCatching {
                        val req = Request.Builder().url(url).head().build()
                        httpClient.newCall(req).execute().use { it.code }
                    }.getOrNull()
                    val ms = (System.nanoTime() - start) / 1_000_000.0
                    val ok = code != null
                    val msg = if (ok) {
                        "${protocol.name} #$i HTTP $code -> ${String.format("%.2f", ms)} ms"
                    } else {
                        "${protocol.name} #$i -> Erro de conexão"
                    }
                    emit(PingSample(i, msg, if (ok) ms else null, ok))
                    if (i < count) delay(500L)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    fun runTraceroute(host: String, maxHops: Int = 25): Flow<TracerouteHop> = flow {
        val target = host.trim()
        if (target.isBlank()) return@flow

        val targetIp = runCatching { java.net.InetAddress.getByName(target).hostAddress }.getOrNull()

        for (ttl in 1..maxHops.coerceIn(1, 30)) {
            val start = System.nanoTime()
            val out = runCatching {
                val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-t", ttl.toString(), "-W", "2", target)
                    .redirectErrorStream(true)
                    .start()
                proc.inputStream.bufferedReader().readText()
            }.getOrDefault("")
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0

            val fromIp = Regex("""From\s+([0-9]+\.[0-9]+\.[0-9]+\.[0-9]+)""", RegexOption.IGNORE_CASE)
                .find(out)?.groupValues?.getOrNull(1)
            val replyIp = Regex("""from\s+([0-9]+\.[0-9]+\.[0-9]+\.[0-9]+):""", RegexOption.IGNORE_CASE)
                .find(out)?.groupValues?.getOrNull(1)
            val hopIp = fromIp ?: replyIp ?: "*"

            var city = ""
            var country = ""
            var lat: Double? = null
            var lon: Double? = null

            if (hopIp != "*" && !isPrivateIp(hopIp)) {
                runCatching {
                    val req = Request.Builder().url("http://ip-api.com/json/$hopIp").build()
                    httpClient.newCall(req).execute().use { resp ->
                        val json = JSONObject(resp.body?.string().orEmpty())
                        if (json.optString("status") == "success") {
                            city = json.optString("city", "")
                            country = json.optString("countryCode", "")
                            lat = json.optDouble("lat")
                            lon = json.optDouble("lon")
                        }
                    }
                }
            }

            emit(
                TracerouteHop(
                    ttl = ttl,
                    ip = hopIp,
                    latencyMs = if (hopIp == "*") null else elapsedMs,
                    city = city,
                    country = country,
                    lat = lat,
                    lon = lon
                )
            )
            if (replyIp != null || (targetIp != null && hopIp == targetIp)) {
                break
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun runWhois(query: String): String = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext ""
        val first = queryWhoisServer("whois.iana.org", clean)
        val refer = first.lines()
            .firstOrNull { it.startsWith("refer:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
        if (!refer.isNullOrBlank()) {
            val detailed = queryWhoisServer(refer, clean)
            if (detailed.isNotBlank()) return@withContext detailed
        }
        first
    }

    private fun queryWhoisServer(server: String, query: String): String {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(server, 43), 5000)
                socket.soTimeout = 5000
                socket.getOutputStream().write("$query\r\n".toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()
                socket.getInputStream().bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrElse { "Erro Whois ($server): ${it.message}" }
    }

    suspend fun scanPorts(
        host: String,
        startPort: Int,
        endPort: Int,
        timeoutMs: Int = 380,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        onPortFound: (Int) -> Unit = {}
    ): List<Int> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@withContext emptyList()
        val resolvedAddr = runCatching { InetAddress.getByName(cleanHost) }.getOrNull()
            ?: return@withContext emptyList()

        val s = startPort.coerceIn(1, 65535)
        val e = endPort.coerceIn(s, 65535)
        val ports = (s..e).toList()
        val total = ports.size
        val sem = Semaphore(64)
        var done = 0
        val open = mutableListOf<Int>()

        coroutineScope {
            ports.map { port ->
                async {
                    sem.withPermit {
                        val isOpen = runCatching {
                            Socket().use { sock ->
                                sock.connect(InetSocketAddress(resolvedAddr, port), timeoutMs)
                                true
                            }
                        }.getOrDefault(false)
                        synchronized(open) {
                            done++
                            onProgress(done, total)
                            if (isOpen) {
                                open.add(port)
                                onPortFound(port)
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        open.sorted()
    }

    fun portServiceName(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        67, 68 -> "DHCP"
        80 -> "HTTP"
        110 -> "POP3"
        123 -> "NTP"
        135 -> "RPC"
        139 -> "NetBIOS"
        143 -> "IMAP"
        161 -> "SNMP"
        443 -> "HTTPS"
        445 -> "SMB"
        554 -> "RTSP"
        631 -> "IPP / Impressora"
        993 -> "IMAPS"
        995 -> "POP3S"
        1883 -> "MQTT"
        3306 -> "MySQL"
        3389 -> "RDP"
        5000 -> "UPnP / HTTP"
        5353 -> "mDNS"
        5432 -> "PostgreSQL"
        8080 -> "HTTP-Alt"
        8443 -> "HTTPS-Alt"
        9100 -> "RAW Print"
        else -> "TCP"
    }

    fun calculateSubnet(ip: String, prefix: Int): SubnetCalcResult? {
        val parts = ip.trim().split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 } || prefix !in 0..32) return null
        val ipLong = (parts[0].toLong() shl 24) or (parts[1].toLong() shl 16) or (parts[2].toLong() shl 8) or parts[3].toLong()
        val maskLong = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val netLong = ipLong and maskLong
        val bcastLong = netLong or wildcardLong
        val hosts = if (prefix >= 31) 0L else (bcastLong - netLong - 1L).coerceAtLeast(0L)
        val first = if (prefix >= 31) netLong else netLong + 1L
        val last = if (prefix >= 31) bcastLong else bcastLong - 1L

        return SubnetCalcResult(
            network = longToIp(netLong),
            broadcast = longToIp(bcastLong),
            mask = longToIp(maskLong),
            wildcard = longToIp(wildcardLong),
            firstHost = longToIp(first),
            lastHost = longToIp(last),
            totalHosts = hosts
        )
    }

    private fun longToIp(v: Long): String =
        "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

    private fun isPrivateIp(ip: String): Boolean {
        return ip.startsWith("10.") || ip.startsWith("192.168.") || ip.startsWith("127.") ||
            (ip.startsWith("172.") && (ip.split(".").getOrNull(1)?.toIntOrNull() in 16..31))
    }
}
