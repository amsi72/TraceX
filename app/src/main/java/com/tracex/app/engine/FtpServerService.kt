package com.tracex.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tracex.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket

class FtpServerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            return START_NOT_STICKY
        }

        val port = intent?.getIntExtra(EXTRA_PORT, 2121) ?: 2121
        val expectedUser = intent?.getStringExtra(EXTRA_USER) ?: "tracex"
        val expectedPass = intent?.getStringExtra(EXTRA_PASS) ?: "1234"
        val rootDir = File(filesDir, "ftp_share").apply { mkdirs() }

        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Servidor FTP ativo na porta $port"))
        isRunning = true
        activePort = port

        acceptJob?.cancel()
        acceptJob = scope.launch {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch { handleClient(client, rootDir, expectedUser, expectedPass) }
                }
            }
        }
        return START_STICKY
    }

    private fun handleClient(client: Socket, rootDir: File, expectedUser: String, expectedPass: String) {
        var dataServer: ServerSocket? = null
        try {
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(client.getOutputStream(), true)
            writer.print("220 TraceX Local FTP Server Ready\r\n")
            writer.flush()

            var authed = false
            var currentUser = ""
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val raw = line.orEmpty().trim()
                val cmd = raw.substringBefore(" ").uppercase()
                val arg = raw.substringAfter(" ", "")

                when (cmd) {
                    "USER" -> {
                        currentUser = arg
                        writer.print("331 Password required\r\n")
                    }
                    "PASS" -> {
                        if (currentUser == expectedUser && arg == expectedPass) {
                            authed = true
                            writer.print("230 Login successful\r\n")
                        } else {
                            writer.print("530 Login incorrect\r\n")
                        }
                    }
                    "SYST" -> writer.print("215 UNIX Type: L8\r\n")
                    "FEAT" -> writer.print("211-Features:\r\n UTF8\r\n211 End\r\n")
                    "TYPE" -> writer.print("200 Type set\r\n")
                    "PWD" -> writer.print("257 \"/\" is current directory\r\n")
                    "CWD" -> writer.print("250 Directory changed\r\n")
                    "PASV" -> {
                        runCatching { dataServer?.close() }
                        val ds = ServerSocket(0)
                        dataServer = ds
                        val p = ds.localPort
                        val ip = client.localAddress.hostAddress?.replace(".", ",") ?: "127,0,0,1"
                        writer.print("227 Entering Passive Mode ($ip,${p / 256},${p % 256})\r\n")
                    }
                    "LIST" -> {
                        if (!authed) {
                            writer.print("530 Not logged in\r\n")
                        } else {
                            writer.print("150 Opening data connection\r\n")
                            writer.flush()
                            dataServer?.accept()?.use { dataSock ->
                                val out = PrintWriter(dataSock.getOutputStream(), true)
                                rootDir.listFiles().orEmpty().forEach { f ->
                                    val perm = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                                    out.print("$perm 1 tracex tracex ${f.length()} Jan 01 00:00 ${f.name}\r\n")
                                }
                                out.flush()
                            }
                            writer.print("226 Transfer complete\r\n")
                        }
                    }
                    "RETR" -> {
                        val target = File(rootDir, File(arg).name)
                        if (!authed || !target.exists()) {
                            writer.print("550 File unavailable\r\n")
                        } else {
                            writer.print("150 Opening data connection\r\n")
                            writer.flush()
                            dataServer?.accept()?.use { dataSock ->
                                target.inputStream().use { it.copyTo(dataSock.getOutputStream()) }
                            }
                            writer.print("226 Transfer complete\r\n")
                        }
                    }
                    "STOR" -> {
                        val target = File(rootDir, File(arg).name)
                        if (!authed) {
                            writer.print("530 Not logged in\r\n")
                        } else {
                            writer.print("150 Opening data connection\r\n")
                            writer.flush()
                            dataServer?.accept()?.use { dataSock ->
                                target.outputStream().use { dataSock.getInputStream().copyTo(it) }
                            }
                            writer.print("226 Transfer complete\r\n")
                        }
                    }
                    "QUIT" -> {
                        writer.print("221 Goodbye\r\n")
                        writer.flush()
                        break
                    }
                    else -> writer.print("502 Command not implemented\r\n")
                }
                writer.flush()
            }
        } catch (_: Exception) {
        } finally {
            runCatching { dataServer?.close() }
            runCatching { client.close() }
        }
    }

    private fun stopServer() {
        isRunning = false
        acceptJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "TraceX FTP Server", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("TraceX — Servidor FTP")
        .setContentText(text)
        .setOngoing(true)
        .build()

    override fun onDestroy() {
        isRunning = false
        runCatching { serverSocket?.close() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.tracex.app.FTP_SERVER_STOP"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_USER = "extra_user"
        const val EXTRA_PASS = "extra_pass"
        private const val CHANNEL_ID = "tracex_ftp_server"
        private const val NOTIFICATION_ID = 2002

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var activePort: Int = 2121
            private set
    }
}
