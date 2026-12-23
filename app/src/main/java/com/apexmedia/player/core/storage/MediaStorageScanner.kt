package com.apexmedia.player.core.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.database.IndexedFileSignature
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.StorageSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class IncrementalIndexDiff(
    val toUpsert: List<MediaItem>,
    val orphanIds: List<String>,
    val unchangedCount: Int
)

/**
 * Pure incremental diff algorithm comparing freshly discovered storage entries
 * against cached Room signatures. Preserves user playback state (resume position,
 * favorite flag, play count) while pruning deleted/orphaned items.
 */
object IncrementalIndexer {

    fun computeDiff(
        discovered: List<MediaItem>,
        existingSignatures: List<IndexedFileSignature>
    ): IncrementalIndexDiff {
        val existingById = existingSignatures.associateBy { it.id }
        val discoveredIds = HashSet<String>(discovered.size)
        val toUpsert = ArrayList<MediaItem>()
        var unchanged = 0

        for (item in discovered) {
            discoveredIds.add(item.id)
            val prev = existingById[item.id]
            if (prev == null) {
                toUpsert.add(item)
            } else if (prev.dateModifiedSec != item.dateModifiedSec || prev.sizeBytes != item.sizeBytes) {
                toUpsert.add(
                    item.copy(
                        isFavorite = prev.isFavorite,
                        resumePositionMs = prev.resumePositionMs,
                        playCount = prev.playCount,
                        lastPlayedAtMs = prev.lastPlayedAtMs,
                        isCompleted = prev.isCompleted
                    )
                )
            } else {
                unchanged++
            }
        }

        val orphanIds = existingSignatures
            .asSequence()
            .map { it.id }
            .filter { it !in discoveredIds }
            .toList()

        return IncrementalIndexDiff(
            toUpsert = toUpsert,
            orphanIds = orphanIds,
            unchangedCount = unchanged
        )
    }
}

interface MediaStorageScanner {
    suspend fun scanMediaStore(): List<MediaItem>
    suspend fun scanSafTree(treeUri: Uri): List<MediaItem>
    fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>>
}

