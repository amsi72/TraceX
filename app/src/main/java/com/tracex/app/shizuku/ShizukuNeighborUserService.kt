package com.tracex.app.shizuku

import android.content.Context
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Privileged Shizuku UserService executing standard Linux `ip neigh` / `ip link`
 * commands inside Shizuku's shell context so LAN Scanner can read every device's
 * real MAC address on Android 11–17 without root.
 */
@Keep
class ShizukuNeighborUserService : IShizukuNeighborService.Stub {

    @Keep
    constructor() : super()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    override fun destroy() {
        kotlin.system.exitProcess(0)
    }

    override fun getNeighborTable(): String {
        val sb = StringBuilder()
        runCommand(listOf("/system/bin/ip", "neigh", "show")).let {
            if (it.isNotBlank()) sb.append(it).append('\n')
        }
        runCommand(listOf("/system/bin/ip", "-4", "neigh", "show")).let {
            if (it.isNotBlank()) sb.append(it).append('\n')
        }
        return sb.toString()
    }

    override fun getLinkAddresses(): String {
        return runCommand(listOf("/system/bin/ip", "-o", "link", "show"))
    }

    private fun runCommand(cmd: List<String>): String {
        return runCatching {
            val proc = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            try {
                val output = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
                proc.waitFor()
                output
            } finally {
                runCatching { proc.destroy() }
            }
        }.getOrDefault("")
    }
}
