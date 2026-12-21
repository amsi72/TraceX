package com.tracex.app.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PortScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("") }
    var detectedGateway by remember { mutableStateOf("192.168.1.1") }
    var startPort by remember { mutableStateOf("1") }
    var endPort by remember { mutableStateOf("1024") }
    var scanning by remember { mutableStateOf(false) }
    var finishedOnce by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var openPorts by remember { mutableStateOf<List<Int>>(emptyList()) }

    val hostKb = KeyboardOptions(
        keyboardType = KeyboardType.Uri,
        autoCorrectEnabled = false,
        capitalization = KeyboardCapitalization.None
    )

    LaunchedEffect(Unit) {
        val info = NetworkInfoEngine.loadDetails(context)
        val gw = info.gateway.takeIf { it.isNotBlank() && it != "--" } ?: "192.168.1.1"
        detectedGateway = gw
        if (host.isBlank()) host = gw
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_port_scanner), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.replace(" ", "") },
                label = { Text("Host / IP") },
                singleLine = true,
                keyboardOptions = hostKb,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = host == detectedGateway,
                    onClick = { host = detectedGateway },
                    label = { Text("Gateway ($detectedGateway)") }
                )
                FilterChip(
                    selected = startPort == "1" && endPort == "1024",
                    onClick = { startPort = "1"; endPort = "1024" },
                    label = { Text("1–1024") }
                )
                FilterChip(
                    selected = startPort == "1" && endPort == "9100",
                    onClick = { startPort = "1"; endPort = "9100" },
                    label = { Text("1–9100") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startPort,
                    onValueChange = { startPort = it.filter { c -> c.isDigit() } },
                    label = { Text("Porta inicial") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endPort,
                    onValueChange = { endPort = it.filter { c -> c.isDigit() } },
                    label = { Text("Porta final") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        scanning = true
                        finishedOnce = false
                        openPorts = emptyList()
                        progress = 0f
                        val res = ToolsEngine.scanPorts(
                            host = host.ifBlank { detectedGateway },
                            startPort = startPort.toIntOrNull() ?: 1,
                            endPort = endPort.toIntOrNull() ?: 1024,
                            onProgress = { d, t ->
                                progress = if (t > 0) d.toFloat() / t else 0f
                            },
                            onPortFound = { p ->
                                scope.launch(Dispatchers.Main) {
                                    if (p !in openPorts) openPorts = (openPorts + p).sorted()
                                }
                            }
                        )
                        withContext(Dispatchers.Main) {
                            openPorts = res
                            scanning = false
                            finishedOnce = true
                        }
                    }
                },
                enabled = !scanning,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (scanning) "Escaneando portas (${(progress * 100).toInt()}%)…" else stringResource(R.string.action_scan))
            }
            if (scanning) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())

            if (finishedOnce && openPorts.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Nenhuma porta TCP aberta encontrada em $host na faixa $startPort–$endPort.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(openPorts, key = { it }) { port ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Porta $port (${ToolsEngine.portServiceName(port)})",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("ABERTA", color = StatusGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
