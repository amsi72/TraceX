package com.tracex.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tracex.app.R
import com.tracex.app.TraceXApp
import com.tracex.app.data.backup.BackupRestoreManager
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.home.HomeScreen
import com.tracex.app.ui.system.AboutScreen
import com.tracex.app.ui.system.BackupRestoreScreen
import com.tracex.app.ui.system.DocumentationScreen
import com.tracex.app.ui.system.FavoriteHostsScreen
import com.tracex.app.ui.system.LicensesScreen
import com.tracex.app.ui.system.PolicyWebViewScreen
import com.tracex.app.ui.system.SettingsScreen
import com.tracex.app.ui.system.ShortcutManagerScreen
import com.tracex.app.ui.system.SupportScreen

object Routes {
    const val HOME = "home"

    // Phase 2 - Local Diagnostics & Wi-Fi 360
    const val NETWORK_DETAILS = "network/details"
    const val WIFI_ANALYZER = "network/wifi"
    const val LAN_SCANNER = "network/lan"
    const val SUBNET_SCANNER = "network/subnet"
    const val UPNP_SCAN = "network/upnp"
    const val BONJOUR_SCAN = "network/bonjour"
    const val ROUTER_CONFIG = "network/router"
    const val IP_LOOKUP = "network/ip_lookup"
    const val MAC_LOOKUP = "network/mac_lookup"
    const val HOST_CONVERTER = "network/host_converter"

    // Phase 3 - Tools, DNS & Speed
    const val PING = "tools/ping"
    const val VISUAL_PING = "tools/visual_ping"
    const val TRACEROUTE = "tools/traceroute"
    const val DNS_LOOKUP = "tools/dns"
    const val DNS_AUDIT = "tools/dns_audit"
    const val DMARC_LOOKUP = "tools/dmarc"
    const val DNS_PROPAGATION = "tools/dns_propagation"
    const val DNS_CHANGER = "tools/dns_changer"
    const val WEB_CRAWLER = "tools/web_crawler"
    const val WHOIS = "tools/whois"
    const val PORT_SCANNER = "tools/port_scan"
    const val IP_CALC = "tools/ip_calc"
    const val SPEED_TEST = "tools/speed"
    const val IPERF3 = "tools/iperf3"
    const val NET_STATS = "tools/net_stats"

    // Phase 4 - Remote Access
    const val WOL = "remote/wol"
    const val SSH = "remote/ssh"
    const val TELNET = "remote/telnet"
    const val FTP_CLIENT = "remote/ftp_client"
    const val FTP_SERVER = "remote/ftp_server"

    // Phase 5 - Dev Utilities
    const val URL_CODEC = "dev/url"
    const val BASE64_CODEC = "dev/base64"
    const val HEX_CODEC = "dev/hex"
    const val HASH_GEN = "dev/hash"
    const val UUID_GEN = "dev/uuid"
    const val PASSWORD_GEN = "dev/password"

    // Phase 1 - System
    const val FAVORITES = "system/favorites"
    const val SHORTCUTS = "system/shortcuts"
    const val BACKUP_RESTORE = "system/backup"
    const val DOCUMENTATION = "system/docs"
    const val LICENSES = "system/licenses"
    const val SETTINGS = "system/settings"
    const val SUPPORT = "system/support"
    const val ABOUT = "system/about"
    const val POLICY_WEBVIEW = "system/policy?url={url}"

    fun policyRoute(url: String): String = "system/policy?url=${Uri.encode(url)}"
}

