package com.tracex.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontFamily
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
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CompactArcGauge(
    dbm: Int,
    modifier: Modifier = Modifier,
    size: Dp = 110.dp
) {
    val targetNorm = ((dbm.coerceIn(-110, -20) + 110) / 90f).coerceIn(0f, 1f)
    val norm by animateFloatAsState(
        targetValue = targetNorm,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "compact_arc_norm"
    )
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
    // Ultra-smooth damped analog needle physics (60fps spring interpolation)
    val smoothDbm by animateFloatAsState(
        targetValue = clamped.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = 75f
        ),
        label = "analog_needle_dbm"
    )
    val norm = ((smoothDbm + 100f) / 80f).coerceIn(0f, 1f)
    val angleDeg = 180f + (180f * norm)
    val angleRad = angleDeg * (PI / 180.0)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val primary = MaterialTheme.colorScheme.primary
    val labelTextColor = android.graphics.Color.argb(
        225,
        (MaterialTheme.colorScheme.onSurface.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurface.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurface.blue * 255).toInt()
    )

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(width = 284.dp, height = 160.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 5.5.dp.toPx()
                val pad = 16.dp.toPx()
                val diameter = size.width - pad * 2
                val topLeft = Offset(pad, pad)
                val arcSize = Size(diameter, diameter)
                val center = Offset(size.width / 2f, pad + diameter / 2f)
                val outerR = diameter / 2f

                // Outer color zones
                drawArc(
                    color = StatusRed.copy(alpha = 0.35f),
                    startAngle = 180f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = TraceXPrimaryDark.copy(alpha = 0.35f),
                    startAngle = 232f,
                    sweepAngle = 76f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                drawArc(
                    color = StatusGreen.copy(alpha = 0.35f),
                    startAngle = 308f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )

                // Live animated trailing glow arc synced to needle position
                drawArc(
                    brush = Brush.horizontalGradient(listOf(StatusRed, TraceXPrimaryDark, StatusGreen)),
                    startAngle = 180f,
                    sweepAngle = (180f * norm).coerceAtLeast(2f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke + 1.5.dp.toPx(), cap = StrokeCap.Round)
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
                    val innerR = outerR - (if (isMajor) 13.dp.toPx() else 6.5.dp.toPx())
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
                        val labelR = innerR - 11.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(
                            "$valDbm",
                            center.x + (labelR * cos(rad)).toFloat(),
                            center.y + (labelR * sin(rad)).toFloat() + 3.dp.toPx(),
                            textPaint
                        )
                    }
                }

                // Smooth glowing tapered needle cleanly clearing all numeric scale labels
                val needleR = outerR - 36.dp.toPx()
                val tip = Offset(
                    x = center.x + (needleR * cos(angleRad)).toFloat(),
                    y = center.y + (needleR * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = primary.copy(alpha = 0.32f),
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
                drawCircle(color = primary.copy(alpha = 0.25f), radius = 21.dp.toPx(), center = center)
                drawCircle(color = primary, radius = 13.dp.toPx(), center = center)
                drawCircle(color = Color(0xFF121C2C), radius = 9.5.dp.toPx(), center = center)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (dbm <= -120) "--" else "${smoothDbm.roundToInt()}",
                    fontSize = 20.sp,
                    fontFamily = FontFamily.Monospace,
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
    qualityFactor: Float = 1f,
    modifier: Modifier = Modifier
) {
    val safeQuality = qualityFactor.coerceIn(0.25f, 1f)
    val baseNorm = ((dbm.coerceIn(-100, -25) + 100) / 75f).coerceIn(0f, 1f)
    val targetNorm = (baseNorm * safeQuality).coerceIn(0.05f, 1f)
    val smoothNorm by animateFloatAsState(
        targetValue = targetNorm,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "signal_bar_norm"
    )
    val pulseTransition = rememberInfiniteTransition(label = "signal_bar_pulse_tx")
    val pulseBreath by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250),
            repeatMode = RepeatMode.Reverse
        ),
        label = "signal_bar_breath"
    )
    val dynamicLit = (smoothNorm * segments) + ((pulseBreath - 0.5f) * 1.4f * safeQuality)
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
            val fillFrac = (dynamicLit - i).coerceIn(0f, 1f)
            val isEdge = fillFrac in 0.05f..0.95f
            val waveAlpha = if (fillFrac > 0.02f) {
                (0.76f + 0.24f * kotlin.math.sin((pulseBreath * 3.14159f) - (i * 0.28f))).coerceIn(0.58f, 1f)
            } else 1f
            val blockColor = if (fillFrac <= 0.02f) {
                offColor
            } else {
                litColor.copy(alpha = (0.28f + 0.72f * fillFrac) * if (isEdge) (0.72f + 0.28f * pulseBreath) else waveAlpha)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(blockColor)
            )
        }
    }
}

@Composable
fun SegmentedRatingBlocks(
    score: Int,
    maxScore: Int = 14,
    modifier: Modifier = Modifier
) {
    SegmentedRatingBlocksFloat(scoreFloat = score.toFloat(), maxScore = maxScore, modifier = modifier)
}

@Composable
fun SegmentedRatingBlocksFloat(
    scoreFloat: Float,
    maxScore: Int = 14,
    modifier: Modifier = Modifier
) {
    val smoothScore by animateFloatAsState(
        targetValue = scoreFloat.coerceIn(0.5f, maxScore.toFloat()),
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessLow),
        label = "rating_blocks_smooth"
    )
    val targetLitColor = when {
        smoothScore >= (maxScore * 0.72f) -> MaterialTheme.colorScheme.primary
        smoothScore >= (maxScore * 0.42f) -> StatusAmber
        else -> StatusRed
    }
    val litColor by animateColorAsState(
        targetValue = targetLitColor,
        animationSpec = tween(durationMillis = 320),
        label = "rating_lit_color"
    )
    val offColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until maxScore) {
            val fillFrac = (smoothScore - i).coerceIn(0f, 1f)
            val blockColor = if (fillFrac <= 0.02f) {
                offColor
            } else {
                litColor.copy(alpha = 0.22f + 0.78f * fillFrac)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(blockColor)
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
    val smoothFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0.02f, 0.98f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "quality_bar_pointer"
    )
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
            val x = size.width * smoothFraction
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
