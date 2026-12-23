package com.tracex.app.ui.network

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXTopBar

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterConfigScreen(gatewayIp: String, onBack: () -> Unit) {
    val url = if (gatewayIp.startsWith("http")) gatewayIp else "http://${gatewayIp.ifBlank { "192.168.1.1" }}"
    Scaffold(
        topBar = { TraceXTopBar(title = stringResource(R.string.tool_router_config), onBack = onBack) }
    ) { padding ->
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(padding),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(url)
                }
            }
        )
    }
}
