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
    val durationMs: Long = 6000L
)

data class VideoTierResult(
    val label: String,
    val targetBitrateMbps: Double,
    val playTimeMs: Long = 0L,
    val bufferTimeMs: Long = 0L,
    val achievedMbps: Double = 0.0,
    val status: VideoTierStatus = VideoTierStatus.PENDING,
    val minMbps: Double = 0.0,
    val maxMbps: Double = 0.0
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
    val currentTierElapsedMs: Long,
    val currentTierDurationMs: Long,
    val totalPlayMs: Long,
    val totalBufferMs: Long,
    val bestResolution: String,
    val currentBitrateMbps: Double,
    val progressFraction: Float,
    val spikeHistory: List<Float>,
    val cycleNumber: Int,
    val isCycleCompleted: Boolean,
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

    // Sustained test windows (~46 s full ascending pass from lowest 240p to highest 2160p 4K)
    val resolutionTiers = listOf(
        VideoTierSpec("240p", 0.40, 6000L),
        VideoTierSpec("360p", 0.75, 6000L),
        VideoTierSpec("480p", 1.50, 6000L),
        VideoTierSpec("720p", 3.50, 6000L),
        VideoTierSpec("1080p", 6.00, 7000L),
        VideoTierSpec("1440p", 12.00, 7500L),
        VideoTierSpec("2160p", 25.00, 8000L)
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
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
     * Continuous ascending multi-resolution streaming test (240p -> 360p -> 480p -> 720p -> 1080p -> 1440p -> 2160p).
     * Each tier runs a sustained real HTTPS download window (6-8 s) so fast connections don't end prematurely.
     * Multiple sequential chunks are downloaded inside the window to compute true avg/min/max/instant Mbps,
     * play time, and stall/buffer time. When continuousLoop is true, the ascending cycle repeats until cancelled.
     */
    fun runMultiResolutionTestFlow(continuousLoop: Boolean = false): Flow<MultiResStreamProgress> = flow {
        val totalCycleDurationMs = resolutionTiers.sumOf { it.durationMs }.toFloat().coerceAtLeast(1f)
        val spikes = MutableList(28) { 0.06f }
        var cycle = 0

        while (currentCoroutineContext().isActive) {
            cycle++
            val tiersState = resolutionTiers.map {
                VideoTierResult(label = it.label, targetBitrateMbps = it.targetBitrateMbps, status = VideoTierStatus.PENDING)
            }.toMutableList()
            var totalPlayMs = 0L
            var totalBufferMs = 0L
            var bestSmooth = "—"
            var lastMbps = 0.0
            var elapsedBeforeTierMs = 0L

            emit(
                MultiResStreamProgress(
                    tiers = tiersState.toList(),
                    currentTierIndex = 0,
                    currentTierElapsedMs = 0L,
                    currentTierDurationMs = resolutionTiers.first().durationMs,
                    totalPlayMs = 0L,
                    totalBufferMs = 0L,
                    bestResolution = bestSmooth,
                    currentBitrateMbps = 0.0,
                    progressFraction = 0.01f,
                    spikeHistory = spikes.toList(),
                    cycleNumber = cycle,
                    isCycleCompleted = false,
                    isFinished = false
                )
            )

            for (i in resolutionTiers.indices) {
                if (!currentCoroutineContext().isActive) break
                val spec = resolutionTiers[i]
                tiersState[i] = tiersState[i].copy(status = VideoTierStatus.TESTING)

                // Request size scales smoothly with tier bitrate so higher tiers sustain higher socket pressure
                val chunkBytes = when {
                    spec.targetBitrateMbps >= 20.0 -> 8_000_000L
                    spec.targetBitrateMbps >= 10.0 -> 5_000_000L
                    spec.targetBitrateMbps >= 5.0 -> 3_000_000L
                    spec.targetBitrateMbps >= 1.5 -> 1_500_000L
                    else -> 750_000L
                }

                val tTierStart = System.nanoTime()
                var totalBytes = 0L
                var firstChunkMs = 0L
                var minInstMbps = Double.MAX_VALUE
                var maxInstMbps = 0.0
                var windowSamples = 0
                var stalledMs = 0L
                var lastEmitNs = tTierStart
                var lastEmitBytes = 0L
                var anyChunkOk = false
                var failedConsecutive = 0

                while (currentCoroutineContext().isActive) {
                    val elapsedMs = (System.nanoTime() - tTierStart) / 1_000_000L
                    if (elapsedMs >= spec.durationMs) break
                    if (failedConsecutive >= 2 && !anyChunkOk) break

                    val endpoints = listOf(
                        "https://speed.cloudflare.com/__down?bytes=$chunkBytes&t=${System.nanoTime()}",
                        "https://proof.ovh.net/files/10Mb.dat"
                    )
                    var chunkSucceeded = false
                    for (ep in endpoints) {
                        if (!currentCoroutineContext().isActive) break
                        val ok = runCatching {
                            val req = Request.Builder()
                                .url(ep)
                                .header("Cache-Control", "no-cache, no-store")
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@runCatching false
                                val body = resp.body ?: return@runCatching false
                                var readThisReq = 0L
                                body.byteStream().use { ins ->
                                    val buf = ByteArray(16 * 1024)
                                    while (currentCoroutineContext().isActive) {
                                        val nowNs = System.nanoTime()
                                        val tierElapsedMs = (nowNs - tTierStart) / 1_000_000L
                                        if (tierElapsedMs >= spec.durationMs) break

                                        val r = ins.read(buf)
                                        if (r <= 0) break
                                        readThisReq += r
                                        totalBytes += r

                                        if (firstChunkMs == 0L) {
                                            firstChunkMs = tierElapsedMs.coerceAtLeast(1L)
                                        }

                                        val dtSinceEmitNs = nowNs - lastEmitNs
                                        if (dtSinceEmitNs >= 250_000_000L) {
                                            val dtSec = (dtSinceEmitNs / 1_000_000_000.0).coerceAtLeast(0.05)
                                            val deltaBytes = (totalBytes - lastEmitBytes).coerceAtLeast(0L)
                                            val instMbps = (deltaBytes * 8.0) / dtSec / 1_000_000.0
                                            if (instMbps > 0.02) {
                                                lastMbps = instMbps
                                                if (instMbps < minInstMbps) minInstMbps = instMbps
                                                if (instMbps > maxInstMbps) maxInstMbps = instMbps
                                                windowSamples++
                                                // Count sub-budget interval as live stall/rebuffering
                                                if (instMbps < spec.targetBitrateMbps) {
                                                    val deficitFrac = (1.0 - (instMbps / spec.targetBitrateMbps)).coerceIn(0.0, 1.0)
                                                    stalledMs += ((dtSinceEmitNs / 1_000_000L) * deficitFrac).toLong()
                                                }
                                            }
                                            val avgSoFarMbps = (totalBytes * 8.0) / ((tierElapsedMs / 1000.0).coerceAtLeast(0.1)) / 1_000_000.0
                                            tiersState[i] = tiersState[i].copy(
                                                playTimeMs = (tierElapsedMs - stalledMs).coerceAtLeast(0L),
                                                bufferTimeMs = stalledMs,
                                                achievedMbps = avgSoFarMbps,
                                                status = VideoTierStatus.TESTING
                                            )
                                            spikes.removeAt(0)
                                            spikes.add((instMbps.toFloat() / 35f).coerceIn(0.06f, 0.98f))
                                            val overallFrac = ((elapsedBeforeTierMs + tierElapsedMs).toFloat() / totalCycleDurationMs).coerceIn(0f, 1f)
                                            emit(
                                                MultiResStreamProgress(
                                                    tiers = tiersState.toList(),
                                                    currentTierIndex = i,
                                                    currentTierElapsedMs = tierElapsedMs.coerceAtMost(spec.durationMs),
                                                    currentTierDurationMs = spec.durationMs,
                                                    totalPlayMs = totalPlayMs + (tierElapsedMs - stalledMs).coerceAtLeast(0L),
                                                    totalBufferMs = totalBufferMs + stalledMs,
                                                    bestResolution = bestSmooth,
                                                    currentBitrateMbps = instMbps,
                                                    progressFraction = overallFrac,
                                                    spikeHistory = spikes.toList(),
                                                    cycleNumber = cycle,
                                                    isCycleCompleted = false,
                                                    isFinished = false
                                                )
                                            )
                                            lastEmitNs = nowNs
                                            lastEmitBytes = totalBytes
                                        }
                                    }
                                }
                                readThisReq > 8_192L
                            }
                        }.getOrDefault(false)
                        if (ok) {
                            chunkSucceeded = true
                            anyChunkOk = true
                            failedConsecutive = 0
                            break
                        }
                    }
                    if (!chunkSucceeded) {
                        failedConsecutive++
                    }
                }

                if (!currentCoroutineContext().isActive) break

                val finalElapsedMs = ((System.nanoTime() - tTierStart) / 1_000_000L).coerceAtLeast(1L)
                val achievedMbps = if (totalBytes > 0) (totalBytes * 8.0) / (finalElapsedMs / 1000.0) / 1_000_000.0 else 0.0
                val finalMin = if (minInstMbps == Double.MAX_VALUE) achievedMbps else minInstMbps
                val finalMax = if (maxInstMbps == 0.0) achievedMbps else maxInstMbps
                lastMbps = achievedMbps

                val tierPlayMs = if (!anyChunkOk) 0L else (finalElapsedMs - stalledMs).coerceAtLeast(firstChunkMs.coerceAtLeast(1L)).coerceAtMost(spec.durationMs)
                val tierBufferMs = if (!anyChunkOk) {
                    spec.durationMs
                } else if (achievedMbps < spec.targetBitrateMbps) {
                    val ratioDeficit = (spec.targetBitrateMbps / achievedMbps.coerceAtLeast(0.05)) - 1.0
                    maxOf(stalledMs, (spec.durationMs * ratioDeficit).toLong()).coerceAtMost(15_000L)
                } else {
                    stalledMs
                }

                val status = when {
                    !anyChunkOk -> VideoTierStatus.FAIL
                    achievedMbps >= spec.targetBitrateMbps * 1.15 && tierBufferMs <= 250L -> VideoTierStatus.SMOOTH
                    achievedMbps >= spec.targetBitrateMbps * 0.72 -> VideoTierStatus.STALL
                    else -> VideoTierStatus.FAIL
                }

                if (status == VideoTierStatus.SMOOTH) {
                    bestSmooth = spec.label
                }

                totalPlayMs += tierPlayMs
                totalBufferMs += tierBufferMs
                elapsedBeforeTierMs += spec.durationMs

                tiersState[i] = VideoTierResult(
                    label = spec.label,
                    targetBitrateMbps = spec.targetBitrateMbps,
                    playTimeMs = tierPlayMs,
                    bufferTimeMs = tierBufferMs,
                    achievedMbps = achievedMbps,
                    status = status,
                    minMbps = finalMin,
                    maxMbps = finalMax
                )

                val isLastTier = i == resolutionTiers.lastIndex
                val overallFrac = (elapsedBeforeTierMs.toFloat() / totalCycleDurationMs).coerceIn(0f, 1f)
                emit(
                    MultiResStreamProgress(
                        tiers = tiersState.toList(),
                        currentTierIndex = i,
                        currentTierElapsedMs = spec.durationMs,
                        currentTierDurationMs = spec.durationMs,
                        totalPlayMs = totalPlayMs,
                        totalBufferMs = totalBufferMs,
                        bestResolution = bestSmooth,
                        currentBitrateMbps = achievedMbps,
                        progressFraction = overallFrac,
                        spikeHistory = spikes.toList(),
                        cycleNumber = cycle,
                        isCycleCompleted = isLastTier,
                        isFinished = isLastTier && !continuousLoop,
                        error = if (!anyChunkOk && i == 0) "Sem conexão para streaming" else null
                    )
                )
            }

            if (!continuousLoop || !currentCoroutineContext().isActive) break
        }
    }.flowOn(Dispatchers.IO)
}
