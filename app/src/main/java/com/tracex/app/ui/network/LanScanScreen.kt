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
import androidx.compose.material.icons.filled.Edit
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
import com.tracex.app.data.db.LanDeviceEntity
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
    var editingHost by remember { mutableStateOf<LanHostResult?>(null) }
    val historyDevices by db.lanDeviceDao().observeAll().collectAsState(initial = emptyList())
    val customMetaMap = remember(historyDevices) { historyDevices.associateBy { it.macOrIp } }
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

    editingHost?.let { host ->
        val key = if (host.mac.contains(":")) host.mac else host.ip
        val existingMeta = customMetaMap[key] ?: customMetaMap[host.ip]
        EditLanDeviceDialog(
            host = host,
            initialName = existingMeta?.customName.orEmpty(),
            initialIcon = existingMeta?.customIcon ?: LanDeviceIconHelper.inferKey(host),
            onDismiss = { editingHost = null },
            onReset = {
                scope.launch {
                    db.lanDeviceDao().updateCustomMeta(key, null, null)
                    editingHost = null
                }
            },
            onSave = { newName, newIcon ->
                scope.launch {
                    val trimmed = newName.trim().ifBlank { null }
                    val existing = db.lanDeviceDao().getByKey(key)
                    if (existing != null) {
                        db.lanDeviceDao().updateCustomMeta(key, trimmed, newIcon)
                    } else {
                        db.lanDeviceDao().upsert(
                            LanDeviceEntity(
                                macOrIp = key,
                                ip = host.ip,
                                hostname = host.hostname,
                                vendor = host.vendor,
                                customName = trimmed,
                                customIcon = newIcon
                            )
                        )
                    }
                    editingHost = null
                }
            }
        )
    }

    selectedHost?.let { host ->
        val key = if (host.mac.contains(":")) host.mac else host.ip
        val meta = customMetaMap[key] ?: customMetaMap[host.ip]
        LanHostDetailDialog(
            host = host,
            customMeta = meta,
            onEdit = {
                selectedHost = null
                editingHost = host
            },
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
                            label = meta?.customName?.ifBlank { null } ?: host.hostname.ifBlank { host.ip },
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
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_lan_help_title,
                        bodyRes = R.string.v145_lan_help_body
                    )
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

                    // Unified 2-tab pill strip: Rede Local | Sub-rede CIDR (with clickable (i) info icon)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(stringResource(R.string.lan_tab_local), stringResource(R.string.lan_tab_cidr)).forEachIndexed { idx, lbl ->
                            val sel = activeTab == idx
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { activeTab = idx }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (idx == 1) {
                                    Spacer(Modifier.size(4.dp))
                                    com.tracex.app.ui.components.InfoHelpButtonRes(
                                        titleRes = R.string.v145_cidr_help_title,
                                        bodyRes = R.string.v145_cidr_help_body,
                                        tint = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                        iconSize = 15.dp,
                                        touchSize = 22.dp
                                    )
                                }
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

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(hosts, key = { it.ip }) { host ->
                            val key = if (host.mac.contains(":")) host.mac else host.ip
                            val meta = customMetaMap[key] ?: customMetaMap[host.ip]
                            LanHostCard(
                                host = host,
                                customMeta = meta,
                                onEdit = { editingHost = host },
                                onClick = { selectedHost = host }
                            )
                        }
                        item {
                            LanBadgeGlossaryCard()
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
private fun LanHostCard(
    host: LanHostResult,
    customMeta: LanDeviceEntity?,
    onEdit: () -> Unit,
    onClick: () -> Unit
) {
    val hasRealMac = host.mac.contains(":")
    val macDisplay = if (hasRealMac) host.mac else stringResource(R.string.lan_mac_restricted)
    val macColor = if (hasRealMac) StatusGreen else StatusAmber
    val displayName = customMeta?.customName?.takeIf { it.isNotBlank() } ?: host.hostname
    val deviceIcon = LanDeviceIconHelper.resolveIcon(customMeta?.customIcon, host)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                .clickable(onClick = onEdit),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = null,
                tint = if (host.isGateway) StatusOrange else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.size(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (displayName.isNotBlank()) {
                Text(displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(
                text = "${host.ip}  •  ${host.latencyMs} ms",
                fontWeight = if (displayName.isBlank()) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary
            )
            // MAC ALWAYS DISPLAYED ON EVERY DEVICE
            Text(
                text = "MAC: $macDisplay",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = macColor
            )
            Text(
                text = if (host.vendor != "N/D") host.vendor else host.macSource,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (host.isGateway) LanBadge("G", NetAnalyzerColors.Gateway)
                if (host.hasWeb) LanBadge("W", NetAnalyzerColors.Web)
                if (host.hasUpnp) LanBadge("U", NetAnalyzerColors.Upnp)
                if (host.hasBonjour) LanBadge("B", NetAnalyzerColors.Bonjour)
                if (host.hasIpv6) LanBadge("6", NetAnalyzerColors.Ipv6)
                if (host.respondedPing) LanBadge("P", NetAnalyzerColors.Ping)
                IconButton(onClick = onEdit, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.nt2_edit_device), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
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

private object NetAnalyzerColors {
    val Gateway = Color(0xFFF4511E) // Orange-red G
    val Web = Color(0xFF00ACC1)     // Cyan W
    val Upnp = Color(0xFF3F51B5)    // Indigo U
    val Bonjour = Color(0xFF8D6E63) // Brown B
    val Ipv6 = Color(0xFF8E24AA)    // Purple 6
    val Ping = Color(0xFF43A047)    // Green P
}

@Composable
private fun LanBadgeGlossaryCard() {
    val entries = listOf(
        Triple("G", NetAnalyzerColors.Gateway, R.string.v145_lan_badge_g),
        Triple("W", NetAnalyzerColors.Web, R.string.v145_lan_badge_w),
        Triple("U", NetAnalyzerColors.Upnp, R.string.v145_lan_badge_u),
        Triple("B", NetAnalyzerColors.Bonjour, R.string.v145_lan_badge_b),
        Triple("6", NetAnalyzerColors.Ipv6, R.string.v145_lan_badge_6),
        Triple("P", NetAnalyzerColors.Ping, R.string.v145_lan_badge_p)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 18.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.v145_lan_glossary_title),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        entries.forEach { (letter, color, descRes) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanBadge(letter, color)
                Text(
                    text = stringResource(descRes),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun EditLanDeviceDialog(
    host: LanHostResult,
    initialName: String,
    initialIcon: String,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var nameInput by remember { mutableStateOf(initialName) }
    var selectedIcon by remember { mutableStateOf(initialIcon) }
    val options = LanDeviceIconHelper.options

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.nt2_edit_device), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${host.ip} • ${host.mac}",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.nt2_custom_name)) },
                    placeholder = { Text(host.hostname.ifBlank { host.ip }) },
                    singleLine = true,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.nt2_choose_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.chunked(4).forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { opt ->
                                val sel = selectedIcon == opt.key
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.background
                                        )
                                        .border(
                                            width = if (sel) 1.5.dp else 1.dp,
                                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedIcon = opt.key }
                                        .padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = opt.label,
                                        tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(opt.label, fontSize = 8.5.sp, maxLines = 1)
                                }
                            }
                            repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(nameInput, selectedIcon) }, colors = traceXPrimaryButtonColors()) {
                Text(stringResource(R.string.nt2_save))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text(stringResource(R.string.nt2_reset_auto), fontSize = 11.sp) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), fontSize = 11.sp) }
            }
        }
    )
}

@Composable
private fun LanHostDetailDialog(
    host: LanHostResult,
    customMeta: LanDeviceEntity?,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onOpenWeb: () -> Unit,
    onSaveFavorite: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val hasRealMac = host.mac.contains(":")
    val title = customMeta?.customName?.takeIf { it.isNotBlank() } ?: host.hostname.ifBlank { host.ip }
    val icon = LanDeviceIconHelper.resolveIcon(customMeta?.customIcon, host)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.nt2_edit_device), tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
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
            .size(18.dp)
            .background(bg, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp, lineHeight = 11.sp)
    }
}
