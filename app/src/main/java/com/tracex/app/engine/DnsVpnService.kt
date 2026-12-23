package com.tracex.app.engine

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DnsVpnService : VpnService() {

    companion object {
        const val EXTRA_DNS_1 = "extra_dns_1"
        const val EXTRA_DNS_2 = "extra_dns_2"
        const val ACTION_STOP = "com.tracex.app.STOP_DNS_VPN"
        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()
        val isRunning: Boolean
            get() = _isRunningFlow.value
    }

    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        val dns1 = intent?.getStringExtra(EXTRA_DNS_1)?.trim().orEmpty().ifBlank { "1.1.1.1" }
        val dns2 = intent?.getStringExtra(EXTRA_DNS_2)?.trim().orEmpty()
        runCatching {
            vpnInterface?.close()
            val builder = Builder()
                .setSession("TraceX Local DNS")
                .addAddress("10.111.222.1", 24)
                .allowBypass()
                .addDnsServer(dns1)
            if (dns2.isNotBlank()) builder.addDnsServer(dns2)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }
            vpnInterface = builder.establish()
            _isRunningFlow.value = vpnInterface != null
        }.onFailure {
            _isRunningFlow.value = false
        }
        return START_STICKY
    }

    private fun stopVpn() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        _isRunningFlow.value = false
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
