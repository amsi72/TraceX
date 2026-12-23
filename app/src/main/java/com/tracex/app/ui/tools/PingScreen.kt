package com.tracex.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.ui.components.PingLineChart
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("1.1.1.1") }
    var proto by remember { mutableStateOf("ICMP") }
    val lines = remember { mutableStateListOf<String>() }
    var job by remember { mutableStateOf<Job?>(null) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ping), onBack) }) { padding ->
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
                listOf("ICMP", "TCP", "HTTP", "HTTPS").forEach { p ->
                    FilterChip(
                        selected = proto == p,
                        onClick = { proto = p },
                        label = { Text(p) },
                        colors = traceXFilterChipColors()
                    )
                }
            }
            Button(
                onClick = {
                    if (job?.isActive == true) {
                        job?.cancel()
                    } else {
                        lines.clear()
                        job = scope.launch {
                            ToolsEngine.pingFlow(host = host, protocol = proto, count = 8).collect { lines.add(it) }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start)) }
            TerminalOutputBox(lines = lines, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun VisualPingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("1.1.1.1") }
    val samples = remember { mutableStateListOf<Double>() }
    var job by remember { mutableStateOf<Job?>(null) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_visual_ping), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.target_host)) },
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (job?.isActive == true) {
                        job?.cancel()
                    } else {
                        samples.clear()
                        job = scope.launch {
                            while (true) {
                                val ms = ToolsEngine.singlePingMs(host) ?: 0.0
                                samples.add(ms)
                                if (samples.size > 40) samples.removeAt(0)
                                delay(1000L)
                            }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start)) }

            val avg = if (samples.isNotEmpty()) samples.average() else 0.0
            SectionCard(stringResource(R.string.visual_ping_title)) {
                PingLineChart(samples = samples.toList(), averageLine = avg, height = 180.dp)
                DetailRow(stringResource(R.string.label_last), "%.1f ms".format(samples.lastOrNull() ?: 0.0))
                DetailRow(stringResource(R.string.label_average), "%.1f ms".format(avg))
            }
        }
    }
}
