package com.ons.audioplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class LyricsParserTest {

    @Test
    fun parseSyncedLrc_parsesTimestampsAndSortsLines() {
        val lrc = """
            [ti:سورة الفاتحة]
            [ar:مشاري العفاسي]
            [00:10.50]الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ
            [00:02.00]بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ
            [00:18.250][00:25.00]الرَّحْمَٰنِ الرَّحِيمِ
        """.trimIndent()

        val result = LyricsParser.parse(lrc, sourceLabel = "LRC")

        assertTrue(result.isSynced)
        assertEquals(4, result.lines.size)
        assertEquals(2_000L, result.lines[0].timestampMs)
        assertEquals("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", result.lines[0].text)
        assertEquals(10_500L, result.lines[1].timestampMs)
        assertEquals(18_250L, result.lines[2].timestampMs)
        assertEquals(25_000L, result.lines[3].timestampMs)
    }

    @Test
    fun findActiveLineIndex_tracksCurrentPlaybackPosition() {
        val lrc = """
            [00:02.00]السطر الأول
            [00:08.00]السطر الثاني
            [00:15.00]السطر الثالث
        """.trimIndent()
        val parsed = LyricsParser.parse(lrc)

        assertEquals(-1, LyricsParser.findActiveLineIndex(parsed.lines, 500L))
        assertEquals(0, LyricsParser.findActiveLineIndex(parsed.lines, 2_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(parsed.lines, 7_000L))
        assertEquals(1, LyricsParser.findActiveLineIndex(parsed.lines, 8_100L))
        assertEquals(2, LyricsParser.findActiveLineIndex(parsed.lines, 20_000L))
    }

    @Test
    fun parsePlainText_marksUnsynced() {
        val text = "سطر أول\nسطر ثاني"
        val parsed = LyricsParser.parse(text)

        assertFalse(parsed.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals("سطر أول", parsed.lines[0].text)
    }

    @Test
    fun extractId3Lyrics_readsUtf8UsltFrame() {
        val lyricsBytes = "الحمد لله رب العالمين".toByteArray(StandardCharsets.UTF_8)
        // USLT payload: encoding(3=UTF-8) + lang("ara") + empty descriptor(0x00) + lyrics
        val framePayload = byteArrayOf(3, 'a'.code.toByte(), 'r'.code.toByte(), 'a'.code.toByte(), 0) + lyricsBytes
        val frameHeader = byteArrayOf(
            'U'.code.toByte(), 'S'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte(),
            ((framePayload.size shr 24) and 0xFF).toByte(),
            ((framePayload.size shr 16) and 0xFF).toByte(),
            ((framePayload.size shr 8) and 0xFF).toByte(),
            (framePayload.size and 0xFF).toByte(),
            0, 0,
        )
        val tagBody = frameHeader + framePayload
        val tagSize = tagBody.size
        val id3Header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            3, 0, 0,
            ((tagSize shr 21) and 0x7F).toByte(),
            ((tagSize shr 14) and 0x7F).toByte(),
            ((tagSize shr 7) and 0x7F).toByte(),
            (tagSize and 0x7F).toByte(),
        )
        val mp3Stream = ByteArrayInputStream(id3Header + tagBody)

        val extracted = LyricsParser.extractId3Lyrics(mp3Stream)

        assertNotNull(extracted)
        assertEquals(1, extracted!!.lines.size)
        assertEquals("الحمد لله رب العالمين", extracted.lines[0].text)
    }
}
