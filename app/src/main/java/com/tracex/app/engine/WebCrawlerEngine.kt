package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

data class CrawlResult(
    val statusCode: Int,
    val title: String,
    val links: List<String>
)

object WebCrawlerEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun crawl(rawUrl: String): Result<CrawlResult> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                rawUrl.trim()
            } else {
                "https://${rawUrl.trim()}"
            }
            val baseUri = URI(normalized)
            val req = Request.Builder()
                .url(normalized)
                .header("User-Agent", "TraceX-Crawler/1.1")
                .build()

            client.newCall(req).execute().use { resp ->
                val html = resp.body?.string().orEmpty()
                val title = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()

                val hrefRegex = Regex("""href\s*=\s*["']([^"'#]+)["']""", RegexOption.IGNORE_CASE)
                val links = linkedSetOf<String>()
                hrefRegex.findAll(html).forEach { m ->
                    val rawHref = m.groupValues[1].trim()
                    if (rawHref.isNotBlank() && !rawHref.startsWith("javascript:") && !rawHref.startsWith("mailto:")) {
                        runCatching {
                            val resolved = baseUri.resolve(rawHref).toString()
                            links.add(resolved)
                        }
                    }
                }
                CrawlResult(
                    statusCode = resp.code,
                    title = title.ifBlank { normalized },
                    links = links.toList()
                )
            }
        }
    }
}
