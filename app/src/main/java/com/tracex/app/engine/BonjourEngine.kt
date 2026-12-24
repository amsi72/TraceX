package com.tracex.app.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class BonjourServiceItem(
    val name: String,
    val type: String,
    val host: String,
    val port: Int
)

class BonjourEngine(private val context: Context) {

    private val serviceTypes = listOf(
        "_http._tcp.",
        "_https._tcp.",
        "_ssh._tcp.",
        "_printer._tcp.",
        "_ipp._tcp.",
        "_googlecast._tcp.",
        "_airplay._tcp.",
        "_smb._tcp.",
        "_ftp._tcp."
    )

    fun discoverServices(): Flow<List<BonjourServiceItem>> = callbackFlow {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wm?.createMulticastLock("tracex_bonjour")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }.getOrNull()

        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val discovered = ConcurrentHashMap<String, BonjourServiceItem>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val resolveQueue = Channel<Pair<String, NsdServiceInfo>>(Channel.UNLIMITED)

        // Single-worker sequential resolver avoids Android NsdManager FAILURE_ALREADY_ACTIVE (error 3)
        val resolverJob = launch {
            for ((key, service) in resolveQueue) {
                val resolved = withTimeoutOrNull(2500L) {
                    suspendCancellableCoroutine<NsdServiceInfo?> { cont ->
                        runCatching {
                            @Suppress("DEPRECATION")
                            nsd.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }

                                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                    if (cont.isActive) cont.resume(serviceInfo)
                                }
                            })
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (resolved != null) {
                    @Suppress("DEPRECATION")
                    val ip = resolved.host?.hostAddress ?: "N/A"
                    discovered[key] = BonjourServiceItem(
                        name = resolved.serviceName,
                        type = resolved.serviceType,
                        host = ip,
                        port = resolved.port
                    )
                    trySend(discovered.values.sortedBy { it.name.lowercase() })
                }
            }
        }

        serviceTypes.forEach { svcType ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    val key = "${service.serviceName}|${service.serviceType}"
                    if (!discovered.containsKey(key)) {
                        discovered[key] = BonjourServiceItem(
                            name = service.serviceName,
                            type = service.serviceType,
                            host = "Resolvendo...",
                            port = 0
                        )
                        trySend(discovered.values.sortedBy { it.name.lowercase() })
                    }
                    resolveQueue.trySend(key to service)
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    val key = "${service.serviceName}|${service.serviceType}"
                    if (discovered.remove(key) != null) {
                        trySend(discovered.values.sortedBy { it.name.lowercase() })
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            listeners.add(listener)
            runCatching { nsd.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener) }
        }

        awaitClose {
            resolveQueue.close()
            resolverJob.cancel()
            listeners.forEach { l -> runCatching { nsd.stopServiceDiscovery(l) } }
            runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
        }
    }
}
