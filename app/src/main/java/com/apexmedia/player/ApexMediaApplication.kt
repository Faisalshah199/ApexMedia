package com.apexmedia.player

import android.app.Application
import android.content.ComponentCallbacks2
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ApexMediaApplication : Application() {

    @Inject
    lateinit var metadataExtractor: MediaMetadataExtractor

    override fun onCreate() {
        super.onCreate()
        AppDiagnosticsLog.initialize(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::metadataExtractor.isInitialized) return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                metadataExtractor.trimMemoryCaches(aggressive = true)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                metadataExtractor.trimMemoryCaches(aggressive = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::metadataExtractor.isInitialized) {
            metadataExtractor.trimMemoryCaches(aggressive = true)
        }
    }
}
