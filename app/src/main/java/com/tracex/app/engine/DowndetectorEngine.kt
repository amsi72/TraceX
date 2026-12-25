package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DowndetectorRegion {
    BRASIL,
    INTERNATIONAL
}

data class DowndetectorService(
    val name: String,
    val slug: String,
    val url: String,
    val badgeColorHex: Long,
    val shortCode: String,
    val statusLevel: Int, // 0 = Operational, 1 = Elevated/Degraded, 2 = Major/Outage
    val points: List<Float>,
    val updatedAt: String,
    val region: DowndetectorRegion = DowndetectorRegion.BRASIL,
    val incidentSummary: String = "",
    val sourceLabel: String = "",
    val latencyMs: Long? = null,
    val reportMentions: Int = 0,
    val ageLabel: String = "",
    val isLiveAlert: Boolean = false,
    val iconUrl: String = "",
    val domainHint: String = ""
)

data class DowndetectorLiveSnapshot(
    val services: List<DowndetectorService>,
    val updatedAt: String,
    val activeAlertCount: Int,
    val liveSourceOk: Boolean
)

private data class ServiceDef(
    val name: String,
    val slug: String,
    val colorHex: Long,
    val code: String,
    val statusApiUrl: String? = null,
    val probeUrl: String? = null,
    val isSlackApi: Boolean = false
)

object DowndetectorEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Genuine per-session measured readings only — zero synthetic complaint spikes!
    private val sessionHistory = ConcurrentHashMap<String, MutableList<Float>>()

    private val brasilCatalog = listOf(
        ServiceDef("Pix (BCB)", "pix", 0xFF32BCADL, "PX", null, "https://www.bcb.gov.br"),
        ServiceDef("Nubank", "nubank", 0xFF820AD1L, "NU", null, "https://nubank.com.br"),
        ServiceDef("Itaú", "itau", 0xFFEC7000L, "IT", null, "https://www.itau.com.br"),
        ServiceDef("Bradesco", "bradesco", 0xFFCC092FL, "BR", null, "https://banco.bradesco"),
        ServiceDef("Caixa", "caixa", 0xFF005CA9L, "CX", null, "https://www.caixa.gov.br"),
        ServiceDef("Banco do Brasil", "banco-do-brasil", 0xFFD4A017L, "BB", null, "https://www.bb.com.br"),
        ServiceDef("Santander", "santander", 0xFFEC0000L, "ST", null, "https://www.santander.com.br"),
        ServiceDef("PicPay", "picpay", 0xFF11C76FL, "PP", null, "https://picpay.com"),
        ServiceDef("Inter", "banco-inter", 0xFFFF7A00L, "IN", null, "https://inter.co"),
        ServiceDef("C6 Bank", "c6-bank", 0xFF263238L, "C6", null, "https://www.c6bank.com.br"),
        ServiceDef("Mercado Pago", "mercado-pago", 0xFF009EE3L, "MP", "https://status.mercadopago.com/api/v2/status.json", "https://www.mercadopago.com.br"),
        ServiceDef("PagBank", "pagbank", 0xFF00A859L, "PB", "https://status.pagseguro.uol.com.br/api/v2/status.json", "https://pagbank.com.br"),
        ServiceDef("Vivo", "vivo", 0xFF660099L, "VV", null, "https://www.vivo.com.br"),
        ServiceDef("Claro", "claro", 0xFFDA291CL, "CL", null, "https://www.claro.com.br"),
        ServiceDef("TIM", "tim", 0xFF004691L, "TM", null, "https://www.tim.com.br"),
        ServiceDef("WhatsApp", "whatsapp", 0xFF25D366L, "WA", null, "https://www.whatsapp.com"),
        ServiceDef("Instagram", "instagram", 0xFFE1306CL, "IG", null, "https://www.instagram.com"),
        ServiceDef("Discord", "discord", 0xFF5865F2L, "DC", "https://discordstatus.com/api/v2/status.json", "https://discord.com"),
        ServiceDef("Cloudflare", "cloudflare", 0xFFE65100L, "CF", "https://www.cloudflarestatus.com/api/v2/status.json", "https://www.cloudflare.com"),
        ServiceDef("OpenAI", "openai", 0xFF00695CL, "OA", "https://status.openai.com/api/v2/status.json", "https://openai.com"),
        ServiceDef("Locaweb", "locaweb", 0xFF1565C0L, "LW", "https://statusblog.locaweb.com.br/api/v2/status.json", "https://www.locaweb.com.br"),
        ServiceDef("Nuvemshop", "nuvemshop", 0xFF2B3E8FL, "NS", "https://status.nuvemshop.com.br/api/v2/status.json", "https://www.nuvemshop.com.br"),
        ServiceDef("Mercado Livre", "mercado-livre", 0xFFC29B00L, "ML", null, "https://www.mercadolivre.com.br"),
        ServiceDef("GOV.BR", "gov-br", 0xFF1351B4L, "GV", null, "https://www.gov.br")
    )

    private val globalCatalog = listOf(
        ServiceDef("Cloudflare", "cloudflare", 0xFFE65100L, "CF", "https://www.cloudflarestatus.com/api/v2/status.json", "https://www.cloudflare.com"),
        ServiceDef("GitHub", "github", 0xFF1F2937L, "GH", "https://www.githubstatus.com/api/v2/status.json", "https://github.com"),
        ServiceDef("Discord", "discord", 0xFF5865F2L, "DC", "https://discordstatus.com/api/v2/status.json", "https://discord.com"),
        ServiceDef("OpenAI", "openai", 0xFF00695CL, "OA", "https://status.openai.com/api/v2/status.json", "https://openai.com"),
        ServiceDef("Reddit", "reddit", 0xFFFF4500L, "RD", "https://www.redditstatus.com/api/v2/status.json", "https://www.reddit.com"),
        ServiceDef("Twitch", "twitch", 0xFF9146FFL, "TW", "https://status.twitch.tv/api/v2/status.json", "https://www.twitch.tv"),
        ServiceDef("Epic Games", "epic-games-store", 0xFF2D3748L, "EG", "https://status.epicgames.com/api/v2/status.json", "https://store.epicgames.com"),
        ServiceDef("Zoom", "zoom", 0xFF2D8CFFL, "ZM", "https://status.zoom.us/api/v2/status.json", "https://zoom.us"),
        ServiceDef("Dropbox", "dropbox", 0xFF0061FFL, "DB", "https://status.dropbox.com/api/v2/status.json", "https://www.dropbox.com"),
        ServiceDef("Vercel", "vercel", 0xFF111827L, "VC", "https://www.vercel-status.com/api/v2/status.json", "https://vercel.com"),
        ServiceDef("DigitalOcean", "digitalocean", 0xFF0080FFL, "DO", "https://status.digitalocean.com/api/v2/status.json", "https://www.digitalocean.com"),
        ServiceDef("Figma", "figma", 0xFFA259FFL, "FG", "https://status.figma.com/api/v2/status.json", "https://www.figma.com"),
        ServiceDef("Notion", "notion", 0xFF334155L, "NT", "https://www.notion-status.com/api/v2/status.json", "https://www.notion.so"),
        ServiceDef("Canva", "canva", 0xFF00C4CCL, "CV", "https://www.canvastatus.com/api/v2/status.json", "https://www.canva.com"),
        ServiceDef("Coinbase", "coinbase", 0xFF0052FFL, "CB", "https://status.coinbase.com/api/v2/status.json", "https://www.coinbase.com"),
        ServiceDef("Slack", "slack", 0xFF4A154BL, "SL", "https://status.slack.com/api/v2.0.0/current", "https://slack.com", isSlackApi = true),
        ServiceDef("Google", "google", 0xFF1E88E5L, "GG", null, "https://www.google.com"),
        ServiceDef("YouTube", "youtube", 0xFFDC2626L, "YT", null, "https://www.youtube.com"),
        ServiceDef("X (Twitter)", "twitter", 0xFF18181BL, "X", null, "https://x.com"),
        ServiceDef("Spotify", "spotify", 0xFF1DB954L, "SP", null, "https://open.spotify.com"),
        ServiceDef("Netflix", "netflix", 0xFFB71C1CL, "NF", null, "https://www.netflix.com"),
        ServiceDef("WhatsApp", "whatsapp", 0xFF25D366L, "WA", null, "https://www.whatsapp.com"),
        ServiceDef("Instagram", "instagram", 0xFFE1306CL, "IG", null, "https://www.instagram.com"),
        ServiceDef("Steam", "steam", 0xFF1B2838L, "ST", null, "https://store.steampowered.com")
    )

    /**
     * Strictly verifiable real-time telemetry ONLY:
     * - Official Statuspage v2 / Slack status APIs
     * - Direct live HTTP probes (latency + real HTTP 5xx detection)
     *
     * Note: downdetector.com.br and downdetector.com are protected by Cloudflare anti-bot checks
     * and do not expose a free public API, so we NEVER scrape/bypass them and NEVER synthesize
     * fake news-keyword complaint spikes. Users can open the real live Downdetector page directly
     * inside the app's WebView viewer for official complaint graphs.
     */
    suspend fun fetchLiveSnapshot(
        region: DowndetectorRegion = DowndetectorRegion.BRASIL
    ): DowndetectorLiveSnapshot = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val catalog = if (region == DowndetectorRegion.BRASIL) brasilCatalog else globalCatalog
        val pathPrefix = if (region == DowndetectorRegion.BRASIL) "fora-do-ar" else "status"
        val ddBase = if (region == DowndetectorRegion.BRASIL) "https://downdetector.com.br" else "https://downdetector.com"

        val (statusApiMap, probeMap) = coroutineScope {
            val statusDeferred = catalog.filter { it.statusApiUrl != null }.map { def ->
                async {
                    val res = if (def.isSlackApi) fetchSlackStatus(def.statusApiUrl!!) else fetchStatuspageV2(def.statusApiUrl!!)
                    def.slug to res
                }
            }
            val probeDeferred = catalog.filter { it.probeUrl != null }.map { def ->
                async { def.slug to probeServiceEndpoint(def.probeUrl!!) }
            }
            val statusResults = statusDeferred.awaitAll().mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()
            val probeResults = probeDeferred.awaitAll().toMap()
            statusResults to probeResults
        }

        val liveSourceOk = statusApiMap.isNotEmpty() || probeMap.values.any { it.latencyMs != null }

        val services = catalog.map { def ->
            val official = statusApiMap[def.slug]
            val officialLevel = official?.first ?: -1
            val officialDesc = official?.second.orEmpty()

            val probe = probeMap[def.slug]
            val latencyMs = probe?.latencyMs
            val httpCode = probe?.httpCode ?: 0
            val probeServerError = httpCode >= 500
            val probeFailed = latencyMs == null

            val finalLevel = when {
                officialLevel >= 0 -> officialLevel
                probeServerError -> 2
                latencyMs != null && latencyMs > 2500L -> 1
                else -> 0
            }

            val summary = when {
                officialLevel >= 1 && officialDesc.isNotBlank() -> officialDesc
                officialLevel == 0 && officialDesc.isNotBlank() ->
                    if (latencyMs != null) "$officialDesc • ${latencyMs} ms" else officialDesc
                probeServerError -> if (region == DowndetectorRegion.BRASIL) "HTTP $httpCode ao vivo" else "Live HTTP $httpCode"
                latencyMs != null -> if (region == DowndetectorRegion.BRASIL) "HTTP $httpCode • ${latencyMs} ms" else "HTTP $httpCode • ${latencyMs} ms"
                probeFailed -> if (region == DowndetectorRegion.BRASIL) "Sem resposta direta (bloqueio/timeout)" else "No direct response (blocked/timeout)"
                else -> if (region == DowndetectorRegion.BRASIL) "Toque para ver no Downdetector" else "Tap to view on Downdetector"
            }

            val sourceLabel = when {
                official != null -> "API Oficial"
                latencyMs != null -> "Sonda HTTP ao vivo"
                else -> "Sem resposta direta"
            }

            val realPoints = recordGenuineReading(
                key = "${region.name}_${def.slug}",
                statusLevel = finalLevel,
                latencyMs = latencyMs
            )

            DowndetectorService(
                name = def.name,
                slug = def.slug,
                url = "$ddBase/$pathPrefix/${def.slug}/",
                badgeColorHex = def.colorHex,
                shortCode = def.code,
                statusLevel = finalLevel,
                points = realPoints,
                updatedAt = nowStr,
                region = region,
                incidentSummary = summary,
                sourceLabel = sourceLabel,
                latencyMs = latencyMs,
                reportMentions = 0,
                ageLabel = "",
                isLiveAlert = officialLevel > 0 || probeServerError
            )
        }.sortedWith(
            compareByDescending<DowndetectorService> { it.statusLevel }
                .thenByDescending { it.isLiveAlert }
                .thenByDescending { it.sourceLabel == "API Oficial" }
                .thenBy { it.latencyMs ?: Long.MAX_VALUE }
        )

        val alertCount = services.count { it.statusLevel > 0 }
        DowndetectorLiveSnapshot(
            services = services,
            updatedAt = nowStr,
            activeAlertCount = alertCount,
            liveSourceOk = liveSourceOk
        )
    }

    suspend fun fetchLiveServices(
        region: DowndetectorRegion = DowndetectorRegion.BRASIL
    ): Pair<List<DowndetectorService>, String> {
        val snap = fetchLiveSnapshot(region)
        return Pair(snap.services, snap.updatedAt)
    }

    private fun fetchStatuspageV2(apiUrl: String): Pair<Int, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "TraceX-Android/1.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val root = JSONObject(resp.body?.string().orEmpty())
                val statusObj = root.optJSONObject("status") ?: return@runCatching null
                val ind = statusObj.optString("indicator", "none").lowercase(Locale.US)
                val desc = statusObj.optString("description", "")
                val level = when (ind) {
                    "critical", "major" -> 2
                    "minor", "maintenance" -> 1
                    else -> 0
                }
                Pair(level, desc)
            }
        }.getOrNull()
    }

    private fun fetchSlackStatus(apiUrl: String): Pair<Int, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "TraceX-Android/1.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val root = JSONObject(resp.body?.string().orEmpty())
                val status = root.optString("status", "ok").lowercase(Locale.US)
                val incidents = root.optJSONArray("active_incidents")
                val hasActive = incidents != null && incidents.length() > 0
                val level = when {
                    status != "ok" && hasActive -> 2
                    hasActive -> 1
                    else -> 0
                }
                val title = if (hasActive) incidents?.optJSONObject(0)?.optString("title").orEmpty() else "All Systems Operational"
                Pair(level, title.ifBlank { "All Systems Operational" })
            }
        }.getOrNull()
    }

    private data class ProbeOutcome(val latencyMs: Long?, val httpCode: Int)

    private fun probeServiceEndpoint(url: String): ProbeOutcome {
        return runCatching {
            val t0 = System.nanoTime()
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                ProbeOutcome(ms, resp.code)
            }
        }.getOrElse {
            ProbeOutcome(null, 0)
        }
    }

    private fun recordGenuineReading(
        key: String,
        statusLevel: Int,
        latencyMs: Long?
    ): List<Float> {
        val value = when {
            statusLevel >= 2 -> 0.90f
            statusLevel == 1 -> 0.58f
            latencyMs != null -> (0.08f + (latencyMs.toFloat() / 2500f) * 0.36f).coerceIn(0.08f, 0.44f)
            else -> 0.08f
        }
        val history = sessionHistory.getOrPut(key) { mutableListOf() }
        synchronized(history) {
            history.add(value)
            while (history.size > 16) history.removeAt(0)
            return if (history.size < 4) {
                List(16 - history.size) { value } + history.toList()
            } else {
                history.toList()
            }
        }
    }
}
