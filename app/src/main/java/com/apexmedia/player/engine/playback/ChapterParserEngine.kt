package com.apexmedia.player.engine.playback

import android.content.Context
import android.net.Uri
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaChapter
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lightweight zero-dependency binary parser extracting embedded chapters from:
 * - MP4 / M4V / M4A / MOV containers (`moov` -> `udta` -> `chpl` Nero chapter atom)
 * - MKV / WebM / Matroska containers (EBML `Chapters` `0x1043A770` -> `EditionEntry` -> `ChapterAtom`)
 */
object ChapterParserEngine {

    private const val MAX_SCAN_BYTES = 2 * 1024 * 1024 // Cap header/trailer scan to 2 MB for ultra-low RAM/battery

    fun parseFromUri(context: Context, uriString: String, totalDurationMs: Long): List<MediaChapter> {
        if (FormatUtils.isNetworkStreamUri(uriString)) return emptyList()
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return emptyList()
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = readBounded(stream, MAX_SCAN_BYTES)
                parseBytes(bytes, totalDurationMs)
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun parseBytes(data: ByteArray, totalDurationMs: Long = 0L): List<MediaChapter> {
        if (data.size < 16) return emptyList()

        // EBML header magic 0x1A 0x45 0xDF 0xA3 -> Matroska / MKV / WebM
        if (data[0] == 0x1A.toByte() && data[1] == 0x45.toByte() &&
            data[2] == 0xDF.toByte() && data[3] == 0xA3.toByte()
        ) {
            return parseMatroskaChapters(data, totalDurationMs)
        }

        // ISO BMFF / MP4 / M4A / M4V / MOV (`ftyp` or `moov` box)
        val mp4Chapters = parseMp4ChplChapters(data, totalDurationMs)
        if (mp4Chapters.isNotEmpty()) return mp4Chapters

        // Fallback scan for EBML Chapters element anywhere in buffer
        return parseMatroskaChapters(data, totalDurationMs)
    }

    /**
     * Parses MP4 Nero `chpl` box:
     * [4B size]['c','h','p','l'][1B version][3B flags][4B reserved (if v1)][1B count]
     * repeated: [8B startTime in 100ns units][1B titleLen][UTF-8 title]
     */
    fun parseMp4ChplChapters(data: ByteArray, totalDurationMs: Long = 0L): List<MediaChapter> {
        val marker = byteArrayOf('c'.code.toByte(), 'h'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte())
        val markerIdx = indexOfSubarray(data, marker, 4)
        if (markerIdx < 4) return emptyList()

        val boxStart = markerIdx - 4
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val boxSize = buf.getInt(boxStart).toLong() and 0xFFFFFFFFL
        val boxEnd = if (boxSize in 16L..(data.size - boxStart).toLong()) {
            (boxStart + boxSize).toInt()
        } else {
            data.size
        }

        var pos = markerIdx + 4
        if (pos + 5 > boxEnd) return emptyList()
        val version = data[pos].toInt() and 0xFF
        pos += 4 // version (1) + flags (3)
        if (version >= 1) {
            pos += 4 // reserved 4 bytes in Nero chpl v1
        }
        if (pos >= boxEnd) return emptyList()
        val count = data[pos].toInt() and 0xFF
        pos += 1
        if (count == 0) return emptyList()

        val rawEntries = ArrayList<Pair<Long, String>>(count)
        for (i in 0 until count) {
            if (pos + 9 > boxEnd) break
            val start100Ns = buf.getLong(pos)
            pos += 8
            val nameLen = data[pos].toInt() and 0xFF
            pos += 1
            if (pos + nameLen > boxEnd) break
            val title = String(data, pos, nameLen, Charsets.UTF_8).trim()
                .ifBlank { "Chapter ${i + 1}" }
            pos += nameLen
            val startMs = (start100Ns / 10_000L).coerceAtLeast(0L)
            rawEntries.add(startMs to title)
        }
        return finalizeChapters(rawEntries, totalDurationMs)
    }

    /**
     * Parses Matroska / MKV EBML Chapters element (`0x10 0x43 0xA7 0x70`).
     * Extracts `ChapterAtom` (`0xB6`) -> `ChapterTimeStart` (`0x91`, ns), `ChapterTimeEnd` (`0x92`, ns),
     * and `ChapterDisplay` (`0x80`) -> `ChapString` (`0x85`, UTF-8).
     */
    fun parseMatroskaChapters(data: ByteArray, totalDurationMs: Long = 0L): List<MediaChapter> {
        val chaptersId = byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70)
        val idx = indexOfSubarray(data, chaptersId, 0)
        if (idx < 0) return emptyList()

        val sizeStart = idx + 4
        val (chaptersSize, sizeLen) = readVintSize(data, sizeStart) ?: return emptyList()
        val payloadStart = sizeStart + sizeLen
        val payloadEnd = if (chaptersSize > 0L) {
            (payloadStart + chaptersSize).coerceAtMost(data.size.toLong()).toInt()
        } else {
            data.size
        }

        val parsedAtoms = ArrayList<Triple<Long, Long, String>>()
        parseEbmlContainer(data, payloadStart, payloadEnd, parsedAtoms)
        if (parsedAtoms.isEmpty()) return emptyList()

        val sorted = parsedAtoms.sortedBy { it.first }
        return sorted.mapIndexed { i, (startMs, explicitEndMs, title) ->
            val nextStart = sorted.getOrNull(i + 1)?.first
            val endMs = when {
                explicitEndMs > startMs -> explicitEndMs
                nextStart != null && nextStart > startMs -> nextStart
                totalDurationMs > startMs -> totalDurationMs
                else -> startMs + 1000L
            }
            MediaChapter(
                index = i,
                title = title.ifBlank { "Chapter ${i + 1}" },
                startMs = startMs,
                endMs = endMs
            )
        }
    }

