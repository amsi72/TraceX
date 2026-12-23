package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

object Iperf3Engine {

    fun runThroughputTest(
        host: String,
        port: Int = 5201,
        durationSec: Int = 5,
        udp: Boolean = false
    ): Flow<String> = flow {
        val cleanHost = host.trim()
        val proto = if (udp) "UDP" else "TCP"
        emit("Connecting to $cleanHost:$port ($proto ${durationSec}s)...")
        if (udp) {
            runCatching {
                val addr = InetAddress.getByName(cleanHost)
                DatagramSocket().use { ds ->
                    val payload = ByteArray(1400) { 0x55 }
                    val pkt = DatagramPacket(payload, payload.size, addr, port)
                    val start = System.currentTimeMillis()
                    var totalBytes = 0L
                    var packets = 0L
                    var secMark = 1
                    emit("Sending UDP stream...")
                    while (currentCoroutineContext().isActive && System.currentTimeMillis() - start < durationSec * 1000L) {
                        ds.send(pkt)
                        totalBytes += payload.size
                        packets++
                        val elapsedSec = (System.currentTimeMillis() - start) / 1000.0
                        if (elapsedSec >= secMark) {
                            val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                            emit("[${secMark}s] %.2f Mbps ($packets datagrams)".format(mbps))
                            secMark++
                        }
                    }
                    val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                    val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                    emit("Done (UDP): avg %.2f Mbps (%.2f MB)".format(finalMbps, totalBytes / 1_048_576.0))
                }
            }.onFailure {
                emit("UDP test error: ${it.message}")
            }
            return@flow
        }

        runCatching {
            val cookieBytes = UUID.randomUUID().toString().replace("-", "").padEnd(36, '0').take(36)
                .toByteArray(Charsets.US_ASCII) + byteArrayOf(0)
            Socket().use { control ->
                control.connect(InetSocketAddress(cleanHost, port), 4000)
                control.soTimeout = 3000
                val ctrlOut = DataOutputStream(control.getOutputStream())
                val ctrlIn = DataInputStream(control.getInputStream())
                ctrlOut.write(cookieBytes)
                ctrlOut.flush()

                val firstState = runCatching { ctrlIn.readByte().toInt() }.getOrDefault(-1)
                if (firstState == 9) { // PARAM_EXCHANGE
                    val paramsJson = """{"tcp":true,"omit":0,"time":$durationSec,"parallel":1,"len":32768,"client_version":"3.16"}"""
                        .toByteArray(Charsets.UTF_8)
                    ctrlOut.writeInt(paramsJson.size)
                    ctrlOut.write(paramsJson)
                    ctrlOut.flush()
                    val nextState = runCatching { ctrlIn.readByte().toInt() }.getOrDefault(-1)
                    if (nextState == 10) { // CREATE_STREAMS
                        Socket().use { dataSock ->
                            dataSock.connect(InetSocketAddress(cleanHost, port), 4000)
                            dataSock.getOutputStream().write(cookieBytes)
                            dataSock.getOutputStream().flush()
                            emit("iPerf3 handshake OK! Streaming TCP data...")
                            val buffer = ByteArray(32 * 1024) { 0x55 }
                            val start = System.currentTimeMillis()
                            var totalBytes = 0L
                            var secMark = 1
                            while (currentCoroutineContext().isActive && System.currentTimeMillis() - start < durationSec * 1000L) {
                                dataSock.getOutputStream().write(buffer)
                                totalBytes += buffer.size
                                val elapsedSec = (System.currentTimeMillis() - start) / 1000.0
                                if (elapsedSec >= secMark) {
                                    val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                                    emit("[${secMark}s] %.2f Mbps (%.2f MB)".format(mbps, totalBytes / 1_048_576.0))
                                    secMark++
                                }
                            }
                            ctrlOut.writeByte(4) // TEST_END
                            ctrlOut.flush()
                            val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                            val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                            emit("Done (iPerf3 TCP): avg %.2f Mbps".format(finalMbps))
                            return@use
                        }
                        return@use
                    }
                }

                // Fallback raw TCP stream when remote server is a simple sink
                emit("Connected (TCP raw mode)! Streaming data...")
                val buffer = ByteArray(32 * 1024) { 0x55 }
                val start = System.currentTimeMillis()
                var totalBytes = 0L
                var secMark = 1
                while (currentCoroutineContext().isActive && System.currentTimeMillis() - start < durationSec * 1000L) {
                    control.getOutputStream().write(buffer)
                    totalBytes += buffer.size
                    val elapsedSec = (System.currentTimeMillis() - start) / 1000.0
                    if (elapsedSec >= secMark) {
                        val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                        emit("[${secMark}s] %.2f Mbps (%.2f MB)".format(mbps, totalBytes / 1_048_576.0))
                        secMark++
                    }
                }
                val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                emit("Done (TCP): avg %.2f Mbps".format(finalMbps))
            }
        }.onFailure {
            emit("iPerf3/TCP error: ${it.message}")
        }
    }.flowOn(Dispatchers.IO)

    fun runTcpThroughputTest(host: String, port: Int = 5201, durationSec: Int = 5): Flow<String> =
        runThroughputTest(host = host, port = port, durationSec = durationSec, udp = false)
}
