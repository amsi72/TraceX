package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.telnet.TelnetClient
import java.io.OutputStream

class TelnetClientEngine {
    private var client: TelnetClient? = null
    private var outputStream: OutputStream? = null

    suspend fun connect(
        host: String,
        port: Int,
        onData: (String) -> Unit,
        onDisconnected: (String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            disconnect()
            val tc = TelnetClient()
            tc.connectTimeout = 8000
            tc.connect(host.trim(), port)
            client = tc
            outputStream = tc.outputStream
            val input = tc.inputStream

            Thread {
                val buf = ByteArray(2048)
                try {
                    while (tc.isConnected) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        onData(String(buf, 0, read, Charsets.UTF_8))
                    }
                    onDisconnected("Sessão Telnet encerrada.")
                } catch (e: Exception) {
                    onDisconnected("Telnet desconectado: ${e.message}")
                }
            }.start()
        }
    }

    suspend fun send(text: String) = withContext(Dispatchers.IO) {
        runCatching {
            outputStream?.write(text.toByteArray(Charsets.UTF_8))
            outputStream?.flush()
        }
    }

    fun disconnect() {
        runCatching { client?.disconnect() }
        client = null
        outputStream = null
    }
}
