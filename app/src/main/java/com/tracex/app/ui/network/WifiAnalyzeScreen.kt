package com.tracex.app.ui.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.content.ContextCompat
import com.tracex.app.R
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.StabilityResult
import com.tracex.app.engine.WifiAccessPoint
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.engine.WifiMonitorService
import com.tracex.app.ui.components.ChannelRadarChart
import com.tracex.app.ui.components.QualityGradientBar
import com.tracex.app.ui.components.SegmentedRatingBlocksFloat
import com.tracex.app.ui.components.SegmentedSignalBar
import com.tracex.app.ui.components.SignalNeedleGauge
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.WifiChartPalette
import com.tracex.app.ui.components.WifiTemporalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import com.tracex.app.ui.theme.traceXSwitchColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
        onDispose { runCatching { toneGenerator?.release() } }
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

    // Filter & Sort dialogs state (from Batch 7 prints)
    var showFilterDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var ssidQuery by remember { mutableStateOf("") }
    var filter24 by remember { mutableStateOf(true) }
    var filter5 by remember { mutableStateOf(true) }
    var filter6 by remember { mutableStateOf(true) }
    var minSignalDbm by remember { mutableIntStateOf(-100) } // -100, -85, -75, -65, -55
    var sortMode by remember { mutableStateOf("SIGNAL") } // NONE, SIGNAL, NAME, OPEN, CHANNEL

    var scanThrottled by remember { mutableStateOf(false) }
    var autoScan by remember { mutableStateOf(true) }
    var selectedApDetail by remember { mutableStateOf<WifiAccessPoint?>(null) }
    var expandedChannel by remember { mutableStateOf<Int?>(null) }

    var aps by remember { mutableStateOf<List<WifiAccessPoint>>(emptyList()) }
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    var liveRssi by remember { mutableIntStateOf(-100) }
    var extIp by remember { mutableStateOf("N/A") }
    val temporalSeries = remember { mutableStateMapOf<String, List<Int>>() }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var beepEnabled by remember { mutableStateOf(false) }
    var stability by remember { mutableStateOf<StabilityResult?>(null) }
    var stabilityJob by remember { mutableStateOf<Job?>(null) }

    suspend fun collectSnapshot(triggerHardwareScan: Boolean) {
        if (triggerHardwareScan) {
            val started = wifiEngine.triggerScan()
            scanThrottled = !started
        }
        val list = wifiEngine.scanNetworks()
        aps = list
        val d = netEngine.collectDetails(includeExternalIp = false)
        details = d
        if (d.wifiRssi in -115..-15) liveRssi = d.wifiRssi
        list.take(5).forEach { ap ->
            val key = "${ap.ssid} [${ap.bssid.takeLast(5)}]"
            val cur = temporalSeries[key].orEmpty()
            val eff = if (ap.isConnected && liveRssi in -115..-15) liveRssi else ap.rssi
            temporalSeries[key] = (cur + eff).takeLast(30)
        }
        if (beepEnabled && liveRssi > -85) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 75) }
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                scope.launch { collectSnapshot(triggerHardwareScan = false) }
            }
        }
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    var bandInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        collectSnapshot(triggerHardwareScan = true)
        if (!bandInitialized) {
            val freq = details?.wifiFreqMhz ?: 0
            if (freq in 2400..2500) selectedBand = "2.4 GHz"
            else if (freq >= 5925) selectedBand = "6 GHz"
            else if (freq >= 4900) selectedBand = "5 GHz"
            bandInitialized = true
        }
        extIp = netEngine.fetchExternalIp(false)
    }

    // Fast 300ms RSSI sampling + 600ms real-time temporal chart scroll for fluid 60fps gauges & charts
    LaunchedEffect(Unit) {
        var fastTick = 0
        while (isActive) {
            delay(300L)
            fastTick++
            val r = wifiEngine.getLiveRssi()
            if (r in -115..-15) {
                liveRssi = r
            }
            if (fastTick % 2 == 0) {
                val connected = aps.firstOrNull { it.isConnected }
                if (connected != null && liveRssi in -115..-15) {
                    val key = "${connected.ssid} [${connected.bssid.takeLast(5)}]"
                    val cur = temporalSeries[key].orEmpty()
                    temporalSeries[key] = (cur + liveRssi).takeLast(40)
                } else if (details?.wifiSsid != null && details?.wifiSsid != "N/A" && liveRssi in -115..-15) {
                    val key = details!!.wifiSsid
                    val cur = temporalSeries[key].orEmpty()
                    temporalSeries[key] = (cur + liveRssi).takeLast(40)
                }
            }
        }
    }

    // Accurate 1-second timer
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1000L)
            elapsedSec++
        }
    }

    // Periodic full scan/cache refresh every 3s
    LaunchedEffect(autoScan) {
        var tick = 0
        while (isActive) {
            delay(3000L)
            tick++
            val shouldHardwareScan = autoScan && (tick % 10 == 0)
            collectSnapshot(triggerHardwareScan = shouldHardwareScan)
        }
    }

    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text(stringResource(R.string.wifi_filter_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = ssidQuery,
                        onValueChange = { ssidQuery = it },
                        label = { Text("SSID") },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(stringResource(R.string.wifi_freq_label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = filter24, onClick = { filter24 = !filter24 }, label = { Text("2.4 GHz") }, colors = traceXFilterChipColors())
                        FilterChip(selected = filter5, onClick = { filter5 = !filter5 }, label = { Text("5 GHz") }, colors = traceXFilterChipColors())
                        FilterChip(selected = filter6, onClick = { filter6 = !filter6 }, label = { Text("6 GHz") }, colors = traceXFilterChipColors())
                    }
                    Text(stringResource(R.string.wifi_min_signal_label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(-100 to "All", -85 to "-85", -75 to "-75", -65 to "-65", -55 to "-55").forEach { (th, lbl) ->
                            FilterChip(
                                selected = minSignalDbm == th,
                                onClick = { minSignalDbm = th },
                                label = { Text(lbl, fontSize = 10.sp) },
                                colors = traceXFilterChipColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showFilterDialog = false }, colors = traceXPrimaryButtonColors()) {
                    Text(stringResource(R.string.apply))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    ssidQuery = ""
                    filter24 = true
                    filter5 = true
                    filter6 = true
                    minSignalDbm = -100
                    showFilterDialog = false
                }) { Text(stringResource(R.string.reset)) }
            }
        )
    }

    if (showSortDialog) {
        val options = listOf(
            "NONE" to stringResource(R.string.wifi_sort_none),
            "SIGNAL" to stringResource(R.string.wifi_sort_signal),
            "NAME" to stringResource(R.string.wifi_sort_name),
            "OPEN" to stringResource(R.string.wifi_sort_open),
            "CHANNEL" to stringResource(R.string.wifi_sort_channel)
        )
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = { Text(stringResource(R.string.wifi_sort_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { (key, lbl) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sortMode = key; showSortDialog = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sortMode == key, onClick = { sortMode = key; showSortDialog = false })
                            Spacer(Modifier.width(6.dp))
                            Text(lbl, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSortDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    selectedApDetail?.let { ap ->
        AlertDialog(
            onDismissRequest = { selectedApDetail = null },
            title = { Text(ap.ssid, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailRow("BSSID", ap.bssid)
                    DetailRow(stringResource(R.string.wifi_vendor), ap.vendor)
                    DetailRow(stringResource(R.string.net_signal), "${ap.rssi} dBm")
                    DetailRow(stringResource(R.string.wifi_distance_fspl), "%.2f m".format(ap.distanceMeters))
                    DetailRow(stringResource(R.string.wifi_standard), ap.standard)
                    DetailRow("Security", ap.security)
                    DetailRow("Band", ap.band)
                    DetailRow("Channel", "${ap.channel} (${ap.centerChannel})")
                    DetailRow("Frequency", "${ap.frequencyMhz} MHz (${ap.centerFreq0Mhz} MHz)")
                    DetailRow("Width", ap.widthBoundsText)
                    ap.mloSummary?.let { DetailRow("Wi-Fi 7 MLO", it) }
                    if (ap.bssLoadPercent != null) {
                        DetailRow("BSS Load", "${ap.bssLoadPercent}% (${ap.stationCount ?: 0} STA)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedApDetail = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_wifi_analyzer),
                onBack = onBack,
                actions = {
                    if (selectedTab == 0) {
                        IconButton(onClick = { showFilterDialog = true }) {
                            Icon(Icons.Default.FilterList, contentDescription = null)
                        }
                        IconButton(onClick = { showSortDialog = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
                        }
                    }
                    IconButton(onClick = { scope.launch { collectSnapshot(triggerHardwareScan = true) } }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_wifi_title,
                        bodyRes = R.string.v145_help_wifi_body
                    )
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
                        .filter { ap ->
                            val bandOk = (ap.band == "2.4 GHz" && filter24) ||
                                (ap.band == "5 GHz" && filter5) ||
                                (ap.band == "6 GHz" && filter6)
                            val ssidOk = ssidQuery.isBlank() || ap.ssid.contains(ssidQuery, ignoreCase = true) || ap.bssid.contains(ssidQuery, ignoreCase = true)
                            bandOk && ssidOk && ap.rssi >= minSignalDbm
                        }
                        .let { list ->
                            when (sortMode) {
                                "NONE" -> list
                                "NAME" -> list.sortedBy { it.ssid.lowercase() }
                                "OPEN" -> list.sortedByDescending { it.isConnected || it.security.equals("Open", true) }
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
                                    "${details?.wifiSsid ?: "--"} • ${details?.wifiInterface?.ipv4 ?: "--"}"
                                )
                                DetailRow(
                                    stringResource(R.string.net_channel_freq),
                                    "Ch ${details?.wifiChannel ?: 0} (${details?.wifiFreqMhz ?: 0} MHz) • ${details?.wifiLinkDownMbps ?: 0} Mbps"
                                )
                                DetailRow(
                                    stringResource(R.string.wifi_detected_label),
                                    "WiFis: ${aps.size}  •  2.4G: $count24  •  5G: $count5  •  6G: $count6"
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
                                            runCatching {
                                                val intent = Intent(context, WifiMonitorService::class.java)
                                                if (enabled) ContextCompat.startForegroundService(context, intent)
                                                else context.startService(intent.setAction(WifiMonitorService.ACTION_STOP))
                                            }
                                        }
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = autoScan,
                                        onClick = { autoScan = !autoScan },
                                        label = { Text("Auto-Scan", fontSize = 12.sp) },
                                        colors = traceXFilterChipColors()
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }
                                        },
                                        colors = traceXOutlinedButtonColors(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.wifi_add_network), fontSize = 12.sp)
                                    }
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
                        itemsIndexed(visibleAps) { idx, ap ->
                            val overlap = aps.count { it.band == ap.band && it.channel == ap.channel && it.bssid != ap.bssid }
                            val bssPenalty = (ap.bssLoadPercent ?: 0).coerceIn(0, 100) / 100f * 0.35f
                            val overlapPenalty = (overlap * 0.06f).coerceAtMost(0.30f)
                            val chQuality = (1f - bssPenalty - overlapPenalty).coerceIn(0.35f, 1f)
                            WifiApRowCard(
                                index = idx + 1,
                                ap = ap,
                                channelQuality = chQuality,
                                onClick = { selectedApDetail = ap }
                            )
                        }
                    }
                }
                1 -> {
                    val d = details
                    val connectedAp = aps.firstOrNull { it.isConnected }
                    val chLabel = if (connectedAp != null && connectedAp.centerChannel != connectedAp.channel) {
                        "${d?.wifiChannel ?: 0} (${connectedAp.centerChannel})"
                    } else {
                        "${d?.wifiChannel ?: 0}"
                    }
                    val singleSeries = connectedAp?.let { ap ->
                        val key = "${ap.ssid} [${ap.bssid.takeLast(5)}]"
                        temporalSeries[key]?.let { mapOf(ap.ssid to it) }
                    } ?: temporalSeries.entries.take(1).associate { it.key to it.value }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            SignalNeedleGauge(
                                dbm = liveRssi,
                                subtitle = chLabel,
                                rightTitle = "channel"
                            )
                        }
                        item {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                WifiTemporalChart(series = singleSeries, height = 105.dp)
                                Text(
                                    text = formatElapsed(elapsedSec),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                        item {
                            SectionCard(stringResource(R.string.wifi_tech_sheet)) {
                                DetailRow("SSID", d?.wifiSsid ?: "N/A")
                                DetailRow("BSSID", d?.wifiBssid ?: "N/A")
                                DetailRow(stringResource(R.string.wifi_vendor), d?.wifiVendor ?: "N/A")
                                DetailRow(
                                    stringResource(R.string.wifi_distance_fspl),
                                    "%.2f m".format(wifiEngine.estimateDistanceFspl(liveRssi, d?.wifiFreqMhz ?: 5200))
                                )
                                DetailRow(stringResource(R.string.wifi_speed_down_up), "${d?.wifiLinkDownMbps ?: 0} / ${d?.wifiLinkUpMbps ?: 0} Mbps")
                                DetailRow(stringResource(R.string.wifi_max_speed), "${d?.wifiMaxDownMbps ?: 0} / ${d?.wifiMaxUpMbps ?: 0} Mbps")
                                DetailRow(stringResource(R.string.net_signal), "$liveRssi dBm")
                                DetailRow(stringResource(R.string.wifi_standard), connectedAp?.standard ?: d?.wifiStandard ?: "N/A")
                                connectedAp?.let { ap ->
                                    DetailRow("Security", ap.security)
                                    DetailRow("Channel Width", ap.widthBoundsText)
                                    ap.mloSummary?.let { mlo -> DetailRow("Wi-Fi 7 MLO", mlo) }
                                }
                                DetailRow(stringResource(R.string.net_channel_freq), "$chLabel • ${d?.wifiFreqMhz ?: 0} MHz")
                                DetailRow("IPv4", d?.wifiInterface?.ipv4 ?: "N/A")
                                DetailRow("IPv6", d?.wifiInterface?.ipv6 ?: "N/A")
                                DetailRow("Mask", d?.wifiInterface?.subnetMask ?: "N/A")
                                DetailRow("Gateway", d?.wifiInterface?.gateway ?: "N/A")
                                DetailRow(stringResource(R.string.net_dhcp_server), d?.dhcpServer ?: "N/A")
                                DetailRow("DNS", d?.wifiInterface?.dnsServers?.joinToString(", ").orEmpty().ifBlank { "N/A" })
                                DetailRow(stringResource(R.string.wifi_dhcp_lease), NetworkInfoEngine.formatLease(d?.dhcpLeaseSeconds ?: 0))
                                DetailRow(stringResource(R.string.net_external_v4), extIp)
                            }
                        }
                    }
                }
                2 -> {
                    val ratings = wifiEngine.evaluateChannels(aps, selectedBand, details?.wifiChannel ?: 0, liveRssi)
                    val best = ratings.sortedByDescending { it.score }.take(4).joinToString(" • ") { "Ch ${it.channel}" }
                    val curRating = ratings.firstOrNull { it.channel == details?.wifiChannel }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            BandSelectorRow(selectedBand) { selectedBand = it; expandedChannel = null }
                            Spacer(Modifier.height(6.dp))
                            SectionCard(stringResource(R.string.wifi_best_channels, selectedBand)) {
                                Text(best.ifBlank { "--" }, fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 15.sp)
                                curRating?.let { cr ->
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${stringResource(R.string.wifi_channel_num, cr.channel)}:", fontSize = 12.sp)
                                        SegmentedRatingBlocksFloat(scoreFloat = cr.scoreFloat, maxScore = 14, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        itemsIndexed(ratings) { _, r ->
                            val isExp = expandedChannel == r.channel
                            val channelAps = aps.filter { it.band == selectedBand && (it.channel == r.channel || it.centerChannel == r.channel) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                    .border(1.dp, if (isExp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .clickable { expandedChannel = if (isExp) null else r.channel }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.wifi_channel_num, r.channel),
                                        modifier = Modifier.width(72.dp),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    SegmentedRatingBlocksFloat(scoreFloat = r.scoreFloat, maxScore = 14, modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${r.apCount} AP",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isExp) {
                                    if (channelAps.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.wifi_channel_clear),
                                            fontSize = 11.sp,
                                            color = StatusGreen
                                        )
                                    } else {
                                        channelAps.forEach { ap ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${ap.ssid} (${ap.widthMhz} MHz)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                Text("${ap.rssi} dBm", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BandSelectorRow(selectedBand) { selectedBand = it }
                        SectionCard(stringResource(R.string.wifi_radar_title, selectedBand)) {
                            DetailRow(
                                stringResource(R.string.wifi_connected_label),
                                "${details?.wifiSsid ?: "--"} • Ch ${details?.wifiChannel ?: 0}"
                            )
                            Spacer(Modifier.height(6.dp))
                            ChannelRadarChart(aps = aps, band = selectedBand, liveRssi = liveRssi, height = 260.dp)
                        }
                    }
                }
                4 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionCard(stringResource(R.string.wifi_temporal_title)) {
                            temporalSeries.entries.take(5).forEachIndexed { idx, (label, vals) ->
                                val col = WifiChartPalette[idx % WifiChartPalette.size]
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${idx + 1}. $label", fontSize = 12.sp, color = col, fontWeight = FontWeight.SemiBold)
                                    Text("${vals.lastOrNull() ?: -100} dBm", fontSize = 12.sp, color = col, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            WifiTemporalChart(series = temporalSeries.toMap(), height = 230.dp)
                            Text(
                                text = formatElapsed(elapsedSec),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
                else -> {
                    val isTesting = stabilityJob?.isActive == true
                    val isConnected = liveRssi > -115
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .padding(bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { beepEnabled = !beepEnabled }) {
                                Icon(
                                    if (beepEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = stringResource(R.string.wifi_sound_alert),
                                    tint = if (beepEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        SignalNeedleGauge(
                            dbm = liveRssi,
                            subtitle = if (isConnected) stringResource(R.string.connected) else stringResource(R.string.disconnected),
                            rightTitle = "WLAN Status"
                        )
                        SectionCard(details?.wifiSsid ?: "--") {
                            DetailRow("BSSID", details?.wifiBssid ?: "N/A")
                            DetailRow(stringResource(R.string.net_channel_freq), "Ch ${details?.wifiChannel ?: 0} (${details?.wifiFreqMhz ?: 0} MHz)")
                            Spacer(Modifier.height(6.dp))
                            QualityGradientBar(
                                fraction = stability?.qualityFraction ?: ((liveRssi + 100) / 70f).coerceIn(0.05f, 0.95f),
                                weakLabel = stringResource(R.string.wifi_quality_weak),
                                goodLabel = stringResource(R.string.wifi_quality_good),
                                greatLabel = stringResource(R.string.wifi_quality_great)
                            )
                        }
                        stability?.let { st ->
                            SectionCard(stringResource(R.string.result_section)) {
                                DetailRow("WLAN quality (Gateway)", "%.2f ms".format(st.gatewayMs))
                                DetailRow("WLAN quality (DHCP)", "%.2f ms".format(st.dhcpMs))
                                DetailRow("Asynchron WLAN tasks (1.1.1.1)", "%.2f ms".format(st.asyncTaskMs))
                            }
                        }
                        Button(
                            onClick = {
                                if (isTesting) {
                                    stabilityJob?.cancel()
                                } else {
                                    stabilityJob = scope.launch {
                                        while (isActive) {
                                            val gw = details?.wifiInterface?.gateway?.takeIf { it != "N/A" && it.isNotBlank() } ?: "192.168.1.1"
                                            val dhcp = details?.dhcpServer?.takeIf { it != "N/A" && it.isNotBlank() } ?: gw
                                            stability = wifiEngine.runStabilityTest(
                                                gatewayIp = gw,
                                                dhcpIp = dhcp
                                            )
                                            delay(1500L)
                                        }
                                    }
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isTesting) stringResource(R.string.cancel) else stringResource(R.string.wifi_stability_test))
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

private fun formatElapsed(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return "%02d:%02d:%02d".format(h, m, s)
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
private fun WifiApRowCard(index: Int, ap: WifiAccessPoint, channelQuality: Float = 1f, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(
                width = if (ap.isConnected) 1.5.dp else 1.dp,
                color = if (ap.isConnected) StatusGreen else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$index. ${ap.ssid}",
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
            text = "${ap.standard}  •  ${ap.security}  •  Ch ${ap.channel} (${ap.centerChannel})",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "${ap.widthBoundsText}  •  ~%.1f m".format(ap.distanceMeters) +
                if (ap.bssLoadPercent != null) "  •  BSS ${ap.bssLoadPercent}% (${ap.stationCount ?: 0})" else "",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary
        )
        ap.mloSummary?.let { mlo ->
            Text(text = mlo, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(2.dp))
        SegmentedSignalBar(dbm = ap.rssi, qualityFactor = channelQuality, modifier = Modifier.fillMaxWidth())
    }
}
