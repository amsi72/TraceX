package com.tracex.app.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class BonjourServiceItem(
    val name: String,
    val type: String,
    val host: String,
    val port: Int
)

object BonjourEngine {
    val defaultServiceTypes = listOf(
        "_http._tcp.",
        "_ssh._tcp.",
        "_printer._tcp.",
        "_googlecast._tcp.",
        "_airplay._tcp.",
        "_smb._tcp."
    )

    fun discoverServices(context: Context): Flow<BonjourServiceItem> = callbackFlow {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsdManager == null) {
            close()
            return@callbackFlow
        }

        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        defaultServiceTypes.forEach { serviceType ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onServiceFound(service: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    runCatching {
                        nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val hostAddr = resolved.host?.hostAddress ?: "--"
                                trySend(
                                    BonjourServiceItem(
                                        name = resolved.serviceName,
                                        type = resolved.serviceType,
                                        host = hostAddr,
                                        port = resolved.port
                                    )
                                )
                            }
                        })
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            listeners.add(listener)
            runCatching {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }

        awaitClose {
            listeners.forEach { l -> runCatching { nsdManager.stopServiceDiscovery(l) } }
        }
    }
}
