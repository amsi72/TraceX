package com.tracex.app.ui.network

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

private data class InterfaceRange(
    val ifaceName: String,
    val startIp: String,
    val endIp: String
)

private data class SubnetHit(
    val ip: String,
    val hostname: String,
    val openPorts: List<Int>
)

@Composable
fun SubnetScanScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val interfaces = remember { enumerateInterfaceRanges() }
    var selectedRange by remember {
        mutableStateOf(
            interfaces.firstOrNull { it.ifaceName.startsWith("wlan") }
                ?: interfaces.firstOrNull()
                ?: InterfaceRange("wlan0", "192.168.1.1", "192.168.1.254")
        )
    }
    var showSelector by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualStart by remember { mutableStateOf(selectedRange.startIp) }
    var manualEnd by remember { mutableStateOf(selectedRange.endIp) }

    var scannedCount by remember { mutableIntStateOf(0) }
    var totalCount by remember { mutableIntStateOf(0) }
    val hits = remember { mutableStateListOf<SubnetHit>() }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    val scanning = scanJob?.isActive == true
    val quickPorts = remember { listOf(80, 53, 7, 135, 443, 445, 22, 8080) }

    fun toggleScan() {
        if (scanning) {
            scanJob?.cancel()
            return
        }
        val targets = expandIpRange(selectedRange.startIp, selectedRange.endIp).take(512)
        if (targets.isEmpty()) return
        hits.clear()
        scannedCount = 0
        totalCount = targets.size
        scanJob = scope.launch {
            val sem = Semaphore(40)
            targets.chunked(16).forEach { chunk ->
                if (!isActive) return@launch
                val chunkHits = withContext(Dispatchers.IO) {
                    coroutineScope {
                        chunk.map { ip ->
                            async {
                                sem.withPermit {
                                    val pingOk = runCatching {
                                        val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                                            .redirectErrorStream(true).start()
                                        try { p.waitFor() == 0 } finally { runCatching { p.destroy() } }
                                    }.getOrDefault(false)
                                    val open = quickPorts.filter { port ->
                                        runCatching {
                                            Socket().use { it.connect(InetSocketAddress(ip, port), 160); true }
                                        }.getOrDefault(false)
                                    }
                                    if (pingOk || open.isNotEmpty()) {
                                        val hn = runCatching {
                                            val c = InetAddress.getByName(ip).canonicalHostName
                                            if (c != ip) c else ""
                                        }.getOrDefault("")
                                        SubnetHit(ip, hn, open)
                                    } else null
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }
                }
                scannedCount += chunk.size
                hits.addAll(chunkHits)
            }
        }
    }

    DisposableEffect(Unit) { onDispose { scanJob?.cancel() } }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text(stringResource(R.string.nt2_manual_ip_range), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualStart,
                        onValueChange = { manualStart = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.nt2_start_ip)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualEnd,
                        onValueChange = { manualEnd = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.nt2_end_ip)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedRange = InterfaceRange("manual", manualStart.trim(), manualEnd.trim())
                        showManualDialog = false
                        showSelector = false
                    },
                    colors = traceXPrimaryButtonColors()
                ) { Text(stringResource(R.string.nt2_apply)) }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showSelector) {
        Scaffold(
            topBar = {
                TraceXTopBar(
                    title = stringResource(R.string.nt2_select_ip_range),
                    onBack = { showSelector = false }
                )
            }
        ) { pad ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
            ) {
                items(interfaces) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedRange = item
                                showSelector = false
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(item.ifaceName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${item.startIp} - ${item.endIp}",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                manualStart = selectedRange.startIp
                                manualEnd = selectedRange.endIp
                                showManualDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(stringResource(R.string.nt2_manual_ip_range), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${selectedRange.startIp} - ${selectedRange.endIp}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    val pct = if (totalCount > 0) ((scannedCount * 100) / totalCount).coerceIn(0, 100) else 0
    val prog = if (totalCount > 0) (scannedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.nt2_subnet_title),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_cidr_help_title,
                        bodyRes = R.string.v145_cidr_help_body
                    )
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Header panel matching model screenshot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.clickable { showSelector = true },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedRange.ifaceName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${selectedRange.startIp} to ${selectedRange.endIp}",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (totalCount == 0 && !scanning) {
                                stringResource(R.string.nt2_press_scan)
                            } else {
                                stringResource(R.string.nt2_scanned_pct, pct, scannedCount)
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { toggleScan() }) {
                        Text(
                            text = if (scanning) stringResource(R.string.stop).uppercase() else "SCAN",
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (scanning || totalCount > 0) {
                LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth().height(3.dp))
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }

            if (hits.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.nt2_list_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(hits, key = { it.ip }) { h ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    TargetHostHolder.set(h.ip)
                                    onNavigate("port_scan")
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (h.hostname.isNotBlank()) {
                                Text(h.hostname, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text(
                                text = h.ip,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (h.hostname.isBlank()) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                            Text(
                                text = stringResource(R.string.nt2_ping_ok),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (h.openPorts.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.nt2_opened_ports, h.openPorts.joinToString(", ")),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}

private fun enumerateInterfaceRanges(): List<InterfaceRange> {
    val list = mutableListOf<InterfaceRange>()
    runCatching {
        val en = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
        while (en.hasMoreElements()) {
            val ni = en.nextElement()
            if (!ni.isUp || ni.isLoopback) continue
            for (ia in ni.interfaceAddresses) {
                val addr = ia.address
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ipInt = addr.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
                    val prefix = ia.networkPrefixLength.toInt().coerceIn(8, 30)
                    val mask = -1 shl (32 - prefix)
                    val network = ipInt and mask
                    val broadcast = network or mask.inv()
                    val start = network + 1
                    val end = (broadcast - 1).coerceAtLeast(start)
                    list.add(InterfaceRange(ni.name, intToIpv4(start), intToIpv4(end)))
                }
            }
        }
    }
    return list.distinctBy { it.ifaceName }
}

private fun expandIpRange(startIp: String, endIp: String): List<String> {
    val s = ipv4ToLong(startIp) ?: return emptyList()
    val e = ipv4ToLong(endIp) ?: return emptyList()
    if (e < s) return emptyList()
    return (s..minOf(e, s + 511L)).map { intToIpv4(it.toInt()) }
}

private fun ipv4ToLong(ip: String): Long? {
    val parts = ip.trim().split(".")
    if (parts.size != 4) return null
    var res = 0L
    for (p in parts) {
        val n = p.toLongOrNull() ?: return null
        if (n !in 0..255) return null
        res = (res shl 8) or n
    }
    return res
}

private fun intToIpv4(v: Int): String =
    "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"
