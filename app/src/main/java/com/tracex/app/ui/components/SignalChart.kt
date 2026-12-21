package com.tracex.app.ui.components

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.engine.WifiAccessPoint

val wifiChartPalette = listOf(
    Color(0xFF4FC3F7),
    Color(0xFF26A69A),
    Color(0xFFFFB300),
    Color(0xFFCE93D8),
    Color(0xFFEF5350),
    Color(0xFF66BB6A)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiChannelRadarChart(
    accessPoints: List<WifiAccessPoint>,
    band: String,
    modifier: Modifier = Modifier
) {
    val filtered = accessPoints.filter { it.bandLabel == band }.take(6)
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
                .height(225.dp)
        ) {
            val w = size.width
            val h = size.height
            val pad = 16.dp.toPx()

            for (i in 0..4) {
                val y = pad + (h - 2 * pad) * (i / 4f)
                drawLine(
                    color = Color(0xFF223652),
                    start = Offset(pad, y),
                    end = Offset(w - pad, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            filtered.forEachIndexed { idx, ap ->
                val color = wifiChartPalette[idx % wifiChartPalette.size]
                val normX = ((ap.channel - minCh) / (maxCh - minCh)).coerceIn(0.06f, 0.94f)
                val centerX = pad + normX * (w - 2 * pad)
                val halfSpan = when (band) {
                    "2.4 GHz" -> (w - 2 * pad) * 0.15f
                    else -> (w - 2 * pad) * (ap.channelWidthMhz / 620f).coerceIn(0.05f, 0.28f)
                }
                val normH = ((ap.rssiDbm + 100f) / 75f).coerceIn(0.10f, 0.94f)
                val peakY = (h - pad) - normH * (h - 2 * pad)

                val path = Path().apply {
                    moveTo((centerX - halfSpan).coerceAtLeast(pad), h - pad)
                    quadraticTo(
                        centerX,
                        peakY - (h - pad - peakY) * 0.42f,
                        (centerX + halfSpan).coerceAtMost(w - pad),
                        h - pad
                    )
                }
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.36f), Color.Transparent),
                        startY = peakY,
                        endY = h - pad
                    )
                )
                drawPath(path = path, color = color, style = Stroke(width = 2.5.dp.toPx()))
                drawCircle(color = color, radius = 4.dp.toPx(), center = Offset(centerX, peakY))
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filtered.forEachIndexed { idx, ap ->
                val color = wifiChartPalette[idx % wifiChartPalette.size]
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
                    Text(
                        text = "${ap.ssid} (Ch ${ap.channel}, ${ap.rssiDbm} dBm)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun WifiTemporalSignalChart(
    series: Map<String, List<Int>>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(215.dp)
    ) {
        val w = size.width
        val h = size.height
        val pad = 16.dp.toPx()

        for (i in 0..4) {
            val y = pad + (h - 2 * pad) * (i / 4f)
            drawLine(
                color = Color(0xFF223652),
                start = Offset(pad, y),
                end = Offset(w - pad, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        series.entries.take(6).forEachIndexed { idx, (_, values) ->
            if (values.size < 2) return@forEachIndexed
            val color = wifiChartPalette[idx % wifiChartPalette.size]
            val path = Path()
            val fill = Path()
            values.forEachIndexed { i, dbm ->
                val x = pad + (i.toFloat() / (values.size - 1).coerceAtLeast(1)) * (w - 2 * pad)
                val norm = ((dbm + 100f) / 75f).coerceIn(0f, 1f)
                val y = (h - pad) - norm * (h - 2 * pad)
                if (i == 0) {
                    path.moveTo(x, y)
                    fill.moveTo(x, h - pad)
                    fill.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(w - pad, h - pad)
            fill.close()
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.22f), Color.Transparent),
                    startY = pad,
                    endY = h - pad
                )
            )
            drawPath(path = path, color = color, style = Stroke(width = 2.4.dp.toPx()))
        }
    }
}
