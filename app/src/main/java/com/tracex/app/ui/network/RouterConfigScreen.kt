package com.tracex.app.ui.network

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedButtonColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterConfigScreen(gatewayIp: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val cleanGw = gatewayIp.trim().takeIf { it.isNotBlank() && it != "N/A" && it != "0.0.0.0" } ?: "192.168.1.1"
    val initialUrl = if (cleanGw.startsWith("http://") || cleanGw.startsWith("https://")) cleanGw else "http://$cleanGw"

    var urlInput by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingAuth by remember { mutableStateOf<HttpAuthHandler?>(null) }
    var pendingSsl by remember { mutableStateOf<SslErrorHandler?>(null) }
    var authUser by remember { mutableStateOf("admin") }
    var authPass by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }

    val vpnActive = remember {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }.getOrDefault(false)
    }

    val quickGateways = remember(cleanGw) {
        val baseHost = cleanGw.removePrefix("http://").removePrefix("https://").substringBefore("/")
        listOf(baseHost, "192.168.3.1", "192.168.1.1", "192.168.0.1", "10.0.0.1", "192.168.15.1").distinct()
    }

    fun normalizeUrl(raw: String): String {
        val t = sanitizeHostInput(raw)
        return when {
            t.isBlank() -> "http://192.168.1.1"
            t.startsWith("http://") || t.startsWith("https://") -> t
            else -> "http://$t"
        }
    }

    fun navigateToUrl(raw: String) {
        val target = normalizeUrl(raw)
        urlInput = target
        loadError = null
        loadProgress = 10
        webViewRef?.loadUrl(target)
    }

    fun openExternal(raw: String) {
        val target = normalizeUrl(raw)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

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
                        singleLine = true,
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = authPass,
                        onValueChange = { authPass = it },
                        label = { Text(stringResource(R.string.remote_pass)) },
                        singleLine = true,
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
                    IconButton(onClick = { openExternal(urlInput) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.open_external_browser)
                        )
                    }
                    IconButton(onClick = {
                        loadError = null
                        loadProgress = 10
                        webViewRef?.reload() ?: navigateToUrl(urlInput)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = sanitizeHostInput(it) },
                        singleLine = true,
                        keyboardOptions = uriKeyboardOptions(),
                        colors = traceXOutlinedTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { navigateToUrl(urlInput) },
                        colors = traceXPrimaryButtonColors()
                    ) {
                        Text(stringResource(R.string.router_go))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickGateways.forEach { gw ->
                        val isHttps = urlInput.startsWith("https://")
                        val target = "${if (isHttps) "https" else "http"}://$gw"
                        FilterChip(
                            selected = urlInput.contains(gw),
                            onClick = { navigateToUrl(target) },
                            label = { Text(gw, fontSize = 11.sp) },
                            colors = traceXFilterChipColors()
                        )
                    }
                    FilterChip(
                        selected = urlInput.startsWith("https://"),
                        onClick = {
                            val flipped = if (urlInput.startsWith("https://")) {
                                urlInput.replaceFirst("https://", "http://")
                            } else {
                                "https://${urlInput.removePrefix("http://")}"
                            }
                            navigateToUrl(flipped)
                        },
                        label = { Text(if (urlInput.startsWith("https://")) "HTTPS" else "HTTP", fontSize = 11.sp) },
                        colors = traceXFilterChipColors()
                    )
                }

                if (vpnActive) {
                    Text(
                        text = stringResource(R.string.router_vpn_notice),
                        fontSize = 11.sp,
                        color = StatusAmber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StatusAmber.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }

            if (loadError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .border(1.dp, StatusRed.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.router_load_error, loadError.orEmpty()),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StatusRed
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val alt = if (urlInput.startsWith("http://")) {
                                    urlInput.replaceFirst("http://", "https://")
                                } else {
                                    urlInput.replaceFirst("https://", "http://")
                                }
                                navigateToUrl(alt)
                            },
                            colors = traceXOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (urlInput.startsWith("http://")) "HTTPS" else "HTTP", fontSize = 12.sp)
                        }
                        Button(
                            onClick = { openExternal(urlInput) },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.open_external_browser), fontSize = 12.sp)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .background(Color.White)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.WHITE)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loadProgress = 100
                                    if (!url.isNullOrBlank()) urlInput = url
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        loadProgress = 100
                                        loadError = error?.description?.toString() ?: "ERR_CONNECTION_FAILED"
                                    }
                                }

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
}
