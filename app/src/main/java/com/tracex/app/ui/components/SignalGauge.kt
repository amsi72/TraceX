package com.tracex.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
    val targetFraction = (clamped + 100f) / 80f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "signal_gauge_needle"
    )
    val activeColor = when {
        clamped >= -55 -> StatusGreen
        clamped >= -75 -> StatusAmber
        else -> StatusRed
    }

    Box(
        modifier = modifier
            .width(236.dp)
            .height(162.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val arcDiameter = minOf(size.width, size.height * 1.65f) - stroke
            val left = (size.width - arcDiameter) / 2f
            val top = 10.dp.toPx()
            val cx = left + arcDiameter / 2f
            val cy = top + arcDiameter / 2f

            drawArc(
                color = Color(0xFF1A2A42),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            val gradBrush = Brush.sweepGradient(
                0.0f to StatusRed,
                0.45f to StatusAmber,
                0.85f to StatusGreen,
                1.0f to StatusGreen,
                center = Offset(cx, cy)
            )
            drawArc(
                brush = gradBrush,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Rim pointer marker outside text zone
            val angleRad = (180.0 + 180.0 * animatedFraction) * PI / 180.0
            val rOuter = arcDiameter / 2f + stroke * 0.45f
            val rInner = arcDiameter / 2f - stroke * 0.85f
            val outerPt = Offset(cx + (cos(angleRad) * rOuter).toFloat(), cy + (sin(angleRad) * rOuter).toFloat())
            val innerPt = Offset(cx + (cos(angleRad) * rInner).toFloat(), cy + (sin(angleRad) * rInner).toFloat())
            drawLine(
                color = Color.White,
                start = innerPt,
                end = outerPt,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFF4FC3F7),
                radius = 6.dp.toPx(),
                center = outerPt
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 18.dp)
        ) {
            Text(
                text = "$dbm dBm",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = activeColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
