package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.TraceXPrimaryDark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CompactArcGauge(
    dbm: Int,
    modifier: Modifier = Modifier,
    size: Dp = 110.dp
) {
    val norm = ((dbm.coerceIn(-110, -20) + 110) / 90f).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val sweepBrush = Brush.horizontalGradient(
        listOf(primary, StatusGreen, StatusAmber)
    )

    Box(modifier = modifier.size(width = size, height = size * 0.65f), contentAlignment = Alignment.BottomCenter) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val arcSize = Size(this.size.width - stroke, (this.size.width - stroke))
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = sweepBrush,
                startAngle = 180f,
                sweepAngle = 180f * norm,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (dbm <= -120) "--" else "$dbm",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "dBm",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SignalNeedleGauge(
    dbm: Int,
    subtitle: String,
    rightTitle: String = "channel",
    modifier: Modifier = Modifier
) {
    val clamped = dbm.coerceIn(-100, -20)
    val norm = (clamped + 100) / 80f
    val angleDeg = 180f + (180f * norm)
    val angleRad = angleDeg * (PI / 180.0)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val primary = MaterialTheme.colorScheme.primary
    val labelTextColor = android.graphics.Color.argb(
        220,
        (MaterialTheme.colorScheme.onSurface.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurface.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurface.blue * 255).toInt()
    )

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(width = 270.dp, height = 152.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 5.dp.toPx()
                val pad = 16.dp.toPx()
                val diameter = size.width - pad * 2
                val topLeft = Offset(pad, pad)
                val arcSize = Size(diameter, diameter)
                val center = Offset(size.width / 2f, pad + diameter / 2f)
                val outerR = diameter / 2f

                drawArc(
                    color = StatusRed,
                    startAngle = 180f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = TraceXPrimaryDark,
                    startAngle = 232f,
                    sweepAngle = 76f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                drawArc(
                    color = StatusGreen,
                    startAngle = 308f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )

                val textPaint = android.graphics.Paint().apply {
                    color = labelTextColor
                    textSize = 10.sp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }

                // Calibrated ticks from -100 to -20
                for (step in 0..40) {
                    val deg = 180.0 + (180.0 * step / 40.0)
                    val rad = deg * (PI / 180.0)
                    val isMajor = step % 5 == 0
                    val innerR = outerR - (if (isMajor) 14.dp.toPx() else 7.dp.toPx())
                    val startPt = Offset(
                        center.x + ((outerR - 3.dp.toPx()) * cos(rad)).toFloat(),
                        center.y + ((outerR - 3.dp.toPx()) * sin(rad)).toFloat()
                    )
                    val endPt = Offset(
                        center.x + (innerR * cos(rad)).toFloat(),
                        center.y + (innerR * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = if (isMajor) primary else tickColor,
                        start = startPt,
                        end = endPt,
                        strokeWidth = if (isMajor) 2.2f else 1.2f
                    )
                    if (isMajor) {
                        val valDbm = -100 + (step * 2)
                        val labelR = innerR - 12.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(
                            "$valDbm",
                            center.x + (labelR * cos(rad)).toFloat(),
                            center.y + (labelR * sin(rad)).toFloat() + 3.dp.toPx(),
                            textPaint
                        )
                    }
                }

                // Glowing needle
                val needleR = outerR - 12.dp.toPx()
                val tip = Offset(
                    x = center.x + (needleR * cos(angleRad)).toFloat(),
                    y = center.y + (needleR * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = primary.copy(alpha = 0.35f),
                    start = center,
                    end = tip,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = primary,
                    start = center,
                    end = tip,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = primary.copy(alpha = 0.25f), radius = 22.dp.toPx(), center = center)
                drawCircle(color = primary, radius = 14.dp.toPx(), center = center)
                drawCircle(color = Color(0xFF151C28), radius = 11.dp.toPx(), center = center)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (dbm <= -120) "--" else "$clamped",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
                HorizontalDivider(color = primary.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                Text("dBm", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(24.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = subtitle,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    maxLines = 1
                )
                HorizontalDivider(color = primary.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                Text(rightTitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SegmentedSignalBar(
    dbm: Int,
    segments: Int = 22,
    modifier: Modifier = Modifier
) {
    val norm = ((dbm.coerceIn(-100, -25) + 100) / 75f).coerceIn(0f, 1f)
    val lit = (norm * segments).toInt().coerceIn(0, segments)
    val litColor = when {
        dbm >= -60 -> MaterialTheme.colorScheme.primary
        dbm >= -75 -> StatusAmber
        else -> StatusRed
    }
    val offColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until segments) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (i < lit) litColor else offColor)
            )
        }
    }
}

@Composable
fun SegmentedRatingBlocks(
    score: Int,
    maxScore: Int = 12,
    modifier: Modifier = Modifier
) {
    val litColor = when {
        score >= 9 -> MaterialTheme.colorScheme.primary
        score >= 5 -> StatusAmber
        else -> StatusRed
    }
    val offColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 1..maxScore) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= score) litColor else offColor)
            )
        }
    }
}

@Composable
fun QualityGradientBar(
    fraction: Float,
    weakLabel: String,
    goodLabel: String,
    greatLabel: String,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0.02f, 0.98f)
    val pointerColor = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(weakLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(goodLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(greatLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Brush.horizontalGradient(listOf(StatusRed, StatusAmber, TraceXPrimaryDark, StatusGreen)))
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
            val x = size.width * clamped
            val tri = Path().apply {
                moveTo(x, 1.dp.toPx())
                lineTo(x - 6.dp.toPx(), 11.dp.toPx())
                lineTo(x + 6.dp.toPx(), 11.dp.toPx())
                close()
            }
            drawPath(tri, color = pointerColor)
        }
    }
}
