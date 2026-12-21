package com.tracex.app.ui.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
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
import com.tracex.app.BuildConfig
import com.tracex.app.R
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.navigation.Routes
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import kotlinx.coroutines.launch
import java.net.Inet4Address

data class ToolEntry(
    val route: String,
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector,
    val categoryIndex: Int
)

private object HomeUiMemory {
    var selectedDrawerCategory: Int? = null
    val expandedDrawerCategories: MutableMap<Int, Boolean> = mutableMapOf(
        0 to false, 1 to false, 2 to false, 3 to false, 4 to false, 5 to false
    )
}

private val categoryAccents = listOf(
    Color(0xFF4FC3F7),
    Color(0xFF26A69A),
    Color(0xFFFFB300),
    Color(0xFFCE93D8),
    Color(0xFF66BB6A),
    Color(0xFF90CAF9)
)

private data class LiveNetworkSnapshot(
    val isOnline: Boolean,
    val isWifi: Boolean,
    val ssid: String,
    val localIp: String,
    val rssiDbm: Int?,
    val linkSpeedMbps: Int?,
    val frequencyMhz: Int?
)

private fun readNetworkSnapshot(context: Context): LiveNetworkSnapshot {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkProps = if (activeNetwork != null) cm.getLinkProperties(activeNetwork) else null
        val localIp = linkProps?.linkAddresses?.mapNotNull { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress ?: "--"
        var ssid = "--"
        var rssi: Int? = null
        var speed: Int? = null
        var freq: Int? = null
        if (isWifi) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val info = wm?.connectionInfo
            if (info != null && info.rssi > -120) {
                ssid = info.ssid?.removeSurrounding("\"")?.ifBlank { "Wi-Fi" } ?: "Wi-Fi"
                rssi = info.rssi
                speed = info.linkSpeed.takeIf { it > 0 }
                freq = info.frequency.takeIf { it > 0 }
            }
        }
        LiveNetworkSnapshot(isOnline, isWifi, ssid, localIp, rssi, speed, freq)
    }.getOrElse { LiveNetworkSnapshot(false, false, "--", "--", null, null, null) }
}

