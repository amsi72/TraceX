package com.tracex.app.ui.network

import androidx.compose.runtime.Composable

@Composable
fun UpnpScanScreen(onBack: () -> Unit) = DiscoveryHubScreen(onBack = onBack, initialTab = 0)

@Composable
fun BonjourScanScreen(onBack: () -> Unit) = DiscoveryHubScreen(onBack = onBack, initialTab = 1)

@Composable
fun IpLookupScreen(onBack: () -> Unit) = IpToolsHubScreen(onBack = onBack, initialTab = 0)

@Composable
fun MacLookupScreen(onBack: () -> Unit) = IpToolsHubScreen(onBack = onBack, initialTab = 1)

@Composable
fun HostIpConverterScreen(onBack: () -> Unit) = IpToolsHubScreen(onBack = onBack, initialTab = 2)
