package com.tracex.app.ui.network

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.oui.OuiLookup
import com.tracex.app.engine.BluetoothDeviceItem
import com.tracex.app.engine.BluetoothScannerEngine
import com.tracex.app.engine.BonjourEngine
import com.tracex.app.engine.BonjourServiceItem
import com.tracex.app.engine.IpGeoInfo
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.UpnpDevice
import com.tracex.app.engine.UpnpEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.SegmentedSignalBar
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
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
    val btEngine = remember { BluetoothScannerEngine(context) }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) } // 0 = UPnP, 1 = Bonjour, 2 = Bluetooth/BLE
    var upnpDevices by remember { mutableStateOf<List<UpnpDevice>>(emptyList()) }
    var upnpLoading by remember { mutableStateOf(false) }
    var upnpHasRun by remember { mutableStateOf(false) }
    var bonjourServices by remember { mutableStateOf<List<BonjourServiceItem>>(emptyList()) }
    var btDevices by remember { mutableStateOf<List<BluetoothDeviceItem>>(emptyList()) }
    var btScanTrigger by remember { mutableIntStateOf(0) }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { btScanTrigger++ }

    LaunchedEffect(tab) {
        if (tab == 1) {
            bonjourEngine.discoverServices().collect { bonjourServices = it }
        }
    }

    LaunchedEffect(tab, btScanTrigger) {
        if (tab == 2 && btEngine.hasScanPermissions() && btEngine.isBluetoothEnabled()) {
            btEngine.scanDevices().collect { btDevices = it }
        }
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_discovery_hub),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_upnp_title,
                        bodyRes = R.string.v145_help_upnp_body
                    )
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_bonjour_title,
                        bodyRes = R.string.v145_help_bonjour_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HubPillTabs(
                tabs = listOf(
                    stringResource(R.string.tool_upnp),
                    stringResource(R.string.tool_bonjour),
                    stringResource(R.string.tool_bluetooth_ble)
                ),
                selected = tab,
                onSelect = { tab = it }
            )
            when (tab) {
                0 -> {
                    var selectedUpnp by remember { mutableStateOf<UpnpDevice?>(null) }
                    selectedUpnp?.let { u ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { selectedUpnp = null },
                            containerColor = MaterialTheme.colorScheme.surface,
                            title = {
                                Text(u.friendlyName.ifBlank { u.ip }, fontWeight = FontWeight.Bold)
                            },
                            text = {
                                Column(
                                    modifier = Modifier.then(Modifier.verticalScroll(rememberScrollState())),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    DetailRow(stringResource(R.string.nt2_upnp_friendly), u.friendlyName.ifBlank { "—" })
                                    DetailRow("IP", u.ip)
                                    if (u.udn.isNotBlank()) DetailRow("UDN", u.udn)
                                    if (u.services.isNotEmpty()) DetailRow(stringResource(R.string.nt2_upnp_services), u.services.joinToString("\n"))
                                    if (u.manufacturer.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_manufacturer), u.manufacturer)
                                    if (u.manufacturerUrl.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_manufacturer_url), u.manufacturerUrl)
                                    if (u.modelName.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_model_name), u.modelName)
                                    if (u.modelUrl.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_model_url), u.modelUrl)
                                    if (u.modelDescription.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_model_desc), u.modelDescription)
                                    if (u.modelNumber.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_model_num), u.modelNumber)
                                    if (u.serialNumber.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_serial), u.serialNumber)
                                    if (u.presentationUrl.isNotBlank()) DetailRow(stringResource(R.string.nt2_upnp_presentation), u.presentationUrl)
                                    DetailRow(stringResource(R.string.nt2_upnp_location), u.location)
                                }
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = { selectedUpnp = null }) {
                                    Text(stringResource(R.string.close))
                                }
                            },
                            dismissButton = {
                                if (u.presentationUrl.startsWith("http")) {
                                    androidx.compose.material3.TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u.presentationUrl))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }) {
                                        Text(stringResource(R.string.open_external_browser))
                                    }
                                }
                            }
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                upnpLoading = true
                                upnpHasRun = true
                                upnpDevices = upnpEngine.discover()
                                upnpLoading = false
                            }
                        },
                        enabled = !upnpLoading,
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (upnpLoading) stringResource(R.string.upnp_scanning) else stringResource(R.string.upnp_discover))
                    }
                    if (upnpLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!upnpLoading && upnpHasRun && upnpDevices.isEmpty()) {
                            item {
                                SectionCard(stringResource(R.string.tool_upnp)) {
                                    Text(stringResource(R.string.discovery_none_found), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        items(upnpDevices) { d ->
                            val isMedia = d.friendlyName.contains("tv", true) ||
                                d.modelName.contains("tv", true) ||
                                d.modelName.contains("stick", true) ||
                                d.deviceType.contains("Media", true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { selectedUpnp = d }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = if (isMedia) LanDeviceIconHelper.iconForKey("tv") else LanDeviceIconHelper.iconForKey("router"),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.friendlyName.ifBlank { d.ip }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    if (d.manufacturer.isNotBlank()) {
                                        Text(d.manufacturer, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(d.ip, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (bonjourServices.isEmpty()) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.bonjour_listening), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bonjourServices, key = { "${it.name}|${it.type}" }) { s ->
                            SectionCard(s.name) {
                                DetailRow("Type", s.type)
                                DetailRow("Host", s.host)
                                DetailRow("Port", s.port.toString())
                            }
                        }
                    }
                }
                else -> {
                    val hasBtPerm = remember(btScanTrigger) { btEngine.hasScanPermissions() }
                    val btOn = remember(btScanTrigger) { btEngine.isBluetoothEnabled() }
                    if (!hasBtPerm) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermLauncher.launch(
                                        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                                    )
                                } else {
                                    btPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.perm_allow)) }
                    } else if (!btOn) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            colors = traceXOutlinedButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.bt_enable_prompt)) }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.bt_scanning_count, btDevices.size), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            OutlinedButton(
                                onClick = { btScanTrigger++ },
                                colors = traceXOutlinedButtonColors()
                            ) { Text(stringResource(R.string.refresh), fontSize = 11.sp) }
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(btDevices, key = { it.address }) { dev ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = dev.name + if (dev.isBonded) " ★" else "",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "${dev.rssi} dBm",
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (dev.rssi >= -65) StatusGreen else StatusAmber
                                        )
                                    }
                                    Text(
                                        text = "MAC: ${dev.address}  •  ${dev.typeLabel}  •  ~%.1f m".format(dev.distanceMeters),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(dev.vendor, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    SegmentedSignalBar(dbm = dev.rssi, modifier = Modifier.fillMaxWidth())
                                }
                            }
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
    var geoLoading by remember { mutableStateOf(false) }

    var macQuery by remember { mutableStateOf("DC:A6:32:11:22:33") }
    var macVendor by remember { mutableStateOf("") }

    var convInput by remember { mutableStateOf("google.com") }
    var convOutput by remember { mutableStateOf("") }
    var convLoading by remember { mutableStateOf(false) }

    var cidrInput by remember { mutableStateOf("192.168.1.0/24") }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_ip_hub),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_wol_title,
                        bodyRes = R.string.v145_help_wol_body
                    )
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_cidr_help_title,
                        bodyRes = R.string.v145_cidr_help_body
                    )
                }
            )
        }
    ) { padding ->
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
                        onValueChange = { ipQuery = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.ip_or_host)) },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                geoLoading = true
                                geoResult = ToolsEngine.lookupIpGeo(ipQuery)
                                geoLoading = false
                            }
                        },
                        enabled = !geoLoading,
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.lookup)) }
                    if (geoLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                        onValueChange = { macQuery = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text("MAC / OUI") },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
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
                        onValueChange = { convInput = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.host_or_ip)) },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                convLoading = true
                                convOutput = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val addrs = InetAddress.getAllByName(convInput.trim())
                                        addrs.joinToString("\n") { "${it.hostAddress}  (${it.canonicalHostName})" }
                                    }.getOrElse { it.localizedMessage ?: "Erro" }
                                }
                                convLoading = false
                            }
                        },
                        enabled = !convLoading,
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.convert)) }
                    if (convLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (convOutput.isNotBlank()) {
                        SectionCard(stringResource(R.string.result_section)) {
                            Text(convOutput, fontSize = 13.sp)
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = cidrInput,
                        onValueChange = { cidrInput = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text("CIDR (ex: 192.168.1.0/24)") },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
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
