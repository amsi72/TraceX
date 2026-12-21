package com.tracex.app.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tracex.app.TraceXApp
import com.tracex.app.data.backup.BackupRestoreManager
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.ui.dev.Base64CodecScreen
import com.tracex.app.ui.dev.HashGeneratorScreen
import com.tracex.app.ui.dev.HexCodecScreen
import com.tracex.app.ui.dev.PasswordGeneratorScreen
import com.tracex.app.ui.dev.UrlCodecScreen
import com.tracex.app.ui.dev.UrlShortenerScreen
import com.tracex.app.ui.network.MobileInfraScreen
import com.tracex.app.ui.dev.UuidGeneratorScreen
import com.tracex.app.ui.home.HomeScreen
import com.tracex.app.ui.network.BonjourScanScreen
import com.tracex.app.ui.network.HostIpConverterScreen
import com.tracex.app.ui.network.IpLookupScreen
import com.tracex.app.ui.network.LanScanScreen
import com.tracex.app.ui.network.MacLookupScreen
import com.tracex.app.ui.network.NetworkDetailsScreen
import com.tracex.app.ui.network.RouterConfigScreen
import com.tracex.app.ui.network.SubnetScanScreen
import com.tracex.app.ui.network.UpnpScanScreen
import com.tracex.app.ui.network.WifiAnalyzeScreen
import com.tracex.app.ui.remote.FtpClientScreen
import com.tracex.app.ui.remote.FtpServerScreen
import com.tracex.app.ui.remote.SshScreen
import com.tracex.app.ui.remote.TelnetScreen
import com.tracex.app.ui.remote.WolScreen
import com.tracex.app.ui.system.AboutScreen
import com.tracex.app.ui.system.BackupRestoreScreen
import com.tracex.app.ui.system.DocumentationScreen
import com.tracex.app.ui.system.FavoriteHostsScreen
import com.tracex.app.ui.system.LicensesScreen
import com.tracex.app.ui.system.PolicyWebViewScreen
import com.tracex.app.ui.system.SettingsScreen
import com.tracex.app.ui.system.ShortcutManagerScreen
import com.tracex.app.ui.system.SupportScreen
import com.tracex.app.ui.tools.DmarcLookupScreen
import com.tracex.app.ui.tools.DnsAuditScreen
import com.tracex.app.ui.tools.DnsChangerScreen
import com.tracex.app.ui.tools.DnsLookupScreen
import com.tracex.app.ui.tools.DnsPropagationScreen
import com.tracex.app.ui.tools.IpCalcScreen
import com.tracex.app.ui.tools.Iperf3Screen
import com.tracex.app.ui.tools.NetStatsScreen
import com.tracex.app.ui.tools.PingScreen
import com.tracex.app.ui.tools.PortScanScreen
import com.tracex.app.ui.tools.SpeedTestScreen
import com.tracex.app.ui.tools.TracerouteScreen
import com.tracex.app.ui.tools.VisualPingScreen
import com.tracex.app.ui.tools.WebCrawlerScreen
import com.tracex.app.ui.tools.WhoisScreen

object Routes {
    const val HOME = "home"

    // Phase 2 - Local Diagnostics & Wi-Fi 360
    const val NETWORK_DETAILS = "network/details"
    const val WIFI_ANALYZER = "network/wifi"
    const val MOBILE_INFRA = "network/mobile_infra"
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
    const val URL_SHORTENER = "dev/url_shortener"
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

        // Phase 1 - System
        composable(Routes.SUPPORT) { SupportScreen(onClose = { navController.popBackStack() }) }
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
            FavoriteHostsScreen(dao = app.database.favoriteHostDao(), onBack = { navController.popBackStack() })
        }
        composable(Routes.SHORTCUTS) { ShortcutManagerScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.BACKUP_RESTORE) {
            BackupRestoreScreen(manager = backupManager, onBack = { navController.popBackStack() })
        }
        composable(Routes.DOCUMENTATION) { DocumentationScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.LICENSES) { LicensesScreen(onBack = { navController.popBackStack() }) }
        composable(
            route = Routes.POLICY_WEBVIEW,
            arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "https://github.com/amsi72/TraceX/blob/main/PRIVACY.md" })
        ) { backStackEntry ->
            val url = backStackEntry.arguments?.getString("url")
                ?: "https://github.com/amsi72/TraceX/blob/main/PRIVACY.md"
            PolicyWebViewScreen(url = url, onBack = { navController.popBackStack() })
        }

        // Phase 2 - Local Diagnostics & Wi-Fi 360
        composable(Routes.NETWORK_DETAILS) { NetworkDetailsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.WIFI_ANALYZER) { WifiAnalyzeScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.MOBILE_INFRA) { MobileInfraScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.LAN_SCANNER) {
            LanScanScreen(lanDeviceDao = app.database.lanDeviceDao(), onBack = { navController.popBackStack() })
        }
        composable(Routes.SUBNET_SCANNER) { SubnetScanScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.UPNP_SCAN) { UpnpScanScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.BONJOUR_SCAN) { BonjourScanScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.ROUTER_CONFIG) { RouterConfigScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.IP_LOOKUP) { IpLookupScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.MAC_LOOKUP) { MacLookupScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.HOST_CONVERTER) { HostIpConverterScreen(onBack = { navController.popBackStack() }) }

        // Phase 3 - Network Tools, DNS & Speed
        composable(Routes.PING) { PingScreen(settings = settings, onBack = { navController.popBackStack() }) }
        composable(Routes.VISUAL_PING) { VisualPingScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TRACEROUTE) { TracerouteScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DNS_LOOKUP) { DnsLookupScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DNS_AUDIT) { DnsAuditScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DMARC_LOOKUP) { DmarcLookupScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DNS_PROPAGATION) { DnsPropagationScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DNS_CHANGER) { DnsChangerScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.WEB_CRAWLER) { WebCrawlerScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.WHOIS) { WhoisScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PORT_SCANNER) { PortScanScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.IP_CALC) { IpCalcScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SPEED_TEST) {
            SpeedTestScreen(speedRecordDao = app.database.speedRecordDao(), onBack = { navController.popBackStack() })
        }
        composable(Routes.IPERF3) { Iperf3Screen(onBack = { navController.popBackStack() }) }
        composable(Routes.NET_STATS) { NetStatsScreen(onBack = { navController.popBackStack() }) }

        // Phase 4 - Remote Access
        composable(Routes.WOL) { WolScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SSH) { SshScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TELNET) { TelnetScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.FTP_CLIENT) { FtpClientScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.FTP_SERVER) { FtpServerScreen(onBack = { navController.popBackStack() }) }

        // Phase 5 - Dev Utilities
        composable(Routes.URL_CODEC) { UrlCodecScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.URL_SHORTENER) { UrlShortenerScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.BASE64_CODEC) { Base64CodecScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.HEX_CODEC) { HexCodecScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.HASH_GEN) { HashGeneratorScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.UUID_GEN) { UuidGeneratorScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PASSWORD_GEN) { PasswordGeneratorScreen(onBack = { navController.popBackStack() }) }
    }
}
