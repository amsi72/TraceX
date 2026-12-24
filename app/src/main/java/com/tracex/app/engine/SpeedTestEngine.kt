package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class SpeedPhase { IDLE, PING, DOWNLOAD, UPLOAD, DONE }

data class SpeedProgress(
    val phase: SpeedPhase,
    val currentMbps: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val packetLossPct: Int = 0,
    val serverLabel: String = "Cloudflare Edge",
    val downloadSamples: List<Double> = emptyList(),
    val uploadSamples: List<Double> = emptyList()
)

object SpeedTestEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val downloadEndpoints = listOf(
        "Cloudflare Edge" to "https://speed.cloudflare.com/__down?bytes=25000000",
        "OVH Network" to "https://proof.ovh.net/files/10Mb.dat",
        "Hetzner Ashburn" to "https://ash-speed.hetzner.com/100MB.bin"
    )

    private val uploadEndpoints = listOf(
        "https://speed.cloudflare.com/__up" to 1_572_864L,
        "https://httpbin.org/post" to 262_144L
    )

    fun runSpeedTestFlow(): Flow<SpeedProgress> = channelFlow {
        val dlSamples = mutableListOf<Double>()
        val ulSamples = mutableListOf<Double>()
        var serverLabel = "Cloudflare Edge"

        send(SpeedProgress(SpeedPhase.PING, 0.0, 0.0, 0.0, 0.0, 0.0, 0, serverLabel))

        // Real multi-sample ping (ICMP + TCP fallback, warm up first sample to avoid DNS/TLS cold-start skew)
        val pings = mutableListOf<Double>()
        var attempts = 0
        ToolsEngine.singlePingMs("1.1.1.1")
        repeat(5) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            attempts++
            val ms = ToolsEngine.singlePingMs("1.1.1.1")
                ?: ToolsEngine.singlePingMs("8.8.8.8")
            if (ms != null) pings.add(ms)
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) {
            pings.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0
        val packetLossPct = (((attempts - pings.size).coerceAtLeast(0)) * 100) / attempts.coerceAtLeast(1)

        send(SpeedProgress(SpeedPhase.DOWNLOAD, 0.0, 0.0, 0.0, avgPing, jitter, packetLossPct, serverLabel))

        // Download phase (~6 seconds, cancellable immediately on Stop)
        var finalDl = 0.0
        var smoothDl = 0.0
        val dlStartNs = System.nanoTime()
        var dlLastEmitNs = dlStartNs
        var dlWindowBytes = 0L
        var dlTotalBytes = 0L
        val dlDurationNs = 6_000_000_000L

        for ((label, endpoint) in downloadEndpoints) {
            if (!currentCoroutineContext().isActive || (System.nanoTime() - dlStartNs) >= dlDurationNs) break
            var endpointOk = false
            while (currentCoroutineContext().isActive && (System.nanoTime() - dlStartNs) < dlDurationNs) {
                val ok = runCatching {
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("User-Agent", "TraceX-Android/1.3")
                        .header("Cache-Control", "no-cache")
                        .build()
                    val call = client.newCall(req)
                    call.execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching false
                        serverLabel = label
                        val stream = resp.body?.byteStream() ?: return@runCatching false
                        val buf = ByteArray(64 * 1024)
                        while (currentCoroutineContext().isActive && (System.nanoTime() - dlStartNs) < dlDurationNs) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            dlTotalBytes += read
                            dlWindowBytes += read
                            val now = System.nanoTime()
                            val dtSec = (now - dlLastEmitNs) / 1_000_000_000.0
                            if (dtSec >= 0.18) {
                                val instMbps = (dlWindowBytes * 8.0) / (dtSec * 1_000_000.0)
                                dlSamples.add(instMbps)
                                val elapsedSec = ((now - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                finalDl = (dlTotalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                                smoothDl = if (smoothDl <= 0.0) instMbps else (smoothDl * 0.58 + instMbps * 0.42)
                                trySend(
                                    SpeedProgress(
                                        phase = SpeedPhase.DOWNLOAD,
                                        currentMbps = smoothDl,
                                        downloadMbps = finalDl,
                                        uploadMbps = 0.0,
                                        pingMs = avgPing,
                                        jitterMs = jitter,
                                        packetLossPct = packetLossPct,
                                        serverLabel = serverLabel,
                                        downloadSamples = dlSamples.toList(),
                                        uploadSamples = emptyList()
                                    )
                                )
                                dlWindowBytes = 0L
                                dlLastEmitNs = now
                            }
                        }
                        if (!currentCoroutineContext().isActive) call.cancel()
                        true
                    }
                }.getOrDefault(false)
                if (!ok) break
                endpointOk = true
            }
            if (endpointOk && dlTotalBytes > 0) break
        }
        if (!currentCoroutineContext().isActive) return@channelFlow

        val dlElapsed = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        if (dlTotalBytes > 0) {
            finalDl = (dlTotalBytes * 8.0) / (dlElapsed * 1_000_000.0)
            if (dlSamples.size < 2) {
                dlSamples.add(finalDl)
                dlSamples.add(finalDl)
            }
        }

        // Upload phase (~5 seconds, complete batches + cancellable)
        send(
            SpeedProgress(
                phase = SpeedPhase.UPLOAD,
                currentMbps = 0.0,
                downloadMbps = finalDl,
                uploadMbps = 0.0,
                pingMs = avgPing,
                jitterMs = jitter,
                packetLossPct = packetLossPct,
                serverLabel = serverLabel,
                downloadSamples = dlSamples.toList(),
                uploadSamples = emptyList()
            )
        )

        var finalUl = 0.0
        var smoothUl = 0.0
        val ulStartNs = System.nanoTime()
        var ulLastEmitNs = ulStartNs
        var ulSentTotal = 0L
        var ulWindowSent = 0L
        val ulDurationNs = 5_000_000_000L
        val chunk = ByteArray(32 * 1024) { 0x41 }

        for ((upUrl, maxBatch) in uploadEndpoints) {
            if (!currentCoroutineContext().isActive || (System.nanoTime() - ulStartNs) >= ulDurationNs) break
            var upOk = false
            while (currentCoroutineContext().isActive && (System.nanoTime() - ulStartNs) < ulDurationNs) {
                val batchSize = if (finalDl > 60.0) maxBatch else minOf(maxBatch, 524_288L)
                val ok = runCatching {
                    val body = object : RequestBody() {
                        override fun contentType() = "application/octet-stream".toMediaType()
                        override fun contentLength() = batchSize
                        override fun writeTo(sink: BufferedSink) {
                            var rem = batchSize
                            while (rem > 0) {
                                val n = minOf(rem, chunk.size.toLong()).toInt()
                                sink.write(chunk, 0, n)
                                rem -= n
                                ulSentTotal += n
                                ulWindowSent += n
                                val now = System.nanoTime()
                                val dt = (now - ulLastEmitNs) / 1_000_000_000.0
                                if (dt >= 0.18) {
                                    sink.flush()
                                    val instMbps = (ulWindowSent * 8.0) / (dt * 1_000_000.0)
                                    ulSamples.add(instMbps)
                                    val elapsedSec = ((now - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                    finalUl = (ulSentTotal * 8.0) / (elapsedSec * 1_000_000.0)
                                    smoothUl = if (smoothUl <= 0.0) instMbps else (smoothUl * 0.58 + instMbps * 0.42)
                                    trySend(
                                        SpeedProgress(
                                            phase = SpeedPhase.UPLOAD,
                                            currentMbps = smoothUl,
                                            downloadMbps = finalDl,
                                            uploadMbps = finalUl,
                                            pingMs = avgPing,
                                            jitterMs = jitter,
                                            packetLossPct = packetLossPct,
                                            serverLabel = serverLabel,
                                            downloadSamples = dlSamples.toList(),
                                            uploadSamples = ulSamples.toList()
                                        )
                                    )
                                    ulWindowSent = 0L
                                    ulLastEmitNs = now
                                }
                            }
                            sink.flush()
                        }
                    }
                    val req = Request.Builder()
                        .url(upUrl)
                        .header("User-Agent", "TraceX-Android/1.3")
                        .post(body)
                        .build()
                    client.newCall(req).execute().use { it.body?.close(); it.isSuccessful }
                }.getOrDefault(false)
                if (!ok) break
                upOk = true
            }
            if (upOk && ulSentTotal > 0L) break
        }
        if (!currentCoroutineContext().isActive) return@channelFlow

        val ulElapsed = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        if (ulSentTotal > 0L) {
            finalUl = (ulSentTotal * 8.0) / (ulElapsed * 1_000_000.0)
            if (ulSamples.size < 2) {
                ulSamples.add(finalUl)
                ulSamples.add(finalUl)
            }
        }

        send(
            SpeedProgress(
                phase = SpeedPhase.DONE,
                currentMbps = finalDl,
                downloadMbps = finalDl,
                uploadMbps = finalUl,
                pingMs = avgPing,
                jitterMs = jitter,
                packetLossPct = packetLossPct,
                serverLabel = serverLabel,
                downloadSamples = dlSamples.toList(),
                uploadSamples = ulSamples.toList()
            )
        )
    }.flowOn(Dispatchers.IO)
}
