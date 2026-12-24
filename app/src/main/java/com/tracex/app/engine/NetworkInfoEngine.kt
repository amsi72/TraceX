package com.tracex.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionInfo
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
    val ipv6Gateway: String = "N/A",
    val dnsServersV6: List<String> = emptyList(),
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
    val dataActivity: String = "N/A",
    val simState: String = "N/A",
    val phoneType: String = "GSM",
    val signalDbm: Int,
    val rsrqDb: String = "N/A",
    val cellId: String,
    val pci: String,
    val earfcn: String,
    // Extended full SIM & RF fields (v1.4)
    val subscriptionId: Int = -1,
    val simSlotIndex: Int = 0,
    val displayName: String = "",
    val carrierId: String = "N/A",
    val isEmbedded: Boolean = false,
    val isDefaultData: Boolean = false,
    val isDefaultVoice: Boolean = false,
    val isDefaultSms: Boolean = false,
    val phoneNumber: String = "N/A",
    val voiceNetworkType: String = "N/A",
    val countryIso: String = "N/A",
    val rssnrDb: String = "N/A",
    val rssiDbm: String = "N/A",
    val cqi: String = "N/A",
    val asuLevel: String = "N/A",
    val signalLevel: Int = 0,
    val timingAdvance: String = "N/A",
    val estimatedDistance: String = "N/A",
    val tacLac: String = "N/A",
    val eNodeBId: String = "N/A",
    val sectorId: String = "N/A",
    val bandInfo: String = "N/A",
    val bandwidthMhz: String = "N/A",
    val neighborCells: List<String> = emptyList()
)

