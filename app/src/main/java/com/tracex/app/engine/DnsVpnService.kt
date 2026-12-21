package com.tracex.app.engine

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

class DnsVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        val primaryDns = intent?.getStringExtra(EXTRA_PRIMARY_DNS) ?: "1.1.1.1"
        val secondaryDns = intent?.getStringExtra(EXTRA_SECONDARY_DNS) ?: "1.0.0.1"
        startLocalDnsVpn(primaryDns = primaryDns, secondaryDns = secondaryDns)
        return START_STICKY
    }

    private fun startLocalDnsVpn(primaryDns: String, secondaryDns: String) {
        stopVpn()
        runCatching {
            val builder = Builder()
                .setSession("TraceX DNS Changer")
                .addAddress("10.72.0.2", 32)
                .addDnsServer(primaryDns)
            if (secondaryDns.isNotBlank()) {
                builder.addDnsServer(secondaryDns)
            }
            vpnInterface = builder.establish()
        }
    }

    private fun stopVpn() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.tracex.app.DNS_VPN_STOP"
        const val EXTRA_PRIMARY_DNS = "extra_primary_dns"
        const val EXTRA_SECONDARY_DNS = "extra_secondary_dns"
    }
}
