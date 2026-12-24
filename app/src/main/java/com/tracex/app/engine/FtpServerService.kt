package com.tracex.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tracex.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class FtpServerService : Service() {

    companion object {
        const val CHANNEL_ID = "tracex_ftp_server"
        const val NOTIF_ID = 2002
        const val ACTION_STOP = "com.tracex.app.STOP_FTP_SERVER"
        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()
        val isRunning: Boolean
            get() = _isRunningFlow.value
        @Volatile
        var activePort: Int = 2121
            private set
        @Volatile
        var activeAddress: String = "0.0.0.0"
            private set
        @Volatile
        var rootPath: String = ""
            private set
    }

    private var serverSocket: ServerSocket? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            return START_NOT_STICKY
        }
        activePort = intent?.getIntExtra("port", 2121) ?: 2121
        activeAddress = detectLocalIpv4()
        val rootDir = (getExternalFilesDir("ftp_root") ?: File(filesDir, "ftp_root")).apply { mkdirs() }
        rootPath = rootDir.absolutePath

        createChannel()
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_about_logo)
            .setContentTitle(getString(R.string.tool_ftp_server))
            .setContentText("ftp://$activeAddress:$activePort")
            .setOngoing(true)
            .build()

        val started = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        startLoop(rootDir)
        return START_STICKY
    }

    private fun sendLine(writer: BufferedWriter, line: String) {
        writer.write(line)
        writer.write("\r\n")
        writer.flush()
    }

    private fun startLoop(rootDir: File) {
        if (_isRunningFlow.value) return
        _isRunningFlow.value = true
        thread(name = "TraceXFtpServer") {
            runCatching {
                ServerSocket(activePort).use { ss ->
                    serverSocket = ss
                    while (_isRunningFlow.value) {
                        val sock = ss.accept()
                        thread(name = "TraceXFtpClient") {
                            handleClient(sock, rootDir)
                        }
                    }
                }
            }
            stopServer()
        }
    }

    private fun handleClient(sock: Socket, rootDir: File) {
        var pasvServer: ServerSocket? = null
        val rootCanonical = rootDir.canonicalFile
        var currentDir = rootCanonical

        fun resolveSafe(arg: String): File {
            val trimmed = arg.trim()
            val candidate = if (trimmed.startsWith("/")) {
                File(rootCanonical, trimmed.removePrefix("/"))
            } else {
                File(currentDir, trimmed)
            }.canonicalFile
            val boundary = rootCanonical.path + File.separator
            return if (candidate.path == rootCanonical.path || candidate.path.startsWith(boundary)) candidate else rootCanonical
        }

        fun relativePath(dir: File): String {
            val rel = dir.canonicalPath.removePrefix(rootCanonical.path)
            return if (rel.isBlank()) "/" else rel.replace("\\", "/")
        }

        runCatching {
            sock.use { s ->
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                val br = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                sendLine(writer, "220 TraceX FTP Server Ready")
                var line = br.readLine()
                while (line != null && _isRunningFlow.value) {
                    val spaceIdx = line.indexOf(' ')
                    val cmd = (if (spaceIdx > 0) line.substring(0, spaceIdx) else line).uppercase(Locale.US)
                    val arg = if (spaceIdx > 0) line.substring(spaceIdx + 1).trim() else ""

                    when (cmd) {
                        "USER" -> sendLine(writer, "331 User OK, need password")
                        "PASS" -> sendLine(writer, "230 Login successful")
                        "SYST" -> sendLine(writer, "215 UNIX Type: L8")
                        "FEAT" -> {
                            sendLine(writer, "211-Features:")
                            sendLine(writer, " UTF8")
                            sendLine(writer, " SIZE")
                            sendLine(writer, " PASV")
                            sendLine(writer, "211 End")
                        }
                        "OPTS" -> sendLine(writer, "200 OK")
                        "NOOP" -> sendLine(writer, "200 NOOP OK")
                        "TYPE" -> sendLine(writer, "200 Type set to $arg")
                        "PWD", "XPWD" -> sendLine(writer, "257 \"${relativePath(currentDir)}\" is current directory")
                        "CWD" -> {
                            val target = resolveSafe(arg)
                            if (target.exists() && target.isDirectory) {
                                currentDir = target
                                sendLine(writer, "250 Directory changed to ${relativePath(currentDir)}")
                            } else {
                                sendLine(writer, "550 Directory not found")
                            }
                        }
                        "CDUP" -> {
                            val parent = currentDir.parentFile?.canonicalFile
                            val boundary = rootCanonical.path + File.separator
                            if (parent != null && (parent.path == rootCanonical.path || parent.path.startsWith(boundary))) {
                                currentDir = parent
                            }
                            sendLine(writer, "250 Directory changed to ${relativePath(currentDir)}")
                        }
                        "PASV" -> {
                            runCatching { pasvServer?.close() }
                            pasvServer = ServerSocket(0)
                            val p = pasvServer!!.localPort
                            val localHost = s.localAddress?.hostAddress?.takeIf { it.count { c -> c == '.' } == 3 } ?: activeAddress
                            val ipParts = localHost.split(".")
                            val h = if (ipParts.size == 4) ipParts.joinToString(",") else "127,0,0,1"
                            sendLine(writer, "227 Entering Passive Mode ($h,${p / 256},${p % 256})")
                        }
                        "LIST", "NLST" -> {
                            val ps = pasvServer
                            if (ps == null) {
                                sendLine(writer, "425 Use PASV first")
                            } else {
                                sendLine(writer, "150 Opening ASCII mode data connection")
                                val target = if (arg.isNotBlank() && !arg.startsWith("-")) resolveSafe(arg) else currentDir
                                val df = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                                ps.soTimeout = 10_000
                                runCatching {
                                    ps.accept().use { dataSock ->
                                        val dw = BufferedWriter(OutputStreamWriter(dataSock.getOutputStream(), Charsets.UTF_8))
                                        val list = target.listFiles().orEmpty().sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                                        for (f in list) {
                                            if (cmd == "NLST") {
                                                dw.write("${f.name}\r\n")
                                            } else {
                                                val perms = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                                                val dateStr = df.format(Date(f.lastModified()))
                                                dw.write("$perms 1 tracex tracex ${f.length()} $dateStr ${f.name}\r\n")
                                            }
                                        }
                                        dw.flush()
                                    }
                                    sendLine(writer, "226 Transfer complete")
                                }.onFailure {
                                    sendLine(writer, "426 Transfer failed")
                                }
                                runCatching { ps.close() }
                                pasvServer = null
                            }
                        }
                        "SIZE" -> {
                            val f = resolveSafe(arg)
                            if (f.exists() && f.isFile) sendLine(writer, "213 ${f.length()}")
                            else sendLine(writer, "550 File not found")
                        }
                        "RETR" -> {
                            val ps = pasvServer
                            val f = resolveSafe(arg)
                            if (ps == null) sendLine(writer, "425 Use PASV first")
                            else if (!f.exists() || !f.isFile) sendLine(writer, "550 File not found")
                            else {
                                sendLine(writer, "150 Opening binary mode data connection")
                                ps.soTimeout = 10_000
                                runCatching {
                                    ps.accept().use { dataSock ->
                                        f.inputStream().use { input -> input.copyTo(dataSock.getOutputStream()) }
                                    }
                                    sendLine(writer, "226 Transfer complete")
                                }.onFailure {
                                    sendLine(writer, "426 Transfer failed")
                                }
                                runCatching { ps.close() }
                                pasvServer = null
                            }
                        }
                        "STOR" -> {
                            val ps = pasvServer
                            val f = resolveSafe(arg)
                            if (ps == null) sendLine(writer, "425 Use PASV first")
                            else {
                                sendLine(writer, "150 Ready to receive file")
                                ps.soTimeout = 10_000
                                runCatching {
                                    ps.accept().use { dataSock ->
                                        f.parentFile?.mkdirs()
                                        f.outputStream().use { out -> dataSock.getInputStream().copyTo(out) }
                                    }
                                    sendLine(writer, "226 Transfer complete")
                                }.onFailure {
                                    sendLine(writer, "426 Transfer failed")
                                }
                                runCatching { ps.close() }
                                pasvServer = null
                            }
                        }
                        "MKD", "XMKD" -> {
                            val f = resolveSafe(arg)
                            if (f.mkdirs()) sendLine(writer, "257 \"${relativePath(f)}\" created")
                            else sendLine(writer, "550 Failed to create directory")
                        }
                        "RMD", "XRMD", "DELE" -> {
                            val f = resolveSafe(arg)
                            if (f != rootCanonical && f.delete()) sendLine(writer, "250 Deleted")
                            else sendLine(writer, "550 Delete failed")
                        }
                        "QUIT" -> {
                            sendLine(writer, "221 Goodbye")
                            break
                        }
                        else -> sendLine(writer, "502 Command not implemented")
                    }
                    line = br.readLine()
                }
            }
        }
        runCatching { pasvServer?.close() }
    }

    private fun detectLocalIpv4(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.toList() }
                ?.filterIsInstance<Inet4Address>()
                ?.firstOrNull { !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull() ?: "127.0.0.1"
    }

    private fun stopServer() {
        _isRunningFlow.value = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "TraceX FTP Server", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
