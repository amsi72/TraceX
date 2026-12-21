package com.tracex.app.ui.network

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.tracex.app.R
import com.tracex.app.engine.NetworkDetailsModel
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.WifiAccessPoint
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.engine.WifiMonitorService
import com.tracex.app.engine.WifiStabilityResult
import com.tracex.app.ui.components.SignalGauge
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.components.WifiChannelRadarChart
import com.tracex.app.ui.components.WifiTemporalSignalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WifiAnalyzeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var aps by remember { mutableStateOf<List<WifiAccessPoint>>(emptyList()) }
    var netDetails by remember { mutableStateOf<NetworkDetailsModel?>(null) }
    var selectedBand by remember { mutableStateOf("5 GHz") }
    var sortBySignal by remember { mutableStateOf(true) }
    var beepEnabled by remember { mutableStateOf(false) }
    var monitorRunning by remember { mutableStateOf(WifiMonitorService.isRunning) }
    var stabilityResult by remember { mutableStateOf<WifiStabilityResult?>(null) }
    var testingStability by remember { mutableStateOf(false) }

    val temporalHistory = remember { mutableStateMapOf<String, List<Int>>() }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        aps = WifiAnalyzerEngine.scanAccessPoints(context, triggerNewScan = true)
    }

    fun refreshScan(triggerNew: Boolean = true) {
        val list = WifiAnalyzerEngine.scanAccessPoints(context, triggerNewScan = triggerNew)
        aps = list
        list.take(6).forEach { ap ->
            val key = "${ap.ssid} [${ap.bssid.takeLast(5)}]"
            val prev = temporalHistory[key].orEmpty()
            temporalHistory[key] = (prev + ap.rssiDbm).takeLast(24)
        }
        scope.launch {
            netDetails = NetworkInfoEngine.loadDetails(context)
        }
    }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(perms.toTypedArray())
        refreshScan(true)
    }

    LaunchedEffect(selectedTab, beepEnabled) {
        while (true) {
            delay(3000L)
            refreshScan(triggerNew = false)
            if (selectedTab == 5 && beepEnabled) {
                runCatching {
                    val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                    delay(120L)
                    tg.release()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { beepEnabled = false }
    }

    val tabs = listOf(
        "Varredura",
        "Dados Wi-Fi",
        "Canais",
        "Radar",
        "Gráficos",
        "Estabilidade"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.tool_wifi_analyzer),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Nova rede",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { refreshScan(true) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(text = label, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Tab 0: Scan
                    val count24 = aps.count { it.bandLabel == "2.4 GHz" }
                    val count5 = aps.count { it.bandLabel == "5 GHz" }
                    val count6 = aps.count { it.bandLabel == "6 GHz" }
                    val displayList = if (sortBySignal) {
                        aps.sortedByDescending { it.rssiDbm }
                    } else {
                        aps.sortedBy { it.ssid.lowercase() }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total: ${aps.size}  |  2.4G: $count24  •  5G: $count5  •  6G: $count6",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FilterChip(
                            selected = !sortBySignal,
                            onClick = { sortBySignal = !sortBySignal },
                            label = { Text(if (sortBySignal) "dBm" else "A–Z") }
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayList, key = { "${it.bssid}_${it.frequencyMhz}" }) { ap ->
                            val sigColor = when {
                                ap.rssiDbm >= -55 -> StatusGreen
                                ap.rssiDbm >= -75 -> StatusAmber
                                else -> StatusRed
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (ap.isConnected) 1.5.dp else 1.dp,
                                    color = if (ap.isConnected) StatusGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = ap.ssid,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (ap.isConnected) StatusGreen else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${ap.rssiDbm} dBm",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = sigColor
                                        )
                                    }
                                    Text(
                                        text = "${ap.bssid}  •  ${ap.vendor}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${ap.standardLabel}  •  ${ap.securityLabel}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Canal ${ap.channel} (${ap.frequencyMhz} MHz) • Largura ${ap.channelWidthMhz} MHz • ~${String.format("%.1f", ap.estimatedDistanceMeters)} m",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { ((ap.rssiDbm + 100f) / 70f).coerceIn(0.05f, 1f) },
                                        color = sigColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1: Connected Wi-Fi Data
                    val connected = aps.firstOrNull { it.isConnected }
                    val d = netDetails
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SignalGauge(
                            dbm = d?.rssiDbm ?: connected?.rssiDbm ?: -80,
                            subtitle = connected?.let { "Canal ${it.channel} • ${it.channelWidthMhz} MHz" } ?: (d?.ssid ?: "--")
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val rows = listOf(
                                    "SSID" to (d?.ssid ?: connected?.ssid ?: "--"),
                                    "BSSID" to (d?.bssid ?: connected?.bssid ?: "--"),
                                    "Fabricante" to (d?.vendor ?: connected?.vendor ?: "--"),
                                    "Padrão Wi-Fi" to (connected?.standardLabel ?: d?.wifiStandard ?: "--"),
                                    "MLO (Wi-Fi 7)" to (connected?.mloInfo ?: "--"),
                                    "Distância (FSPL)" to (connected?.let { String.format("%.2f m", it.estimatedDistanceMeters) } ?: "--"),
                                    "Velocidade" to (d?.linkSpeedMbps?.let { "$it Mbps" } ?: "--"),
                                    "IPv4" to (d?.localIpv4 ?: "--"),
                                    "IPv6" to (d?.localIpv6 ?: "--"),
                                    "Gateway / DHCP" to "${d?.gateway ?: "--"} / ${d?.dhcpServer ?: "--"}",
                                    "Lease DHCP" to (d?.dhcpLeaseFormatted ?: "--"),
                                    "DNS" to (d?.dnsServers?.joinToString(", ")?.ifBlank { "--" } ?: "--"),
                                    "IP Externo" to (d?.publicIp ?: "--")
                                )
                                rows.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(v, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Tab 2: Channel Ratings
                    val ratings = WifiAnalyzerEngine.computeChannelRatings(aps, selectedBand)
                    val best = ratings.sortedByDescending { it.score }.take(3).joinToString(" • ") { "Ch ${it.channel}" }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BandSelectorRow(selectedBand) { selectedBand = it }
                        Text(
                            text = "Melhores canais ($selectedBand): $best",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusGreen
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ratings, key = { it.channel }) { r ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Ch ${r.channel}",
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.width(64.dp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    LinearProgressIndicator(
                                        progress = { r.score / 10f },
                                        color = when {
                                            r.score >= 8 -> StatusGreen
                                            r.score >= 5 -> StatusAmber
                                            else -> StatusRed
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "${r.score}/10 (${r.apCount})",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // Tab 3: Channel Radar
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BandSelectorRow(selectedBand) { selectedBand = it }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            WifiChannelRadarChart(
                                accessPoints = aps,
                                band = selectedBand,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Text(
                            text = "Redes em $selectedBand: ${aps.count { it.bandLabel == selectedBand }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                4 -> {
                    // Tab 4: Temporal Signal Chart
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            WifiTemporalSignalChart(
                                series = temporalHistory.toMap(),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        temporalHistory.entries.take(6).forEach { (name, vals) ->
                            Text(
                                text = "$name: ${vals.lastOrNull() ?: "--"} dBm",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                else -> {
                    // Tab 5: Signal Stability & Background Monitor
                    val d = netDetails
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Alerta sonoro de rastreio (Beep)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { beepEnabled = !beepEnabled }) {
                                Icon(
                                    imageVector = if (beepEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = null,
                                    tint = if (beepEnabled) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        SignalGauge(
                            dbm = d?.rssiDbm ?: -80,
                            subtitle = d?.ssid ?: "--"
                        )

                        Button(
                            onClick = {
                                scope.launch {
                                    testingStability = true
                                    stabilityResult = WifiAnalyzerEngine.runStabilityTest(
                                        gatewayIp = d?.gateway.orEmpty(),
                                        dhcpIp = d?.dhcpServer.orEmpty()
                                    )
                                    testingStability = false
                                }
                            },
                            enabled = !testingStability,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (testingStability) "Testando estabilidade…" else "Iniciar teste de estabilidade WLAN")
                        }

                        stabilityResult?.let { st ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Qualidade: ${st.qualityLabel}", fontWeight = FontWeight.Bold, color = StatusGreen)
                                    Text("Gateway: ${st.gatewayLatencyMs?.let { String.format("%.2f ms", it) } ?: "N/A"}", fontFamily = FontFamily.Monospace)
                                    Text("DHCP: ${st.dhcpLatencyMs?.let { String.format("%.2f ms", it) } ?: "N/A"}", fontFamily = FontFamily.Monospace)
                                    Text("Tarefas assíncronas: ${String.format("%.2f ms", st.asyncLatencyMs)}", fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Detector / Notificações Wi-Fi", fontWeight = FontWeight.SemiBold)
                                    Text("Monitoramento em segundo plano", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = monitorRunning,
                                    onCheckedChange = { enable ->
                                        monitorRunning = enable
                                        val intent = Intent(context, WifiMonitorService::class.java)
                                        if (enable) {
                                            ContextCompat.startForegroundService(context, intent)
                                        } else {
                                            intent.action = WifiMonitorService.ACTION_STOP
                                            context.startService(intent)
                                        }
                                    }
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
private fun BandSelectorRow(selectedBand: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("2.4 GHz", "5 GHz", "6 GHz").forEach { band ->
            FilterChip(
                selected = selectedBand == band,
                onClick = { onSelect(band) },
                label = { Text(band) }
            )
        }
    }
}
