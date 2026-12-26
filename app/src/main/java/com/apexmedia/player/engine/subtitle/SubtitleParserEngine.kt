package com.apexmedia.player.engine.subtitle

import com.apexmedia.player.core.model.SubtitleEncoding
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class SubtitleFormat {
    SRT,
    ASS,
    VTT,
    UNKNOWN
}

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val alignment: Int = 2, // Numpad convention (1-9, default 2 = bottom center)
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val styleName: String = "Default"
)

data class ParsedSubtitles(
    val format: SubtitleFormat,
    val detectedCharset: String,
    val cues: List<SubtitleCue>
)

/**
 * Pure Kotlin subtitle parser supporting SubRip (.srt), SubStation Alpha (.ass/.ssa),
 * and WebVTT (.vtt), with automatic/manual character encoding decoding and real-time sync offset lookup.
 */
object SubtitleParserEngine {

    private val SRT_TIME_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val VTT_TIME_REGEX = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{1,3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{1,3})"""
    )
    private val ASS_TIME_REGEX = Regex("""(\d+):(\d{2}):(\d{2})[.:](\d{1,3})""")
    private val ASS_ALIGN_REGEX = Regex("""\\an([1-9])""")
    private val ASS_OVERRIDE_REGEX = Regex("""\{[^}]*\}""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][^>]*>""")

    fun decodeBytes(bytes: ByteArray, encoding: SubtitleEncoding): Pair<String, String> {
        if (bytes.isEmpty()) return "" to "UTF-8"

        // Explicit manual override
        val explicitCharset = encoding.charsetName
        if (explicitCharset != null) {
            val charset = runCatching { Charset.forName(explicitCharset) }.getOrDefault(Charsets.UTF_8)
            val decoded = String(bytes, charset).removePrefix("\uFEFF")
            return decoded to charset.name()
        }

        // Auto-detect BOM first
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to "UTF-16LE"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to "UTF-16BE"
        }

        // Strict UTF-8 check; fall back to Windows-1252 if invalid byte sequence encountered
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        return try {
            val chars = utf8Decoder.decode(ByteBuffer.wrap(bytes))
            chars.toString() to "UTF-8"
        } catch (_: CharacterCodingException) {
            val fallback = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
            String(bytes, fallback) to fallback.name()
        }
    }

    fun detectFormat(filename: String?, content: String): SubtitleFormat {
        val ext = filename?.substringAfterLast('.', "")?.lowercase()
        when (ext) {
            "srt" -> return SubtitleFormat.SRT
            "ass", "ssa" -> return SubtitleFormat.ASS
            "vtt" -> return SubtitleFormat.VTT
        }
        val trimmed = content.trimStart()
        return when {
            trimmed.startsWith("WEBVTT", ignoreCase = true) -> SubtitleFormat.VTT
            trimmed.contains("[Script Info]", ignoreCase = true) ||
                trimmed.contains("[Events]", ignoreCase = true) -> SubtitleFormat.ASS
            SRT_TIME_REGEX.containsMatchIn(trimmed) -> SubtitleFormat.SRT
            VTT_TIME_REGEX.containsMatchIn(trimmed) -> SubtitleFormat.VTT
            else -> SubtitleFormat.UNKNOWN
        }
    }

    fun parse(
        bytes: ByteArray,
        filename: String? = null,
        encoding: SubtitleEncoding = SubtitleEncoding.AUTO
    ): ParsedSubtitles {
        val (text, charset) = decodeBytes(bytes, encoding)
        return parseText(text = text, filename = filename, detectedCharset = charset)
    }

    fun parseText(
        text: String,
        filename: String? = null,
        detectedCharset: String = "UTF-8"
    ): ParsedSubtitles {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val format = detectFormat(filename, normalized)
        val cues = when (format) {
            SubtitleFormat.SRT -> parseSrt(normalized)
            SubtitleFormat.ASS -> parseAss(normalized)
            SubtitleFormat.VTT -> parseVtt(normalized)
            SubtitleFormat.UNKNOWN -> emptyList()
        }.sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })

        return ParsedSubtitles(format = format, detectedCharset = detectedCharset, cues = cues)
    }

    private fun parseSrt(content: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val blocks = content.split(Regex("""\n\s*\n"""))
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val timeLineIndex = lines.indexOfFirst { SRT_TIME_REGEX.containsMatchIn(it) }
            if (timeLineIndex < 0) continue

            val match = SRT_TIME_REGEX.find(lines[timeLineIndex]) ?: continue
            val startMs = hmsToMs(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                padMillis(match.groupValues[4])
            )
            val endMs = hmsToMs(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                padMillis(match.groupValues[8])
            )
            if (endMs <= startMs) continue

            val rawBody = lines.drop(timeLineIndex + 1).joinToString("\n")
            if (rawBody.isBlank()) continue

            val isBold = rawBody.contains("<b>", ignoreCase = true)
            val isItalic = rawBody.contains("<i>", ignoreCase = true)
            val alignMatch = ASS_ALIGN_REGEX.find(rawBody)
            val alignment = alignMatch?.groupValues?.get(1)?.toIntOrNull() ?: 2
            val cleanText = rawBody
                .replace(ASS_OVERRIDE_REGEX, "")
                .replace(HTML_TAG_REGEX, "")
                .trim()

            if (cleanText.isNotEmpty()) {
                cues.add(
                    SubtitleCue(
                        startMs = startMs,
                        endMs = endMs,
                        text = cleanText,
                        alignment = alignment,
                        isBold = isBold,
                        isItalic = isItalic
                    )
                )
            }
        }
        return cues
    }

    private fun parseVtt(content: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val blocks = content.split(Regex("""\n\s*\n"""))
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val header = lines.first().trim()
            if (header.startsWith("WEBVTT", ignoreCase = true) ||
                header.startsWith("NOTE", ignoreCase = true) ||
                header.startsWith("STYLE", ignoreCase = true)
            ) {
                continue
            }

            val timeLineIndex = lines.indexOfFirst { VTT_TIME_REGEX.containsMatchIn(it) }
            if (timeLineIndex < 0) continue

            val match = VTT_TIME_REGEX.find(lines[timeLineIndex]) ?: continue
            val startH = match.groupValues[1].toLongOrNull() ?: 0L
            val startM = match.groupValues[2].toLong()
            val startS = match.groupValues[3].toLong()
            val startMsPart = padMillis(match.groupValues[4])
            val endH = match.groupValues[5].toLongOrNull() ?: 0L
            val endM = match.groupValues[6].toLong()
            val endS = match.groupValues[7].toLong()
            val endMsPart = padMillis(match.groupValues[8])

            val startMs = hmsToMs(startH, startM, startS, startMsPart)
            val endMs = hmsToMs(endH, endM, endS, endMsPart)
            if (endMs <= startMs) continue

            val rawBody = lines.drop(timeLineIndex + 1).joinToString("\n")
            val isBold = rawBody.contains("<b>", ignoreCase = true)
            val isItalic = rawBody.contains("<i>", ignoreCase = true)
            val cleanText = rawBody.replace(HTML_TAG_REGEX, "").trim()
            if (cleanText.isNotEmpty()) {
                cues.add(
                    SubtitleCue(
                        startMs = startMs,
                        endMs = endMs,
                        text = cleanText,
                        isBold = isBold,
                        isItalic = isItalic
                    )
                )
            }
        }
        return cues
    }

    private fun parseAss(content: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        var inEvents = false
        var startIdx = 1
        var endIdx = 2
        var styleIdx = 3
        var textIdx = 9
        var fieldCount = 10

        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";")) continue
            if (line.startsWith("[")) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                continue
            }
            if (!inEvents) continue

            if (line.startsWith("Format:", ignoreCase = true)) {
                val fields = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                fieldCount = fields.size
                startIdx = fields.indexOf("start").takeIf { it >= 0 } ?: 1
                endIdx = fields.indexOf("end").takeIf { it >= 0 } ?: 2
                styleIdx = fields.indexOf("style").takeIf { it >= 0 } ?: 3
                textIdx = fields.indexOf("text").takeIf { it >= 0 } ?: (fields.size - 1)
                continue
            }

            if (line.startsWith("Dialogue:", ignoreCase = true)) {
                val payload = line.substringAfter(':').trimStart()
                val parts = payload.split(',', limit = fieldCount)
                if (parts.size <= maxOf(startIdx, endIdx, textIdx)) continue

                val startMs = parseAssTimestamp(parts[startIdx].trim()) ?: continue
                val endMs = parseAssTimestamp(parts[endIdx].trim()) ?: continue
                if (endMs <= startMs) continue

                val styleName = parts.getOrNull(styleIdx)?.trim().orEmpty().ifBlank { "Default" }
                val rawText = parts[textIdx]
                val alignment = ASS_ALIGN_REGEX.find(rawText)?.groupValues?.get(1)?.toIntOrNull() ?: 2
                val isBold = rawText.contains("\\b1", ignoreCase = true)
                val isItalic = rawText.contains("\\i1", ignoreCase = true)

                val cleanText = rawText
                    .replace(ASS_OVERRIDE_REGEX, "")
                    .replace("\\N", "\n")
                    .replace("\\n", "\n")
                    .replace("\\h", " ")
                    .trim()

                if (cleanText.isNotEmpty()) {
                    cues.add(
                        SubtitleCue(
                            startMs = startMs,
                            endMs = endMs,
                            text = cleanText,
                            alignment = alignment,
                            isBold = isBold,
                            isItalic = isItalic,
                            styleName = styleName
                        )
                    )
                }
            }
        }
        return cues
    }

    private fun parseAssTimestamp(raw: String): Long? {
        val m = ASS_TIME_REGEX.find(raw) ?: return null
        val h = m.groupValues[1].toLongOrNull() ?: return null
        val min = m.groupValues[2].toLongOrNull() ?: return null
        val sec = m.groupValues[3].toLongOrNull() ?: return null
        val fracRaw = m.groupValues[4]
        val ms = when (fracRaw.length) {
            1 -> fracRaw.toLong() * 100L
            2 -> fracRaw.toLong() * 10L // ASS standard centiseconds
            else -> fracRaw.take(3).toLong()
        }
        return hmsToMs(h, min, sec, ms)
    }

    private fun padMillis(raw: String): Long = when (raw.length) {
        1 -> raw.toLong() * 100L
        2 -> raw.toLong() * 10L
        else -> raw.take(3).toLong()
    }

    private fun hmsToMs(h: Long, m: Long, s: Long, ms: Long): Long =
        ((h * 3600L) + (m * 60L) + s) * 1000L + ms

    /**
     * Returns all cues active at [positionMs] adjusted by [delayMs].
     * Positive delayMs delays subtitle appearance; negative delayMs advances it.
     */
    fun findActiveCues(
        cues: List<SubtitleCue>,
        positionMs: Long,
        delayMs: Long = 0L
    ): List<SubtitleCue> {
        if (cues.isEmpty()) return emptyList()
        val effectiveMs = positionMs - delayMs
        if (effectiveMs < 0L) return emptyList()

        // Binary search to locate first cue whose startMs > effectiveMs, then scan backwards
        var low = 0
        var high = cues.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= effectiveMs) low = mid + 1 else high = mid
        }
        val active = ArrayList<SubtitleCue>()
        var idx = low - 1
        while (idx >= 0) {
            val cue = cues[idx]
            if (effectiveMs in cue.startMs until cue.endMs) {
                active.add(cue)
            } else if (effectiveMs - cue.startMs > 60_000L) {
                break
            }
            idx--
        }
        active.reverse()
        return active
    }

    /**
     * Case-insensitive substring search across parsed subtitle cues, returning (cueIndex, cue) pairs
     * for instant Subtitle Search & Tap-to-Jump navigation.
     */
    fun searchCues(
        cues: List<SubtitleCue>,
        query: String,
        limit: Int = 100
    ): List<Pair<Int, SubtitleCue>> {
        val needle = query.trim()
        if (needle.isEmpty() || cues.isEmpty()) return emptyList()
        val matches = ArrayList<Pair<Int, SubtitleCue>>()
        for (i in cues.indices) {
            if (cues[i].text.contains(needle, ignoreCase = true)) {
                matches.add(i to cues[i])
                if (matches.size >= limit) break
            }
        }
        return matches
    }

    /**
     * One-Tap Auto-Sync: computes the exact subtitle delay (ms) required so the cue at [cueIndex]
     * starts cleanly at [currentPlaybackPositionMs].
     * Remember: effectiveMs = positionMs - delayMs => delayMs = positionMs - cue.startMs.
     */
    fun computeAutoSyncDelayMs(
        cues: List<SubtitleCue>,
        currentPlaybackPositionMs: Long,
        cueIndex: Int
    ): Long? {
        val target = cues.getOrNull(cueIndex) ?: return null
        return (currentPlaybackPositionMs - target.startMs).coerceIn(-60_000L, 60_000L)
    }
}
