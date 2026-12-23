package com.apexmedia.player.engine.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.engine.lyrics.LrcLyricsParser
import com.apexmedia.player.engine.lyrics.LyricsDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline artwork, lyrics, and scrub-preview frame extractor with bounded LRU caching.
 */
@Singleton
class MediaMetadataExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {

    private val artworkCache = object : LruCache<String, Bitmap>(16 * 1024) {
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
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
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
     * Extracts a lightweight downscaled frame thumbnail for horizontal gesture scrubbing.
     * Keys are quantized to 1-second buckets for smooth scrubbing performance.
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
                    Bitmap.createScaledBitmap(raw, 240, 135, true).also { scaled ->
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