data class FullNetworkDetails(
    val activeTransport: String,
    val externalIpv4: String,
    val externalIpv6: String,
    val activeHttpProxy: String,
    val vpnInterface: InterfaceSnapshot,
    val wifiInterface: InterfaceSnapshot,
    val cellInterface: InterfaceSnapshot,
    val wifiEnabled: Boolean,
    val wifiConnectionState: String,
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
        val urls = if (ipv6) {
            listOf("https://api6.ipify.org", "https://v6.ident.me")
        } else {
            listOf("https://api.ipify.org", "https://v4.ident.me", "https://checkip.amazonaws.com")
        }
        for (url in urls) {
            val found = runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "TraceX-Android").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string()?.trim().orEmpty().takeIf { it.isNotBlank() && it.length < 64 } else null
                }
            }.getOrNull()
            if (found != null) return@withContext found
        }
        "N/A"
    }

    @SuppressLint("MissingPermission")
    suspend fun collectDetails(includeExternalIp: Boolean = false): FullNetworkDetails = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

        val activeNet = cm.activeNetwork
        val activeCaps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val activeLp = activeNet?.let { cm.getLinkProperties(it) }
        val activeHttpProxy = activeLp?.httpProxy?.let { "${it.host}:${it.port}" } ?: "N/A"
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
            val ipv6Link = lp.linkAddresses.firstOrNull { it.address is Inet6Address && !it.address.isLinkLocalAddress }
                ?: lp.linkAddresses.firstOrNull { it.address is Inet6Address }
            val gw4 = lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress ?: "N/A"
            val gw6 = lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet6Address }?.gateway?.hostAddress ?: "N/A"
            val dns4 = lp.dnsServers.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
            val dns6 = lp.dnsServers.filterIsInstance<Inet6Address>().mapNotNull { it.hostAddress }
            val proxy = lp.httpProxy?.let { "${it.host}:${it.port}" } ?: "N/A"
            val snap = InterfaceSnapshot(
                title = "",
                isActive = true,
                ipv4 = ipv4Link?.address?.hostAddress ?: "N/A",
                subnetMask = prefixToMask(ipv4Link?.prefixLength ?: 0),
                gateway = gw4,
                dnsServers = dns4,
                ipv6 = ipv6Link?.address?.hostAddress ?: "N/A",
                ipv6Gateway = gw6,
                dnsServersV6 = dns6,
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
        val wifiEnabled = runCatching { wm.isWifiEnabled }.getOrDefault(false)
        val wifiState = info?.supplicantState?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Disconnected"
        val ssid = info?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" } ?: "N/A"
        val bssid = info?.bssid?.takeIf { it != "02:00:00:00:00:00" } ?: "N/A"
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
            val stdCode = info?.wifiStandard ?: ScanResult.WIFI_STANDARD_UNKNOWN
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    stdCode == ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
                stdCode == ScanResult.WIFI_STANDARD_11AX ->
                    if (freq >= 5925) "Wi-Fi 6E (802.11ax)" else "Wi-Fi 6 (802.11ax)"
                stdCode == ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                stdCode == ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                stdCode == ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
                else -> "802.11"
            }
        } else "802.11"

        val dhcpServer = dhcp?.serverAddress?.takeIf { it != 0 }?.let { intToIp(it) } ?: wifiSnap.gateway
        val leaseSec = dhcp?.leaseDuration ?: 0

        val sims = collectCellularInfo()
        val extV4 = if (includeExternalIp) fetchExternalIp(false) else "N/A"
        val extV6 = if (includeExternalIp) fetchExternalIp(true) else "N/A"

        FullNetworkDetails(
            activeTransport = activeTransport,
            externalIpv4 = extV4,
            externalIpv6 = extV6,
            activeHttpProxy = activeHttpProxy,
            vpnInterface = vpnSnap,
            wifiInterface = wifiSnap,
            cellInterface = cellSnap,
            wifiEnabled = wifiEnabled,
            wifiConnectionState = wifiState,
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
            val subs = sm?.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }
            val defDataId = SubscriptionManager.getDefaultDataSubscriptionId()
            val defVoiceId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            val defSmsId = SubscriptionManager.getDefaultSmsSubscriptionId()

            if (subs.isEmpty()) {
                result.add(extractSimInfo(tm, null, sm, "SIM 1", 0, defDataId, defVoiceId, defSmsId))
            } else {
                subs.forEachIndexed { idx, sub ->
                    val subTm = tm.createForSubscriptionId(sub.subscriptionId)
                    val slotNum = (sub.simSlotIndex + 1).coerceAtLeast(idx + 1)
                    result.add(extractSimInfo(subTm, sub, sm, "SIM $slotNum", idx, defDataId, defVoiceId, defSmsId))
                }
            }
        }.onFailure {
            result.add(extractSimInfo(tm, null, null, "SIM 1", 0, -1, -1, -1))
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private fun extractSimInfo(
        tm: TelephonyManager,
        sub: SubscriptionInfo?,
        sm: SubscriptionManager?,
        label: String,
        slotIdx: Int,
        defDataId: Int,
        defVoiceId: Int,
        defSmsId: Int
    ): CellularSimInfo {
        val subId = sub?.subscriptionId ?: -1
        val opName = runCatching { tm.networkOperatorName }.getOrDefault("")
            .ifBlank { sub?.carrierName?.toString().orEmpty() }
            .ifBlank { "N/A" }
        val simOpName = runCatching { tm.simOperatorName }.getOrDefault("")
            .ifBlank { sub?.displayName?.toString().orEmpty() }
            .ifBlank { "N/A" }
        val displayName = sub?.displayName?.toString()?.takeIf { it.isNotBlank() } ?: opName
        val simIso = runCatching { tm.simCountryIso }.getOrDefault("").lowercase()
        val netIso = runCatching { tm.networkCountryIso }.getOrDefault("").lowercase()
        val countryIso = (netIso.ifBlank { simIso }).uppercase().ifBlank { "N/A" }
        val simOp = runCatching { tm.simOperator }.getOrDefault("")
        val netOp = runCatching { tm.networkOperator }.getOrDefault("")
        val simMccMnc = if (simOp.length >= 5) {
            val iso = if (simIso.isNotBlank()) " ($simIso)" else ""
            "${simOp.substring(0, 3)}/${simOp.substring(3)}$iso"
        } else "N/A"
        val netMccMnc = if (netOp.length >= 5) {
            val iso = if (netIso.isNotBlank()) " ($netIso)" else ""
            "${netOp.substring(0, 3)}/${netOp.substring(3)}$iso"
        } else "N/A"

        val carrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cid = runCatching { tm.simCarrierId }.getOrDefault(-1)
            val cname = runCatching { tm.simCarrierIdName?.toString() }.getOrNull().orEmpty()
            when {
                cid > 0 && cname.isNotBlank() -> "$cname (#$cid)"
                cid > 0 -> "#$cid"
                else -> "N/A"
            }
        } else "N/A"

        val isEmbedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { sub?.isEmbedded == true }.getOrDefault(false)
        } else false

        val phoneNumber = runCatching {
            val num = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && subId > 0 && sm != null ->
                    sm.getPhoneNumber(subId)
                else -> {
                    @Suppress("DEPRECATION")
                    sub?.number?.takeIf { it.isNotBlank() } ?: tm.line1Number
                }
            }
            num?.trim()?.takeIf { it.isNotBlank() } ?: "N/A"
        }.getOrDefault("N/A")

        val roaming = runCatching { tm.isNetworkRoaming }.getOrDefault(false)
        val dataState = when (runCatching { tm.dataState }.getOrDefault(-1)) {
            TelephonyManager.DATA_CONNECTED -> "Connected"
            TelephonyManager.DATA_CONNECTING -> "Connecting"
            TelephonyManager.DATA_SUSPENDED -> "Suspended"
            else -> "Disconnected"
        }
        val dataActivity = when (runCatching { tm.dataActivity }.getOrDefault(0)) {
            TelephonyManager.DATA_ACTIVITY_IN -> "RX"
            TelephonyManager.DATA_ACTIVITY_OUT -> "TX"
            TelephonyManager.DATA_ACTIVITY_INOUT -> "RX/TX"
            TelephonyManager.DATA_ACTIVITY_DORMANT -> "Dormant"
            else -> "Idle"
        }
        val simState = when (runCatching { tm.simState }.getOrDefault(0)) {
            TelephonyManager.SIM_STATE_READY -> "Ready"
            TelephonyManager.SIM_STATE_ABSENT -> "Absent"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN Required"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Locked"
            else -> "Unknown"
        }
        val phoneType = when (runCatching { tm.phoneType }.getOrDefault(0)) {
            TelephonyManager.PHONE_TYPE_GSM -> "GSM"
            TelephonyManager.PHONE_TYPE_CDMA -> "CDMA"
            TelephonyManager.PHONE_TYPE_SIP -> "SIP"
            else -> "None"
        }
        val dataNetCode = runCatching { tm.dataNetworkType }.getOrDefault(0)
        val voiceNetCode = runCatching { tm.voiceNetworkType }.getOrDefault(0)
        val netType = formatNetworkType(dataNetCode, opName != "N/A")
        val voiceNetType = formatNetworkType(voiceNetCode, false)

        var dbm = Int.MIN_VALUE
        var rsrq = "N/A"
        var rssnr = "N/A"
        var rssi = "N/A"
        var cqi = "N/A"
        var asu = "N/A"
        var sigLevel = 0
        var taStr = "N/A"
        var distStr = "N/A"
        var cellId = "N/A"
        var eNodeB = "N/A"
        var sector = "N/A"
        var tacLac = "N/A"
        var pci = "N/A"
        var earfcn = "N/A"
        var bandInfo = "N/A"
        var bwMhz = "N/A"
        val neighbors = mutableListOf<String>()

        val expectedMcc = netOp.takeIf { it.length >= 5 }?.substring(0, 3)
        val expectedMnc = netOp.takeIf { it.length >= 5 }?.substring(3)

        runCatching {
            val cells = tm.allCellInfo.orEmpty()
            val registeredCells = cells.filter { it.isRegistered }
            val matched = registeredCells.firstOrNull { cell ->
                matchesMccMnc(cell, expectedMcc, expectedMnc)
            }
            val reg = matched ?: registeredCells.getOrNull(slotIdx) ?: if (slotIdx == 0) cells.firstOrNull() else null

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && reg is CellInfoNr -> {
                    val ss = reg.cellSignalStrength as? CellSignalStrengthNr
                    dbm = ss?.ssRsrp?.takeIf { it in -145..-30 } ?: ss?.dbm?.takeIf { it in -145..-30 } ?: Int.MIN_VALUE
                    rsrq = ss?.ssRsrq?.takeIf { it != Int.MAX_VALUE }?.let { "$it dB" } ?: "N/A"
                    rssnr = ss?.ssSinr?.takeIf { it != Int.MAX_VALUE }?.let { "$it dB" } ?: "N/A"
                    asu = ss?.asuLevel?.takeIf { it in 0..99 }?.toString() ?: "N/A"
                    sigLevel = ss?.level ?: 0
                    val id = reg.cellIdentity as? CellIdentityNr
                    val nci = id?.nci?.takeIf { it != Long.MAX_VALUE }
                    if (nci != null) {
                        cellId = nci.toString()
                        eNodeB = "gNB ${(nci ushr 14)}"
                        sector = (nci and 0x3FFFL).toString()
                    }
                    tacLac = id?.tac?.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    pci = id?.pci?.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    val nrArfcn = id?.nrarfcn?.takeIf { it != Int.MAX_VALUE }
                    if (nrArfcn != null) {
                        earfcn = nrArfcn.toString()
                        bandInfo = nrArfcnToBand(nrArfcn)
                    }
                }
                reg is CellInfoLte -> {
                    val ss = reg.cellSignalStrength
                    dbm = ss.dbm.takeIf { it in -145..-30 } ?: Int.MIN_VALUE
                    asu = ss.asuLevel.takeIf { it in 0..99 }?.toString() ?: "N/A"
                    sigLevel = ss.level
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        rsrq = ss.rsrq.takeIf { it != Int.MAX_VALUE }?.let { "$it dB" } ?: "N/A"
                        rssnr = ss.rssnr.takeIf { it != Int.MAX_VALUE }?.let { "$it dB" } ?: "N/A"
                        cqi = ss.cqi.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                        val ta = ss.timingAdvance.takeIf { it != Int.MAX_VALUE && it >= 0 }
                        if (ta != null) {
                            taStr = "$ta"
                            distStr = "~${ta * 78} m"
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rssi = ss.rssi.takeIf { it in -145..-30 }?.let { "$it dBm" } ?: "N/A"
                    }
                    val ci = reg.cellIdentity.ci.takeIf { it != Int.MAX_VALUE }
                    if (ci != null) {
                        cellId = ci.toString()
                        eNodeB = (ci ushr 8).toString()
                        sector = (ci and 0xFF).toString()
                    }
                    tacLac = reg.cellIdentity.tac.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    pci = reg.cellIdentity.pci.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    val earf = reg.cellIdentity.earfcn.takeIf { it != Int.MAX_VALUE }
                    if (earf != null) {
                        earfcn = earf.toString()
                        bandInfo = earfcnToLteBand(earf)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val bw = reg.cellIdentity.bandwidth.takeIf { it != Int.MAX_VALUE && it > 0 }
                        if (bw != null) {
                            bwMhz = if (bw >= 1000) "${bw / 1000} MHz" else "$bw kHz"
                        }
                    }
                }
                reg is CellInfoWcdma -> {
                    dbm = reg.cellSignalStrength.dbm.takeIf { it in -145..-30 } ?: Int.MIN_VALUE
                    asu = reg.cellSignalStrength.asuLevel.takeIf { it in 0..99 }?.toString() ?: "N/A"
                    sigLevel = reg.cellSignalStrength.level
                    cellId = reg.cellIdentity.cid.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    tacLac = reg.cellIdentity.lac.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    pci = reg.cellIdentity.psc.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    earfcn = reg.cellIdentity.uarfcn.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                }
                reg is CellInfoGsm -> {
                    dbm = reg.cellSignalStrength.dbm.takeIf { it in -145..-30 } ?: Int.MIN_VALUE
                    asu = reg.cellSignalStrength.asuLevel.takeIf { it in 0..99 }?.toString() ?: "N/A"
                    sigLevel = reg.cellSignalStrength.level
                    cellId = reg.cellIdentity.cid.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                    tacLac = reg.cellIdentity.lac.takeIf { it != Int.MAX_VALUE }?.toString() ?: "N/A"
                }
            }

            if (dbm == Int.MIN_VALUE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ssList = tm.signalStrength?.cellSignalStrengths.orEmpty()
                val fallback = ssList.firstOrNull()
                val fallbackDbm = fallback?.dbm
                if (fallbackDbm != null && fallbackDbm in -145..-30) {
                    dbm = fallbackDbm
                    sigLevel = fallback.level
                }
            }

            // Collect up to 6 neighbor cells for RF inspection
            cells.filter { !it.isRegistered }.take(6).forEach { nc ->
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && nc is CellInfoNr -> {
                        val id = nc.cellIdentity as? CellIdentityNr
                        val nPci = id?.pci?.takeIf { it != Int.MAX_VALUE } ?: return@forEach
                        val nDbm = nc.cellSignalStrength.dbm.takeIf { it in -145..-30 } ?: return@forEach
                        val nArf = id.nrarfcn.takeIf { it != Int.MAX_VALUE }?.toString() ?: "?"
                        neighbors.add("5G NR • PCI $nPci • ARFCN $nArf • $nDbm dBm")
                    }
                    nc is CellInfoLte -> {
                        val nPci = nc.cellIdentity.pci.takeIf { it != Int.MAX_VALUE } ?: return@forEach
                        val nDbm = nc.cellSignalStrength.dbm.takeIf { it in -145..-30 } ?: return@forEach
                        val nArf = nc.cellIdentity.earfcn.takeIf { it != Int.MAX_VALUE }
                        val band = nArf?.let { earfcnToLteBand(it).substringBefore(" ") } ?: "LTE"
                        neighbors.add("LTE $band • PCI $nPci • EARFCN ${nArf ?: "?"} • $nDbm dBm")
                    }
                    nc is CellInfoWcdma -> {
                        val nPsc = nc.cellIdentity.psc.takeIf { it != Int.MAX_VALUE } ?: return@forEach
                        val nDbm = nc.cellSignalStrength.dbm.takeIf { it in -145..-30 } ?: return@forEach
                        neighbors.add("3G • PSC $nPsc • $nDbm dBm")
                    }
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
            dataActivity = dataActivity,
            simState = simState,
            phoneType = phoneType,
            signalDbm = dbm,
            rsrqDb = rsrq,
            cellId = cellId,
            pci = pci,
            earfcn = earfcn,
            subscriptionId = subId,
            simSlotIndex = sub?.simSlotIndex ?: slotIdx,
            displayName = displayName,
            carrierId = carrierId,
            isEmbedded = isEmbedded,
            isDefaultData = subId > 0 && subId == defDataId,
            isDefaultVoice = subId > 0 && subId == defVoiceId,
            isDefaultSms = subId > 0 && subId == defSmsId,
            phoneNumber = phoneNumber,
            voiceNetworkType = voiceNetType,
            countryIso = countryIso,
            rssnrDb = rssnr,
            rssiDbm = rssi,
            cqi = cqi,
            asuLevel = asu,
            signalLevel = sigLevel,
            timingAdvance = taStr,
            estimatedDistance = distStr,
            tacLac = tacLac,
            eNodeBId = eNodeB,
            sectorId = sector,
            bandInfo = bandInfo,
            bandwidthMhz = bwMhz,
            neighborCells = neighbors
        )
    }

    private fun matchesMccMnc(cell: CellInfo, expectedMcc: String?, expectedMnc: String?): Boolean {
        if (expectedMcc == null || expectedMnc == null) return false
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr -> {
                val id = cell.cellIdentity as? CellIdentityNr
                id?.mccString == expectedMcc && id.mncString == expectedMnc
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cell is CellInfoLte ->
                cell.cellIdentity.mccString == expectedMcc && cell.cellIdentity.mncString == expectedMnc
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cell is CellInfoWcdma ->
                cell.cellIdentity.mccString == expectedMcc && cell.cellIdentity.mncString == expectedMnc
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cell is CellInfoGsm ->
                cell.cellIdentity.mccString == expectedMcc && cell.cellIdentity.mncString == expectedMnc
            else -> false
        }
    }

    private fun formatNetworkType(code: Int, fallbackMobile: Boolean): String = when (code) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
        TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA -> "3G HSPA+"
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
        TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
        TelephonyManager.NETWORK_TYPE_GPRS -> "2G GPRS"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "Wi-Fi Calling"
        TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT,
        TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G CDMA"
        else -> if (fallbackMobile) "Mobile" else "N/A"
    }

    private fun earfcnToLteBand(earfcn: Int): String = when (earfcn) {
        in 0..599 -> "B1 (2100 MHz)"
        in 600..1199 -> "B2 (1900 MHz)"
        in 1200..1949 -> "B3 (1800 MHz)"
        in 1950..2399 -> "B4 (1700/2100 MHz)"
        in 2400..2649 -> "B5 (850 MHz)"
        in 2750..3449 -> "B7 (2600 MHz)"
        in 3450..3799 -> "B8 (900 MHz)"
        in 5010..5179 -> "B12 (700 MHz)"
        in 5180..5279 -> "B13 (700 MHz)"
        in 6150..6449 -> "B20 (800 MHz)"
        in 9210..9659 -> "B28 (700 MHz APT)"
        in 37750..38249 -> "B38 (2600 MHz TDD)"
        in 38650..39649 -> "B40 (2300 MHz TDD)"
        in 39650..41589 -> "B41 (2500 MHz TDD)"
        in 66436..67335 -> "B66 (1700/2100 MHz)"
        else -> "EARFCN $earfcn"
    }

    private fun nrArfcnToBand(nrarfcn: Int): String = when (nrarfcn) {
        in 422000..434000 -> "n1 (2100 MHz)"
        in 361000..376000 -> "n3 (1800 MHz)"
        in 151600..160600 -> "n28 (700 MHz)"
        in 460000..480000 -> "n40 (2300 MHz)"
        in 499200..537999 -> "n41 (2500 MHz)"
        in 620000..653333 -> "n78 (3500 MHz)"
        in 653334..680000 -> "n77 (3700 MHz)"
        else -> "NR-ARFCN $nrarfcn"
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
                    val iface = lp.interfaceName ?: "net"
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
                            out.add("$proto ${parts[1]} -> ${parts[2]} (st=${parts[3]})")
                        }
                    }
                }
            }
        }
        return out
    }

    companion object {
        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }

        fun formatLease(seconds: Int): String {
            if (seconds <= 0) return "N/A"
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            return if (h > 0) "${h}h ${m}m" else "${m}m"
        }

        fun intToIp(ip: Int): String =
            "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"

        private fun prefixToMask(prefix: Int): String {
            if (prefix <= 0 || prefix > 32) return "N/A"
            val mask = -1 shl (32 - prefix)
            return "${(mask ushr 24) and 0xFF}.${(mask ushr 16) and 0xFF}.${(mask ushr 8) and 0xFF}.${mask and 0xFF}"
        }
    }
}
