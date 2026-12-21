package com.tracex.app.ui.remote

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tracex.app.R
import com.tracex.app.engine.FtpClientEngine
import com.tracex.app.engine.RemoteFtpEntry
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun FtpClientScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { FtpClientEngine() }

    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("21") }
    var user by remember { mutableStateOf("anonymous") }
    var pass by remember { mutableStateOf("") }
    var useTls by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var currentDir by remember { mutableStateOf("/") }
    var entries by remember { mutableStateOf<List<RemoteFtpEntry>>(emptyList()) }
    var status by remember { mutableStateOf("") }

    var editingFile by remember { mutableStateOf<Pair<String, String>?>(null) }
    var previewImageBytes by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val fileName = "upload_${System.currentTimeMillis()}.bin"
                    val res = engine.uploadBytes(fileName, bytes)
                    Toast.makeText(context, if (res.isSuccess) "Enviado: $fileName" else "Erro no upload", Toast.LENGTH_SHORT).show()
                    engine.listFiles(currentDir).onSuccess { entries = it }
                }
            }
        }
    }

    DisposableEffect(Unit) { onDispose { engine.disconnect() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_ftp_client), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!connected) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it.replace(" ", "") },
                        label = { Text("Servidor FTP") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { c -> c.isDigit() } },
                        label = { Text("Porta") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.4f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Usuário") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Senha") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                        modifier = Modifier.weight(1f)
                    )
                }
                FilterChip(selected = useTls, onClick = { useTls = !useTls }, label = { Text("FTPS (TLS)") })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (connected) {
                            engine.disconnect()
                            connected = false
                            entries = emptyList()
                        } else {
                            scope.launch {
                                status = "Conectando…"
                                val res = engine.connect(host, port.toIntOrNull() ?: 21, user, pass, useTls)
                                res.onSuccess { pwd ->
                                    connected = true
                                    currentDir = pwd
                                    status = "Conectado em $pwd"
                                    engine.listFiles(pwd).onSuccess { entries = it }
                                }.onFailure {
                                    status = "Erro: ${it.message}"
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (connected) stringResource(R.string.action_disconnect) else stringResource(R.string.action_connect))
                }
                if (connected) {
                    OutlinedButton(
                        onClick = { uploadLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Upload") }
                }
            }

            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries, key = { it.name }) { entry ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    if (entry.isDirectory) {
                                        val next = if (currentDir.endsWith("/")) "$currentDir${entry.name}" else "$currentDir/${entry.name}"
                                        engine.listFiles(next).onSuccess {
                                            currentDir = next
                                            entries = it
                                        }
                                    } else {
                                        val dl = engine.downloadBytes(entry.name)
                                        dl.onSuccess { bytes ->
                                            val lower = entry.name.lowercase()
                                            if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")) {
                                                previewImageBytes = entry.name to bytes
                                            } else {
                                                editingFile = entry.name to String(bytes, Charsets.UTF_8)
                                            }
                                        }.onFailure {
                                            Toast.makeText(context, "Erro ao abrir arquivo", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (entry.isDirectory) "📁 ${entry.name}" else "📄 ${entry.name}", fontWeight = FontWeight.Medium)
                            Text("${entry.sizeBytes} B", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    editingFile?.let { (fileName, initialText) ->
        var textState by remember(fileName) { mutableStateOf(initialText) }
        AlertDialog(
            onDismissRequest = { editingFile = null },
            title = { Text(fileName) },
            text = {
                OutlinedTextField(
                    value = textState,
                    onValueChange = { textState = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            engine.uploadBytes(fileName, textState.toByteArray(Charsets.UTF_8))
                            editingFile = null
                        }
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingFile = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    previewImageBytes?.let { (imgName, bytes) ->
        AlertDialog(
            onDismissRequest = { previewImageBytes = null },
            title = { Text(imgName) },
            text = {
                AsyncImage(
                    model = bytes,
                    contentDescription = imgName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = { previewImageBytes = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
}
