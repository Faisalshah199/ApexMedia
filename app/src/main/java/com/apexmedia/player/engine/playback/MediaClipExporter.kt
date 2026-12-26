package com.apexmedia.player.engine.playback

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

data class ClipExportResult(
    val success: Boolean,
    val outputName: String? = null,
    val errorMessage: String? = null
)

/**
 * Lossless zero-reencode A-B Loop Clip / Audio Ringtone exporter built directly on
 * Android MediaExtractor + MediaMuxer for instant export and ultra-low battery consumption.
 */
@Singleton
class MediaClipExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {

    suspend fun exportAbClip(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        audioOnly: Boolean = item.mediaType == MediaType.AUDIO
    ): ClipExportResult = withContext(dispatchers.io) {
        if (FormatUtils.isNetworkStreamUri(item.uri)) {
            return@withContext ClipExportResult(false, errorMessage = "Clip export is only supported for local files.")
        }
        val safeStartUs = startMs.coerceAtLeast(0L) * 1000L
        val safeEndUs = endMs.coerceAtLeast(startMs + 500L) * 1000L

        val safeBase = item.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(26).ifBlank { "ApexClip" }
        val ext = if (audioOnly) "m4a" else "mp4"
        val mime = if (audioOnly) "audio/mp4" else "video/mp4"
        val fileName = "${safeBase}_${startMs / 1000L}s_${endMs / 1000L}s.$ext"

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var pfd: ParcelFileDescriptor? = null
        var pendingUri: Uri? = null

        try {
            extractor.setDataSource(context, Uri.parse(item.uri), null)

            // Open output destination (MediaStore on Q+, external app dir on API 26-28)
            muxer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (audioOnly) {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val relPath = if (audioOnly) {
                    "${Environment.DIRECTORY_MUSIC}/ApexMedia"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/ApexMedia"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values)
                    ?: return@withContext ClipExportResult(false, errorMessage = "Could not create MediaStore destination.")
                pendingUri = uri
                pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                    ?: return@withContext ClipExportResult(false, errorMessage = "Could not open output file descriptor.")
                MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else {
                val dir = File(
                    context.getExternalFilesDir(
                        if (audioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
                    ),
                    "ApexMedia"
                ).apply { mkdirs() }
                val dest = File(dir, fileName)
                MediaMuxer(dest.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }

            val trackIndexMap = LinkedHashMap<Int, Int>()
            var maxBufferSize = 256 * 1024

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val include = if (audioOnly) {
                    trackMime.startsWith("audio/")
                } else {
                    trackMime.startsWith("video/") || trackMime.startsWith("audio/")
                }
                if (include) {
                    val dstIdx = runCatching { muxer.addTrack(format) }.getOrNull() ?: continue
                    trackIndexMap[i] = dstIdx
                    extractor.selectTrack(i)
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                return@withContext ClipExportResult(
                    false,
                    errorMessage = "Container tracks are not MP4-muxer compatible for lossless trim."
                )
            }

            muxer.start()
            extractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtMost(4 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            var basePtsUs: Long? = null
            var writtenSamples = 0

            while (true) {
                info.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > safeEndUs) break

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack != null && sampleTimeUs >= safeStartUs - 500_000L) {
                    if (basePtsUs == null) basePtsUs = sampleTimeUs
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTimeUs - basePtsUs).coerceAtLeast(0L)
                    @Suppress("WrongConstant")
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, info)
                    writtenSamples++
                }
                extractor.advance()
            }

            muxer.stop()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingUri != null) {
                val doneValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(pendingUri, doneValues, null, null)
            }

            if (writtenSamples == 0) {
                ClipExportResult(false, errorMessage = "No frames found in selected A-B range.")
            } else {
                ClipExportResult(true, outputName = fileName)
            }
        } catch (t: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingUri != null) {
                runCatching { context.contentResolver.delete(pendingUri, null, null) }
            }
            ClipExportResult(false, errorMessage = t.localizedMessage ?: "Export failed")
        } finally {
            runCatching { muxer?.release() }
            runCatching { pfd?.close() }
            runCatching { extractor.release() }
        }
    }
}
