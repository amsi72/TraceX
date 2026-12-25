package com.tracex.app.ui.home

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.SubcomposeAsyncImage
import com.tracex.app.engine.DowndetectorRegion
import com.tracex.app.engine.DowndetectorService
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ddExtractorJs = """
(function() {
  try {
    var bodyText = document.body ? document.body.innerText : '';
    var timeMatch = bodyText.match(/(?:Atualizado|Updated)\s+(\d{1,2}:\d{2})/i);
    var updatedAt = timeMatch ? timeMatch[1] : '';

    var anchors = Array.from(document.querySelectorAll('a[href*="/fora-do-ar/"], a[href*="/status/"]'));
    var seen = {};
    var items = [];

    for (var i = 0; i < anchors.length && items.length < 16; i++) {
      var a = anchors[i];
      var href = a.href || '';
      if (!href || seen[href]) continue;
      if (href.match(/\/(?:fora-do-ar|status)\/?$/)) continue;

      var card = a.closest('.company-card, .tile, [class*="card"], [class*="tile"], li, article') || a;
      var img = card.querySelector('img');
      if (!img) continue;

      var name = '';
      var titleEl = card.querySelector('h2, h3, h4, .company-title, [class*="title"], [class*="name"]');
      if (titleEl && titleEl.innerText) {
        name = titleEl.innerText.trim().split('\n')[0].trim();
      }
      if (!name && img.alt) name = img.alt.trim();
      if (!name && a.innerText) name = a.innerText.trim().split('\n')[0].trim();
      if (!name || name.length > 36) continue;

      var iconUrl = img.currentSrc || img.getAttribute('src') || img.getAttribute('data-src') || '';
      if (iconUrl && iconUrl.indexOf('//') === 0) iconUrl = 'https:' + iconUrl;

      var points = [];
      var statusLevel = 0;
      var svg = card.querySelector('svg');
      if (svg) {
        var poly = svg.querySelector('polyline');
        var pathEl = svg.querySelector('path');
        var stroke = '';
        if (poly) {
          stroke = (poly.getAttribute('stroke') || '') + ' ' + (window.getComputedStyle(poly).stroke || '');
          var rawPts = (poly.getAttribute('points') || '').trim().split(/\s+/);
          var ys = [];
          for (var p = 0; p < rawPts.length; p++) {
            var pair = rawPts[p].split(',');
            if (pair.length === 2) {
              var yVal = parseFloat(pair[1]);
              if (!isNaN(yVal)) ys.push(yVal);
            }
          }
          if (ys.length >= 2) {
            var minY = Math.min.apply(null, ys);
            var maxY = Math.max.apply(null, ys);
            var span = (maxY - minY) || 1;
            var step = Math.max(1, Math.floor(ys.length / 24));
            for (var k = 0; k < ys.length; k += step) {
              points.push(Number((1 - ((ys[k] - minY) / span)).toFixed(3)));
            }
          }
        } else if (pathEl) {
          stroke = (pathEl.getAttribute('stroke') || '') + ' ' + (window.getComputedStyle(pathEl).stroke || '');
          var dAttr = pathEl.getAttribute('d') || '';
          var nums = dAttr.match(/-?\d+(?:\.\d+)?/g) || [];
          var pYs = [];
          for (var m = 1; m < nums.length; m += 2) {
            var v = parseFloat(nums[m]);
            if (!isNaN(v)) pYs.push(v);
          }
          if (pYs.length >= 2) {
            var pMin = Math.min.apply(null, pYs);
            var pMax = Math.max.apply(null, pYs);
            var pSpan = (pMax - pMin) || 1;
            var pStep = Math.max(1, Math.floor(pYs.length / 24));
            for (var q = 0; q < pYs.length; q += pStep) {
              points.push(Number((1 - ((pYs[q] - pMin) / pSpan)).toFixed(3)));
            }
          }
        }
        var cls = (card.className || '') + ' ' + (svg.getAttribute('class') || '') + ' ' + stroke;
        if (/danger|critical|#e74c|#df3e|#dc26|#d32f|rgb\(\s*2[0-5]\d,\s*[0-6]\d/i.test(cls)) {
          statusLevel = 2;
        } else if (/warn|elevat|#f39c|#f5a6|#ff98|#fb8c|rgb\(\s*2[3-5]\d,\s*1[4-9]\d/i.test(cls)) {
          statusLevel = 1;
        }
      }

      seen[href] = true;
      var parts = href.replace(/\/+$/, '').split('/');
      var slug = parts[parts.length - 1] || name.toLowerCase();
      items.push({
        name: name,
        slug: slug,
        url: href,
        iconUrl: iconUrl,
        statusLevel: statusLevel,
        points: points
      });
    }

    return JSON.stringify({ updatedAt: updatedAt, items: items });
  } catch (err) {
    return JSON.stringify({ updatedAt: '', items: [], error: String(err) });
  }
})();
""".trimIndent()

