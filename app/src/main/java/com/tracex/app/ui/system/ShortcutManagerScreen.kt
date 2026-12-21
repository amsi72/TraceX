package com.tracex.app.ui.system

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tracex.app.MainActivity
import com.tracex.app.R
import com.tracex.app.ui.components.TraceXStandardTopBar

private data class ShortcutCandidate(
    val id: String,
    val titleRes: Int,
    val route: String
)

@Composable
fun ShortcutManagerScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pinnedMsg = stringResource(R.string.shortcuts_pinned)
    val unsupportedMsg = stringResource(R.string.shortcuts_unsupported)

    val candidates = listOf(
        ShortcutCandidate("wifi_analyzer", R.string.tool_wifi_analyzer, "network/wifi"),
        ShortcutCandidate("ping", R.string.tool_ping, "tools/ping"),
        ShortcutCandidate("speed_test", R.string.tool_speed_test, "tools/speed"),
        ShortcutCandidate("lan_scanner", R.string.tool_lan_scanner, "network/lan"),
        ShortcutCandidate("dns_lookup", R.string.tool_dns_lookup, "tools/dns"),
        ShortcutCandidate("wol", R.string.tool_wol, "remote/wol")
    )

    fun pinShortcut(candidate: ShortcutCandidate, label: String) {
        val manager = context.getSystemService(ShortcutManager::class.java)
        if (manager != null && manager.isRequestPinShortcutSupported) {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("start_route", candidate.route)
            }
            val info = ShortcutInfo.Builder(context, "tracex_${candidate.id}")
                .setShortLabel(label)
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build()
            manager.requestPinShortcut(info, null)
            Toast.makeText(context, pinnedMsg, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, unsupportedMsg, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.tool_shortcuts),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.shortcuts_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(candidates, key = { it.id }) { item ->
                    val label = stringResource(item.titleRes)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = { pinShortcut(item, label) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(text = stringResource(R.string.shortcuts_pin))
                            }
                        }
                    }
                }
            }
        }
    }
}
