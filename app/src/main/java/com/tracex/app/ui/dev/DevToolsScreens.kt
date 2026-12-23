package com.tracex.app.ui.dev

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.DevCryptoEngine
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar

@Composable
fun DevToolsScreen(onBack: () -> Unit) {
    var tab by remember { mutableStateOf("Base64") }
    var input by remember { mutableStateOf("TraceX Amsi72") }
    var result by remember { mutableStateOf<List<String>>(emptyList()) }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_dev_utils), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Base64", "URL", "Hex", "Hash", "UUID", "Senha").forEach { t ->
                    FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
                }
            }
            if (tab !in listOf("UUID", "Senha")) {
                OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Entrada") }, modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    "Base64" -> {
                        Button(onClick = { result = listOf(DevCryptoEngine.base64Encode(input)) }, modifier = Modifier.weight(1f)) { Text("Codificar") }
                        Button(onClick = { result = listOf(DevCryptoEngine.base64Decode(input)) }, modifier = Modifier.weight(1f)) { Text("Decodificar") }
                    }
                    "URL" -> {
                        Button(onClick = { result = listOf(DevCryptoEngine.urlEncode(input)) }, modifier = Modifier.weight(1f)) { Text("Encode") }
                        Button(onClick = { result = listOf(DevCryptoEngine.urlDecode(input)) }, modifier = Modifier.weight(1f)) { Text("Decode") }
                    }
                    "Hex" -> {
                        Button(onClick = { result = listOf(DevCryptoEngine.hexEncode(input)) }, modifier = Modifier.weight(1f)) { Text("Para Hex") }
                        Button(onClick = { result = listOf(DevCryptoEngine.hexDecode(input)) }, modifier = Modifier.weight(1f)) { Text("De Hex") }
                    }
                    "Hash" -> {
                        Button(
                            onClick = {
                                result = listOf("MD5", "SHA-1", "SHA-256", "SHA-512").map { alg ->
                                    "$alg:\n${DevCryptoEngine.hash(input, alg)}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Gerar Hashes") }
                    }
                    "UUID" -> {
                        Button(onClick = { result = DevCryptoEngine.generateUuids(8) }, modifier = Modifier.fillMaxWidth()) { Text("Gerar 8 UUIDs") }
                    }
                    else -> {
                        Button(
                            onClick = { result = (1..5).map { DevCryptoEngine.generatePassword(18) } },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Gerar 5 Senhas Seguras") }
                    }
                }
            }
            TerminalOutputBox(lines = result, modifier = Modifier.weight(1f))
        }
    }
}
