package com.tracex.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
        205,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    val lastVal = samples.lastOrNull()?.toFloat() ?: 0f
    val smoothLast by animateFloatAsState(
        targetValue = lastVal,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "ping_last_val"
    )
    val targetMax = ((samples.maxOrNull() ?: 10.0).coerceAtLeast(10.0) * 1.18).toFloat()
    val smoothMax by animateFloatAsState(
        targetValue = targetMax,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "ping_max_scale"
    )
    val pulse = rememberInfiniteTransition(label = "ping_pulse")
    val pulseR by pulse.animateFloat(
        initialValue = 3.5f,
        targetValue = 7.5f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ping_dot_r"
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = if (unitLabel.isNotBlank()) 54.dp.toPx() else 8.dp.toPx()
        val rightPad = 8.dp.toPx()
        val w = size.width - leftPad - rightPad
        val h = size.height - 8.dp.toPx()
        val maxVal = smoothMax.coerceAtLeast(10f)
        val labelPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 9.5.sp.toPx()
            isAntiAlias = true
        }

        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + w, y), strokeWidth = 1f)
            if (unitLabel.isNotBlank()) {
                val v = maxVal * (1f - i / 4f)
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

        val pts = samples.mapIndexed { idx, v ->
            val eff = if (idx == samples.lastIndex) smoothLast else v.toFloat()
            val x = if (samples.size == 1) leftPad + w * 0.5f else leftPad + w * (idx.toFloat() / (samples.size - 1))
            val y = h - ((eff / maxVal).coerceIn(0f, 1f) * h)
            Offset(x, y)
        }

        if (pts.size >= 2) {
            val smoothPath = buildSmoothBezierPath(pts)
            val fillPath = Path().apply {
                addPath(smoothPath)
                lineTo(pts.last().x, h)
                lineTo(pts.first().x, h)
                close()
            }
            drawPath(
                fillPath,
                brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.30f), Color.Transparent))
            )
            drawPath(
                smoothPath,
                color = lineColor,
                style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        val tip = pts.last()
        drawCircle(color = lineColor.copy(alpha = 0.30f), radius = pulseR.dp.toPx(), center = tip)
        drawCircle(color = lineColor, radius = 3.5.dp.toPx(), center = tip)

        if (averageLine != null && averageLine > 0.0) {
            val avgY = h - ((averageLine.toFloat() / maxVal).coerceIn(0f, 1f) * h)
            drawLine(
                color = StatusAmber,
                start = Offset(leftPad, avgY),
                end = Offset(leftPad + w, avgY),
                strokeWidth = 2.4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        }
    }
}
