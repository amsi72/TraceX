package com.tracex.app.ui.network

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.engine.LanHostResult
import com.tracex.app.engine.LanScanProgress
import com.tracex.app.engine.LanScannerEngine
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.StatusPurple
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LanScanScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val lanEngine = remember { LanScannerEngine(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var progress by remember { mutableStateOf<LanScanProgress?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var query by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var selectedHost by remember { mutableStateOf<LanHostResult?>(null) }
    val historyDevices by db.lanDeviceDao().observeAll().collectAsState(initial = emptyList())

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

    LaunchedEffect(Unit) { startScan() }

    val isScanning = scanJob?.isActive == true
    val hosts = progress?.hosts.orEmpty().filter { h ->
        query.isBlank() ||
            h.ip.contains(query, ignoreCase = true) ||
            h.hostname.contains(query, ignoreCase = true) ||
            h.vendor.contains(query, ignoreCase = true) ||
            h.mac.contains(query, ignoreCase = true)
    }

    selectedHost?.let { host ->
        LanHostDetailDialog(
            host = host,
            onDismiss = { selectedHost = null },
            onOpenWeb = {
                val scheme = if (host.openPorts.contains(443)) "https" else "http"
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("$scheme://${host.ip}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            onSaveFavorite = {
                scope.launch {
                    db.favoriteHostDao().insert(
                        FavoriteHostEntity(
                            label = host.hostname.ifBlank { host.ip },
                            host = host.ip,
                            port = host.openPorts.firstOrNull() ?: 80
                        )
                    )
                    Toast.makeText(context, context.getString(R.string.fav_save), Toast.LENGTH_SHORT).show()
                }
            },
            onNavigate = { route ->
                selectedHost = null
                onNavigate(route)
            }
        )
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(if (showHistory) R.string.nav_history else R.string.tool_lan_scanner),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showHistory = !showHistory }) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.nav_history))
                    }
                    if (!showHistory) {
                        IconButton(onClick = { if (isScanning) scanJob?.cancel() else startScan() }) {
                            Icon(if (isScanning) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                        }
                    } else if (historyDevices.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { db.lanDeviceDao().clearAll() } }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (showHistory) {
            val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(historyDevices, key = { it.macOrIp }) { dev ->
                    SectionCard(dev.hostname.ifBlank { dev.ip }) {
                        DetailRow("IP", dev.ip)
                        DetailRow("MAC", dev.macOrIp)
                        DetailRow(stringResource(R.string.wifi_vendor), dev.vendor)
                        DetailRow(stringResource(R.string.label_last), fmt.format(Date(dev.lastSeen)))
                    }
                }
            }
        } else {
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
                            LanHostCard(host = host, onClick = { selectedHost = host })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubnetScanScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lanEngine = remember { LanScannerEngine(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()
    var cidr by remember { mutableStateOf("192.168.1.0/24") }
    var progress by remember { mutableStateOf<LanScanProgress?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var selectedHost by remember { mutableStateOf<LanHostResult?>(null) }
    val isScanning = scanJob?.isActive == true

    selectedHost?.let { host ->
        LanHostDetailDialog(
            host = host,
            onDismiss = { selectedHost = null },
            onOpenWeb = {
                val scheme = if (host.openPorts.contains(443)) "https" else "http"
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$scheme://${host.ip}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
            onSaveFavorite = {
                scope.launch {
                    db.favoriteHostDao().insert(FavoriteHostEntity(label = host.hostname.ifBlank { host.ip }, host = host.ip))
                }
            },
            onNavigate = { route ->
                selectedHost = null
                onNavigate(route)
            }
        )
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_subnet_scan), onBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = cidr,
                onValueChange = { cidr = it },
                label = { Text("CIDR (ex: 192.168.1.0/24)") },
                singleLine = true,
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (isScanning) {
                        scanJob?.cancel()
                    } else {
                        scanJob = scope.launch {
                            lanEngine.scanCidrFlow(cidr = cidr).collect { progress = it }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isScanning) stringResource(R.string.stop) else stringResource(R.string.start))
            }
            if (isScanning && progress != null) {
                val p = progress!!
                val frac = ((p.totalCount - p.remainingCount).toFloat() / p.totalCount.coerceAtLeast(1)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(progress?.hosts.orEmpty(), key = { it.ip }) { host ->
                    LanHostCard(host = host, onClick = { selectedHost = host })
                }
            }
        }
    }
}

@Composable
private fun LanHostDetailDialog(
    host: LanHostResult,
    onDismiss: () -> Unit,
    onOpenWeb: () -> Unit,
    onSaveFavorite: () -> Unit,
    onNavigate: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(host.hostname.ifBlank { host.ip }, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("IP", host.ip)
                DetailRow("MAC", host.mac)
                DetailRow(stringResource(R.string.wifi_vendor), host.vendor)
                if (host.openPorts.isNotEmpty()) {
                    DetailRow("Ports", host.openPorts.joinToString(", "))
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onNavigate("ping") }, colors = traceXOutlinedButtonColors(), modifier = Modifier.weight(1f)) {
                        Text("Ping", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onNavigate("port_scan") }, colors = traceXOutlinedButtonColors(), modifier = Modifier.weight(1f)) {
                        Text("Ports", fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (host.hasWeb) {
                        Button(onClick = onOpenWeb, colors = traceXPrimaryButtonColors(), modifier = Modifier.weight(1f)) {
                            Text("Web", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(onClick = onSaveFavorite, colors = traceXOutlinedButtonColors(), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.save), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun LanHostCard(host: LanHostResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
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
