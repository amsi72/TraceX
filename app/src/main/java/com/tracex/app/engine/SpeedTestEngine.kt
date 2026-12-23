package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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

    fun runSpeedTestFlow(): Flow<SpeedProgress> = flow {
        val dlSamples = mutableListOf<Double>()
        val ulSamples = mutableListOf<Double>()

        emit(SpeedProgress(SpeedPhase.PING, 0.0, 0.0, 0.0, 0.0, 0.0, emptyList(), emptyList()))
        val pings = mutableListOf<Double>()
        repeat(4) {
            val t0 = System.nanoTime()
            runCatching {
                client.newCall(Request.Builder().url("https://speed.cloudflare.com/__down?bytes=1024").build())
                    .execute().use { it.body?.bytes() }
                pings.add((System.nanoTime() - t0) / 1_000_000.0)
            }
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) {
            pings.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0

        var finalDl = 0.0
        runCatching {
            val req = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=15000000").build()
            client.newCall(req).execute().use { resp ->
                val stream = resp.body?.byteStream() ?: return@use
                val buf = ByteArray(32 * 1024)
                val startNs = System.nanoTime()
                var lastEmitNs = startNs
                var windowBytes = 0L
                var totalBytes = 0L

                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    totalBytes += read
                    windowBytes += read
                    val now = System.nanoTime()
                    val dtSec = (now - lastEmitNs) / 1_000_000_000.0
                    if (dtSec >= 0.25) {
                        val instMbps = (windowBytes * 8.0) / (dtSec * 1_000_000.0)
                        dlSamples.add(instMbps)
                        val avgSoFar = (totalBytes * 8.0) / (((now - startNs) / 1_000_000_000.0).coerceAtLeast(0.05) * 1_000_000.0)
                        finalDl = avgSoFar
                        emit(SpeedProgress(SpeedPhase.DOWNLOAD, instMbps, avgSoFar, 0.0, avgPing, jitter, dlSamples.toList(), ulSamples.toList()))
                        windowBytes = 0L
                        lastEmitNs = now
                    }
                    if ((now - startNs) > 7_000_000_000L) break
                }
                val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                finalDl = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
            }
        }

        var finalUl = 0.0
        runCatching {
            val totalToSend = 4_000_000L
            val chunk = ByteArray(32 * 1024) { 0x41 }
            val startNs = System.nanoTime()
            var lastEmitNs = startNs
            var sentTotal = 0L
            var windowSent = 0L
            val recorded = mutableListOf<Double>()

            val body = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength() = totalToSend
                override fun writeTo(sink: BufferedSink) {
                    var rem = totalToSend
                    while (rem > 0) {
                        val n = minOf(rem, chunk.size.toLong()).toInt()
                        sink.write(chunk, 0, n)
                        sink.flush()
                        rem -= n
                        sentTotal += n
                        windowSent += n
                        val now = System.nanoTime()
                        val dt = (now - lastEmitNs) / 1_000_000_000.0
                        if (dt >= 0.25) {
                            recorded.add((windowSent * 8.0) / (dt * 1_000_000.0))
                            windowSent = 0L
                            lastEmitNs = now
                        }
                    }
                }
            }
            val req = Request.Builder().url("https://speed.cloudflare.com/__up").post(body).build()
            client.newCall(req).execute().use { it.body?.close() }
            val elapsed = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            finalUl = (sentTotal * 8.0) / (elapsed * 1_000_000.0)
            ulSamples.addAll(recorded.ifEmpty { listOf(finalUl) })
        }

        emit(SpeedProgress(SpeedPhase.DONE, finalDl, finalDl, finalUl, avgPing, jitter, dlSamples.toList(), ulSamples.toList()))
    }.flowOn(Dispatchers.IO)
}
