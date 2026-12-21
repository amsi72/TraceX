package com.tracex.app.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.tracex.app.R
import com.tracex.app.data.db.SpeedRecordDao
import com.tracex.app.data.db.SpeedRecordEntity
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.SpeedServerOption
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.engine.SpeedTestProgress
import com.tracex.app.ui.components.SpeedGauge
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusGreen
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

    val countries = remember { SpeedTestEngine.servers.map { it.country }.distinct() }
    var selectedCountry by remember { mutableStateOf("Brasil") }
    val statesInCountry = remember(selectedCountry) {
        SpeedTestEngine.servers.filter { it.country == selectedCountry }.map { it.state }.distinct()
    }
    var selectedState by remember { mutableStateOf("DF") }
    var selectedServer by remember { mutableStateOf(SpeedTestEngine.servers.first()) }

    var gatewayIp by remember { mutableStateOf("--") }
    var linkSpeedMbps by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val info = NetworkInfoEngine.loadDetails(context)
        gatewayIp = info.gateway
        linkSpeedMbps = info.linkSpeedMbps
    }

    LaunchedEffect(selectedCountry, selectedState) {
        val match = SpeedTestEngine.servers.firstOrNull { it.country == selectedCountry && it.state == selectedState }
            ?: SpeedTestEngine.servers.firstOrNull { it.country == selectedCountry }
            ?: SpeedTestEngine.servers.first()
        selectedServer = match
        if (match.state != selectedState) selectedState = match.state
    }

    var state by remember { mutableStateOf(SpeedTestProgress("Pronto", 0.0, 0.0, 0.0, 0.0, 0.0)) }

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
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Country selector
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        countries.forEach { c ->
                            FilterChip(selected = selectedCountry == c, onClick = { selectedCountry = c }, label = { Text(c) })
                        }
                    }
                    // State/Region selector inside country
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        statesInCountry.forEach { st ->
                            FilterChip(selected = selectedState == st, onClick = { selectedState = st }, label = { Text("$selectedCountry • $st") })
                        }
                    }
                    Text(
                        text = "Servidor: ${selectedServer.label} (${selectedServer.country}/${selectedServer.state})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    SpeedGauge(mbps = state.currentMbps, phaseLabel = state.phase)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricBox("Ping", "${String.format("%.1f", state.pingMs)} ms", Modifier.weight(1f))
                        MetricBox("Jitter", "${String.format("%.1f", state.jitterMs)} ms", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricBox("Download", "${String.format("%.2f", state.downloadMbps)} Mbps", Modifier.weight(1f))
                        MetricBox("Upload", "${String.format("%.2f", state.uploadMbps)} Mbps", Modifier.weight(1f))
                    }

                    // Router test card
                    state.routerResult?.let { r ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Roteador / Gateway (${r.gatewayIp})", fontWeight = FontWeight.Bold, color = StatusGreen)
                                Text(
                                    text = "Ping LAN: ${String.format("%.1f", r.avgPingMs)} ms • Jitter: ${String.format("%.1f", r.jitterMs)} ms • Perda: ${String.format("%.0f", r.packetLossPct)}% • Link: ${r.linkSpeedMbps?.let { "$it Mbps" } ?: "--"}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                running = true
                                val finalRes = SpeedTestEngine.runFullTest(
                                    server = selectedServer,
                                    gatewayIp = gatewayIp,
                                    linkSpeedMbps = linkSpeedMbps,
                                    onUpdate = { state = it }
                                )
                                speedRecordDao.insert(
                                    SpeedRecordEntity(
                                        downloadMbps = finalRes.downloadMbps,
                                        uploadMbps = finalRes.uploadMbps,
                                        pingMs = finalRes.pingMs,
                                        jitterMs = finalRes.jitterMs,
                                        networkType = "${selectedServer.country}-${selectedServer.state}",
                                        isp = selectedServer.label
                                    )
                                )
                                running = false
                            }
                        },
                        enabled = !running,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(if (running) "Testando…" else stringResource(R.string.action_start)) }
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
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}
