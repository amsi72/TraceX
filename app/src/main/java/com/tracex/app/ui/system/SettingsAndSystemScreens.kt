package com.tracex.app.ui.system

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.tracex.app.MainActivity
import com.tracex.app.R
import com.tracex.app.data.backup.BackupRestoreManager
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.data.db.PinnedShortcutEntity
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.FloatingOverlayService
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.AppThemeMode
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import com.tracex.app.ui.theme.traceXSwitchColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onChangeLanguage: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val backup = remember { BackupRestoreManager(context) }
    val scope = rememberCoroutineScope()
    val themeMode by settings.themeMode.collectAsState(initial = AppThemeMode.DARK)
    val lang by settings.languageCode.collectAsState(initial = "pt")
    val overlayRunning by FloatingOverlayService.isRunningFlow.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backup.exportToUri(uri)
                val msg = res.fold(
                    onSuccess = { context.getString(R.string.backup_exported_count, it) },
                    onFailure = { "Error: ${it.message}" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backup.importFromUri(uri)
                val msg = res.fold(
                    onSuccess = { context.getString(R.string.backup_imported_count, it) },
                    onFailure = { "Error: ${it.message}" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_settings), onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(stringResource(R.string.theme_title)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = themeMode == AppThemeMode.DARK,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.DARK) } },
                        label = { Text(stringResource(R.string.theme_dark)) },
                        colors = traceXFilterChipColors()
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.AMOLED,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.AMOLED) } },
                        label = { Text(stringResource(R.string.theme_amoled)) },
                        colors = traceXFilterChipColors()
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.LIGHT,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.LIGHT) } },
                        label = { Text(stringResource(R.string.theme_light)) },
                        colors = traceXFilterChipColors()
                    )
                }
            }

            SectionCard(stringResource(R.string.menu_language)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = lang == "pt", onClick = { onChangeLanguage("pt") }, label = { Text("PT") }, colors = traceXFilterChipColors())
                    FilterChip(selected = lang == "en", onClick = { onChangeLanguage("en") }, label = { Text("EN") }, colors = traceXFilterChipColors())
                    FilterChip(selected = lang == "es", onClick = { onChangeLanguage("es") }, label = { Text("ES") }, colors = traceXFilterChipColors())
                }
            }

            SectionCard(stringResource(R.string.tool_floating_overlay)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.overlay_toggle_desc),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = overlayRunning,
                        colors = traceXSwitchColors(),
                        onCheckedChange = { enable ->
                            if (enable) {
                                if (!Settings.canDrawOverlays(context)) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                } else {
                                    runCatching {
                                        ContextCompat.startForegroundService(
                                            context,
                                            Intent(context, FloatingOverlayService::class.java)
                                        )
                                    }
                                }
                            } else {
                                context.startService(
                                    Intent(context, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP)
                                )
                            }
                        }
                    )
                }
            }

            SectionCard(stringResource(R.string.menu_backup)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch("tracex-backup.json") },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.backup_export_btn))
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        colors = traceXOutlinedButtonColors(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.backup_import_btn))
                    }
                }
            }

            OutlinedButton(
                onClick = { onNavigate("favorites") },
                colors = traceXOutlinedButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_favorites))
            }
            OutlinedButton(
                onClick = { onNavigate("shortcuts") },
                colors = traceXOutlinedButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_shortcuts))
            }
            OutlinedButton(
                onClick = { onNavigate("docs") },
                colors = traceXOutlinedButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_docs))
            }
            OutlinedButton(
                onClick = { onNavigate("licenses") },
                colors = traceXOutlinedButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_licenses))
            }
            Button(
                onClick = { onNavigate("support") },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_support))
            }
            OutlinedButton(
                onClick = { onNavigate("about") },
                colors = traceXOutlinedButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.menu_about))
            }
        }
    }
}

