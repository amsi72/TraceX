package com.tracex.app.ui.tools

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import com.tracex.app.R
import com.tracex.app.engine.PingProtocol
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.ui.components.PingChart
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun VisualPingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("1.1.1.1") }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val samples = remember { mutableStateListOf<Double>() }

    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_visual_ping), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.replace(" ", "") },
                label = { Text("Host / IP") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (activeJob != null) {
                        activeJob?.cancel()
                        activeJob = null
                    } else {
                        samples.clear()
                        activeJob = scope.launch {
                            ToolsEngine.runPing(host = host, protocol = PingProtocol.ICMP, count = 60).collect { s ->
                                if (s.latencyMs != null) {
                                    samples.add(s.latencyMs)
                                    if (samples.size > 30) samples.removeAt(0)
                                }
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

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                PingChart(latenciesMs = samples.toList(), modifier = Modifier.padding(10.dp))
            }

            if (samples.isNotEmpty()) {
                Text(
                    text = "Atual: ${String.format("%.1f", samples.last())} ms  •  Média: ${String.format("%.1f", samples.average())} ms  •  Máx: ${String.format("%.1f", samples.max())} ms",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
