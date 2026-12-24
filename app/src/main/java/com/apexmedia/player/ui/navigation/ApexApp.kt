package com.apexmedia.player.ui.navigation

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.VideoPicturePreset
import com.apexmedia.player.core.model.VideoTransformState
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.feature.audio.AudioPlayerScreen
import com.apexmedia.player.feature.browser.FileBrowserScreen
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.library.MusicLibraryScreen
import com.apexmedia.player.feature.library.VideosLibraryScreen
import com.apexmedia.player.feature.queue.QueueAndHistoryScreen
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.feature.video.PlayerSheet
import com.apexmedia.player.feature.video.VideoPlayerScreen
import com.apexmedia.player.feature.video.VideoPlayerUiState
import com.apexmedia.player.ui.components.AsyncMediaThumbnail
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.SkyAccent

enum class TopDestination(val label: String, val icon: ImageVector) {
    VIDEOS("Videos", Icons.Default.Movie),
    MUSIC("Music", Icons.Default.MusicNote),
    FOLDERS("Folders", Icons.Default.Folder),
    QUEUE("Queue", Icons.AutoMirrored.Filled.QueueMusic),
    SETTINGS("Settings", Icons.Default.Settings)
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
    modifier: Modifier = Modifier
) {
    var selectedDest by rememberSaveable { mutableStateOf(TopDestination.VIDEOS) }
    val useRail = widthSizeClass != WindowWidthSizeClass.Compact
    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded

    if (videoUiState.inPipMode || activeOverlay == FullScreenOverlay.VIDEO_PLAYER) {
        VideoPlayerScreen(
            snapshot = playbackState,
            uiState = videoUiState,
            exoPlayerProvider = exoPlayerProvider,
            onBack = { onChangeOverlay(FullScreenOverlay.NONE) },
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
            modifier = modifier
        )
        return
    }

    if (activeOverlay == FullScreenOverlay.AUDIO_PLAYER) {
        AudioPlayerScreen(
            snapshot = playbackState,
            artworkBitmap = currentArtwork,
            spectrumBands = spectrumBands,
            onBack = { onChangeOverlay(FullScreenOverlay.NONE) },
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
            modifier = modifier
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useRail) {
                Column {
                    if (playbackState.currentItem != null) {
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
                            onSkipNext = onVideoAction.onSkipNext
                        )
                    }
                    NavigationBar(modifier = Modifier.testTag("bottom_nav_bar")) {
                        TopDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = selectedDest == dest,
                                onClick = { selectedDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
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
                        NavigationRailItem(
                            selected = selectedDest == dest,
                            onClick = { selectedDest = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag("rail_${dest.name}")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (selectedDest) {
                    TopDestination.VIDEOS -> VideosLibraryScreen(
                        uiState = libraryState,
                        isExpanded = isExpanded,
                        metadataExtractor = metadataExtractor,
                        onSearchChanged = onLibraryAction.onSearchChanged,
                        onSortChanged = onLibraryAction.onSortChanged,
                        onToggleGridMode = onLibraryAction.onToggleVideoGridMode,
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
                        onPickSafFolder = onPickSafFolder,
                        onOpenFolder = onLibraryAction.onOpenFolder,
                        onFilterSelected = onLibraryAction.onBrowserFilterSelected,
                        onToggleHiddenFiles = onLibraryAction.onShowHiddenFilesChanged,
                        onToggleSelection = onLibraryAction.onToggleSelection,
                        onClearSelection = onLibraryAction.onClearSelection,
                        onPlayItem = onLibraryAction.onPlayItem,
                        onRenameItem = onLibraryAction.onRenameItem,
                        onDeleteItems = onLibraryAction.onDeleteItems,
                        onShareItems = onLibraryAction.onShareItems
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
                        onOfflineOnlyChanged = onLibraryAction.onOfflineOnlyChanged,
                        onDefaultDecoderChanged = onLibraryAction.onDefaultDecoderChanged,
                        onDoubleTapSeekChanged = onLibraryAction.onDoubleTapSeekChanged,
                        onResumeOnConnectChanged = onLibraryAction.onResumeOnConnectChanged,
                        onShowHiddenFilesChanged = onLibraryAction.onShowHiddenFilesChanged,
                        onAutoResumeVideosChanged = onLibraryAction.onAutoResumeVideosChanged,
                        onGaplessPlaybackChanged = onLibraryAction.onGaplessPlaybackChanged,
                        onKeepScreenOnChanged = onLibraryAction.onKeepScreenOnChanged,
                        onRemoveSafRoot = onLibraryAction.onRemoveSafRoot,
                        onRescanLibrary = onLibraryAction.onSync
                    )
                }

                if (useRail && playbackState.currentItem != null) {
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
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                    )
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
}

@Composable
private fun MiniPlayerBar(
    snapshot: PlaybackSnapshot,
    metadataExtractor: MediaMetadataExtractor?,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = snapshot.currentItem ?: return
    val progress = if (snapshot.durationMs > 0L) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clickable(onClick = onClick)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, GlassBorder),
        tonalElevation = 8.dp
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                        maxLines = 1
                    )
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                        tint = SkyAccent
                    )
                }
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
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
    val onPlayItem: (com.apexmedia.player.core.model.MediaItem, List<com.apexmedia.player.core.model.MediaItem>) -> Unit,
    val onPlayNext: (com.apexmedia.player.core.model.MediaItem) -> Unit,
    val onAddToQueue: (com.apexmedia.player.core.model.MediaItem) -> Unit,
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
    val onRenameItem: (com.apexmedia.player.core.model.MediaItem, String) -> Unit,
    val onDeleteItems: (List<com.apexmedia.player.core.model.MediaItem>) -> Unit,
    val onShareItems: (List<com.apexmedia.player.core.model.MediaItem>) -> Unit,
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
    val onSaveStream: (String, String) -> Unit = { _, _ -> },
    val onDeleteSavedStream: (Long) -> Unit = {}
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
    val onResetTransform: () -> Unit = {}
)
