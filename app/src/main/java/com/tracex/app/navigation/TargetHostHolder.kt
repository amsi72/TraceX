package com.tracex.app.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

object TargetHostHolder {
    @Volatile
    private var pendingHost: String? = null

    private val _sharedHostFlow = MutableStateFlow<String?>(null)
    val sharedHostFlow: StateFlow<String?> = _sharedHostFlow.asStateFlow()

    fun set(host: String) {
        val clean = extractHost(host)
        if (clean.isNotBlank() && clean != "N/A" && clean != "N/D") {
            pendingHost = clean
        }
    }

    fun consume(defaultValue: String): String {
        val v = pendingHost
        pendingHost = null
        return if (!v.isNullOrBlank()) v else defaultValue
    }

    fun publishSharedText(raw: String?) {
        val host = extractHost(raw.orEmpty())
        if (host.isNotBlank()) {
            pendingHost = host
            _sharedHostFlow.value = host
        }
    }

    fun clearSharedHost() {
        _sharedHostFlow.value = null
    }

    fun extractHost(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        val urlRegex = Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)
        val ipRegex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
        val domainRegex = Regex("""\b[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+\b""")

        urlRegex.find(trimmed)?.value?.let { urlStr ->
            val host = runCatching { URI(urlStr).host }.getOrNull()
            if (!host.isNullOrBlank()) return host
        }
        ipRegex.find(trimmed)?.value?.let { return it }
        domainRegex.find(trimmed)?.value?.let { return it }
        return trimmed.lineSequence().firstOrNull()?.trim().orEmpty().take(120)
    }
}
