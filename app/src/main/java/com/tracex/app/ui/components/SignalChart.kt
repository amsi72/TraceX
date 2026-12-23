package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tracex.app.engine.WifiAccessPoint
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.StatusPurple
import com.tracex.app.ui.theme.TraceXPrimaryDark

@Composable
fun WifiTemporalChart(
    series: Map<String, List<Int>>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val palette = listOf(StatusGreen, TraceXPrimaryDark, StatusAmber, StatusOrange, StatusPurple)

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        series.entries.take(5).forEachIndexed { idx, (_, values) ->
            if (values.size < 2) return@forEachIndexed
            val color = palette[idx % palette.size]
            val path = Path()
            values.forEachIndexed { i, dbm ->
                val x = w * (i.toFloat() / (values.size - 1).coerceAtLeast(1))
                val norm = ((dbm.coerceIn(-100, -20) + 100) / 80f).coerceIn(0f, 1f)
                val y = h - (norm * h)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 3f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun ChannelRadarChart(
    aps: List<WifiAccessPoint>,
    band: String,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val palette = listOf(StatusGreen, TraceXPrimaryDark, StatusAmber, StatusOrange, StatusPurple)
    val minCh = if (band == "2.4 GHz") 1f else 36f
    val maxCh = if (band == "2.4 GHz") 14f else 165f

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        aps.filter { it.band == band }.take(8).forEachIndexed { idx, ap ->
            val color = if (ap.isConnected) StatusGreen else palette[(idx + 1) % palette.size]
            val centerX = (((ap.centerChannel.takeIf { it > 0 } ?: ap.channel) - minCh) / (maxCh - minCh)).coerceIn(0.05f, 0.95f) * w
            val halfSpan = (w * when (ap.widthMhz) {
                320 -> 0.24f
                160 -> 0.18f
                80 -> 0.13f
                40 -> 0.09f
                else -> 0.06f
            })
            val normH = ((ap.rssi.coerceIn(-100, -25) + 100) / 75f).coerceIn(0.1f, 0.95f)
            val peakY = h - (normH * h)

            val path = Path().apply {
                moveTo((centerX - halfSpan).coerceAtLeast(0f), h)
                quadraticTo(centerX, peakY - (h - peakY) * 0.45f, (centerX + halfSpan).coerceAtMost(w), h)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(color.copy(alpha = if (ap.isConnected) 0.45f else 0.22f), Color.Transparent))
            )
            drawPath(path = path, color = color, style = Stroke(width = if (ap.isConnected) 4f else 2.2f))
        }
    }
}

@Composable
fun SparklineChart(
    points: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val path = Path()
        points.forEachIndexed { idx, v ->
            val x = w * (idx.toFloat() / (points.size - 1))
            val y = h - (v.coerceIn(0.05f, 0.98f) * h)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = lineColor, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
    }
}
