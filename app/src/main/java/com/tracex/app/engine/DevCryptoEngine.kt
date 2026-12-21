package com.tracex.app.engine

import android.util.Base64
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import kotlin.math.log2

object DevCryptoEngine {
    private val secureRandom = SecureRandom()

    fun urlEncode(input: String): String = runCatching { URLEncoder.encode(input, "UTF-8") }.getOrDefault(input)
    fun urlDecode(input: String): String = runCatching { URLDecoder.decode(input, "UTF-8") }.getOrDefault(input)

    fun base64Encode(input: String, urlSafe: Boolean): String {
        val flags = if (urlSafe) Base64.URL_SAFE or Base64.NO_WRAP else Base64.NO_WRAP
        return Base64.encodeToString(input.toByteArray(Charsets.UTF_8), flags)
    }

    fun base64Decode(input: String, urlSafe: Boolean): String {
        return runCatching {
            val flags = if (urlSafe) Base64.URL_SAFE else Base64.DEFAULT
            String(Base64.decode(input.trim(), flags), Charsets.UTF_8)
        }.getOrElse { "Base64 inválido" }
    }

    fun textToHex(input: String): String =
        input.toByteArray(Charsets.UTF_8).joinToString(" ") { String.format("%02X", it) }

    fun hexToText(input: String): String {
        return runCatching {
            val clean = input.replace(Regex("""[^0-9A-Fa-f]"""), "")
            require(clean.length % 2 == 0) { "Hexadecimal com tamanho ímpar." }
            val bytes = ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            String(bytes, Charsets.UTF_8)
        }.getOrElse { "Hex inválido" }
    }

    fun computeHash(input: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format("%02x", it) }
    }

    fun generateUuids(count: Int, uppercase: Boolean, withHyphens: Boolean): List<String> {
        return (1..count.coerceIn(1, 50)).map {
            var u = UUID.randomUUID().toString()
            if (!withHyphens) u = u.replace("-", "")
            if (uppercase) u = u.uppercase()
            u
        }
    }

    fun generatePassword(
        length: Int,
        useUpper: Boolean,
        useLower: Boolean,
        useDigits: Boolean,
        useSymbols: Boolean
    ): Pair<String, Double> {
        val pool = buildString {
            if (useUpper) append("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
            if (useLower) append("abcdefghijklmnopqrstuvwxyz")
            if (useDigits) append("0123456789")
            if (useSymbols) append("!@#\$%^&*()-_=+[]{};:,.<>?")
        }.ifEmpty { "abcdefghijklmnopqrstuvwxyz0123456789" }

        val len = length.coerceIn(4, 128)
        val pwd = buildString(len) {
            repeat(len) { append(pool[secureRandom.nextInt(pool.length)]) }
        }
        val entropyBits = len * log2(pool.length.toDouble())
        return pwd to entropyBits
    }
}
