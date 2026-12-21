package com.tracex.app.engine

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.Properties

class SshClientEngine {
    private var session: Session? = null
    private var channel: ChannelShell? = null
    private var outputStream: OutputStream? = null

    suspend fun connect(
        host: String,
        port: Int,
        username: String,
        password: String,
        onData: (String) -> Unit,
        onDisconnected: (String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            disconnect()
            val jsch = JSch()
            val sess = jsch.getSession(username.trim(), host.trim(), port)
            sess.setPassword(password)
            val config = Properties()
            config["StrictHostKeyChecking"] = "no"
            sess.setConfig(config)
            sess.connect(10_000)

            val ch = sess.openChannel("shell") as ChannelShell
            ch.setPtyType("vt100")
            val input = ch.inputStream
            val out = ch.outputStream
            ch.connect(5_000)

            session = sess
            channel = ch
            outputStream = out

            Thread {
                val buf = ByteArray(2048)
                try {
                    while (ch.isConnected) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        onData(String(buf, 0, read, Charsets.UTF_8))
                    }
                    onDisconnected("Sessão SSH encerrada.")
                } catch (e: Exception) {
                    onDisconnected("SSH desconectado: ${e.message}")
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
        runCatching { channel?.disconnect() }
        runCatching { session?.disconnect() }
        channel = null
        session = null
        outputStream = null
    }
}
