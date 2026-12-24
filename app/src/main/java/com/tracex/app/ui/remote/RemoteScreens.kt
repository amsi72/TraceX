package com.tracex.app.ui.remote

import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.FtpClientEngine
import com.tracex.app.engine.FtpRemoteEntry
import com.tracex.app.engine.FtpServerService
import com.tracex.app.engine.SshClientEngine
import com.tracex.app.engine.TelnetClientEngine
import com.tracex.app.engine.WolEngine
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TerminalKeyBar
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RemoteHubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("WoL") }

    var wolMac by remember { mutableStateOf("AA:BB:CC:DD:EE:FF") }
    var wolBroadcast by remember { mutableStateOf("255.255.255.255") }

    var host by remember { mutableStateOf(TargetHostHolder.consume("192.168.1.1")) }
    var port by remember { mutableStateOf("22") }
    var user by remember { mutableStateOf("root") }
    var pass by remember { mutableStateOf("") }
    var cmd by remember { mutableStateOf("uname -a") }
    val output = remember { mutableStateListOf<String>() }

    var useFtps by remember { mutableStateOf(false) }
    var ftpCwd by remember { mutableStateOf("/") }
    var ftpEntries by remember { mutableStateOf<List<FtpRemoteEntry>>(emptyList()) }
    var ftpStatusMsg by remember { mutableStateOf("") }
    var pendingDownloadName by remember { mutableStateOf<String?>(null) }
    var editorFileName by remember { mutableStateOf<String?>(null) }
    var editorContent by remember { mutableStateOf("") }
    var viewerImageName by remember { mutableStateOf<String?>(null) }
    var viewerImageBytes by remember { mutableStateOf<ByteArray?>(null) }

    val sshEngine = remember { SshClientEngine() }
    val telnetEngine = remember { TelnetClientEngine() }
    val ftpEngine = remember { FtpClientEngine() }
    val ftpConnected by ftpEngine.isConnectedFlow.collectAsState()
    val telnetConnected by telnetEngine.isConnectedFlow.collectAsState()
    val ftpServerRunning by FtpServerService.isRunningFlow.collectAsState()

    LaunchedEffect(sshEngine) {
        sshEngine.outputFlow.collect { line -> output.add(line) }
    }
    LaunchedEffect(telnetEngine) {
        telnetEngine.outputFlow.collect { line -> output.add(line) }
    }

    DisposableEffect(Unit) {
        onDispose {
            sshEngine.disconnect()
            telnetEngine.disconnect()
            ftpEngine.disconnect()
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val fileName = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                        }
                    }.getOrNull() ?: "upload_${System.currentTimeMillis()}.bin"
                }
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            ftpEngine.uploadFile(fileName, stream).getOrThrow()
                        } ?: error("Cannot open file")
                    }
                }
                res.onSuccess {
                    ftpStatusMsg = "Uploaded: $fileName"
                    output.add(ftpStatusMsg)
                    ftpEngine.refreshDirectory().onSuccess { (cwd, list) ->
                        ftpCwd = cwd
                        ftpEntries = list
                    }
                }.onFailure {
                    ftpStatusMsg = "FTP upload error: ${it.message}"
                    output.add(ftpStatusMsg)
                }
            }
        }
    }

    val downloadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val target = pendingDownloadName
        pendingDownloadName = null
        if (uri != null && !target.isNullOrBlank()) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ftpEngine.downloadFile(target, out).getOrThrow()
                        } ?: error("Cannot open destination")
                    }
                }
                res.onSuccess {
                    ftpStatusMsg = "Downloaded: $target"
                    output.add(ftpStatusMsg)
                }.onFailure {
                    ftpStatusMsg = "FTP download error: ${it.message}"
                    output.add(ftpStatusMsg)
                }
            }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_remote_access), onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("WoL", "SSH", "Telnet", "FTP", "FTP Srv").forEach { t ->
                    FilterChip(
                        selected = tab == t,
                        colors = traceXFilterChipColors(),
                        onClick = {
                            tab = t
                            port = when (t) {
                                "SSH" -> "22"
                                "Telnet" -> "23"
                                "FTP" -> "21"
                                "FTP Srv" -> "2121"
                                else -> port
                            }
                        },
                        label = { Text(t) }
                    )
                }
            }

            when (tab) {
                "WoL" -> {
                    OutlinedTextField(
                        value = wolMac,
                        onValueChange = { wolMac = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.remote_mac)) },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wolBroadcast,
                        onValueChange = { wolBroadcast = com.tracex.app.ui.components.sanitizeHostInput(it) },
                        label = { Text(stringResource(R.string.remote_broadcast)) },
                        singleLine = true,
                        keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val res = WolEngine.sendMagicPacket(wolMac, wolBroadcast)
                                output.add(res.getOrElse { "Error: ${it.message}" })
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.remote_send_wol)) }
                    TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
                }
                "SSH" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_host)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_port)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text(stringResource(R.string.remote_user)) },
                            singleLine = true,
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text(stringResource(R.string.remote_pass)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val r = sshEngine.connect(host, port.toIntOrNull() ?: 22, user, pass)
                                    output.add(r.getOrElse { "SSH error: ${it.message}" })
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.remote_connect_ssh)) }
                        OutlinedButton(
                            onClick = {
                                sshEngine.disconnect()
                                output.add("SSH disconnected.")
                            },
                            colors = traceXOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.remote_disconnect)) }
                    }
                    TerminalKeyBar(onSendSequence = { seq -> scope.launch { sshEngine.sendSpecialKey(seq) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cmd,
                            onValueChange = { cmd = it },
                            label = { Text(stringResource(R.string.remote_command)) },
                            singleLine = true,
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    output.add("$ $cmd")
                                    val err = sshEngine.executeCommand(cmd)
                                    if (err.isNotBlank()) output.add(err)
                                }
                            },
                            colors = traceXPrimaryButtonColors()
                        ) { Text(stringResource(R.string.remote_execute)) }
                    }
                    TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
                }
                "Telnet" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_host)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_port)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    output.add(telnetEngine.connect(host, port.toIntOrNull() ?: 23).getOrElse { "Error: ${it.message}" })
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.remote_connect_telnet)) }
                        if (telnetConnected) {
                            OutlinedButton(
                                onClick = {
                                    telnetEngine.disconnect()
                                    output.add("Telnet disconnected.")
                                },
                                colors = traceXOutlinedButtonColors(),
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.remote_disconnect)) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cmd,
                            onValueChange = { cmd = it },
                            label = { Text(stringResource(R.string.remote_command)) },
                            singleLine = true,
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    output.add("> $cmd")
                                    val err = telnetEngine.sendCommand(cmd)
                                    if (err.isNotBlank()) output.add(err)
                                }
                            },
                            colors = traceXPrimaryButtonColors()
                        ) { Text(stringResource(R.string.remote_send)) }
                    }
                    TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
                }
                "FTP" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_host)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = com.tracex.app.ui.components.sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.remote_port)) },
                            singleLine = true,
                            keyboardOptions = com.tracex.app.ui.components.uriKeyboardOptions(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text(stringResource(R.string.remote_user)) },
                            singleLine = true,
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text(stringResource(R.string.remote_pass)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useFtps, onCheckedChange = { useFtps = it })
                            Text(stringResource(R.string.remote_ftps_tls), fontSize = 13.sp)
                        }
                        if (ftpConnected) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { uploadLauncher.launch(arrayOf("*/*")) },
                                    colors = traceXOutlinedButtonColors()
                                ) { Text(stringResource(R.string.remote_upload), fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            ftpEngine.disconnectAsync()
                                            ftpEntries = emptyList()
                                            ftpStatusMsg = "FTP disconnected."
                                        }
                                    },
                                    colors = traceXOutlinedButtonColors()
                                ) { Text(stringResource(R.string.remote_disconnect), fontSize = 12.sp) }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val r = ftpEngine.connectAndListEntries(host, port.toIntOrNull() ?: 21, user, pass, useFtps)
                                r.onSuccess { (cwd, list) ->
                                    ftpCwd = cwd
                                    ftpEntries = list
                                    ftpStatusMsg = "FTP $cwd (${list.size} items)"
                                    output.add(ftpStatusMsg)
                                }.onFailure {
                                    ftpStatusMsg = "FTP error: ${it.message}"
                                    output.add(ftpStatusMsg)
                                }
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.remote_connect_ftp)) }

                    if (ftpStatusMsg.isNotBlank()) {
                        Text(text = ftpStatusMsg, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                    }

                    if (ftpConnected) {
                        Text(text = ftpCwd, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .clickable {
                                            scope.launch {
                                                ftpEngine.changeDirectory("..").onSuccess { (cwd, list) ->
                                                    ftpCwd = cwd
                                                    ftpEntries = list
                                                }.onFailure { ftpStatusMsg = "Error: ${it.message}" }
                                            }
                                        }
                                        .padding(10.dp)
                                ) {
                                    Text(stringResource(R.string.remote_parent_dir), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }
                            items(ftpEntries) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .clickable(enabled = entry.isDirectory) {
                                            scope.launch {
                                                ftpEngine.changeDirectory(entry.name).onSuccess { (cwd, list) ->
                                                    ftpCwd = cwd
                                                    ftpEntries = list
                                                }.onFailure { ftpStatusMsg = "Error: ${it.message}" }
                                            }
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (entry.isDirectory) "[DIR] ${entry.name}" else entry.name,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        if (!entry.isDirectory) {
                                            Text("${entry.sizeBytes} B", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (!entry.isDirectory) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (entry.isText) {
                                                TextButton(onClick = {
                                                    scope.launch {
                                                        ftpEngine.downloadBytes(entry.name).onSuccess { bytes ->
                                                            editorFileName = entry.name
                                                            editorContent = String(bytes, Charsets.UTF_8)
                                                        }.onFailure { ftpStatusMsg = "Error: ${it.message}" }
                                                    }
                                                }) { Text(stringResource(R.string.remote_edit)) }
                                            }
                                            if (entry.isImage) {
                                                TextButton(onClick = {
                                                    scope.launch {
                                                        ftpEngine.downloadBytes(entry.name).onSuccess { bytes ->
                                                            viewerImageName = entry.name
                                                            viewerImageBytes = bytes
                                                        }.onFailure { ftpStatusMsg = "Error: ${it.message}" }
                                                    }
                                                }) { Text(stringResource(R.string.remote_view)) }
                                            }
                                            TextButton(onClick = {
                                                pendingDownloadName = entry.name
                                                downloadLauncher.launch(entry.name)
                                            }) { Text(stringResource(R.string.remote_download)) }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it },
                        label = { Text(stringResource(R.string.ftp_server_local_port)) },
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (ftpServerRunning) {
                        SectionCard(stringResource(R.string.tool_ftp_server)) {
                            DetailRow("URL", "ftp://${FtpServerService.activeAddress}:${FtpServerService.activePort}")
                            DetailRow("Folder", FtpServerService.rootPath.ifBlank { "ftp_root" })
                        }
                    }
                    Button(
                        onClick = {
                            if (ftpServerRunning) {
                                context.startService(Intent(context, FtpServerService::class.java).setAction(FtpServerService.ACTION_STOP))
                                output.add("FTP Server stopped.")
                            } else {
                                val p = port.toIntOrNull() ?: 2121
                                runCatching {
                                    androidx.core.content.ContextCompat.startForegroundService(
                                        context,
                                        Intent(context, FtpServerService::class.java).putExtra("port", p)
                                    )
                                    output.add("FTP Server started on port $p.")
                                }.onFailure { output.add("Error: ${it.message}") }
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (ftpServerRunning) stringResource(R.string.ftp_server_stop)
                            else stringResource(R.string.ftp_server_start)
                        )
                    }
                    TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    val editingFile = editorFileName
    if (editingFile != null) {
        AlertDialog(
            onDismissRequest = { editorFileName = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.remote_ftp_editor_title, editingFile)) },
            text = {
                OutlinedTextField(
                    value = editorContent,
                    onValueChange = { editorContent = it },
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp)
                )
            },
            confirmButton = {
                Button(
                    colors = traceXPrimaryButtonColors(),
                    onClick = {
                        scope.launch {
                            ftpEngine.uploadText(editingFile, editorContent).onSuccess {
                                ftpStatusMsg = "Saved: $editingFile"
                                output.add(ftpStatusMsg)
                            }.onFailure {
                                ftpStatusMsg = "Save error: ${it.message}"
                                output.add(ftpStatusMsg)
                            }
                            editorFileName = null
                        }
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editorFileName = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    val imgName = viewerImageName
    val imgBytes = viewerImageBytes
    if (imgName != null && imgBytes != null) {
        val decodedBmp = remember(imgBytes) {
            runCatching { BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size) }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = {
                viewerImageName = null
                viewerImageBytes = null
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.remote_ftp_image_title, imgName)) },
            text = {
                if (decodedBmp != null) {
                    Image(
                        bitmap = decodedBmp.asImageBitmap(),
                        contentDescription = imgName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    )
                } else {
                    Text("Não foi possível decodificar a imagem.", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewerImageName = null
                    viewerImageBytes = null
                }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}
