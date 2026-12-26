package com.apexmedia.player.feature.video

import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.GestureAction
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.SubtitleFontFamily
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.VideoPicturePreset
import com.apexmedia.player.core.model.VideoTransformState
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.subtitle.SubtitleCue
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import com.apexmedia.player.feature.audio.DspEqualizerContent
import com.apexmedia.player.ui.components.GlassBadge
import com.apexmedia.player.ui.components.GlassCircleAction
import com.apexmedia.player.ui.theme.AmberHighlight
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.FlameBoost
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.GlassDark
import com.apexmedia.player.ui.theme.SkyAccent
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    onUpdateDsp: (DspConfig) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onUpdateEqBand: (Int, Float) -> Unit,
    modifier: Modifier = Modifier,
    onHoldSpeedBoost: (Boolean) -> Unit = {},
    onSkipIntro: () -> Unit = {},
    onCaptureScreenshot: () -> Unit = {},
    onToggleStatsForNerds: () -> Unit = {},
    onToggleRemainingTime: () -> Unit = {},
    onQuickToggleDecoder: () -> Unit = {},
    onCycleAspectRatio: () -> Unit = {},
    onAddBookmark: (String) -> Unit = {},
    onDeleteBookmark: (Long) -> Unit = {},
    onJumpToBookmark: (MediaBookmark) -> Unit = {},
    onSetVolumeBoost: (Int) -> Unit = {},
    onSelectPicturePreset: (VideoPicturePreset) -> Unit = {},
    onUpdateVideoTransform: (VideoTransformState) -> Unit = {},
    onToggleMirror: () -> Unit = {},
    onToggleFlip: () -> Unit = {},
    onRotate90: () -> Unit = {},
    onResetTransform: () -> Unit = {},
    onPickSecondarySubtitle: () -> Unit = {},
    onClearSecondarySubtitle: () -> Unit = {},
    onSetSecondarySubtitleDelay: (Long) -> Unit = {},
    onAutoSyncSubtitle: (Int) -> Unit = {},
    onJumpToChapter: (MediaChapter) -> Unit = {},
    onSaveSeriesSkipRule: (Int, Int, Boolean) -> Unit = { _, _, _ -> },
    onPlayUpNextNow: () -> Unit = {},
    onDismissUpNext: () -> Unit = {},
    onExportAbClip: (Boolean) -> Unit = {},
    onKidsLongUnlock: () -> Unit = {},
    onMinimizeToFloating: () -> Unit = {},
    onSaveDspForRoute: (AudioOutputRoute) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var dragMode by remember { mutableStateOf(DragGestureMode.NONE) }
    var dragStartBrightness by remember { mutableFloatStateOf(0.5f) }
    var dragStartVolume200 by remember { mutableFloatStateOf(100f) } // 0..200 scale!
    var dragStartPositionMs by remember { mutableLongStateOf(0L) }
    var dragAccumulatedDeltaMs by remember { mutableLongStateOf(0L) }

    // Live clock + battery status pill (MX Player Pro / VLC signature touch)
    var clockLabel by remember { mutableStateOf("") }
    var batteryPercent by remember { mutableIntStateOf(100) }
    LaunchedEffect(uiState.controlsVisible) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            clockLabel = fmt.format(Date())
            val batIntent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            if (batIntent != null) {
                val lvl = batIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (lvl >= 0) batteryPercent = ((lvl * 100f) / scale).roundToInt().coerceIn(0, 100)
            }
            delay(15_000L)
        }
    }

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
        // Video Surface or Background Audio-Only Mode
        if (snapshot.playbackMode == PlaybackMode.BACKGROUND_AUDIO) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF10203D), Color(0xFF070A10)))
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = SkyAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, SkyAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Headphones,
                            contentDescription = "Audio-only mode",
                            tint = SkyAccent,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Background Audio-Only Mode", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Video decoding paused to conserve battery",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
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

            val vt = snapshot.videoTransform
            val scaleXSign = if (vt.mirrorHorizontal) -1f else 1f
            val scaleYSign = if (vt.flipVertical) -1f else 1f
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
                    // Auto Refresh-Rate Match (API 30+): syncs display Hz to native 24/25/30/50/60/120fps cinema cadence
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        uiState.autoFrameRateMatch &&
                        snapshot.videoFrameRate in 20f..120f
                    ) {
                        val surface = (view.videoSurfaceView as? SurfaceView)?.holder?.surface
                        if (surface != null && surface.isValid) {
                            runCatching {
                                surface.setFrameRate(
                                    snapshot.videoFrameRate,
                                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = snapshot.zoomScale * scaleXSign,
                        scaleY = snapshot.zoomScale * scaleYSign,
                        rotationZ = vt.rotationDegrees.toFloat(),
                        translationX = snapshot.panX,
                        translationY = snapshot.panY
                    )
            )

            // Live Cinema Picture Overlay (Night Eye-Care Amber Filter + Brightness/Contrast Dimming)
            if (vt.warmTintAlpha > 0.01f || abs(vt.brightnessOffset) > 0.01f || vt.picturePreset == VideoPicturePreset.MONO) {
                val filterColor = when {
                    vt.warmTintAlpha > 0.01f -> Color(0xFFFF8C24).copy(alpha = vt.warmTintAlpha.coerceIn(0f, 0.40f))
                    vt.brightnessOffset < -0.01f -> Color.Black.copy(alpha = (-vt.brightnessOffset).coerceIn(0f, 0.45f))
                    vt.brightnessOffset > 0.01f -> Color.White.copy(alpha = (vt.brightnessOffset * 0.4f).coerceIn(0f, 0.18f))
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(filterColor)
                )
            }
        }

        // Styled Primary External Subtitle Overlay (Bottom)
        if (snapshot.activeSubtitleCues.isNotEmpty() && snapshot.playbackMode != PlaybackMode.BACKGROUND_AUDIO) {
            SubtitleOverlay(
                cues = snapshot.activeSubtitleCues,
                style = snapshot.subtitleStyle,
                isSecondaryTop = false,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("subtitle_overlay")
            )
        }

        // Dual Subtitles: Secondary External Subtitle Overlay (Top)
        if (snapshot.activeSecondarySubtitleCues.isNotEmpty() && snapshot.playbackMode != PlaybackMode.BACKGROUND_AUDIO) {
            SubtitleOverlay(
                cues = snapshot.activeSecondarySubtitleCues,
                style = snapshot.subtitleStyle.copy(
                    fontSizeSp = (snapshot.subtitleStyle.fontSizeSp * 0.88f).coerceAtLeast(12f),
                    textColorArgb = 0xFFFDE68AL
                ),
                isSecondaryTop = true,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("secondary_subtitle_overlay")
            )
        }

        // Unified Gesture Layer: Tap, Double-Tap Seek, Hold-to-Nx Speed, Pinch Zoom/Pan, Customizable Left/Right Swipe
        if (!uiState.inPipMode) {
            val latestHoldBoost by androidx.compose.runtime.rememberUpdatedState(snapshot.isHoldSpeedBoostActive)
            val gestureCfg = uiState.gestureHudConfig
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
                            },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    if (latestHoldBoost) {
                                        onHoldSpeedBoost(false)
                                    }
                                }
                            },
                            onLongPress = {
                                if (!snapshot.isScreenLocked) {
                                    onHoldSpeedBoost(true)
                                }
                            }
                        )
                    }
                    .pointerInput(snapshot.isScreenLocked, viewportSize) {
                        if (snapshot.isScreenLocked) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (abs(zoom - 1f) > 0.01f || snapshot.zoomScale > 1.02f) {
                                onPinchZoom(
                                    snapshot.zoomScale * zoom,
                                    snapshot.panX + pan.x,
                                    snapshot.panY + pan.y,
                                    viewportSize.width.toFloat(),
                                    viewportSize.height.toFloat()
                                )
                            }
                        }
                    }
                    .pointerInput(snapshot.isScreenLocked, viewportSize, snapshot.positionMs, snapshot.durationMs, snapshot.volumeBoostPercent, gestureCfg) {
                        if (snapshot.isScreenLocked) return@pointerInput
                        detectDragGestures(
                            onDragStart = {
                                if (snapshot.isHoldSpeedBoostActive) onHoldSpeedBoost(false)
                                dragMode = DragGestureMode.NONE
                                dragStartPositionMs = snapshot.positionMs
                                dragAccumulatedDeltaMs = 0L
                                val curBright = activity?.window?.attributes?.screenBrightness
                                    ?.takeIf { it > 0f } ?: 0.5f
                                dragStartBrightness = curBright
                                val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                                val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
                                val hwPct = (curVol.toFloat() / maxVol.toFloat()) * 100f
                                dragStartVolume200 = if (curVol >= maxVol && snapshot.volumeBoostPercent > 100) {
                                    snapshot.volumeBoostPercent.toFloat()
                                } else {
                                    hwPct
                                }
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
                                    } else {
                                        val action = if (change.position.x < w / 2f) {
                                            gestureCfg.leftSwipeAction
                                        } else {
                                            gestureCfg.rightSwipeAction
                                        }
                                        when (action) {
                                            GestureAction.BRIGHTNESS -> DragGestureMode.BRIGHTNESS
                                            GestureAction.VOLUME_BOOST -> DragGestureMode.VOLUME
                                            GestureAction.SCRUB -> DragGestureMode.SCRUB
                                            GestureAction.NONE -> DragGestureMode.NONE
                                        }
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
                                        val delta = (-dragAmount.y / (h * 0.65f)) * 160f
                                        dragStartVolume200 = (dragStartVolume200 + delta).coerceIn(0f, 200f)
                                        val pctInt = dragStartVolume200.roundToInt()
                                        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                                        val targetHwVol = ((pctInt.coerceAtMost(100) / 100f) * maxVol).roundToInt().coerceIn(0, maxVol)
                                        runCatching {
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetHwVol, 0)
                                        }
                                        onVolumeUpdate(pctInt)
                                    }

                                    DragGestureMode.SCRUB -> {
                                        val msPerPixel = (snapshot.durationMs.coerceAtLeast(60_000L) / (w * 1.45f))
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

        // Hold-to-Nx Speed Floating Banner
        if (snapshot.isHoldSpeedBoostActive && !uiState.inPipMode) {
            GlassBadge(
                text = "${FormatUtils.formatSpeed(snapshot.playbackSpeed)} Fast Forward >> (Tap to restore)",
                tint = AmberHighlight,
                icon = Icons.Default.FastForward,
                onClick = { onHoldSpeedBoost(false) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .testTag("hold_speed_boost_badge")
            )
        }

        // MPV-Style Live "Stats for Nerds" Telemetry Overlay
        if (uiState.showStatsForNerds && !uiState.inPipMode) {
            StatsForNerdsOverlay(
                snapshot = snapshot,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 74.dp, start = 16.dp)
                    .testTag("stats_for_nerds_overlay")
            )
        }

        // Gesture Feedback HUD (Vertical Brightness / 200% Boost Volume / 5-Frame Storyboard / Zoom / Toast)
        GestureHudOverlay(
            overlay = uiState.gestureOverlay,
            modifier = Modifier.align(Alignment.Center)
        )

        // "Up Next in 5s" Floating Binge-Watch Card
        val nextEp = snapshot.upNextCandidate
        val countdown = snapshot.upNextCountdownSec
        if (nextEp != null && countdown != null && !uiState.inPipMode && !snapshot.isScreenLocked) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = GlassDark,
                border = BorderStroke(1.dp, SkyAccent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 116.dp)
                    .width(265.dp)
                    .testTag("up_next_countdown_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Up Next in ${countdown}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = SkyAccent
                    )
                    Text(
                        nextEp.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onPlayUpNextNow, modifier = Modifier.weight(1f)) {
                            Text("Play Now")
                        }
                        OutlinedButton(onClick = onDismissUpNext) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        // Screen Lock Overlay with Standard Accidental-Tap Guard OR 4-Tap / Long-Press Kids Lock
        if (snapshot.isScreenLocked && !uiState.inPipMode) {
            val isKids = uiState.gestureHudConfig.kidsLockMode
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
                    val label = if (isKids) {
                        val left = (4 - uiState.kidsLockTapCount).coerceAtLeast(1)
                        "Kids Lock • $left tap(s) or hold to unlock"
                    } else {
                        "Tap again to unlock"
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = GlassDark,
                        border = BorderStroke(1.dp, AmberHighlight.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .combinedClickable(
                                onClick = onUnlockPressed,
                                onLongClick = if (isKids) onKidsLongUnlock else onUnlockPressed
                            )
                            .testTag("unlock_confirm_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = AmberHighlight, modifier = Modifier.size(16.dp))
                            Text(label, style = MaterialTheme.typography.labelMedium, color = AmberHighlight)
                        }
                    }
                }
            }
        }

        // Flagship Glassmorphic Top & Bottom Transport HUD
        AnimatedVisibility(
            visible = uiState.controlsVisible && !snapshot.isScreenLocked && !uiState.inPipMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar + Quick Cinema Tool Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(0.88f), Color.Black.copy(0.45f), Color.Transparent)))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassCircleAction(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack,
                            size = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snapshot.currentItem?.title ?: "ApexMedia Player",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isSw = snapshot.effectiveDecoderIsSoftware || snapshot.decoderMode == DecoderMode.SOFTWARE
                                GlassBadge(
                                    text = if (isSw) "SW / FFmpeg" else "HW",
                                    tint = if (isSw) FlameBoost else EmeraldSuccess,
                                    onClick = onQuickToggleDecoder,
                                    modifier = Modifier.testTag("video_hw_sw_pill")
                                )
                                if (clockLabel.isNotEmpty()) {
                                    GlassBadge(
                                        text = "$clockLabel • $batteryPercent%",
                                        icon = Icons.Default.BatteryStd,
                                        tint = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                snapshot.currentChapter?.let { ch ->
                                    GlassBadge(
                                        text = ch.title.take(18),
                                        tint = SkyAccent,
                                        onClick = { onOpenSheet(PlayerSheet.CHAPTERS) }
                                    )
                                }
                                if (snapshot.abLoop.isActive) {
                                    GlassBadge(text = "A-B", tint = AmberHighlight)
                                }
                            }
                        }

                        GlassCircleAction(
                            icon = Icons.Default.Audiotrack,
                            contentDescription = "Audio Tracks",
                            onClick = { onOpenSheet(PlayerSheet.AUDIO_TRACKS) },
                            size = 38.dp,
                            modifier = Modifier.testTag("video_audio_tracks_btn")
                        )
                        GlassCircleAction(
                            icon = Icons.Default.Subtitles,
                            contentDescription = "Subtitles",
                            onClick = { onOpenSheet(PlayerSheet.SUBTITLES) },
                            size = 38.dp,
                            active = snapshot.selectedSubtitleTrackId != null || snapshot.secondarySubtitles != null,
                            modifier = Modifier.testTag("video_subtitles_btn")
                        )
                        GlassCircleAction(
                            icon = Icons.Default.Info,
                            contentDescription = "Stats for Nerds",
                            onClick = onToggleStatsForNerds,
                            size = 38.dp,
                            active = uiState.showStatsForNerds,
                            modifier = Modifier.testTag("video_stats_btn")
                        )
                        GlassCircleAction(
                            icon = Icons.Default.PictureInPictureAlt,
                            contentDescription = "Picture in Picture",
                            onClick = onEnterPip,
                            size = 38.dp,
                            modifier = Modifier.testTag("video_pip_btn")
                        )
                    }

                    // Scrollable Quick Cinema Pill Strip (hidden automatically in Minimal HUD mode)
                    if (!uiState.gestureHudConfig.minimalHudMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassBadge(
                                text = "Mini Float",
                                icon = Icons.Default.PictureInPictureAlt,
                                tint = SkyAccent,
                                onClick = onMinimizeToFloating,
                                modifier = Modifier.testTag("video_floating_mini_btn")
                            )
                            GlassBadge(
                                text = if (snapshot.volumeBoostPercent > 100) "Boost ${snapshot.volumeBoostPercent}%" else "Boost 100%",
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                tint = if (snapshot.volumeBoostPercent > 100) FlameBoost else Color.White,
                                onClick = {
                                    val next = when {
                                        snapshot.volumeBoostPercent < 125 -> 125
                                        snapshot.volumeBoostPercent < 150 -> 150
                                        snapshot.volumeBoostPercent < 200 -> 200
                                        else -> 100
                                    }
                                    onSetVolumeBoost(next)
                                },
                                modifier = Modifier.testTag("video_boost_pill")
                            )
                            GlassBadge(
                                text = if (snapshot.videoTransform.picturePreset != VideoPicturePreset.STANDARD) {
                                    snapshot.videoTransform.picturePreset.label
                                } else "Night / Color",
                                icon = Icons.Default.NightsStay,
                                tint = if (snapshot.videoTransform.picturePreset != VideoPicturePreset.STANDARD) AmberHighlight else Color.White,
                                onClick = { onOpenSheet(PlayerSheet.PICTURE_AND_TRANSFORM) },
                                modifier = Modifier.testTag("video_picture_pill")
                            )
                            GlassBadge(
                                text = "Skip Intro (+${snapshot.activeSeriesSkipRule?.introSkipSec ?: 85}s)",
                                icon = Icons.Default.FastForward,
                                tint = SkyAccent,
                                onClick = onSkipIntro,
                                modifier = Modifier.testTag("video_skip_intro_pill")
                            )
                            if (snapshot.chapters.isNotEmpty()) {
                                GlassBadge(
                                    text = "Chapters (${snapshot.chapters.size})",
                                    icon = Icons.AutoMirrored.Filled.List,
                                    tint = SkyAccent,
                                    onClick = { onOpenSheet(PlayerSheet.CHAPTERS) },
                                    modifier = Modifier.testTag("video_chapters_pill")
                                )
                            }
                            GlassBadge(
                                text = if (snapshot.bookmarks.isEmpty()) "Bookmark" else "Bookmarks (${snapshot.bookmarks.size})",
                                icon = Icons.Default.BookmarkAdd,
                                tint = if (snapshot.bookmarks.isNotEmpty()) AmberHighlight else Color.White,
                                onClick = { onOpenSheet(PlayerSheet.BOOKMARKS) },
                                modifier = Modifier.testTag("video_bookmarks_pill")
                            )
                            GlassBadge(
                                text = "Screenshot",
                                icon = Icons.Default.CameraAlt,
                                onClick = onCaptureScreenshot,
                                modifier = Modifier.testTag("video_screenshot_pill")
                            )
                            GlassBadge(
                                text = "EQ / DRC",
                                icon = Icons.Default.Tune,
                                tint = if (snapshot.dspConfig.enabled || snapshot.dspConfig.drcNightMode) SkyAccent else Color.White,
                                onClick = { onOpenSheet(PlayerSheet.DSP_EQUALIZER) },
                                modifier = Modifier.testTag("video_dsp_btn")
                            )
                            GlassBadge(
                                text = if (snapshot.videoTransform.mirrorHorizontal) "Mirrored" else "Mirror",
                                icon = Icons.Default.Flip,
                                tint = if (snapshot.videoTransform.mirrorHorizontal) SkyAccent else Color.White,
                                onClick = onToggleMirror
                            )
                            GlassBadge(
                                text = if (snapshot.videoTransform.rotationDegrees != 0) "${snapshot.videoTransform.rotationDegrees}°" else "Rotate",
                                icon = Icons.Default.Rotate90DegreesCw,
                                tint = if (snapshot.videoTransform.rotationDegrees != 0) SkyAccent else Color.White,
                                onClick = onRotate90
                            )
                        }
                    }
                }

                // Error Banner
                snapshot.playbackError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 112.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Text(
                            text = err,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Center Glass Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleAction(
                        icon = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        onClick = onSkipPrevious,
                        size = 50.dp,
                        iconSize = 28.dp
                    )
                    GlassCircleAction(
                        icon = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                        onClick = onTogglePlayPause,
                        size = 72.dp,
                        iconSize = 42.dp,
                        active = true,
                        modifier = Modifier.testTag("video_play_pause_btn")
                    )
                    GlassCircleAction(
                        icon = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        onClick = onSkipNext,
                        size = 50.dp,
                        iconSize = 28.dp
                    )
                }

                // Bottom Cinema Timeline with Chapter Segments + Bookmark Markers + Precision Control Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.65f), Color.Black.copy(0.92f))))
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
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Slider(
                                value = snapshot.positionMs.coerceIn(0L, dur).toFloat(),
                                onValueChange = { onSeekTo(it.toLong()) },
                                valueRange = 0f..dur.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = SkyAccent,
                                    activeTrackColor = SkyAccent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            // Visual Chapter Segment Ticks & Bookmark Marker Dots overlaid on Seekbar
                            if ((snapshot.bookmarks.isNotEmpty() || snapshot.chapters.size > 1) && snapshot.durationMs > 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(12.dp)
                                ) {
                                    snapshot.chapters.drop(1).forEach { ch ->
                                        val fraction = (ch.startMs.toFloat() / dur.toFloat()).coerceIn(0.01f, 0.99f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .align(Alignment.CenterStart)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(2.dp)
                                                    .height(10.dp)
                                                    .align(Alignment.CenterEnd)
                                                    .background(Color.White.copy(alpha = 0.85f))
                                            )
                                        }
                                    }
                                    snapshot.bookmarks.forEach { bm ->
                                        val fraction = (bm.positionMs.toFloat() / dur.toFloat()).coerceIn(0.01f, 0.99f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .align(Alignment.CenterStart)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .align(Alignment.CenterEnd)
                                                    .clip(CircleShape)
                                                    .background(AmberHighlight)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val rightTimeText = if (uiState.showRemainingTime && snapshot.durationMs > 0L) {
                            "-${FormatUtils.formatDuration((snapshot.durationMs - snapshot.positionMs).coerceAtLeast(0L))}"
                        } else {
                            FormatUtils.formatDuration(snapshot.durationMs)
                        }
                        Text(
                            text = rightTimeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.clickable(onClick = onToggleRemainingTime)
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
                        GlassBadge(
                            text = FormatUtils.formatSpeed(snapshot.playbackSpeed),
                            icon = Icons.Default.Speed,
                            tint = if (snapshot.playbackSpeed != 1.0f) SkyAccent else Color.White,
                            onClick = { onOpenSheet(PlayerSheet.SPEED_AND_LOOP) },
                            modifier = Modifier.testTag("video_speed_loop_btn")
                        )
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
                        GlassBadge(
                            text = snapshot.aspectRatioMode.label,
                            icon = Icons.Default.AspectRatio,
                            onClick = onCycleAspectRatio,
                            modifier = Modifier.testTag("video_aspect_cycle_pill")
                        )
                        IconButton(
                            onClick = { onOpenSheet(PlayerSheet.DECODER_AND_ASPECT) },
                            modifier = Modifier.testTag("video_decoder_aspect_btn")
                        ) {
                            Icon(Icons.Default.ScreenRotation, contentDescription = "Decoder, Aspect & Orientation", tint = Color.White)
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
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            when (uiState.activeSheet) {
                PlayerSheet.AUDIO_TRACKS -> AudioTracksAndDelaySheet(
                    snapshot = snapshot,
                    onSelectAudioTrack = onSelectAudioTrack,
                    onSetAudioDelay = onSetAudioDelay,
                    onSetVolumeBoost = onSetVolumeBoost
                )

                PlayerSheet.SUBTITLES -> SubtitlesSheet(
                    snapshot = snapshot,
                    onSelectTrack = onSelectSubtitleTrack,
                    onPickExternal = onPickExternalSubtitle,
                    onPickSecondary = onPickSecondarySubtitle,
                    onClearSecondary = onClearSecondarySubtitle,
                    onSetDelay = onSetSubtitleDelay,
                    onSetSecondaryDelay = onSetSecondarySubtitleDelay,
                    onSeekTo = { pos ->
                        onSeekTo(pos)
                        onCloseSheet()
                    },
                    onAutoSyncCue = onAutoSyncSubtitle,
                    onUpdateStyle = onUpdateSubtitleStyle
                )

                PlayerSheet.SPEED_AND_LOOP -> SpeedAndAbLoopSheet(
                    snapshot = snapshot,
                    isExportingClip = uiState.isExportingClip,
                    onSetSpeed = onSetSpeed,
                    onSetPitchCorrection = onSetPitchCorrection,
                    onSetPointA = onSetAbPointA,
                    onSetPointB = onSetAbPointB,
                    onClearAbLoop = onClearAbLoop,
                    onExportClip = onExportAbClip,
                    onSaveSeriesSkipRule = onSaveSeriesSkipRule,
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
                    onUpdateBand = onUpdateEqBand,
                    activeOutputRoute = snapshot.outputRoute,
                    activeDeviceProfileLabel = snapshot.activeDeviceProfileLabel,
                    onSaveProfileForRoute = onSaveDspForRoute
                )

                PlayerSheet.PICTURE_AND_TRANSFORM -> PictureAndTransformSheet(
                    transform = snapshot.videoTransform,
                    onSelectPreset = onSelectPicturePreset,
                    onUpdateTransform = onUpdateVideoTransform,
                    onToggleMirror = onToggleMirror,
                    onToggleFlip = onToggleFlip,
                    onRotate90 = onRotate90,
                    onReset = onResetTransform
                )

                PlayerSheet.BOOKMARKS -> BookmarksSheet(
                    bookmarks = snapshot.bookmarks,
                    currentPositionMs = snapshot.positionMs,
                    onAddBookmark = onAddBookmark,
                    onJump = { bm ->
                        onJumpToBookmark(bm)
                        onCloseSheet()
                    },
                    onDelete = onDeleteBookmark
                )

                PlayerSheet.CHAPTERS -> ChaptersSheet(
                    chapters = snapshot.chapters,
                    currentChapterIndex = snapshot.currentChapter?.index ?: -1,
                    onJump = { ch ->
                        onJumpToChapter(ch)
                        onCloseSheet()
                    }
                )

                PlayerSheet.SLEEP_TIMER, PlayerSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun StatsForNerdsOverlay(
    snapshot: PlaybackSnapshot,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xCC060911),
        border = BorderStroke(0.8.dp, SkyAccent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                "APEX ENGINE TELEMETRY",
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SkyAccent)
            )
            val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color(0xFFE2E8F0))
            val res = if (snapshot.videoWidth > 0) "${snapshot.videoWidth}x${snapshot.videoHeight}" else "Audio / Unknown"
            val fps = if (snapshot.videoFrameRate > 0f) "${"%.2f".format(snapshot.videoFrameRate)} fps" else "-- fps"
            val dec = if (snapshot.effectiveDecoderIsSoftware || snapshot.decoderMode == DecoderMode.SOFTWARE) "SW / FFmpeg" else "HW MediaCodec"
            val bufSec = ((snapshot.bufferedPositionMs - snapshot.positionMs).coerceAtLeast(0L) / 1000.0)
            Text("Video : $res @ $fps • ${snapshot.videoCodecName.ifBlank { "Auto" }}", style = mono)
            Text("Engine: $dec • Speed ${FormatUtils.formatSpeed(snapshot.playbackSpeed)} • Zoom ${(snapshot.zoomScale * 100).roundToInt()}%", style = mono)
            Text("Audio : ${snapshot.audioCodecName.ifBlank { "PCM" }} ${snapshot.audioChannelCount}ch ${snapshot.audioSampleRateHz / 1000}kHz • Boost ${snapshot.volumeBoostPercent}%", style = mono)
            Text("Sync  : Aud ${FormatUtils.formatSignedDeltaMs(snapshot.currentAudioDelayMs)} | Sub ${FormatUtils.formatSignedDeltaMs(snapshot.subtitleDelayMs)} | Buf +${"%.1f".format(bufSec)}s", style = mono)
            Text("DSP   : ${if (snapshot.dspConfig.enabled) snapshot.dspConfig.preset.label else "Bypass"} | RG ${snapshot.dspConfig.replayGainMode.label}", style = mono)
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
            VerticalMeterPill(
                icon = Icons.Default.Brightness6,
                label = "Brightness $pct%",
                fraction = pct / 100f,
                accentColor = SkyAccent
            )
        }
        overlay.volumePercent?.let { pct ->
            val isBoost = pct > 100
            VerticalMeterPill(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                label = if (isBoost) "Boost $pct%" else "Volume $pct%",
                fraction = (pct / 200f).coerceIn(0f, 1f),
                accentColor = if (isBoost) FlameBoost else EmeraldSuccess
            )
        }
        overlay.zoomLabel?.let { z ->
            GlassBadge(text = "Zoom $z", icon = Icons.Default.AspectRatio, tint = SkyAccent)
        }
        overlay.doubleTapSeekLabel?.let { seek ->
            GlassBadge(text = seek, icon = Icons.Default.FastForward, tint = SkyAccent)
        }
        overlay.statusToast?.let { msg ->
            GlassBadge(text = msg, tint = Color.White, containerColor = Color(0xD90E1A2F))
        }
        overlay.scrubTargetMs?.let { target ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassDark,
                border = BorderStroke(1.dp, GlassBorder)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (overlay.storyboardFrames.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("storyboard_filmstrip")
                        ) {
                            val centerIdx = overlay.storyboardFrames.size / 2
                            overlay.storyboardFrames.forEachIndexed { idx, (_, bmp) ->
                                val isCenter = idx == centerIdx
                                val w = if (isCenter) 94.dp else 56.dp
                                val h = if (isCenter) 54.dp else 34.dp
                                Box(
                                    modifier = Modifier
                                        .size(width = w, height = h)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Storyboard frame",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    } else {
                        overlay.scrubPreviewBitmap?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Scrub Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 180.dp, height = 100.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    Text(
                        text = FormatUtils.formatDuration(target),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = FormatUtils.formatSignedDeltaMs(overlay.scrubDeltaMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = SkyAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalMeterPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    fraction: Float,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = GlassDark,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = accentColor)
                Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(accentColor)
                )
            }
        }
    }
}

@Composable
private fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
    isSecondaryTop: Boolean = false
) {
    val fontFamily = when (style.fontFamily) {
        SubtitleFontFamily.SANS_SERIF, SubtitleFontFamily.SANS_BOLD -> FontFamily.SansSerif
        SubtitleFontFamily.SERIF -> FontFamily.Serif
        SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val bottomFraction = (100f - style.verticalPositionPercent.coerceIn(5f, 95f)) / 100f

    Box(modifier = modifier.padding(horizontal = 24.dp)) {
        Column(
            modifier = if (isSecondaryTop) {
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 54.dp)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (bottomFraction * 260f).dp)
            },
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
    onSetAudioDelay: (Long) -> Unit,
    onSetVolumeBoost: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("audio_tracks_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Audio Tracks, Sync & Volume Boost", style = MaterialTheme.typography.titleLarge)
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
            Text("Software Volume Boost (Soft Limited)", style = MaterialTheme.typography.titleMedium)
            Text(
                "${snapshot.volumeBoostPercent}%",
                color = if (snapshot.volumeBoostPercent > 100) FlameBoost else SkyAccent
            )
        }
        Slider(
            value = snapshot.volumeBoostPercent.toFloat(),
            onValueChange = { onSetVolumeBoost(it.roundToInt()) },
            valueRange = 100f..200f
        )

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Per-Track Audio Sync Delay", style = MaterialTheme.typography.titleMedium)
            Text(FormatUtils.formatSignedDeltaMs(snapshot.currentAudioDelayMs), color = SkyAccent)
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
private fun PictureAndTransformSheet(
    transform: VideoTransformState,
    onSelectPreset: (VideoPicturePreset) -> Unit,
    onUpdateTransform: (VideoTransformState) -> Unit,
    onToggleMirror: () -> Unit,
    onToggleFlip: () -> Unit,
    onRotate90: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("picture_transform_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Cinema Picture & Video Transform", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onReset) { Text("Reset") }
        }

        Text("Color & Eye-Care Presets", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoPicturePreset.entries.forEach { preset ->
                FilterChip(
                    selected = transform.picturePreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("picture_preset_${preset.name}")
                )
            }
        }

        Text("Night Warmth Filter: ${(transform.warmTintAlpha * 100).roundToInt()}%")
        Slider(
            value = transform.warmTintAlpha,
            onValueChange = { onUpdateTransform(transform.copy(warmTintAlpha = it)) },
            valueRange = 0f..0.40f
        )

        Text("Brightness Trim: ${(transform.brightnessOffset * 100).roundToInt()}%")
        Slider(
            value = transform.brightnessOffset,
            onValueChange = { onUpdateTransform(transform.copy(brightnessOffset = it)) },
            valueRange = -0.35f..0.35f
        )

        HorizontalDivider()

        Text("Geometry Transforms", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = transform.mirrorHorizontal,
                onClick = onToggleMirror,
                label = { Text("Mirror Horizontal") }
            )
            FilterChip(
                selected = transform.flipVertical,
                onClick = onToggleFlip,
                label = { Text("Flip Vertical") }
            )
            FilterChip(
                selected = transform.rotationDegrees != 0,
                onClick = onRotate90,
                label = { Text("Rotate ${transform.rotationDegrees}°") }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BookmarksSheet(
    bookmarks: List<MediaBookmark>,
    currentPositionMs: Long,
    onAddBookmark: (String) -> Unit,
    onJump: (MediaBookmark) -> Unit,
    onDelete: (Long) -> Unit
) {
    var label by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("bookmarks_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Scene Bookmarks & Chapters", style = MaterialTheme.typography.titleLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = { Text("Label at ${FormatUtils.formatDuration(currentPositionMs)}") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onAddBookmark(label)
                label = ""
            }) {
                Text("Add")
            }
        }

        if (bookmarks.isEmpty()) {
            Text(
                "No bookmarks saved for this media yet. Add timestamps to jump directly to favorite scenes or chapters.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            bookmarks.forEach { bm ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onJump(bm) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = AmberHighlight)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                FormatUtils.formatDuration(bm.positionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyAccent
                            )
                        }
                        IconButton(onClick = { onDelete(bm.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Bookmark")
                        }
                    }
                }
            }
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
    onPickSecondary: () -> Unit,
    onClearSecondary: () -> Unit,
    onSetDelay: (Long) -> Unit,
    onSetSecondaryDelay: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onAutoSyncCue: (Int) -> Unit,
    onUpdateStyle: (SubtitleStyle) -> Unit
) {
    val style = snapshot.subtitleStyle
    var subSearchQuery by remember { mutableStateOf("") }
    val allCues = snapshot.externalSubtitles?.cues.orEmpty()
    val searchMatches = remember(subSearchQuery, allCues) {
        if (subSearchQuery.isBlank()) emptyList()
        else SubtitleParserEngine.searchCues(allCues, subSearchQuery, limit = 15)
    }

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
            OutlinedButton(onClick = onPickExternal) { Text("Load 1st") }
        }

        // Dual Subtitles Section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dual Subtitles (Top Overlay)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (snapshot.secondarySubtitles != null) {
                                "Loaded ${snapshot.secondarySubtitles.cues.size} cues (${snapshot.secondarySubtitles.format.name})"
                            } else "Load a second language track simultaneously",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onPickSecondary,
                            modifier = Modifier.testTag("load_secondary_sub_btn")
                        ) { Text("Load 2nd") }
                        if (snapshot.secondarySubtitles != null) {
                            TextButton(onClick = onClearSecondary) { Text("Clear") }
                        }
                    }
                }
                if (snapshot.secondarySubtitles != null) {
                    Text(
                        "2nd Subtitle Delay: ${FormatUtils.formatSignedDeltaMs(snapshot.secondarySubtitleDelayMs)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = snapshot.secondarySubtitleDelayMs.toFloat(),
                        onValueChange = { onSetSecondaryDelay((it / 50f).roundToInt() * 50L) },
                        valueRange = -15_000f..15_000f
                    )
                }
            }
        }

        // Subtitle Search & Jump + One-Tap Auto-Sync
        if (allCues.isNotEmpty()) {
            OutlinedTextField(
                value = subSearchQuery,
                onValueChange = { subSearchQuery = it },
                placeholder = { Text("Search dialogue line to Jump or Auto-Sync...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_search_field")
            )
            if (searchMatches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    searchMatches.forEach { (cueIdx, cue) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekTo((cue.startMs + snapshot.subtitleDelayMs).coerceAtLeast(0L)) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cue.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        FormatUtils.formatDuration(cue.startMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SkyAccent
                                    )
                                }
                                TextButton(
                                    onClick = { onAutoSyncCue(cueIdx) },
                                    modifier = Modifier.testTag("subtitle_auto_sync_btn_$cueIdx")
                                ) { Text("Sync Here") }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectTrack(null) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = snapshot.selectedSubtitleTrackId == null, onClick = { onSelectTrack(null) })
            Text("Off (Disable Primary Subtitles)")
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

        Text("Primary Subtitle Delay: ${FormatUtils.formatSignedDeltaMs(snapshot.subtitleDelayMs)}", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = snapshot.subtitleDelayMs.toFloat(),
            onValueChange = { onSetDelay((it / 50f).roundToInt() * 50L) },
            valueRange = -15_000f..15_000f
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
    isExportingClip: Boolean,
    onSetSpeed: (Float) -> Unit,
    onSetPitchCorrection: (Boolean) -> Unit,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onExportClip: (Boolean) -> Unit,
    onSaveSeriesSkipRule: (Int, Int, Boolean) -> Unit,
    onStepFrame: (Boolean) -> Unit
) {
    var introSec by remember(snapshot.activeSeriesSkipRule) {
        mutableIntStateOf(snapshot.activeSeriesSkipRule?.introSkipSec ?: 85)
    }
    var outroSec by remember(snapshot.activeSeriesSkipRule) {
        mutableIntStateOf(snapshot.activeSeriesSkipRule?.outroSkipSec ?: 0)
    }
    var autoSkip by remember(snapshot.activeSeriesSkipRule) {
        mutableStateOf(snapshot.activeSeriesSkipRule?.autoSkipEnabled ?: false)
    }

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

        Text("A-B Loop & Lossless Clip Export", style = MaterialTheme.typography.titleMedium)
        val abText = buildString {
            append("A: ${snapshot.abLoop.pointAMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            append("  •  ")
            append("B: ${snapshot.abLoop.pointBMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            if (snapshot.abLoop.isActive) append(" (Active)")
        }
        Text(abText, color = SkyAccent)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSetPointA) { Text("Set A") }
            Button(onClick = onSetPointB) { Text("Set B") }
            OutlinedButton(onClick = onClearAbLoop) { Text("Clear") }
        }
        if (snapshot.abLoop.isActive) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onExportClip(false) },
                    enabled = !isExportingClip,
                    modifier = Modifier.testTag("export_ab_clip_btn")
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExportingClip) "Exporting..." else "Export MP4 Clip")
                }
                OutlinedButton(
                    onClick = { onExportClip(true) },
                    enabled = !isExportingClip
                ) {
                    Text("Audio (.m4a)")
                }
            }
        }

        HorizontalDivider()

        // Per-Series Auto-Skip Intro & Outro Rules
        Text("Series Auto-Skip Intro / Outro Rule", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto-Skip Intro on This Series")
            Switch(checked = autoSkip, onCheckedChange = { autoSkip = it })
        }
        Text("Intro Skip: ${introSec}s  •  Outro Up-Next Lead: ${outroSec}s", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = introSec.toFloat(),
            onValueChange = { introSec = (it / 5f).roundToInt() * 5 },
            valueRange = 15f..180f
        )
        Slider(
            value = outroSec.toFloat(),
            onValueChange = { outroSec = (it / 5f).roundToInt() * 5 },
            valueRange = 0f..180f
        )
        OutlinedButton(
            onClick = { onSaveSeriesSkipRule(introSec, outroSec, autoSkip) },
            modifier = Modifier.testTag("save_series_skip_rule_btn")
        ) {
            Text("Save Skip Rule for Series")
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

@Composable
private fun ChaptersSheet(
    chapters: List<MediaChapter>,
    currentChapterIndex: Int,
    onJump: (MediaChapter) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("chapters_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Embedded Chapters (${chapters.size})", style = MaterialTheme.typography.titleLarge)
        if (chapters.isEmpty()) {
            Text(
                "No embedded MP4/MKV chapter metadata found in this file.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            chapters.forEach { ch ->
                val isCurrent = ch.index == currentChapterIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onJump(ch) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ch.index + 1}. ${ch.title}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${FormatUtils.formatDuration(ch.startMs)} – ${FormatUtils.formatDuration(ch.endMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyAccent
                            )
                        }
                        if (isCurrent) {
                            Text("Playing", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                        }
                    }
                }
            }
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
