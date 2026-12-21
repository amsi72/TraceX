package com.tracex.app.data.backup

import android.content.Context
import android.net.Uri
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.data.db.LanDeviceEntity
import com.tracex.app.data.db.PinnedShortcutEntity
import com.tracex.app.data.db.SpeedRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BackupRestoreManager(
    private val context: Context,
    private val database: AppDatabase
) {
    suspend fun exportToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()
            root.put("app", "TraceX")
            root.put("schemaVersion", 1)
            root.put("exportedAt", System.currentTimeMillis())

            val favArray = JSONArray()
            database.favoriteHostDao().getAllOnce().forEach { item ->
                favArray.put(
                    JSONObject().apply {
                        put("label", item.label)
                        put("host", item.host)
                        if (item.port != null) put("port", item.port)
                        put("type", item.type)
                        put("createdAt", item.createdAt)
                    }
                )
            }
            root.put("favoriteHosts", favArray)

            val lanArray = JSONArray()
            database.lanDeviceDao().getAllOnce().forEach { dev ->
                lanArray.put(
                    JSONObject().apply {
                        put("macOrIp", dev.macOrIp)
                        put("ip", dev.ip)
                        put("hostname", dev.hostname)
                        put("vendor", dev.vendor)
                        put("lastSeen", dev.lastSeen)
                        put("isFavorite", dev.isFavorite)
                    }
                )
            }
            root.put("lanDevices", lanArray)

            val speedArray = JSONArray()
            database.speedRecordDao().getAllOnce().forEach { rec ->
                speedArray.put(
                    JSONObject().apply {
                        put("timestamp", rec.timestamp)
                        put("downloadMbps", rec.downloadMbps)
                        put("uploadMbps", rec.uploadMbps)
                        put("pingMs", rec.pingMs)
                        put("jitterMs", rec.jitterMs)
                        put("networkType", rec.networkType)
                        put("isp", rec.isp)
                    }
                )
            }
            root.put("speedRecords", speedArray)

            val shortcutArray = JSONArray()
            database.pinnedShortcutDao().getAllOnce().forEach { sc ->
                shortcutArray.put(
                    JSONObject().apply {
                        put("toolId", sc.toolId)
                        put("customLabel", sc.customLabel)
                        put("targetHost", sc.targetHost)
                    }
                )
            }
            root.put("pinnedShortcuts", shortcutArray)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("OutputStream unavailable")
        }
    }

    suspend fun importFromUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("InputStream unavailable")

            val root = JSONObject(raw)
            val favArray = root.optJSONArray("favoriteHosts")
            if (favArray != null) {
                for (i in 0 until favArray.length()) {
                    val obj = favArray.getJSONObject(i)
                    database.favoriteHostDao().insert(
                        FavoriteHostEntity(
                            label = obj.optString("label", "Host"),
                            host = obj.optString("host", ""),
                            port = if (obj.has("port")) obj.optInt("port") else null,
                            type = obj.optString("type", "PING"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val lanArray = root.optJSONArray("lanDevices")
            if (lanArray != null) {
                val list = mutableListOf<LanDeviceEntity>()
                for (i in 0 until lanArray.length()) {
                    val obj = lanArray.getJSONObject(i)
                    val key = obj.optString("macOrIp", "")
                    if (key.isNotBlank()) {
                        list.add(
                            LanDeviceEntity(
                                macOrIp = key,
                                ip = obj.optString("ip", ""),
                                hostname = obj.optString("hostname", ""),
                                vendor = obj.optString("vendor", ""),
                                lastSeen = obj.optLong("lastSeen", System.currentTimeMillis()),
                                isFavorite = obj.optBoolean("isFavorite", false)
                            )
                        )
                    }
                }
                if (list.isNotEmpty()) {
                    database.lanDeviceDao().upsertAll(list)
                }
            }

            val speedArray = root.optJSONArray("speedRecords")
            if (speedArray != null) {
                for (i in 0 until speedArray.length()) {
                    val obj = speedArray.getJSONObject(i)
                    database.speedRecordDao().insert(
                        SpeedRecordEntity(
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            downloadMbps = obj.optDouble("downloadMbps", 0.0),
                            uploadMbps = obj.optDouble("uploadMbps", 0.0),
                            pingMs = obj.optDouble("pingMs", 0.0),
                            jitterMs = obj.optDouble("jitterMs", 0.0),
                            networkType = obj.optString("networkType", "Wi-Fi"),
                            isp = obj.optString("isp", "")
                        )
                    )
                }
            }

            val shortcutArray = root.optJSONArray("pinnedShortcuts")
            if (shortcutArray != null) {
                for (i in 0 until shortcutArray.length()) {
                    val obj = shortcutArray.getJSONObject(i)
                    val toolId = obj.optString("toolId", "")
                    if (toolId.isNotBlank()) {
                        database.pinnedShortcutDao().upsert(
                            PinnedShortcutEntity(
                                toolId = toolId,
                                customLabel = obj.optString("customLabel", toolId),
                                targetHost = obj.optString("targetHost", "")
                            )
                        )
                    }
                }
            }
        }
    }
}
