package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTPClient

class FtpClientEngine {
    private var ftp: FTPClient? = null

    suspend fun connectAndList(host: String, port: Int, user: String, pass: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                disconnect()
                val client = FTPClient()
                client.connectTimeout = 6000
                client.connect(host.trim(), port)
                val logged = client.login(user.ifBlank { "anonymous" }, pass.ifBlank { "anonymous" })
                require(logged) { "Falha na autenticação FTP." }
                client.enterLocalPassiveMode()
                ftp = client
                client.listFiles().map { f ->
                    val tag = if (f.isDirectory) "[DIR]" else "${f.size} B"
                    "${f.name}  ($tag)"
                }
            }
        }

    fun disconnect() {
        runCatching {
            ftp?.logout()
            ftp?.disconnect()
        }
        ftp = null
    }
}
