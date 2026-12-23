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

class BonjourEngine(private val context: Context) {

    private val serviceTypes = listOf(
        "_http._tcp.",
        "_ssh._tcp.",
        "_printer._tcp.",
        "_googlecast._tcp.",
        "_airplay._tcp.",
        "_smb._tcp."
    )

    fun discoverServices(): Flow<List<BonjourServiceItem>> = callbackFlow {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val discovered = LinkedHashMap<String, BonjourServiceItem>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()

        serviceTypes.forEach { svcType ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    val key = "${service.serviceName}|${service.serviceType}"
                    discovered[key] = BonjourServiceItem(
                        name = service.serviceName,
                        type = service.serviceType,
                        host = "Resolvendo...",
                        port = 0
                    )
                    trySend(discovered.values.toList())
                    runCatching {
                        @Suppress("DEPRECATION")
                        nsd.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val ip = serviceInfo.host?.hostAddress ?: "N/A"
                                discovered[key] = BonjourServiceItem(
                                    name = serviceInfo.serviceName,
                                    type = serviceInfo.serviceType,
                                    host = ip,
                                    port = serviceInfo.port
                                )
                                trySend(discovered.values.toList())
                            }
                        })
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            listeners.add(listener)
            runCatching { nsd.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener) }
        }

        awaitClose {
            listeners.forEach { l -> runCatching { nsd.stopServiceDiscovery(l) } }
        }
    }
}
