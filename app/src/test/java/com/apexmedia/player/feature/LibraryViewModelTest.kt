package com.apexmedia.player.feature

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.FakeSettingsRepository
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.storage.BackupRestoreManager
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import com.apexmedia.player.core.storage.OfflineMetadataEditor
import com.apexmedia.player.createTestRepository
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.dsp.PlatformAudioEffectsController
import com.apexmedia.player.engine.network.WifiDropServer
import com.apexmedia.player.engine.playback.MediaClipExporter
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.updater.GitHubSelfUpdater
import com.apexmedia.player.feature.library.LibraryViewModel
import com.apexmedia.player.feature.library.MusicTab
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryViewModelTest {

    private lateinit var context: Context
    private lateinit var db: ApexDatabase
    private lateinit var controller: PlaybackController
    private lateinit var repository: MediaLibraryRepository
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var backupManager: BackupRestoreManager
    private lateinit var metadataEditor: OfflineMetadataEditor
    private lateinit var wifiDropServer: WifiDropServer
    private lateinit var selfUpdater: GitHubSelfUpdater
    private val testDispatcher = UnconfinedTestDispatcher()

    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ApexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepo = FakeSettingsRepository()
        val scanner = object : MediaStorageScanner {
            override suspend fun scanMediaStore(): List<MediaItem> = listOf(
                MediaItem(
                    id = "v_alpha",
                    uri = "content://media/external/video/media/1",
                    title = "Alpha Movie",
                    displayName = "alpha.mkv",
                    mediaType = MediaType.VIDEO,
                    storageSource = StorageSource.MEDIA_STORE,
                    folderPath = "Movies",
                    folderName = "Movies",
                    durationMs = 5_000_000L,
                    sizeBytes = 500_000_000L
                ),
                MediaItem(
                    id = "v_zeta",
                    uri = "content://media/external/video/media/2",
                    title = "Zeta Clip",
                    displayName = "zeta.mp4",
                    mediaType = MediaType.VIDEO,
                    storageSource = StorageSource.MEDIA_STORE,
                    folderPath = "Movies",
                    folderName = "Movies",
                    durationMs = 120_000L,
                    sizeBytes = 900_000_000L
                )
            )
            override suspend fun scanSafTree(treeUri: Uri): List<MediaItem> = emptyList()
            override fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>> = emptyList()
        }
        val fileOps = object : FileOperationsManager {
            override suspend fun renameItem(item: MediaItem, newDisplayName: String) = FileOperationResult.Success(listOf(item.id))
            override suspend fun deleteItems(items: List<MediaItem>) = FileOperationResult.Success(items.map { it.id })
            override fun buildShareIntent(items: List<MediaItem>): Intent? = Intent(Intent.ACTION_SEND)
        }
        repository = createTestRepository(db, scanner, fileOps, dispatchers)
        controller = PlaybackController(
            context = context,
            repository = repository,
            settingsRepository = settingsRepo,
            metadataExtractor = MediaMetadataExtractor(context, dispatchers),
            platformAudioEffects = PlatformAudioEffectsController(),
            clipExporter = MediaClipExporter(context, dispatchers),
            dispatchers = dispatchers
        )
        backupManager = BackupRestoreManager(
            context = context,
            settingsRepository = settingsRepo,
            playlistDao = db.playlistDao(),
            bookmarkDao = db.bookmarkDao(),
            savedStreamDao = db.savedStreamDao(),
            seriesSkipRuleDao = db.seriesSkipRuleDao(),
            deviceDspProfileDao = db.deviceDspProfileDao(),
            networkShareDao = db.networkShareDao(),
            trackPreferencesDao = db.trackPreferencesDao(),
            dispatchers = dispatchers
        )
        metadataEditor = OfflineMetadataEditor(context, repository, dispatchers)
        wifiDropServer = WifiDropServer(context, dispatchers)
        selfUpdater = GitHubSelfUpdater(context, dispatchers)
    }

    @After
    fun tearDown() {
        wifiDropServer.stop()
        controller.release()
        shadowOf(Looper.getMainLooper()).idle()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun libraryViewModel_persistsSearchSortTabFolderAndHandlesSelection() = runTest(testDispatcher) {
        val saved = SavedStateHandle()
        val vm = LibraryViewModel(
            savedStateHandle = saved,
            repository = repository,
            settingsRepository = settingsRepo,
            playbackController = controller,
            backupRestoreManager = backupManager,
            offlineMetadataEditor = metadataEditor,
            wifiDropServer = wifiDropServer,
            selfUpdater = selfUpdater
        )

        // Sync directly through repository + ViewModel actions
        val syncReport = repository.syncAllStorage()
        assertEquals(2, syncReport.upsertedCount)

        vm.onSearchQueryChanged("Alpha")
        vm.onSortOrderSelected(SortOrder.SIZE_DESC)
        vm.onMusicTabSelected(MusicTab.ALBUMS)
        vm.openFolder("Movies")
        vm.toggleSelection("v_alpha")
        vm.toggleSelection("v_zeta")

        // Verify SavedStateHandle persisted navigation/filter state across process death
        assertEquals("Alpha", saved.get<String>("library_search_query"))
        assertEquals(SortOrder.SIZE_DESC.name, saved.get<String>("library_sort_order"))
        assertEquals(MusicTab.ALBUMS.name, saved.get<String>("library_music_tab"))
        assertEquals("Movies", saved.get<String>("library_active_folder"))

        // Verify sorting & search via repository + ViewModel state
        val sorted = MediaLibraryRepository.sortMedia(
            repository.observeVideos(includeHidden = false).first(),
            SortOrder.SIZE_DESC
        )
        assertEquals("v_zeta", sorted.first().id)
        val searchMatches = repository.search("Alpha", includeHidden = false).first()
        assertEquals(listOf("v_alpha"), searchMatches.map { it.id })

        val selectionState = vm.uiState.first { it.selectedIds.size == 2 }
        assertTrue(selectionState.isSelectionMode)
        vm.clearSelection()
        assertTrue(vm.uiState.first { !it.isSelectionMode }.selectedIds.isEmpty())
    }
}
