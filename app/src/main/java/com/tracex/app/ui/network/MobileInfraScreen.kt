package com.tracex.app.ui.network

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellIdentityNr
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.engine.NetworkDetailsModel
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private data class NearbyTower(
    val lat: Double,
    val lon: Double,
    val name: String,
    val operatorName: String
)

private data class DetectedCellItem(
    val tech: String,
    val registered: Boolean,
    val cellId: String,
    val pci: String,
    val tac: String,
    val dbm: Int
)

@SuppressLint("MissingPermission")
private fun readLastKnownGeoPoint(context: Context): GeoPoint {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val loc = runCatching {
        lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
    }.getOrNull()
    return if (loc != null) GeoPoint(loc.latitude, loc.longitude) else GeoPoint(-15.7942, -47.8822)
}

@SuppressLint("MissingPermission")
private fun readAllDetectedCells(context: Context): List<DetectedCellItem> {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return emptyList()
    val raw = runCatching { tm.allCellInfo }.getOrNull().orEmpty()
    return raw.mapNotNull { info ->
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr -> {
                val id = info.cellIdentity as? CellIdentityNr
                val sig = info.cellSignalStrength as? CellSignalStrengthNr
                DetectedCellItem(
                    tech = "5G NR",
                    registered = info.isRegistered,
                    cellId = id?.nci?.takeIf { it > 0 }?.toString() ?: "--",
                    pci = id?.pci?.takeIf { it >= 0 }?.toString() ?: "--",
                    tac = id?.tac?.takeIf { it >= 0 }?.toString() ?: "--",
                    dbm = sig?.dbm ?: -120
                )
            }
            info is CellInfoLte -> DetectedCellItem(
                tech = "4G LTE",
                registered = info.isRegistered,
                cellId = info.cellIdentity.ci.takeIf { it in 1..268435455 }?.toString() ?: "--",
                pci = info.cellIdentity.pci.takeIf { it in 0..503 }?.toString() ?: "--",
                tac = info.cellIdentity.tac.takeIf { it in 0..65535 }?.toString() ?: "--",
                dbm = info.cellSignalStrength.dbm
            )
            info is CellInfoWcdma -> DetectedCellItem(
                tech = "3G WCDMA",
                registered = info.isRegistered,
                cellId = info.cellIdentity.cid.takeIf { it > 0 }?.toString() ?: "--",
                pci = info.cellIdentity.psc.takeIf { it >= 0 }?.toString() ?: "--",
                tac = info.cellIdentity.lac.takeIf { it >= 0 }?.toString() ?: "--",
                dbm = info.cellSignalStrength.dbm
            )
            info is CellInfoGsm -> DetectedCellItem(
                tech = "2G GSM",
                registered = info.isRegistered,
                cellId = info.cellIdentity.cid.takeIf { it > 0 }?.toString() ?: "--",
                pci = "--",
                tac = info.cellIdentity.lac.takeIf { it >= 0 }?.toString() ?: "--",
                dbm = info.cellSignalStrength.dbm
            )
            else -> null
        }
    }.sortedWith(compareByDescending<DetectedCellItem> { it.registered }.thenByDescending { it.dbm }).take(8)
}

private suspend fun fetchNearbyTelecomTowers(center: GeoPoint): List<NearbyTower> = withContext(Dispatchers.IO) {
    runCatching {
        val q = """[out:json][timeout:10];(node["man_made"="mast"](around:3500,${center.latitude},${center.longitude});node["man_made"="tower"]["tower:type"="communication"](around:3500,${center.latitude},${center.longitude});node["telecom"="antenna"](around:3500,${center.latitude},${center.longitude}););out body 25;"""
        val url = "https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8")
        val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
        client.newCall(Request.Builder().url(url).header("User-Agent", "TraceX/1.2").build()).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("elements") ?: return@withContext emptyList()
            val list = mutableListOf<NearbyTower>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val tags = obj.optJSONObject("tags")
                val op = tags?.optString("operator").orEmpty().ifBlank { tags?.optString("network").orEmpty() }
                val name = tags?.optString("name").orEmpty().ifBlank { "Torre / Antena Celular" }
                list.add(NearbyTower(lat, lon, name, op.ifBlank { "Telecom" }))
            }
            list
        }
    }.getOrDefault(emptyList())
}

@Composable
fun MobileInfraScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<NetworkDetailsModel?>(null) }
    var cells by remember { mutableStateOf<List<DetectedCellItem>>(emptyList()) }
    var towers by remember { mutableStateOf<List<NearbyTower>>(emptyList()) }
    var loadingTowers by remember { mutableStateOf(false) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    val userPoint = remember { readLastKnownGeoPoint(context) }

    fun refreshAll() {
        scope.launch {
            loadingTowers = true
            details = NetworkInfoEngine.loadDetails(context)
            cells = readAllDetectedCells(context)
            towers = fetchNearbyTelecomTowers(userPoint)
            loadingTowers = false
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    LaunchedEffect(towers, mapViewRef) {
        val mv = mapViewRef ?: return@LaunchedEffect
        mv.overlays.clear()
        mv.overlays.add(
            Marker(mv).apply {
                position = userPoint
                title = "Você (GPS)"
                snippet = String.format("%.5f, %.5f", userPoint.latitude, userPoint.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
        )
        towers.forEach { t ->
            mv.overlays.add(
                Marker(mv).apply {
                    position = GeoPoint(t.lat, t.lon)
                    title = t.name
                    snippet = "Operadora/Rede: ${t.operatorName}"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
            )
        }
        mv.invalidate()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.tool_mobile_infra),
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        mapViewRef?.controller?.animateTo(userPoint)
                        mapViewRef?.controller?.setZoom(14.5)
                    }) { Icon(Icons.Default.MyLocation, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = { refreshAll() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    Configuration.getInstance().userAgentValue = "TraceX/1.2"
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(14.0)
                        controller.setCenter(userPoint)
                        mapViewRef = this
                    }
                }
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .padding(12.dp)
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (loadingTowers) "Buscando torres próximas…" else "Torres no mapa (3,5 km): ${towers.size}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Células: ${cells.size}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = StatusGreen
                        )
                    }

                    val sims = details?.simCards.orEmpty()
                    sims.forEach { sim ->
                        Text(
                            text = "SIM ${sim.slotIndex} • ${sim.carrierName} (${sim.networkType}) • ${sim.dbm ?: "--"} dBm • CI ${sim.cellId} • PCI ${sim.pci}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = StatusGreen
                        )
                    }

                    if (cells.isNotEmpty()) {
                        cells.take(4).forEach { c ->
                            val tag = if (c.registered) "Ativa" else "Vizinha"
                            Text(
                                text = "[$tag] ${c.tech} • ${c.dbm} dBm • CI: ${c.cellId} • PCI: ${c.pci} • TAC: ${c.tac}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://rmf.anatel.gov.br/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("RMF Anatel") }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.opencellid.org/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("OpenCelliD") }
                    }
                }
            }
        }
    }
}
