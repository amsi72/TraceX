package com.tracex.app.ui.home

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.DowndetectorEngine
import com.tracex.app.engine.DowndetectorService
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.NetStatsEngine
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.ui.components.CompactArcGauge
import com.tracex.app.ui.components.SparklineChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.delay

private data class HomeToolItem(
    val titleRes: Int,
    val route: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigate: (String) -> Unit,
    onChangeLanguage: (String) -> Unit
) {
    val context = LocalContext.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val statsEngine = remember { NetStatsEngine(context) }

    var searchQuery by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var langExpanded by remember { mutableStateOf(false) }

    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    var gwPingMs by remember { mutableDoubleStateOf(0.0) }
    var dnsPingMs by remember { mutableDoubleStateOf(0.0) }
    var rxMbps by remember { mutableDoubleStateOf(0.0) }
    var txMbps by remember { mutableDoubleStateOf(0.0) }
    val latencySamples = remember { mutableStateListOf<Float>() }
    val throughputSamples = remember { mutableStateListOf<Float>() }
    var downServices by remember { mutableStateOf<List<DowndetectorService>>(emptyList()) }
    var downUpdatedAt by remember { mutableStateOf("--:--") }
    var selectedNav by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        var prevTraffic = statsEngine.getTotalTrafficBytes()
        var tick = 0
        while (true) {
            val d = netEngine.collectDetails(includeExternalIp = false)
            details = d
            if (d.wifiInterface.gateway != "N/A") {
                gwPingMs = ToolsEngine.singlePingMs(d.wifiInterface.gateway) ?: 0.0
            }
            dnsPingMs = ToolsEngine.singlePingMs("1.1.1.1") ?: 0.0

            val samplePing = (if (dnsPingMs > 0) dnsPingMs else gwPingMs).toFloat()
            latencySamples.add((samplePing / 120f).coerceIn(0.08f, 1f))
            if (latencySamples.size > 16) latencySamples.removeAt(0)

            val nowTraffic = statsEngine.getTotalTrafficBytes()
            rxMbps = ((nowTraffic.first - prevTraffic.first).coerceAtLeast(0L) * 8.0) / 3_000_000.0
            txMbps = ((nowTraffic.second - prevTraffic.second).coerceAtLeast(0L) * 8.0) / 3_000_000.0
            prevTraffic = nowTraffic

            val totalMbps = (rxMbps + txMbps).toFloat()
            val normThroughput = if (totalMbps <= 0.05f) 0.08f else (totalMbps / 50f).coerceIn(0.12f, 1f)
            throughputSamples.add(normThroughput)
            if (throughputSamples.size > 16) throughputSamples.removeAt(0)

            if (tick % 10 == 0) {
                val (list, ts) = DowndetectorEngine.fetchLiveServices()
                downServices = list
                downUpdatedAt = ts
            }
            tick++
            delay(3000L)
        }
    }

    val allTools = remember {
        listOf(
            HomeToolItem(R.string.tool_wifi_analyzer, "wifi_analyze", Icons.Default.Wifi),
            HomeToolItem(R.string.tool_lan_scanner, "lan_scan", Icons.Default.Lan),
            HomeToolItem(R.string.tool_speed_test, "speed_test", Icons.Default.Speed),
            HomeToolItem(R.string.tool_ping, "ping", Icons.Default.NetworkCheck),
            HomeToolItem(R.string.tool_traceroute, "traceroute", Icons.Default.Route),
            HomeToolItem(R.string.tool_port_scanner, "port_scan", Icons.Default.Radar),
            HomeToolItem(R.string.tool_network_details, "network_details", Icons.Default.Router),
            HomeToolItem(R.string.tool_remote_access, "remote_hub", Icons.Default.Terminal),
            HomeToolItem(R.string.tool_dns_tools, "dns_tools", Icons.Default.Dns),
            HomeToolItem(R.string.tool_dev_utils, "dev_utils", Icons.Default.Build)
        )
    }

    val resolvedLabels = mutableListOf<Pair<HomeToolItem, String>>()
    for (item in allTools) {
        resolvedLabels.add(item to stringResource(item.titleRes))
    }
    val filteredTools = resolvedLabels
        .filter { (_, label) -> searchQuery.isBlank() || label.contains(searchQuery, ignoreCase = true) }
        .map { (item, _) -> item }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_about_logo),
                            contentDescription = "TraceX",
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onNavigate("tools_hub") }) {
                        Icon(Icons.Default.Search, contentDescription = null)
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_language)) },
                                leadingIcon = { Icon(Icons.Default.Language, null) },
                                onClick = {
                                    menuExpanded = false
                                    langExpanded = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_favorites)) },
                                leadingIcon = { Icon(Icons.Default.Favorite, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("favorites")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_shortcuts)) },
                                leadingIcon = { Icon(Icons.Default.Bookmark, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("shortcuts")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_docs)) },
                                leadingIcon = { Icon(Icons.Default.Description, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("docs")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_licenses)) },
                                leadingIcon = { Icon(Icons.Default.Gavel, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("licenses")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_support)) },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_support), null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("support")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_settings)) },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("settings")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_about)) },
                                leadingIcon = { Icon(Icons.Default.Info, null) },
                                onClick = {
                                    menuExpanded = false
                                    onNavigate("about")
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = langExpanded,
                            onDismissRequest = { langExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lang_pt)) },
                                onClick = { langExpanded = false; onChangeLanguage("pt") }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lang_en)) },
                                onClick = { langExpanded = false; onChangeLanguage("en") }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lang_es)) },
                                onClick = { langExpanded = false; onChangeLanguage("es") }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            val navColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedNav == 0,
                    onClick = { selectedNav = 0 },
                    icon = { Icon(Icons.Default.Home, null) },
                    label = { Text(stringResource(R.string.nav_home), fontSize = 11.sp) },
                    colors = navColors
                )
                NavigationBarItem(
                    selected = selectedNav == 1,
                    onClick = { selectedNav = 1; onNavigate("lan_scan") },
                    icon = { Icon(Icons.Default.Radar, null) },
                    label = { Text(stringResource(R.string.nav_scan), fontSize = 11.sp) },
                    colors = navColors
                )
                NavigationBarItem(
                    selected = selectedNav == 2,
                    onClick = { selectedNav = 2; onNavigate("speed_test_history") },
                    icon = { Icon(Icons.Default.History, null) },
                    label = { Text(stringResource(R.string.nav_history), fontSize = 11.sp) },
                    colors = navColors
                )
                NavigationBarItem(
                    selected = selectedNav == 3,
                    onClick = { selectedNav = 3; onNavigate("settings") },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text(stringResource(R.string.nav_settings), fontSize = 11.sp) },
                    colors = navColors
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_hint), fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                val sims = details?.cellularSims.orEmpty()
                val sim1 = sims.getOrNull(0)
                val sim2 = sims.getOrNull(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryCard(
                        title = stringResource(R.string.card_wifi_active),
                        icon = Icons.Default.Wifi,
                        isOnline = (details?.wifiRssi ?: -127) > -115,
                        onClick = { onNavigate("wifi_analyze") },
                        modifier = Modifier.weight(1f)
                    ) {
                        CompactArcGauge(dbm = details?.wifiRssi ?: -127)
                        Spacer(Modifier.height(4.dp))
                        val bandStr = when {
                            (details?.wifiFreqMhz ?: 0) >= 5925 -> "6 GHz"
                            (details?.wifiFreqMhz ?: 0) >= 4900 -> "5 GHz"
                            (details?.wifiFreqMhz ?: 0) > 0 -> "2.4 GHz"
                            else -> "--"
                        }
                        Text(
                            text = "${details?.wifiSsid ?: "--"} • $bandStr • Ch ${details?.wifiChannel ?: 0}",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${details?.wifiLinkDownMbps ?: 0} Mbps",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    TelemetryCard(
                        title = stringResource(R.string.card_mobile_net),
                        icon = Icons.Default.SignalCellularAlt,
                        isOnline = sim1 != null && sim1.signalDbm > -120,
                        onClick = { onNavigate("network_details") },
                        modifier = Modifier.weight(1f)
                    ) {
                        CompactArcGauge(dbm = sim1?.signalDbm ?: -120)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${sim1?.operatorName ?: "--"} • ${sim1?.networkType ?: "--"}",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sim2 != null) {
                            Text(
                                text = "${stringResource(R.string.card_sim_slot, 2)}: ${sim2.operatorName} (${sim2.signalDbm} dBm)",
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "CID ${sim1?.cellId ?: "--"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryCard(
                        title = stringResource(R.string.card_latency),
                        icon = Icons.Default.NetworkCheck,
                        isOnline = gwPingMs > 0 || dnsPingMs > 0,
                        onClick = { onNavigate("visual_ping") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Gateway:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (gwPingMs > 0) "%.1f ms".format(gwPingMs) else "--",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("1.1.1.1:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (dnsPingMs > 0) "%.1f ms".format(dnsPingMs) else "--",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        SparklineChart(
                            points = if (latencySamples.size >= 2) latencySamples.toList() else listOf(0.15f, 0.15f),
                            lineColor = StatusGreen,
                            modifier = Modifier.fillMaxWidth().height(18.dp)
                        )
                    }

                    TelemetryCard(
                        title = stringResource(R.string.card_throughput),
                        icon = Icons.Default.Speed,
                        isOnline = true,
                        onClick = { onNavigate("speed_test") },
                        modifier = Modifier.weight(1f)
                    ) {
                        SparklineChart(
                            points = if (throughputSamples.size >= 2) throughputSamples.toList() else listOf(0.1f, 0.1f),
                            lineColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("↓ %.1f Mbps".format(rxMbps), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            Text("↑ %.1f Mbps".format(txMbps), fontSize = 11.sp, color = StatusOrange, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.downdetector_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(StatusRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("!", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(StatusRed))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${stringResource(R.string.downdetector_live)} • $downUpdatedAt",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp)
                    ) {
                        items(downServices, key = { it.slug }) { svc ->
                            DowndetectorMiniCard(
                                service = svc,
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(svc.url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_tools),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = stringResource(R.string.tools_available, filteredTools.size),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(filteredTools.chunked(2).size) { rowIndex ->
                val pair = filteredTools.chunked(2)[rowIndex]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (tool in pair) {
                        ToolGridButton(
                            title = stringResource(tool.titleRes),
                            icon = tool.icon,
                            onClick = { onNavigate(tool.route) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    title: String,
    icon: ImageVector,
    isOnline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isOnline) StatusGreen else StatusRed)
            )
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun DowndetectorMiniCard(
    service: DowndetectorService,
    onClick: () -> Unit
) {
    val lineColor = when (service.statusLevel) {
        2 -> StatusRed
        1 -> StatusAmber
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier
            .height(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = service.name,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.NorthEast,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(11.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(service.badgeColorHex)),
                contentAlignment = Alignment.Center
            ) {
                Text(service.shortCode, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            SparklineChart(
                points = service.points,
                lineColor = lineColor,
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
            )
        }
    }
}

@Composable
private fun ToolGridButton(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}
