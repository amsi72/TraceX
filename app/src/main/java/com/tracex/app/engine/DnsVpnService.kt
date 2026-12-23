package com.tracex.app.engine

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

class DnsVpnService : VpnService() {

    companion object {
        const val EXTRA_DNS_1 = "extra_dns_1"
        const val EXTRA_DNS_2 = "extra_dns_2"
        const val ACTION_STOP = "com.tracex.app.STOP_DNS_VPN"
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        val dns1 = intent?.getStringExtra(EXTRA_DNS_1) ?: "1.1.1.1"
        val dns2 = intent?.getStringExtra(EXTRA_DNS_2) ?: "8.8.8.8"
        runCatching {
            vpnInterface?.close()
            val builder = Builder()
                .setSession("TraceX Local DNS")
                .addAddress("10.111.222.1", 24)
                .addDnsServer(dns1)
            if (dns2.isNotBlank()) builder.addDnsServer(dns2)
            vpnInterface = builder.establish()
            isRunning = vpnInterface != null
        }
        return START_STICKY
    }

    private fun stopVpn() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        isRunning = false
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
