package com.tracex.app.ui.network

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.LanHostResult
import com.tracex.app.engine.LanScanProgress
import com.tracex.app.engine.LanScannerEngine
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.StatusPurple
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun LanScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val lanEngine = remember { LanScannerEngine(context) }
    val scope = rememberCoroutineScope()

    var progress by remember { mutableStateOf<LanScanProgress?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var query by remember { mutableStateOf("") }

    fun startScan() {
        scanJob?.cancel()
        scanJob = scope.launch {
            val d = netEngine.collectDetails(false)
            val ip = d.wifiInterface.ipv4.takeIf { it != "N/A" } ?: "192.168.1.10"
            val gw = d.wifiInterface.gateway.takeIf { it != "N/A" } ?: ip.substringBeforeLast(".") + ".1"
            lanEngine.scanSubnetFlow(ip, gw, d.wifiBssid).collect { p ->
                progress = p
            }
        }
    }

    val isScanning = scanJob?.isActive == true
    val hosts = progress?.hosts.orEmpty().filter { h ->
        query.isBlank() ||
            h.ip.contains(query, ignoreCase = true) ||
            h.hostname.contains(query, ignoreCase = true) ||
            h.vendor.contains(query, ignoreCase = true) ||
            h.mac.contains(query, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_lan_scanner),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { if (isScanning) scanJob?.cancel() else startScan() }) {
                        Icon(if (isScanning) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isScanning && progress != null) {
                val p = progress!!
                val frac = ((p.totalCount - p.remainingCount).toFloat() / p.totalCount.coerceAtLeast(1)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.lan_filter_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = stringResource(R.string.lan_current_ip, progress?.currentIp ?: "--", hosts.size),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isScanning) stringResource(R.string.lan_remaining, progress?.remainingCount ?: 0) else stringResource(R.string.ready),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(hosts, key = { it.ip }) { host ->
                        LanHostCard(host = host, onOpenWeb = {
                            val scheme = if (host.openPorts.contains(443)) "https" else "http"
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("$scheme://${host.ip}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun LanHostCard(host: LanHostResult, onOpenWeb: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable(enabled = host.hasWeb, onClick = onOpenWeb)
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (host.hostname.isNotBlank()) {
                Text(host.hostname, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(host.ip, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Text(host.vendor, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (host.openPorts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lan_ports, host.openPorts.joinToString(", ")),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(host.mac, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (host.isGateway) BadgeTag("G", StatusOrange)
                if (host.hasWeb) BadgeTag("W", MaterialTheme.colorScheme.primary)
                if (host.hasBonjour) BadgeTag("B", Color(0xFF8D6E63))
                if (host.hasIpv6) BadgeTag("6", StatusPurple)
                if (host.respondedPing) BadgeTag("P", StatusGreen)
            }
        }
    }
}

@Composable
private fun BadgeTag(letter: String, bg: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .background(bg, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
