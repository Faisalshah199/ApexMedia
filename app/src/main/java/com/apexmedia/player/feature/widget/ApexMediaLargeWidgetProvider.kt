package com.apexmedia.player.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.apexmedia.player.MainActivity
import com.apexmedia.player.R
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.engine.service.ApexMediaSessionService
import dagger.hilt.android.EntryPointAccessors

/**
 * 4×2 OLED Studio Home Screen Widget with Previous / Play-Pause / Next / Clean Stop controls.
 * Strictly event-driven (`updatePeriodMillis="0"`) for 0% background battery drain.
 */
class ApexMediaLargeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snap = try {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                ApexMediaWidgetProvider.WidgetEntryPoint::class.java
            ).playbackController().state.value
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("LargeWidget", "Failed reading playback snapshot", err)
            null
        }
        val title = snap?.currentItem?.title ?: context.getString(R.string.app_name)
        val subtitle = snap?.currentItem?.artist?.takeIf { it != "Unknown Artist" }
            ?: snap?.currentItem?.folderName?.ifBlank { null }
            ?: context.getString(R.string.widget_default_subtitle)
        val isPlaying = snap?.isPlaying == true

        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, title, subtitle, isPlaying))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        try {
            val controller = EntryPointAccessors.fromApplication(
                context.applicationContext,
                ApexMediaWidgetProvider.WidgetEntryPoint::class.java
            ).playbackController()
            when (intent.action) {
                ACTION_PREV -> controller.skipPrevious()
                ACTION_TOGGLE_PLAY -> {
                    if (controller.state.value.currentItem != null) {
                        controller.togglePlayPause()
                    } else {
                        val open = Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        context.startActivity(open)
                    }
                }
                ACTION_NEXT -> controller.skipNext()
                ACTION_STOP -> {
                    controller.stopAndSaveResume()
                    context.stopService(Intent(context, ApexMediaSessionService::class.java))
                }
            }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("LargeWidget", "Widget action failed: ${intent.action}", err)
        }
    }

    companion object {
        const val ACTION_PREV = "com.apexmedia.player.widget.large.ACTION_PREV"
        const val ACTION_TOGGLE_PLAY = "com.apexmedia.player.widget.large.ACTION_TOGGLE_PLAY"
        const val ACTION_NEXT = "com.apexmedia.player.widget.large.ACTION_NEXT"
        const val ACTION_STOP = "com.apexmedia.player.widget.large.ACTION_STOP"

        fun pushState(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val component = ComponentName(context, ApexMediaLargeWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context, title, subtitle, isPlaying)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            } catch (err: Throwable) {
                AppDiagnosticsLog.record("LargeWidget", "Widget state push failed", err)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_apex_media_large)
            views.setTextViewText(R.id.widget_large_title, title.ifBlank { context.getString(R.string.app_name) })
            views.setTextViewText(
                R.id.widget_large_subtitle,
                subtitle.ifBlank { context.getString(R.string.widget_default_subtitle) }
            )
            views.setImageViewResource(
                R.id.widget_large_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            views.setOnClickPendingIntent(
                R.id.widget_large_root,
                PendingIntent.getActivity(context, 200, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            views.setOnClickPendingIntent(
                R.id.widget_large_prev,
                PendingIntent.getBroadcast(
                    context,
                    201,
                    Intent(context, ApexMediaLargeWidgetProvider::class.java).apply { action = ACTION_PREV },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_large_play_pause,
                PendingIntent.getBroadcast(
                    context,
                    202,
                    Intent(context, ApexMediaLargeWidgetProvider::class.java).apply { action = ACTION_TOGGLE_PLAY },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_large_next,
                PendingIntent.getBroadcast(
                    context,
                    203,
                    Intent(context, ApexMediaLargeWidgetProvider::class.java).apply { action = ACTION_NEXT },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_large_stop,
                PendingIntent.getBroadcast(
                    context,
                    204,
                    Intent(context, ApexMediaLargeWidgetProvider::class.java).apply { action = ACTION_STOP },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            return views
        }
    }
}
