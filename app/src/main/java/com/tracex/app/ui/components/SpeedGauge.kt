package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.TraceXPrimaryDark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpeedometerGauge(
    mbps: Double,
    phaseLabel: String,
    isUpload: Boolean = false,
    modifier: Modifier = Modifier
) {
    val maxScale = when {
        mbps > 500 -> 1000.0
        mbps > 100 -> 500.0
        else -> 100.0
    }
    val norm = (mbps / maxScale).toFloat().coerceIn(0f, 1f)
    val startAngle = 150f
    val sweepTotal = 240f
    val needleAngleRad = (startAngle + sweepTotal * norm) * (PI / 180.0)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val accent = if (isUpload) StatusOrange else StatusGreen

    Box(modifier = modifier.size(240.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val arcSize = Size(size.width - stroke * 2, size.height - stroke * 2)
            val topLeft = Offset(stroke, stroke)
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(TraceXPrimaryDark, accent, accent)),
                startAngle = startAngle,
                sweepAngle = sweepTotal * norm,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - stroke * 1.4f
            val tip = Offset(
                x = center.x + (radius * cos(needleAngleRad)).toFloat(),
                y = center.y + (radius * sin(needleAngleRad)).toFloat()
            )
            drawLine(accent, center, tip, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(accent, radius = 8.dp.toPx(), center = center)
            drawCircle(Color(0xFF0B1220), radius = 4.dp.toPx(), center = center)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(phaseLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "%.1f".format(mbps),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text("Mbps  •  %.1f MB/s".format(mbps / 8.0), fontSize = 12.sp, color = accent)
        }
    }
}
