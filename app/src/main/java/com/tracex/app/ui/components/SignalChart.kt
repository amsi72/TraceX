package com.tracex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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

@Composable
fun WifiTemporalChart(
    series: Map<String, List<Int>>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val palette = listOf(StatusGreen, TraceXPrimaryDark, StatusAmber, StatusOrange, StatusPurple)
    val textColor = android.graphics.Color.argb(
        200,
        (MaterialTheme.colorScheme.onSurfaceVariant.red * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.green * 255).toInt(),
        (MaterialTheme.colorScheme.onSurfaceVariant.blue * 255).toInt()
    )

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = 32.dp.toPx()
        val w = size.width - leftPad
        val h = size.height - 6.dp.toPx()
        val labelPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 10.sp.toPx()
            isAntiAlias = true
        }

        val dbmMarks = listOf(-30, -50, -70, -90)
        dbmMarks.forEach { mark ->
            val norm = ((mark + 100) / 80f).coerceIn(0f, 1f)
            val y = h - (norm * h)
            drawLine(gridColor, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1f)
            drawContext.canvas.nativeCanvas.drawText("$mark", 2.dp.toPx(), y + 4.dp.toPx(), labelPaint)
        }
        // Vertical grid lines
        for (c in 0..4) {
            val x = leftPad + w * (c / 4f)
            drawLine(gridColor.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        }

        val entries = series.entries.take(5).toList()
        entries.forEachIndexed { idx, (_, values) ->
            if (values.size < 2) return@forEachIndexed
            val color = palette[idx % palette.size]
            val path = Path()
            val fillPath = Path()
            values.forEachIndexed { i, dbm ->
                val x = leftPad + w * (i.toFloat() / (values.size - 1).coerceAtLeast(1))
                val norm = ((dbm.coerceIn(-100, -20) + 100) / 80f).coerceIn(0f, 1f)
                val y = h - (norm * h)
                if (i == 0) {
                    path.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            if (entries.size == 1) {
                fillPath.lineTo(leftPad + w, h)
                fillPath.close()
                drawPath(
                    fillPath,
                    brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent))
                )
            }
            drawPath(path, color = color, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun ChannelRadarChart(
    aps: List<WifiAccessPoint>,
    band: String,
    modifier: Modifier = Modifier,
    height: Dp = 230.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val palette = listOf(StatusGreen, TraceXPrimaryDark, StatusAmber, StatusOrange, StatusPurple)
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

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val leftPad = 32.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val topPad = 14.dp.toPx()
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

        // X-axis channel ticks
        axisTicks.forEach { ch ->
            val x = leftPad + (((ch - minCh) / (maxCh - minCh)).coerceIn(0.03f, 0.97f) * w)
            drawLine(gridColor, Offset(x, topPad + h), Offset(x, topPad + h + 4.dp.toPx()), strokeWidth = 1.5f)
            drawContext.canvas.nativeCanvas.drawText("$ch", x - 6.dp.toPx(), size.height - 3.dp.toPx(), axisPaint)
        }

        aps.filter { it.band == band }.take(10).forEachIndexed { idx, ap ->
            val color = if (ap.isConnected) StatusGreen else palette[(idx + 1) % palette.size]
            val chNum = ap.centerChannel.takeIf { it > 0 } ?: ap.channel
            val centerX = leftPad + (((chNum - minCh) / (maxCh - minCh)).coerceIn(0.05f, 0.95f) * w)
            val halfSpan = w * when (ap.widthMhz) {
                320 -> 0.24f
                160 -> 0.17f
                80 -> 0.12f
                40 -> 0.08f
                else -> 0.055f
            }
            val normH = ((ap.rssi.coerceIn(-100, -25) + 100) / 75f).coerceIn(0.1f, 0.95f)
            val peakY = topPad + h - (normH * h)
            val baseY = topPad + h

            val path = Path().apply {
                moveTo((centerX - halfSpan).coerceAtLeast(leftPad), baseY)
                quadraticTo(centerX, peakY - (baseY - peakY) * 0.45f, (centerX + halfSpan).coerceAtMost(leftPad + w), baseY)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(color.copy(alpha = if (ap.isConnected) 0.45f else 0.22f), Color.Transparent))
            )
            drawPath(path = path, color = color, style = Stroke(width = if (ap.isConnected) 4f else 2.2f))

            peakPaint.color = android.graphics.Color.argb(
                240,
                (color.red * 255).toInt(),
                (color.green * 255).toInt(),
                (color.blue * 255).toInt()
            )
            val distStr = "~%.0fm".format(ap.distanceMeters)
            val label = "${ap.ssid.take(11)}, ${ap.rssi} ($distStr)"
            drawContext.canvas.nativeCanvas.drawText(
                label,
                centerX.coerceIn(leftPad + 42.dp.toPx(), leftPad + w - 42.dp.toPx()),
                (peakY - 4.dp.toPx()).coerceAtLeast(11.dp.toPx()),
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
        for (hr in 0..23) {
            val v = hourValues[hr] ?: 0.0
            if (v > 0.0) {
                val barH = ((v / maxVal).toFloat().coerceIn(0.03f, 1f)) * h
                val x = leftPad + hr * slotW + slotW * 0.2f
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, topPad + h - barH),
                    size = androidx.compose.ui.geometry.Size(slotW * 0.6f, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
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
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val path = Path()
        var lastPt = Offset.Zero
        points.forEachIndexed { idx, v ->
            val x = w * (idx.toFloat() / (points.size - 1))
            val y = h - (v.coerceIn(0.05f, 0.95f) * h)
            lastPt = Offset(x, y)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = lineColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
        drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = lastPt)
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
            val path = Path()
            val fill = Path()
            var last = Offset.Zero
            pts.forEachIndexed { idx, v ->
                val x = w * (idx.toFloat() / (pts.size - 1))
                val y = h - (v.coerceIn(0.06f, 0.94f) * h)
                last = Offset(x, y)
                if (idx == 0) {
                    path.moveTo(x, y)
                    fill.moveTo(x, h)
                    fill.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(w, h)
            fill.close()
            drawPath(fill, brush = Brush.verticalGradient(listOf(col.copy(alpha = 0.22f), Color.Transparent)))
            drawPath(path, color = col, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
            drawCircle(color = col, radius = 3.dp.toPx(), center = last)
        }
        drawLineSeries(primaryPoints, primaryColor)
        drawLineSeries(secondaryPoints, secondaryColor)
    }
}
