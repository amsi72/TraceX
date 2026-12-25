package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

data class TracerouteHop(
    val ttl: Int,
    val ip: String,
    val rttMs: Double?,
    val location: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val hostname: String = ""
)

data class PortScanResult(
    val port: Int,
    val service: String,
    val isOpen: Boolean,
    val description: String = ""
)

data class IpGeoInfo(
    val query: String,
    val country: String,
    val region: String,
    val city: String,
    val isp: String,
    val asn: String,
    val lat: Double?,
    val lon: Double?,
    val countryCode: String = "",
    val org: String = "",
    val postal: String = "",
    val currency: String = "",
    val continent: String = ""
)

data class PortSpec(
    val port: Int,
    val service: String,
    val description: String
)

object ToolsEngine {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val detailedPorts = listOf(
        PortSpec(1, "tcpmux", "TCP Port Service Multiplexer"),
        PortSpec(3, "compressnet", "Compression Process"),
        PortSpec(7, "echo", "Echo Protocol"),
        PortSpec(9, "discard", "Discard Protocol"),
        PortSpec(13, "daytime", "Daytime Protocol"),
        PortSpec(17, "qotd", "Quote of the Day"),
        PortSpec(19, "chargen", "Character Generator Protocol"),
        PortSpec(20, "ftp-data", "File Transfer Protocol [Data]"),
        PortSpec(21, "ftp", "File Transfer Protocol [Control]"),
        PortSpec(22, "ssh", "The Secure Shell (SSH) Protocol"),
        PortSpec(23, "telnet", "Telnet Remote Terminal"),
        PortSpec(25, "smtp", "Simple Mail Transfer Protocol"),
        PortSpec(37, "time", "Time Protocol"),
        PortSpec(42, "nameserver", "Host Name Server"),
        PortSpec(43, "whois", "WHOIS Directory Service"),
        PortSpec(53, "domain", "Domain Name System (DNS)"),
        PortSpec(69, "tftp", "Trivial File Transfer Protocol"),
        PortSpec(70, "gopher", "Gopher Protocol"),
        PortSpec(79, "finger", "Finger User Info"),
        PortSpec(80, "http", "World Wide Web HTTP"),
        PortSpec(88, "kerberos", "Kerberos Authentication"),
        PortSpec(110, "pop3", "Post Office Protocol v3"),
        PortSpec(111, "sunrpc", "ONC RPC Portmapper"),
        PortSpec(113, "ident", "Authentication Service"),
        PortSpec(119, "nntp", "Network News Transfer Protocol"),
        PortSpec(123, "ntp", "Network Time Protocol"),
        PortSpec(135, "msrpc", "Microsoft RPC Endpoint Mapper"),
        PortSpec(137, "netbios-ns", "NetBIOS Name Service"),
        PortSpec(138, "netbios-dgm", "NetBIOS Datagram Service"),
        PortSpec(139, "netbios-ssn", "NetBIOS Session Service"),
        PortSpec(143, "imap", "Internet Message Access Protocol"),
        PortSpec(161, "snmp", "Simple Network Management"),
        PortSpec(179, "bgp", "Border Gateway Protocol"),
        PortSpec(194, "irc", "Internet Relay Chat"),
        PortSpec(389, "ldap", "Lightweight Directory Access"),
        PortSpec(443, "https", "HTTP over TLS/SSL"),
        PortSpec(445, "microsoft-ds", "SMB Direct-hosted File Sharing"),
        PortSpec(465, "smtps", "SMTP over TLS/SSL"),
        PortSpec(500, "isakmp", "IKE VPN Key Exchange"),
        PortSpec(512, "exec", "Remote Process Execution"),
        PortSpec(513, "login", "Remote Login"),
        PortSpec(514, "shell", "Syslog / Remote Shell"),
        PortSpec(515, "printer", "LPD Print Spooler"),
        PortSpec(548, "afp", "Apple Filing Protocol"),
        PortSpec(554, "rtsp", "Real Time Streaming Protocol"),
        PortSpec(587, "submission", "Mail Message Submission"),
        PortSpec(631, "ipp", "Internet Printing Protocol"),
        PortSpec(636, "ldaps", "LDAP over TLS/SSL"),
        PortSpec(873, "rsync", "Rsync File Synchronization"),
        PortSpec(993, "imaps", "IMAP over TLS/SSL"),
        PortSpec(995, "pop3s", "POP3 over TLS/SSL"),
        PortSpec(1080, "socks", "SOCKS Proxy"),
        PortSpec(1194, "openvpn", "OpenVPN Tunnel"),
        PortSpec(1433, "ms-sql-s", "Microsoft SQL Server"),
        PortSpec(1521, "oracle", "Oracle Database Listener"),
        PortSpec(1723, "pptp", "Point-to-Point Tunneling"),
        PortSpec(1883, "mqtt", "MQTT IoT Messaging"),
        PortSpec(2049, "nfs", "Network File System"),
        PortSpec(2082, "cpanel", "cPanel Web Control"),
        PortSpec(2083, "cpanel-ssl", "cPanel SSL Web Control"),
        PortSpec(2181, "zookeeper", "Apache ZooKeeper"),
        PortSpec(2375, "docker", "Docker Engine API"),
        PortSpec(3000, "http-dev", "Web App / Node Dev Server"),
        PortSpec(3128, "squid-http", "Squid HTTP Proxy"),
        PortSpec(3306, "mysql", "MySQL / MariaDB Database"),
        PortSpec(3389, "ms-wbt-server", "Remote Desktop Protocol (RDP)"),
        PortSpec(3690, "svn", "Subversion Version Control"),
        PortSpec(4500, "nat-t", "IPsec NAT Traversal"),
        PortSpec(5000, "upnp", "UPnP / Flask / Synology"),
        PortSpec(5060, "sip", "Session Initiation Protocol"),
        PortSpec(5222, "xmpp", "XMPP / Jabber Messaging"),
        PortSpec(5353, "mdns", "Multicast DNS / Bonjour"),
        PortSpec(5432, "postgresql", "PostgreSQL Database"),
        PortSpec(5555, "adb", "Android Debug Bridge (ADB)"),
        PortSpec(5900, "vnc", "Virtual Network Computing"),
        PortSpec(6379, "redis", "Redis Key-Value Store"),
        PortSpec(6443, "k8s-api", "Kubernetes API Server"),
        PortSpec(7000, "airplay", "AirPlay / Control"),
        PortSpec(8000, "http-alt", "HTTP Alternative / Streaming"),
        PortSpec(8008, "cast", "Google Cast / HTTP Alt"),
        PortSpec(8080, "http-proxy", "HTTP Alternate / Proxy"),
        PortSpec(8081, "http-admin", "HTTP Alternate Admin"),
        PortSpec(8086, "influxdb", "InfluxDB HTTP API"),
        PortSpec(8443, "https-alt", "HTTPS Alternate"),
        PortSpec(8883, "mqtts", "MQTT over TLS/SSL"),
        PortSpec(8888, "sun-answerbook", "HTTP Alt / Jupyter"),
        PortSpec(9000, "cslistener", "Portainer / Sonar / PHP-FPM"),
        PortSpec(9090, "zeus-admin", "Prometheus / Cockpit Web"),
        PortSpec(9100, "jetdirect", "HP JetDirect Raw Printing"),
        PortSpec(9200, "elasticsearch", "Elasticsearch HTTP API"),
        PortSpec(9443, "tungsten-https", "HTTPS Management Console"),
        PortSpec(10000, "webmin", "Webmin Admin Interface"),
        PortSpec(11211, "memcache", "Memcached Cache"),
        PortSpec(27017, "mongodb", "MongoDB Database"),
        PortSpec(32400, "plex", "Plex Media Server"),
        PortSpec(51820, "wireguard", "WireGuard VPN")
    )

