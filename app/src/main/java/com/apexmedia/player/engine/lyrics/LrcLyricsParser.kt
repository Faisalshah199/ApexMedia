package com.apexmedia.player.engine.lyrics

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class LyricsDocument(
    val isSynced: Boolean,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val offsetMs: Long = 0L,
    val lines: List<LyricLine> = emptyList(),
    val plainText: String = ""
) {
    fun activeLineIndex(positionMs: Long): Int {
        if (!isSynced || lines.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        if (adjusted < lines.first().timestampMs) return -1

        var low = 0
        var high = lines.size - 1
        var best = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= adjusted) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return best
    }
}

/**
 * Parser for synchronized .lrc lyrics (supporting multi-timestamp chorus lines and [offset:] tags)
 * with graceful fallback to plain un-synced lyrics.
 */
object LrcLyricsParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val META_REGEX = Regex("""^\[([a-zA-Z]+):(.*)]$""")

    fun parse(rawContent: String): LyricsDocument {
        val normalized = rawContent.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isEmpty()) {
            return LyricsDocument(isSynced = false)
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var offsetMs = 0L
        val syncedLines = ArrayList<LyricLine>()

        for (rawLine in normalized.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val lyricText = line.replace(TIMESTAMP_REGEX, "").trim()
                for (m in matches) {
                    val min = m.groupValues[1].toLongOrNull() ?: continue
                    val sec = m.groupValues[2].toLongOrNull() ?: continue
                    val frac = m.groupValues[3]
                    val ms = when (frac.length) {
                        0 -> 0L
                        1 -> frac.toLong() * 100L
                        2 -> frac.toLong() * 10L
                        else -> frac.take(3).toLong()
                    }
                    val totalMs = (min * 60L + sec) * 1000L + ms
                    syncedLines.add(LyricLine(timestampMs = totalMs, text = lyricText))
                }
            } else {
                val meta = META_REGEX.matchEntire(line)
                if (meta != null) {
                    val key = meta.groupValues[1].lowercase()
                    val value = meta.groupValues[2].trim()
                    when (key) {
                        "ti" -> title = value
                        "ar" -> artist = value
                        "al" -> album = value
                        "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                    }
                }
            }
        }

        return if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs }
            LyricsDocument(
                isSynced = true,
                title = title,
                artist = artist,
                album = album,
                offsetMs = offsetMs,
                lines = sorted,
                plainText = sorted.joinToString("\n") { it.text }
            )
        } else {
            LyricsDocument(
                isSynced = false,
                title = title,
                artist = artist,
                album = album,
                plainText = normalized
            )
        }
    }
}