@Singleton
class AndroidMediaStorageScanner @Inject constructor(
    @ApplicationContext private val context: Context
) : MediaStorageScanner {

    override suspend fun scanMediaStore(): List<MediaItem> {
        val results = ArrayList<MediaItem>()
        results.addAll(queryVideos())
        results.addAll(queryAudio())
        return results
    }

    private fun queryVideos(): List<MediaItem> {
        val items = ArrayList<MediaItem>()
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val addedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val mediaStoreId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaStoreId
                    )
                    val displayName = nameCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "Video $mediaStoreId"
                    val title = titleCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
                    val folderName = bucketCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "Videos"
                    val relPath = relPathCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.trimEnd('/') ?: "/$folderName"
                    val isHidden = FormatUtils.isHiddenName(displayName) ||
                        relPath.split('/').any { it.startsWith(".") }

                    items.add(
                        MediaItem(
                            id = "ms_video_$mediaStoreId",
                            uri = contentUri.toString(),
                            title = title,
                            displayName = displayName,
                            mediaType = MediaType.VIDEO,
                            storageSource = StorageSource.MEDIA_STORE,
                            mimeType = mimeCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "video/*",
                            folderPath = relPath,
                            folderName = folderName,
                            durationMs = durCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            sizeBytes = sizeCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            dateAddedSec = addedCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            dateModifiedSec = modCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            width = widthCol.takeIf { it >= 0 }?.let { cursor.getInt(it) } ?: 0,
                            height = heightCol.takeIf { it >= 0 }?.let { cursor.getInt(it) } ?: 0,
                            artworkUri = contentUri.toString(),
                            isHidden = isHidden
                        )
                    )
                }
            }
        }
        return items
    }

    private fun queryAudio(): List<MediaItem> {
        val items = ArrayList<MediaItem>()
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.DURATION} > 0",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val addedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1

                val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val mediaStoreId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaStoreId
                    )
                    val displayName = nameCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "Track $mediaStoreId"
                    val title = titleCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
                    val artist = artistCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val album = albumCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
                    val albumId = albumIdCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L
                    val genre = genreCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() } ?: "Unknown Genre"
                    val folderName = bucketCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "Music"
                    val relPath = relPathCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        ?.trimEnd('/') ?: "/$folderName"
                    val isHidden = FormatUtils.isHiddenName(displayName) ||
                        relPath.split('/').any { it.startsWith(".") }

                    items.add(
                        MediaItem(
                            id = "ms_audio_$mediaStoreId",
                            uri = contentUri.toString(),
                            title = title,
                            displayName = displayName,
                            mediaType = MediaType.AUDIO,
                            storageSource = StorageSource.MEDIA_STORE,
                            mimeType = mimeCol.takeIf { it >= 0 }?.let { cursor.getString(it) } ?: "audio/*",
                            folderPath = relPath,
                            folderName = folderName,
                            durationMs = durCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            sizeBytes = sizeCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            dateAddedSec = addedCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            dateModifiedSec = modCol.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                            artist = artist,
                            album = album,
                            genre = genre,
                            trackNumber = trackCol.takeIf { it >= 0 }?.let { cursor.getInt(it) } ?: 0,
                            year = yearCol.takeIf { it >= 0 }?.let { cursor.getInt(it) } ?: 0,
                            albumId = albumId,
                            artworkUri = if (albumId > 0L) ContentUris.withAppendedId(albumArtBaseUri, albumId).toString() else null,
                            isHidden = isHidden
                        )
                    )
                }
            }
        }
        return items
    }

    override suspend fun scanSafTree(treeUri: Uri): List<MediaItem> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        if (!root.exists() || !root.isDirectory) return emptyList()
        val items = ArrayList<MediaItem>()
        val rootName = root.name ?: "SAF Folder"
        walkDocumentTree(root, currentPath = "saf://$rootName", parentFolderName = rootName, out = items, depth = 0)
        return items
    }

    private fun walkDocumentTree(
        dir: DocumentFile,
        currentPath: String,
        parentFolderName: String,
        out: MutableList<MediaItem>,
        depth: Int
    ) {
        if (depth > 16) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            val name = child.name ?: continue
            val childHidden = FormatUtils.isHiddenName(name) || currentPath.split('/').any { it.startsWith(".") }
            if (child.isDirectory) {
                walkDocumentTree(
                    dir = child,
                    currentPath = "$currentPath/$name",
                    parentFolderName = name,
                    out = out,
                    depth = depth + 1
                )
            } else if (child.isFile) {
                val mediaType = FormatUtils.detectMediaType(name, child.type) ?: continue
                val uriString = child.uri.toString()
                out.add(
                    MediaItem(
                        id = "saf_${uriString.hashCode().toUInt().toString(16)}",
                        uri = uriString,
                        title = name.substringBeforeLast('.'),
                        displayName = name,
                        mediaType = mediaType,
                        storageSource = StorageSource.SAF_TREE,
                        mimeType = child.type ?: if (mediaType == MediaType.VIDEO) "video/*" else "audio/*",
                        folderPath = currentPath,
                        folderName = parentFolderName,
                        sizeBytes = child.length(),
                        dateAddedSec = child.lastModified() / 1000L,
                        dateModifiedSec = child.lastModified() / 1000L,
                        isHidden = childHidden
                    )
                )
            }
        }
    }

    override fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>> {
        val uri = runCatching { Uri.parse(mediaItem.uri) }.getOrNull() ?: return emptyList()
        val baseName = mediaItem.displayName.substringBeforeLast('.').lowercase()
        val results = ArrayList<Pair<String, Uri>>()

        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return emptyList()
            val siblings = file.parentFile?.listFiles() ?: return emptyList()
            for (sibling in siblings) {
                val ext = sibling.extension.lowercase()
                if (ext in FormatUtils.SUBTITLE_EXTENSIONS &&
                    sibling.nameWithoutExtension.lowercase().startsWith(baseName)
                ) {
                    results.add(sibling.name to Uri.fromFile(sibling))
                }
            }
        } else if (mediaItem.storageSource == StorageSource.SAF_TREE) {
            runCatching {
                val doc = DocumentFile.fromSingleUri(context, uri)
                val parent = doc?.parentFile
                parent?.listFiles()?.forEach { sibling ->
                    val name = sibling.name ?: return@forEach
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in FormatUtils.SUBTITLE_EXTENSIONS &&
                        name.substringBeforeLast('.').lowercase().startsWith(baseName)
                    ) {
                        results.add(name to sibling.uri)
                    }
                }
            }
        }
        return results
    }
}
