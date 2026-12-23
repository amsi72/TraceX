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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen

@Composable
fun PingLineChart(
    samples: List<Double>,
    lineColor: Color = StatusGreen,
    averageLine: Double? = null,
    unitLabel: String = "",
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val textColor = android.graphics.Color.argb(
        200,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = if (unitLabel.isNotBlank()) 54.dp.toPx() else 8.dp.toPx()
        val w = size.width - leftPad
        val h = size.height - 6.dp.toPx()
        val maxVal = (samples.maxOrNull() ?: 10.0).coerceAtLeast(10.0) * 1.15
        val labelPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 9.5.sp.toPx()
            isAntiAlias = true
        }

        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(gridColor, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1f)
            if (unitLabel.isNotBlank()) {
                val v = maxVal * (1.0 - i / 4.0)
                drawContext.canvas.nativeCanvas.drawText(
                    "${v.toInt()} $unitLabel",
                    2.dp.toPx(),
                    (y + 4.dp.toPx()).coerceAtLeast(10.dp.toPx()),
                    labelPaint
                )
            }
        }
        for (c in 0..6) {
            val x = leftPad + w * (c / 6f)
            drawLine(gridColor.copy(alpha = 0.2f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        }
        if (samples.isEmpty()) return@Canvas
        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { idx, v ->
                val x = leftPad + w * (idx.toFloat() / (samples.size - 1))
                val y = h - ((v / maxVal).toFloat().coerceIn(0f, 1f) * h)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }
        if (averageLine != null && averageLine > 0.0) {
            val avgY = h - ((averageLine / maxVal).toFloat().coerceIn(0f, 1f) * h)
            drawLine(StatusAmber, Offset(leftPad, avgY), Offset(size.width, avgY), strokeWidth = 3f)
        }
    }
}
