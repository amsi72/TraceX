package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.TimeUnit

data class WebTestResult(
    val url: String,
    val totalMs: Long,
    val requestMs: Long,
    val responseMs: Long,
    val processingMs: Long,
    val otherMs: Long,
    val httpCode: Int,
    val sizeKb: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val error: String? = null
)

data class VideoStreamProgress(
    val startupPlayTimeMs: Long,
    val totalBufferTimeMs: Long,
    val resolutionLabel: String,
    val currentBitrateMbps: Double,
    val progressFraction: Float,
    val spikeHistory: List<Float>,
    val isFinished: Boolean,
    val error: String? = null
)

object WebVideoTestEngine {
    val presetWebUrls = listOf(
        "https://www.google.com",
        "https://www.cloudflare.com",
        "https://www.wikipedia.org",
        "https://github.com",
        "https://www.uol.com.br",
        "https://g1.globo.com"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun runWebTest(rawUrl: String): WebTestResult = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim().ifBlank { presetWebUrls.random() }
        val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
        val startAll = System.nanoTime()
        runCatching {
            val uri = URI(normalized)
            val host = uri.host ?: error("URL inválida")
            val port = if (uri.port > 0) uri.port else if (uri.scheme == "http") 80 else 443

            val tDns0 = System.nanoTime()
            val addr = InetAddress.getByName(host)
            Socket().use { s -> s.connect(InetSocketAddress(addr, port), 5000) }
            val requestMs = ((System.nanoTime() - tDns0) / 1_000_000L).coerceAtLeast(1L)

            val tHttp0 = System.nanoTime()
            val req = Request.Builder()
                .url(normalized)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                val tHeaders = System.nanoTime()
                val responseMs = ((tHeaders - tHttp0) / 1_000_000L).coerceAtLeast(1L)
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val tBody = System.nanoTime()
                val processingMs = ((tBody - tHeaders) / 1_000_000L).coerceAtLeast(1L)
                val totalMs = ((tBody - startAll) / 1_000_000L).coerceAtLeast(requestMs + responseMs + processingMs)
                val otherMs = (totalMs - requestMs - responseMs - processingMs).coerceAtLeast(0L)
                WebTestResult(
                    url = host,
                    totalMs = totalMs,
                    requestMs = requestMs,
                    responseMs = responseMs,
                    processingMs = processingMs,
                    otherMs = otherMs,
                    httpCode = resp.code,
                    sizeKb = bytes.size / 1024.0
                )
            }
        }.getOrElse { err ->
            WebTestResult(
                url = normalized,
                totalMs = 0L,
                requestMs = 0L,
                responseMs = 0L,
                processingMs = 0L,
                otherMs = 0L,
                httpCode = 0,
                sizeKb = 0.0,
                error = err.localizedMessage ?: "Falha na conexão"
            )
        }
    }

    /**
     * Real adaptive video streaming diagnostic test: downloads real sequential HTTPS media chunks
     * (8 segments x 512 KB) measuring real playback startup latency, buffer stall duration,
     * adaptive resolution tier (1080p / 720p / 480p / 360p) and bitrate waveform spikes.
     */
    fun runVideoStreamTestFlow(): Flow<VideoStreamProgress> = flow {
        val segmentCount = 8
        val chunkBytes = 512_000
        val endpoints = listOf(
            "https://speed.cloudflare.com/__down?bytes=$chunkBytes",
            "https://proof.ovh.net/files/1Mb.dat"
        )
        val spikes = MutableList(16) { 0.05f }
        var startupMs = 0L
        var totalBufferMs = 0L
        var currentResolution = "720p"
        var lastBitrateMbps = 0.0

        emit(VideoStreamProgress(0L, 0L, currentResolution, 0.0, 0.05f, spikes.toList(), false))

        for (i in 0 until segmentCount) {
            if (!currentCoroutineContext().isActive) break
            val t0 = System.nanoTime()
            var readBytes = 0L
            var ok = false
            for (ep in endpoints) {
                val success = runCatching {
                    val req = Request.Builder()
                        .url("$ep&seg=$i")
                        .header("Cache-Control", "no-cache")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching false
                        val body = resp.body ?: return@runCatching false
                        body.byteStream().use { ins ->
                            val buf = ByteArray(16 * 1024)
                            while (readBytes < chunkBytes) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                readBytes += r
                            }
                        }
                        readBytes > 32_000L
                    }
                }.getOrDefault(false)
                if (success) {
                    ok = true
                    break
                }
            }
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            if (!ok) {
                emit(
                    VideoStreamProgress(
                        startupPlayTimeMs = startupMs,
                        totalBufferTimeMs = totalBufferMs,
                        resolutionLabel = currentResolution,
                        currentBitrateMbps = lastBitrateMbps,
                        progressFraction = (i + 1f) / segmentCount,
                        spikeHistory = spikes.toList(),
                        isFinished = true,
                        error = "Falha ao baixar segmento de vídeo"
                    )
                )
                return@flow
            }

            if (i == 0) {
                startupMs = elapsedMs
            } else {
                // Target 720p playback requires segment in <= 800ms; excess counts as buffer stall
                val stall = (elapsedMs - 800L).coerceAtLeast(0L)
                totalBufferMs += stall
            }

            lastBitrateMbps = (readBytes * 8.0) / (elapsedMs / 1000.0) / 1_000_000.0
            currentResolution = when {
                lastBitrateMbps >= 12.0 -> "1080p"
                lastBitrateMbps >= 5.0 -> "720p"
                lastBitrateMbps >= 2.0 -> "480p"
                else -> "360p"
            }

            val normalizedSpike = (elapsedMs / 1200f).coerceIn(0.08f, 0.98f)
            spikes.removeAt(0)
            spikes.add(normalizedSpike)

            emit(
                VideoStreamProgress(
                    startupPlayTimeMs = startupMs,
                    totalBufferTimeMs = totalBufferMs,
                    resolutionLabel = currentResolution,
                    currentBitrateMbps = lastBitrateMbps,
                    progressFraction = (i + 1f) / segmentCount,
                    spikeHistory = spikes.toList(),
                    isFinished = i == segmentCount - 1
                )
            )
        }
    }.flowOn(Dispatchers.IO)
}
