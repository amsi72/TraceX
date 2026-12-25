package com.tracex.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.SpeedRecordEntity
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.SpeedPhase
import com.tracex.app.engine.SpeedProgress
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.ui.components.HourlyBarChart
import com.tracex.app.ui.components.PingLineChart
import com.tracex.app.ui.components.SpeedometerGauge
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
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
    val netEngine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()

    val viewMode by settings.speedViewMode.collectAsState(initial = "GAUGE")
    val history by db.speedRecordDao().observeAll().collectAsState(initial = emptyList())
    var activeTab by remember { mutableIntStateOf(if (initialShowHistory) 1 else 0) } // 0=Teste, 1=Histórico, 2=Estatísticas
    var statsMetric by remember { mutableStateOf("DL") } // DL, UL, PING, JITTER
    var selectedRecord by remember { mutableStateOf<SpeedRecordEntity?>(null) }
    var activeNetworkName by remember { mutableStateOf("Wi-Fi / Celular") }

    var progress by remember {
        mutableStateOf(SpeedProgress(SpeedPhase.IDLE, 0.0, 0.0, 0.0, 0.0, 0.0))
    }
    var job by remember { mutableStateOf<Job?>(null) }

    val serverPrefs = remember { com.tracex.app.data.prefs.SpeedServerPrefs(context) }
    var serverList by remember { mutableStateOf(SpeedTestEngine.builtInServers) }
    var selectedServer by remember {
        val savedId = serverPrefs.loadSelectedServerId()
        mutableStateOf(serverList.firstOrNull { it.id == savedId } ?: serverList.first())
    }
    var showServerDialog by remember { mutableStateOf(false) }
    var webProviderDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (showServerDialog) {
        SpeedServerSelectorDialog(
            servers = serverList,
            selectedServer = selectedServer,
            onUpdateServers = { updated ->
                serverList = updated
                updated.firstOrNull { it.id == selectedServer.id }?.let { selectedServer = it }
            },
            onSelect = { srv ->
                selectedServer = srv
                serverPrefs.saveSelectedServerId(srv.id)
                progress = progress.copy(serverLabel = "${srv.name} (${srv.city})")
            },
            onDismiss = { showServerDialog = false }
        )
    }

    webProviderDialog?.let { (t, u) ->
        SpeedProviderWebDialog(
            title = t,
            url = u,
            onDismiss = { webProviderDialog = null }
        )
    }

    LaunchedEffect(Unit) {
        val d = netEngine.collectDetails(false)
        activeNetworkName = when {
            d.wifiSsid != "N/A" && d.wifiSsid != "<unknown ssid>" -> "Wi-Fi • ${d.wifiSsid}"
            else -> d.activeTransport
        }
    }

    selectedRecord?.let { rec ->
        val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { selectedRecord = null },
            title = { Text(fmt.format(Date(rec.timestamp)), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeedMiniTile("↓ %.1f".format(rec.downloadMbps), "Mbps", StatusGreen, Modifier.weight(1f))
                        SpeedMiniTile("↑ %.1f".format(rec.uploadMbps), "Mbps", StatusOrange, Modifier.weight(1f))
                    }
                    DetailRow("Download (MB/s)", "%.1f MB/s".format(rec.downloadMbps / 8.0))
                    DetailRow("Upload (MB/s)", "%.1f MB/s".format(rec.uploadMbps / 8.0))
                    DetailRow("Ping / Jitter", "%.1f ms / %.1f ms".format(rec.pingMs, rec.jitterMs))
                    DetailRow("Rede / Servidor", "${rec.networkType} • ${rec.isp}")
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedRecord = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_speed_test),
                onBack = onBack,
                actions = {
                    if (activeTab == 1 && history.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { db.speedRecordDao().clearAll() } }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_speed_title,
                        bodyRes = R.string.v145_help_speed_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 3 clean segmented tabs: Teste | Histórico | Estatísticas
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    stringResource(R.string.ping_tab_test),
                    stringResource(R.string.nav_history),
                    stringResource(R.string.ping_tab_stats)
                ).forEachIndexed { idx, lbl ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { activeTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top 3-column summary card (Download | Upload | Latency)
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SpeedMiniTile(
                                    value = if (progress.downloadMbps > 0) "%.1f".format(progress.downloadMbps) else "--",
                                    label = "↓ Down Mbps",
                                    color = StatusGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                SpeedMiniTile(
                                    value = if (progress.uploadMbps > 0) "%.1f".format(progress.uploadMbps) else "--",
                                    label = "↑ Up Mbps",
                                    color = StatusOrange,
                                    modifier = Modifier.weight(1f)
                                )
                                SpeedMiniTile(
                                    value = if (progress.pingMs > 0) "%.0f ms".format(progress.pingMs) else "--",
                                    label = "Ping • J %.0f".format(progress.jitterMs),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = viewMode == "GAUGE",
                                    colors = traceXFilterChipColors(),
                                    onClick = { scope.launch { settings.setSpeedViewMode("GAUGE") } },
                                    label = { Text(stringResource(R.string.speed_view_gauge)) },
                                    leadingIcon = { Icon(Icons.Default.Speed, null) }
                                )
                                FilterChip(
                                    selected = viewMode == "CHARTS",
                                    colors = traceXFilterChipColors(),
                                    onClick = { scope.launch { settings.setSpeedViewMode("CHARTS") } },
                                    label = { Text(stringResource(R.string.speed_view_charts)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ShowChart, null) }
                                )
                            }
                        }

                        if (viewMode == "GAUGE") {
                            item {
                                SpeedometerGauge(
                                    mbps = progress.currentMbps,
                                    phaseLabel = when (progress.phase) {
                                        SpeedPhase.IDLE -> stringResource(R.string.ready)
                                        SpeedPhase.PING -> "PING"
                                        SpeedPhase.DOWNLOAD -> "DOWNLOAD"
                                        SpeedPhase.UPLOAD -> "UPLOAD"
                                        SpeedPhase.DONE -> stringResource(R.string.speed_done)
                                    },
                                    isUpload = progress.phase == SpeedPhase.UPLOAD,
                                    subtitle = "$activeNetworkName • ${progress.serverLabel}"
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
                                        height = 155.dp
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
                                        height = 155.dp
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
                                DetailRow(stringResource(R.string.ping_loss), "${progress.packetLossPct}%")
                                DetailRow("Servidor", progress.serverLabel)
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    .clickable(enabled = job?.isActive != true) { showServerDialog = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.v144_speed_server_title),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = selectedServer.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = selectedServer.locationLabel +
                                            (selectedServer.lastPingMs?.let { " • %.0f ms".format(it) } ?: ""),
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.v144_speed_select),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        item {
                            Button(
                                onClick = {
                                    if (job?.isActive == true) {
                                        job?.cancel()
                                    } else if (selectedServer.isWebOnly && selectedServer.webUrl.isNotBlank()) {
                                        webProviderDialog = selectedServer.name to selectedServer.webUrl
                                    } else {
                                        val chosen = selectedServer
                                        job = scope.launch {
                                            SpeedTestEngine.runSpeedTestFlow(chosen).collect { p ->
                                                progress = p
                                                if (p.phase == SpeedPhase.DONE && (p.downloadMbps > 0.0 || p.uploadMbps > 0.0)) {
                                                    db.speedRecordDao().insert(
                                                        SpeedRecordEntity(
                                                            downloadMbps = p.downloadMbps,
                                                            uploadMbps = p.uploadMbps,
                                                            pingMs = p.pingMs,
                                                            jitterMs = p.jitterMs,
                                                            networkType = activeNetworkName,
                                                            isp = p.serverLabel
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
                1 -> {
                    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (history.isEmpty()) {
                            item {
                                SectionCard(stringResource(R.string.nav_history)) {
                                    Text(stringResource(R.string.speed_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(history) { rec ->
                                Box(modifier = Modifier.clickable { selectedRecord = rec }) {
                                    SectionCard("${fmt.format(Date(rec.timestamp))} • ${rec.networkType}") {
                                        DetailRow("Download", "%.1f Mbps (%.1f MB/s)".format(rec.downloadMbps, rec.downloadMbps / 8.0))
                                        DetailRow("Upload", "%.1f Mbps (%.1f MB/s)".format(rec.uploadMbps, rec.uploadMbps / 8.0))
                                        DetailRow("Ping / Jitter", "%.1f ms / %.1f ms".format(rec.pingMs, rec.jitterMs))
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val cal = remember { Calendar.getInstance() }
                    val groupedByHour = remember(history, statsMetric) {
                        history.groupBy { rec ->
                            cal.timeInMillis = rec.timestamp
                            cal.get(Calendar.HOUR_OF_DAY)
                        }.mapValues { (_, list) ->
                            when (statsMetric) {
                                "UL" -> list.map { it.uploadMbps }.average()
                                "PING" -> list.map { it.pingMs }.average()
                                "JITTER" -> list.map { it.jitterMs }.average()
                                else -> list.map { it.downloadMbps }.average()
                            }
                        }
                    }
                    val barCol = when (statsMetric) {
                        "UL" -> StatusOrange
                        "PING" -> StatusAmber
                        "JITTER" -> MaterialTheme.colorScheme.secondary
                        else -> StatusGreen
                    }
                    val unit = if (statsMetric == "DL" || statsMetric == "UL") "Mbps" else "ms"

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("DL" to "Download", "UL" to "Upload", "PING" to "Latência", "JITTER" to "Jitter").forEach { (k, lbl) ->
                                    FilterChip(
                                        selected = statsMetric == k,
                                        onClick = { statsMetric = k },
                                        label = { Text(lbl) },
                                        colors = traceXFilterChipColors()
                                    )
                                }
                            }
                        }
                        item {
                            SectionCard("${stringResource(R.string.ping_tab_stats)} ($unit)") {
                                if (history.isEmpty()) {
                                    Text(stringResource(R.string.speed_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    HourlyBarChart(hourValues = groupedByHour, barColor = barCol, unitLabel = unit, height = 170.dp)
                                    Spacer(Modifier.height(6.dp))
                                    val vals = history.map {
                                        when (statsMetric) {
                                            "UL" -> it.uploadMbps
                                            "PING" -> it.pingMs
                                            "JITTER" -> it.jitterMs
                                            else -> it.downloadMbps
                                        }
                                    }
                                    DetailRow(stringResource(R.string.label_average), "%.1f %s".format(vals.average(), unit))
                                    DetailRow("Máx / Mín", "%.1f / %.1f %s".format(vals.maxOrNull() ?: 0.0, vals.minOrNull() ?: 0.0, unit))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedMiniTile(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, fontSize = 15.sp, color = color, maxLines = 1)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
