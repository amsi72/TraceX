package com.tracex.app.engine

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.tracex.app.data.oui.OuiLookup
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val vendor: String,
    val rssi: Int,
    val distanceMeters: Double,
    val typeLabel: String,
    val isBonded: Boolean
)

class BluetoothScannerEngine(private val context: Context) {

    fun hasScanPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothEnabled(): Boolean {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return runCatching { bm?.adapter?.isEnabled == true }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun scanDevices(): Flow<List<BluetoothDeviceItem>> = callbackFlow {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter
        if (adapter == null || !adapter.isEnabled || !hasScanPermissions()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val devices = ConcurrentHashMap<String, BluetoothDeviceItem>()

        // Preload bonded/paired devices immediately
        runCatching {
            adapter.bondedDevices.orEmpty().forEach { dev ->
                val addr = dev.address ?: return@forEach
                devices[addr] = BluetoothDeviceItem(
                    name = dev.name?.takeIf { it.isNotBlank() } ?: "Dispositivo pareado",
                    address = addr,
                    vendor = OuiLookup.lookup(addr),
                    rssi = -70,
                    distanceMeters = estimateBleDistance(-70),
                    typeLabel = mapType(dev.type),
                    isBonded = true
                )
            }
            if (devices.isNotEmpty()) {
                trySend(devices.values.sortedByDescending { it.rssi })
            }
        }

        val leScanner = runCatching { adapter.bluetoothLeScanner }.getOrNull()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val addr = dev.address ?: return
                val rssi = result.rssi.coerceIn(-120, -10)
                val advName = runCatching { result.scanRecord?.deviceName }.getOrNull()
                val devName = runCatching { dev.name }.getOrNull()
                val label = advName?.takeIf { it.isNotBlank() }
                    ?: devName?.takeIf { it.isNotBlank() }
                    ?: devices[addr]?.name
                    ?: "BLE ${addr.takeLast(5)}"
                val bonded = devices[addr]?.isBonded == true
                devices[addr] = BluetoothDeviceItem(
                    name = label,
                    address = addr,
                    vendor = OuiLookup.lookup(addr),
                    rssi = rssi,
                    distanceMeters = estimateBleDistance(rssi),
                    typeLabel = mapType(runCatching { dev.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_LE)),
                    isBonded = bonded
                )
                trySend(devices.values.sortedByDescending { it.rssi })
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }
        }

        runCatching {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            leScanner?.startScan(null, settings, callback)
        }

        awaitClose {
            runCatching { leScanner?.stopScan(callback) }
        }
    }

    private fun estimateBleDistance(rssi: Int): Double {
        val txPower = -59.0
        val n = 2.4
        return 10.0.pow((txPower - rssi) / (10.0 * n)).coerceIn(0.2, 60.0)
    }

    private fun mapType(type: Int): String = when (type) {
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
        BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
        BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual"
        else -> "BLE"
    }
}
