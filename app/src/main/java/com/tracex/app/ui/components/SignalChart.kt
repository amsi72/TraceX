package com.tracex.app.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.engine.WifiAccessPoint

val CONNECTED_WIFI_COLOR = Color(0xFF00E5FF)

val wifiChartPalette = listOf(
    Color(0xFF26A69A),
    Color(0xFFFFB300),
    Color(0xFFCE93D8),
    Color(0xFFEF5350),
    Color(0xFF66BB6A),
    Color(0xFFFF7043)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiChannelRadarChart(
    accessPoints: List<WifiAccessPoint>,
    band: String,
    connectedBssid: String = "",
    modifier: Modifier = Modifier
) {
    val filtered = accessPoints
        .filter { it.bandLabel == band }
        .sortedByDescending { it.bssid.equals(connectedBssid, ignoreCase = true) }
        .take(8)

    val minCh = when (band) {
        "2.4 GHz" -> 1f
        "5 GHz" -> 32f
        else -> 1f
    }
    val maxCh = when (band) {
        "2.4 GHz" -> 14f
        "5 GHz" -> 170f
        else -> 100f
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .padding(horizontal = 4.dp)
        ) {
            val leftPad = 42.dp.toPx()
            val rightPad = 12.dp.toPx()
            val topPad = 24.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baseY = topPad + chartH

            val axisPaint = Paint().apply {
                color = android.graphics.Color.argb(180, 160, 185, 210)
                textSize = 24f
                isAntiAlias = true
            }

            // Horizontal dBm grid lines (-30, -50, -70, -90)
            listOf(-30, -50, -70, -90).forEach { db ->
                val frac = ((db + 100f) / 70f).coerceIn(0f, 1f)
                val y = baseY - frac * chartH
                drawLine(
                    color = Color(0xFF1F3554),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + chartW, y),
                    strokeWidth = 1f
                )
                drawContext.canvas.nativeCanvas.drawText("$db", 4f, y + 8f, axisPaint)
            }

            // Channel X-axis labels
            val chTicks = when (band) {
                "2.4 GHz" -> listOf(1, 3, 6, 9, 11, 14)
                "5 GHz" -> listOf(36, 52, 100, 132, 149, 165)
                else -> listOf(1, 21, 45, 69, 93)
            }
            chTicks.forEach { ch ->
                val x = leftPad + ((ch - minCh) / (maxCh - minCh)).coerceIn(0f, 1f) * chartW
                drawContext.canvas.nativeCanvas.drawText("C$ch", x - 14f, size.height - 4f, axisPaint)
            }

            // Draw anchored parabolas & peak labels
            filtered.forEachIndexed { idx, ap ->
                val isConn = connectedBssid.isNotBlank() && ap.bssid.equals(connectedBssid, ignoreCase = true)
                val color = if (isConn) CONNECTED_WIFI_COLOR else wifiChartPalette[idx % wifiChartPalette.size]
                val centerCh = ap.channel.toFloat().coerceIn(minCh, maxCh)
                val halfSpanCh = when (ap.channelWidthMhz) {
                    320 -> if (band == "2.4 GHz") 4f else 32f
                    160 -> if (band == "2.4 GHz") 3.5f else 16f
                    80 -> if (band == "2.4 GHz") 3f else 8f
                    40 -> if (band == "2.4 GHz") 2.5f else 4f
                    else -> if (band == "2.4 GHz") 2f else 2f
                }

                val centerX = leftPad + ((centerCh - minCh) / (maxCh - minCh)).coerceIn(0f, 1f) * chartW
                val leftX = (leftPad + (((centerCh - halfSpanCh) - minCh) / (maxCh - minCh)) * chartW).coerceIn(leftPad, leftPad + chartW)
                val rightX = (leftPad + (((centerCh + halfSpanCh) - minCh) / (maxCh - minCh)) * chartW).coerceIn(leftPad, leftPad + chartW)

                val strengthFrac = ((ap.rssiDbm + 100f) / 70f).coerceIn(0.08f, 1f)
                val peakY = baseY - (strengthFrac * chartH)

                val fillPath = Path().apply {
                    moveTo(leftX, baseY)
                    quadraticTo(centerX, peakY - (baseY - peakY) * 0.85f, rightX, baseY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = if (isConn) 0.42f else 0.24f), color.copy(alpha = 0.03f)),
                        startY = peakY,
                        endY = baseY
                    )
                )

                val strokePath = Path().apply {
                    moveTo(leftX, baseY)
                    quadraticTo(centerX, peakY - (baseY - peakY) * 0.85f, rightX, baseY)
                }
                drawPath(
                    path = strokePath,
                    color = color,
                    style = Stroke(width = if (isConn) 3.5.dp.toPx() else 2.dp.toPx())
                )

                // Exact quadratic crest point at t = 0.5: y(0.5) = 0.25*baseY + 0.5*ctrlY + 0.25*baseY
                val ctrlY = peakY - (baseY - peakY) * 0.85f
                val crestY = 0.5f * baseY + 0.5f * ctrlY
                drawCircle(color = color, radius = if (isConn) 5.dp.toPx() else 3.5.dp.toPx(), center = Offset(centerX, crestY))

                val labelPaint = Paint().apply {
                    this.color = android.graphics.Color.WHITE
                    textSize = if (isConn) 25f else 21f
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = isConn
                    isAntiAlias = true
                }
                val shortName = ap.ssid.take(10)
                drawContext.canvas.nativeCanvas.drawText(shortName, centerX, (crestY - 12f).coerceAtLeast(18f), labelPaint)
            }
        }

        if (filtered.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filtered.forEachIndexed { idx, ap ->
                    val isConn = connectedBssid.isNotBlank() && ap.bssid.equals(connectedBssid, ignoreCase = true)
                    val color = if (isConn) CONNECTED_WIFI_COLOR else wifiChartPalette[idx % wifiChartPalette.size]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                        Text(
                            text = "${ap.ssid.take(12)} (C${ap.channel}/${ap.channelWidthMhz}MHz • ${ap.rssiDbm} dBm)",
                            fontSize = 11.sp,
                            fontWeight = if (isConn) FontWeight.Bold else FontWeight.Medium,
                            color = if (isConn) CONNECTED_WIFI_COLOR else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WifiTemporalChart(
    historyBySsid: Map<String, List<Int>>,
    connectedSsid: String = "",
    modifier: Modifier = Modifier
) {
    val entries = historyBySsid.entries
        .sortedByDescending { it.key.equals(connectedSsid, ignoreCase = true) }
        .take(6)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .padding(horizontal = 4.dp)
        ) {
            val leftPad = 42.dp.toPx()
            val rightPad = 10.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomPad = 14.dp.toPx()
            val w = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val h = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baseY = topPad + h

            val axisPaint = Paint().apply {
                color = android.graphics.Color.argb(180, 160, 185, 210)
                textSize = 24f
                isAntiAlias = true
            }

            listOf(-30, -50, -70, -90).forEach { db ->
                val frac = ((db + 100f) / 70f).coerceIn(0f, 1f)
                val y = baseY - frac * h
                drawLine(color = Color(0xFF1F3554), start = Offset(leftPad, y), end = Offset(leftPad + w, y), strokeWidth = 1f)
                drawContext.canvas.nativeCanvas.drawText("$db", 4f, y + 8f, axisPaint)
            }

            entries.forEachIndexed { idx, (ssid, samples) ->
                if (samples.isEmpty()) return@forEachIndexed
                val isConn = connectedSsid.isNotBlank() && ssid.equals(connectedSsid, ignoreCase = true)
                val color = if (isConn) CONNECTED_WIFI_COLOR else wifiChartPalette[idx % wifiChartPalette.size]
                val step = if (samples.size > 1) w / (samples.size - 1).coerceAtLeast(1) else w
                val path = Path()
                samples.forEachIndexed { i, dbm ->
                    val x = leftPad + i * step
                    val y = baseY - (((dbm + 100f) / 70f).coerceIn(0f, 1f) * h)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path = path, color = color, style = Stroke(width = if (isConn) 3.5.dp.toPx() else 2.2.dp.toPx()))
                val lastX = leftPad + (samples.size - 1) * step
                val lastY = baseY - (((samples.last() + 100f) / 70f).coerceIn(0f, 1f) * h)
                drawCircle(color = color, radius = if (isConn) 5.dp.toPx() else 3.5.dp.toPx(), center = Offset(lastX, lastY))
            }
        }

        entries.forEachIndexed { idx, (ssid, samples) ->
            val isConn = connectedSsid.isNotBlank() && ssid.equals(connectedSsid, ignoreCase = true)
            val color = if (isConn) CONNECTED_WIFI_COLOR else wifiChartPalette[idx % wifiChartPalette.size]
            val cur = samples.lastOrNull() ?: -100
            val min = samples.minOrNull() ?: cur
            val max = samples.maxOrNull() ?: cur
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                    Text(
                        text = if (isConn) "$ssid (Conectada)" else ssid,
                        fontSize = 12.sp,
                        fontWeight = if (isConn) FontWeight.Bold else FontWeight.Medium,
                        color = if (isConn) CONNECTED_WIFI_COLOR else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Atual: $cur • Mín: $min • Máx: $max dBm",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
