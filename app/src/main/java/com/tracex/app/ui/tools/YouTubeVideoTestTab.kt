package com.tracex.app.ui.tools

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.engine.VideoTestRecord
import com.tracex.app.engine.VideoTierResult
import com.tracex.app.engine.VideoTierStatus
import com.tracex.app.engine.WebVideoTestEngine
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.delay

private val CoralAccent = Color(0xFFFF7070)
private val PlayGray = Color(0xFF8A94A6)
private val SummaryNavy = Color(0xFF0D2440)

data class YouTubePreset(val label: String, val videoId: String)

private val youtubePresets = listOf(
    YouTubePreset("Big Buck Bunny 4K", "aqz-KE-bpKQ"),
    YouTubePreset("Costa Rica 4K", "LXb3EKWsInQ"),
    YouTubePreset("YT Developers", "M7lc1UVf-VE"),
    YouTubePreset("Demo Waves", "ScMzIvxBSi4")
)

private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
private val youtubeUrlRegex = Regex(
    "(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
)

private fun extractYouTubeVideoId(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (youtubeIdRegex.matches(trimmed)) return trimmed
    return youtubeUrlRegex.find(trimmed)?.groupValues?.getOrNull(1)
}

private fun formatYouTubeQuality(code: String): String = when (code.lowercase()) {
    "tiny" -> "144p"
    "small" -> "240p"
    "medium" -> "360p"
    "large" -> "480p"
    "hd720" -> "720p"
    "hd1080" -> "1080p"
    "hd1440" -> "1440p"
    "hd2160" -> "2160p"
    "highres" -> "4K+"
    "auto", "" -> "—"
    else -> code
}

private fun qualityRank(code: String): Int = when (code.lowercase()) {
    "tiny" -> 1
    "small" -> 2
    "medium" -> 3
    "large" -> 4
    "hd720" -> 5
    "hd1080" -> 6
    "hd1440" -> 7
    "hd2160" -> 8
    "highres" -> 9
    else -> 0
}

private fun estimatedBitrateForQuality(label: String): Double = when (label) {
    "144p" -> 0.15
    "240p" -> 0.40
    "360p" -> 0.75
    "480p" -> 1.50
    "720p" -> 3.50
    "1080p" -> 6.00
    "1440p" -> 12.00
    "2160p" -> 25.00
    "4K+" -> 35.00
    else -> 0.0
}

private fun buildYouTubePlayerHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<style>
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    background: #07101C;
    overflow: hidden;
  }
  #player {
    width: 100%;
    height: 100%;
    border: 0;
  }
</style>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var player = null;
  var telemetryTimer = null;
  var lastQualities = '';

  function notifyQualities() {
    try {
      if (!player || typeof player.getAvailableQualityLevels !== 'function') return;
      var list = player.getAvailableQualityLevels() || [];
      var csv = list.join(',');
      if (csv && csv !== lastQualities) {
        lastQualities = csv;
        TraceXYT.onAvailableQualities(csv);
      }
    } catch (e) {}
  }

  function startTelemetry() {
    if (telemetryTimer) clearInterval(telemetryTimer);
    telemetryTimer = setInterval(function() {
      try {
        if (!player || typeof player.getPlayerState !== 'function') return;
        var st = player.getPlayerState();
        var q = (typeof player.getPlaybackQuality === 'function') ? (player.getPlaybackQuality() || '') : '';
        var frac = (typeof player.getVideoLoadedFraction === 'function') ? (player.getVideoLoadedFraction() || 0) : 0;
        var cur = (typeof player.getCurrentTime === 'function') ? (player.getCurrentTime() || 0) : 0;
        var dur = (typeof player.getDuration === 'function') ? (player.getDuration() || 0) : 0;
        TraceXYT.onTelemetry(frac, cur, dur, st, q);
        notifyQualities();
      } catch (e) {}
    }, 350);
  }

  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      videoId: '$videoId',
      host: 'https://www.youtube-nocookie.com',
      playerVars: {
        autoplay: 0,
        controls: 1,
        playsinline: 1,
        rel: 0,
        modestbranding: 1,
        enablejsapi: 1,
        origin: 'https://www.youtube-nocookie.com'
      },
      events: {
        onReady: function() {
          TraceXYT.onReady();
          notifyQualities();
          startTelemetry();
        },
        onStateChange: function(e) {
          TraceXYT.onStateChange(e.data);
          notifyQualities();
        },
        onPlaybackQualityChange: function(e) {
          TraceXYT.onQualityChange(e.data || '');
        },
        onError: function(e) {
          TraceXYT.onError(e.data || -1);
        }
      }
    });
  }

  window.txStartPlay = function() {
    try {
      if (player && typeof player.playVideo === 'function') {
        player.playVideo();
      }
    } catch (e) {}
  };

  window.txPausePlay = function() {
    try {
      if (player && typeof player.pauseVideo === 'function') {
        player.pauseVideo();
      }
    } catch (e) {}
  };

  window.txRestart = function() {
    try {
      if (player && typeof player.seekTo === 'function') {
        player.seekTo(0, true);
        player.playVideo();
      }
    } catch (e) {}
  };

  window.txRequestQuality = function(q) {
    try {
      if (player && typeof player.setPlaybackQuality === 'function') {
        if (typeof player.setPlaybackQualityRange === 'function') {
          player.setPlaybackQualityRange(q, q);
        }
        player.setPlaybackQuality(q);
      }
    } catch (e) {}
  };

  window.txLoadVideo = function(id) {
    try {
      lastQualities = '';
      if (player && typeof player.loadVideoById === 'function') {
        player.loadVideoById(id);
      }
    } catch (e) {}
  };
