package com.tracex.app.ui.tools

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.VideoTestRecord
import com.tracex.app.engine.VideoTierResult
import com.tracex.app.engine.VideoTierStatus
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private val CoralBuffer = Color(0xFFFF6B6B)

@Composable
internal fun VideoDateNavigator(
    selectedDayMillis: Long,
    onSelectDay: (Long) -> Unit
) {
    val context = LocalContext.current
    val todayStart = remember { startOfDay(System.currentTimeMillis()) }
    val selectedStart = startOfDay(selectedDayMillis)
    val isToday = selectedStart >= todayStart
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = {
            val cal = Calendar.getInstance().apply {
                timeInMillis = selectedStart
                add(Calendar.DAY_OF_YEAR, -1)
            }
            onSelectDay(cal.timeInMillis)
        }) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    val cal = Calendar.getInstance().apply { timeInMillis = selectedStart }
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            val picked = Calendar.getInstance().apply {
                                set(year, month, day, 12, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            if (startOfDay(picked) <= todayStart) {
                                onSelectDay(picked)
                            }
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).apply {
                        datePicker.maxDate = System.currentTimeMillis()
                    }.show()
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = dateFmt.format(Date(selectedStart)),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = stringResource(R.string.vt2_pick_date),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }

        IconButton(
            enabled = !isToday,
            onClick = {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = selectedStart
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                if (startOfDay(cal.timeInMillis) <= todayStart) {
                    onSelectDay(cal.timeInMillis)
                }
            }
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = if (isToday) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun VideoTierTable(
    tiers: List<VideoTierResult>,
    compact: Boolean = false
) {
    val headerColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                stringResource(R.string.vt2_col_res),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                stringResource(R.string.vt2_col_play),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1.05f)
            )
            Text(
                stringResource(R.string.vt2_col_buffer),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1.0f)
            )
            Text(
                stringResource(R.string.vt2_col_mbps),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.88f)
            )
            Text(
                stringResource(R.string.vt2_col_status),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.82f)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        tiers.forEach { t ->
            val tint = when (t.status) {
                VideoTierStatus.SMOOTH -> StatusGreen
                VideoTierStatus.STALL -> StatusAmber
                VideoTierStatus.FAIL -> StatusRed
                VideoTierStatus.TESTING -> MaterialTheme.colorScheme.primary
                VideoTierStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            }
            val rowBg = if (t.status == VideoTierStatus.TESTING) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            } else {
                Color.Transparent
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(rowBg)
                    .padding(vertical = if (compact) 3.dp else 5.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = t.label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                    color = if (t.status == VideoTierStatus.PENDING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.95f)
                )
                Text(
                    text = if (t.playTimeMs > 0L) "${t.playTimeMs}ms" else "—",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.05f)
                )
                Text(
                    text = if (t.status == VideoTierStatus.PENDING || t.status == VideoTierStatus.TESTING) "—" else "${t.bufferTimeMs}ms",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    color = if (t.bufferTimeMs > 0L && t.status != VideoTierStatus.PENDING) CoralBuffer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.0f)
                )
                Text(
                    text = if (t.achievedMbps > 0.0) "%.1f".format(t.achievedMbps) else "—",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    color = tint,
                    modifier = Modifier.weight(0.88f)
                )
                Box(modifier = Modifier.weight(0.82f), contentAlignment = Alignment.Center) {
                    when (t.status) {
                        VideoTierStatus.SMOOTH -> Icon(Icons.Default.CheckCircle, null, tint = StatusGreen, modifier = Modifier.size(16.dp))
                        VideoTierStatus.STALL -> Icon(Icons.Default.Warning, null, tint = StatusAmber, modifier = Modifier.size(16.dp))
                        VideoTierStatus.FAIL -> Icon(Icons.Default.Cancel, null, tint = StatusRed, modifier = Modifier.size(16.dp))
                        VideoTierStatus.TESTING -> Box(
                            Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        )
                        VideoTierStatus.PENDING -> Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoHistoryTab(
    records: List<VideoTestRecord>,
    selectedDayMillis: Long,
    onSelectDay: (Long) -> Unit,
    onRerun: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dayRecords = remember(records, selectedDayMillis) {
        val targetDay = startOfDay(selectedDayMillis)
        records.filter { startOfDay(it.timestamp) == targetDay }
    }
    var expandedId by remember { mutableStateOf<Long?>(null) }
    val dateShortFmt = remember { SimpleDateFormat("dd/MM/yy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            VideoDateNavigator(selectedDayMillis = selectedDayMillis, onSelectDay = onSelectDay)
        }
        if (dayRecords.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.vt2_empty_history),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(dayRecords, key = { it.id }) { rec ->
                val expanded = expandedId == rec.id
                val total = (rec.totalPlayMs + rec.totalBufferMs).coerceAtLeast(1L)
                val playShare by animateFloatAsState(
                    targetValue = (rec.totalPlayMs.toFloat() / total.toFloat()).coerceIn(0.05f, 1f),
                    animationSpec = tween(420),
                    label = "playShare"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .clickable { expandedId = if (expanded) null else rec.id }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.width(62.dp)) {
                            Text(dateShortFmt.format(Date(rec.timestamp)), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(timeFmt.format(Date(rec.timestamp)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                        }
                        Icon(
                            imageVector = if (rec.networkType == "WIFI") Icons.Default.Wifi else Icons.Default.CellTower,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, null, tint = CoralBuffer, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${rec.totalPlayMs} ms",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${rec.totalBufferMs} ms",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                color = CoralBuffer
                            )
                            IconButton(onClick = onRerun, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.vt2_rerun),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Horizontal two-color bar: gray = play share, coral/red = buffer share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CoralBuffer)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(playShare)
                                .height(6.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "${stringResource(R.string.vt2_summary_best)}: ${rec.bestResolution}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen
                                )
                                Text(
                                    text = "%.1f Mbps".format(rec.avgThroughputMbps),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "${if (rec.networkType == "WIFI") stringResource(R.string.vt2_network_wifi) else if (rec.networkType == "MOBILE") stringResource(R.string.vt2_network_mobile) else stringResource(R.string.vt2_network_other)} • ${rec.networkName.ifBlank { "—" }}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (rec.tiers.isNotEmpty()) {
                                VideoTierTable(tiers = rec.tiers, compact = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoStatsTab(
    records: List<VideoTestRecord>,
    selectedDayMillis: Long,
    onSelectDay: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    // 0 = BufferingTime, 1 = PlayTime
    var metricIndex by remember { mutableIntStateOf(0) }
    var listExpanded by remember { mutableStateOf(true) }
    val dayRecords = remember(records, selectedDayMillis) {
        val targetDay = startOfDay(selectedDayMillis)
        records.filter { startOfDay(it.timestamp) == targetDay }
    }
    val metricColor = if (metricIndex == 0) CoralBuffer else MaterialTheme.colorScheme.primary
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val hourlyAverages = remember(dayRecords, metricIndex) {
        val buckets = Array(24) { mutableListOf<Long>() }
        dayRecords.forEach { rec ->
            val cal = Calendar.getInstance().apply { timeInMillis = rec.timestamp }
            val h = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            buckets[h].add(if (metricIndex == 0) rec.totalBufferMs else rec.totalPlayMs)
        }
        buckets.map { list -> if (list.isEmpty()) 0f else list.average().toFloat() }
    }
    val avgValue = remember(dayRecords, metricIndex) {
        if (dayRecords.isEmpty()) 0.0
        else dayRecords.map { if (metricIndex == 0) it.totalBufferMs else it.totalPlayMs }.average()
    }

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            VideoDateNavigator(selectedDayMillis = selectedDayMillis, onSelectDay = onSelectDay)
        }

        item {
            // Pill selector matching model screenshot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    stringResource(R.string.vt2_metric_buffer),
                    stringResource(R.string.vt2_metric_play)
                ).forEachIndexed { idx, label ->
                    val sel = metricIndex == idx
                    val borderClr = if (sel) (if (idx == 0) CoralBuffer else MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.outline
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) borderClr.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                            .border(1.5.dp, borderClr, RoundedCornerShape(14.dp))
                            .clickable { metricIndex = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (dayRecords.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.vt2_empty_stats),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            item {
                HourlyBarChart(
                    values = hourlyAverages,
                    barColor = metricColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(start = 10.dp, end = 12.dp, top = 16.dp, bottom = 10.dp)
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { listExpanded = !listExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                if (listExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(if (metricIndex == 0) R.string.vt2_metric_buffer_label else R.string.vt2_metric_play_label),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(metricColor))
                            Text(
                                text = "%.1f ms".format(avgValue),
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp
                            )
                        }
                    }

                    AnimatedVisibility(visible = listExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            dayRecords.forEach { rec ->
                                val v = if (metricIndex == 0) rec.totalBufferMs else rec.totalPlayMs
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(timeFmt.format(Date(rec.timestamp)), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                        Icon(
                                            imageVector = if (rec.networkType == "WIFI") Icons.Default.Wifi else Icons.Default.CellTower,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = rec.bestResolution,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Text(
                                        text = "$v ms",
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyBarChart(
    values: List<Float>,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val labelColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.onSurface

    val maxRaw = values.maxOrNull()?.coerceAtLeast(100f) ?: 100f
    val step = ceil(maxRaw / 6f / 100f).coerceAtLeast(1f) * 100f
    val yMax = step * 6f

    Canvas(modifier = modifier) {
        val leftPad = 48.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val topPad = 14.dp.toPx()
        val chartW = (size.width - leftPad).coerceAtLeast(1f)
        val chartH = (size.height - bottomPad - topPad).coerceAtLeast(1f)

        val textPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelColor
            textSize = 10.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.RIGHT
        }
        val xTextPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelColor
            textSize = 10.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }

        drawContext.canvas.nativeCanvas.drawText("ms", leftPad - 10.dp.toPx(), topPad - 4.dp.toPx(), textPaint)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..6) {
            val valY = step * i
            val y = topPad + chartH * (1f - i / 6f)
            if (i > 0) {
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }
            drawContext.canvas.nativeCanvas.drawText(
                valY.toInt().toString(),
                leftPad - 8.dp.toPx(),
                y + 3.5.dp.toPx(),
                textPaint
            )
        }

        drawLine(
            color = axisColor,
            start = Offset(leftPad, topPad + chartH),
            end = Offset(size.width, topPad + chartH),
            strokeWidth = 1.5.dp.toPx()
        )

        val slotW = chartW / 24f
        val barW = (slotW * 0.56f).coerceAtLeast(3.dp.toPx())
        for (h in 0 until 24) {
            val v = values.getOrElse(h) { 0f }
            if (v > 0f) {
                val frac = (v / yMax).coerceIn(0.02f, 1f)
                val bh = chartH * frac
                val bx = leftPad + h * slotW + (slotW - barW) / 2f
                val by = topPad + chartH - bh
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(bx, by),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
            if (h % 3 == 0) {
                val tx = leftPad + h * slotW + slotW / 2f
                drawContext.canvas.nativeCanvas.drawText(
                    "%02d".format(h),
                    tx,
                    size.height - 4.dp.toPx(),
                    xTextPaint
                )
            }
        }
    }
}

private fun startOfDay(ts: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}
