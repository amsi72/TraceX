package com.tracex.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.PortScanResult
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun PortScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val netEngine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()
    val prefilled = remember { TargetHostHolder.consume("") }
    var host by remember { mutableStateOf(prefilled.ifBlank { "192.168.1.1" }) }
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

    fun launchScan(ports: List<Int>) {
        scanJob?.cancel()
        hasScanned = true
        openPorts = emptyList()
        scanProgress = 0f
        scanJob = scope.launch {
            ToolsEngine.scanPortsFlow(host, ports).collect { (prog, hits) ->
                scanProgress = prog
                openPorts = hits
            }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_port_scanner), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text(stringResource(R.string.host_or_ip)) },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startPort,
                    onValueChange = { startPort = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.port_start)) },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endPort,
                    onValueChange = { endPort = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.port_end)) },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            if (scanning) {
                Button(
                    onClick = { scanJob?.cancel() },
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${stringResource(R.string.stop)} (${(scanProgress * 100).toInt()}%)")
                }
                LinearProgressIndicator(progress = { scanProgress }, modifier = Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { launchScan(ToolsEngine.commonPorts.map { it.first }) },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.port_common)) }

                    OutlinedButton(
                        onClick = {
                            val s = (startPort.toIntOrNull() ?: 1).coerceIn(1, 65535)
                            val e = (endPort.toIntOrNull() ?: 1024).coerceIn(s, (s + 2000).coerceAtMost(65535))
                            launchScan((s..e).toList())
                        },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.port_range)) }
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!scanning && hasScanned && openPorts.isEmpty()) {
                    item {
                        SectionCard(host) {
                            Text(
                                text = stringResource(R.string.port_none_found),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(openPorts) { p ->
                    SectionCard("TCP ${p.port}") {
                        DetailRow("Service", p.service)
                        DetailRow("Status", "OPEN")
                    }
                }
            }
        }
    }
}
