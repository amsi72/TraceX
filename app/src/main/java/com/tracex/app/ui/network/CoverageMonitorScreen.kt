package com.tracex.app.ui.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.engine.WifiAnalyzerEngine
import com.tracex.app.ui.components.SegmentedSignalBar
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.WifiTemporalChart
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.TraceXPrimaryDark
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class IndoorSpotMark(
    val id: Long,
    val roomLabel: String,
    val wifiDbm: Int,
    val cellDbm: Int?,
    val ssid: String,
    val channel: Int,
    val timeLabel: String,
    val normX: Float, // 0f..1f on floorplan
    val normY: Float, // 0f..1f on floorplan
    val lat: Double? = null,
    val lon: Double? = null
)

private data class FloorDevicePin(
    val id: Long,
    val label: String,
    val shortCode: String,
    val normX: Float,
    val normY: Float
)

private data class WalkTrailSample(
    val normX: Float,
    val normY: Float,
    val wifiDbm: Int
)

private data class FloorWallSegment(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float
)

private enum class FloorToolMode {
    MARK_ROOM,
    PLACE_DEVICE,
    DRAW_WALL
}

@SuppressLint("MissingPermission")
@Composable
fun CoverageMonitorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val wifiEngine = remember { WifiAnalyzerEngine(context) }
    val netEngine = remember { NetworkInfoEngine(context) }

    var recording by remember { mutableStateOf(true) }
    var walkTracking by remember { mutableStateOf(false) }
    var toolMode by remember { mutableStateOf(FloorToolMode.MARK_ROOM) }
    var selectedDevicePreset by remember { mutableStateOf("Roteador" to "AP") }

    var roomName by remember { mutableStateOf("") }
    var liveWifiDbm by remember { mutableIntStateOf(-100) }
    var liveCellDbm by remember { mutableStateOf<Int?>(null) }
    var liveSsid by remember { mutableStateOf("--") }
    var liveChannel by remember { mutableIntStateOf(0) }

    // Live GPS + Compass + Step PDR positioning state
    var cursorX by remember { mutableFloatStateOf(0.5f) }
    var cursorY by remember { mutableFloatStateOf(0.5f) }
    var headingDeg by remember { mutableFloatStateOf(0f) }
    var stepCount by remember { mutableIntStateOf(0) }
    var gpsFixAccuracy by remember { mutableStateOf<Float?>(null) }
    var gpsOriginLat by remember { mutableStateOf<Double?>(null) }
    var gpsOriginLon by remember { mutableStateOf<Double?>(null) }
    var lastLat by remember { mutableStateOf<Double?>(null) }
    var lastLon by remember { mutableStateOf<Double?>(null) }

    val wifiTimeline = remember { mutableStateListOf<Int>() }
    val cellTimeline = remember { mutableStateListOf<Int>() }
    val marks = remember { mutableStateListOf<IndoorSpotMark>() }
    val devices = remember { mutableStateListOf<FloorDevicePin>() }
    val trail = remember { mutableStateListOf<WalkTrailSample>() }
    val walls = remember { mutableStateListOf<FloorWallSegment>() }
    var activeWallStart by remember { mutableStateOf<Offset?>(null) }
    var activeWallEnd by remember { mutableStateOf<Offset?>(null) }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun addSpotAt(nx: Float, ny: Float) {
        val lbl = roomName.trim().ifBlank { "Ponto #${marks.size + 1}" }
        val clampedX = nx.coerceIn(0.05f, 0.95f)
        val clampedY = ny.coerceIn(0.05f, 0.95f)
        marks.add(
            0,
            IndoorSpotMark(
                id = System.currentTimeMillis(),
                roomLabel = lbl,
                wifiDbm = liveWifiDbm,
                cellDbm = liveCellDbm,
                ssid = liveSsid,
                channel = liveChannel,
                timeLabel = timeFmt.format(Date()),
                normX = clampedX,
                normY = clampedY,
                lat = lastLat,
                lon = lastLon
            )
        )
        trail.add(WalkTrailSample(clampedX, clampedY, liveWifiDbm))
        cursorX = clampedX
        cursorY = clampedY
        roomName = ""
    }

    // Live Compass + Step Detector (PDR) + GPS Triangulation when Walk Tracking is active
    DisposableEffect(walkTracking) {
        if (!walkTracking) return@DisposableEffect onDispose {}

        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val rotMatrix = FloatArray(9)
        val orient = FloatArray(3)
        val accel = FloatArray(3)
        val magnet = FloatArray(3)
        var hasAccel = false
        var hasMag = false

        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orient)
                        val deg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                        headingDeg = deg
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, accel, 0, 3)
                        hasAccel = true
                        if (hasMag && SensorManager.getRotationMatrix(rotMatrix, null, accel, magnet)) {
                            SensorManager.getOrientation(rotMatrix, orient)
                            headingDeg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, magnet, 0, 3)
                        hasMag = true
                    }
                    Sensor.TYPE_STEP_DETECTOR -> {
                        stepCount++
                        // Each step advances ~0.032 normalized units (~0.75m on a ~23m home floorplan)
                        val rad = Math.toRadians(headingDeg.toDouble())
                        val nextX = (cursorX + (sin(rad) * 0.032).toFloat()).coerceIn(0.06f, 0.94f)
                        val nextY = (cursorY - (cos(rad) * 0.032).toFloat()).coerceIn(0.06f, 0.94f)
                        cursorX = nextX
                        cursorY = nextY
                        if (liveWifiDbm in -115..-15) {
                            trail.add(WalkTrailSample(nextX, nextY, liveWifiDbm))
                            if (trail.size > 160) trail.removeAt(0)
                        }
                    }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotSensor != null) {
            sm.registerListener(sensorListener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI) }
            sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI) }
        }
        sm?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)?.let {
            sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
        }

        val locListener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                lastLat = loc.latitude
                lastLon = loc.longitude
                gpsFixAccuracy = loc.accuracy
                if (gpsOriginLat == null || gpsOriginLon == null) {
                    gpsOriginLat = loc.latitude
                    gpsOriginLon = loc.longitude
                } else if (loc.accuracy <= 25f) {
                    // Project relative GPS delta in meters onto floorplan (~24m span)
                    val dNorthM = (loc.latitude - gpsOriginLat!!) * 111_111.0
                    val dEastM = (loc.longitude - gpsOriginLon!!) * 111_111.0 * cos(Math.toRadians(gpsOriginLat!!))
                    val targetX = (0.5 + dEastM / 24.0).toFloat().coerceIn(0.06f, 0.94f)
                    val targetY = (0.5 - dNorthM / 24.0).toFloat().coerceIn(0.06f, 0.94f)
                    // Smoothly blend GPS position with PDR cursor
                    cursorX = cursorX * 0.65f + targetX * 0.35f
                    cursorY = cursorY * 0.65f + targetY * 0.35f
                    if (liveWifiDbm in -115..-15) {
                        trail.add(WalkTrailSample(cursorX, cursorY, liveWifiDbm))
                        if (trail.size > 160) trail.removeAt(0)
                    }
                }
            }
            @Deprecated("Deprecated in Android API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine && lm != null) {
            runCatching {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 0.8f, locListener, Looper.getMainLooper())
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 1.5f, locListener, Looper.getMainLooper())
                }
            }
        }

        onDispose {
            runCatching { sm?.unregisterListener(sensorListener) }
            runCatching { lm?.removeUpdates(locListener) }
        }
    }

    LaunchedEffect(recording) {
        var tick = 0
        while (isActive && recording) {
            val r = wifiEngine.getLiveRssi()
            if (r in -115..-15) {
                liveWifiDbm = r
                wifiTimeline.add(r)
                if (wifiTimeline.size > 48) wifiTimeline.removeAt(0)
            }
            if (tick % 3 == 0) {
                val snap = netEngine.collectDetails(false)
                liveSsid = snap.wifiSsid.takeIf { it != "N/A" } ?: "--"
                liveChannel = snap.wifiChannel
                val cDbm = snap.cellularSims.firstOrNull()?.signalDbm?.takeIf { it in -145..-30 }
                liveCellDbm = cDbm
                if (cDbm != null) {
                    cellTimeline.add(cDbm)
                    if (cellTimeline.size > 48) cellTimeline.removeAt(0)
                }
            }
            tick++
            delay(700L)
        }
    }

    val chartSeries = buildMap {
        if (wifiTimeline.size >= 2) put("Wi-Fi ($liveSsid)", wifiTimeline.toList())
        if (cellTimeline.size >= 2) put("Celular (RSRP)", cellTimeline.toList())
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_coverage_indoor),
                onBack = onBack,
                actions = {
                    if (marks.isNotEmpty() || trail.isNotEmpty()) {
                        IconButton(onClick = {
                            val csv = buildString {
                                appendLine("Time,Room,SSID,Channel,Wifi_dBm,Cell_dBm,MapX,MapY,Lat,Lon")
                                marks.forEach { m ->
                                    appendLine(
                                        "${m.timeLabel},\"${m.roomLabel}\",\"${m.ssid}\",${m.channel},${m.wifiDbm},${m.cellDbm ?: ""},${"%.3f".format(m.normX)},${"%.3f".format(m.normY)},${m.lat ?: ""},${m.lon ?: ""}"
                                    )
                                }
                            }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("TraceX Coverage CSV", csv))
                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                        }
                        IconButton(onClick = {
                            marks.clear()
                            devices.clear()
                            trail.clear()
                            walls.clear()
                            wifiTimeline.clear()
                            cellTimeline.clear()
                            gpsOriginLat = null
                            gpsOriginLon = null
                            cursorX = 0.5f
                            cursorY = 0.5f
                            stepCount = 0
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.coverage_live_title)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Wi-Fi: ${if (liveWifiDbm > -115) "$liveWifiDbm dBm" else "--"}", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            Text("Celular: ${liveCellDbm?.let { "$it dBm" } ?: "--"} • Ch $liveChannel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { recording = !recording },
                            colors = traceXPrimaryButtonColors()
                        ) {
                            Text(if (recording) stringResource(R.string.stop) else stringResource(R.string.start))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    WifiTemporalChart(series = chartSeries, height = 170.dp)
                    if (wifiTimeline.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Min: ${wifiTimeline.minOrNull()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusRed)
                            Text("Avg: ${wifiTimeline.average().toInt()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            Text("Max: ${wifiTimeline.maxOrNull()} dBm", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = StatusGreen)
                        }
                    }
                }
            }

            // Interactive Floorplan + Wi-Fi Heatmap + GPS/Compass/PDR Walk Tracker
            item {
                SectionCard(
                    title = stringResource(R.string.coverage_heatmap_title),
                    headerAction = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (walls.isNotEmpty()) {
                                IconButton(onClick = { walls.removeAt(walls.lastIndex) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { walkTracking = !walkTracking },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.MyLocation,
                                    contentDescription = stringResource(R.string.coverage_walk_track),
                                    tint = if (walkTracking) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                ) {
                    // Mode selector chips + Walk Tracking toggle
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = toolMode == FloorToolMode.MARK_ROOM,
                            onClick = { toolMode = FloorToolMode.MARK_ROOM },
                            label = { Text(stringResource(R.string.coverage_mode_room), fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                        FilterChip(
                            selected = toolMode == FloorToolMode.PLACE_DEVICE,
                            onClick = { toolMode = FloorToolMode.PLACE_DEVICE },
                            label = { Text(stringResource(R.string.coverage_mode_device), fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                        FilterChip(
                            selected = toolMode == FloorToolMode.DRAW_WALL,
                            onClick = { toolMode = FloorToolMode.DRAW_WALL },
                            label = { Text(stringResource(R.string.coverage_mode_wall), fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                        FilterChip(
                            selected = walkTracking,
                            onClick = { walkTracking = !walkTracking },
                            leadingIcon = { Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text(stringResource(R.string.coverage_walk_track), fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                    }

                    if (toolMode == FloorToolMode.PLACE_DEVICE) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Roteador" to "AP", "Repetidor" to "RP", "PC / Note" to "PC", "Smart TV" to "TV").forEach { item ->
                                FilterChip(
                                    selected = selectedDevicePreset == item,
                                    onClick = { selectedDevicePreset = item },
                                    label = { Text(item.first, fontSize = 11.sp) },
                                    colors = traceXFilterChipColors()
                                )
                            }
                        }
                    }

                    if (walkTracking) {
                        val gpsLabel = gpsFixAccuracy?.let { "GPS ±${it.toInt()}m" } ?: "GPS aguardando"
                        Text(
                            text = "${stringResource(R.string.coverage_compass_steps, headingDeg.toInt(), stepCount)} • $gpsLabel",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = StatusGreen
                        )
                    } else {
                        Text(
                            text = when (toolMode) {
                                FloorToolMode.MARK_ROOM -> stringResource(R.string.coverage_hint_tap_room)
                                FloorToolMode.PLACE_DEVICE -> stringResource(R.string.coverage_hint_tap_device)
                                FloorToolMode.DRAW_WALL -> stringResource(R.string.coverage_hint_draw_wall)
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Blueprint Floorplan + Real IDW Wi-Fi Heatmap Canvas
                    IndoorFloorplanHeatmapCanvas(
                        marks = marks.toList(),
                        devices = devices.toList(),
                        trail = trail.toList(),
                        walls = walls.toList(),
                        activeWallStart = activeWallStart,
                        activeWallEnd = activeWallEnd,
                        cursorX = cursorX,
                        cursorY = cursorY,
                        headingDeg = headingDeg,
                        walkTracking = walkTracking,
                        toolMode = toolMode,
                        onTapPoint = { nx, ny ->
                            when (toolMode) {
                                FloorToolMode.MARK_ROOM -> addSpotAt(nx, ny)
                                FloorToolMode.PLACE_DEVICE -> {
                                    devices.add(
                                        FloorDevicePin(
                                            id = System.currentTimeMillis(),
                                            label = selectedDevicePreset.first,
                                            shortCode = selectedDevicePreset.second,
                                            normX = nx.coerceIn(0.05f, 0.95f),
                                            normY = ny.coerceIn(0.05f, 0.95f)
                                        )
                                    )
                                }
                                FloorToolMode.DRAW_WALL -> {}
                            }
                        },
                        onWallDragStart = { activeWallStart = it; activeWallEnd = it },
                        onWallDragMove = { activeWallEnd = it },
                        onWallDragEnd = {
                            val s = activeWallStart
                            val e = activeWallEnd
                            if (s != null && e != null) {
                                walls.add(FloorWallSegment(s.x, s.y, e.x, e.y))
                            }
                            activeWallStart = null
                            activeWallEnd = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(265.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    )

                    // Heatmap Color Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("-45 dBm", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = StatusGreen)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(StatusGreen, Color(0xFFA3E635), StatusAmber, Color(0xFFF97316), StatusRed)
                                    )
                                )
                        )
                        Text("-90 dBm", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = StatusRed)
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.coverage_indoor_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Sala", "Quarto", "Escritório", "Cozinha", "Varanda", "Corredor", "Banheiro").forEach { preset ->
                            FilterChip(
                                selected = roomName == preset,
                                onClick = { roomName = preset },
                                label = { Text(preset, fontSize = 11.sp) },
                                colors = traceXFilterChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text(stringResource(R.string.coverage_room_hint)) },
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            // Auto-spread spots gently around blueprint when not walk-tracking so heatmap always forms cleanly
                            val targetX = if (walkTracking) cursorX else (0.18f + ((marks.size * 0.27f) % 0.68f))
                            val targetY = if (walkTracking) cursorY else (0.24f + (((marks.size / 3) * 0.28f) % 0.56f))
                            addSpotAt(targetX, targetY)
                        },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.coverage_mark_spot))
                    }
                }
            }

            items(marks, key = { it.id }) { m ->
                val qualColor = when {
                    m.wifiDbm >= -60 -> StatusGreen
                    m.wifiDbm >= -75 -> StatusAmber
                    else -> StatusRed
                }
                val qualText = when {
                    m.wifiDbm >= -60 -> stringResource(R.string.wifi_quality_great)
                    m.wifiDbm >= -75 -> stringResource(R.string.wifi_quality_good)
                    else -> stringResource(R.string.wifi_quality_weak)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.roomLabel}  •  ${m.timeLabel}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${m.wifiDbm} dBm ($qualText)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = qualColor, fontFamily = FontFamily.Monospace)
                    }
                    Text(
                        text = "SSID: ${m.ssid} • Ch ${m.channel}" + (m.cellDbm?.let { " • Celular $it dBm" } ?: ""),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SegmentedSignalBar(dbm = m.wifiDbm, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun IndoorFloorplanHeatmapCanvas(
    marks: List<IndoorSpotMark>,
    devices: List<FloorDevicePin>,
    trail: List<WalkTrailSample>,
    walls: List<FloorWallSegment>,
    activeWallStart: Offset?,
    activeWallEnd: Offset?,
    cursorX: Float,
    cursorY: Float,
    headingDeg: Float,
    walkTracking: Boolean,
    toolMode: FloorToolMode,
    onTapPoint: (Float, Float) -> Unit,
    onWallDragStart: (Offset) -> Unit,
    onWallDragMove: (Offset) -> Unit,
    onWallDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBlueprint = Color(0xFF071122)
    val gridMajor = Color(0xFF1E3A5F).copy(alpha = 0.45f)
    val gridMinor = Color(0xFF1E3A5F).copy(alpha = 0.18f)

    // Combine room marks + walk trail samples for smooth IDW heatmap interpolation
    val heatSamples = remember(marks, trail) {
        val list = mutableListOf<Triple<Float, Float, Int>>()
        marks.forEach { if (it.wifiDbm in -115..-15) list.add(Triple(it.normX, it.normY, it.wifiDbm)) }
        trail.forEach { if (it.wifiDbm in -115..-15) list.add(Triple(it.normX, it.normY, it.wifiDbm)) }
        list
    }

    Canvas(
        modifier = modifier
            .background(bgBlueprint)
            .pointerInput(toolMode) {
                if (toolMode == FloorToolMode.DRAW_WALL) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            onWallDragStart(
                                Offset(
                                    (pos.x / size.width).coerceIn(0.02f, 0.98f),
                                    (pos.y / size.height).coerceIn(0.02f, 0.98f)
                                )
                            )
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            onWallDragMove(
                                Offset(
                                    (change.position.x / size.width).coerceIn(0.02f, 0.98f),
                                    (change.position.y / size.height).coerceIn(0.02f, 0.98f)
                                )
                            )
                        },
                        onDragEnd = { onWallDragEnd() },
                        onDragCancel = { onWallDragEnd() }
                    )
                } else {
                    detectTapGestures { pos ->
                        onTapPoint(
                            (pos.x / size.width).coerceIn(0.05f, 0.95f),
                            (pos.y / size.height).coerceIn(0.05f, 0.95f)
                        )
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height

        // 1. Blueprint architectural grid
        val cols = 12
        val rows = 8
        for (c in 0..cols) {
            val x = w * (c.toFloat() / cols)
            drawLine(if (c % 3 == 0) gridMajor else gridMinor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        }
        for (r in 0..rows) {
            val y = h * (r.toFloat() / rows)
            drawLine(if (r % 2 == 0) gridMajor else gridMinor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        // 2. Real Inverse-Distance-Weighting (IDW) Wi-Fi Heatmap layer
        if (heatSamples.isNotEmpty()) {
            val gx = 28
            val gy = 20
            val cellW = w / gx
            val cellH = h / gy
            for (ix in 0 until gx) {
                val cx = (ix + 0.5f) / gx
                for (iy in 0 until gy) {
                    val cy = (iy + 0.5f) / gy
                    var weightSum = 0.0
                    var dbmSum = 0.0
                    var minDistSq = Double.MAX_VALUE
                    for (s in heatSamples) {
                        val dx = (cx - s.first).toDouble()
                        val dy = (cy - s.second).toDouble()
                        val d2 = dx * dx + dy * dy
                        if (d2 < minDistSq) minDistSq = d2
                        val weight = 1.0 / (d2.pow(1.35) + 0.0025)
                        weightSum += weight
                        dbmSum += weight * s.third
                    }
                    val estDbm = (dbmSum / weightSum).toFloat()
                    // Fade heatmap smoothly away from measured areas
                    val influence = (1.0 - (minDistSq / 0.24)).toFloat().coerceIn(0.08f, 0.62f)
                    val heatColor = dbmToHeatColor(estDbm).copy(alpha = influence)
                    drawRect(
                        color = heatColor,
                        topLeft = Offset(ix * cellW, iy * cellH),
                        size = Size(cellW + 1f, cellH + 1f)
                    )
                }
            }
        }

        // 3. Architectural walls drawn by user
        walls.forEach { wall ->
            val p1 = Offset(wall.startX * w, wall.startY * h)
            val p2 = Offset(wall.endX * w, wall.endY * h)
            drawLine(Color(0xFF93C5FD), p1, p2, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color.White, radius = 3.dp.toPx(), center = p1)
            drawCircle(Color.White, radius = 3.dp.toPx(), center = p2)
        }
        if (activeWallStart != null && activeWallEnd != null) {
            drawLine(
                color = Color.White,
                start = Offset(activeWallStart.x * w, activeWallStart.y * h),
                end = Offset(activeWallEnd.x * w, activeWallEnd.y * h),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
            )
        }

        // 4. Walking path trail polyline
        if (trail.size >= 2) {
            val trailPath = Path().apply {
                moveTo(trail.first().normX * w, trail.first().normY * h)
                trail.drop(1).forEach { pt -> lineTo(pt.normX * w, pt.normY * h) }
            }
            drawPath(
                path = trailPath,
                color = Color(0xFF38BDF8).copy(alpha = 0.85f),
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            )
        }

        // 5. Device markers (Router / Repeater / PC / TV)
        val badgePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
        }
        val labelPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
            setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
        }
        devices.forEach { dev ->
            val cx = dev.normX * w
            val cy = dev.normY * h
            drawCircle(Color(0xFF0EA5E9), radius = 12.dp.toPx(), center = Offset(cx, cy))
            drawCircle(Color.White, radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(dev.shortCode, cx, cy + 3.5.dp.toPx(), badgePaint)
            drawContext.canvas.nativeCanvas.drawText(dev.label, cx, cy + 22.dp.toPx(), labelPaint)
        }

        // 6. Marked rooms / signal points
        marks.forEach { m ->
            val cx = m.normX * w
            val cy = m.normY * h
            val col = dbmToHeatColor(m.wifiDbm.toFloat())
            drawCircle(col.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = Offset(cx, cy))
            drawCircle(col, radius = 7.dp.toPx(), center = Offset(cx, cy))
            drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.8.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText("${m.roomLabel} (${m.wifiDbm})", cx, cy - 11.dp.toPx(), labelPaint)
        }

        // 7. Live GPS/PDR directional position cursor
        if (walkTracking) {
            val ux = cursorX * w
            val uy = cursorY * h
            val rad = Math.toRadians(headingDeg.toDouble())
            val tip = Offset(ux + (sin(rad) * 16.dp.toPx()).toFloat(), uy - (cos(rad) * 16.dp.toPx()).toFloat())
            drawCircle(TraceXPrimaryDark.copy(alpha = 0.28f), radius = 14.dp.toPx(), center = Offset(ux, uy))
            drawLine(Color.White, Offset(ux, uy), tip, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(TraceXPrimaryDark, radius = 6.dp.toPx(), center = Offset(ux, uy))
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(ux, uy))
        }
    }
}

private fun dbmToHeatColor(dbm: Float): Color {
    val norm = ((dbm.coerceIn(-95f, -40f) + 95f) / 55f).coerceIn(0f, 1f)
    return when {
        norm >= 0.72f -> StatusGreen
        norm >= 0.48f -> Color(0xFFA3E635)
        norm >= 0.28f -> StatusAmber
        else -> StatusRed
    }
}
