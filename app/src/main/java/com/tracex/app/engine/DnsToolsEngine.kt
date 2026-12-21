package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class DnsRecordItem(
    val name: String,
    val type: String,
    val ttl: Int,
    val data: String
)

data class DnsPropagationItem(
    val providerName: String,
    val serverIp: String,
    val resolved: String,
    val latencyMs: Long
)

data class DnsBenchmarkItem(
    val name: String,
    val primaryIp: String,
    val secondaryIp: String,
    val latencyMs: Long?
)

object DnsToolsEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    val publicDnsServers = listOf(
        Triple("Cloudflare", "1.1.1.1", "1.0.0.1"),
        Triple("Google DNS", "8.8.8.8", "8.8.4.4"),
        Triple("Quad9", "9.9.9.9", "149.112.112.112"),
        Triple("AdGuard DNS", "94.140.14.14", "94.140.15.15"),
        Triple("OpenDNS", "208.67.222.222", "208.67.220.220"),
        Triple("NextDNS", "45.90.28.0", "45.90.30.0")
    )

    suspend fun lookup(domain: String, recordType: String): List<DnsRecordItem> = withContext(Dispatchers.IO) {
        val clean = domain.trim()
        if (clean.isBlank()) return@withContext emptyList()

        val dohResult = runCatching {
            val url = "https://cloudflare-dns.com/dns-query?name=$clean&type=$recordType"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("Answer") ?: return@use emptyList<DnsRecordItem>()
                val list = mutableListOf<DnsRecordItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        DnsRecordItem(
                            name = obj.optString("name", clean),
                            type = recordType,
                            ttl = obj.optInt("TTL", 0),
                            data = obj.optString("data", "")
                        )
                    )
                }
                list
            }
        }.getOrDefault(emptyList())

        if (dohResult.isNotEmpty() || recordType != "A") return@withContext dohResult

        runCatching {
            InetAddress.getAllByName(clean).map {
                DnsRecordItem(clean, "A", 0, it.hostAddress.orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    suspend fun auditDomain(domain: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val clean = domain.trim()
        val a = lookup(clean, "A")
        val ns = lookup(clean, "NS")
        val soa = lookup(clean, "SOA")
        val mx = lookup(clean, "MX")
        val txt = lookup(clean, "TXT")
        val dmarc = lookup("_dmarc.$clean", "TXT")
        val hasSpf = txt.any { it.data.contains("v=spf1", ignoreCase = true) }

        listOf(
            "Registro A" to if (a.isNotEmpty()) "OK (${a.size} encontrado(s))" else "Ausente",
            "Servidores NS" to if (ns.size >= 2) "OK (${ns.size} servidores)" else "Atenção (${ns.size} NS)",
            "Registro SOA" to if (soa.isNotEmpty()) "OK (${soa.first().data.take(60)})" else "Ausente",
            "Registro MX" to if (mx.isNotEmpty()) "OK (${mx.size} entrada(s))" else "Sem MX configurado",
            "Política SPF" to if (hasSpf) "OK (SPF presente)" else "Ausente",
            "Política DMARC" to if (dmarc.isNotEmpty()) "OK (DMARC presente)" else "Ausente"
        )
    }

    suspend fun lookupDmarc(domain: String): Pair<String, List<String>> = withContext(Dispatchers.IO) {
        val clean = domain.trim().removePrefix("_dmarc.")
        val records = lookup("_dmarc.$clean", "TXT")
        val raw = records.firstOrNull { it.data.contains("DMARC1", ignoreCase = true) }?.data
            ?.trim('"')
            ?: return@withContext Pair("Nenhum registro DMARC encontrado para _dmarc.$clean", emptyList())

        val tags = raw.split(";").map { it.trim() }.filter { it.isNotBlank() }
        val notes = mutableListOf<String>()
        if (tags.any { it.equals("v=DMARC1", ignoreCase = true) }) notes.add("✔ Versão válida (v=DMARC1)")
        val policy = tags.firstOrNull { it.startsWith("p=", ignoreCase = true) }
        if (policy != null) notes.add("✔ Política: $policy") else notes.add("⚠ Tag p= obrigatória ausente")
        val rua = tags.firstOrNull { it.startsWith("rua=", ignoreCase = true) }
        if (rua != null) notes.add("✔ Relatórios agregados: $rua")
        Pair(raw, notes)
    }

    suspend fun checkPropagation(domain: String): List<DnsPropagationItem> = withContext(Dispatchers.IO) {
        val clean = domain.trim()
        if (clean.isBlank()) return@withContext emptyList()
        publicDnsServers.map { (name, ip, _) ->
            val start = System.currentTimeMillis()
            val resolved = queryUdpDnsA(ip, clean)
            val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            DnsPropagationItem(
                providerName = name,
                serverIp = ip,
                resolved = resolved ?: "Sem resposta",
                latencyMs = ms
            )
        }
    }

    suspend fun benchmarkDnsServers(): List<DnsBenchmarkItem> = withContext(Dispatchers.IO) {
        publicDnsServers.map { (name, primary, secondary) ->
            val start = System.currentTimeMillis()
            val res = queryUdpDnsA(primary, "google.com")
            val ms = if (res != null) (System.currentTimeMillis() - start).coerceAtLeast(1L) else null
            DnsBenchmarkItem(name, primary, secondary, ms)
        }.sortedBy { it.latencyMs ?: Long.MAX_VALUE }
    }

    private fun queryUdpDnsA(dnsServerIp: String, domain: String): String? {
        return runCatching {
            val query = buildDnsQueryPacket(domain)
            DatagramSocket().use { socket ->
                socket.soTimeout = 2000
                val addr = InetAddress.getByName(dnsServerIp)
                socket.send(DatagramPacket(query, query.size, addr, 53))
                val respBuf = ByteArray(512)
                val respPkt = DatagramPacket(respBuf, respBuf.size)
                socket.receive(respPkt)
                parseFirstIpv4Answer(respBuf, respPkt.length)
            }
        }.getOrNull()
    }

    private fun buildDnsQueryPacket(domain: String): ByteArray {
        val out = ByteArrayOutputStream()
        // Transaction ID + standard query flags + 1 question
        out.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        domain.split(".").filter { it.isNotBlank() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // root
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // QTYPE=A, QCLASS=IN
        return out.toByteArray()
    }

    private fun parseFirstIpv4Answer(buf: ByteArray, len: Int): String? {
        if (len < 12) return null
        val answerCount = ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)
        if (answerCount == 0) return null
        var idx = 12
        while (idx < len && buf[idx].toInt() != 0) {
            idx += (buf[idx].toInt() and 0xFF) + 1
        }
        idx += 5 // null byte + QTYPE + QCLASS
        repeat(answerCount) {
            if (idx + 12 > len) return null
            idx += if ((buf[idx].toInt() and 0xC0) == 0xC0) 2 else {
                var p = idx
                while (p < len && buf[p].toInt() != 0) p += (buf[p].toInt() and 0xFF) + 1
                (p - idx) + 1
            }
            if (idx + 10 > len) return null
            val type = ((buf[idx].toInt() and 0xFF) shl 8) or (buf[idx + 1].toInt() and 0xFF)
            val rdLen = ((buf[idx + 8].toInt() and 0xFF) shl 8) or (buf[idx + 9].toInt() and 0xFF)
            idx += 10
            if (type == 1 && rdLen == 4 && idx + 4 <= len) {
                return "${buf[idx].toInt() and 0xFF}.${buf[idx + 1].toInt() and 0xFF}.${buf[idx + 2].toInt() and 0xFF}.${buf[idx + 3].toInt() and 0xFF}"
            }
            idx += rdLen
        }
        return null
    }
}
