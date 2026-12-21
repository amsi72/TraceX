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
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

private data class LiveNetworkSnapshot(
    val isOnline: Boolean,
    val isWifi: Boolean,
    val localIp: String,
    val rssiDbm: Int?,
    val linkSpeedMbps: Int?
)

private fun readNetworkSnapshot(context: Context): LiveNetworkSnapshot {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val linkProps = if (activeNetwork != null) cm.getLinkProperties(activeNetwork) else null
        val localIp = linkProps?.linkAddresses
            ?.mapNotNull { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress ?: "--"

        var rssi: Int? = null
        var speed: Int? = null
        if (isWifi) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val info = wm?.connectionInfo
            if (info != null && info.rssi > -120) {
                rssi = info.rssi
                speed = info.linkSpeed.takeIf { it > 0 }
            }
        }
        LiveNetworkSnapshot(
            isOnline = isOnline,
            isWifi = isWifi,
            localIp = localIp,
            rssiDbm = rssi,
            linkSpeedMbps = speed
        )
    }.getOrElse {
        LiveNetworkSnapshot(
            isOnline = false,
            isWifi = false,
            localIp = "--",
            rssiDbm = null,
            linkSpeedMbps = null
        )
    }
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
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val expandedDrawerCategories = remember {
        mutableStateMapOf(
            0 to true,
            1 to false,
            2 to false,
            3 to false,
            4 to false,
            5 to false
        )
    }

    val allTools = remember {
        listOf(
            // 0: Network & Wi-Fi
            ToolEntry(Routes.NETWORK_DETAILS, R.string.tool_network_details, R.string.tool_network_details_sub, Icons.Default.Info, 0),
            ToolEntry(Routes.WIFI_ANALYZER, R.string.tool_wifi_analyzer, R.string.tool_wifi_analyzer_sub, Icons.Default.Wifi, 0),
            ToolEntry(Routes.LAN_SCANNER, R.string.tool_lan_scanner, R.string.tool_lan_scanner_sub, Icons.Default.Computer, 0),
            ToolEntry(Routes.SUBNET_SCANNER, R.string.tool_subnet_scanner, R.string.tool_subnet_scanner_sub, Icons.Default.Radar, 0),
            ToolEntry(Routes.UPNP_SCAN, R.string.tool_upnp, R.string.tool_upnp_sub, Icons.Default.Router, 0),
            ToolEntry(Routes.BONJOUR_SCAN, R.string.tool_bonjour, R.string.tool_bonjour_sub, Icons.Default.Dns, 0),
            ToolEntry(Routes.ROUTER_CONFIG, R.string.tool_router_config, R.string.tool_router_config_sub, Icons.Default.Settings, 0),
            ToolEntry(Routes.IP_LOOKUP, R.string.tool_ip_lookup, R.string.tool_ip_lookup_sub, Icons.Default.Public, 0),
            ToolEntry(Routes.MAC_LOOKUP, R.string.tool_mac_lookup, R.string.tool_mac_lookup_sub, Icons.Default.Storage, 0),
            ToolEntry(Routes.HOST_CONVERTER, R.string.tool_host_converter, R.string.tool_host_converter_sub, Icons.Default.Link, 0),

            // 1: Network & DNS Tools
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

            // 2: Speed & Stats
            ToolEntry(Routes.SPEED_TEST, R.string.tool_speed_test, R.string.tool_speed_test_sub, Icons.Default.Speed, 2),
            ToolEntry(Routes.IPERF3, R.string.tool_iperf3, R.string.tool_iperf3_sub, Icons.Default.NetworkCheck, 2),
            ToolEntry(Routes.NET_STATS, R.string.tool_net_stats, R.string.tool_net_stats_sub, Icons.Default.Storage, 2),

            // 3: Remote Access & Files
            ToolEntry(Routes.WOL, R.string.tool_wol, R.string.tool_wol_sub, Icons.Default.PowerSettingsNew, 3),
            ToolEntry(Routes.SSH, R.string.tool_ssh, R.string.tool_ssh_sub, Icons.Default.Terminal, 3),
            ToolEntry(Routes.TELNET, R.string.tool_telnet, R.string.tool_telnet_sub, Icons.Default.Terminal, 3),
            ToolEntry(Routes.FTP_CLIENT, R.string.tool_ftp_client, R.string.tool_ftp_client_sub, Icons.Default.Folder, 3),
            ToolEntry(Routes.FTP_SERVER, R.string.tool_ftp_server, R.string.tool_ftp_server_sub, Icons.Default.Storage, 3),

            // 4: Dev Utilities
            ToolEntry(Routes.URL_CODEC, R.string.tool_url_codec, R.string.tool_url_codec_sub, Icons.Default.Link, 4),
            ToolEntry(Routes.BASE64_CODEC, R.string.tool_base64, R.string.tool_base64_sub, Icons.Default.Code, 4),
            ToolEntry(Routes.HEX_CODEC, R.string.tool_hex, R.string.tool_hex_sub, Icons.Default.Code, 4),
            ToolEntry(Routes.HASH_GEN, R.string.tool_hash, R.string.tool_hash_sub, Icons.Default.Security, 4),
            ToolEntry(Routes.UUID_GEN, R.string.tool_uuid, R.string.tool_uuid_sub, Icons.Default.Key, 4),
            ToolEntry(Routes.PASSWORD_GEN, R.string.tool_password, R.string.tool_password_sub, Icons.Default.Key, 4),

            // 5: System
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

    val categoryTitles = listOf(
        R.string.cat_network,
        R.string.cat_tools,
        R.string.cat_speed,
        R.string.cat_remote,
        R.string.cat_dev,
        R.string.cat_system
    )

    val categoryIcons = listOf(
        Icons.Default.Wifi,
        Icons.Default.Dns,
        Icons.Default.Speed,
        Icons.Default.Terminal,
        Icons.Default.Code,
        Icons.Default.Settings
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier
                    .width(305.dp)
                    .fillMaxHeight(),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_about_logo),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    R.string.about_version_format,
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp)
                    ) {
                        categoryTitles.forEachIndexed { catIdx, titleRes ->
                            val isExpanded = expandedDrawerCategories[catIdx] == true
                            val itemsInCat = allTools.filter { it.categoryIndex == catIdx }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedDrawerCategories[catIdx] = !isExpanded
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = categoryIcons[catIdx],
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 24.dp, end = 12.dp, bottom = 6.dp)
                                ) {
                                    itemsInCat.forEach { entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    scope.launch { drawerState.close() }
                                                    onNavigate(entry.route)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = entry.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = stringResource(entry.titleRes),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = stringResource(R.string.menu_drawer),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Image(
                                painter = painterResource(R.drawable.ic_about_logo),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { searchVisible = !searchVisible }) {
                                Icon(
                                    imageVector = if (searchVisible) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = stringResource(R.string.action_search),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_language)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Language,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            showLanguageDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_support)) },
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_support),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onNavigate(Routes.SUPPORT)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_settings)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onNavigate(Routes.SETTINGS)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_about)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Info,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onNavigate(Routes.ABOUT)
                                        }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_home), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { onNavigate(Routes.FAVORITES) },
                        icon = { Icon(Icons.Default.Star, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_favorites), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Build, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_tools), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_system), maxLines = 1) }
                    )
                }
            }
        ) { innerPadding ->
            val filteredCategories = when (selectedTab) {
                2 -> listOf(1, 2, 3, 4)
                3 -> listOf(5)
                else -> listOf(0, 1, 2, 3, 4, 5)
            }

            val queryLower = searchQuery.trim().lowercase()

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (searchVisible) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (selectedTab == 0 && queryLower.isBlank()) {
                    item {
                        RealtimeStatusGrid(
                            snapshot = snapshot,
                            onOpenWifi = { onNavigate(Routes.WIFI_ANALYZER) },
                            onOpenDetails = { onNavigate(Routes.NETWORK_DETAILS) }
                        )
                    }
                    item {
                        QuickTestsRow(onNavigate = onNavigate)
                    }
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
                        item(key = "cat_$catIdx") {
                            Text(
                                text = stringResource(categoryTitles[catIdx]),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        val pairs = itemsInCat.chunked(2)
                        items(pairs.size, key = { idx -> "row_${catIdx}_$idx" }) { rowIdx ->
                            val pair = pairs[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { entry ->
                                    ToolGridCard(
                                        entry = entry,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onNavigate(entry.route) }
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(text = stringResource(R.string.language_title)) },
            text = {
                Column {
                    val options = listOf(
                        "pt" to stringResource(R.string.language_pt),
                        "en" to stringResource(R.string.language_en),
                        "es" to stringResource(R.string.language_es)
                    )
                    options.forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguageDialog = false
                                    scope.launch {
                                        settingsStore.setLanguageCode(code)
                                        onLanguageChanged(code)
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.languageCode == code,
                                onClick = {
                                    showLanguageDialog = false
                                    scope.launch {
                                        settingsStore.setLanguageCode(code)
                                        onLanguageChanged(code)
                                    }
                                }
                            )
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(text = stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun RealtimeStatusGrid(
    snapshot: LiveNetworkSnapshot,
    onOpenWifi: () -> Unit,
    onOpenDetails: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenWifi),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (snapshot.isWifi) stringResource(R.string.status_wifi) else stringResource(R.string.status_mobile),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (snapshot.isOnline) StatusGreen else StatusRed)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val rssi = snapshot.rssiDbm ?: -65
                val progress = ((rssi + 100f) / 70f).coerceIn(0.08f, 1f)
                val arcColor = when {
                    rssi >= -55 -> StatusGreen
                    rssi >= -75 -> StatusAmber
                    else -> StatusRed
                }
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 9.dp.toPx()
                        val pad = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        drawArc(
                            color = Color(0xFF1E324F),
                            startAngle = 140f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = arcColor,
                            startAngle = 140f,
                            sweepAngle = 260f * progress,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (snapshot.rssiDbm != null) "${snapshot.rssiDbm}" else "--",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "dBm",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = if (snapshot.linkSpeedMbps != null) "${snapshot.linkSpeedMbps} Mbps" else stringResource(R.string.status_signal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenDetails),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (snapshot.isOnline) stringResource(R.string.status_online) else stringResource(R.string.status_offline),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (snapshot.isOnline) StatusGreen else StatusRed
                )
                Text(
                    text = stringResource(R.string.status_local_ip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = snapshot.localIp,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.tool_network_details),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTestsRow(onNavigate: (String) -> Unit) {
    val quickItems = listOf(
        Triple(Routes.SPEED_TEST, R.string.tool_speed_test, Icons.Default.Speed),
        Triple(Routes.PING, R.string.tool_ping, Icons.Default.NetworkCheck),
        Triple(Routes.WIFI_ANALYZER, R.string.tool_wifi_analyzer, Icons.Default.Wifi),
        Triple(Routes.TRACEROUTE, R.string.tool_traceroute, Icons.Default.Public)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.quick_tests_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickItems.forEach { (route, titleRes, icon) ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigate(route) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(titleRes),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGridCard(
    entry: ToolEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(entry.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(entry.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
