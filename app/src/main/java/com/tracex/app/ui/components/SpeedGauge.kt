package com.tracex.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.TraceXPrimaryDark
import com.tracex.app.ui.theme.TraceXPrimaryLight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpeedometerGauge(
    mbps: Double,
    phaseLabel: String,
    isUpload: Boolean = false,
    subtitle: String = "",
    modifier: Modifier = Modifier
) {
    val maxScale = when {
        mbps > 500.0 -> 1000.0
        mbps > 250.0 -> 500.0
        mbps > 100.0 -> 300.0
        else -> 100.0
    }
    val targetNorm = (mbps / maxScale).toFloat().coerceIn(0f, 1f)
    val animatedNorm by animateFloatAsState(
        targetValue = targetNorm,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "speed_arc_norm"
    )
    val animatedMbps by animateFloatAsState(
        targetValue = mbps.toFloat().coerceAtLeast(0f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "speed_value"
    )

    val startAngle = 140f
    val sweepTotal = 260f
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val accent = if (isUpload) StatusOrange else TraceXPrimaryDark
    val endAccent = if (isUpload) Color(0xFFFFAB40) else StatusGreen
    val scaleTextColor = android.graphics.Color.argb(
        185,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    Box(modifier = modifier.size(252.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val inset = stroke + 14.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension / 2f - 4.dp.toPx()

            // Calibrated subtle outer ticks
            val labelPaint = android.graphics.Paint().apply {
                color = scaleTextColor
                textSize = 9.sp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
            }
            for (step in 0..20) {
                val deg = startAngle + (sweepTotal * step / 20f)
                val rad = deg * (PI / 180.0)
                val major = step % 5 == 0
                val r1 = outerR - 2.dp.toPx()
                val r2 = r1 - (if (major) 7.dp.toPx() else 3.5.dp.toPx())
                drawLine(
                    color = if (major) accent.copy(alpha = 0.65f) else tickColor,
                    start = Offset(center.x + (r1 * cos(rad)).toFloat(), center.y + (r1 * sin(rad)).toFloat()),
                    end = Offset(center.x + (r2 * cos(rad)).toFloat(), center.y + (r2 * sin(rad)).toFloat()),
                    strokeWidth = if (major) 2.2f else 1.2f,
                    cap = StrokeCap.Round
                )
                if (major) {
                    val markVal = ((maxScale * step) / 20.0).toInt()
                    val rTxt = outerR - 30.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(
                        "$markVal",
                        center.x + (rTxt * cos(rad)).toFloat(),
                        center.y + (rTxt * sin(rad)).toFloat() + 3.dp.toPx(),
                        labelPaint
                    )
                }
            }

            // Track arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Active glowing progress arc (completely clean center — NO overlapping needle!)
            val activeSweep = (sweepTotal * animatedNorm).coerceAtLeast(1.5f)
            drawArc(
                brush = Brush.horizontalGradient(listOf(TraceXPrimaryLight, accent, endAccent)),
                startAngle = startAngle,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Glowing tip indicator riding on the outer arc
            val tipRad = (startAngle + activeSweep) * (PI / 180.0)
            val arcRadius = arcSize.width / 2f
            val tipCenter = Offset(
                x = center.x + (arcRadius * cos(tipRad)).toFloat(),
                y = center.y + (arcRadius * sin(tipRad)).toFloat()
            )
            drawCircle(color = endAccent.copy(alpha = 0.35f), radius = 12.dp.toPx(), center = tipCenter)
            drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = tipCenter)
        }

        // Completely unobstructed central readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = phaseLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "%.1f".format(animatedMbps),
                fontSize = 36.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Mbps  •  %.1f MB/s".format(animatedMbps / 8.0),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
