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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.PortScanResult
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.launch

@Composable
fun PortScanScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(TargetHostHolder.consume("192.168.1.1")) }
    var startPort by remember { mutableStateOf("1") }
    var endPort by remember { mutableStateOf("1024") }
    var scanning by remember { mutableStateOf(false) }
    var openPorts by remember { mutableStateOf<List<PortScanResult>>(emptyList()) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_port_scanner), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.host_or_ip)) },
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startPort,
                    onValueChange = { startPort = it },
                    label = { Text(stringResource(R.string.port_start)) },
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endPort,
                    onValueChange = { endPort = it },
                    label = { Text(stringResource(R.string.port_end)) },
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            scanning = true
                            openPorts = ToolsEngine.scanPorts(host, ToolsEngine.commonPorts.map { it.first })
                            scanning = false
                        }
                    },
                    enabled = !scanning,
                    colors = traceXOutlinedButtonColors(),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.port_common)) }

                Button(
                    onClick = {
                        val s = startPort.toIntOrNull()?.coerceIn(1, 65535) ?: 1
                        val e = endPort.toIntOrNull()?.coerceIn(s, 65535) ?: 1024
                        scope.launch {
                            scanning = true
                            openPorts = ToolsEngine.scanPorts(host, (s..e).toList())
                            scanning = false
                        }
                    },
                    enabled = !scanning,
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.weight(1f)
                ) { Text(if (scanning) stringResource(R.string.port_scanning) else stringResource(R.string.port_scan_range)) }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(openPorts) { res ->
                    SectionCard(stringResource(R.string.port_open_title, res.port)) {
                        DetailRow(stringResource(R.string.bonjour_service), res.service)
                    }
                }
            }
        }
    }
}
