package com.apexmedia.player.engine.playback

import com.apexmedia.player.core.model.AbLoopState
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.AudioFocusState
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.AudioTrackInfo
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.RepeatMode
import com.apexmedia.player.core.model.SleepTimerState
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.SubtitleTrackInfo
import com.apexmedia.player.engine.lyrics.LyricsDocument
import com.apexmedia.player.engine.subtitle.ParsedSubtitles
import com.apexmedia.player.engine.subtitle.SubtitleCue
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Single immutable snapshot of all active video/audio playback state.
 * Drives Compose UI, MediaSession metadata, PiP actions, and combinatorial tests deterministically.
 */
data class PlaybackSnapshot(
    val queue: List<MediaItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackError: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackMode: PlaybackMode = PlaybackMode.NORMAL,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val effectiveDecoderIsSoftware: Boolean = false,
    val decoderFallbackCount: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val zoomScale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val orientationMode: OrientationMode = OrientationMode.AUTO,
    val isScreenLocked: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffleEnabled: Boolean = false,
    val abLoop: AbLoopState = AbLoopState(),
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val selectedAudioTrackId: String? = null,
    val audioDelayByTrackMs: Map<String, Long> = emptyMap(),
    val subtitleTracks: List<SubtitleTrackInfo> = emptyList(),
    val selectedSubtitleTrackId: String? = null,
    val externalSubtitles: ParsedSubtitles? = null,
    val activeSubtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleDelayMs: Long = 0L,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val lyrics: LyricsDocument? = null,
    val dspConfig: DspConfig = DspConfig(),
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val audioFocusState: AudioFocusState = AudioFocusState.GAIN,
    val wasPlayingBeforeTransientFocusLoss: Boolean = false,
    val outputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val resumeOnConnectEnabled: Boolean = false,
    val focusDuckMultiplier: Float = 1.0f,
    val volumeBoostPercent: Int = 100,
    val isHoldSpeedBoostActive: Boolean = false,
    val videoTransform: com.apexmedia.player.core.model.VideoTransformState = com.apexmedia.player.core.model.VideoTransformState(),
    val bookmarks: List<com.apexmedia.player.core.model.MediaBookmark> = emptyList(),
    // v2.0.0 Pro playback features
    val secondarySubtitles: ParsedSubtitles? = null,
    val secondarySubtitleTrackId: String? = null,
    val secondarySubtitleDelayMs: Long = 0L,
    val activeSecondarySubtitleCues: List<SubtitleCue> = emptyList(),
    val chapters: List<com.apexmedia.player.core.model.MediaChapter> = emptyList(),
    val activeSeriesSkipRule: com.apexmedia.player.core.model.SeriesSkipRule? = null,
    val upNextCandidate: MediaItem? = null,
    val upNextCountdownSec: Int? = null,
    val isAudiobookMode: Boolean = false,
    val isHardwareOffloadActive: Boolean = false,
    val isLowBatteryMode: Boolean = false,
    val activeDeviceProfileLabel: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoFrameRate: Float = 0f,
    val videoCodecName: String = "",
    val videoBitrateKbps: Int = 0,
    val audioCodecName: String = "",
    val audioChannelCount: Int = 2,
    val audioSampleRateHz: Int = 48_000
) {
    val currentItem: MediaItem?
        get() = queue.getOrNull(currentIndex)

    val currentAudioDelayMs: Long
        get() = selectedAudioTrackId?.let { audioDelayByTrackMs[it] } ?: 0L

    val currentChapter: com.apexmedia.player.core.model.MediaChapter?
        get() = chapters.lastOrNull { positionMs >= it.startMs }

    val hasNext: Boolean
        get() = queue.isNotEmpty() && (currentIndex + 1 < queue.size || repeatMode == RepeatMode.ALL)

    val hasPrevious: Boolean
        get() = queue.isNotEmpty() && (currentIndex > 0 || repeatMode == RepeatMode.ALL)

    fun toSavedState(): SavedPlaybackState = SavedPlaybackState(
        queueIds = queue.map { it.id },
        currentUri = currentItem?.uri,
        currentIndex = currentIndex,
        positionMs = positionMs,
        wasPlaying = isPlaying,
        playbackMode = playbackMode.name,
        decoderMode = decoderMode.name,
        playbackSpeed = playbackSpeed,
        pitchCorrection = pitchCorrection,
        aspectRatioMode = aspectRatioMode.name,
        zoomScale = zoomScale,
        panX = panX,
        panY = panY,
        orientationMode = orientationMode.name,
        abPointAMs = abLoop.pointAMs,
        abPointBMs = abLoop.pointBMs,
        selectedAudioTrackId = selectedAudioTrackId,
        audioDelayByTrackMs = audioDelayByTrackMs,
        selectedSubtitleTrackId = selectedSubtitleTrackId,
        subtitleDelayMs = subtitleDelayMs,
        repeatMode = repeatMode.name,
        isShuffleEnabled = isShuffleEnabled
    )
}

