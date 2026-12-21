package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

data class RemoteFtpEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

class FtpClientEngine {
    private var ftp: FTPClient? = null

    suspend fun connect(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            disconnect()
            val client = if (useTls) FTPSClient(false) else FTPClient()
            client.connectTimeout = 8000
            client.connect(host.trim(), port)
            val logged = client.login(user.ifBlank { "anonymous" }, pass)
            require(logged) { "Falha na autenticação FTP." }
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
            ftp = client
            client.printWorkingDirectory() ?: "/"
        }
    }

    suspend fun listFiles(path: String): Result<List<RemoteFtpEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val client = ftp ?: error("Não conectado.")
            client.changeWorkingDirectory(path)
            client.listFiles().map { f ->
                RemoteFtpEntry(
                    name = f.name,
                    isDirectory = f.isDirectory,
                    sizeBytes = f.size
                )
            }.sortedWith(compareByDescending<RemoteFtpEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    suspend fun downloadBytes(remoteName: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val client = ftp ?: error("Não conectado.")
            val out = ByteArrayOutputStream()
            val ok = client.retrieveFile(remoteName, out)
            require(ok) { "Falha ao baixar $remoteName" }
            out.toByteArray()
        }
    }

    suspend fun uploadBytes(remoteName: String, data: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val client = ftp ?: error("Não conectado.")
            val ok = client.storeFile(remoteName, ByteArrayInputStream(data))
            require(ok) { "Falha ao enviar $remoteName" }
        }
    }

    fun disconnect() {
        runCatching {
            if (ftp?.isConnected == true) {
                ftp?.logout()
                ftp?.disconnect()
            }
        }
        ftp = null
    }
}
