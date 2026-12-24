package com.tracex.app.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import com.tracex.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.Locale

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NEEDS_PERMISSION,
    READY
}

data class NeighborEntry(
    val ip: String,
    val mac: String,
    val iface: String,
    val state: String
)

object ShizukuManager {

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE = 7201

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var boundService: IShizukuNeighborService? = null

    @Volatile
    private var listenersRegistered = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus(null)
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        boundService = null
        _status.value = ShizukuStatus.NOT_RUNNING
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE) {
            _status.value = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.NEEDS_PERMISSION
            }
        }
    }

    fun init(context: Context) {
        if (!listenersRegistered) {
            listenersRegistered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionListener)
            }
        }
        refreshStatus(context)
    }

    fun refreshStatus(context: Context?): ShizukuStatus {
        val st = runCatching {
            if (!Shizuku.pingBinder()) {
                if (context != null && !isShizukuInstalled(context)) {
                    ShizukuStatus.NOT_INSTALLED
                } else {
                    ShizukuStatus.NOT_RUNNING
                }
            } else if (Shizuku.isPreV11()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.NEEDS_PERMISSION
            }
        }.getOrElse {
            if (context != null && !isShizukuInstalled(context)) ShizukuStatus.NOT_INSTALLED
            else ShizukuStatus.NOT_RUNNING
        }
        _status.value = st
        return st
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun requestPermission(): Boolean {
        return runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    _status.value = ShizukuStatus.READY
                    return true
                }
                Shizuku.requestPermission(REQUEST_CODE)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun openShizukuAppOrStore(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launch != null) {
            runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } else {
            runCatching {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://shizuku.rikka.app/download/")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    suspend fun queryNeighbors(context: Context): Map<String, NeighborEntry> = withContext(Dispatchers.IO) {
        if (refreshStatus(context) != ShizukuStatus.READY) return@withContext emptyMap()
        val svc = getOrBindService() ?: return@withContext emptyMap()
        val raw = runCatching { svc.neighborTable }.getOrDefault("")
        parseNeighbors(raw)
    }

    suspend fun queryLocalInterfaceMacs(context: Context): Map<String, String> = withContext(Dispatchers.IO) {
        if (refreshStatus(context) != ShizukuStatus.READY) return@withContext emptyMap()
        val svc = getOrBindService() ?: return@withContext emptyMap()
        val raw = runCatching { svc.linkAddresses }.getOrDefault("")
        parseLinkMacs(raw)
    }

    private suspend fun getOrBindService(): IShizukuNeighborService? {
        boundService?.let { existing ->
            if (existing.asBinder().isBinderAlive) return existing
            boundService = null
        }
        val deferred = CompletableDeferred<IShizukuNeighborService?>()
        val args = Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShizukuNeighborUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_neigh")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val iface = service?.let { IShizukuNeighborService.Stub.asInterface(it) }
                boundService = iface
                if (!deferred.isCompleted) deferred.complete(iface)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                boundService = null
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        val bindStarted = runCatching {
            Shizuku.bindUserService(args, conn)
            true
        }.getOrDefault(false)
        if (!bindStarted) return null

        return withTimeoutOrNull(3500L) { deferred.await() }
    }

    fun parseNeighbors(raw: String): Map<String, NeighborEntry> {
        val result = mutableMapOf<String, NeighborEntry>()
        val ipRegex = Regex("""^(\d{1,3}(?:\.\d{1,3}){3})\s""")
        val devRegex = Regex("""\bdev\s+(\S+)""")
        val macRegex = Regex("""\blladdr\s+([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})""")
        val stateRegex = Regex("""\b(REACHABLE|STALE|DELAY|PROBE|PERMANENT|INCOMPLETE|FAILED|NOARP)\b""")
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val ip = ipRegex.find(trimmed)?.groupValues?.get(1) ?: return@forEach
            val mac = macRegex.find(trimmed)?.groupValues?.get(1)?.uppercase(Locale.US) ?: return@forEach
            if (!isValidMac(mac)) return@forEach
            val iface = devRegex.find(trimmed)?.groupValues?.get(1) ?: ""
            val state = stateRegex.find(trimmed)?.groupValues?.get(1) ?: "UNKNOWN"
            result[ip] = NeighborEntry(ip = ip, mac = mac, iface = iface, state = state)
        }
        return result
    }

    private fun parseLinkMacs(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val lineRegex = Regex("""^\d+:\s+([^:@]+).*link/ether\s+([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})""")
        raw.lines().forEach { line ->
            val m = lineRegex.find(line.trim()) ?: return@forEach
            val iface = m.groupValues[1].trim()
            val mac = m.groupValues[2].uppercase(Locale.US)
            if (isValidMac(mac)) result[iface] = mac
        }
        return result
    }

    private fun isValidMac(mac: String): Boolean {
        val u = mac.trim().uppercase(Locale.US)
        if (!Regex("""^([0-9A-F]{2}:){5}[0-9A-F]{2}$""").matches(u)) return false
        return u != "00:00:00:00:00:00" && u != "02:00:00:00:00:00" && u != "FF:FF:FF:FF:FF:FF"
    }
}
