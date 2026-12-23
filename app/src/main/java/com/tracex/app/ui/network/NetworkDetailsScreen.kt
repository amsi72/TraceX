package com.tracex.app.ui.network

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.tracex.app.R
import com.tracex.app.engine.FullNetworkDetails
import com.tracex.app.engine.InterfaceSnapshot
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXTopBar
import kotlinx.coroutines.launch

@Composable
fun NetworkDetailsScreen(onBack: () -> Unit, onOpenRouter: (String) -> Unit) {
    val context = LocalContext.current
    val engine = remember { NetworkInfoEngine(context) }
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<FullNetworkDetails?>(null) }
    var extV4 by remember { mutableStateOf("N/A") }
    var extV6 by remember { mutableStateOf("N/A") }

    fun reload(fetchExt: Boolean) {
        scope.launch {
            val d = engine.collectDetails(includeExternalIp = fetchExt)
            details = d
            if (fetchExt) {
                extV4 = d.externalIpv4
                extV6 = d.externalIpv6
            }
        }
    }

    LaunchedEffect(Unit) { reload(true) }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_network_details),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { reload(true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        val d = details
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard("CONEXÃO ATIVA") {
                    DetailRow("Transporte", d?.activeTransport ?: "--")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("IP Externo (IPv4): $extV4", fontSize = 13.sp)
                        TextButton(onClick = { scope.launch { extV4 = engine.fetchExternalIp(false) } }) {
                            Text("Atualizar")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("IP Externo (IPv6): $extV6", fontSize = 13.sp)
                        TextButton(onClick = { scope.launch { extV6 = engine.fetchExternalIp(true) } }) {
                            Text("Atualizar")
                        }
                    }
                }
            }

            if (d != null) {
                item {
                    InterfaceCard(
                        title = "VPN",
                        snap = d.vpnInterface,
                        onOpenSettings = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    )
                }
                item {
                    InterfaceCard(
                        title = "WI-FI",
                        snap = d.wifiInterface,
                        onOpenSettings = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    ) {
                        DetailRow("SSID", d.wifiSsid)
                        DetailRow("BSSID", d.wifiBssid)
                        DetailRow("Fabricante", d.wifiVendor)
                        DetailRow("Canal / Freq.", "${d.wifiChannel} (${d.wifiFreqMhz} MHz)")
                        DetailRow("Padrão Wi-Fi", d.wifiStandard)
                        DetailRow("Velocidade (Down / Up)", "${d.wifiLinkDownMbps} / ${d.wifiLinkUpMbps} Mbps")
                        DetailRow("Máx. Suportada (Down / Up)", "${d.wifiMaxDownMbps} / ${d.wifiMaxUpMbps} Mbps")
                        DetailRow("Sinal", "${d.wifiRssi} dBm")
                        DetailRow("Servidor DHCP", d.dhcpServer)
                        DetailRow("Lease DHCP", NetworkInfoEngine.formatLease(d.dhcpLeaseSeconds))
                        if (d.wifiInterface.gateway != "N/A") {
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = { onOpenRouter(d.wifiInterface.gateway) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Abrir Roteador (${d.wifiInterface.gateway})")
                            }
                        }
                    }
                }
                item {
                    InterfaceCard(
                        title = "DADOS MÓVEIS",
                        snap = d.cellInterface,
                        onOpenSettings = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    ) {
                        d.cellularSims.forEach { sim ->
                            Spacer(Modifier.height(6.dp))
                            Text(sim.slotLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                            DetailRow("Operadora / SIM", "${sim.operatorName} / ${sim.simOperatorName}")
                            DetailRow("SIM MCC/MNC", sim.simMccMnc)
                            DetailRow("Rede MCC/MNC", sim.netMccMnc)
                            DetailRow("Tipo / Estado", "${sim.networkType} • ${sim.dataState}")
                            DetailRow("Roaming", if (sim.isRoaming) "Sim" else "Não")
                            DetailRow("Sinal / Cell / PCI", "${sim.signalDbm} dBm • CID ${sim.cellId} • PCI ${sim.pci}")
                        }
                    }
                }
                item {
                    SectionCard("TABELA DE ROTEAMENTO") {
                        if (d.routingEntries.isEmpty()) Text("Sem rotas visíveis.", fontSize = 12.sp)
                        else d.routingEntries.forEach { r ->
                            Text(r, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
                item {
                    SectionCard("CONEXÕES ATIVAS") {
                        d.activeSockets.forEach { s ->
                            Text(s, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InterfaceCard(
    title: String,
    snap: InterfaceSnapshot,
    onOpenSettings: () -> Unit,
    extra: @Composable () -> Unit = {}
) {
    SectionCard(title = title, headerAction = {
        OutlinedButton(onClick = onOpenSettings) { Text("Configurações", fontSize = 11.sp) }
    }) {
        DetailRow("Status", if (snap.isActive) "Ativa" else "Inativa")
        DetailRow("IPv4", snap.ipv4)
        DetailRow("Máscara", snap.subnetMask)
        DetailRow("Gateway", snap.gateway)
        DetailRow("DNS", if (snap.dnsServers.isEmpty()) "N/A" else snap.dnsServers.joinToString(", "))
        DetailRow("IPv6", snap.ipv6)
        DetailRow("Proxy HTTP", snap.httpProxy)
        extra()
    }
}

@Composable
fun SectionCard(
    title: String,
    headerAction: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            headerAction()
        }
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
