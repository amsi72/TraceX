package com.tracex.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.data.prefs.LatencyHostEntry
import com.tracex.app.engine.CellularSimInfo
import com.tracex.app.engine.CloudApiStatusItem
import com.tracex.app.engine.CustomSiteStatusItem
import com.tracex.app.engine.DeviceFullInfo
import com.tracex.app.engine.DnsBackboneProbeItem
import com.tracex.app.engine.DowndetectorRegion
import com.tracex.app.engine.DowndetectorService
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.InterfaceSnapshot
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.SparklineChart
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors

val builtInLatencyHosts = listOf(
    LatencyHostEntry("Gateway", "GATEWAY"),
    LatencyHostEntry("Google", "8.8.8.8"),
    LatencyHostEntry("Cloudflare", "1.1.1.1"),
    LatencyHostEntry("Meta", "facebook.com"),
    LatencyHostEntry("Quad9", "9.9.9.9"),
    LatencyHostEntry("YouTube", "youtube.com"),
    LatencyHostEntry("WhatsApp", "whatsapp.com"),
    LatencyHostEntry("GitHub", "github.com"),
    LatencyHostEntry("Netflix", "netflix.com"),
    LatencyHostEntry("AWS", "aws.amazon.com"),
    LatencyHostEntry("UOL", "uol.com.br"),
    LatencyHostEntry("Globo", "globo.com"),
    LatencyHostEntry("Mercado Livre", "mercadolivre.com.br"),
    LatencyHostEntry("Registro.br", "registro.br")
)

fun buildOrderedLatencyHosts(
    customHosts: List<LatencyHostEntry>,
    pinnedKeys: List<String>
): List<LatencyHostEntry> {
    val all = (builtInLatencyHosts + customHosts).distinctBy { it.host.lowercase() }
    val pinnedSet = pinnedKeys.map { it.lowercase() }
    val pinned = pinnedSet.mapNotNull { pk -> all.firstOrNull { it.host.lowercase() == pk } }
    val rest = all.filter { entry -> entry.host.lowercase() !in pinnedSet }
    return pinned + rest
}

