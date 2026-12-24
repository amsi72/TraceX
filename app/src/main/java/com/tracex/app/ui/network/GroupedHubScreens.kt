package com.tracex.app.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.oui.OuiLookup
import com.tracex.app.engine.BonjourEngine
import com.tracex.app.engine.BonjourServiceItem
import com.tracex.app.engine.IpGeoInfo
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.UpnpDevice
import com.tracex.app.engine.UpnpEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

@Composable
fun DiscoveryHubScreen(onBack: () -> Unit, initialTab: Int = 0) {
    val context = LocalContext.current
    val upnpEngine = remember { UpnpEngine(context) }
    val bonjourEngine = remember { BonjourEngine(context) }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(initialTab) } // 0 = UPnP, 1 = Bonjour
    var upnpDevices by remember { mutableStateOf<List<UpnpDevice>>(emptyList()) }
    var upnpLoading by remember { mutableStateOf(false) }
    var bonjourServices by remember { mutableStateOf<List<BonjourServiceItem>>(emptyList()) }

    LaunchedEffect(tab) {
        if (tab == 1) {
            bonjourEngine.discoverServices().collect { bonjourServices = it }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_discovery_hub), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HubPillTabs(
                tabs = listOf(stringResource(R.string.tool_upnp), stringResource(R.string.tool_bonjour)),
                selected = tab,
                onSelect = { tab = it }
            )
            if (tab == 0) {
                Button(
                    onClick = { scope.launch { upnpLoading = true; upnpDevices = upnpEngine.discover(); upnpLoading = false } },
                    enabled = !upnpLoading,
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (upnpLoading) stringResource(R.string.upnp_scanning) else stringResource(R.string.upnp_discover))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(upnpDevices) { d ->
                        SectionCard(d.friendlyName.ifBlank { d.ip }) {
                            DetailRow("IP", d.ip)
                            if (d.manufacturer.isNotBlank()) DetailRow(stringResource(R.string.wifi_vendor), d.manufacturer)
                            if (d.modelName.isNotBlank()) DetailRow("Model", d.modelName)
                            DetailRow("Server", d.server)
                            DetailRow("Location", d.location)
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bonjourServices) { s ->
                        SectionCard(s.name) {
                            DetailRow("Type", s.type)
                            DetailRow("Host", s.host)
                            DetailRow("Port", s.port.toString())
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IpToolsHubScreen(onBack: () -> Unit, initialTab: Int = 0) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab) } // 0 = IP Lookup, 1 = MAC Lookup, 2 = Converter, 3 = CIDR

    var ipQuery by remember { mutableStateOf(TargetHostHolder.consume("8.8.8.8")) }
    var geoResult by remember { mutableStateOf<IpGeoInfo?>(null) }

    var macQuery by remember { mutableStateOf("DC:A6:32:11:22:33") }
    var macVendor by remember { mutableStateOf("") }

    var convInput by remember { mutableStateOf("google.com") }
    var convOutput by remember { mutableStateOf("") }

    var cidrInput by remember { mutableStateOf("192.168.1.0/24") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ip_hub), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HubPillTabs(
                tabs = listOf(
                    stringResource(R.string.tool_ip_lookup),
                    stringResource(R.string.tool_mac_lookup),
                    stringResource(R.string.ip_tab_converter),
                    "CIDR"
                ),
                selected = tab,
                onSelect = { tab = it }
            )

            when (tab) {
                0 -> {
                    OutlinedTextField(
                        value = ipQuery,
                        onValueChange = { ipQuery = it },
                        label = { Text(stringResource(R.string.ip_or_host)) },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { scope.launch { geoResult = ToolsEngine.lookupIpGeo(ipQuery) } },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.lookup)) }
                    geoResult?.let { r ->
                        SectionCard(r.query) {
                            DetailRow("ISP", r.isp)
                            DetailRow("ASN", r.asn)
                            DetailRow(stringResource(R.string.geo_city), r.city)
                            DetailRow(stringResource(R.string.geo_region), r.region)
                            DetailRow(stringResource(R.string.geo_country), r.country)
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = macQuery,
                        onValueChange = { macQuery = it },
                        label = { Text("MAC / OUI") },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { macVendor = OuiLookup.lookup(macQuery) },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.lookup)) }
                    if (macVendor.isNotBlank()) {
                        SectionCard(macQuery.uppercase()) {
                            DetailRow(stringResource(R.string.wifi_vendor), macVendor)
                        }
                    }
                }
                2 -> {
                    OutlinedTextField(
                        value = convInput,
                        onValueChange = { convInput = it },
                        label = { Text(stringResource(R.string.host_or_ip)) },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                convOutput = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val addrs = InetAddress.getAllByName(convInput.trim())
                                        addrs.joinToString("\n") { "${it.hostAddress}  (${it.canonicalHostName})" }
                                    }.getOrElse { it.localizedMessage ?: "Erro" }
                                }
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.convert)) }
                    if (convOutput.isNotBlank()) {
                        SectionCard(stringResource(R.string.result_section)) {
                            Text(convOutput, fontSize = 13.sp)
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = cidrInput,
                        onValueChange = { cidrInput = it },
                        label = { Text("CIDR (ex: 192.168.1.0/24)") },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val calc = remember(cidrInput) { computeCidrSummary(cidrInput) }
                    SectionCard(stringResource(R.string.result_section)) {
                        calc.forEach { (k, v) -> DetailRow(k, v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubPillTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { idx, lbl ->
            val sel = idx == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun computeCidrSummary(cidr: String): List<Pair<String, String>> {
    val parts = cidr.trim().split("/")
    val octets = parts.getOrNull(0)?.split(".")?.mapNotNull { it.toIntOrNull()?.coerceIn(0, 255) }
    val prefix = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 32) ?: 24
    if (octets == null || octets.size != 4) return listOf("Status" to "CIDR inválido")
    val ip = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
    val mask = if (prefix == 0) 0 else -0x1 shl (32 - prefix)
    val network = ip and mask
    val broadcast = network or mask.inv()
    val wildcard = mask.inv()
    val hosts = if (prefix >= 31) 0L else ((1L shl (32 - prefix)) - 2L)
    fun fmt(v: Int) = "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"
    return listOf(
        "CIDR" to "${fmt(network)}/$prefix",
        "Netmask" to fmt(mask),
        "Wildcard" to fmt(wildcard),
        "Network" to fmt(network),
        "Broadcast" to fmt(broadcast),
        "Range" to if (prefix < 31) "${fmt(network + 1)} – ${fmt(broadcast - 1)}" else fmt(network),
        "Hosts" to hosts.toString()
    )
}
