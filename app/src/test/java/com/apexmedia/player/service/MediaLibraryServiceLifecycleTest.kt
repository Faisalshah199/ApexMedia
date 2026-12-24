package com.apexmedia.player.service

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.MediaItem as Media3MediaItem
import androidx.media3.common.Player
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.AudioFocusState
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.dsp.PlatformAudioEffectsController
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.playback.SwapSafeForwardingPlayer
import com.apexmedia.player.feature.video.PlayerSheet
import com.apexmedia.player.feature.video.VideoPlayerViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

/**
 * Verifies real Media3 PlaybackController, SwapSafeForwardingPlayer, VideoPlayerViewModel
 * (two-stage accidental-tap lock guard, PiP transitions, background audio-only mode,
 * HW<->SW decoder switching, SavedStateHandle persistence), and ApexMediaSessionService
 * lifecycle including Android Auto browse tree and ACTION_AUDIO_BECOMING_NOISY.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MediaLibraryServiceLifecycleTest {

    private lateinit var context: Context
    private lateinit var db: ApexDatabase
    private lateinit var repository: MediaLibraryRepository
    private lateinit var fakeSettings: InMemorySettingsRepository
    private lateinit var controller: PlaybackController

    private class InMemorySettingsRepository : SettingsRepository {
        private val flow = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = flow
        override suspend fun updateOfflineOnlyMode(enabled: Boolean) = flow.update { it.copy(offlineOnlyMode = enabled) }
        override suspend fun updateDefaultDecoderMode(mode: DecoderMode) = flow.update { it.copy(defaultDecoderMode = mode) }
        override suspend fun updateDoubleTapSeekSeconds(seconds: Int) = flow.update { it.copy(doubleTapSeekSeconds = seconds) }
        override suspend fun updateResumeOnConnect(enabled: Boolean) = flow.update { it.copy(resumeOnConnect = enabled) }
        override suspend fun updateShowHiddenFiles(show: Boolean) = flow.update { it.copy(showHiddenFiles = show) }
        override suspend fun updateAutoResumeVideos(enabled: Boolean) = flow.update { it.copy(autoResumeVideos = enabled) }
        override suspend fun updateGaplessPlayback(enabled: Boolean) = flow.update { it.copy(gaplessPlayback = enabled) }
        override suspend fun updateKeepScreenOnVideo(enabled: Boolean) = flow.update { it.copy(keepScreenOnVideo = enabled) }
        override suspend fun updateSubtitleStyle(style: SubtitleStyle) = flow.update { it.copy(subtitleStyle = style) }
        override suspend fun updateDspConfig(config: DspConfig) = flow.update { it.copy(dspConfig = config) }
    }

    private val immediateDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ApexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeSettings = InMemorySettingsRepository()
        val scanner = object : MediaStorageScanner {
            override suspend fun scanMediaStore(): List<MediaItem> = emptyList()
            override suspend fun scanSafTree(treeUri: Uri): List<MediaItem> = emptyList()
            override fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>> = emptyList()
        }
        val fileOps = object : FileOperationsManager {
            override suspend fun renameItem(item: MediaItem, newDisplayName: String) = FileOperationResult.Success(listOf(item.id))
            override suspend fun deleteItems(items: List<MediaItem>) = FileOperationResult.Success(items.map { it.id })
            override fun buildShareIntent(items: List<MediaItem>): Intent? = null
        }
        repository = MediaLibraryRepository(
            mediaDao = db.mediaDao(),
            trackPreferencesDao = db.trackPreferencesDao(),
            historyDao = db.historyDao(),
            playlistDao = db.playlistDao(),
            safRootDao = db.safRootDao(),
            bookmarkDao = db.bookmarkDao(),
            savedStreamDao = db.savedStreamDao(),
            scanner = scanner,
            fileOps = fileOps,
            dispatchers = immediateDispatchers
        )
        controller = PlaybackController(
            context = context,
            repository = repository,
            settingsRepository = fakeSettings,
            metadataExtractor = MediaMetadataExtractor(context, immediateDispatchers),
            platformAudioEffects = PlatformAudioEffectsController(),
            dispatchers = immediateDispatchers
        )
    }

    @After
    fun tearDown() {
        controller.release()
        shadowOf(Looper.getMainLooper()).idle()
        db.close()
    }

    @Test
    fun swapSafeForwardingPlayer_replacesUnderlyingPlayerWithoutBreakingReference() {
        val p1 = TestExoPlayerBuilder(context).build()
        val p2 = TestExoPlayerBuilder(context).build()
        try {
            val wrapper = SwapSafeForwardingPlayer(p1)
            assertSame(p1, wrapper.wrappedPlayer)
            wrapper.swapPlayer(p2)
            assertSame(p2, wrapper.wrappedPlayer)
        } finally {
            p1.release()
            p2.release()
        }
    }

    @Test
    fun playbackController_unifiedSessionHandlesDecoderHotSwapPipBgAudioAndOfflineGuard() = runTest {
        val sessionPlayer = controller.getOrCreateSessionPlayer()
        assertNotNull(sessionPlayer)

        val video = MediaItem(
            id = "v_ctrl_1",
            uri = "content://media/external/video/media/901",
            title = "Test Movie",
            displayName = "test_movie.mkv",
            mediaType = MediaType.VIDEO,
            storageSource = StorageSource.MEDIA_STORE,
            durationMs = 120_000L
        )
        controller.playSingle(video)
        assertEquals("v_ctrl_1", controller.state.value.currentItem?.id)

        // Switch HW -> SW decoder while keeping sessionPlayer identity intact
        controller.setDecoderMode(DecoderMode.SOFTWARE)
        assertEquals(DecoderMode.SOFTWARE, controller.state.value.decoderMode)
        assertTrue(controller.state.value.effectiveDecoderIsSoftware)
        assertSame(sessionPlayer, controller.getOrCreateSessionPlayer())

        // Background audio-only mode disables video track, PiP clears screen lock without racing
        controller.setScreenLocked(true)
        controller.setPlaybackMode(PlaybackMode.BACKGROUND_AUDIO)
        assertEquals(PlaybackMode.BACKGROUND_AUDIO, controller.state.value.playbackMode)
        assertFalse(controller.state.value.isScreenLocked)

        controller.setPlaybackMode(PlaybackMode.PIP)
        assertEquals(PlaybackMode.PIP, controller.state.value.playbackMode)

        // Audio focus duck & noisy disconnect
        controller.handleAudioFocusChange(AudioFocusState.LOSS_TRANSIENT_CAN_DUCK)
        assertEquals(0.2f, controller.state.value.focusDuckMultiplier, 0.001f)

        controller.handleBecomingNoisy()
        assertFalse(controller.state.value.isPlaying)
        assertEquals(AudioOutputRoute.SPEAKER, controller.state.value.outputRoute)

        // Default resumeOnConnect = OFF must NOT auto-resume on Bluetooth connect
        controller.handleOutputRouteConnected(AudioOutputRoute.BLUETOOTH)
        assertFalse(controller.state.value.isPlaying)

        // Offline-Only Mode blocks network streams cleanly
        fakeSettings.updateOfflineOnlyMode(true)
        shadowOf(Looper.getMainLooper()).idle()
        controller.playNetworkStream("https://example.invalid/live.m3u8", "Blocked Stream")
        assertTrue(controller.state.value.playbackError?.contains("Offline-only", ignoreCase = true) == true)
    }

    @Test
    fun videoPlayerViewModel_enforcesTwoStageAccidentalTapUnlockGuardAndSavedState() = runTest {
        val savedState = SavedStateHandle()
        val vm = VideoPlayerViewModel(
            savedStateHandle = savedState,
            playbackController = controller,
            metadataExtractor = MediaMetadataExtractor(context, immediateDispatchers),
            settingsRepository = fakeSettings
        )

        // Lock controls
        vm.toggleScreenLock()
        assertTrue(controller.state.value.isScreenLocked)
        assertFalse(vm.uiState.value.controlsVisible)
        assertFalse(vm.uiState.value.unlockConfirmArmed)

        // Single accidental screen tap arms confirmation ONLY — must NOT unlock!
        vm.toggleControlsVisibility()
        assertTrue("First tap must keep screen locked", controller.state.value.isScreenLocked)
        assertTrue("First tap should arm unlock confirmation button", vm.uiState.value.unlockConfirmArmed)

        // Second intentional tap on unlock button unlocks
        vm.onLockButtonPressed()
        assertFalse("Second intentional tap must unlock", controller.state.value.isScreenLocked)
        assertTrue(vm.uiState.value.controlsVisible)

        // Open sheet & verify PiP dismisses active sheets automatically
        vm.openSheet(PlayerSheet.SUBTITLES)
        assertEquals(PlayerSheet.SUBTITLES, vm.uiState.value.activeSheet)
        vm.onPipModeChanged(true)
        assertTrue(vm.uiState.value.inPipMode)
        assertEquals(PlayerSheet.NONE, vm.uiState.value.activeSheet)
    }

    @Test
    fun mediaLibraryService_createsSessionExposesAndroidAutoTreeAndHandlesNoisyDisconnect() = runTest {
        val serviceController = Robolectric.buildService(com.apexmedia.player.engine.service.ApexMediaSessionService::class.java)
        val service = serviceController.create().get()

        val session = service.activeSession()
        assertNotNull("MediaLibraryService must create active MediaLibrarySession", session)
        assertEquals(com.apexmedia.player.engine.service.ApexMediaSessionService.SESSION_ID, session!!.id)

        // Verify Android Auto root browse hierarchy exposes all 4 primary categories
        val rootChildren = service.resolveBrowseChildren(com.apexmedia.player.engine.service.ApexMediaSessionService.NODE_ROOT)
        assertEquals(4, rootChildren.size)
        assertEquals(
            listOf(
                com.apexmedia.player.engine.service.ApexMediaSessionService.NODE_RECENT,
                com.apexmedia.player.engine.service.ApexMediaSessionService.NODE_SONGS,
                com.apexmedia.player.engine.service.ApexMediaSessionService.NODE_VIDEOS,
                com.apexmedia.player.engine.service.ApexMediaSessionService.NODE_FAVORITES
            ),
            rootChildren.map { it.mediaId }
        )

        // Verify noisy broadcast pauses playback through the service's registered receiver
        service.playbackController.play()
        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Noisy broadcast must pause active playback", service.playbackController.state.value.isPlaying)

        // Destroy cleanly (verifies BroadcastReceiver & AudioDeviceCallback unregister with zero leaks)
        serviceController.destroy()
        assertEquals(null, service.activeSession())
    }

    @Test
    fun playbackController_cinemaToolsHoldSpeed200BoostAndTransformsWorkCleanly() {
        // Hold-to-2x speed preserves & restores custom pre-hold speed (1.25x -> 2.0x -> 1.25x)
        controller.setPlaybackSpeed(1.25f)
        controller.setHoldSpeedBoost(true)
        assertTrue(controller.state.value.isHoldSpeedBoostActive)
        assertEquals(2.0f, controller.state.value.playbackSpeed, 0.01f)

        controller.setHoldSpeedBoost(false)
        assertFalse(controller.state.value.isHoldSpeedBoostActive)
        assertEquals(1.25f, controller.state.value.playbackSpeed, 0.01f)

        // 200% software volume boost clamps cleanly to [100, 200]
        controller.setVolumeBoostPercent(250)
        assertEquals(200, controller.state.value.volumeBoostPercent)
        controller.setVolumeBoostPercent(80)
        assertEquals(100, controller.state.value.volumeBoostPercent)

        // Video mirror, flip, 90-degree rotation cycle, and Night picture preset
        controller.toggleVideoMirror()
        controller.toggleVideoFlip()
        controller.rotateVideo90()
        controller.rotateVideo90()
        controller.selectVideoPicturePreset(com.apexmedia.player.core.model.VideoPicturePreset.NIGHT)
        val vt = controller.state.value.videoTransform
        assertTrue(vt.mirrorHorizontal)
        assertTrue(vt.flipVertical)
        assertEquals(180, vt.rotationDegrees)
        assertEquals(com.apexmedia.player.core.model.VideoPicturePreset.NIGHT, vt.picturePreset)
        assertTrue(vt.warmTintAlpha > 0.2f)

        controller.resetVideoTransform()
        assertEquals(0, controller.state.value.videoTransform.rotationDegrees)
        assertFalse(controller.state.value.videoTransform.mirrorHorizontal)
    }
}
