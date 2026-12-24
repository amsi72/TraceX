package com.tracex.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.tracex.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * Functional local DNS Changer VPN: routes ONLY virtual DNS IP 10.111.222.2/32 through TUN,
 * forwarding UDP/53 queries over a protect()-ed DatagramSocket to the user's chosen DNS server
 * while keeping all regular traffic at native speed outside the VPN tunnel.
 */
class DnsVpnService : VpnService() {

    companion object {
        const val EXTRA_DNS_1 = "extra_dns_1"
        const val EXTRA_DNS_2 = "extra_dns_2"
        const val ACTION_STOP = "com.tracex.app.STOP_DNS_VPN"
        private const val CHANNEL_ID = "tracex_dns_vpn"
        private const val NOTIF_ID = 2004
        private const val TUN_CLIENT_IP = "10.111.222.1"
        private const val TUN_DNS_IP = "10.111.222.2"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()
        val isRunning: Boolean
            get() = _isRunningFlow.value
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    @Volatile
    private var running = false
    private var forwardThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        val dns1 = intent?.getStringExtra(EXTRA_DNS_1)?.trim().orEmpty().takeIf { isIpv4(it) } ?: "1.1.1.1"
        val dns2 = intent?.getStringExtra(EXTRA_DNS_2)?.trim().orEmpty().takeIf { isIpv4(it) } ?: "8.8.8.8"

        runCatching {
            stopLoopOnly()
            val builder = Builder()
                .setSession("TraceX DNS ($dns1)")
                .setMtu(1500)
                .addAddress(TUN_CLIENT_IP, 24)
                .addRoute(TUN_DNS_IP, 32)
                .addDnsServer(TUN_DNS_IP)
                .allowBypass()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }
            val pfd = builder.establish()
            if (pfd != null) {
                vpnInterface = pfd
                running = true
                _isRunningFlow.value = true
                createChannel()
                val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_about_logo)
                    .setContentTitle("TraceX DNS Changer")
                    .setContentText("DNS: $dns1 / $dns2")
                    .setOngoing(true)
                    .build()
                runCatching { startForeground(NOTIF_ID, notif) }
                startDnsForwardLoop(pfd, dns1, dns2)
            } else {
                _isRunningFlow.value = false
                stopSelf()
            }
        }.onFailure {
            _isRunningFlow.value = false
            stopSelf()
        }
        return START_STICKY
    }

    private fun startDnsForwardLoop(pfd: ParcelFileDescriptor, dns1: String, dns2: String) {
        val upstream1 = runCatching { InetAddress.getByName(dns1) }.getOrNull()
        val upstream2 = runCatching { InetAddress.getByName(dns2) }.getOrNull()
        forwardThread = thread(name = "TraceXDnsForwarder") {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val packet = ByteArray(32767)
            while (running) {
                val len = runCatching { input.read(packet) }.getOrDefault(-1)
                if (len <= 0) {
                    if (!running) break
                    continue
                }
                if (len < 28) continue
                val version = (packet[0].toInt() ushr 4) and 0x0F
                val ihl = (packet[0].toInt() and 0x0F) * 4
                val protocol = packet[9].toInt() and 0xFF
                if (version != 4 || protocol != 17 || len < ihl + 8) continue

                val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
                if (dstPort != 53) continue

                val srcIp = packet.copyOfRange(12, 16)
                val dstIp = packet.copyOfRange(16, 20)
                val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
                val dnsOffset = ihl + 8
                val dnsLen = len - dnsOffset
                if (dnsLen <= 0) continue
                val dnsQuery = packet.copyOfRange(dnsOffset, len)

                val dnsResponse = forwardUdpQuery(dnsQuery, upstream1, upstream2) ?: continue
                val replyPacket = buildIpv4UdpPacket(
                    srcIp = dstIp,
                    dstIp = srcIp,
                    srcPort = 53,
                    dstPort = srcPort,
                    payload = dnsResponse
                )
                runCatching {
                    synchronized(output) {
                        output.write(replyPacket)
                    }
                }
            }
        }
    }

    private fun forwardUdpQuery(query: ByteArray, primary: InetAddress?, secondary: InetAddress?): ByteArray? {
        val targets = listOfNotNull(primary, secondary)
        for (addr in targets) {
            val resp = runCatching {
                DatagramSocket().use { sock ->
                    protect(sock)
                    sock.soTimeout = 2500
                    sock.send(DatagramPacket(query, query.size, addr, 53))
                    val buf = ByteArray(4096)
                    val dp = DatagramPacket(buf, buf.size)
                    sock.receive(dp)
                    buf.copyOf(dp.length)
                }
            }.getOrNull()
            if (resp != null && resp.isNotEmpty()) return resp
        }
        return null
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val out = ByteArray(totalLen)
        // IPv4 header
        out[0] = 0x45.toByte()
        out[1] = 0
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = 0
        out[5] = 0
        out[6] = 0x40.toByte() // DF
        out[7] = 0
        out[8] = 64 // TTL
        out[9] = 17 // UDP
        System.arraycopy(srcIp, 0, out, 12, 4)
        System.arraycopy(dstIp, 0, out, 16, 4)
        val ipSum = ipv4Checksum(out, 0, 20)
        out[10] = ((ipSum ushr 8) and 0xFF).toByte()
        out[11] = (ipSum and 0xFF).toByte()

        // UDP header
        val udpLen = 8 + payload.size
        out[20] = ((srcPort ushr 8) and 0xFF).toByte()
        out[21] = (srcPort and 0xFF).toByte()
        out[22] = ((dstPort ushr 8) and 0xFF).toByte()
        out[23] = (dstPort and 0xFF).toByte()
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        out[26] = 0 // optional IPv4 UDP checksum
        out[27] = 0
        System.arraycopy(payload, 0, out, 28, payload.size)
        return out
    }

    private fun ipv4Checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            if ((sum and 0xFFFF0000.toInt()) != 0) {
                sum = (sum and 0xFFFF) + (sum ushr 16)
            }
            i += 2
        }
        return sum.inv() and 0xFFFF
    }

    private fun isIpv4(s: String): Boolean {
        val parts = s.split(".")
        if (parts.size != 4) return false
        return parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    }

    private fun stopLoopOnly() {
        running = false
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching { forwardThread?.interrupt() }
        forwardThread = null
    }

    private fun stopVpn() {
        stopLoopOnly()
        _isRunningFlow.value = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "TraceX DNS Changer", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
