package com.tracex.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.ReleaseInfo
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import kotlinx.coroutines.launch

@Composable
fun InAppUpdateDialog(
    release: ReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloading by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var needsInstallPerm by remember { mutableStateOf(false) }

    val noApkMsg = stringResource(R.string.update_no_apk)
    val installPermMsg = stringResource(R.string.update_install_permission)
    val installingMsg = stringResource(R.string.update_installing)

    fun startDirectUpdate() {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            errorMsg = noApkMsg
            return
        }
        if (!UpdateChecker.canInstallPackages(context)) {
            needsInstallPerm = true
            errorMsg = installPermMsg
            UpdateChecker.openInstallPermissionSettings(context)
            return
        }
        needsInstallPerm = false
        errorMsg = null
        downloading = true
        progressFraction = 0f
        progressLabel = "0%"

        scope.launch {
            val res = UpdateChecker.downloadAndInstallApk(
                context = context,
                url = url,
                expectedBytes = release.apkSizeBytes
            ) { prog ->
                if (prog.fraction >= 0f) {
                    progressFraction = prog.fraction
                    val dlMb = prog.downloadedBytes / 1_048_576.0
                    val totMb = prog.totalBytes / 1_048_576.0
                    progressLabel = "%d%% (%.1f / %.1f MB)".format((prog.fraction * 100).toInt(), dlMb, totMb)
                } else {
                    val dlMb = prog.downloadedBytes / 1_048_576.0
                    progressLabel = "%.1f MB".format(dlMb)
                }
            }
            downloading = false
            res.onSuccess {
                progressLabel = installingMsg
                onDismiss()
            }.onFailure { err ->
                errorMsg = err.localizedMessage ?: context.getString(R.string.update_error)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = {
            Text(
                text = stringResource(R.string.update_available_title, release.versionTag),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_direct_desc),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (release.notes.isNotBlank()) {
                    Text(
                        text = release.notes,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(4.dp))
                    if (progressFraction > 0f) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = "${stringResource(R.string.update_downloading)} $progressLabel",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = StatusRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { startDirectUpdate() },
                enabled = !downloading,
                colors = traceXPrimaryButtonColors()
            ) {
                Text(
                    text = if (needsInstallPerm) {
                        stringResource(R.string.update_retry_install)
                    } else {
                        stringResource(R.string.update_install_now)
                    }
                )
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_later))
                }
            }
        }
    )
}
