package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen

@Composable
fun PingLineChart(
    samples: List<Double>,
    lineColor: Color = StatusGreen,
    averageLine: Double? = null,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        if (samples.isEmpty()) return@Canvas
        val maxVal = (samples.maxOrNull() ?: 10.0).coerceAtLeast(10.0) * 1.15
        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { idx, v ->
                val x = w * (idx.toFloat() / (samples.size - 1))
                val y = h - ((v / maxVal).toFloat().coerceIn(0f, 1f) * h)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }
        if (averageLine != null && averageLine > 0.0) {
            val avgY = h - ((averageLine / maxVal).toFloat().coerceIn(0f, 1f) * h)
            drawLine(StatusAmber, Offset(0f, avgY), Offset(w, avgY), strokeWidth = 3f)
        }
    }
}
