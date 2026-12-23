package com.tracex.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import com.tracex.app.engine.TracerouteHop
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TracerouteScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("cloudflare.com") }
    val hops = remember { mutableStateListOf<TracerouteHop>() }
    var job by remember { mutableStateOf<Job?>(null) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_traceroute), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host ou IP") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    if (job?.isActive == true) {
                        job?.cancel()
                    } else {
                        hops.clear()
                        job = scope.launch {
                            ToolsEngine.tracerouteFlow(host = host, maxHops = 20).collect { hop ->
                                hops.add(hop)
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start)) }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(hops) { hop ->
                    SectionCard("Salto #${hop.ttl} — ${hop.ip}") {
                        DetailRow("RTT", hop.rttMs?.let { "%.1f ms".format(it) } ?: "*")
                        if (hop.location.isNotBlank()) {
                            DetailRow("Localização", hop.location)
                        }
                    }
                }
            }
        }
    }
}