@Composable
fun HorizontalLatencyHeroCard(
    orderedHosts: List<LatencyHostEntry>,
    pinnedKeys: List<String>,
    latencyMap: Map<String, Double?>,
    gatewayIp: String?,
    onOpenConfig: () -> Unit,
    onTapHost: (String) -> Unit,
    onOpenPing: () -> Unit
) {
    val pinnedLower = remember(pinnedKeys) { pinnedKeys.map { it.lowercase() }.toSet() }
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
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_live_latency),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onOpenPing)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.home_open_ping),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onOpenPing)
                )
                IconButton(onClick = onOpenConfig, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = stringResource(R.string.latency_config_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(orderedHosts, key = { it.host }) { entry ->
                val ms = latencyMap[entry.host]
                val isPinned = entry.host.lowercase() in pinnedLower
                val targetHost = if (entry.host == "GATEWAY") gatewayIp ?: "192.168.1.1" else entry.host
                val col = when {
                    ms == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    ms < 45.0 -> StatusGreen
                    ms < 100.0 -> StatusAmber
                    else -> StatusRed
                }
                Column(
                    modifier = Modifier
                        .width(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(
                            width = if (isPinned) 1.2.dp else 1.dp,
                            color = if (isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onTapHost(targetHost) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (ms != null) "${ms.toInt()} ms" else "--",
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = col,
                        maxLines = 1
                    )
                    Text(
                        text = entry.label,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun LatencyConfigDialog(
    customHosts: List<LatencyHostEntry>,
    pinnedKeys: List<String>,
    onAddCustom: (label: String, host: String) -> Unit,
    onRemoveCustom: (host: String) -> Unit,
    onTogglePin: (host: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newLabel by remember { mutableStateOf("") }
    var newHost by remember { mutableStateOf("") }
    val allHosts = remember(customHosts) { (builtInLatencyHosts + customHosts).distinctBy { it.host.lowercase() } }
    val pinnedLower = remember(pinnedKeys) { pinnedKeys.map { it.lowercase() }.toSet() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.latency_config_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.latency_config_desc),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newHost,
                        onValueChange = { newHost = sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.host_or_ip)) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = sanitizeHostInput(newHost)
                                .removePrefix("https://")
                                .removePrefix("http://")
                                .substringBefore("/")
                            if (clean.isNotBlank()) {
                                val lbl = newLabel.trim().ifBlank { clean.substringBefore(".") }.replaceFirstChar { it.uppercase() }
                                onAddCustom(lbl, clean)
                                newHost = ""
                                newLabel = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    label = { Text(stringResource(R.string.latency_custom_label)) },
                    singleLine = true,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(230.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(allHosts, key = { it.host }) { item ->
                        val isPinned = item.host.lowercase() in pinnedLower
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .clickable { onTogglePin(item.host) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(item.host, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onTogglePin(item.host) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (item.isCustom) {
                                    IconButton(onClick = { onRemoveCustom(item.host) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = StatusRed, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
fun SimDetailDialog(
    sim: CellularSimInfo,
    cellInterface: InterfaceSnapshot?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${sim.slotLabel} • ${sim.operatorName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = buildSimBadgesText(sim),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = { copyText(context, formatSimReport(sim, cellInterface)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SimFullRows(sim = sim, cellInterface = cellInterface)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
fun SimFullInfoCard(
    sim: CellularSimInfo,
    cellInterface: InterfaceSnapshot?,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    SectionCard(
        title = "${sim.slotLabel} • ${sim.operatorName}",
        headerAction = {
            IconButton(
                onClick = { copyText(context, formatSimReport(sim, cellInterface)) },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            }
        }
    ) {
        Text(
            text = buildSimBadgesText(sim),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        SimFullRows(sim = sim, cellInterface = cellInterface)
        if (cellInterface != null && cellInterface.ipv4 != "N/A" && sim.isDefaultData) {
            Spacer(Modifier.height(4.dp))
            DetailRow("IPv4 Móvel", cellInterface.ipv4)
            if (cellInterface.ipv6 != "N/A") DetailRow("IPv6 Móvel", cellInterface.ipv6)
            if (cellInterface.dnsServers.isNotEmpty()) DetailRow("DNS Móvel", cellInterface.dnsServers.joinToString(", "))
        }
    }
}

@Composable
private fun SimFullRows(sim: CellularSimInfo, cellInterface: InterfaceSnapshot?) {
    val sigStr = if (sim.signalDbm in -145..-30) "${sim.signalDbm} dBm (Nível ${sim.signalLevel}/4)" else "N/A"
    DetailRow(stringResource(R.string.sim_type_label), if (sim.isEmbedded) "eSIM" else stringResource(R.string.sim_physical))
    if (sim.subscriptionId > 0) DetailRow("Slot / Sub ID", "Slot ${sim.simSlotIndex + 1} • subId ${sim.subscriptionId}")
    if (sim.displayName.isNotBlank() && sim.displayName != sim.operatorName) DetailRow("Nome da Linha", sim.displayName)
    DetailRow(stringResource(R.string.net_operator), sim.operatorName)
    DetailRow(stringResource(R.string.net_sim_operator), sim.simOperatorName)
    if (sim.carrierId != "N/A") DetailRow("Carrier ID", sim.carrierId)
    if (sim.phoneNumber != "N/A") DetailRow(stringResource(R.string.sim_phone_number), sim.phoneNumber)
    DetailRow("País ISO", sim.countryIso)
    DetailRow("MCC/MNC (Rede / SIM)", "${sim.netMccMnc} / ${sim.simMccMnc}")
    DetailRow(stringResource(R.string.net_network_type), "${sim.networkType} (Voz: ${sim.voiceNetworkType})")
    DetailRow("SIM State / Phone", "${sim.simState} • ${sim.phoneType}")
    DetailRow("Dados / Atividade", "${sim.dataState} • ${sim.dataActivity}")
    DetailRow("Roaming", if (sim.isRoaming) stringResource(R.string.yes) else stringResource(R.string.no))
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    DetailRow("RSRP / Sinal", sigStr)
    DetailRow("RSRQ / SINR", "${sim.rsrqDb} / ${sim.rssnrDb}")
    DetailRow("RSSI / CQI / ASU", "${sim.rssiDbm} / ${sim.cqi} / ${sim.asuLevel}")
    DetailRow("Timing Advance", if (sim.timingAdvance != "N/A") "${sim.timingAdvance} (${sim.estimatedDistance})" else "N/A")
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    DetailRow("Cell ID (CI/NCI)", sim.cellId)
    DetailRow("eNodeB / Setor", "${sim.eNodeBId} / ${sim.sectorId}")
    DetailRow("TAC / LAC", sim.tacLac)
    DetailRow("PCI / PSC", sim.pci)
    DetailRow("EARFCN / NR-ARFCN", sim.earfcn)
    DetailRow(stringResource(R.string.sim_band_freq), sim.bandInfo)
    if (sim.bandwidthMhz != "N/A") DetailRow(stringResource(R.string.sim_bandwidth), sim.bandwidthMhz)
    if (sim.neighborCells.isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        Text(
            text = stringResource(R.string.sim_neighbors, sim.neighborCells.size),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        sim.neighborCells.forEach { n ->
            Text(n, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (cellInterface != null && cellInterface.ipv4 != "N/A" && sim.isDefaultData) {
        DetailRow("IPv4 Móvel", cellInterface.ipv4)
    }
}

private fun buildSimBadgesText(sim: CellularSimInfo): String {
    val badges = mutableListOf<String>()
    badges.add(if (sim.isEmbedded) "eSIM" else "SIM Físico")
    if (sim.isDefaultData) badges.add("Dados")
    if (sim.isDefaultVoice) badges.add("Voz")
    if (sim.isDefaultSms) badges.add("SMS")
    if (sim.isRoaming) badges.add("Roaming")
    return badges.joinToString(" • ")
}

private fun formatSimReport(sim: CellularSimInfo, cellInterface: InterfaceSnapshot?): String = buildString {
    appendLine("=== ${sim.slotLabel} (${sim.operatorName}) ===")
    appendLine("Tipo: ${buildSimBadgesText(sim)}")
    appendLine("Operadora SIM: ${sim.simOperatorName} | Carrier: ${sim.carrierId}")
    appendLine("MCC/MNC: ${sim.netMccMnc} / ${sim.simMccMnc}")
    appendLine("Rede: ${sim.networkType} (Voz: ${sim.voiceNetworkType})")
    appendLine("Sinal: ${sim.signalDbm} dBm | RSRQ: ${sim.rsrqDb} | SINR: ${sim.rssnrDb} | RSSI: ${sim.rssiDbm} | CQI: ${sim.cqi} | ASU: ${sim.asuLevel}")
    appendLine("TA: ${sim.timingAdvance} (${sim.estimatedDistance})")
    appendLine("Cell ID: ${sim.cellId} | eNodeB: ${sim.eNodeBId} | Setor: ${sim.sectorId} | TAC: ${sim.tacLac}")
    appendLine("PCI: ${sim.pci} | ARFCN: ${sim.earfcn} | Banda: ${sim.bandInfo} | BW: ${sim.bandwidthMhz}")
    if (sim.neighborCells.isNotEmpty()) {
        appendLine("Células vizinhas:")
        sim.neighborCells.forEach { appendLine("  - $it") }
    }
    if (cellInterface != null && cellInterface.ipv4 != "N/A") {
        appendLine("IPv4 Móvel: ${cellInterface.ipv4}")
    }
}

@Composable
fun ExpandableDeviceInfoCard(
    deviceInfo: DeviceFullInfo,
    ipv6LinkLocal: String
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    SectionCard(
        title = stringResource(R.string.net_device_card),
        headerAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (expanded) {
                    IconButton(
                        onClick = { copyText(context, deviceInfo.toPlainTextReport()) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.device_copy_sheet),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(R.string.device_expand_details),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    ) {
        // Basic info always visible
        Column(modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
            DetailRow(stringResource(R.string.net_model), deviceInfo.modelDisplay)
            DetailRow("Android", deviceInfo.androidSummary)
            DetailRow("SoC / CPU", deviceInfo.socSummary)
            DetailRow("RAM", deviceInfo.ramSummary)
            DetailRow(stringResource(R.string.device_battery), deviceInfo.batterySummary)
            DetailRow("IPv6 Link-Local", ipv6LinkLocal)
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                DeviceSubSection(stringResource(R.string.device_sec_hardware), deviceInfo.hardwareRows)
                DeviceSubSection(stringResource(R.string.device_sec_system), deviceInfo.systemRows)
                DeviceSubSection(stringResource(R.string.device_sec_memory), deviceInfo.memoryStorageRows)
                DeviceSubSection(stringResource(R.string.device_sec_battery), deviceInfo.batteryRows)
                DeviceSubSection(stringResource(R.string.device_sec_display), deviceInfo.displayRows)
                DeviceSubSection(stringResource(R.string.device_sec_connectivity), deviceInfo.connectivityRows)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { copyText(context, deviceInfo.toPlainTextReport()) },
                    colors = traceXOutlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.device_copy_sheet), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DeviceSubSection(title: String, rows: List<Pair<String, String>>) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    Text(
        text = title,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
    rows.forEach { (k, v) -> DetailRow(k, v) }
}

@Composable
fun StatusHubTabContent(
    statusSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    brServices: List<DowndetectorService>,
    globalServices: List<DowndetectorService>,
    ddUpdatedAt: String,
    ddLoading: Boolean,
    cloudStatuses: List<CloudApiStatusItem>,
    dnsProbes: List<DnsBackboneProbeItem>,
    customSites: List<String>,
    customSiteResults: List<CustomSiteStatusItem>,
    extraStatusLoading: Boolean,
    details: FullNetworkDetails?,
    onRefreshStatus: () -> Unit,
    onSelectService: (DowndetectorService) -> Unit,
    onAddCustomSite: (String) -> Unit,
    onRemoveCustomSite: (String) -> Unit
) {
    val context = LocalContext.current
    var newSiteInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Sub-options inside Status + Manual Refresh Icon
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Downdetector",
                    stringResource(R.string.status_tab_cloud),
                    stringResource(R.string.status_tab_dns),
                    stringResource(R.string.status_tab_mysites),
                    stringResource(R.string.status_tab_local)
                ).forEachIndexed { idx, label ->
                    FilterChip(
                        selected = statusSubTab == idx,
                        onClick = { onSelectSubTab(idx) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = traceXFilterChipColors()
                    )
                }
            }
            IconButton(onClick = onRefreshStatus, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh), tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (ddLoading || extraStatusLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
        }

        when (statusSubTab) {
            0 -> {
                var livePageTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
                livePageTarget?.let { (pageTitle, pageUrl) ->
                    DowndetectorLivePageDialog(
                        title = pageTitle,
                        url = pageUrl,
                        onDismiss = { livePageTarget = null }
                    )
                }
                // Split Downdetector: Top = 8 Brasil services, Bottom = 8 Global services + real page viewer
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = stringResource(R.string.v144_dd_live_notice),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    item {
                        SplitDowndetectorHalf(
                            title = stringResource(R.string.dd_split_brasil),
                            updatedAt = ddUpdatedAt,
                            services = brServices.take(8),
                            onSelectService = onSelectService,
                            onOpenSite = {
                                livePageTarget = "Downdetector Brasil" to "https://downdetector.com.br/"
                            }
                        )
                    }
                    item {
                        SplitDowndetectorHalf(
                            title = stringResource(R.string.dd_split_global),
                            updatedAt = ddUpdatedAt,
                            services = globalServices.take(8),
                            onSelectService = onSelectService,
                            onOpenSite = {
                                livePageTarget = "Downdetector Global" to "https://downdetector.com/"
                            }
                        )
                    }
                }
            }

            1 -> {
                // Cloud & APIs Official Statuspage v2
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cloudStatuses, key = { it.name }) { item ->
                        val col = when {
                            item.statusLevel >= 2 -> StatusRed
                            item.statusLevel == 1 -> StatusAmber
                            else -> StatusGreen
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, if (item.statusLevel > 0) col.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(item.statusPageUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(col))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(item.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = item.latencyMs?.let { "${it} ms" } ?: "--",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = col,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            2 -> {
                // DNS & Backbone real-time probes
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dnsProbes, key = { "${it.host}:${it.port}" }) { item ->
                        val col = when {
                            !item.reachable -> StatusRed
                            (item.latencyMs ?: 999L) < 50L -> StatusGreen
                            (item.latencyMs ?: 999L) < 120L -> StatusAmber
                            else -> StatusRed
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(col))
                                Column {
                                    Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("${item.host}:${item.port}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                text = if (item.reachable && item.latencyMs != null) "${item.latencyMs} ms" else "Offline",
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = col
                            )
                        }
                    }
                }
            }

            3 -> {
                // Custom User Sites monitor
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSiteInput,
                            onValueChange = { newSiteInput = sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.status_add_site_hint)) },
                            singleLine = true,
                            keyboardOptions = uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val clean = sanitizeHostInput(newSiteInput)
                                if (clean.isNotBlank()) {
                                    onAddCustomSite(clean)
                                    newSiteInput = ""
                                }
                            },
                            colors = traceXPrimaryButtonColors()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(customSites, key = { it }) { url ->
                            val res = customSiteResults.firstOrNull {
                                it.url.equals(url, ignoreCase = true) ||
                                    it.url.equals("https://$url", ignoreCase = true)
                            }
                            val col = when {
                                res == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                res.reachable -> StatusGreen
                                else -> StatusRed
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(col))
                                    Column {
                                        Text(url, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = when {
                                                res == null -> stringResource(R.string.wv_running)
                                                res.reachable -> "HTTP ${res.httpCode} • ${res.latencyMs} ms"
                                                else -> res.error.ifBlank { "HTTP ${res.httpCode ?: "--"}" }
                                            },
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = col
                                        )
                                    }
                                }
                                IconButton(onClick = { onRemoveCustomSite(url) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Local Network Health
                val d = details
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SectionCard(stringResource(R.string.status_tab_local)) {
                            DetailRow(stringResource(R.string.net_transport), d?.activeTransport ?: "--")
                            DetailRow("Wi-Fi SSID", d?.wifiSsid ?: "N/A")
                            DetailRow("Wi-Fi Sinal", if ((d?.wifiRssi ?: -127) in -115..-15) "${d?.wifiRssi} dBm" else "N/A")
                            DetailRow("Gateway LAN", d?.wifiInterface?.gateway ?: "N/A")
                            DetailRow("DNS Ativo", d?.wifiInterface?.dnsServers?.joinToString(", ")?.ifBlank { "N/A" } ?: "N/A")
                            DetailRow("VPN", if (d?.vpnInterface?.isActive == true) "Ativa (${d.vpnInterface.ipv4})" else "Inativa")
                            DetailRow(stringResource(R.string.net_external_v4), d?.externalIpv4 ?: "N/A")
                            DetailRow(stringResource(R.string.net_external_v6), d?.externalIpv6 ?: "N/A")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitDowndetectorHalf(
    title: String,
    updatedAt: String,
    services: List<DowndetectorService>,
    onSelectService: (DowndetectorService) -> Unit,
    onOpenSite: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text("● $updatedAt", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpenSite) {
                Text(stringResource(R.string.dd_open_official), fontSize = 11.sp)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(182.dp),
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(services, key = { "${it.region}_${it.slug}" }) { svc ->
                val sparkColor = when {
                    svc.statusLevel >= 2 -> StatusRed
                    svc.statusLevel == 1 -> StatusAmber
                    else -> MaterialTheme.colorScheme.primary
                }
                val borderColor = when {
                    svc.statusLevel >= 2 -> StatusRed.copy(alpha = 0.85f)
                    svc.statusLevel == 1 -> StatusAmber.copy(alpha = 0.70f)
                    else -> MaterialTheme.colorScheme.outline
                }
                Column(
                    modifier = Modifier
                        .height(86.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(if (svc.statusLevel > 0) 1.3.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                        .clickable { onSelectService(svc) }
                        .padding(7.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = svc.name,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (svc.statusLevel > 0) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(sparkColor))
                        }
                    }
                    if (svc.ageLabel.isNotBlank()) {
                        Text(svc.ageLabel, fontSize = 8.sp, color = sparkColor, fontWeight = FontWeight.Bold, maxLines = 1)
                    } else if (svc.latencyMs != null) {
                        Text("${svc.latencyMs}ms", fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(svc.badgeColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(svc.shortCode, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 8.5.sp)
                        }
                        SparklineChart(
                            points = svc.points,
                            lineColor = sparkColor,
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("TraceX", text))
    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
}
