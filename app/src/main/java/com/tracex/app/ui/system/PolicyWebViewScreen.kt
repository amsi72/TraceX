package com.tracex.app.ui.system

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
import com.tracex.app.ui.components.TraceXStandardTopBar

@Composable
fun PolicyWebViewScreen(
    url: String,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.about_privacy),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            factory = { context ->
                WebView(context).apply {
                    webViewClient = WebViewClient()
                    settings.javaScriptEnabled = false
                    loadUrl(url)
                }
            }
        )
    }
}
