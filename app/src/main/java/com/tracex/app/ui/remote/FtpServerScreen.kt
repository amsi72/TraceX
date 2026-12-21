package com.tracex.app.ui.remote

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tracex.app.R
import com.tracex.app.engine.FtpServerService
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import com.tracex.app.ui.theme.StatusGreen

@Composable
fun FtpServerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var port by remember { mutableStateOf(FtpServerService.activePort.toString()) }
    var user by remember { mutableStateOf("tracex") }
    var pass by remember { mutableStateOf("1234") }
    var running by remember { mutableStateOf(FtpServerService.isRunning) }
    var localIp by remember { mutableStateOf("--") }

    LaunchedEffect(Unit) {
        localIp = NetworkInfoEngine.loadDetails(context).localIpv4
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_ftp_server), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Porta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Usuário") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Senha") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Button(
                onClick = {
                    val intent = Intent(context, FtpServerService::class.java)
                    if (running) {
                        intent.action = FtpServerService.ACTION_STOP
                        context.startService(intent)
                        running = false
                    } else {
                        intent.putExtra(FtpServerService.EXTRA_PORT, port.toIntOrNull() ?: 2121)
                        intent.putExtra(FtpServerService.EXTRA_USER, user.ifBlank { "tracex" })
                        intent.putExtra(FtpServerService.EXTRA_PASS, pass.ifBlank { "1234" })
                        ContextCompat.startForegroundService(context, intent)
                        running = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (running) stringResource(R.string.action_stop) else stringResource(R.string.action_start))
            }

            if (running) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, StatusGreen)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Servidor FTP em execução", fontWeight = FontWeight.Bold, color = StatusGreen)
                        Text("ftp://$localIp:$port", fontFamily = FontFamily.Monospace)
                        Text("Usuário: $user • Senha: $pass", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