@Composable
fun HomeScreen(
    settings: UserSettings,
    settingsStore: SettingsStore,
    onNavigate: (String) -> Unit,
    onLanguageChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot = remember { readNetworkSnapshot(context) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var selectedTab by remember { mutableIntStateOf(0) }
    var panelMode by remember { mutableIntStateOf(0) }
    var selectedDrawerCategory by remember { mutableStateOf<Int?>(HomeUiMemory.selectedDrawerCategory) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val expandedDrawerCategories = remember { mutableStateMapOf<Int, Boolean>().apply { putAll(HomeUiMemory.expandedDrawerCategories) } }

    val allTools = remember {
        listOf(
            ToolEntry(Routes.NETWORK_DETAILS, R.string.tool_network_details, R.string.tool_network_details_sub, Icons.Default.Info, 0),
            ToolEntry(Routes.MOBILE_INFRA, R.string.tool_mobile_infra, R.string.tool_mobile_infra_sub, Icons.Default.CellTower, 0),
            ToolEntry(Routes.WIFI_ANALYZER, R.string.tool_wifi_analyzer, R.string.tool_wifi_analyzer_sub, Icons.Default.Wifi, 0),
            ToolEntry(Routes.LAN_SCANNER, R.string.tool_lan_scanner, R.string.tool_lan_scanner_sub, Icons.Default.Computer, 0),
            ToolEntry(Routes.SUBNET_SCANNER, R.string.tool_subnet_scanner, R.string.tool_subnet_scanner_sub, Icons.Default.Radar, 0),
            ToolEntry(Routes.UPNP_SCAN, R.string.tool_upnp, R.string.tool_upnp_sub, Icons.Default.Router, 0),
            ToolEntry(Routes.BONJOUR_SCAN, R.string.tool_bonjour, R.string.tool_bonjour_sub, Icons.Default.Dns, 0),
            ToolEntry(Routes.ROUTER_CONFIG, R.string.tool_router_config, R.string.tool_router_config_sub, Icons.Default.Settings, 0),
            ToolEntry(Routes.IP_LOOKUP, R.string.tool_ip_lookup, R.string.tool_ip_lookup_sub, Icons.Default.Public, 0),
            ToolEntry(Routes.MAC_LOOKUP, R.string.tool_mac_lookup, R.string.tool_mac_lookup_sub, Icons.Default.Storage, 0),
            ToolEntry(Routes.HOST_CONVERTER, R.string.tool_host_converter, R.string.tool_host_converter_sub, Icons.Default.Link, 0),

            ToolEntry(Routes.PING, R.string.tool_ping, R.string.tool_ping_sub, Icons.Default.NetworkCheck, 1),
            ToolEntry(Routes.VISUAL_PING, R.string.tool_visual_ping, R.string.tool_visual_ping_sub, Icons.Default.Speed, 1),
            ToolEntry(Routes.TRACEROUTE, R.string.tool_traceroute, R.string.tool_traceroute_sub, Icons.Default.Public, 1),
            ToolEntry(Routes.DNS_LOOKUP, R.string.tool_dns_lookup, R.string.tool_dns_lookup_sub, Icons.Default.Dns, 1),
            ToolEntry(Routes.DNS_AUDIT, R.string.tool_dns_audit, R.string.tool_dns_audit_sub, Icons.Default.Security, 1),
            ToolEntry(Routes.DMARC_LOOKUP, R.string.tool_dmarc, R.string.tool_dmarc_sub, Icons.Default.Security, 1),
            ToolEntry(Routes.DNS_PROPAGATION, R.string.tool_dns_propagation, R.string.tool_dns_propagation_sub, Icons.Default.Language, 1),
            ToolEntry(Routes.DNS_CHANGER, R.string.tool_dns_changer, R.string.tool_dns_changer_sub, Icons.Default.Dns, 1),
            ToolEntry(Routes.WEB_CRAWLER, R.string.tool_web_crawler, R.string.tool_web_crawler_sub, Icons.Default.Link, 1),
            ToolEntry(Routes.WHOIS, R.string.tool_whois, R.string.tool_whois_sub, Icons.Default.Search, 1),
            ToolEntry(Routes.PORT_SCANNER, R.string.tool_port_scanner, R.string.tool_port_scanner_sub, Icons.Default.Radar, 1),
            ToolEntry(Routes.IP_CALC, R.string.tool_ip_calc, R.string.tool_ip_calc_sub, Icons.Default.Build, 1),

            ToolEntry(Routes.SPEED_TEST, R.string.tool_speed_test, R.string.tool_speed_test_sub, Icons.Default.Speed, 2),
            ToolEntry(Routes.IPERF3, R.string.tool_iperf3, R.string.tool_iperf3_sub, Icons.Default.NetworkCheck, 2),
            ToolEntry(Routes.NET_STATS, R.string.tool_net_stats, R.string.tool_net_stats_sub, Icons.Default.Storage, 2),

            ToolEntry(Routes.WOL, R.string.tool_wol, R.string.tool_wol_sub, Icons.Default.PowerSettingsNew, 3),
            ToolEntry(Routes.SSH, R.string.tool_ssh, R.string.tool_ssh_sub, Icons.Default.Terminal, 3),
            ToolEntry(Routes.TELNET, R.string.tool_telnet, R.string.tool_telnet_sub, Icons.Default.Terminal, 3),
            ToolEntry(Routes.FTP_CLIENT, R.string.tool_ftp_client, R.string.tool_ftp_client_sub, Icons.Default.Folder, 3),
            ToolEntry(Routes.FTP_SERVER, R.string.tool_ftp_server, R.string.tool_ftp_server_sub, Icons.Default.Storage, 3),

            ToolEntry(Routes.URL_SHORTENER, R.string.tool_url_shortener, R.string.tool_url_shortener_sub, Icons.Default.Link, 4),
            ToolEntry(Routes.URL_CODEC, R.string.tool_url_codec, R.string.tool_url_codec_sub, Icons.Default.Link, 4),
            ToolEntry(Routes.BASE64_CODEC, R.string.tool_base64, R.string.tool_base64_sub, Icons.Default.Code, 4),
            ToolEntry(Routes.HEX_CODEC, R.string.tool_hex, R.string.tool_hex_sub, Icons.Default.Code, 4),
            ToolEntry(Routes.HASH_GEN, R.string.tool_hash, R.string.tool_hash_sub, Icons.Default.Security, 4),
            ToolEntry(Routes.UUID_GEN, R.string.tool_uuid, R.string.tool_uuid_sub, Icons.Default.Key, 4),
            ToolEntry(Routes.PASSWORD_GEN, R.string.tool_password, R.string.tool_password_sub, Icons.Default.Key, 4),

            ToolEntry(Routes.FAVORITES, R.string.tool_favorites, R.string.tool_favorites_sub, Icons.Default.Star, 5),
            ToolEntry(Routes.SHORTCUTS, R.string.tool_shortcuts, R.string.tool_shortcuts_sub, Icons.Default.Shortcut, 5),
            ToolEntry(Routes.BACKUP_RESTORE, R.string.tool_backup, R.string.tool_backup_sub, Icons.Default.Save, 5),
            ToolEntry(Routes.DOCUMENTATION, R.string.tool_docs, R.string.tool_docs_sub, Icons.Default.Description, 5),
            ToolEntry(Routes.LICENSES, R.string.tool_licenses, R.string.tool_licenses_sub, Icons.Default.Description, 5),
            ToolEntry(Routes.SETTINGS, R.string.menu_settings, R.string.settings_theme_title, Icons.Default.Settings, 5),
            ToolEntry(Routes.SUPPORT, R.string.menu_support, R.string.support_mp_subtitle, Icons.Default.Star, 5),
            ToolEntry(Routes.ABOUT, R.string.menu_about, R.string.app_name, Icons.Default.Info, 5)
        )
    }

    val categoryTitles = listOf(R.string.cat_network, R.string.cat_tools, R.string.cat_speed, R.string.cat_remote, R.string.cat_dev, R.string.cat_system)
    val categoryIcons = listOf(Icons.Default.Wifi, Icons.Default.Dns, Icons.Default.Speed, Icons.Default.Terminal, Icons.Default.Code, Icons.Default.Settings)

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp).fillMaxHeight(), drawerContainerColor = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painter = painterResource(R.drawable.ic_about_logo), contentDescription = null, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.about_version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                        categoryTitles.forEachIndexed { catIdx, titleRes ->
                            val isExpanded = expandedDrawerCategories[catIdx] == true
                            val itemsInCat = allTools.filter { it.categoryIndex == catIdx }
                            val accent = categoryAccents[catIdx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedDrawerCategory = catIdx
                                        HomeUiMemory.selectedDrawerCategory = catIdx
                                        selectedTab = 0
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(categoryIcons[catIdx], contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    stringResource(titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { val next = !isExpanded; expandedDrawerCategories[catIdx] = next; HomeUiMemory.expandedDrawerCategories[catIdx] = next }) {
                                    Icon(if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                                }
                            }
                            AnimatedVisibility(visible = isExpanded) {
                                Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 6.dp)) {
                                    itemsInCat.forEach { entry ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                                scope.launch { drawerState.close() }
                                                onNavigate(entry.route)
                                            }.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(entry.icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(stringResource(entry.titleRes), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                        Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.menu_drawer), tint = MaterialTheme.colorScheme.primary)
                            }
                            Image(painter = painterResource(R.drawable.ic_about_logo), contentDescription = null, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { searchVisible = !searchVisible }) {
                                Icon(if (searchVisible) Icons.Default.Close else Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, contentDescription = null) }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_language)) }, leadingIcon = { Icon(Icons.Default.Language, null) }, onClick = { menuExpanded = false; showLanguageDialog = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_support)) }, leadingIcon = { Icon(painterResource(R.drawable.ic_support), null) }, onClick = { menuExpanded = false; onNavigate(Routes.SUPPORT) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_settings)) }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { menuExpanded = false; onNavigate(Routes.SETTINGS) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_about)) }, leadingIcon = { Icon(Icons.Default.Info, null) }, onClick = { menuExpanded = false; onNavigate(Routes.ABOUT) })
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.navigationBarsPadding()) {
                    NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0; selectedDrawerCategory = null; HomeUiMemory.selectedDrawerCategory = null }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(stringResource(R.string.nav_home), maxLines = 1) })
                    NavigationBarItem(selected = selectedTab == 1, onClick = { onNavigate(Routes.FAVORITES) }, icon = { Icon(Icons.Default.Star, null) }, label = { Text(stringResource(R.string.nav_favorites), maxLines = 1) })
                    NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2; selectedDrawerCategory = null; HomeUiMemory.selectedDrawerCategory = null }, icon = { Icon(Icons.Default.Build, null) }, label = { Text(stringResource(R.string.nav_tools), maxLines = 1) })
                    NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3; selectedDrawerCategory = null; HomeUiMemory.selectedDrawerCategory = null }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(stringResource(R.string.nav_system), maxLines = 1) })
                }
            }
        ) { innerPadding ->
            val queryLower = searchQuery.trim().lowercase()

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (searchVisible) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (selectedTab == 0 && selectedDrawerCategory == null && queryLower.isBlank()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = panelMode == 0,
                                onClick = { panelMode = 0 },
                                leadingIcon = { Icon(Icons.Default.Timeline, null, Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.panel_realtime), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = panelMode == 1,
                                onClick = { panelMode = 1 },
                                leadingIcon = { Icon(Icons.Default.PlayCircle, null, Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.panel_active), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = panelMode == 2,
                                onClick = { panelMode = 2 },
                                leadingIcon = { Icon(Icons.Default.CellTower, null, Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.panel_passive), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Each panelMode shows genuinely distinct, non-redundant content
                    item {
                        when (panelMode) {
                            0 -> RealtimeDashboardCard(snapshot = snapshot, onOpenWifi = { onNavigate(Routes.WIFI_ANALYZER) })
                            1 -> ActiveTestsPanel(onNavigate = onNavigate)
                            else -> PassiveDataPanel(snapshot = snapshot, onNavigate = onNavigate)
                        }
                    }
                }

                if (selectedTab == 0 && selectedDrawerCategory != null && queryLower.isBlank()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(categoryTitles[selectedDrawerCategory!!]),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = categoryAccents[selectedDrawerCategory!!]
                            )
                            TextButton(onClick = { selectedDrawerCategory = null; HomeUiMemory.selectedDrawerCategory = null }) {
                                Text("Voltar ao início")
                            }
                        }
                    }
                }

                val filteredCategories = when {
                    queryLower.isNotBlank() -> listOf(0, 1, 2, 3, 4, 5)
                    selectedTab == 0 && selectedDrawerCategory != null -> listOf(selectedDrawerCategory!!)
                    selectedTab == 2 -> listOf(1, 2, 3, 4)
                    selectedTab == 3 -> listOf(5)
                    else -> emptyList()
                }

                filteredCategories.forEach { catIdx ->
                    val itemsInCat = allTools.filter { entry ->
                        entry.categoryIndex == catIdx && (
                            queryLower.isBlank() ||
                                context.getString(entry.titleRes).lowercase().contains(queryLower) ||
                                context.getString(entry.subtitleRes).lowercase().contains(queryLower)
                            )
                    }
                    if (itemsInCat.isNotEmpty()) {
                        val accent = categoryAccents[catIdx]
                        item(key = "cat_$catIdx") {
                            Text(stringResource(categoryTitles[catIdx]), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.padding(top = 4.dp))
                        }
                        val pairs = itemsInCat.chunked(2)
                        items(pairs.size, key = { idx -> "row_${catIdx}_$idx" }) { rowIdx ->
                            val pair = pairs[rowIdx]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { entry -> ToolGridCard(entry, accent, Modifier.weight(1f)) { onNavigate(entry.route) } }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (selectedTab == 0 && selectedDrawerCategory == null && queryLower.isBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.quick_access_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    val cleanHomeShortcuts = allTools.filter {
                        it.route in setOf(
                            Routes.NETWORK_DETAILS,
                            Routes.MOBILE_INFRA,
                            Routes.LAN_SCANNER,
                            Routes.DNS_LOOKUP,
                            Routes.NET_STATS,
                            Routes.URL_SHORTENER
                        )
                    }
                    val pairs = cleanHomeShortcuts.chunked(2)
                    items(pairs.size, key = { "home_sc_$it" }) { idx ->
                        val pair = pairs[idx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { entry ->
                                ToolGridCard(entry, categoryAccents[entry.categoryIndex], Modifier.weight(1f)) { onNavigate(entry.route) }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.language_title)) },
            text = {
                Column {
                    listOf("pt" to R.string.language_pt, "en" to R.string.language_en, "es" to R.string.language_es).forEach { (code, res) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showLanguageDialog = false
                                scope.launch { settingsStore.setLanguageCode(code); onLanguageChanged(code) }
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = settings.languageCode == code, onClick = {
                                showLanguageDialog = false
                                scope.launch { settingsStore.setLanguageCode(code); onLanguageChanged(code) }
                            })
                            Text(stringResource(res))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }
}

@Composable
private fun RealtimeDashboardCard(snapshot: LiveNetworkSnapshot, onOpenWifi: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenWifi),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFF4FC3F7).copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val rssi = snapshot.rssiDbm ?: -68
            val progress = ((rssi + 100f) / 70f).coerceIn(0.08f, 1f)
            Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 9.dp.toPx()
                    val pad = stroke / 2f
                    val sz = Size(size.width - stroke, size.height - stroke)
                    drawArc(color = Color(0xFF1E324F), startAngle = 140f, sweepAngle = 260f, useCenter = false, topLeft = Offset(pad, pad), size = sz, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(
                        brush = Brush.horizontalGradient(listOf(StatusRed, StatusAmber, StatusGreen)),
                        startAngle = 140f,
                        sweepAngle = 260f * progress,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = sz,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (snapshot.rssiDbm != null) "${snapshot.rssiDbm}" else "--", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("dBm", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (snapshot.isOnline) StatusGreen else StatusRed))
                    Text(if (snapshot.isWifi) snapshot.ssid else stringResource(R.string.status_mobile), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("IP local: ${snapshot.localIp}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text("Link: ${snapshot.linkSpeedMbps?.let { "$it Mbps" } ?: "--"} • ${snapshot.frequencyMhz?.let { "$it MHz" } ?: "--"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Toque para abrir o Analisador Wi-Fi completo", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun ActiveTestsPanel(onNavigate: (String) -> Unit) {
    val activeItems = listOf(
        Triple(Routes.SPEED_TEST, "Velocidade", Icons.Default.Speed),
        Triple(Routes.PING, "Ping", Icons.Default.NetworkCheck),
        Triple(Routes.VISUAL_PING, "Visual Ping", Icons.Default.Timeline),
        Triple(Routes.TRACEROUTE, "Traceroute", Icons.Default.Public)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        activeItems.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { idx, (route, title, icon) ->
                    val accent = categoryAccents[(idx + 1) % categoryAccents.size]
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onNavigate(route) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(icon, contentDescription = null, tint = accent)
                            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PassiveDataPanel(snapshot: LiveNetworkSnapshot, onNavigate: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFF90CAF9).copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Resumo passivo do dispositivo", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Status: ${if (snapshot.isOnline) "Conectado" else "Offline"} • Interface: ${if (snapshot.isWifi) "Wi-Fi" else "Dados móveis"}", style = MaterialTheme.typography.bodySmall)
            Text("IPv4 ativo: ${snapshot.localIp}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onNavigate(Routes.BACKUP_RESTORE) },
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) { Text("Backup JSON", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(10.dp)) }
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onNavigate(Routes.NET_STATS) },
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) { Text("Uso de dados", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(10.dp)) }
            }
        }
    }
}

@Composable
private fun ToolGridCard(entry: ToolEntry, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { Icon(entry.icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp)) }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(entry.titleRes), style = MaterialTheme.typography.titleMedium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(entry.subtitleRes), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
