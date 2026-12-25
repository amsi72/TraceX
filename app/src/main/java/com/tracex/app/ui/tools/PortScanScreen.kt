package com.tracex.app.ui.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.PortScanResult
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

@Composable
fun PortScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()
    val prefilled = remember { TargetHostHolder.consume("") }
    var host by remember { mutableStateOf(prefilled.ifBlank { "192.168.1.1" }) }
    var resolvedIp by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) } // 0 = common, 1 = range
    var startPort by remember { mutableStateOf("1") }
    var endPort by remember { mutableStateOf("1024") }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var hasScanned by remember { mutableStateOf(false) }
    var openPorts by remember { mutableStateOf<List<PortScanResult>>(emptyList()) }

    val scanning = scanJob?.isActive == true

    LaunchedEffect(Unit) {
        if (prefilled.isBlank()) {
            val gw = netEngine.collectDetails(false).wifiInterface.gateway
            if (gw != "N/A" && gw.isNotBlank()) host = gw
        }
    }

    fun launchScan() {
        if (scanning) {
            scanJob?.cancel()
            return
        }
        val ports = if (mode == 0) {
            ToolsEngine.detailedPorts.map { it.port }
        } else {
            val s = (startPort.toIntOrNull() ?: 1).coerceIn(1, 65535)
            val e = (endPort.toIntOrNull() ?: 1024).coerceIn(s, (s + 2000).coerceAtMost(65535))
            (s..e).toList()
        }
        hasScanned = true
        openPorts = emptyList()
        scanProgress = 0f
        resolvedIp = ""
        val target = host.trim()
        scanJob = scope.launch {
            launch {
                val ip = withContext(Dispatchers.IO) {
                    runCatching { InetAddress.getByName(target).hostAddress }.getOrNull().orEmpty()
                }
                resolvedIp = ip
            }
            ToolsEngine.scanPortsFlow(target, ports).collect { (prog, hits) ->
                scanProgress = prog
                openPorts = hits
            }
        }
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_port_scanner),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_ports_title,
                        bodyRes = R.string.v145_help_ports_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.host_or_ip)) },
                    singleLine = true,
                    keyboardOptions = uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { launchScan() }) {
                    Text(
                        text = if (scanning) stringResource(R.string.stop).uppercase() else "SCAN",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    label = { Text(stringResource(R.string.port_common), fontSize = 11.sp) },
                    colors = traceXFilterChipColors()
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    label = { Text(stringResource(R.string.port_range), fontSize = 11.sp) },
                    colors = traceXFilterChipColors()
                )
            }

            if (mode == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startPort,
                        onValueChange = { startPort = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.port_start)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endPort,
                        onValueChange = { endPort = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.port_end)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (hasScanned) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.tl2_port_scanning, host.trim()),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    if (resolvedIp.isNotBlank()) {
                        Text("($resolvedIp)", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = if (mode == 0) stringResource(R.string.tl2_port_common_sub) else "$startPort - $endPort",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (scanning) {
                LinearProgressIndicator(progress = { scanProgress }, modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!scanning && hasScanned && openPorts.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.port_none_found),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(openPorts, key = { it.port }) { p ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val isWeb = p.port in setOf(80, 443, 8000, 8008, 8080, 8081, 8443, 8888, 9000, 9090, 9443, 10000)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, StatusGreen.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p.port.toString(),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(58.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(p.service, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Box(Modifier.size(7.dp).clip(CircleShape).background(StatusGreen))
                            }
                            Text(
                                text = p.description.ifBlank { ToolsEngine.portDescription(p.port) },
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (isWeb) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tl2_port_open_browser)) },
                                        onClick = {
                                            menuOpen = false
                                            val scheme = if (p.port == 443 || p.port == 8443 || p.port == 9443) "https" else "http"
                                            val url = "$scheme://${host.trim()}:${p.port}"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tl2_port_copy)) },
                                    onClick = {
                                        menuOpen = false
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("port", "${host.trim()}:${p.port}"))
                                        Toast.makeText(context, "${host.trim()}:${p.port}", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
