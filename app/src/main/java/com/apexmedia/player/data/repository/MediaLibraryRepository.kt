package com.apexmedia.player.data.repository

import android.content.Intent
import android.net.Uri
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.database.BookmarkDao
import com.apexmedia.player.core.database.DeviceDspProfileDao
import com.apexmedia.player.core.database.HistoryDao
import com.apexmedia.player.core.database.MediaBookmarkEntity
import com.apexmedia.player.core.database.MediaDao
import com.apexmedia.player.core.database.NetworkShareDao
import com.apexmedia.player.core.database.PlaybackHistoryEntity
import com.apexmedia.player.core.database.PlaylistDao
import com.apexmedia.player.core.database.PlaylistEntity
import com.apexmedia.player.core.database.SafRootDao
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.database.SavedStreamDao
import com.apexmedia.player.core.database.SavedStreamEntity
import com.apexmedia.player.core.database.SeriesSkipRuleDao
import com.apexmedia.player.core.database.TrackPreferencesDao
import com.apexmedia.player.core.database.VaultDao
import com.apexmedia.player.core.database.VaultEntryEntity
import com.apexmedia.player.core.database.toDomain
import com.apexmedia.player.core.database.toEntity
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DeviceDspProfile
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.FolderNode
import com.apexmedia.player.core.model.LibraryInsights
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SavedStream
import com.apexmedia.player.core.model.SeriesSkipRule
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.TrackPreferences
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.IncrementalIndexer
import com.apexmedia.player.core.storage.MediaStorageScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private val bookmarkDao: BookmarkDao,
    private val savedStreamDao: SavedStreamDao,
    private val seriesSkipRuleDao: SeriesSkipRuleDao,
    private val vaultDao: VaultDao,
    private val deviceDspProfileDao: DeviceDspProfileDao,
    private val networkShareDao: NetworkShareDao,
    private val scanner: MediaStorageScanner,
    private val fileOps: FileOperationsManager,
    private val dispatchers: DispatcherProvider
) {

    // Session-scoped Vault unlock state: always starts LOCKED on cold start
    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    fun setVaultUnlocked(unlocked: Boolean) {
        _isVaultUnlocked.value = unlocked
    }

    fun observeVaultEntries(): Flow<List<VaultEntryEntity>> = vaultDao.observeAll()

    suspend fun lockInVault(targetPath: String, isFolder: Boolean, label: String) = withContext(dispatchers.io) {
        vaultDao.upsert(
            VaultEntryEntity(
                targetPath = targetPath,
                isFolder = isFolder,
                label = label.ifBlank { targetPath.substringAfterLast('/') },
                lockedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeFromVault(targetPath: String) = withContext(dispatchers.io) {
        vaultDao.deleteByTargetPath(targetPath)
    }

    private fun Flow<List<MediaItem>>.applyVaultFilter(): Flow<List<MediaItem>> =
        combine(this, vaultDao.observeAll(), _isVaultUnlocked) { items, entries, unlocked ->
            if (unlocked || entries.isEmpty()) {
                items
            } else {
                val lockedFolders = entries.filter { it.isFolder }.map { it.targetPath }.toSet()
                val lockedIds = entries.filterNot { it.isFolder }.map { it.targetPath }.toSet()
                items.filterNot { item ->
                    item.id in lockedIds ||
                        item.folderPath in lockedFolders ||
                        lockedFolders.any { folder -> folder.isNotBlank() && item.folderPath.startsWith("$folder/") }
                }
            }
        }

    fun observeAllMedia(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeAll(includeHidden).map { rows -> rows.map { it.toDomain() } }.applyVaultFilter()

    fun observeVideos(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeByType(MediaType.VIDEO.name, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeAudio(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeByType(MediaType.AUDIO.name, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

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
        mediaDao.observeByFolder(folderPath, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeFavorites(includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.observeFavorites(includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeRecentlyPlayed(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeRecentlyPlayed(limit, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeRecentlyAdded(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeRecentlyAdded(limit, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeMostPlayed(includeHidden: Boolean, limit: Int = 50): Flow<List<MediaItem>> =
        mediaDao.observeMostPlayed(limit, includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun search(query: String, includeHidden: Boolean): Flow<List<MediaItem>> =
        mediaDao.search(query.trim(), includeHidden)
            .map { rows -> rows.map { it.toDomain() } }
            .applyVaultFilter()

    fun observeSmartPlaylist(kind: SmartPlaylistKind, includeHidden: Boolean): Flow<List<MediaItem>> =
        observeAllMedia(includeHidden).map { all -> filterSmartPlaylist(all, kind) }

    fun observeLibraryInsights(includeHidden: Boolean): Flow<LibraryInsights> =
        observeAllMedia(includeHidden).map { computeLibraryInsights(it) }

    fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { rows ->
            rows.map { Playlist(id = it.id, name = it.name, createdAtMs = it.createdAtMs, trackCount = it.trackCount) }
        }

    fun observePlaylistTracks(playlistId: Long): Flow<List<MediaItem>> =
        playlistDao.observeTracksForPlaylist(playlistId).map { rows -> rows.map { it.toDomain() } }

    fun observeHistory(limit: Int = 100): Flow<List<PlaybackHistoryEntity>> =
        historyDao.observeRecent(limit)

    fun observeSafRoots(): Flow<List<SafRootEntity>> = safRootDao.observeRoots()

    // Series Skip Rules (Per-Series Auto-Skip Intro/Outro)
    fun observeSeriesSkipRules(): Flow<List<SeriesSkipRule>> =
        seriesSkipRuleDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun getSeriesSkipRule(folderKey: String): SeriesSkipRule? = withContext(dispatchers.io) {
        seriesSkipRuleDao.getByFolderKey(folderKey)?.toDomain()
    }

    suspend fun saveSeriesSkipRule(rule: SeriesSkipRule) = withContext(dispatchers.io) {
        seriesSkipRuleDao.upsert(rule.toEntity())
    }

    suspend fun deleteSeriesSkipRule(folderKey: String) = withContext(dispatchers.io) {
        seriesSkipRuleDao.deleteByFolderKey(folderKey)
    }

    // Per-Device Auto-Switching DSP Profiles
    fun observeDeviceDspProfiles(): Flow<List<DeviceDspProfile>> =
        deviceDspProfileDao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    suspend fun getDeviceDspProfile(route: AudioOutputRoute): DeviceDspProfile? = withContext(dispatchers.io) {
        deviceDspProfileDao.getByRoute(route.name)?.toDomain()
    }

    suspend fun saveDeviceDspProfile(route: AudioOutputRoute, config: DspConfig) = withContext(dispatchers.io) {
        deviceDspProfileDao.upsert(DeviceDspProfile(outputRoute = route, dspConfig = config).toEntity())
    }

    suspend fun deleteDeviceDspProfile(route: AudioOutputRoute) = withContext(dispatchers.io) {
        deviceDspProfileDao.deleteByRoute(route.name)
    }

    // LAN / WebDAV Network Shares
    fun observeNetworkShares(): Flow<List<NetworkShare>> =
        networkShareDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun saveNetworkShare(share: NetworkShare): Long = withContext(dispatchers.io) {
        networkShareDao.upsert(share.toEntity())
    }

    suspend fun deleteNetworkShare(id: Long) = withContext(dispatchers.io) {
        networkShareDao.deleteById(id)
    }

    suspend fun updateMediaMetadata(
        mediaId: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: Int,
        artworkUri: String?
    ) = withContext(dispatchers.io) {
        mediaDao.updateMetadata(
            id = mediaId,
            title = title.trim().ifBlank { "Untitled" },
            artist = artist.trim().ifBlank { "Unknown Artist" },
            album = album.trim().ifBlank { "Unknown Album" },
            genre = genre.trim().ifBlank { "Unknown Genre" },
            year = year.coerceIn(0, 9999),
            artworkUri = artworkUri?.takeIf { it.isNotBlank() }
        )
    }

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

    fun observeBookmarksForMedia(mediaId: String): Flow<List<MediaBookmark>> =
        bookmarkDao.observeForMedia(mediaId).map { rows -> rows.map { it.toDomain() } }

    suspend fun getBookmarksForMedia(mediaId: String): List<MediaBookmark> =
        withContext(dispatchers.io) {
            bookmarkDao.getForMediaSync(mediaId).map { it.toDomain() }
        }

    suspend fun addBookmark(mediaId: String, positionMs: Long, label: String): Long =
        withContext(dispatchers.io) {
            bookmarkDao.insert(
                MediaBookmarkEntity(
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

    fun observeSavedStreams(): Flow<List<SavedStream>> =
        savedStreamDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun saveStream(url: String, title: String, category: String = "Stream"): Long =
        withContext(dispatchers.io) {
            savedStreamDao.upsert(
                SavedStreamEntity(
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
        private val LOSSLESS_EXTENSIONS = setOf("flac", "alac", "wav", "aiff", "dsf", "wv", "ape")

        fun isLosslessAudio(item: MediaItem): Boolean {
            if (item.mediaType != MediaType.AUDIO) return false
            val ext = item.displayName.substringAfterLast('.', "").lowercase()
            return ext in LOSSLESS_EXTENSIONS ||
                item.mimeType.contains("flac", ignoreCase = true) ||
                item.mimeType.contains("wav", ignoreCase = true) ||
                item.mimeType.contains("alac", ignoreCase = true)
        }

        fun filterSmartPlaylist(items: List<MediaItem>, kind: SmartPlaylistKind): List<MediaItem> = when (kind) {
            SmartPlaylistKind.LOSSLESS_AUDIO -> items.filter { isLosslessAudio(it) }.sortedBy { it.title.lowercase() }
            SmartPlaylistKind.FEATURE_MOVIES -> items.filter {
                it.mediaType == MediaType.VIDEO && it.durationMs >= 45 * 60_000L
            }.sortedByDescending { it.durationMs }
            SmartPlaylistKind.UNWATCHED_VIDEOS -> items.filter {
                it.mediaType == MediaType.VIDEO && it.playCount == 0 && !it.isCompleted
            }.sortedByDescending { it.dateAddedSec }
            SmartPlaylistKind.SHORT_CLIPS -> items.filter {
                it.mediaType == MediaType.VIDEO && it.durationMs in 1L..(5 * 60_000L)
            }.sortedByDescending { it.dateAddedSec }
            SmartPlaylistKind.TOP_PLAYED -> items.filter { it.playCount > 0 }
                .sortedWith(compareByDescending<MediaItem> { it.playCount }.thenByDescending { it.lastPlayedAtMs })
                .take(50)
            SmartPlaylistKind.RECENTLY_ADDED -> items.sortedByDescending { it.dateAddedSec }.take(50)
        }

        fun computeLibraryInsights(items: List<MediaItem>): LibraryInsights {
            val videos = items.filter { it.mediaType == MediaType.VIDEO }
            val audio = items.filter { it.mediaType == MediaType.AUDIO }
            val topArtist = audio
                .filter { it.artist.isNotBlank() && it.artist != "Unknown Artist" }
                .groupBy { it.artist }
                .maxByOrNull { (_, list) -> list.sumOf { it.playCount.coerceAtLeast(1) } }
                ?.key
            val topGenre = audio
                .filter { it.genre.isNotBlank() && it.genre != "Unknown Genre" }
                .groupBy { it.genre }
                .maxByOrNull { (_, list) -> list.size }
                ?.key
            return LibraryInsights(
                totalVideos = videos.size,
                totalAudio = audio.size,
                totalStorageBytes = items.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                totalWatchTimeMs = items.sumOf {
                    if (it.isCompleted) it.durationMs * it.playCount.coerceAtLeast(1)
                    else it.resumePositionMs + (it.durationMs * (it.playCount - 1).coerceAtLeast(0))
                },
                losslessTrackCount = audio.count { isLosslessAudio(it) },
                uhd4kVideoCount = videos.count { it.width >= 3840 || it.height >= 2160 },
                topArtist = topArtist,
                topGenre = topGenre
            )
        }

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
