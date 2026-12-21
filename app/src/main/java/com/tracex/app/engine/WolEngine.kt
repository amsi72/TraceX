package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WolEngine {
    suspend fun sendMagicPacket(
        macAddress: String,
        broadcastIp: String = "255.255.255.255",
        port: Int = 9
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val hex = macAddress.uppercase().replace(Regex("""[^0-9A-F]"""), "")
            require(hex.length == 12) { "Endereço MAC inválido (use 12 dígitos hexadecimais)." }
            val macBytes = ByteArray(6) { idx ->
                hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
            val packetBytes = ByteArray(102)
            for (i in 0 until 6) packetBytes[i] = 0xFF.toByte()
            for (i in 0 until 16) {
                System.arraycopy(macBytes, 0, packetBytes, 6 + i * 6, 6)
            }
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val addr = InetAddress.getByName(broadcastIp.trim().ifBlank { "255.255.255.255" })
                socket.send(DatagramPacket(packetBytes, packetBytes.size, addr, port))
            }
        }
    }
}
