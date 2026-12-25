package com.tracex.app.ui.tools

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.AppUsageEntry
import com.tracex.app.engine.DnsBenchmarkItem
import com.tracex.app.engine.DnsToolsEngine
import com.tracex.app.engine.DnsVpnService
import com.tracex.app.engine.Iperf3Engine
import com.tracex.app.engine.NetStatsEngine
import com.tracex.app.engine.ToolsEngine
import com.tracex.app.engine.WebCrawlerEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun DnsToolsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var domain by remember { mutableStateOf(TargetHostHolder.consume("cloudflare.com")) }
    var mode by remember { mutableStateOf("Lookup") }
    var recordType by remember { mutableStateOf("A") }
    var output by remember { mutableStateOf<List<String>>(emptyList()) }
    var dns1 by remember { mutableStateOf("1.1.1.1") }
    var dns2 by remember { mutableStateOf("8.8.8.8") }
    var benchmarks by remember { mutableStateOf<List<DnsBenchmarkItem>>(emptyList()) }
    var benchmarking by remember { mutableStateOf(false) }

    val vpnRunning by DnsVpnService.isRunningFlow.collectAsState()
    var runningQuery by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Lookup", "Audit", "DMARC", "Propag.", "Reput.", "Whois", "Changer").forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        colors = traceXFilterChipColors(),
                        onClick = { mode = m },
                        label = { Text(m) }
                    )
                }
            }
            if (mode == "Changer") {
                OutlinedTextField(
                    value = dns1,
                    onValueChange = { dns1 = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text("DNS 1") },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dns2,
                    onValueChange = { dns2 = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text("DNS 2") },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (vpnRunning) {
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
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (vpnRunning) stringResource(R.string.dns_vpn_disable)
                        else stringResource(R.string.dns_vpn_enable)
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            benchmarking = true
                            benchmarks = DnsToolsEngine.benchmarkDnsServers()
                            benchmarking = false
                        }
                    },
                    enabled = !benchmarking,
                    colors = traceXOutlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (benchmarking) stringResource(R.string.dns_benchmarking)
                        else stringResource(R.string.dns_benchmark)
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(benchmarks) { item ->
                        SectionCard("${item.name} (${item.primaryIp})") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        dns1 = item.primaryIp
                                        dns2 = item.secondaryIp
                                    }
                            ) {
                                DetailRow(
                                    item.secondaryIp,
                                    item.latencyMs?.let { "%.1f ms".format(it) } ?: "Timeout"
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.dns_domain)) },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mode == "Lookup" || mode == "Propag.") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("A", "AAAA", "CNAME", "MX", "TXT", "NS", "SOA").forEach { t ->
                            FilterChip(
                                selected = recordType == t,
                                colors = traceXFilterChipColors(),
                                onClick = { recordType = t },
                                label = { Text(t) }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            runningQuery = true
                            output = when (mode) {
                                "Audit" -> DnsToolsEngine.dnsAudit(domain).lines()
                                "DMARC" -> DnsToolsEngine.dmarcLookup(domain)
                                "Propag." -> DnsToolsEngine.propagationCheck(domain, recordType).map { "${it.first}: ${it.second}" }
                                "Reput." -> DnsToolsEngine.reputationCheck(domain)
                                "Whois" -> ToolsEngine.whoisQuery(domain).lines()
                                else -> DnsToolsEngine.dohLookup(domain, recordType)
                            }
                            runningQuery = false
                        }
                    },
                    enabled = !runningQuery,
                    colors = traceXPrimaryButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.dns_run, mode)) }
                if (runningQuery) {
                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun WhoisScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(TargetHostHolder.consume("github.com")) }
    var rawText by remember { mutableStateOf("") }
    var checkedTarget by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val annotatedWhois = remember(rawText, primaryColor) {
        if (rawText.isBlank()) return@remember androidx.compose.ui.text.AnnotatedString("")
        val pattern = Regex("""(https?://[^\s,]+|[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,})""")
        androidx.compose.ui.text.buildAnnotatedString {
            var last = 0
            pattern.findAll(rawText).forEach { m ->
                if (m.range.first > last) append(rawText.substring(last, m.range.first))
                val token = m.value
                val targetUrl = if (token.startsWith("http")) token else "mailto:$token"
                pushStringAnnotation(tag = "LINK", annotation = targetUrl)
                pushStyle(
                    androidx.compose.ui.text.SpanStyle(
                        color = primaryColor,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                    )
                )
                append(token)
                pop()
                pop()
                last = m.range.last + 1
            }
            if (last < rawText.length) append(rawText.substring(last))
        }
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_whois),
                onBack = onBack,
                actions = {
                    if (rawText.isNotBlank()) {
                        androidx.compose.material3.IconButton(onClick = {
                            runCatching {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "WHOIS $checkedTarget")
                                    putExtra(Intent.EXTRA_TEXT, rawText)
                                }
                                context.startActivity(Intent.createChooser(send, checkedTarget).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Default.Share,
                                contentDescription = stringResource(R.string.tl2_whois_share)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = com.tracex.app.ui.components.sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.ip_or_domain)) },
                    singleLine = true,
                    keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                androidx.compose.material3.TextButton(
                    enabled = !loading,
                    onClick = {
                        val t = query.trim()
                        if (t.isNotBlank()) {
                            checkedTarget = t
                            scope.launch {
                                loading = true
                                rawText = ToolsEngine.whoisQuery(t)
                                loading = false
                            }
                        }
                    }
                ) {
                    Text("WHOIS", fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = primaryColor)
                }
            }
            if (loading) {
                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (checkedTarget.isNotBlank()) {
                Text(
                    text = stringResource(R.string.tl2_whois_header, checkedTarget),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 13.sp,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (rawText.isNotBlank()) {
                androidx.compose.foundation.text.selection.SelectionContainer(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            androidx.compose.material3.MaterialTheme.colorScheme.surface,
                            androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            androidx.compose.material3.MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        androidx.compose.foundation.text.ClickableText(
                            text = annotatedWhois,
                            style = androidx.compose.ui.text.TextStyle(
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            ),
                            onClick = { offset ->
                                annotatedWhois.getStringAnnotations("LINK", offset, offset).firstOrNull()?.let { ann ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ann.item)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IpCalcScreen(onBack: () -> Unit) {
    var cidr by remember { mutableStateOf("192.168.1.10/24") }
    val result = ToolsEngine.calculateSubnet(cidr)

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_ip_calc), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = cidr,
                onValueChange = { cidr = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text("IP/CIDR") },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            SectionCard(stringResource(R.string.subnet_calc_title)) {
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
    var loading by remember { mutableStateOf(false) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_web_crawler), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text("URL") },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        links = WebCrawlerEngine.extractLinks(url)
                        loading = false
                    }
                },
                enabled = !loading,
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.web_crawler_action)) }
            if (loading) {
                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            TerminalOutputBox(lines = links, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun Iperf3Screen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("ping.online.net") }
    var port by remember { mutableStateOf("5201") }
    var proto by remember { mutableStateOf("TCP") }
    var job by remember { mutableStateOf<Job?>(null) }
    val lines = remember { mutableStateListOf<String>() }
    val mbpsSamples = remember { mutableStateListOf<Double>() }
    val mbpsRegex = remember { Regex("""([0-9.,]+)\s+Mbps""") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_iperf3), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Online.net" to "ping.online.net",
                    "Bouygues" to "bouygues.iperf.fr",
                    "UzTelecom" to "speedtest.uztelecom.uz"
                ).forEach { (lbl, srv) ->
                    FilterChip(
                        selected = host == srv,
                        onClick = { host = srv; port = "5201" },
                        label = { Text(lbl) },
                        colors = traceXFilterChipColors()
                    )
                }
            }
            OutlinedTextField(
                value = host,
                onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text(stringResource(R.string.iperf_server)) },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = com.tracex.app.ui.components.sanitizeHostInput(it) },
                label = { Text(stringResource(R.string.iperf_port)) },
                singleLine = true,
                keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("TCP", "UDP").forEach { p ->
                    FilterChip(
                        selected = proto == p,
                        colors = traceXFilterChipColors(),
                        onClick = { proto = p },
                        label = { Text(p) }
                    )
                }
            }
            Button(
                onClick = {
                    if (job?.isActive == true) {
                        job?.cancel()
                    } else {
                        lines.clear()
                        mbpsSamples.clear()
                        job = scope.launch {
                            Iperf3Engine.runThroughputTest(
                                host = host,
                                port = port.toIntOrNull() ?: 5201,
                                durationSec = 5,
                                udp = proto == "UDP"
                            ).collect { line ->
                                lines.add(line)
                                mbpsRegex.find(line)?.groupValues?.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()?.let { v ->
                                    mbpsSamples.add(v)
                                }
                            }
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (job?.isActive == true) stringResource(R.string.stop)
                    else stringResource(R.string.iperf_start, proto)
                )
            }
            if (mbpsSamples.isNotEmpty()) {
                com.tracex.app.ui.components.PingLineChart(
                    samples = mbpsSamples.toList(),
                    averageLine = mbpsSamples.average(),
                    unitLabel = "Mbps",
                    height = 120.dp
                )
            }
            TerminalOutputBox(lines = lines, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun NetStatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val engine = remember { NetStatsEngine(context) }
    var apps by remember { mutableStateOf<List<AppUsageEntry>>(emptyList()) }
    var permTick by remember { mutableStateOf(0) }
    var loadingApps by remember { mutableStateOf(false) }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val hasPerm = remember(permTick) { engine.hasUsagePermission() }
    var selectedDays by remember { mutableStateOf(5) }
    var sortCol by remember { mutableStateOf("RX") } // APP, RX, TX
    var total by remember { mutableStateOf(engine.getTotalTrafficBytes()) }
    var rxKbps by remember { mutableStateOf(0.0) }
    var txKbps by remember { mutableStateOf(0.0) }
    val liveKbps = remember { mutableStateListOf<Double>() }

    LaunchedEffect(hasPerm, selectedDays, permTick) {
        if (hasPerm) {
            loadingApps = true
            apps = engine.queryTopApps(days = selectedDays)
            loadingApps = false
        }
    }

    LaunchedEffect(Unit) {
        var prev = engine.getTotalTrafficBytes()
        while (true) {
            kotlinx.coroutines.delay(1000L)
            val now = engine.getTotalTrafficBytes()
            total = now
            val dRx = (now.first - prev.first).coerceAtLeast(0L)
            val dTx = (now.second - prev.second).coerceAtLeast(0L)
            rxKbps = dRx / 1024.0
            txKbps = dTx / 1024.0
            liveKbps.add(rxKbps + txKbps)
            if (liveKbps.size > 36) liveKbps.removeAt(0)
            prev = now
        }
    }

    val sortedApps = remember(apps, sortCol) {
        when (sortCol) {
            "APP" -> apps.sortedBy { it.appName.lowercase() }
            "TX" -> apps.sortedByDescending { it.txBytes }
            else -> apps.sortedByDescending { it.rxBytes }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_net_stats), onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.netstats_boot_title)) {
                    com.tracex.app.ui.components.PingLineChart(
                        samples = liveKbps.toList(),
                        unitLabel = "KB/s",
                        height = 130.dp
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("↓ %.1f KB/s".format(rxKbps), color = com.tracex.app.ui.theme.StatusGreen)
                        Text("↑ %.1f KB/s".format(txKbps), color = com.tracex.app.ui.theme.StatusOrange)
                    }
                    DetailRow(stringResource(R.string.netstats_rx), "%.2f MB".format(total.first / 1_048_576.0))
                    DetailRow(stringResource(R.string.netstats_tx), "%.2f MB".format(total.second / 1_048_576.0))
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
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.netstats_grant)) }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1 to "24h", 5 to "5d", 7 to "7d", 30 to "30d").forEach { (d, lbl) ->
                            FilterChip(
                                selected = selectedDays == d,
                                onClick = { selectedDays = d },
                                label = { Text(lbl) },
                                colors = traceXFilterChipColors()
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("APP" to stringResource(R.string.netstats_col_app), "RX" to stringResource(R.string.netstats_col_rx), "TX" to stringResource(R.string.netstats_col_tx)).forEach { (key, lbl) ->
                            FilterChip(
                                selected = sortCol == key,
                                onClick = { sortCol = key },
                                label = { Text(lbl) },
                                colors = traceXFilterChipColors()
                            )
                        }
                    }
                }
                if (loadingApps) {
                    item { androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }
                items(sortedApps, key = { "${it.uid}_${it.packageName}" }) { app ->
                    val iconBmp = remember(app.packageName) {
                        runCatching {
                            val dr = context.packageManager.getApplicationIcon(app.packageName)
                            val bmp = android.graphics.Bitmap.createBitmap(72, 72, android.graphics.Bitmap.Config.ARGB_8888)
                            val c = android.graphics.Canvas(bmp)
                            dr.setBounds(0, 0, 72, 72)
                            dr.draw(c)
                            bmp
                        }.getOrNull()
                    }
                    SectionCard(app.appName) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            if (iconBmp != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = iconBmp.asImageBitmap(),
                                    contentDescription = app.appName,
                                    modifier = Modifier.padding(2.dp).size(36.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                DetailRow(stringResource(R.string.netstats_col_rx), formatBytesHuman(app.rxBytes))
                                DetailRow(stringResource(R.string.netstats_col_tx), formatBytesHuman(app.txBytes))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytesHuman(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
