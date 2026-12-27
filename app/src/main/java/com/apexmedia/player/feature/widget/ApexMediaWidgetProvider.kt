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
import com.apexmedia.player.engine.playback.PlaybackController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Ultra-lightweight event-driven OLED Home Screen AppWidget.
 * `updatePeriodMillis="0"` ensures zero background wakeups; updates are pushed strictly
 * when playback state or active track changes.
 */
class ApexMediaWidgetProvider : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun playbackController(): PlaybackController
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snap = runCatching {
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
                .playbackController()
                .state.value
        }.getOrNull()

        val title = snap?.currentItem?.title ?: "ApexMedia"
        val subtitle = snap?.currentItem?.artist?.takeIf { it != "Unknown Artist" }
            ?: snap?.currentItem?.folderName?.ifBlank { null }
            ?: "Tap to open library"
        val isPlaying = snap?.isPlaying == true

        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context, title, subtitle, isPlaying))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_PLAY -> {
                runCatching {
                    val controller = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        WidgetEntryPoint::class.java
                    ).playbackController()
                    if (controller.state.value.currentItem != null) {
                        controller.togglePlayPause()
                    } else {
                        launchApp(context)
                    }
                }
            }
            ACTION_SKIP_NEXT -> {
                runCatching {
                    val controller = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        WidgetEntryPoint::class.java
                    ).playbackController()
                    controller.skipNext()
                }
            }
        }
    }

    private fun launchApp(context: Context) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(openIntent) }
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.apexmedia.player.widget.ACTION_TOGGLE_PLAY"
        const val ACTION_SKIP_NEXT = "com.apexmedia.player.widget.ACTION_SKIP_NEXT"

        fun pushState(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val component = ComponentName(context, ApexMediaWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val views = buildRemoteViews(context, title, subtitle, isPlaying)
                    for (id in ids) {
                        manager.updateAppWidget(id, views)
                    }
                }
            }
            ApexMediaLargeWidgetProvider.pushState(context, title, subtitle, isPlaying)
        }

        private fun buildRemoteViews(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_apex_media)
            views.setTextViewText(R.id.widget_title, title.ifBlank { "ApexMedia" })
            views.setTextViewText(R.id.widget_subtitle, subtitle.ifBlank { "Tap to open library" })
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val launchPi = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchPi)

            val toggleIntent = Intent(context, ApexMediaWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_PLAY
            }
            val togglePi = PendingIntent.getBroadcast(
                context,
                101,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, togglePi)

            val nextIntent = Intent(context, ApexMediaWidgetProvider::class.java).apply {
                action = ACTION_SKIP_NEXT
            }
            val nextPi = PendingIntent.getBroadcast(
                context,
                102,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_next, nextPi)

            return views
        }
    }
}
