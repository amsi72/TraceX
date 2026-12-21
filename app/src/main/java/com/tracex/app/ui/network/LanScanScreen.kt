package com.tracex.app.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.db.LanDeviceDao
import com.tracex.app.engine.LanHostResult
import com.tracex.app.engine.LanScannerEngine
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusGreen
import kotlinx.coroutines.launch

@Composable
fun LanScanScreen(
    lanDeviceDao: LanDeviceDao,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history by lanDeviceDao.observeAll().collectAsState(initial = emptyList())

    var tab by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var foundHosts by remember { mutableStateOf<List<LanHostResult>>(emptyList()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_lan_scanner), onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Varredura (${foundHosts.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Histórico (${history.size})") })
            }

            if (tab == 0) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                scanning = true
                                foundHosts = emptyList()
                                progress = 0f
                                val info = NetworkInfoEngine.loadDetails(context)
                                val baseIp = if (info.localIpv4 != "--") info.localIpv4 else "192.168.1.1"
                                val results = LanScannerEngine.scanSubnet(
                                    cidrBaseIp = baseIp,
                                    prefixLength = 24,
                                    gatewayIp = info.gateway,
                                    gatewayBssid = info.bssid,
                                    localIp = info.localIpv4,
                                    onProgress = { done, total -> progress = if (total > 0) done.toFloat() / total else 0f }
                                )
                                foundHosts = results
                                lanDeviceDao.upsertAll(results.map { LanScannerEngine.toEntity(it) })
                                scanning = false
                            }
                        },
                        enabled = !scanning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(if (scanning) "Escaneando sub-rede (BSSID/NetBIOS/SNMP)…" else stringResource(R.string.action_scan)) }

                    if (scanning) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())

                    if (foundHosts.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = "MAC obtido via BSSID (roteador), NetBIOS (PCs/NAS), SNMP e ARP. Em dispositivos móveis/IoT sem NetBIOS/SNMP, o Android 11+ bloqueia a tabela ARP sem root.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(foundHosts, key = { it.ip }) { host ->
                            val hasRealMac = host.macAddress.length == 17 && host.macAddress.contains(":")
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (hasRealMac) StatusGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${host.ip}  (${host.hostname})", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                        Text("${host.latencyMs} ms", color = MaterialTheme.colorScheme.primary)
                                    }
                                    val sourceTag = if (host.macSource.isNotBlank()) " [${host.macSource}]" else ""
                                    val macLine = if (host.vendor.isNotBlank()) "MAC: ${host.macAddress}$sourceTag • ${host.vendor}" else "MAC: ${host.macAddress}$sourceTag"
                                    Text(
                                        text = macLine,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasRealMac) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (host.openPorts.isNotEmpty()) {
                                        Text("Portas: ${host.openPorts.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history, key = { it.macOrIp }) { dev ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${dev.ip} • ${dev.macOrIp}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text("${dev.hostname} • ${dev.vendor}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
