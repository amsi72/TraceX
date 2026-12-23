package com.tracex.app.ui.tools

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.AppUsageEntry
import com.tracex.app.engine.DnsToolsEngine
import com.tracex.app.engine.DnsVpnService
import com.tracex.app.engine.Iperf3Engine
import com.tracex.app.engine.NetStatsEngine
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.WebCrawlerEngine
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import kotlinx.coroutines.launch

@Composable
fun DnsToolsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var domain by remember { mutableStateOf("cloudflare.com") }
    var mode by remember { mutableStateOf("Lookup") }
    var recordType by remember { mutableStateOf("A") }
    var output by remember { mutableStateOf<List<String>>(emptyList()) }
    var dns1 by remember { mutableStateOf("1.1.1.1") }
    var dns2 by remember { mutableStateOf("8.8.8.8") }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val intent = Intent(context, DnsVpnService::class.java)
                .putExtra(DnsVpnService.EXTRA_DNS_1, dns1)
                .putExtra(DnsVpnService.EXTRA_DNS_2, dns2)
            context.startService(intent)
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_dns_tools), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Lookup", "Audit", "DMARC", "Propag.", "Changer").forEach { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                }
            }
            if (mode == "Changer") {
                OutlinedTextField(value = dns1, onValueChange = { dns1 = it }, label = { Text("DNS 1") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dns2, onValueChange = { dns2 = it }, label = { Text("DNS 2") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (DnsVpnService.isRunning) {
                            context.startService(Intent(context, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
                        } else {
                            val prep = VpnService.prepare(context)
                            if (prep != null) vpnLauncher.launch(prep)
                            else context.startService(
                                Intent(context, DnsVpnService::class.java)
                                    .putExtra(DnsVpnService.EXTRA_DNS_1, dns1)
                                    .putExtra(DnsVpnService.EXTRA_DNS_2, dns2)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (DnsVpnService.isRunning) "Desativar DNS Local" else "Ativar DNS Local (VPN)") }
            } else {
                OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Domínio") }, modifier = Modifier.fillMaxWidth())
                if (mode == "Lookup") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("A", "AAAA", "MX", "TXT", "NS", "SOA").forEach { t ->
                            FilterChip(selected = recordType == t, onClick = { recordType = t }, label = { Text(t) })
                        }
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            output = when (mode) {
                                "Audit" -> DnsToolsEngine.dnsAudit(domain).lines()
                                "DMARC" -> DnsToolsEngine.dmarcLookup(domain)
                                "Propag." -> DnsToolsEngine.propagationCheck(domain, recordType).map { "${it.first}: ${it.second}" }
                                else -> DnsToolsEngine.dohLookup(domain, recordType)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Executar $mode") }
                TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun WhoisScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("github.com") }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_whois), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Domínio ou IP") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { scope.launch { lines = ToolsEngine.whoisQuery(query).lines() } }, modifier = Modifier.fillMaxWidth()) {
                Text("Consultar Whois")
            }
            TerminalOutputBox(lines = lines, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun IpCalcScreen(onBack: () -> Unit) {
    var cidr by remember { mutableStateOf("192.168.1.10/24") }
    val result = ToolsEngine.calculateSubnet(cidr)

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ip_calc), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = cidr, onValueChange = { cidr = it }, label = { Text("IP/CIDR") }, modifier = Modifier.fillMaxWidth())
            SectionCard("CÁLCULO DE SUB-REDE") {
                result.forEach { (k, v) -> DetailRow(k, v) }
            }
        }
    }
}

@Composable
fun WebCrawlerScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("https://example.com") }
    var links by remember { mutableStateOf<List<String>>(emptyList()) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_web_crawler), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { scope.launch { links = WebCrawlerEngine.extractLinks(url) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Extrair Links")
            }
            TerminalOutputBox(lines = links, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun Iperf3Screen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("192.168.1.1") }
    var port by remember { mutableStateOf("5201") }
    val lines = remember { mutableStateListOf<String>() }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_iperf3), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Servidor iPerf3") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Porta") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    lines.clear()
                    scope.launch {
                        Iperf3Engine.runTcpThroughputTest(host, port.toIntOrNull() ?: 5201).collect { lines.add(it) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Iniciar Teste TCP") }
            TerminalOutputBox(lines = lines, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun NetStatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { NetStatsEngine(context) }
    var apps by remember { mutableStateOf<List<AppUsageEntry>>(emptyList()) }
    val hasPerm = engine.hasUsagePermission()
    val total = engine.getTotalTrafficBytes()

    LaunchedEffect(hasPerm) {
        if (hasPerm) apps = engine.queryTopAppsLast24h()
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_net_stats), onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SectionCard("TRÁFEGO TOTAL DESDE O BOOT") {
                    DetailRow("Recebido (RX)", "%.2f MB".format(total.first / 1_048_576.0))
                    DetailRow("Enviado (TX)", "%.2f MB".format(total.second / 1_048_576.0))
                }
            }
            if (!hasPerm) {
                item {
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Conceder Acesso ao Uso de Dados") }
                }
            } else {
                items(apps) { app ->
                    SectionCard(app.appName) {
                        DetailRow("RX / TX (24h)", "%.2f MB / %.2f MB".format(app.rxBytes / 1_048_576.0, app.txBytes / 1_048_576.0))
                    }
                }
            }
        }
    }
}
