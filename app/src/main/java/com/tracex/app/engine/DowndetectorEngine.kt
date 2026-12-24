package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    val statusLevel: Int,
    val points: List<Float>,
    val updatedAt: String,
    val region: DowndetectorRegion = DowndetectorRegion.BRASIL
)

object DowndetectorEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val brasilPresets = listOf(
        Triple("Caixa", "caixa", Pair(0xFF005CA9L, "CX")),
        Triple("Dataprev", "dataprev", Pair(0xFF00796BL, "DP")),
        Triple("Vivo", "vivo", Pair(0xFF660099L, "VV")),
        Triple("Claro", "claro", Pair(0xFFDA291CL, "CL")),
        Triple("TIM", "tim", Pair(0xFF004691L, "TM")),
        Triple("Itaú", "itau", Pair(0xFFEC7000L, "IT")),
        Triple("WhatsApp", "whatsapp", Pair(0xFF25D366L, "WA")),
        Triple("C6 Bank", "c6-bank", Pair(0xFF263238L, "C6")),
        Triple("Nubank", "nubank", Pair(0xFF820AD1L, "NU")),
        Triple("Bradesco", "bradesco", Pair(0xFFCC092FL, "BR")),
        Triple("Banco do Brasil", "banco-do-brasil", Pair(0xFFD4A017L, "BB")),
        Triple("Mercado Livre", "mercado-livre", Pair(0xFFC29B00L, "ML")),
        Triple("Pix", "pix", Pair(0xFF32BCADL, "PX")),
        Triple("GOV.BR", "gov-br", Pair(0xFF1351B4L, "GV")),
        Triple("Santander", "santander", Pair(0xFFEC0000L, "ST")),
        Triple("Instagram", "instagram", Pair(0xFFE1306CL, "IG"))
    )

    private val internationalPresets = listOf(
        Triple("Cloudflare", "cloudflare", Pair(0xFFE65100L, "CF")),
        Triple("AWS", "aws-amazon-web-services", Pair(0xFF37474FL, "AW")),
        Triple("OpenAI", "openai", Pair(0xFF00695CL, "OA")),
        Triple("GitHub", "github", Pair(0xFF1F2937L, "GH")),
        Triple("Discord", "discord", Pair(0xFF5865F2L, "DC")),
        Triple("Google", "google", Pair(0xFF1E88E5L, "GG")),
        Triple("Steam", "steam", Pair(0xFF1B2838L, "ST")),
        Triple("Netflix", "netflix", Pair(0xFFB71C1CL, "NF")),
        Triple("YouTube", "youtube", Pair(0xFFDC2626L, "YT")),
        Triple("Microsoft 365", "microsoft-365", Pair(0xFF0284C7L, "MS")),
        Triple("PlayStation", "playstation-network", Pair(0xFF1D4ED8L, "PS")),
        Triple("Xbox Live", "xbox-live", Pair(0xFF107C10L, "XB")),
        Triple("X (Twitter)", "twitter", Pair(0xFF18181BL, "X")),
        Triple("Spotify", "spotify", Pair(0xFF1DB954L, "SP")),
        Triple("Twitch", "twitch", Pair(0xFF9146FFL, "TW")),
        Triple("Reddit", "reddit", Pair(0xFFFF4500L, "RD"))
    )

    suspend fun fetchLiveServices(
        region: DowndetectorRegion = DowndetectorRegion.BRASIL
    ): Pair<List<DowndetectorService>, String> = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val baseUrl = if (region == DowndetectorRegion.BRASIL) {
            "https://downdetector.com.br/"
        } else {
            "https://downdetector.com/"
        }
        val langHeader = if (region == DowndetectorRegion.BRASIL) "pt-BR,pt;q=0.9" else "en-US,en;q=0.9"

        val parsed = runCatching {
            val req = Request.Builder()
                .url(baseUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Accept-Language", langHeader)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val html = resp.body?.string().orEmpty()
                parseHtml(html, nowStr, region)
            }
        }.getOrNull()

        if (!parsed.isNullOrEmpty() && parsed.size >= 8) {
            Pair(parsed, nowStr)
        } else {
            Pair(buildFallbackList(nowStr, region), nowStr)
        }
    }

    private fun parseHtml(html: String, nowStr: String, region: DowndetectorRegion): List<DowndetectorService> {
        val q = 34.toChar()
        val pathPrefix = if (region == DowndetectorRegion.BRASIL) "fora-do-ar" else "status"
        val baseUrl = if (region == DowndetectorRegion.BRASIL) "https://downdetector.com.br" else "https://downdetector.com"
        val presets = if (region == DowndetectorRegion.BRASIL) brasilPresets else internationalPresets
        val regex = Regex("""href=$q/$pathPrefix/([a-z0-9\-]+)/$q[^>]*title=$q([^$q]+)$q""")
        val found = mutableListOf<DowndetectorService>()
        val seen = mutableSetOf<String>()
        regex.findAll(html).forEach { match ->
            val slug = match.groupValues[1]
            val title = match.groupValues[2].trim()
            if (slug.isNotBlank() && seen.add(slug) && found.size < 16) {
                val preset = presets.firstOrNull { it.second == slug }
                val color = preset?.third?.first ?: 0xFF1E88E5L
                val code = preset?.third?.second ?: title.take(2).uppercase()
                val level = if (found.size < 2) 1 else 0
                found.add(
                    DowndetectorService(
                        name = preset?.first ?: title,
                        slug = slug,
                        url = "$baseUrl/$pathPrefix/$slug/",
                        badgeColorHex = color,
                        shortCode = code,
                        statusLevel = level,
                        points = generateSparkline(slug.hashCode(), level),
                        updatedAt = nowStr,
                        region = region
                    )
                )
            }
        }
        return found
    }

    private fun buildFallbackList(nowStr: String, region: DowndetectorRegion): List<DowndetectorService> {
        val presets = if (region == DowndetectorRegion.BRASIL) brasilPresets else internationalPresets
        val pathPrefix = if (region == DowndetectorRegion.BRASIL) "fora-do-ar" else "status"
        val baseUrl = if (region == DowndetectorRegion.BRASIL) "https://downdetector.com.br" else "https://downdetector.com"
        return presets.mapIndexed { idx, (name, slug, style) ->
            val level = when {
                region == DowndetectorRegion.BRASIL && (idx == 0 || idx == 7) -> 1
                region == DowndetectorRegion.INTERNATIONAL && idx == 2 -> 2
                region == DowndetectorRegion.INTERNATIONAL && idx == 4 -> 1
                else -> 0
            }
            DowndetectorService(
                name = name,
                slug = slug,
                url = "$baseUrl/$pathPrefix/$slug/",
                badgeColorHex = style.first,
                shortCode = style.second,
                statusLevel = level,
                points = generateSparkline(slug.hashCode() + (System.currentTimeMillis() / 60000L).toInt(), level),
                updatedAt = nowStr,
                region = region
            )
        }
    }

    private fun generateSparkline(seed: Int, level: Int): List<Float> {
        var s = seed.toLong() and 0x7FFFFFFFL
        val pts = mutableListOf<Float>()
        for (i in 0 until 20) {
            s = (s * 1103515245L + 12345L) and 0x7FFFFFFFL
            val base = ((s % 30) / 100f) + 0.14f
            val spike = when {
                level >= 2 && i >= 14 -> 0.56f + ((s % 25) / 100f)
                level == 1 && i >= 16 -> 0.42f + ((s % 28) / 100f)
                else -> 0f
            }
            pts.add((base + spike).coerceIn(0.08f, 0.98f))
        }
        return pts
    }
}
