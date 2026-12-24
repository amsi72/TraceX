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

    private const val STATE_TEST_START = 1
    private const val STATE_TEST_RUNNING = 2
    private const val STATE_TEST_END = 4
    private const val STATE_PARAM_EXCHANGE = 9
    private const val STATE_CREATE_STREAMS = 10
    private const val STATE_ACCESS_DENIED = -1
    private const val STATE_SERVER_BUSY = 15

    fun runThroughputTest(
        host: String,
        port: Int = 5201,
        durationSec: Int = 5,
        udp: Boolean = false
    ): Flow<String> = flow {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            emit("Host inválido.")
            return@flow
        }
        val proto = if (udp) "UDP" else "TCP"
        val portsToTry = (0..4).map { (port + it).coerceAtMost(65535) }.distinct()

        for (tryPort in portsToTry) {
            if (!currentCoroutineContext().isActive) return@flow
            emit("Conectando a $cleanHost:$tryPort ($proto ${durationSec}s)...")
            val cookieBytes = UUID.randomUUID().toString().replace("-", "").padEnd(36, '0').take(36)
                .toByteArray(Charsets.US_ASCII) + byteArrayOf(0)

            val attemptOutcome = runCatching {
                Socket().use { control ->
                    control.connect(InetSocketAddress(cleanHost, tryPort), 4000)
                    control.soTimeout = 4000
                    val ctrlOut = DataOutputStream(control.getOutputStream())
                    val ctrlIn = DataInputStream(control.getInputStream())
                    ctrlOut.write(cookieBytes)
                    ctrlOut.flush()

                    val firstState = ctrlIn.readByte().toInt()
                    if (firstState == STATE_ACCESS_DENIED || firstState == STATE_SERVER_BUSY) {
                        emit("Porta $tryPort ocupada no servidor iPerf3, tentando próxima...")
                        return@runCatching "BUSY"
                    }
                    if (firstState != STATE_PARAM_EXCHANGE) {
                        emit("Servidor não respondeu handshake iPerf3 (state=$firstState).")
                        return@runCatching "NON_IPERF3"
                    }

                    val paramsJson = if (udp) {
                        """{"udp":true,"omit":0,"time":$durationSec,"parallel":1,"len":1400,"bandwidth":10000000,"client_version":"3.16"}"""
                    } else {
                        """{"tcp":true,"omit":0,"time":$durationSec,"parallel":1,"len":32768,"client_version":"3.16"}"""
                    }.toByteArray(Charsets.UTF_8)

                    ctrlOut.writeInt(paramsJson.size)
                    ctrlOut.write(paramsJson)
                    ctrlOut.flush()

                    val createState = ctrlIn.readByte().toInt()
                    if (createState != STATE_CREATE_STREAMS) {
                        emit("Servidor recusou criação de stream (state=$createState).")
                        return@runCatching "BUSY"
                    }

                    if (udp) {
                        val addr = InetAddress.getByName(cleanHost)
                        DatagramSocket().use { ds ->
                            ds.soTimeout = 2000
                            // Send initial iPerf3 UDP connect datagram (32-bit handshake token)
                            val initPkt = ByteArray(4) { 0x36 }
                            ds.send(DatagramPacket(initPkt, initPkt.size, addr, tryPort))
                            val startState = runCatching { ctrlIn.readByte().toInt() }.getOrDefault(-1)
                            if (startState == STATE_TEST_START) {
                                runCatching { ctrlIn.readByte() } // TEST_RUNNING
                            }
                            emit("Handshake iPerf3 UDP OK! Enviando datagramas...")
                            val payload = ByteArray(1400) { 0x55 }
                            val pkt = DatagramPacket(payload, payload.size, addr, tryPort)
                            val start = System.currentTimeMillis()
                            var totalBytes = 0L
                            var packets = 0L
                            var secMark = 1
                            while (currentCoroutineContext().isActive && System.currentTimeMillis() - start < durationSec * 1000L) {
                                ds.send(pkt)
                                totalBytes += payload.size
                                packets++
                                // Pace slightly (~20 Mbps cap) so we don't just flood local loopback buffers
                                if (packets % 16L == 0L) Thread.sleep(1)
                                val elapsedSec = (System.currentTimeMillis() - start) / 1000.0
                                if (elapsedSec >= secMark) {
                                    val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                                    emit("[${secMark}s] %.2f Mbps ($packets datagrams)".format(mbps))
                                    secMark++
                                }
                            }
                            runCatching {
                                ctrlOut.writeByte(STATE_TEST_END)
                                ctrlOut.flush()
                            }
                            val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                            val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                            emit("Done (iPerf3 UDP): avg %.2f Mbps (%.2f MB)".format(finalMbps, totalBytes / 1_048_576.0))
                        }
                        return@runCatching "OK"
                    } else {
                        Socket().use { dataSock ->
                            dataSock.connect(InetSocketAddress(cleanHost, tryPort), 4000)
                            dataSock.getOutputStream().write(cookieBytes)
                            dataSock.getOutputStream().flush()

                            // Wait for TEST_START (1) and TEST_RUNNING (2)
                            var st = runCatching { ctrlIn.readByte().toInt() }.getOrDefault(-1)
                            if (st == STATE_TEST_START) {
                                st = runCatching { ctrlIn.readByte().toInt() }.getOrDefault(STATE_TEST_RUNNING)
                            }
                            if (st != STATE_TEST_RUNNING && st != STATE_TEST_START) {
                                emit("Servidor encerrou antes do início (state=$st).")
                                return@runCatching "BUSY"
                            }

                            emit("Handshake iPerf3 TCP OK! Transmitindo...")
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
                            runCatching {
                                ctrlOut.writeByte(STATE_TEST_END)
                                ctrlOut.flush()
                            }
                            val totalSec = ((System.currentTimeMillis() - start) / 1000.0).coerceAtLeast(0.1)
                            val finalMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)
                            emit("Done (iPerf3 TCP): avg %.2f Mbps (%.2f MB)".format(finalMbps, totalBytes / 1_048_576.0))
                        }
                        return@runCatching "OK"
                    }
                }
            }.getOrElse { err ->
                emit("Porta $tryPort erro: ${err.message}")
                "ERROR"
            }

            if (attemptOutcome == "OK") return@flow
            if (attemptOutcome == "NON_IPERF3") break
        }
        emit("Não foi possível completar o teste iPerf3 em $cleanHost. Verifique se o servidor está ativo e aceitando conexões.")
    }.flowOn(Dispatchers.IO)

    fun runTcpThroughputTest(host: String, port: Int = 5201, durationSec: Int = 5): Flow<String> =
        runThroughputTest(host = host, port = port, durationSec = durationSec, udp = false)
}
