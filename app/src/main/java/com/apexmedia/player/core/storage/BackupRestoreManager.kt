package com.apexmedia.player.core.storage

import android.content.Context
import android.net.Uri
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.BookmarkDao
import com.apexmedia.player.core.database.DeviceDspProfileDao
import com.apexmedia.player.core.database.MediaBookmarkEntity
import com.apexmedia.player.core.database.NetworkShareDao
import com.apexmedia.player.core.database.PlaylistDao
import com.apexmedia.player.core.database.PlaylistEntity
import com.apexmedia.player.core.database.SavedStreamDao
import com.apexmedia.player.core.database.SavedStreamEntity
import com.apexmedia.player.core.database.SeriesSkipRuleDao
import com.apexmedia.player.core.database.TrackPreferencesDao
import com.apexmedia.player.core.database.TrackPreferencesEntity
import com.apexmedia.player.core.database.toDomain
import com.apexmedia.player.core.database.toEntity
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DeviceDspProfile
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.SeriesSkipRule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPlaylistEntry(
    val name: String,
    val createdAtMs: Long,
    val mediaIds: List<String>
)

@Serializable
data class BackupBookmarkEntry(
    val mediaId: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long
)

@Serializable
data class BackupStreamEntry(
    val url: String,
    val title: String,
    val category: String,
    val createdAtMs: Long
)

@Serializable
data class BackupTrackPrefEntry(
    val mediaId: String,
    val resumePositionMs: Long,
    val audioTrackId: String? = null,
    val audioDelayByTrackJson: String = "{}",
    val subtitleTrackId: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val subtitleEncoding: String = "AUTO",
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val decoderMode: String = "AUTO",
    val aspectRatioMode: String = "FIT"
)

@Serializable
data class ApexBackupPayload(
    val schemaVersion: Int = 2,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val playlists: List<BackupPlaylistEntry> = emptyList(),
    val bookmarks: List<BackupBookmarkEntry> = emptyList(),
    val savedStreams: List<BackupStreamEntry> = emptyList(),
    val seriesSkipRules: List<SeriesSkipRule> = emptyList(),
    val deviceDspProfiles: List<DeviceDspProfile> = emptyList(),
    val networkShares: List<NetworkShare> = emptyList(),
    val trackPreferences: List<BackupTrackPrefEntry> = emptyList()
)

data class BackupOperationReport(
    val success: Boolean,
    val summary: String,
    val requiresPassphrase: Boolean = false
)

/**
 * Full offline JSON backup & restore manager via Android SAF (`CreateDocument` / `OpenDocument`).
 * Zero cloud telemetry; supports optional AES-256-GCM passphrase encryption and preserves
 * playlists, EQ/device DSP profiles, bookmarks, skip rules, saved streams, network shares,
 * track preferences, and app settings (never exports Vault PIN secret hash).
 */
