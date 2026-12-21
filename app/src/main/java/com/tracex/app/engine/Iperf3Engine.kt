package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

object Iperf3Engine {
    fun runThroughputTest(
        host: String,
        port: Int = 5201,
        durationSec: Int = 5,
        useUdp: Boolean = false
    ): Flow<String> = flow {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            emit("Informe o servidor alvo.")
            return@flow
        }
        val seconds = durationSec.coerceIn(1, 30)
        emit("Conectando a $cleanHost:$port (${if (useUdp) "UDP" else "TCP"}, ${seconds}s)…")

        if (useUdp) {
            runCatching {
                val addr = InetAddress.getByName(cleanHost)
                val payload = ByteArray(1400) { 0x5A }
                DatagramSocket().use { socket ->
                    val startMs = System.currentTimeMillis()
                    var totalBytes = 0L
                    var secMark = 1
                    while (System.currentTimeMillis() - startMs < seconds * 1000L) {
                        socket.send(DatagramPacket(payload, payload.size, addr, port))
                        totalBytes += payload.size
                        val elapsed = (System.currentTimeMillis() - startMs) / 1000.0
                        if (elapsed >= secMark) {
                            val mbps = (totalBytes * 8.0) / (elapsed * 1_000_000.0)
                            emit("[UDP ${secMark}s] Enviado: ${totalBytes / 1024} KB • ${String.format("%.2f", mbps)} Mbps")
                            secMark++
                        }
                    }
                    val totalSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.1)
                    val avgMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                    emit("Concluído (UDP): ${String.format("%.2f", avgMbps)} Mbps médios (${totalBytes / 1024} KB)")
                }
            }.onFailure {
                emit("Erro UDP: ${it.message}")
            }
        } else {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(cleanHost, port), 5000)
                    socket.soTimeout = 5000
                    val out = socket.getOutputStream()
                    val chunk = ByteArray(32 * 1024) { 0x41 }
                    val startMs = System.currentTimeMillis()
                    var totalBytes = 0L
                    var secMark = 1
                    while (System.currentTimeMillis() - startMs < seconds * 1000L) {
                        out.write(chunk)
                        totalBytes += chunk.size
                        val elapsed = (System.currentTimeMillis() - startMs) / 1000.0
                        if (elapsed >= secMark) {
                            val mbps = (totalBytes * 8.0) / (elapsed * 1_000_000.0)
                            emit("[TCP ${secMark}s] Transferido: ${totalBytes / (1024 * 1024)} MB • ${String.format("%.2f", mbps)} Mbps")
                            secMark++
                        }
                    }
                    out.flush()
                    val totalSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.1)
                    val avgMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                    emit("Concluído (TCP): ${String.format("%.2f", avgMbps)} Mbps médios")
                }
            }.onFailure {
                emit("Erro TCP ($cleanHost:$port): ${it.message}")
            }
        }
    }.flowOn(Dispatchers.IO)
}
