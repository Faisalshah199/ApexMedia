package com.apexmedia.player.feature.video

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.VideoPicturePreset
import com.apexmedia.player.core.model.VideoTransformState
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.playback.SavedPlaybackState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class PlayerSheet {
    NONE,
    AUDIO_TRACKS,
    SUBTITLES,
    SPEED_AND_LOOP,
    DECODER_AND_ASPECT,
    DSP_EQUALIZER,
    SLEEP_TIMER,
    PICTURE_AND_TRANSFORM,
    BOOKMARKS
}

data class GestureOverlayState(
    val brightnessPercent: Int? = null,
    val volumePercent: Int? = null, // 0..200 (101..200 = MX software boost!)
    val scrubTargetMs: Long? = null,
    val scrubDeltaMs: Long = 0L,
    val scrubPreviewBitmap: Bitmap? = null,
    val doubleTapSeekLabel: String? = null,
    val zoomLabel: String? = null,
    val statusToast: String? = null
)

data class VideoPlayerUiState(
    val controlsVisible: Boolean = true,
    val unlockConfirmArmed: Boolean = false,
    val activeSheet: PlayerSheet = PlayerSheet.NONE,
    val gestureOverlay: GestureOverlayState = GestureOverlayState(),
    val doubleTapSeekSeconds: Int = 10,
    val keepScreenOn: Boolean = true,
    val inPipMode: Boolean = false,
    val showStatsForNerds: Boolean = false,
    val showRemainingTime: Boolean = false
)

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    val playbackController: PlaybackController,
    private val metadataExtractor: MediaMetadataExtractor,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackSnapshot> = playbackController.state

    private var autoHideJob: Job? = null
    private var unlockGuardJob: Job? = null
    private var scrubPreviewJob: Job? = null
    private var doubleTapClearJob: Job? = null
    private var toastClearJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { s ->
                _uiState.update {
                    it.copy(
                        doubleTapSeekSeconds = s.doubleTapSeekSeconds,
                        keepScreenOn = s.keepScreenOnVideo
                    )
                }
            }
        }
        viewModelScope.launch {
            playbackController.state.collect { snap ->
                if (snap.queue.isNotEmpty()) {
                    savedStateHandle[KEY_SAVED_PLAYBACK] = json.encodeToString(snap.toSavedState())
                }
            }
        }
        restoreAfterProcessDeathIfNeeded()
    }

    private fun restoreAfterProcessDeathIfNeeded() {
        val savedJson = savedStateHandle.get<String>(KEY_SAVED_PLAYBACK) ?: return
        if (playbackController.state.value.queue.isNotEmpty()) return
        val parsed = runCatching { json.decodeFromString<SavedPlaybackState>(savedJson) }.getOrNull() ?: return
        viewModelScope.launch {
            playbackController.restoreFromSavedState(parsed)
        }
    }

    fun toggleControlsVisibility() {
        val locked = playbackState.value.isScreenLocked
        if (locked) {
            armUnlockGuard()
            return
        }
        val next = !_uiState.value.controlsVisible
        _uiState.update { it.copy(controlsVisible = next) }
        if (next) scheduleAutoHideControls() else autoHideJob?.cancel()
    }

    fun showControls() {
        _uiState.update { it.copy(controlsVisible = true) }
        scheduleAutoHideControls()
    }

    private fun scheduleAutoHideControls() {
        autoHideJob?.cancel()
        autoHideJob = viewModelScope.launch {
            delay(4_500L)
            if (_uiState.value.activeSheet == PlayerSheet.NONE && playbackState.value.isPlaying) {
                _uiState.update { it.copy(controlsVisible = false) }
            }
        }
    }

    fun toggleScreenLock() {
        val nextLocked = !playbackState.value.isScreenLocked
        playbackController.setScreenLocked(nextLocked)
        _uiState.update {
            it.copy(
                controlsVisible = !nextLocked,
                unlockConfirmArmed = false,
                activeSheet = PlayerSheet.NONE
            )
        }
    }

    fun onLockButtonPressed() {
        if (_uiState.value.unlockConfirmArmed) {
            unlockGuardJob?.cancel()
            playbackController.setScreenLocked(false)
            _uiState.update { it.copy(unlockConfirmArmed = false, controlsVisible = true) }
            scheduleAutoHideControls()
        } else {
            armUnlockGuard()
        }
    }

    private fun armUnlockGuard() {
        unlockGuardJob?.cancel()
        _uiState.update { it.copy(unlockConfirmArmed = true) }
        unlockGuardJob = viewModelScope.launch {
            delay(3_000L)
            _uiState.update { it.copy(unlockConfirmArmed = false) }
        }
    }

    fun toggleStatsForNerds() {
        _uiState.update { it.copy(showStatsForNerds = !it.showStatsForNerds) }
    }

    fun toggleRemainingTime() {
        _uiState.update { it.copy(showRemainingTime = !it.showRemainingTime) }
    }

    fun openSheet(sheet: PlayerSheet) {
        autoHideJob?.cancel()
        _uiState.update { it.copy(activeSheet = sheet, controlsVisible = true) }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = PlayerSheet.NONE) }
        scheduleAutoHideControls()
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(gestureOverlay = it.gestureOverlay.copy(statusToast = message)) }
        toastClearJob?.cancel()
        toastClearJob = viewModelScope.launch {
            delay(1_800L)
            _uiState.update { it.copy(gestureOverlay = it.gestureOverlay.copy(statusToast = null)) }
        }
    }

    fun onBrightnessGesture(percent: Int) {
        _uiState.update {
            it.copy(gestureOverlay = it.gestureOverlay.copy(brightnessPercent = percent.coerceIn(1, 100)))
        }
    }

    /**
     * Supports 0..100% hardware system volume and seamlessly scales 101..200% into Apex software boost.
     */
    fun onVolumeGesture(percent: Int) {
        val clamped = percent.coerceIn(0, 200)
        playbackController.setVolumeBoostPercent(clamped.coerceAtLeast(100))
        _uiState.update {
            it.copy(gestureOverlay = it.gestureOverlay.copy(volumePercent = clamped))
        }
    }

    fun onHorizontalScrubUpdate(targetMs: Long, deltaMs: Long) {
        val clamped = targetMs.coerceIn(0L, playbackState.value.durationMs.coerceAtLeast(targetMs))
        _uiState.update {
            it.copy(
                gestureOverlay = it.gestureOverlay.copy(
                    scrubTargetMs = clamped,
                    scrubDeltaMs = deltaMs
                )
            )
        }
        val uri = playbackState.value.currentItem?.uri ?: return
        scrubPreviewJob?.cancel()
        scrubPreviewJob = viewModelScope.launch {
            delay(40L)
            val thumb = metadataExtractor.extractScrubPreviewFrame(uri, clamped)
            _uiState.update {
                it.copy(gestureOverlay = it.gestureOverlay.copy(scrubPreviewBitmap = thumb))
            }
        }
    }

    fun onHorizontalScrubCommit(targetMs: Long) {
        scrubPreviewJob?.cancel()
        playbackController.seekTo(targetMs)
        clearGestureOverlays()
    }

    fun onPinchZoom(zoomScale: Float, panX: Float, panY: Float, viewportW: Float, viewportH: Float) {
        playbackController.setZoomAndPan(zoomScale, panX, panY, viewportW, viewportH)
        val pct = (playbackController.state.value.zoomScale * 100).toInt()
        _uiState.update {
            it.copy(gestureOverlay = it.gestureOverlay.copy(zoomLabel = "$pct%"))
        }
    }

    fun onDoubleTapSeek(forward: Boolean) {
        val sec = _uiState.value.doubleTapSeekSeconds
        val delta = if (forward) sec * 1000L else -sec * 1000L
        playbackController.seekBy(delta)
        val label = if (forward) "+${sec}s" else "-${sec}s"
        _uiState.update {
            it.copy(gestureOverlay = it.gestureOverlay.copy(doubleTapSeekLabel = label))
        }
        doubleTapClearJob?.cancel()
        doubleTapClearJob = viewModelScope.launch {
            delay(750L)
            _uiState.update { it.copy(gestureOverlay = it.gestureOverlay.copy(doubleTapSeekLabel = null)) }
        }
    }

    fun onHoldSpeedBoost(active: Boolean) {
        playbackController.setHoldSpeedBoost(active)
    }

    fun onSkipIntro() {
        playbackController.skipIntro(85)
        showToast("Skipped Intro (+85s)")
    }

    fun onCaptureScreenshot() {
        viewModelScope.launch {
            val saved = playbackController.captureCurrentFrameScreenshot()
            if (saved != null) {
                showToast("Saved frame: $saved")
            } else {
                showToast("Frame capture unavailable for this source")
            }
        }
    }

    fun onQuickAddBookmark(label: String = "") {
        playbackController.addBookmarkAtCurrentPosition(label)
        showToast("Bookmark added")
    }

    fun onDeleteBookmark(id: Long) = playbackController.deleteBookmark(id)
    fun onJumpToBookmark(bookmark: MediaBookmark) {
        playbackController.jumpToBookmark(bookmark)
        showToast("Jumped to ${bookmark.label}")
    }

    fun onQuickToggleDecoder() {
        val next = if (playbackState.value.decoderMode == DecoderMode.SOFTWARE) {
            DecoderMode.HARDWARE
        } else {
            DecoderMode.SOFTWARE
        }
        setDecoderMode(next)
        showToast(if (next == DecoderMode.SOFTWARE) "Switched to SW / FFmpeg" else "Switched to HW Decoder")
    }

    fun onCycleAspectRatio() {
        val modes = listOf(AspectRatioMode.FIT, AspectRatioMode.FILL, AspectRatioMode.STRETCH, AspectRatioMode.RATIO_16_9, AspectRatioMode.RATIO_21_9)
        val cur = playbackState.value.aspectRatioMode
        val next = modes[(modes.indexOf(cur) + 1) % modes.size]
        setAspectRatio(next)
        showToast("Aspect: ${next.label}")
    }

    fun clearGestureOverlays() {
        _uiState.update {
            it.copy(
                gestureOverlay = GestureOverlayState(
                    doubleTapSeekLabel = it.gestureOverlay.doubleTapSeekLabel,
                    statusToast = it.gestureOverlay.statusToast
                )
            )
        }
    }

    fun onPipModeChanged(isInPip: Boolean) {
        _uiState.update {
            it.copy(
                inPipMode = isInPip,
                controlsVisible = !isInPip && it.controlsVisible,
                activeSheet = if (isInPip) PlayerSheet.NONE else it.activeSheet
            )
        }
        playbackController.setPlaybackMode(
            if (isInPip) PlaybackMode.PIP else PlaybackMode.NORMAL
        )
    }

    fun toggleBackgroundAudioMode() {
        val current = playbackState.value.playbackMode
        val target = if (current == PlaybackMode.BACKGROUND_AUDIO) {
            PlaybackMode.NORMAL
        } else {
            PlaybackMode.BACKGROUND_AUDIO
        }
        playbackController.setPlaybackMode(target)
    }

    fun setDecoderMode(mode: DecoderMode) {
        viewModelScope.launch { playbackController.setDecoderMode(mode) }
    }

    fun setAspectRatio(mode: AspectRatioMode) = playbackController.setAspectRatioMode(mode)
    fun setOrientation(mode: OrientationMode) = playbackController.setOrientationMode(mode)
    fun setSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun setPitchCorrection(enabled: Boolean) = playbackController.setPitchCorrection(enabled)
    fun stepFrame(forward: Boolean) = playbackController.stepFrame(forward)
    fun setAbPointA() = playbackController.setAbLoopPointA()
    fun setAbPointB() = playbackController.setAbLoopPointB()
    fun clearAbLoop() = playbackController.clearAbLoop()
    fun selectAudioTrack(id: String) = playbackController.selectAudioTrack(id)
    fun setAudioDelay(ms: Long) = playbackController.setAudioDelayMs(ms)
    fun selectSubtitleTrack(id: String?) = playbackController.selectSubtitleTrack(id)
    fun setSubtitleDelay(ms: Long) = playbackController.setSubtitleDelayMs(ms)
    fun updateSubtitleStyle(style: SubtitleStyle) = playbackController.updateSubtitleStyle(style)
    fun setVolumeBoost(percent: Int) = playbackController.setVolumeBoostPercent(percent)
    fun updateVideoTransform(t: VideoTransformState) = playbackController.updateVideoTransform(t)
    fun selectPicturePreset(p: VideoPicturePreset) = playbackController.selectVideoPicturePreset(p)
    fun toggleMirror() = playbackController.toggleVideoMirror()
    fun toggleFlip() = playbackController.toggleVideoFlip()
    fun rotate90() = playbackController.rotateVideo90()
    fun resetTransform() = playbackController.resetVideoTransform()

    fun loadExternalSubtitleUri(uri: Uri, label: String) {
        viewModelScope.launch {
            playbackController.loadExternalSubtitle(uri, label)
        }
    }

    companion object {
        const val KEY_SAVED_PLAYBACK = "apex_saved_playback_state_v1"
    }
}
