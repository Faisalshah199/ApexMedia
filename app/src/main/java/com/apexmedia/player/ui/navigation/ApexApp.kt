package com.apexmedia.player.ui.navigation

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexmedia.player.R
import com.apexmedia.player.core.model.AppLanguage
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.core.model.UpdateChannel
import com.apexmedia.player.core.model.VideoPicturePreset
import com.apexmedia.player.core.model.VideoTransformState
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.network.RemoteBrowseEntry
import com.apexmedia.player.engine.playback.BackAndQuitPolicy
import com.apexmedia.player.engine.playback.MainScreenBackAction
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.playback.PlayerBackAction
import com.apexmedia.player.engine.playback.QuitDialogState
import com.apexmedia.player.engine.updater.AvailableRelease
import com.apexmedia.player.engine.updater.SelfUpdateState
import com.apexmedia.player.feature.audio.AudioPlayerScreen
import kotlinx.coroutines.launch
import com.apexmedia.player.feature.browser.BrowserMode
import com.apexmedia.player.feature.browser.FileBrowserScreen
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.library.MusicLibraryScreen
import com.apexmedia.player.feature.library.VideosLibraryScreen
import com.apexmedia.player.feature.onboarding.FirstRunOnboardingDialog
import com.apexmedia.player.feature.queue.QueueAndHistoryScreen
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.feature.video.PlayerSheet
import com.apexmedia.player.feature.video.VideoPlayerScreen
import com.apexmedia.player.feature.video.VideoPlayerUiState
import com.apexmedia.player.ui.components.AsyncMediaThumbnail
import com.apexmedia.player.ui.theme.AmberHighlight
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.SkyAccent
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TopDestination(@StringRes val labelRes: Int, val label: String, val icon: ImageVector) {
    VIDEOS(R.string.nav_videos, "Videos", Icons.Default.Movie),
    MUSIC(R.string.nav_music, "Music", Icons.Default.MusicNote),
    FOLDERS(R.string.nav_folders, "Folders", Icons.Default.Folder),
    QUEUE(R.string.nav_queue, "Queue", Icons.AutoMirrored.Filled.QueueMusic),
    SETTINGS(R.string.nav_settings, "Settings", Icons.Default.Settings)
}

enum class FullScreenOverlay {
    NONE,
    VIDEO_PLAYER,
    AUDIO_PLAYER
}

