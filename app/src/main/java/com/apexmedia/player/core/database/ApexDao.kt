package com.apexmedia.player.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {

    @Query("SELECT * FROM media_items WHERE (:includeHidden = 1 OR isHidden = 0) ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = :mediaType AND (:includeHidden = 1 OR isHidden = 0) ORDER BY title COLLATE NOCASE ASC")
    fun observeByType(mediaType: String, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isFavorite = 1 AND (:includeHidden = 1 OR isHidden = 0) ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE lastPlayedAtMs > 0 AND (:includeHidden = 1 OR isHidden = 0) ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE (:includeHidden = 1 OR isHidden = 0) ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE playCount > 0 AND (:includeHidden = 1 OR isHidden = 0) ORDER BY playCount DESC, lastPlayedAtMs DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query(
        """
        SELECT * FROM media_items
        WHERE (:includeHidden = 1 OR isHidden = 0)
          AND (
            title LIKE '%' || :query || '%' COLLATE NOCASE
            OR displayName LIKE '%' || :query || '%' COLLATE NOCASE
            OR artist LIKE '%' || :query || '%' COLLATE NOCASE
            OR album LIKE '%' || :query || '%' COLLATE NOCASE
            OR genre LIKE '%' || :query || '%' COLLATE NOCASE
            OR folderName LIKE '%' || :query || '%' COLLATE NOCASE
          )
        ORDER BY
          CASE WHEN title LIKE :query || '%' COLLATE NOCASE THEN 0 ELSE 1 END,
          title COLLATE NOCASE ASC
        LIMIT 200
        """
    )
    fun search(query: String, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE folderPath = :folderPath AND (:includeHidden = 1 OR isHidden = 0) ORDER BY title COLLATE NOCASE ASC")
    fun observeByFolder(folderPath: String, includeHidden: Boolean): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE mediaType = :mediaType AND (:includeHidden = 1 OR isHidden = 0) ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllByTypeSync(mediaType: String, includeHidden: Boolean = false): List<MediaItemEntity>

    @Query("SELECT id, dateModifiedSec, sizeBytes, isFavorite, resumePositionMs, playCount, lastPlayedAtMs, isCompleted FROM media_items WHERE storageSource = :source")
    suspend fun getSignaturesBySource(source: String): List<IndexedFileSignature>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaItemEntity)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query(
        """
        UPDATE media_items
        SET resumePositionMs = :resumePositionMs,
            lastPlayedAtMs = :playedAtMs,
            playCount = playCount + :playCountIncrement,
            isCompleted = :isCompleted
        WHERE id = :id
        """
    )
    suspend fun updatePlaybackProgress(
        id: String,
        resumePositionMs: Long,
        playedAtMs: Long,
        playCountIncrement: Int,
        isCompleted: Boolean
    )

    @Query("UPDATE media_items SET title = :newTitle, displayName = :newDisplayName, uri = :newUri WHERE id = :id")
    suspend fun updateRenamedItem(id: String, newTitle: String, newDisplayName: String, newUri: String)
}

@Dao
interface TrackPreferencesDao {
    @Query("SELECT * FROM track_preferences WHERE mediaId = :mediaId LIMIT 1")
    fun observe(mediaId: String): Flow<TrackPreferencesEntity?>

    @Query("SELECT * FROM track_preferences WHERE mediaId = :mediaId LIMIT 1")
    suspend fun get(mediaId: String): TrackPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackPreferencesEntity)

    @Query("DELETE FROM track_preferences WHERE mediaId NOT IN (SELECT id FROM media_items)")
    suspend fun deleteOrphans(): Int
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY playedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<PlaybackHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()

    @Query("DELETE FROM playback_history WHERE mediaId = :mediaId")
    suspend fun deleteByMediaId(mediaId: String)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.createdAtMs, COUNT(pt.mediaId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.createdAtMs DESC
        """
    )
    fun observePlaylists(): Flow<List<PlaylistWithCountRow>>

    @Query(
        """
        SELECT m.*
        FROM media_items m
        INNER JOIN playlist_tracks pt ON m.id = pt.mediaId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.sortOrder ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<MediaItemEntity>>

    @Query(
        """
        SELECT m.*
        FROM media_items m
        INNER JOIN playlist_tracks pt ON m.id = pt.mediaId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.sortOrder ASC
        """
    )
    suspend fun getTracksForPlaylistSync(playlistId: Long): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextSortOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackRef(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeTrackRef(playlistId: Long, mediaId: String)

    @Query("DELETE FROM playlist_tracks WHERE mediaId NOT IN (SELECT id FROM media_items)")
    suspend fun deleteOrphanTracks(): Int

    @Transaction
    suspend fun addTrack(playlistId: Long, mediaId: String) {
        val next = nextSortOrder(playlistId)
        insertTrackRef(PlaylistTrackCrossRef(playlistId = playlistId, mediaId = mediaId, sortOrder = next))
    }

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: Long, mediaIds: List<String>) {
        deleteAllTracksForPlaylist(playlistId)
        mediaIds.forEachIndexed { idx, mediaId ->
            insertTrackRef(PlaylistTrackCrossRef(playlistId = playlistId, mediaId = mediaId, sortOrder = idx))
        }
    }

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteAllTracksForPlaylist(playlistId: Long)
}

@Dao
interface SafRootDao {
    @Query("SELECT * FROM saf_roots ORDER BY addedAtMs DESC")
    fun observeRoots(): Flow<List<SafRootEntity>>

    @Query("SELECT * FROM saf_roots")
    suspend fun getAllRoots(): List<SafRootEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoot(root: SafRootEntity)

    @Query("DELETE FROM saf_roots WHERE treeUri = :treeUri")
    suspend fun deleteRoot(treeUri: String)

    @Query("UPDATE saf_roots SET lastScannedAtMs = :timestampMs WHERE treeUri = :treeUri")
    suspend fun updateLastScanned(treeUri: String, timestampMs: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM media_bookmarks WHERE mediaId = :mediaId ORDER BY positionMs ASC")
    fun observeForMedia(mediaId: String): Flow<List<MediaBookmarkEntity>>

    @Query("SELECT * FROM media_bookmarks WHERE mediaId = :mediaId ORDER BY positionMs ASC")
    suspend fun getForMediaSync(mediaId: String): List<MediaBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: MediaBookmarkEntity): Long

    @Query("DELETE FROM media_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM media_bookmarks WHERE mediaId NOT IN (SELECT id FROM media_items)")
    suspend fun deleteOrphans(): Int
}

@Dao
interface SavedStreamDao {
    @Query("SELECT * FROM saved_streams ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SavedStreamEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stream: SavedStreamEntity): Long

    @Query("DELETE FROM saved_streams WHERE id = :id")
    suspend fun deleteById(id: Long)
}
