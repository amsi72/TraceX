package com.tracex.app.ui.tools

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.TracerouteHop
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun TracerouteScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(TargetHostHolder.consume("cloudflare.com")) }
    val hops = remember { mutableStateListOf<TracerouteHop>() }
    var job by remember { mutableStateOf<Job?>(null) }

    val geoHops = hops.filter { it.lat != null && it.lon != null }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_traceroute),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_traceroute_title,
                        bodyRes = R.string.v145_help_traceroute_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text(stringResource(R.string.host_or_ip)) },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (job?.isActive == true) {
                        job?.cancel()
                    } else {
                        hops.clear()
                        job = scope.launch {
                            ToolsEngine.tracerouteFlow(host = host, maxHops = 30).collect { hop ->
                                hops.add(hop)
                            }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (job?.isActive == true) stringResource(R.string.stop) else stringResource(R.string.start))
            }

            if (geoHops.isNotEmpty()) {
                SectionCard(stringResource(R.string.traceroute_map)) {
                    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
                    var lastCenteredCount by remember { mutableStateOf(0) }
                    androidx.compose.runtime.DisposableEffect(mapViewRef) {
                        mapViewRef?.onResume()
                        onDispose {
                            mapViewRef?.onPause()
                            mapViewRef?.onDetach()
                        }
                    }
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                        factory = { ctx ->
                            Configuration.getInstance().userAgentValue = ctx.packageName
                            MapView(ctx).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                controller.setZoom(3.5)
                                onResume()
                                mapViewRef = this
                            }
                        },
                        update = { map ->
                            map.overlays.clear()
                            val points = geoHops.map { GeoPoint(it.lat!!, it.lon!!) }
                            if (points.size >= 2) {
                                val line = Polyline(map).apply {
                                    setPoints(points)
                                    outlinePaint.color = AndroidColor.parseColor("#29B6F6")
                                    outlinePaint.strokeWidth = 5f
                                }
                                map.overlays.add(line)
                            }
                            geoHops.forEach { hop ->
                                val marker = Marker(map).apply {
                                    position = GeoPoint(hop.lat!!, hop.lon!!)
                                    title = "#${hop.ttl} ${hop.ip}"
                                    snippet = hop.location
                                }
                                map.overlays.add(marker)
                            }
                            if (points.size != lastCenteredCount) {
                                lastCenteredCount = points.size
                                points.lastOrNull()?.let { map.controller.setCenter(it) }
                            }
                            map.invalidate()
                        }
                    )
                }
            }

            if (hops.isNotEmpty()) {
                val finalRtt = hops.lastOrNull { it.rttMs != null }?.rttMs ?: 0.0
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hops: ${hops.size}", color = MaterialTheme.colorScheme.primary)
                    Text("RTT Final: %.2f ms".format(finalRtt), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(hops) { hop ->
                    val titleText = if (hop.hostname.isNotBlank()) {
                        "%02d  •  %s".format(hop.ttl, hop.hostname)
                    } else {
                        stringResource(R.string.traceroute_hop, hop.ttl, hop.ip)
                    }
                    SectionCard(titleText) {
                        DetailRow("IP", hop.ip)
                        DetailRow("RTT", hop.rttMs?.let { "%.2f ms".format(it) } ?: "*")
                        if (hop.location.isNotBlank()) {
                            DetailRow(stringResource(R.string.traceroute_location), hop.location)
                        }
                    }
                }
            }
        }
    }
}
