package com.tracex.app.ui.remote

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.FtpClientEngine
import com.tracex.app.engine.FtpServerService
import com.tracex.app.engine.SshClientEngine
import com.tracex.app.engine.TelnetClientEngine
import com.tracex.app.engine.WolEngine
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import kotlinx.coroutines.launch

@Composable
fun RemoteHubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("WoL") }

    var wolMac by remember { mutableStateOf("AA:BB:CC:DD:EE:FF") }
    var wolBroadcast by remember { mutableStateOf("255.255.255.255") }

    var host by remember { mutableStateOf("192.168.1.1") }
    var port by remember { mutableStateOf("22") }
    var user by remember { mutableStateOf("root") }
    var pass by remember { mutableStateOf("") }
    var cmd by remember { mutableStateOf("uname -a") }
    val output = remember { mutableStateListOf<String>() }

    val sshEngine = remember { SshClientEngine() }
    val telnetEngine = remember { TelnetClientEngine() }
    val ftpEngine = remember { FtpClientEngine() }

    DisposableEffect(Unit) {
        onDispose {
            sshEngine.disconnect()
            telnetEngine.disconnect()
            ftpEngine.disconnect()
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_remote_access), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("WoL", "SSH", "Telnet", "FTP", "FTP Srv").forEach { t ->
                    FilterChip(
                        selected = tab == t,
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
                    OutlinedTextField(value = wolMac, onValueChange = { wolMac = it }, label = { Text("Endereço MAC") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wolBroadcast, onValueChange = { wolBroadcast = it }, label = { Text("Broadcast IP") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            scope.launch {
                                val res = WolEngine.sendMagicPacket(wolMac, wolBroadcast)
                                output.add(res.getOrElse { "Erro: ${it.message}" })
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Enviar Magic Packet") }
                }
                "SSH" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host") }, modifier = Modifier.weight(2f))
                        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Porta") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Usuário") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val r = sshEngine.connect(host, port.toIntOrNull() ?: 22, user, pass)
                                output.add(r.getOrElse { "Erro SSH: ${it.message}" })
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Conectar SSH") }
                    OutlinedTextField(value = cmd, onValueChange = { cmd = it }, label = { Text("Comando") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { scope.launch { output.add("$ $cmd\n" + sshEngine.executeCommand(cmd)) } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Executar") }
                }
                "Telnet" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host") }, modifier = Modifier.weight(2f))
                        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Porta") }, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                output.add(telnetEngine.connect(host, port.toIntOrNull() ?: 23).getOrElse { "Erro: ${it.message}" })
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Conectar Telnet") }
                    OutlinedTextField(value = cmd, onValueChange = { cmd = it }, label = { Text("Comando") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { scope.launch { output.add(telnetEngine.sendCommand(cmd)) } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Enviar")
                    }
                }
                "FTP" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host FTP") }, modifier = Modifier.weight(2f))
                        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Porta") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Usuário") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val r = ftpEngine.connectAndList(host, port.toIntOrNull() ?: 21, user, pass)
                                r.onSuccess { list -> output.addAll(list.ifEmpty { listOf("(diretório vazio)") }) }
                                    .onFailure { output.add("Erro FTP: ${it.message}") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Conectar e Listar") }
                }
                else -> {
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Porta Local") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (FtpServerService.isRunning) {
                                context.startService(Intent(context, FtpServerService::class.java).setAction(FtpServerService.ACTION_STOP))
                                output.add("Servidor FTP encerrado.")
                            } else {
                                val p = port.toIntOrNull() ?: 2121
                                context.startForegroundService(Intent(context, FtpServerService::class.java).putExtra("port", p))
                                output.add("Servidor FTP iniciado na porta $p.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (FtpServerService.isRunning) "Parar Servidor FTP" else "Iniciar Servidor FTP") }
                }
            }

            TerminalOutputBox(lines = output, modifier = Modifier.weight(1f))
        }
    }
}
