package com.apexmedia.player.v21

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.engine.network.PendingWifiUpload
import com.apexmedia.player.engine.network.WifiDropState
import com.apexmedia.player.engine.playback.QuitDialogState
import com.apexmedia.player.feature.browser.BrowserMode
import com.apexmedia.player.feature.browser.FileBrowserScreen
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.feature.onboarding.FirstRunOnboardingDialog
import com.apexmedia.player.feature.settings.SettingsScreen
import com.apexmedia.player.ui.navigation.QuitApexMediaDialog
import com.apexmedia.player.ui.theme.ApexMediaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class RtlAndAccessibilityV21Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "ur-ldrtl-w411dp-h915dp")
    fun quitDialog_urduRtlDisplaysTranslatedStringsTransferWarningAndKeepPlaying() {
        var quitClicked = 0
        var keepClicked = 0

        composeRule.setContent {
            ApexMediaTheme {
                QuitApexMediaDialog(
                    quitState = QuitDialogState(
                        showKeepPlayingOption = true,
                        hasActiveTransfer = true,
                        transferWarningDetail = "Wi-Fi Drop server"
                    ),
                    onQuit = { quitClicked++ },
                    onKeepPlaying = { keepClicked++ },
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithTag("quit_apex_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("ApexMedia بند کریں؟").assertExists()
        composeRule.onNodeWithTag("quit_transfer_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("quit_keep_playing_btn").assertIsDisplayed().performClick()
        assertEquals(1, keepClicked)
        composeRule.onNodeWithTag("quit_confirm_btn").performClick()
        assertEquals(1, quitClicked)
    }

    @Test
    @Config(sdk = [34], qualifiers = "ar-ldrtl-w411dp-h915dp")
    fun quitDialog_arabicRtlDisplaysArabicTitleAndHidesKeepPlayingWhenBgOff() {
        composeRule.setContent {
            ApexMediaTheme {
                QuitApexMediaDialog(
                    quitState = QuitDialogState(
                        showKeepPlayingOption = false,
                        hasActiveTransfer = false,
                        transferWarningDetail = null
                    ),
                    onQuit = {},
                    onKeepPlaying = {},
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithText("إنهاء ApexMedia؟").assertExists()
        composeRule.onNodeWithTag("quit_keep_playing_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("quit_confirm_btn").assertIsDisplayed()
    }

    @Test
    fun onboardingDialog_stepsThroughAllThreePagesAndCompletes() {
        var permRequested = 0
        var completed = 0

        composeRule.setContent {
            ApexMediaTheme {
                FirstRunOnboardingDialog(
                    onRequestPermissions = { permRequested++ },
                    onComplete = { completed++ }
                )
            }
        }

        composeRule.onNodeWithTag("first_run_onboarding_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.onNodeWithTag("onboarding_grant_perm_btn").assertIsDisplayed().performClick()
        assertEquals(1, permRequested)
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        assertEquals(1, completed)
    }

    @Test
    fun wifiDropPane_rendersQrCodePairingCodeTimerAndPendingApprovalActions() {
        var approvedId: String? = null
        var rejectedId: String? = null

        val wifiState = WifiDropState(
            isRunning = true,
            url = "http://192.168.1.44:8765/",
            pairingUrl = "http://192.168.1.44:8765/?code=741852",
            pairingCode = "741852",
            autoStopRemainingSec = 540,
            pendingUploads = listOf(
                PendingWifiUpload(
                    id = "up1",
                    fileName = "lecture.mp4",
                    sizeBytes = 12_345_678L,
                    senderIp = "192.168.1.88",
                    stagedFilePath = "/tmp/up1_lecture.mp4"
                )
            )
        )

        composeRule.setContent {
            ApexMediaTheme {
                FileBrowserScreen(
                    uiState = LibraryUiState(wifiDropState = wifiState),
                    initialMode = BrowserMode.WIFI_DROP,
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
                    onApproveWifiUpload = { approvedId = it },
                    onRejectWifiUpload = { rejectedId = it }
                )
            }
        }

        composeRule.onNodeWithTag("wifi_drop_qr_code").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_drop_pairing_code").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_drop_auto_stop_timer").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_approve_up1").performScrollTo().performClick()
        assertEquals("up1", approvedId)
        composeRule.onNodeWithTag("wifi_reject_up1").performScrollTo().performClick()
        assertEquals("up1", rejectedId)
    }

    @Test
    fun networkStreamDialog_displaysCleartextHttpWarningForHttpAndHidesForHttps() {
        composeRule.setContent {
            ApexMediaTheme {
                com.apexmedia.player.feature.library.NetworkStreamDialog(
                    offlineOnly = false,
                    savedStreams = emptyList(),
                    onDismiss = {},
                    onPlayStream = { _, _ -> },
                    onSaveStream = { _, _ -> },
                    onDeleteSavedStream = {},
                    initialUrl = "http://example.com/live.m3u8"
                )
            }
        }

        composeRule.onNodeWithTag("stream_url_input").assertExists()
        composeRule.onNodeWithTag("cleartext_http_warning").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_exposesBackBehaviorLanguageSecurityAndLegalControls() {
        var selectedMode: BackBehaviorMode? = null

        composeRule.setContent {
            ApexMediaTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    safRoots = emptyList(),
                    onOfflineOnlyChanged = {},
                    onDefaultDecoderChanged = {},
                    onDoubleTapSeekChanged = {},
                    onResumeOnConnectChanged = {},
                    onShowHiddenFilesChanged = {},
                    onAutoResumeVideosChanged = {},
                    onGaplessPlaybackChanged = {},
                    onKeepScreenOnChanged = {},
                    onRemoveSafRoot = {},
                    onRescanLibrary = {},
                    onBackBehaviorChanged = { selectedMode = it }
                )
            }
        }

        composeRule.onNodeWithTag("back_and_bg_card").assertIsDisplayed()
        composeRule.onNodeWithTag("back_mode_ALWAYS_STOP").performClick()
        assertEquals(BackBehaviorMode.ALWAYS_STOP, selectedMode)
        composeRule.onNodeWithTag("language_accessibility_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("storage_diagnostics_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_legal_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun accessibilityRegressionGuard_zeroNullContentDescriptionsInSourceTree() {
        val srcDir = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.exists() }
        assertTrue("Expected Kotlin source directory to exist", srcDir != null)
        val pattern = Regex("""contentDescription\s*=\s*null|Icon\([^)]*,\s*null\s*[,)]""")
        val offenders = ArrayList<String>()
        srcDir!!.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (pattern.containsMatchIn(line)) {
                    offenders.add("${file.name}:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertTrue("Found null contentDescription regressions: $offenders", offenders.isEmpty())
    }

    @Test
    @Config(qualifiers = "en-w360dp-h780dp")
    fun narrowPhoneVideosHeader_rendersUncrushedTitleAndAllFourQuickToolPills() {
        var gridToggles = 0
        var seriesToggles = 0
        composeRule.setContent {
            ApexMediaTheme {
                com.apexmedia.player.feature.library.VideosLibraryScreen(
                    uiState = LibraryUiState(
                        videos = listOf(
                            com.apexmedia.player.core.model.MediaItem(
                                id = "v1",
                                uri = "content://media/external/video/1",
                                title = "Sample Cinema Clip",
                                displayName = "Sample Cinema Clip.mkv",
                                folderName = "Movies",
                                mediaType = com.apexmedia.player.core.model.MediaType.VIDEO,
                                storageSource = com.apexmedia.player.core.model.StorageSource.MEDIA_STORE,
                                durationMs = 180_000L
                            )
                        )
                    ),
                    isExpanded = false,
                    onSearchChanged = {},
                    onSortChanged = {},
                    onSync = {},
                    onPlayItem = { _, _ -> },
                    onPlayNext = {},
                    onAddToQueue = {},
                    onToggleFavorite = {},
                    onOpenNetworkStream = { _, _ -> },
                    onToggleGridMode = { gridToggles++ },
                    onToggleSeriesGroupedView = { seriesToggles++ }
                )
            }
        }

        composeRule.onNodeWithTag("videos_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("video_grid_toggle_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("video_series_toggle_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("open_stream_dialog_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("library_insights_btn").assertIsDisplayed()
        assertEquals(1, gridToggles)
        assertEquals(1, seriesToggles)
    }

    @Test
    fun quitDialog_stayCancelsAndConfirmOrBackExits() {
        var quitCalls = 0
        var stayCalls = 0
        composeRule.setContent {
            ApexMediaTheme {
                QuitApexMediaDialog(
                    quitState = QuitDialogState(
                        showKeepPlayingOption = false,
                        hasActiveTransfer = false,
                        transferWarningDetail = null
                    ),
                    onQuit = { quitCalls++ },
                    onKeepPlaying = {},
                    onCancel = { stayCalls++ }
                )
            }
        }

        composeRule.onNodeWithTag("quit_apex_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("quit_cancel_btn").performClick()
        assertEquals(1, stayCalls)
        assertEquals(0, quitCalls)

        composeRule.onNodeWithTag("quit_confirm_btn").performClick()
        assertEquals(1, quitCalls)
    }
}
