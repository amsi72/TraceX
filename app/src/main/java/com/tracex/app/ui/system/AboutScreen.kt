package com.tracex.app.ui.system

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.BuildConfig
import com.tracex.app.R
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.ui.components.TraceXCloseOnlyTopBar
import com.tracex.app.ui.theme.traceXSwitchColors
import kotlinx.coroutines.launch

@Composable
fun AboutScreen(
    onClose: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val autoUpdate by settings.autoUpdateEnabled.collectAsState(initial = true)
    var changelogExpanded by remember { mutableStateOf(false) }

    val checkingText = stringResource(R.string.update_checking)
    val upToDateText = stringResource(R.string.update_up_to_date)
    val errorText = stringResource(R.string.update_error)
    val installPermissionText = stringResource(R.string.update_install_permission)

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Scaffold(
        topBar = { TraceXCloseOnlyTopBar(title = stringResource(R.string.about_title), onClose = onClose) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            Image(
                painter = painterResource(R.drawable.ic_about_logo),
                contentDescription = "TraceX",
                modifier = Modifier.size(84.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text("TraceX", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))

            AboutActionRow(Icons.Default.Code, stringResource(R.string.about_github)) {
                openUrl("https://github.com/amsi72/TraceX")
            }
            AboutActionRow(Icons.Default.Email, stringResource(R.string.about_feedback)) {
                openUrl("mailto:amsi72@111072.xyz?subject=TraceX%20Feedback")
            }
            AboutActionRow(Icons.Default.Policy, stringResource(R.string.about_privacy)) {
                onOpenPrivacyPolicy()
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.about_auto_update), fontSize = 15.sp)
                Switch(
                    checked = autoUpdate,
                    onCheckedChange = { scope.launch { settings.setAutoUpdateEnabled(it) } },
                    colors = traceXSwitchColors()
                )
            }

            AboutActionRow(Icons.Default.SystemUpdate, stringResource(R.string.about_check_update)) {
                Toast.makeText(context, checkingText, Toast.LENGTH_SHORT).show()
                scope.launch {
                    val res = UpdateChecker.checkLatestRelease()
                    res.onSuccess { rel ->
                        if (rel.isNewer && !rel.apkDownloadUrl.isNullOrBlank()) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                                Toast.makeText(context, installPermissionText, Toast.LENGTH_LONG).show()
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:${context.packageName}")
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            } else {
                                val dl = UpdateChecker.downloadAndInstallApk(context, rel.apkDownloadUrl)
                                if (dl.isFailure) openUrl(rel.htmlUrl)
                            }
                        } else if (rel.isNewer) {
                            openUrl(rel.htmlUrl)
                        } else {
                            Toast.makeText(context, upToDateText, Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        Toast.makeText(context, errorText, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { changelogExpanded = !changelogExpanded }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.about_changelog_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Icon(if (changelogExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (changelogExpanded) {
                Text(
                    text = stringResource(R.string.about_changelog),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }

            Spacer(Modifier.height(18.dp))
            Image(
                painter = painterResource(R.drawable.ic_amsi72_logo),
                contentDescription = "AMSI72",
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.about_made_with), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("AMSI72", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text(stringResource(R.string.about_copyright), fontSize = 12.sp, textAlign = TextAlign.Center)
            Text(stringResource(R.string.about_rights), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AboutActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 15.sp)
    }
}
