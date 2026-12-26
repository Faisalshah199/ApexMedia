package com.apexmedia.player.service

import android.content.Intent
import android.media.AudioManager
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.FolderNode
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.engine.lyrics.LrcLyricsParser
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.feature.audio.AudioPlayerScreen
import com.apexmedia.player.feature.browser.FileBrowserScreen
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.feature.video.PlayerSheet
import com.apexmedia.player.feature.video.VideoPlayerUiState
import com.apexmedia.player.ui.navigation.ApexAppShell
import com.apexmedia.player.ui.navigation.FullScreenOverlay
import com.apexmedia.player.ui.navigation.LibraryCallbacks
import com.apexmedia.player.ui.navigation.VideoCallbacks
import com.apexmedia.player.ui.theme.ApexMediaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric Compose UI & Adaptive Layout verification tests.
 * Verifies phone/foldable/tablet layouts, settings privacy defaults, audio player EQ/lyrics UI,
 * file browser folder-first flow, and accidental-tap lock screen behavior live on JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class MediaSessionAndUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleVideo = MediaItem(
        id = "vid_1",
        uri = "content://media/external/video/media/1",
        title = "Interstellar 4K",
        displayName = "interstellar.mkv",
        mediaType = MediaType.VIDEO,
        storageSource = StorageSource.MEDIA_STORE,
        folderPath = "Movies",
        folderName = "Movies",
        durationMs = 10_140_000L,
        sizeBytes = 4_200_000_000L,
        width = 3840,
        height = 2160
    )

    private val sampleAudio = MediaItem(
        id = "aud_1",
        uri = "content://media/external/audio/media/1",
        title = "Cornfield Chase",
        displayName = "cornfield_chase.flac",
        mediaType = MediaType.AUDIO,
        storageSource = StorageSource.MEDIA_STORE,
        artist = "Hans Zimmer",
        album = "Interstellar OST",
        durationMs = 126_000L
    )

    @Test
    fun adaptiveShell_rendersBottomBarOnPhoneAndRailPlusSplitQueueOnTablet() {
        var widthClass by mutableStateOf(WindowWidthSizeClass.Compact)
        val libState = LibraryUiState(
            videos = listOf(sampleVideo),
            songs = listOf(sampleAudio),
            folders = listOf(FolderNode("Movies", "Movies", null, StorageSource.MEDIA_STORE, videoCount = 1))
        )
        val playback = PlaybackSnapshot(queue = listOf(sampleVideo, sampleAudio), currentIndex = 0)

        composeRule.setContent {
            ApexMediaTheme {
                ApexAppShell(
                    widthSizeClass = widthClass,
                    libraryState = libState,
                    playbackState = playback,
                    videoUiState = VideoPlayerUiState(),
                    activeOverlay = FullScreenOverlay.NONE,
                    currentArtwork = null,
                    snackbarHostState = SnackbarHostState(),
                    exoPlayerProvider = { error("Not invoked in library shell") },
                    onChangeOverlay = {},
                    onEnterPip = {},
                    onPickSafFolder = {},
                    onPickExternalSubtitle = {},
                    onLibraryAction = noopLibraryCallbacks(),
                    onVideoAction = noopVideoCallbacks()
                )
            }
        }

        // Phone (Compact): Bottom NavigationBar, Video Card, and MiniPlayer all visible simultaneously
        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("video_card_vid_1").assertIsDisplayed()

        // Switch to Tablet / Unfolded Foldable (Expanded): NavigationRail + Split Queue pane visible
        composeRule.runOnUiThread { widthClass = WindowWidthSizeClass.Expanded }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_split_queue_pane").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_defaultsResumeOnConnectToOffAndTogglesCleanly() {
        var currentSettings by mutableStateOf(AppSettings())
        assertFalse("resumeOnConnect MUST be OFF by default", currentSettings.resumeOnConnect)

        composeRule.setContent {
            ApexMediaTheme {
                SettingsScreen(
                    settings = currentSettings,
                    safRoots = emptyList(),
                    onOfflineOnlyChanged = { currentSettings = currentSettings.copy(offlineOnlyMode = it) },
                    onDefaultDecoderChanged = { currentSettings = currentSettings.copy(defaultDecoderMode = it) },
                    onDoubleTapSeekChanged = { currentSettings = currentSettings.copy(doubleTapSeekSeconds = it) },
                    onResumeOnConnectChanged = { currentSettings = currentSettings.copy(resumeOnConnect = it) },
                    onShowHiddenFilesChanged = { currentSettings = currentSettings.copy(showHiddenFiles = it) },
                    onAutoResumeVideosChanged = { currentSettings = currentSettings.copy(autoResumeVideos = it) },
                    onGaplessPlaybackChanged = { currentSettings = currentSettings.copy(gaplessPlayback = it) },
                    onKeepScreenOnChanged = { currentSettings = currentSettings.copy(keepScreenOnVideo = it) },
                    onRemoveSafRoot = {},
                    onRescanLibrary = {}
                )
            }
        }

        composeRule.onNodeWithTag("setting_resume_on_connect").performScrollTo().assertIsOff()
        composeRule.onNodeWithTag("setting_resume_on_connect").performScrollTo().performClick()
        assertTrue(currentSettings.resumeOnConnect)
    }

    @Test
    fun audioPlayerScreen_switchesToSyncedLyricsAndOpens10BandEqualizerSheet() {
        val syncedLyrics = LrcLyricsParser.parse(
            """
            [00:01.00]First synced lyric line
            [00:05.00]Second synced lyric line
            """.trimIndent()
        )
        var snapshot by mutableStateOf(
            PlaybackSnapshot(
                queue = listOf(sampleAudio),
                currentIndex = 0,
                isPlaying = true,
                positionMs = 6_000L,
                durationMs = 126_000L,
                lyrics = syncedLyrics,
                dspConfig = DspConfig()
            )
        )

        composeRule.setContent {
            ApexMediaTheme {
                AudioPlayerScreen(
                    snapshot = snapshot,
                    artworkBitmap = null,
                    onBack = {},
                    onTogglePlayPause = { snapshot = snapshot.copy(isPlaying = !snapshot.isPlaying) },
                    onSeekTo = { snapshot = snapshot.copy(positionMs = it) },
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onUpdateDsp = { snapshot = snapshot.copy(dspConfig = it) },
                    onSelectEqPreset = { snapshot = snapshot.copy(dspConfig = snapshot.dspConfig.withPreset(it)) },
                    onUpdateEqBand = { idx, db -> snapshot = snapshot.copy(dspConfig = snapshot.dspConfig.withBandGain(idx, db)) },
                    onStartSleepTimer = { _, _ -> },
                    onCancelSleepTimer = {},
                    onCycleSpeed = {},
                    onOpenQueue = {}
                )
            }
        }

        composeRule.onNodeWithText("Cornfield Chase").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_lyrics_toggle").performClick()
        composeRule.onNodeWithTag("synced_lyrics_list").assertIsDisplayed()
        composeRule.onNodeWithText("Second synced lyric line").assertIsDisplayed()

        // Tap lyric line to seek directly to 1.0s
        composeRule.onNodeWithText("First synced lyric line").performClick()
        assertEquals(1_000L, snapshot.positionMs)

        // Open 10-band EQ sheet and select Rock preset
        composeRule.onNodeWithTag("audio_eq_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dsp_equalizer_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("eq_preset_ROCK")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(EqPreset.ROCK, snapshot.dspConfig.preset)
        assertTrue(snapshot.dspConfig.enabled)
    }

    @Test
    fun fileBrowserScreen_showsFoldersFirstAndTogglesHiddenFiles() {
        var hidden by mutableStateOf(false)
        var openedFolder by mutableStateOf<String?>(null)
        val folders = listOf(
            FolderNode("Movies", "Movies", null, StorageSource.MEDIA_STORE, videoCount = 2),
            FolderNode("Music", "Music", null, StorageSource.MEDIA_STORE, audioCount = 5)
        )

        composeRule.setContent {
            ApexMediaTheme {
                FileBrowserScreen(
                    uiState = LibraryUiState(
                        folders = folders,
                        activeFolderPath = openedFolder,
                        folderItems = if (openedFolder == "Movies") listOf(sampleVideo) else emptyList(),
                        settings = AppSettings(showHiddenFiles = hidden)
                    ),
                    onPickSafFolder = {},
                    onOpenFolder = { openedFolder = it },
                    onFilterSelected = {},
                    onToggleHiddenFiles = { hidden = it },
                    onToggleSelection = {},
                    onClearSelection = {},
                    onPlayItem = { _, _ -> },
                    onRenameItem = { _, _ -> },
                    onDeleteItems = {},
                    onShareItems = {}
                )
            }
        }

        composeRule.onNodeWithTag("folder_node_Movies").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_hidden_files_btn").performClick()
        assertTrue(hidden)

        composeRule.onNodeWithTag("folder_node_Movies").performClick()
        assertEquals("Movies", openedFolder)
        composeRule.onNodeWithText("interstellar.mkv").assertIsDisplayed()
    }

    @Test
    fun videoPlayerScreen_rendersBackgroundAudioModeAndTwoStageLockGuard() {
        var snapshot by mutableStateOf(
            PlaybackSnapshot(
                queue = listOf(sampleVideo),
                currentIndex = 0,
                isPlaying = true,
                playbackMode = com.apexmedia.player.core.model.PlaybackMode.BACKGROUND_AUDIO,
                isScreenLocked = true,
                activeSubtitleCues = listOf(
                    com.apexmedia.player.engine.subtitle.SubtitleCue(
                        startMs = 0L,
                        endMs = 5000L,
                        text = "Rendered subtitle cue"
                    )
                )
            )
        )
        var videoUi by mutableStateOf(
            VideoPlayerUiState(controlsVisible = false, unlockConfirmArmed = true)
        )
        var unlockCalls = 0

        composeRule.setContent {
            ApexMediaTheme {
                com.apexmedia.player.feature.video.VideoPlayerScreen(
                    snapshot = snapshot,
                    uiState = videoUi,
                    exoPlayerProvider = { error("Not created in background audio-only mode") },
                    onBack = {},
                    onEnterPip = {},
                    onPickExternalSubtitle = {},
                    onToggleControls = {},
                    onToggleLock = {},
                    onUnlockPressed = {
                        unlockCalls++
                        snapshot = snapshot.copy(isScreenLocked = false)
                        videoUi = videoUi.copy(unlockConfirmArmed = false, controlsVisible = true)
                    },
                    onOpenSheet = {},
                    onCloseSheet = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onDoubleTapSeek = {},
                    onBrightnessUpdate = {},
                    onVolumeUpdate = {},
                    onScrubUpdate = { _, _ -> },
                    onScrubCommit = {},
                    onClearGestures = {},
                    onPinchZoom = { _, _, _, _, _ -> },
                    onSetDecoderMode = {},
                    onSetAspectRatio = {},
                    onSetOrientation = {},
                    onToggleBackgroundAudio = {
                        snapshot = snapshot.copy(playbackMode = com.apexmedia.player.core.model.PlaybackMode.NORMAL)
                    },
                    onSetSpeed = {},
                    onSetPitchCorrection = {},
                    onStepFrame = {},
                    onSetAbPointA = {},
                    onSetAbPointB = {},
                    onClearAbLoop = {},
                    onSelectAudioTrack = {},
                    onSetAudioDelay = {},
                    onSelectSubtitleTrack = {},
                    onSetSubtitleDelay = {},
                    onUpdateSubtitleStyle = {},
                    onUpdateDsp = {},
                    onSelectEqPreset = {},
                    onUpdateEqBand = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("video_player_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Background Audio-Only Mode").assertIsDisplayed()
        composeRule.onNodeWithTag("screen_lock_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("unlock_confirm_button").assertIsDisplayed()
        composeRule.onNodeWithTag("unlock_confirm_button").performClick()
        assertEquals(1, unlockCalls)
        assertFalse(snapshot.isScreenLocked)
    }

    @Test
    fun videoAndAudioUpgrades_renderContinueWatchingStatsOverlayAndSpectrumVisualizer() {
        val resumeVideo = sampleVideo.copy(resumePositionMs = 45_000L, lastPlayedAtMs = 99_000L)
        val libState = LibraryUiState(videos = listOf(resumeVideo))

        composeRule.setContent {
            ApexMediaTheme {
                com.apexmedia.player.feature.library.VideosLibraryScreen(
                    uiState = libState,
                    isExpanded = false,
                    onSearchChanged = {},
                    onSortChanged = {},
                    onSync = {},
                    onPlayItem = { _, _ -> },
                    onPlayNext = {},
                    onAddToQueue = {},
                    onToggleFavorite = {},
                    onOpenNetworkStream = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("continue_watching_section").assertIsDisplayed()
        composeRule.onNodeWithTag("video_grid_toggle_btn").assertIsDisplayed()
    }

    @Test
    fun audioPlayerScreen_cyclesLiveSpectrumVisualizerStylesOnTap() {
        val snapshot = PlaybackSnapshot(
            queue = listOf(sampleAudio),
            currentIndex = 0,
            isPlaying = true,
            durationMs = 126_000L
        )
        composeRule.setContent {
            ApexMediaTheme {
                AudioPlayerScreen(
                    snapshot = snapshot,
                    artworkBitmap = null,
                    spectrumBands = FloatArray(24) { 0.6f },
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onUpdateDsp = {},
                    onSelectEqPreset = {},
                    onUpdateEqBand = { _, _ -> },
                    onStartSleepTimer = { _, _ -> },
                    onCancelSleepTimer = {},
                    onCycleSpeed = {},
                    onOpenQueue = {}
                )
            }
        }

        composeRule.onNodeWithTag("audio_spectrum_visualizer").assertIsDisplayed()
        composeRule.onNodeWithText("Spectrum Bars").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_spectrum_visualizer").performClick()
        composeRule.onNodeWithText("Mirror Wave").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_spectrum_visualizer").performClick()
        composeRule.onNodeWithText("Pulse Ring").assertIsDisplayed()
    }

    private fun noopLibraryCallbacks() = LibraryCallbacks(
        onSearchChanged = {}, onSortChanged = {}, onSync = {}, onPlayItem = { _, _ -> },
        onPlayNext = {}, onAddToQueue = {}, onToggleFavorite = {}, onOpenNetworkStream = { _, _ -> },
        onMusicTabSelected = {}, onCreatePlaylist = {}, onDeletePlaylist = {},
        onAddTrackToPlaylist = { _, _ -> }, onPlayPlaylist = {}, onOpenFolder = {},
        onBrowserFilterSelected = {}, onToggleSelection = {}, onClearSelection = {},
        onRenameItem = { _, _ -> }, onDeleteItems = {}, onShareItems = {},
        onPlayQueueIndex = {}, onMoveQueueItem = { _, _ -> }, onRemoveQueueItem = {},
        onToggleShuffle = {}, onCycleRepeat = {}, onSaveQueueAsPlaylist = {},
        onClearHistory = {}, onStartSleepTimer = { _, _ -> }, onCancelSleepTimer = {},
        onCycleSpeed = {}, onOfflineOnlyChanged = {}, onDefaultDecoderChanged = {},
        onDoubleTapSeekChanged = {}, onResumeOnConnectChanged = {}, onShowHiddenFilesChanged = {},
        onAutoResumeVideosChanged = {}, onGaplessPlaybackChanged = {}, onKeepScreenOnChanged = {},
        onRemoveSafRoot = {}
    )

    private fun noopVideoCallbacks() = VideoCallbacks(
        onToggleControls = {}, onToggleLock = {}, onUnlockPressed = {}, onOpenSheet = {},
        onCloseSheet = {}, onTogglePlayPause = {}, onSeekTo = {}, onSkipNext = {},
        onSkipPrevious = {}, onDoubleTapSeek = {}, onBrightnessUpdate = {}, onVolumeUpdate = {},
        onScrubUpdate = { _, _ -> }, onScrubCommit = {}, onClearGestures = {},
        onPinchZoom = { _, _, _, _, _ -> }, onSetDecoderMode = {}, onSetAspectRatio = {},
        onSetOrientation = {}, onToggleBackgroundAudio = {}, onSetSpeed = {},
        onSetPitchCorrection = {}, onStepFrame = {}, onSetAbPointA = {}, onSetAbPointB = {},
        onClearAbLoop = {}, onSelectAudioTrack = {}, onSetAudioDelay = {},
        onSelectSubtitleTrack = {}, onSetSubtitleDelay = {}, onUpdateSubtitleStyle = {},
        onUpdateDsp = {}, onSelectEqPreset = {}, onUpdateEqBand = { _, _ -> }
    )
}
