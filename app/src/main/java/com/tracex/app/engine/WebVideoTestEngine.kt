package com.tracex.app.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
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

enum class VideoTierStatus {
    PENDING,
    TESTING,
    SMOOTH,
    STALL,
    FAIL
}

data class VideoTierSpec(
    val label: String,
    val targetBitrateMbps: Double,
    val maxWindowMs: Long = 3200L
)

data class VideoTierResult(
    val label: String,
    val targetBitrateMbps: Double,
    val playTimeMs: Long = 0L,
    val bufferTimeMs: Long = 0L,
    val achievedMbps: Double = 0.0,
    val status: VideoTierStatus = VideoTierStatus.PENDING
)

data class VideoTestRecord(
    val id: Long = System.currentTimeMillis(),
    val timestamp: Long = System.currentTimeMillis(),
    val networkType: String = "WIFI",
    val networkName: String = "",
    val bestResolution: String = "—",
    val totalPlayMs: Long = 0L,
    val totalBufferMs: Long = 0L,
    val avgThroughputMbps: Double = 0.0,
    val tiers: List<VideoTierResult> = emptyList()
)

data class MultiResStreamProgress(
    val tiers: List<VideoTierResult>,
    val currentTierIndex: Int,
    val totalPlayMs: Long,
    val totalBufferMs: Long,
    val bestResolution: String,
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

    val resolutionTiers = listOf(
        VideoTierSpec("240p", 0.40, 2600L),
        VideoTierSpec("360p", 0.75, 2800L),
        VideoTierSpec("480p", 1.50, 3000L),
        VideoTierSpec("720p", 3.50, 3200L),
        VideoTierSpec("1080p", 6.00, 3200L),
        VideoTierSpec("1440p", 12.00, 3200L),
        VideoTierSpec("2160p", 25.00, 3400L)
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun detectNetworkInfo(context: Context): Pair<String, String> {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> "OTHER" to "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    @Suppress("DEPRECATION")
                    val rawSsid = wm?.connectionInfo?.ssid?.replace("\"", "")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                    "WIFI" to (rawSsid ?: "Wi-Fi")
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE" to "Mobile"
                else -> "OTHER" to "Network"
            }
        }.getOrDefault("OTHER" to "Network")
    }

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
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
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
     * Sequential multi-resolution adaptive streaming test (240p -> 360p -> 480p -> 720p -> 1080p -> 1440p -> 2160p).
     * Each tier runs a time-boxed (~2.6-3.4s max) real HTTPS media byte stream measuring startup/play time
     * (time to buffer ~2 s of that tier's bitrate), stall/buffer time beyond real-time budget,
     * achieved Mbps, and pass/fail status.
     */
    fun runMultiResolutionTestFlow(): Flow<MultiResStreamProgress> = flow {
        val tiersState = resolutionTiers.map {
            VideoTierResult(label = it.label, targetBitrateMbps = it.targetBitrateMbps, status = VideoTierStatus.PENDING)
        }.toMutableList()
        val spikes = MutableList(24) { 0.06f }
        var totalPlayMs = 0L
        var totalBufferMs = 0L
        var bestSmooth = "—"
        var lastMbps = 0.0

        val playbackWindowSec = 2.0

        emit(
            MultiResStreamProgress(
                tiers = tiersState.toList(),
                currentTierIndex = 0,
                totalPlayMs = 0L,
                totalBufferMs = 0L,
                bestResolution = bestSmooth,
                currentBitrateMbps = 0.0,
                progressFraction = 0.02f,
                spikeHistory = spikes.toList(),
                isFinished = false
            )
        )

        for (i in resolutionTiers.indices) {
            if (!currentCoroutineContext().isActive) break
            val spec = resolutionTiers[i]
            tiersState[i] = tiersState[i].copy(status = VideoTierStatus.TESTING)
            emit(
                MultiResStreamProgress(
                    tiers = tiersState.toList(),
                    currentTierIndex = i,
                    totalPlayMs = totalPlayMs,
                    totalBufferMs = totalBufferMs,
                    bestResolution = bestSmooth,
                    currentBitrateMbps = lastMbps,
                    progressFraction = i.toFloat() / resolutionTiers.size.toFloat(),
                    spikeHistory = spikes.toList(),
                    isFinished = false
                )
            )

            // Target bytes representing 2 seconds of video at this tier's bitrate
            val targetBytes = ((spec.targetBitrateMbps * 1_000_000.0 / 8.0) * playbackWindowSec).toLong().coerceAtLeast(100_000L)
            val downloadCapBytes = targetBytes.coerceAtMost(10_000_000L)
            val endpoints = listOf(
                "https://speed.cloudflare.com/__down?bytes=$downloadCapBytes&t=${System.nanoTime()}",
                "https://proof.ovh.net/files/10Mb.dat"
            )

            val tStart = System.nanoTime()
            var readBytes = 0L
            var firstChunkMs = 0L
            var ok = false
            var timedOut = false

            for (ep in endpoints) {
                if (!currentCoroutineContext().isActive) break
                val succeeded = runCatching {
                    val req = Request.Builder()
                        .url(ep)
                        .header("Cache-Control", "no-cache, no-store")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching false
                        val body = resp.body ?: return@runCatching false
                        body.byteStream().use { ins ->
                            val buf = ByteArray(16 * 1024)
                            var lastEmitNs = System.nanoTime()
                            while (readBytes < downloadCapBytes && currentCoroutineContext().isActive) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                readBytes += r
                                val nowNs = System.nanoTime()
                                val elapsedSoFarMs = (nowNs - tStart) / 1_000_000L
                                if (firstChunkMs == 0L) {
                                    firstChunkMs = elapsedSoFarMs.coerceAtLeast(1L)
                                }
                                if (elapsedSoFarMs >= spec.maxWindowMs) {
                                    timedOut = true
                                    break
                                }
                                if ((nowNs - lastEmitNs) > 220_000_000L) {
                                    val sec = (elapsedSoFarMs / 1000.0).coerceAtLeast(0.05)
                                    val instMbps = (readBytes * 8.0) / sec / 1_000_000.0
                                    lastMbps = instMbps
                                    spikes.removeAt(0)
                                    spikes.add((instMbps.toFloat() / 30f).coerceIn(0.08f, 0.96f))
                                    val tierFrac = (readBytes.toFloat() / downloadCapBytes.toFloat()).coerceIn(0f, 1f)
                                    emit(
                                        MultiResStreamProgress(
                                            tiers = tiersState.toList(),
                                            currentTierIndex = i,
                                            totalPlayMs = totalPlayMs + elapsedSoFarMs,
                                            totalBufferMs = totalBufferMs,
                                            bestResolution = bestSmooth,
                                            currentBitrateMbps = instMbps,
                                            progressFraction = (i + tierFrac) / resolutionTiers.size.toFloat(),
                                            spikeHistory = spikes.toList(),
                                            isFinished = false
                                        )
                                    )
                                    lastEmitNs = nowNs
                                }
                            }
                        }
                        readBytes > 16_384L
                    }
                }.getOrDefault(false)
                if (succeeded) {
                    ok = true
                    break
                }
            }

            if (!currentCoroutineContext().isActive) break

            val elapsedMs = ((System.nanoTime() - tStart) / 1_000_000L).coerceAtLeast(1L)
            val achievedMbps = if (readBytes > 0) (readBytes * 8.0) / (elapsedMs / 1000.0) / 1_000_000.0 else 0.0
            lastMbps = achievedMbps

            // Estimate play/buffer time against 2s real-time playback window
            val realTimeBudgetMs = (playbackWindowSec * 1000.0).toLong()
            val projectedForFullTierMs = if (achievedMbps > 0.05) {
                ((targetBytes * 8.0) / (achievedMbps * 1_000_000.0) * 1000.0).toLong()
            } else {
                realTimeBudgetMs + 4000L
            }
            val tierPlayMs = if (!ok) 0L else minOf(elapsedMs, realTimeBudgetMs).coerceAtLeast(firstChunkMs.coerceAtLeast(1L))
            val tierBufferMs = if (!ok) {
                spec.maxWindowMs
            } else if (projectedForFullTierMs > realTimeBudgetMs) {
                (projectedForFullTierMs - realTimeBudgetMs).coerceAtMost(9999L)
            } else {
                0L
            }

            val status = when {
                !ok -> VideoTierStatus.FAIL
                achievedMbps >= spec.targetBitrateMbps * 1.15 && !timedOut -> VideoTierStatus.SMOOTH
                achievedMbps >= spec.targetBitrateMbps * 0.72 -> VideoTierStatus.STALL
                else -> VideoTierStatus.FAIL
            }

            if (status == VideoTierStatus.SMOOTH) {
                bestSmooth = spec.label
            }

            totalPlayMs += tierPlayMs
            totalBufferMs += tierBufferMs

            tiersState[i] = VideoTierResult(
                label = spec.label,
                targetBitrateMbps = spec.targetBitrateMbps,
                playTimeMs = tierPlayMs,
                bufferTimeMs = tierBufferMs,
                achievedMbps = achievedMbps,
                status = status
            )

            spikes.removeAt(0)
            spikes.add((achievedMbps.toFloat() / 30f).coerceIn(0.08f, 0.98f))

            emit(
                MultiResStreamProgress(
                    tiers = tiersState.toList(),
                    currentTierIndex = i,
                    totalPlayMs = totalPlayMs,
                    totalBufferMs = totalBufferMs,
                    bestResolution = bestSmooth,
                    currentBitrateMbps = achievedMbps,
                    progressFraction = (i + 1f) / resolutionTiers.size.toFloat(),
                    spikeHistory = spikes.toList(),
                    isFinished = i == resolutionTiers.lastIndex,
                    error = if (!ok && i == 0) "Sem conexão para streaming" else null
                )
            )
        }
    }.flowOn(Dispatchers.IO)
}
