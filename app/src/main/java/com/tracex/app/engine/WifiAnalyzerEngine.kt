package com.tracex.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.tracex.app.data.oui.OuiLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

data class WifiAccessPoint(
    val ssid: String,
    val bssid: String,
    val vendor: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val centerFreq0Mhz: Int,
    val channel: Int,
    val centerChannel: Int,
    val band: String,
    val widthMhz: Int,
    val standard: String,
    val security: String,
    val distanceMeters: Double,
    val bssLoadPercent: Int?,
    val stationCount: Int?,
    val isConnected: Boolean,
    val mloSummary: String? = null
) {
    val widthBoundsText: String
        get() {
            val half = widthMhz / 2
            val low = (centerFreq0Mhz - half).coerceAtLeast(2400)
            val high = centerFreq0Mhz + half
            return "$widthMhz MHz ($low–$high MHz)"
        }
}

data class ChannelRating(
    val channel: Int,
    val band: String,
    val score: Int,
    val apCount: Int,
    val scoreFloat: Float = score.toFloat()
)

data class StabilityResult(
    val gatewayMs: Double,
    val dhcpMs: Double,
    val asyncTaskMs: Double,
    val qualityFraction: Float,
    val qualityLabel: String
)

class WifiAnalyzerEngine(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun triggerScan(): Boolean {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        return runCatching { @Suppress("DEPRECATION") wm.startScan() }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun scanNetworks(): List<WifiAccessPoint> = withContext(Dispatchers.IO) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val connectedBssid = runCatching { wm.connectionInfo?.bssid }.getOrNull()?.lowercase()
        val results = runCatching { wm.scanResults.orEmpty() }.getOrDefault(emptyList())

        results.map { sr ->
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sr.wifiSsid?.toString()?.removeSurrounding("\"") ?: ""
            } else {
                @Suppress("DEPRECATION") sr.SSID.orEmpty()
            }.ifBlank { "(Hidden)" }

            val bssid = sr.BSSID.orEmpty()
            val freq = sr.frequency
            val center0 = sr.centerFreq0.takeIf { it > 0 } ?: freq
            val band = when {
                freq in 2400..2500 -> "2.4 GHz"
                freq in 4900..5900 -> "5 GHz"
                freq >= 5925 -> "6 GHz"
                else -> "2.4 GHz"
            }
            val widthMhz = when (sr.channelWidth) {
                ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    sr.channelWidth == ScanResult.CHANNEL_WIDTH_320MHZ
                ) 320 else 20
            }
            val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        sr.wifiStandard == ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (11be)"
                    sr.wifiStandard == ScanResult.WIFI_STANDARD_11AX ->
                        if (band == "6 GHz") "Wi-Fi 6E (11ax)" else "Wi-Fi 6 (11ax)"
                    sr.wifiStandard == ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (11ac)"
                    sr.wifiStandard == ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (11n)"
                    else -> "802.11"
                }
            } else "802.11"

            val mloInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching {
                    val links = sr.affiliatedMloLinks
                    if (links.isNotEmpty()) {
                        "MLO (${links.size} links: ${links.joinToString("/") { "Ch ${it.channel}" }})"
                    } else null
                }.getOrNull()
            } else null

            val (bssLoad, staCount) = parseBssLoad(sr)

            WifiAccessPoint(
                ssid = ssid,
                bssid = bssid,
                vendor = OuiLookup.lookup(bssid),
                rssi = sr.level,
                frequencyMhz = freq,
                centerFreq0Mhz = center0,
                channel = NetworkInfoEngine.frequencyToChannel(freq),
                centerChannel = NetworkInfoEngine.frequencyToChannel(center0),
                band = band,
                widthMhz = widthMhz,
                standard = standard,
                security = formatSecurity(sr.capabilities.orEmpty()),
                distanceMeters = estimateDistanceFspl(sr.level, freq),
                bssLoadPercent = bssLoad,
                stationCount = staCount,
                isConnected = connectedBssid != null && bssid.equals(connectedBssid, ignoreCase = true),
                mloSummary = mloInfo
            )
        }.sortedByDescending { it.rssi }
    }

    private fun parseBssLoad(sr: ScanResult): Pair<Int?, Int?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return Pair(null, null)
        return runCatching {
            val ie = sr.informationElements.firstOrNull { it.id == 11 } ?: return Pair(null, null)
            val buf = ie.bytes.duplicate()
            if (buf.remaining() >= 5) {
                val staLow = buf.get().toInt() and 0xFF
                val staHigh = buf.get().toInt() and 0xFF
                val sta = staLow or (staHigh shl 8)
                val util = buf.get().toInt() and 0xFF
                val pct = ((util * 100) / 255).coerceIn(0, 100)
                Pair(pct, sta)
            } else Pair(null, null)
        }.getOrDefault(Pair(null, null))
    }

    private fun formatSecurity(cap: String): String {
        val parts = mutableListOf<String>()
        if (cap.contains("SAE", ignoreCase = true)) {
            if (cap.contains("192", ignoreCase = true)) parts.add("WPA3-SAE (192-bit)")
            else parts.add("WPA3-SAE")
        }
        if (cap.contains("WPA2", ignoreCase = true)) parts.add("WPA2")
        else if (cap.contains("WPA-", ignoreCase = true)) parts.add("WPA")
        if (cap.contains("WEP", ignoreCase = true)) parts.add("WEP")
        if (cap.contains("WPS", ignoreCase = true)) parts.add("WPS")
        return if (parts.isEmpty()) "Open" else parts.joinToString("/")
    }

    fun estimateDistanceFspl(rssiDbm: Int, freqMhz: Int): Double {
        if (freqMhz <= 0 || rssiDbm >= 0) return 0.5
        val exp = (27.55 - (20.0 * log10(freqMhz.toDouble())) + abs(rssiDbm.toDouble())) / 20.0
        return 10.0.pow(exp).coerceIn(0.2, 150.0)
    }

    @SuppressLint("MissingPermission")
    fun getLiveRssi(): Int {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        return runCatching { @Suppress("DEPRECATION") wm.connectionInfo?.rssi ?: -127 }.getOrDefault(-127)
    }

    fun evaluateChannels(aps: List<WifiAccessPoint>, band: String, connectedChannel: Int = 0, liveRssi: Int = -127): List<ChannelRating> {
        val candidates = when (band) {
            "5 GHz" -> listOf(36, 40, 44, 48, 52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 149, 153, 157, 161, 165)
            "6 GHz" -> listOf(1, 5, 9, 13, 17, 21, 25, 29, 33, 37, 41, 45, 49, 53, 57, 61)
            else -> (1..13).toList()
        }
        val bandAps = aps.filter { it.band == band }
        return candidates.map { ch ->
            var penalty = 0.0
            var count = 0
            bandAps.forEach { ap ->
                val effRssi = if (ap.isConnected && liveRssi in -115..-15) liveRssi else ap.rssi
                val centerCh = ap.centerChannel.takeIf { it > 0 } ?: ap.channel
                val halfWidthCh = when {
                    band == "2.4 GHz" -> if (ap.widthMhz >= 40) 4 else 2
                    ap.widthMhz >= 160 -> 14
                    ap.widthMhz >= 80 -> 6
                    ap.widthMhz >= 40 -> 2
                    else -> 0
                }
                val dist = abs(centerCh - ch)
                if (dist <= halfWidthCh) {
                    if (ap.channel == ch || dist <= 2) count++
                    val strengthWeight = ((effRssi + 100).coerceIn(8, 82)) / 22.0
                    val factor = if (dist == 0) 1.0 else (1.0 - (dist.toDouble() / (halfWidthCh + 1.5))).coerceIn(0.25, 0.85)
                    penalty += strengthWeight * factor
                }
            }
            if (connectedChannel > 0 && ch == connectedChannel && liveRssi in -115..-15 && count == 0) {
                count = 1
                penalty += ((liveRssi + 100).coerceIn(8, 82)) / 26.0
            }
            val scoreFloat = (14.0 - penalty).toFloat().coerceIn(0.6f, 14.0f)
            ChannelRating(channel = ch, band = band, score = scoreFloat.toInt().coerceIn(1, 14), apCount = count, scoreFloat = scoreFloat)
        }
    }

    suspend fun runStabilityTest(gatewayIp: String, dhcpIp: String): StabilityResult = withContext(Dispatchers.IO) {
        val gwMs = ToolsEngine.singlePingMs(gatewayIp) ?: 0.0
        val dhcpTarget = dhcpIp.takeIf { it.isNotBlank() && it != "N/A" } ?: gatewayIp
        val dhcpMs = ToolsEngine.singlePingMs(dhcpTarget) ?: gwMs
        val asyncMs = ToolsEngine.singlePingMs("1.1.1.1") ?: 0.0
        val qualityFraction = when {
            gwMs <= 0.0 -> 0.12f
            gwMs <= 5.0 -> 0.92f
            gwMs <= 12.0 -> 0.78f
            gwMs <= 25.0 -> 0.55f
            gwMs <= 60.0 -> 0.35f
            else -> 0.18f
        }
        val label = when {
            qualityFraction >= 0.75f -> "Ótimo"
            qualityFraction >= 0.45f -> "Bom"
            else -> "Fraco"
        }
        StabilityResult(gwMs, dhcpMs, asyncMs, qualityFraction, label)
    }
}
