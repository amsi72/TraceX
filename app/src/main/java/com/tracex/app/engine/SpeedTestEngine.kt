package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class SpeedTestProgress(
    val phase: String,
    val currentMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val finished: Boolean = false
)

object SpeedTestEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun runFullTest(onUpdate: (SpeedTestProgress) -> Unit): SpeedTestProgress = withContext(Dispatchers.IO) {
        // 1. Ping & Jitter
        val pings = mutableListOf<Double>()
        repeat(4) {
            val t0 = System.nanoTime()
            runCatching {
                val req = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=1000").build()
                client.newCall(req).execute().use { it.body?.bytes() }
                pings.add((System.nanoTime() - t0) / 1_000_000.0)
            }
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) {
            pings.zipWithNext { a, b -> abs(a - b) }.average()
        } else {
            0.0
        }
        onUpdate(SpeedTestProgress("Download", 0.0, avgPing, jitter, 0.0, 0.0))

        // 2. Download (10 MB)
        var downloadMbps = 0.0
        runCatching {
            val req = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=10000000").build()
            val startNs = System.nanoTime()
            var totalBytes = 0L
            var lastUiNs = startNs
            client.newCall(req).execute().use { resp ->
                val buf = ByteArray(16 * 1024)
                resp.body?.byteStream()?.use { stream ->
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        val now = System.nanoTime()
                        if (now - lastUiNs >= 250_000_000L) {
                            val sec = (now - startNs) / 1_000_000_000.0
                            downloadMbps = (totalBytes * 8.0) / (sec * 1_000_000.0)
                            onUpdate(SpeedTestProgress("Download", downloadMbps, avgPing, jitter, downloadMbps, 0.0))
                            lastUiNs = now
                        }
                    }
                }
            }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            downloadMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
        }

        // 3. Upload (3 MB streaming)
        var uploadMbps = 0.0
        onUpdate(SpeedTestProgress("Upload", 0.0, avgPing, jitter, downloadMbps, 0.0))
        runCatching {
            val totalUploadBytes = 3 * 1024 * 1024L
            val startNs = System.nanoTime()
            val streamingBody = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength() = totalUploadBytes
                override fun writeTo(sink: BufferedSink) {
                    val chunk = ByteArray(16 * 1024) { 0x33 }
                    var sent = 0L
                    var lastUi = System.nanoTime()
                    while (sent < totalUploadBytes) {
                        val toWrite = minOf(chunk.size.toLong(), totalUploadBytes - sent).toInt()
                        sink.write(chunk, 0, toWrite)
                        sent += toWrite
                        val now = System.nanoTime()
                        if (now - lastUi >= 250_000_000L) {
                            val sec = (now - startNs) / 1_000_000_000.0
                            val cur = (sent * 8.0) / (sec * 1_000_000.0)
                            onUpdate(SpeedTestProgress("Upload", cur, avgPing, jitter, downloadMbps, cur))
                            lastUi = now
                        }
                    }
                }
            }
            val req = Request.Builder()
                .url("https://speed.cloudflare.com/__up")
                .post(streamingBody)
                .build()
            client.newCall(req).execute().use { it.body?.close() }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            uploadMbps = (totalUploadBytes * 8.0) / (totalSec * 1_000_000.0)
        }

        val finalState = SpeedTestProgress("Concluído", downloadMbps, avgPing, jitter, downloadMbps, uploadMbps, finished = true)
        onUpdate(finalState)
        finalState
    }
}
