package com.tracex.app.data.oui

object OuiLookup {
    private val vendors = mapOf(
        "00:00:0C" to "Cisco Systems, Inc",
        "00:01:42" to "Cisco Systems, Inc",
        "00:03:93" to "Apple, Inc",
        "00:04:0E" to "AVM GmbH",
        "00:04:5A" to "Linksys Group",
        "00:05:5D" to "D-Link Systems",
        "00:06:5B" to "Dell Inc",
        "00:07:E9" to "Intel Corp",
        "00:0C:29" to "VMware, Inc",
        "00:0D:93" to "Apple, Inc",
        "00:12:43" to "Cisco Systems, Inc",
        "00:14:22" to "Dell Inc",
        "00:15:5D" to "Microsoft Corp",
        "00:16:3E" to "Xen Virtual",
        "00:17:88" to "Philips Hue",
        "00:1A:11" to "Google, Inc",
        "00:1B:63" to "Apple, Inc",
        "00:1E:58" to "D-Link Corp",
        "00:21:6A" to "Intel Corp",
        "00:24:D7" to "Intel Corp",
        "00:25:90" to "Super Micro Computer",
        "00:50:56" to "VMware, Inc",
        "04:D4:C4" to "ASUSTek Computer",
        "08:00:27" to "Oracle VirtualBox",
        "08:96:D7" to "AVM Audiovisuelles",
        "0C:80:63" to "TP-Link Technologies",
        "10:FE:ED" to "TP-Link Technologies",
        "14:CC:20" to "TP-Link Technologies",
        "18:D6:C7" to "TP-Link Technologies",
        "1C:3B:F3" to "TP-Link Technologies",
        "20:CF:30" to "ASUSTek Computer",
        "24:DF:6A" to "Samsung Electronics",
        "28:6C:07" to "Xiaomi Communications",
        "2C:F0:5D" to "Micro-Star INTL",
        "30:B5:C2" to "TP-Link Technologies",
        "34:CE:00" to "Xiaomi Communications",
        "38:D5:47" to "ASUSTek Computer",
        "3C:5A:B4" to "Google, Inc",
        "40:B0:76" to "ASUSTek Computer",
        "44:D9:E7" to "Ubiquiti Inc",
        "48:2C:A0" to "Xiaomi Communications",
        "4C:5E:0C" to "MikroTik Routerboard",
        "50:C7:BF" to "TP-Link Technologies",
        "54:AF:97" to "TP-Link Technologies",
        "58:EF:68" to "Belkin International",
        "60:E3:27" to "TP-Link Technologies",
        "64:70:02" to "TP-Link Technologies",
        "68:7F:F0" to "TP-Link Systems Inc",
        "6C:5A:B0" to "TP-Link Technologies",
        "70:4F:57" to "TP-Link Technologies",
        "74:DA:38" to "Edimax Technology",
        "78:8A:20" to "Ubiquiti Inc",
        "7C:8B:CA" to "TP-Link Technologies",
        "80:2A:A8" to "Ubiquiti Inc",
        "84:D8:1B" to "TP-Link Technologies",
        "88:71:B1" to "Huawei Technologies",
        "8C:85:90" to "Apple, Inc",
        "90:9A:4A" to "TP-Link Technologies",
        "94:83:C4" to "GL Technologies",
        "98:DA:C4" to "TP-Link Technologies",
        "A0:F3:C1" to "TP-Link Technologies",
        "A4:2B:B0" to "TP-Link Technologies",
        "AC:84:C6" to "TP-Link Technologies",
        "B0:4E:26" to "TP-Link Technologies",
        "B4:2E:99" to "Giga-Byte Technology",
        "B8:27:EB" to "Raspberry Pi Foundation",
        "BC:24:11" to "Proxmox Server Solutions",
        "C0:25:E9" to "TP-Link Technologies",
        "C4:6E:1F" to "TP-Link Technologies",
        "C8:3A:35" to "Tenda Technology",
        "CC:32:E5" to "TP-Link Technologies",
        "D0:37:45" to "TP-Link Technologies",
        "D4:6E:0E" to "TP-Link Technologies",
        "D8:0D:17" to "TP-Link Technologies",
        "DC:A6:32" to "Raspberry Pi Trading",
        "E0:63:DA" to "Ubiquiti Inc",
        "E4:5F:01" to "Raspberry Pi Trading",
        "E8:94:F6" to "TP-Link Technologies",
        "EC:08:6B" to "TP-Link Technologies",
        "F0:9F:C2" to "Ubiquiti Inc",
        "F4:F2:6D" to "TP-Link Technologies",
        "F8:1A:67" to "TP-Link Technologies",
        "FC:EC:DA" to "Ubiquiti Inc"
    )

    fun lookup(mac: String?): String {
        if (mac.isNullOrBlank()) return "N/A"
        val clean = mac.uppercase().replace("-", ":").trim()
        if (clean.length < 8) return "N/A"
        val prefix = clean.substring(0, 8)
        vendors[prefix]?.let { return it }
        val firstOctet = prefix.substring(0, 2).toIntOrNull(16)
        if (firstOctet != null && (firstOctet and 0x02) != 0) {
            return "MAC Privado / Aleatório"
        }
        return "Desconhecido"
    }
}
