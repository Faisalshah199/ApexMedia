package com.apexmedia.player.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.TrackPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["mediaType"]),
        Index(value = ["folderPath"]),
        Index(value = ["title"]),
        Index(value = ["artist"]),
        Index(value = ["album"]),
        Index(value = ["genre"]),
        Index(value = ["storageSource"]),
        Index(value = ["lastPlayedAtMs"]),
        Index(value = ["dateAddedSec"])
    ]
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val title: String,
    val displayName: String,
    val mediaType: String,
    val storageSource: String,
    val mimeType: String,
    val folderPath: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val bitrate: Int,
    val artist: String,
    val album: String,
    val genre: String,
    val trackNumber: Int,
    val year: Int,
    val albumId: Long,
    val artworkUri: String?,
    val replayGainTrackDb: Float?,
    val replayGainAlbumDb: Float?,
    val replayGainPeak: Float?,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val resumePositionMs: Long,
    val playCount: Int,
    val lastPlayedAtMs: Long,
    val isCompleted: Boolean
)

@Entity(tableName = "track_preferences")
data class TrackPreferencesEntity(
    @PrimaryKey val mediaId: String,
    val resumePositionMs: Long = 0L,
    val audioTrackId: String? = null,
    val audioDelayByTrackJson: String = "{}",
    val subtitleTrackId: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val subtitleEncoding: String = SubtitleEncoding.AUTO.name,
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val decoderMode: String = DecoderMode.AUTO.name,
    val aspectRatioMode: String = AspectRatioMode.FIT.name
)

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["playedAtMs"]), Index(value = ["mediaId"])]
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val uri: String,
    val title: String,
    val mediaType: String,
    val playedAtMs: Long,
    val positionMs: Long,
    val durationMs: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId", "sortOrder"]), Index(value = ["mediaId"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val mediaId: String,
    val sortOrder: Int
)

@Entity(tableName = "saf_roots")
data class SafRootEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMs: Long,
    val lastScannedAtMs: Long = 0L
)

@Entity(
    tableName = "media_bookmarks",
    indices = [Index(value = ["mediaId", "positionMs"])]
)
data class MediaBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "saved_streams",
    indices = [Index(value = ["url"], unique = true)]
)
data class SavedStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val title: String,
    val category: String,
    val createdAtMs: Long
)

@Entity(tableName = "series_skip_rules")
data class SeriesSkipRuleEntity(
    @PrimaryKey val folderKey: String,
    val introSkipSec: Int = 85,
    val outroSkipSec: Int = 0,
    val autoSkipEnabled: Boolean = false
)

@Entity(
    tableName = "vault_entries",
    indices = [Index(value = ["targetPath"], unique = true)]
)
data class VaultEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetPath: String, // folderPath or mediaId
    val isFolder: Boolean,
    val label: String,
    val lockedAtMs: Long
)

@Entity(tableName = "device_dsp_profiles")
data class DeviceDspProfileEntity(
    @PrimaryKey val outputRoute: String,
    val dspConfigJson: String
)

@Entity(
    tableName = "network_shares",
    indices = [Index(value = ["baseUrl"], unique = true)]
)
data class NetworkShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String,
    val baseUrl: String,
    val username: String,
    val createdAtMs: Long
)

fun MediaBookmarkEntity.toDomain() = com.apexmedia.player.core.model.MediaBookmark(
    id = id,
    mediaId = mediaId,
    positionMs = positionMs,
    label = label,
    createdAtMs = createdAtMs
)

fun SavedStreamEntity.toDomain() = com.apexmedia.player.core.model.SavedStream(
    id = id,
    url = url,
    title = title,
    category = category,
    createdAtMs = createdAtMs
)

fun SeriesSkipRuleEntity.toDomain() = com.apexmedia.player.core.model.SeriesSkipRule(
    folderKey = folderKey,
    introSkipSec = introSkipSec,
    outroSkipSec = outroSkipSec,
    autoSkipEnabled = autoSkipEnabled
)

fun com.apexmedia.player.core.model.SeriesSkipRule.toEntity() = SeriesSkipRuleEntity(
    folderKey = folderKey,
    introSkipSec = introSkipSec,
    outroSkipSec = outroSkipSec,
    autoSkipEnabled = autoSkipEnabled
)

fun NetworkShareEntity.toDomain() = com.apexmedia.player.core.model.NetworkShare(
    id = id,
    name = name,
    protocol = protocol,
    baseUrl = baseUrl,
    username = username,
    createdAtMs = createdAtMs
)

fun com.apexmedia.player.core.model.NetworkShare.toEntity() = NetworkShareEntity(
    id = id,
    name = name,
    protocol = protocol,
    baseUrl = baseUrl,
    username = username,
    createdAtMs = createdAtMs
)

