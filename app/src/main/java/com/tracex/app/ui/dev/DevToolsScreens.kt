package com.tracex.app.ui.dev

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.DevCryptoEngine
import com.tracex.app.ui.components.TerminalOutputBox
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun DevToolsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf("Base64") }
    var input by remember { mutableStateOf("TraceX Amsi72") }
    var urlSafeBase64 by remember { mutableStateOf(false) }
    var uuidUpper by remember { mutableStateOf(false) }
    var uuidHyphens by remember { mutableStateOf(true) }
    var passLen by remember { mutableIntStateOf(18) }
    var passUpper by remember { mutableStateOf(true) }
    var passDigits by remember { mutableStateOf(true) }
    var passSymbols by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<List<String>>(emptyList()) }

    val hashFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val algs = listOf("MD5", "SHA-1", "SHA-256", "SHA-384", "SHA-512")
                result = listOf("Calculando hashes...")
                val out = withContext(Dispatchers.IO) {
                    runCatching {
                        val digests = algs.map { it to java.security.MessageDigest.getInstance(it) }
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val buf = ByteArray(16 * 1024)
                            var n = stream.read(buf)
                            while (n > 0) {
                                digests.forEach { (_, md) -> md.update(buf, 0, n) }
                                n = stream.read(buf)
                            }
                        } ?: error("Cannot open file")
                        digests.map { (alg, md) ->
                            val hex = md.digest().joinToString("") { "%02x".format(it) }
                            "$alg:\n$hex"
                        }
                    }.getOrElse { listOf("Error: ${it.message}") }
                }
                result = out
            }
        }
    }

    Scaffold(topBar = { TraceXTopBar(stringResource(R.string.tool_dev_utils), onBack) }) { padding ->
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
                listOf("Base64", "URL", "Hex", "Hash", "UUID", "Pass").forEach { t ->
                    FilterChip(
                        selected = tab == t,
                        colors = traceXFilterChipColors(),
                        onClick = { tab = t },
                        label = { Text(t) }
                    )
                }
            }
            if (tab !in listOf("UUID", "Pass")) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.dev_input)) },
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            when (tab) {
                "Base64" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = urlSafeBase64, onCheckedChange = { urlSafeBase64 = it })
                        Text(stringResource(R.string.dev_url_safe), fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.base64Encode(input, urlSafeBase64)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_encode)) }
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.base64Decode(input, urlSafeBase64)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_decode)) }
                    }
                }
                "URL" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.urlEncode(input)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_encode)) }
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.urlDecode(input)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_decode)) }
                    }
                }
                "Hex" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.hexEncode(input)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_to_hex)) }
                        Button(
                            onClick = { result = listOf(DevCryptoEngine.hexDecode(input)) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_from_hex)) }
                    }
                }
                "Hash" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                result = listOf("MD5", "SHA-1", "SHA-256", "SHA-384", "SHA-512").map { alg ->
                                    "$alg:\n${DevCryptoEngine.hash(input, alg)}"
                                }
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_gen_hashes)) }
                        OutlinedButton(
                            onClick = { hashFileLauncher.launch(arrayOf("*/*")) },
                            colors = traceXOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dev_hash_file)) }
                    }
                }
                "UUID" -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = uuidUpper, onCheckedChange = { uuidUpper = it })
                            Text(stringResource(R.string.dev_uppercase), fontSize = 13.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = uuidHyphens, onCheckedChange = { uuidHyphens = it })
                            Text(stringResource(R.string.dev_hyphens), fontSize = 13.sp)
                        }
                    }
                    Button(
                        onClick = { result = DevCryptoEngine.generateUuids(8, uppercase = uuidUpper, withHyphens = uuidHyphens) },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.dev_gen_uuids)) }
                }
                else -> {
                    val entropy = DevCryptoEngine.passwordEntropyBits(passLen, passUpper, passDigits, passSymbols).roundToInt()
                    Text(stringResource(R.string.dev_pass_length, passLen, entropy), fontSize = 13.sp)
                    Slider(
                        value = passLen.toFloat(),
                        onValueChange = { passLen = it.roundToInt().coerceIn(8, 64) },
                        valueRange = 8f..64f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = passUpper, onCheckedChange = { passUpper = it })
                        Text(stringResource(R.string.dev_uppercase), fontSize = 12.sp)
                        Checkbox(checked = passDigits, onCheckedChange = { passDigits = it })
                        Text(stringResource(R.string.dev_digits), fontSize = 12.sp)
                        Checkbox(checked = passSymbols, onCheckedChange = { passSymbols = it })
                        Text(stringResource(R.string.dev_symbols), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            result = (1..5).map {
                                DevCryptoEngine.generatePassword(passLen, passUpper, passDigits, passSymbols)
                            }
                        },
                        colors = traceXPrimaryButtonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.dev_gen_passwords)) }
                }
            }
            TerminalOutputBox(lines = result, modifier = Modifier.weight(1f))
        }
    }
}
