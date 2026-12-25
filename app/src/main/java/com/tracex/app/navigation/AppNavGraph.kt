package com.tracex.app.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tracex.app.ui.dev.DevToolsScreen
import com.tracex.app.ui.home.HomeScreen
import com.tracex.app.ui.network.BonjourScanScreen
import com.tracex.app.ui.network.CoverageMonitorScreen
import com.tracex.app.ui.network.DiscoveryHubScreen
import com.tracex.app.ui.network.HostIpConverterScreen
import com.tracex.app.ui.network.IpLookupScreen
import com.tracex.app.ui.network.IpToolsHubScreen
import com.tracex.app.ui.network.LanScanScreen
import com.tracex.app.ui.network.MacLookupScreen
import com.tracex.app.ui.network.NetworkDetailsScreen
import com.tracex.app.ui.network.RouterConfigScreen
import com.tracex.app.ui.network.SubnetScanScreen
import com.tracex.app.ui.network.UpnpScanScreen
import com.tracex.app.ui.network.WifiAnalyzeScreen
import com.tracex.app.ui.remote.RemoteHubScreen
import com.tracex.app.ui.system.AboutScreen
import com.tracex.app.ui.system.DocumentationScreen
import com.tracex.app.ui.system.FavoriteHostsScreen
import com.tracex.app.ui.system.LicensesScreen
import com.tracex.app.ui.system.PermissionsScreen
import com.tracex.app.ui.system.PolicyWebViewScreen
import com.tracex.app.ui.system.SettingsScreen
import com.tracex.app.ui.system.ShortcutManagerScreen
import com.tracex.app.ui.system.SupportScreen
import com.tracex.app.ui.tools.DnsToolsScreen
import com.tracex.app.ui.tools.IpCalcScreen
import com.tracex.app.ui.tools.Iperf3Screen
import com.tracex.app.ui.tools.NetStatsScreen
import com.tracex.app.ui.tools.PingScreen
import com.tracex.app.ui.tools.PortScanScreen
import com.tracex.app.ui.tools.SpeedTestScreen
import com.tracex.app.ui.tools.ToolsHubScreen
import com.tracex.app.ui.tools.TracerouteScreen
import com.tracex.app.ui.tools.VisualPingScreen
import com.tracex.app.ui.tools.WebCrawlerScreen
import com.tracex.app.ui.tools.WebVideoTestScreen
import com.tracex.app.ui.tools.WhoisScreen

@Composable
fun AppNavGraph(
    startRoute: String = "home",
    externalRoute: String? = null,
    onConsumeExternalRoute: () -> Unit = {},
    onChangeLanguage: (String) -> Unit
) {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val safeNavigate: (String) -> Unit = { target ->
        runCatching {
            nav.navigate(target) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(externalRoute) {
        if (!externalRoute.isNullOrBlank()) {
            safeNavigate(externalRoute)
            onConsumeExternalRoute()
        }
    }

    NavHost(navController = nav, startDestination = startRoute) {
        composable("home") {
            HomeScreen(onNavigate = safeNavigate, onChangeLanguage = onChangeLanguage)
        }
        composable("permissions") { PermissionsScreen(onBack = back) }
        composable("tools_hub") {
            ToolsHubScreen(onBack = back, onNavigate = safeNavigate)
        }
        composable("wifi_analyze") { WifiAnalyzeScreen(onBack = back) }
        composable("coverage_monitor") { CoverageMonitorScreen(onBack = back) }
        composable("lan_scan") { LanScanScreen(onBack = back, onNavigate = safeNavigate) }
        composable("subnet_scan") { SubnetScanScreen(onBack = back, onNavigate = safeNavigate) }
        composable("discovery_hub") { DiscoveryHubScreen(onBack = back, initialTab = 0) }
        composable("bluetooth_scan") { DiscoveryHubScreen(onBack = back, initialTab = 2) }
        composable("upnp_scan") { UpnpScanScreen(onBack = back) }
        composable("bonjour_scan") { BonjourScanScreen(onBack = back) }
        composable("network_details") {
            NetworkDetailsScreen(
                onBack = back,
                onOpenRouter = { gw ->
                    val safeGw = gw.trim().takeIf { it.isNotBlank() && it != "N/A" && it != "0.0.0.0" } ?: "192.168.1.1"
                    safeNavigate("router/${Uri.encode(safeGw)}")
                },
                onNavigate = safeNavigate
            )
        }
        composable("router") {
            RouterConfigScreen(gatewayIp = "192.168.1.1", onBack = back)
        }
        composable("router/{gw}") { entry ->
            val raw = entry.arguments?.getString("gw")?.let { Uri.decode(it) } ?: "192.168.1.1"
            RouterConfigScreen(gatewayIp = raw, onBack = back)
        }
        composable("ip_tools_hub") { IpToolsHubScreen(onBack = back) }
        composable("ip_lookup") { IpLookupScreen(onBack = back) }
        composable("mac_lookup") { MacLookupScreen(onBack = back) }
        composable("host_converter") { HostIpConverterScreen(onBack = back) }
        composable("ping") { PingScreen(onBack = back) }
        composable("visual_ping") { VisualPingScreen(onBack = back) }
        composable("traceroute") { TracerouteScreen(onBack = back) }
        composable("port_scan") { PortScanScreen(onBack = back) }
        composable("speed_test") { SpeedTestScreen(onBack = back, initialShowHistory = false) }
        composable("speed_test_history") { SpeedTestScreen(onBack = back, initialShowHistory = true) }
        composable("web_video_test") { WebVideoTestScreen(onBack = back, initialTab = 0) }
        composable("web_video_test/{tab}") { entry ->
            val tabIdx = entry.arguments?.getString("tab")?.toIntOrNull() ?: 0
            WebVideoTestScreen(onBack = back, initialTab = tabIdx)
        }
        composable("dns_tools") { DnsToolsScreen(onBack = back) }
        composable("dns_reputation") { com.tracex.app.ui.tools.DnsReputationScreen(onBack = back) }
        composable("whois") { WhoisScreen(onBack = back) }
        composable("ip_calc") { IpCalcScreen(onBack = back) }
        composable("web_crawler") { WebCrawlerScreen(onBack = back) }
        composable("iperf3") { Iperf3Screen(onBack = back) }
        composable("net_stats") { NetStatsScreen(onBack = back) }
        composable("remote_hub") { RemoteHubScreen(onBack = back) }
        composable("dev_utils") { DevToolsScreen(onBack = back) }
        composable("favorites") { FavoriteHostsScreen(onBack = back, onNavigate = safeNavigate) }
        composable("shortcuts") { ShortcutManagerScreen(onBack = back, onNavigate = safeNavigate) }
        composable("docs") { DocumentationScreen(onBack = back) }
        composable("licenses") { LicensesScreen(onBack = back) }
        composable("policy") {
            PolicyWebViewScreen(
                url = "https://github.com/amsi72/TraceX/blob/main/PRIVACY.md",
                onBack = back
            )
        }
        composable("settings") {
            SettingsScreen(onBack = back, onChangeLanguage = onChangeLanguage, onNavigate = safeNavigate)
        }
        composable("support") { SupportScreen(onClose = back) }
        composable("about") {
            AboutScreen(
                onClose = back,
                onOpenPrivacyPolicy = { safeNavigate("policy") }
            )
        }
    }
}
