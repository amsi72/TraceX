package com.tracex.app.ui.tools

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.engine.PingProtocol
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun PingScreen(
    settings: UserSettings,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("8.8.8.8") }
    var portText by remember { mutableStateOf("443") }
    var protocol by remember { mutableStateOf(PingProtocol.ICMP) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val lines = remember { mutableStateListOf<String>() }
    val latencies = remember { mutableStateListOf<Double>() }

    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_ping), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PingProtocol.entries.forEach { p ->
                    FilterChip(
                        selected = protocol == p,
                        onClick = { protocol = p },
                        label = { Text(p.name) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.replace(" ", "") },
                    label = { Text("Host / IP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.weight(1f)
                )
                if (protocol == PingProtocol.TCP) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { c -> c.isDigit() } },
                        label = { Text("Porta") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                        modifier = Modifier.weight(0.45f)
                    )
                }
            }
            Button(
                onClick = {
                    if (activeJob != null) {
                        activeJob?.cancel()
                        activeJob = null
                    } else {
                        lines.clear()
                        latencies.clear()
                        activeJob = scope.launch {
                            ToolsEngine.runPing(
                                host = host,
                                protocol = protocol,
                                count = settings.defaultPingCount,
                                port = portText.toIntOrNull() ?: 80,
                                timeoutMs = settings.defaultTimeoutMs
                            ).collect { sample ->
                                lines.add(sample.line)
                                if (sample.latencyMs != null) latencies.add(sample.latencyMs)
                            }
                            activeJob = null
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (activeJob != null) stringResource(R.string.action_stop) else stringResource(R.string.action_start))
            }

            if (latencies.isNotEmpty()) {
                val min = latencies.min()
                val avg = latencies.average()
                val max = latencies.max()
                Text(
                    text = "Min: ${String.format("%.1f", min)} ms  •  Média: ${String.format("%.1f", avg)} ms  •  Máx: ${String.format("%.1f", max)} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                LazyColumn(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(lines) { l ->
                        Text(text = l, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
