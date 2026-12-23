package com.apexmedia.player.core.common

import com.apexmedia.player.core.model.MediaType
import java.util.Locale
import kotlin.math.abs

object FormatUtils {

    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "m4v", "mkv", "avi", "mov", "webm", "ts", "m2ts", "mts",
        "flv", "3gp", "3g2", "wmv", "ogv", "mpg", "mpeg", "vob"
    )

    val AUDIO_EXTENSIONS: Set<String> = setOf(
        "flac", "alac", "m4a", "wav", "ogg", "oga", "opus", "aac",
        "mp3", "wma", "aiff", "aif", "mka", "ape", "wv", "amr"
    )

    val SUBTITLE_EXTENSIONS: Set<String> = setOf("srt", "ass", "ssa", "vtt")

    val LYRICS_EXTENSIONS: Set<String> = setOf("lrc", "txt")

    val NETWORK_STREAM_SCHEMES: Set<String> = setOf("http", "https", "rtsp", "rtmp", "rtp")

    fun detectMediaType(filename: String, mimeType: String?): MediaType? {
        if (mimeType != null) {
            if (mimeType.startsWith("video/", ignoreCase = true)) return MediaType.VIDEO
            if (mimeType.startsWith("audio/", ignoreCase = true)) return MediaType.AUDIO
            if (mimeType.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
                mimeType.equals("application/x-mpegurl", ignoreCase = true) ||
                mimeType.equals("application/dash+xml", ignoreCase = true)
            ) {
                return MediaType.VIDEO
            }
        }
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            ext in VIDEO_EXTENSIONS -> MediaType.VIDEO
            ext in AUDIO_EXTENSIONS -> MediaType.AUDIO
            ext == "m3u8" || ext == "mpd" -> MediaType.VIDEO
            else -> null
        }
    }

    fun isNetworkStreamUri(uri: String): Boolean {
        val scheme = uri.substringBefore("://", "").lowercase(Locale.ROOT)
        return scheme in NETWORK_STREAM_SCHEMES
    }

    fun isHiddenName(name: String): Boolean = name.startsWith(".")

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "00:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSignedDeltaMs(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        val absMs = abs(deltaMs)
        return if (absMs >= 1000L && absMs % 1000L == 0L) {
            "$sign${absMs / 1000L}s"
        } else if (absMs >= 1000L) {
            String.format(Locale.US, "%s%.2fs", sign, absMs / 1000.0)
        } else {
            "$sign${absMs}ms"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(speed: Float): String {
        val rounded = (speed * 100f).toInt() / 100f
        return if (rounded == rounded.toInt().toFloat()) {
            String.format(Locale.US, "%.1fx", rounded)
        } else {
            String.format(Locale.US, "%.2fx", rounded)
        }
    }

    fun formatResolution(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return ""
        return when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1440 -> "1440p"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height >= 480 -> "480p"
            else -> "${width}x${height}"
        }
    }
}
