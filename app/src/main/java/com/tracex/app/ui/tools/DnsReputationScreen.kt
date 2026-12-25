package com.tracex.app.ui.tools

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracex.app.R
import com.tracex.app.engine.DnsReputationEngine
import com.tracex.app.engine.DnsReputationResult
import com.tracex.app.engine.DnsReputationStatus
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.ui.components.TraceXTopBar
import com.tracex.app.ui.components.sanitizeHostInput
import com.tracex.app.ui.components.uriKeyboardOptions
import com.tracex.app.ui.theme.StatusGreen
import com.tracex.app.ui.theme.StatusRed
import com.tracex.app.ui.theme.traceXOutlinedTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun DnsReputationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(TargetHostHolder.consume("cloudflare.com")) }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<DnsReputationResult>>(emptyList()) }
    var checkedDomain by remember { mutableStateOf("") }
    var selectedResult by remember { mutableStateOf<DnsReputationResult?>(null) }

    fun runCheck() {
        val clean = host.trim()
        if (clean.isBlank() || loading) return
        loading = true
        checkedDomain = clean
        scope.launch {
            results = DnsReputationEngine.checkDomain(clean)
            loading = false
        }
    }

    selectedResult?.let { res ->
        val statusLabel = when (res.status) {
            DnsReputationStatus.SUCCESS -> stringResource(R.string.tl2_dns_rep_success)
            DnsReputationStatus.BLOCKED -> stringResource(R.string.tl2_dns_rep_blocked)
            DnsReputationStatus.ERROR -> stringResource(R.string.tl2_dns_rep_error)
        }
        val statusColor = when (res.status) {
            DnsReputationStatus.SUCCESS -> StatusGreen
            DnsReputationStatus.BLOCKED -> StatusRed
            DnsReputationStatus.ERROR -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        AlertDialog(
            onDismissRequest = { selectedResult = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = null,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.tl2_dns_rep_service), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(res.service.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Text(stringResource(R.string.tl2_dns_rep_url), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = res.service.webUrl,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(res.service.webUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(stringResource(R.string.tl2_dns_rep_status), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(statusLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = statusColor)
                            if (res.detail.isNotBlank()) {
                                Text(res.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(
                            imageVector = when (res.status) {
                                DnsReputationStatus.SUCCESS -> Icons.Default.CheckCircle
                                DnsReputationStatus.BLOCKED -> Icons.Default.Block
                                DnsReputationStatus.ERROR -> Icons.Default.HelpOutline
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedResult = null }) {
                    Text(stringResource(R.string.tl2_dns_rep_close), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TraceXTopBar(
                title = stringResource(R.string.tl2_dns_rep_title),
                onBack = onBack,
                actions = {
                    com.tracex.app.ui.components.InfoHelpButtonRes(
                        titleRes = R.string.v145_help_dns_rep_title,
                        bodyRes = R.string.v145_help_dns_rep_body
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = sanitizeHostInput(it) },
                    label = { Text(stringResource(R.string.host_or_ip)) },
                    singleLine = true,
                    keyboardOptions = uriKeyboardOptions(),
                    colors = traceXOutlinedTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { runCheck() }, enabled = !loading) {
                    Text(
                        text = stringResource(R.string.tl2_dns_rep_check),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.tl2_dns_rep_checking),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (checkedDomain.isNotBlank()) {
                Text(
                    text = stringResource(R.string.tl2_dns_rep_header, checkedDomain),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results, key = { it.service.name }) { res ->
                    val statusColor = when (res.status) {
                        DnsReputationStatus.SUCCESS -> StatusGreen
                        DnsReputationStatus.BLOCKED -> StatusRed
                        DnsReputationStatus.ERROR -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .clickable { selectedResult = res }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(res.service.badgeColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = res.service.badge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = res.service.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = res.service.serverIp + if (res.resolvedIp.isNotBlank()) " → ${res.resolvedIp}" else "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = when (res.status) {
                                DnsReputationStatus.SUCCESS -> Icons.Default.CheckCircle
                                DnsReputationStatus.BLOCKED -> Icons.Default.Block
                                DnsReputationStatus.ERROR -> Icons.Default.HelpOutline
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
