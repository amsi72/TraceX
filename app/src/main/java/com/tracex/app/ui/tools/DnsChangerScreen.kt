package com.tracex.app.ui.tools

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.tracex.app.R
import com.tracex.app.engine.DnsBenchmarkItem
import com.tracex.app.engine.DnsToolsEngine
import com.tracex.app.engine.DnsVpnService
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun DnsChangerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var primaryDns by remember { mutableStateOf("1.1.1.1") }
    var secondaryDns by remember { mutableStateOf("1.0.0.1") }
    var vpnActive by remember { mutableStateOf(false) }
    var benchmarkResults by remember { mutableStateOf<List<DnsBenchmarkItem>>(emptyList()) }
    var benchmarking by remember { mutableStateOf(false) }

    fun startVpnService() {
        val intent = Intent(context, DnsVpnService::class.java).apply {
            putExtra(DnsVpnService.EXTRA_PRIMARY_DNS, primaryDns.trim())
            putExtra(DnsVpnService.EXTRA_SECONDARY_DNS, secondaryDns.trim())
        }
        context.startService(intent)
        vpnActive = true
    }

    val vpnPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            startVpnService()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_dns_changer), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Usa VPN local apenas para alterar os servidores DNS do aparelho, sem enviar tráfego para servidores externos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = primaryDns,
                    onValueChange = { primaryDns = it },
                    label = { Text("DNS Primário") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = secondaryDns,
                    onValueChange = { secondaryDns = it },
                    label = { Text("DNS Secundário") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (vpnActive) {
                            context.startService(Intent(context, DnsVpnService::class.java).apply {
                                action = DnsVpnService.ACTION_STOP
                            })
                            vpnActive = false
                        } else {
                            val prep = VpnService.prepare(context)
                            if (prep != null) {
                                vpnPermLauncher.launch(prep)
                            } else {
                                startVpnService()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (vpnActive) stringResource(R.string.action_stop) else stringResource(R.string.action_start))
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            benchmarking = true
                            benchmarkResults = DnsToolsEngine.benchmarkDnsServers()
                            benchmarking = false
                        }
                    },
                    enabled = !benchmarking,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (benchmarking) "Testando…" else "Testar DNS")
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val listToDisplay = if (benchmarkResults.isNotEmpty()) {
                    benchmarkResults
                } else {
                    DnsToolsEngine.publicDnsServers.map { DnsBenchmarkItem(it.first, it.second, it.third, null) }
                }
                items(listToDisplay, key = { it.primaryIp }) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                primaryDns = item.primaryIp
                                secondaryDns = item.secondaryIp
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(item.name, fontWeight = FontWeight.Bold)
                                Text("${item.primaryIp} / ${item.secondaryIp}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = item.latencyMs?.let { "$it ms" } ?: "--",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
