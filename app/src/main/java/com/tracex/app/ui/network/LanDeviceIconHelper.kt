package com.tracex.app.ui.network

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.vector.ImageVector
import com.tracex.app.engine.LanHostResult

data class LanIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object LanDeviceIconHelper {
    val options = listOf(
        LanIconOption("router", "Roteador", Icons.Default.Router),
        LanIconOption("phone", "Celular", Icons.Default.Smartphone),
        LanIconOption("tablet", "Tablet", Icons.Default.Tablet),
        LanIconOption("laptop", "Notebook", Icons.Default.Laptop),
        LanIconOption("pc", "PC", Icons.Default.Computer),
        LanIconOption("tv", "TV/Stick", Icons.Default.Tv),
        LanIconOption("printer", "Impressora", Icons.Default.Print),
        LanIconOption("camera", "Câmera", Icons.Default.Videocam),
        LanIconOption("iot", "IoT", Icons.Default.Memory),
        LanIconOption("console", "Console", Icons.Default.SportsEsports),
        LanIconOption("server", "Servidor", Icons.Default.Dns),
        LanIconOption("speaker", "Áudio", Icons.Default.Speaker),
        LanIconOption("device", "Outro", Icons.Default.DevicesOther)
    )

    fun iconForKey(key: String?): ImageVector {
        return options.firstOrNull { it.key == key }?.icon ?: Icons.Default.DevicesOther
    }

    fun inferKey(host: LanHostResult): String {
        val text = "${host.hostname} ${host.vendor}".lowercase()
        return when {
            host.isGateway -> "router"
            text.contains("tp-link") || text.contains("archer") || text.contains("ubiquiti") ||
                text.contains("mikrotik") || text.contains("router") || text.contains("netgear") ||
                text.contains("linksys") || text.contains("tenda") || text.contains("mercusys") ||
                text.contains("d-link") || text.contains("huawei") && host.openPorts.contains(80) -> "router"
            text.contains("skyworth") || text.contains("chromecast") || text.contains("fire tv") ||
                text.contains("roku") || text.contains("google tv") || text.contains("smart tv") ||
                text.contains("bravia") || text.contains("tizen") || text.contains("webos") ||
                text.contains("realme") && text.contains("tv") || host.openPorts.contains(8008) -> "tv"
            text.contains("printer") || text.contains("epson") || text.contains("hp ") ||
                text.contains("brother") || text.contains("canon") || host.openPorts.contains(9100) ||
                host.openPorts.contains(631) -> "printer"
            text.contains("camera") || text.contains("cam") || text.contains("intelbras") ||
                text.contains("hikvision") || text.contains("dahua") || host.openPorts.contains(554) -> "camera"
            text.contains("playstation") || text.contains("xbox") || text.contains("nintendo") -> "console"
            text.contains("iphone") || text.contains("galaxy") || text.contains("android") ||
                text.contains("samsung") || text.contains("xiaomi") || text.contains("motorola") ||
                text.contains("realme") || text.contains("pixel") || text.contains("redmi") -> "phone"
            text.contains("ipad") || text.contains("tablet") -> "tablet"
            text.contains("macbook") || text.contains("notebook") || text.contains("laptop") ||
                text.contains("dell") || text.contains("lenovo") || text.contains("positivo") -> "laptop"
            text.contains("intel") || text.contains("realtek") || text.contains("micro-star") ||
                text.contains("giga-byte") || text.contains("asus") || text.contains("desktop") ||
                host.openPorts.contains(445) || host.openPorts.contains(3389) -> "pc"
            text.contains("espressif") || text.contains("tuya") || text.contains("hue") ||
                text.contains("iot") || text.contains("plug") || text.contains("esp") -> "iot"
            text.contains("echo") || text.contains("alexa") || text.contains("sonos") ||
                text.contains("google home") || text.contains("nest") -> "speaker"
            text.contains("raspberry") || text.contains("proxmox") || text.contains("vmware") ||
                text.contains("qemu") || text.contains("super micro") || host.openPorts.contains(22) -> "server"
            else -> "device"
        }
    }

    fun resolveIcon(customIcon: String?, host: LanHostResult): ImageVector {
        return if (!customIcon.isNullOrBlank()) iconForKey(customIcon) else iconForKey(inferKey(host))
    }
}
