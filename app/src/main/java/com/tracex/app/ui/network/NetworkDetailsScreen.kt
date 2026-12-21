package com.tracex.app.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.tracex.app.R
import com.tracex.app.engine.NetworkDetailsModel
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun NetworkDetailsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<NetworkDetailsModel?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            loading = true
            details = NetworkInfoEngine.loadDetails(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.tool_network_details),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { reload() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (loading && details == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
        } else {
            val d = details ?: return@Scaffold
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfoCard(
                    title = "IP & Roteamento",
                    rows = listOf(
                        "Transporte" to d.transportType,
                        "IPv4 Local" to d.localIpv4,
                        "IPv6 Local" to d.localIpv6,
                        "IP Público" to d.publicIp,
                        "Gateway" to d.gateway,
                        "Máscara" to d.subnetMask,
                        "Servidor DHCP" to d.dhcpServer,
                        "Lease DHCP" to d.dhcpLeaseFormatted,
                        "DNS" to if (d.dnsServers.isEmpty()) "--" else d.dnsServers.joinToString(", ")
                    )
                )

                InfoCard(
                    title = "Wi-Fi Ativo",
                    rows = listOf(
                        "SSID" to d.ssid,
                        "BSSID" to d.bssid,
                        "Fabricante" to d.vendor,
                        "Padrão" to d.wifiStandard,
                        "Sinal" to (d.rssiDbm?.let { "$it dBm" } ?: "--"),
                        "Frequência" to (d.frequencyMhz?.let { "$it MHz" } ?: "--"),
                        "Velocidade" to (d.linkSpeedMbps?.let { "$it Mbps" } ?: "--")
                    )
                )

                d.simCards.forEach { sim ->
                    InfoCard(
                        title = "SIM ${sim.slotIndex} — ${sim.carrierName}",
                        rows = listOf(
                            "Rede" to sim.networkType,
                            "Sinal (RSRP)" to (sim.dbm?.let { "$it dBm" } ?: "--"),
                            "Qualidade (RSRQ)" to (sim.rsrqDb?.let { "$it dB" } ?: "--"),
                            "ID da Célula" to sim.cellId,
                            "PCI" to sim.pci,
                            "EARFCN / NRARFCN" to sim.earfcn
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, rows: List<Pair<String, String>>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            rows.forEach { (k, v) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = k,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = v,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
