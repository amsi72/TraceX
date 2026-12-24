package com.tracex.app.ui.tools

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.VideoStreamProgress
import com.tracex.app.engine.WebTestResult
import com.tracex.app.engine.WebVideoTestEngine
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

@Composable
fun WebVideoTestScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Video, 1 = Web

    // Video state
    var videoProgress by remember {
        mutableStateOf(
            VideoStreamProgress(0L, 0L, "720p", 0.0, 0f, List(16) { 0.05f }, false)
        )
    }
    var videoJob by remember { mutableStateOf<Job?>(null) }

    // Web state
    var webUrl by remember { mutableStateOf("") }
    var webRunning by remember { mutableStateOf(false) }
    var lastWeb by remember { mutableStateOf<WebTestResult?>(null) }
    val webHistory = remember { mutableStateListOf<WebTestResult>() }

    Scaffold(
        topBar = { TraceXTopBar(title = stringResource(R.string.tool_web_video), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Segmented tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(stringResource(R.string.wv_tab_video), stringResource(R.string.wv_tab_web)).forEachIndexed { idx, label ->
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
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (tab == 0) {
                val running = videoJob?.isActive == true
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                value = if (videoProgress.startupPlayTimeMs > 0) "${videoProgress.startupPlayTimeMs} ms" else "--",
                                label = stringResource(R.string.wv_play_time),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                value = if (videoProgress.isFinished || running) "${videoProgress.totalBufferTimeMs} ms" else "--",
                                label = stringResource(R.string.wv_buffer_time),
                                color = if (videoProgress.totalBufferTimeMs == 0L) StatusGreen else StatusAmber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        // Video Diagnostic Monitor Frame
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF0A162D), Color(0xFF123468), Color(0xFF0E7490))
                                    )
                                )
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Text(
                                text = videoProgress.resolutionLabel,
                                color = Color.Black,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .background(Color.White, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .align(Alignment.Center),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                Text(
                                    text = stringResource(R.string.wv_stream_label),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = if (videoProgress.currentBitrateMbps > 0.0) {
                                        "%.1f Mbps • %s".format(videoProgress.currentBitrateMbps, videoProgress.resolutionLabel)
                                    } else {
                                        stringResource(R.string.wv_ready)
                                    },
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    item {
                        SectionCard(stringResource(R.string.wv_spike_chart)) {
                            val lineColor = MaterialTheme.colorScheme.primary
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                    .padding(6.dp)
                            ) {
                                val pts = videoProgress.spikeHistory
                                if (pts.size >= 2) {
                                    val path = Path()
                                    val step = size.width / (pts.size - 1)
                                    pts.forEachIndexed { i, v ->
                                        val x = i * step
                                        val y = size.height * (1f - v.coerceIn(0.05f, 0.95f))
                                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(path, color = lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                                }
                            }
                            if (running || videoProgress.progressFraction > 0f) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { videoProgress.progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                                )
                            }
                            videoProgress.error?.let { err ->
                                Text(err, color = StatusRed, fontSize = 12.sp)
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                if (running) {
                                    videoJob?.cancel()
                                } else {
                                    videoJob = scope.launch {
                                        WebVideoTestEngine.runVideoStreamTestFlow().collect { p ->
                                            videoProgress = p
                                        }
                                    }
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (running) stringResource(R.string.stop) else stringResource(R.string.wv_start_test))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = webUrl,
                            onValueChange = { webUrl = it },
                            label = { Text(stringResource(R.string.wv_url_hint)) },
                            singleLine = true,
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Aleatório" to "", "Google" to "google.com", "Cloudflare" to "cloudflare.com", "GitHub" to "github.com", "UOL" to "uol.com.br").forEach { (lbl, target) ->
                                FilterChip(
                                    selected = webUrl == target,
                                    onClick = { webUrl = target },
                                    label = { Text(lbl, fontSize = 11.sp) },
                                    colors = traceXFilterChipColors()
                                )
                            }
                        }
                    }

                    item {
                        val r = lastWeb
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                value = r?.url ?: "--",
                                label = "URL",
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.3f)
                            )
                            MetricTile(
                                value = if (r != null && r.error == null) "${r.totalMs} ms" else "--",
                                label = stringResource(R.string.wv_total_time),
                                color = StatusGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        val r = lastWeb
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricTile(if (r != null && r.error == null) "${r.requestMs}" else "--", stringResource(R.string.wv_request_ms), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.responseMs}" else "--", stringResource(R.string.wv_response_ms), StatusGreen, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.processingMs}" else "--", stringResource(R.string.wv_processing_ms), StatusAmber, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.otherMs}" else "--", stringResource(R.string.wv_other_ms), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                    }

                    lastWeb?.error?.let { err ->
                        item { Text(err, color = StatusRed, fontSize = 12.sp) }
                    }

                    item {
                        Button(
                            onClick = {
                                if (!webRunning) {
                                    webRunning = true
                                    scope.launch {
                                        val res = WebVideoTestEngine.runWebTest(webUrl)
                                        lastWeb = res
                                        if (res.error == null) webHistory.add(0, res)
                                        webRunning = false
                                    }
                                }
                            },
                            enabled = !webRunning,
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (webRunning) stringResource(R.string.wv_running) else stringResource(R.string.wv_start_test))
                        }
                    }

                    if (webHistory.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.nav_history), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        items(webHistory) { h ->
                            SectionCard(h.url) {
                                DetailRow(stringResource(R.string.wv_total_time), "${h.totalMs} ms (HTTP ${h.httpCode})")
                                DetailRow("Size", "%.1f KB".format(h.sizeKb))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = color, maxLines = 1)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
