package com.tracex.app.engine

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    private val _outputFlow = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val outputFlow: SharedFlow<String> = _outputFlow.asSharedFlow()

    val isConnected: Boolean
        get() = session?.isConnected == true && shellChannel?.isConnected == true

    suspend fun connect(host: String, port: Int, user: String, pass: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                disconnect()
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

                thread(name = "TraceXSshReader") {
                    val buf = ByteArray(4096)
                    val ansiRegex = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")
                    runCatching {
                        while (reading && ch.isConnected) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            val chunk = String(buf, 0, n, Charsets.UTF_8)
                                .replace(ansiRegex, "")
                                .replace("\r", "")
                            chunk.lines().filter { it.isNotEmpty() }.forEach { line ->
                                _outputFlow.tryEmit(line)
                            }
                        }
                    }
                }
                "Connected to $user@$host:$port (interactive shell)"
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
        runCatching { shellOut?.close() }
        runCatching { shellChannel?.disconnect() }
        runCatching { session?.disconnect() }
        shellOut = null
        shellChannel = null
        session = null
    }
}
