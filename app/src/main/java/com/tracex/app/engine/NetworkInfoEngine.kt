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
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

data class InterfaceSnapshot(
    val title: String,
    val isActive: Boolean,
    val ipv4: String = "N/A",
    val subnetMask: String = "N/A",
    val gateway: String = "N/A",
    val dnsServers: List<String> = emptyList(),
    val ipv6: String = "N/A",
    val httpProxy: String = "N/A"
)

data class CellularSimInfo(
    val slotLabel: String,
    val operatorName: String,
    val simOperatorName: String,
    val networkType: String,
    val simMccMnc: String,
    val netMccMnc: String,
    val isRoaming: Boolean,
    val dataState: String,
    val signalDbm: Int,
    val cellId: String,
    val pci: String,
    val earfcn: String
)

data class FullNetworkDetails(
    val activeTransport: String,
    val externalIpv4: String,
    val externalIpv6: String,
    val vpnInterface: InterfaceSnapshot,
    val wifiInterface: InterfaceSnapshot,
    val cellInterface: InterfaceSnapshot,
    val wifiSsid: String,
    val wifiBssid: String,
    val wifiVendor: String,
    val wifiRssi: Int,
    val wifiFreqMhz: Int,
    val wifiChannel: Int,
    val wifiLinkDownMbps: Int,
    val wifiLinkUpMbps: Int,
    val wifiMaxDownMbps: Int,
    val wifiMaxUpMbps: Int,
    val wifiStandard: String,
    val dhcpServer: String,
    val dhcpLeaseSeconds: Int,
    val cellularSims: List<CellularSimInfo>,
    val routingEntries: List<String>,
    val activeSockets: List<String>
)

