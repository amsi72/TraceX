package com.tracex.app.ui.tools

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.TrafficStats
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tracex.app.R
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.WebTestResult
import com.tracex.app.engine.WebVideoTestEngine
import com.tracex.app.ui.components.SparklineChart
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.network.DetailRow
import com.tracex.app.ui.network.SectionCard
import com.tracex.app.ui.theme.StatusAmber
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXFilterChipColors
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val videoSampleStreams = listOf(
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
    "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebVideoTestScreen(
    onBack: () -> Unit,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) } // 0 = Video, 1 = Web

    // Real MediaPlayer + TextureView state
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlayerPrepared by remember { mutableStateOf(false) }
    var videoSurface by remember { mutableStateOf<Surface?>(null) }
    var pendingAutoStart by remember { mutableStateOf(false) }
    var isVideoTesting by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(true) }
    var streamIndex by remember { mutableIntStateOf(0) }

    var startupPlayMs by remember { mutableLongStateOf(0L) }
    var totalBufferMs by remember { mutableLongStateOf(0L) }
    var bufferStartAt by remember { mutableLongStateOf(0L) }
    var resolutionLabel by remember { mutableStateOf("720p") }
    var currentBitrateMbps by remember { mutableStateOf(0.0) }
    var playbackFraction by remember { mutableFloatStateOf(0f) }
    var videoError by remember { mutableStateOf<String?>(null) }
    val spikeHistory = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0.08f) } } }

    // Persistent custom Web Test URL state
    val savedCustomUrl by settings.webTestCustomUrl.collectAsState(initial = "")
    var webUrl by remember { mutableStateOf("") }
    var initializedCustomUrl by remember { mutableStateOf(false) }
    var webRunning by remember { mutableStateOf(false) }
    var lastWeb by remember { mutableStateOf<WebTestResult?>(null) }
    var loadedPreviewUrl by remember { mutableStateOf<String?>(null) }
    var lastRequestedWebUrl by remember { mutableStateOf<String?>(null) }
    var webPreviewProgress by remember { mutableIntStateOf(0) }
    var webPreviewError by remember { mutableStateOf<String?>(null) }
    val webHistory = remember { mutableStateListOf<WebTestResult>() }

    LaunchedEffect(savedCustomUrl) {
        if (!initializedCustomUrl && savedCustomUrl.isNotBlank()) {
            webUrl = savedCustomUrl
            initializedCustomUrl = true
        }
    }

    fun releasePlayer() {
        isPlayerPrepared = false
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { mp.setOnPreparedListener(null) }
            runCatching { mp.setOnErrorListener(null) }
            runCatching { mp.setOnInfoListener(null) }
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        isVideoTesting = false
        isBuffering = false
    }

    fun startRealVideoTest(mirrorIdx: Int = 0) {
        releasePlayer()
        val surf = videoSurface
        if (surf == null || !surf.isValid) {
            pendingAutoStart = true
            isBuffering = true
            return
        }
        pendingAutoStart = false
        videoError = null
        isPlayerPrepared = false
        isVideoTesting = true
        isBuffering = true
        startupPlayMs = 0L
        totalBufferMs = 0L
        bufferStartAt = 0L
        playbackFraction = 0f
        currentBitrateMbps = 0.0
        spikeHistory.clear()
        repeat(24) { spikeHistory.add(0.08f) }

        val tPrepareStart = SystemClock.elapsedRealtime()
        val url = videoSampleStreams[mirrorIdx % videoSampleStreams.size]

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                setSurface(surf)
                setDataSource(
                    context,
                    Uri.parse(url),
                    mapOf("User-Agent" to "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
                )
                setOnPreparedListener { player ->
                    if (mediaPlayer !== player) return@setOnPreparedListener
                    isPlayerPrepared = true
                    startupPlayMs = (SystemClock.elapsedRealtime() - tPrepareStart).coerceAtLeast(1L)
                    val h = runCatching { player.videoHeight }.getOrDefault(0)
                    resolutionLabel = when {
                        h >= 1080 -> "1080p"
                        h >= 720 -> "720p"
                        h >= 480 -> "480p"
                        h > 0 -> "${h}p"
                        else -> "720p"
                    }
                    val vol = if (isMuted) 0f else 1f
                    runCatching { player.setVolume(vol, vol) }
                    isBuffering = false
                    runCatching { player.start() }
                }
                setOnVideoSizeChangedListener { _, _, height ->
                    if (height > 0) {
                        resolutionLabel = when {
                            height >= 1080 -> "1080p"
                            height >= 720 -> "720p"
                            height >= 480 -> "480p"
                            else -> "${height}p"
                        }
                    }
                }
                setOnInfoListener { _, what, _ ->
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                            isBuffering = true
                            bufferStartAt = SystemClock.elapsedRealtime()
                            true
                        }
                        MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                            isBuffering = false
                            if (bufferStartAt > 0L) {
                                totalBufferMs += (SystemClock.elapsedRealtime() - bufferStartAt).coerceAtLeast(0L)
                                bufferStartAt = 0L
                            }
                            true
                        }
                        else -> false
                    }
                }
                setOnCompletionListener {
                    playbackFraction = 1f
                    isPlayerPrepared = false
                    isVideoTesting = false
                    isBuffering = false
                }
                setOnErrorListener { player, what, extra ->
                    if (mediaPlayer !== player) return@setOnErrorListener true
                    isPlayerPrepared = false
                    if (mirrorIdx + 1 < videoSampleStreams.size) {
                        streamIndex = mirrorIdx + 1
                        startRealVideoTest(mirrorIdx + 1)
                    } else {
                        videoError = "Erro ao reproduzir stream ($what/$extra)"
                        releasePlayer()
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure { err ->
            videoError = err.localizedMessage ?: "Falha ao iniciar vídeo"
            releasePlayer()
        }
    }

    LaunchedEffect(videoSurface, pendingAutoStart) {
        if (videoSurface != null && pendingAutoStart) {
            startRealVideoTest(streamIndex)
        }
    }

    // Use total device RX bytes delta because MediaPlayer streams inside Android's mediaserver UID.
    // IMPORTANT: Never call mp.duration or mp.currentPosition until isPlayerPrepared == true (fixes error -38/0!).
    LaunchedEffect(isVideoTesting) {
        if (!isVideoTesting) return@LaunchedEffect
        var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        var prevTime = SystemClock.elapsedRealtime()
        while (isActive && isVideoTesting) {
            delay(320L)
            val nowRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val nowTime = SystemClock.elapsedRealtime()
            val dtSec = ((nowTime - prevTime) / 1000.0).coerceAtLeast(0.1)
            val deltaBytes = (nowRx - prevRx).coerceAtLeast(0L)
            val instMbps = (deltaBytes * 8.0) / (dtSec * 1_000_000.0)
            if (instMbps > 0.05) {
                currentBitrateMbps = if (currentBitrateMbps == 0.0) instMbps else (currentBitrateMbps * 0.52 + instMbps * 0.48)
            }
            val spike = if (isBuffering) 0.90f else (instMbps.toFloat() / 20f).coerceIn(0.10f, 0.88f)
            if (spikeHistory.size >= 24) spikeHistory.removeAt(0)
            spikeHistory.add(spike)

            if (isPlayerPrepared) {
                runCatching {
                    val mp = mediaPlayer
                    if (mp != null && mp.isPlaying) {
                        val dur = mp.duration
                        if (dur > 0) {
                            playbackFraction = (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                }
            }
            prevRx = nowRx
            prevTime = nowTime
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releasePlayer()
            runCatching { videoSurface?.release() }
            videoSurface = null
        }
    }

    Scaffold(
        topBar = { TraceXTopBar(title = stringResource(R.string.tool_web_video), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(stringResource(R.string.wv_tab_video), stringResource(R.string.wv_tab_web)).forEachIndexed { idx, label ->
                    val sel = tab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable {
                                if (tab == 0 && idx != 0) releasePlayer()
                                tab = idx
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (tab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                value = if (startupPlayMs > 0L) "$startupPlayMs ms" else "--",
                                label = stringResource(R.string.wv_play_time),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                value = if (startupPlayMs > 0L || isVideoTesting) "$totalBufferMs ms" else "--",
                                label = stringResource(R.string.wv_buffer_time),
                                color = if (totalBufferMs == 0L) StatusGreen else StatusAmber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF0A162D), Color(0xFF123468), Color(0xFF0E7490))
                                    )
                                )
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    TextureView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                                videoSurface = Surface(st)
                                            }
                                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                                releasePlayer()
                                                runCatching { videoSurface?.release() }
                                                videoSurface = null
                                                return true
                                            }
                                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            Row(
                                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        isMuted = !isMuted
                                        val vol = if (isMuted) 0f else 1f
                                        if (isPlayerPrepared) {
                                            runCatching { mediaPlayer?.setVolume(vol, vol) }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = resolutionLabel,
                                    color = Color.Black,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .background(Color.White, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            if (!isVideoTesting && !isBuffering) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable { startRealVideoTest(0) }
                                        .align(Alignment.Center),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                                }
                            } else if (isBuffering) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.Center).size(42.dp)
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.wv_stream_label),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (currentBitrateMbps > 0.0) {
                                        "%.1f Mbps • %s".format(currentBitrateMbps, resolutionLabel)
                                    } else {
                                        stringResource(R.string.wv_ready)
                                    },
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    item {
                        SectionCard(stringResource(R.string.wv_spike_chart)) {
                            SparklineChart(
                                points = spikeHistory.toList(),
                                lineColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                    .padding(6.dp)
                            )
                            if (isVideoTesting || playbackFraction > 0f) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { playbackFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                                )
                            }
                            videoError?.let { err ->
                                Text(err, color = StatusRed, fontSize = 12.sp)
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                if (isVideoTesting) releasePlayer() else startRealVideoTest(0)
                            },
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isVideoTesting) stringResource(R.string.stop) else stringResource(R.string.wv_start_test))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = webUrl,
                            onValueChange = { webUrl = sanitizeHostInput(it) },
                            label = { Text(stringResource(R.string.wv_url_hint)) },
                            singleLine = true,
                            keyboardOptions = uriKeyboardOptions(),
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (webUrl.isNotBlank()) {
                                        IconButton(onClick = {
                                            scope.launch { settings.setWebTestCustomUrl(webUrl) }
                                        }) {
                                            Icon(
                                                Icons.Default.Bookmark,
                                                contentDescription = stringResource(R.string.wv_save_custom),
                                                tint = if (webUrl == savedCustomUrl) StatusGreen else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { webUrl = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = null)
                                        }
                                    }
                                }
                            },
                            colors = traceXOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = webUrl.isBlank(),
                                onClick = { webUrl = "" },
                                label = { Text(stringResource(R.string.wv_random), fontSize = 11.sp) },
                                colors = traceXFilterChipColors()
                            )
                            if (savedCustomUrl.isNotBlank()) {
                                FilterChip(
                                    selected = webUrl == savedCustomUrl,
                                    onClick = { webUrl = savedCustomUrl },
                                    label = {
                                        Text(
                                            text = "★ ${savedCustomUrl.removePrefix("https://").removePrefix("http://").take(22)}",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = traceXFilterChipColors()
                                )
                            }
                            listOf("Google" to "google.com", "Cloudflare" to "cloudflare.com", "GitHub" to "github.com", "UOL" to "uol.com.br").forEach { (lbl, target) ->
                                FilterChip(
                                    selected = webUrl == target,
                                    onClick = { webUrl = target },
                                    label = { Text(lbl, fontSize = 11.sp) },
                                    colors = traceXFilterChipColors()
                                )
                            }
                        }
                    }

                    item {
                        val r = lastWeb
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                value = r?.url ?: "--",
                                label = "URL",
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.3f)
                            )
                            MetricTile(
                                value = if (r != null && r.error == null) "${r.totalMs} ms" else "--",
                                label = stringResource(R.string.wv_total_time),
                                color = StatusGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        val r = lastWeb
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricTile(if (r != null && r.error == null) "${r.requestMs}" else "--", stringResource(R.string.wv_request_ms), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.responseMs}" else "--", stringResource(R.string.wv_response_ms), StatusGreen, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.processingMs}" else "--", stringResource(R.string.wv_processing_ms), StatusAmber, Modifier.weight(1f))
                            MetricTile(if (r != null && r.error == null) "${r.otherMs}" else "--", stringResource(R.string.wv_other_ms), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                    }

                    if (!loadedPreviewUrl.isNullOrBlank()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = loadedPreviewUrl.orEmpty(),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(loadedPreviewUrl!!))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = stringResource(R.string.open_external_browser),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (webPreviewProgress in 1..99) {
                                    LinearProgressIndicator(
                                        progress = { webPreviewProgress / 100f },
                                        modifier = Modifier.fillMaxWidth().height(3.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clipToBounds()
                                        .background(Color.White)
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                                setBackgroundColor(android.graphics.Color.WHITE)
                                                this.settings.javaScriptEnabled = true
                                                this.settings.domStorageEnabled = true
                                                this.settings.loadWithOverviewMode = true
                                                this.settings.useWideViewPort = true
                                                this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                                this.settings.userAgentString = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                                                webChromeClient = object : WebChromeClient() {
                                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                        webPreviewProgress = newProgress
                                                    }
                                                }
                                                webViewClient = object : WebViewClient() {
                                                    override fun onReceivedError(
                                                        view: WebView?,
                                                        request: WebResourceRequest?,
                                                        error: WebResourceError?
                                                    ) {
                                                        if (request?.isForMainFrame == true) {
                                                            webPreviewError = error?.description?.toString()
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        update = { wv ->
                                            val target = loadedPreviewUrl!!
                                            if (lastRequestedWebUrl != target) {
                                                lastRequestedWebUrl = target
                                                webPreviewError = null
                                                webPreviewProgress = 10
                                                wv.loadUrl(target)
                                            }
                                        },
                                        onRelease = { it.destroy() },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                webPreviewError?.let { err ->
                                    Text(
                                        text = err,
                                        color = StatusAmber,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    lastWeb?.error?.let { err ->
                        item { Text(err, color = StatusRed, fontSize = 12.sp) }
                    }

                    item {
                        Button(
                            onClick = {
                                if (!webRunning) {
                                    webRunning = true
                                    scope.launch {
                                        val trimmed = webUrl.trim()
                                        // Persist user's custom site until edited/changed
                                        if (trimmed.isNotBlank() && trimmed !in listOf("google.com", "cloudflare.com", "github.com", "uol.com.br")) {
                                            settings.setWebTestCustomUrl(trimmed)
                                        }
                                        val res = WebVideoTestEngine.runWebTest(trimmed)
                                        lastWeb = res
                                        if (res.error == null) {
                                            webHistory.add(0, res)
                                            val previewTarget = if (trimmed.isNotBlank()) {
                                                if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
                                            } else {
                                                if (res.url.startsWith("http")) res.url else "https://${res.url}"
                                            }
                                            lastRequestedWebUrl = null
                                            loadedPreviewUrl = previewTarget
                                        }
                                        webRunning = false
                                    }
                                }
                            },
                            enabled = !webRunning,
                            colors = traceXPrimaryButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (webRunning) stringResource(R.string.wv_running) else stringResource(R.string.wv_start_test))
                        }
                    }

                    if (webHistory.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.nav_history), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        items(webHistory) { h ->
                            SectionCard(h.url) {
                                DetailRow(stringResource(R.string.wv_total_time), "${h.totalMs} ms (HTTP ${h.httpCode})")
                                DetailRow("Size", "%.1f KB".format(h.sizeKb))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = color, maxLines = 1)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
