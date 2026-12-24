package com.tracex.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

data class FtpRemoteEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
) {
    val isImage: Boolean
        get() = !isDirectory && listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")
            .any { name.endsWith(it, ignoreCase = true) }

    val isText: Boolean
        get() = !isDirectory && listOf(".txt", ".md", ".json", ".xml", ".yml", ".yaml", ".conf", ".cfg", ".ini", ".log", ".sh", ".kt", ".java", ".py", ".html", ".css", ".js", ".csv")
            .any { name.endsWith(it, ignoreCase = true) }
}

class FtpClientEngine {
    private var ftp: FTPClient? = null
    private val mutex = Mutex()

    private val _isConnectedFlow = MutableStateFlow(false)
    val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()

    val isConnected: Boolean
        get() = _isConnectedFlow.value

    suspend fun connectAndListEntries(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useFtps: Boolean = false
    ): Result<Pair<String, List<FtpRemoteEntry>>> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                disconnectInternal()
                val implicitTls = useFtps && port == 990
                val client = if (useFtps) FTPSClient("TLS", implicitTls) else FTPClient()
                client.controlEncoding = "UTF-8"
                client.connectTimeout = 6000
                client.defaultTimeout = 8000
                client.connect(host.trim(), port)
                val logged = client.login(user.ifBlank { "anonymous" }, pass.ifBlank { "anonymous" })
                require(logged) { "FTP authentication failed (${client.replyString?.trim()})." }
                if (client is FTPSClient) {
                    runCatching {
                        client.execPBSZ(0)
                        client.execPROT("P")
                    }
                }
                client.enterLocalPassiveMode()
                client.setFileType(FTP.BINARY_FILE_TYPE)
                ftp = client
                _isConnectedFlow.value = true
                val cwd = runCatching { client.printWorkingDirectory() }.getOrNull().orEmpty().ifBlank { "/" }
                val entries = listCurrentInternal(client)
                cwd to entries
            }.onFailure {
                _isConnectedFlow.value = false
            }
        }
    }

    suspend fun changeDirectory(target: String): Result<Pair<String, List<FtpRemoteEntry>>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    val ok = if (target == "..") client.changeToParentDirectory() else client.changeWorkingDirectory(target)
                    require(ok) { "Cannot open directory: $target" }
                    val cwd = runCatching { client.printWorkingDirectory() }.getOrNull().orEmpty().ifBlank { "/" }
                    cwd to listCurrentInternal(client)
                }
            }
        }

    suspend fun refreshDirectory(): Result<Pair<String, List<FtpRemoteEntry>>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    val cwd = runCatching { client.printWorkingDirectory() }.getOrNull().orEmpty().ifBlank { "/" }
                    cwd to listCurrentInternal(client)
                }
            }
        }

    suspend fun uploadFile(remoteName: String, input: InputStream): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    client.setFileType(FTP.BINARY_FILE_TYPE)
                    val ok = client.storeFile(remoteName, input)
                    require(ok) { "Upload failed: ${client.replyString}" }
                }
            }
        }

    suspend fun downloadFile(remoteName: String, output: OutputStream): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    client.setFileType(FTP.BINARY_FILE_TYPE)
                    val ok = client.retrieveFile(remoteName, output)
                    require(ok) { "Download failed: ${client.replyString}" }
                }
            }
        }

    suspend fun downloadBytes(remoteName: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    client.setFileType(FTP.BINARY_FILE_TYPE)
                    val baos = ByteArrayOutputStream()
                    val ok = client.retrieveFile(remoteName, baos)
                    require(ok) { "Read failed: ${client.replyString}" }
                    baos.toByteArray()
                }
            }
        }

    suspend fun deleteEntry(entry: FtpRemoteEntry): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val client = ftp ?: error("Not connected.")
                    val ok = if (entry.isDirectory) client.removeDirectory(entry.name) else client.deleteFile(entry.name)
                    require(ok) { "Delete failed: ${client.replyString}" }
                }
            }
        }

    suspend fun uploadText(remoteName: String, content: String): Result<Unit> =
        uploadFile(remoteName, ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))

    private fun listCurrentInternal(client: FTPClient): List<FtpRemoteEntry> {
        return client.listFiles()
            .filter { it.name != "." && it.name != ".." }
            .map { FtpRemoteEntry(name = it.name, isDirectory = it.isDirectory, sizeBytes = it.size) }
            .sortedWith(compareByDescending<FtpRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    suspend fun disconnectAsync() = withContext(Dispatchers.IO) {
        mutex.withLock { disconnectInternal() }
    }

    fun disconnect() {
        val current = ftp
        ftp = null
        _isConnectedFlow.value = false
        if (current != null) {
            Thread {
                runCatching {
                    current.logout()
                    current.disconnect()
                }
            }.start()
        }
    }

    private fun disconnectInternal() {
        runCatching {
            ftp?.logout()
            ftp?.disconnect()
        }
        ftp = null
        _isConnectedFlow.value = false
    }
}
