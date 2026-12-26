package com.apexmedia.player

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.feature.video.VideoPlayerUiState
import com.apexmedia.player.ui.navigation.ApexAppShell
import com.apexmedia.player.ui.navigation.FullScreenOverlay
import com.apexmedia.player.ui.navigation.LibraryCallbacks
import com.apexmedia.player.ui.navigation.VideoCallbacks
import com.apexmedia.player.ui.theme.ApexMediaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Android Instrumentation Compose UI tests packaged into app-debug-androidTest.apk
 * for execution on physical devices or KVM-enabled Android emulators.
 */
@RunWith(AndroidJUnit4::class)
class ApexInstrumentationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appShell_navigatesAcrossAllFivePrimaryDestinations() {
        composeRule.setContent {
            ApexMediaTheme {
                ApexAppShell(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    libraryState = LibraryUiState(),
                    playbackState = PlaybackSnapshot(),
                    videoUiState = VideoPlayerUiState(),
                    activeOverlay = FullScreenOverlay.NONE,
                    currentArtwork = null,
                    snackbarHostState = SnackbarHostState(),
                    exoPlayerProvider = { error("Unused") },
                    onChangeOverlay = {},
                    onEnterPip = {},
                    onPickSafFolder = {},
                    onPickExternalSubtitle = {},
                    onLibraryAction = LibraryCallbacks(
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
                    ),
                    onVideoAction = VideoCallbacks(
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
                )
            }
        }

        composeRule.onNodeWithTag("videos_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_MUSIC").performClick()
        composeRule.onNodeWithTag("music_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_FOLDERS").performClick()
        composeRule.onNodeWithTag("file_browser_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_QUEUE").performClick()
        composeRule.onNodeWithTag("queue_history_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_SETTINGS").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_resumeOnConnectSwitchStartsOff() {
        var enabled = false
        composeRule.setContent {
            ApexMediaTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    safRoots = emptyList(),
                    onOfflineOnlyChanged = {},
                    onDefaultDecoderChanged = {},
                    onDoubleTapSeekChanged = {},
                    onResumeOnConnectChanged = { enabled = it },
                    onShowHiddenFilesChanged = {},
                    onAutoResumeVideosChanged = {},
                    onGaplessPlaybackChanged = {},
                    onKeepScreenOnChanged = {},
                    onRemoveSafRoot = {},
                    onRescanLibrary = {}
                )
            }
        }
        composeRule.onNodeWithTag("setting_resume_on_connect").performScrollTo().assertIsOff()
        composeRule.onNodeWithTag("setting_resume_on_connect").performScrollTo().performClick()
        assertTrue(enabled)
    }
}
