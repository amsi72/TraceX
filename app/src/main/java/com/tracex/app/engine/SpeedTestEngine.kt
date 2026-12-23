package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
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
    val downloadSamples: List<Double>,
    val uploadSamples: List<Double>
)

object SpeedTestEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val downloadEndpoints = listOf(
        "https://speed.cloudflare.com/__down?bytes=25000000",
        "https://proof.ovh.net/files/10Mb.dat",
        "https://ash-speed.hetzner.com/100MB.bin"
    )

    fun runSpeedTestFlow(): Flow<SpeedProgress> = channelFlow {
        val dlSamples = mutableListOf<Double>()
        val ulSamples = mutableListOf<Double>()

        send(SpeedProgress(SpeedPhase.PING, 0.0, 0.0, 0.0, 0.0, 0.0, emptyList(), emptyList()))
        val pings = mutableListOf<Double>()
        repeat(4) {
            val t0 = System.nanoTime()
            val ok = runCatching {
                client.newCall(
                    Request.Builder()
                        .url("https://speed.cloudflare.com/__down?bytes=1024")
                        .header("User-Agent", "TraceX-Android")
                        .build()
                ).execute().use { it.body?.bytes(); it.isSuccessful }
            }.getOrDefault(false)
            if (ok) {
                pings.add((System.nanoTime() - t0) / 1_000_000.0)
            } else {
                ToolsEngine.singlePingMs("1.1.1.1")?.let { pings.add(it) }
            }
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) {
            pings.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0

        // Download phase (~6 seconds, loops chunks if connection is very fast like Wi-Fi 7)
        var finalDl = 0.0
        val dlStartNs = System.nanoTime()
        var dlLastEmitNs = dlStartNs
        var dlWindowBytes = 0L
        var dlTotalBytes = 0L
        val dlDurationNs = 6_000_000_000L

        for (endpoint in downloadEndpoints) {
            if ((System.nanoTime() - dlStartNs) >= dlDurationNs) break
            var endpointOk = false
            while ((System.nanoTime() - dlStartNs) < dlDurationNs) {
                val ok = runCatching {
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("User-Agent", "TraceX-Android")
                        .header("Cache-Control", "no-cache")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching false
                        val stream = resp.body?.byteStream() ?: return@runCatching false
                        val buf = ByteArray(64 * 1024)
                        while ((System.nanoTime() - dlStartNs) < dlDurationNs) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            dlTotalBytes += read
                            dlWindowBytes += read
                            val now = System.nanoTime()
                            val dtSec = (now - dlLastEmitNs) / 1_000_000_000.0
                            if (dtSec >= 0.22) {
                                val instMbps = (dlWindowBytes * 8.0) / (dtSec * 1_000_000.0)
                                dlSamples.add(instMbps)
                                val elapsedSec = ((now - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                finalDl = (dlTotalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                                trySend(
                                    SpeedProgress(
                                        phase = SpeedPhase.DOWNLOAD,
                                        currentMbps = instMbps,
                                        downloadMbps = finalDl,
                                        uploadMbps = 0.0,
                                        pingMs = avgPing,
                                        jitterMs = jitter,
                                        downloadSamples = dlSamples.toList(),
                                        uploadSamples = emptyList()
                                    )
                                )
                                dlWindowBytes = 0L
                                dlLastEmitNs = now
                            }
                        }
                        true
                    }
                }.getOrDefault(false)
                if (!ok) break
                endpointOk = true
            }
            if (endpointOk && dlTotalBytes > 0) break
        }
        val dlElapsed = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        if (dlTotalBytes > 0) {
            finalDl = (dlTotalBytes * 8.0) / (dlElapsed * 1_000_000.0)
            if (dlSamples.size < 2) {
                dlSamples.add(finalDl)
                dlSamples.add(finalDl)
            }
        }

        // Upload phase (~5 seconds, live 220ms streaming emissions!)
        var finalUl = 0.0
        val ulStartNs = System.nanoTime()
        var ulLastEmitNs = ulStartNs
        var ulSentTotal = 0L
        var ulWindowSent = 0L
        val ulDurationNs = 5_000_000_000L
        val chunk = ByteArray(64 * 1024) { 0x41 }

        while ((System.nanoTime() - ulStartNs) < ulDurationNs) {
            val batchSize = 8_000_000L
            val ok = runCatching {
                val body = object : RequestBody() {
                    override fun contentType() = "application/octet-stream".toMediaType()
                    override fun contentLength() = batchSize
                    override fun writeTo(sink: BufferedSink) {
                        var rem = batchSize
                        while (rem > 0 && (System.nanoTime() - ulStartNs) < ulDurationNs) {
                            val n = minOf(rem, chunk.size.toLong()).toInt()
                            sink.write(chunk, 0, n)
                            sink.flush()
                            rem -= n
                            ulSentTotal += n
                            ulWindowSent += n
                            val now = System.nanoTime()
                            val dt = (now - ulLastEmitNs) / 1_000_000_000.0
                            if (dt >= 0.22) {
                                val instMbps = (ulWindowSent * 8.0) / (dt * 1_000_000.0)
                                ulSamples.add(instMbps)
                                val elapsedSec = ((now - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                finalUl = (ulSentTotal * 8.0) / (elapsedSec * 1_000_000.0)
                                trySend(
                                    SpeedProgress(
                                        phase = SpeedPhase.UPLOAD,
                                        currentMbps = instMbps,
                                        downloadMbps = finalDl,
                                        uploadMbps = finalUl,
                                        pingMs = avgPing,
                                        jitterMs = jitter,
                                        downloadSamples = dlSamples.toList(),
                                        uploadSamples = ulSamples.toList()
                                    )
                                )
                                ulWindowSent = 0L
                                ulLastEmitNs = now
                            }
                        }
                    }
                }
                val req = Request.Builder()
                    .url("https://speed.cloudflare.com/__up")
                    .header("User-Agent", "TraceX-Android")
                    .post(body)
                    .build()
                client.newCall(req).execute().use { it.body?.close(); it.isSuccessful }
            }.getOrDefault(false)
            if (!ok) break
        }

        val ulElapsed = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        if (ulSentTotal > 0) {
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
                downloadSamples = dlSamples.toList(),
                uploadSamples = ulSamples.toList()
            )
        )
    }.flowOn(Dispatchers.IO)
}