@Composable
fun ApexAppShell(
    widthSizeClass: WindowWidthSizeClass,
    libraryState: LibraryUiState,
    playbackState: PlaybackSnapshot,
    videoUiState: VideoPlayerUiState,
    activeOverlay: FullScreenOverlay,
    currentArtwork: Bitmap?,
    snackbarHostState: SnackbarHostState,
    exoPlayerProvider: () -> ExoPlayer,
    onChangeOverlay: (FullScreenOverlay) -> Unit,
    onEnterPip: () -> Unit,
    onPickSafFolder: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onLibraryAction: LibraryCallbacks,
    onVideoAction: VideoCallbacks,
    metadataExtractor: MediaMetadataExtractor? = null,
    spectrumBands: FloatArray = FloatArray(ApexDspAudioProcessor.SPECTRUM_BAND_COUNT),
    onPickSecondarySubtitle: () -> Unit = {},
    onPickCustomArtwork: () -> Unit = {},
    pendingPickedArtworkUri: Uri? = null,
    onClearPendingArtwork: () -> Unit = {},
    onExportBackup: (String?) -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    pendingEncryptedRestoreUri: Uri? = null,
    onSubmitBackupRestorePassphrase: (Uri, String) -> Unit = { _, _ -> },
    onDismissBackupRestorePassphrase: () -> Unit = {},
    onExportDiagnostics: () -> Unit = {},
    onRequestPermissions: () -> Unit = {},
    onStopPlaybackAndExitPlayer: () -> Unit = { onChangeOverlay(FullScreenOverlay.NONE) },
    onQuitApp: () -> Unit = {},
    onKeepPlayingInBackground: () -> Unit = {},
    shortcutDestination: TopDestination? = null,
    shortcutBrowserMode: BrowserMode = BrowserMode.LOCAL,
    onShortcutConsumed: () -> Unit = {},
    loadCustomLyricsText: (String) -> String = { "" },
    modifier: Modifier = Modifier
) {
    var selectedDest by rememberSaveable { mutableStateOf(TopDestination.VIDEOS) }
    var isFloatingVideoVisible by rememberSaveable { mutableStateOf(false) }
    var showQuitDialog by remember { mutableStateOf(false) }
    var requestedBrowserMode by remember { mutableStateOf(BrowserMode.LOCAL) }
    val useRail = widthSizeClass != WindowWidthSizeClass.Compact
    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded

    LaunchedEffect(shortcutDestination, shortcutBrowserMode) {
        if (shortcutDestination != null) {
            selectedDest = shortcutDestination
            requestedBrowserMode = shortcutBrowserMode
            onShortcutConsumed()
        }
    }

    LaunchedEffect(activeOverlay, videoUiState.inPipMode) {
        if (activeOverlay == FullScreenOverlay.VIDEO_PLAYER || videoUiState.inPipMode) {
            isFloatingVideoVisible = false
        }
    }

    val scope = rememberCoroutineScope()
    val stoppedBackMessage = stringResource(R.string.toast_playback_stopped_back_exit)

    val handlePlayerBack: () -> Unit = {
        val action = BackAndQuitPolicy.resolvePlayerBackAction(
            backBehaviorMode = libraryState.settings.backBehaviorMode,
            isPlaying = playbackState.isPlaying,
            backgroundPlayEnabled = libraryState.settings.backgroundPlayEnabled,
            playbackMode = playbackState.playbackMode
        )
        when (action) {
            PlayerBackAction.MINIMIZE_PLAYER -> {
                if (activeOverlay == FullScreenOverlay.VIDEO_PLAYER &&
                    playbackState.currentItem?.mediaType == MediaType.VIDEO &&
                    playbackState.isPlaying
                ) {
                    isFloatingVideoVisible = true
                }
                onChangeOverlay(FullScreenOverlay.NONE)
            }
            PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY -> {
                isFloatingVideoVisible = false
                onStopPlaybackAndExitPlayer()
            }
        }
    }

    if (videoUiState.inPipMode || activeOverlay == FullScreenOverlay.VIDEO_PLAYER) {
        VideoPlayerScreen(
            snapshot = playbackState,
            uiState = videoUiState,
            exoPlayerProvider = exoPlayerProvider,
            onBack = handlePlayerBack,
            onEnterPip = onEnterPip,
            onPickExternalSubtitle = onPickExternalSubtitle,
            onToggleControls = onVideoAction.onToggleControls,
            onToggleLock = onVideoAction.onToggleLock,
            onUnlockPressed = onVideoAction.onUnlockPressed,
            onOpenSheet = onVideoAction.onOpenSheet,
            onCloseSheet = onVideoAction.onCloseSheet,
            onTogglePlayPause = onVideoAction.onTogglePlayPause,
            onSeekTo = onVideoAction.onSeekTo,
            onSkipNext = onVideoAction.onSkipNext,
            onSkipPrevious = onVideoAction.onSkipPrevious,
            onDoubleTapSeek = onVideoAction.onDoubleTapSeek,
            onBrightnessUpdate = onVideoAction.onBrightnessUpdate,
            onVolumeUpdate = onVideoAction.onVolumeUpdate,
            onScrubUpdate = onVideoAction.onScrubUpdate,
            onScrubCommit = onVideoAction.onScrubCommit,
            onClearGestures = onVideoAction.onClearGestures,
            onPinchZoom = onVideoAction.onPinchZoom,
            onSetDecoderMode = onVideoAction.onSetDecoderMode,
            onSetAspectRatio = onVideoAction.onSetAspectRatio,
            onSetOrientation = onVideoAction.onSetOrientation,
            onToggleBackgroundAudio = onVideoAction.onToggleBackgroundAudio,
            onSetSpeed = onVideoAction.onSetSpeed,
            onSetPitchCorrection = onVideoAction.onSetPitchCorrection,
            onStepFrame = onVideoAction.onStepFrame,
            onSetAbPointA = onVideoAction.onSetAbPointA,
            onSetAbPointB = onVideoAction.onSetAbPointB,
            onClearAbLoop = onVideoAction.onClearAbLoop,
            onSelectAudioTrack = onVideoAction.onSelectAudioTrack,
            onSetAudioDelay = onVideoAction.onSetAudioDelay,
            onSelectSubtitleTrack = onVideoAction.onSelectSubtitleTrack,
            onSetSubtitleDelay = onVideoAction.onSetSubtitleDelay,
            onUpdateSubtitleStyle = onVideoAction.onUpdateSubtitleStyle,
            onUpdateDsp = onVideoAction.onUpdateDsp,
            onSelectEqPreset = onVideoAction.onSelectEqPreset,
            onUpdateEqBand = onVideoAction.onUpdateEqBand,
            onHoldSpeedBoost = onVideoAction.onHoldSpeedBoost,
            onSkipIntro = onVideoAction.onSkipIntro,
            onCaptureScreenshot = onVideoAction.onCaptureScreenshot,
            onToggleStatsForNerds = onVideoAction.onToggleStatsForNerds,
            onToggleRemainingTime = onVideoAction.onToggleRemainingTime,
            onQuickToggleDecoder = onVideoAction.onQuickToggleDecoder,
            onCycleAspectRatio = onVideoAction.onCycleAspectRatio,
            onAddBookmark = onVideoAction.onAddBookmark,
            onDeleteBookmark = onVideoAction.onDeleteBookmark,
            onJumpToBookmark = onVideoAction.onJumpToBookmark,
            onSetVolumeBoost = onVideoAction.onSetVolumeBoost,
            onSelectPicturePreset = onVideoAction.onSelectPicturePreset,
            onUpdateVideoTransform = onVideoAction.onUpdateVideoTransform,
            onToggleMirror = onVideoAction.onToggleMirror,
            onToggleFlip = onVideoAction.onToggleFlip,
            onRotate90 = onVideoAction.onRotate90,
            onResetTransform = onVideoAction.onResetTransform,
            onPickSecondarySubtitle = onPickSecondarySubtitle,
            onClearSecondarySubtitle = onVideoAction.onClearSecondarySubtitle,
            onSetSecondarySubtitleDelay = onVideoAction.onSetSecondarySubtitleDelay,
            onAutoSyncSubtitle = onVideoAction.onAutoSyncSubtitle,
            onJumpToChapter = onVideoAction.onJumpToChapter,
            onSaveSeriesSkipRule = onVideoAction.onSaveSeriesSkipRule,
            onPlayUpNextNow = onVideoAction.onPlayUpNextNow,
            onDismissUpNext = onVideoAction.onDismissUpNext,
            onExportAbClip = onVideoAction.onExportAbClip,
            onKidsLongUnlock = onVideoAction.onKidsLongUnlock,
            onMinimizeToFloating = {
                isFloatingVideoVisible = true
                onChangeOverlay(FullScreenOverlay.NONE)
            },
            onSaveDspForRoute = onLibraryAction.onSaveDspForRoute,
            modifier = modifier
        )
        return
    }

    if (activeOverlay == FullScreenOverlay.AUDIO_PLAYER) {
        val currentId = playbackState.currentItem?.id
        val customLyrics = remember(currentId) {
            if (currentId != null) loadCustomLyricsText(currentId) else ""
        }
        AudioPlayerScreen(
            snapshot = playbackState,
            artworkBitmap = currentArtwork,
            spectrumBands = spectrumBands,
            onBack = handlePlayerBack,
            onTogglePlayPause = onVideoAction.onTogglePlayPause,
            onSeekTo = onVideoAction.onSeekTo,
            onSkipNext = onVideoAction.onSkipNext,
            onSkipPrevious = onVideoAction.onSkipPrevious,
            onToggleShuffle = onLibraryAction.onToggleShuffle,
            onCycleRepeat = onLibraryAction.onCycleRepeat,
            onToggleFavorite = onLibraryAction.onToggleFavorite,
            onUpdateDsp = onVideoAction.onUpdateDsp,
            onSelectEqPreset = onVideoAction.onSelectEqPreset,
            onUpdateEqBand = onVideoAction.onUpdateEqBand,
            onStartSleepTimer = onLibraryAction.onStartSleepTimer,
            onCancelSleepTimer = onLibraryAction.onCancelSleepTimer,
            onCycleSpeed = onLibraryAction.onCycleSpeed,
            onOpenQueue = {
                selectedDest = TopDestination.QUEUE
                onChangeOverlay(FullScreenOverlay.NONE)
            },
            onToggleAudiobookMode = onLibraryAction.onToggleAudiobookMode,
            onSaveDspForRoute = onLibraryAction.onSaveDspForRoute,
            onPickCustomArtwork = onPickCustomArtwork,
            pendingPickedArtworkUri = pendingPickedArtworkUri,
            onSaveMetadata = { item, title, artist, album, genre, year, artUri, lyrics ->
                onLibraryAction.onSaveMetadata(item, title, artist, album, genre, year, artUri, lyrics)
                onClearPendingArtwork()
            },
            initialCustomLyrics = customLyrics,
            modifier = modifier
        )
        return
    }

    // Main-Screen 3-Step Back hierarchy:
    // Tap 2 (while media is playing/minimized) -> stop media completely & clear session.
    // Tap 3 (or no media playing) -> prompt "Exit ApexMedia?" (Back on dialog also exits cleanly).
    BackHandler {
        when (
            BackAndQuitPolicy.resolveMainScreenBackAction(
                isQuitDialogOpen = showQuitDialog,
                isFloatingVideoVisible = isFloatingVideoVisible,
                isPlaying = playbackState.isPlaying,
                hasActiveMediaSession = playbackState.currentItem != null
            )
        ) {
            MainScreenBackAction.EXIT_APP_IMMEDIATELY -> {
                showQuitDialog = false
                onQuitApp()
            }
            MainScreenBackAction.STOP_MEDIA_COMPLETELY -> {
                isFloatingVideoVisible = false
                onStopPlaybackAndExitPlayer()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(stoppedBackMessage, duration = SnackbarDuration.Short)
                }
            }
            MainScreenBackAction.SHOW_QUIT_CONFIRMATION -> {
                showQuitDialog = true
            }
        }
    }

    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column {
                        AnimatedVisibility(
                            visible = playbackState.currentItem != null,
                            enter = slideInVertically(tween(200)) { it / 2 } + fadeIn(tween(180)),
                            exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140))
                        ) {
                            MiniPlayerBar(
                                snapshot = playbackState,
                                metadataExtractor = metadataExtractor,
                                onClick = {
                                    val type = playbackState.currentItem?.mediaType
                                    onChangeOverlay(
                                        if (type == MediaType.VIDEO) FullScreenOverlay.VIDEO_PLAYER
                                        else FullScreenOverlay.AUDIO_PLAYER
                                    )
                                },
                                onTogglePlayPause = onVideoAction.onTogglePlayPause,
                                onSkipNext = onVideoAction.onSkipNext,
                                onSkipPrevious = onVideoAction.onSkipPrevious,
                                onClose = {
                                    isFloatingVideoVisible = false
                                    onStopPlaybackAndExitPlayer()
                                }
                            )
                        }
                        NavigationBar(modifier = Modifier.testTag("bottom_nav_bar")) {
                            TopDestination.entries.forEach { dest ->
                                val localizedLabel = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selectedDest == dest,
                                    onClick = { selectedDest = dest },
                                    icon = { Icon(dest.icon, contentDescription = localizedLabel) },
                                    label = { Text(localizedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_${dest.name}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.testTag("adaptive_nav_rail")) {
                        TopDestination.entries.forEach { dest ->
                            val localizedLabel = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selectedDest == dest,
                                onClick = { selectedDest = dest },
                                icon = { Icon(dest.icon, contentDescription = localizedLabel) },
                                label = { Text(localizedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("rail_${dest.name}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = selectedDest,
                        animationSpec = tween(durationMillis = 170),
                        label = "destination_crossfade"
                    ) { dest ->
                        when (dest) {
                            TopDestination.VIDEOS -> VideosLibraryScreen(
                                uiState = libraryState,
                                isExpanded = isExpanded,
                                metadataExtractor = metadataExtractor,
                                onSearchChanged = onLibraryAction.onSearchChanged,
                                onSortChanged = onLibraryAction.onSortChanged,
                                onToggleGridMode = onLibraryAction.onToggleVideoGridMode,
                                onToggleSeriesGroupedView = onLibraryAction.onToggleSeriesGroupedView,
                                onPlaySmartPlaylist = onLibraryAction.onPlaySmartPlaylist,
                                onSync = onLibraryAction.onSync,
                                onPlayItem = onLibraryAction.onPlayItem,
                                onPlayNext = onLibraryAction.onPlayNext,
                                onAddToQueue = onLibraryAction.onAddToQueue,
                                onToggleFavorite = onLibraryAction.onToggleFavorite,
                                onOpenNetworkStream = onLibraryAction.onOpenNetworkStream,
                                onSaveStream = onLibraryAction.onSaveStream,
                                onDeleteSavedStream = onLibraryAction.onDeleteSavedStream
                            )

                            TopDestination.MUSIC -> MusicLibraryScreen(
                                uiState = libraryState,
                                metadataExtractor = metadataExtractor,
                                onTabSelected = onLibraryAction.onMusicTabSelected,
                                onSearchChanged = onLibraryAction.onSearchChanged,
                                onPlayItem = onLibraryAction.onPlayItem,
                                onPlayNext = onLibraryAction.onPlayNext,
                                onAddToQueue = onLibraryAction.onAddToQueue,
                                onToggleFavorite = onLibraryAction.onToggleFavorite,
                                onCreatePlaylist = onLibraryAction.onCreatePlaylist,
                                onDeletePlaylist = onLibraryAction.onDeletePlaylist,
                                onAddTrackToPlaylist = onLibraryAction.onAddTrackToPlaylist,
                                onPlayPlaylist = onLibraryAction.onPlayPlaylist
                            )

                            TopDestination.FOLDERS -> FileBrowserScreen(
                                uiState = libraryState,
                                initialMode = requestedBrowserMode,
                                onPickSafFolder = onPickSafFolder,
                                onOpenFolder = onLibraryAction.onOpenFolder,
                                onFilterSelected = onLibraryAction.onBrowserFilterSelected,
                                onToggleHiddenFiles = onLibraryAction.onShowHiddenFilesChanged,
                                onToggleSelection = onLibraryAction.onToggleSelection,
                                onClearSelection = onLibraryAction.onClearSelection,
                                onPlayItem = onLibraryAction.onPlayItem,
                                onRenameItem = onLibraryAction.onRenameItem,
                                onDeleteItems = onLibraryAction.onDeleteItems,
                                onShareItems = onLibraryAction.onShareItems,
                                onLockInVault = onLibraryAction.onLockInVault,
                                onRemoveFromVault = onLibraryAction.onRemoveFromVault,
                                onSetVaultUnlocked = onLibraryAction.onSetVaultUnlocked,
                                onSetVaultPin = onLibraryAction.onSetVaultPin,
                                onVerifyVaultPin = onLibraryAction.onVerifyVaultPin,
                                onAddNetworkShare = onLibraryAction.onAddNetworkShare,
                                onDeleteNetworkShare = onLibraryAction.onDeleteNetworkShare,
                                onBrowseNetworkShare = onLibraryAction.onBrowseNetworkShare,
                                onCloseLanBrowser = onLibraryAction.onCloseLanBrowser,
                                onPlayRemoteEntry = onLibraryAction.onPlayRemoteEntry,
                                onToggleWifiDrop = onLibraryAction.onToggleWifiDrop,
                                onApproveWifiUpload = onLibraryAction.onApproveWifiUpload,
                                onRejectWifiUpload = onLibraryAction.onRejectWifiUpload
                            )

                            TopDestination.QUEUE -> QueueAndHistoryScreen(
                                snapshot = playbackState,
                                history = libraryState.history,
                                onPlayQueueIndex = onLibraryAction.onPlayQueueIndex,
                                onMoveQueueItem = onLibraryAction.onMoveQueueItem,
                                onRemoveQueueItem = onLibraryAction.onRemoveQueueItem,
                                onToggleShuffle = onLibraryAction.onToggleShuffle,
                                onCycleRepeat = onLibraryAction.onCycleRepeat,
                                onSaveQueueAsPlaylist = onLibraryAction.onSaveQueueAsPlaylist,
                                onClearHistory = onLibraryAction.onClearHistory
                            )

                            TopDestination.SETTINGS -> SettingsScreen(
                                settings = libraryState.settings,
                                safRoots = libraryState.safRoots,
                                deviceDspProfiles = libraryState.deviceDspProfiles,
                                selfUpdateState = libraryState.selfUpdateState,
                                thumbnailCacheBytes = libraryState.thumbnailCacheBytes,
                                thumbnailCacheFiles = libraryState.thumbnailCacheFiles,
                                onOfflineOnlyChanged = onLibraryAction.onOfflineOnlyChanged,
                                onDefaultDecoderChanged = onLibraryAction.onDefaultDecoderChanged,
                                onDoubleTapSeekChanged = onLibraryAction.onDoubleTapSeekChanged,
                                onResumeOnConnectChanged = onLibraryAction.onResumeOnConnectChanged,
                                onShowHiddenFilesChanged = onLibraryAction.onShowHiddenFilesChanged,
                                onAutoResumeVideosChanged = onLibraryAction.onAutoResumeVideosChanged,
                                onGaplessPlaybackChanged = onLibraryAction.onGaplessPlaybackChanged,
                                onKeepScreenOnChanged = onLibraryAction.onKeepScreenOnChanged,
                                onRemoveSafRoot = onLibraryAction.onRemoveSafRoot,
                                onRescanLibrary = onLibraryAction.onSync,
                                onThemePresetChanged = onLibraryAction.onThemePresetChanged,
                                onGlassOpacityChanged = onLibraryAction.onGlassOpacityChanged,
                                onCompactDensityChanged = onLibraryAction.onCompactDensityChanged,
                                onGestureHudConfigChanged = onLibraryAction.onGestureHudConfigChanged,
                                onAutoFrameRateMatchChanged = onLibraryAction.onAutoFrameRateMatchChanged,
                                onHardwareAudioOffloadChanged = onLibraryAction.onHardwareAudioOffloadChanged,
                                onLowBatteryGuardChanged = onLibraryAction.onLowBatteryGuardChanged,
                                onAudiobookAutoModeChanged = onLibraryAction.onAudiobookAutoModeChanged,
                                onDeleteDeviceDspProfile = onLibraryAction.onDeleteDeviceDspProfile,
                                onExportBackup = onExportBackup,
                                onRestoreBackup = onRestoreBackup,
                                onGithubRepoChanged = onLibraryAction.onGithubRepoChanged,
                                onUpdateChannelChanged = onLibraryAction.onUpdateChannelChanged,
                                onCheckForUpdate = onLibraryAction.onCheckForUpdate,
                                onDownloadAndInstallUpdate = onLibraryAction.onDownloadAndInstallUpdate,
                                onInstallReadyApk = onLibraryAction.onInstallReadyApk,
                                onBackgroundPlayChanged = onLibraryAction.onBackgroundPlayChanged,
                                onBackBehaviorChanged = onLibraryAction.onBackBehaviorChanged,
                                onAppLanguageChanged = onLibraryAction.onAppLanguageChanged,
                                onVaultAutoLockMinutesChanged = onLibraryAction.onVaultAutoLockMinutesChanged,
                                onWifiDropAutoStopMinutesChanged = onLibraryAction.onWifiDropAutoStopMinutesChanged,
                                onClearThumbnailCache = onLibraryAction.onClearThumbnailCache,
                                onExportDiagnostics = onExportDiagnostics
                            )
                        }
                    }

                    if (useRail) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = playbackState.currentItem != null,
                            enter = slideInVertically(tween(200)) { it / 2 } + fadeIn(tween(180)),
                            exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp)
                        ) {
                            MiniPlayerBar(
                                snapshot = playbackState,
                                metadataExtractor = metadataExtractor,
                                onClick = {
                                    val type = playbackState.currentItem?.mediaType
                                    onChangeOverlay(
                                        if (type == MediaType.VIDEO) FullScreenOverlay.VIDEO_PLAYER
                                        else FullScreenOverlay.AUDIO_PLAYER
                                    )
                                },
                                onTogglePlayPause = onVideoAction.onTogglePlayPause,
                                onSkipNext = onVideoAction.onSkipNext,
                                onSkipPrevious = onVideoAction.onSkipPrevious,
                                onClose = {
                                    isFloatingVideoVisible = false
                                    onStopPlaybackAndExitPlayer()
                                }
                            )
                        }
                    }
                }

                if (isExpanded && selectedDest != TopDestination.QUEUE) {
                    VerticalDivider()
                    QueueAndHistoryScreen(
                        snapshot = playbackState,
                        history = libraryState.history,
                        onPlayQueueIndex = onLibraryAction.onPlayQueueIndex,
                        onMoveQueueItem = onLibraryAction.onMoveQueueItem,
                        onRemoveQueueItem = onLibraryAction.onRemoveQueueItem,
                        onToggleShuffle = onLibraryAction.onToggleShuffle,
                        onCycleRepeat = onLibraryAction.onCycleRepeat,
                        onSaveQueueAsPlaylist = onLibraryAction.onSaveQueueAsPlaylist,
                        onClearHistory = onLibraryAction.onClearHistory,
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .testTag("tablet_split_queue_pane")
                    )
                }
            }
        }

        // Draggable Edge-Snapping Floating In-App Mini Video Window
        AnimatedVisibility(
            visible = isFloatingVideoVisible && playbackState.currentItem?.mediaType == MediaType.VIDEO,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.88f),
            exit = fadeOut(tween(140)) + scaleOut(tween(150), targetScale = 0.88f)
        ) {
            FloatingMiniVideoWindow(
                snapshot = playbackState,
                exoPlayerProvider = exoPlayerProvider,
                containerSize = rootSize,
                onExpand = {
                    isFloatingVideoVisible = false
                    onChangeOverlay(FullScreenOverlay.VIDEO_PLAYER)
                },
                onTogglePlayPause = onVideoAction.onTogglePlayPause,
                onClose = {
                    isFloatingVideoVisible = false
                    onStopPlaybackAndExitPlayer()
                }
            )
        }
    }

    // First-Run Onboarding (shown cleanly once until user finishes or skips)
    if (!libraryState.settings.hasCompletedOnboarding) {
        FirstRunOnboardingDialog(
            onRequestPermissions = onRequestPermissions,
            onComplete = {
                onLibraryAction.onCompleteOnboarding()
                onRequestPermissions()
            }
        )
    }

    // Main-Screen "Quit ApexMedia?" Dialog with optional Keep Playing + Active Transfer Warning
    if (showQuitDialog) {
        val quitState = BackAndQuitPolicy.buildQuitDialogState(
            isPlaying = playbackState.isPlaying,
            backgroundPlayEnabled = libraryState.settings.backgroundPlayEnabled,
            playbackMode = playbackState.playbackMode,
            isWifiDropRunning = libraryState.wifiDropState.isRunning,
            pendingWifiUploads = libraryState.wifiDropState.pendingUploads.size,
            isUpdateDownloading = libraryState.selfUpdateState is SelfUpdateState.Downloading
        )
        QuitApexMediaDialog(
            quitState = quitState,
            onQuit = {
                showQuitDialog = false
                onQuitApp()
            },
            onKeepPlaying = {
                showQuitDialog = false
                onKeepPlayingInBackground()
            },
            onCancel = { showQuitDialog = false }
        )
    }

    // Encrypted Backup Restore Passphrase Prompt
    pendingEncryptedRestoreUri?.let { restoreUri ->
        var pass by remember(restoreUri) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissBackupRestorePassphrase,
            title = { Text(stringResource(R.string.backup_decrypt_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(stringResource(R.string.backup_passphrase_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.testTag("backup_decrypt_passphrase_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = pass.isNotEmpty(),
                    onClick = { onSubmitBackupRestorePassphrase(restoreUri, pass) }
                ) { Text(stringResource(R.string.action_unlock)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissBackupRestorePassphrase) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
fun QuitApexMediaDialog(
    quitState: QuitDialogState,
    onQuit: () -> Unit,
    onKeepPlaying: () -> Unit,
    onCancel: () -> Unit
) {
    // Pressing Back while the confirmation box is displayed triggers onDismissRequest -> onQuit()
    // so Back on the confirmation box exits cleanly, while tapping "Stay" stays in the app.
    AlertDialog(
        onDismissRequest = onQuit,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        ),
        modifier = Modifier.testTag("quit_apex_dialog"),
        title = { Text(stringResource(R.string.quit_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.quit_dialog_message), style = MaterialTheme.typography.bodyMedium)
                quitState.transferWarningDetail?.let { detail ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberHighlight.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberHighlight.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("quit_transfer_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = stringResource(R.string.cd_warning),
                                tint = AmberHighlight,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                stringResource(R.string.quit_dialog_transfer_warning, detail),
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberHighlight
                            )
                        }
                    }
                }
                if (quitState.showKeepPlayingOption) {
                    OutlinedButton(
                        onClick = onKeepPlaying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quit_keep_playing_btn")
                    ) {
                        Text(stringResource(R.string.quit_action_keep_playing))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onQuit,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("quit_confirm_btn")
            ) {
                Text(stringResource(R.string.quit_action_quit))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("quit_cancel_btn")
            ) {
                Text(stringResource(R.string.quit_action_stay))
            }
        }
    )
}

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun FloatingMiniVideoWindow(
    snapshot: PlaybackSnapshot,
    exoPlayerProvider: () -> ExoPlayer,
    containerSize: IntSize,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    val widthPx = with(density) { 196.dp.toPx() }
    val heightPx = with(density) { 112.dp.toPx() }
    val marginPx = with(density) { 14.dp.toPx() }

    val maxX = (containerSize.width - widthPx - marginPx).coerceAtLeast(marginPx)
    val maxY = (containerSize.height - heightPx - marginPx * 6f).coerceAtLeast(marginPx)

    var targetX by remember { mutableFloatStateOf(maxX) }
    var targetY by remember { mutableFloatStateOf(marginPx * 4f) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(containerSize) {
        if (containerSize.width > 0 && !isDragging) {
            targetX = targetX.coerceIn(marginPx, maxX)
            targetY = targetY.coerceIn(marginPx, maxY)
        }
    }

    val animatedX by animateFloatAsState(
        targetValue = targetX.coerceIn(marginPx, maxX),
        animationSpec = if (isDragging) spring(stiffness = Spring.StiffnessHigh) else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floating_x"
    )
    val animatedY by animateFloatAsState(
        targetValue = targetY.coerceIn(marginPx, maxY),
        animationSpec = if (isDragging) spring(stiffness = Spring.StiffnessHigh) else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floating_y"
    )

    Surface(
        modifier = Modifier
            .offset {
                IntOffset(animatedX.roundToInt(), animatedY.roundToInt())
            }
            .size(width = 196.dp, height = 112.dp)
            .pointerInput(containerSize) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragCancel = {
                        isDragging = false
                        val midX = (marginPx + maxX) / 2f
                        targetX = if (targetX < midX) marginPx else maxX
                    },
                    onDragEnd = {
                        isDragging = false
                        val midX = (marginPx + maxX) / 2f
                        targetX = if (targetX < midX) marginPx else maxX
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        targetX = (targetX + dragAmount.x).coerceIn(marginPx, maxX)
                        targetY = (targetY + dragAmount.y).coerceIn(marginPx, maxY)
                    }
                )
            }
            .clickable(onClick = onExpand)
            .testTag("floating_mini_video"),
        shape = RoundedCornerShape(14.dp),
        color = Color.Black,
        border = BorderStroke(1.dp, GlassBorder),
        shadowElevation = 12.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        player = exoPlayerProvider()
                    }
                },
                update = { view ->
                    val current = exoPlayerProvider()
                    if (view.player !== current) {
                        view.player = current
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(999.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onExpand, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.OpenInFull, contentDescription = "Expand Video", tint = Color.White, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close Floating Video", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
            ) {
                Icon(
                    imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (snapshot.isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                    tint = SkyAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    snapshot: PlaybackSnapshot,
    metadataExtractor: MediaMetadataExtractor?,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPrevious: () -> Unit = {},
    onClose: () -> Unit = {}
) {
    val item = snapshot.currentItem ?: return
    val progress = if (snapshot.durationMs > 0L) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .pointerInput(item.id) {
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragEnd = {
                        if (abs(dragY) > abs(dragX) && dragY < -42f) {
                            onClick()
                        } else if (abs(dragX) > abs(dragY) && dragX < -64f) {
                            onSkipNext()
                        } else if (abs(dragX) > abs(dragY) && dragX > 64f) {
                            onSkipPrevious()
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { _, dragAmount ->
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    }
                )
            }
            .clickable(onClick = onClick)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, GlassBorder),
        tonalElevation = 8.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AsyncMediaThumbnail(
                    item = item,
                    metadataExtractor = metadataExtractor,
                    cornerRadius = 10.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (item.mediaType == MediaType.VIDEO) item.folderName else item.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (snapshot.isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                        tint = SkyAccent
                    )
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.action_next))
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("mini_player_close_btn")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = SkyAccent,
                trackColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
            )
        }
    }
}

data class LibraryCallbacks(
    val onSearchChanged: (String) -> Unit,
    val onSortChanged: (com.apexmedia.player.core.model.SortOrder) -> Unit,
    val onSync: () -> Unit,
    val onPlayItem: (MediaItem, List<MediaItem>) -> Unit,
    val onPlayNext: (MediaItem) -> Unit,
    val onAddToQueue: (MediaItem) -> Unit,
    val onToggleFavorite: (String) -> Unit,
    val onOpenNetworkStream: (String, String?) -> Unit,
    val onMusicTabSelected: (com.apexmedia.player.feature.library.MusicTab) -> Unit,
    val onCreatePlaylist: (String) -> Unit,
    val onDeletePlaylist: (Long) -> Unit,
    val onAddTrackToPlaylist: (Long, String) -> Unit,
    val onPlayPlaylist: (Long) -> Unit,
    val onOpenFolder: (String?) -> Unit,
    val onBrowserFilterSelected: (com.apexmedia.player.feature.library.BrowserFilter) -> Unit,
    val onToggleSelection: (String) -> Unit,
    val onClearSelection: () -> Unit,
    val onRenameItem: (MediaItem, String) -> Unit,
    val onDeleteItems: (List<MediaItem>) -> Unit,
    val onShareItems: (List<MediaItem>) -> Unit,
    val onPlayQueueIndex: (Int) -> Unit,
    val onMoveQueueItem: (Int, Int) -> Unit,
    val onRemoveQueueItem: (Int) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onSaveQueueAsPlaylist: (String) -> Unit,
    val onClearHistory: () -> Unit,
    val onStartSleepTimer: (Int, Boolean) -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onCycleSpeed: () -> Unit,
    val onOfflineOnlyChanged: (Boolean) -> Unit,
    val onDefaultDecoderChanged: (com.apexmedia.player.core.model.DecoderMode) -> Unit,
    val onDoubleTapSeekChanged: (Int) -> Unit,
    val onResumeOnConnectChanged: (Boolean) -> Unit,
    val onShowHiddenFilesChanged: (Boolean) -> Unit,
    val onAutoResumeVideosChanged: (Boolean) -> Unit,
    val onGaplessPlaybackChanged: (Boolean) -> Unit,
    val onKeepScreenOnChanged: (Boolean) -> Unit,
    val onRemoveSafRoot: (String) -> Unit,
    val onToggleVideoGridMode: () -> Unit = {},
    val onToggleSeriesGroupedView: () -> Unit = {},
    val onPlaySmartPlaylist: (SmartPlaylistKind) -> Unit = {},
    val onSaveStream: (String, String) -> Unit = { _, _ -> },
    val onDeleteSavedStream: (Long) -> Unit = {},
    val onToggleAudiobookMode: () -> Unit = {},
    val onSaveDspForRoute: (AudioOutputRoute) -> Unit = {},
    val onDeleteDeviceDspProfile: (AudioOutputRoute) -> Unit = {},
    val onSaveMetadata: (MediaItem, String, String, String, String, Int, Uri?, String?) -> Unit = { _, _, _, _, _, _, _, _ -> },
    val onLockInVault: (String, Boolean, String) -> Unit = { _, _, _ -> },
    val onRemoveFromVault: (String) -> Unit = {},
    val onSetVaultUnlocked: (Boolean) -> Unit = {},
    val onSetVaultPin: (String) -> Unit = {},
    val onVerifyVaultPin: (String) -> Boolean = { false },
    val onAddNetworkShare: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    val onDeleteNetworkShare: (Long) -> Unit = {},
    val onBrowseNetworkShare: (NetworkShare, String, String) -> Unit = { _, _, _ -> },
    val onCloseLanBrowser: () -> Unit = {},
    val onPlayRemoteEntry: (RemoteBrowseEntry) -> Unit = {},
    val onToggleWifiDrop: () -> Unit = {},
    val onApproveWifiUpload: (String) -> Unit = {},
    val onRejectWifiUpload: (String) -> Unit = {},
    val onThemePresetChanged: (ThemePreset) -> Unit = {},
    val onGlassOpacityChanged: (Float) -> Unit = {},
    val onCompactDensityChanged: (Boolean) -> Unit = {},
    val onGestureHudConfigChanged: (GestureHudConfig) -> Unit = {},
    val onAutoFrameRateMatchChanged: (Boolean) -> Unit = {},
    val onHardwareAudioOffloadChanged: (Boolean) -> Unit = {},
    val onLowBatteryGuardChanged: (Boolean) -> Unit = {},
    val onAudiobookAutoModeChanged: (Boolean) -> Unit = {},
    val onGithubRepoChanged: (String) -> Unit = {},
    val onUpdateChannelChanged: (UpdateChannel) -> Unit = {},
    val onCheckForUpdate: () -> Unit = {},
    val onDownloadAndInstallUpdate: (AvailableRelease, Boolean) -> Unit = { _, _ -> },
    val onInstallReadyApk: (File) -> Unit = {},
    val onBackgroundPlayChanged: (Boolean) -> Unit = {},
    val onBackBehaviorChanged: (BackBehaviorMode) -> Unit = {},
    val onAppLanguageChanged: (AppLanguage) -> Unit = {},
    val onVaultAutoLockMinutesChanged: (Int) -> Unit = {},
    val onWifiDropAutoStopMinutesChanged: (Int) -> Unit = {},
    val onClearThumbnailCache: () -> Unit = {},
    val onCompleteOnboarding: () -> Unit = {}
)

data class VideoCallbacks(
    val onToggleControls: () -> Unit,
    val onToggleLock: () -> Unit,
    val onUnlockPressed: () -> Unit,
    val onOpenSheet: (PlayerSheet) -> Unit,
    val onCloseSheet: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onSkipNext: () -> Unit,
    val onSkipPrevious: () -> Unit,
    val onDoubleTapSeek: (Boolean) -> Unit,
    val onBrightnessUpdate: (Int) -> Unit,
    val onVolumeUpdate: (Int) -> Unit,
    val onScrubUpdate: (Long, Long) -> Unit,
    val onScrubCommit: (Long) -> Unit,
    val onClearGestures: () -> Unit,
    val onPinchZoom: (Float, Float, Float, Float, Float) -> Unit,
    val onSetDecoderMode: (com.apexmedia.player.core.model.DecoderMode) -> Unit,
    val onSetAspectRatio: (com.apexmedia.player.core.model.AspectRatioMode) -> Unit,
    val onSetOrientation: (com.apexmedia.player.core.model.OrientationMode) -> Unit,
    val onToggleBackgroundAudio: () -> Unit,
    val onSetSpeed: (Float) -> Unit,
    val onSetPitchCorrection: (Boolean) -> Unit,
    val onStepFrame: (Boolean) -> Unit,
    val onSetAbPointA: () -> Unit,
    val onSetAbPointB: () -> Unit,
    val onClearAbLoop: () -> Unit,
    val onSelectAudioTrack: (String) -> Unit,
    val onSetAudioDelay: (Long) -> Unit,
    val onSelectSubtitleTrack: (String?) -> Unit,
    val onSetSubtitleDelay: (Long) -> Unit,
    val onUpdateSubtitleStyle: (com.apexmedia.player.core.model.SubtitleStyle) -> Unit,
    val onUpdateDsp: (com.apexmedia.player.core.model.DspConfig) -> Unit,
    val onSelectEqPreset: (com.apexmedia.player.core.model.EqPreset) -> Unit,
    val onUpdateEqBand: (Int, Float) -> Unit,
    val onHoldSpeedBoost: (Boolean) -> Unit = {},
    val onSkipIntro: () -> Unit = {},
    val onCaptureScreenshot: () -> Unit = {},
    val onToggleStatsForNerds: () -> Unit = {},
    val onToggleRemainingTime: () -> Unit = {},
    val onQuickToggleDecoder: () -> Unit = {},
    val onCycleAspectRatio: () -> Unit = {},
    val onAddBookmark: (String) -> Unit = {},
    val onDeleteBookmark: (Long) -> Unit = {},
    val onJumpToBookmark: (MediaBookmark) -> Unit = {},
    val onSetVolumeBoost: (Int) -> Unit = {},
    val onSelectPicturePreset: (VideoPicturePreset) -> Unit = {},
    val onUpdateVideoTransform: (VideoTransformState) -> Unit = {},
    val onToggleMirror: () -> Unit = {},
    val onToggleFlip: () -> Unit = {},
    val onRotate90: () -> Unit = {},
    val onResetTransform: () -> Unit = {},
    val onClearSecondarySubtitle: () -> Unit = {},
    val onSetSecondarySubtitleDelay: (Long) -> Unit = {},
    val onAutoSyncSubtitle: (Int) -> Unit = {},
    val onJumpToChapter: (MediaChapter) -> Unit = {},
    val onSaveSeriesSkipRule: (Int, Int, Boolean) -> Unit = { _, _, _ -> },
    val onPlayUpNextNow: () -> Unit = {},
    val onDismissUpNext: () -> Unit = {},
    val onExportAbClip: (Boolean) -> Unit = {},
    val onKidsLongUnlock: () -> Unit = {}
)
