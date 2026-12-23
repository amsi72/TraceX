package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object DnsToolsEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun dohLookup(domain: String, type: String = "A", resolverUrl: String = "https://cloudflare-dns.com/dns-query"): List<String> =
        withContext(Dispatchers.IO) {
            val clean = domain.trim()
            if (clean.isBlank()) return@withContext listOf("Domínio inválido")
            runCatching {
                val url = "$resolverUrl?name=$clean&type=$type"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching fallbackSystemDns(clean)
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val ans = obj.optJSONArray("Answer") ?: return@runCatching listOf("Nenhum registro $type encontrado.")
                    val rows = mutableListOf<String>()
                    for (i in 0 until ans.length()) {
                        val r = ans.getJSONObject(i)
                        rows.add("${r.optString("name")}  TTL=${r.optInt("TTL")}  ${r.optString("data")}")
                    }
                    rows
                }
            }.getOrElse { fallbackSystemDns(clean) }
        }

    private fun fallbackSystemDns(domain: String): List<String> {
        return runCatching {
            InetAddress.getAllByName(domain).map { it.hostAddress ?: it.toString() }
        }.getOrDefault(listOf("Falha ao resolver $domain"))
    }

    suspend fun dnsAudit(domain: String): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        listOf("A", "AAAA", "NS", "MX", "TXT", "SOA").forEach { type ->
            val res = dohLookup(domain, type)
            sb.append("[$type]\n")
            res.forEach { sb.append("  • $it\n") }
        }
        sb.toString()
    }

    suspend fun dmarcLookup(domain: String): List<String> {
        val target = if (domain.startsWith("_dmarc.")) domain else "_dmarc.${domain.trim()}"
        return dohLookup(target, "TXT")
    }

    suspend fun propagationCheck(domain: String, type: String = "A"): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val resolvers = listOf(
                "Cloudflare (1.1.1.1)" to "https://cloudflare-dns.com/dns-query",
                "Google (8.8.8.8)" to "https://dns.google/resolve",
                "Quad9 (9.9.9.9)" to "https://dns.quad9.net:5053/dns-query"
            )
            resolvers.map { (name, url) ->
                val ans = dohLookup(domain, type, url).joinToString(" | ")
                name to ans
            }
        }
}
