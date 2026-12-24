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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tracex.app.R
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.engine.LanHostResult
import com.tracex.app.engine.LanScanProgress
import com.tracex.app.engine.LanScannerEngine
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.shizuku.ShizukuManager
import com.tracex.app.shizuku.ShizukuStatus
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusAmber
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
    onNavigate: (String) -> Unit = {},
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val lanEngine = remember { LanScannerEngine(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(initialTab) } // 0 = LAN, 1 = CIDR
    var cidrInput by remember { mutableStateOf("192.168.1.0/24") }
    var progress by remember { mutableStateOf<LanScanProgress?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var query by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var selectedHost by remember { mutableStateOf<LanHostResult?>(null) }
    val historyDevices by db.lanDeviceDao().observeAll().collectAsState(initial = emptyList())
    val shizukuStatus by ShizukuManager.status.collectAsState()
    var prevShizukuStatus by remember { mutableStateOf(shizukuStatus) }

    fun startLanScan() {
        scanJob?.cancel()
        scanJob = scope.launch {
            val d = netEngine.collectDetails(false)
            val ip = d.wifiInterface.ipv4.takeIf { it != "N/A" } ?: "192.168.1.10"
            val gw = d.wifiInterface.gateway.takeIf { it != "N/A" } ?: ip.substringBeforeLast(".") + ".1"
            cidrInput = "${ip.substringBeforeLast(".")}.0/24"
            lanEngine.scanSubnetFlow(ip, gw, d.wifiBssid).collect { p ->
                progress = p
            }
        }
    }

    fun startCidrScan() {
        scanJob?.cancel()
        scanJob = scope.launch {
            val d = netEngine.collectDetails(false)
            val ip = d.wifiInterface.ipv4.takeIf { it != "N/A" } ?: ""
            val gw = d.wifiInterface.gateway.takeIf { it != "N/A" } ?: ""
            lanEngine.scanCidrFlow(cidrInput, ip, gw, d.wifiBssid).collect { p ->
                progress = p
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        ShizukuManager.init(context)
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuManager.refreshStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(shizukuStatus) {
        if (shizukuStatus == ShizukuStatus.READY && prevShizukuStatus != ShizukuStatus.READY && activeTab == 0) {
            startLanScan()
        }
        prevShizukuStatus = shizukuStatus
    }

    LaunchedEffect(Unit) {
        ShizukuManager.init(context)
        if (activeTab == 0) startLanScan()
    }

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
                TargetHostHolder.set(host.ip)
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
                        IconButton(onClick = {
                            if (isScanning) scanJob?.cancel()
                            else if (activeTab == 0) startLanScan() else startCidrScan()
                        }) {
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
                    // Shizuku status banner for guaranteed full MAC discovery on Android 11–17
                    ShizukuLanBanner(
                        status = shizukuStatus,
                        onAuthorize = { ShizukuManager.requestPermission() },
                        onOpenShizuku = { ShizukuManager.openShizukuAppOrStore(context) }
                    )

                    // Unified 2-tab pill strip: Rede Local | Sub-rede CIDR
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(stringResource(R.string.lan_tab_local), stringResource(R.string.lan_tab_cidr)).forEachIndexed { idx, lbl ->
                            val sel = activeTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { activeTab = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (activeTab == 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = cidrInput,
                                onValueChange = { cidrInput = sanitizeHostInput(it) },
                                label = { Text(stringResource(R.string.cidr_hint)) },
                                singleLine = true,
                                keyboardOptions = uriKeyboardOptions(),
                                colors = traceXOutlinedTextFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { if (isScanning) scanJob?.cancel() else startCidrScan() },
                                colors = traceXPrimaryButtonColors()
                            ) {
                                Text(if (isScanning) stringResource(R.string.stop) else stringResource(R.string.start))
                            }
                        }
                    }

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
private fun ShizukuLanBanner(
    status: ShizukuStatus,
    onAuthorize: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    when (status) {
        ShizukuStatus.READY -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StatusGreen.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .border(1.dp, StatusGreen.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.shizuku_lan_active),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusGreen
                )
            }
        }

        ShizukuStatus.NEEDS_PERMISSION -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.shizuku_lan_authorize_desc),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onAuthorize,
                    colors = traceXPrimaryButtonColors()
                ) {
                    Text(stringResource(R.string.shizuku_authorize), fontSize = 11.sp, color = Color.White)
                }
            }
        }

        ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StatusAmber.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .border(1.dp, StatusAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(
                        if (status == ShizukuStatus.NOT_RUNNING) R.string.shizuku_lan_start_desc
                        else R.string.shizuku_lan_install_desc
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onOpenShizuku,
                    colors = traceXOutlinedButtonColors()
                ) {
                    Text(
                        text = stringResource(
                            if (status == ShizukuStatus.NOT_RUNNING) R.string.shizuku_open
                            else R.string.shizuku_install
                        ),
                        fontSize = 11.sp
                    )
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
    LanScanScreen(onBack = onBack, onNavigate = onNavigate, initialTab = 1)
}

@Composable
private fun LanHostCard(host: LanHostResult, onClick: () -> Unit) {
    val hasRealMac = host.mac.contains(":")
    val macDisplay = if (hasRealMac) host.mac else stringResource(R.string.lan_mac_restricted)
    val macColor = if (hasRealMac) StatusGreen else StatusAmber

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (host.hostname.isNotBlank()) {
                Text(host.hostname, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(
                text = "${host.ip}  •  ${host.latencyMs} ms",
                fontWeight = if (host.hostname.isBlank()) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary
            )
            // MAC ALWAYS DISPLAYED ON EVERY DEVICE
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "MAC: $macDisplay",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = macColor
                )
            }
            Text(
                text = if (host.vendor != "N/D") host.vendor else host.macSource,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (host.isGateway) LanBadge("G", StatusOrange)
                if (host.hasWeb) LanBadge("W", MaterialTheme.colorScheme.primary)
                if (host.hasBonjour) LanBadge("B", Color(0xFF8D6E63))
                if (host.hasIpv6) LanBadge("6", StatusPurple)
                if (host.respondedPing) LanBadge("P", StatusGreen)
            }
            if (host.openPorts.isNotEmpty()) {
                Text(
                    text = host.openPorts.take(3).joinToString(","),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val hasRealMac = host.mac.contains(":")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(host.hostname.ifBlank { host.ip }, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("IP", host.ip)
                DetailRow("MAC", if (hasRealMac) host.mac else stringResource(R.string.lan_mac_restricted))
                DetailRow(stringResource(R.string.lan_mac_source), host.macSource)
                DetailRow(stringResource(R.string.wifi_vendor), host.vendor)
                DetailRow(stringResource(R.string.label_latency), "${host.latencyMs} ms")
                DetailRow(stringResource(R.string.lan_open_ports), host.openPorts.joinToString(", ").ifBlank { "N/A" })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onNavigate("ping") },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.tool_ping), fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { onNavigate("port_scan") },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.tool_port_scanner), fontSize = 12.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (host.hasWeb) {
                        OutlinedButton(
                            onClick = onOpenWeb,
                            colors = traceXOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.lan_open_web), fontSize = 12.sp) }
                    }
                    OutlinedButton(
                        onClick = onSaveFavorite,
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.fav_save), fontSize = 12.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun LanBadge(letter: String, bg: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .background(bg, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}
