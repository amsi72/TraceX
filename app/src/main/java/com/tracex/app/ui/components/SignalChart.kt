package com.tracex.app.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.engine.WifiAccessPoint
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusOrange
import com.tracex.app.ui.theme.StatusPurple
import com.tracex.app.ui.theme.TraceXPrimaryDark
import kotlinx.coroutines.launch

/**
 * Shared palette used by both WifiTemporalChart and its screen legend so colors ALWAYS match.
 */
val WifiChartPalette = listOf(StatusGreen, TraceXPrimaryDark, StatusAmber, StatusOrange, StatusPurple)

internal fun buildSmoothBezierPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    for (i in 0 until points.size - 1) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val midX = (p0.x + p1.x) / 2f
        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }
    return path
}

@Composable
fun WifiTemporalChart(
    series: Map<String, List<Int>>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val textColor = android.graphics.Color.argb(
        205,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    // Smooth pulsing live edge dot
    val pulse = rememberInfiniteTransition(label = "temporal_pulse")
    val pulseRadius by pulse.animateFloat(
        initialValue = 3.5f,
        targetValue = 7.5f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_r"
    )
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.65f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_a"
    )

    // Animate latest reading for the primary series so live updates glide smoothly at 60fps
    val entries = series.entries.take(5).toList()
    val primaryLast = entries.firstOrNull()?.value?.lastOrNull()?.toFloat() ?: -90f
    val smoothPrimaryLast by animateFloatAsState(
        targetValue = primaryLast,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "primary_last_dbm"
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = 34.dp.toPx()
        val rightPad = 8.dp.toPx()
        val topPad = 12.dp.toPx()
        val bottomPad = 8.dp.toPx()
        val w = size.width - leftPad - rightPad
        val h = size.height - topPad - bottomPad
        val labelPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 10.sp.toPx()
            isAntiAlias = true
        }

        val dbmMarks = listOf(-20, -40, -60, -80, -100)
        dbmMarks.forEach { mark ->
            val norm = ((mark + 105f) / 90f).coerceIn(0f, 1f)
            val y = topPad + h - (norm * h)
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + w, y), strokeWidth = 1f)
            drawContext.canvas.nativeCanvas.drawText("$mark", 2.dp.toPx(), y + 4.dp.toPx(), labelPaint)
        }
        for (c in 0..5) {
            val x = leftPad + w * (c / 5f)
            drawLine(gridColor.copy(alpha = 0.22f), Offset(x, topPad), Offset(x, topPad + h), strokeWidth = 1f)
        }

        entries.forEachIndexed { idx, (_, values) ->
            if (values.size < 2) return@forEachIndexed
            val color = WifiChartPalette[idx % WifiChartPalette.size]
            val pts = values.mapIndexed { i, dbm ->
                val eff = if (idx == 0 && i == values.lastIndex) smoothPrimaryLast else dbm.toFloat()
                val x = leftPad + w * (i.toFloat() / (values.size - 1).coerceAtLeast(1))
                val norm = ((eff.coerceIn(-105f, -15f) + 105f) / 90f).coerceIn(0f, 1f)
                val y = topPad + h - (norm * h)
                Offset(x, y)
            }
            val smoothPath = buildSmoothBezierPath(pts)
            val fillPath = Path().apply {
                addPath(smoothPath)
                lineTo(pts.last().x, topPad + h)
                lineTo(pts.first().x, topPad + h)
                close()
            }
            drawPath(
                fillPath,
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = if (idx == 0) 0.30f else 0.12f), Color.Transparent),
                    startY = topPad,
                    endY = topPad + h
                )
            )
            drawPath(
                smoothPath,
                color = color,
                style = Stroke(width = if (idx == 0) 3.6f else 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            val tip = pts.last()
            drawCircle(color = color.copy(alpha = pulseAlpha), radius = pulseRadius.dp.toPx(), center = tip)
            drawCircle(color = color, radius = 3.2.dp.toPx(), center = tip)
        }
    }
}

