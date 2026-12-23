package com.apexmedia.player.engine

import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.engine.subtitle.SubtitleFormat
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleParserEngineTest {

    @Test
    fun parseSrt_handlesMultilineHtmlTagsAndTiming() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,250
            <i>Hello</i> <b>ApexMedia</b>
            Second line

            2
            00:00:05.000 --> 00:00:08.500
            {\an8}Top aligned cue
        """.trimIndent()

        val parsed = SubtitleParserEngine.parse(srt.toByteArray(Charsets.UTF_8), "movie.srt")
        assertEquals(SubtitleFormat.SRT, parsed.format)
        assertEquals("UTF-8", parsed.detectedCharset)
        assertEquals(2, parsed.cues.size)

        val c1 = parsed.cues[0]
        assertEquals(1500L, c1.startMs)
        assertEquals(4250L, c1.endMs)
        assertEquals("Hello ApexMedia\nSecond line", c1.text)
        assertTrue(c1.isBold)
        assertTrue(c1.isItalic)

        val c2 = parsed.cues[1]
        assertEquals(5000L, c2.startMs)
        assertEquals(8500L, c2.endMs)
        assertEquals(8, c2.alignment)
        assertEquals("Top aligned cue", c2.text)
    }

    @Test
    fun parseAss_supportsDynamicFormatOrderCommasInTextAndOverrideTags() {
        val ass = """
            [Script Info]
            Title: Test ASS
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:06.75,Default,,0,0,0,,{\an5\b1\i1}First part, with comma!\NLine two
            Dialogue: 0,0:00:10.00,0:00:12.00,Signs,,0,0,0,,{\pos(320,240)}Signpost\hHere
        """.trimIndent()

        val parsed = SubtitleParserEngine.parse(ass.toByteArray(Charsets.UTF_8), "anime.ass")
        assertEquals(SubtitleFormat.ASS, parsed.format)
        assertEquals(2, parsed.cues.size)

        val c1 = parsed.cues[0]
        assertEquals(2500L, c1.startMs)
        assertEquals(6750L, c1.endMs)
        assertEquals(5, c1.alignment)
        assertTrue(c1.isBold)
        assertTrue(c1.isItalic)
        assertEquals("First part, with comma!\nLine two", c1.text)

        val c2 = parsed.cues[1]
        assertEquals(10_000L, c2.startMs)
        assertEquals(12_000L, c2.endMs)
        assertEquals("Signpost Here", c2.text)
        assertEquals("Signs", c2.styleName)
    }

    @Test
    fun parseVtt_ignoresNotesAndParsesShortAndLongTimestamps() {
        val vtt = """
            WEBVTT

            NOTE This comment should be ignored

            00:01.200 --> 00:03.800
            Short VTT cue

            cue-2
            01:02:03.050 --> 01:02:05.500 align:center
            <b>Hour</b> VTT cue
        """.trimIndent()

        val parsed = SubtitleParserEngine.parse(vtt.toByteArray(Charsets.UTF_8), "clip.vtt")
        assertEquals(SubtitleFormat.VTT, parsed.format)
        assertEquals(2, parsed.cues.size)
        assertEquals(1200L, parsed.cues[0].startMs)
        assertEquals(3800L, parsed.cues[0].endMs)
        assertEquals("Short VTT cue", parsed.cues[0].text)
        assertEquals(3_723_050L, parsed.cues[1].startMs)
        assertEquals("Hour VTT cue", parsed.cues[1].text)
        assertTrue(parsed.cues[1].isBold)
    }

    @Test
    fun decodeBytes_supportsAutoBomWindows1252AndExplicitWindows1256() {
        // UTF-8 BOM
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Hello".toByteArray(Charsets.UTF_8)
        val (utf8Text, utf8Charset) = SubtitleParserEngine.decodeBytes(utf8BomBytes, SubtitleEncoding.AUTO)
        assertEquals("Hello", utf8Text)
        assertEquals("UTF-8", utf8Charset)

        // Windows-1252 byte 0xE9 ('é') is invalid UTF-8 -> auto-fallback to windows-1252
        val win1252Bytes = "Caf\u00E9".toByteArray(Charset.forName("windows-1252"))
        val (winText, winCharset) = SubtitleParserEngine.decodeBytes(win1252Bytes, SubtitleEncoding.AUTO)
        assertEquals("Café", winText)
        assertTrue(winCharset.equals("windows-1252", ignoreCase = true) || winCharset.equals("ISO-8859-1", ignoreCase = true))

        // Explicit Windows-1256 (Arabic / Urdu)
        val arabicSample = "مرحبا"
        val win1256Bytes = arabicSample.toByteArray(Charset.forName("windows-1256"))
        val (decodedArabic, arabicCharset) = SubtitleParserEngine.decodeBytes(win1256Bytes, SubtitleEncoding.WINDOWS_1256)
        assertEquals(arabicSample, decodedArabic)
        assertEquals("windows-1256", arabicCharset)
    }

    @Test
    fun findActiveCues_respectsPositiveAndNegativeSubtitleDelayOffsets() {
        val srt = """
            1
            00:00:10,000 --> 00:00:12,000
            Sync Test
        """.trimIndent()
        val cues = SubtitleParserEngine.parseText(srt, "sync.srt").cues

        // No delay: visible at 10.5s, hidden at 9.5s and 12.5s
        assertEquals(1, SubtitleParserEngine.findActiveCues(cues, positionMs = 10_500L, delayMs = 0L).size)
        assertTrue(SubtitleParserEngine.findActiveCues(cues, positionMs = 9_500L, delayMs = 0L).isEmpty())
        assertTrue(SubtitleParserEngine.findActiveCues(cues, positionMs = 12_500L, delayMs = 0L).isEmpty())

        // +1500ms delay: subtitle shifts to [11500, 13500)
        assertTrue(SubtitleParserEngine.findActiveCues(cues, positionMs = 10_500L, delayMs = 1500L).isEmpty())
        assertEquals(1, SubtitleParserEngine.findActiveCues(cues, positionMs = 12_500L, delayMs = 1500L).size)

        // -2000ms delay: subtitle appears earlier at [8000, 10000)
        assertEquals(1, SubtitleParserEngine.findActiveCues(cues, positionMs = 8_500L, delayMs = -2000L).size)
        assertFalse(SubtitleParserEngine.findActiveCues(cues, positionMs = 10_500L, delayMs = -2000L).isNotEmpty())
    }
}
