package com.tracex.app.data.prefs

import android.content.Context
import com.tracex.app.engine.VideoTestRecord
import com.tracex.app.engine.VideoTierResult
import com.tracex.app.engine.VideoTierStatus
import org.json.JSONArray
import org.json.JSONObject

class VideoTestHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<VideoTestRecord> = runCatching {
        val raw = prefs.getString(KEY_RECORDS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val tiersArr = obj.optJSONArray("tiers") ?: JSONArray()
                val tiers = buildList {
                    for (j in 0 until tiersArr.length()) {
                        val t = tiersArr.getJSONObject(j)
                        val statusStr = t.optString("status", VideoTierStatus.FAIL.name)
                        val status = runCatching { VideoTierStatus.valueOf(statusStr) }
                            .getOrDefault(VideoTierStatus.FAIL)
                        add(
                            VideoTierResult(
                                label = t.optString("label"),
                                targetBitrateMbps = t.optDouble("targetMbps", 0.0),
                                playTimeMs = t.optLong("playMs", 0L),
                                bufferTimeMs = t.optLong("bufferMs", 0L),
                                achievedMbps = t.optDouble("achievedMbps", 0.0),
                                status = status,
                                minMbps = t.optDouble("minMbps", t.optDouble("achievedMbps", 0.0)),
                                maxMbps = t.optDouble("maxMbps", t.optDouble("achievedMbps", 0.0))
                            )
                        )
                    }
                }
                add(
                    VideoTestRecord(
                        id = obj.optLong("id", obj.optLong("ts")),
                        timestamp = obj.optLong("ts", 0L),
                        networkType = obj.optString("netType", "OTHER"),
                        networkName = obj.optString("netName", ""),
                        bestResolution = obj.optString("bestRes", "—"),
                        totalPlayMs = obj.optLong("playMs", 0L),
                        totalBufferMs = obj.optLong("bufferMs", 0L),
                        avgThroughputMbps = obj.optDouble("avgMbps", 0.0),
                        tiers = tiers
                    )
                )
            }
        }.sortedByDescending { it.timestamp }
    }.getOrDefault(emptyList())

    fun saveRecord(record: VideoTestRecord) {
        val current = loadAll().toMutableList()
        current.add(0, record)
        val trimmed = current.take(MAX_ENTRIES)
        val arr = JSONArray()
        trimmed.forEach { rec ->
            val obj = JSONObject().apply {
                put("id", rec.id)
                put("ts", rec.timestamp)
                put("netType", rec.networkType)
                put("netName", rec.networkName)
                put("bestRes", rec.bestResolution)
                put("playMs", rec.totalPlayMs)
                put("bufferMs", rec.totalBufferMs)
                put("avgMbps", rec.avgThroughputMbps)
                val tArr = JSONArray()
                rec.tiers.forEach { t ->
                    tArr.put(
                        JSONObject().apply {
                            put("label", t.label)
                            put("targetMbps", t.targetBitrateMbps)
                            put("playMs", t.playTimeMs)
                            put("bufferMs", t.bufferTimeMs)
                            put("achievedMbps", t.achievedMbps)
                            put("minMbps", t.minMbps)
                            put("maxMbps", t.maxMbps)
                            put("status", t.status.name)
                        }
                    )
                }
                put("tiers", tArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    fun clearAll() {
        prefs.edit().remove(KEY_RECORDS).apply()
    }

    companion object {
        private const val PREFS_NAME = "tracex_video_history"
        private const val KEY_RECORDS = "records_json"
        private const val MAX_ENTRIES = 200
    }
}