@Composable
fun AppNavGraph(
    navController: NavHostController,
    app: TraceXApp,
    settings: UserSettings,
    initialRouteOverride: String?,
    onLanguageChanged: (String) -> Unit
) {
    val backupManager = remember(app) { BackupRestoreManager(app, app.database) }

    LaunchedEffect(initialRouteOverride) {
        if (!initialRouteOverride.isNullOrBlank() && initialRouteOverride != Routes.HOME) {
            runCatching { navController.navigate(initialRouteOverride) }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                settings = settings,
                settingsStore = app.settingsStore,
                onNavigate = { route -> navController.navigate(route) },
                onLanguageChanged = onLanguageChanged
            )
        }

        // Phase 1 - System Screens
        composable(Routes.SUPPORT) {
            SupportScreen(onClose = { navController.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                settings = settings,
                settingsStore = app.settingsStore,
                onOpenPrivacy = { url -> navController.navigate(Routes.policyRoute(url)) },
                onClose = { navController.popBackStack() }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                settings = settings,
                settingsStore = app.settingsStore,
                onLanguageChanged = onLanguageChanged,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.FAVORITES) {
            FavoriteHostsScreen(
                dao = app.database.favoriteHostDao(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SHORTCUTS) {
            ShortcutManagerScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.BACKUP_RESTORE) {
            BackupRestoreScreen(
                manager = backupManager,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.DOCUMENTATION) {
            DocumentationScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.LICENSES) {
            LicensesScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.POLICY_WEBVIEW,
            arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "https://github.com/amsi72/TraceX/blob/main/PRIVACY.md" })
        ) { backStackEntry ->
            val url = backStackEntry.arguments?.getString("url")
                ?: "https://github.com/amsi72/TraceX/blob/main/PRIVACY.md"
            PolicyWebViewScreen(
                url = url,
                onBack = { navController.popBackStack() }
            )
        }

        // Phase 2..5 Route Placeholders (replaced cleanly in each subsequent phase)
        val upcomingRoutes = listOf(
            Triple(Routes.NETWORK_DETAILS, R.string.tool_network_details, "Fase 2"),
            Triple(Routes.WIFI_ANALYZER, R.string.tool_wifi_analyzer, "Fase 2"),
            Triple(Routes.LAN_SCANNER, R.string.tool_lan_scanner, "Fase 2"),
            Triple(Routes.SUBNET_SCANNER, R.string.tool_subnet_scanner, "Fase 2"),
            Triple(Routes.UPNP_SCAN, R.string.tool_upnp, "Fase 2"),
            Triple(Routes.BONJOUR_SCAN, R.string.tool_bonjour, "Fase 2"),
            Triple(Routes.ROUTER_CONFIG, R.string.tool_router_config, "Fase 2"),
            Triple(Routes.IP_LOOKUP, R.string.tool_ip_lookup, "Fase 2"),
            Triple(Routes.MAC_LOOKUP, R.string.tool_mac_lookup, "Fase 2"),
            Triple(Routes.HOST_CONVERTER, R.string.tool_host_converter, "Fase 2"),
            Triple(Routes.PING, R.string.tool_ping, "Fase 3"),
            Triple(Routes.VISUAL_PING, R.string.tool_visual_ping, "Fase 3"),
            Triple(Routes.TRACEROUTE, R.string.tool_traceroute, "Fase 3"),
            Triple(Routes.DNS_LOOKUP, R.string.tool_dns_lookup, "Fase 3"),
            Triple(Routes.DNS_AUDIT, R.string.tool_dns_audit, "Fase 3"),
            Triple(Routes.DMARC_LOOKUP, R.string.tool_dmarc, "Fase 3"),
            Triple(Routes.DNS_PROPAGATION, R.string.tool_dns_propagation, "Fase 3"),
            Triple(Routes.DNS_CHANGER, R.string.tool_dns_changer, "Fase 3"),
            Triple(Routes.WEB_CRAWLER, R.string.tool_web_crawler, "Fase 3"),
            Triple(Routes.WHOIS, R.string.tool_whois, "Fase 3"),
            Triple(Routes.PORT_SCANNER, R.string.tool_port_scanner, "Fase 3"),
            Triple(Routes.IP_CALC, R.string.tool_ip_calc, "Fase 3"),
            Triple(Routes.SPEED_TEST, R.string.tool_speed_test, "Fase 3"),
            Triple(Routes.IPERF3, R.string.tool_iperf3, "Fase 3"),
            Triple(Routes.NET_STATS, R.string.tool_net_stats, "Fase 3"),
            Triple(Routes.WOL, R.string.tool_wol, "Fase 4"),
            Triple(Routes.SSH, R.string.tool_ssh, "Fase 4"),
            Triple(Routes.TELNET, R.string.tool_telnet, "Fase 4"),
            Triple(Routes.FTP_CLIENT, R.string.tool_ftp_client, "Fase 4"),
            Triple(Routes.FTP_SERVER, R.string.tool_ftp_server, "Fase 4"),
            Triple(Routes.URL_CODEC, R.string.tool_url_codec, "Fase 5"),
            Triple(Routes.BASE64_CODEC, R.string.tool_base64, "Fase 5"),
            Triple(Routes.HEX_CODEC, R.string.tool_hex, "Fase 5"),
            Triple(Routes.HASH_GEN, R.string.tool_hash, "Fase 5"),
            Triple(Routes.UUID_GEN, R.string.tool_uuid, "Fase 5"),
            Triple(Routes.PASSWORD_GEN, R.string.tool_password, "Fase 5")
        )

        upcomingRoutes.forEach { (route, titleRes, phaseLabel) ->
            composable(route) {
                PhasePendingScreen(
                    title = stringResource(titleRes),
                    phaseLabel = phaseLabel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun PhasePendingScreen(
    title: String,
    phaseLabel: String,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(title = title, onBack = onBack)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.phase_pending_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.phase_pending_desc, phaseLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
