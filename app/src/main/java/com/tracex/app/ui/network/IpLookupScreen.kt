package com.tracex.app.ui.network

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

@Composable
fun IpLookupScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(title = stringResource(R.string.tool_ip_lookup), onBack = onBack)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("IP ou Domínio (vazio = seu IP público)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        resultText = withContext(Dispatchers.IO) {
                            runCatching {
                                val target = query.trim()
                                val url = if (target.isBlank()) "http://ip-api.com/json/" else "http://ip-api.com/json/$target"
                                val req = Request.Builder().url(url).build()
                                OkHttpClient().newCall(req).execute().use { resp ->
                                    val json = JSONObject(resp.body?.string().orEmpty())
                                    buildString {
                                        appendLine("IP: ${json.optString("query", "--")}")
                                        appendLine("Status: ${json.optString("status", "--")}")
                                        appendLine("País: ${json.optString("country", "--")} (${json.optString("countryCode", "--")})")
                                        appendLine("Região: ${json.optString("regionName", "--")}")
                                        appendLine("Cidade: ${json.optString("city", "--")}")
                                        appendLine("ISP: ${json.optString("isp", "--")}")
                                        appendLine("Org: ${json.optString("org", "--")}")
                                        appendLine("AS: ${json.optString("as", "--")}")
                                        appendLine("Fuso: ${json.optString("timezone", "--")}")
                                        append("Lat/Lon: ${json.optDouble("lat", 0.0)}, ${json.optDouble("lon", 0.0)}")
                                    }
                                }
                            }.getOrElse { "Erro: ${it.message}" }
                        }
                        loading = false
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (loading) "Consultando…" else stringResource(R.string.action_query))
            }
            if (resultText.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = resultText,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
