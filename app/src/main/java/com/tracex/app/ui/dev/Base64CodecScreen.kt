package com.tracex.app.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.engine.DevCryptoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar

@Composable
fun Base64CodecScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val copiedMsg = stringResource(R.string.action_copied)
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var urlSafe by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_base64), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(selected = urlSafe, onClick = { urlSafe = !urlSafe }, label = { Text("URL-Safe") })
            OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Entrada") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { output = DevCryptoEngine.base64Encode(input, urlSafe) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text(stringResource(R.string.action_encode))
                }
                OutlinedButton(onClick = { output = DevCryptoEngine.base64Decode(input, urlSafe) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text(stringResource(R.string.action_decode))
                }
            }
            OutlinedTextField(value = output, onValueChange = {}, readOnly = true, label = { Text("Resultado") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Base64", output))
                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) { Text(stringResource(R.string.action_copy)) }
        }
    }
}
