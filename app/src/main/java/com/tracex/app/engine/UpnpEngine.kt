package com.tracex.app.engine

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

data class UpnpDevice(
    val ip: String,
    val location: String,
    val server: String,
    val usn: String
)

class UpnpEngine(private val context: Context) {

    suspend fun discover(): List<UpnpDevice> = withContext(Dispatchers.IO) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wm.createMulticastLock("tracex_upnp").apply { setReferenceCounted(true) }
        val results = LinkedHashMap<String, UpnpDevice>()
        runCatching {
            lock.acquire()
            val query = (
                "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 2\r\n" +
                "ST: ssdp:all\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)

            DatagramSocket().use { socket ->
                socket.soTimeout = 1500
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(query, query.size, group, 1900))
                val buf = ByteArray(2048)
                val end = System.currentTimeMillis() + 2600L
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
                        val ip = pkt.address.hostAddress ?: "N/A"
                        results[loc] = UpnpDevice(
                            ip = ip,
                            location = loc,
                            server = headers["server"] ?: "UPnP Device",
                            usn = headers["usn"] ?: ""
                        )
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
        runCatching { if (lock.isHeld) lock.release() }
        results.values.toList()
    }
}
