package com.tracex.app.ui.network

import android.content.Intent
import android.net.TrafficStats
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.InterfaceSnapshot
import com.tracex.app.engine.IpGeoInfo
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.SparklineChart
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun NetworkDetailsScreen(
    onBack: () -> Unit,
    onOpenRouter: (String) -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val engine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    var geoInfo by remember { mutableStateOf<IpGeoInfo?>(null) }
    var extV4 by remember { mutableStateOf("N/A") }
    var extV6 by remember { mutableStateOf("N/A") }
    // 0 = Overview, 1 = Network Detail, 2 = Internet Detail, 3 = Wi-Fi Detail, 4 = Cell Detail
    var subPage by remember { mutableIntStateOf(0) }

    var dlBps by remember { mutableDoubleStateOf(0.0) }
    var ulBps by remember { mutableDoubleStateOf(0.0) }
    val dlSpark = remember { mutableStateListOf<Float>().apply { repeat(28) { add(0.04f) } } }
    val ulSpark = remember { mutableStateListOf<Float>().apply { repeat(28) { add(0.02f) } } }

    fun reload(fetchExt: Boolean) {
        scope.launch {
            val d = engine.collectDetails(includeExternalIp = fetchExt)
            details = d
            if (fetchExt) {
                extV4 = d.externalIpv4
                extV6 = d.externalIpv6
                val ip = d.externalIpv4.takeIf { it != "N/A" && it.isNotBlank() }
                if (ip != null) {
                    geoInfo = ToolsEngine.lookupIpGeo(ip)
                }
            }
        }
    }

    LaunchedEffect(Unit) { reload(true) }

    LaunchedEffect(Unit) {
        var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        while (isActive) {
            delay(1000L)
            val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            dlBps = (rx - prevRx).coerceAtLeast(0L).toDouble()
            ulBps = (tx - prevTx).coerceAtLeast(0L).toDouble()
            prevRx = rx
            prevTx = tx
            if (dlSpark.size >= 28) dlSpark.removeAt(0)
            if (ulSpark.size >= 28) ulSpark.removeAt(0)
            dlSpark.add((dlBps / 500_000.0).toFloat().coerceIn(0.03f, 0.96f))
            ulSpark.add((ulBps / 250_000.0).toFloat().coerceIn(0.02f, 0.96f))
        }
    }

    val backAction: () -> Unit = {
        if (subPage != 0) subPage = 0 else onBack()
    }

    val titleRes = when (subPage) {
        1 -> R.string.nt2_net_network
        2 -> R.string.nt2_net_internet
        3 -> R.string.nt2_net_wifi
        4 -> R.string.nt2_net_cell
        else -> R.string.tool_network_details
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(titleRes),
                onBack = backAction,
                actions = {
                    IconButton(onClick = { reload(true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        val d = details
        when (subPage) {
            1 -> {
                // Network Configuration Detail matching screenshot 180704-0l3zsz.jpg
                val snap = d?.wifiInterface?.takeIf { it.isActive } ?: d?.cellInterface
                val gw = snap?.gateway ?: "N/A"
                val dns1 = snap?.dnsServers?.getOrNull(0) ?: "N/A"
                val dns2 = snap?.dnsServers?.getOrNull(1) ?: "N/A"
                val cidrInfo = remember(snap?.ipv4, snap?.subnetMask) {
                    val ip = snap?.ipv4?.takeIf { it != "N/A" } ?: ""
                    val prefix = maskToPrefix(snap?.subnetMask ?: "255.255.255.0")
                    if (ip.isNotBlank()) ToolsEngine.calculateSubnet("$ip/$prefix") else emptyMap()
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        ModelHeaderCard(
                            icon = Icons.Default.Router,
                            iconColor = Color(0xFF26A69A),
                            iconLabel = stringResource(R.string.nt2_net_network),
                            line1Label = stringResource(R.string.nt2_net_conn_type),
                            line1Value = "${d?.activeTransport ?: "--"}${if (!d?.wifiSsid.isNullOrBlank() && d?.wifiSsid != "N/A") ", ${d?.wifiSsid}" else ""}",
                            line2Label = "Gateway",
                            line2Value = gw,
                            menuTarget = gw,
                            onNavigate = onNavigate
                        )
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_dhcp_server), d?.dhcpServer ?: "N/A")
                    }
                    item {
                        KeyValueRowCard("DNS 1", dns1, menuTarget = dns1, onNavigate = onNavigate)
                    }
                    item {
                        KeyValueRowCard("DNS 2", dns2, menuTarget = dns2, onNavigate = onNavigate)
                    }
                    item {
                        KeyValueRowCard(
                            stringResource(R.string.nt2_net_lease),
                            d?.let { NetworkInfoEngine.formatLease(it.dhcpLeaseSeconds) } ?: "N/A"
                        )
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_cidr), cidrInfo["CIDR"] ?: "N/A")
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_address), cidrInfo["Rede"] ?: "N/A")
                    }
                    item {
                        val first = cidrInfo["Primeiro Host"].orEmpty()
                        val last = cidrInfo["Último Host"].orEmpty()
                        KeyValueRowCard(
                            stringResource(R.string.nt2_net_range),
                            if (first.isNotBlank() && last.isNotBlank()) "$first - $last" else "N/A"
                        )
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_size), cidrInfo["Total de Hosts Úteis"] ?: "N/A")
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_netmask), cidrInfo["Máscara"] ?: snap?.subnetMask ?: "N/A")
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_wildcard), cidrInfo["Curinga (Wildcard)"] ?: "N/A")
                    }
                    item {
                        KeyValueRowCard(stringResource(R.string.nt2_net_broadcast), cidrInfo["Broadcast"] ?: "N/A")
                    }
                    if (gw != "N/A") {
                        item {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onOpenRouter(gw) },
                                colors = traceXPrimaryButtonColors(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.net_open_router, gw))
                            }
                        }
                    }
                }
            }

            2 -> {
                // Internet Detail matching screenshot 180704-ddhwo6.jpg with 3-dot tools menu
                val g = geoInfo
                val flag = g?.countryCode?.let { ToolsEngine.countryCodeToFlag(it) }.orEmpty()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        ModelHeaderCard(
                            icon = Icons.Default.Public,
                            iconColor = Color(0xFFFF7043),
                            iconLabel = stringResource(R.string.nt2_net_internet),
                            line1Label = stringResource(R.string.nt2_net_isp),
                            line1Value = g?.isp ?: "--",
                            line2Label = stringResource(R.string.nt2_net_external_ip),
                            line2Value = extV4,
                            menuTarget = extV4,
                            onNavigate = onNavigate
                        )
                    }
                    item { KeyValueRowCard(stringResource(R.string.nt2_net_as), g?.asn ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.nt2_net_org), g?.org?.ifBlank { g.isp } ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.geo_city), g?.city ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.geo_region), g?.region ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.geo_country), "${g?.country ?: "N/A"} $flag".trim()) }
                    item { KeyValueRowCard(stringResource(R.string.nt2_net_postal), g?.postal?.ifBlank { "N/A" } ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.nt2_net_currency), g?.currency?.ifBlank { "N/A" } ?: "N/A") }
                    item { KeyValueRowCard(stringResource(R.string.nt2_net_continent), g?.continent?.ifBlank { "N/A" } ?: "N/A") }
                    item { KeyValueRowCard("IPv6", extV6) }
                }
            }

            3 -> {
                // Full Wi-Fi detail
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (d != null) {
                        item {
                            InterfaceCard(
                                title = "WI-FI",
                                snap = d.wifiInterface,
                                onOpenSettings = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            ) {
                                DetailRow("Enabled", if (d.wifiEnabled) "Yes" else "No")
                                DetailRow("Connection State", d.wifiConnectionState)
                                DetailRow(stringResource(R.string.wifi_dhcp_lease), NetworkInfoEngine.formatLease(d.dhcpLeaseSeconds))
                                DetailRow("SSID", d.wifiSsid)
                                DetailRow("BSSID", d.wifiBssid)
                                DetailRow(stringResource(R.string.wifi_vendor), d.wifiVendor)
                                DetailRow(stringResource(R.string.net_channel_freq), "${d.wifiChannel} (${d.wifiFreqMhz} MHz)")
                                DetailRow(stringResource(R.string.wifi_standard), d.wifiStandard)
                                DetailRow(stringResource(R.string.wifi_speed_down_up), "${d.wifiLinkDownMbps} / ${d.wifiLinkUpMbps} Mbps")
                                DetailRow(stringResource(R.string.wifi_max_speed), "${d.wifiMaxDownMbps} / ${d.wifiMaxUpMbps} Mbps")
                                DetailRow(stringResource(R.string.net_signal), "${d.wifiRssi} dBm")
                                DetailRow(stringResource(R.string.net_dhcp_server), d.dhcpServer)
                                if (d.wifiInterface.gateway != "N/A") {
                                    Spacer(Modifier.height(6.dp))
                                    Button(
                                        onClick = { onOpenRouter(d.wifiInterface.gateway) },
                                        colors = traceXPrimaryButtonColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.net_open_router, d.wifiInterface.gateway))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                // Full Cell Dual-SIM detail
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (d != null) {
                        item {
                            InterfaceCard(
                                title = stringResource(R.string.net_mobile_data),
                                snap = d.cellInterface,
                                onOpenSettings = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            ) {
                                d.cellularSims.forEach { sim ->
                                    Spacer(Modifier.height(6.dp))
                                    Text(sim.slotLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                                    DetailRow("Data State", sim.dataState)
                                    DetailRow("Data Activity", sim.dataActivity)
                                    DetailRow("Roaming", if (sim.isRoaming) "Yes" else "No")
                                    DetailRow("SIM State", sim.simState)
                                    DetailRow("SIM Operator", sim.simOperatorName)
                                    DetailRow("SIM MCC/MNC", sim.simMccMnc)
                                    DetailRow("Operator", sim.operatorName)
                                    DetailRow("Net MCC/MNC", sim.netMccMnc)
                                    DetailRow("Network Type", sim.networkType)
                                    DetailRow("Phone Type", sim.phoneType)
                                    DetailRow("Signal / RSRQ", "${sim.signalDbm} dBm • ${sim.rsrqDb}")
                                    DetailRow("CID / PCI / EARFCN", "${sim.cellId} • ${sim.pci} • ${sim.earfcn}")
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Overview cards matching screenshot 180704-2j5d9v.jpg
                val primarySim = d?.cellularSims?.firstOrNull()
                val cellSignalLabel = signalQualityLabel(primarySim?.signalDbm ?: -120)
                val wifiSignalLabel = signalQualityLabel(d?.wifiRssi ?: -120)
                val localIp = d?.wifiInterface?.ipv4?.takeIf { it != "N/A" } ?: d?.cellInterface?.ipv4 ?: "N/A"
                val gw = d?.wifiInterface?.gateway?.takeIf { it != "N/A" } ?: d?.cellInterface?.gateway ?: "N/A"

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OverviewBigCard(
                            icon = Icons.Default.Smartphone,
                            iconColor = StatusAmber,
                            iconLabel = stringResource(R.string.nt2_net_phone),
                            line1Label = stringResource(R.string.nt2_net_hostname),
                            line1Value = android.os.Build.MODEL,
                            line2Label = stringResource(R.string.nt2_net_internal_ip),
                            line2Value = localIp,
                            onClick = { subPage = 1 }
                        )
                    }
                    item {
                        OverviewBigCard(
                            icon = Icons.Default.CellTower,
                            iconColor = Color(0xFF29B6F6),
                            iconLabel = stringResource(R.string.nt2_net_cell),
                            line1Label = stringResource(R.string.nt2_net_operator_status),
                            line1Value = "${primarySim?.operatorName?.ifBlank { primarySim.simOperatorName } ?: "—"}, ${primarySim?.dataState ?: "—"}",
                            line2Label = stringResource(R.string.nt2_net_signal_strength),
                            line2Value = cellSignalLabel,
                            onClick = { subPage = 4 }
                        )
                    }
                    item {
                        OverviewBigCard(
                            icon = Icons.Default.Wifi,
                            iconColor = Color(0xFFAB47BC),
                            iconLabel = stringResource(R.string.nt2_net_wifi),
                            line1Label = stringResource(R.string.nt2_net_ssid_status),
                            line1Value = "${d?.wifiSsid ?: "—"}, ${d?.wifiConnectionState ?: "—"}",
                            line2Label = stringResource(R.string.nt2_net_signal_strength),
                            line2Value = wifiSignalLabel,
                            onClick = { subPage = 3 }
                        )
                    }
                    item {
                        OverviewBigCard(
                            icon = Icons.Default.Router,
                            iconColor = Color(0xFF26A69A),
                            iconLabel = stringResource(R.string.nt2_net_network),
                            line1Label = stringResource(R.string.nt2_net_conn_type),
                            line1Value = d?.activeTransport ?: "--",
                            line2Label = "Gateway",
                            line2Value = gw,
                            onClick = { subPage = 1 }
                        )
                    }
                    item {
                        OverviewBigCard(
                            icon = Icons.Default.Public,
                            iconColor = Color(0xFFFF7043),
                            iconLabel = stringResource(R.string.nt2_net_internet),
                            line1Label = stringResource(R.string.nt2_net_isp),
                            line1Value = geoInfo?.isp ?: "--",
                            line2Label = stringResource(R.string.nt2_net_external_ip),
                            line2Value = extV4,
                            onClick = { subPage = 2 }
                        )
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                .clickable { onNavigate("net_stats") }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.nt2_net_stats),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp)
                                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                    .padding(4.dp)
                            ) {
                                SparklineChart(
                                    points = dlSpark.toList(),
                                    lineColor = Color(0xFF29B6F6),
                                    modifier = Modifier.fillMaxSize()
                                )
                                SparklineChart(
                                    points = ulSpark.toList(),
                                    lineColor = Color(0xFFFF7043),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "↓ Download: ${formatRate(dlBps)}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF29B6F6),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "↑ Upload: ${formatRate(ulBps)}",
                                    fontSize = 12.sp,
                                    color = Color(0xFFFF7043),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewBigCard(
    icon: ImageVector,
    iconColor: Color,
    iconLabel: String,
    line1Label: String,
    line1Value: String,
    line2Label: String,
    line2Value: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(66.dp)) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(38.dp))
                Spacer(Modifier.height(4.dp))
                Text(iconLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(line1Label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(line1Value, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(line2Label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(line2Value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Text(
            text = stringResource(R.string.nt2_net_view_details),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ModelHeaderCard(
    icon: ImageVector,
    iconColor: Color,
    iconLabel: String,
    line1Label: String,
    line1Value: String,
    line2Label: String,
    line2Value: String,
    menuTarget: String,
    onNavigate: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(66.dp)) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(38.dp))
            Spacer(Modifier.height(4.dp))
            Text(iconLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(line1Label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(line1Value, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(line2Label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(line2Value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
        }
        if (menuTarget.isNotBlank() && menuTarget != "N/A") {
            ToolsOverflowMenu(target = menuTarget, onNavigate = onNavigate)
        }
    }
}

@Composable
private fun KeyValueRowCard(
    label: String,
    value: String,
    menuTarget: String? = null,
    onNavigate: (String) -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
        }
        if (!menuTarget.isNullOrBlank() && menuTarget != "N/A") {
            ToolsOverflowMenu(target = menuTarget, onNavigate = onNavigate)
        }
    }
}

@Composable
private fun ToolsOverflowMenu(target: String, onNavigate: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val items = listOf(
        "Ping" to "ping",
        "Visual Ping" to "visual_ping",
        "Whois" to "whois",
        "Traceroute" to "traceroute",
        "Ports Scanner" to "port_scan",
        "DNS Lookup" to "dns_tools",
        "IP Lookup" to "ip_lookup",
        "IP & Host Converter" to "host_converter"
    )
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { (label, route) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        TargetHostHolder.set(target)
                        onNavigate(route)
                    }
                )
            }
        }
    }
}

@Composable
private fun signalQualityLabel(dbm: Int): String = when {
    dbm >= -55 -> stringResource(R.string.nt2_sig_excellent)
    dbm >= -70 -> stringResource(R.string.nt2_sig_good)
    dbm >= -85 -> stringResource(R.string.nt2_sig_fair)
    else -> stringResource(R.string.nt2_sig_weak)
}

private fun formatRate(bps: Double): String = when {
    bps >= 1_000_000.0 -> "%.1f MB/s".format(bps / 1_000_000.0)
    bps >= 1_000.0 -> "%.1f KB/s".format(bps / 1_000.0)
    else -> "%.0f B/s".format(bps)
}

private fun maskToPrefix(mask: String): Int {
    val parts = mask.split(".").mapNotNull { it.toIntOrNull() }
    if (parts.size != 4) return 24
    return parts.sumOf { Integer.bitCount(it and 0xFF) }.coerceIn(8, 30)
}

@Composable
private fun InterfaceCard(
    title: String,
    snap: InterfaceSnapshot,
    onOpenSettings: () -> Unit,
    extra: @Composable () -> Unit = {}
) {
    SectionCard(title = title, headerAction = {
        OutlinedButton(onClick = onOpenSettings, colors = traceXOutlinedButtonColors()) {
            Text(stringResource(R.string.menu_settings), fontSize = 11.sp)
        }
    }) {
        DetailRow("Status", if (snap.isActive) stringResource(R.string.connected) else stringResource(R.string.disconnected))
        DetailRow("IPv4", snap.ipv4)
        DetailRow("Subnet Mask", snap.subnetMask)
        DetailRow("Default Gateway IP", snap.gateway)
        DetailRow("DNS Server IP", if (snap.dnsServers.isEmpty()) "N/A" else snap.dnsServers.joinToString(", "))
        DetailRow("IPv6", snap.ipv6)
        DetailRow("Gateway IPv6", snap.ipv6Gateway)
        DetailRow("DNS IPv6", if (snap.dnsServersV6.isEmpty()) "N/A" else snap.dnsServersV6.joinToString(", "))
        DetailRow("HTTP Proxy", snap.httpProxy)
        extra()
    }
}

@Composable
fun SectionCard(
    title: String,
    headerAction: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            headerAction()
        }
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