@Singleton
class BackupRestoreManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val playlistDao: PlaylistDao,
    private val bookmarkDao: BookmarkDao,
    private val savedStreamDao: SavedStreamDao,
    private val seriesSkipRuleDao: SeriesSkipRuleDao,
    private val deviceDspProfileDao: DeviceDspProfileDao,
    private val networkShareDao: NetworkShareDao,
    private val trackPreferencesDao: TrackPreferencesDao,
    private val dispatchers: DispatcherProvider
) {

    suspend fun buildBackupPayload(): ApexBackupPayload = withContext(dispatchers.io) {
        val currentSettings = settingsRepository.settings.first().copy(vaultPinHash = null)
        val playlists = playlistDao.getAllPlaylistsSync().map { pl ->
            val trackIds = playlistDao.getTracksForPlaylistSync(pl.id).map { it.id }
            BackupPlaylistEntry(name = pl.name, createdAtMs = pl.createdAtMs, mediaIds = trackIds)
        }
        val bookmarks = bookmarkDao.getAllSync().map {
            BackupBookmarkEntry(it.mediaId, it.positionMs, it.label, it.createdAtMs)
        }
        val streams = savedStreamDao.getAllSync().map {
            BackupStreamEntry(it.url, it.title, it.category, it.createdAtMs)
        }
        val skipRules = seriesSkipRuleDao.getAllSync().map { it.toDomain() }
        val deviceProfiles = deviceDspProfileDao.getAllSync().mapNotNull { it.toDomain() }
        val shares = networkShareDao.getAllSync().map { it.toDomain() }
        val prefs = trackPreferencesDao.getAllSync().map {
            BackupTrackPrefEntry(
                mediaId = it.mediaId,
                resumePositionMs = it.resumePositionMs,
                audioTrackId = it.audioTrackId,
                audioDelayByTrackJson = it.audioDelayByTrackJson,
                subtitleTrackId = it.subtitleTrackId,
                externalSubtitleUri = it.externalSubtitleUri,
                subtitleDelayMs = it.subtitleDelayMs,
                subtitleEncoding = it.subtitleEncoding,
                playbackSpeed = it.playbackSpeed,
                pitchCorrection = it.pitchCorrection,
                decoderMode = it.decoderMode,
                aspectRatioMode = it.aspectRatioMode
            )
        }
        ApexBackupPayload(
            schemaVersion = 2,
            exportedAtMs = System.currentTimeMillis(),
            settings = currentSettings,
            playlists = playlists,
            bookmarks = bookmarks,
            savedStreams = streams,
            seriesSkipRules = skipRules,
            deviceDspProfiles = deviceProfiles,
            networkShares = shares,
            trackPreferences = prefs
        )
    }

    suspend fun exportToUri(uri: Uri, passphrase: String? = null): BackupOperationReport = withContext(dispatchers.io) {
        try {
            val payload = buildBackupPayload()
            val plain = serialize(payload)
            val finalContent = if (!passphrase.isNullOrBlank()) {
                com.apexmedia.player.core.security.BackupCrypto.encryptJson(plain, passphrase)
            } else {
                plain
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(finalContent.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext BackupOperationReport(false, "Unable to open destination file.")
            val encLabel = if (!passphrase.isNullOrBlank()) " (AES-256-GCM encrypted)" else ""
            BackupOperationReport(
                true,
                "Backed up ${payload.playlists.size} playlists, ${payload.bookmarks.size} bookmarks, " +
                    "${payload.deviceDspProfiles.size} DSP profiles, and all settings$encLabel."
            )
        } catch (err: Throwable) {
            com.apexmedia.player.core.diagnostics.AppDiagnosticsLog.record("Backup", "Export failed", err, "ERROR")
            BackupOperationReport(false, "Backup failed: ${err.localizedMessage ?: "I/O error"}")
        }
    }

    suspend fun restoreFromUri(uri: Uri, passphrase: String? = null): BackupOperationReport = withContext(dispatchers.io) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext BackupOperationReport(false, "Unable to read backup file.")

            val decodedJson = if (com.apexmedia.player.core.security.BackupCrypto.isEncryptedBackup(raw)) {
                if (passphrase.isNullOrBlank()) {
                    return@withContext BackupOperationReport(
                        success = false,
                        summary = "Encrypted backup detected — enter passphrase to restore.",
                        requiresPassphrase = true
                    )
                }
                com.apexmedia.player.core.security.BackupCrypto.decryptJson(raw, passphrase)
                    .getOrElse {
                        return@withContext BackupOperationReport(
                            success = false,
                            summary = "Incorrect backup passphrase or corrupted encrypted file.",
                            requiresPassphrase = true
                        )
                    }
            } else {
                raw
            }

            val payload = deserialize(decodedJson)
                ?: return@withContext BackupOperationReport(false, "Invalid ApexMedia backup JSON.")
            applyPayload(payload)
            BackupOperationReport(
                true,
                "Restored ${payload.playlists.size} playlists, ${payload.bookmarks.size} bookmarks, " +
                    "${payload.seriesSkipRules.size} skip rules, and settings."
            )
        } catch (err: Throwable) {
            com.apexmedia.player.core.diagnostics.AppDiagnosticsLog.record("Backup", "Restore failed", err, "ERROR")
            BackupOperationReport(false, "Restore failed: ${err.localizedMessage ?: "Parse error"}")
        }
    }

    suspend fun applyPayload(payload: ApexBackupPayload) = withContext(dispatchers.io) {
        settingsRepository.restoreAllSettings(payload.settings)

        for (pl in payload.playlists) {
            val newId = playlistDao.insertPlaylist(
                PlaylistEntity(name = pl.name, createdAtMs = pl.createdAtMs)
            )
            if (pl.mediaIds.isNotEmpty()) {
                playlistDao.replacePlaylistTracks(newId, pl.mediaIds)
            }
        }
        for (bm in payload.bookmarks) {
            bookmarkDao.insert(
                MediaBookmarkEntity(
                    mediaId = bm.mediaId,
                    positionMs = bm.positionMs,
                    label = bm.label,
                    createdAtMs = bm.createdAtMs
                )
            )
        }
        for (stream in payload.savedStreams) {
            savedStreamDao.upsert(
                SavedStreamEntity(
                    url = stream.url,
                    title = stream.title,
                    category = stream.category,
                    createdAtMs = stream.createdAtMs
                )
            )
        }
        for (rule in payload.seriesSkipRules) {
            seriesSkipRuleDao.upsert(rule.toEntity())
        }
        for (profile in payload.deviceDspProfiles) {
            deviceDspProfileDao.upsert(profile.toEntity())
        }
        for (share in payload.networkShares) {
            networkShareDao.upsert(share.copy(id = 0L).toEntity())
        }
        for (pref in payload.trackPreferences) {
            trackPreferencesDao.upsert(
                TrackPreferencesEntity(
                    mediaId = pref.mediaId,
                    resumePositionMs = pref.resumePositionMs,
                    audioTrackId = pref.audioTrackId,
                    audioDelayByTrackJson = pref.audioDelayByTrackJson,
                    subtitleTrackId = pref.subtitleTrackId,
                    externalSubtitleUri = pref.externalSubtitleUri,
                    subtitleDelayMs = pref.subtitleDelayMs,
                    subtitleEncoding = pref.subtitleEncoding,
                    playbackSpeed = pref.playbackSpeed,
                    pitchCorrection = pref.pitchCorrection,
                    decoderMode = pref.decoderMode,
                    aspectRatioMode = pref.aspectRatioMode
                )
            )
        }
    }

    companion object {
        private val backupJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }

        fun serialize(payload: ApexBackupPayload): String = backupJson.encodeToString(payload)

        fun deserialize(rawJson: String): ApexBackupPayload? =
            runCatching { backupJson.decodeFromString<ApexBackupPayload>(rawJson) }.getOrNull()
    }
}
