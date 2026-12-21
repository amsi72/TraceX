package com.tracex.app.ui.tools

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.DnsToolsEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun DnsAuditScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var domain by remember { mutableStateOf("google.com") }
    var loading by remember { mutableStateOf(false) }
    var auditRows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_dns_audit), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = domain,
                onValueChange = { domain = it.replace(" ", "") },
                label = { Text("Domínio para auditoria") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        auditRows = DnsToolsEngine.auditDomain(domain)
                        loading = false
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (loading) "Auditando…" else stringResource(R.string.action_start))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(auditRows) { (k, v) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(k, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(v, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
