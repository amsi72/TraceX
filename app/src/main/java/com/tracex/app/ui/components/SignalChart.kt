package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tracex.app.engine.WifiAccessPoint

private val chartPalette = listOf(
    Color(0xFF4FC3F7),
    Color(0xFF26A69A),
    Color(0xFFFFB300),
    Color(0xFFAB47BC),
    Color(0xFFEF5350),
    Color(0xFF66BB6A)
)

@Composable
fun WifiChannelRadarChart(
    accessPoints: List<WifiAccessPoint>,
    band: String,
    modifier: Modifier = Modifier
) {
    val filtered = accessPoints.filter { it.bandLabel == band }.take(10)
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

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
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
            val color = chartPalette[idx % chartPalette.size]
            val normX = ((ap.channel - minCh) / (maxCh - minCh)).coerceIn(0.05f, 0.95f)
            val centerX = pad + normX * (w - 2 * pad)
            val halfSpan = when (band) {
                "2.4 GHz" -> (w - 2 * pad) * 0.14f
                else -> (w - 2 * pad) * (ap.channelWidthMhz / 640f).coerceIn(0.04f, 0.28f)
            }
            val normH = ((ap.rssiDbm + 100f) / 75f).coerceIn(0.08f, 0.95f)
            val peakY = (h - pad) - normH * (h - 2 * pad)

            val path = Path().apply {
                moveTo((centerX - halfSpan).coerceAtLeast(pad), h - pad)
                quadraticTo(
                    centerX,
                    peakY - (h - pad - peakY) * 0.45f,
                    (centerX + halfSpan).coerceAtMost(w - pad),
                    h - pad
                )
            }
            drawPath(path = path, color = color.copy(alpha = 0.22f))
            drawPath(path = path, color = color, style = Stroke(width = 2.2.dp.toPx()))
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
            .height(200.dp)
    ) {
        val w = size.width
        val h = size.height
        val pad = 14.dp.toPx()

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
            val color = chartPalette[idx % chartPalette.size]
            val path = Path()
            values.forEachIndexed { i, dbm ->
                val x = pad + (i.toFloat() / (values.size - 1).coerceAtLeast(1)) * (w - 2 * pad)
                val norm = ((dbm + 100f) / 75f).coerceIn(0f, 1f)
                val y = (h - pad) - norm * (h - 2 * pad)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = color, style = Stroke(width = 2.2.dp.toPx()))
        }
    }
}
