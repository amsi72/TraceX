package com.tracex.app.engine

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class UpnpDevice(
    val ip: String,
    val location: String,
    val server: String,
    val usn: String,
    val friendlyName: String = "",
    val manufacturer: String = "",
    val modelName: String = "",
    val deviceType: String = ""
)

class UpnpEngine(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    suspend fun discover(): List<UpnpDevice> = withContext(Dispatchers.IO) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching { wm?.createMulticastLock("tracex_upnp")?.apply { setReferenceCounted(true) } }.getOrNull()
        val results = LinkedHashMap<String, UpnpDevice>()
        runCatching {
            lock?.acquire()
            val queries = listOf("ssdp:all", "upnp:rootdevice").map { st ->
                (
                    "M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: $st\r\n\r\n"
                    ).toByteArray(Charsets.UTF_8)
            }

            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 650
                val group = InetAddress.getByName("239.255.255.250")
                queries.forEach { q ->
                    runCatching { socket.send(DatagramPacket(q, q.size, group, 1900)) }
                }
                val buf = ByteArray(4096)
                val end = System.currentTimeMillis() + 2800L
                while (System.currentTimeMillis() < end) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(pkt)
                        val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val headers = text.lines().mapNotNull { line ->
                            val idx = line.indexOf(':')
                            if (idx > 0) line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim()
                            else null
                        }.toMap()
                        val loc = headers["location"] ?: continue
                        if (results.containsKey(loc)) continue
                        val ip = pkt.address.hostAddress ?: "N/A"
                        results[loc] = UpnpDevice(
                            ip = ip,
                            location = loc,
                            server = headers["server"] ?: "UPnP Device",
                            usn = headers["usn"] ?: ""
                        )
                    } catch (_: SocketTimeoutException) {
                        // Keep listening until the 2.8s discovery window completes
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
        runCatching { if (lock?.isHeld == true) lock.release() }

        coroutineScope {
            results.values.map { dev -> async { enrichFromXml(dev) } }.awaitAll()
        }
    }

    private fun enrichFromXml(dev: UpnpDevice): UpnpDevice {
        val xml = runCatching {
            httpClient.newCall(Request.Builder().url(dev.location).build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (xml.isBlank()) return dev
        fun tag(name: String): String {
            val regex = Regex("""<$name[^>]*>(.*?)</$name>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            return regex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }
        return dev.copy(
            friendlyName = tag("friendlyName"),
            manufacturer = tag("manufacturer"),
            modelName = tag("modelName"),
            deviceType = tag("deviceType")
        )
    }
}
