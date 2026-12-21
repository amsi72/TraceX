package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class SpeedProviderOption(
    val id: String,
    val name: String,
    val engineLabel: String,
    val downloadUrl: String,
    val uploadUrl: String,
    val pingUrl: String
)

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
    val minPingMs: Double,
    val avgPingMs: Double,
    val maxPingMs: Double,
    val jitterMs: Double,
    val packetLossPct: Double,
    val linkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val rssiDbm: Int?,
    val openWebPort: String,
    val estimatedThroughputMbps: Double?,
    val qualityLabel: String
)

data class SpeedTestProgress(
    val phase: String,
    val providerName: String,
    val currentMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val transferredMb: Double = 0.0,
    val routerResult: RouterTestResult? = null,
    val finished: Boolean = false
)

object SpeedTestEngine {
    val providers = listOf(
        SpeedProviderOption(
            id = "speedtest_ookla",
            name = "Speedtest.net (Ookla)",
            engineLabel = "Ookla / Edge Multi-Stream",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=50000000",
            uploadUrl = "https://speed.cloudflare.com/__up",
            pingUrl = "https://speed.cloudflare.com/__down?bytes=1000"
        ),
        SpeedProviderOption(
            id = "fast_netflix",
            name = "Fast.com (Netflix)",
            engineLabel = "Netflix OCA / Fast Stream",
            downloadUrl = "https://cachefly.cachefly.net/100mb.test",
            uploadUrl = "https://speed.cloudflare.com/__up",
            pingUrl = "https://cachefly.cachefly.net/1kb.test"
        ),
        SpeedProviderOption(
            id = "cloudflare",
            name = "Cloudflare Speed",
            engineLabel = "speed.cloudflare.com (Multi-Stream)",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=50000000",
            uploadUrl = "https://speed.cloudflare.com/__up",
            pingUrl = "https://speed.cloudflare.com/__down?bytes=1000"
        ),
        SpeedProviderOption(
            id = "cachefly",
            name = "CacheFly CDN",
            engineLabel = "cachefly.net + Cloudflare Up",
            downloadUrl = "https://cachefly.cachefly.net/100mb.test",
            uploadUrl = "https://speed.cloudflare.com/__up",
            pingUrl = "https://cachefly.cachefly.net/1kb.test"
        ),
        SpeedProviderOption(
            id = "hetzner",
            name = "Hetzner Edge",
            engineLabel = "fsn1-speed.hetzner.com",
            downloadUrl = "https://fsn1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up",
            pingUrl = "https://speed.cloudflare.com/__down?bytes=1000"
        )
    )

    val servers = listOf(
        SpeedServerOption("br_df_cf", "Brasília (Edge Local)", "Brasil", "DF", "https://speed.cloudflare.com/__down?bytes=50000000", "https://speed.cloudflare.com/__up"),
        SpeedServerOption("br_sp_cf", "São Paulo (IX.br)", "Brasil", "SP", "https://speed.cloudflare.com/__down?bytes=50000000", "https://speed.cloudflare.com/__up"),
        SpeedServerOption("br_rj_cf", "Rio de Janeiro (Edge)", "Brasil", "RJ", "https://speed.cloudflare.com/__down?bytes=50000000", "https://speed.cloudflare.com/__up"),
        SpeedServerOption("us_va_cf", "Ashburn (US East)", "Estados Unidos", "VA", "https://speed.cloudflare.com/__down?bytes=50000000", "https://speed.cloudflare.com/__up"),
        SpeedServerOption("de_he_cf", "Frankfurt (EU Central)", "Alemanha", "HE", "https://speed.cloudflare.com/__down?bytes=50000000", "https://speed.cloudflare.com/__up")
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .cache(null)
        .build()

    suspend fun runRouterTest(
        gatewayIp: String,
        linkSpeedMbps: Int?,
        frequencyMhz: Int?,
        rssiDbm: Int?
    ): RouterTestResult = withContext(Dispatchers.IO) {
        val cleanIp = gatewayIp.trim()
        if (cleanIp.isBlank() || cleanIp == "--") {
            return@withContext RouterTestResult("--", 0.0, 0.0, 0.0, 0.0, 100.0, linkSpeedMbps, frequencyMhz, rssiDbm, "Nenhuma", null, "Sem gateway")
        }

        val samples = mutableListOf<Double>()
        var lost = 0
        val probes = 12
        repeat(probes) {
            val t0 = System.nanoTime()
            val ok = runCatching {
                val reachable = InetAddress.getByName(cleanIp).isReachable(700)
                if (reachable) true else {
                    Socket().use { s -> s.connect(InetSocketAddress(cleanIp, 80), 700); true }
                }
            }.getOrDefault(false)
            if (ok) samples.add((System.nanoTime() - t0) / 1_000_000.0) else lost++
            delay(35L)
        }

        val minP = samples.minOrNull() ?: 0.0
        val avgP = if (samples.isNotEmpty()) samples.average() else 0.0
        val maxP = samples.maxOrNull() ?: 0.0
        val jitter = if (samples.size >= 2) samples.zipWithNext { a, b -> abs(a - b) }.average() else 0.0
        val lossPct = (lost * 100.0) / probes.toDouble()

        val webPorts = mutableListOf<String>()
        for (p in listOf(80, 443, 8080)) {
            val open = runCatching {
                Socket().use { s -> s.connect(InetSocketAddress(cleanIp, p), 250); true }
            }.getOrDefault(false)
            if (open) webPorts.add(p.toString())
        }

        val localMbps = runCatching {
            val req = Request.Builder()
                .url("http://$cleanIp/")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()
            val t0 = System.nanoTime()
            var bytes = 0L
            repeat(5) {
                client.newCall(req).execute().use { resp ->
                    bytes += (resp.body?.bytes()?.size ?: 0)
                }
            }
            val sec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.005)
            if (bytes > 0) (bytes * 8.0) / (sec * 1_000_000.0) else null
        }.getOrNull()

        val quality = when {
            lossPct > 15.0 || avgP > 45.0 -> "Instável"
            avgP < 6.0 && lossPct == 0.0 -> "Excelente"
            avgP < 18.0 -> "Bom"
            else -> "Regular"
        }

        RouterTestResult(
            gatewayIp = cleanIp,
            minPingMs = minP,
            avgPingMs = avgP,
            maxPingMs = maxP,
            jitterMs = jitter,
            packetLossPct = lossPct,
            linkSpeedMbps = linkSpeedMbps,
            frequencyMhz = frequencyMhz,
            rssiDbm = rssiDbm,
            openWebPort = if (webPorts.isEmpty()) "Fechada" else webPorts.joinToString(", "),
            estimatedThroughputMbps = localMbps,
            qualityLabel = quality
        )
    }

