package com.apexmedia.player.v2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.LibraryInsights
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.SeriesGroup
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.subtitle.SubtitleCue
import com.apexmedia.player.engine.updater.AvailableRelease
import com.apexmedia.player.engine.updater.GitHubReleaseAsset
import com.apexmedia.player.engine.updater.SelfUpdateState
import com.apexmedia.player.feature.audio.AudioPlayerScreen
import com.apexmedia.player.feature.audio.DspEqualizerContent
import com.apexmedia.player.feature.browser.FileBrowserScreen
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.library.VideosLibraryScreen
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.feature.video.PlayerSheet
import com.apexmedia.player.feature.video.VideoPlayerScreen
import com.apexmedia.player.feature.video.VideoPlayerUiState
import com.apexmedia.player.ui.theme.ApexMediaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric Compose UI verification suite for all v2.0.0 Pro interactive UI surfaces.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class ApexProUiV2RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleVideo = MediaItem(
        id = "v_s01e01",
        uri = "content://media/external/video/media/10",
        title = "Dark S01E01",
        displayName = "Dark.S01E01.mkv",
        mediaType = MediaType.VIDEO,
        storageSource = StorageSource.MEDIA_STORE,
        folderPath = "TV/Dark",
        folderName = "Dark",
        durationMs = 3_600_000L,
        resumePositionMs = 120_000L,
        lastPlayedAtMs = 900_000L,
        width = 3840,
        height = 2160
    )

    private val sampleAudio = MediaItem(
        id = "a_book_1",
        uri = "content://media/external/audio/media/20",
        title = "Deep Work Chapter 1",
        displayName = "deep_work.m4b",
        mediaType = MediaType.AUDIO,
        storageSource = StorageSource.MEDIA_STORE,
        artist = "Cal Newport",
        album = "Deep Work",
        durationMs = 2_400_000L
    )

    @Test
    fun dspEqualizerContent_rendersParametricCurveAutoEqDrcCrossfeedAndDeviceProfileSave() {
        var config by mutableStateOf(DspConfig())
        var savedRouteCount = 0

        composeRule.setContent {
            ApexMediaTheme {
                DspEqualizerContent(
                    dspConfig = config,
                    onUpdateDsp = { config = it },
                    onSelectPreset = { config = config.withPreset(it) },
                    onUpdateBand = { i, db -> config = config.withBandGain(i, db) },
                    onSaveProfileForRoute = { savedRouteCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("parametric_eq_curve_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("eq_preset_HARMAN_TARGET").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(EqPreset.HARMAN_TARGET, config.preset)

        composeRule.onNodeWithTag("dsp_drc_switch").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(config.drcNightMode)

        composeRule.onNodeWithTag("dsp_crossfeed_switch").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(config.headphoneCrossfeed)

        composeRule.onNodeWithTag("dsp_save_device_profile_btn").performClick()
        assertEquals(1, savedRouteCount)
    }

    @Test
    fun audioPlayerScreen_rendersAudiobookModeOffloadBadgeAndMetadataEditorDialog() {
        var snapshot by mutableStateOf(
            PlaybackSnapshot(
                queue = listOf(sampleAudio),
                currentIndex = 0,
                isPlaying = true,
                durationMs = 2_400_000L,
                isAudiobookMode = true,
                isHardwareOffloadActive = true
            )
        )

        composeRule.setContent {
            ApexMediaTheme {
                AudioPlayerScreen(
                    snapshot = snapshot,
                    artworkBitmap = null,
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = { snapshot = snapshot.copy(positionMs = it) },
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
                    onOpenQueue = {},
                    onToggleAudiobookMode = { snapshot = snapshot.copy(isAudiobookMode = !snapshot.isAudiobookMode) }
                )
            }
        }

        composeRule.onNodeWithTag("audiobook_controls_bar").assertIsDisplayed()
        composeRule.onNodeWithText("HW Offload", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("audio_edit_metadata_btn").performClick()
        composeRule.onNodeWithTag("metadata_editor_dialog").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersThemeStudioBatteryCoreBackupRestoreAndSelfUpdater() {
        var settings by mutableStateOf(AppSettings())
        var updateDownloadClicked = false
        val fakeRelease = AvailableRelease(
            versionName = "2.1.0",
            title = "ApexMedia v2.1.0",
            releaseNotes = "Battery and subtitle improvements",
            apkAsset = GitHubReleaseAsset("ApexMedia-v2.1.0-arm64-v8a-release.apk", "https://example.invalid/a.apk", 4_200_000),
            checksumsAsset = null
        )

        composeRule.setContent {
            ApexMediaTheme(preset = settings.themePreset) {
                SettingsScreen(
                    settings = settings,
                    safRoots = emptyList(),
                    selfUpdateState = SelfUpdateState.UpdateAvailable(fakeRelease),
                    onOfflineOnlyChanged = { settings = settings.copy(offlineOnlyMode = it) },
                    onDefaultDecoderChanged = { settings = settings.copy(defaultDecoderMode = it) },
                    onDoubleTapSeekChanged = { settings = settings.copy(doubleTapSeekSeconds = it) },
                    onResumeOnConnectChanged = { settings = settings.copy(resumeOnConnect = it) },
                    onShowHiddenFilesChanged = { settings = settings.copy(showHiddenFiles = it) },
                    onAutoResumeVideosChanged = { settings = settings.copy(autoResumeVideos = it) },
                    onGaplessPlaybackChanged = { settings = settings.copy(gaplessPlayback = it) },
                    onKeepScreenOnChanged = { settings = settings.copy(keepScreenOnVideo = it) },
                    onRemoveSafRoot = {},
                    onRescanLibrary = {},
                    onThemePresetChanged = { settings = settings.copy(themePreset = it) },
                    onDownloadAndInstallUpdate = { _, _ -> updateDownloadClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("theme_studio_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("theme_preset_OLED_BLACK").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(ThemePreset.OLED_BLACK, settings.themePreset)

        composeRule.onNodeWithTag("battery_core_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("gesture_hud_studio_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_restore_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("self_updater_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("download_update_btn").performScrollTo().performClick()
        assertTrue(updateDownloadClicked)
    }

    @Test
    fun fileBrowserScreen_switchesBetweenVaultLanAndWifiDropModes() {
        var wifiToggled = false
        composeRule.setContent {
            ApexMediaTheme {
                FileBrowserScreen(
                    uiState = LibraryUiState(),
                    onPickSafFolder = {},
                    onOpenFolder = {},
                    onFilterSelected = {},
                    onToggleHiddenFiles = {},
                    onToggleSelection = {},
                    onClearSelection = {},
                    onPlayItem = { _, _ -> },
                    onRenameItem = { _, _ -> },
                    onDeleteItems = {},
                    onShareItems = {},
                    onToggleWifiDrop = { wifiToggled = true }
                )
            }
        }

        composeRule.onNodeWithTag("browser_mode_VAULT").performClick()
        composeRule.onNodeWithTag("private_vault_pane").assertIsDisplayed()

        composeRule.onNodeWithTag("browser_mode_LAN").performClick()
        composeRule.onNodeWithTag("lan_browser_pane").assertIsDisplayed()

        composeRule.onNodeWithTag("browser_mode_WIFI_DROP").performClick()
        composeRule.onNodeWithTag("wifi_drop_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_drop_toggle_btn").performClick()
        assertTrue(wifiToggled)
    }

    @Test
    fun videosLibraryScreen_rendersHeroBannerSeriesGroupsAndInsightsDialog() {
        var isSeriesMode by mutableStateOf(false)
        val group = SeriesGroup(
            seriesTitle = "Dark",
            folderPath = "TV/Dark",
            episodes = listOf(sampleVideo, sampleVideo.copy(id = "v_s01e02", title = "Dark S01E02")),
            watchedCount = 1,
            nextUpEpisode = sampleVideo
        )
        val state = LibraryUiState(
            videos = listOf(sampleVideo),
            seriesGroups = listOf(group),
            libraryInsights = LibraryInsights(totalVideos = 2, totalAudio = 10, uhd4kVideoCount = 1, losslessTrackCount = 4)
        )

        composeRule.setContent {
            ApexMediaTheme {
                VideosLibraryScreen(
                    uiState = state.copy(isSeriesGroupedView = isSeriesMode),
                    isExpanded = false,
                    onSearchChanged = {},
                    onSortChanged = {},
                    onSync = {},
                    onPlayItem = { _, _ -> },
                    onPlayNext = {},
                    onAddToQueue = {},
                    onToggleFavorite = {},
                    onOpenNetworkStream = { _, _ -> },
                    onToggleSeriesGroupedView = { isSeriesMode = !isSeriesMode }
                )
            }
        }

        composeRule.onNodeWithTag("cinema_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("video_series_toggle_btn").performClick()
        composeRule.onNodeWithTag("series_groups_list").assertIsDisplayed()

        composeRule.onNodeWithTag("library_insights_btn").performClick()
        composeRule.onNodeWithTag("library_insights_dialog").assertIsDisplayed()
    }

    @Test
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun videoPlayerScreen_rendersDualSubtitlesUpNextCardAndChaptersSheet() {
        var minimizedToFloating = false
        val testPlayer = androidx.media3.test.utils.TestExoPlayerBuilder(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        ).build()
        try {
            val snap = PlaybackSnapshot(
                queue = listOf(sampleVideo),
                currentIndex = 0,
                isPlaying = true,
                playbackMode = PlaybackMode.NORMAL,
                activeSubtitleCues = listOf(SubtitleCue(0L, 5000L, "Primary subtitle line")),
                activeSecondarySubtitleCues = listOf(SubtitleCue(0L, 5000L, "Secondary dual language line")),
                chapters = listOf(
                    MediaChapter(0, "Opening Titles", 0L, 90_000L),
                    MediaChapter(1, "The Cave", 90_000L, 600_000L)
                ),
                upNextCandidate = sampleVideo.copy(id = "v_s01e02", title = "Dark S01E02"),
                upNextCountdownSec = 4
            )
            var uiState by mutableStateOf(
                VideoPlayerUiState(
                    controlsVisible = true,
                    gestureHudConfig = GestureHudConfig(kidsLockMode = true)
                )
            )

            composeRule.setContent {
                ApexMediaTheme {
                    VideoPlayerScreen(
                        snapshot = snap,
                        uiState = uiState,
                        exoPlayerProvider = { testPlayer },
                        onBack = {},
                        onEnterPip = {},
                        onPickExternalSubtitle = {},
                        onToggleControls = {},
                        onToggleLock = {},
                        onUnlockPressed = {},
                        onOpenSheet = { uiState = uiState.copy(activeSheet = it) },
                        onCloseSheet = { uiState = uiState.copy(activeSheet = PlayerSheet.NONE) },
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
                        onToggleBackgroundAudio = {},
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
                        onUpdateEqBand = { _, _ -> },
                        onMinimizeToFloating = { minimizedToFloating = true }
                    )
                }
            }

            composeRule.onNodeWithTag("subtitle_overlay").assertIsDisplayed()
            composeRule.onNodeWithTag("secondary_subtitle_overlay").assertIsDisplayed()
            composeRule.onNodeWithTag("up_next_countdown_card").assertIsDisplayed()
            composeRule.onNodeWithTag("video_floating_mini_btn").performSemanticsAction(SemanticsActions.OnClick)
            assertTrue(minimizedToFloating)

            composeRule.onNodeWithTag("video_chapters_pill").performSemanticsAction(SemanticsActions.OnClick)
            composeRule.onNodeWithTag("chapters_sheet").assertIsDisplayed()
        } finally {
            testPlayer.release()
        }
    }
}
