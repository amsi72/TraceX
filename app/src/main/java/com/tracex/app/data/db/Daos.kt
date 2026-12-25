package com.tracex.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteHostDao {
    @Query("SELECT * FROM favorite_hosts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FavoriteHostEntity>>

    @Query("SELECT * FROM favorite_hosts ORDER BY createdAt DESC")
    suspend fun getAll(): List<FavoriteHostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: FavoriteHostEntity)

    @Delete
    suspend fun delete(item: FavoriteHostEntity)
}

@Dao
interface LanDeviceDao {
    @Query("SELECT * FROM lan_devices ORDER BY lastSeen DESC")
    fun observeAll(): Flow<List<LanDeviceEntity>>

    @Query("SELECT * FROM lan_devices ORDER BY lastSeen DESC")
    suspend fun getAll(): List<LanDeviceEntity>

    @Query("SELECT * FROM lan_devices WHERE macOrIp = :key LIMIT 1")
    suspend fun getByKey(key: String): LanDeviceEntity?

    @Query("UPDATE lan_devices SET customName = :customName, customIcon = :customIcon WHERE macOrIp = :key")
    suspend fun updateCustomMeta(key: String, customName: String?, customIcon: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: LanDeviceEntity)

    @Query("DELETE FROM lan_devices")
    suspend fun clearAll()
}

@Dao
interface SpeedRecordDao {
    @Query("SELECT * FROM speed_records ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SpeedRecordEntity>>

    @Query("SELECT * FROM speed_records ORDER BY timestamp DESC")
    suspend fun getAll(): List<SpeedRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: SpeedRecordEntity)

    @Query("DELETE FROM speed_records")
    suspend fun clearAll()
}

@Dao
interface PinnedShortcutDao {
    @Query("SELECT * FROM pinned_shortcuts")
    fun observeAll(): Flow<List<PinnedShortcutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PinnedShortcutEntity)

    @Delete
    suspend fun delete(item: PinnedShortcutEntity)
}