@Composable
fun ChannelRadarChart(
    aps: List<WifiAccessPoint>,
    band: String,
    liveRssi: Int = -127,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val minCh = when (band) {
        "2.4 GHz" -> 1f
        "6 GHz" -> 1f
        else -> 36f
    }
    val maxCh = when (band) {
        "2.4 GHz" -> 14f
        "6 GHz" -> 61f
        else -> 165f
    }
    val axisTicks = when (band) {
        "2.4 GHz" -> listOf(1, 3, 6, 9, 11, 13)
        "6 GHz" -> listOf(1, 13, 25, 37, 49, 61)
        else -> listOf(36, 48, 64, 100, 128, 149, 165)
    }
    val labelTextColor = android.graphics.Color.argb(
        215,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    val bandAps = remember(aps, band) { aps.filter { it.band == band }.take(10) }

    // Smooth per-AP Animatable RSSI values so radar lobes glide fluidly whenever liveRssi or scan results update
    val animMap = remember { mutableStateMapOf<String, Animatable<Float, *>>() }
    LaunchedEffect(bandAps, liveRssi) {
        bandAps.forEach { ap ->
            val targetRssi = if (ap.isConnected && liveRssi in -115..-15) liveRssi.toFloat() else ap.rssi.toFloat()
            val anim = animMap.getOrPut(ap.bssid) { Animatable(-100f) }
            launch {
                anim.animateTo(
                    targetValue = targetRssi,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow)
                )
            }
        }
    }

    // Subtle live RF sweep pulse for active radar feel
    val sweepTransition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepXFrac by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "sweep_x"
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = 32.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val topPad = 16.dp.toPx()
        val w = size.width - leftPad - 6.dp.toPx()
        val h = size.height - bottomPad - topPad

        val axisPaint = android.graphics.Paint().apply {
            color = labelTextColor
            textSize = 10.sp.toPx()
            isAntiAlias = true
        }
        val peakPaint = android.graphics.Paint().apply {
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
        }

        // Y-axis dBm marks
        listOf(-40, -50, -60, -70, -80, -90).forEach { dbmMark ->
            val norm = ((dbmMark + 100) / 75f).coerceIn(0f, 1f)
            val y = topPad + h - (norm * h)
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + w, y), strokeWidth = 1f)
            drawContext.canvas.nativeCanvas.drawText("$dbmMark", 2.dp.toPx(), y + 3.dp.toPx(), axisPaint)
        }
        drawLine(gridColor, Offset(leftPad, topPad + h), Offset(leftPad + w, topPad + h), strokeWidth = 1.5f)

        // Subtle live spectrum scan beam
        val beamX = leftPad + (sweepXFrac * w)
        drawLine(
            brush = Brush.verticalGradient(listOf(TraceXPrimaryDark.copy(alpha = 0.0f), TraceXPrimaryDark.copy(alpha = 0.24f), TraceXPrimaryDark.copy(alpha = 0.0f))),
            start = Offset(beamX, topPad),
            end = Offset(beamX, topPad + h),
            strokeWidth = 2.dp.toPx()
        )

        // X-axis channel ticks
        axisTicks.forEach { ch ->
            val x = leftPad + (((ch - minCh) / (maxCh - minCh)).coerceIn(0.03f, 0.97f) * w)
            drawLine(gridColor, Offset(x, topPad + h), Offset(x, topPad + h + 4.dp.toPx()), strokeWidth = 1.5f)
            drawContext.canvas.nativeCanvas.drawText("$ch", x - 6.dp.toPx(), size.height - 3.dp.toPx(), axisPaint)
        }

        bandAps.forEachIndexed { idx, ap ->
            val color = if (ap.isConnected) StatusGreen else WifiChartPalette[(idx + 1) % WifiChartPalette.size]
            val chNum = ap.centerChannel.takeIf { it > 0 } ?: ap.channel
            val centerX = leftPad + (((chNum - minCh) / (maxCh - minCh)).coerceIn(0.05f, 0.95f) * w)
            val halfSpan = w * when (ap.widthMhz) {
                320 -> 0.24f
                160 -> 0.17f
                80 -> 0.12f
                40 -> 0.08f
                else -> 0.055f
            }
            val smoothRssi = animMap[ap.bssid]?.value ?: ap.rssi.toFloat()
            val normH = ((smoothRssi.coerceIn(-100f, -25f) + 100f) / 75f).coerceIn(0.08f, 0.95f)
            val peakY = topPad + h - (normH * h)
            val baseY = topPad + h
            val leftX = (centerX - halfSpan).coerceAtLeast(leftPad)
            val rightX = (centerX + halfSpan).coerceAtMost(leftPad + w)

            // Smooth symmetric Gaussian-like cubic bell curve
            val path = Path().apply {
                moveTo(leftX, baseY)
                cubicTo(
                    leftX + (centerX - leftX) * 0.45f, baseY,
                    leftX + (centerX - leftX) * 0.55f, peakY,
                    centerX, peakY
                )
                cubicTo(
                    centerX + (rightX - centerX) * 0.45f, peakY,
                    centerX + (rightX - centerX) * 0.55f, baseY,
                    rightX, baseY
                )
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = if (ap.isConnected) 0.44f else 0.22f), Color.Transparent),
                    startY = peakY,
                    endY = baseY
                )
            )
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = if (ap.isConnected) 3.8f else 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            if (ap.isConnected) {
                drawCircle(color = color.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = Offset(centerX, peakY))
                drawCircle(color = color, radius = 3.dp.toPx(), center = Offset(centerX, peakY))
            }

            peakPaint.color = android.graphics.Color.argb(
                240,
                (color.red * 255).toInt(),
                (color.green * 255).toInt(),
                (color.blue * 255).toInt()
            )
            val displayRssi = smoothRssi.toInt()
            val distStr = "~%.0fm".format(ap.distanceMeters)
            val label = "${ap.ssid.take(11)}, $displayRssi ($distStr)"
            drawContext.canvas.nativeCanvas.drawText(
                label,
                centerX.coerceIn(leftPad + 42.dp.toPx(), leftPad + w - 42.dp.toPx()),
                (peakY - 6.dp.toPx()).coerceAtLeast(11.dp.toPx()),
                peakPaint
            )
        }
    }
}

