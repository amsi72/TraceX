package com.tracex.app.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tracex.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val versionTag: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val notes: String,
    val isNewer: Boolean,
    val apkSizeBytes: Long = 0L
)

data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val fraction: Float
)

object UpdateChecker {
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    suspend fun checkLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/amsi72/TraceX/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TraceX-Android/${BuildConfig.VERSION_NAME}")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                require(resp.isSuccessful) { "HTTP ${resp.code}" }
                val json = JSONObject(resp.body?.string().orEmpty())
                val rawTag = json.optString("tag_name", BuildConfig.VERSION_NAME).trim().trimStart('v', 'V')
                val htmlUrl = json.optString("html_url", "https://github.com/amsi72/TraceX/releases")
                val body = json.optString("body", "").trim()
                var apkUrl: String? = null
                var apkSize = 0L
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "").ifBlank { null }
                            apkSize = a.optLong("size", 0L)
                            break
                        }
                    }
                }
                val isNewer = compareVersions(rawTag, BuildConfig.VERSION_NAME) > 0
                ReleaseInfo(
                    versionTag = rawTag,
                    apkDownloadUrl = apkUrl,
                    htmlUrl = htmlUrl,
                    notes = body,
                    isNewer = isNewer,
                    apkSizeBytes = apkSize
                )
            }
        }
    }

    suspend fun downloadApkWithProgress(
        context: Context,
        url: String,
        expectedBytes: Long = 0L,
        onProgress: (UpdateDownloadProgress) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.cacheDir, "updates").apply { mkdirs() }
            cacheDir.listFiles()?.forEach { old -> runCatching { old.delete() } }
            val apkFile = File(cacheDir, "TraceX-update.apk")

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TraceX-Android/${BuildConfig.VERSION_NAME}")
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                require(resp.isSuccessful) { "Download HTTP ${resp.code}" }
                val body = resp.body ?: error("APK vazio")
                val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedBytes
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var totalRead = 0L
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalRead += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (contentLength > 0L && totalRead >= contentLength)) {
                                lastEmit = now
                                val frac = if (contentLength > 0L) {
                                    (totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                onProgress(UpdateDownloadProgress(totalRead, contentLength, frac))
                            }
                        }
                        output.flush()
                    }
                }
            }

            require(apkFile.exists() && apkFile.length() > 100_000L) { "Arquivo APK incompleto" }
            // Verify ZIP/APK signature ("PK")
            apkFile.inputStream().use { ins ->
                val b0 = ins.read()
                val b1 = ins.read()
                require(b0 == 0x50 && b1 == 0x4B) { "Pacote APK inválido" }
            }
            apkFile
        }
    }

    suspend fun installDownloadedApk(context: Context, apkFile: File): Result<Unit> = withContext(Dispatchers.Main) {
        runCatching {
            require(apkFile.exists()) { "APK não encontrado" }
            // Primary path: Android native in-place package installer via FileProvider (no browser, no uninstall)
            val uri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(installIntent)
            } catch (_: Exception) {
                // Fallback: PackageInstaller session directly inside app
                commitPackageInstallerSession(context, apkFile)
            }
        }
    }

    private suspend fun commitPackageInstallerSession(context: Context, apkFile: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("tracex_update", 0, apkFile.length()).use { out ->
                apkFile.inputStream().use { input -> input.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        url: String,
        expectedBytes: Long = 0L,
        onProgress: (UpdateDownloadProgress) -> Unit = {}
    ): Result<Unit> {
        val fileResult = downloadApkWithProgress(context, url, expectedBytes, onProgress)
        val apkFile = fileResult.getOrElse { return Result.failure(it) }
        return installDownloadedApk(context, apkFile)
    }

    private fun compareVersions(a: String, b: String): Int {
        val cleanA = a.trim().trimStart('v', 'V').substringBefore("-")
        val cleanB = b.trim().trimStart('v', 'V').substringBefore("-")
        val pa = cleanA.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = cleanB.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
