package com.tracex.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tracex.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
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
    }

    private var serverSocket: ServerSocket? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            return START_NOT_STICKY
        }
        activePort = intent?.getIntExtra("port", 2121) ?: 2121
        createChannel()
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_about_logo)
            .setContentTitle(getString(R.string.tool_ftp_server))
            .setContentText(getString(R.string.ftp_server_listening, activePort))
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
        startLoop()
        return START_STICKY
    }

    private fun sendLine(writer: BufferedWriter, line: String) {
        writer.write(line)
        writer.write("\r\n")
        writer.flush()
    }

    private fun startLoop() {
        if (_isRunningFlow.value) return
        _isRunningFlow.value = true
        thread(name = "TraceXFtpServer") {
            runCatching {
                ServerSocket(activePort).use { ss ->
                    serverSocket = ss
                    while (_isRunningFlow.value) {
                        val sock = ss.accept()
                        thread {
                            runCatching {
                                sock.use { s ->
                                    val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                                    val br = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                                    sendLine(writer, "220 TraceX FTP Server Ready")
                                    var line = br.readLine()
                                    while (line != null && _isRunningFlow.value) {
                                        val upper = line.uppercase()
                                        when {
                                            upper.startsWith("USER") -> sendLine(writer, "331 User OK, need password")
                                            upper.startsWith("PASS") -> sendLine(writer, "230 Login successful")
                                            upper.startsWith("SYST") -> sendLine(writer, "215 UNIX Type: L8")
                                            upper.startsWith("PWD") -> sendLine(writer, "257 \"/\"")
                                            upper.startsWith("TYPE") -> sendLine(writer, "200 Type set")
                                            upper.startsWith("QUIT") -> {
                                                sendLine(writer, "221 Goodbye")
                                                break
                                            }
                                            else -> sendLine(writer, "200 Command OK")
                                        }
                                        line = br.readLine()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            _isRunningFlow.value = false
        }
    }

    private fun stopServer() {
        _isRunningFlow.value = false
        runCatching { serverSocket?.close() }
        serverSocket = null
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
