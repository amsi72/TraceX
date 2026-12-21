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
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val centerFreq0Mhz: Int,
    val channel: Int,
    val channelWidthMhz: Int,
    val bandLabel: String,
    val standardLabel: String,
    val securityLabel: String,
    val mloInfo: String,
    val estimatedDistanceMeters: Double,
    val isConnected: Boolean
)

data class ChannelRating(
    val channel: Int,
    val band: String,
    val score: Int,
    val apCount: Int
)

data class WifiStabilityResult(
    val dhcpLatencyMs: Double?,
    val gatewayLatencyMs: Double?,
    val asyncLatencyMs: Double,
    val qualityLabel: String
)

object WifiAnalyzerEngine {

    @SuppressLint("MissingPermission")
    fun scanAccessPoints(context: Context, triggerNewScan: Boolean = true): List<WifiAccessPoint> {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return emptyList()
        if (triggerNewScan) {
            @Suppress("DEPRECATION")
            runCatching { wm.startScan() }
        }
        @Suppress("DEPRECATION")
        val connectedBssid = runCatching { wm.connectionInfo?.bssid }.getOrNull()
        val rawResults = runCatching { wm.scanResults }.getOrNull().orEmpty()

        return rawResults.map { sr ->
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sr.wifiSsid?.toString()?.removeSurrounding("\"")?.ifBlank { "(oculta)" } ?: "(oculta)"
            } else {
                @Suppress("DEPRECATION")
                sr.SSID?.ifBlank { "(oculta)" } ?: "(oculta)"
            }
            val bssid = sr.BSSID.orEmpty()
            val freq = sr.frequency
            val center0 = if (sr.centerFreq0 > 0) sr.centerFreq0 else freq
            val widthMhz = channelWidthToMhz(sr.channelWidth)
            val band = frequencyToBand(freq)
            val ch = frequencyToChannel(freq)
            val caps = sr.capabilities.orEmpty()
            val std = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                standardToLabel(sr.wifiStandard, freq, caps)
            } else {
                inferStandardFromCapabilities(caps, freq)
            }
            val mlo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val mldMac = runCatching { sr.apMldMacAddress?.toString() }.getOrNull()
                if (!mldMac.isNullOrBlank()) "MLO ($mldMac)" else "Não detectado"
            } else {
                "Requer Android 13+"
            }

            WifiAccessPoint(
                ssid = ssid,
                bssid = bssid,
                vendor = OuiLookup.lookupVendor(bssid),
                rssiDbm = sr.level,
                frequencyMhz = freq,
                centerFreq0Mhz = center0,
                channel = ch,
                channelWidthMhz = widthMhz,
                bandLabel = band,
                standardLabel = std,
                securityLabel = parseSecurity(caps),
                mloInfo = mlo,
                estimatedDistanceMeters = estimateDistanceFspl(sr.level, freq),
                isConnected = connectedBssid != null && connectedBssid.equals(bssid, ignoreCase = true)
            )
        }.sortedByDescending { it.rssiDbm }
    }

    fun frequencyToBand(freqMhz: Int): String = when {
        freqMhz in 2400..2500 -> "2.4 GHz"
        freqMhz in 5000..5900 -> "5 GHz"
        freqMhz in 5925..7125 -> "6 GHz"
        else -> "Outra"
    }

    fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5180..5885 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    fun channelWidthToMhz(widthConst: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && widthConst == ScanResult.CHANNEL_WIDTH_320MHZ) {
            return 320
        }
        return when (widthConst) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> 20
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
            else -> 20
        }
    }

    fun standardToLabel(std: Int, frequencyMhz: Int = 0, capabilities: String = ""): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && std == ScanResult.WIFI_STANDARD_11BE) {
            return "Wi-Fi 7 (802.11be)"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return when (std) {
                ScanResult.WIFI_STANDARD_11AX -> {
                    if (frequencyMhz in 5925..7125) "Wi-Fi 6E (802.11ax)" else "Wi-Fi 6 (802.11ax)"
                }
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
                else -> inferStandardFromCapabilities(capabilities, frequencyMhz)
            }
        }
        return inferStandardFromCapabilities(capabilities, frequencyMhz)
    }

    private fun inferStandardFromCapabilities(caps: String, frequencyMhz: Int): String {
        val upper = caps.uppercase()
        return when {
            upper.contains("EHT") -> "Wi-Fi 7 (802.11be)"
            upper.contains("HE") -> if (frequencyMhz in 5925..7125) "Wi-Fi 6E (802.11ax)" else "Wi-Fi 6 (802.11ax)"
            upper.contains("VHT") -> "Wi-Fi 5 (802.11ac)"
            upper.contains("HT") -> "Wi-Fi 4 (802.11n)"
            frequencyMhz in 5925..7125 -> "Wi-Fi 6E (802.11ax)"
            else -> "802.11a/b/g"
        }
    }

    private fun parseSecurity(caps: String): String {
        val parts = mutableListOf<String>()
        if (caps.contains("SAE") || caps.contains("WPA3")) parts.add("WPA3")
        if (caps.contains("WPA2") || caps.contains("RSN")) parts.add("WPA2")
        if (caps.contains("WPA-")) parts.add("WPA")
        if (caps.contains("WEP")) parts.add("WEP")
        return if (parts.isEmpty()) "Aberta" else parts.joinToString("/")
    }

    fun estimateDistanceFspl(rssiDbm: Int, freqMhz: Int): Double {
        if (freqMhz <= 0) return 0.0
        val exp = (27.55 - (20.0 * log10(freqMhz.toDouble())) + abs(rssiDbm).toDouble()) / 20.0
        return 10.0.pow(exp).coerceIn(0.1, 250.0)
    }

    fun computeChannelRatings(aps: List<WifiAccessPoint>, band: String): List<ChannelRating> {
        val channels = when (band) {
            "2.4 GHz" -> (1..13).toList()
            "5 GHz" -> listOf(36, 40, 44, 48, 52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 149, 153, 157, 161, 165)
            else -> listOf(1, 5, 9, 13, 17, 21, 25, 29, 33, 37, 41, 45, 49, 53, 57, 61, 65, 69, 73, 77, 81, 85, 89, 93)
        }
        val bandAps = aps.filter { it.bandLabel == band }
        return channels.map { ch ->
            var penalty = 0.0
            var count = 0
            bandAps.forEach { ap ->
                val dist = abs(ap.channel - ch)
                val overlapRange = if (band == "2.4 GHz") 2 else (ap.channelWidthMhz / 20)
                if (dist == 0) {
                    count++
                    penalty += ((ap.rssiDbm + 100).coerceAtLeast(10)) / 18.0
                } else if (dist <= overlapRange) {
                    penalty += ((ap.rssiDbm + 100).coerceAtLeast(10)) / (28.0 * dist)
                }
            }
            val score = (10 - penalty.toInt()).coerceIn(1, 10)
            ChannelRating(channel = ch, band = band, score = score, apCount = count)
        }
    }

    suspend fun runStabilityTest(gatewayIp: String, dhcpIp: String): WifiStabilityResult = withContext(Dispatchers.IO) {
        val t0 = System.nanoTime()
        val gwMs = measureHostReachMs(gatewayIp)
        val dhcpMs = if (dhcpIp != gatewayIp) measureHostReachMs(dhcpIp) else gwMs
        val asyncMs = (System.nanoTime() - t0) / 1_000_000.0
        val ref = gwMs ?: dhcpMs ?: 999.0
        val label = when {
            ref < 8.0 -> "Ótimo"
            ref < 30.0 -> "Bom"
            else -> "Fraco"
        }
        WifiStabilityResult(
            dhcpLatencyMs = dhcpMs,
            gatewayLatencyMs = gwMs,
            asyncLatencyMs = asyncMs,
            qualityLabel = label
        )
    }

    private fun measureHostReachMs(ip: String): Double? {
        if (ip.isBlank() || ip == "--") return null
        return runCatching {
            val start = System.nanoTime()
            val ok = InetAddress.getByName(ip).isReachable(1200)
            if (ok) (System.nanoTime() - start) / 1_000_000.0 else null
        }.getOrNull()
    }
}
