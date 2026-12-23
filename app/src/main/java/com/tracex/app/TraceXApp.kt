package com.tracex.app

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class TraceXApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            val baseDir = File(cacheDir, "osmdroid").apply { mkdirs() }
            val tileDir = File(baseDir, "tiles").apply { mkdirs() }
            val cfg = Configuration.getInstance()
            cfg.load(this, getSharedPreferences("tracex_osmdroid", MODE_PRIVATE))
            cfg.userAgentValue = packageName
            cfg.osmdroidBasePath = baseDir
            cfg.osmdroidTileCache = tileDir
        }
    }
}
