package com.tracex.app.ui.network

import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.tracex.app.engine.WifiMonitorService
import com.tracex.app.ui.components.ChannelRadarChart
import com.tracex.app.ui.components.SignalNeedleGauge
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.WifiTemporalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import com.tracex.app.ui.theme.traceXSwitchColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WifiAnalyzeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val wifiEngine = remember { WifiAnalyzerEngine(context) }
    val netEngine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { toneGenerator?.release() }
        }
    }

    val monitorActive by WifiMonitorService.isRunningFlow.collectAsState()

    val tabs = listOf(
        stringResource(R.string.wifi_tab_scan),
        stringResource(R.string.wifi_tab_data),
        stringResource(R.string.wifi_tab_channels),
        stringResource(R.string.wifi_tab_radar),
        stringResource(R.string.wifi_tab_charts),
        stringResource(R.string.wifi_tab_stability)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedBand by remember { mutableStateOf("5 GHz") }
    var scanBandFilter by remember { mutableStateOf("ALL") }
    var sortMode by remember { mutableStateOf("SIGNAL") }
    var scanThrottled by remember { mutableStateOf(false) }

    var aps by remember { mutableStateOf<List<WifiAccessPoint>>(emptyList()) }
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    val temporalSeries = remember { mutableStateMapOf<String, List<Int>>() }
    var beepEnabled by remember { mutableStateOf(false) }
    var stability by remember { mutableStateOf<StabilityResult?>(null) }
    var testingStability by remember { mutableStateOf(false) }

    fun refreshNow() {
        scope.launch {
            val started = wifiEngine.triggerScan()
            scanThrottled = !started
            val list = wifiEngine.scanNetworks()
            aps = list
            details = netEngine.collectDetails(includeExternalIp = false)
            list.take(5).forEach { ap ->
                val cur = temporalSeries[ap.ssid].orEmpty()
                temporalSeries[ap.ssid] = (cur + ap.rssi).takeLast(25)
            }
            if (beepEnabled && (details?.wifiRssi ?: -100) > -85) {
                runCatching {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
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
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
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
                    val visibleAps = aps
                        .filter { scanBandFilter == "ALL" || it.band == scanBandFilter }
                        .let { list ->
                            when (sortMode) {
                                "NAME" -> list.sortedBy { it.ssid.lowercase() }
                                "CHANNEL" -> list.sortedBy { it.channel }
                                else -> list.sortedByDescending { it.rssi }
                            }
                        }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            SectionCard(stringResource(R.string.wifi_summary_section)) {
                                DetailRow(
                                    stringResource(R.string.wifi_connected_label),
                                    "${details?.wifiSsid ?: "--"} (${details?.wifiLinkDownMbps ?: 0} Mbps)"
                                )
                                DetailRow(
                                    stringResource(R.string.wifi_detected_label),
                                    "Total: ${aps.size}  •  2.4G: $count24  •  5G: $count5  •  6G: $count6"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.wifi_monitor_toggle), fontSize = 13.sp)
                                    Switch(
                                        checked = monitorActive,
                                        colors = traceXSwitchColors(),
                                        onCheckedChange = { enabled ->
                                            val intent = Intent(context, WifiMonitorService::class.java)
                                            if (enabled) {
                                                context.startForegroundService(intent)
                                            } else {
                                                context.startService(intent.setAction(WifiMonitorService.ACTION_STOP))
                                            }
                                        }
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    colors = traceXOutlinedButtonColors(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.wifi_add_network))
                                }
                            }
                        }
                        if (scanThrottled) {
                            item {
                                Text(
                                    text = stringResource(R.string.wifi_throttle_notice),
                                    fontSize = 11.sp,
                                    color = StatusAmber,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("ALL" to stringResource(R.string.wifi_filter_all), "2.4 GHz" to "2.4 GHz", "5 GHz" to "5 GHz", "6 GHz" to "6 GHz").forEach { (key, label) ->
                                    FilterChip(
                                        selected = scanBandFilter == key,
                                        colors = traceXFilterChipColors(),
                                        onClick = { scanBandFilter = key },
                                        label = { Text(label, fontSize = 12.sp) }
                                    )
                                }
                                listOf(
                                    "SIGNAL" to stringResource(R.string.wifi_sort_signal),
                                    "NAME" to stringResource(R.string.wifi_sort_name),
                                    "CHANNEL" to stringResource(R.string.wifi_sort_channel)
                                ).forEach { (key, label) ->
                                    FilterChip(
                                        selected = sortMode == key,
                                        colors = traceXFilterChipColors(),
                                        onClick = { sortMode = key },
                                        label = { Text(label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                        items(visibleAps) { ap ->
                            WifiApRowCard(ap)
                        }
                    }
                }
                1 -> {
                    val d = details
                    val connectedAp = aps.firstOrNull { it.isConnected }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            SignalNeedleGauge(
                                dbm = d?.wifiRssi ?: -100,
                                subtitle = "${stringResource(R.string.wifi_channel_num, d?.wifiChannel ?: 0)} • ${d?.wifiFreqMhz ?: 0} MHz"
                            )
                        }
                        item {
                            WifiTemporalChart(series = temporalSeries.toMap(), height = 110.dp)
                        }
                        item {
                            SectionCard(stringResource(R.string.wifi_tech_sheet)) {
                                DetailRow("SSID", d?.wifiSsid ?: "N/A")
                                DetailRow("BSSID", d?.wifiBssid ?: "N/A")
                                DetailRow(stringResource(R.string.wifi_vendor), d?.wifiVendor ?: "N/A")
                                DetailRow(
                                    stringResource(R.string.wifi_distance_fspl),
                                    "%.2f m".format(wifiEngine.estimateDistanceFspl(d?.wifiRssi ?: -60, d?.wifiFreqMhz ?: 5200))
                                )
                                DetailRow(stringResource(R.string.wifi_standard), d?.wifiStandard ?: "N/A")
                                connectedAp?.mloSummary?.let { mlo ->
                                    DetailRow("Wi-Fi 7 MLO", mlo)
                                }
                                DetailRow(stringResource(R.string.wifi_speed_down_up), "${d?.wifiLinkDownMbps ?: 0} / ${d?.wifiLinkUpMbps ?: 0} Mbps")
                                DetailRow(stringResource(R.string.wifi_max_speed), "${d?.wifiMaxDownMbps ?: 0} / ${d?.wifiMaxUpMbps ?: 0} Mbps")
                                DetailRow("IPv4 / Gateway", "${d?.wifiInterface?.ipv4 ?: "N/A"} / ${d?.wifiInterface?.gateway ?: "N/A"}")
                                DetailRow(stringResource(R.string.wifi_dhcp_lease), NetworkInfoEngine.formatLease(d?.dhcpLeaseSeconds ?: 0))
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
                            SectionCard(stringResource(R.string.wifi_best_channels, selectedBand)) {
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
                                Text(stringResource(R.string.wifi_channel_num, r.channel), modifier = Modifier.width(86.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                        SectionCard(stringResource(R.string.wifi_radar_title, selectedBand)) {
                            ChannelRadarChart(aps = aps, band = selectedBand, height = 220.dp)
                        }
                    }
                }
                4 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionCard(stringResource(R.string.wifi_temporal_title)) {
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
                                    contentDescription = stringResource(R.string.wifi_sound_alert),
                                    tint = if (beepEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        SignalNeedleGauge(
                            dbm = details?.wifiRssi ?: -100,
                            subtitle = details?.wifiSsid ?: stringResource(R.string.disconnected)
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
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (testingStability) "${stringResource(R.string.wifi_stability_test)}..." else stringResource(R.string.wifi_stability_test))
                        }
                        stability?.let { st ->
                            SectionCard(stringResource(R.string.result_section)) {
                                DetailRow("Status", st.qualityLabel)
                                DetailRow("Gateway", "%.2f ms".format(st.gatewayMs))
                                DetailRow("DHCP", "%.2f ms".format(st.dhcpMs))
                                DetailRow("Async (1.1.1.1)", "%.2f ms".format(st.asyncTaskMs))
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
                colors = traceXFilterChipColors(),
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
        ap.mloSummary?.let { mlo ->
            Text(text = mlo, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Medium)
        }
        val bssText = if (ap.bssLoadPercent != null) "  •  BSS ${ap.bssLoadPercent}% (${ap.stationCount ?: 0} STA)" else ""
        Text(
            text = "${ap.frequencyMhz} MHz  •  ~%.1f m$bssText".format(ap.distanceMeters),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
