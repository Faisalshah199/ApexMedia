package com.apexmedia.player.storage

import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.TrackPreferences
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import com.apexmedia.player.data.repository.MediaLibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IncrementalIndexerAndRoomTest {

    private lateinit var database: ApexDatabase
    private lateinit var fakeScanner: FakeScanner
    private lateinit var repository: MediaLibraryRepository

    private class FakeScanner : MediaStorageScanner {
        var mediaStoreItems: List<MediaItem> = emptyList()
        var safItemsByTree: MutableMap<String, List<MediaItem>> = mutableMapOf()
        override suspend fun scanMediaStore(): List<MediaItem> = mediaStoreItems
        override suspend fun scanSafTree(treeUri: Uri): List<MediaItem> =
            safItemsByTree[treeUri.toString()].orEmpty()
        override fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>> = emptyList()
    }

    private class FakeFileOps : FileOperationsManager {
        override suspend fun renameItem(item: MediaItem, newDisplayName: String): FileOperationResult =
            FileOperationResult.Success(listOf(item.id), mapOf(item.id to item.uri))
        override suspend fun deleteItems(items: List<MediaItem>): FileOperationResult =
            FileOperationResult.Success(items.map { it.id })
        override fun buildShareIntent(items: List<MediaItem>): Intent? = Intent(Intent.ACTION_SEND)
    }

    private val immediateDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ApexDatabase::class.java
        ).allowMainThreadQueries().build()

        fakeScanner = FakeScanner()
        repository = MediaLibraryRepository(
            mediaDao = database.mediaDao(),
            trackPreferencesDao = database.trackPreferencesDao(),
            historyDao = database.historyDao(),
            playlistDao = database.playlistDao(),
            safRootDao = database.safRootDao(),
            bookmarkDao = database.bookmarkDao(),
            savedStreamDao = database.savedStreamDao(),
            scanner = fakeScanner,
            fileOps = FakeFileOps(),
            dispatchers = immediateDispatchers
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun bookmarksAndSavedStreams_persistSortAndCleanOrphansOnSync() = runTest {
        val movie = MediaItem(
            id = "ms_video_bm",
            uri = "content://media/external/video/media/77",
            title = "Dune Part Two",
            displayName = "dune2.mkv",
            mediaType = MediaType.VIDEO,
            storageSource = StorageSource.MEDIA_STORE,
            durationMs = 9_960_000L,
            sizeBytes = 5_000_000_000L,
            dateModifiedSec = 1000L
        )
        fakeScanner.mediaStoreItems = listOf(movie)
        repository.syncAllStorage()

        repository.addBookmark("ms_video_bm", 90_000L, "Worm Ride")
        repository.addBookmark("ms_video_bm", 30_000L, "Opening")
        val ordered = repository.getBookmarksForMedia("ms_video_bm")
        assertEquals(listOf("Opening", "Worm Ride"), ordered.map { it.label })

        // Deleting media item cleans orphaned bookmarks on sync
        fakeScanner.mediaStoreItems = emptyList()
        repository.syncAllStorage()
        assertTrue(repository.getBookmarksForMedia("ms_video_bm").isEmpty())

        // Saved stream bookmark CRUD
        val streamId = repository.saveStream("https://streams.local/ch1.m3u8", "Chill Lo-Fi TV")
        val streams = repository.observeSavedStreams().first()
        assertEquals(1, streams.size)
        assertEquals("Chill Lo-Fi TV", streams.first().title)
        repository.deleteSavedStream(streamId)
        assertTrue(repository.observeSavedStreams().first().isEmpty())
    }

    @Test
    fun incrementalSync_preservesUserStateSkipsUnchangedAndCleansOrphansAcrossTables() = runTest {
        val v1 = MediaItem(
            id = "ms_video_1",
            uri = "content://media/external/video/media/1",
            title = "Blade Runner",
            displayName = "blade_runner.mkv",
            mediaType = MediaType.VIDEO,
            storageSource = StorageSource.MEDIA_STORE,
            folderPath = "Movies/SciFi",
            folderName = "SciFi",
            durationMs = 7_200_000L,
            sizeBytes = 2_500_000_000L,
            dateModifiedSec = 1000L
        )
        val a1 = MediaItem(
            id = "ms_audio_1",
            uri = "content://media/external/audio/media/1",
            title = "Time",
            displayName = "time.flac",
            mediaType = MediaType.AUDIO,
            storageSource = StorageSource.MEDIA_STORE,
            folderPath = "Music/OST",
            folderName = "OST",
            artist = "Hans Zimmer",
            album = "Inception",
            genre = "Soundtrack",
            durationMs = 275_000L,
            sizeBytes = 42_000_000L,
            dateModifiedSec = 2000L
        )
        val hiddenFile = MediaItem(
            id = "ms_video_hidden",
            uri = "content://media/external/video/media/2",
            title = ".secret",
            displayName = ".secret.mp4",
            mediaType = MediaType.VIDEO,
            storageSource = StorageSource.MEDIA_STORE,
            folderPath = "Movies/.vault",
            folderName = ".vault",
            durationMs = 60_000L,
            sizeBytes = 10_000_000L,
            dateModifiedSec = 1500L,
            isHidden = true
        )

        fakeScanner.mediaStoreItems = listOf(v1, a1, hiddenFile)

        // First sync: 3 inserted
        val report1 = repository.syncAllStorage()
        assertEquals(3, report1.upsertedCount)
        assertEquals(0, report1.orphansRemoved)

        // Mark favorite, record resume position, save per-track audio delay, add to playlist
        repository.toggleFavorite("ms_video_1")
        repository.recordPlaybackProgress(v1, positionMs = 120_000L, durationMs = 7_200_000L, incrementPlayCount = true)
        repository.saveTrackPreferences(
            TrackPreferences(
                mediaId = "ms_video_1",
                resumePositionMs = 120_000L,
                audioDelayByTrackMs = mapOf("audio_0_0" to 250L, "audio_0_1" to -150L),
                subtitleDelayMs = 300L
            )
        )
        val playlistId = repository.createPlaylist("Favorites Mix", listOf("ms_video_1", "ms_audio_1"))

        // Second sync with identical metadata -> 0 upserts, 3 unchanged
        val report2 = repository.syncAllStorage()
        assertEquals(0, report2.upsertedCount)
        assertEquals(3, report2.unchangedCount)
        assertEquals(0, report2.orphansRemoved)

        // Third sync: v1 file modified (size changed), a1 deleted from disk -> orphan cleanup must run!
        fakeScanner.mediaStoreItems = listOf(
            v1.copy(sizeBytes = 2_600_000_000L, dateModifiedSec = 3000L),
            hiddenFile
        )
        val report3 = repository.syncAllStorage()
        assertEquals(1, report3.upsertedCount)
        assertEquals(1, report3.unchangedCount)
        assertEquals(1, report3.orphansRemoved)

        // Verify v1 kept favorite, resume position, playCount, and per-track audio delays
        val reloadedV1 = repository.getMediaById("ms_video_1")
        assertNotNull(reloadedV1)
        assertTrue(reloadedV1!!.isFavorite)
        assertEquals(120_000L, reloadedV1.resumePositionMs)
        assertEquals(1, reloadedV1.playCount)
        val prefs = repository.getTrackPreferences("ms_video_1")
        assertEquals(250L, prefs.audioDelayByTrackMs["audio_0_0"])
        assertEquals(-150L, prefs.audioDelayByTrackMs["audio_0_1"])
        assertEquals(300L, prefs.subtitleDelayMs)

        // Verify deleted a1 removed from media_items AND playlist cross-ref cleaned
        assertNull(repository.getMediaById("ms_audio_1"))
        val playlistTracks = repository.observePlaylistTracks(playlistId).first()
        assertEquals(listOf("ms_video_1"), playlistTracks.map { it.id })

        // Verify hidden file toggle filtering & instant search
        assertEquals(1, repository.observeVideos(includeHidden = false).first().size)
        assertEquals(2, repository.observeVideos(includeHidden = true).first().size)
        assertEquals(1, repository.search("Blade", includeHidden = false).first().size)
        assertEquals(1, repository.search("SciFi", includeHidden = false).first().size)
    }

    @Test
    fun safRootAddAndRemove_indexesTreeAndRemovesOrphansOnUnmount() = runTest {
        val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/SDCARD%3AMovies")
        val safClip = MediaItem(
            id = "saf_clip_1",
            uri = "content://com.android.externalstorage.documents/tree/SDCARD%3AMovies/document/clip.webm",
            title = "Safari Clip",
            displayName = "clip.webm",
            mediaType = MediaType.VIDEO,
            storageSource = StorageSource.SAF_TREE,
            folderPath = "saf://SDCARD/Movies",
            folderName = "Movies",
            durationMs = 95_000L,
            sizeBytes = 55_000_000L,
            dateModifiedSec = 5000L
        )
        fakeScanner.safItemsByTree[treeUri.toString()] = listOf(safClip)

        val addReport = repository.addSafRoot(treeUri, "SDCard Movies")
        assertEquals(1, addReport.upsertedCount)
        assertNotNull(repository.getMediaById("saf_clip_1"))

        val removeReport = repository.removeSafRoot(treeUri.toString())
        assertEquals(1, removeReport.orphansRemoved)
        assertNull(repository.getMediaById("saf_clip_1"))
    }
}
