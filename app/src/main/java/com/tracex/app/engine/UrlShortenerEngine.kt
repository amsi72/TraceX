package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class UnshortResult(
    val finalUrl: String,
    val hops: List<String>,
    val statusCode: Int
)

object UrlShortenerEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun shorten(
        longUrl: String,
        provider: String,
        customAlias: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedUrl = URLEncoder.encode(longUrl.trim(), "UTF-8")
            val alias = customAlias.trim()
            val endpoint = when (provider) {
                "v.gd" -> {
                    val base = "https://v.gd/create.php?format=simple&url=$encodedUrl"
                    if (alias.isNotBlank()) "$base&shorturl=${URLEncoder.encode(alias, "UTF-8")}" else base
                }
                "TinyURL" -> "https://tinyurl.com/api-create.php?url=$encodedUrl"
                else -> {
                    val base = "https://is.gd/create.php?format=simple&url=$encodedUrl"
                    if (alias.isNotBlank()) "$base&shorturl=${URLEncoder.encode(alias, "UTF-8")}" else base
                }
            }
            val req = Request.Builder().url(endpoint).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string()?.trim().orEmpty()
                require(resp.isSuccessful && body.startsWith("http")) {
                    body.ifBlank { "Falha HTTP ${resp.code}" }
                }
                body
            }
        }
    }

    suspend fun expand(shortUrl: String): Result<UnshortResult> = withContext(Dispatchers.IO) {
        runCatching {
            var current = shortUrl.trim()
            if (!current.startsWith("http://") && !current.startsWith("https://")) {
                current = "https://$current"
            }
            val hops = mutableListOf<String>()
            var code = 200
            repeat(8) {
                hops.add(current)
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 6000
                    readTimeout = 6000
                    requestMethod = "GET"
                }
                code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    current = URL(URL(current), loc).toString()
                } else {
                    return@repeat
                }
            }
            UnshortResult(finalUrl = current, hops = hops, statusCode = code)
        }
    }
}