    private fun parseEbmlContainer(
        data: ByteArray,
        start: Int,
        end: Int,
        outAtoms: MutableList<Triple<Long, Long, String>>
    ) {
        var pos = start
        while (pos < end) {
            val (elemId, idLen) = readElementId(data, pos, end) ?: break
            pos += idLen
            val (elemSize, sizeLen) = readVintSize(data, pos) ?: break
            pos += sizeLen
            val elemEnd = (pos + elemSize).coerceAtMost(end.toLong()).toInt()
            if (elemEnd < pos) break

            when (elemId) {
                0x45B9L -> {
                    // EditionEntry: recurse into child ChapterAtoms
                    parseEbmlContainer(data, pos, elemEnd, outAtoms)
                }
                0xB6L -> {
                    // ChapterAtom
                    parseChapterAtom(data, pos, elemEnd)?.let { outAtoms.add(it) }
                }
            }
            pos = elemEnd
        }
    }

    private fun parseChapterAtom(data: ByteArray, start: Int, end: Int): Triple<Long, Long, String>? {
        var pos = start
        var startMs: Long? = null
        var endMs: Long = 0L
        var title = ""

        while (pos < end) {
            val (elemId, idLen) = readElementId(data, pos, end) ?: break
            pos += idLen
            val (elemSize, sizeLen) = readVintSize(data, pos) ?: break
            pos += sizeLen
            val elemEnd = (pos + elemSize).coerceAtMost(end.toLong()).toInt()
            if (elemEnd < pos) break

            when (elemId) {
                0x91L -> {
                    // ChapterTimeStart (nanoseconds, big-endian unsigned int)
                    val ns = readUnsignedInt(data, pos, elemEnd - pos)
                    startMs = (ns / 1_000_000L).coerceAtLeast(0L)
                }
                0x92L -> {
                    // ChapterTimeEnd (nanoseconds)
                    val ns = readUnsignedInt(data, pos, elemEnd - pos)
                    endMs = (ns / 1_000_000L).coerceAtLeast(0L)
                }
                0x80L -> {
                    // ChapterDisplay -> search for ChapString (0x85)
                    val found = parseChapterDisplayTitle(data, pos, elemEnd)
                    if (found.isNotBlank() && title.isBlank()) title = found
                }
            }
            pos = elemEnd
        }
        return startMs?.let { Triple(it, endMs, title) }
    }

    private fun parseChapterDisplayTitle(data: ByteArray, start: Int, end: Int): String {
        var pos = start
        while (pos < end) {
            val (elemId, idLen) = readElementId(data, pos, end) ?: break
            pos += idLen
            val (elemSize, sizeLen) = readVintSize(data, pos) ?: break
            pos += sizeLen
            val elemEnd = (pos + elemSize).coerceAtMost(end.toLong()).toInt()
            if (elemEnd < pos) break

            if (elemId == 0x85L && elemEnd > pos) {
                return String(data, pos, elemEnd - pos, Charsets.UTF_8).trim()
            }
            pos = elemEnd
        }
        return ""
    }

    private fun readElementId(data: ByteArray, offset: Int, limit: Int): Pair<Long, Int>? {
        if (offset >= limit) return null
        val first = data[offset].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var length = 1
        while (length <= 4 && (first and mask) == 0) {
            mask = mask shr 1
            length++
        }
        if (length > 4 || offset + length > limit) return null
        var value = 0L
        for (i in 0 until length) {
            value = (value shl 8) or (data[offset + i].toLong() and 0xFFL)
        }
        return value to length
    }

    private fun readVintSize(data: ByteArray, offset: Int): Pair<Long, Int>? {
        if (offset >= data.size) return null
        val first = data[offset].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var length = 1
        while (length <= 8 && (first and mask) == 0) {
            mask = mask shr 1
            length++
        }
        if (length > 8 || offset + length > data.size) return null
        var value = (first and (mask - 1)).toLong()
        for (i in 1 until length) {
            value = (value shl 8) or (data[offset + i].toLong() and 0xFFL)
        }
        return value to length
    }

    private fun readUnsignedInt(data: ByteArray, offset: Int, length: Int): Long {
        var value = 0L
        val safeLen = length.coerceIn(0, 8)
        for (i in 0 until safeLen) {
            if (offset + i >= data.size) break
            value = (value shl 8) or (data[offset + i].toLong() and 0xFFL)
        }
        return value
    }

    private fun finalizeChapters(
        entries: List<Pair<Long, String>>,
        totalDurationMs: Long
    ): List<MediaChapter> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.sortedBy { it.first }
        return sorted.mapIndexed { idx, (startMs, title) ->
            val nextStart = sorted.getOrNull(idx + 1)?.first
            val endMs = when {
                nextStart != null && nextStart > startMs -> nextStart
                totalDurationMs > startMs -> totalDurationMs
                else -> startMs + 1000L
            }
            MediaChapter(index = idx, title = title, startMs = startMs, endMs = endMs)
        }
    }

    private fun indexOfSubarray(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        val maxStart = haystack.size - needle.size
        if (maxStart < fromIndex) return -1
        outer@ for (i in fromIndex..maxStart) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(65536, maxBytes))
        val chunk = ByteArray(16384)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(chunk.size, maxBytes - total)
            val n = stream.read(chunk, 0, toRead)
            if (n <= 0) break
            out.write(chunk, 0, n)
            total += n
        }
        return out.toByteArray()
    }
}
