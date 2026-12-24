package com.tracex.app.ui.home

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.tracex.app.BuildConfig
import com.tracex.app.R
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.CellularSimInfo
import com.tracex.app.engine.DowndetectorEngine
import com.tracex.app.engine.DowndetectorRegion
import com.tracex.app.engine.DowndetectorService
import com.tracex.app.engine.FloatingOverlayService
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.ReleaseInfo
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.InAppUpdateDialog
import com.tracex.app.ui.components.SparklineChart
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import com.tracex.app.ui.theme.traceXSwitchColors
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class DrawerNavItem(
    val route: String,
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigate: (String) -> Unit,
    onChangeLanguage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val settings = remember { SettingsStore(context) }
    val netEngine = remember { NetworkInfoEngine(context) }
    val wifiEngine = remember { WifiAnalyzerEngine(context) }

    val autoUpdateEnabled by settings.autoUpdateEnabled.collectAsState(initial = true)
    val overlayRunning by FloatingOverlayService.isRunningFlow.collectAsState()
    val sharedHost by TargetHostHolder.sharedHostFlow.collectAsState()

    var pendingRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var checkedAutoUpdate by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    var liveWifiRssi by remember { mutableIntStateOf(-127) }
    var cachedExtV4 by remember { mutableStateOf("N/A") }
    var cachedExtV6 by remember { mutableStateOf("N/A") }

    var gatewayMs by remember { mutableStateOf<Double?>(null) }
    var googleMs by remember { mutableStateOf<Double?>(null) }
    var metaMs by remember { mutableStateOf<Double?>(null) }
    var xMs by remember { mutableStateOf<Double?>(null) }

    var ddRegion by remember { mutableStateOf(DowndetectorRegion.BRASIL) }
    var ddServices by remember { mutableStateOf<List<DowndetectorService>>(emptyList()) }
    var ddUpdatedAt by remember { mutableStateOf("--:--") }
    var ddAlertCount by remember { mutableIntStateOf(0) }
    var ddLoading by remember { mutableStateOf(false) }
    var selectedService by remember { mutableStateOf<DowndetectorService?>(null) }
    var showMultiSimDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Rate-limited silent in-app update check (every 6h)
    LaunchedEffect(autoUpdateEnabled) {
        if (autoUpdateEnabled && !checkedAutoUpdate) {
            checkedAutoUpdate = true
            runCatching {
                val lastCheck = settings.lastUpdateCheck.first()
                val now = System.currentTimeMillis()
                if (now - lastCheck >= 6L * 60L * 60L * 1000L) {
                    settings.setLastUpdateCheck(now)
                    UpdateChecker.checkLatestRelease().onSuccess { rel ->
                        if (rel.isNewer) pendingRelease = rel
                    }
                }
            }
        }
    }

    // Fast 700ms live Wi-Fi RSSI polling so Home Hero Ring animates fluidly at 60fps
    LaunchedEffect(Unit) {
        while (isActive) {
            val r = wifiEngine.getLiveRssi()
            if (r in -115..-15) liveWifiRssi = r
            delay(700L)
        }
    }

    // Periodic live network & latency telemetry (preserving cached External IPv4/IPv6!)
    LaunchedEffect(Unit) {
        var first = true
        while (isActive) {
            val snap = netEngine.collectDetails(includeExternalIp = first)
            if (first) {
                if (snap.externalIpv4 != "N/A") cachedExtV4 = snap.externalIpv4
                if (snap.externalIpv6 != "N/A") cachedExtV6 = snap.externalIpv6
                first = false
            }
            if (snap.wifiRssi in -115..-15) liveWifiRssi = snap.wifiRssi
            details = snap.copy(
                externalIpv4 = if (snap.externalIpv4 != "N/A") snap.externalIpv4 else cachedExtV4,
                externalIpv6 = if (snap.externalIpv6 != "N/A") snap.externalIpv6 else cachedExtV6
            )

            val gw = snap.wifiInterface.gateway.takeIf { it != "N/A" && it.isNotBlank() }
            val dGw = async { if (gw != null) ToolsEngine.singlePingMs(gw) else null }
            val dG = async { ToolsEngine.singlePingMs("8.8.8.8") }
            val dM = async { ToolsEngine.singlePingMs("facebook.com") }
            val dX = async { ToolsEngine.singlePingMs("1.1.1.1") }
            gatewayMs = dGw.await()
            googleMs = dG.await()
            metaMs = dM.await()
            xMs = dX.await()

            delay(4500L)
        }
    }

    // Real-time Downdetector live outage monitoring (auto-refresh every 45s)
    LaunchedEffect(ddRegion) {
        while (isActive) {
            ddLoading = true
            val snap = DowndetectorEngine.fetchLiveSnapshot(ddRegion)
            ddServices = snap.services
            ddUpdatedAt = snap.updatedAt
            ddAlertCount = snap.activeAlertCount
            ddLoading = false
            delay(45_000L)
        }
    }

    pendingRelease?.let { rel ->
        InAppUpdateDialog(
            release = rel,
            onDismiss = { pendingRelease = null }
        )
    }

    // Instant Share-to-TraceX (ACTION_SEND) tool chooser
    sharedHost?.let { incoming ->
        AlertDialog(
            onDismissRequest = { TargetHostHolder.clearSharedHost() },
            title = { Text(stringResource(R.string.shared_host_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = incoming,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val targets = listOf(
                        "ping" to R.string.tool_ping,
                        "traceroute" to R.string.tool_traceroute,
                        "port_scan" to R.string.tool_port_scanner,
                        "dns_tools" to R.string.tool_dns_tools,
                        "ip_tools_hub" to R.string.tool_ip_lookup,
                        "whois" to R.string.tool_whois
                    )
                    targets.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (route, lblRes) ->
                                OutlinedButton(
                                    onClick = {
                                        TargetHostHolder.set(incoming)
                                        TargetHostHolder.clearSharedHost()
                                        onNavigate(route)
                                    },
                                    colors = traceXOutlinedButtonColors(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(lblRes), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { TargetHostHolder.clearSharedHost() }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    selectedService?.let { svc ->
        AlertDialog(
            onDismissRequest = { selectedService = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(svc.badgeColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(svc.shortCode, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                    Column {
                        Text(svc.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (svc.ageLabel.isNotBlank()) {
                            Text(svc.ageLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val statusText = when {
                        svc.statusLevel >= 2 -> stringResource(R.string.dd_status_high)
                        svc.statusLevel == 1 -> stringResource(R.string.dd_status_warn)
                        else -> stringResource(R.string.dd_status_ok)
                    }
                    val statusColor = when {
                        svc.statusLevel >= 2 -> StatusRed
                        svc.statusLevel == 1 -> StatusAmber
                        else -> StatusGreen
                    }
                    if (svc.incidentSummary.isNotBlank()) {
                        Text(
                            text = svc.incidentSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                    }
                    DetailRow(stringResource(R.string.label_status), statusText)
                    if (svc.sourceLabel.isNotBlank()) {
                        DetailRow(stringResource(R.string.dd_source_label), svc.sourceLabel)
                    }
                    svc.latencyMs?.let { ms ->
                        DetailRow(stringResource(R.string.label_latency), "$ms ms (HTTPS)")
                    }
                    DetailRow(
                        stringResource(R.string.dd_region_label),
                        if (svc.region == DowndetectorRegion.BRASIL) stringResource(R.string.dd_brasil) else stringResource(R.string.dd_global)
                    )
                    DetailRow(stringResource(R.string.label_updated), svc.updatedAt)
                    SparklineChart(
                        points = svc.points,
                        lineColor = statusColor,
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedService = null
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(svc.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    colors = traceXPrimaryButtonColors()
                ) {
                    Text(stringResource(R.string.dd_open_official))
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedService = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showMultiSimDialog) {
        val sims = details?.cellularSims.orEmpty()
        AlertDialog(
            onDismissRequest = { showMultiSimDialog = false },
            title = { Text(stringResource(R.string.net_multi_sim), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (sims.isEmpty()) {
                        Text(stringResource(R.string.net_no_sim), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        sims.forEach { sim ->
                            val sigStr = if (sim.signalDbm in -145..-30) "${sim.signalDbm} dBm (RSRQ ${sim.rsrqDb})" else "N/A"
                            SectionCard("${sim.slotLabel} • ${sim.operatorName}") {
                                DetailRow(stringResource(R.string.net_sim_operator), sim.simOperatorName)
                                DetailRow(stringResource(R.string.net_network_type), sim.networkType)
                                DetailRow("MCC / MNC", "${sim.simMccMnc} / ${sim.netMccMnc}")
                                DetailRow(stringResource(R.string.net_signal), sigStr)
                                DetailRow("Cell ID / PCI", "${sim.cellId} / ${sim.pci}")
                                DetailRow("EARFCN", sim.earfcn)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMultiSimDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    fun navigateFromDrawer(route: String) {
        scope.launch {
            drawerState.close()
            when (route) {
                "home" -> selectedTab = 0
                "router_auto" -> {
                    val gw = details?.wifiInterface?.gateway?.takeIf { it != "N/A" } ?: "192.168.1.1"
                    onNavigate("router/$gw")
                }
                else -> onNavigate(route)
            }
        }
    }

    val drawerSections = remember {
        listOf(
            R.string.drawer_sec_main to listOf(
                DrawerNavItem("home", R.string.nav_home, R.string.drawer_sub_home, Icons.Default.Home),
                DrawerNavItem("permissions", R.string.menu_permissions, R.string.drawer_sub_permissions, Icons.Default.Shield)
            ),
            R.string.drawer_sec_wifi_lan to listOf(
                DrawerNavItem("wifi_analyze", R.string.tool_wifi_analyzer, R.string.drawer_sub_wifi, Icons.Default.Wifi),
                DrawerNavItem("coverage_monitor", R.string.tool_coverage_indoor, R.string.drawer_sub_coverage, Icons.Default.Timeline),
                DrawerNavItem("lan_scan", R.string.tool_lan_scanner, R.string.drawer_sub_lan, Icons.Default.Computer),
                DrawerNavItem("net_stats", R.string.tool_net_stats, R.string.drawer_sub_netstats, Icons.Default.DataUsage),
                DrawerNavItem("port_scan", R.string.tool_port_scanner, R.string.drawer_sub_ports, Icons.Default.Security),
                DrawerNavItem("discovery_hub", R.string.tool_discovery_hub, R.string.drawer_sub_discovery, Icons.Default.Radar),
                DrawerNavItem("bluetooth_scan", R.string.tool_bluetooth_ble, R.string.drawer_sub_bluetooth, Icons.Default.Bluetooth),
                DrawerNavItem("router_auto", R.string.tool_router_config, R.string.drawer_sub_router, Icons.Default.Router)
            ),
            R.string.drawer_sec_tests to listOf(
                DrawerNavItem("speed_test", R.string.tool_speed_test, R.string.drawer_sub_speed, Icons.Default.Speed),
                DrawerNavItem("ping", R.string.tool_ping, R.string.drawer_sub_ping, Icons.Default.NetworkCheck),
                DrawerNavItem("traceroute", R.string.tool_traceroute, R.string.drawer_sub_trace, Icons.Default.Route),
                DrawerNavItem("web_video_test/0", R.string.tool_web_video, R.string.drawer_sub_webvideo, Icons.Default.PlayCircle),
                DrawerNavItem("iperf3", R.string.tool_iperf3, R.string.drawer_sub_iperf, Icons.Default.Cloud)
            ),
            R.string.drawer_sec_dns to listOf(
                DrawerNavItem("dns_tools", R.string.tool_dns_tools, R.string.drawer_sub_dns, Icons.Default.Dns),
                DrawerNavItem("ip_tools_hub", R.string.tool_ip_hub, R.string.drawer_sub_iphub, Icons.Default.Calculate),
                DrawerNavItem("web_crawler", R.string.tool_web_crawler, R.string.drawer_sub_crawler, Icons.Default.TravelExplore)
            ),
            R.string.drawer_sec_remote to listOf(
                DrawerNavItem("remote_hub", R.string.tool_remote_access, R.string.drawer_sub_remote, Icons.Default.Terminal),
                DrawerNavItem("dev_utils", R.string.tool_dev_utils, R.string.drawer_sub_dev, Icons.Default.Build)
            ),
            R.string.drawer_sec_system to listOf(
                DrawerNavItem("favorites", R.string.menu_favorites, R.string.drawer_sub_favorites, Icons.Default.Star),
                DrawerNavItem("docs", R.string.menu_docs, R.string.drawer_sub_docs, Icons.Default.MenuBook),
                DrawerNavItem("settings", R.string.menu_settings, R.string.drawer_sub_settings, Icons.Default.Settings),
                DrawerNavItem("support", R.string.menu_support, R.string.drawer_sub_support, Icons.Default.Favorite),
                DrawerNavItem("about", R.string.menu_about, R.string.drawer_sub_about, Icons.Default.Info)
            )
        )
    }

    if (showSearchDialog) {
        val allTools = drawerSections.flatMap { it.second }
        val filtered = allTools.filter { item ->
            val t = context.getString(item.titleRes)
            val s = context.getString(item.subtitleRes)
            searchQuery.isBlank() || t.contains(searchQuery, ignoreCase = true) || s.contains(searchQuery, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false; searchQuery = "" },
            title = { Text(stringResource(R.string.home_search_tools), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.home_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(filtered.size) { idx ->
                            val item = filtered[idx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showSearchDialog = false
                                        searchQuery = ""
                                        navigateFromDrawer(item.route)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(stringResource(item.titleRes), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(stringResource(item.subtitleRes), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false; searchQuery = "" }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(308.dp)
            ) {
                Column(modifier = Modifier.fillMaxHeight()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Image(
                                    painter = painterResource(R.drawable.ic_tracex_brand),
                                    contentDescription = "TraceX",
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                )
                                Column {
                                    Text("TraceX", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} • AMSI72",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val ssid = details?.wifiSsid?.takeIf { it != "N/A" && it != "<unknown ssid>" } ?: details?.activeTransport ?: "--"
                        val localIp = details?.wifiInterface?.ipv4?.takeIf { it != "N/A" } ?: details?.cellInterface?.ipv4 ?: "--"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("● $ssid", fontSize = 12.sp, color = StatusGreen, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(localIp, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        // Quick Live Floating Overlay Toggle inside Drawer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.tool_floating_overlay), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Switch(
                                checked = overlayRunning,
                                colors = traceXSwitchColors(),
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (!Settings.canDrawOverlays(context)) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        } else {
                                            runCatching {
                                                ContextCompat.startForegroundService(context, Intent(context, FloatingOverlayService::class.java))
                                            }
                                        }
                                    } else {
                                        context.startService(Intent(context, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP))
                                    }
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        drawerSections.forEach { (secTitleRes, itemsList) ->
                            item {
                                Text(
                                    text = stringResource(secTitleRes),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                            itemsList.forEach { navItem ->
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { navigateFromDrawer(navItem.route) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = navItem.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(navItem.titleRes),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = stringResource(navItem.subtitleRes),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("TraceX", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(
                                text = when (selectedTab) {
                                    0 -> stringResource(R.string.home_tab_overview)
                                    1 -> stringResource(R.string.home_tab_network_info)
                                    else -> stringResource(R.string.downdetector_title)
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearchDialog = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.home_search_tools))
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val snap = netEngine.collectDetails(includeExternalIp = true)
                                if (snap.externalIpv4 != "N/A") cachedExtV4 = snap.externalIpv4
                                if (snap.externalIpv6 != "N/A") cachedExtV6 = snap.externalIpv6
                                details = snap
                                ddLoading = true
                                val ddSnap = DowndetectorEngine.fetchLiveSnapshot(ddRegion)
                                ddServices = ddSnap.services
                                ddUpdatedAt = ddSnap.updatedAt
                                ddAlertCount = ddSnap.activeAlertCount
                                ddLoading = false
                            }
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                        }
                        IconButton(onClick = { onNavigate("settings") }) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.menu_settings))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp)
            ) {
                HomeSegmentedTabs(
                    tabs = listOf(
                        stringResource(R.string.home_tab_overview),
                        stringResource(R.string.home_tab_network_info),
                        stringResource(R.string.downdetector_short)
                    ),
                    selected = selectedTab,
                    onSelect = { selectedTab = it }
                )

                Spacer(Modifier.height(10.dp))

                when (selectedTab) {
                    0 -> OverviewTabContent(
                        details = details,
                        liveWifiRssi = liveWifiRssi,
                        gatewayMs = gatewayMs,
                        googleMs = googleMs,
                        metaMs = metaMs,
                        xMs = xMs,
                        ddRegion = ddRegion,
                        ddServices = ddServices,
                        ddUpdatedAt = ddUpdatedAt,
                        ddAlertCount = ddAlertCount,
                        ddLoading = ddLoading,
                        onSelectRegion = { ddRegion = it },
                        onSelectService = { selectedService = it },
                        onNavigate = onNavigate
                    )
                    1 -> NetworkInfoTabContent(
                        details = details,
                        onRefreshExtIp = { isV6 ->
                            scope.launch {
                                val ip = netEngine.fetchExternalIp(isV6)
                                if (isV6) {
                                    cachedExtV6 = ip
                                    details = details?.copy(externalIpv6 = ip)
                                } else {
                                    cachedExtV4 = ip
                                    details = details?.copy(externalIpv4 = ip)
                                }
                            }
                        },
                        onOpenMultiSim = { showMultiSimDialog = true },
                        onNavigate = onNavigate
                    )
                    else -> DowndetectorFullTab(
                        region = ddRegion,
                        services = ddServices,
                        updatedAt = ddUpdatedAt,
                        alertCount = ddAlertCount,
                        loading = ddLoading,
                        onSelectRegion = { ddRegion = it },
                        onSelectService = { selectedService = it },
                        onOpenOfficialSite = {
                            val site = if (ddRegion == DowndetectorRegion.BRASIL) "https://downdetector.com.br/" else "https://downdetector.com/"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSegmentedTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { idx, label ->
            val isSel = idx == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OverviewTabContent(
    details: FullNetworkDetails?,
    liveWifiRssi: Int,
    gatewayMs: Double?,
    googleMs: Double?,
    metaMs: Double?,
    xMs: Double?,
    ddRegion: DowndetectorRegion,
    ddServices: List<DowndetectorService>,
    ddUpdatedAt: String,
    ddAlertCount: Int,
    ddLoading: Boolean,
    onSelectRegion: (DowndetectorRegion) -> Unit,
    onSelectService: (DowndetectorService) -> Unit,
    onNavigate: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hero Wi-Fi Card (fluid 60fps animated ring + live RSSI)
        item {
            WifiHeroCard(details = details, liveRssi = liveWifiRssi, onClick = { onNavigate("wifi_analyze") })
        }

        // 2. Redes Móveis (cleanly shows SIM 1 or SIM 1 & SIM 2 side by side)
        item {
            val sims = details?.cellularSims.orEmpty()
            if (sims.size >= 2) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CellularCompactCard(slotNum = 1, sim = sims[0], modifier = Modifier.weight(1f))
                    CellularCompactCard(slotNum = 2, sim = sims[1], modifier = Modifier.weight(1f))
                }
            } else {
                CellularCompactCard(slotNum = 1, sim = sims.firstOrNull(), modifier = Modifier.fillMaxWidth())
            }
        }

        // 3. Latência ao Vivo (compact 4-pill card)
        item {
            LatencyHeroCard(
                gatewayMs = gatewayMs,
                googleMs = googleMs,
                metaMs = metaMs,
                xMs = xMs,
                onClick = { onNavigate("ping") }
            )
        }

        // 4. Atalhos Rápidos (Web opens tab 1, Video opens tab 0!)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionChip(Icons.Default.Speed, stringResource(R.string.quick_speed), Modifier.weight(1f)) { onNavigate("speed_test") }
                QuickActionChip(Icons.Default.Computer, stringResource(R.string.quick_lan), Modifier.weight(1f)) { onNavigate("lan_scan") }
                QuickActionChip(Icons.Default.Language, stringResource(R.string.quick_web), Modifier.weight(1f)) { onNavigate("web_video_test/1") }
                QuickActionChip(Icons.Default.Route, stringResource(R.string.quick_trace), Modifier.weight(1f)) { onNavigate("traceroute") }
                QuickActionChip(Icons.Default.PlayCircle, stringResource(R.string.quick_video), Modifier.weight(1f)) { onNavigate("web_video_test/0") }
            }
        }

        // 5. Downdetector REAL-TIME 4x2 com rolagem vertical (2 linhas de 4 blocos visíveis)
        item {
            DowndetectorSection4x2(
                region = ddRegion,
                services = ddServices,
                updatedAt = ddUpdatedAt,
                alertCount = ddAlertCount,
                loading = ddLoading,
                gridHeightDp = 186,
                onSelectRegion = onSelectRegion,
                onSelectService = onSelectService
            )
        }
    }
}

@Composable
private fun WifiHeroCard(details: FullNetworkDetails?, liveRssi: Int, onClick: () -> Unit) {
    val rssi = if (liveRssi in -115..-15) liveRssi else (details?.wifiRssi ?: -127)
    val connected = rssi in -115..-15
    val ssid = details?.wifiSsid?.takeIf { it != "N/A" && it != "<unknown ssid>" } ?: stringResource(R.string.wifi_disconnected)
    val freq = details?.wifiFreqMhz ?: 0
    val band = when {
        freq >= 5925 -> "6 GHz"
        freq >= 4900 -> "5 GHz"
        freq >= 2400 -> "2.4 GHz"
        else -> "--"
    }
    val std = details?.wifiStandard?.takeIf { it != "N/A" } ?: ""
    val ch = details?.wifiChannel ?: 0
    val speed = details?.wifiLinkDownMbps ?: 0
    val ip = details?.wifiInterface?.ipv4?.takeIf { it != "N/A" } ?: "--"

    val targetProgress = if (connected) ((rssi + 100f) / 70f).coerceIn(0.06f, 1f) else 0.04f
    val smoothProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "home_wifi_ring"
    )
    val smoothDbm by animateFloatAsState(
        targetValue = if (connected) rssi.toFloat() else -100f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "home_wifi_dbm"
    )
    val targetRingColor = when {
        !connected -> MaterialTheme.colorScheme.onSurfaceVariant
        rssi >= -55 -> StatusGreen
        rssi >= -72 -> StatusAmber
        else -> StatusRed
    }
    val ringColor by animateColorAsState(targetValue = targetRingColor, animationSpec = tween(350), label = "home_wifi_color")
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.size(66.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2f
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * smoothProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (connected) "${smoothDbm.roundToInt()}" else "--",
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    color = ringColor
                )
                Text("dBm", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(ssid, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val badge = listOf(band, std).filter { it.isNotBlank() && it != "--" }.joinToString(" • ")
                if (badge.isNotBlank()) {
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = if (ch > 0) "Ch $ch ($freq MHz) • $speed Mbps" else stringResource(R.string.wifi_tap_analyze),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "IP $ip",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CellularCompactCard(slotNum: Int, sim: CellularSimInfo?, modifier: Modifier = Modifier) {
    val dbm = sim?.signalDbm ?: Int.MIN_VALUE
    val hasSignal = sim != null && dbm in -145..-30
    val targetFrac = if (hasSignal) ((dbm + 125f) / 60f).coerceIn(0.08f, 1f) else 0f
    val smoothFrac by animateFloatAsState(
        targetValue = targetFrac,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "cell_bar_$slotNum"
    )
    val color = when {
        !hasSignal -> MaterialTheme.colorScheme.onSurfaceVariant
        dbm >= -85 -> StatusGreen
        dbm >= -102 -> StatusAmber
        else -> StatusRed
    }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SIM $slotNum • ${sim?.operatorName?.takeIf { it.isNotBlank() && it != "N/A" } ?: "--"}",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = sim?.networkType?.takeIf { it.isNotBlank() && it != "N/A" } ?: "--",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = if (hasSignal) "$dbm dBm" else "-- dBm",
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp,
                color = color
            )
            Text(
                text = sim?.rsrqDb?.takeIf { it != "N/A" } ?: "",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { smoothFrac },
            color = color,
            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("PCI ${sim?.pci ?: "--"}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("ARFCN ${sim?.earfcn ?: "--"}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LatencyHeroCard(
    gatewayMs: Double?,
    googleMs: Double?,
    metaMs: Double?,
    xMs: Double?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.home_live_latency), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(stringResource(R.string.home_open_ping), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LatencyPill("Gateway", gatewayMs, Modifier.weight(1f))
            LatencyPill("Google", googleMs, Modifier.weight(1f))
            LatencyPill("Meta", metaMs, Modifier.weight(1f))
            LatencyPill("Cloudflare", xMs, Modifier.weight(1f))
        }
    }
}

@Composable
private fun LatencyPill(label: String, ms: Double?, modifier: Modifier = Modifier) {
    val col = when {
        ms == null -> MaterialTheme.colorScheme.onSurfaceVariant
        ms < 45.0 -> StatusGreen
        ms < 100.0 -> StatusAmber
        else -> StatusRed
    }
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (ms != null) "${ms.toInt()} ms" else "--",
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = col
        )
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DowndetectorSection4x2(
    region: DowndetectorRegion,
    services: List<DowndetectorService>,
    updatedAt: String,
    alertCount: Int,
    loading: Boolean,
    gridHeightDp: Int,
    onSelectRegion: (DowndetectorRegion) -> Unit,
    onSelectService: (DowndetectorService) -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "dd_live_pulse")
    val liveAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dd_alpha"
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Downdetector", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background((if (alertCount > 0) StatusRed else StatusGreen).copy(alpha = liveAlpha))
                )
                Text(
                    text = if (alertCount > 0) stringResource(R.string.dd_live_alerts_count, alertCount, updatedAt) else "● $updatedAt",
                    fontSize = 10.5.sp,
                    color = if (alertCount > 0) StatusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (alertCount > 0) FontWeight.Bold else FontWeight.Normal
                )
            }

            // Brasil | Global switcher
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                RegionChip(
                    label = stringResource(R.string.dd_brasil_short),
                    selected = region == DowndetectorRegion.BRASIL,
                    onClick = { onSelectRegion(DowndetectorRegion.BRASIL) }
                )
                RegionChip(
                    label = stringResource(R.string.dd_global),
                    selected = region == DowndetectorRegion.INTERNATIONAL,
                    onClick = { onSelectRegion(DowndetectorRegion.INTERNATIONAL) }
                )
            }
        }

        if (loading && services.isEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
        }

        // Strict 4-column x 2 visible rows vertical scroll grid dynamically sorted by LIVE real-time alerts
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(gridHeightDp.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(services, key = { "${it.region}_${it.slug}" }) { svc ->
                val sparkColor = when {
                    svc.statusLevel >= 2 -> StatusRed
                    svc.statusLevel == 1 -> StatusAmber
                    else -> MaterialTheme.colorScheme.primary
                }
                val borderColor = when {
                    svc.statusLevel >= 2 -> StatusRed.copy(alpha = 0.85f)
                    svc.statusLevel == 1 -> StatusAmber.copy(alpha = 0.70f)
                    else -> MaterialTheme.colorScheme.outline
                }
                Column(
                    modifier = Modifier
                        .height(86.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(if (svc.statusLevel > 0) 1.3.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                        .clickable { onSelectService(svc) }
                        .padding(7.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = svc.name,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (svc.statusLevel > 0) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(sparkColor.copy(alpha = liveAlpha))
                            )
                        }
                    }
                    if (svc.ageLabel.isNotBlank()) {
                        Text(
                            text = svc.ageLabel,
                            fontSize = 8.sp,
                            color = sparkColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else if (svc.latencyMs != null) {
                        Text(
                            text = "${svc.latencyMs}ms",
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(svc.badgeColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(svc.shortCode, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 8.5.sp)
                        }
                        SparklineChart(
                            points = svc.points,
                            lineColor = sparkColor,
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DowndetectorFullTab(
    region: DowndetectorRegion,
    services: List<DowndetectorService>,
    updatedAt: String,
    alertCount: Int,
    loading: Boolean,
    onSelectRegion: (DowndetectorRegion) -> Unit,
    onSelectService: (DowndetectorService) -> Unit,
    onOpenOfficialSite: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DowndetectorSection4x2(
            region = region,
            services = services,
            updatedAt = updatedAt,
            alertCount = alertCount,
            loading = loading,
            gridHeightDp = 460,
            onSelectRegion = onSelectRegion,
            onSelectService = onSelectService
        )
        OutlinedButton(
            onClick = onOpenOfficialSite,
            colors = traceXOutlinedButtonColors(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.dd_open_official))
        }
    }
}

@Composable
private fun NetworkInfoTabContent(
    details: FullNetworkDetails?,
    onRefreshExtIp: (Boolean) -> Unit,
    onOpenMultiSim: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val d = details
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = stringResource(R.string.net_active_connection),
                headerAction = {
                    TextButton(onClick = { onRefreshExtIp(false); onRefreshExtIp(true) }) {
                        Text(stringResource(R.string.refresh), fontSize = 12.sp)
                    }
                }
            ) {
                DetailRow(stringResource(R.string.net_transport), d?.activeTransport ?: "--")
                ActionableIpRow(stringResource(R.string.net_external_v4), d?.externalIpv4 ?: "N/A", onNavigate)
                ActionableIpRow(stringResource(R.string.net_external_v6), d?.externalIpv6 ?: "N/A", onNavigate)
                DetailRow("HTTP Proxy", d?.activeHttpProxy ?: "N/A")
                if (d?.vpnInterface?.isActive == true) {
                    DetailRow("VPN IPv4", d.vpnInterface.ipv4)
                    DetailRow("VPN DNS", d.vpnInterface.dnsServers.joinToString(", ").ifBlank { "N/A" })
                }
            }
        }

        item {
            SectionCard(
                title = "Wi-Fi & LAN",
                headerAction = {
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) {
                        Text(stringResource(R.string.menu_settings), fontSize = 12.sp)
                    }
                }
            ) {
                DetailRow("SSID", d?.wifiSsid ?: "N/A")
                DetailRow("BSSID", d?.wifiBssid ?: "N/A")
                DetailRow(stringResource(R.string.wifi_vendor), d?.wifiVendor ?: "N/A")
                ActionableIpRow("IPv4", d?.wifiInterface?.ipv4 ?: "N/A", onNavigate)
                ActionableIpRow("Gateway", d?.wifiInterface?.gateway ?: "N/A", onNavigate)
                val dnsList = d?.wifiInterface?.dnsServers.orEmpty()
                ActionableIpRow("DNS 1", dnsList.getOrNull(0) ?: "N/A", onNavigate)
                if (dnsList.size > 1) {
                    ActionableIpRow("DNS 2", dnsList[1], onNavigate)
                }
                DetailRow(stringResource(R.string.wifi_mask), d?.wifiInterface?.subnetMask ?: "N/A")
                DetailRow(stringResource(R.string.wifi_dhcp_lease), NetworkInfoEngine.formatLease(d?.dhcpLeaseSeconds ?: 0))
                DetailRow(stringResource(R.string.wifi_speed_down_up), "${d?.wifiLinkDownMbps ?: 0} / ${d?.wifiLinkUpMbps ?: 0} Mbps")
                DetailRow(stringResource(R.string.wifi_max_speed), "${d?.wifiMaxDownMbps ?: 0} / ${d?.wifiMaxUpMbps ?: 0} Mbps")
                if (d != null && d.wifiInterface.gateway != "N/A") {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { onNavigate("router/${d.wifiInterface.gateway}") },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.net_open_router, d.wifiInterface.gateway))
                    }
                }
            }
        }

        item {
            val sim = d?.cellularSims?.firstOrNull()
            SectionCard(
                title = stringResource(R.string.net_cell_details),
                headerAction = {
                    TextButton(onClick = onOpenMultiSim) {
                        Text(stringResource(R.string.net_multi_sim), fontSize = 12.sp)
                    }
                }
            ) {
                DetailRow(stringResource(R.string.net_operator), sim?.operatorName ?: "N/A")
                DetailRow(stringResource(R.string.net_network_type), sim?.networkType ?: "N/A")
                DetailRow("SIM State / Data", "${sim?.simState ?: "N/A"} / ${sim?.dataState ?: "N/A"}")
                DetailRow("MCC/MNC", sim?.netMccMnc ?: "N/A")
                DetailRow(
                    stringResource(R.string.net_signal),
                    if (sim != null && sim.signalDbm in -145..-30) "${sim.signalDbm} dBm" else "N/A"
                )
                ActionableIpRow("IPv4", d?.cellInterface?.ipv4 ?: "N/A", onNavigate)
            }
        }

        item {
            SectionCard(title = stringResource(R.string.net_device_card)) {
                DetailRow(stringResource(R.string.net_model), "${Build.MANUFACTURER} ${Build.MODEL}")
                DetailRow("Device / Board", "${Build.DEVICE} / ${Build.BOARD}")
                DetailRow("Hardware", Build.HARDWARE)
                DetailRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                DetailRow("IPv6 Link-Local", d?.wifiInterface?.ipv6 ?: "N/A")
            }
        }
    }
}

@Composable
private fun ActionableIpRow(
    label: String,
    value: String,
    onNavigate: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val actionable = value.isNotBlank() && value != "N/A" && value != "N/D"

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
        }
        if (actionable) {
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tool_ping)) },
                        onClick = { menuExpanded = false; TargetHostHolder.set(value); onNavigate("ping") }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tool_traceroute)) },
                        onClick = { menuExpanded = false; TargetHostHolder.set(value); onNavigate("traceroute") }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tool_port_scanner)) },
                        onClick = { menuExpanded = false; TargetHostHolder.set(value); onNavigate("port_scan") }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tool_dns_tools)) },
                        onClick = { menuExpanded = false; TargetHostHolder.set(value); onNavigate("dns_tools") }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tool_ip_lookup)) },
                        onClick = { menuExpanded = false; TargetHostHolder.set(value); onNavigate("ip_tools_hub") }
                    )
                }
            }
        }
    }
}
