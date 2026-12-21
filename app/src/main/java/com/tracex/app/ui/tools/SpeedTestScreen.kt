package com.tracex.app.ui.tools

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.db.SpeedRecordDao
import com.tracex.app.data.db.SpeedRecordEntity
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.RouterTestResult
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.engine.SpeedTestProgress
import com.tracex.app.ui.components.SpeedGauge
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import kotlinx.coroutines.launch

@Composable
fun SpeedTestScreen(
    speedRecordDao: SpeedRecordDao,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history by speedRecordDao.observeAll().collectAsState(initial = emptyList())

    var tab by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }

    var selectedProvider by remember { mutableStateOf(SpeedTestEngine.providers.first()) }
    var providerMenuOpen by remember { mutableStateOf(false) }

    val countries = remember { SpeedTestEngine.servers.map { it.country }.distinct() }
    var selectedCountry by remember { mutableStateOf("Brasil") }
    val statesInCountry = remember(selectedCountry) {
        SpeedTestEngine.servers.filter { it.country == selectedCountry }.map { it.state }.distinct()
    }
    var selectedState by remember { mutableStateOf("DF") }
    var selectedServer by remember { mutableStateOf(SpeedTestEngine.servers.first()) }

    var gatewayIp by remember { mutableStateOf("--") }
    var linkSpeedMbps by remember { mutableStateOf<Int?>(null) }
    var frequencyMhz by remember { mutableStateOf<Int?>(null) }
    var rssiDbm by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val info = NetworkInfoEngine.loadDetails(context)
        gatewayIp = info.gateway
        linkSpeedMbps = info.linkSpeedMbps
        frequencyMhz = info.frequencyMhz
        rssiDbm = info.rssiDbm
    }

    LaunchedEffect(selectedCountry, selectedState) {
        val match = SpeedTestEngine.servers.firstOrNull { it.country == selectedCountry && it.state == selectedState }
            ?: SpeedTestEngine.servers.firstOrNull { it.country == selectedCountry }
            ?: SpeedTestEngine.servers.first()
        selectedServer = match
        if (match.state != selectedState) selectedState = match.state
    }

    var state by remember { mutableStateOf(SpeedTestProgress("Pronto", selectedProvider.name, 0.0, 0.0, 0.0, 0.0, 0.0)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_speed_test), onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Teste") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Histórico (${history.size})") })
            }

            if (tab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Provider Dropdown Selector
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !running) { providerMenuOpen = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Testador de Velocidade", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${selectedProvider.name} • ${selectedProvider.engineLabel}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            DropdownMenu(
                                expanded = providerMenuOpen,
                                onDismissRequest = { providerMenuOpen = false }
                            ) {
                                SpeedTestEngine.providers.forEach { p ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(p.name, fontWeight = FontWeight.SemiBold)
                                                Text(p.engineLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                        onClick = {
                                            selectedProvider = p
                                            providerMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        // Compact Country & State Row
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            countries.forEach { c ->
                                FilterChip(selected = selectedCountry == c, onClick = { if (!running) selectedCountry = c }, label = { Text(c, fontSize = 12.sp) })
                            }
                            statesInCountry.forEach { st ->
                                FilterChip(selected = selectedState == st, onClick = { if (!running) selectedState = st }, label = { Text(st, fontSize = 12.sp) })
                            }
                        }

                        SpeedGauge(mbps = state.currentMbps, phaseLabel = state.phase)

                        Text(
                            text = "Região: ${selectedServer.label} (${selectedServer.country}/${selectedServer.state}) • Transferido: ${String.format("%.1f MB", state.transferredMb)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricBox("Ping WAN", "${String.format("%.1f", state.pingMs)} ms", Modifier.weight(1f))
                            MetricBox("Jitter WAN", "${String.format("%.1f", state.jitterMs)} ms", Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricBox("Download", "${String.format("%.2f", state.downloadMbps)} Mbps", Modifier.weight(1f))
                            MetricBox("Upload", "${String.format("%.2f", state.uploadMbps)} Mbps", Modifier.weight(1f))
                        }

                        state.routerResult?.let { r -> RouterDiagnosticsCard(r) }
                    }

                    // Fixed Start Button — always visible without scrolling
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 4.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        running = true
                                        val finalRes = SpeedTestEngine.runFullTest(
                                            provider = selectedProvider,
                                            server = selectedServer,
                                            gatewayIp = gatewayIp,
                                            linkSpeedMbps = linkSpeedMbps,
                                            frequencyMhz = frequencyMhz,
                                            rssiDbm = rssiDbm,
                                            onUpdate = { state = it }
                                        )
                                        speedRecordDao.insert(
                                            SpeedRecordEntity(
                                                downloadMbps = finalRes.downloadMbps,
                                                uploadMbps = finalRes.uploadMbps,
                                                pingMs = finalRes.pingMs,
                                                jitterMs = finalRes.jitterMs,
                                                networkType = "${selectedServer.country}-${selectedServer.state}",
                                                isp = "${selectedProvider.name} • ${selectedServer.label}"
                                            )
                                        )
                                        running = false
                                    }
                                },
                                enabled = !running,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (running) "Executando teste real…" else stringResource(R.string.action_start))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history, key = { it.id }) { rec ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("↓ ${String.format("%.1f", rec.downloadMbps)} Mbps", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text("↑ ${String.format("%.1f", rec.uploadMbps)} Mbps", fontFamily = FontFamily.Monospace)
                                    Text("${String.format("%.0f", rec.pingMs)} ms", color = MaterialTheme.colorScheme.primary)
                                }
                                Text("${rec.isp} (${rec.networkType})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouterDiagnosticsCard(r: RouterTestResult) {
    val qColor = when (r.qualityLabel) {
        "Excelente", "Bom" -> StatusGreen
        "Regular" -> StatusAmber
        else -> StatusRed
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, qColor.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Diagnóstico do Roteador / LAN", fontWeight = FontWeight.Bold, color = qColor)
                Text(r.qualityLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = qColor)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            RouterKvRow("Gateway IP", r.gatewayIp)
            RouterKvRow("Link Wi-Fi negociado", r.linkSpeedMbps?.let { "$it Mbps" } ?: "--")
            RouterKvRow("Frequência / Sinal", "${r.frequencyMhz?.let { "$it MHz" } ?: "--"} • ${r.rssiDbm?.let { "$it dBm" } ?: "--"}")
            RouterKvRow("Ping LAN (Mín / Méd / Máx)", "${String.format("%.1f", r.minPingMs)} / ${String.format("%.1f", r.avgPingMs)} / ${String.format("%.1f", r.maxPingMs)} ms")
            RouterKvRow("Jitter / Perda LAN", "${String.format("%.1f", r.jitterMs)} ms • ${String.format("%.0f", r.packetLossPct)}%")
            RouterKvRow("Portas Web do Roteador", r.openWebPort)
            RouterKvRow("Vazão HTTP local estimada", r.estimatedThroughputMbps?.let { "${String.format("%.1f", it)} Mbps" } ?: "Indisponível")
        }
    }
}

@Composable
private fun RouterKvRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}
