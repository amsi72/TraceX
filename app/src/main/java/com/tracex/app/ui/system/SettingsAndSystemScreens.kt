package com.tracex.app.ui.system

import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.data.backup.BackupRestoreManager
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.AppThemeMode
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

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backup.exportToUri(uri)
                Toast.makeText(context, res.fold({ "Exportados $it registros." }, { "Erro: ${it.message}" }), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = backup.importFromUri(uri)
                Toast.makeText(context, res.fold({ "Importados $it registros." }, { "Erro: ${it.message}" }), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_settings), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard(stringResource(R.string.theme_title)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = themeMode == AppThemeMode.DARK,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.DARK) } },
                        label = { Text(stringResource(R.string.theme_dark)) }
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.AMOLED,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.AMOLED) } },
                        label = { Text(stringResource(R.string.theme_amoled)) }
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.LIGHT,
                        onClick = { scope.launch { settings.setThemeMode(AppThemeMode.LIGHT) } },
                        label = { Text(stringResource(R.string.theme_light)) }
                    )
                }
            }

            SectionCard(stringResource(R.string.menu_language)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = lang == "pt", onClick = { onChangeLanguage("pt") }, label = { Text("PT") })
                    FilterChip(selected = lang == "en", onClick = { onChangeLanguage("en") }, label = { Text("EN") })
                    FilterChip(selected = lang == "es", onClick = { onChangeLanguage("es") }, label = { Text("ES") })
                }
            }

            SectionCard(stringResource(R.string.menu_backup)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { exportLauncher.launch("tracex-backup.json") }, modifier = Modifier.weight(1f)) {
                        Text("Exportar JSON")
                    }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json")) }, modifier = Modifier.weight(1f)) {
                        Text("Importar JSON")
                    }
                }
            }

            Button(onClick = { onNavigate("support") }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.menu_support))
            }
            OutlinedButton(onClick = { onNavigate("about") }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.menu_about))
            }
        }
    }
}

@Composable
fun FavoriteHostsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()
    val favorites by db.favoriteHostDao().observeAll().collectAsState(initial = emptyList())
    var label by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.menu_favorites), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nome") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host ou IP") }, modifier = Modifier.fillMaxWidth())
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
                modifier = Modifier.fillMaxWidth()
            ) { Text("Salvar Favorito") }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(favorites, key = { it.id }) { item ->
                    SectionCard(item.label, headerAction = {
                        IconButton(onClick = { scope.launch { db.favoriteHostDao().delete(item) } }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }) {
                        DetailRow("Destino", "${item.host}:${item.port}")
                    }
                }
            }
        }
    }
}
