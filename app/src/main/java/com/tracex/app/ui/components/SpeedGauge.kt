package com.tracex.app.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.nativeCanvas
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
fun SpeedGauge(
    mbps: Double,
    phaseLabel: String,
    maxScaleMbps: Double = 1000.0,
    modifier: Modifier = Modifier
) {
    val targetFraction = (mbps / maxScaleMbps).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "speed_gauge_needle"
    )

    Box(
        modifier = modifier
            .width(276.dp)
            .height(194.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val arcSize = minOf(size.width, size.height * 1.65f) - stroke - 26.dp.toPx()
            val left = (size.width - arcSize) / 2f
            val top = 22.dp.toPx()
            val cx = left + arcSize / 2f
            val cy = top + arcSize / 2f

            drawArc(
                color = Color(0xFF1A2A42),
                startAngle = 160f,
                sweepAngle = 220f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcSize, arcSize),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            drawArc(
                brush = Brush.horizontalGradient(
                    colors = listOf(StatusRed, StatusAmber, Color(0xFF4FC3F7), StatusGreen),
                    startX = left,
                    endX = left + arcSize
                ),
                startAngle = 160f,
                sweepAngle = 220f * animatedFraction,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcSize, arcSize),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            val textPaint = Paint().apply {
                color = android.graphics.Color.argb(210, 180, 205, 230)
                textSize = 25f
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            val labelR = arcSize / 2f + stroke * 1.18f
            val tickPositions = listOf(
                0f to "0",
                0.2f to "200M",
                0.4f to "400M",
                0.6f to "600M",
                0.8f to "800M",
                1.0f to "1G"
            )
            tickPositions.forEach { (frac, label) ->
                val rad = (160.0 + 220.0 * frac) * PI / 180.0
                val lx = cx + (cos(rad) * labelR).toFloat()
                val ly = cy + (sin(rad) * labelR).toFloat() + 8f
                drawContext.canvas.nativeCanvas.drawText(label, lx, ly, textPaint)
            }

            val pRad = (160.0 + 220.0 * animatedFraction) * PI / 180.0
            val pOut = arcSize / 2f + stroke * 0.48f
            val pIn = arcSize / 2f - stroke * 0.80f
            drawLine(
                color = Color.White,
                start = Offset(cx + (cos(pRad) * pIn).toFloat(), cy + (sin(pRad) * pIn).toFloat()),
                end = Offset(cx + (cos(pRad) * pOut).toFloat(), cy + (sin(pRad) * pOut).toFloat()),
                strokeWidth = 3.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 26.dp)
        ) {
            val displayVal = if (mbps >= 1000.0) String.format("%.2f", mbps / 1000.0) else String.format("%.1f", mbps)
            val unit = if (mbps >= 1000.0) "Gbps" else "Mbps"
            Text(
                text = displayVal,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF4FC3F7)
            )
            Text(
                text = "$unit • $phaseLabel",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
