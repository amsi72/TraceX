package com.tracex.app.ui.network

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import android.annotation.SuppressLint
import android.webkit.HttpAuthHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.engine.NetworkInfoEngine
import com.tracex.app.ui.components.TraceXStandardTopBar

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var gatewayUrl by remember { mutableStateOf<String?>(null) }
    var pendingAuthHandler by remember { mutableStateOf<HttpAuthHandler?>(null) }

    LaunchedEffect(Unit) {
        val details = NetworkInfoEngine.loadDetails(context)
        val gw = if (details.gateway != "--") details.gateway else "192.168.1.1"
        gatewayUrl = "http://$gw"
    }

    Scaffold(
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.tool_router_config),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        val url = gatewayUrl
        if (url != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedHttpAuthRequest(
                                view: WebView?,
                                handler: HttpAuthHandler?,
                                host: String?,
                                realm: String?
                            ) {
                                pendingAuthHandler = handler
                            }
                        }
                        loadUrl(url)
                    }
                }
            )
        }
    }

    val handler = pendingAuthHandler
    if (handler != null) {
        var user by remember { mutableStateOf("admin") }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                pendingAuthHandler = null
            },
            title = { Text("Autenticação do Roteador") },
            text = {
                Column {
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Usuário") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Senha") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        handler.proceed(user, pass)
                        pendingAuthHandler = null
                    }
                ) { Text("Entrar") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        handler.cancel()
                        pendingAuthHandler = null
                    }
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
