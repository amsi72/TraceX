package com.tracex.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXTopBar

@Composable
fun ToolsHubScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val itemsList = listOf(
        R.string.tool_wifi_analyzer to "wifi_analyze",
        R.string.tool_lan_scanner to "lan_scan",
        R.string.tool_subnet_scan to "subnet_scan",
        R.string.tool_upnp to "upnp_scan",
        R.string.tool_bonjour to "bonjour_scan",
        R.string.tool_network_details to "network_details",
        R.string.tool_ip_lookup to "ip_lookup",
        R.string.tool_mac_lookup to "mac_lookup",
        R.string.tool_host_converter to "host_converter",
        R.string.tool_ping to "ping",
        R.string.tool_visual_ping to "visual_ping",
        R.string.tool_traceroute to "traceroute",
        R.string.tool_port_scanner to "port_scan",
        R.string.tool_dns_tools to "dns_tools",
        R.string.tl2_dns_rep_title to "dns_reputation",
        R.string.tool_whois to "whois",
        R.string.tool_ip_calc to "ip_calc",
        R.string.tool_web_crawler to "web_crawler",
        R.string.tool_iperf3 to "iperf3",
        R.string.tool_speed_test to "speed_test",
        R.string.tool_net_stats to "net_stats",
        R.string.tool_remote_access to "remote_hub",
        R.string.tool_dev_utils to "dev_utils"
    )
    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.section_tools), onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(itemsList) { (resId, route) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .clickable { onNavigate(route) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(resId), fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
