package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed

@Composable
fun PingChart(
    latenciesMs: List<Double>,
    modifier: Modifier = Modifier
) {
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

        if (latenciesMs.size < 2) return@Canvas
        val maxVal = (latenciesMs.maxOrNull() ?: 100.0).coerceAtLeast(25.0)
        val avgVal = latenciesMs.average()
        val avgY = (h - pad) - ((avgVal / maxVal).toFloat().coerceIn(0f, 1f)) * (h - 2 * pad)

        // Average dashed line
        drawLine(
            color = StatusAmber.copy(alpha = 0.85f),
            start = Offset(pad, avgY),
            end = Offset(w - pad, avgY),
            strokeWidth = 1.6.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )

        val linePath = Path()
        val fillPath = Path()
        val points = latenciesMs.mapIndexed { idx, ms ->
            val x = pad + (idx.toFloat() / (latenciesMs.size - 1).coerceAtLeast(1)) * (w - 2 * pad)
            val norm = (ms / maxVal).toFloat().coerceIn(0f, 1f)
            val y = (h - pad) - norm * (h - 2 * pad)
            Offset(x, y)
        }

        linePath.moveTo(points.first().x, points.first().y)
        fillPath.moveTo(points.first().x, h - pad)
        fillPath.lineTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val midX = (prev.x + cur.x) / 2f
            linePath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
            fillPath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
        }
        fillPath.lineTo(points.last().x, h - pad)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF4FC3F7).copy(alpha = 0.35f), Color.Transparent),
                startY = pad,
                endY = h - pad
            )
        )
        drawPath(
            path = linePath,
            color = Color(0xFF4FC3F7),
            style = Stroke(width = 2.6.dp.toPx())
        )

        points.forEachIndexed { idx, pt ->
            val ms = latenciesMs[idx]
            val dotColor = when {
                ms < 40.0 -> StatusGreen
                ms < 120.0 -> StatusAmber
                else -> StatusRed
            }
            drawCircle(color = dotColor, radius = 3.8.dp.toPx(), center = pt)
        }
    }
}
