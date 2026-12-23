package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.telnet.TelnetClient

class TelnetClientEngine {
    private var client: TelnetClient? = null

    suspend fun connect(host: String, port: Int = 23): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            disconnect()
            val tc = TelnetClient()
            tc.connectTimeout = 5000
            tc.connect(host.trim(), port)
            tc.soTimeout = 1500
            client = tc
            "Conectado via Telnet a $host:$port"
        }
    }

    suspend fun sendCommand(cmd: String): String = withContext(Dispatchers.IO) {
        val tc = client ?: return@withContext "Não conectado."
        runCatching {
            tc.outputStream.write("$cmd\r\n".toByteArray(Charsets.UTF_8))
            tc.outputStream.flush()
            val buf = ByteArray(4096)
            val n = runCatching { tc.inputStream.read(buf) }.getOrDefault(-1)
            if (n > 0) String(buf, 0, n, Charsets.UTF_8) else "(enviado)"
        }.getOrElse { "Erro Telnet: ${it.message}" }
    }

    fun disconnect() {
        runCatching { client?.disconnect() }
        client = null
    }
}
