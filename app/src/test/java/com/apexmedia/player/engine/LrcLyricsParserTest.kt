package com.apexmedia.player.engine

import com.apexmedia.player.engine.lyrics.LrcLyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcLyricsParserTest {

    @Test
    fun parseSyncedLrc_handlesMultiTimestampMetadataAndOffset() {
        val lrc = """
            [ti:Starlight]
            [ar:Apex Band]
            [al:Offline Sessions]
            [offset:500]
            [00:05.00]Verse one line
            [00:10.00][00:30.50]Repeated chorus line
            [00:20.25]Verse two line
        """.trimIndent()

        val doc = LrcLyricsParser.parse(lrc)
        assertTrue(doc.isSynced)
        assertEquals("Starlight", doc.title)
        assertEquals("Apex Band", doc.artist)
        assertEquals("Offline Sessions", doc.album)
        assertEquals(500L, doc.offsetMs)
        assertEquals(4, doc.lines.size)

        // Verify chronological sort after expanding multi-timestamp line
        assertEquals(5_000L, doc.lines[0].timestampMs)
        assertEquals(10_000L, doc.lines[1].timestampMs)
        assertEquals(20_250L, doc.lines[2].timestampMs)
        assertEquals(30_500L, doc.lines[3].timestampMs)

        // Offset +500ms: at positionMs = 4600 -> effective 5100 -> index 0
        assertEquals(-1, doc.activeLineIndex(4_000L))
        assertEquals(0, doc.activeLineIndex(4_600L))
        assertEquals(1, doc.activeLineIndex(9_600L))
        assertEquals(2, doc.activeLineIndex(25_000L))
        assertEquals(3, doc.activeLineIndex(35_000L))
    }

    @Test
    fun parsePlainLyrics_fallsBackGracefully() {
        val plain = "Line one without timestamps\nLine two plain lyrics"
        val doc = LrcLyricsParser.parse(plain)
        assertFalse(doc.isSynced)
        assertTrue(doc.lines.isEmpty())
        assertEquals(plain, doc.plainText)
        assertEquals(-1, doc.activeLineIndex(10_000L))
    }
}
