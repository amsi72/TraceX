package com.tracex.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.tracex.app.data.oui.OuiLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.concurrent.TimeUnit

data class SimTelemetry(
    val slotIndex: Int,
    val carrierName: String,
    val networkType: String,
    val dbm: Int?,
    val rsrqDb: Int?,
    val cellId: String,
    val pci: String,
    val earfcn: String
)

data class NetworkDetailsModel(
    val isConnected: Boolean,
    val transportType: String,
    val localIpv4: String,
    val localIpv6: String,
    val publicIp: String,
    val gateway: String,
    val subnetMask: String,
    val dhcpServer: String,
    val dhcpLeaseFormatted: String,
    val dnsServers: List<String>,
    val ssid: String,
    val bssid: String,
    val vendor: String,
    val rssiDbm: Int?,
    val frequencyMhz: Int?,
    val linkSpeedMbps: Int?,
    val wifiStandard: String,
    val simCards: List<SimTelemetry>
)

object NetworkInfoEngine {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    @SuppressLint("MissingPermission")
    suspend fun loadDetails(context: Context): NetworkDetailsModel = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        val linkProps = if (activeNetwork != null) cm.getLinkProperties(activeNetwork) else null

        val isConnected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val transportType = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Celular (4G/5G)"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
            else -> "Desconectado"
        }

        val ipv4Addr = linkProps?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }
        val localIpv4 = ipv4Addr?.address?.hostAddress ?: "--"
        val subnetMask = ipv4Addr?.prefixLength?.let { prefixToMask(it) } ?: "--"

        val localIpv6 = linkProps?.linkAddresses
            ?.mapNotNull { it.address as? Inet6Address }
            ?.firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress?.substringBefore("%") ?: "--"

        var gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress ?: "--"

        val dnsList = linkProps?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val wifiInfo = runCatching { wm?.connectionInfo }.getOrNull()
        @Suppress("DEPRECATION")
        val dhcpInfo = runCatching { wm?.dhcpInfo }.getOrNull()

        if (gateway == "--" && dhcpInfo != null && dhcpInfo.gateway != 0) {
            gateway = intToIp(dhcpInfo.gateway)
        }
        val dhcpServer = if (dhcpInfo != null && dhcpInfo.serverAddress != 0) {
            intToIp(dhcpInfo.serverAddress)
        } else {
            gateway
        }
        val leaseSec = dhcpInfo?.leaseDuration ?: 0
        val leaseFormatted = if (leaseSec > 0) {
            val h = leaseSec / 3600
            val m = (leaseSec % 3600) / 60
            val s = leaseSec % 60
            String.format("%02d:%02d:%02d", h, m, s)
        } else {
            "--"
        }

        val rawSsid = wifiInfo?.ssid?.removeSurrounding("\"") ?: "--"
        val ssid = if (rawSsid == "<unknown ssid>" || rawSsid.isBlank()) "--" else rawSsid
        val bssid = wifiInfo?.bssid ?: "--"
        val vendor = if (bssid != "--") OuiLookup.lookupVendor(bssid) else "--"
        val rssi = wifiInfo?.rssi?.takeIf { it > -120 }
        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val speed = wifiInfo?.linkSpeed?.takeIf { it > 0 }

        val wifiStd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiInfo != null) {
            WifiAnalyzerEngine.standardToLabel(wifiInfo.wifiStandard)
        } else {
            "802.11"
        }

        val publicIp = fetchPublicIp()
        val sims = readSimTelemetry(context)

        NetworkDetailsModel(
            isConnected = isConnected,
            transportType = transportType,
            localIpv4 = localIpv4,
            localIpv6 = localIpv6,
            publicIp = publicIp,
            gateway = gateway,
            subnetMask = subnetMask,
            dhcpServer = dhcpServer,
            dhcpLeaseFormatted = leaseFormatted,
            dnsServers = dnsList,
            ssid = ssid,
            bssid = bssid,
            vendor = vendor,
            rssiDbm = rssi,
            frequencyMhz = freq,
            linkSpeedMbps = speed,
            wifiStandard = wifiStd,
            simCards = sims
        )
    }

    private fun fetchPublicIp(): String {
        return runCatching {
            val req = Request.Builder().url("https://api.ipify.org").build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.trim().orEmpty().ifBlank { "--" } else "--"
            }
        }.getOrDefault("--")
    }

    @SuppressLint("MissingPermission")
    private fun readSimTelemetry(context: Context): List<SimTelemetry> {
        val result = mutableListOf<SimTelemetry>()
        runCatching {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return emptyList()
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs = runCatching { sm?.activeSubscriptionInfoList }.getOrNull().orEmpty()
            val cellInfos = runCatching { tm.allCellInfo }.getOrNull().orEmpty()

            if (subs.isEmpty()) {
                val carrier = tm.networkOperatorName.ifBlank { "SIM 1" }
                result.add(buildSimEntry(1, carrier, tm, cellInfos.firstOrNull()))
            } else {
                subs.forEachIndexed { idx, sub ->
                    val subTm = tm.createForSubscriptionId(sub.subscriptionId)
                    val carrier = sub.carrierName?.toString()?.ifBlank { "SIM ${idx + 1}" } ?: "SIM ${idx + 1}"
                    val matchedCell = cellInfos.getOrNull(idx) ?: cellInfos.firstOrNull()
                    result.add(buildSimEntry(idx + 1, carrier, subTm, matchedCell))
                }
            }
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private fun buildSimEntry(
        slot: Int,
        carrier: String,
        tm: TelephonyManager,
        cellInfo: android.telephony.CellInfo?
    ): SimTelemetry {
        val netType = when (runCatching { tm.dataNetworkType }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G SA/NSA"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA -> "3G HSPA"
            TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
            else -> "Celular"
        }

        var dbm: Int? = null
        var rsrq: Int? = null
        var cellId = "--"
        var pci = "--"
        var earfcn = "--"

        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cellInfo is CellInfoNr -> {
                val strength = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                dbm = strength?.ssRsrp?.takeIf { it != Int.MAX_VALUE } ?: strength?.dbm
                rsrq = strength?.ssRsrq?.takeIf { it != Int.MAX_VALUE }
                val id = cellInfo.cellIdentity as? android.telephony.CellIdentityNr
                if (id != null) {
                    cellId = id.nci.takeIf { it != Long.MAX_VALUE }?.toString() ?: "--"
                    pci = id.pci.takeIf { it != Int.MAX_VALUE }?.toString() ?: "--"
                    earfcn = id.nrarfcn.takeIf { it != Int.MAX_VALUE }?.toString() ?: "--"
                }
            }
            cellInfo is CellInfoLte -> {
                dbm = cellInfo.cellSignalStrength.dbm
                rsrq = cellInfo.cellSignalStrength.rsrq.takeIf { it != Int.MAX_VALUE }
                val id = cellInfo.cellIdentity
                cellId = id.ci.takeIf { it != Int.MAX_VALUE }?.toString() ?: "--"
                pci = id.pci.takeIf { it != Int.MAX_VALUE }?.toString() ?: "--"
                earfcn = id.earfcn.takeIf { it != Int.MAX_VALUE }?.toString() ?: "--"
            }
        }

        return SimTelemetry(
            slotIndex = slot,
            carrierName = carrier,
            networkType = netType,
            dbm = dbm,
            rsrqDb = rsrq,
            cellId = cellId,
            pci = pci,
            earfcn = earfcn
        )
    }

    fun intToIp(ip: Int): String {
        return "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"
    }

    fun prefixToMask(prefix: Int): String {
        if (prefix !in 0..32) return "--"
        val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
        return "${(mask ushr 24) and 0xFF}.${(mask ushr 16) and 0xFF}.${(mask ushr 8) and 0xFF}.${mask and 0xFF}"
    }
}
