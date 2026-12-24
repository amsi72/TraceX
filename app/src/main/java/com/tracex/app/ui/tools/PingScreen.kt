package com.tracex.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.PingLineChart
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private data class PingPacketItem(
    val seq: Int,
    val from: String,
    val ms: Double?,
    val raw: String
)

private data class PingSessionRecord(
    val host: String,
    val avgMs: Double,
    val jitterMs: Double,
    val lossPct: Int,
    val count: Int
)

@Composable
fun PingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Teste, 1 = Histórico, 2 = Estatísticas
    var host by remember { mutableStateOf(TargetHostHolder.consume("google.com")) }
    var proto by remember { mutableStateOf("ICMP") }
    var tcpPort by remember { mutableStateOf("443") }
    var resolvedMeta by remember { mutableStateOf("") }
    var countryFlag by remember { mutableStateOf("🌐") }

    val lines = remember { mutableStateListOf<String>() }
    val samples = remember { mutableStateListOf<Double>() }
    val packets = remember { mutableStateListOf<PingPacketItem>() }
    val history = remember { mutableStateListOf<PingSessionRecord>() }
    var job by remember { mutableStateOf<Job?>(null) }

    val rttRegex = remember { Regex("""time=([0-9.]+)""") }
    val seqRegex = remember { Regex("""icmp_seq=(\d+)|seq=(\d+)""") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ping), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                    val sel = tab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { tab = idx }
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

            if (tab == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.host_or_ip)) },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(2.2f)
                    )
                    if (proto == "TCP") {
                        OutlinedTextField(
                            value = tcpPort,
                            onValueChange = { tcpPort = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_port)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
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
                            samples.clear()
                            packets.clear()
                            resolvedMeta = ""
                            countryFlag = "🌐"
                            val target = host.trim()
                            val pNum = tcpPort.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                            job = scope.launch {
                                launch {
                                    ToolsEngine.lookupIpGeo(target)?.let { geo ->
                                        resolvedMeta = "${geo.query} • ${geo.city}, ${geo.country}"
                                        countryFlag = countryToFlag(geo.country)
                                    }
                                }
                                var sent = 0
                                ToolsEngine.pingFlow(host = target, protocol = proto, count = 8, port = pNum).collect { line ->
                                    lines.add(line)
                                    val ms = rttRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                                        ?: Regex("""tempo=([0-9.,]+)""").find(line)?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
                                    if (ms != null) {
                                        sent++
                                        samples.add(ms)
                                        val seqMatch = seqRegex.find(line)
                                        val seqNum = seqMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                                            ?: seqMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                                            ?: sent
                                        packets.add(PingPacketItem(seqNum, target, ms, line))
                                    }
                                }
                                if (samples.isNotEmpty()) {
                                    val avg = samples.average()
                                    val diffs = samples.zipWithNext { a, b -> kotlin.math.abs(a - b) }
                                    val jitter = if (diffs.isNotEmpty()) diffs.average() else 0.0
                                    val loss = (((8 - samples.size).coerceAtLeast(0)) * 100) / 8
                                    history.add(0, PingSessionRecord(target, avg, jitter, loss, samples.size))
                                }
                            }
                        }
                    },
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start)) }

                val avg = if (samples.isNotEmpty()) samples.average() else 0.0
                val min = samples.minOrNull() ?: 0.0
                val max = samples.maxOrNull() ?: 0.0
                val mdev = if (samples.size > 1) {
                    sqrt(samples.map { (it - avg) * (it - avg) }.average())
                } else 0.0
                val jitter = if (samples.size > 1) samples.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average() else 0.0

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (samples.isNotEmpty() || resolvedMeta.isNotBlank()) {
                        item {
                            SectionCard(
                                title = "$countryFlag ${host.trim()} ($proto)",
                                headerAction = {
                                    if (resolvedMeta.isNotBlank()) {
                                        Text(resolvedMeta, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            ) {
                                PingLineChart(samples = samples.toList(), averageLine = avg.takeIf { it > 0 }, height = 130.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("min %.1f".format(min), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusGreen)
                                    Text("avg %.1f".format(avg), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                    Text("max %.1f".format(max), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusAmber)
                                    Text("mdev %.2f".format(mdev), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                DetailRow("Jitter", "%.2f ms".format(jitter))
                            }
                        }
                    }

                    if (packets.isNotEmpty()) {
                        items(packets) { pkt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("seq ${pkt.seq} • ${pkt.from}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(pkt.raw, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Text(
                                    text = "$countryFlag %.1f ms".format(pkt.ms ?: 0.0),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if ((pkt.ms ?: 999.0) < 60.0) StatusGreen else StatusAmber
                                )
                            }
                        }
                    } else if (lines.isNotEmpty()) {
                        item {
                            TerminalOutputBox(lines = lines, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            } else if (tab == 1) {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (history.isEmpty()) {
                        item {
                            SectionCard(stringResource(R.string.nav_history)) {
                                Text(stringResource(R.string.ping_no_history), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(history) { rec ->
                            SectionCard(rec.host) {
                                DetailRow(stringResource(R.string.label_average), "%.1f ms".format(rec.avgMs))
                                DetailRow("Jitter", "%.2f ms".format(rec.jitterMs))
                                DetailRow(stringResource(R.string.ping_loss), "${rec.lossPct}% (${rec.count}/8)")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        SectionCard(stringResource(R.string.ping_tab_stats)) {
                            if (history.isEmpty()) {
                                Text(stringResource(R.string.ping_no_history), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                PingLineChart(
                                    samples = history.map { it.avgMs }.reversed(),
                                    averageLine = history.map { it.avgMs }.average(),
                                    height = 150.dp
                                )
                                DetailRow(stringResource(R.string.label_average), "%.1f ms".format(history.map { it.avgMs }.average()))
                                DetailRow("Jitter", "%.2f ms".format(history.map { it.jitterMs }.average()))
                                DetailRow(stringResource(R.string.ping_loss), "${history.map { it.lossPct }.average().toInt()}%")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VisualPingScreen(onBack: () -> Unit) {
    PingScreen(onBack = onBack)
}

private fun countryToFlag(country: String): String {
    val c = country.lowercase()
    return when {
        c.contains("brazil") || c.contains("brasil") -> "🇧🇷"
        c.contains("united states") || c == "us" -> "🇺🇸"
        c.contains("germany") -> "🇩🇪"
        c.contains("france") -> "🇫🇷"
        c.contains("united kingdom") -> "🇬🇧"
        c.contains("canada") -> "🇨🇦"
        c.contains("japan") -> "🇯🇵"
        c.contains("netherlands") -> "🇳🇱"
        c.contains("argentina") -> "🇦🇷"
        c.contains("chile") -> "🇨🇱"
        c.contains("portugal") -> "🇵🇹"
        c.contains("spain") -> "🇪🇸"
        else -> "🌐"
    }
}
