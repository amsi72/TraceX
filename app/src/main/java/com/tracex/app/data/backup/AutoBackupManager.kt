package com.tracex.app.data.backup

import android.content.Context
import android.net.Uri
import com.tracex.app.data.db.AppDatabase
import com.tracex.app.data.prefs.AutoBackupFrequency
import com.tracex.app.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object AutoBackupManager {
    private const val HOUR_MS = 60L * 60L * 1000L
    private const val DAY_MS = 24L * HOUR_MS
    private const val WEEK_MS = 7L * DAY_MS
    private const val MONTH_MS = 30L * DAY_MS

    suspend fun runIfDue(
        context: Context,
        db: AppDatabase,
        store: SettingsStore,
        frequency: AutoBackupFrequency,
        lastBackupEpochMs: Long,
        forceOnChange: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val due = when (frequency) {
            AutoBackupFrequency.OFF -> false
            AutoBackupFrequency.ON_CHANGE -> forceOnChange
            AutoBackupFrequency.HOURLY -> (now - lastBackupEpochMs) >= HOUR_MS
            AutoBackupFrequency.DAILY -> (now - lastBackupEpochMs) >= DAY_MS
            AutoBackupFrequency.WEEKLY -> (now - lastBackupEpochMs) >= WEEK_MS
            AutoBackupFrequency.MONTHLY -> (now - lastBackupEpochMs) >= MONTH_MS
        }
        if (!due) return@withContext false

        val ok = runCatching {
            val mgr = BackupRestoreManager(context, db)
            val dir = File(context.filesDir, "auto_backups").apply { mkdirs() }
            val target = File(dir, "tracex_autobackup_latest.json")
            val res = mgr.exportToUri(Uri.fromFile(target))
            if (res.isSuccess) {
                store.setLastAutoBackupEpochMs(now)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        ok
    }
}
