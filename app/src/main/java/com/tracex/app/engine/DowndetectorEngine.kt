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
import java.util.TimeZone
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
    val statusLevel: Int, // 0 = Operational, 1 = Elevated/Minor, 2 = Major/Critical
    val points: List<Float>,
    val updatedAt: String,
    val region: DowndetectorRegion = DowndetectorRegion.BRASIL,
    val incidentSummary: String = "",
    val sourceLabel: String = "",
    val latencyMs: Long? = null,
    val reportMentions: Int = 0,
    val ageLabel: String = "",
    val isLiveAlert: Boolean = false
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
    val keywords: List<String>,
    val statusApiUrl: String? = null,
    val probeUrl: String? = null
)

private data class RssAlertItem(
    val title: String,
    val pubMillis: Long,
    val ageHours: Double
)

object DowndetectorEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Rolling real-time session sparklines keyed by region_slug
    private val sessionHistory = ConcurrentHashMap<String, MutableList<Float>>()

    private val brasilCatalog = listOf(
        ServiceDef("Pix", "pix", 0xFF32BCADL, "PX", listOf("pix"), null, "https://www.bcb.gov.br"),
        ServiceDef("PicPay", "picpay", 0xFF11C76FL, "PP", listOf("picpay"), null, "https://picpay.com"),
        ServiceDef("Nubank", "nubank", 0xFF820AD1L, "NU", listOf("nubank", "nu bank"), null, "https://nubank.com.br"),
        ServiceDef("Caixa", "caixa", 0xFF005CA9L, "CX", listOf("caixa", "caixa tem", "caixatem"), null, "https://www.caixa.gov.br"),
        ServiceDef("Itaú", "itau", 0xFFEC7000L, "IT", listOf("itaú", "itau"), null, "https://www.itau.com.br"),
        ServiceDef("Bradesco", "bradesco", 0xFFCC092FL, "BR", listOf("bradesco"), null, "https://banco.bradesco"),
        ServiceDef("Banco do Brasil", "banco-do-brasil", 0xFFD4A017L, "BB", listOf("banco do brasil"), null, "https://www.bb.com.br"),
        ServiceDef("Santander", "santander", 0xFFEC0000L, "ST", listOf("santander"), null, "https://www.santander.com.br"),
        ServiceDef("Inter", "banco-inter", 0xFFFF7A00L, "IN", listOf("banco inter", "inter "), null, "https://inter.co"),
        ServiceDef("C6 Bank", "c6-bank", 0xFF263238L, "C6", listOf("c6 bank", "c6bank"), null, "https://www.c6bank.com.br"),
        ServiceDef("Mercado Pago", "mercado-pago", 0xFF009EE3L, "MP", listOf("mercado pago", "mercadopago"), "https://status.mercadopago.com/api/v2/status.json", "https://www.mercadopago.com.br"),
        ServiceDef("PagBank", "pagbank", 0xFF00A859L, "PB", listOf("pagbank", "pagseguro"), "https://status.pagseguro.uol.com.br/api/v2/status.json", "https://pagbank.com.br"),
        ServiceDef("Vivo", "vivo", 0xFF660099L, "VV", listOf("vivo ", "operadora vivo", "vivo fibra"), null, "https://www.vivo.com.br"),
        ServiceDef("Claro", "claro", 0xFFDA291CL, "CL", listOf("claro ", "claro net", "operadora claro"), null, "https://www.claro.com.br"),
        ServiceDef("TIM", "tim", 0xFF004691L, "TM", listOf("tim ", "operadora tim"), null, "https://www.tim.com.br"),
        ServiceDef("WhatsApp", "whatsapp", 0xFF25D366L, "WA", listOf("whatsapp"), null, "https://www.whatsapp.com"),
        ServiceDef("Instagram", "instagram", 0xFFE1306CL, "IG", listOf("instagram"), null, "https://www.instagram.com"),
        ServiceDef("X (Twitter)", "twitter", 0xFF18181BL, "X", listOf("twitter", "x fora do ar", "x apresenta", "x, antigo", "x está fora"), null, "https://x.com"),
        ServiceDef("Spotify", "spotify", 0xFF1DB954L, "SP", listOf("spotify"), null, "https://open.spotify.com"),
        ServiceDef("Discord", "discord", 0xFF5865F2L, "DC", listOf("discord"), "https://discordstatus.com/api/v2/status.json", "https://discord.com"),
        ServiceDef("YouTube", "youtube", 0xFFDC2626L, "YT", listOf("youtube"), null, "https://www.youtube.com"),
        ServiceDef("Netflix", "netflix", 0xFFB71C1CL, "NF", listOf("netflix"), null, "https://www.netflix.com"),
        ServiceDef("Mercado Livre", "mercado-livre", 0xFFC29B00L, "ML", listOf("mercado livre", "mercadolivre"), null, "https://www.mercadolivre.com.br"),
        ServiceDef("iFood", "ifood", 0xFFEA1D2CL, "IF", listOf("ifood"), null, "https://www.ifood.com.br"),
        ServiceDef("GOV.BR", "gov-br", 0xFF1351B4L, "GV", listOf("gov.br", "govbr", "meu inss", "dataprev"), null, "https://www.gov.br"),
        ServiceDef("Xbox Live", "xbox-live", 0xFF107C10L, "XB", listOf("xbox"), null, "https://www.xbox.com"),
        ServiceDef("PlayStation", "playstation-network", 0xFF1D4ED8L, "PS", listOf("playstation", "psn"), null, "https://www.playstation.com"),
        ServiceDef("Steam", "steam", 0xFF1B2838L, "ST", listOf("steam"), null, "https://store.steampowered.com"),
        ServiceDef("Cloudflare", "cloudflare", 0xFFE65100L, "CF", listOf("cloudflare"), "https://www.cloudflarestatus.com/api/v2/status.json", "https://www.cloudflare.com"),
        ServiceDef("OpenAI", "openai", 0xFF00695CL, "OA", listOf("openai", "chatgpt"), "https://status.openai.com/api/v2/status.json", "https://openai.com"),
        ServiceDef("Locaweb", "locaweb", 0xFF1565C0L, "LW", listOf("locaweb"), "https://statusblog.locaweb.com.br/api/v2/status.json", "https://www.locaweb.com.br"),
        ServiceDef("Nuvemshop", "nuvemshop", 0xFF2B3E8FL, "NS", listOf("nuvemshop"), "https://status.nuvemshop.com.br/api/v2/status.json", "https://www.nuvemshop.com.br")
    )

    private val globalCatalog = listOf(
        ServiceDef("Cloudflare", "cloudflare", 0xFFE65100L, "CF", listOf("cloudflare"), "https://www.cloudflarestatus.com/api/v2/status.json", "https://www.cloudflare.com"),
        ServiceDef("GitHub", "github", 0xFF1F2937L, "GH", listOf("github"), "https://www.githubstatus.com/api/v2/status.json", "https://github.com"),
        ServiceDef("Discord", "discord", 0xFF5865F2L, "DC", listOf("discord"), "https://discordstatus.com/api/v2/status.json", "https://discord.com"),
        ServiceDef("OpenAI", "openai", 0xFF00695CL, "OA", listOf("openai", "chatgpt"), "https://status.openai.com/api/v2/status.json", "https://openai.com"),
        ServiceDef("Yahoo Mail", "yahoo-mail", 0xFF6001D2L, "YM", listOf("yahoo mail", "yahoo "), null, "https://mail.yahoo.com"),
        ServiceDef("Microsoft 365", "microsoft-365", 0xFF0284C7L, "MS", listOf("outlook", "microsoft 365", "microsoft teams", "office 365"), null, "https://www.microsoft.com"),
        ServiceDef("X (Twitter)", "twitter", 0xFF18181BL, "X", listOf("twitter", "x down", "is x down", "x outage", "x is down"), null, "https://x.com"),
        ServiceDef("Spotify", "spotify", 0xFF1DB954L, "SP", listOf("spotify"), null, "https://open.spotify.com"),
        ServiceDef("AWS", "aws-amazon-web-services", 0xFF37474FL, "AW", listOf("aws", "amazon web services"), null, "https://aws.amazon.com"),
        ServiceDef("Google", "google", 0xFF1E88E5L, "GG", listOf("google ", "gmail", "google cloud"), null, "https://www.google.com"),
        ServiceDef("YouTube", "youtube", 0xFFDC2626L, "YT", listOf("youtube"), null, "https://www.youtube.com"),
        ServiceDef("WhatsApp", "whatsapp", 0xFF25D366L, "WA", listOf("whatsapp"), null, "https://www.whatsapp.com"),
        ServiceDef("Instagram", "instagram", 0xFFE1306CL, "IG", listOf("instagram"), null, "https://www.instagram.com"),
        ServiceDef("Reddit", "reddit", 0xFFFF4500L, "RD", listOf("reddit"), "https://www.redditstatus.com/api/v2/status.json", "https://www.reddit.com"),
        ServiceDef("Twitch", "twitch", 0xFF9146FFL, "TW", listOf("twitch"), "https://status.twitch.tv/api/v2/status.json", "https://www.twitch.tv"),
        ServiceDef("Xbox Live", "xbox-live", 0xFF107C10L, "XB", listOf("xbox"), null, "https://www.xbox.com"),
        ServiceDef("PlayStation", "playstation-network", 0xFF1D4ED8L, "PS", listOf("playstation", "psn"), null, "https://www.playstation.com"),
        ServiceDef("Steam", "steam", 0xFF1B2838L, "ST", listOf("steam"), null, "https://store.steampowered.com"),
        ServiceDef("Epic Games", "epic-games-store", 0xFF2D3748L, "EG", listOf("epic games", "fortnite"), "https://status.epicgames.com/api/v2/status.json", "https://store.epicgames.com"),
        ServiceDef("Minecraft", "minecraft", 0xFF3B8526L, "MC", listOf("minecraft", "mojang"), null, "https://www.minecraft.net"),
        ServiceDef("Netflix", "netflix", 0xFFB71C1CL, "NF", listOf("netflix"), null, "https://www.netflix.com"),
        ServiceDef("Zoom", "zoom", 0xFF2D8CFFL, "ZM", listOf("zoom"), "https://status.zoom.us/api/v2/status.json", "https://zoom.us"),
        ServiceDef("Slack", "slack", 0xFF4A154BL, "SL", listOf("slack"), null, "https://slack.com"),
        ServiceDef("Dropbox", "dropbox", 0xFF0061FFL, "DB", listOf("dropbox"), "https://status.dropbox.com/api/v2/status.json", "https://www.dropbox.com"),
        ServiceDef("Vercel", "vercel", 0xFF111827L, "VC", listOf("vercel"), "https://www.vercel-status.com/api/v2/status.json", "https://vercel.com"),
        ServiceDef("DigitalOcean", "digitalocean", 0xFF0080FFL, "DO", listOf("digitalocean"), "https://status.digitalocean.com/api/v2/status.json", "https://www.digitalocean.com"),
        ServiceDef("Figma", "figma", 0xFFA259FFL, "FG", listOf("figma"), "https://status.figma.com/api/v2/status.json", "https://www.figma.com"),
        ServiceDef("Notion", "notion", 0xFF334155L, "NT", listOf("notion"), "https://www.notion-status.com/api/v2/status.json", "https://www.notion.so"),
        ServiceDef("Canva", "canva", 0xFF00C4CCL, "CV", listOf("canva"), "https://www.canvastatus.com/api/v2/status.json", "https://www.canva.com"),
        ServiceDef("Coinbase", "coinbase", 0xFF0052FFL, "CB", listOf("coinbase"), "https://status.coinbase.com/api/v2/status.json", "https://www.coinbase.com")
    )

    suspend fun fetchLiveSnapshot(
        region: DowndetectorRegion = DowndetectorRegion.BRASIL
    ): DowndetectorLiveSnapshot = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val catalog = if (region == DowndetectorRegion.BRASIL) brasilCatalog else globalCatalog
        val pathPrefix = if (region == DowndetectorRegion.BRASIL) "fora-do-ar" else "status"
        val ddBase = if (region == DowndetectorRegion.BRASIL) "https://downdetector.com.br" else "https://downdetector.com"

        // 1. Fetch real-time Downdetector & outage RSS feeds + Official Statuspage APIs + live HTTP probes in parallel
        val rssUrls = if (region == DowndetectorRegion.BRASIL) {
            listOf(
                "https://news.google.com/rss/search?q=downdetector+when:2d&hl=pt-BR&gl=BR&ceid=BR:pt-419",
                "https://news.google.com/rss/search?q=%22fora+do+ar%22+(app+OR+pix+OR+banco+OR+site+OR+servidor+OR+rede)+when:1d&hl=pt-BR&gl=BR&ceid=BR:pt-419"
            )
        } else {
            listOf(
                "https://news.google.com/rss/search?q=downdetector+when:2d&hl=en-US&gl=US&ceid=US:en",
                "https://news.google.com/rss/search?q=(outage+OR+%22is+down%22)+(app+OR+mail+OR+cloud+OR+server+OR+network)+when:1d&hl=en-US&gl=US&ceid=US:en"
            )
        }

        val (rssAlerts, statusApiMap, probeLatencyMap) = coroutineScope {
            val rssDeferred = rssUrls.map { u -> async { fetchRssAlerts(u) } }
            val statusDeferred = catalog.filter { it.statusApiUrl != null }.map { def ->
                async { def.slug to fetchStatuspageV2(def.statusApiUrl!!) }
            }
            val probeDeferred = catalog.take(16).filter { it.probeUrl != null }.map { def ->
                async { def.slug to probeServiceEndpoint(def.probeUrl!!) }
            }

            val mergedRss = rssDeferred.awaitAll().flatten()
                .distinctBy { it.title.lowercase(Locale.US) }
                .sortedBy { it.ageHours }
            val statusMap = statusDeferred.awaitAll().mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()
            val probeMap = probeDeferred.awaitAll().toMap()
            Triple(mergedRss, statusMap, probeMap)
        }

        val liveSourceOk = rssAlerts.isNotEmpty() || statusApiMap.isNotEmpty() || probeLatencyMap.values.any { it.first != null }

        // 2. Match real-time alerts, official Statuspage incidents, and live HTTP probe health to each service
        val services = catalog.map { def ->
            val matchedRss = rssAlerts.filter { item ->
                val lower = item.title.lowercase(Locale.getDefault())
                def.keywords.any { kw -> lower.contains(kw) }
            }
            val newestAlert = matchedRss.minByOrNull { it.ageHours }
            val mentions = matchedRss.size

            val official = statusApiMap[def.slug]
            val officialLevel = official?.first ?: 0
            val officialDesc = official?.second.orEmpty()

            val probe = probeLatencyMap[def.slug]
            val latencyMs = probe?.first
            val probeHttpErr = probe?.second == true

            val rssLevel = when {
                newestAlert != null && newestAlert.ageHours <= 8.0 -> 2
                newestAlert != null && (newestAlert.ageHours <= 24.0 || mentions >= 3) -> 1
                newestAlert != null && newestAlert.ageHours <= 48.0 -> 1
                else -> 0
            }
            val probeLevel = when {
                probeHttpErr -> 1
                latencyMs != null && latencyMs > 2200L -> 1
                else -> 0
            }

            val finalLevel = maxOf(rssLevel, officialLevel, probeLevel)
            val ageText = newestAlert?.let { formatAgeHours(it.ageHours, region) }.orEmpty()

            val summary = when {
                officialLevel >= 1 && officialDesc.isNotBlank() -> officialDesc
                newestAlert != null -> newestAlert.title.substringBeforeLast(" - ").trim()
                probeHttpErr -> if (region == DowndetectorRegion.BRASIL) "Falha ou lentidão na resposta HTTP ao vivo" else "Live HTTP endpoint slow or unreachable"
                officialDesc.isNotBlank() -> officialDesc
                latencyMs != null -> if (region == DowndetectorRegion.BRASIL) "Operando normalmente • ${latencyMs} ms" else "Operational • ${latencyMs} ms"
                else -> if (region == DowndetectorRegion.BRASIL) "Monitoramento ativo" else "Active monitoring"
            }

            val sourceLabel = when {
                newestAlert != null && official != null -> "Downdetector Alerts + Status Oficial"
                newestAlert != null -> "Alertas Downdetector ($mentions)"
                official != null -> "Status Oficial API"
                latencyMs != null -> "Sonda HTTP ao vivo"
                else -> "Downdetector"
            }

            val points = buildRealTimeSparkline(
                key = "${region.name}_${def.slug}",
                matchedAlerts = matchedRss,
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
                points = points,
                updatedAt = nowStr,
                region = region,
                incidentSummary = summary,
                sourceLabel = sourceLabel,
                latencyMs = latencyMs,
                reportMentions = mentions,
                ageLabel = ageText,
                isLiveAlert = newestAlert != null || officialLevel > 0 || probeHttpErr
            )
        }.sortedWith(
            compareByDescending<DowndetectorService> { it.statusLevel }
                .thenByDescending { it.isLiveAlert }
                .thenByDescending { it.reportMentions }
                .thenByDescending { it.latencyMs ?: 0L }
        ).take(20)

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

    private fun fetchRssAlerts(url: String): List<RssAlertItem> {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TraceX-Android/1.3")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val xml = resp.body?.string().orEmpty()
                parseRssItems(xml)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseRssItems(xml: String): List<RssAlertItem> {
        val itemRegex = Regex("""<item>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
        val titleRegex = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
        val pubRegex = Regex("""<pubDate>(.*?)</pubDate>""", RegexOption.DOT_MATCHES_ALL)
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
        val now = System.currentTimeMillis()
        val noiseKeywords = listOf(
            "chuva", "litoral", "atmosférica", "meteorol", "previsão", "raios", "trovoadas",
            "power outage", "airport", "weather", "hurricane", "storm", "defensivos"
        )

        val out = mutableListOf<RssAlertItem>()
        itemRegex.findAll(xml).forEach { m ->
            val block = m.groupValues[1]
            val rawTitle = titleRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
                .replace("<![CDATA[", "").replace("]]>", "")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .trim()
            if (rawTitle.isBlank()) return@forEach
            val lower = rawTitle.lowercase(Locale.getDefault())
            if (noiseKeywords.any { lower.contains(it) }) return@forEach

            val pubStr = pubRegex.find(block)?.groupValues?.getOrNull(1).orEmpty().trim()
            val pubMs = runCatching { fmt.parse(pubStr)?.time }.getOrNull() ?: now
            val ageHours = ((now - pubMs).coerceAtLeast(0L)) / 3_600_000.0
            if (ageHours <= 52.0) {
                out.add(RssAlertItem(rawTitle, pubMs, ageHours))
            }
        }
        return out
    }

    private fun fetchStatuspageV2(apiUrl: String): Pair<Int, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "TraceX-Android/1.3")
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

    private fun probeServiceEndpoint(url: String): Pair<Long?, Boolean> {
        return runCatching {
            val t0 = System.nanoTime()
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val isServerError = resp.code >= 500
                Pair(ms, isServerError)
            }
        }.getOrElse {
            Pair(null, false)
        }
    }

    private fun buildRealTimeSparkline(
        key: String,
        matchedAlerts: List<RssAlertItem>,
        statusLevel: Int,
        latencyMs: Long?
    ): List<Float> {
        val bins = FloatArray(16) { 0.14f }
        // Map real incident timestamps onto the 16 time buckets (covering last 24h -> now on the right)
        if (matchedAlerts.isNotEmpty()) {
            matchedAlerts.forEach { alert ->
                val hoursClamped = alert.ageHours.coerceIn(0.0, 24.0)
                val idx = (15 - ((hoursClamped / 24.0) * 15.0).toInt()).coerceIn(0, 15)
                val boost = if (alert.ageHours <= 6.0) 0.45f else 0.30f
                bins[idx] = (bins[idx] + boost).coerceAtMost(0.96f)
                if (idx > 0) bins[idx - 1] = (bins[idx - 1] + boost * 0.45f).coerceAtMost(0.88f)
                if (idx < 15) bins[idx + 1] = (bins[idx + 1] + boost * 0.65f).coerceAtMost(0.96f)
            }
        }

        // Incorporate live session probe readings so the right edge evolves organically on every refresh
        val livePoint = when {
            statusLevel >= 2 -> 0.88f
            statusLevel == 1 -> 0.62f
            latencyMs != null -> (0.14f + (latencyMs.toFloat() / 2200f) * 0.42f).coerceIn(0.12f, 0.56f)
            else -> 0.18f
        }
        val history = sessionHistory.getOrPut(key) { mutableListOf() }
        synchronized(history) {
            history.add(livePoint)
            while (history.size > 16) history.removeAt(0)
            val offset = (16 - history.size).coerceAtLeast(0)
            for (i in history.indices) {
                val targetIdx = offset + i
                bins[targetIdx] = maxOf(bins[targetIdx], history[i]).coerceIn(0.10f, 0.96f)
            }
        }
        return bins.toList()
    }

    private fun formatAgeHours(hours: Double, region: DowndetectorRegion): String {
        val mins = (hours * 60.0).toInt().coerceAtLeast(1)
        return if (region == DowndetectorRegion.BRASIL) {
            when {
                mins < 60 -> "há ${mins} min"
                hours < 24.0 -> "há ${hours.toInt()}h"
                else -> "há ${(hours / 24.0).toInt()}d"
            }
        } else {
            when {
                mins < 60 -> "${mins}m ago"
                hours < 24.0 -> "${hours.toInt()}h ago"
                else -> "${(hours / 24.0).toInt()}d ago"
            }
        }
    }
}
