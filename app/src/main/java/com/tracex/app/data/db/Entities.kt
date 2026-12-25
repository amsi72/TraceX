package com.tracex.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_hosts")
data class FavoriteHostEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val host: String,
    val port: Int = 80,
    val type: String = "PING",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "lan_devices")
data class LanDeviceEntity(
    @PrimaryKey val macOrIp: String,
    val ip: String,
    val hostname: String,
    val vendor: String,
    val lastSeen: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val customName: String? = null,
    val customIcon: String? = null
)

@Entity(tableName = "speed_records")
data class SpeedRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val networkType: String,
    val isp: String
)

@Entity(tableName = "pinned_shortcuts")
data class PinnedShortcutEntity(
    @PrimaryKey val toolId: String,
    val customLabel: String,
    val targetHost: String = ""
)