@Composable
fun HourlyBarChart(
    hourValues: Map<Int, Double>,
    barColor: Color,
    unitLabel: String = "Mbps",
    modifier: Modifier = Modifier,
    height: Dp = 160.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val textColor = android.graphics.Color.argb(
        200,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )
    val growAnim = remember { Animatable(0f) }
    LaunchedEffect(hourValues, barColor) {
        growAnim.snapTo(0.15f)
        growAnim.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
    }

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = 42.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val topPad = 10.dp.toPx()
        val w = size.width - leftPad - 6.dp.toPx()
        val h = size.height - bottomPad - topPad
        val maxVal = (hourValues.values.maxOrNull() ?: 60.0).coerceAtLeast(10.0) * 1.15

        val labelPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 9.5.sp.toPx()
            isAntiAlias = true
        }

        for (i in 0..4) {
            val y = topPad + h * (i / 4f)
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + w, y), strokeWidth = 1f)
            val v = (maxVal * (1.0 - i / 4.0)).toInt()
            drawContext.canvas.nativeCanvas.drawText("$v", 4.dp.toPx(), y + 3.dp.toPx(), labelPaint)
        }
        drawLine(gridColor, Offset(leftPad, topPad + h), Offset(leftPad + w, topPad + h), strokeWidth = 1.5f)

        val slotW = w / 24f
        val scale = growAnim.value
        for (hr in 0..23) {
            val v = hourValues[hr] ?: 0.0
            if (v > 0.0) {
                val barH = ((v / maxVal).toFloat().coerceIn(0.03f, 1f)) * h * scale
                val x = leftPad + hr * slotW + slotW * 0.2f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(barColor, barColor.copy(alpha = 0.55f))),
                    topLeft = Offset(x, topPad + h - barH),
                    size = Size(slotW * 0.6f, barH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
            if (hr % 3 == 0) {
                val x = leftPad + hr * slotW
                drawContext.canvas.nativeCanvas.drawText("%02d".format(hr), x, size.height - 3.dp.toPx(), labelPaint)
            }
        }
    }
}

@Composable
fun SparklineChart(
    points: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "spark_pulse")
    val dotScale by pulse.animateFloat(
        initialValue = 2.6f,
        targetValue = 4.6f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "spark_dot"
    )

    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val offsets = points.mapIndexed { idx, v ->
            val x = w * (idx.toFloat() / (points.size - 1))
            val y = h - (v.coerceIn(0.06f, 0.94f) * h)
            Offset(x, y)
        }
        val smoothPath = buildSmoothBezierPath(offsets)
        val fillPath = Path().apply {
            addPath(smoothPath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(fillPath, brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.24f), Color.Transparent)))
        drawPath(smoothPath, color = lineColor, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val tip = offsets.last()
        drawCircle(color = lineColor.copy(alpha = 0.30f), radius = dotScale.dp.toPx(), center = tip)
        drawCircle(color = lineColor, radius = 2.6.dp.toPx(), center = tip)
    }
}

@Composable
fun DualSparklineChart(
    primaryPoints: List<Float>,
    secondaryPoints: List<Float>,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        fun drawLineSeries(pts: List<Float>, col: Color) {
            if (pts.size < 2) return
            val offsets = pts.mapIndexed { idx, v ->
                val x = w * (idx.toFloat() / (pts.size - 1))
                val y = h - (v.coerceIn(0.06f, 0.94f) * h)
                Offset(x, y)
            }
            val path = buildSmoothBezierPath(offsets)
            val fill = Path().apply {
                addPath(path)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(fill, brush = Brush.verticalGradient(listOf(col.copy(alpha = 0.22f), Color.Transparent)))
            drawPath(path, color = col, style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(color = col, radius = 3.dp.toPx(), center = offsets.last())
        }
        drawLineSeries(primaryPoints, primaryColor)
        drawLineSeries(secondaryPoints, secondaryColor)
    }
}
