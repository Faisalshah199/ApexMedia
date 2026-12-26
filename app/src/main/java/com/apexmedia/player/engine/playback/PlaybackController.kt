package com.apexmedia.player.engine.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.AudioFocusState
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.AudioTrackInfo
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.RepeatMode
import com.apexmedia.player.core.model.ReplayGainMode
import com.apexmedia.player.core.model.SeriesSkipRule
import com.apexmedia.player.core.model.SleepTimerState
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.SubtitleTrackInfo
import com.apexmedia.player.core.model.TrackPreferences
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.dsp.AudioDelayProcessor
import com.apexmedia.player.engine.dsp.CrossfadeController
import com.apexmedia.player.engine.dsp.PlatformAudioEffectsController
import com.apexmedia.player.engine.dsp.ReplayGainEngine
import com.apexmedia.player.engine.dsp.ReplayGainInfo
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import com.apexmedia.player.feature.widget.ApexMediaWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.MediaItem as Media3MediaItem

/**
 * Swap-safe ForwardingPlayer allowing live HW<->SW ExoPlayer reconstruction while keeping
 * MediaLibrarySession, notifications, Bluetooth AVRCP, and Android Auto seamlessly attached.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SwapSafeForwardingPlayer(initialPlayer: Player) : ForwardingPlayer(initialPlayer) {
    private var delegatePlayer: Player = initialPlayer

    fun swapPlayer(newPlayer: Player) {
        delegatePlayer = newPlayer
    }

    override fun getWrappedPlayer(): Player = delegatePlayer
}

/**
 * Unified single-source-of-truth PlaybackController backing Video, Audio, PiP, Background Audio,
 * DSP, Dual Subtitles, Chapters, Hardware Audio Offload, Per-Device Auto-DSP, Series Up-Next,
 * Audio Focus, Bluetooth/Wired routing, AppWidget push, and MediaSessionService without races.
 */
