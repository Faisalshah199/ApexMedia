package com.apexmedia.player.core.storage

import android.content.Context
import android.net.Uri
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.data.repository.MediaLibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class MetadataEditRequest(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: Int,
    val pickedArtworkUri: Uri? = null,
    val customLyricsText: String? = null
)

data class MetadataEditResult(
    val success: Boolean,
    val updatedArtworkUri: String? = null,
    val message: String
)

/**
 * Offline tag, cover art, and lyrics editor.
 * Persists custom cover art into private app files (surviving MediaStore rescans without needing
 * intrusive write permissions) and saves optional synced/plain `.lrc` sidecars alongside the track
 * or inside app-local lyrics storage.
 */
@Singleton
class OfflineMetadataEditor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MediaLibraryRepository,
    private val dispatchers: DispatcherProvider
) {

    private val customArtDir: File by lazy {
        File(context.filesDir, "custom_artwork").apply { mkdirs() }
    }

    private val customLyricsDir: File by lazy {
        File(context.filesDir, "custom_lyrics").apply { mkdirs() }
    }

    suspend fun applyEdits(item: MediaItem, request: MetadataEditRequest): MetadataEditResult =
        withContext(dispatchers.io) {
            runCatching {
                var finalArtworkUri = item.artworkUri
                if (request.pickedArtworkUri != null) {
                    val savedFile = copyArtworkLocally(item.id, request.pickedArtworkUri)
                    if (savedFile != null) {
                        finalArtworkUri = Uri.fromFile(savedFile).toString()
                    }
                }

                repository.updateMediaMetadata(
                    mediaId = item.id,
                    title = request.title,
                    artist = request.artist,
                    album = request.album,
                    genre = request.genre,
                    year = request.year,
                    artworkUri = finalArtworkUri
                )

                val lyricsText = request.customLyricsText
                if (lyricsText != null) {
                    saveCustomLyrics(item.id, lyricsText)
                }

                MetadataEditResult(
                    success = true,
                    updatedArtworkUri = finalArtworkUri,
                    message = "Metadata updated offline."
                )
            }.getOrElse { err ->
                MetadataEditResult(
                    success = false,
                    message = err.localizedMessage ?: "Failed to save metadata."
                )
            }
        }

    fun getCustomLyrics(mediaId: String): String? {
        val file = File(customLyricsDir, "${safeFileKey(mediaId)}.lrc")
        return if (file.exists() && file.canRead()) {
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        } else null
    }

    private fun saveCustomLyrics(mediaId: String, content: String) {
        val file = File(customLyricsDir, "${safeFileKey(mediaId)}.lrc")
        if (content.isBlank()) {
            if (file.exists()) file.delete()
        } else {
            file.writeText(content, Charsets.UTF_8)
        }
    }

    private fun copyArtworkLocally(mediaId: String, sourceUri: Uri): File? {
        val dest = File(customArtDir, "${safeFileKey(mediaId)}.jpg")
        return runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            dest.takeIf { it.exists() && it.length() > 0L }
        }.getOrNull()
    }

    private fun safeFileKey(mediaId: String): String =
        mediaId.hashCode().toUInt().toString(16)
}
