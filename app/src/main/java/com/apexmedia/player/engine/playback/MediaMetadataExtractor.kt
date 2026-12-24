package com.apexmedia.player.engine.playback

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.engine.lyrics.LrcLyricsParser
import com.apexmedia.player.engine.lyrics.LyricsDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline artwork, grid thumbnail, scrub-preview frame, screenshot capture, and lyrics extractor
 * backed by bounded LRU caches so Compose lists scroll at 60/120fps with zero UI-thread IO.
 */
@Singleton
class MediaMetadataExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {

    private val artworkCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val thumbnailCache = object : LruCache<String, Bitmap>(20 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val scrubFrameCache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun extractArtwork(item: MediaItem): Bitmap? = withContext(dispatchers.io) {
        artworkCache.get(item.id)?.let { return@withContext it }
        if (FormatUtils.isNetworkStreamUri(item.uri)) return@withContext null

        val bitmap = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(item.uri))
                val embedded = retriever.embeddedPicture
                if (embedded != null && embedded.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
                } else {
                    retriever.getFrameAtTime(1_500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (bitmap != null) {
            artworkCache.put(item.id, bitmap)
        }
        bitmap
    }

    /**
     * Lightweight downscaled thumbnail for video grids, continue-watching cards, and music rows.
     */
    suspend fun extractCardThumbnail(item: MediaItem): Bitmap? = withContext(dispatchers.io) {
        thumbnailCache.get(item.id)?.let { return@withContext it }
        if (FormatUtils.isNetworkStreamUri(item.uri)) return@withContext null

        val thumb = runCatching {
            val uri = Uri.parse(item.uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                runCatching {
                    context.contentResolver.loadThumbnail(uri, android.util.Size(360, 220), null)
                }.getOrNull()
            } else null
        }.getOrNull() ?: runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(item.uri))
                val embedded = retriever.embeddedPicture
                val raw = if (embedded != null && embedded.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
                } else {
                    val seekUs = if (item.resumePositionMs > 3000L) item.resumePositionMs * 1000L else 2_000_000L
                    retriever.getFrameAtTime(seekUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: return@runCatching null
                val targetW = 360
                val targetH = ((raw.height.toFloat() / raw.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(140, 360)
                Bitmap.createScaledBitmap(raw, targetW, targetH, true).also { scaled ->
                    if (scaled !== raw) raw.recycle()
                }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (thumb != null) {
            thumbnailCache.put(item.id, thumb)
        }
        thumb
    }

    /**
     * Extracts a lightweight downscaled frame thumbnail for horizontal gesture scrubbing.
     */
    suspend fun extractScrubPreviewFrame(uriString: String, positionMs: Long): Bitmap? =
        withContext(dispatchers.io) {
            if (FormatUtils.isNetworkStreamUri(uriString)) return@withContext null
            val bucketSec = (positionMs / 1000L).coerceAtLeast(0L)
            val cacheKey = "${uriString.hashCode()}_$bucketSec"
            scrubFrameCache.get(cacheKey)?.let { return@withContext it }

            val frame = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(uriString))
                    val raw = retriever.getFrameAtTime(
                        bucketSec * 1_000_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    ) ?: return@runCatching null
                    Bitmap.createScaledBitmap(raw, 260, 146, true).also { scaled ->
                        if (scaled !== raw) raw.recycle()
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()

            if (frame != null) {
                scrubFrameCache.put(cacheKey, frame)
            }
            frame
        }

    /**
     * Captures the exact full-resolution frame at [positionMs] and saves a PNG to Pictures/ApexMedia.
     * Returns saved filename on success or null if unavailable (e.g., DRM/live stream).
     */
    suspend fun captureFrameScreenshot(item: MediaItem, positionMs: Long): String? =
        withContext(dispatchers.io) {
            if (FormatUtils.isNetworkStreamUri(item.uri)) return@withContext null
            val bitmap = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(item.uri))
                    retriever.getFrameAtTime(
                        positionMs.coerceAtLeast(0L) * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST
                    ) ?: retriever.getFrameAtTime(
                        positionMs.coerceAtLeast(0L) * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull() ?: return@withContext null

            val safeBase = item.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "ApexFrame" }
            val fileName = "${safeBase}_${positionMs / 1000L}s_${System.currentTimeMillis() % 10_000}.png"

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ApexMedia")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val destUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext null
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    context.contentResolver.update(destUri, values, null, null)
                    fileName
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ApexMedia")
                    dir.mkdirs()
                    val destFile = File(dir, fileName)
                    FileOutputStream(destFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    destFile.name
                }
            } catch (_: Throwable) {
                null
            } finally {
                bitmap.recycle()
            }
        }

    suspend fun loadLyricsForMedia(item: MediaItem): LyricsDocument? = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return@withContext null
        if (uri.scheme == "file" && uri.path != null) {
            val mediaFile = File(uri.path!!)
            val baseName = mediaFile.nameWithoutExtension
            val parent = mediaFile.parentFile
            if (parent != null) {
                for (ext in FormatUtils.LYRICS_EXTENSIONS) {
                    val sidecar = File(parent, "$baseName.$ext")
                    if (sidecar.exists() && sidecar.canRead()) {
                        val content = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()
                        if (!content.isNullOrBlank()) {
                            return@withContext LrcLyricsParser.parse(content)
                        }
                    }
                }
            }
        }
        null
    }

    fun clearScrubCache() {
        scrubFrameCache.evictAll()
    }
}
