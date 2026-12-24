package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.apache.commons.net.telnet.TelnetClient
import kotlin.concurrent.thread

class TelnetClientEngine {
    private var client: TelnetClient? = null
    @Volatile
    private var reading = false

    private val _outputFlow = MutableSharedFlow<String>(extraBufferCapacity = 256)
    val outputFlow: SharedFlow<String> = _outputFlow.asSharedFlow()

    private val _isConnectedFlow = MutableStateFlow(false)
    val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()

    suspend fun connect(host: String, port: Int = 23): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            disconnectInternal()
            val tc = TelnetClient()
            tc.connectTimeout = 5000
            tc.connect(host.trim(), port)
            client = tc
            reading = true
            _isConnectedFlow.value = true

            thread(name = "TraceXTelnetReader") {
                val buf = ByteArray(4096)
                val ansiRegex = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")
                runCatching {
                    val ins = tc.inputStream
                    while (reading && tc.isConnected) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        val text = String(buf, 0, n, Charsets.UTF_8)
                            .replace(ansiRegex, "")
                            .replace("\r", "")
                        text.lines().filter { it.isNotEmpty() }.forEach { line ->
                            _outputFlow.tryEmit(line)
                        }
                    }
                }
                _isConnectedFlow.value = false
            }
            "Conectado via Telnet a $host:$port"
        }.onFailure {
            _isConnectedFlow.value = false
        }
    }

    suspend fun sendCommand(cmd: String): String = withContext(Dispatchers.IO) {
        val tc = client ?: return@withContext "Não conectado."
        runCatching {
            tc.outputStream.write("$cmd\r\n".toByteArray(Charsets.UTF_8))
            tc.outputStream.flush()
            ""
        }.getOrElse { "Erro Telnet: ${it.message}" }
    }

    fun disconnect() {
        reading = false
        _isConnectedFlow.value = false
        val tc = client
        client = null
        if (tc != null) {
            Thread { runCatching { tc.disconnect() } }.start()
        }
    }

    private fun disconnectInternal() {
        reading = false
        _isConnectedFlow.value = false
        runCatching { client?.disconnect() }
        client = null
    }
}
