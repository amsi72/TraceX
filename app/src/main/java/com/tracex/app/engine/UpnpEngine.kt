package com.tracex.app.engine

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class UpnpDevice(
    val location: String,
    val ip: String,
    val server: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String
)

object UpnpEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun discover(context: Context, timeoutMs: Int = 3500): List<UpnpDevice> = withContext(Dispatchers.IO) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wm?.createMulticastLock("tracex_upnp_lock")?.apply {
            setReferenceCounted(true)
            acquire()
        }
        val discovered = linkedMapOf<String, UpnpDevice>()
        try {
            val payload = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: ssdp:all\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)

            DatagramSocket().use { socket ->
                socket.soTimeout = 600
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(payload, payload.size, group, 1900))

                val deadline = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    val got = runCatching { socket.receive(packet); true }.getOrDefault(false)
                    if (!got) continue
                    val response = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val location = extractHeader(response, "LOCATION")
                    val server = extractHeader(response, "SERVER")
                    val key = location.ifBlank { packet.address.hostAddress.orEmpty() }
                    if (key.isNotBlank() && !discovered.containsKey(key)) {
                        val xml = if (location.startsWith("http")) fetchXml(location) else ""
                        discovered[key] = UpnpDevice(
                            location = location.ifBlank { "--" },
                            ip = packet.address.hostAddress.orEmpty(),
                            server = server.ifBlank { "--" },
                            friendlyName = extractXmlTag(xml, "friendlyName").ifBlank { packet.address.hostAddress.orEmpty() },
                            manufacturer = extractXmlTag(xml, "manufacturer").ifBlank { "--" },
                            modelName = extractXmlTag(xml, "modelName").ifBlank { "--" }
                        )
                    }
                }
            }
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
        discovered.values.toList()
    }

    private fun extractHeader(raw: String, name: String): String {
        return raw.lines()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            .orEmpty()
    }

    private fun fetchXml(url: String): String {
        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")
    }

    private fun extractXmlTag(xml: String, tag: String): String {
        val regex = Regex("""<$tag>(.*?)</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }
}
