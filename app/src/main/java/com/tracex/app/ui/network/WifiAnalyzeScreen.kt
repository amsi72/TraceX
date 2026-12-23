package com.tracex.app.ui.network

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.StabilityResult
import com.tracex.app.engine.WifiAccessPoint
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.ui.components.ChannelRadarChart
import com.tracex.app.ui.components.SignalNeedleGauge
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.WifiTemporalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WifiAnalyzeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val wifiEngine = remember { WifiAnalyzerEngine(context) }
    val netEngine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()

    val tabs = listOf("Varredura", "Dados Wi-Fi", "Canais", "Radar", "Gráficos", "Estabilidade")
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedBand by remember { mutableStateOf("5 GHz") }
    var aps by remember { mutableStateOf<List<WifiAccessPoint>>(emptyList()) }
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    val temporalSeries = remember { mutableStateMapOf<String, List<Int>>() }
    var beepEnabled by remember { mutableStateOf(false) }
    var stability by remember { mutableStateOf<StabilityResult?>(null) }
    var testingStability by remember { mutableStateOf(false) }

    fun refreshNow() {
        scope.launch {
            wifiEngine.triggerScan()
            val list = wifiEngine.scanNetworks()
            aps = list
            details = netEngine.collectDetails(includeExternalIp = false)
            list.take(5).forEach { ap ->
                val cur = temporalSeries[ap.ssid].orEmpty()
                temporalSeries[ap.ssid] = (cur + ap.rssi).takeLast(25)
            }
            if (beepEnabled && (details?.wifiRssi ?: -100) > -85) {
                runCatching {
                    ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
                        .startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            refreshNow()
            delay(4000L)
        }
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_wifi_analyzer),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { refreshNow() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontSize = 13.sp) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    val count24 = aps.count { it.band == "2.4 GHz" }
                    val count5 = aps.count { it.band == "5 GHz" }
                    val count6 = aps.count { it.band == "6 GHz" }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            SectionCard("RESUMO") {
                                DetailRow("Conectado", "${details?.wifiSsid ?: "--"} (${details?.wifiLinkDownMbps ?: 0} Mbps)")
                                DetailRow("Redes detectadas", "Total: ${aps.size}  •  2.4G: $count24  •  5G: $count5  •  6G: $count6")
                            }
                        }
                        items(aps) { ap ->
                            WifiApRowCard(ap)
                        }
                    }
                }
                1 -> {
                    val d = details
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            SignalNeedleGauge(
                                dbm = d?.wifiRssi ?: -100,
                                subtitle = "Canal ${d?.wifiChannel ?: 0} • ${d?.wifiFreqMhz ?: 0} MHz"
                            )
                        }
                        item {
                            WifiTemporalChart(series = temporalSeries.toMap(), height = 110.dp)
                        }
                        item {
                            SectionCard("FICHA TÉCNICA WI-FI") {
                                DetailRow("SSID", d?.wifiSsid ?: "N/A")
                                DetailRow("BSSID", d?.wifiBssid ?: "N/A")
                                DetailRow("Fabricante", d?.wifiVendor ?: "N/A")
                                DetailRow("Distância estimada (FSPL)", "%.2f m".format(wifiEngine.estimateDistanceFspl(d?.wifiRssi ?: -60, d?.wifiFreqMhz ?: 5200)))
                                DetailRow("Padrão", d?.wifiStandard ?: "N/A")
                                DetailRow("Velocidade Down / Up", "${d?.wifiLinkDownMbps ?: 0} / ${d?.wifiLinkUpMbps ?: 0} Mbps")
                                DetailRow("Máx. Suportada", "${d?.wifiMaxDownMbps ?: 0} / ${d?.wifiMaxUpMbps ?: 0} Mbps")
                                DetailRow("IPv4 / Gateway", "${d?.wifiInterface?.ipv4 ?: "N/A"} / ${d?.wifiInterface?.gateway ?: "N/A"}")
                                DetailRow("Lease DHCP", NetworkInfoEngine.formatLease(d?.dhcpLeaseSeconds ?: 0))
                            }
                        }
                    }
                }
                2 -> {
                    val ratings = wifiEngine.evaluateChannels(aps, selectedBand)
                    val best = ratings.sortedByDescending { it.score }.take(3).joinToString(" • ") { "Ch ${it.channel}" }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            BandSelectorRow(selectedBand) { selectedBand = it }
                            Spacer(Modifier.height(6.dp))
                            SectionCard("MELHORES CANAIS ($selectedBand)") {
                                Text(best.ifBlank { "--" }, fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 15.sp)
                            }
                        }
                        items(ratings) { r ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Canal ${r.channel}", modifier = Modifier.width(80.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                LinearProgressIndicator(
                                    progress = { r.score / 10f },
                                    color = if (r.score >= 8) StatusGreen else if (r.score >= 5) StatusAmber else StatusRed,
                                    modifier = Modifier.weight(1f).height(8.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("${r.score}/10 (${r.apCount} APs)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                3 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BandSelectorRow(selectedBand) { selectedBand = it }
                        SectionCard("RADAR DE SOBREPOSIÇÃO ($selectedBand)") {
                            ChannelRadarChart(aps = aps, band = selectedBand, height = 220.dp)
                        }
                    }
                }
                4 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionCard("SINAL TEMPORAL (dBm)") {
                            WifiTemporalChart(series = temporalSeries.toMap(), height = 210.dp)
                            Spacer(Modifier.height(8.dp))
                            temporalSeries.entries.take(5).forEach { (ssid, vals) ->
                                DetailRow(ssid, "${vals.lastOrNull() ?: -100} dBm")
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { beepEnabled = !beepEnabled }) {
                                Icon(
                                    if (beepEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "Alerta sonoro"
                                )
                            }
                        }
                        SignalNeedleGauge(
                            dbm = details?.wifiRssi ?: -100,
                            subtitle = details?.wifiSsid ?: "Desconectado"
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    testingStability = true
                                    stability = wifiEngine.runStabilityTest(
                                        gatewayIp = details?.wifiInterface?.gateway ?: "192.168.1.1",
                                        dhcpIp = details?.dhcpServer ?: "192.168.1.1"
                                    )
                                    testingStability = false
                                }
                            },
                            enabled = !testingStability,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (testingStability) "Testando estabilidade..." else "Iniciar Teste de Estabilidade")
                        }
                        stability?.let { st ->
                            SectionCard("RESULTADO DA ESTABILIDADE") {
                                DetailRow("Qualidade geral", st.qualityLabel)
                                DetailRow("Latência Gateway", "%.2f ms".format(st.gatewayMs))
                                DetailRow("Latência DHCP", "%.2f ms".format(st.dhcpMs))
                                DetailRow("Tarefas assíncronas", "%.2f ms".format(st.asyncTaskMs))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BandSelectorRow(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("2.4 GHz", "5 GHz", "6 GHz").forEach { band ->
            FilterChip(
                selected = selected == band,
                onClick = { onSelect(band) },
                label = { Text(band) }
            )
        }
    }
}

@Composable
private fun WifiApRowCard(ap: WifiAccessPoint) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(
                width = if (ap.isConnected) 1.5.dp else 1.dp,
                color = if (ap.isConnected) StatusGreen else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = ap.ssid,
                fontWeight = FontWeight.Bold,
                color = if (ap.isConnected) StatusGreen else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${ap.rssi} dBm",
                fontWeight = FontWeight.Bold,
                color = if (ap.rssi > -60) StatusGreen else if (ap.rssi > -75) StatusAmber else StatusRed
            )
        }
        Text("${ap.bssid}  •  ${ap.vendor}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = "${ap.standard}  •  ${ap.security}  •  Ch ${ap.channel} (${ap.centerChannel}) / ${ap.widthMhz} MHz",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val bssText = if (ap.bssLoadPercent != null) "  •  Carga: ${ap.bssLoadPercent}% (${ap.stationCount ?: 0} clientes)" else ""
        Text(
            text = "${ap.frequencyMhz} MHz  •  ~%.1f m$bssText".format(ap.distanceMeters),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
