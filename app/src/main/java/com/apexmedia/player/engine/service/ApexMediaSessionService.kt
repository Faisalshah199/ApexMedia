package com.apexmedia.player.engine.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem as Media3MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.apexmedia.player.MainActivity
import com.apexmedia.player.R
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.playback.PlaybackController
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import javax.inject.Inject

/**
 * Unified Media3 MediaLibraryService providing:
 * - Foreground playback notification & lock-screen controls with explicit Stop button
 * - Clean stop on swipe-away from Recents (`onTaskRemoved`) & explicit stop action
 * - Bluetooth AVRCP metadata & hardware media button handling
 * - Android Auto browsable media tree (Recent, Videos, Songs, Favorites)
 * - Noisy disconnect pause & opt-in (default OFF) resume-on-Bluetooth/headset connect
 */
@AndroidEntryPoint
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ApexMediaSessionService : MediaLibraryService() {

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var repository: MediaLibraryRepository

    private var mediaLibrarySession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var audioManager: AudioManager? = null
    private var noisyReceiverRegistered = false

    private val stopSessionCommand = SessionCommand(ACTION_STOP_PLAYBACK, Bundle.EMPTY)

    private val stopCommandButton: CommandButton by lazy {
        CommandButton.Builder(CommandButton.ICON_STOP)
            .setDisplayName(getString(R.string.action_stop))
            .setSessionCommand(stopSessionCommand)
            .build()
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                playbackController.handleBecomingNoisy()
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val devices = addedDevices ?: return
            val route = devices.firstNotNullOfOrNull { mapOutputDevice(it) } ?: return
            playbackController.handleOutputRouteConnected(route)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val devices = removedDevices ?: return
            if (devices.any { mapOutputDevice(it) != null }) {
                playbackController.handleBecomingNoisy()
            }
        }
    }

    private val librarySessionCallback = object : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val baseResult = super.onConnect(session, controller)
            val sessionCommands = baseResult.availableSessionCommands
                .buildUpon()
                .add(stopSessionCommand)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(baseResult.availablePlayerCommands)
                .setCustomLayout(listOf(stopCommandButton))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_STOP_PLAYBACK) {
                stopPlaybackAndServiceCleanly()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Media3MediaItem>> {
            val rootItem = browsableFolder(NODE_ROOT, getString(R.string.app_name))
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<Media3MediaItem>>> = serviceScope.future {
            val children = resolveBrowseChildren(parentId)
            LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<Media3MediaItem>
        ): ListenableFuture<MutableList<Media3MediaItem>> = serviceScope.future {
            mediaItems.mapNotNull { item ->
                val domain = repository.getMediaById(item.mediaId)
                if (domain != null) domain.toBrowsableMedia3Item() else item
            }.toMutableList()
        }
    }

    internal suspend fun resolveBrowseChildren(parentId: String): List<Media3MediaItem> =
        when (parentId) {
            NODE_ROOT -> listOf(
                browsableFolder(NODE_RECENT, "Recently Played"),
                browsableFolder(NODE_SONGS, "Songs"),
                browsableFolder(NODE_VIDEOS, "Videos"),
                browsableFolder(NODE_FAVORITES, "Favorites")
            )
            NODE_RECENT -> repository.observeRecentlyPlayed(includeHidden = false, limit = 30)
                .first().map { it.toBrowsableMedia3Item() }
            NODE_SONGS -> repository.observeAudio(includeHidden = false)
                .first().map { it.toBrowsableMedia3Item() }
            NODE_VIDEOS -> repository.observeVideos(includeHidden = false)
                .first().map { it.toBrowsableMedia3Item() }
            NODE_FAVORITES -> repository.observeFavorites(includeHidden = false)
                .first().map { it.toBrowsableMedia3Item() }
            else -> emptyList()
        }

    internal fun activeSession(): MediaLibrarySession? = mediaLibrarySession

    override fun onCreate() {
        super.onCreate()
        val player = playbackController.getOrCreateSessionPlayer()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.notification_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_apex_notification)
        setMediaNotificationProvider(notificationProvider)

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, librarySessionCallback)
            .setSessionActivity(sessionActivity)
            .setCustomLayout(listOf(stopCommandButton))
            .setId(SESSION_ID)
            .build()

        registerAudioRoutingCallbacks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_PLAYBACK) {
            stopPlaybackAndServiceCleanly()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    /**
     * Swiping the app from Android Recents always saves resume position, stops playback,
     * removes the foreground media notification, and terminates the service cleanly.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopPlaybackAndServiceCleanly()
        super.onTaskRemoved(rootIntent)
    }

    fun stopPlaybackAndServiceCleanly() {
        playbackController.stopAndSaveResume()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterAudioRoutingCallbacks()
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerAudioRoutingCallbacks() {
        if (!noisyReceiverRegistered) {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
        audioManager = getSystemService(AudioManager::class.java)
        try {
            audioManager?.registerAudioDeviceCallback(
                audioDeviceCallback,
                Handler(Looper.getMainLooper())
            )
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("MediaSessionService", "Failed registering audio device callback", err)
        }
    }

    private fun unregisterAudioRoutingCallbacks() {
        if (noisyReceiverRegistered) {
            try {
                unregisterReceiver(becomingNoisyReceiver)
            } catch (err: Throwable) {
                AppDiagnosticsLog.record("MediaSessionService", "Unregister noisy receiver error", err)
            }
            noisyReceiverRegistered = false
        }
        try {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("MediaSessionService", "Unregister audio callback error", err)
        }
    }

    private fun mapOutputDevice(device: AudioDeviceInfo): AudioOutputRoute? {
        if (!device.isSink) return null
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> AudioOutputRoute.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudioOutputRoute.WIRED_HEADSET
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputRoute.USB_AUDIO
            else -> null
        }
    }

    private fun browsableFolder(id: String, title: String): Media3MediaItem =
        Media3MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()

    private fun MediaItem.toBrowsableMedia3Item(): Media3MediaItem =
        Media3MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setGenre(genre)
                    .setArtworkUri(artworkUri?.let { runCatching { Uri.parse(it) }.getOrNull() })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    companion object {
        const val SESSION_ID = "apex_media_unified_session"
        const val NOTIFICATION_CHANNEL_ID = "apex_media_playback_channel"
        const val ACTION_STOP_PLAYBACK = "com.apexmedia.player.action.STOP_PLAYBACK"
        const val NODE_ROOT = "apex_root"
        const val NODE_RECENT = "apex_recent"
        const val NODE_SONGS = "apex_songs"
        const val NODE_VIDEOS = "apex_videos"
        const val NODE_FAVORITES = "apex_favorites"
    }
}
