package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object WebCrawlerEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun extractLinks(rawUrl: String): List<String> = withContext(Dispatchers.IO) {
        val url = if (rawUrl.startsWith("http")) rawUrl.trim() else "https://${rawUrl.trim()}"
        runCatching {
            val html = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching listOf("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val regex = Regex("""href=["'](https?://[^"'#\s]+)["']""", RegexOption.IGNORE_CASE)
            regex.findAll(html).map { it.groupValues[1] }.distinct().take(100).toList()
                .ifEmpty { listOf("Nenhum link externo encontrado.") }
        }.getOrElse { listOf("Erro: ${it.message}") }
    }
}
