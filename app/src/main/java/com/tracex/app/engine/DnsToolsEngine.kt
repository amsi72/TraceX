package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DnsBenchmarkItem(
    val name: String,
    val primaryIp: String,
    val secondaryIp: String,
    val latencyMs: Double?
)

object DnsToolsEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun dohLookup(
        domain: String,
        type: String = "A",
        resolverUrl: String = "https://cloudflare-dns.com/dns-query"
    ): List<String> = withContext(Dispatchers.IO) {
        val clean = domain.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        if (clean.isBlank()) return@withContext listOf("Invalid domain")
        val upperType = type.trim().uppercase()
        val encodedName = URLEncoder.encode(clean, "UTF-8")
        val encodedType = URLEncoder.encode(upperType, "UTF-8")

        runCatching {
            val url = "$resolverUrl?name=$encodedName&type=$encodedType"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .header("User-Agent", "TraceX-Android/1.3")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching if (upperType == "A" || upperType == "AAAA") fallbackSystemDns(clean)
                    else listOf("Error: HTTP ${resp.code}")
                }
                val obj = JSONObject(resp.body?.string().orEmpty())
                val ans = obj.optJSONArray("Answer") ?: return@runCatching listOf("No $upperType record found.")
                val rows = mutableListOf<String>()
                for (i in 0 until ans.length()) {
                    val r = ans.getJSONObject(i)
                    rows.add("${r.optString("name")}  TTL=${r.optInt("TTL")}  ${r.optString("data")}")
                }
                if (rows.isEmpty()) listOf("No $upperType record found.") else rows
            }
        }.getOrElse {
            if (upperType == "A" || upperType == "AAAA") fallbackSystemDns(clean)
            else listOf("Error: ${it.localizedMessage ?: "Query failed"}")
        }
    }

    private fun fallbackSystemDns(domain: String): List<String> {
        return runCatching {
            InetAddress.getAllByName(domain).map { it.hostAddress ?: it.toString() }
        }.getOrDefault(listOf("Error: Failed to resolve $domain"))
    }

    private fun isValidAnswerList(res: List<String>): Boolean {
        return res.isNotEmpty() && res.none {
            it.startsWith("No ") || it.startsWith("Error:") || it.startsWith("Invalid")
        }
    }

    suspend fun dnsAudit(domain: String): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        val types = listOf("A", "AAAA", "CNAME", "NS", "MX", "TXT", "SOA", "CAA")
        var hasSpf = false
        var hasNs = false
        var hasSoa = false
        var hasCaa = false
        val results = coroutineScope {
            types.map { type -> async { type to dohLookup(domain, type) } }.awaitAll()
        }
        results.forEach { (type, res) ->
            val ok = isValidAnswerList(res)
            if (type == "NS" && ok) hasNs = true
            if (type == "SOA" && ok) hasSoa = true
            if (type == "CAA" && ok) hasCaa = true
            if (type == "TXT" && ok && res.any { it.contains("v=spf1", ignoreCase = true) }) hasSpf = true
            sb.append("[$type]\n")
            res.forEach { sb.append("  • $it\n") }
        }
        val dmarc = dmarcLookup(domain)
        val hasDmarc = dmarc.any { it.contains("v=DMARC1", ignoreCase = true) }
        sb.append("\n[AUDIT SUMMARY]\n")
        sb.append("  • NS: ${if (hasNs) "OK" else "MISSING"}\n")
        sb.append("  • SOA: ${if (hasSoa) "OK" else "MISSING"}\n")
        sb.append("  • CAA: ${if (hasCaa) "OK" else "NOT FOUND"}\n")
        sb.append("  • SPF: ${if (hasSpf) "OK" else "NOT FOUND"}\n")
        sb.append("  • DMARC: ${if (hasDmarc) "OK" else "NOT FOUND"}\n")
        sb.toString()
    }

    suspend fun dmarcLookup(domain: String): List<String> {
        val clean = domain.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        val target = if (clean.startsWith("_dmarc.")) clean else "_dmarc.$clean"
        val raw = dohLookup(target, "TXT")
        val record = raw.firstOrNull { it.contains("v=DMARC1", ignoreCase = true) }
        if (record == null) return raw + "Status: DMARC record missing or invalid."
        val policy = Regex("""p=([a-zA-Z]+)""").find(record)?.groupValues?.getOrNull(1) ?: "unspecified"
        val rua = Regex("""rua=([^;\s"]+)""").find(record)?.groupValues?.getOrNull(1) ?: "none"
        return raw + listOf(
            "--- Validation ---",
            "Status: Valid DMARC1",
            "Policy (p): $policy",
            "Aggregate reports (rua): $rua"
        )
    }

    suspend fun reputationCheck(domain: String): List<String> = withContext(Dispatchers.IO) {
        val clean = domain.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        if (clean.isBlank()) return@withContext listOf("Domínio inválido.")
        val ip = runCatching { InetAddress.getByName(clean).hostAddress }.getOrNull()
        val out = mutableListOf("Target: $clean", "Resolved IP: ${ip ?: "N/A"}")
        if (ip != null && ip.count { it == '.' } == 3) {
            val reversed = ip.split(".").reversed().joinToString(".")
            val rbls = listOf(
                "Barracuda" to "b.barracudacentral.org",
                "SpamCop" to "bl.spamcop.net",
                "PSBL" to "psbl.surriel.com",
                "UCEPROTECT L1" to "dnsbl-1.uceprotect.net"
            )
            val checks = coroutineScope {
                rbls.map { (name, zone) ->
                    async {
                        val resultAddr = runCatching {
                            InetAddress.getByName("$reversed.$zone").hostAddress
                        }.getOrNull()
                        val listed = resultAddr != null && resultAddr.startsWith("127.0.0.")
                        "$name: ${if (listed) "LISTED ($resultAddr)" else "CLEAN (OK)"}"
                    }
                }.awaitAll()
            }
            out.addAll(checks)
        }
        val dmarcOk = dmarcLookup(clean).any { it.contains("Valid DMARC1") }
        val spfOk = dohLookup(clean, "TXT").any { it.contains("v=spf1", ignoreCase = true) }
        out.add("SPF Policy: ${if (spfOk) "Present" else "Not found"}")
        out.add("DMARC Policy: ${if (dmarcOk) "Valid" else "Not found"}")
        out
    }

    suspend fun propagationCheck(domain: String, type: String = "A"): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val resolvers = listOf(
                "Cloudflare (1.1.1.1)" to "https://cloudflare-dns.com/dns-query",
                "Google (8.8.8.8)" to "https://dns.google/resolve",
                "Alibaba (223.5.5.5)" to "https://dns.alidns.com/resolve",
                "DNS.SB (185.222.222.222)" to "https://doh.dns.sb/dns-query"
            )
            coroutineScope {
                resolvers.map { (name, url) ->
                    async {
                        val ans = dohLookup(domain, type, url).joinToString(" | ")
                        name to ans
                    }
                }.awaitAll()
            }
        }

    suspend fun benchmarkDnsServers(): List<DnsBenchmarkItem> = withContext(Dispatchers.IO) {
        val servers = listOf(
            Triple("Cloudflare", "1.1.1.1", "1.0.0.1"),
            Triple("Google", "8.8.8.8", "8.8.4.4"),
            Triple("Quad9", "9.9.9.9", "149.112.112.112"),
            Triple("OpenDNS", "208.67.222.222", "208.67.220.220"),
            Triple("AdGuard", "94.140.14.14", "94.140.15.15")
        )
        coroutineScope {
            servers.map { (name, p1, p2) ->
                async {
                    val t0 = System.nanoTime()
                    val ok = runCatching {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(p1, 53), 1500)
                            true
                        }
                    }.getOrDefault(false)
                    val ms = if (ok) (System.nanoTime() - t0) / 1_000_000.0 else null
                    DnsBenchmarkItem(name = name, primaryIp = p1, secondaryIp = p2, latencyMs = ms)
                }
            }.awaitAll().sortedBy { it.latencyMs ?: Double.MAX_VALUE }
        }
    }
}