</script>
</body>
</html>
""".trimIndent()

private class YouTubeJsBridge(
    private val onReadyCb: () -> Unit,
    private val onStateCb: (Int) -> Unit,
    private val onQualityCb: (String) -> Unit,
    private val onQualitiesCb: (List<String>) -> Unit,
    private val onErrorCb: (Int) -> Unit,
    private val onTelemetryCb: (Double, Double, Double, Int, String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onReady() {
        mainHandler.post { onReadyCb() }
    }

    @JavascriptInterface
    fun onStateChange(state: Int) {
        mainHandler.post { onStateCb(state) }
    }

    @JavascriptInterface
    fun onQualityChange(quality: String) {
        mainHandler.post { onQualityCb(quality) }
    }

    @JavascriptInterface
    fun onAvailableQualities(csv: String) {
        val list = csv.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "auto" }
        mainHandler.post { onQualitiesCb(list) }
    }

    @JavascriptInterface
    fun onError(code: Int) {
        mainHandler.post { onErrorCb(code) }
    }

    @JavascriptInterface
    fun onTelemetry(loadedFraction: Double, currentTime: Double, duration: Double, state: Int, quality: String) {
        mainHandler.post { onTelemetryCb(loadedFraction, currentTime, duration, state, quality) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeVideoTestTab(
    onSaveRecord: (VideoTestRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var activeVideoId by remember { mutableStateOf(youtubePresets.first().videoId) }
    var urlInput by remember { mutableStateOf(youtubePresets.first().videoId) }
    var inputError by remember { mutableStateOf<String?>(null) }

    var playerReady by remember { mutableStateOf(false) }
    var playerState by remember { mutableIntStateOf(-1) }
    var currentQualityRaw by remember { mutableStateOf("") }
    var bestQualityRaw by remember { mutableStateOf("") }
    var selectedQualityReq by remember { mutableStateOf<String?>(null) }
    var availableQualities by remember { mutableStateOf<List<String>>(emptyList()) }
    var playerErrorCode by remember { mutableStateOf<Int?>(null) }

    var isRunning by remember { mutableStateOf(false) }
    var hasStartedPlaying by remember { mutableStateOf(false) }
    var playingMs by remember { mutableLongStateOf(0L) }
    var bufferingMs by remember { mutableLongStateOf(0L) }
    var loadedFraction by remember { mutableDoubleStateOf(0.0) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    val qualityPlayMap = remember { mutableStateMapOf<String, Long>() }
    val qualityBufferMap = remember { mutableStateMapOf<String, Long>() }
    val spikeSamples = remember { mutableStateListOf<Float>().apply { repeat(36) { add(0.04f) } } }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val currentQualityLabel = formatYouTubeQuality(currentQualityRaw)
    val bestQualityLabel = formatYouTubeQuality(bestQualityRaw)

    fun resetMetrics() {
        playingMs = 0L
        bufferingMs = 0L
        hasStartedPlaying = false
        bestQualityRaw = ""
        playerErrorCode = null
        savedBanner = null
        qualityPlayMap.clear()
        qualityBufferMap.clear()
        spikeSamples.clear()
        repeat(36) { spikeSamples.add(0.04f) }
    }

    fun saveCurrentSession() {
        if (playingMs == 0L && bufferingMs == 0L) return
        val (netType, netName) = WebVideoTestEngine.detectNetworkInfo(context)
        val keys = (qualityPlayMap.keys + qualityBufferMap.keys).distinct()
            .sortedBy { qualityRank(it) }
        val tiers = if (keys.isNotEmpty()) {
            keys.map { code ->
                val lbl = formatYouTubeQuality(code)
                val pMs = qualityPlayMap[code] ?: 0L
                val bMs = qualityBufferMap[code] ?: 0L
                val status = when {
                    pMs == 0L && bMs > 0L -> VideoTierStatus.FAIL
                    bMs > pMs / 3L && bMs > 500L -> VideoTierStatus.STALL
                    else -> VideoTierStatus.SMOOTH
                }
                VideoTierResult(
                    label = "YT $lbl",
                    targetBitrateMbps = estimatedBitrateForQuality(lbl),
                    playTimeMs = pMs,
                    bufferTimeMs = bMs,
                    achievedMbps = estimatedBitrateForQuality(lbl),
                    status = status
                )
            }
        } else {
            val lbl = bestQualityLabel.takeIf { it != "—" } ?: currentQualityLabel
            listOf(
                VideoTierResult(
                    label = "YT $lbl",
                    targetBitrateMbps = estimatedBitrateForQuality(lbl),
                    playTimeMs = playingMs,
                    bufferTimeMs = bufferingMs,
                    achievedMbps = estimatedBitrateForQuality(lbl),
                    status = if (bufferingMs > playingMs / 3L && bufferingMs > 500L) VideoTierStatus.STALL else VideoTierStatus.SMOOTH
                )
            )
        }
        val avgMbps = tiers.map { it.achievedMbps }.filter { it > 0.0 }.let {
            if (it.isNotEmpty()) it.average() else 0.0
        }
        val bestLabel = bestQualityLabel.takeIf { it != "—" } ?: currentQualityLabel
        val record = VideoTestRecord(
            id = System.currentTimeMillis(),
            timestamp = System.currentTimeMillis(),
            networkType = netType,
            networkName = "$netName (YouTube)",
            bestResolution = if (bestLabel == "—") "YT" else "YT $bestLabel",
            totalPlayMs = playingMs,
            totalBufferMs = bufferingMs,
            avgThroughputMbps = avgMbps,
            tiers = tiers
        )
        onSaveRecord(record)
        savedBanner = "${record.bestResolution} • ${playingMs} ms / ${bufferingMs} ms"
    }

    fun startTest() {
        resetMetrics()
        isRunning = true
        webViewRef?.evaluateJavascript("window.txRestart && window.txRestart();", null)
    }

    fun stopAndSave() {
        isRunning = false
        webViewRef?.evaluateJavascript("window.txPausePlay && window.txPausePlay();", null)
        saveCurrentSession()
    }

    fun loadNewVideo(id: String) {
        isRunning = false
        activeVideoId = id
        urlInput = id
        inputError = null
        playerErrorCode = null
        availableQualities = emptyList()
        selectedQualityReq = null
        currentQualityRaw = ""
        resetMetrics()
        webViewRef?.loadDataWithBaseURL(
            "https://www.youtube-nocookie.com",
            buildYouTubePlayerHtml(id),
            "text/html",
            "utf-8",
            null
        )
    }

    // Real 100ms sampling loop measuring actual YouTube IFrame Player states
    LaunchedEffect(isRunning, playerState, currentQualityRaw) {
        var lastTick = System.currentTimeMillis()
        while (isRunning) {
            delay(100L)
            val now = System.currentTimeMillis()
            val dt = (now - lastTick).coerceIn(0L, 400L)
            lastTick = now

            val qKey = currentQualityRaw.ifBlank { "auto" }
            when {
                playerState == 1 -> { // PLAYING
                    hasStartedPlaying = true
                    playingMs += dt
                    qualityPlayMap[qKey] = (qualityPlayMap[qKey] ?: 0L) + dt
                    spikeSamples.add(0.04f)
                }
                playerState == 3 || (!hasStartedPlaying && playerState != 2 && playerState != 0) -> {
                    // BUFFERING or initial startup waiting to play
                    bufferingMs += dt
                    qualityBufferMap[qKey] = (qualityBufferMap[qKey] ?: 0L) + dt
                    val prev = spikeSamples.lastOrNull() ?: 0.04f
                    val nextSpike = if (prev < 0.72f) (prev + 0.34f).coerceAtMost(0.95f) else 0.88f
                    spikeSamples.add(nextSpike)
                }
                playerState == 0 -> { // ENDED
                    isRunning = false
                    saveCurrentSession()
                    break
                }
                else -> {
                    spikeSamples.add(0.04f)
                }
            }
            while (spikeSamples.size > 36) {
                spikeSamples.removeAt(0)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    val invalidMsg = stringResource(R.string.v144_yt_invalid_id)

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top summary bar matching reference screenshot (coral play triangle, Play ms, Buffer ms, refresh)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SummaryNavy)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = CoralAccent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (playingMs > 0L || isRunning) "$playingMs" else "--",
                        color = CoralAccent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(R.string.v144_yt_play_time),
                        color = CoralAccent.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (bufferingMs > 0L || isRunning) "$bufferingMs" else "--",
                        color = if (bufferingMs > 0L) CoralAccent else Color.White.copy(alpha = 0.8f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(R.string.v144_yt_buffer_time),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        if (isRunning) startTest() else resetMetrics()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Embedded official YouTube IFrame player with real reported quality badge
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF07101C))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(0xFF07101C.toInt())
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            addJavascriptInterface(
                                YouTubeJsBridge(
                                    onReadyCb = { playerReady = true },
                                    onStateCb = { st ->
                                        playerState = st
                                        if (st == 1 && !hasStartedPlaying) {
                                            hasStartedPlaying = true
                                        }
                                    },
                                    onQualityCb = { q ->
                                        if (q.isNotBlank()) {
                                            currentQualityRaw = q
                                            if (qualityRank(q) > qualityRank(bestQualityRaw)) {
                                                bestQualityRaw = q
                                            }
                                        }
                                    },
                                    onQualitiesCb = { list ->
                                        availableQualities = list
                                    },
                                    onErrorCb = { code ->
                                        playerErrorCode = code
                                        if (code == 100 || code == 101 || code == 150) {
                                            isRunning = false
                                        }
                                    },
                                    onTelemetryCb = { frac, _, _, st, q ->
                                        loadedFraction = frac
                                        playerState = st
                                        if (q.isNotBlank()) {
                                            currentQualityRaw = q
                                            if (qualityRank(q) > qualityRank(bestQualityRaw)) {
                                                bestQualityRaw = q
                                            }
                                        }
                                    }
                                ),
                                "TraceXYT"
                            )
                            loadDataWithBaseURL(
                                "https://www.youtube-nocookie.com",
                                buildYouTubePlayerHtml(activeVideoId),
                                "text/html",
                                "utf-8",
                                null
                            )
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top-right white real quality badge matching reference screenshot
                Text(
                    text = if (currentQualityLabel != "—") currentQualityLabel else if (playerReady) "AUTO" else "…",
                    color = Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .background(Color.White, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // 3. Error fallback (e.g. embed disabled by owner: 101 / 150)
        if (playerErrorCode != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CoralAccent.copy(alpha = 0.14f))
                        .border(1.dp, CoralAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "YouTube IFrame error #$playerErrorCode",
                        color = CoralAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://www.youtube.com/watch?v=$activeVideoId")
                                        )
                                    )
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = CoralAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("YouTube", color = CoralAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Coral spike line chart with translucent fill (matching reference screenshot)
        item {
            YouTubeSpikeChart(
                points = spikeSamples.toList(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .padding(top = 4.dp)
            )
        }

        // 5. Horizontal two-color Play (gray) / Buffer (coral) ratio bar
        item {
            val totalMs = (playingMs + bufferingMs).coerceAtLeast(1L)
            val playWeight = if (playingMs + bufferingMs == 0L) 0.5f else (playingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            val bufferWeight = (1f - playWeight).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF1F2B3E))
            ) {
                if (playWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(playWeight)
                            .fillMaxHeight()
                            .background(PlayGray)
                    )
                }
                if (bufferWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(bufferWeight)
                            .fillMaxHeight()
                            .background(CoralAccent)
                    )
                }
            }
        }

        // 6. Start / Stop & Save pill button
        item {
            Button(
                onClick = { if (isRunning) stopAndSave() else startTest() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) Color(0xFFA8B0B5) else MaterialTheme.colorScheme.primary,
                    contentColor = if (isRunning) Color(0xFF0B1220) else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isRunning) {
                        "${stringResource(R.string.v144_yt_running)} • ${stringResource(R.string.v144_yt_stop_save)}"
                    } else {
                        stringResource(R.string.v144_yt_start)
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        if (savedBanner != null) {
            item {
                Text(
                    text = "✓ $savedBanner",
                    color = StatusGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 7. Available qualities chips + real quality info + ABR note
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.v144_yt_quality_label)}: $currentQualityLabel  •  MAX: $bestQualityLabel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Buffer ${(loadedFraction * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (availableQualities.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.v144_yt_available_qualities),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableQualities.forEach { qCode ->
                            FilterChip(
                                selected = selectedQualityReq == qCode || (selectedQualityReq == null && currentQualityRaw == qCode),
                                onClick = {
                                    selectedQualityReq = qCode
                                    webViewRef?.evaluateJavascript("window.txRequestQuality && window.txRequestQuality('$qCode');", null)
                                },
                                label = { Text(formatYouTubeQuality(qCode), fontSize = 11.sp) },
                                colors = traceXFilterChipColors()
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.v144_yt_abr_note),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
            }
        }

        // 8. Preset multi-resolution YouTube videos + custom URL/ID loader
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                youtubePresets.forEach { preset ->
                    FilterChip(
                        selected = activeVideoId == preset.videoId,
                        onClick = { loadNewVideo(preset.videoId) },
                        label = { Text(preset.label, fontSize = 11.sp) },
                        colors = traceXFilterChipColors()
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it.replace(" ", "")
                        inputError = null
                    },
                    label = { Text(stringResource(R.string.v144_yt_url_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    isError = inputError != null,
                    supportingText = inputError?.let { msg -> { Text(msg, color = CoralAccent, fontSize = 10.sp) } },
                    keyboardOptions = uriKeyboardOptions(),
                    trailingIcon = if (urlInput.isNotBlank()) {
                        {
                            IconButton(onClick = { urlInput = ""; inputError = null }) {
                                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val parsed = extractYouTubeVideoId(urlInput)
                        if (parsed != null) {
                            loadNewVideo(parsed)
                        } else {
                            inputError = invalidMsg
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text(stringResource(R.string.v144_yt_load), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun YouTubeSpikeChart(
    points: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val baseline = h - 6f
        val maxAmp = h - 14f
        val stepX = w / (points.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        points.forEachIndexed { idx, raw ->
            val v = raw.coerceIn(0f, 1f)
            val x = idx * stepX
            val y = baseline - (v * maxAmp)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, baseline)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, baseline)
        fillPath.close()

        // Subtle baseline
        drawLine(
            color = CoralAccent.copy(alpha = 0.25f),
            start = Offset(0f, baseline),
            end = Offset(w, baseline),
            strokeWidth = 1.5f
        )

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(CoralAccent.copy(alpha = 0.32f), CoralAccent.copy(alpha = 0.04f)),
                startY = 0f,
                endY = baseline
            )
        )
        drawPath(
            path = linePath,
            color = CoralAccent,
            style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
