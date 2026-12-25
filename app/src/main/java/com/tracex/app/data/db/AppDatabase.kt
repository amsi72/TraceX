package com.tracex.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteHostEntity::class,
        LanDeviceEntity::class,
        SpeedRecordEntity::class,
        PinnedShortcutEntity::class
    ],
    version = 2,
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

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lan_devices ADD COLUMN customName TEXT")
                db.execSQL("ALTER TABLE lan_devices ADD COLUMN customIcon TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tracex_database.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
