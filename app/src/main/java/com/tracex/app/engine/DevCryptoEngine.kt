package com.tracex.app.engine

import android.util.Base64
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

object DevCryptoEngine {

    fun urlEncode(input: String): String = runCatching { URLEncoder.encode(input, "UTF-8") }.getOrDefault(input)
    fun urlDecode(input: String): String = runCatching { URLDecoder.decode(input, "UTF-8") }.getOrDefault(input)

    fun base64Encode(input: String): String =
        Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun base64Decode(input: String): String = runCatching {
        String(Base64.decode(input.trim(), Base64.DEFAULT), Charsets.UTF_8)
    }.getOrDefault("Base64 inválido")

    fun hexEncode(input: String): String =
        input.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

    fun hexDecode(input: String): String = runCatching {
        val clean = input.replace(" ", "").trim()
        require(clean.length % 2 == 0)
        val bytes = ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        String(bytes, Charsets.UTF_8)
    }.getOrDefault("Hex inválido")

    fun hash(input: String, algorithm: String): String = runCatching {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        digest.joinToString("") { "%02x".format(it) }
    }.getOrDefault("Erro")

    fun generateUuids(count: Int = 5, uppercase: Boolean = false, withHyphens: Boolean = true): List<String> {
        return (1..count.coerceIn(1, 50)).map {
            var u = UUID.randomUUID().toString()
            if (!withHyphens) u = u.replace("-", "")
            if (uppercase) u = u.uppercase()
            u
        }
    }

    fun generatePassword(length: Int = 16, upper: Boolean = true, digits: Boolean = true, symbols: Boolean = true): String {
        val pool = StringBuilder("abcdefghijklmnopqrstuvwxyz")
        if (upper) pool.append("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
        if (digits) pool.append("0123456789")
        if (symbols) pool.append("!@#\$%^&*()-_=+[]{}?")
        val rng = SecureRandom()
        return (1..length.coerceIn(6, 64)).map { pool[rng.nextInt(pool.length)] }.joinToString("")
    }
}
