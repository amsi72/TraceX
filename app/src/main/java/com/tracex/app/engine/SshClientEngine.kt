package com.tracex.app.engine

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties
import kotlin.concurrent.thread

class SshClientEngine {
    private var session: Session? = null
    private var shellChannel: ChannelShell? = null
    private var shellOut: OutputStream? = null
    @Volatile
    private var reading = false

    private val _outputFlow = MutableSharedFlow<String>(extraBufferCapacity = 512)
    val outputFlow: SharedFlow<String> = _outputFlow.asSharedFlow()

    private val _isConnectedFlow = MutableStateFlow(false)
    val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()

    val isConnected: Boolean
        get() = _isConnectedFlow.value

    suspend fun connect(host: String, port: Int, user: String, pass: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                disconnectInternal()
                val jsch = JSch()
                val s = jsch.getSession(user.trim(), host.trim(), port)
                s.setPassword(pass)
                val cfg = Properties()
                cfg["StrictHostKeyChecking"] = "no"
                s.setConfig(cfg)
                s.connect(8000)
                val ch = s.openChannel("shell") as ChannelShell
                ch.setPtyType("vt100")
                val input: InputStream = ch.inputStream
                val output: OutputStream = ch.outputStream
                ch.connect(5000)

                session = s
                shellChannel = ch
                shellOut = output
                reading = true
                _isConnectedFlow.value = true

                thread(name = "TraceXSshReader") {
                    val buf = ByteArray(4096)
                    val ansiRegex = Regex("""\u001B(?:\[[0-9;?]*[ -/]*[@-~]|\][^\u0007\u001B]*(?:\u0007|\u001B\\))""")
                    val pending = StringBuilder()
                    runCatching {
                        while (reading && ch.isConnected) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            val chunk = String(buf, 0, n, Charsets.UTF_8)
                                .replace(ansiRegex, "")
                                .replace("\r", "")
                            pending.append(chunk)
                            val nlIdx = pending.lastIndexOf('\n')
                            if (nlIdx >= 0) {
                                val complete = pending.substring(0, nlIdx)
                                pending.delete(0, nlIdx + 1)
                                complete.split('\n').forEach { line ->
                                    if (line.isNotEmpty()) _outputFlow.tryEmit(line)
                                }
                            } else if (pending.length >= 2 && (pending.endsWith("$ ") || pending.endsWith("# ") || pending.endsWith("> "))) {
                                _outputFlow.tryEmit(pending.toString())
                                pending.clear()
                            }
                        }
                        if (pending.isNotEmpty()) _outputFlow.tryEmit(pending.toString())
                    }
                    _isConnectedFlow.value = false
                }
                "Connected to $user@$host:$port (interactive shell)"
            }.onFailure {
                _isConnectedFlow.value = false
            }
        }

    suspend fun executeCommand(command: String): String = withContext(Dispatchers.IO) {
        val out = shellOut ?: return@withContext "Not connected."
        runCatching {
            out.write((command + "\n").toByteArray(Charsets.UTF_8))
            out.flush()
            ""
        }.getOrElse { "SSH error: ${it.message}" }
    }

    suspend fun sendSpecialKey(sequence: String) = withContext(Dispatchers.IO) {
        val out = shellOut ?: return@withContext
        runCatching {
            out.write(sequence.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    fun disconnect() {
        reading = false
        _isConnectedFlow.value = false
        val out = shellOut
        val ch = shellChannel
        val s = session
        shellOut = null
        shellChannel = null
        session = null
        if (out != null || ch != null || s != null) {
            Thread {
                runCatching { out?.close() }
                runCatching { ch?.disconnect() }
                runCatching { s?.disconnect() }
            }.start()
        }
    }

    private fun disconnectInternal() {
        reading = false
        _isConnectedFlow.value = false
        runCatching { shellOut?.close() }
        runCatching { shellChannel?.disconnect() }
        runCatching { session?.disconnect() }
        shellOut = null
        shellChannel = null
        session = null
    }
}
