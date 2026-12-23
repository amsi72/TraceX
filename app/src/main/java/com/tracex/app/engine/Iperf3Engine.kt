package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.net.InetSocketAddress
import java.net.Socket

object Iperf3Engine {
    fun runTcpThroughputTest(host: String, port: Int = 5201, durationSec: Int = 5): Flow<String> = flow {
        val cleanHost = host.trim()
        emit("Conectando a $cleanHost:$port (TCP ${durationSec}s)...")
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), 4000)
                socket.soTimeout = 3000
                emit("Conectado! Enviando fluxo de teste...")
                val buffer = ByteArray(32 * 1024) { 0x55 }
                val start = System.currentTimeMillis()
                var totalBytes = 0L
                var secMark = 1
                while (System.currentTimeMillis() - start < durationSec * 1000L) {
                    socket.getOutputStream().write(buffer)
                    totalBytes += buffer.size
                    val elapsedSec = (System.currentTimeMillis() - start) / 1000.0
                    if (elapsedSec >= secMark) {
                        val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                        emit("[${secMark}s] %.2f Mbps (%.2f MB enviados)".format(mbps, totalBytes / 1_000_000.0))
                        secMark++
                    }
                }
                val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                emit("Concluído: média %.2f Mbps".format(finalMbps))
            }
        }.onFailure {
            emit("Falha na conexão iPerf3/TCP: ${it.message}")
        }
    }.flowOn(Dispatchers.IO)
}
