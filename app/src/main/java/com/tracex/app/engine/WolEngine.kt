package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WolEngine {
    suspend fun sendMagicPacket(macAddress: String, broadcastIp: String = "255.255.255.255", port: Int = 9): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val hex = macAddress.trim().split(":", "-").filter { it.isNotBlank() }
                require(hex.size == 6) { "MAC inválido (use AA:BB:CC:DD:EE:FF)" }
                val macBytes = ByteArray(6) { i -> hex[i].toInt(16).toByte() }
                val packet = ByteArray(102)
                for (i in 0 until 6) packet[i] = 0xFF.toByte()
                for (i in 6 until 102 step 6) {
                    System.arraycopy(macBytes, 0, packet, i, 6)
                }
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val addr = InetAddress.getByName(broadcastIp.ifBlank { "255.255.255.255" })
                    socket.send(DatagramPacket(packet, packet.size, addr, port))
                }
                "Magic Packet (102 bytes) enviado para $macAddress via $broadcastIp:$port"
            }
        }
}
