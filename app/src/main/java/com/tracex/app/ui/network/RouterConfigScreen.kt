package com.tracex.app.ui.network

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterConfigScreen(gatewayIp: String, onBack: () -> Unit) {
    val initialUrl = if (gatewayIp.startsWith("http")) gatewayIp else "http://${gatewayIp.ifBlank { "192.168.1.1" }}"
    var urlInput by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingAuth by remember { mutableStateOf<HttpAuthHandler?>(null) }
    var pendingSsl by remember { mutableStateOf<SslErrorHandler?>(null) }
    var authUser by remember { mutableStateOf("admin") }
    var authPass by remember { mutableStateOf("") }

    BackHandler(enabled = webViewRef?.canGoBack() == true) {
        webViewRef?.goBack()
    }

    pendingAuth?.let { handler ->
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                pendingAuth = null
            },
            title = { Text(stringResource(R.string.tool_router_config)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = authUser,
                        onValueChange = { authUser = it },
                        label = { Text(stringResource(R.string.remote_user)) },
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = authPass,
                        onValueChange = { authPass = it },
                        label = { Text(stringResource(R.string.remote_pass)) },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = traceXPrimaryButtonColors(),
                    onClick = {
                        handler.proceed(authUser, authPass)
                        pendingAuth = null
                    }
                ) { Text(stringResource(R.string.remote_send)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    handler.cancel()
                    pendingAuth = null
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    pendingSsl?.let { handler ->
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                pendingSsl = null
            },
            title = { Text(stringResource(R.string.router_ssl_title)) },
            text = { Text(stringResource(R.string.router_ssl_msg)) },
            confirmButton = {
                Button(
                    colors = traceXPrimaryButtonColors(),
                    onClick = {
                        handler.proceed()
                        pendingSsl = null
                    }
                ) { Text(stringResource(R.string.router_ssl_continue)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    handler.cancel()
                    pendingSsl = null
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tool_router_config),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val normalized = if (urlInput.startsWith("http://") || urlInput.startsWith("https://")) urlInput.trim() else "http://${urlInput.trim()}"
                        urlInput = normalized
                        webViewRef?.loadUrl(normalized)
                    },
                    colors = traceXPrimaryButtonColors()
                ) {
                    Text("Ir")
                }
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedHttpAuthRequest(
                                view: WebView?,
                                handler: HttpAuthHandler?,
                                host: String?,
                                realm: String?
                            ) {
                                if (handler != null) pendingAuth = handler
                            }

                            @SuppressLint("WebViewClientOnReceivedSslError")
                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                if (handler != null) pendingSsl = handler
                            }
                        }
                        loadUrl(initialUrl)
                        webViewRef = this
                    }
                },
                onRelease = { it.destroy() }
            )
        }
    }
}
