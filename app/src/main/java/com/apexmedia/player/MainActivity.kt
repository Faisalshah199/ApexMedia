package com.apexmedia.player

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.service.ApexMediaSessionService
import com.apexmedia.player.feature.library.LibraryEffect
import com.apexmedia.player.feature.library.LibraryViewModel
import com.apexmedia.player.feature.video.VideoPlayerViewModel
import com.apexmedia.player.ui.navigation.ApexAppShell
import com.apexmedia.player.ui.navigation.FullScreenOverlay
import com.apexmedia.player.ui.navigation.LibraryCallbacks
import com.apexmedia.player.ui.navigation.VideoCallbacks
import com.apexmedia.player.ui.theme.ApexMediaTheme
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var metadataExtractor: MediaMetadataExtractor

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val videoPlayerViewModel: VideoPlayerViewModel by viewModels()

    private val activeOverlayState = mutableStateOf(FullScreenOverlay.NONE)
    private val pendingPickedArtworkUriState = mutableStateOf<Uri?>(null)
    private val artworkRefreshNonce = mutableIntStateOf(0)
    private var pendingDeleteIds: List<String> = emptyList()
    private var sessionControllerFuture: ListenableFuture<MediaController>? = null
    private var pipReceiverRegistered = false
    private var batteryReceiverRegistered = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            libraryViewModel.syncLibrary()
        }
    }

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            val name = DocumentFile.fromTreeUri(this, uri)?.name ?: "External Folder"
            libraryViewModel.addSafFolder(uri, name)
        }
    }

    private val externalSubtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val label = DocumentFile.fromSingleUri(this, uri)?.name ?: uri.lastPathSegment ?: "External Subtitle"
            videoPlayerViewModel.loadExternalSubtitleUri(uri, label)
        }
    }

    private val secondarySubtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val label = DocumentFile.fromSingleUri(this, uri)?.name ?: uri.lastPathSegment ?: "Secondary Subtitle"
            videoPlayerViewModel.loadSecondaryExternalSubtitleUri(uri, label)
        }
    }

    private val customArtworkLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingPickedArtworkUriState.value = uri
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            libraryViewModel.exportBackupToUri(uri)
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            libraryViewModel.restoreBackupFromUri(uri)
        }
    }

    private val systemConfirmLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && pendingDeleteIds.isNotEmpty()) {
            libraryViewModel.onSystemDeleteConfirmed(pendingDeleteIds)
        }
        pendingDeleteIds = emptyList()
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> playbackController.togglePlayPause()
                ACTION_PIP_NEXT -> playbackController.skipNext()
                ACTION_PIP_PREV -> playbackController.skipPrevious()
            }
            updatePipParams()
        }
    }

    private val batteryGuardReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshLowBatteryGuardState(intent)
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        registerPipReceiver()
        registerBatteryGuardReceiver()
        bindMediaSessionService()
        requestScopedStoragePermissions()
        handleIncomingIntent(intent)

        setContent {
            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()

            ApexMediaTheme(
                preset = libraryState.settings.themePreset,
                glassOpacity = libraryState.settings.glassOpacity,
                compactDensity = libraryState.settings.compactDensity
            ) {
                val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
                val playbackState by playbackController.state.collectAsStateWithLifecycle()
                val spectrumBands by playbackController.spectrumBands.collectAsStateWithLifecycle()
                val videoUiState by videoPlayerViewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                var currentArtwork by remember { mutableStateOf<Bitmap?>(null) }

                // Extract embedded or custom offline cover art off-thread whenever current track changes
                LaunchedEffect(playbackState.currentItem?.id, artworkRefreshNonce.intValue) {
                    val item = playbackState.currentItem
                    currentArtwork = if (item != null) metadataExtractor.extractArtwork(item) else null
                }

                // Only run audio spectrum FFT when the Audio Player UI is actively visible (0% idle CPU)
                LaunchedEffect(activeOverlayState.value) {
                    playbackController.setVisualizerVisible(activeOverlayState.value == FullScreenOverlay.AUDIO_PLAYER)
                }

                // Sync orientation lock with Window/Activity
                LaunchedEffect(playbackState.orientationMode, activeOverlayState.value) {
                    applyOrientationLock(
                        if (activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER) {
                            playbackState.orientationMode
                        } else {
                            OrientationMode.AUTO
                        }
                    )
                }

                // Update PiP auto-enter & RemoteActions whenever playback state changes
                LaunchedEffect(playbackState.isPlaying, playbackState.videoWidth, playbackState.videoHeight, activeOverlayState.value) {
                    updatePipParams()
                }

                // Collect one-shot Library effects
                LaunchedEffect(Unit) {
                    libraryViewModel.effects.collect { effect ->
                        when (effect) {
                            is LibraryEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                            is LibraryEffect.RequestSystemConfirmation -> {
                                pendingDeleteIds = effect.pendingDeleteIds
                                systemConfirmLauncher.launch(IntentSenderRequest.Builder(effect.intentSender).build())
                            }
                            is LibraryEffect.LaunchShareIntent -> {
                                runCatching {
                                    startActivity(Intent.createChooser(effect.intent, "Share Media"))
                                }
                            }
                            is LibraryEffect.LaunchApkInstallIntent -> {
                                if (!packageManager.canRequestPackageInstalls()) {
                                    snackbarHostState.showSnackbar("Enable 'Install unknown apps' for ApexMedia, then tap Install APK.")
                                    runCatching {
                                        startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                Uri.parse("package:$packageName")
                                            )
                                        )
                                    }
                                } else {
                                    runCatching { startActivity(effect.intent) }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar("Installer error: ${err.localizedMessage}")
                                        }
                                }
                            }
                            LibraryEffect.OpenVideoPlayer -> activeOverlayState.value = FullScreenOverlay.VIDEO_PLAYER
                            LibraryEffect.OpenAudioPlayer -> activeOverlayState.value = FullScreenOverlay.AUDIO_PLAYER
                        }
                    }
                }

                val libraryCallbacks = remember(libraryViewModel, playbackController) {
                    LibraryCallbacks(
                        onSearchChanged = libraryViewModel::onSearchQueryChanged,
                        onSortChanged = libraryViewModel::onSortOrderSelected,
                        onSync = libraryViewModel::syncLibrary,
                        onPlayItem = libraryViewModel::playItem,
                        onPlayNext = libraryViewModel::playNext,
                        onAddToQueue = libraryViewModel::addToQueue,
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onOpenNetworkStream = libraryViewModel::playNetworkStream,
                        onMusicTabSelected = libraryViewModel::onMusicTabSelected,
                        onCreatePlaylist = { name -> libraryViewModel.createPlaylist(name) },
                        onDeletePlaylist = libraryViewModel::deletePlaylist,
                        onAddTrackToPlaylist = libraryViewModel::addTrackToPlaylist,
                        onPlayPlaylist = libraryViewModel::playPlaylist,
                        onOpenFolder = libraryViewModel::openFolder,
                        onBrowserFilterSelected = libraryViewModel::onBrowserFilterSelected,
                        onToggleSelection = libraryViewModel::toggleSelection,
                        onClearSelection = libraryViewModel::clearSelection,
                        onRenameItem = libraryViewModel::renameSelectedItem,
                        onDeleteItems = libraryViewModel::deleteSelectedItems,
                        onShareItems = libraryViewModel::shareSelectedItems,
                        onPlayQueueIndex = playbackController::playQueueIndex,
                        onMoveQueueItem = playbackController::moveQueueItem,
                        onRemoveQueueItem = playbackController::removeQueueItem,
                        onToggleShuffle = playbackController::toggleShuffle,
                        onCycleRepeat = playbackController::cycleRepeatMode,
                        onSaveQueueAsPlaylist = libraryViewModel::saveCurrentQueueAsPlaylist,
                        onClearHistory = libraryViewModel::clearHistory,
                        onStartSleepTimer = playbackController::startSleepTimer,
                        onCancelSleepTimer = playbackController::cancelSleepTimer,
                        onCycleSpeed = {
                            val next = when {
                                playbackController.state.value.playbackSpeed < 1.0f -> 1.0f
                                playbackController.state.value.playbackSpeed < 1.25f -> 1.25f
                                playbackController.state.value.playbackSpeed < 1.5f -> 1.5f
                                playbackController.state.value.playbackSpeed < 2.0f -> 2.0f
                                else -> 0.75f
                            }
                            playbackController.setPlaybackSpeed(next)
                        },
                        onOfflineOnlyChanged = libraryViewModel::setOfflineOnlyMode,
                        onDefaultDecoderChanged = libraryViewModel::setDefaultDecoderMode,
                        onDoubleTapSeekChanged = libraryViewModel::setDoubleTapSeekSeconds,
                        onResumeOnConnectChanged = libraryViewModel::setResumeOnConnect,
                        onShowHiddenFilesChanged = libraryViewModel::setShowHiddenFiles,
                        onAutoResumeVideosChanged = libraryViewModel::setAutoResumeVideos,
                        onGaplessPlaybackChanged = libraryViewModel::setGaplessPlayback,
                        onKeepScreenOnChanged = libraryViewModel::setKeepScreenOnVideo,
                        onRemoveSafRoot = libraryViewModel::removeSafFolder,
                        onToggleVideoGridMode = libraryViewModel::toggleVideoGridMode,
                        onToggleSeriesGroupedView = libraryViewModel::toggleSeriesGroupedView,
                        onPlaySmartPlaylist = libraryViewModel::playSmartPlaylist,
                        onSaveStream = libraryViewModel::saveStream,
                        onDeleteSavedStream = libraryViewModel::deleteSavedStream,
                        onToggleAudiobookMode = playbackController::toggleAudiobookMode,
                        onSaveDspForRoute = libraryViewModel::saveCurrentDspForRoute,
                        onDeleteDeviceDspProfile = libraryViewModel::deleteDspProfileForRoute,
                        onSaveMetadata = { item, title, artist, album, genre, year, artUri, lyrics ->
                            libraryViewModel.saveOfflineMetadata(item, title, artist, album, genre, year, artUri, lyrics)
                            artworkRefreshNonce.intValue += 1
                        },
                        onLockInVault = libraryViewModel::lockTargetInVault,
                        onRemoveFromVault = libraryViewModel::removeTargetFromVault,
                        onSetVaultUnlocked = libraryViewModel::setVaultUnlocked,
                        onSetVaultPin = libraryViewModel::setVaultPin,
                        onVerifyVaultPin = libraryViewModel::verifyVaultPin,
                        onAddNetworkShare = libraryViewModel::addNetworkShare,
                        onDeleteNetworkShare = libraryViewModel::deleteNetworkShare,
                        onBrowseNetworkShare = libraryViewModel::browseNetworkShare,
                        onCloseLanBrowser = libraryViewModel::closeLanBrowser,
                        onPlayRemoteEntry = libraryViewModel::playRemoteEntry,
                        onToggleWifiDrop = libraryViewModel::toggleWifiDropServer,
                        onThemePresetChanged = libraryViewModel::setThemePreset,
                        onGlassOpacityChanged = libraryViewModel::setGlassOpacity,
                        onCompactDensityChanged = libraryViewModel::setCompactDensity,
                        onGestureHudConfigChanged = libraryViewModel::setGestureHudConfig,
                        onAutoFrameRateMatchChanged = libraryViewModel::setAutoFrameRateMatch,
                        onHardwareAudioOffloadChanged = libraryViewModel::setHardwareAudioOffload,
                        onLowBatteryGuardChanged = libraryViewModel::setLowBatteryGuard,
                        onAudiobookAutoModeChanged = libraryViewModel::setAudiobookAutoMode,
                        onGithubRepoChanged = libraryViewModel::setGithubUpdateRepo,
                        onCheckForUpdate = libraryViewModel::checkForAppUpdate,
                        onDownloadAndInstallUpdate = libraryViewModel::downloadAndInstallUpdate,
                        onInstallReadyApk = libraryViewModel::launchReadyUpdateInstall
                    )
                }

                val videoCallbacks = remember(videoPlayerViewModel, playbackController) {
                    VideoCallbacks(
                        onToggleControls = videoPlayerViewModel::toggleControlsVisibility,
                        onToggleLock = videoPlayerViewModel::toggleScreenLock,
                        onUnlockPressed = videoPlayerViewModel::onLockButtonPressed,
                        onOpenSheet = videoPlayerViewModel::openSheet,
                        onCloseSheet = videoPlayerViewModel::closeSheet,
                        onTogglePlayPause = playbackController::togglePlayPause,
                        onSeekTo = playbackController::seekTo,
                        onSkipNext = playbackController::skipNext,
                        onSkipPrevious = playbackController::skipPrevious,
                        onDoubleTapSeek = videoPlayerViewModel::onDoubleTapSeek,
                        onBrightnessUpdate = videoPlayerViewModel::onBrightnessGesture,
                        onVolumeUpdate = videoPlayerViewModel::onVolumeGesture,
                        onScrubUpdate = videoPlayerViewModel::onHorizontalScrubUpdate,
                        onScrubCommit = videoPlayerViewModel::onHorizontalScrubCommit,
                        onClearGestures = videoPlayerViewModel::clearGestureOverlays,
                        onPinchZoom = videoPlayerViewModel::onPinchZoom,
                        onSetDecoderMode = videoPlayerViewModel::setDecoderMode,
                        onSetAspectRatio = videoPlayerViewModel::setAspectRatio,
                        onSetOrientation = videoPlayerViewModel::setOrientation,
                        onToggleBackgroundAudio = videoPlayerViewModel::toggleBackgroundAudioMode,
                        onSetSpeed = videoPlayerViewModel::setSpeed,
                        onSetPitchCorrection = videoPlayerViewModel::setPitchCorrection,
                        onStepFrame = videoPlayerViewModel::stepFrame,
                        onSetAbPointA = videoPlayerViewModel::setAbPointA,
                        onSetAbPointB = videoPlayerViewModel::setAbPointB,
                        onClearAbLoop = videoPlayerViewModel::clearAbLoop,
                        onSelectAudioTrack = videoPlayerViewModel::selectAudioTrack,
                        onSetAudioDelay = videoPlayerViewModel::setAudioDelay,
                        onSelectSubtitleTrack = videoPlayerViewModel::selectSubtitleTrack,
                        onSetSubtitleDelay = videoPlayerViewModel::setSubtitleDelay,
                        onUpdateSubtitleStyle = videoPlayerViewModel::updateSubtitleStyle,
                        onUpdateDsp = playbackController::updateDspConfig,
                        onSelectEqPreset = playbackController::selectEqPreset,
                        onUpdateEqBand = playbackController::updateEqBand,
                        onHoldSpeedBoost = videoPlayerViewModel::onHoldSpeedBoost,
                        onSkipIntro = videoPlayerViewModel::onSkipIntro,
                        onCaptureScreenshot = videoPlayerViewModel::onCaptureScreenshot,
                        onToggleStatsForNerds = videoPlayerViewModel::toggleStatsForNerds,
                        onToggleRemainingTime = videoPlayerViewModel::toggleRemainingTime,
                        onQuickToggleDecoder = videoPlayerViewModel::onQuickToggleDecoder,
                        onCycleAspectRatio = videoPlayerViewModel::onCycleAspectRatio,
                        onAddBookmark = videoPlayerViewModel::onQuickAddBookmark,
                        onDeleteBookmark = videoPlayerViewModel::onDeleteBookmark,
                        onJumpToBookmark = videoPlayerViewModel::onJumpToBookmark,
                        onSetVolumeBoost = videoPlayerViewModel::setVolumeBoost,
                        onSelectPicturePreset = videoPlayerViewModel::selectPicturePreset,
                        onUpdateVideoTransform = videoPlayerViewModel::updateVideoTransform,
                        onToggleMirror = videoPlayerViewModel::toggleMirror,
                        onToggleFlip = videoPlayerViewModel::toggleFlip,
                        onRotate90 = videoPlayerViewModel::rotate90,
                        onResetTransform = videoPlayerViewModel::resetTransform,
                        onClearSecondarySubtitle = videoPlayerViewModel::clearSecondarySubtitle,
                        onSetSecondarySubtitleDelay = videoPlayerViewModel::setSecondarySubtitleDelay,
                        onAutoSyncSubtitle = videoPlayerViewModel::onAutoSyncSubtitle,
                        onJumpToChapter = videoPlayerViewModel::onJumpToChapter,
                        onSaveSeriesSkipRule = videoPlayerViewModel::saveSeriesSkipRule,
                        onPlayUpNextNow = videoPlayerViewModel::playUpNextNow,
                        onDismissUpNext = videoPlayerViewModel::dismissUpNext,
                        onExportAbClip = videoPlayerViewModel::onExportAbClip,
                        onKidsLongUnlock = videoPlayerViewModel::onKidsLockLongUnlock
                    )
                }

                ApexAppShell(
                    widthSizeClass = widthSizeClass,
                    libraryState = libraryState,
                    playbackState = playbackState,
                    videoUiState = videoUiState,
                    activeOverlay = activeOverlayState.value,
                    currentArtwork = currentArtwork,
                    snackbarHostState = snackbarHostState,
                    exoPlayerProvider = playbackController::getActiveExoPlayer,
                    onChangeOverlay = { activeOverlayState.value = it },
                    onEnterPip = ::enterVideoPipMode,
                    onPickSafFolder = { safTreeLauncher.launch(null) },
                    onPickExternalSubtitle = { externalSubtitleLauncher.launch(arrayOf("*/*")) },
                    onPickSecondarySubtitle = { secondarySubtitleLauncher.launch(arrayOf("*/*")) },
                    onPickCustomArtwork = { customArtworkLauncher.launch(arrayOf("image/*")) },
                    pendingPickedArtworkUri = pendingPickedArtworkUriState.value,
                    onClearPendingArtwork = { pendingPickedArtworkUriState.value = null },
                    onExportBackup = { exportBackupLauncher.launch("ApexMedia_Backup.json") },
                    onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    loadCustomLyricsText = libraryViewModel::loadCustomLyricsText,
                    onLibraryAction = libraryCallbacks,
                    onVideoAction = videoCallbacks,
                    metadataExtractor = metadataExtractor,
                    spectrumBands = spectrumBands
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playbackController.setVisualizerVisible(activeOverlayState.value == FullScreenOverlay.AUDIO_PLAYER)
        refreshLowBatteryGuardState(null)
    }

    override fun onStop() {
        playbackController.setVisualizerVisible(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val snap = playbackController.state.value
        if (activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER &&
            snap.isPlaying &&
            snap.playbackMode != PlaybackMode.BACKGROUND_AUDIO
        ) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        videoPlayerViewModel.onPipModeChanged(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipActionReceiver) }
            pipReceiverRegistered = false
        }
        if (batteryReceiverRegistered) {
            runCatching { unregisterReceiver(batteryGuardReceiver) }
            batteryReceiverRegistered = false
        }
        sessionControllerFuture?.let { MediaController.releaseFuture(it) }
        sessionControllerFuture = null
        super.onDestroy()
    }

    private fun bindMediaSessionService() {
        val token = SessionToken(this, ComponentName(this, ApexMediaSessionService::class.java))
        sessionControllerFuture = MediaController.Builder(this, token).buildAsync()
    }

    private fun registerBatteryGuardReceiver() {
        if (batteryReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                this,
                batteryGuardReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.getOrNull()
        batteryReceiverRegistered = true
        refreshLowBatteryGuardState(sticky)
    }

    private fun refreshLowBatteryGuardState(batteryIntent: Intent?) {
        val powerManager = getSystemService(PowerManager::class.java)
        val isPowerSave = powerManager?.isPowerSaveMode == true
        val sticky = batteryIntent ?: runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val levelPct = if (sticky != null) {
            val lvl = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (lvl >= 0) (lvl * 100) / scale else 100
        } else {
            100
        }
        val isCharging = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)?.let { it != 0 } ?: false
        playbackController.setLowBatteryMode(isPowerSave || (!isCharging && levelPct <= 15))
    }

    private fun requestScopedStoragePermissions() {
        val required = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            libraryViewModel.syncLibrary()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val query = intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty()
            if (query.isNotBlank()) {
                libraryViewModel.onSearchQueryChanged(query)
            }
            return
        }
        if (intent?.action != Intent.ACTION_VIEW) return
        val dataUri = intent.data ?: return
        val name = dataUri.lastPathSegment ?: "External Media"
        val mediaType = FormatUtils.detectMediaType(name, intent.type) ?: MediaType.VIDEO
        val source = if (FormatUtils.isNetworkStreamUri(dataUri.toString())) {
            StorageSource.NETWORK_STREAM
        } else {
            StorageSource.EXTERNAL_INTENT
        }
        val item = MediaItem(
            id = "ext_${dataUri.toString().hashCode().toUInt().toString(16)}",
            uri = dataUri.toString(),
            title = name.substringBeforeLast('.'),
            displayName = name,
            mediaType = mediaType,
            storageSource = source,
            mimeType = intent.type.orEmpty()
        )
        lifecycleScope.launch {
            playbackController.playSingle(item)
            activeOverlayState.value = if (mediaType == MediaType.VIDEO) {
                FullScreenOverlay.VIDEO_PLAYER
            } else {
                FullScreenOverlay.AUDIO_PLAYER
            }
        }
    }

    private fun enterVideoPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            enterPictureInPictureMode(buildPipParams())
        }
    }

    private fun updatePipParams() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            setPictureInPictureParams(buildPipParams())
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val snap = playbackController.state.value
        val aspect = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
            val ratio = snap.videoWidth.toFloat() / snap.videoHeight.toFloat()
            if (ratio in 0.42f..2.39f) Rational(snap.videoWidth, snap.videoHeight) else Rational(16, 9)
        } else {
            Rational(16, 9)
        }

        val prevAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            "Previous",
            "Previous track",
            PendingIntent.getBroadcast(
                this,
                101,
                Intent(ACTION_PIP_PREV).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (snap.isPlaying) "Pause" else "Play",
            "Toggle playback",
            PendingIntent.getBroadcast(
                this,
                102,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Next",
            "Next track",
            PendingIntent.getBroadcast(
                this,
                103,
                Intent(ACTION_PIP_NEXT).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        val metrics = resources.displayMetrics
        val sourceRect = android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setSourceRectHint(sourceRect)
            .setActions(listOf(prevAction, playPauseAction, nextAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val autoEnter = activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER &&
                snap.isPlaying &&
                snap.playbackMode != PlaybackMode.BACKGROUND_AUDIO
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun registerPipReceiver() {
        if (pipReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_PREV)
        }
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        pipReceiverRegistered = true
    }

    private fun applyOrientationLock(mode: OrientationMode) {
        requestedOrientation = when (mode) {
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.LOCKED_CURRENT -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
        }
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.apexmedia.player.action.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.apexmedia.player.action.PIP_NEXT"
        private const val ACTION_PIP_PREV = "com.apexmedia.player.action.PIP_PREV"
    }
}
