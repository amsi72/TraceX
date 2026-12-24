package com.tracex.app.navigation

object TargetHostHolder {
    @Volatile
    private var pendingHost: String? = null

    fun set(host: String) {
        val clean = host.trim()
        if (clean.isNotBlank() && clean != "N/A" && clean != "N/D") {
            pendingHost = clean
        }
    }

    fun consume(defaultValue: String): String {
        val v = pendingHost
        pendingHost = null
        return if (!v.isNullOrBlank()) v else defaultValue
    }
}