@Composable
fun FavoriteHostsScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()
    val favorites by db.favoriteHostDao().observeAll().collectAsState(initial = emptyList())
    var label by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_favorites), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.fav_name)) },
                singleLine = true,
                colors = traceXOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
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
                    if (host.isNotBlank()) {
                        scope.launch {
                            db.favoriteHostDao().insert(FavoriteHostEntity(label = label.ifBlank { host }, host = host.trim()))
                            label = ""
                            host = ""
                        }
                    }
                },
                colors = traceXPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.fav_save)) }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(favorites, key = { it.id }) { item ->
                    SectionCard(item.label, headerAction = {
                        IconButton(onClick = { scope.launch { db.favoriteHostDao().delete(item) } }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }) {
                        DetailRow(stringResource(R.string.fav_destination), "${item.host}:${item.port}")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { TargetHostHolder.set(item.host); onNavigate("ping") },
                                colors = traceXOutlinedButtonColors(),
                                modifier = Modifier.weight(1f)
                            ) { Text("Ping", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = { TargetHostHolder.set(item.host); onNavigate("port_scan") },
                                colors = traceXOutlinedButtonColors(),
                                modifier = Modifier.weight(1f)
                            ) { Text("Portas", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = { TargetHostHolder.set(item.host); onNavigate("traceroute") },
                                colors = traceXOutlinedButtonColors(),
                                modifier = Modifier.weight(1f)
                            ) { Text("Trace", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShortcutManagerScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.getInstance(context).pinnedShortcutDao() }
    val scope = rememberCoroutineScope()
    val pinned by dao.observeAll().collectAsState(initial = emptyList())

    val catalog = remember {
        listOf(
            "wifi_analyze" to R.string.tool_wifi_analyzer,
            "lan_scan" to R.string.tool_lan_scanner,
            "speed_test" to R.string.tool_speed_test,
            "ping" to R.string.tool_ping,
            "traceroute" to R.string.tool_traceroute,
            "port_scan" to R.string.tool_port_scanner,
            "dns_tools" to R.string.tool_dns_tools,
            "coverage_monitor" to R.string.tool_coverage_indoor,
            "discovery_hub" to R.string.tool_discovery_hub,
            "web_video_test/0" to R.string.tool_web_video,
            "iperf3" to R.string.tool_iperf3,
            "remote_hub" to R.string.tool_remote_access,
            "dev_utils" to R.string.tool_dev_utils
        )
    }
    val pinnedIds = pinned.map { it.toolId }.toSet()

    fun pinLauncherShortcut(route: String, title: String) {
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("route", route)
            }
            val info = ShortcutInfoCompat.Builder(context, "tracex_pin_$route")
                .setShortLabel(title.take(18))
                .setLongLabel(title)
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(intent)
                .build()
            runCatching { ShortcutManagerCompat.requestPinShortcut(context, info, null) }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_shortcuts), onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (pinned.isEmpty()) {
                item {
                    SectionCard(stringResource(R.string.menu_shortcuts)) {
                        Text(
                            text = stringResource(R.string.shortcut_empty),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(pinned, key = { it.toolId }) { item ->
                    SectionCard(
                        title = item.customLabel,
                        headerAction = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onNavigate(item.toolId) }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { scope.launch { dao.delete(item) } }) {
                                    Icon(Icons.Default.Delete, contentDescription = null)
                                }
                            }
                        }
                    ) {
                        Text(
                            text = item.toolId,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { onNavigate(item.toolId) }
                        )
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.shortcut_pin)) {
                    catalog.filter { it.first !in pinnedIds }.forEach { (route, titleRes) ->
                        val title = stringResource(titleRes)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        dao.upsert(PinnedShortcutEntity(toolId = route, customLabel = title))
                                    }
                                    pinLauncherShortcut(route, title)
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(title, fontSize = 14.sp)
                            Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentationScreen(onBack: () -> Unit) {
    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_docs), onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(stringResource(R.string.app_name)) {
                Text(
                    text = stringResource(R.string.docs_overview),
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
            SectionCard(stringResource(R.string.docs_guide_title)) {
                Text(
                    text = stringResource(R.string.docs_guide_body),
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val libraries = remember {
        listOf(
            "AndroidX Jetpack Compose & Material 3" to "Apache License 2.0",
            "AndroidX Navigation, Room & DataStore" to "Apache License 2.0",
            "Kotlin Coroutines" to "Apache License 2.0",
            "OkHttp" to "Apache License 2.0",
            "JSch (mwiede fork)" to "BSD-style License",
            "Apache Commons Net" to "Apache License 2.0",
            "Coil Compose" to "Apache License 2.0",
            "osmdroid (OpenStreetMap)" to "Apache License 2.0",
            "Shizuku API (RikkaApps)" to "Apache License 2.0"
        )
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_licenses), onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(libraries) { (name, license) ->
                SectionCard(name) {
                    Text(license, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
fun PolicyWebViewScreen(url: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var progress by remember { mutableStateOf(10) }
    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.about_privacy),
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.open_external_browser)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (progress in 1..99) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.WHITE)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = WebViewClient()
                        loadUrl(url)
                    }
                },
                onRelease = { it.destroy() }
            )
        }
    }
}
