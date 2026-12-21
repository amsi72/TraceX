package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class SpeedServerOption(
    val id: String,
    val label: String,
    val country: String,
    val state: String,
    val downloadUrl: String,
    val uploadUrl: String
)

data class RouterTestResult(
    val gatewayIp: String,
    val avgPingMs: Double,
    val jitterMs: Double,
    val packetLossPct: Double,
    val linkSpeedMbps: Int?,
    val estimatedThroughputMbps: Double?
)

data class SpeedTestProgress(
    val phase: String,
    val currentMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val routerResult: RouterTestResult? = null,
    val finished: Boolean = false
)

object SpeedTestEngine {
    val servers = listOf(
        SpeedServerOption(
            id = "br_df_cf",
            label = "Cloudflare Edge (Brasília)",
            country = "Brasil",
            state = "DF",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "br_sp_cf",
            label = "Cloudflare Anycast (São Paulo)",
            country = "Brasil",
            state = "SP",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "br_rj_cf",
            label = "Cloudflare Edge (Rio de Janeiro)",
            country = "Brasil",
            state = "RJ",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "us_va_cf",
            label = "Cloudflare Edge (Ashburn)",
            country = "Estados Unidos",
            state = "VA",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "de_he_cf",
            label = "Cloudflare Edge (Frankfurt)",
            country = "Alemanha",
            state = "HE",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        )
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .cache(null)
        .build()

    suspend fun runRouterTest(gatewayIp: String, linkSpeedMbps: Int?): RouterTestResult = withContext(Dispatchers.IO) {
        val cleanIp = gatewayIp.trim()
        if (cleanIp.isBlank() || cleanIp == "--") {
            return@withContext RouterTestResult("--", 0.0, 0.0, 100.0, linkSpeedMbps, null)
        }
        val samples = mutableListOf<Double>()
        var lost = 0
        repeat(10) {
            val t0 = System.nanoTime()
            val ok = runCatching {
                val reachable = InetAddress.getByName(cleanIp).isReachable(900)
                if (reachable) true else {
                    Socket().use { s -> s.connect(InetSocketAddress(cleanIp, 80), 900); true }
                }
            }.getOrDefault(false)
            if (ok) samples.add((System.nanoTime() - t0) / 1_000_000.0) else lost++
        }
        val avg = if (samples.isNotEmpty()) samples.average() else 0.0
        val jitter = if (samples.size >= 2) samples.zipWithNext { a, b -> abs(a - b) }.average() else 0.0
        val lossPct = (lost * 100.0) / 10.0

        // Local HTTP throughput estimate from gateway if accessible
        val localMbps = runCatching {
            val req = Request.Builder()
                .url("http://$cleanIp/")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()
            val t0 = System.nanoTime()
            client.newCall(req).execute().use { resp ->
                val bytes = resp.body?.bytes()?.size ?: 0
                val sec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.002)
                if (bytes > 0) (bytes * 8.0) / (sec * 1_000_000.0) else null
            }
        }.getOrNull()

        RouterTestResult(cleanIp, avg, jitter, lossPct, linkSpeedMbps, localMbps)
    }

    suspend fun runFullTest(
        server: SpeedServerOption,
        gatewayIp: String,
        linkSpeedMbps: Int?,
        onUpdate: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        onUpdate(SpeedTestProgress("Testando roteador…", 0.0, 0.0, 0.0, 0.0, 0.0))
        val routerRes = runRouterTest(gatewayIp, linkSpeedMbps)
        onUpdate(SpeedTestProgress("Ping WAN…", 0.0, routerRes.avgPingMs, routerRes.jitterMs, 0.0, 0.0, routerRes))

        val pings = mutableListOf<Double>()
        repeat(6) {
            val t0 = System.nanoTime()
            runCatching {
                val req = Request.Builder()
                    .url("https://speed.cloudflare.com/__down?bytes=1000&nocache=${System.nanoTime()}")
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
                client.newCall(req).execute().use { it.body?.bytes() }
                pings.add((System.nanoTime() - t0) / 1_000_000.0)
            }
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) pings.zipWithNext { a, b -> abs(a - b) }.average() else 0.0

        var downloadMbps = 0.0
        runCatching {
            val sep = if (server.downloadUrl.contains("?")) "&" else "?"
            val req = Request.Builder()
                .url("${server.downloadUrl}${sep}nocache=${System.nanoTime()}")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()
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
                        if (now - lastUiNs >= 180_000_000L) {
                            val sec = (now - startNs) / 1_000_000_000.0
                            downloadMbps = (totalBytes * 8.0) / (sec * 1_000_000.0)
                            onUpdate(SpeedTestProgress("Download", downloadMbps, avgPing, jitter, downloadMbps, 0.0, routerRes))
                            lastUiNs = now
                        }
                    }
                }
            }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            downloadMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
        }

        var uploadMbps = 0.0
        onUpdate(SpeedTestProgress("Upload", 0.0, avgPing, jitter, downloadMbps, 0.0, routerRes))
        runCatching {
            val totalUploadBytes = 8 * 1024 * 1024L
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
                        if (now - lastUi >= 180_000_000L) {
                            val sec = (now - startNs) / 1_000_000_000.0
                            val cur = (sent * 8.0) / (sec * 1_000_000.0)
                            onUpdate(SpeedTestProgress("Upload", cur, avgPing, jitter, downloadMbps, cur, routerRes))
                            lastUi = now
                        }
                    }
                }
            }
            val req = Request.Builder()
                .url("${server.uploadUrl}?nocache=${System.nanoTime()}")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .post(streamingBody)
                .build()
            client.newCall(req).execute().use { it.body?.close() }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            uploadMbps = (totalUploadBytes * 8.0) / (totalSec * 1_000_000.0)
        }

        val finalState = SpeedTestProgress("Concluído", downloadMbps, avgPing, jitter, downloadMbps, uploadMbps, routerRes, finished = true)
        onUpdate(finalState)
        finalState
    }
}
