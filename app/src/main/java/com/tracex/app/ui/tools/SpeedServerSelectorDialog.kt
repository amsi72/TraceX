package com.tracex.app.ui.tools

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tracex.app.R
import com.tracex.app.engine.SpeedProvider
import com.tracex.app.engine.SpeedServerOption
import com.tracex.app.engine.SpeedTestEngine
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun SpeedServerSelectorDialog(
    servers: List<SpeedServerOption>,
    selectedServer: SpeedServerOption,
    onUpdateServers: (List<SpeedServerOption>) -> Unit,
    onSelect: (SpeedServerOption) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filterProvider by remember { mutableStateOf<SpeedProvider?>(null) }
    var filterCountry by remember { mutableStateOf("") }
    var filterState by remember { mutableStateOf("") }
    var filterCity by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val countries = remember(servers, filterProvider) {
        servers
            .filter { filterProvider == null || it.provider == filterProvider }
            .map { it.country }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val states = remember(servers, filterProvider, filterCountry) {
        servers
            .filter { (filterProvider == null || it.provider == filterProvider) && (filterCountry.isBlank() || it.country == filterCountry) }
            .map { it.state }.filter { it.isNotBlank() && it != "—" }.distinct().sorted()
    }
    val cities = remember(servers, filterProvider, filterCountry, filterState) {
        servers
            .filter {
                (filterProvider == null || it.provider == filterProvider) &&
                    (filterCountry.isBlank() || it.country == filterCountry) &&
                    (filterState.isBlank() || it.state == filterState)
            }
            .map { it.city }.filter { it.isNotBlank() && it != "—" }.distinct().sorted()
    }

    val filtered = remember(servers, query, filterProvider, filterCountry, filterState, filterCity) {
        servers.filter { s ->
            (filterProvider == null || s.provider == filterProvider) &&
                (filterCountry.isBlank() || s.country == filterCountry) &&
                (filterState.isBlank() || s.state == filterState) &&
                (filterCity.isBlank() || s.city == filterCity) &&
                (query.isBlank() ||
                    s.name.contains(query, true) ||
                    s.city.contains(query, true) ||
                    s.state.contains(query, true) ||
                    s.country.contains(query, true))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(top = 24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.v144_speed_server_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.v144_speed_search_hint), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                // Provider chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val providerItems = listOf(
                        null to stringResource(R.string.v144_speed_all),
                        SpeedProvider.AUTO to stringResource(R.string.v144_speed_provider_auto),
                        SpeedProvider.CLOUDFLARE to stringResource(R.string.v144_speed_provider_cf),
                        SpeedProvider.MLAB to stringResource(R.string.v144_speed_provider_mlab),
                        SpeedProvider.FAST_COM to stringResource(R.string.v144_speed_provider_fast),
                        SpeedProvider.SPEEDTEST_WEB to stringResource(R.string.v144_speed_provider_ookla),
                        SpeedProvider.MIRRORS to stringResource(R.string.v144_speed_provider_mirrors)
                    )
                    providerItems.forEach { (prov, lbl) ->
                        FilterChip(
                            selected = filterProvider == prov,
                            onClick = {
                                filterProvider = prov
                                filterCountry = ""
                                filterState = ""
                                filterCity = ""
                            },
                            label = { Text(lbl, fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                    }
                }

                // Cascading filters: País -> Estado -> Cidade
                FilterChipRow(
                    title = stringResource(R.string.v144_speed_filter_country),
                    options = countries,
                    selected = filterCountry,
                    onSelect = {
                        filterCountry = it
                        filterState = ""
                        filterCity = ""
                    }
                )
                if (states.isNotEmpty()) {
                    FilterChipRow(
                        title = stringResource(R.string.v144_speed_filter_state),
                        options = states,
                        selected = filterState,
                        onSelect = {
                            filterState = it
                            filterCity = ""
                        }
                    )
                }
                if (cities.size > 1) {
                    FilterChipRow(
                        title = stringResource(R.string.v144_speed_filter_city),
                        options = cities,
                        selected = filterCity,
                        onSelect = { filterCity = it }
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !loading,
                        onClick = {
                            loading = true
                            scope.launch {
                                val discovered = SpeedTestEngine.discoverMlabServers()
                                if (discovered.isNotEmpty()) {
                                    val merged = (servers.filter { it.provider != SpeedProvider.MLAB } + discovered).distinctBy { it.id }
                                    onUpdateServers(merged)
                                }
                                loading = false
                            }
                        },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.v144_speed_discover_mlab), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        enabled = !loading && filtered.isNotEmpty(),
                        onClick = {
                            loading = true
                            scope.launch {
                                val pinged = SpeedTestEngine.measurePings(filtered)
                                val map = pinged.associateBy { it.id }
                                onUpdateServers(servers.map { map[it.id] ?: it })
                                loading = false
                            }
                        },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.v144_speed_measure_ping), fontSize = 11.sp, maxLines = 1)
                    }
                }

                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.v144_speed_empty_servers),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { srv ->
                            val isSel = srv.id == selectedServer.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                                    .border(
                                        width = if (isSel) 1.5.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        onSelect(srv)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Public, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(srv.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = srv.locationLabel.ifBlank { srv.country },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (srv.isWebOnly) {
                                        Text(
                                            text = "WebView oficial",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (srv.lastPingMs != null) {
                                    Text(
                                        text = "%.0f ms".format(srv.lastPingMs),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = StatusGreen
                                    )
                                }
                                if (isSel) {
                                    Icon(Icons.Default.CheckCircle, null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "$title:",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilterChip(
            selected = selected.isBlank(),
            onClick = { onSelect("") },
            label = { Text(stringResource(R.string.v144_speed_all), fontSize = 10.5.sp) },
            colors = traceXFilterChipColors()
        )
        options.forEach { opt ->
            FilterChip(
                selected = selected == opt,
                onClick = { onSelect(opt) },
                label = { Text(opt, fontSize = 10.5.sp) },
                colors = traceXFilterChipColors()
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpeedProviderWebDialog(
    title: String,
    url: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(top = 24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.v144_speed_web_note), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.v144_speed_open_external))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }
                if (progress in 1..99) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(3.dp))
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            this.settings.javaScriptEnabled = true
                            this.settings.domStorageEnabled = true
                            this.settings.loadWithOverviewMode = true
                            this.settings.useWideViewPort = true
                            this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            this.settings.userAgentString = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = WebViewClient()
                            loadUrl(url)
                            webViewRef = this
                        }
                    },
                    onRelease = { it.destroy() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