class NetworkInfoEngine(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun fetchExternalIp(ipv6: Boolean = false): String = withContext(Dispatchers.IO) {
        val url = if (ipv6) "https://api6.ipify.org" else "https://api.ipify.org"
        runCatching {
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.trim().orEmpty().ifBlank { "N/A" } else "N/A"
            }
        }.getOrDefault("N/A")
    }

    @SuppressLint("MissingPermission")
    suspend fun collectDetails(includeExternalIp: Boolean = false): FullNetworkDetails = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

        val activeNet = cm.activeNetwork
        val activeCaps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val activeTransport = when {
            activeCaps == null -> "Offline"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados Móveis"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Ativa"
        }

        var vpnSnap = InterfaceSnapshot("VPN", false)
        var wifiSnap = InterfaceSnapshot("Wi-Fi", false)
        var cellSnap = InterfaceSnapshot("Dados Móveis", false)

        @Suppress("DEPRECATION")
        cm.allNetworks.forEach { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@forEach
            val lp = cm.getLinkProperties(net) ?: return@forEach
            val ipv4Link = lp.linkAddresses.firstOrNull { it.address is Inet4Address }
            val ipv6Link = lp.linkAddresses.firstOrNull { it.address is Inet6Address }
            val gw = lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress ?: "N/A"
            val dns = lp.dnsServers.mapNotNull { it.hostAddress }
            val proxy = lp.httpProxy?.let { "${it.host}:${it.port}" } ?: "N/A"
            val snap = InterfaceSnapshot(
                title = "",
                isActive = true,
                ipv4 = ipv4Link?.address?.hostAddress ?: "N/A",
                subnetMask = prefixToMask(ipv4Link?.prefixLength ?: 0),
                gateway = gw,
                dnsServers = dns,
                ipv6 = ipv6Link?.address?.hostAddress ?: "N/A",
                httpProxy = proxy
            )
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> vpnSnap = snap.copy(title = "VPN")
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> wifiSnap = snap.copy(title = "Wi-Fi")
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> cellSnap = snap.copy(title = "Dados Móveis")
            }
        }

        @Suppress("DEPRECATION")
        val info = runCatching { wm.connectionInfo }.getOrNull()
        @Suppress("DEPRECATION")
        val dhcp = runCatching { wm.dhcpInfo }.getOrNull()
        val ssid = info?.ssid?.removeSurrounding("\"")?.takeIf { it != "<unknown ssid>" } ?: "N/A"
        val bssid = info?.bssid ?: "N/A"
        val rssi = info?.rssi ?: -127
        val freq = info?.frequency ?: 0
        val downMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info?.rxLinkSpeedMbps?.takeIf { it > 0 } ?: (info?.linkSpeed ?: 0)
        } else {
            info?.linkSpeed ?: 0
        }
        val upMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info?.txLinkSpeedMbps?.takeIf { it > 0 } ?: downMbps
        } else {
            downMbps
        }
        val maxDown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            info?.maxSupportedRxLinkSpeedMbps?.takeIf { it > 0 } ?: downMbps
        } else downMbps
        val maxUp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            info?.maxSupportedTxLinkSpeedMbps?.takeIf { it > 0 } ?: upMbps
        } else upMbps

        val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (info?.wifiStandard) {
                6 -> "Wi-Fi 6 (802.11ax)"
                8 -> "Wi-Fi 7 (802.11be)"
                5 -> "Wi-Fi 5 (802.11ac)"
                4 -> "Wi-Fi 4 (802.11n)"
                else -> "802.11"
            }
        } else "802.11"

        val dhcpServer = dhcp?.serverAddress?.let { intToIp(it) } ?: wifiSnap.gateway
        val leaseSec = dhcp?.leaseDuration ?: 0

        val sims = collectCellularInfo()
        val extV4 = if (includeExternalIp) fetchExternalIp(false) else "N/A"
        val extV6 = if (includeExternalIp) fetchExternalIp(true) else "N/A"

        FullNetworkDetails(
            activeTransport = activeTransport,
            externalIpv4 = extV4,
            externalIpv6 = extV6,
            vpnInterface = vpnSnap,
            wifiInterface = wifiSnap,
            cellInterface = cellSnap,
            wifiSsid = ssid,
            wifiBssid = bssid,
            wifiVendor = OuiLookup.lookup(bssid),
            wifiRssi = rssi,
            wifiFreqMhz = freq,
            wifiChannel = frequencyToChannel(freq),
            wifiLinkDownMbps = downMbps,
            wifiLinkUpMbps = upMbps,
            wifiMaxDownMbps = maxDown,
            wifiMaxUpMbps = maxUp,
            wifiStandard = standard,
            dhcpServer = dhcpServer,
            dhcpLeaseSeconds = leaseSec,
            cellularSims = sims,
            routingEntries = readRoutingTable(),
            activeSockets = readActiveSockets()
        )
    }

    @SuppressLint("MissingPermission")
    private fun collectCellularInfo(): List<CellularSimInfo> {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return emptyList()
        val result = mutableListOf<CellularSimInfo>()
        runCatching {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs = sm?.activeSubscriptionInfoList.orEmpty()
            if (subs.isEmpty()) {
                result.add(extractSimInfo(tm, "SIM 1"))
            } else {
                subs.forEachIndexed { idx, sub ->
                    val subTm = tm.createForSubscriptionId(sub.subscriptionId)
                    result.add(extractSimInfo(subTm, "SIM ${idx + 1}"))
                }
            }
        }.onFailure {
            result.add(extractSimInfo(tm, "SIM 1"))
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private fun extractSimInfo(tm: TelephonyManager, label: String): CellularSimInfo {
        val opName = runCatching { tm.networkOperatorName }.getOrDefault("N/A").ifBlank { "N/A" }
        val simOpName = runCatching { tm.simOperatorName }.getOrDefault("N/A").ifBlank { "N/A" }
        val simOp = runCatching { tm.simOperator }.getOrDefault("")
        val netOp = runCatching { tm.networkOperator }.getOrDefault("")
        val simMccMnc = if (simOp.length >= 5) "${simOp.substring(0, 3)}/${simOp.substring(3)}" else "N/A"
        val netMccMnc = if (netOp.length >= 5) "${netOp.substring(0, 3)}/${netOp.substring(3)}" else "N/A"
        val roaming = runCatching { tm.isNetworkRoaming }.getOrDefault(false)
        val dataState = when (runCatching { tm.dataState }.getOrDefault(-1)) {
            TelephonyManager.DATA_CONNECTED -> "Conectado"
            TelephonyManager.DATA_CONNECTING -> "Conectando"
            TelephonyManager.DATA_SUSPENDED -> "Suspenso"
            else -> "Desconectado"
        }
        val netType = when (runCatching { tm.dataNetworkType }.getOrDefault(0)) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA -> "3G HSPA+"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
            TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
            else -> "Celular"
        }

        var dbm = -110
        var cellId = "N/A"
        var pci = "N/A"
        var earfcn = "N/A"

        runCatching {
            val cells = tm.allCellInfo.orEmpty()
            val reg = cells.firstOrNull { it.isRegistered } ?: cells.firstOrNull()
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && reg is CellInfoNr -> {
                    val ss = reg.cellSignalStrength as? CellSignalStrengthNr
                    dbm = ss?.dbm ?: -95
                    val id = reg.cellIdentity as? android.telephony.CellIdentityNr
                    cellId = id?.nci?.toString() ?: "N/A"
                    pci = id?.pci?.toString() ?: "N/A"
                    earfcn = id?.nrarfcn?.toString() ?: "N/A"
                }
                reg is CellInfoLte -> {
                    dbm = reg.cellSignalStrength.dbm
                    cellId = reg.cellIdentity.ci.toString()
                    pci = reg.cellIdentity.pci.toString()
                    earfcn = reg.cellIdentity.earfcn.toString()
                }
            }
        }

        return CellularSimInfo(
            slotLabel = label,
            operatorName = opName,
            simOperatorName = simOpName,
            networkType = netType,
            simMccMnc = simMccMnc,
            netMccMnc = netMccMnc,
            isRoaming = roaming,
            dataState = dataState,
            signalDbm = dbm,
            cellId = cellId,
            pci = pci,
            earfcn = earfcn
        )
    }

    private fun readRoutingTable(): List<String> {
        val list = mutableListOf<String>()
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            cm.allNetworks.forEach { net ->
                val lp = cm.getLinkProperties(net) ?: return@forEach
                lp.routes.forEach { r ->
                    val dst = r.destination.toString()
                    val gw = r.gateway?.hostAddress ?: "direct"
                    val iface = r.interfaceName ?: lp.interfaceName ?: "net"
                    list.add("$dst via $gw dev $iface")
                }
            }
        }
        if (list.isEmpty()) {
            runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { nif ->
                    if (nif.isUp && !nif.isLoopback) {
                        nif.inetAddresses.toList().forEach { addr ->
                            list.add("${nif.name}: ${addr.hostAddress}")
                        }
                    }
                }
            }
        }
        return list.distinct().take(24)
    }

    private fun readActiveSockets(): List<String> {
        val out = mutableListOf<String>()
        listOf("/proc/net/tcp", "/proc/net/tcp6", "/proc/net/udp").forEach { path ->
            runCatching {
                val file = java.io.File(path)
                if (file.canRead()) {
                    file.readLines().drop(1).take(10).forEach { line ->
                        val parts = line.trim().split(Regex("""\s+"""))
                        if (parts.size >= 4) {
                            val proto = path.substringAfterLast("/").uppercase()
                            out.add("$proto  ${parts[1]} -> ${parts[2]} [${parts[3]}]")
                        }
                    }
                }
            }
        }
        if (out.isEmpty()) {
            out.add("Restrito pelo SELinux no Android 10+ sem root (interfaces ativas monitoradas via ConnectivityManager).")
        }
        return out
    }

    companion object {
        fun intToIp(ip: Int): String {
            return "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"
        }

        fun prefixToMask(prefix: Int): String {
            if (prefix <= 0 || prefix > 32) return "N/A"
            val mask = -0x1 shl (32 - prefix)
            return "${(mask ushr 24) and 0xFF}.${(mask ushr 16) and 0xFF}.${(mask ushr 8) and 0xFF}.${mask and 0xFF}"
        }

        fun frequencyToChannel(freq: Int): Int = when {
            freq == 2484 -> 14
            freq in 2412..2472 -> (freq - 2407) / 5
            freq in 5170..5885 -> (freq - 5000) / 5
            freq in 5955..7115 -> (freq - 5950) / 5
            else -> 0
        }

        fun formatLease(seconds: Int): String {
            if (seconds <= 0) return "N/A"
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            return String.format("%02d:%02d:%02d", h, m, s)
        }
    }
}
