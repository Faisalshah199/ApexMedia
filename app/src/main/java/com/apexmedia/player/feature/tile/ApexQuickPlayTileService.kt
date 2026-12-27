package com.apexmedia.player.feature.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.apexmedia.player.MainActivity
import com.apexmedia.player.R
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.engine.playback.PlaybackController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Battery-friendly Android Quick Settings Tile (API 26+) to toggle active playback or
 * jump straight into ApexMedia without running any background polling loop.
 */
class ApexQuickPlayTileService : TileService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface TileEntryPoint {
        fun playbackController(): PlaybackController
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        try {
            val controller = EntryPointAccessors.fromApplication(
                applicationContext,
                TileEntryPoint::class.java
            ).playbackController()
            if (controller.state.value.currentItem != null) {
                controller.togglePlayPause()
                refreshTile()
            } else {
                val launch = Intent(this, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_SHORTCUT_RESUME
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = PendingIntent.getActivity(
                        this,
                        401,
                        launch,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    launchActivityLegacy(launch)
                }
            }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("QuickTile", "Quick Settings tile click failed", err)
        }
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchActivityLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val snap = try {
            EntryPointAccessors.fromApplication(applicationContext, TileEntryPoint::class.java)
                .playbackController()
                .state.value
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("QuickTile", "Failed reading playback state for tile", err)
            null
        }
        val item = snap?.currentItem
        tile.label = item?.title?.take(22) ?: getString(R.string.qs_tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                snap?.isPlaying == true -> getString(R.string.action_pause)
                item != null -> getString(R.string.action_play)
                else -> getString(R.string.shortcut_resume_short)
            }
        }
        tile.state = when {
            snap?.isPlaying == true -> Tile.STATE_ACTIVE
            item != null -> Tile.STATE_INACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
