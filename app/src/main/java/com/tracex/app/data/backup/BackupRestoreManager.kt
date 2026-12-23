package com.tracex.app.data.backup

import android.content.Context
import android.net.Uri
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.db.FavoriteHostEntity
import com.tracex.app.data.db.SpeedRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BackupRestoreManager(private val context: Context) {

    suspend fun exportToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val db = AppDatabase.getInstance(context)
            val favorites = db.favoriteHostDao().getAll()
            val speeds = db.speedRecordDao().getAll()

            val root = JSONObject()
            root.put("app", "TraceX")
            root.put("version", 1)
            root.put("exportedAt", System.currentTimeMillis())

            val favArray = JSONArray()
            favorites.forEach { f ->
                favArray.put(JSONObject().apply {
                    put("label", f.label)
                    put("host", f.host)
                    put("port", f.port)
                    put("type", f.type)
                    put("createdAt", f.createdAt)
                })
            }
            root.put("favorites", favArray)

            val speedArray = JSONArray()
            speeds.forEach { s ->
                speedArray.put(JSONObject().apply {
                    put("timestamp", s.timestamp)
                    put("downloadMbps", s.downloadMbps)
                    put("uploadMbps", s.uploadMbps)
                    put("pingMs", s.pingMs)
                    put("jitterMs", s.jitterMs)
                    put("networkType", s.networkType)
                    put("isp", s.isp)
                })
            }
            root.put("speedRecords", speedArray)

            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Output stream unavailable")

            favorites.size + speeds.size
        }
    }

    suspend fun importFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Input stream unavailable")

            val root = JSONObject(text)
            val db = AppDatabase.getInstance(context)
            var count = 0

            val favArray = root.optJSONArray("favorites")
            if (favArray != null) {
                for (i in 0 until favArray.length()) {
                    val obj = favArray.getJSONObject(i)
                    db.favoriteHostDao().insert(
                        FavoriteHostEntity(
                            label = obj.optString("label", "Host"),
                            host = obj.optString("host", ""),
                            port = obj.optInt("port", 80),
                            type = obj.optString("type", "PING"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    count++
                }
            }

            val speedArray = root.optJSONArray("speedRecords")
            if (speedArray != null) {
                for (i in 0 until speedArray.length()) {
                    val obj = speedArray.getJSONObject(i)
                    db.speedRecordDao().insert(
                        SpeedRecordEntity(
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            downloadMbps = obj.optDouble("downloadMbps", 0.0),
                            uploadMbps = obj.optDouble("uploadMbps", 0.0),
                            pingMs = obj.optDouble("pingMs", 0.0),
                            jitterMs = obj.optDouble("jitterMs", 0.0),
                            networkType = obj.optString("networkType", "Wi-Fi"),
                            isp = obj.optString("isp", "N/A")
                        )
                    )
                    count++
                }
            }
            count
        }
    }
}
