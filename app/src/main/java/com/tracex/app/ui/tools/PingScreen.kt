package com.tracex.app.ui.tools

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress
import kotlin.math.ceil
import kotlin.math.sqrt

private val CoralAccent = Color(0xFFFF7043)

private data class PingReplyRow(
    val seq: Int,
    val ip: String,
    val sizeBytes: Int,
    val ttl: Int,
    val timeMs: Double
)

@Composable
fun PingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(TargetHostHolder.consume("google.com")) }
    var proto by remember { mutableStateOf("ICMP") }
    var tcpPort by remember { mutableStateOf("443") }
    var resolvedIp by remember { mutableStateOf("") }
    var activeHost by remember { mutableStateOf("") }
    var countryFlag by remember { mutableStateOf("🌐") }
    var packetsSent by remember { mutableIntStateOf(0) }
    var totalTimeMs by remember { mutableLongStateOf(0L) }
    val replies = remember { mutableStateListOf<PingReplyRow>() }
    val rawLines = remember { mutableStateListOf<String>() }
    var job by remember { mutableStateOf<Job?>(null) }

    val rttRegex = remember { Regex("""time=([0-9.]+)""") }
    val ttlRegex = remember { Regex("""ttl=(\d+)""", RegexOption.IGNORE_CASE) }
    val seqRegex = remember { Regex("""icmp_seq=(\d+)|seq=(\d+)""") }
    val bytesRegex = remember { Regex("""(\d+)\s+bytes from""") }
    val ipRegex = remember { Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""") }

    fun startPing() {
        if (job?.isActive == true) {
            job?.cancel()
            return
        }
        val target = host.trim()
        if (target.isBlank()) return
        activeHost = target
        resolvedIp = ""
        countryFlag = "🌐"
        packetsSent = 0
        totalTimeMs = 0L
        replies.clear()
        rawLines.clear()
        val pNum = tcpPort.toIntOrNull()?.coerceIn(1, 65535) ?: 443
        val t0 = SystemClock.elapsedRealtime()

        job = scope.launch {
            launch {
                val ip = withContext(Dispatchers.IO) {
                    runCatching { InetAddress.getByName(target).hostAddress }.getOrNull().orEmpty()
                }
                if (ip.isNotBlank()) resolvedIp = ip
                ToolsEngine.lookupIpGeo(target)?.let { geo ->
                    if (geo.countryCode.isNotBlank()) countryFlag = ToolsEngine.countryCodeToFlag(geo.countryCode)
                    if (resolvedIp.isBlank()) resolvedIp = geo.query
                }
            }
            val count = 4
            ToolsEngine.pingFlow(host = target, protocol = proto, count = count, port = pNum).collect { line ->
                rawLines.add(line)
                val ms = rttRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                    ?: Regex("""tempo=([0-9.,]+)""").find(line)?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
                if (ms != null) {
                    val seqMatch = seqRegex.find(line)
                    val seqNum = seqMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: seqMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                        ?: (replies.size + 1)
                    val ttlVal = ttlRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 64
                    val bytesVal = bytesRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 64
                    val ipVal = ipRegex.find(line)?.value ?: resolvedIp.ifBlank { target }
                    replies.add(PingReplyRow(seqNum, ipVal, bytesVal, ttlVal, ms))
                    packetsSent = maxOf(packetsSent, seqNum)
                }
                totalTimeMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
            }
            packetsSent = maxOf(count, replies.size)
            totalTimeMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
        }
    }

    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    val primaryColor = MaterialTheme.colorScheme.primary
    val times = replies.map { it.timeMs }
    val minMs = times.minOrNull() ?: 0.0
    val maxMs = times.maxOrNull() ?: 0.0
    val avgMs = if (times.isNotEmpty()) times.average() else 0.0
    val mdevMs = if (times.size > 1) sqrt(times.map { (it - avgMs) * (it - avgMs) }.average()) else 0.0
    val received = replies.size
    val lossPct = if (packetsSent > 0) (((packetsSent - received).coerceAtLeast(0) * 100) / packetsSent) else 0

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_ping),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_ping_title,
                        bodyRes = R.string.v145_help_ping_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.host_or_ip)) },
                    singleLine = true,
                    keyboardOptions = uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                if (proto == "TCP") {
                    OutlinedTextField(
                        value = tcpPort,
                        onValueChange = { tcpPort = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.remote_port)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(0.45f)
                    )
                }
                TextButton(onClick = { startPing() }) {
                    Text(
                        text = if (job?.isActive == true) stringResource(R.string.stop).uppercase() else "PING",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ICMP", "TCP", "HTTP", "HTTPS").forEach { p ->
                    FilterChip(
                        selected = proto == p,
                        onClick = { proto = p },
                        label = { Text(p, fontSize = 11.sp) },
                        colors = traceXFilterChipColors()
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeHost.isNotBlank()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Ping $activeHost", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (resolvedIp.isNotBlank()) {
                                Text("($resolvedIp)", fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(proto, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                items(replies) { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("From ${r.ip}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            val line = buildAnnotatedString {
                                append("seq ")
                                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) { append(r.seq.toString()) }
                                append(", size ")
                                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) { append(r.sizeBytes.toString()) }
                                append(" bytes, ttl ")
                                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) { append(r.ttl.toString()) }
                                append(", time ")
                                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) { append("%.1f".format(r.timeMs)) }
                                append(" ms")
                            }
                            Text(line, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(countryFlag, fontSize = 20.sp)
                    }
                }

                if (packetsSent > 0 && job?.isActive != true) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tl2_ping_stats_title, activeHost),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            val statsLine = buildAnnotatedString {
                                withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append(packetsSent.toString()) }
                                append(" packets sent, ")
                                withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append(received.toString()) }
                                append(" received, ")
                                withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append("$lossPct%") }
                                append(" packet loss, total time ")
                                withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append(totalTimeMs.toString()) }
                                append(" ms")
                            }
                            Text(statsLine, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    if (times.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.tl2_ping_rtt_title, activeHost),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                val rttLine = buildAnnotatedString {
                                    append("min ")
                                    withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append("%.1f".format(minMs)) }
                                    append(" / avg ")
                                    withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append("%.1f".format(avgMs)) }
                                    append(" / max ")
                                    withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append("%.1f".format(maxMs)) }
                                    append(" / mdev ")
                                    withStyle(SpanStyle(color = StatusAmber, fontWeight = FontWeight.Bold)) { append("%.2f".format(mdevMs)) }
                                    append(" ms")
                                }
                                Text(rttLine, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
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
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(TargetHostHolder.consume("google.com")) }
    var activeHost by remember { mutableStateOf("") }
    var flag by remember { mutableStateOf("🌐") }
    var sent by remember { mutableIntStateOf(0) }
    var received by remember { mutableIntStateOf(0) }
    var totalMs by remember { mutableLongStateOf(0L) }
    val samples = remember { mutableStateListOf<Double>() }
    var job by remember { mutableStateOf<Job?>(null) }

    fun toggle() {
        if (job?.isActive == true) {
            job?.cancel()
            return
        }
        val target = host.trim()
        if (target.isBlank()) return
        activeHost = target
        flag = "🌐"
        sent = 0
        received = 0
        totalMs = 0L
        samples.clear()
        val startAt = SystemClock.elapsedRealtime()
        job = scope.launch {
            launch {
                ToolsEngine.lookupIpGeo(target)?.let { geo ->
                    if (geo.countryCode.isNotBlank()) flag = ToolsEngine.countryCodeToFlag(geo.countryCode)
                }
            }
            while (isActive) {
                sent++
                val ms = ToolsEngine.singlePingMs(target)
                if (ms != null) {
                    received++
                    if (samples.size >= 40) samples.removeAt(0)
                    samples.add(ms)
                }
                totalMs = (SystemClock.elapsedRealtime() - startAt).coerceAtLeast(1L)
                delay(700L)
            }
        }
    }

    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    val avg = if (samples.isNotEmpty()) samples.average() else 0.0
    val min = samples.minOrNull() ?: 0.0
    val max = samples.maxOrNull() ?: 0.0
    val stdDev = if (samples.size > 1) sqrt(samples.map { (it - avg) * (it - avg) }.average()) else 0.0
    val lossPct = if (sent > 0) (((sent - received).coerceAtLeast(0) * 100) / sent) else 0

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_visual_ping), onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.host_or_ip)) },
                    singleLine = true,
                    keyboardOptions = uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { toggle() }) {
                    Text(
                        text = if (job?.isActive == true) stringResource(R.string.stop).uppercase() else "PING",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (activeHost.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(vertical = 8.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("ICMP Ping $activeHost $flag", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            // Top 3-column KPI card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BigPingStat(stringResource(R.string.tl2_ping_avg), "%.0f".format(avg), "ms", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                BigPingStat(stringResource(R.string.tl2_ping_loss), "$lossPct", "%", CoralAccent, Modifier.weight(1f))
                BigPingStat(stringResource(R.string.tl2_ping_total_time), "$totalMs", "ms", StatusAmber, Modifier.weight(1f))
            }

            // Smooth area line chart with auto-scaled Y axis
            VisualPingAreaChart(
                samples = samples.toList(),
                lineColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(12.dp)
            )

            // Bottom 3-column KPI card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BigPingStat(stringResource(R.string.tl2_ping_min), "%.0f".format(min), "ms", StatusAmber, Modifier.weight(1f))
                BigPingStat(stringResource(R.string.tl2_ping_max), "%.0f".format(max), "ms", StatusGreen, Modifier.weight(1f))
                BigPingStat(stringResource(R.string.tl2_ping_stddev), "%.1f".format(stdDev), "ms", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BigPingStat(label: String, value: String, unit: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = color, fontFamily = FontFamily.Monospace)
        Text(unit, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VisualPingAreaChart(
    samples: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()

    Canvas(modifier = modifier) {
        val leftPad = 34.dp.toPx()
        val topPad = 10.dp.toPx()
        val bottomPad = 12.dp.toPx()
        val chartW = (size.width - leftPad).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        val maxVal = samples.maxOrNull()?.let { (ceil(it / 20.0) * 20.0).coerceAtLeast(20.0) } ?: 100.0
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelColor
            textSize = 10.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.RIGHT
        }

        for (i in 0..5) {
            val y = topPad + chartH * (1f - i / 5f)
            val labelVal = (maxVal * i / 5.0).toInt()
            drawLine(gridColor, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(labelVal.toString(), leftPad - 6.dp.toPx(), y + 3.dp.toPx(), paint)
        }

        if (samples.size < 2) return@Canvas
        val stepX = chartW / (samples.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, ms ->
            val x = leftPad + idx * stepX
            val frac = (ms / maxVal).toFloat().coerceIn(0f, 1f)
            val y = topPad + chartH * (1f - frac)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, topPad + chartH)
                fillPath.lineTo(x, y)
            } else {
                val prevX = leftPad + (idx - 1) * stepX
                val prevFrac = (samples[idx - 1] / maxVal).toFloat().coerceIn(0f, 1f)
                val prevY = topPad + chartH * (1f - prevFrac)
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        fillPath.lineTo(leftPad + (samples.size - 1) * stepX, topPad + chartH)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.42f), lineColor.copy(alpha = 0.05f)),
                startY = topPad,
                endY = topPad + chartH
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
