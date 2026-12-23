package com.tracex.app.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

@Composable
fun UpnpScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { UpnpEngine(context) }
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<UpnpDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_upnp), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { scope.launch { loading = true; devices = engine.discover(); loading = false } },
                enabled = !loading,
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (loading) stringResource(R.string.upnp_scanning) else stringResource(R.string.upnp_discover))
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(devices) { d ->
                    SectionCard(d.friendlyName.ifBlank { d.ip }) {
                        DetailRow("IP", d.ip)
                        if (d.manufacturer.isNotBlank()) DetailRow(stringResource(R.string.wifi_vendor), d.manufacturer)
                        if (d.modelName.isNotBlank()) DetailRow("Model", d.modelName)
                        DetailRow("Server", d.server)
                        DetailRow("Location", d.location)
                    }
                }
            }
        }
    }
}

@Composable
fun BonjourScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { BonjourEngine(context) }
    var services by remember { mutableStateOf<List<BonjourServiceItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        engine.discoverServices().collect { services = it }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_bonjour), onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(services) { s ->
                SectionCard(s.name) {
                    DetailRow(stringResource(R.string.bonjour_service), s.type)
                    DetailRow(stringResource(R.string.bonjour_address), "${s.host}:${s.port}")
                }
            }
        }
    }
}

@Composable
fun IpLookupScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf("1.1.1.1") }
    var info by remember { mutableStateOf<IpGeoInfo?>(null) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ip_lookup), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = target,
                onValueChange = { target = it },
                label = { Text(stringResource(R.string.ip_or_domain)) },
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { scope.launch { info = ToolsEngine.lookupIpGeo(target) } },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.ip_lookup_action))
            }
            info?.let { g ->
                SectionCard(g.query) {
                    DetailRow(stringResource(R.string.geo_country), g.country)
                    DetailRow(stringResource(R.string.geo_region), g.region)
                    DetailRow(stringResource(R.string.geo_city), g.city)
                    DetailRow("ISP", g.isp)
                    DetailRow("ASN", g.asn)
                    DetailRow(stringResource(R.string.geo_coords), "${g.lat ?: "--"}, ${g.lon ?: "--"}")
                }
            }
        }
    }
}

@Composable
fun MacLookupScreen(onBack: () -> Unit) {
    var mac by remember { mutableStateOf("68:7F:F0:21:6F:B4") }
    val vendor = OuiLookup.lookup(mac)

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_mac_lookup), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = mac,
                onValueChange = { mac = it },
                label = { Text(stringResource(R.string.mac_address)) },
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            SectionCard(stringResource(R.string.mac_vendor_offline)) {
                Text(vendor, fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun HostIpConverterScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("google.com") }
    var result by remember { mutableStateOf("") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_host_converter), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.host_or_ip)) },
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    scope.launch {
                        result = withContext(Dispatchers.IO) {
                            runCatching {
                                val addrs = InetAddress.getAllByName(input.trim())
                                addrs.joinToString("\n") { "${it.canonicalHostName} -> ${it.hostAddress}" }
                            }.getOrElse { "Error: ${it.message}" }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.convert_action)) }
            if (result.isNotBlank()) {
                SectionCard(stringResource(R.string.result_section)) { Text(result, fontSize = 13.sp) }
            }
        }
    }
}
