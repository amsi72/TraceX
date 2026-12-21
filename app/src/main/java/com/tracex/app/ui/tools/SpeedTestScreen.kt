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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.tracex.app.R
import com.tracex.app.data.db.SpeedRecordDao
import com.tracex.app.data.db.SpeedRecordEntity
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.engine.SpeedTestProgress
import com.tracex.app.ui.components.SpeedGauge
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun SpeedTestScreen(
    speedRecordDao: SpeedRecordDao,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val history by speedRecordDao.observeAll().collectAsState(initial = emptyList())
    var tab by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var state by remember {
        mutableStateOf(SpeedTestProgress("Pronto", 0.0, 0.0, 0.0, 0.0, 0.0))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_speed_test), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Teste") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Histórico (${history.size})") })
            }

            if (tab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SpeedGauge(mbps = state.currentMbps, phaseLabel = state.phase)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox("Ping", "${String.format("%.1f", state.pingMs)} ms", Modifier.weight(1f))
                        MetricBox("Jitter", "${String.format("%.1f", state.jitterMs)} ms", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox("Download", "${String.format("%.2f", state.downloadMbps)} Mbps", Modifier.weight(1f))
                        MetricBox("Upload", "${String.format("%.2f", state.uploadMbps)} Mbps", Modifier.weight(1f))
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                running = true
                                val finalRes = SpeedTestEngine.runFullTest { progress ->
                                    state = progress
                                }
                                speedRecordDao.insert(
                                    SpeedRecordEntity(
                                        downloadMbps = finalRes.downloadMbps,
                                        uploadMbps = finalRes.uploadMbps,
                                        pingMs = finalRes.pingMs,
                                        jitterMs = finalRes.jitterMs,
                                        networkType = "Rede ativa",
                                        isp = "Cloudflare Edge"
                                    )
                                )
                                running = false
                            }
                        },
                        enabled = !running,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (running) "Testando…" else stringResource(R.string.action_start))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { rec ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("↓ ${String.format("%.1f", rec.downloadMbps)} Mbps", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text("↑ ${String.format("%.1f", rec.uploadMbps)} Mbps", fontFamily = FontFamily.Monospace)
                                Text("${String.format("%.0f", rec.pingMs)} ms", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}