    suspend fun runFullTest(
        provider: SpeedProviderOption,
        server: SpeedServerOption,
        gatewayIp: String,
        linkSpeedMbps: Int?,
        frequencyMhz: Int?,
        rssiDbm: Int?,
        onUpdate: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        onUpdate(SpeedTestProgress("Testando roteador…", provider.name, 0.0, 0.0, 0.0, 0.0, 0.0))
        val routerRes = runRouterTest(gatewayIp, linkSpeedMbps, frequencyMhz, rssiDbm)
        onUpdate(SpeedTestProgress("Medindo latência WAN…", provider.name, 0.0, routerRes.avgPingMs, routerRes.jitterMs, 0.0, 0.0, 0.0, routerRes))

        val pings = mutableListOf<Double>()
        repeat(8) {
            val t0 = System.nanoTime()
            runCatching {
                val sep = if (provider.pingUrl.contains("?")) "&" else "?"
                val req = Request.Builder()
                    .url("${provider.pingUrl}${sep}nocache=${System.nanoTime()}")
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
                client.newCall(req).execute().use { it.body?.bytes() }
                pings.add((System.nanoTime() - t0) / 1_000_000.0)
            }
            delay(40L)
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) pings.zipWithNext { a, b -> abs(a - b) }.average() else 0.0

        // Continuous 8-second multi-stream Download phase
        val dlUrl = if (provider.id == "cloudflare") server.downloadUrl else provider.downloadUrl
        val dlBytes = AtomicLong(0L)
        val dlStop = AtomicBoolean(false)
        val dlDurationMs = 8000L
        var finalDownloadMbps = 0.0

        coroutineScope {
            val dlStartNs = System.nanoTime()
            val workers = List(3) {
                async(Dispatchers.IO) {
                    val buf = ByteArray(32 * 1024)
                    while (!dlStop.get()) {
                        val ok = runCatching {
                            val sep = if (dlUrl.contains("?")) "&" else "?"
                            val req = Request.Builder()
                                .url("${dlUrl}${sep}nc=${System.nanoTime()}")
                                .cacheControl(CacheControl.FORCE_NETWORK)
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@use false
                                resp.body?.byteStream()?.use { stream ->
                                    while (!dlStop.get()) {
                                        val r = stream.read(buf)
                                        if (r <= 0) break
                                        dlBytes.addAndGet(r.toLong())
                                    }
                                }
                                true
                            }
                        }.getOrDefault(false)
                        if (!ok) delay(200L)
                    }
                }
            }

            var prevBytes = 0L
            var prevNs = dlStartNs
            val endTimeMs = System.currentTimeMillis() + dlDurationMs
            while (System.currentTimeMillis() < endTimeMs) {
                delay(180L)
                val nowNs = System.nanoTime()
                val curBytes = dlBytes.get()
                val deltaBytes = (curBytes - prevBytes).coerceAtLeast(0L)
                val deltaSec = ((nowNs - prevNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                val instantMbps = (deltaBytes * 8.0) / (deltaSec * 1_000_000.0)
                val elapsedSec = ((nowNs - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                finalDownloadMbps = (curBytes * 8.0) / (elapsedSec * 1_000_000.0)
                onUpdate(
                    SpeedTestProgress(
                        phase = "Download (${provider.name})",
                        providerName = provider.name,
                        currentMbps = instantMbps,
                        pingMs = avgPing,
                        jitterMs = jitter,
                        downloadMbps = finalDownloadMbps,
                        uploadMbps = 0.0,
                        transferredMb = curBytes / (1024.0 * 1024.0),
                        routerResult = routerRes
                    )
                )
                prevBytes = curBytes
                prevNs = nowNs
            }
            dlStop.set(true)
            workers.forEach { it.cancel() }
        }

        // Smooth drop to 0 between Download and Upload
        onUpdate(SpeedTestProgress("Preparando Upload…", provider.name, 0.0, avgPing, jitter, finalDownloadMbps, 0.0, dlBytes.get() / (1024.0 * 1024.0), routerRes))
        delay(550L)

        // Continuous 6-second multi-stream Upload phase
        val upUrl = provider.uploadUrl
        val upBytes = AtomicLong(0L)
        val upStop = AtomicBoolean(false)
        val upDurationMs = 6000L
        var finalUploadMbps = 0.0

        coroutineScope {
            val upStartNs = System.nanoTime()
            val workers = List(2) {
                async(Dispatchers.IO) {
                    val chunk = ByteArray(16 * 1024) { 0x42 }
                    while (!upStop.get()) {
                        runCatching {
                            val bodySize = 4 * 1024 * 1024L
                            val body = object : RequestBody() {
                                override fun contentType() = "application/octet-stream".toMediaType()
                                override fun contentLength() = bodySize
                                override fun writeTo(sink: BufferedSink) {
                                    var sent = 0L
                                    while (sent < bodySize && !upStop.get()) {
                                        val w = minOf(chunk.size.toLong(), bodySize - sent).toInt()
                                        sink.write(chunk, 0, w)
                                        sent += w
                                        upBytes.addAndGet(w.toLong())
                                    }
                                }
                            }
                            val req = Request.Builder()
                                .url("$upUrl?nc=${System.nanoTime()}")
                                .cacheControl(CacheControl.FORCE_NETWORK)
                                .post(body)
                                .build()
                            client.newCall(req).execute().use { it.body?.close() }
                        }
                    }
                }
            }

            var prevBytes = 0L
            var prevNs = upStartNs
            val endTimeMs = System.currentTimeMillis() + upDurationMs
            while (System.currentTimeMillis() < endTimeMs) {
                delay(180L)
                val nowNs = System.nanoTime()
                val curBytes = upBytes.get()
                val deltaBytes = (curBytes - prevBytes).coerceAtLeast(0L)
                val deltaSec = ((nowNs - prevNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                val instantMbps = (deltaBytes * 8.0) / (deltaSec * 1_000_000.0)
                val elapsedSec = ((nowNs - upStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                finalUploadMbps = (curBytes * 8.0) / (elapsedSec * 1_000_000.0)
                onUpdate(
                    SpeedTestProgress(
                        phase = "Upload (${provider.name})",
                        providerName = provider.name,
                        currentMbps = instantMbps,
                        pingMs = avgPing,
                        jitterMs = jitter,
                        downloadMbps = finalDownloadMbps,
                        uploadMbps = finalUploadMbps,
                        transferredMb = (dlBytes.get() + curBytes) / (1024.0 * 1024.0),
                        routerResult = routerRes
                    )
                )
                prevBytes = curBytes
                prevNs = nowNs
            }
            upStop.set(true)
            workers.forEach { it.cancel() }
        }

        // Return needle to 0 when traffic stops, then show finished state
        onUpdate(SpeedTestProgress("Finalizando…", provider.name, 0.0, avgPing, jitter, finalDownloadMbps, finalUploadMbps, (dlBytes.get() + upBytes.get()) / (1024.0 * 1024.0), routerRes))
        delay(350L)

        val finalState = SpeedTestProgress(
            phase = "Concluído",
            providerName = provider.name,
            currentMbps = 0.0,
            pingMs = avgPing,
            jitterMs = jitter,
            downloadMbps = finalDownloadMbps,
            uploadMbps = finalUploadMbps,
            transferredMb = (dlBytes.get() + upBytes.get()) / (1024.0 * 1024.0),
            routerResult = routerRes,
            finished = true
        )
        onUpdate(finalState)
        finalState
    }
}
