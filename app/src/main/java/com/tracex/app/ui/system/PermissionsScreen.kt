package com.tracex.app.ui.system

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tracex.app.R
import com.tracex.app.engine.NetStatsEngine
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.shizuku.ShizukuManager
import com.tracex.app.shizuku.ShizukuStatus
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.traceXPrimaryButtonColors
import androidx.compose.runtime.collectAsState

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val shizukuStatus by ShizukuManager.status.collectAsState()

    DisposableEffect(lifecycleOwner) {
        ShizukuManager.init(context)
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuManager.refreshStatus(context)
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val hasLocation = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val hasPhone = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    }
    val hasBluetooth = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val hasOverlay = remember(refreshTick) {
        Settings.canDrawOverlays(context)
    }
    val hasUsage = remember(refreshTick) {
        NetStatsEngine(context).hasUsagePermission()
    }
    val hasInstall = remember(refreshTick) {
        UpdateChecker.canInstallPackages(context)
    }
    val hasShizuku = shizukuStatus == ShizukuStatus.READY

    val grantedCount = listOf(hasLocation, hasPhone, hasBluetooth, hasOverlay, hasUsage, hasInstall, hasShizuku).count { it }

    Scaffold(
        topBar = { TraceXTopBar(title = stringResource(R.string.menu_permissions), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.perm_header), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.perm_count, grantedCount, 7),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            PermissionCard(
                title = stringResource(R.string.perm_shizuku_title),
                desc = stringResource(R.string.perm_shizuku_desc),
                granted = hasShizuku,
                onAllow = {
                    if (shizukuStatus == ShizukuStatus.NEEDS_PERMISSION) {
                        ShizukuManager.requestPermission()
                    } else {
                        ShizukuManager.openShizukuAppOrStore(context)
                    }
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_location_title),
                desc = stringResource(R.string.perm_location_desc),
                granted = hasLocation,
                onAllow = {
                    val reqs = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        reqs.add(Manifest.permission.NEARBY_WIFI_DEVICES)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        reqs.add(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                    permLauncher.launch(reqs.toTypedArray())
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_phone_title),
                desc = stringResource(R.string.perm_phone_desc),
                granted = hasPhone,
                onAllow = {
                    val reqs = mutableListOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_PHONE_NUMBERS
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        reqs.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permLauncher.launch(reqs.toTypedArray())
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_bt_title),
                desc = stringResource(R.string.perm_bt_desc),
                granted = hasBluetooth,
                onAllow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.BLUETOOTH_SCAN,
                                Manifest.permission.BLUETOOTH_CONNECT
                            )
                        )
                    }
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_overlay_title),
                desc = stringResource(R.string.perm_overlay_desc),
                granted = hasOverlay,
                onAllow = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_usage_title),
                desc = stringResource(R.string.perm_usage_desc),
                granted = hasUsage,
                onAllow = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            )
            PermissionCard(
                title = stringResource(R.string.perm_install_title),
                desc = stringResource(R.string.perm_install_desc),
                granted = hasInstall,
                onAllow = { UpdateChecker.openInstallPermissionSettings(context) }
            )
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    desc: String,
    granted: Boolean,
    onAllow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (granted) {
                Text(
                    text = stringResource(R.string.perm_granted),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusGreen,
                    modifier = Modifier
                        .background(StatusGreen.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                Button(
                    onClick = onAllow,
                    colors = traceXPrimaryButtonColors()
                ) {
                    Text(stringResource(R.string.perm_allow), fontSize = 12.sp, color = Color.White)
                }
            }
        }
        Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
