package com.apexmedia.player.data.repository

import android.content.Intent
import android.net.Uri
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.database.HistoryDao
import com.apexmedia.player.core.database.MediaDao
import com.apexmedia.player.core.database.PlaybackHistoryEntity
import com.apexmedia.player.core.database.PlaylistDao
import com.apexmedia.player.core.database.PlaylistEntity
import com.apexmedia.player.core.database.SafRootDao
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.database.TrackPreferencesDao
import com.apexmedia.player.core.database.toDomain
import com.apexmedia.player.core.database.toEntity
import com.apexmedia.player.core.model.FolderNode
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.TrackPreferences
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.IncrementalIndexer
import com.apexmedia.player.core.storage.MediaStorageScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class SyncReport(
    val upsertedCount: Int,
    val orphansRemoved: Int,
    val unchangedCount: Int
)

data class AlbumSummary(
    val album: String,
    val artist: String,
    val albumId: Long,
    val artworkUri: String?,
    val trackCount: Int,
    val totalDurationMs: Long
)

data class ArtistSummary(
    val artist: String,
    val albumCount: Int,
    val trackCount: Int
)

data class GenreSummary(
    val genre: String,
    val trackCount: Int
)

@Singleton
class MediaLibraryRepository @Inject constructor(
    private val mediaDao: MediaDao,
    private val trackPreferencesDao: TrackPreferencesDao,
    private val historyDao: HistoryDao,
    private val playlistDao: PlaylistDao,
    private val safRootDao: SafRootDao,
    private val bookmarkDao: com.apexmedia.player.core.database.BookmarkDao,
    private val savedStreamDao: com.apexmedia.player.core.database.SavedStreamDao,
    private val scanner: MediaStorageScanner,
    private val fileOps: FileOperationsManager,
    private val dispatchers: DispatcherProvider
) {

    fun observeAllMedia(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeAll(includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeVideos(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeByType(MediaType.VIDEO.name, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeAudio(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeByType(MediaType.AUDIO.name, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeAlbums(includeHidden: Boolean): Flow<List<AlbumSummary>> =
        observeAudio(includeHidden).map { tracks ->
            tracks.groupBy { it.album }
                .map { (album, list) ->
                    AlbumSummary(
                        album = album,
                        artist = list.first().artist,
                        albumId = list.first().albumId,
                        artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                        trackCount = list.size,
                        totalDurationMs = list.sumOf { it.durationMs }
                    )
                }
                .sortedBy { it.album.lowercase() }
        }

    fun observeArtists(includeHidden: Boolean): Flow<List<ArtistSummary>> =
        observeAudio(includeHidden).map { tracks ->
            tracks.groupBy { it.artist }
                .map { (artist, list) ->
                    ArtistSummary(
                        artist = artist,
                        albumCount = list.map { it.album }.distinct().size,
                        trackCount = list.size
                    )
                }
                .sortedBy { it.artist.lowercase() }
        }

    fun observeGenres(includeHidden: Boolean): Flow<List<GenreSummary>> =
        observeAudio(includeHidden).map { tracks ->
            tracks.groupBy { it.genre }
                .map { (genre, list) -> GenreSummary(genre = genre, trackCount = list.size) }
                .sortedBy { it.genre.lowercase() }
        }

    fun observeFolders(includeHidden: Boolean): Flow<List<FolderNode>> =
        observeAllMedia(includeHidden).map { items ->
            items.groupBy { it.folderPath }
                .map { (path, group) ->
                    val first = group.first()
                    FolderNode(
                        path = path,
                        name = first.folderName.ifBlank { path.substringAfterLast('/').ifBlank { "Root" } },
                        storageSource = first.storageSource,
                        videoCount = group.count { it.mediaType == MediaType.VIDEO },
                        audioCount = group.count { it.mediaType == MediaType.AUDIO },
                        isHidden = group.all { it.isHidden } || path.split('/').any { it.startsWith(".") },
                        totalSizeBytes = group.sumOf { it.sizeBytes }
                    )
                }
                .sortedBy { it.name.lowercase() }
        }

    fun observeByFolder(folderPath: String, includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeByFolder(folderPath, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeFavorites(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeFavorites(includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeRecentlyPlayed(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeRecentlyPlayed(limit, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeRecentlyAdded(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeRecentlyAdded(limit, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observeMostPlayed(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeMostPlayed(limit, includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun search(query: String, includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.search(query.trim(), includeHidden).map { rows -> rows.map { it.toDomain() } }

    fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { rows ->
            rows.map { Playlist(id = it.id, name = it.name, createdAtMs = it.createdAtMs, trackCount = it.trackCount) }
        }

    fun observePlaylistTracks(playlistId: Long): Flow<List<MediaItem>> =
        playlistDao.observeTracksForPlaylist(playlistId).map { rows -> rows.map { it.toDomain() } }

    fun observeHistory(limit: Int = 100): Flow<List<PlaybackHistoryEntity>> =
        historyDao.observeRecent(limit)

    fun observeSafRoots(): Flow<List<SafRootEntity>> = safRootDao.observeRoots()

    suspend fun getMediaById(id: String): MediaItem? = withContext(dispatchers.io) {
        mediaDao.getById(id)?.toDomain()
    }

    suspend fun getMediaByUri(uri: String): MediaItem? = withContext(dispatchers.io) {
        mediaDao.getByUri(uri)?.toDomain()
    }

    suspend fun getTrackPreferences(mediaId: String): TrackPreferences = withContext(dispatchers.io) {
        trackPreferencesDao.get(mediaId)?.toDomain() ?: TrackPreferences(mediaId = mediaId)
    }

    suspend fun saveTrackPreferences(preferences: TrackPreferences) = withContext(dispatchers.io) {
        trackPreferencesDao.upsert(preferences.toEntity())
    }

    suspend fun syncAllStorage(): SyncReport = withContext(dispatchers.io) {
        val msDiscovered = scanner.scanMediaStore()
        val msExisting = mediaDao.getSignaturesBySource(StorageSource.MEDIA_STORE.name)
        val msDiff = IncrementalIndexer.computeDiff(msDiscovered, msExisting)

        if (msDiff.toUpsert.isNotEmpty()) {
            mediaDao.upsertAll(msDiff.toUpsert.map { it.toEntity() })
        }
        if (msDiff.orphanIds.isNotEmpty()) {
            mediaDao.deleteByIds(msDiff.orphanIds)
        }

        val safRoots = safRootDao.getAllRoots()
        val safDiscovered = ArrayList<MediaItem>()
        val now = System.currentTimeMillis()
        for (root in safRoots) {
            val uri = runCatching { Uri.parse(root.treeUri) }.getOrNull() ?: continue
            safDiscovered.addAll(scanner.scanSafTree(uri))
            safRootDao.updateLastScanned(root.treeUri, now)
        }
        val safExisting = mediaDao.getSignaturesBySource(StorageSource.SAF_TREE.name)
        val safDiff = IncrementalIndexer.computeDiff(safDiscovered, safExisting)
        if (safDiff.toUpsert.isNotEmpty()) {
            mediaDao.upsertAll(safDiff.toUpsert.map { it.toEntity() })
        }
        if (safDiff.orphanIds.isNotEmpty()) {
            mediaDao.deleteByIds(safDiff.orphanIds)
        }

        // Clean orphaned cross-references, preferences, and bookmarks
        trackPreferencesDao.deleteOrphans()
        playlistDao.deleteOrphanTracks()
        bookmarkDao.deleteOrphans()

        SyncReport(
            upsertedCount = msDiff.toUpsert.size + safDiff.toUpsert.size,
            orphansRemoved = msDiff.orphanIds.size + safDiff.orphanIds.size,
            unchangedCount = msDiff.unchangedCount + safDiff.unchangedCount
        )
    }

    fun observeBookmarksForMedia(mediaId: String): Flow<List<com.apexmedia.player.core.model.MediaBookmark>> =
        bookmarkDao.observeForMedia(mediaId).map { rows -> rows.map { it.toDomain() } }

    suspend fun getBookmarksForMedia(mediaId: String): List<com.apexmedia.player.core.model.MediaBookmark> =
        withContext(dispatchers.io) {
            bookmarkDao.getForMediaSync(mediaId).map { it.toDomain() }
        }

    suspend fun addBookmark(mediaId: String, positionMs: Long, label: String): Long =
        withContext(dispatchers.io) {
            bookmarkDao.insert(
                com.apexmedia.player.core.database.MediaBookmarkEntity(
                    mediaId = mediaId,
                    positionMs = positionMs.coerceAtLeast(0L),
                    label = label.trim().ifBlank { "Bookmark ${FormatUtils.formatDuration(positionMs)}" },
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

    suspend fun deleteBookmark(bookmarkId: Long) = withContext(dispatchers.io) {
        bookmarkDao.deleteById(bookmarkId)
    }

    fun observeSavedStreams(): Flow<List<com.apexmedia.player.core.model.SavedStream>> =
        savedStreamDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun saveStream(url: String, title: String, category: String = "Stream"): Long =
        withContext(dispatchers.io) {
            savedStreamDao.upsert(
                com.apexmedia.player.core.database.SavedStreamEntity(
                    url = url.trim(),
                    title = title.trim().ifBlank { url.substringAfterLast('/').ifBlank { "Live Stream" } },
                    category = category.trim().ifBlank { "Stream" },
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

    suspend fun deleteSavedStream(id: Long) = withContext(dispatchers.io) {
        savedStreamDao.deleteById(id)
    }

    suspend fun addSafRoot(treeUri: Uri, displayName: String): SyncReport = withContext(dispatchers.io) {
        safRootDao.upsertRoot(
            SafRootEntity(
                treeUri = treeUri.toString(),
                displayName = displayName.ifBlank { "External Folder" },
                addedAtMs = System.currentTimeMillis()
            )
        )
        syncAllStorage()
    }

    suspend fun removeSafRoot(treeUri: String): SyncReport = withContext(dispatchers.io) {
        safRootDao.deleteRoot(treeUri)
        syncAllStorage()
    }

    suspend fun toggleFavorite(mediaId: String) = withContext(dispatchers.io) {
        val current = mediaDao.getById(mediaId) ?: return@withContext
        mediaDao.setFavorite(mediaId, !current.isFavorite)
    }

    suspend fun recordPlaybackProgress(
        item: MediaItem,
        positionMs: Long,
        durationMs: Long,
        incrementPlayCount: Boolean
    ) = withContext(dispatchers.io) {
        val completed = durationMs > 0L && positionMs >= (durationMs * 0.95).toLong()
        val storedResume = when {
            completed -> 0L
            positionMs < 3000L -> 0L
            else -> positionMs
        }
        val now = System.currentTimeMillis()
        mediaDao.updatePlaybackProgress(
            id = item.id,
            resumePositionMs = storedResume,
            playedAtMs = now,
            playCountIncrement = if (incrementPlayCount) 1 else 0,
            isCompleted = completed
        )
        val existingPrefs = trackPreferencesDao.get(item.id)?.toDomain() ?: TrackPreferences(mediaId = item.id)
        trackPreferencesDao.upsert(existingPrefs.copy(resumePositionMs = storedResume).toEntity())

        if (incrementPlayCount) {
            historyDao.insert(
                PlaybackHistoryEntity(
                    mediaId = item.id,
                    uri = item.uri,
                    title = item.title,
                    mediaType = item.mediaType.name,
                    playedAtMs = now,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            )
        }
    }

    suspend fun createPlaylist(name: String, initialTrackIds: List<String> = emptyList()): Long =
        withContext(dispatchers.io) {
            val id = playlistDao.insertPlaylist(
                PlaylistEntity(name = name.trim().ifBlank { "Playlist" }, createdAtMs = System.currentTimeMillis())
            )
            if (initialTrackIds.isNotEmpty()) {
                playlistDao.replacePlaylistTracks(id, initialTrackIds)
            }
            id
        }

    suspend fun addTrackToPlaylist(playlistId: Long, mediaId: String) = withContext(dispatchers.io) {
        playlistDao.addTrack(playlistId, mediaId)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, mediaId: String) = withContext(dispatchers.io) {
        playlistDao.removeTrackRef(playlistId, mediaId)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(dispatchers.io) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun clearHistory() = withContext(dispatchers.io) {
        historyDao.clearAll()
    }

    suspend fun renameMediaItem(item: MediaItem, newDisplayName: String): FileOperationResult =
        withContext(dispatchers.io) {
            val result = fileOps.renameItem(item, newDisplayName)
            if (result is FileOperationResult.Success) {
                val updatedUri = result.updatedUris[item.id] ?: item.uri
                mediaDao.updateRenamedItem(
                    id = item.id,
                    newTitle = newDisplayName.substringBeforeLast('.'),
                    newDisplayName = newDisplayName,
                    newUri = updatedUri
                )
            }
            result
        }

    suspend fun deleteMediaItems(items: List<MediaItem>): FileOperationResult =
        withContext(dispatchers.io) {
            val result = fileOps.deleteItems(items)
            if (result is FileOperationResult.Success && result.affectedIds.isNotEmpty()) {
                mediaDao.deleteByIds(result.affectedIds)
                trackPreferencesDao.deleteOrphans()
                playlistDao.deleteOrphanTracks()
            }
            result
        }

    suspend fun confirmDeletedIds(ids: List<String>) = withContext(dispatchers.io) {
        if (ids.isNotEmpty()) {
            mediaDao.deleteByIds(ids)
            trackPreferencesDao.deleteOrphans()
            playlistDao.deleteOrphanTracks()
        }
    }

    fun buildShareIntent(items: List<MediaItem>): Intent? = fileOps.buildShareIntent(items)

    fun findAdjacentSubtitles(item: MediaItem): List<Pair<String, Uri>> = scanner.findAdjacentSubtitles(item)

    fun createNetworkStreamItem(url: String, customTitle: String? = null): MediaItem {
        val trimmed = url.trim()
        val inferredType = FormatUtils.detectMediaType(trimmed, null) ?: MediaType.VIDEO
        val displayTitle = customTitle?.takeIf { it.isNotBlank() }
            ?: trimmed.substringAfterLast('/').substringBefore('?').ifBlank { trimmed }
        return MediaItem(
            id = "stream_${trimmed.hashCode().toUInt().toString(16)}",
            uri = trimmed,
            title = displayTitle,
            displayName = displayTitle,
            mediaType = inferredType,
            storageSource = StorageSource.NETWORK_STREAM,
            folderPath = "streams://network",
            folderName = "Network Streams"
        )
    }

    companion object {
        fun sortMedia(items: List<MediaItem>, order: SortOrder): List<MediaItem> = when (order) {
            SortOrder.NAME_ASC -> items.sortedBy { it.title.lowercase() }
            SortOrder.NAME_DESC -> items.sortedByDescending { it.title.lowercase() }
            SortOrder.DATE_DESC -> items.sortedByDescending { it.dateModifiedSec }
            SortOrder.DATE_ASC -> items.sortedBy { it.dateModifiedSec }
            SortOrder.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
            SortOrder.DURATION_DESC -> items.sortedByDescending { it.durationMs }
        }
    }
}
