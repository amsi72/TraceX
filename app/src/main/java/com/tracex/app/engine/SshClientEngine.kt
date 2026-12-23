package com.tracex.app.engine

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties

class SshClientEngine {
    private var session: Session? = null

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
                session = s
                "Conectado a $user@$host:$port"
            }
        }

    suspend fun executeCommand(command: String): String = withContext(Dispatchers.IO) {
        val s = session ?: return@withContext "Não conectado."
        runCatching {
            val ch = s.openChannel("exec") as ChannelExec
            ch.setCommand(command)
            val input = ch.inputStream
            val err = ch.errStream
            ch.connect(5000)
            val outText = input.bufferedReader().readText()
            val errText = err.bufferedReader().readText()
            ch.disconnect()
            (outText + errText).ifBlank { "(sem saída)" }
        }.getOrElse { "Erro SSH: ${it.message}" }
    }

    fun disconnect() {
        runCatching { session?.disconnect() }
        session = null
    }
}
