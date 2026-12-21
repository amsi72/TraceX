package com.tracex.app.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import com.tracex.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val normalizedVersion: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val body: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/amsi72/TraceX/releases/latest"
    private const val RELEASES_FALLBACK_URL = "https://github.com/amsi72/TraceX/releases"
    private const val INSTALL_ACTION = "com.tracex.app.ACTION_UPDATE_INSTALL"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TraceX-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("HTTP ${response.code}")
                }
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val rawTag = json.optString("tag_name", "").trim()
                val normalizedRemote = rawTag.removePrefix("v").removePrefix("V")
                val htmlUrl = json.optString("html_url", RELEASES_FALLBACK_URL)
                val body = json.optString("body", "")

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            break
                        }
                    }
                }

                val currentNormalized = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
                if (normalizedRemote.isNotBlank() && isVersionNewer(normalizedRemote, currentNormalized)) {
                    UpdateCheckResult.UpdateAvailable(
                        ReleaseInfo(
                            tagName = rawTag,
                            normalizedVersion = normalizedRemote,
                            apkDownloadUrl = apkUrl,
                            htmlUrl = htmlUrl,
                            body = body
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun downloadAndInstall(context: Context, release: ReleaseInfo): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = release.apkDownloadUrl
                if (url.isNullOrBlank()) {
                    openReleaseInBrowser(context, release.htmlUrl)
                    return@runCatching
                }

                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "TraceX-${release.normalizedVersion}.apk")

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "TraceX-Android")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        openReleaseInBrowser(context, release.htmlUrl)
                        return@runCatching
                    }
                    response.body?.byteStream()?.use { input ->
                        apkFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("Empty APK response")
                }

                installViaPackageInstaller(context, apkFile)
            }.onFailure {
                openReleaseInBrowser(context, release.htmlUrl)
            }
        }

    private fun installViaPackageInstaller(context: Context, apkFile: File) {
        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = packageInstaller.createSession(params)
        packageInstaller.openSession(sessionId).use { session ->
            session.openWrite("tracex_update", 0, apkFile.length()).use { out ->
                apkFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }

            val intent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = INSTALL_ACTION
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pendingIntent.intentSender)
        }
    }

    fun openReleaseInBrowser(context: Context, url: String = RELEASES_FALLBACK_URL) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun isVersionNewer(remote: String, current: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
