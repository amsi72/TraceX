package com.tracex.app.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.view.WindowManager
import java.io.File
import java.util.Locale
import java.util.TimeZone

data class DeviceFullInfo(
    // Basic rows (shown when collapsed)
    val modelDisplay: String,
    val androidSummary: String,
    val socSummary: String,
    val ramSummary: String,
    val batterySummary: String,
    // Expanded categorized rows (shown when arrow is expanded)
    val hardwareRows: List<Pair<String, String>>,
    val systemRows: List<Pair<String, String>>,
    val memoryStorageRows: List<Pair<String, String>>,
    val batteryRows: List<Pair<String, String>>,
    val displayRows: List<Pair<String, String>>,
    val connectivityRows: List<Pair<String, String>>,
    val sensorsCount: Int,
    val keySensors: List<String>
) {
    fun toPlainTextReport(): String = buildString {
        appendLine("=== TraceX Device Sheet ===")
        appendLine("Model: $modelDisplay")
        appendLine("OS: $androidSummary")
        appendLine("\n[Hardware]")
        hardwareRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[System]")
        systemRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[Memory & Storage]")
        memoryStorageRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[Battery]")
        batteryRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[Display]")
        displayRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[Connectivity & Capabilities]")
        connectivityRows.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n[Sensors ($sensorsCount)]")
        appendLine(keySensors.joinToString(", "))
    }
}

object DeviceInfoEngine {

    fun collect(context: Context): DeviceFullInfo = runCatching {
        collectInternal(context)
    }.getOrElse {
        DeviceFullInfo(
            modelDisplay = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            socSummary = Build.HARDWARE,
            ramSummary = "N/A",
            batterySummary = "N/A",
            hardwareRows = listOf("Modelo" to "${Build.MANUFACTURER} ${Build.MODEL}", "Hardware" to Build.HARDWARE),
            systemRows = listOf("Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"),
            memoryStorageRows = emptyList(),
            batteryRows = emptyList(),
            displayRows = emptyList(),
            connectivityRows = emptyList(),
            sensorsCount = 0,
            keySensors = emptyList()
        )
    }

