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
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.AppLanguage
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.engine.playback.BackAndQuitPolicy
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.service.ApexMediaSessionService
import com.apexmedia.player.feature.browser.BrowserMode
import com.apexmedia.player.feature.library.LibraryEffect
import com.apexmedia.player.feature.library.LibraryViewModel
import com.apexmedia.player.feature.video.VideoPlayerViewModel
import com.apexmedia.player.ui.navigation.ApexAppShell
import com.apexmedia.player.ui.navigation.FullScreenOverlay
import com.apexmedia.player.ui.navigation.LibraryCallbacks
import com.apexmedia.player.ui.navigation.TopDestination
import com.apexmedia.player.ui.navigation.VideoCallbacks
import com.apexmedia.player.ui.theme.ApexMediaTheme
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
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
    private val pendingEncryptedRestoreUriState = mutableStateOf<Uri?>(null)
    private val shortcutDestinationState = mutableStateOf<TopDestination?>(null)
    private val shortcutBrowserModeState = mutableStateOf(BrowserMode.LOCAL)
    private val artworkRefreshNonce = mutableIntStateOf(0)
    private var pendingBackupExportPassphrase: String? = null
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
            try {
                contentResolver.takePersistableUriPermission(uri, flags)
            } catch (err: Throwable) {
                AppDiagnosticsLog.record("SAF", "Failed persisting tree URI permission", err)
            }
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
        val pass = pendingBackupExportPassphrase
        pendingBackupExportPassphrase = null
        if (uri != null) {
            libraryViewModel.exportBackupToUri(uri, passphrase = pass)
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            libraryViewModel.restoreBackupFromUri(uri)
        }
    }

    private val exportDiagnosticsLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            libraryViewModel.exportDiagnosticsToUri(this, uri)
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
        syncIfMediaPermissionsAlreadyGranted()
        handleIncomingIntent(intent)

        setContent {
            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
            val selectedLang = libraryState.settings.appLanguage

            // Instant live English / Urdu (RTL) / Arabic (RTL) locale + layout direction switching
            val localizedContext = remember(selectedLang, this) {
                buildLocalizedContext(this, selectedLang)
            }
            val localizedConfig = remember(localizedContext) {
                localizedContext.resources.configuration
            }
            val layoutDirection = remember(selectedLang, localizedConfig) {
                when (selectedLang) {
                    AppLanguage.URDU, AppLanguage.ARABIC -> LayoutDirection.Rtl
                    AppLanguage.ENGLISH -> LayoutDirection.Ltr
                    AppLanguage.SYSTEM -> {
                        if (localizedConfig.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                            LayoutDirection.Rtl
                        } else {
                            LayoutDirection.Ltr
                        }
                    }
                }
            }

            LaunchedEffect(layoutDirection) {
                window.decorView.layoutDirection = if (layoutDirection == LayoutDirection.Rtl) {
                    View.LAYOUT_DIRECTION_RTL
                } else {
                    View.LAYOUT_DIRECTION_LTR
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                androidx.compose.ui.platform.LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection
            ) {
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

                    LaunchedEffect(playbackState.currentItem?.id, artworkRefreshNonce.intValue) {
                        val item = playbackState.currentItem
                        currentArtwork = if (item != null) metadataExtractor.extractArtwork(item) else null
                    }

                    LaunchedEffect(activeOverlayState.value) {
                        playbackController.setVisualizerVisible(activeOverlayState.value == FullScreenOverlay.AUDIO_PLAYER)
                        applyImmersiveVideoSystemBars(activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER)
                    }

                    LaunchedEffect(playbackState.orientationMode, activeOverlayState.value) {
                        applyOrientationLock(
                            if (activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER) {
                                playbackState.orientationMode
                            } else {
                                OrientationMode.AUTO
                            }
                        )
                    }

                    // Keep PiP auto-enter strictly synchronized with Background Play setting & playback state
                    LaunchedEffect(
                        playbackState.isPlaying,
                        playbackState.videoWidth,
                        playbackState.videoHeight,
                        playbackState.playbackMode,
                        libraryState.settings.backgroundPlayEnabled,
                        activeOverlayState.value
                    ) {
                        updatePipParams()
                    }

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
                                    if (!BuildConfig.ENABLE_SELF_UPDATER) {
                                        snackbarHostState.showSnackbar("Updates are managed by Google Play.")
                                    } else if (!packageManager.canRequestPackageInstalls()) {
                                        snackbarHostState.showSnackbar("Enable 'Install unknown apps' for ApexMedia, then tap Install Verified APK.")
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
                                                AppDiagnosticsLog.record("Updater", "Installer launch failed", err, "ERROR")
                                                snackbarHostState.showSnackbar("Installer error: ${err.localizedMessage}")
                                            }
                                    }
                                }
                                is LibraryEffect.RequestBackupPassphrase -> {
                                    pendingEncryptedRestoreUriState.value = effect.uri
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
                            onApproveWifiUpload = libraryViewModel::approveWifiUpload,
                            onRejectWifiUpload = libraryViewModel::rejectWifiUpload,
                            onThemePresetChanged = libraryViewModel::setThemePreset,
                            onGlassOpacityChanged = libraryViewModel::setGlassOpacity,
                            onCompactDensityChanged = libraryViewModel::setCompactDensity,
                            onGestureHudConfigChanged = libraryViewModel::setGestureHudConfig,
                            onAutoFrameRateMatchChanged = libraryViewModel::setAutoFrameRateMatch,
                            onHardwareAudioOffloadChanged = libraryViewModel::setHardwareAudioOffload,
                            onLowBatteryGuardChanged = libraryViewModel::setLowBatteryGuard,
                            onAudiobookAutoModeChanged = libraryViewModel::setAudiobookAutoMode,
                            onGithubRepoChanged = libraryViewModel::setGithubUpdateRepo,
                            onUpdateChannelChanged = libraryViewModel::setUpdateChannel,
                            onCheckForUpdate = libraryViewModel::checkForAppUpdate,
                            onDownloadAndInstallUpdate = libraryViewModel::downloadAndInstallUpdate,
                            onInstallReadyApk = libraryViewModel::launchReadyUpdateInstall,
                            onBackgroundPlayChanged = libraryViewModel::setBackgroundPlayEnabled,
                            onBackBehaviorChanged = libraryViewModel::setBackBehaviorMode,
                            onAppLanguageChanged = libraryViewModel::setAppLanguage,
                            onVaultAutoLockMinutesChanged = libraryViewModel::setVaultAutoLockMinutes,
                            onWifiDropAutoStopMinutesChanged = libraryViewModel::setWifiDropAutoStopMinutes,
                            onClearThumbnailCache = libraryViewModel::clearThumbnailCache,
                            onCompleteOnboarding = { libraryViewModel.setHasCompletedOnboarding(true) }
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
                        onExportBackup = { passphrase ->
                            pendingBackupExportPassphrase = passphrase
                            val fileName = if (passphrase.isNullOrEmpty()) "ApexMedia_Backup.json" else "ApexMedia_Backup.apexenc"
                            exportBackupLauncher.launch(fileName)
                        },
                        onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                        pendingEncryptedRestoreUri = pendingEncryptedRestoreUriState.value,
                        onSubmitBackupRestorePassphrase = { uri, pass ->
                            pendingEncryptedRestoreUriState.value = null
                            libraryViewModel.restoreBackupFromUri(uri, passphrase = pass)
                        },
                        onDismissBackupRestorePassphrase = { pendingEncryptedRestoreUriState.value = null },
                        onExportDiagnostics = { exportDiagnosticsLauncher.launch("ApexMedia_Diagnostics.txt") },
                        onRequestPermissions = ::requestScopedStoragePermissions,
                        onStopPlaybackAndExitPlayer = ::stopPlaybackAndExitPlayer,
                        onQuitApp = ::quitAppCleanly,
                        onKeepPlayingInBackground = ::keepPlayingInBackground,
                        shortcutDestination = shortcutDestinationState.value,
                        shortcutBrowserMode = shortcutBrowserModeState.value,
                        onShortcutConsumed = { shortcutDestinationState.value = null },
                        loadCustomLyricsText = libraryViewModel::loadCustomLyricsText,
                        onLibraryAction = libraryCallbacks,
                        onVideoAction = videoCallbacks,
                        metadataExtractor = metadataExtractor,
                        spectrumBands = spectrumBands
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        libraryViewModel.checkVaultAutoLock()
        libraryViewModel.refreshThumbnailCacheStats()
        playbackController.setVisualizerVisible(activeOverlayState.value == FullScreenOverlay.AUDIO_PLAYER)
        refreshLowBatteryGuardState(null)
    }

    override fun onStop() {
        playbackController.setVisualizerVisible(false)
        libraryViewModel.checkVaultAutoLock(forceLockIfImmediate = true)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val snap = playbackController.state.value
        val bgEnabled = libraryViewModel.uiState.value.settings.backgroundPlayEnabled
        val isInVideo = activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER

        if (BackAndQuitPolicy.shouldAutoEnterPipOnHome(
                isInVideoPlayer = isInVideo,
                isPlaying = snap.isPlaying,
                backgroundPlayEnabled = bgEnabled,
                playbackMode = snap.playbackMode
            )
        ) {
            enterVideoPipMode()
        } else if (BackAndQuitPolicy.shouldPauseOnLeaveToHome(
                isPlaying = snap.isPlaying,
                backgroundPlayEnabled = bgEnabled,
                playbackMode = snap.playbackMode
            )
        ) {
            playbackController.pause()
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

    private fun stopPlaybackAndExitPlayer() {
        playbackController.stopAndSaveResume()
        stopService(Intent(this, ApexMediaSessionService::class.java))
        activeOverlayState.value = FullScreenOverlay.NONE
        updatePipParams()
    }

    private fun quitAppCleanly() {
        playbackController.stopAndSaveResume()
        libraryViewModel.cancelActiveTransfers()
        stopService(Intent(this, ApexMediaSessionService::class.java))
        activeOverlayState.value = FullScreenOverlay.NONE
        updatePipParams()
        finishAndRemoveTask()
    }

    private fun keepPlayingInBackground() {
        moveTaskToBack(true)
    }

    private fun buildLocalizedContext(base: Context, language: AppLanguage): Context {
        val tag = language.tag ?: return base
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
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

    private fun requiredMediaPermissions(): List<String> = buildList {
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

    private fun syncIfMediaPermissionsAlreadyGranted() {
        val missing = requiredMediaPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            libraryViewModel.syncLibrary()
        }
    }

    private fun requestScopedStoragePermissions() {
        val missing = requiredMediaPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            libraryViewModel.syncLibrary()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_SHORTCUT_RESUME -> {
                val active = playbackController.state.value.currentItem
                if (active != null) {
                    activeOverlayState.value = if (active.mediaType == MediaType.VIDEO) {
                        FullScreenOverlay.VIDEO_PLAYER
                    } else {
                        FullScreenOverlay.AUDIO_PLAYER
                    }
                    playbackController.play()
                } else {
                    val last = libraryViewModel.uiState.value.continueWatching.firstOrNull()
                        ?: libraryViewModel.uiState.value.recentlyPlayed.firstOrNull()
                    if (last != null) {
                        libraryViewModel.playItem(last, listOf(last))
                    }
                }
                return
            }
            ACTION_SHORTCUT_MUSIC -> {
                shortcutBrowserModeState.value = BrowserMode.LOCAL
                shortcutDestinationState.value = TopDestination.MUSIC
                return
            }
            ACTION_SHORTCUT_VAULT -> {
                shortcutBrowserModeState.value = BrowserMode.VAULT
                shortcutDestinationState.value = TopDestination.FOLDERS
                return
            }
            ACTION_SHORTCUT_WIFI_DROP -> {
                shortcutBrowserModeState.value = BrowserMode.WIFI_DROP
                shortcutDestinationState.value = TopDestination.FOLDERS
                return
            }
            android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty()
                if (query.isNotBlank()) {
                    libraryViewModel.onSearchQueryChanged(query)
                }
                return
            }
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
        val bgEnabled = libraryViewModel.uiState.value.settings.backgroundPlayEnabled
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
            val autoEnter = BackAndQuitPolicy.shouldAutoEnterPipOnHome(
                isInVideoPlayer = activeOverlayState.value == FullScreenOverlay.VIDEO_PLAYER,
                isPlaying = snap.isPlaying,
                backgroundPlayEnabled = bgEnabled,
                playbackMode = snap.playbackMode
            )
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

    private fun applyImmersiveVideoSystemBars(immersive: Boolean) {
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (immersive) {
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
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
        const val ACTION_SHORTCUT_RESUME = "com.apexmedia.player.shortcut.RESUME"
        const val ACTION_SHORTCUT_MUSIC = "com.apexmedia.player.shortcut.MUSIC"
        const val ACTION_SHORTCUT_VAULT = "com.apexmedia.player.shortcut.VAULT"
        const val ACTION_SHORTCUT_WIFI_DROP = "com.apexmedia.player.shortcut.WIFI_DROP"
        private const val ACTION_PIP_PLAY_PAUSE = "com.apexmedia.player.action.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.apexmedia.player.action.PIP_NEXT"
        private const val ACTION_PIP_PREV = "com.apexmedia.player.action.PIP_PREV"
    }
}
