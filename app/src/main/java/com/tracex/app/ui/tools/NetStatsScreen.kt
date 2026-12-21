package com.tracex.app.ui.tools

import android.app.DatePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.AppNetworkUsage
import com.tracex.app.engine.NetStatsEngine
import com.tracex.app.ui.components.TraceXStandardTopBar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun NetStatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var wifiOnly by remember { mutableStateOf(true) }
    // 0 = Dia (24h), 1 = Semana (7d), 2 = Mês (30d), 3 = Personalizado (De/Até)
    var periodMode by remember { mutableIntStateOf(2) }
    val nowMs = remember { System.currentTimeMillis() }
    var customStartMs by remember { mutableLongStateOf(nowMs - 7L * 24L * 60L * 60L * 1000L) }
    var customEndMs by remember { mutableLongStateOf(nowMs) }

    var hasPerm by remember { mutableStateOf(NetStatsEngine.hasUsageAccess(context)) }
    var itemsList by remember { mutableStateOf<List<AppNetworkUsage>>(emptyList()) }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    fun openDatePicker(initialMs: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = initialMs }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, day, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onPicked(picked.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    LaunchedEffect(wifiOnly, hasPerm, periodMode, customStartMs, customEndMs) {
        hasPerm = NetStatsEngine.hasUsageAccess(context)
        if (hasPerm) {
            val end = if (periodMode == 3) (customEndMs + 24L * 60L * 60L * 1000L - 1L) else System.currentTimeMillis()
            val start = when (periodMode) {
                0 -> end - (24L * 60L * 60L * 1000L)
                1 -> end - (7L * 24L * 60L * 60L * 1000L)
                2 -> end - (30L * 24L * 60L * 60L * 1000L)
                else -> customStartMs
            }
            itemsList = NetStatsEngine.queryRange(context, wifiOnly, start, end)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TraceXStandardTopBar(title = stringResource(R.string.tool_net_stats), onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!hasPerm) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Permissão de Acesso de Uso necessária para listar o consumo de dados por aplicativo.")
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Conceder permissão") }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = wifiOnly, onClick = { wifiOnly = true }, label = { Text("Wi-Fi") })
                    FilterChip(selected = !wifiOnly, onClick = { wifiOnly = false }, label = { Text("Móvel") })
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = periodMode == 0, onClick = { periodMode = 0 }, label = { Text("Dia") })
                    FilterChip(selected = periodMode == 1, onClick = { periodMode = 1 }, label = { Text("Semana") })
                    FilterChip(selected = periodMode == 2, onClick = { periodMode = 2 }, label = { Text("Mês") })
                    FilterChip(selected = periodMode == 3, onClick = { periodMode = 3 }, label = { Text("De / Até") })
                }

                if (periodMode == 3) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { openDatePicker(customStartMs) { customStartMs = it } },
                            modifier = Modifier.weight(1f)
                        ) { Text("De: ${dateFmt.format(Date(customStartMs))}", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { openDatePicker(customEndMs) { customEndMs = it } },
                            modifier = Modifier.weight(1f)
                        ) { Text("Até: ${dateFmt.format(Date(customEndMs))}", fontSize = 12.sp) }
                    }
                }

                val totalBytesAll = itemsList.sumOf { it.totalBytes }
                Text(
                    text = "Total no período: ${NetStatsEngine.formatBytes(totalBytesAll)} (${itemsList.size} apps)",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(itemsList, key = { it.uid }) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.appName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = item.packageName,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "↓ ${NetStatsEngine.formatBytes(item.rxBytes)}  ↑ ${NetStatsEngine.formatBytes(item.txBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = NetStatsEngine.formatBytes(item.totalBytes),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
