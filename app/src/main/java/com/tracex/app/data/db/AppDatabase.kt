package com.tracex.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteHostEntity::class,
        LanDeviceEntity::class,
        SpeedRecordEntity::class,
        PinnedShortcutEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteHostDao(): FavoriteHostDao
    abstract fun lanDeviceDao(): LanDeviceDao
    abstract fun speedRecordDao(): SpeedRecordDao
    abstract fun pinnedShortcutDao(): PinnedShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tracex_database.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
