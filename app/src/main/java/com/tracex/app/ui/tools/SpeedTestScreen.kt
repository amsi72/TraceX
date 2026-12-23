package com.tracex.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.SpeedRecordEntity
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.SpeedPhase
import com.tracex.app.engine.SpeedProgress
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.ui.components.PingLineChart
import com.tracex.app.ui.components.SpeedometerGauge
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpeedTestScreen(
    onBack: () -> Unit,
    initialShowHistory: Boolean = false
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    val viewMode by settings.speedViewMode.collectAsState(initial = "CHARTS")
    val history by db.speedRecordDao().observeAll().collectAsState(initial = emptyList())
    var showHistory by remember { mutableStateOf(initialShowHistory) }

    var progress by remember {
        mutableStateOf(SpeedProgress(SpeedPhase.IDLE, 0.0, 0.0, 0.0, 0.0, 0.0, emptyList(), emptyList()))
    }
    var job by remember { mutableStateOf<Job?>(null) }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(if (showHistory) R.string.nav_history else R.string.tool_speed_test),
                onBack = onBack,
                actions = {
                    if (showHistory && history.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { db.speedRecordDao().clearAll() } }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                    IconButton(onClick = { showHistory = !showHistory }) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.nav_history))
                    }
                }
            )
        }
    ) { padding ->
        if (showHistory) {
            val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (history.isEmpty()) {
                    item {
                        SectionCard(stringResource(R.string.nav_history)) {
                            Text(
                                text = stringResource(R.string.speed_history_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(history) { rec ->
                        SectionCard(fmt.format(Date(rec.timestamp))) {
                            DetailRow("Download", "%.1f Mbps (%.1f MB/s)".format(rec.downloadMbps, rec.downloadMbps / 8.0))
                            DetailRow("Upload", "%.1f Mbps (%.1f MB/s)".format(rec.uploadMbps, rec.uploadMbps / 8.0))
                            DetailRow("Ping / Jitter", "%.1f ms / %.1f ms".format(rec.pingMs, rec.jitterMs))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = viewMode == "CHARTS",
                            colors = traceXFilterChipColors(),
                            onClick = { scope.launch { settings.setSpeedViewMode("CHARTS") } },
                            label = { Text(stringResource(R.string.speed_view_charts)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.ShowChart, null) }
                        )
                        FilterChip(
                            selected = viewMode == "GAUGE",
                            colors = traceXFilterChipColors(),
                            onClick = { scope.launch { settings.setSpeedViewMode("GAUGE") } },
                            label = { Text(stringResource(R.string.speed_view_gauge)) },
                            leadingIcon = { Icon(Icons.Default.Speed, null) }
                        )
                    }
                }

                if (viewMode == "GAUGE") {
                    item {
                        SpeedometerGauge(
                            mbps = progress.currentMbps,
                            phaseLabel = progress.phase.name,
                            isUpload = progress.phase == SpeedPhase.UPLOAD
                        )
                    }
                } else {
                    item {
                        SectionCard("DOWNLOAD") {
                            PingLineChart(
                                samples = progress.downloadSamples,
                                lineColor = StatusGreen,
                                averageLine = progress.downloadMbps.takeIf { it > 0 },
                                unitLabel = "Mbps",
                                height = 165.dp
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "Download: %.1f Mbps".format(progress.downloadMbps),
                                    color = StatusGreen,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "%.1f MB/s".format(progress.downloadMbps / 8.0),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    item {
                        SectionCard("UPLOAD") {
                            PingLineChart(
                                samples = progress.uploadSamples,
                                lineColor = StatusOrange,
                                averageLine = progress.uploadMbps.takeIf { it > 0 },
                                unitLabel = "Mbps",
                                height = 165.dp
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "Upload: %.1f Mbps".format(progress.uploadMbps),
                                    color = StatusOrange,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "%.1f MB/s".format(progress.uploadMbps / 8.0),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                item {
                    SectionCard(stringResource(R.string.result_section)) {
                        DetailRow("Download", "%.1f Mbps  (%.1f MB/s)".format(progress.downloadMbps, progress.downloadMbps / 8.0))
                        DetailRow("Upload", "%.1f Mbps  (%.1f MB/s)".format(progress.uploadMbps, progress.uploadMbps / 8.0))
                        DetailRow("Ping / Jitter", "%.1f ms / %.1f ms".format(progress.pingMs, progress.jitterMs))
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            if (job?.isActive == true) {
                                job?.cancel()
                            } else {
                                job = scope.launch {
                                    SpeedTestEngine.runSpeedTestFlow().collect { p ->
                                        progress = p
                                        if (p.phase == SpeedPhase.DONE) {
                                            db.speedRecordDao().insert(
                                                SpeedRecordEntity(
                                                    downloadMbps = p.downloadMbps,
                                                    uploadMbps = p.uploadMbps,
                                                    pingMs = p.pingMs,
                                                    jitterMs = p.jitterMs,
                                                    networkType = "Active",
                                                    isp = "Cloudflare"
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start))
                    }
                }
            }
        }
    }
}
