package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

object WebCrawlerEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun extractLinks(rawUrl: String): List<String> = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return@withContext listOf("Informe uma URL válida.")
        val url = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
        runCatching {
            val baseUri = URI(url)
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,*/*")
                .build()
            val html = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching listOf("HTTP ${resp.code} em $url")
                resp.body?.string().orEmpty()
            }
            val regex = Regex("""href\s*=\s*["']([^"'#]+)["']""", RegexOption.IGNORE_CASE)
            val resolved = regex.findAll(html).mapNotNull { m ->
                val raw = m.groupValues[1].trim()
                if (raw.isBlank() || raw.startsWith("javascript:", true) || raw.startsWith("mailto:", true)) {
                    null
                } else {
                    runCatching { baseUri.resolve(raw).toString() }.getOrNull()
                }
            }.filter { it.startsWith("http://") || it.startsWith("https://") }
                .distinct()
                .take(150)
                .toList()
            if (resolved.isEmpty()) {
                listOf("HTTP 200 OK — Nenhum link encontrado em $url")
            } else {
                listOf("Encontrados ${resolved.size} links em $url:") + resolved
            }
        }.getOrElse { listOf("Erro: ${it.message}") }
    }
}
