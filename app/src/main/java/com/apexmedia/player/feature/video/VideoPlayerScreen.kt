package com.apexmedia.player.feature.video

import android.app.Activity
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.SubtitleFontFamily
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.subtitle.SubtitleCue
import com.apexmedia.player.feature.audio.DspEqualizerContent
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragGestureMode { NONE, BRIGHTNESS, VOLUME, SCRUB }

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun VideoPlayerScreen(
    snapshot: PlaybackSnapshot,
    uiState: VideoPlayerUiState,
    exoPlayerProvider: () -> ExoPlayer,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onToggleControls: () -> Unit,
    onToggleLock: () -> Unit,
    onUnlockPressed: () -> Unit,
    onOpenSheet: (PlayerSheet) -> Unit,
    onCloseSheet: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onDoubleTapSeek: (Boolean) -> Unit,
    onBrightnessUpdate: (Int) -> Unit,
    onVolumeUpdate: (Int) -> Unit,
    onScrubUpdate: (Long, Long) -> Unit,
    onScrubCommit: (Long) -> Unit,
    onClearGestures: () -> Unit,
    onPinchZoom: (Float, Float, Float, Float, Float) -> Unit,
    onSetDecoderMode: (DecoderMode) -> Unit,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onSetOrientation: (OrientationMode) -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitchCorrection: (Boolean) -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onSetAbPointA: () -> Unit,
    onSetAbPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onSelectAudioTrack: (String) -> Unit,
    onSetAudioDelay: (Long) -> Unit,
    onSelectSubtitleTrack: (String?) -> Unit,
    onSetSubtitleDelay: (Long) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyle) -> Unit,
    onUpdateDsp: (com.apexmedia.player.core.model.DspConfig) -> Unit,
    onSelectEqPreset: (com.apexmedia.player.core.model.EqPreset) -> Unit,
    onUpdateEqBand: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var dragMode by remember { mutableStateOf(DragGestureMode.NONE) }
    var dragStartBrightness by remember { mutableFloatStateOf(0.5f) }
    var dragStartVolume by remember { mutableFloatStateOf(0.5f) }
    var dragStartPositionMs by remember { mutableLongStateOf(0L) }
    var dragAccumulatedDeltaMs by remember { mutableLongStateOf(0L) }

    // Keep screen awake during active video playback when configured
    DisposableEffect(uiState.keepScreenOn, snapshot.isPlaying, snapshot.playbackMode) {
        val window = activity?.window
        if (uiState.keepScreenOn && snapshot.isPlaying && snapshot.playbackMode != PlaybackMode.BACKGROUND_AUDIO) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewportSize = it }
            .testTag("video_player_screen")
    ) {
        // Media3 Video Surface (disabled smoothly when in background audio-only mode)
        if (snapshot.playbackMode == PlaybackMode.BACKGROUND_AUDIO) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF090C12)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Headphones,
                    contentDescription = "Audio-only mode",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("Background Audio-Only Mode", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Video decoding paused to save battery",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onToggleBackgroundAudio) {
                    Text("Resume Video")
                }
            }
        } else {
            val resizeMode = when (snapshot.aspectRatioMode) {
                AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                AspectRatioMode.RATIO_16_9,
                AspectRatioMode.RATIO_4_3,
                AspectRatioMode.RATIO_21_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }

            val currentPlayer = exoPlayerProvider()
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.resizeMode = resizeMode
                        player = currentPlayer
                    }
                },
                update = { view ->
                    if (view.player !== currentPlayer) {
                        view.player = currentPlayer
                    }
                    view.resizeMode = resizeMode
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = snapshot.zoomScale,
                        scaleY = snapshot.zoomScale,
                        translationX = snapshot.panX,
                        translationY = snapshot.panY
                    )
            )
        }

        // External / Styled Subtitle Overlay
        if (snapshot.activeSubtitleCues.isNotEmpty() && snapshot.playbackMode != PlaybackMode.BACKGROUND_AUDIO) {
            SubtitleOverlay(
                cues = snapshot.activeSubtitleCues,
                style = snapshot.subtitleStyle,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("subtitle_overlay")
            )
        }

        // Gesture Interceptor Layer (disabled for normal playback interactions when touch-locked or in PiP)
        if (!uiState.inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(snapshot.isScreenLocked, viewportSize) {
                        detectTapGestures(
                            onTap = { onToggleControls() },
                            onDoubleTap = { offset ->
                                if (snapshot.isScreenLocked) return@detectTapGestures
                                val w = viewportSize.width.coerceAtLeast(1)
                                when {
                                    offset.x < w * 0.35f -> onDoubleTapSeek(false)
                                    offset.x > w * 0.65f -> onDoubleTapSeek(true)
                                    else -> onTogglePlayPause()
                                }
                            }
                        )
                    }
                    .pointerInput(snapshot.isScreenLocked, viewportSize) {
                        if (snapshot.isScreenLocked) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (abs(zoom - 1f) > 0.01f || snapshot.zoomScale > 1.02f) {
                                val nextZoom = snapshot.zoomScale * zoom
                                val nextPanX = snapshot.panX + pan.x
                                val nextPanY = snapshot.panY + pan.y
                                onPinchZoom(
                                    nextZoom,
                                    nextPanX,
                                    nextPanY,
                                    viewportSize.width.toFloat(),
                                    viewportSize.height.toFloat()
                                )
                            }
                        }
                    }
                    .pointerInput(snapshot.isScreenLocked, viewportSize, snapshot.positionMs, snapshot.durationMs) {
                        if (snapshot.isScreenLocked) return@pointerInput
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                dragMode = DragGestureMode.NONE
                                dragStartPositionMs = snapshot.positionMs
                                dragAccumulatedDeltaMs = 0L
                                val curBright = activity?.window?.attributes?.screenBrightness
                                    ?.takeIf { it > 0f } ?: 0.5f
                                dragStartBrightness = curBright
                                val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                                val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
                                dragStartVolume = curVol.toFloat() / maxVol.toFloat()
                            },
                            onDragEnd = {
                                if (dragMode == DragGestureMode.SCRUB) {
                                    onScrubCommit(dragStartPositionMs + dragAccumulatedDeltaMs)
                                } else {
                                    onClearGestures()
                                }
                                dragMode = DragGestureMode.NONE
                            },
                            onDragCancel = {
                                onClearGestures()
                                dragMode = DragGestureMode.NONE
                            },
                            onDrag = { change, dragAmount ->
                                val w = viewportSize.width.coerceAtLeast(1).toFloat()
                                val h = viewportSize.height.coerceAtLeast(1).toFloat()

                                if (dragMode == DragGestureMode.NONE) {
                                    dragMode = if (abs(dragAmount.x) > abs(dragAmount.y)) {
                                        DragGestureMode.SCRUB
                                    } else if (change.position.x < w / 2f) {
                                        DragGestureMode.BRIGHTNESS
                                    } else {
                                        DragGestureMode.VOLUME
                                    }
                                }

                                when (dragMode) {
                                    DragGestureMode.BRIGHTNESS -> {
                                        val delta = -dragAmount.y / (h * 0.7f)
                                        dragStartBrightness = (dragStartBrightness + delta).coerceIn(0.01f, 1.0f)
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = dragStartBrightness
                                            win.attributes = lp
                                        }
                                        onBrightnessUpdate((dragStartBrightness * 100).roundToInt())
                                    }

                                    DragGestureMode.VOLUME -> {
                                        val delta = -dragAmount.y / (h * 0.7f)
                                        dragStartVolume = (dragStartVolume + delta).coerceIn(0f, 1f)
                                        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                                        val targetVol = (dragStartVolume * maxVol).roundToInt().coerceIn(0, maxVol)
                                        runCatching {
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        }
                                        onVolumeUpdate((dragStartVolume * 100).roundToInt())
                                    }

                                    DragGestureMode.SCRUB -> {
                                        val msPerPixel = (snapshot.durationMs.coerceAtLeast(60_000L) / (w * 1.5f))
                                            .coerceIn(50f, 500f)
                                        dragAccumulatedDeltaMs += (dragAmount.x * msPerPixel).toLong()
                                        val target = (dragStartPositionMs + dragAccumulatedDeltaMs)
                                            .coerceIn(0L, snapshot.durationMs.coerceAtLeast(1L))
                                        onScrubUpdate(target, target - dragStartPositionMs)
                                    }

                                    DragGestureMode.NONE -> Unit
                                }
                            }
                        )
                    }
            )
        }

        // Gesture Feedback HUD (Brightness / Volume / Scrub Thumbnail / Double-Tap Seek / Zoom)
        GestureHudOverlay(
            overlay = uiState.gestureOverlay,
            modifier = Modifier.align(Alignment.Center)
        )

        // Screen Lock Overlay with Accidental-Tap Guard
        if (snapshot.isScreenLocked && !uiState.inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("screen_lock_overlay")
            ) {
                AnimatedVisibility(
                    visible = uiState.unlockConfirmArmed,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(24.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clickable { onUnlockPressed() }
                            .testTag("unlock_confirm_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Unlock", tint = MaterialTheme.colorScheme.tertiary)
                            Text("Tap again to unlock", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }
        }

        // Main Top & Bottom Transport HUD
        AnimatedVisibility(
            visible = uiState.controlsVisible && !snapshot.isScreenLocked && !uiState.inPipMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(0.82f), Color.Transparent)))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.currentItem?.title ?: "ApexMedia Player",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val badges = buildString {
                            append(if (snapshot.effectiveDecoderIsSoftware || snapshot.decoderMode == DecoderMode.SOFTWARE) "SW/FFmpeg" else "HW")
                            if (snapshot.playbackSpeed != 1.0f) append(" • ${FormatUtils.formatSpeed(snapshot.playbackSpeed)}")
                            if (snapshot.abLoop.isActive) append(" • A-B Loop")
                            if (snapshot.currentAudioDelayMs != 0L) append(" • Aud ${FormatUtils.formatSignedDeltaMs(snapshot.currentAudioDelayMs)}")
                            if (snapshot.subtitleDelayMs != 0L) append(" • Sub ${FormatUtils.formatSignedDeltaMs(snapshot.subtitleDelayMs)}")
                        }
                        Text(
                            text = badges,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onOpenSheet(PlayerSheet.AUDIO_TRACKS) },
                        modifier = Modifier.testTag("video_audio_tracks_btn")
                    ) {
                        Icon(Icons.Default.Audiotrack, contentDescription = "Audio Tracks", tint = Color.White)
                    }
                    IconButton(
                        onClick = { onOpenSheet(PlayerSheet.SUBTITLES) },
                        modifier = Modifier.testTag("video_subtitles_btn")
                    ) {
                        Icon(Icons.Default.Subtitles, contentDescription = "Subtitles", tint = Color.White)
                    }
                    IconButton(
                        onClick = { onOpenSheet(PlayerSheet.DSP_EQUALIZER) },
                        modifier = Modifier.testTag("video_dsp_btn")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Audio DSP", tint = Color.White)
                    }
                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier.testTag("video_pip_btn")
                    ) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                    }
                }

                // Error Banner if any
                snapshot.playbackError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 72.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Text(
                            text = err,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Center Play/Pause + Step Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onSkipPrevious) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(68.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(34.dp))
                            .testTag("video_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    IconButton(onClick = onSkipNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }

                // Bottom Timeline & Power Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.88f))))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val dur = snapshot.durationMs.coerceAtLeast(1L)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            FormatUtils.formatDuration(snapshot.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = snapshot.positionMs.coerceIn(0L, dur).toFloat(),
                            onValueChange = { onSeekTo(it.toLong()) },
                            valueRange = 0f..dur.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        Text(
                            FormatUtils.formatDuration(snapshot.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier.testTag("video_lock_btn")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = "Lock Controls", tint = Color.White)
                        }
                        IconButton(
                            onClick = { onOpenSheet(PlayerSheet.SPEED_AND_LOOP) },
                            modifier = Modifier.testTag("video_speed_loop_btn")
                        ) {
                            Icon(Icons.Default.Speed, contentDescription = "Speed, AB Loop & Frame Step", tint = Color.White)
                        }
                        IconButton(
                            onClick = { onStepFrame(false) },
                            modifier = Modifier.testTag("video_frame_back_btn")
                        ) {
                            Icon(Icons.Default.FastRewind, contentDescription = "Step Frame Back", tint = Color.White)
                        }
                        IconButton(
                            onClick = { onStepFrame(true) },
                            modifier = Modifier.testTag("video_frame_fwd_btn")
                        ) {
                            Icon(Icons.Default.FastForward, contentDescription = "Step Frame Forward", tint = Color.White)
                        }
                        IconButton(
                            onClick = onToggleBackgroundAudio,
                            modifier = Modifier.testTag("video_bg_audio_btn")
                        ) {
                            Icon(Icons.Default.Headphones, contentDescription = "Background Audio Mode", tint = Color.White)
                        }
                        IconButton(
                            onClick = { onOpenSheet(PlayerSheet.DECODER_AND_ASPECT) },
                            modifier = Modifier.testTag("video_decoder_aspect_btn")
                        ) {
                            Icon(Icons.Default.AspectRatio, contentDescription = "Decoder, Aspect & Orientation", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    // Modal Feature Sheets
    if (uiState.activeSheet != PlayerSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = onCloseSheet,
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            when (uiState.activeSheet) {
                PlayerSheet.AUDIO_TRACKS -> AudioTracksAndDelaySheet(
                    snapshot = snapshot,
                    onSelectAudioTrack = onSelectAudioTrack,
                    onSetAudioDelay = onSetAudioDelay
                )

                PlayerSheet.SUBTITLES -> SubtitlesSheet(
                    snapshot = snapshot,
                    onSelectTrack = onSelectSubtitleTrack,
                    onPickExternal = onPickExternalSubtitle,
                    onSetDelay = onSetSubtitleDelay,
                    onUpdateStyle = onUpdateSubtitleStyle
                )

                PlayerSheet.SPEED_AND_LOOP -> SpeedAndAbLoopSheet(
                    snapshot = snapshot,
                    onSetSpeed = onSetSpeed,
                    onSetPitchCorrection = onSetPitchCorrection,
                    onSetPointA = onSetAbPointA,
                    onSetPointB = onSetAbPointB,
                    onClearAbLoop = onClearAbLoop,
                    onStepFrame = onStepFrame
                )

                PlayerSheet.DECODER_AND_ASPECT -> DecoderAspectOrientationSheet(
                    snapshot = snapshot,
                    onSetDecoderMode = onSetDecoderMode,
                    onSetAspectRatio = onSetAspectRatio,
                    onSetOrientation = onSetOrientation,
                    onToggleBackgroundAudio = onToggleBackgroundAudio
                )

                PlayerSheet.DSP_EQUALIZER -> DspEqualizerContent(
                    dspConfig = snapshot.dspConfig,
                    onUpdateDsp = onUpdateDsp,
                    onSelectPreset = onSelectEqPreset,
                    onUpdateBand = onUpdateEqBand
                )

                PlayerSheet.SLEEP_TIMER, PlayerSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun GestureHudOverlay(
    overlay: GestureOverlayState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        overlay.brightnessPercent?.let { pct ->
            HudPill(icon = Icons.Default.Brightness6, label = "Brightness $pct%")
        }
        overlay.volumePercent?.let { pct ->
            HudPill(icon = Icons.AutoMirrored.Filled.VolumeUp, label = "Volume $pct%")
        }
        overlay.zoomLabel?.let { z ->
            HudPill(icon = Icons.Default.AspectRatio, label = "Zoom $z")
        }
        overlay.doubleTapSeekLabel?.let { seek ->
            HudPill(icon = Icons.Default.FastForward, label = seek)
        }
        overlay.scrubTargetMs?.let { target ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.85f)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    overlay.scrubPreviewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Scrub Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 160.dp, height = 90.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = FormatUtils.formatDuration(target),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = FormatUtils.formatSignedDeltaMs(overlay.scrubDeltaMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun HudPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.78f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

@Composable
private fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    style: SubtitleStyle,
    modifier: Modifier = Modifier
) {
    val fontFamily = when (style.fontFamily) {
        SubtitleFontFamily.SANS_SERIF, SubtitleFontFamily.SANS_BOLD -> FontFamily.SansSerif
        SubtitleFontFamily.SERIF -> FontFamily.Serif
        SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val bottomFraction = (100f - style.verticalPositionPercent.coerceIn(5f, 95f)) / 100f

    Box(modifier = modifier.padding(horizontal = 24.dp)) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (bottomFraction * 260f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            cues.forEach { cue ->
                Surface(
                    color = Color.Black.copy(alpha = style.backgroundOpacity.coerceIn(0f, 1f)),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = cue.text,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            color = Color(style.textColorArgb),
                            fontSize = style.fontSizeSp.sp,
                            fontFamily = fontFamily,
                            fontWeight = if (cue.isBold || style.fontFamily == SubtitleFontFamily.SANS_BOLD) FontWeight.Bold else FontWeight.Medium,
                            fontStyle = if (cue.isItalic) FontStyle.Italic else FontStyle.Normal,
                            shadow = Shadow(
                                color = Color(style.outlineColorArgb),
                                blurRadius = style.outlineWidthDp * 2.5f
                            )
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioTracksAndDelaySheet(
    snapshot: PlaybackSnapshot,
    onSelectAudioTrack: (String) -> Unit,
    onSetAudioDelay: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("audio_tracks_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Audio Tracks & Sync Offset", style = MaterialTheme.typography.titleLarge)
        if (snapshot.audioTracks.isEmpty()) {
            Text("Default audio track active", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            snapshot.audioTracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAudioTrack(track.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = track.isSelected, onClick = { onSelectAudioTrack(track.id) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(track.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${track.language} • ${track.codec} • Delay ${FormatUtils.formatSignedDeltaMs(track.delayMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Per-Track Audio Sync Delay", style = MaterialTheme.typography.titleMedium)
            Text(
                FormatUtils.formatSignedDeltaMs(snapshot.currentAudioDelayMs),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = snapshot.currentAudioDelayMs.toFloat(),
            onValueChange = { onSetAudioDelay((it / 50f).roundToInt() * 50L) },
            valueRange = -5000f..5000f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onSetAudioDelay(snapshot.currentAudioDelayMs - 50L) }) { Text("-50ms") }
            OutlinedButton(onClick = { onSetAudioDelay(0L) }) { Text("Reset") }
            OutlinedButton(onClick = { onSetAudioDelay(snapshot.currentAudioDelayMs + 50L) }) { Text("+50ms") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitlesSheet(
    snapshot: PlaybackSnapshot,
    onSelectTrack: (String?) -> Unit,
    onPickExternal: () -> Unit,
    onSetDelay: (Long) -> Unit,
    onUpdateStyle: (SubtitleStyle) -> Unit
) {
    val style = snapshot.subtitleStyle
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("subtitles_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitles (.srt / .ass / .vtt)", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onPickExternal) { Text("Load File") }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectTrack(null) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = snapshot.selectedSubtitleTrackId == null, onClick = { onSelectTrack(null) })
            Text("Off (Disable Subtitles)")
        }

        snapshot.subtitleTracks.forEach { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(track.id) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = track.isSelected, onClick = { onSelectTrack(track.id) })
                Column {
                    Text(track.label)
                    Text(
                        "${if (track.isExternal) "External" else "Embedded"} • ${track.format} • ${track.language}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider()

        Text("Subtitle Delay: ${FormatUtils.formatSignedDeltaMs(snapshot.subtitleDelayMs)}", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = snapshot.subtitleDelayMs.toFloat(),
            onValueChange = { onSetDelay((it / 50f).roundToInt() * 50L) },
            valueRange = -10_000f..10_000f
        )

        Text("Encoding", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleEncoding.entries.forEach { enc ->
                FilterChip(
                    selected = style.encoding == enc,
                    onClick = { onUpdateStyle(style.copy(encoding = enc)) },
                    label = { Text(enc.label) }
                )
            }
        }

        Text("Font Family", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitleFontFamily.entries.forEach { ff ->
                FilterChip(
                    selected = style.fontFamily == ff,
                    onClick = { onUpdateStyle(style.copy(fontFamily = ff)) },
                    label = { Text(ff.label) }
                )
            }
        }

        Text("Size: ${style.fontSizeSp.roundToInt()} sp")
        Slider(
            value = style.fontSizeSp,
            onValueChange = { onUpdateStyle(style.copy(fontSizeSp = it)) },
            valueRange = 12f..48f
        )

        Text("Vertical Position: ${style.verticalPositionPercent.roundToInt()}%")
        Slider(
            value = style.verticalPositionPercent,
            onValueChange = { onUpdateStyle(style.copy(verticalPositionPercent = it)) },
            valueRange = 10f..95f
        )

        Text("Outline Blur: ${style.outlineWidthDp.roundToInt()} dp")
        Slider(
            value = style.outlineWidthDp,
            onValueChange = { onUpdateStyle(style.copy(outlineWidthDp = it)) },
            valueRange = 0f..6f
        )

        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedAndAbLoopSheet(
    snapshot: PlaybackSnapshot,
    onSetSpeed: (Float) -> Unit,
    onSetPitchCorrection: (Boolean) -> Unit,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onStepFrame: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("speed_loop_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Playback Speed: ${FormatUtils.formatSpeed(snapshot.playbackSpeed)}", style = MaterialTheme.typography.titleLarge)
        Slider(
            value = snapshot.playbackSpeed,
            onValueChange = { onSetSpeed((it * 20f).roundToInt() / 20f) },
            valueRange = 0.25f..4.0f
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { spd ->
                FilterChip(
                    selected = abs(snapshot.playbackSpeed - spd) < 0.02f,
                    onClick = { onSetSpeed(spd) },
                    label = { Text(FormatUtils.formatSpeed(spd)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pitch Correction")
            Switch(checked = snapshot.pitchCorrection, onCheckedChange = onSetPitchCorrection)
        }

        HorizontalDivider()

        Text("A-B Loop", style = MaterialTheme.typography.titleMedium)
        val abText = buildString {
            append("A: ${snapshot.abLoop.pointAMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            append("  •  ")
            append("B: ${snapshot.abLoop.pointBMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            if (snapshot.abLoop.isActive) append(" (Active)")
        }
        Text(abText, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSetPointA) { Text("Set A") }
            Button(onClick = onSetPointB) { Text("Set B") }
            OutlinedButton(onClick = onClearAbLoop) { Text("Clear") }
        }

        HorizontalDivider()

        Text("Frame Step", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { onStepFrame(false) }) { Text("-1 Frame") }
            OutlinedButton(onClick = { onStepFrame(true) }) { Text("+1 Frame") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DecoderAspectOrientationSheet(
    snapshot: PlaybackSnapshot,
    onSetDecoderMode: (DecoderMode) -> Unit,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onSetOrientation: (OrientationMode) -> Unit,
    onToggleBackgroundAudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("decoder_aspect_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Decoder Engine", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecoderMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.decoderMode == mode,
                    onClick = { onSetDecoderMode(mode) },
                    label = {
                        Text(
                            when (mode) {
                                DecoderMode.AUTO -> "Auto (HW + FFmpeg)"
                                DecoderMode.HARDWARE -> "Hardware"
                                DecoderMode.SOFTWARE -> "Software / FFmpeg"
                            }
                        )
                    }
                )
            }
        }

        HorizontalDivider()

        Text("Aspect Ratio & Zoom (${(snapshot.zoomScale * 100).roundToInt()}%)", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AspectRatioMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.aspectRatioMode == mode,
                    onClick = { onSetAspectRatio(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        HorizontalDivider()

        Text("Orientation Lock", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OrientationMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.orientationMode == mode,
                    onClick = { onSetOrientation(mode) },
                    leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(mode.label) }
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Background Audio-Only Mode", style = MaterialTheme.typography.bodyLarge)
                Text("Disables video track while continuing audio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = snapshot.playbackMode == PlaybackMode.BACKGROUND_AUDIO,
                onCheckedChange = { onToggleBackgroundAudio() }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
