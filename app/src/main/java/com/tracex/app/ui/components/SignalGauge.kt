package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SignalGauge(
    dbm: Int,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val clamped = dbm.coerceIn(-100, -20)
    val fraction = (clamped + 100f) / 80f
    val activeColor = when {
        clamped >= -55 -> StatusGreen
        clamped >= -75 -> StatusAmber
        else -> StatusRed
    }

    Box(
        modifier = modifier
            .width(220.dp)
            .height(145.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val arcDiameter = minOf(size.width, size.height * 1.75f) - stroke
            val left = (size.width - arcDiameter) / 2f
            val top = 12.dp.toPx()

            drawArc(
                color = Color(0xFF1E324F),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = 180f,
                sweepAngle = 180f * fraction,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            val cx = left + arcDiameter / 2f
            val cy = top + arcDiameter / 2f
            val angleRad = (180.0 + 180.0 * fraction) * PI / 180.0
            val needleLen = arcDiameter * 0.36f
            val endX = cx + (cos(angleRad) * needleLen).toFloat()
            val endY = cy + (sin(angleRad) * needleLen).toFloat()
            drawLine(
                color = Color(0xFF4FC3F7),
                start = Offset(cx, cy),
                end = Offset(endX, endY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFF4FC3F7),
                radius = 7.dp.toPx(),
                center = Offset(cx, cy)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$dbm dBm",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = activeColor
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
