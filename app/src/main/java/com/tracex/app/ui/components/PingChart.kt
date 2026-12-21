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

@Composable
fun PingChart(
    latenciesMs: List<Double>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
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

        if (latenciesMs.size < 2) return@Canvas
        val maxVal = (latenciesMs.maxOrNull() ?: 100.0).coerceAtLeast(20.0)
        val path = Path()
        latenciesMs.forEachIndexed { idx, ms ->
            val x = pad + (idx.toFloat() / (latenciesMs.size - 1).coerceAtLeast(1)) * (w - 2 * pad)
            val norm = (ms / maxVal).toFloat().coerceIn(0f, 1f)
            val y = (h - pad) - norm * (h - 2 * pad)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = Color(0xFF4FC3F7), radius = 3.dp.toPx(), center = Offset(x, y))
        }
        drawPath(path = path, color = Color(0xFF4FC3F7), style = Stroke(width = 2.4.dp.toPx()))
    }
}