@Serializable
data class SavedPlaybackState(
    val queueIds: List<String> = emptyList(),
    val currentUri: String? = null,
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val wasPlaying: Boolean = false,
    val playbackMode: String = PlaybackMode.NORMAL.name,
    val decoderMode: String = DecoderMode.AUTO.name,
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val aspectRatioMode: String = AspectRatioMode.FIT.name,
    val zoomScale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val orientationMode: String = OrientationMode.AUTO.name,
    val abPointAMs: Long? = null,
    val abPointBMs: Long? = null,
    val selectedAudioTrackId: String? = null,
    val audioDelayByTrackMs: Map<String, Long> = emptyMap(),
    val selectedSubtitleTrackId: String? = null,
    val subtitleDelayMs: Long = 0L,
    val repeatMode: String = RepeatMode.OFF.name,
    val isShuffleEnabled: Boolean = false
)

/**
 * Pure deterministic queue & video math operations used by PlaybackController and verified by unit tests.
 */
object QueueMath {

    fun insertPlayNext(
        queue: List<MediaItem>,
        currentIndex: Int,
        item: MediaItem
    ): Pair<List<MediaItem>, Int> {
        if (queue.isEmpty()) return listOf(item) to 0
        val mutable = queue.toMutableList()
        val insertAt = (currentIndex + 1).coerceIn(0, mutable.size)
        mutable.add(insertAt, item)
        return mutable to currentIndex.coerceIn(0, mutable.lastIndex)
    }