    private fun collectInternal(context: Context): DeviceFullInfo {
        val pm = context.packageManager
        val modelDisplay = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        val androidSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOfNotNull(
                Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != Build.UNKNOWN },
                Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            ).joinToString(" ").ifBlank { Build.HARDWARE }
        } else Build.HARDWARE

        val cpuCores = Runtime.getRuntime().availableProcessors()
        val maxCpuMhz = readMaxCpuMhz()
        val socSummary = if (maxCpuMhz > 0) "$socModel • ${cpuCores}x @ ${maxCpuMhz} MHz" else "$socModel • ${cpuCores} cores"

        // RAM
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val usedRamGb = (totalRamGb - availRamGb).coerceAtLeast(0.0)
        val ramPct = if (totalRamGb > 0) ((usedRamGb / totalRamGb) * 100.0).toInt() else 0
        val ramSummary = "%.1f / %.1f GB (%d%%)".format(usedRamGb, totalRamGb, ramPct)

        // Internal Storage
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorageGb = (stat?.totalBytes ?: 0L) / (1024.0 * 1024.0 * 1024.0)
        val freeStorageGb = (stat?.availableBytes ?: 0L) / (1024.0 * 1024.0 * 1024.0)
        val usedStorageGb = (totalStorageGb - freeStorageGb).coerceAtLeast(0.0)
        val storagePct = if (totalStorageGb > 0) ((usedStorageGb / totalStorageGb) * 100.0).toInt() else 0
        val jvmHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)

        // Battery
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val batLevel = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val batScale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batPct = if (batLevel >= 0 && batScale > 0) (batLevel * 100) / batScale else -1
        val batStatus = when (batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Carregando"
            BatteryManager.BATTERY_STATUS_FULL -> "Completa"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Descarregando"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Sem carregar"
            else -> "N/A"
        }
        val batPlugged = when (batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Carregador AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Sem fio (Qi)"
            else -> "Bateria"
        }
        val batHealth = when (batIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Boa"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecida"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Crítica"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobretensão"
            BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
            else -> "N/A"
        }
        val batTempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val batVoltMv = batIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val batTech = batIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "N/A"
        val currentUa = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        val currentMa = if (currentUa != null && currentUa != Int.MIN_VALUE) "${currentUa / 1000} mA" else "N/A"
        val tempStr = "%.1f".format(batTempC)
        val batterySummary = if (batPct >= 0) "$batPct% • $tempStr°C • $batStatus" else "N/A"

        // Display
        val dm = context.resources.displayMetrics
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val refreshHz = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.refreshRate ?: 60f
            } else {
                @Suppress("DEPRECATION")
                wm?.defaultDisplay?.refreshRate ?: 60f
            }
        }.getOrDefault(60f)
        val isHdr = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.resources.configuration.isScreenHdr else false
        }.getOrDefault(false)
        val glesVersion = am.deviceConfigurationInfo?.glEsVersion ?: "N/A"

        // Connectivity capabilities
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val has5Ghz = runCatching { wifiMgr?.is5GHzBandSupported == true }.getOrDefault(false)
        val has6Ghz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wifiMgr?.is6GHzBandSupported == true }.getOrDefault(false)
        } else false
        val hasWifi6 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wifiMgr?.isWifiStandardSupported(android.net.wifi.ScanResult.WIFI_STANDARD_11AX) == true }.getOrDefault(false)
        } else false
        val hasWifi7 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { wifiMgr?.isWifiStandardSupported(android.net.wifi.ScanResult.WIFI_STANDARD_11BE) == true }.getOrDefault(false)
        } else false
        val hasWifiDirect = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        val hasWifiAware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE) else false
        val hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val hasBle = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val hasGps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
        val hasBio = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm.hasSystemFeature(PackageManager.FEATURE_FACE))
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val modemCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { tm?.activeModemCount ?: 1 }.getOrDefault(1)
        } else 1

        // Sensors
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val allSensors = runCatching { sm?.getSensorList(Sensor.TYPE_ALL).orEmpty() }.getOrDefault(emptyList())
        val keySensors = buildList {
            if (allSensors.any { it.type == Sensor.TYPE_ACCELEROMETER }) add("Acelerômetro")
            if (allSensors.any { it.type == Sensor.TYPE_GYROSCOPE }) add("Giroscópio")
            if (allSensors.any { it.type == Sensor.TYPE_MAGNETIC_FIELD }) add("Magnetômetro/Bússola")
            if (allSensors.any { it.type == Sensor.TYPE_ROTATION_VECTOR }) add("Vetor Rotação")
            if (allSensors.any { it.type == Sensor.TYPE_STEP_DETECTOR || it.type == Sensor.TYPE_STEP_COUNTER }) add("Pedômetro")
            if (allSensors.any { it.type == Sensor.TYPE_PRESSURE }) add("Barômetro")
            if (allSensors.any { it.type == Sensor.TYPE_LIGHT }) add("Luminosidade")
            if (allSensors.any { it.type == Sensor.TYPE_PROXIMITY }) add("Proximidade")
        }

        val hardwareRows = listOf(
            "Fabricante" to Build.MANUFACTURER,
            "Marca" to Build.BRAND,
            "Modelo" to Build.MODEL,
            "Dispositivo / Board" to "${Build.DEVICE} / ${Build.BOARD}",
            "Produto / Hardware" to "${Build.PRODUCT} / ${Build.HARDWARE}",
            "SoC / Chipset" to socModel,
            "Núcleos CPU" to "$cpuCores cores" + if (maxCpuMhz > 0) " (máx. $maxCpuMhz MHz)" else "",
            "ABIs suportadas" to Build.SUPPORTED_ABIS.joinToString(", "),
            "Modem / Slots SIM" to "$modemCount"
        )

        val systemRows = listOf(
            "Versão Android" to "${Build.VERSION.RELEASE} (Codename: ${Build.VERSION.CODENAME})",
            "Nível API (SDK)" to "${Build.VERSION.SDK_INT}",
            "Patch de Segurança" to Build.VERSION.SECURITY_PATCH,
            "Build ID" to Build.DISPLAY,
            "Kernel" to (System.getProperty("os.version") ?: "N/A"),
            "Baseband / Rádio" to (runCatching { Build.getRadioVersion() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "N/A"),
            "Bootloader" to Build.BOOTLOADER,
            "Tempo ligado (Uptime)" to formatUptime(SystemClock.elapsedRealtime()),
            "Idioma / Fuso" to "${Locale.getDefault().toLanguageTag()} • ${TimeZone.getDefault().id}",
            "Fingerprint" to Build.FINGERPRINT
        )

        val memoryStorageRows = listOf(
            "RAM Total" to "%.2f GB".format(totalRamGb),
            "RAM Disponível" to "%.2f GB".format(availRamGb),
            "RAM em Uso" to "%.2f GB (%d%%)".format(usedRamGb, ramPct),
            "Heap Máx. JVM" to "$jvmHeapMb MB",
            "Armazenamento Total" to "%.1f GB".format(totalStorageGb),
            "Armazenamento Livre" to "%.1f GB".format(freeStorageGb),
            "Armazenamento Usado" to "%.1f GB (%d%%)".format(usedStorageGb, storagePct)
        )

        val batteryRows = listOf(
            "Nível" to if (batPct >= 0) "$batPct%" else "N/A",
            "Estado" to batStatus,
            "Fonte" to batPlugged,
            "Saúde" to batHealth,
            "Temperatura" to if (batTempC > 0) "%.1f °C".format(batTempC) else "N/A",
            "Tensão" to if (batVoltMv > 0) "$batVoltMv mV" else "N/A",
            "Corrente" to currentMa,
            "Tecnologia" to batTech
        )

        val displayRows = listOf(
            "Resolução" to "${dm.widthPixels} × ${dm.heightPixels} px",
            "Densidade" to "${dm.densityDpi} dpi (%.2fx)".format(dm.density),
            "Taxa de Atualização" to "%.0f Hz".format(refreshHz),
            "HDR" to if (isHdr) "Suportado" else "Padrão",
            "OpenGL ES" to glesVersion
        )

        val wifiCaps = buildList {
            add("2.4 GHz")
            if (has5Ghz) add("5 GHz")
            if (has6Ghz) add("6 GHz")
            if (hasWifi6) add("Wi-Fi 6")
            if (hasWifi7) add("Wi-Fi 7")
        }.joinToString(" • ")

        val connectivityRows = listOf(
            "Capacidades Wi-Fi" to wifiCaps,
            "Wi-Fi Direct / Aware" to "${yn(hasWifiDirect)} / ${yn(hasWifiAware)}",
            "Bluetooth LE / NFC" to "${yn(hasBle)} / ${yn(hasNfc)}",
            "GPS / Biometria" to "${yn(hasGps)} / ${yn(hasBio)}",
            "Sensores Detectados" to "${allSensors.size} (${keySensors.joinToString(", ")})"
        )

        return DeviceFullInfo(
            modelDisplay = modelDisplay,
            androidSummary = androidSummary,
            socSummary = socSummary,
            ramSummary = ramSummary,
            batterySummary = batterySummary,
            hardwareRows = hardwareRows,
            systemRows = systemRows,
            memoryStorageRows = memoryStorageRows,
            batteryRows = batteryRows,
            displayRows = displayRows,
            connectivityRows = connectivityRows,
            sensorsCount = allSensors.size,
            keySensors = keySensors
        )
    }

    private fun yn(b: Boolean): String = if (b) "Sim" else "Não"

    private fun readMaxCpuMhz(): Int {
        var maxKhz = 0
        for (i in 0 until 12) {
            val f = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            if (!f.exists() || !f.canRead()) continue
            val v = runCatching { f.readText().trim().toInt() }.getOrDefault(0)
            if (v > maxKhz) maxKhz = v
        }
        return maxKhz / 1000
    }

    private fun formatUptime(ms: Long): String {
        val totalSec = ms / 1000L
        val days = totalSec / 86400L
        val hrs = (totalSec % 86400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        return if (days > 0) "${days}d ${hrs}h ${mins}m" else "${hrs}h ${mins}m"
    }
}