fun DeviceDspProfileEntity.toDomain(): com.apexmedia.player.core.model.DeviceDspProfile? {
    val route = runCatching {
        com.apexmedia.player.core.model.AudioOutputRoute.valueOf(outputRoute)
    }.getOrNull() ?: return null
    val cfg = runCatching {
        prefsJson.decodeFromString<com.apexmedia.player.core.model.DspConfig>(dspConfigJson)
    }.getOrDefault(com.apexmedia.player.core.model.DspConfig())
    return com.apexmedia.player.core.model.DeviceDspProfile(outputRoute = route, dspConfig = cfg)
}

fun com.apexmedia.player.core.model.DeviceDspProfile.toEntity() = DeviceDspProfileEntity(
    outputRoute = outputRoute.name,
    dspConfigJson = prefsJson.encodeToString(dspConfig)
)

data class IndexedFileSignature(
    val id: String,
    val dateModifiedSec: Long,
    val sizeBytes: Long,
    val isFavorite: Boolean,
    val resumePositionMs: Long,
    val playCount: Int,
    val lastPlayedAtMs: Long,
    val isCompleted: Boolean
)

data class PlaylistWithCountRow(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int
)

private val prefsJson = Json { ignoreUnknownKeys = true }

fun MediaItemEntity.toDomain(): MediaItem = MediaItem(
    id = id,
    uri = uri,
    title = title,
    displayName = displayName,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.VIDEO),
    storageSource = runCatching { StorageSource.valueOf(storageSource) }.getOrDefault(StorageSource.MEDIA_STORE),
    mimeType = mimeType,
    folderPath = folderPath,
    folderName = folderName,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAddedSec = dateAddedSec,
    dateModifiedSec = dateModifiedSec,
    width = width,
    height = height,
    frameRate = frameRate,
    bitrate = bitrate,
    artist = artist,
    album = album,
    genre = genre,
    trackNumber = trackNumber,
    year = year,
    albumId = albumId,
    artworkUri = artworkUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    replayGainPeak = replayGainPeak,
    isFavorite = isFavorite,
    isHidden = isHidden,
    resumePositionMs = resumePositionMs,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs,
    isCompleted = isCompleted
)

fun MediaItem.toEntity(): MediaItemEntity = MediaItemEntity(
    id = id,
    uri = uri,
    title = title,
    displayName = displayName,
    mediaType = mediaType.name,
    storageSource = storageSource.name,
    mimeType = mimeType,
    folderPath = folderPath,
    folderName = folderName,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAddedSec = dateAddedSec,
    dateModifiedSec = dateModifiedSec,
    width = width,
    height = height,
    frameRate = frameRate,
    bitrate = bitrate,
    artist = artist,
    album = album,
    genre = genre,
    trackNumber = trackNumber,
    year = year,
    albumId = albumId,
    artworkUri = artworkUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    replayGainPeak = replayGainPeak,
    isFavorite = isFavorite,
    isHidden = isHidden,
    resumePositionMs = resumePositionMs,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs,
    isCompleted = isCompleted
)

fun TrackPreferencesEntity.toDomain(): TrackPreferences = TrackPreferences(
    mediaId = mediaId,
    resumePositionMs = resumePositionMs,
    audioTrackId = audioTrackId,
    audioDelayByTrackMs = runCatching {
        prefsJson.decodeFromString<Map<String, Long>>(audioDelayByTrackJson)
    }.getOrDefault(emptyMap()),
    subtitleTrackId = subtitleTrackId,
    externalSubtitleUri = externalSubtitleUri,
    subtitleDelayMs = subtitleDelayMs,
    subtitleEncoding = runCatching { SubtitleEncoding.valueOf(subtitleEncoding) }
        .getOrDefault(SubtitleEncoding.AUTO),
    playbackSpeed = playbackSpeed.coerceIn(0.25f, 4.0f),
    pitchCorrection = pitchCorrection,
    decoderMode = runCatching { DecoderMode.valueOf(decoderMode) }.getOrDefault(DecoderMode.AUTO),
    aspectRatioMode = runCatching { AspectRatioMode.valueOf(aspectRatioMode) }.getOrDefault(AspectRatioMode.FIT)
)

fun TrackPreferences.toEntity(): TrackPreferencesEntity = TrackPreferencesEntity(
    mediaId = mediaId,
    resumePositionMs = resumePositionMs,
    audioTrackId = audioTrackId,
    audioDelayByTrackJson = prefsJson.encodeToString(audioDelayByTrackMs),
    subtitleTrackId = subtitleTrackId,
    externalSubtitleUri = externalSubtitleUri,
    subtitleDelayMs = subtitleDelayMs,
    subtitleEncoding = subtitleEncoding.name,
    playbackSpeed = playbackSpeed.coerceIn(0.25f, 4.0f),
    pitchCorrection = pitchCorrection,
    decoderMode = decoderMode.name,
    aspectRatioMode = aspectRatioMode.name
)
