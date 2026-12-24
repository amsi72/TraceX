package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class CloudApiStatusItem(
    val name: String,
    val statusLevel: Int, // 0 = OK, 1 = Minor/Degraded, 2 = Major/Critical
    val description: String,
    val statusPageUrl: String,
    val latencyMs: Long?
)

data class DnsBackboneProbeItem(
    val name: String,
    val host: String,
    val port: Int,
    val latencyMs: Long?,
    val reachable: Boolean
)

data class CustomSiteStatusItem(
    val url: String,
    val httpCode: Int?,
    val latencyMs: Long?,
    val reachable: Boolean,
    val error: String = ""
)

object StatusMonitorEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class CloudDef(val name: String, val apiUrl: String, val pageUrl: String)

    private val officialCloudApis = listOf(
        CloudDef("Cloudflare", "https://www.cloudflarestatus.com/api/v2/status.json", "https://www.cloudflarestatus.com"),
        CloudDef("GitHub", "https://www.githubstatus.com/api/v2/status.json", "https://www.githubstatus.com"),
        CloudDef("OpenAI", "https://status.openai.com/api/v2/status.json", "https://status.openai.com"),
        CloudDef("Discord", "https://discordstatus.com/api/v2/status.json", "https://discordstatus.com"),
        CloudDef("Mercado Pago", "https://status.mercadopago.com/api/v2/status.json", "https://status.mercadopago.com"),
        CloudDef("PagBank", "https://status.pagseguro.uol.com.br/api/v2/status.json", "https://status.pagseguro.uol.com.br"),
        CloudDef("Vercel", "https://www.vercel-status.com/api/v2/status.json", "https://www.vercel-status.com"),
        CloudDef("DigitalOcean", "https://status.digitalocean.com/api/v2/status.json", "https://status.digitalocean.com"),
        CloudDef("Zoom", "https://status.zoom.us/api/v2/status.json", "https://status.zoom.us"),
        CloudDef("Dropbox", "https://status.dropbox.com/api/v2/status.json", "https://status.dropbox.com"),
        CloudDef("Reddit", "https://www.redditstatus.com/api/v2/status.json", "https://www.redditstatus.com"),
        CloudDef("Twitch", "https://status.twitch.tv/api/v2/status.json", "https://status.twitch.tv"),
        CloudDef("Figma", "https://status.figma.com/api/v2/status.json", "https://status.figma.com"),
        CloudDef("Notion", "https://www.notion-status.com/api/v2/status.json", "https://www.notion-status.com"),
        CloudDef("Locaweb", "https://statusblog.locaweb.com.br/api/v2/status.json", "https://statusblog.locaweb.com.br"),
        CloudDef("Epic Games", "https://status.epicgames.com/api/v2/status.json", "https://status.epicgames.com")
    )

    private val dnsBackboneTargets = listOf(
        Triple("Cloudflare DNS", "1.1.1.1", 53),
        Triple("Google DNS", "8.8.8.8", 53),
        Triple("Quad9 DNS", "9.9.9.9", 53),
        Triple("OpenDNS", "208.67.222.222", 53),
        Triple("AdGuard DNS", "94.140.14.14", 53),
        Triple("Registro.br", "registro.br", 443),
        Triple("IX.br / NIC.br", "ix.br", 443),
        Triple("GitHub Edge", "github.com", 443)
    )

    suspend fun fetchOfficialCloudStatuses(): List<CloudApiStatusItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            officialCloudApis.map { def ->
                async {
                    val t0 = System.nanoTime()
                    runCatching {
                        val req = Request.Builder()
                            .url(def.apiUrl)
                            .header("User-Agent", "TraceX-Android")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                            val body = resp.body?.string().orEmpty()
                            if (resp.isSuccessful && body.isNotBlank()) {
                                val st = JSONObject(body).optJSONObject("status")
                                val indicator = st?.optString("indicator").orEmpty().lowercase()
                                val desc = st?.optString("description").orEmpty().ifBlank { "Operacional" }
                                val level = when (indicator) {
                                    "critical", "major" -> 2
                                    "minor", "maintenance" -> 1
                                    else -> 0
                                }
                                CloudApiStatusItem(def.name, level, desc, def.pageUrl, ms)
                            } else {
                                CloudApiStatusItem(def.name, 1, "HTTP ${resp.code}", def.pageUrl, ms)
                            }
                        }
                    }.getOrElse {
                        CloudApiStatusItem(def.name, 1, "Indisponível / Timeout", def.pageUrl, null)
                    }
                }
            }.awaitAll().sortedWith(compareByDescending<CloudApiStatusItem> { it.statusLevel }.thenBy { it.name })
        }
    }

    suspend fun probeDnsAndBackbone(): List<DnsBackboneProbeItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            dnsBackboneTargets.map { (name, host, port) ->
                async {
                    val t0 = System.nanoTime()
                    val ok = runCatching {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(host, port), 1800)
                            true
                        }
                    }.getOrDefault(false)
                    val ms = if (ok) ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L) else null
                    DnsBackboneProbeItem(name, host, port, ms, ok)
                }
            }.awaitAll()
        }
    }

    suspend fun probeCustomSites(urls: List<String>): List<CustomSiteStatusItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            urls.map { raw ->
                async {
                    val normalized = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                    val t0 = System.nanoTime()
                    runCatching {
                        val req = Request.Builder()
                            .url(normalized)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) Chrome/131.0")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                            CustomSiteStatusItem(
                                url = normalized,
                                httpCode = resp.code,
                                latencyMs = ms,
                                reachable = resp.code in 200..399
                            )
                        }
                    }.getOrElse { err ->
                        CustomSiteStatusItem(
                            url = normalized,
                            httpCode = null,
                            latencyMs = null,
                            reachable = false,
                            error = err.localizedMessage ?: "Erro de conexão"
                        )
                    }
                }
            }.awaitAll()
        }
    }
}
