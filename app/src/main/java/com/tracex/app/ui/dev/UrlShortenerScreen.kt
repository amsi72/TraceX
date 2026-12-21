package com.tracex.app.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.UrlShortenerEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun UrlShortenerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copiedMsg = stringResource(R.string.action_copied)

    var tab by remember { mutableIntStateOf(0) }
    var urlInput by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf("is.gd") }
    var customAlias by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }

    val hostKeyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_url_shortener), onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Encurtar") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Desencurtar") })
            }

            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it.trim() },
                    label = { Text(if (tab == 0) "URL longa" else "URL encurtada") },
                    singleLine = true,
                    keyboardOptions = hostKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )

                if (tab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("is.gd", "v.gd", "TinyURL").forEach { p ->
                            FilterChip(selected = provider == p, onClick = { provider = p }, label = { Text(p) })
                        }
                    }
                    OutlinedTextField(
                        value = customAlias,
                        onValueChange = { customAlias = it.replace(" ", "") },
                        label = { Text("Alias personalizado (opcional)") },
                        singleLine = true,
                        keyboardOptions = hostKeyboard,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            if (tab == 0) {
                                val res = UrlShortenerEngine.shorten(urlInput, provider, customAlias)
                                resultText = res.getOrElse { "Erro: ${it.message}" }
                            } else {
                                val res = UrlShortenerEngine.expand(urlInput)
                                resultText = res.fold(
                                    onSuccess = { "Final (${it.statusCode}): ${it.finalUrl}\nSaltos: ${it.hops.joinToString(" -> ")}" },
                                    onFailure = { "Erro: ${it.message}" }
                                )
                            }
                            if (resultText.startsWith("http") || resultText.startsWith("Final")) {
                                history.add(0, resultText.lines().first())
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (loading) "Processando…" else if (tab == 0) "Encurtar URL" else "Desencurtar URL")
                }

                if (resultText.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(resultText, fontFamily = FontFamily.Monospace)
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", resultText.lines().first()))
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                }
                            ) { Text(stringResource(R.string.action_copy)) }
                        }
                    }
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(history) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) { Text(item, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(10.dp)) }
                    }
                }
            }
        }
    }
}
