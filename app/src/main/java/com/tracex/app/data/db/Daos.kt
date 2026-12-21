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
    suspend fun getAllOnce(): List<FavoriteHostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteHostEntity): Long

    @Delete
    suspend fun delete(entity: FavoriteHostEntity)

    @Query("DELETE FROM favorite_hosts")
    suspend fun deleteAll()
}

@Dao
interface LanDeviceDao {
    @Query("SELECT * FROM lan_devices ORDER BY lastSeen DESC")
    fun observeAll(): Flow<List<LanDeviceEntity>>

    @Query("SELECT * FROM lan_devices ORDER BY lastSeen DESC")
    suspend fun getAllOnce(): List<LanDeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<LanDeviceEntity>)

    @Query("DELETE FROM lan_devices")
    suspend fun deleteAll()
}

@Dao
interface SpeedRecordDao {
    @Query("SELECT * FROM speed_records ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SpeedRecordEntity>>

    @Query("SELECT * FROM speed_records ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<SpeedRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: SpeedRecordEntity): Long

    @Query("DELETE FROM speed_records")
    suspend fun deleteAll()
}

@Dao
interface PinnedShortcutDao {
    @Query("SELECT * FROM pinned_shortcuts ORDER BY customLabel ASC")
    fun observeAll(): Flow<List<PinnedShortcutEntity>>

    @Query("SELECT * FROM pinned_shortcuts ORDER BY customLabel ASC")
    suspend fun getAllOnce(): List<PinnedShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(shortcut: PinnedShortcutEntity)

    @Delete
    suspend fun delete(shortcut: PinnedShortcutEntity)

    @Query("DELETE FROM pinned_shortcuts")
    suspend fun deleteAll()
}