    fun moveItem(
        queue: List<MediaItem>,
        currentIndex: Int,
        fromIndex: Int,
        toIndex: Int
    ): Pair<List<MediaItem>, Int> {
        if (queue.isEmpty()) return queue to -1
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
            return queue to currentIndex
        }
        val mutable = queue.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val newCurrent = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return mutable to newCurrent
    }

    fun removeItem(
        queue: List<MediaItem>,
        currentIndex: Int,
        removeIndex: Int
    ): Pair<List<MediaItem>, Int> {
        if (removeIndex !in queue.indices) return queue to currentIndex
        val mutable = queue.toMutableList()
        mutable.removeAt(removeIndex)
        if (mutable.isEmpty()) return emptyList<MediaItem>() to -1
        val newCurrent = when {
            removeIndex < currentIndex -> currentIndex - 1
            removeIndex == currentIndex -> currentIndex.coerceAtMost(mutable.lastIndex)
            else -> currentIndex
        }
        return mutable to newCurrent
    }

    fun shuffleKeepingCurrentFirst(
        queue: List<MediaItem>,
        currentIndex: Int,
        random: Random = Random.Default
    ): Pair<List<MediaItem>, Int> {
        if (queue.size <= 1) return queue to currentIndex.coerceAtLeast(0).takeIf { queue.isNotEmpty() }.let { it ?: -1 }
        val activeIndex = currentIndex.coerceIn(queue.indices)
        val current = queue[activeIndex]
        val rest = queue.filterIndexed { idx, _ -> idx != activeIndex }.shuffled(random)
        return (listOf(current) + rest) to 0
    }

    fun computeFrameStepPosition(
        positionMs: Long,
        durationMs: Long,
        frameRate: Float,
        forward: Boolean
    ): Long {
        val fps = if (frameRate in 10f..240f) frameRate else 30f
        val frameDurationMs = (1000.0 / fps).roundToLong().coerceAtLeast(1L)
        val target = if (forward) positionMs + frameDurationMs else positionMs - frameDurationMs
        val maxPos = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        return target.coerceIn(0L, maxPos)
    }

    fun clampZoomAndPan(
        zoomScale: Float,
        panX: Float,
        panY: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Triple<Float, Float, Float> {
        val clampedZoom = zoomScale.coerceIn(0.5f, 4.0f)
        if (clampedZoom <= 1.0f || viewportWidth <= 0f || viewportHeight <= 0f) {
            return Triple(clampedZoom, 0f, 0f)
        }
        val maxPanX = (viewportWidth * (clampedZoom - 1f)) / 2f
        val maxPanY = (viewportHeight * (clampedZoom - 1f)) / 2f
        return Triple(
            clampedZoom,
            panX.coerceIn(-maxPanX, maxPanX),
            panY.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Converts musician semitone pitch shift (-12..+12) to linear playback pitch ratio (0.5x..2.0x).
     */
    fun semitonesToPitchMultiplier(semitones: Float): Float {
        val clamped = semitones.coerceIn(-12f, 12f).toDouble()
        return Math.pow(2.0, clamped / 12.0).toFloat()
    }

    /**
     * Detects long-form audio (>= 25 minutes) or Audiobook/Podcast folders & genres.
     */
    fun isAudiobookCandidate(item: MediaItem): Boolean {
        if (item.mediaType != com.apexmedia.player.core.model.MediaType.AUDIO) return false
        return item.durationMs >= 25 * 60_000L ||
            item.folderName.contains("audiobook", ignoreCase = true) ||
            item.folderName.contains("podcast", ignoreCase = true) ||
            item.genre.contains("audiobook", ignoreCase = true) ||
            item.genre.contains("podcast", ignoreCase = true) ||
            item.genre.contains("spoken", ignoreCase = true)
    }
}

/**
 * Pure deterministic reducer for Audio Focus and Output Routing (Speaker/Wired/Bluetooth)
 * enforcing zero race conditions and strict opt-in resume-on-connect.
 */
object AudioFocusAndRoutingPolicy {

    fun onAudioFocusChanged(
        state: PlaybackSnapshot,
        newFocus: AudioFocusState
    ): PlaybackSnapshot = when (newFocus) {
        AudioFocusState.GAIN -> {
            val shouldResume = state.wasPlayingBeforeTransientFocusLoss && state.currentItem != null
            state.copy(
                audioFocusState = AudioFocusState.GAIN,
                focusDuckMultiplier = 1.0f,
                isPlaying = if (shouldResume) true else state.isPlaying,
                wasPlayingBeforeTransientFocusLoss = false
            )
        }

        AudioFocusState.LOSS_TRANSIENT -> {
            state.copy(
                audioFocusState = AudioFocusState.LOSS_TRANSIENT,
                wasPlayingBeforeTransientFocusLoss = state.isPlaying || state.wasPlayingBeforeTransientFocusLoss,
                isPlaying = false,
                focusDuckMultiplier = 1.0f
            )
        }

        AudioFocusState.LOSS_TRANSIENT_CAN_DUCK -> {
            state.copy(
                audioFocusState = AudioFocusState.LOSS_TRANSIENT_CAN_DUCK,
                focusDuckMultiplier = 0.2f
            )
        }

        AudioFocusState.LOSS -> {
            state.copy(
                audioFocusState = AudioFocusState.LOSS,
                isPlaying = false,
                wasPlayingBeforeTransientFocusLoss = false,
                focusDuckMultiplier = 1.0f
            )
        }
    }

    fun onBecomingNoisy(state: PlaybackSnapshot): PlaybackSnapshot = state.copy(
        isPlaying = false,
        wasPlayingBeforeTransientFocusLoss = false,
        outputRoute = AudioOutputRoute.SPEAKER
    )

    fun onOutputRouteConnected(
        state: PlaybackSnapshot,
        newRoute: AudioOutputRoute
    ): PlaybackSnapshot {
        val shouldAutoResume = state.resumeOnConnectEnabled &&
            !state.isPlaying &&
            state.currentItem != null &&
            (newRoute == AudioOutputRoute.BLUETOOTH || newRoute == AudioOutputRoute.WIRED_HEADSET) &&
            state.audioFocusState == AudioFocusState.GAIN
        return state.copy(
            outputRoute = newRoute,
            isPlaying = if (shouldAutoResume) true else state.isPlaying
        )
    }

    fun onModeTransition(
        state: PlaybackSnapshot,
        targetMode: PlaybackMode
    ): PlaybackSnapshot {
        return when (targetMode) {
            PlaybackMode.AB_LOOP -> state.copy(playbackMode = PlaybackMode.AB_LOOP)
            PlaybackMode.PIP -> state.copy(
                playbackMode = PlaybackMode.PIP,
                isScreenLocked = false
            )
            PlaybackMode.BACKGROUND_AUDIO -> state.copy(
                playbackMode = PlaybackMode.BACKGROUND_AUDIO,
                isScreenLocked = false
            )
            PlaybackMode.NORMAL -> state.copy(
                playbackMode = if (state.abLoop.isActive) PlaybackMode.AB_LOOP else PlaybackMode.NORMAL
            )
        }
    }
}