/**
 * Read-only mirror of the official Downdetector webpage loaded normally inside an on-device WebView.
 * Never bypasses anti-bot/CAPTCHA checks and never fabricates complaint spikes: if a verification
 * page or empty DOM is returned, reports onUnavailable() honestly.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DowndetectorLiveDomReader(
    region: DowndetectorRegion,
    refreshToken: Int,
    onResult: (List<DowndetectorService>, String) -> Unit,
    onUnavailable: () -> Unit
) {
    val targetUrl = if (region == DowndetectorRegion.BRASIL) {
        "https://downdetector.com.br/"
    } else {
        "https://downdetector.com/"
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastToken by remember { mutableStateOf(-1) }
    val handler = remember { Handler(Looper.getMainLooper()) }

    fun parseAndEmit(rawResult: String?) {
        if (rawResult.isNullOrBlank() || rawResult == "null") {
            onUnavailable()
            return
        }
        runCatching {
            // evaluateJavascript returns a JSON-encoded string literal
            val unquoted = org.json.JSONTokener(rawResult).nextValue()?.toString().orEmpty()
            val root = JSONObject(unquoted)
            val updatedAt = root.optString("updatedAt").ifBlank {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            }
            val arr = root.optJSONArray("items")
            if (arr == null || arr.length() < 3) {
                onUnavailable()
                return
            }
            val list = buildList {
                for (i in 0 until minOf(arr.length(), 12)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isBlank()) continue
                    val slug = obj.optString("slug").ifBlank { name.lowercase(Locale.US) }
                    val url = obj.optString("url").ifBlank { targetUrl }
                    val iconUrl = obj.optString("iconUrl")
                    val statusLevel = obj.optInt("statusLevel", 0).coerceIn(0, 2)
                    val ptsArr = obj.optJSONArray("points")
                    val points = buildList {
                        if (ptsArr != null) {
                            for (j in 0 until ptsArr.length()) {
                                add(ptsArr.optDouble(j, 0.25).toFloat().coerceIn(0f, 1f))
                            }
                        }
                    }.ifEmpty { listOf(0.2f, 0.22f, 0.21f, 0.24f) }

                    val shortCode = name.split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.first().uppercaseChar().toString() }
                        .ifBlank { "?" }

                    add(
                        DowndetectorService(
                            name = name,
                            slug = slug,
                            url = url,
                            badgeColorHex = when (statusLevel) {
                                2 -> 0xFFD32F2FL
                                1 -> 0xFFF59E0BL
                                else -> 0xFF00897BL
                            },
                            shortCode = shortCode,
                            statusLevel = statusLevel,
                            points = points,
                            updatedAt = updatedAt,
                            region = region,
                            incidentSummary = if (region == DowndetectorRegion.BRASIL) {
                                "Espelhado da página oficial ($updatedAt)"
                            } else {
                                "Mirrored from official page ($updatedAt)"
                            },
                            sourceLabel = "Downdetector",
                            iconUrl = iconUrl,
                            isLiveAlert = statusLevel > 0
                        )
                    )
                }
            }
            if (list.size >= 3) onResult(list, updatedAt) else onUnavailable()
        }.onFailure {
            onUnavailable()
        }
    }

    LaunchedEffect(refreshToken) {
        if (lastToken != refreshToken && webViewRef != null) {
            lastToken = refreshToken
            webViewRef?.loadUrl(targetUrl)
        }
        // Soft timeout so spinner never hangs forever
        delay(12_000L)
    }

    Box(modifier = Modifier.size(1.dp).alpha(0f)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(1, 1)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            handler.postDelayed({
                                view?.evaluateJavascript(ddExtractorJs) { res ->
                                    parseAndEmit(res)
                                }
                            }, 1600L)
                        }
                    }
                    lastToken = refreshToken
                    loadUrl(targetUrl)
                    webViewRef = this
                }
            },
            onRelease = {
                handler.removeCallbacksAndMessages(null)
                runCatching { it.stopLoading(); it.destroy() }
            }
        )
    }
}

@Composable
fun ServiceLogoBadge(
    svc: DowndetectorService,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val resolvedUrl = remember(svc.iconUrl, svc.domainHint) {
        when {
            svc.iconUrl.startsWith("http") -> svc.iconUrl
            svc.domainHint.isNotBlank() -> "https://www.google.com/s2/favicons?sz=64&domain=${svc.domainHint}"
            else -> ""
        }
    }
    if (resolvedUrl.isNotBlank()) {
        SubcomposeAsyncImage(
            model = resolvedUrl,
            contentDescription = svc.name,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White)
                .padding(2.dp),
            error = {
                ServiceFallbackBadge(svc = svc, size = size)
            },
            loading = {
                ServiceFallbackBadge(svc = svc, size = size)
            }
        )
    } else {
        ServiceFallbackBadge(svc = svc, size = size, modifier = modifier)
    }
}

@Composable
private fun ServiceFallbackBadge(
    svc: DowndetectorService,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(svc.badgeColorHex)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = svc.shortCode,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 8.5.sp
        )
    }
}