    val commonPorts = detailedPorts.map { it.port to it.service }
    private val portDescMap = detailedPorts.associate { it.port to it.description }

    fun portDescription(port: Int): String = portDescMap[port] ?: "TCP Port $port"

    fun countryCodeToFlag(code: String): String {
        val c = code.trim().uppercase()
        if (c.length != 2 || !c[0].isLetter() || !c[1].isLetter()) return "🌐"
        val first = Character.codePointAt(c, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(c, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    fun pingFlow(host: String, protocol: String = "ICMP", count: Int = 6, port: Int = 80): Flow<String> = flow {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            emit("Host inválido.")
            return@flow
        }
        when (protocol.uppercase()) {
            "ICMP" -> {
                val proc = runCatching {
                    ProcessBuilder("/system/bin/ping", "-c", count.toString(), "-W", "2", cleanHost)
                        .redirectErrorStream(true)
                        .start()
                }.getOrNull()
                if (proc == null) {
                    emit("Falha ao iniciar /system/bin/ping.")
                    return@flow
                }
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                        var line = br.readLine()
                        while (line != null) {
                            emit(line)
                            line = br.readLine()
                        }
                    }
                    proc.waitFor()
                } finally {
                    runCatching { proc.destroy() }
                }
            }
            "TCP" -> {
                emit("TCP Ping para $cleanHost:$port ($count pacotes)")
                var okCount = 0
                val times = mutableListOf<Double>()
                for (seq in 1..count) {
                    val t0 = System.nanoTime()
                    val ok = runCatching {
                        Socket().use { it.connect(InetSocketAddress(cleanHost, port), 1500) }
                        true
                    }.getOrDefault(false)
                    val ms = (System.nanoTime() - t0) / 1_000_000.0
                    if (ok) {
                        okCount++
                        times.add(ms)
                        emit("seq=$seq conectado a $cleanHost:$port tempo=%.2f ms".format(ms))
                    } else {
                        emit("seq=$seq timeout em $cleanHost:$port")
                    }
                    kotlinx.coroutines.delay(450)
                }
                val avg = if (times.isNotEmpty()) times.average() else 0.0
                emit("--- Resumo: $okCount/$count recebidos, média=%.2f ms ---".format(avg))
            }
            else -> {
                val scheme = if (protocol.equals("HTTPS", ignoreCase = true)) "https" else "http"
                val url = if (cleanHost.startsWith("http")) cleanHost else "$scheme://$cleanHost"
                emit("$protocol Ping para $url")
                for (seq in 1..count) {
                    val t0 = System.nanoTime()
                    val code = runCatching {
                        httpClient.newCall(
                            Request.Builder().url(url).head().header("User-Agent", "TraceX-Android").build()
                        ).execute().use { it.code }
                    }.getOrDefault(-1)
                    val ms = (System.nanoTime() - t0) / 1_000_000.0
                    if (code > 0) emit("seq=$seq HTTP $code tempo=%.1f ms".format(ms))
                    else emit("seq=$seq falha de conexão")
                    kotlinx.coroutines.delay(450)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun singlePingMs(host: String): Double? = withContext(Dispatchers.IO) {
        val clean = host.trim()
        if (clean.isBlank() || clean == "N/A") return@withContext null
        val rttRegex = Regex("""time=([0-9.]+)""")
        val t0 = System.nanoTime()
        val icmpMs = runCatching {
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", clean)
                .redirectErrorStream(true)
                .start()
            try {
                val out = proc.inputStream.bufferedReader().readText()
                val exit = proc.waitFor()
                if (exit == 0) {
                    rttRegex.find(out)?.groupValues?.get(1)?.toDoubleOrNull()
                        ?: ((System.nanoTime() - t0) / 1_000_000.0)
                } else null
            } finally {
                runCatching { proc.destroy() }
            }
        }.getOrNull()
        if (icmpMs != null) return@withContext icmpMs

        for (port in listOf(443, 80, 53)) {
            val s0 = System.nanoTime()
            val ok = runCatching {
                Socket().use { it.connect(InetSocketAddress(clean, port), 800) }
                true
            }.getOrDefault(false)
            if (ok) return@withContext (System.nanoTime() - s0) / 1_000_000.0
        }
        null
    }

    fun tracerouteFlow(host: String, maxHops: Int = 24): Flow<TracerouteHop> = flow {
        val targetIp = runCatching { InetAddress.getByName(host.trim()).hostAddress }.getOrNull()
        if (targetIp == null) {
            emit(TracerouteHop(1, "Host não resolvido", null, ""))
            return@flow
        }
        val ipRegex = Regex("""(\d{1,3}(?:\.\d{1,3}){3})""")
        val rttRegex = Regex("""time=([0-9.]+)""")
        var consecutiveTimeouts = 0

        for (ttl in 1..maxHops) {
            val t0 = System.nanoTime()
            val proc = runCatching {
                ProcessBuilder("/system/bin/ping", "-c", "1", "-t", ttl.toString(), "-W", "2", targetIp)
                    .redirectErrorStream(true)
                    .start()
            }.getOrNull() ?: break
            val output = try {
                val text = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                text
            } finally {
                runCatching { proc.destroy() }
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0

            val lines = output.lines()
            val hopLine = lines.firstOrNull {
                it.contains("From ", ignoreCase = true) || it.contains("bytes from", ignoreCase = true)
            }.orEmpty()
            val hopIp = ipRegex.find(hopLine)?.groupValues?.get(1) ?: "*"
            val rtt = rttRegex.find(output)?.groupValues?.get(1)?.toDoubleOrNull()
                ?: if (hopIp != "*") elapsedMs else null

            val revHost = if (hopIp != "*") {
                runCatching {
                    val h = InetAddress.getByName(hopIp).canonicalHostName
                    if (h != hopIp) h else ""
                }.getOrDefault("")
            } else ""

            val geo = if (hopIp != "*" && !isPrivateIp(hopIp)) lookupIpGeo(hopIp) else null
            val loc = geo?.let { listOf(it.city, it.country).filter { p -> p.isNotBlank() && p != "N/A" }.joinToString(", ") }.orEmpty()

            emit(TracerouteHop(ttl = ttl, ip = hopIp, rttMs = rtt, location = loc, lat = geo?.lat, lon = geo?.lon, hostname = revHost))
            if (hopIp == targetIp) break
            if (hopIp == "*") {
                consecutiveTimeouts++
                if (consecutiveTimeouts >= 5) {
                    val directMs = singlePingMs(targetIp)
                    if (directMs != null) {
                        val destGeo = if (!isPrivateIp(targetIp)) lookupIpGeo(targetIp) else null
                        val destLoc = destGeo?.let { listOf(it.city, it.country).filter { p -> p.isNotBlank() && p != "N/A" }.joinToString(", ") }.orEmpty()
                        emit(TracerouteHop(ttl = ttl + 1, ip = targetIp, rttMs = directMs, location = destLoc, lat = destGeo?.lat, lon = destGeo?.lon, hostname = host.trim()))
                    }
                    break
                }
            } else {
                consecutiveTimeouts = 0
            }
        }
    }.flowOn(Dispatchers.IO)

    fun scanPortsFlow(host: String, ports: List<Int>, timeoutMs: Int = 300): Flow<Pair<Float, List<PortScanResult>>> = flow {
        val clean = host.trim()
        if (clean.isBlank() || ports.isEmpty()) {
            emit(1f to emptyList())
            return@flow
        }
        val sem = Semaphore(48)
        val serviceMap = commonPorts.toMap()
        val found = mutableListOf<PortScanResult>()
        var done = 0
        val total = ports.size.coerceAtLeast(1)
        emit(0f to emptyList())
        ports.chunked(32).forEach { chunk ->
            val hits = coroutineScope {
                chunk.map { port ->
                    async {
                        sem.withPermit {
                            val open = runCatching {
                                Socket().use { s ->
                                    s.connect(InetSocketAddress(clean, port), timeoutMs)
                                    true
                                }
                            }.getOrDefault(false)
                            if (open) PortScanResult(
                                port = port,
                                service = serviceMap[port] ?: "TCP/$port",
                                isOpen = true,
                                description = portDescription(port)
                            ) else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            done += chunk.size
            found.addAll(hits)
            emit((done.toFloat() / total).coerceIn(0f, 1f) to found.sortedBy { it.port })
        }
    }.flowOn(Dispatchers.IO)

    suspend fun scanPorts(host: String, ports: List<Int>, timeoutMs: Int = 350): List<PortScanResult> =
        withContext(Dispatchers.IO) {
            val clean = host.trim()
            if (clean.isBlank()) return@withContext emptyList()
            val sem = Semaphore(48)
            val serviceMap = commonPorts.toMap()
            coroutineScope {
                ports.map { port ->
                    async {
                        sem.withPermit {
                            val open = runCatching {
                                Socket().use { s ->
                                    s.connect(InetSocketAddress(clean, port), timeoutMs)
                                    true
                                }
                            }.getOrDefault(false)
                            PortScanResult(
                                port = port,
                                service = serviceMap[port] ?: "TCP/$port",
                                isOpen = open,
                                description = portDescription(port)
                            )
                        }
                    }
                }.awaitAll().filter { it.isOpen }.sortedBy { it.port }
            }
        }

    suspend fun whoisQuery(domainOrIp: String): String = withContext(Dispatchers.IO) {
        val target = domainOrIp.trim()
        if (target.isBlank()) return@withContext "Informe um domínio ou IP."

        // Primary: TCP port 43 WHOIS following IANA -> Registry -> Registrar WHOIS Server
        val port43 = runCatching {
            val firstResp = queryWhoisServer("whois.iana.org", target)
            val referLine = firstResp.lines().firstOrNull { it.startsWith("refer:", ignoreCase = true) }
            val referServer = referLine?.substringAfter(":")?.trim()
            if (!referServer.isNullOrBlank()) {
                val registryResp = queryWhoisServer(referServer, target)
                val registrarServer = registryResp.lines()
                    .firstOrNull { it.trim().startsWith("Registrar WHOIS Server:", ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals(referServer, ignoreCase = true) }
                if (registrarServer != null) {
                    val regResp = runCatching { queryWhoisServer(registrarServer, target) }.getOrNull()
                    if (!regResp.isNullOrBlank()) {
                        "[Querying $referServer]\n[$registrarServer]\n\n$regResp\n\n--- $referServer ---\n$registryResp"
                    } else {
                        "[Querying $referServer]\n[$referServer]\n\n$registryResp"
                    }
                } else {
                    "[Querying $referServer]\n[$referServer]\n\n$registryResp"
                }
            } else {
                firstResp
            }
        }.getOrNull()
        if (!port43.isNullOrBlank()) return@withContext port43

        // Reliable HTTPS RDAP fallback when carrier/Wi-Fi blocks TCP port 43
        runCatching {
            val isIp = Regex("""^(\d{1,3}\.){3}\d{1,3}$""").matches(target) || target.contains(":")
            val rdapUrl = if (isIp) "https://rdap.org/ip/$target" else "https://rdap.org/domain/$target"
            val req = Request.Builder().url(rdapUrl).header("Accept", "application/rdap+json").header("User-Agent", "TraceX-Android").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("RDAP HTTP ${resp.code}")
                val obj = JSONObject(resp.body?.string().orEmpty())
                val sb = StringBuilder("[Querying rdap.org]\n\n")
                sb.append("Handle: ").append(obj.optString("handle", target)).append("\n")
                sb.append("Domain Name: ").append(obj.optString("ldhName", obj.optString("name", target))).append("\n")
                obj.optJSONArray("status")?.let { st ->
                    val statuses = (0 until st.length()).map { st.optString(it) }
                    if (statuses.isNotEmpty()) sb.append("Domain Status: ").append(statuses.joinToString(", ")).append("\n")
                }
                obj.optJSONArray("events")?.let { ev ->
                    for (i in 0 until ev.length()) {
                        val e = ev.optJSONObject(i) ?: continue
                        sb.append(e.optString("eventAction")).append(": ").append(e.optString("eventDate")).append("\n")
                    }
                }
                obj.optJSONArray("nameservers")?.let { ns ->
                    val list = (0 until ns.length()).mapNotNull { ns.optJSONObject(it)?.optString("ldhName") }
                    if (list.isNotEmpty()) list.forEach { sb.append("Name Server: ").append(it).append("\n") }
                }
                sb.toString()
            }
        }.getOrElse { "Erro na consulta Whois/RDAP: ${it.message}" }
    }

    private fun queryWhoisServer(server: String, query: String): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(server, 43), 4000)
            socket.soTimeout = 4000
            socket.getOutputStream().write("$query\r\n".toByteArray(Charsets.UTF_8))
            socket.getOutputStream().flush()
            return socket.getInputStream().bufferedReader(Charsets.UTF_8).readText()
        }
    }

    suspend fun lookupIpGeo(ipOrHost: String): IpGeoInfo? = withContext(Dispatchers.IO) {
        val clean = ipOrHost.trim()
        if (clean.isBlank()) return@withContext null
        val resolvedIp = runCatching { InetAddress.getByName(clean).hostAddress ?: clean }.getOrDefault(clean)

        // Primary HTTPS: ipwho.is (fast, free, HTTPS, no key)
        runCatching {
            val req = Request.Builder().url("https://ipwho.is/$resolvedIp").header("User-Agent", "TraceX-Android").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val obj = JSONObject(resp.body?.string().orEmpty())
                if (!obj.optBoolean("success", false)) return@runCatching null
                val conn = obj.optJSONObject("connection")
                val curr = obj.optJSONObject("currency")
                IpGeoInfo(
                    query = obj.optString("ip", resolvedIp),
                    country = obj.optString("country", "N/A"),
                    region = obj.optString("region", "N/A"),
                    city = obj.optString("city", "N/A"),
                    isp = conn?.optString("isp", "N/A")?.ifBlank { "N/A" } ?: "N/A",
                    asn = conn?.optInt("asn")?.takeIf { it > 0 }?.let { "AS$it" } ?: "N/A",
                    lat = obj.optDouble("latitude").takeIf { !it.isNaN() },
                    lon = obj.optDouble("longitude").takeIf { !it.isNaN() },
                    countryCode = obj.optString("country_code", ""),
                    org = conn?.optString("org", "")?.ifBlank { conn.optString("isp", "") }.orEmpty(),
                    postal = obj.optString("postal", ""),
                    currency = curr?.optString("code", "").orEmpty(),
                    continent = obj.optString("continent", "")
                )
            }
        }.getOrNull()?.let { return@withContext it }

        // Fallback: ip-api.com
        runCatching {
            val req = Request.Builder().url("http://ip-api.com/json/$resolvedIp").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val obj = JSONObject(resp.body?.string().orEmpty())
                if (obj.optString("status") != "success") return@runCatching null
                IpGeoInfo(
                    query = obj.optString("query", resolvedIp),
                    country = obj.optString("country", "N/A"),
                    region = obj.optString("regionName", "N/A"),
                    city = obj.optString("city", "N/A"),
                    isp = obj.optString("isp", "N/A"),
                    asn = obj.optString("as", "N/A"),
                    lat = obj.optDouble("lat").takeIf { !it.isNaN() },
                    lon = obj.optDouble("lon").takeIf { !it.isNaN() },
                    countryCode = obj.optString("countryCode", ""),
                    org = obj.optString("org", ""),
                    postal = obj.optString("zip", "")
                )
            }
        }.getOrNull()
    }

    fun calculateSubnet(cidrInput: String): Map<String, String> {
        val parts = cidrInput.trim().split("/")
        val ipStr = parts.getOrNull(0).orEmpty()
        val prefix = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 32) ?: 24
        val octets = ipStr.split(".").mapNotNull { it.toIntOrNull()?.coerceIn(0, 255) }
        if (octets.size != 4) return mapOf("Erro" to "Formato inválido (ex.: 192.168.1.10/24)")

        val ipInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val mask = if (prefix == 0) 0 else -0x1 shl (32 - prefix)
        val wildcard = mask.inv()
        val network = ipInt and mask
        val broadcast = network or wildcard
        val firstHost = if (prefix >= 31) network else network + 1
        val lastHost = if (prefix >= 31) broadcast else broadcast - 1
        val usableHosts = when {
            prefix == 32 -> 1L
            prefix == 31 -> 2L
            else -> ((1L shl (32 - prefix)) - 2L).coerceAtLeast(0L)
        }

        fun toStr(v: Int) = "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

        return linkedMapOf(
            "CIDR" to "$ipStr/$prefix",
            "Rede" to toStr(network),
            "Máscara" to toStr(mask),
            "Curinga (Wildcard)" to toStr(wildcard),
            "Broadcast" to toStr(broadcast),
            "Primeiro Host" to toStr(firstHost),
            "Último Host" to toStr(lastHost),
            "Total de Hosts Úteis" to usableHosts.toString()
        )
    }

    private fun isPrivateIp(ip: String): Boolean {
        return ip.startsWith("10.") || ip.startsWith("192.168.") || ip.startsWith("127.") ||
            ip.startsWith("172.16.") || ip.startsWith("172.17.") || ip.startsWith("172.18.") ||
            ip.startsWith("172.19.") || ip.startsWith("172.2") || ip.startsWith("172.30.") || ip.startsWith("172.31.")
    }
}
