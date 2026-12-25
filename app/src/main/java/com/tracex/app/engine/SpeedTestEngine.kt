package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class SpeedPhase { IDLE, PING, DOWNLOAD, UPLOAD, DONE }

enum class SpeedProvider {
    AUTO,
    CLOUDFLARE,
    MLAB,
    FAST_COM,
    SPEEDTEST_WEB,
    MIRRORS
}

data class SpeedServerOption(
    val id: String,
    val name: String,
    val provider: SpeedProvider,
    val country: String,
    val state: String,
    val city: String,
    val pingHost: String,
    val downloadUrl: String = "",
    val uploadUrl: String = "",
    val isWebOnly: Boolean = false,
    val webUrl: String = "",
    val lastPingMs: Double? = null
) {
    val locationLabel: String
        get() = listOf(city, state, country).filter { it.isNotBlank() && it != "—" }.joinToString(", ")
}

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

    val builtInServers: List<SpeedServerOption> = listOf(
        SpeedServerOption(
            id = "auto_cf",
            name = "Auto (Cloudflare Edge)",
            provider = SpeedProvider.AUTO,
            country = "Brasil",
            state = "—",
            city = "Mais próximo",
            pingHost = "1.1.1.1",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "cf_edge_br",
            name = "Cloudflare Speed",
            provider = SpeedProvider.CLOUDFLARE,
            country = "Brasil",
            state = "SP",
            city = "São Paulo",
            pingHost = "speed.cloudflare.com",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "cf_edge_us",
            name = "Cloudflare Global Anycast",
            provider = SpeedProvider.CLOUDFLARE,
            country = "Global",
            state = "—",
            city = "Anycast",
            pingHost = "1.0.0.1",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "fast_netflix",
            name = "Fast.com (Netflix Oficial)",
            provider = SpeedProvider.FAST_COM,
            country = "Global",
            state = "—",
            city = "CDN Netflix",
            pingHost = "fast.com",
            isWebOnly = true,
            webUrl = "https://fast.com/"
        ),
        SpeedServerOption(
            id = "ookla_web",
            name = "Speedtest.net (Ookla Oficial)",
            provider = SpeedProvider.SPEEDTEST_WEB,
            country = "Global",
            state = "—",
            city = "Multi-servidores",
            pingHost = "www.speedtest.net",
            isWebOnly = true,
            webUrl = "https://www.speedtest.net/"
        ),
        SpeedServerOption(
            id = "ovh_fr",
            name = "OVH Proof",
            provider = SpeedProvider.MIRRORS,
            country = "França",
            state = "HDF",
            city = "Gravelines",
            pingHost = "proof.ovh.net",
            downloadUrl = "https://proof.ovh.net/files/10Mb.dat",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "hetzner_ash",
            name = "Hetzner Cloud US-East",
            provider = SpeedProvider.MIRRORS,
            country = "Estados Unidos",
            state = "VA",
            city = "Ashburn",
            pingHost = "ash-speed.hetzner.com",
            downloadUrl = "https://ash-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "hetzner_fsn",
            name = "Hetzner Cloud EU-Central",
            provider = SpeedProvider.MIRRORS,
            country = "Alemanha",
            state = "BY",
            city = "Falkenstein",
            pingHost = "fsn1-speed.hetzner.com",
            downloadUrl = "https://fsn1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "hetzner_hel",
            name = "Hetzner Cloud EU-North",
            provider = SpeedProvider.MIRRORS,
            country = "Finlândia",
            state = "Uusimaa",
            city = "Helsinki",
            pingHost = "hel1-speed.hetzner.com",
            downloadUrl = "https://hel1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "hetzner_sin",
            name = "Hetzner Cloud Asia",
            provider = SpeedProvider.MIRRORS,
            country = "Singapura",
            state = "—",
            city = "Singapura",
            pingHost = "sin-speed.hetzner.com",
            downloadUrl = "https://sin-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "tele2_eu",
            name = "Tele2 Speedtest Mirror",
            provider = SpeedProvider.MIRRORS,
            country = "Suécia",
            state = "AB",
            city = "Estocolmo",
            pingHost = "speedtest.tele2.net",
            downloadUrl = "http://speedtest.tele2.net/10MB.zip",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "linode_newark",
            name = "Akamai / Linode US-East",
            provider = SpeedProvider.MIRRORS,
            country = "Estados Unidos",
            state = "NJ",
            city = "Newark",
            pingHost = "speedtest.newark.linode.com",
            downloadUrl = "https://speedtest.newark.linode.com/100MB-newark.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "linode_london",
            name = "Akamai / Linode UK",
            provider = SpeedProvider.MIRRORS,
            country = "Reino Unido",
            state = "ENG",
            city = "Londres",
            pingHost = "speedtest.london.linode.com",
            downloadUrl = "https://speedtest.london.linode.com/100MB-london.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedServerOption(
            id = "linode_tokyo",
            name = "Akamai / Linode Japan",
            provider = SpeedProvider.MIRRORS,
            country = "Japão",
            state = "TK",
            city = "Tóquio",
            pingHost = "speedtest.tokyo2.linode.com",
            downloadUrl = "https://speedtest.tokyo2.linode.com/100MB-tokyo2.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        )
    )

    /**
     * Queries the real public M-Lab Locate v2 API to discover live nearby measurement nodes
     * with real country/city metadata.
     */
    suspend fun discoverMlabServers(): List<SpeedServerOption> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://locate.measurementlab.net/v2/nearest/ndt/ndt7")
                .header("User-Agent", "TraceX-Android/1.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("results") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until minOf(arr.length(), 12)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val machine = obj.optString("machine")
                        if (machine.isBlank()) continue
                        val loc = obj.optJSONObject("location")
                        val city = loc?.optString("city").orEmpty().ifBlank { "—" }
                        val countryCode = loc?.optString("country").orEmpty().ifBlank { "Global" }
                        val countryName = when (countryCode.uppercase()) {
                            "BR" -> "Brasil"
                            "US" -> "Estados Unidos"
                            "AR" -> "Argentina"
                            "CL" -> "Chile"
                            "CO" -> "Colômbia"
                            "PT" -> "Portugal"
                            "ES" -> "Espanha"
                            "DE" -> "Alemanha"
                            "FR" -> "França"
                            "GB" -> "Reino Unido"
                            else -> countryCode
                        }
                        val urls = obj.optJSONObject("urls")
                        val dlUrl = urls?.optString("https:///ndt/v7/download").orEmpty()
                        val ulUrl = urls?.optString("https:///ndt/v7/upload").orEmpty()
                        add(
                            SpeedServerOption(
                                id = "mlab_$machine",
                                name = "M-Lab ($machine)",
                                provider = SpeedProvider.MLAB,
                                country = countryName,
                                state = countryCode.uppercase(),
                                city = city,
                                pingHost = machine,
                                downloadUrl = dlUrl,
                                uploadUrl = ulUrl
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun measurePings(servers: List<SpeedServerOption>): List<SpeedServerOption> = withContext(Dispatchers.IO) {
        coroutineScope {
            servers.map { srv ->
                async {
                    val ms = ToolsEngine.singlePingMs(srv.pingHost)
                    srv.copy(lastPingMs = ms)
                }
            }.awaitAll()
        }
    }

    fun runSpeedTestFlow(selectedServer: SpeedServerOption? = null): Flow<SpeedProgress> = channelFlow {
        val activeServer = selectedServer ?: builtInServers.first()
        val dlSamples = mutableListOf<Double>()
        val ulSamples = mutableListOf<Double>()
        var serverLabel = "${activeServer.name} (${activeServer.city})"

        val downloadEndpoints = buildList {
            if (activeServer.downloadUrl.isNotBlank()) {
                add(serverLabel to activeServer.downloadUrl)
            }
            add("Cloudflare Edge" to "https://speed.cloudflare.com/__down?bytes=25000000")
            add("OVH Network" to "https://proof.ovh.net/files/10Mb.dat")
        }.distinctBy { it.second }

        val uploadEndpoints = buildList {
            if (activeServer.uploadUrl.isNotBlank() && !activeServer.uploadUrl.contains("/ndt/v7/")) {
                add(activeServer.uploadUrl to 1_572_864L)
            }
            add("https://speed.cloudflare.com/__up" to 1_572_864L)
            add("https://httpbin.org/post" to 262_144L)
        }.distinctBy { it.first }

        val pingTarget = activeServer.pingHost.ifBlank { "1.1.1.1" }
        send(SpeedProgress(SpeedPhase.PING, 0.0, 0.0, 0.0, 0.0, 0.0, 0, serverLabel))

        val pings = mutableListOf<Double>()
        var attempts = 0
        ToolsEngine.singlePingMs(pingTarget)
        repeat(5) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            attempts++
            val ms = ToolsEngine.singlePingMs(pingTarget)
                ?: ToolsEngine.singlePingMs("1.1.1.1")
            if (ms != null) pings.add(ms)
        }
        val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
        val jitter = if (pings.size >= 2) {
            pings.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0
        val packetLossPct = (((attempts - pings.size).coerceAtLeast(0)) * 100) / attempts.coerceAtLeast(1)

        send(SpeedProgress(SpeedPhase.DOWNLOAD, 0.0, 0.0, 0.0, avgPing, jitter, packetLossPct, serverLabel))

        // Download phase (~6 seconds)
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
                        .header("User-Agent", "TraceX-Android/1.4")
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

        // Upload phase (~5 seconds)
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
                        .header("User-Agent", "TraceX-Android/1.4")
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
