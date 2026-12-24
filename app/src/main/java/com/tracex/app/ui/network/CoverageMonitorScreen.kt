package com.tracex.app.ui.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.ui.components.SegmentedSignalBar
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.WifiTemporalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class IndoorSpotMark(
    val id: Long,
    val roomLabel: String,
    val wifiDbm: Int,
    val cellDbm: Int?,
    val ssid: String,
    val channel: Int,
    val timeLabel: String
)

@Composable
fun CoverageMonitorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val wifiEngine = remember { WifiAnalyzerEngine(context) }
    val netEngine = remember { NetworkInfoEngine(context) }

    var recording by remember { mutableStateOf(true) }
    var roomName by remember { mutableStateOf("") }
    var liveWifiDbm by remember { mutableIntStateOf(-100) }
    var liveCellDbm by remember { mutableStateOf<Int?>(null) }
    var liveSsid by remember { mutableStateOf("--") }
    var liveChannel by remember { mutableIntStateOf(0) }

    val wifiTimeline = remember { mutableStateListOf<Int>() }
    val cellTimeline = remember { mutableStateListOf<Int>() }
    val marks = remember { mutableStateListOf<IndoorSpotMark>() }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LaunchedEffect(recording) {
        var tick = 0
        while (isActive && recording) {
            val r = wifiEngine.getLiveRssi()
            if (r in -115..-15) {
                liveWifiDbm = r
                wifiTimeline.add(r)
                if (wifiTimeline.size > 48) wifiTimeline.removeAt(0)
            }
            if (tick % 3 == 0) {
                val snap = netEngine.collectDetails(false)
                liveSsid = snap.wifiSsid.takeIf { it != "N/A" } ?: "--"
                liveChannel = snap.wifiChannel
                val cDbm = snap.cellularSims.firstOrNull()?.signalDbm?.takeIf { it in -145..-30 }
                liveCellDbm = cDbm
                if (cDbm != null) {
                    cellTimeline.add(cDbm)
                    if (cellTimeline.size > 48) cellTimeline.removeAt(0)
                }
            }
            tick++
            delay(700L)
        }
    }

    val chartSeries = buildMap {
        if (wifiTimeline.size >= 2) put("Wi-Fi ($liveSsid)", wifiTimeline.toList())
        if (cellTimeline.size >= 2) put("Celular (RSRP)", cellTimeline.toList())
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_coverage_indoor),
                onBack = onBack,
                actions = {
                    if (marks.isNotEmpty()) {
                        IconButton(onClick = {
                            val csv = buildString {
                                appendLine("Time,Room,SSID,Channel,Wifi_dBm,Cell_dBm")
                                marks.forEach { m ->
                                    appendLine("${m.timeLabel},\"${m.roomLabel}\",\"${m.ssid}\",${m.channel},${m.wifiDbm},${m.cellDbm ?: ""}")
                                }
                            }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("TraceX Coverage CSV", csv))
                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                        }
                        IconButton(onClick = { marks.clear(); wifiTimeline.clear(); cellTimeline.clear() }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.coverage_live_title)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Wi-Fi: ${if (liveWifiDbm > -115) "$liveWifiDbm dBm" else "--"}", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            Text("Celular: ${liveCellDbm?.let { "$it dBm" } ?: "--"} • Ch $liveChannel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { recording = !recording },
                            colors = traceXPrimaryButtonColors()
                        ) {
                            Text(if (recording) stringResource(R.string.stop) else stringResource(R.string.start))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    WifiTemporalChart(series = chartSeries, height = 165.dp)
                    if (wifiTimeline.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Min: ${wifiTimeline.minOrNull()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusRed)
                            Text("Avg: ${wifiTimeline.average().toInt()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            Text("Max: ${wifiTimeline.maxOrNull()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusGreen)
                        }
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.coverage_indoor_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Sala", "Quarto", "Escritório", "Cozinha", "Varanda", "Corredor").forEach { preset ->
                            FilterChip(
                                selected = roomName == preset,
                                onClick = { roomName = preset },
                                label = { Text(preset, fontSize = 11.sp) },
                                colors = traceXFilterChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text(stringResource(R.string.coverage_room_hint)) },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val lbl = roomName.trim().ifBlank { "Ponto #${marks.size + 1}" }
                            marks.add(
                                0,
                                IndoorSpotMark(
                                    id = System.currentTimeMillis(),
                                    roomLabel = lbl,
                                    wifiDbm = liveWifiDbm,
                                    cellDbm = liveCellDbm,
                                    ssid = liveSsid,
                                    channel = liveChannel,
                                    timeLabel = timeFmt.format(Date())
                                )
                            )
                            roomName = ""
                        },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.coverage_mark_spot))
                    }
                }
            }

            items(marks, key = { it.id }) { m ->
                val qualColor = when {
                    m.wifiDbm >= -60 -> StatusGreen
                    m.wifiDbm >= -75 -> StatusAmber
                    else -> StatusRed
                }
                val qualText = when {
                    m.wifiDbm >= -60 -> stringResource(R.string.wifi_quality_great)
                    m.wifiDbm >= -75 -> stringResource(R.string.wifi_quality_good)
                    else -> stringResource(R.string.wifi_quality_weak)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.roomLabel}  •  ${m.timeLabel}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${m.wifiDbm} dBm ($qualText)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = qualColor, fontFamily = FontFamily.Monospace)
                    }
                    Text(
                        text = "SSID: ${m.ssid} • Ch ${m.channel}" + (m.cellDbm?.let { " • Celular $it dBm" } ?: ""),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SegmentedSignalBar(dbm = m.wifiDbm, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
