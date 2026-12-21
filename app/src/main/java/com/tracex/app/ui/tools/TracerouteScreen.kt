package com.tracex.app.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.TracerouteHop
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun TracerouteScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("cloudflare.com") }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val hops = remember { mutableStateListOf<TracerouteHop>() }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(Unit) { onDispose { activeJob?.cancel() } }

    // Update map overlays whenever new geo-located hops arrive
    LaunchedEffect(hops.size, mapViewRef) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val geoHops = hops.filter { it.lat != null && it.lon != null }
        mv.overlays.clear()
        if (geoHops.isNotEmpty()) {
            val points = geoHops.map { GeoPoint(it.lat!!, it.lon!!) }
            if (points.size >= 2) {
                val routeLine = Polyline(mv).apply {
                    setPoints(points)
                    outlinePaint.color = android.graphics.Color.parseColor("#4FC3F7")
                    outlinePaint.strokeWidth = 6f
                }
                mv.overlays.add(routeLine)
            }
            geoHops.forEach { hop ->
                val pt = GeoPoint(hop.lat!!, hop.lon!!)
                mv.overlays.add(
                    Marker(mv).apply {
                        position = pt
                        title = "Salto #${hop.ttl} • ${hop.ip}"
                        snippet = "${hop.location.ifBlank { "Rota" }} • ${hop.latencyMs?.let { String.format("%.1f ms", it) } ?: "--"}"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                )
            }
            if (points.size >= 2) {
                runCatching {
                    val bbox = BoundingBox.fromGeoPointsSafe(points)
                    mv.zoomToBoundingBox(bbox, true, 64)
                }
            } else {
                mv.controller.animateTo(points.first())
                mv.controller.setZoom(6.0)
            }
        }
        mv.invalidate()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_traceroute), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.replace(" ", "") },
                label = { Text("Host / IP") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                    capitalization = KeyboardCapitalization.None
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (activeJob != null) {
                        activeJob?.cancel()
                        activeJob = null
                    } else {
                        hops.clear()
                        activeJob = scope.launch {
                            ToolsEngine.tracerouteFlow(host).collect { hop ->
                                hops.add(hop)
                            }
                            activeJob = null
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (activeJob != null) stringResource(R.string.action_stop) else stringResource(R.string.action_start))
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp)),
                factory = { ctx ->
                    Configuration.getInstance().userAgentValue = "TraceX/1.2"
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(2.5)
                        controller.setCenter(GeoPoint(-15.7942, -47.8822))
                        mapViewRef = this
                    }
                }
            )

            Text(
                text = "Saltos mapeados: ${hops.count { it.lat != null && it.lon != null }} / ${hops.size}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(hops, key = { it.ttl }) { hop ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("#${hop.ttl}  ${hop.ip}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text(
                                    text = hop.latencyMs?.let { String.format("%.1f ms", it) } ?: "*",
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (hop.location.isNotBlank()) {
                                Text(hop.location, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