@Singleton
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MediaLibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val metadataExtractor: MediaMetadataExtractor,
    private val platformAudioEffects: PlatformAudioEffectsController,
    private val clipExporter: MediaClipExporter,
    private val dispatchers: DispatcherProvider
) {

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private val engineMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val audioDelayProcessor = AudioDelayProcessor()
    private val dspAudioProcessor = ApexDspAudioProcessor()
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    val spectrumBands: StateFlow<FloatArray> = dspAudioProcessor.spectrumBands

    @Volatile
    private var exoPlayer: ExoPlayer? = null

    @Volatile
    private var forwardingPlayer: SwapSafeForwardingPlayer? = null

    private var tickerRunning: Boolean = false
    private var focusRequest: AudioFocusRequest? = null
    private var unshuffledQueue: List<MediaItem> = emptyList()
    private var offlineOnlyMode: Boolean = false
    private var autoResumeVideos: Boolean = true
    private var gaplessPlayback: Boolean = true
    private var hardwareAudioOffloadSetting: Boolean = true
    private var lowBatteryGuardSetting: Boolean = true
    private var audiobookAutoModeSetting: Boolean = true
    private var visualizerVisible: Boolean = true
    private var lastProgressSaveAtMs: Long = 0L
    private var speedBeforeHoldBoost: Float? = null
    private var introAutoSkippedMediaId: String? = null
    private var upNextDismissedMediaId: String? = null
    private var upNextTriggerAccumMs: Long = 0L

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (!tickerRunning) return
            val intervalMs = if (_state.value.isLowBatteryMode) 250L else 100L
            onPlaybackTick(intervalMs)
            if (tickerRunning) {
                mainHandler.postDelayed(this, intervalMs)
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val mapped = when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> AudioFocusState.GAIN
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> AudioFocusState.LOSS_TRANSIENT
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> AudioFocusState.LOSS_TRANSIENT_CAN_DUCK
            else -> AudioFocusState.LOSS
        }
        handleAudioFocusChange(mapped)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startTicker()
            } else {
                stopTicker()
                persistCurrentProgress(incrementPlayCount = false)
            }
            refreshBatteryAndSpectrumState()
            pushWidgetUpdate()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY) {
                val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: _state.value.durationMs
                _state.update { it.copy(durationMs = dur, playbackError = null) }
                platformAudioEffects.attachToAudioSession(player.audioSessionId)
                refreshTracks(player.currentTracks)
                applyReplayGainForCurrentItem()
                applyHardwareOffloadPolicy()
            } else if (playbackState == Player.STATE_ENDED) {
                stopTicker()
                val current = _state.value.currentItem
                if (current != null) {
                    scope.launch {
                        repository.recordPlaybackProgress(
                            item = current,
                            positionMs = _state.value.durationMs,
                            durationMs = _state.value.durationMs,
                            incrementPlayCount = false
                        )
                    }
                }
                if (_state.value.sleepTimer.isActive && _state.value.sleepTimer.stopAtEndOfTrack) {
                    cancelSleepTimer()
                    pause()
                } else if (_state.value.upNextCandidate != null && upNextDismissedMediaId != current?.id) {
                    playUpNextNow()
                }
                pushWidgetUpdate()
            } else if (playbackState == Player.STATE_IDLE) {
                stopTicker()
            }
        }

        override fun onMediaItemTransition(mediaItem: Media3MediaItem?, reason: Int) {
            val player = exoPlayer ?: return
            val newIdx = player.currentMediaItemIndex
            val queue = _state.value.queue
            if (newIdx in queue.indices) {
                val prevSleepEndTrack = _state.value.sleepTimer.isActive && _state.value.sleepTimer.stopAtEndOfTrack
                if (prevSleepEndTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    cancelSleepTimer()
                }
                val item = queue[newIdx]
                introAutoSkippedMediaId = null
                upNextDismissedMediaId = null
                upNextTriggerAccumMs = 0L
                _state.update {
                    it.copy(
                        currentIndex = newIdx,
                        durationMs = item.durationMs,
                        positionMs = 0L,
                        abLoop = it.abLoop.clear(),
                        externalSubtitles = null,
                        activeSubtitleCues = emptyList(),
                        secondarySubtitles = null,
                        secondarySubtitleTrackId = null,
                        activeSecondarySubtitleCues = emptyList(),
                        chapters = emptyList(),
                        upNextCandidate = null,
                        upNextCountdownSec = null,
                        lyrics = null
                    )
                }
                scope.launch {
                    loadPreferencesAndSidecarsFor(item)
                    repository.recordPlaybackProgress(item, 0L, item.durationMs, incrementPlayCount = true)
                }
                pushWidgetUpdate()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.update {
                    it.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height
                    )
                }
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            platformAudioEffects.attachToAudioSession(audioSessionId)
        }

        override fun onPlayerError(error: PlaybackException) {
            val isDecoderFailure = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED

            if (isDecoderFailure && _state.value.decoderMode != DecoderMode.SOFTWARE) {
                // Automatic Hardware -> Software/FFmpeg decoder fallback at exact playback position
                _state.update {
                    it.copy(
                        decoderFallbackCount = it.decoderFallbackCount + 1,
                        playbackError = "Hardware decoder failed; switching to software/FFmpeg decoder..."
                    )
                }
                scope.launch {
                    setDecoderMode(DecoderMode.SOFTWARE)
                }
            } else {
                stopTicker()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        playbackError = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                    )
                }
            }
        }
    }

    init {
        // Zero-idle architecture: ticker stays completely stopped until playback starts!
        dspAudioProcessor.setSpectrumEnabled(false)
        scope.launch {
            settingsRepository.settings.collect { settings ->
                offlineOnlyMode = settings.offlineOnlyMode
                autoResumeVideos = settings.autoResumeVideos
                gaplessPlayback = settings.gaplessPlayback
                hardwareAudioOffloadSetting = settings.hardwareAudioOffload
                lowBatteryGuardSetting = settings.lowBatteryGuard
                audiobookAutoModeSetting = settings.audiobookAutoMode
                dspAudioProcessor.updateConfig(settings.dspConfig)
                platformAudioEffects.applyConfig(settings.dspConfig)
                exoPlayer?.skipSilenceEnabled = settings.dspConfig.skipSilence
                _state.update { current ->
                    current.copy(
                        resumeOnConnectEnabled = settings.resumeOnConnect,
                        subtitleStyle = settings.subtitleStyle,
                        dspConfig = settings.dspConfig,
                        decoderMode = if (current.queue.isEmpty()) settings.defaultDecoderMode else current.decoderMode
                    )
                }
                applyPlaybackParameters()
                applyHardwareOffloadPolicy()
                refreshBatteryAndSpectrumState()
            }
        }
    }

    fun getOrCreateSessionPlayer(): Player {
        val existing = forwardingPlayer
        if (existing != null) return existing
        val player = buildExoPlayer(_state.value.decoderMode)
        exoPlayer = player
        return SwapSafeForwardingPlayer(player).also { forwardingPlayer = it }
    }

    fun getActiveExoPlayer(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        val created = buildExoPlayer(_state.value.decoderMode)
        exoPlayer = created
        if (forwardingPlayer == null) {
            forwardingPlayer = SwapSafeForwardingPlayer(created)
        } else {
            forwardingPlayer?.swapPlayer(created)
        }
        return created
    }

    private fun buildExoPlayer(decoderMode: DecoderMode): ExoPlayer {
        val renderersFactory = ApexRenderersFactory(
            context = context,
            decoderMode = decoderMode,
            audioDelayProcessor = audioDelayProcessor,
            dspAudioProcessor = dspAudioProcessor
        )

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("ApexMedia/1.0 (Android; Offline-First)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)

        val media3AudioAttrs = Media3AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(media3AudioAttrs, false) // Explicit focus managed by AudioFocusAndRoutingPolicy
            .setHandleAudioBecomingNoisy(false) // Managed explicitly via ApexMediaSessionService & policy
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                addListener(playerListener)
                volume = _state.value.focusDuckMultiplier
            }
    }

    suspend fun playQueue(
        items: List<MediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long? = null
    ) = engineMutex.withLock {
        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(items.indices)
        val targetItem = items[safeIndex]

        if (offlineOnlyMode && FormatUtils.isNetworkStreamUri(targetItem.uri)) {
            _state.update {
                it.copy(playbackError = "Offline-only mode is enabled. Disable it in Settings to play network streams.")
            }
            return
        }

        val prefs = repository.getTrackPreferences(targetItem.id)
        val resumeMs = startPositionMs ?: if (autoResumeVideos && targetItem.mediaType == MediaType.VIDEO) {
            prefs.resumePositionMs.takeIf { it > 3000L } ?: targetItem.resumePositionMs
        } else {
            0L
        }

        unshuffledQueue = items
        val settings = settingsRepository.settings.first()
        val desiredDecoder = if (prefs.decoderMode != DecoderMode.AUTO) prefs.decoderMode else settings.defaultDecoderMode

        if (exoPlayer == null || _state.value.decoderMode != desiredDecoder) {
            rebuildPlayerInternal(desiredDecoder)
        }

        val player = getActiveExoPlayer()
        val media3Items = items.map { toMedia3Item(it) }

        requestAudioFocus()

        player.setMediaItems(media3Items, safeIndex, resumeMs)
        player.skipSilenceEnabled = settings.dspConfig.skipSilence
        val effectivePitch = computeEffectivePitch(
            speed = prefs.playbackSpeed,
            pitchCorrection = prefs.pitchCorrection,
            semitones = settings.dspConfig.pitchSemitones
        )
        player.playbackParameters = PlaybackParameters(prefs.playbackSpeed, effectivePitch)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .build()
        player.prepare()
        player.play()

        introAutoSkippedMediaId = null
        upNextDismissedMediaId = null
        upNextTriggerAccumMs = 0L

        _state.update {
            it.copy(
                queue = items,
                currentIndex = safeIndex,
                positionMs = resumeMs,
                durationMs = targetItem.durationMs,
                playbackError = null,
                playbackMode = PlaybackMode.NORMAL,
                decoderMode = desiredDecoder,
                effectiveDecoderIsSoftware = desiredDecoder == DecoderMode.SOFTWARE,
                playbackSpeed = prefs.playbackSpeed,
                pitchCorrection = prefs.pitchCorrection,
                aspectRatioMode = prefs.aspectRatioMode,
                audioDelayByTrackMs = prefs.audioDelayByTrackMs,
                subtitleDelayMs = prefs.subtitleDelayMs,
                secondarySubtitles = null,
                secondarySubtitleTrackId = null,
                activeSecondarySubtitleCues = emptyList(),
                chapters = emptyList(),
                upNextCandidate = null,
                upNextCountdownSec = null,
                abLoop = it.abLoop.clear(),
                isShuffleEnabled = false
            )
        }

        startTicker()
        loadPreferencesAndSidecarsFor(targetItem)
        applyHardwareOffloadPolicy()
        pushWidgetUpdate()
        repository.recordPlaybackProgress(targetItem, resumeMs, targetItem.durationMs, incrementPlayCount = true)
    }

    suspend fun playSingle(item: MediaItem, startPositionMs: Long? = null) {
        playQueue(listOf(item), startIndex = 0, startPositionMs = startPositionMs)
    }

    suspend fun playNetworkStream(url: String, title: String? = null) {
        val streamItem = repository.createNetworkStreamItem(url, title)
        playSingle(streamItem, startPositionMs = 0L)
    }

    fun play() {
        val player = exoPlayer ?: return
        requestAudioFocus()
        player.play()
        _state.update { it.copy(isPlaying = true, wasPlayingBeforeTransientFocusLoss = false) }
        startTicker()
        refreshBatteryAndSpectrumState()
        pushWidgetUpdate()
    }

    fun pause() {
        exoPlayer?.pause()
        stopTicker()
        _state.update { it.copy(isPlaying = false, wasPlayingBeforeTransientFocusLoss = false) }
        refreshBatteryAndSpectrumState()
        pushWidgetUpdate()
        persistCurrentProgress(incrementPlayCount = false)
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val maxDur = _state.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, maxDur)
        player.seekTo(clamped)
        _state.update { current ->
            val cues = current.externalSubtitles?.let {
                SubtitleParserEngine.findActiveCues(it.cues, clamped, current.subtitleDelayMs)
            } ?: emptyList()
            val secCues = current.secondarySubtitles?.let {
                SubtitleParserEngine.findActiveCues(it.cues, clamped, current.secondarySubtitleDelayMs)
            } ?: emptyList()
            current.copy(
                positionMs = clamped,
                activeSubtitleCues = cues,
                activeSecondarySubtitleCues = secCues
            )
        }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun stepFrame(forward: Boolean) {
        val player = exoPlayer ?: return
        player.pause()
        player.setSeekParameters(SeekParameters.EXACT)
        val target = QueueMath.computeFrameStepPosition(
            positionMs = _state.value.positionMs,
            durationMs = _state.value.durationMs,
            frameRate = _state.value.videoFrameRate,
            forward = forward
        )
        player.seekTo(target)
        _state.update { it.copy(isPlaying = false, positionMs = target) }
        player.setSeekParameters(SeekParameters.DEFAULT)
    }

    fun skipNext() {
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (_state.value.repeatMode == RepeatMode.ALL && _state.value.queue.isNotEmpty()) {
            player.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val player = exoPlayer ?: return
        if (_state.value.positionMs > 4000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else if (_state.value.repeatMode == RepeatMode.ALL && _state.value.queue.isNotEmpty()) {
            player.seekTo(_state.value.queue.lastIndex, 0L)
        }
    }

    fun playQueueIndex(index: Int) {
        val player = exoPlayer ?: return
        if (index in _state.value.queue.indices) {
            player.seekTo(index, 0L)
            play()
        }
    }

    fun playNext(item: MediaItem) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            scope.launch { playSingle(item) }
            return
        }
        val (updatedQueue, updatedIdx) = QueueMath.insertPlayNext(current.queue, current.currentIndex, item)
        val insertAt = (current.currentIndex + 1).coerceIn(0, current.queue.size)
        exoPlayer?.addMediaItem(insertAt, toMedia3Item(item))
        _state.update { it.copy(queue = updatedQueue, currentIndex = updatedIdx) }
    }

    fun addToQueue(item: MediaItem) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            scope.launch { playSingle(item) }
            return
        }
        exoPlayer?.addMediaItem(toMedia3Item(item))
        _state.update { it.copy(queue = it.queue + item) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        val (updatedQueue, updatedIdx) = QueueMath.moveItem(current.queue, current.currentIndex, fromIndex, toIndex)
        if (updatedQueue === current.queue) return
        exoPlayer?.moveMediaItem(fromIndex, toIndex)
        _state.update { it.copy(queue = updatedQueue, currentIndex = updatedIdx) }
    }

    fun removeQueueItem(index: Int) {
        val current = _state.value
        val (updatedQueue, updatedIdx) = QueueMath.removeItem(current.queue, current.currentIndex, index)
        exoPlayer?.removeMediaItem(index)
        _state.update { it.copy(queue = updatedQueue, currentIndex = updatedIdx) }
    }

    fun toggleShuffle() {
        val current = _state.value
        val player = exoPlayer
        if (!current.isShuffleEnabled) {
            unshuffledQueue = current.queue
            val (shuffled, newIdx) = QueueMath.shuffleKeepingCurrentFirst(current.queue, current.currentIndex)
            if (player != null && shuffled.isNotEmpty()) {
                val pos = player.currentPosition
                val wasPlaying = player.isPlaying
                player.setMediaItems(shuffled.map { toMedia3Item(it) }, newIdx, pos)
                player.prepare()
                if (wasPlaying) player.play()
            }
            _state.update { it.copy(queue = shuffled, currentIndex = newIdx, isShuffleEnabled = true) }
        } else {
            val activeId = current.currentItem?.id
            val restored = unshuffledQueue.ifEmpty { current.queue }
            val restoredIdx = restored.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            if (player != null && restored.isNotEmpty()) {
                val pos = player.currentPosition
                val wasPlaying = player.isPlaying
                player.setMediaItems(restored.map { toMedia3Item(it) }, restoredIdx, pos)
                player.prepare()
                if (wasPlaying) player.play()
            }
            _state.update { it.copy(queue = restored, currentIndex = restoredIdx, isShuffleEnabled = false) }
        }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(mode: RepeatMode) {
        exoPlayer?.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }
        _state.update { it.copy(repeatMode = mode) }
    }

    fun setPlaybackSpeed(speed: Float, pitchCorrection: Boolean = _state.value.pitchCorrection) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _state.update { it.copy(playbackSpeed = clamped, pitchCorrection = pitchCorrection) }
        applyPlaybackParameters()
        applyHardwareOffloadPolicy()
        persistCurrentTrackPreference { it.copy(playbackSpeed = clamped, pitchCorrection = pitchCorrection) }
    }

    fun setPitchCorrection(enabled: Boolean) {
        setPlaybackSpeed(_state.value.playbackSpeed, enabled)
    }

    /**
     * Hold-anywhere temporary speed boost (MX / MPV / YouTube gesture).
     * Supports custom user-configured speed (1.5x..3.0x) and snaps cleanly back on release.
     */
    fun setHoldSpeedBoost(active: Boolean, customSpeed: Float = 2.0f) {
        if (active) {
            if (_state.value.isHoldSpeedBoostActive) return
            val original = _state.value.playbackSpeed
            speedBeforeHoldBoost = original
            val boosted = maxOf(customSpeed.coerceIn(1.25f, 4.0f), (original * 1.5f)).coerceAtMost(4.0f)
            _state.update { it.copy(playbackSpeed = boosted, isHoldSpeedBoostActive = true) }
            applyPlaybackParameters()
        } else {
            if (!_state.value.isHoldSpeedBoostActive) return
            val restored = (speedBeforeHoldBoost ?: 1.0f).coerceIn(0.25f, 4.0f)
            speedBeforeHoldBoost = null
            _state.update { it.copy(playbackSpeed = restored, isHoldSpeedBoostActive = false) }
            applyPlaybackParameters()
        }
    }

    fun skipIntro(seconds: Int = _state.value.activeSeriesSkipRule?.introSkipSec ?: 85) {
        seekBy(seconds.coerceIn(5, 300) * 1000L)
    }

    fun saveSeriesSkipRuleForCurrent(introSkipSec: Int, outroSkipSec: Int, autoSkipEnabled: Boolean) {
        val item = _state.value.currentItem ?: return
        val key = SeriesGrouper.folderRuleKeyFor(item)
        val rule = SeriesSkipRule(
            folderKey = key,
            introSkipSec = introSkipSec.coerceIn(5, 300),
            outroSkipSec = outroSkipSec.coerceIn(0, 300),
            autoSkipEnabled = autoSkipEnabled
        )
        _state.update { it.copy(activeSeriesSkipRule = rule) }
        scope.launch { repository.saveSeriesSkipRule(rule) }
    }

    fun playUpNextNow() {
        val candidate = _state.value.upNextCandidate ?: return
        val nextInQueue = _state.value.queue.indexOfFirst { it.id == candidate.id }
        if (nextInQueue >= 0) {
            playQueueIndex(nextInQueue)
        } else {
            scope.launch { playSingle(candidate) }
        }
    }

    fun dismissUpNext() {
        upNextDismissedMediaId = _state.value.currentItem?.id
        _state.update { it.copy(upNextCountdownSec = null) }
    }

    // Embedded MP4/MKV Chapter Navigation
    fun jumpToChapter(chapter: MediaChapter) {
        seekTo(chapter.startMs)
    }

    fun skipNextChapter() {
        val chapters = _state.value.chapters
        if (chapters.isEmpty()) return
        val pos = _state.value.positionMs
        val next = chapters.firstOrNull { it.startMs > pos + 500L } ?: return
        seekTo(next.startMs)
    }

    fun skipPreviousChapter() {
        val chapters = _state.value.chapters
        if (chapters.isEmpty()) return
        val pos = _state.value.positionMs
        val prev = chapters.lastOrNull { it.startMs < pos - 2_000L } ?: chapters.first()
        seekTo(prev.startMs)
    }

    // Audiobook / Podcast Mode
    fun setAudiobookMode(enabled: Boolean) {
        _state.update { it.copy(isAudiobookMode = enabled) }
    }

    fun toggleAudiobookMode() {
        setAudiobookMode(!_state.value.isAudiobookMode)
    }

    // Battery & Visualizer Power-Saving Guards
    fun setLowBatteryMode(lowBattery: Boolean) {
        val effective = lowBattery && lowBatteryGuardSetting
        if (_state.value.isLowBatteryMode != effective) {
            _state.update { it.copy(isLowBatteryMode = effective) }
            refreshBatteryAndSpectrumState()
        }
    }

    fun setVisualizerVisible(visible: Boolean) {
        visualizerVisible = visible
        refreshBatteryAndSpectrumState()
    }

    // Lossless A-B Loop Clip / Audio Export
    suspend fun exportActiveAbClip(audioOnly: Boolean = false): ClipExportResult {
        val snap = _state.value
        val item = snap.currentItem
            ?: return ClipExportResult(false, errorMessage = "No active media to export.")
        val startMs = snap.abLoop.pointAMs ?: 0L
        val endMs = snap.abLoop.pointBMs
            ?: return ClipExportResult(false, errorMessage = "Set both A and B loop points before exporting.")
        return clipExporter.exportAbClip(item, startMs, endMs, audioOnly = audioOnly)
    }

    fun setVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(100, 200)
        dspAudioProcessor.setVolumeBoostPercent(clamped)
        _state.update { it.copy(volumeBoostPercent = clamped) }
        applyHardwareOffloadPolicy()
    }

    fun updateVideoTransform(transform: com.apexmedia.player.core.model.VideoTransformState) {
        _state.update { it.copy(videoTransform = transform) }
    }

    fun selectVideoPicturePreset(preset: com.apexmedia.player.core.model.VideoPicturePreset) {
        _state.update { it.copy(videoTransform = it.videoTransform.withPreset(preset)) }
    }

    fun toggleVideoMirror() {
        _state.update { it.copy(videoTransform = it.videoTransform.copy(mirrorHorizontal = !it.videoTransform.mirrorHorizontal)) }
    }

    fun toggleVideoFlip() {
        _state.update { it.copy(videoTransform = it.videoTransform.copy(flipVertical = !it.videoTransform.flipVertical)) }
    }

    fun rotateVideo90() {
        _state.update { it.copy(videoTransform = it.videoTransform.rotate90()) }
    }

    fun resetVideoTransform() {
        _state.update { it.copy(videoTransform = com.apexmedia.player.core.model.VideoTransformState()) }
    }

    fun addBookmarkAtCurrentPosition(label: String = "") {
        val item = _state.value.currentItem ?: return
        val pos = _state.value.positionMs
        scope.launch {
            repository.addBookmark(item.id, pos, label)
            val refreshed = repository.getBookmarksForMedia(item.id)
            _state.update { it.copy(bookmarks = refreshed) }
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        val item = _state.value.currentItem ?: return
        scope.launch {
            repository.deleteBookmark(bookmarkId)
            val refreshed = repository.getBookmarksForMedia(item.id)
            _state.update { it.copy(bookmarks = refreshed) }
        }
    }

    fun jumpToBookmark(bookmark: com.apexmedia.player.core.model.MediaBookmark) {
        seekTo(bookmark.positionMs)
    }

    suspend fun captureCurrentFrameScreenshot(): String? {
        val item = _state.value.currentItem ?: return null
        return metadataExtractor.captureFrameScreenshot(item, _state.value.positionMs)
    }

    suspend fun setDecoderMode(mode: DecoderMode) = engineMutex.withLock {
        val current = _state.value
        val wasPlaying = current.isPlaying
        val savedPos = exoPlayer?.currentPosition ?: current.positionMs
        val savedIdx = current.currentIndex
        val savedQueue = current.queue
        val savedSpeed = current.playbackSpeed
        val savedPitch = current.pitchCorrection
        val disableVideo = current.playbackMode == PlaybackMode.BACKGROUND_AUDIO

        rebuildPlayerInternal(mode)

        val newPlayer = getActiveExoPlayer()
        if (savedQueue.isNotEmpty() && savedIdx in savedQueue.indices) {
            newPlayer.setMediaItems(savedQueue.map { toMedia3Item(it) }, savedIdx, savedPos)
            newPlayer.playbackParameters = PlaybackParameters(savedSpeed, if (savedPitch) 1.0f else savedSpeed)
            newPlayer.trackSelectionParameters = newPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disableVideo)
                .build()
            newPlayer.prepare()
            if (wasPlaying) newPlayer.play()
        }

        _state.update {
            it.copy(
                decoderMode = mode,
                effectiveDecoderIsSoftware = mode == DecoderMode.SOFTWARE,
                playbackError = null
            )
        }
        persistCurrentTrackPreference { it.copy(decoderMode = mode) }
    }

    private fun rebuildPlayerInternal(mode: DecoderMode) {
        val old = exoPlayer
        old?.removeListener(playerListener)
        val created = buildExoPlayer(mode)
        exoPlayer = created
        if (forwardingPlayer == null) {
            forwardingPlayer = SwapSafeForwardingPlayer(created)
        } else {
            forwardingPlayer?.swapPlayer(created)
        }
        old?.release()
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        val updated = AudioFocusAndRoutingPolicy.onModeTransition(_state.value, mode)
        _state.value = updated
        val disableVideo = mode == PlaybackMode.BACKGROUND_AUDIO
        exoPlayer?.let { player ->
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disableVideo)
                .build()
        }
    }

    fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update {
            it.copy(
                aspectRatioMode = mode,
                zoomScale = if (mode == AspectRatioMode.ZOOM) it.zoomScale.coerceAtLeast(1.25f) else 1.0f,
                panX = 0f,
                panY = 0f
            )
        }
        persistCurrentTrackPreference { it.copy(aspectRatioMode = mode) }
    }

    fun setZoomAndPan(zoomScale: Float, panX: Float, panY: Float, viewportW: Float, viewportH: Float) {
        val (z, x, y) = QueueMath.clampZoomAndPan(zoomScale, panX, panY, viewportW, viewportH)
        _state.update {
            it.copy(
                zoomScale = z,
                panX = x,
                panY = y,
                aspectRatioMode = if (z > 1.02f) AspectRatioMode.ZOOM else it.aspectRatioMode
            )
        }
    }

    fun setOrientationMode(mode: OrientationMode) {
        _state.update { it.copy(orientationMode = mode) }
    }

    fun setScreenLocked(locked: Boolean) {
        _state.update { it.copy(isScreenLocked = locked) }
    }

    // AB Loop controls
    fun setAbLoopPointA(positionMs: Long = _state.value.positionMs) {
        _state.update { current ->
            val updated = current.abLoop.setPointA(positionMs)
            current.copy(
                abLoop = updated,
                playbackMode = if (updated.isActive) PlaybackMode.AB_LOOP else current.playbackMode
            )
        }
    }

    fun setAbLoopPointB(positionMs: Long = _state.value.positionMs) {
        _state.update { current ->
            val updated = current.abLoop.setPointB(positionMs)
            current.copy(
                abLoop = updated,
                playbackMode = if (updated.isActive) PlaybackMode.AB_LOOP else current.playbackMode
            )
        }
    }

    fun clearAbLoop() {
        _state.update { current ->
            current.copy(
                abLoop = current.abLoop.clear(),
                playbackMode = if (current.playbackMode == PlaybackMode.AB_LOOP) PlaybackMode.NORMAL else current.playbackMode
            )
        }
    }

    // Multi-audio track selection & per-track audio sync offset
    fun selectAudioTrack(trackId: String) {
        val player = exoPlayer ?: return
        val target = _state.value.audioTracks.firstOrNull { it.id == trackId } ?: return
        val groups = player.currentTracks.groups
        if (target.groupIndex in groups.indices) {
            val group = groups[target.groupIndex]
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(target.trackIndex)))
                .build()
        }
        val trackDelay = _state.value.audioDelayByTrackMs[trackId] ?: 0L
        audioDelayProcessor.setDelayMs(trackDelay)
        _state.update { current ->
            current.copy(
                selectedAudioTrackId = trackId,
                audioTracks = current.audioTracks.map { it.copy(isSelected = it.id == trackId) }
            )
        }
        persistCurrentTrackPreference { it.copy(audioTrackId = trackId) }
    }

    fun setAudioDelayMs(delayMs: Long, trackId: String? = _state.value.selectedAudioTrackId) {
        val clamped = delayMs.coerceIn(AudioDelayProcessor.MIN_DELAY_MS, AudioDelayProcessor.MAX_DELAY_MS)
        val key = trackId ?: "default"
        audioDelayProcessor.setDelayMs(clamped)
        _state.update { current ->
            val updatedMap = current.audioDelayByTrackMs + (key to clamped)
            current.copy(
                audioDelayByTrackMs = updatedMap,
                audioTracks = current.audioTracks.map { tr ->
                    if (tr.id == key) tr.copy(delayMs = clamped) else tr
                }
            )
        }
        persistCurrentTrackPreference { prefs ->
            prefs.copy(audioDelayByTrackMs = prefs.audioDelayByTrackMs + (key to clamped))
        }
    }

    // Subtitles: Embedded + External (.srt / .ass / .vtt) + Encoding + Delay + Styling
    fun selectSubtitleTrack(trackId: String?) {
        val player = exoPlayer
        if (trackId == null) {
            player?.let { p ->
                p.trackSelectionParameters = p.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
            _state.update { current ->
                current.copy(
                    selectedSubtitleTrackId = null,
                    externalSubtitles = null,
                    activeSubtitleCues = emptyList(),
                    subtitleTracks = current.subtitleTracks.map { it.copy(isSelected = false) }
                )
            }
            persistCurrentTrackPreference { it.copy(subtitleTrackId = null, externalSubtitleUri = null) }
            return
        }

        val target = _state.value.subtitleTracks.firstOrNull { it.id == trackId } ?: return
        if (target.isExternal && target.externalUri != null) {
            player?.let { p ->
                p.trackSelectionParameters = p.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
            scope.launch {
                loadExternalSubtitle(Uri.parse(target.externalUri), target.label)
            }
        } else if (player != null) {
            val groups = player.currentTracks.groups
            if (target.groupIndex in groups.indices) {
                val group = groups[target.groupIndex]
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(target.trackIndex)))
                    .build()
            }
            _state.update { current ->
                current.copy(
                    selectedSubtitleTrackId = trackId,
                    externalSubtitles = null,
                    activeSubtitleCues = emptyList(),
                    subtitleTracks = current.subtitleTracks.map { it.copy(isSelected = it.id == trackId) }
                )
            }
            persistCurrentTrackPreference { it.copy(subtitleTrackId = trackId, externalSubtitleUri = null) }
        }
    }

    suspend fun loadExternalSubtitle(
        uri: Uri,
        label: String = uri.lastPathSegment ?: "External Subtitle",
        encoding: SubtitleEncoding = _state.value.subtitleStyle.encoding
    ) = withContext(dispatchers.io) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext

        val parsed = SubtitleParserEngine.parse(bytes, filename = label, encoding = encoding)
        val extId = "ext_${uri.toString().hashCode()}"
        val extTrack = SubtitleTrackInfo(
            id = extId,
            groupIndex = -1,
            trackIndex = -1,
            label = label,
            language = parsed.detectedCharset,
            format = parsed.format.name,
            isExternal = true,
            externalUri = uri.toString(),
            isSelected = true
        )

        withContext(dispatchers.main) {
            exoPlayer?.let { p ->
                p.trackSelectionParameters = p.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
            _state.update { current ->
                val tracks = (current.subtitleTracks.filterNot { it.id == extId }.map { it.copy(isSelected = false) }) + extTrack
                val activeCues = SubtitleParserEngine.findActiveCues(parsed.cues, current.positionMs, current.subtitleDelayMs)
                current.copy(
                    subtitleTracks = tracks,
                    selectedSubtitleTrackId = extId,
                    externalSubtitles = parsed,
                    activeSubtitleCues = activeCues
                )
            }
        }
        persistCurrentTrackPreference {
            it.copy(subtitleTrackId = extId, externalSubtitleUri = uri.toString(), subtitleEncoding = encoding)
        }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-60_000L, 60_000L)
        _state.update { current ->
            val cues = current.externalSubtitles?.let {
                SubtitleParserEngine.findActiveCues(it.cues, current.positionMs, clamped)
            } ?: current.activeSubtitleCues
            current.copy(subtitleDelayMs = clamped, activeSubtitleCues = cues)
        }
        persistCurrentTrackPreference { it.copy(subtitleDelayMs = clamped) }
    }

    /**
     * One-Tap Subtitle Auto-Sync: shifts primary subtitle delay so [cueIndex] aligns
     * with the exact current playback timestamp.
     */
    fun autoSyncSubtitleToCue(cueIndex: Int): Long? {
        val parsed = _state.value.externalSubtitles ?: return null
        val computedDelay = SubtitleParserEngine.computeAutoSyncDelayMs(
            cues = parsed.cues,
            currentPlaybackPositionMs = _state.value.positionMs,
            cueIndex = cueIndex
        ) ?: return null
        setSubtitleDelayMs(computedDelay)
        return computedDelay
    }

    /**
     * Dual Subtitles: loads a second external subtitle track (.srt/.ass/.vtt) rendered
     * simultaneously at the top of the video viewport for language learning or bilingual viewing.
     */
    suspend fun loadSecondaryExternalSubtitle(
        uri: Uri,
        label: String = uri.lastPathSegment ?: "Secondary Subtitle",
        encoding: SubtitleEncoding = _state.value.subtitleStyle.encoding
    ) = withContext(dispatchers.io) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext

        val parsed = SubtitleParserEngine.parse(bytes, filename = label, encoding = encoding)
        val secId = "ext2_${uri.toString().hashCode()}"
        withContext(dispatchers.main) {
            _state.update { current ->
                val activeSec = SubtitleParserEngine.findActiveCues(
                    parsed.cues,
                    current.positionMs,
                    current.secondarySubtitleDelayMs
                )
                current.copy(
                    secondarySubtitles = parsed,
                    secondarySubtitleTrackId = secId,
                    activeSecondarySubtitleCues = activeSec
                )
            }
        }
    }

    fun clearSecondarySubtitle() {
        _state.update {
            it.copy(
                secondarySubtitles = null,
                secondarySubtitleTrackId = null,
                secondarySubtitleDelayMs = 0L,
                activeSecondarySubtitleCues = emptyList()
            )
        }
    }

    fun setSecondarySubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-60_000L, 60_000L)
        _state.update { current ->
            val secCues = current.secondarySubtitles?.let {
                SubtitleParserEngine.findActiveCues(it.cues, current.positionMs, clamped)
            } ?: emptyList()
            current.copy(secondarySubtitleDelayMs = clamped, activeSecondarySubtitleCues = secCues)
        }
    }

    fun updateSubtitleStyle(style: SubtitleStyle) {
        val prevEncoding = _state.value.subtitleStyle.encoding
        _state.update { it.copy(subtitleStyle = style) }
        scope.launch {
            settingsRepository.updateSubtitleStyle(style)
            // Reload active external subtitle if encoding changed
            if (prevEncoding != style.encoding) {
                val activeExt = _state.value.subtitleTracks.firstOrNull { it.isSelected && it.isExternal }
                activeExt?.externalUri?.let { uriStr ->
                    loadExternalSubtitle(Uri.parse(uriStr), activeExt.label, style.encoding)
                }
            }
        }
    }

    // DSP / Parametric Equalizer / DRC / Crossfeed / Skip Silence / Pitch Shifter / Sleep Timer
    fun updateDspConfig(config: DspConfig) {
        dspAudioProcessor.updateConfig(config)
        platformAudioEffects.applyConfig(config)
        exoPlayer?.skipSilenceEnabled = config.skipSilence
        _state.update { it.copy(dspConfig = config) }
        applyPlaybackParameters()
        applyReplayGainForCurrentItem()
        applyHardwareOffloadPolicy()
        scope.launch { settingsRepository.updateDspConfig(config) }
    }

    fun selectEqPreset(preset: EqPreset) {
        updateDspConfig(_state.value.dspConfig.withPreset(preset))
    }

    fun updateEqBand(bandIndex: Int, gainDb: Float) {
        updateDspConfig(_state.value.dspConfig.withBandGain(bandIndex, gainDb))
    }

    fun updateEqBandQFactor(bandIndex: Int, qFactor: Float) {
        updateDspConfig(_state.value.dspConfig.withBandQFactor(bandIndex, qFactor))
    }

    fun setDrcNightMode(enabled: Boolean) {
        updateDspConfig(_state.value.dspConfig.copy(drcNightMode = enabled))
    }

    fun setHeadphoneCrossfeed(enabled: Boolean) {
        updateDspConfig(_state.value.dspConfig.copy(headphoneCrossfeed = enabled))
    }

    fun setSkipSilence(enabled: Boolean) {
        updateDspConfig(_state.value.dspConfig.copy(skipSilence = enabled))
    }

    fun setPitchSemitones(semitones: Float) {
        val clamped = semitones.coerceIn(-12f, 12f)
        updateDspConfig(_state.value.dspConfig.copy(pitchSemitones = clamped))
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        updateDspConfig(_state.value.dspConfig.copy(replayGainMode = mode))
    }

    // Per-Device Auto-Switching DSP Profiles
    fun saveCurrentDspForOutputRoute(route: AudioOutputRoute = _state.value.outputRoute) {
        val cfg = _state.value.dspConfig
        _state.update { it.copy(activeDeviceProfileLabel = route.name) }
        scope.launch { repository.saveDeviceDspProfile(route, cfg) }
    }

    fun clearDspProfileForOutputRoute(route: AudioOutputRoute) {
        scope.launch {
            repository.deleteDeviceDspProfile(route)
            if (_state.value.outputRoute == route) {
                _state.update { it.copy(activeDeviceProfileLabel = null) }
            }
        }
    }

    fun startSleepTimer(durationMinutes: Int, stopAtEndOfTrack: Boolean = false) {
        val durationMs = if (stopAtEndOfTrack) 0L else (durationMinutes.coerceIn(1, 360) * 60_000L)
        _state.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    isActive = true,
                    remainingMs = durationMs,
                    stopAtEndOfTrack = stopAtEndOfTrack
                )
            )
        }
    }

    fun cancelSleepTimer() {
        dspAudioProcessor.setCrossfadeGain(1.0f)
        _state.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    // Audio Focus & Bluetooth / Wired Output Events
    fun handleAudioFocusChange(newFocus: AudioFocusState) {
        val before = _state.value
        val after = AudioFocusAndRoutingPolicy.onAudioFocusChanged(before, newFocus)
        _state.value = after
        exoPlayer?.volume = after.focusDuckMultiplier
        if (before.isPlaying && !after.isPlaying) {
            exoPlayer?.pause()
            stopTicker()
        } else if (!before.isPlaying && after.isPlaying) {
            exoPlayer?.play()
            startTicker()
        }
        refreshBatteryAndSpectrumState()
        pushWidgetUpdate()
    }

    fun handleBecomingNoisy() {
        val after = AudioFocusAndRoutingPolicy.onBecomingNoisy(_state.value)
        _state.value = after
        exoPlayer?.pause()
        stopTicker()
        refreshBatteryAndSpectrumState()
        pushWidgetUpdate()
        applyDeviceDspProfileForRoute(AudioOutputRoute.SPEAKER)
    }

    fun handleOutputRouteConnected(route: AudioOutputRoute) {
        val before = _state.value
        val after = AudioFocusAndRoutingPolicy.onOutputRouteConnected(before, route)
        _state.value = after
        if (!before.isPlaying && after.isPlaying) {
            requestAudioFocus()
            exoPlayer?.play()
            startTicker()
        }
        refreshBatteryAndSpectrumState()
        pushWidgetUpdate()
        applyDeviceDspProfileForRoute(route)
    }

    private fun applyDeviceDspProfileForRoute(route: AudioOutputRoute) {
        scope.launch {
            val savedProfile = repository.getDeviceDspProfile(route)
            if (savedProfile != null) {
                dspAudioProcessor.updateConfig(savedProfile.dspConfig)
                platformAudioEffects.applyConfig(savedProfile.dspConfig)
                exoPlayer?.skipSilenceEnabled = savedProfile.dspConfig.skipSilence
                _state.update {
                    it.copy(
                        dspConfig = savedProfile.dspConfig,
                        activeDeviceProfileLabel = route.name
                    )
                }
                applyPlaybackParameters()
                applyReplayGainForCurrentItem()
                applyHardwareOffloadPolicy()
            } else {
                _state.update { it.copy(activeDeviceProfileLabel = null) }
            }
        }
    }

    /**
     * Reloads active track metadata & lyrics after offline tag/cover/lyrics editing.
     */
    fun refreshCurrentItemMetadata(mediaId: String) {
        scope.launch {
            val updated = repository.getMediaById(mediaId) ?: return@launch
            metadataExtractor.invalidateMediaCache(mediaId)
            val refreshedLyrics = if (updated.mediaType == MediaType.AUDIO) {
                metadataExtractor.loadLyricsForMedia(updated)
            } else _state.value.lyrics
            _state.update { current ->
                val newQueue = current.queue.map { if (it.id == mediaId) updated else it }
                current.copy(
                    queue = newQueue,
                    lyrics = if (current.currentItem?.id == mediaId) refreshedLyrics else current.lyrics
                )
            }
            pushWidgetUpdate()
        }
    }

    // Process death / SavedStateHandle restore
    suspend fun restoreFromSavedState(saved: SavedPlaybackState) {
        if (saved.queueIds.isEmpty()) return
        val items = saved.queueIds.mapNotNull { repository.getMediaById(it) }
        if (items.isEmpty()) return
        val safeIdx = saved.currentIndex.coerceIn(items.indices)
        playQueue(items, startIndex = safeIdx, startPositionMs = saved.positionMs)
        setPlaybackSpeed(saved.playbackSpeed, saved.pitchCorrection)
        val restoredMode = runCatching { PlaybackMode.valueOf(saved.playbackMode) }.getOrDefault(PlaybackMode.NORMAL)
        val restoredAspect = runCatching { AspectRatioMode.valueOf(saved.aspectRatioMode) }.getOrDefault(AspectRatioMode.FIT)
        val restoredOrient = runCatching { OrientationMode.valueOf(saved.orientationMode) }.getOrDefault(OrientationMode.AUTO)
        val restoredRepeat = runCatching { RepeatMode.valueOf(saved.repeatMode) }.getOrDefault(RepeatMode.OFF)
        setAspectRatioMode(restoredAspect)
        setOrientationMode(restoredOrient)
        setRepeatMode(restoredRepeat)
        if (saved.abPointAMs != null) setAbLoopPointA(saved.abPointAMs)
        if (saved.abPointBMs != null) setAbLoopPointB(saved.abPointBMs)
        setSubtitleDelayMs(saved.subtitleDelayMs)
        saved.audioDelayByTrackMs.forEach { (id, delay) -> setAudioDelayMs(delay, id) }
        setPlaybackMode(restoredMode)
        if (!saved.wasPlaying) pause()
    }

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        mainHandler.removeCallbacks(tickerRunnable)
        val delayMs = if (_state.value.isLowBatteryMode) 250L else 100L
        mainHandler.postDelayed(tickerRunnable, delayMs)
    }

    private fun stopTicker() {
        tickerRunning = false
        mainHandler.removeCallbacks(tickerRunnable)
    }

    private fun onPlaybackTick(intervalMs: Long) {
        val player = exoPlayer ?: return
        val current = _state.value
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: current.durationMs
        val buf = player.bufferedPosition.coerceAtLeast(0L)

        // AB Loop enforcement
        if (current.isPlaying && current.abLoop.shouldLoopAt(pos)) {
            val loopStart = current.abLoop.pointAMs ?: 0L
            player.seekTo(loopStart)
        }

        // Per-Series Auto-Skip Intro (fires at most once per episode near opening)
        val item = current.currentItem
        val skipRule = current.activeSeriesSkipRule
        if (current.isPlaying &&
            item != null &&
            item.mediaType == MediaType.VIDEO &&
            skipRule != null &&
            skipRule.autoSkipEnabled &&
            skipRule.introSkipSec > 0 &&
            introAutoSkippedMediaId != item.id &&
            pos in 1_000L..8_000L
        ) {
            introAutoSkippedMediaId = item.id
            val target = (pos + skipRule.introSkipSec * 1000L).coerceAtMost((dur - 1000L).coerceAtLeast(pos))
            player.seekTo(target)
        }

        // Up-Next 5-second countdown near end of video (or at configured outro skip mark)
        var countdownSec: Int? = current.upNextCountdownSec
        val candidate = current.upNextCandidate
        if (current.isPlaying &&
            item != null &&
            item.mediaType == MediaType.VIDEO &&
            candidate != null &&
            !current.abLoop.isActive &&
            upNextDismissedMediaId != item.id &&
            dur > 20_000L
        ) {
            val outroWindowMs = ((skipRule?.outroSkipSec ?: 0) * 1000L).coerceAtLeast(5_000L)
            val remainingMs = (dur - pos).coerceAtLeast(0L)
            if (remainingMs in 1L..outroWindowMs) {
                upNextTriggerAccumMs += intervalMs
                val secsLeft = ((5_000L - upNextTriggerAccumMs).coerceAtLeast(0L) / 1000L).toInt()
                countdownSec = secsLeft
                if (upNextTriggerAccumMs >= 5_000L) {
                    upNextTriggerAccumMs = 0L
                    playUpNextNow()
                    return
                }
            } else {
                upNextTriggerAccumMs = 0L
                countdownSec = null
            }
        } else {
            upNextTriggerAccumMs = 0L
            countdownSec = null
        }

        // Primary & Secondary External Subtitle Cues Lookup
        val activeCues = current.externalSubtitles?.let { parsed ->
            SubtitleParserEngine.findActiveCues(parsed.cues, pos, current.subtitleDelayMs)
        } ?: current.activeSubtitleCues

        val activeSecCues = current.secondarySubtitles?.let { parsed ->
            SubtitleParserEngine.findActiveCues(parsed.cues, pos, current.secondarySubtitleDelayMs)
        } ?: current.activeSecondarySubtitleCues

        // Sleep timer countdown
        var updatedTimer = current.sleepTimer
        if (updatedTimer.isActive && !updatedTimer.stopAtEndOfTrack && current.isPlaying) {
            val remaining = (updatedTimer.remainingMs - intervalMs).coerceAtLeast(0L)
            updatedTimer = updatedTimer.copy(remainingMs = remaining)
            if (remaining == 0L) {
                pause()
                updatedTimer = SleepTimerState()
            }
        }

        // Crossfade & Sleep Timer fade envelope
        val nextItem = current.queue.getOrNull(current.currentIndex + 1)
        val isConsecutiveAlbum = gaplessPlayback &&
            item != null &&
            nextItem != null &&
            item.mediaType == MediaType.AUDIO &&
            item.album == nextItem.album &&
            item.album != "Unknown Album"

        val envGain = CrossfadeController.computeEnvelopeGain(
            positionMs = pos,
            durationMs = dur,
            crossfadeSeconds = current.dspConfig.crossfadeSeconds,
            isGaplessConsecutiveAlbumTrack = isConsecutiveAlbum,
            isAbLoopActive = current.abLoop.isActive,
            sleepTimerRemainingMs = if (updatedTimer.isActive && !updatedTimer.stopAtEndOfTrack) {
                updatedTimer.remainingMs
            } else null
        )
        dspAudioProcessor.setCrossfadeGain(envGain)

        _state.update {
            it.copy(
                positionMs = pos,
                durationMs = dur,
                bufferedPositionMs = buf,
                activeSubtitleCues = activeCues,
                activeSecondarySubtitleCues = activeSecCues,
                upNextCountdownSec = countdownSec,
                sleepTimer = updatedTimer
            )
        }

        // Periodic resume-position persistence every 5 seconds
        val now = System.currentTimeMillis()
        if (current.isPlaying && now - lastProgressSaveAtMs >= 5_000L) {
            lastProgressSaveAtMs = now
            persistCurrentProgress(incrementPlayCount = false)
        }
    }

    private fun refreshTracks(tracks: Tracks) {
        val audioList = ArrayList<AudioTrackInfo>()
        val embeddedSubs = ArrayList<SubtitleTrackInfo>()
        var detectedFrameRate = _state.value.videoFrameRate
        var detectedVideoCodec = _state.value.videoCodecName
        var detectedVideoBitrateKbps = _state.value.videoBitrateKbps
        var detectedAudioCodec = _state.value.audioCodecName
        var detectedAudioChannels = _state.value.audioChannelCount
        var detectedAudioSampleRate = _state.value.audioSampleRateHz
        val existingDelays = _state.value.audioDelayByTrackMs

        tracks.groups.forEachIndexed { groupIdx, group ->
            for (trackIdx in 0 until group.length) {
                val format = group.getTrackFormat(trackIdx)
                val selected = group.isTrackSelected(trackIdx)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        if (selected || detectedVideoCodec.isEmpty()) {
                            if (format.frameRate > 0f) detectedFrameRate = format.frameRate
                            val mime = format.sampleMimeType?.substringAfter('/')?.uppercase().orEmpty()
                            detectedVideoCodec = format.codecs?.takeIf { it.isNotBlank() }?.let { "$mime ($it)" } ?: mime
                            if (format.bitrate > 0) detectedVideoBitrateKbps = format.bitrate / 1000
                        }
                    }

                    C.TRACK_TYPE_AUDIO -> {
                        val id = format.id ?: "audio_${groupIdx}_$trackIdx"
                        val lang = format.language?.uppercase() ?: "UND"
                        val label = format.label ?: "$lang (${format.channelCount}ch ${format.sampleMimeType?.substringAfter('/') ?: ""})"
                        if (selected || detectedAudioCodec.isEmpty()) {
                            detectedAudioCodec = format.sampleMimeType?.substringAfter('/')?.uppercase() ?: "AUDIO"
                            if (format.channelCount > 0) detectedAudioChannels = format.channelCount
                            if (format.sampleRate > 0) detectedAudioSampleRate = format.sampleRate
                        }
                        audioList.add(
                            AudioTrackInfo(
                                id = id,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label.trim(),
                                language = lang,
                                codec = format.sampleMimeType ?: "audio",
                                channelCount = format.channelCount.coerceAtLeast(1),
                                sampleRate = format.sampleRate.coerceAtLeast(0),
                                isSelected = selected,
                                delayMs = existingDelays[id] ?: 0L
                            )
                        )
                    }

                    C.TRACK_TYPE_TEXT -> {
                        val id = format.id ?: "sub_${groupIdx}_$trackIdx"
                        val lang = format.language?.uppercase() ?: "UND"
                        val label = format.label ?: "Embedded $lang #${embeddedSubs.size + 1}"
                        embeddedSubs.add(
                            SubtitleTrackInfo(
                                id = id,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label,
                                language = lang,
                                format = format.sampleMimeType?.substringAfter('/') ?: "text",
                                isExternal = false,
                                isSelected = selected && _state.value.externalSubtitles == null
                            )
                        )
                    }
                }
            }
        }

        val existingExternal = _state.value.subtitleTracks.filter { it.isExternal }
        val selectedAudio = audioList.firstOrNull { it.isSelected }?.id ?: audioList.firstOrNull()?.id
        val selectedAudioDelay = selectedAudio?.let { existingDelays[it] } ?: 0L
        audioDelayProcessor.setDelayMs(selectedAudioDelay)

        _state.update { current ->
            current.copy(
                audioTracks = audioList,
                selectedAudioTrackId = selectedAudio,
                subtitleTracks = embeddedSubs + existingExternal,
                videoFrameRate = detectedFrameRate,
                videoCodecName = detectedVideoCodec,
                videoBitrateKbps = detectedVideoBitrateKbps,
                audioCodecName = detectedAudioCodec,
                audioChannelCount = detectedAudioChannels,
                audioSampleRateHz = detectedAudioSampleRate
            )
        }
    }

    private suspend fun loadPreferencesAndSidecarsFor(item: MediaItem) {
        val prefs = repository.getTrackPreferences(item.id)
        val bookmarks = repository.getBookmarksForMedia(item.id)
        val adjacentSubs = repository.findAdjacentSubtitles(item)
        val externalTracks = adjacentSubs.map { (name, uri) ->
            SubtitleTrackInfo(
                id = "ext_${uri.toString().hashCode()}",
                groupIndex = -1,
                trackIndex = -1,
                label = name,
                language = "EXT",
                format = name.substringAfterLast('.', "SRT").uppercase(),
                isExternal = true,
                externalUri = uri.toString(),
                isSelected = false
            )
        }
        val lyricsDoc = if (item.mediaType == MediaType.AUDIO) {
            metadataExtractor.loadLyricsForMedia(item)
        } else null

        val chapters = withContext(dispatchers.io) {
            ChapterParserEngine.parseFromUri(context, item.uri, item.durationMs)
        }
        val skipRule = if (item.mediaType == MediaType.VIDEO) {
            repository.getSeriesSkipRule(SeriesGrouper.folderRuleKeyFor(item))
        } else null

        val upNext = if (item.mediaType == MediaType.VIDEO) {
            val curState = _state.value
            curState.queue.getOrNull(curState.currentIndex + 1)
                ?: runCatching {
                    val allVideos = repository.observeVideos(includeHidden = false).first()
                    SeriesGrouper.findNextEpisode(item, allVideos)
                }.getOrNull()
        } else null

        val autoAudiobook = audiobookAutoModeSetting && QueueMath.isAudiobookCandidate(item)

        _state.update { current ->
            val embeddedOnly = current.subtitleTracks.filterNot { it.isExternal }
            current.copy(
                subtitleTracks = embeddedOnly + externalTracks,
                lyrics = lyricsDoc,
                bookmarks = bookmarks,
                chapters = chapters,
                activeSeriesSkipRule = skipRule,
                upNextCandidate = upNext,
                isAudiobookMode = autoAudiobook,
                subtitleDelayMs = prefs.subtitleDelayMs,
                audioDelayByTrackMs = prefs.audioDelayByTrackMs
            )
        }

        val savedExtUri = prefs.externalSubtitleUri
        if (savedExtUri != null) {
            loadExternalSubtitle(Uri.parse(savedExtUri), encoding = prefs.subtitleEncoding)
        } else if (externalTracks.isNotEmpty() && item.mediaType == MediaType.VIDEO) {
            externalTracks.first().externalUri?.let { firstUri ->
                loadExternalSubtitle(Uri.parse(firstUri), label = externalTracks.first().label)
            }
        }
        applyReplayGainForCurrentItem()
        applyHardwareOffloadPolicy()
        refreshBatteryAndSpectrumState()
    }

    private fun computeEffectivePitch(
        speed: Float,
        pitchCorrection: Boolean,
        semitones: Float
    ): Float {
        val basePitch = if (pitchCorrection) 1.0f else speed
        val semiMult = QueueMath.semitonesToPitchMultiplier(semitones)
        return (basePitch * semiMult).coerceIn(0.25f, 4.0f)
    }

    private fun applyPlaybackParameters() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { applyPlaybackParameters() }
            return
        }
        val snap = _state.value
        val effectivePitch = computeEffectivePitch(
            speed = snap.playbackSpeed,
            pitchCorrection = snap.pitchCorrection,
            semitones = snap.dspConfig.pitchSemitones
        )
        exoPlayer?.playbackParameters = PlaybackParameters(snap.playbackSpeed, effectivePitch)
    }

    private fun applyHardwareOffloadPolicy() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { applyHardwareOffloadPolicy() }
            return
        }
        val player = exoPlayer ?: return
        val snap = _state.value
        val isAudioSession = snap.currentItem?.mediaType == MediaType.AUDIO ||
            snap.playbackMode == PlaybackMode.BACKGROUND_AUDIO
        val shouldOffload = hardwareAudioOffloadSetting &&
            isAudioSession &&
            dspAudioProcessor.isDspBypassed() &&
            snap.playbackSpeed == 1.0f

        val offloadPrefs = if (shouldOffload) {
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                .setIsGaplessSupportRequired(gaplessPlayback)
                .setIsSpeedChangeSupportRequired(false)
                .build()
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                .build()
        }
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(offloadPrefs)
            .build()
        if (snap.isHardwareOffloadActive != shouldOffload) {
            _state.update { it.copy(isHardwareOffloadActive = shouldOffload) }
        }
    }

    private fun refreshBatteryAndSpectrumState() {
        val snap = _state.value
        val isAudioActive = snap.currentItem?.mediaType == MediaType.AUDIO
        val enableFft = snap.isPlaying &&
            isAudioActive &&
            visualizerVisible &&
            !snap.isLowBatteryMode &&
            !snap.isHardwareOffloadActive
        dspAudioProcessor.setSpectrumEnabled(enableFft)
    }

    private fun pushWidgetUpdate() {
        val snap = _state.value
        val item = snap.currentItem
        val title = item?.title ?: "ApexMedia"
        val subtitle = item?.artist?.takeIf { it != "Unknown Artist" }
            ?: item?.folderName?.ifBlank { null }
            ?: "Tap to open library"
        ApexMediaWidgetProvider.pushState(context, title, subtitle, snap.isPlaying)
    }

    private fun applyReplayGainForCurrentItem() {
        val current = _state.value
        val item = current.currentItem
        val rgInfo = item?.let {
            ReplayGainInfo(
                trackGainDb = it.replayGainTrackDb,
                albumGainDb = it.replayGainAlbumDb,
                trackPeak = it.replayGainPeak,
                albumPeak = it.replayGainPeak
            )
        }
        val linear = ReplayGainEngine.computeLinearGain(
            mode = current.dspConfig.replayGainMode,
            info = rgInfo,
            preampDb = 0f
        )
        dspAudioProcessor.setReplayGainLinear(linear)
    }

    private fun persistCurrentProgress(incrementPlayCount: Boolean) {
        val snap = _state.value
        val item = snap.currentItem ?: return
        scope.launch {
            repository.recordPlaybackProgress(
                item = item,
                positionMs = snap.positionMs,
                durationMs = snap.durationMs,
                incrementPlayCount = incrementPlayCount
            )
        }
    }

    private fun persistCurrentTrackPreference(transform: (TrackPreferences) -> TrackPreferences) {
        val item = _state.value.currentItem ?: return
        scope.launch {
            val current = repository.getTrackPreferences(item.id)
            repository.saveTrackPreferences(transform(current))
        }
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
            .setAcceptsDelayedFocusGain(true)
            .build()
        focusRequest = req
        runCatching { manager.requestAudioFocus(req) }
    }

    private fun toMedia3Item(item: MediaItem): Media3MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setAlbumTitle(item.album)
            .setGenre(item.genre)
            .setTrackNumber(item.trackNumber.takeIf { it > 0 })
            .setRecordingYear(item.year.takeIf { it > 0 })
            .setArtworkUri(item.artworkUri?.let { runCatching { Uri.parse(it) }.getOrNull() })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()

        return Media3MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(Uri.parse(item.uri))
            .setMimeType(item.mimeType.takeIf { it.isNotBlank() })
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        stopTicker()
        dspAudioProcessor.setSpectrumEnabled(false)
        focusRequest?.let { req -> runCatching { audioManager?.abandonAudioFocusRequest(req) } }
        platformAudioEffects.release()
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
    }
}
