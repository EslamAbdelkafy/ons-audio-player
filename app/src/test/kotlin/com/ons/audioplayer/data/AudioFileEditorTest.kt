package com.ons.audioplayer.data

import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.ui.i18n.stringsFor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class AudioFileEditorTest {

    @Test
    fun id3TagWriter_updatesTagsAndPreservesUsltAndAudioPayload() {
        val fakeAudio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 0x11, 0x22, 0x33)

        // Build an MP3 with an existing USLT frame so we verify it is preserved after editing tags
        val lyricsBytes = "سبحان الله وبحمده".toByteArray(StandardCharsets.UTF_8)
        val usltPayload = byteArrayOf(3, 'a'.code.toByte(), 'r'.code.toByte(), 'a'.code.toByte(), 0) + lyricsBytes
        val usltFrame = byteArrayOf(
            'U'.code.toByte(), 'S'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte(),
            0, 0, 0, usltPayload.size.toByte(), 0, 0,
        ) + usltPayload
        val tagSize = usltFrame.size
        val origHeader = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            3, 0, 0,
            0, 0, 0, tagSize.toByte(),
        )
        val originalMp3 = origHeader + usltFrame + fakeAudio

        val updated = Id3TagWriter.updateMp3Bytes(
            originalBytes = originalMp3,
            title = "سورة الملك",
            artist = "ماهر المعيقلي",
            album = "المصحف المرتل",
        )

        // Verify ID3v2.3 header exists
        assertEquals('I'.code.toByte(), updated[0])
        assertEquals('D'.code.toByte(), updated[1])
        assertEquals('3'.code.toByte(), updated[2])
        assertEquals(3.toByte(), updated[3])

        // Verify preserved audio bytes at the end
        val tail = updated.copyOfRange(updated.size - fakeAudio.size, updated.size)
        assertArrayEquals(fakeAudio, tail)

        // Verify preserved USLT lyrics can still be extracted!
        val extracted = LyricsParser.extractId3Lyrics(ByteArrayInputStream(updated))
        assertNotNull(extracted)
        assertEquals("سبحان الله وبحمده", extracted!!.lines.first().text)
    }

    @Test
    fun id3TagWriter_stripsV24DataLengthIndicatorAndFlags() {
        val fakeAudio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 0xAA.toByte())
        val lyricsBytes = "الحمد لله".toByteArray(StandardCharsets.UTF_8)
        val usltBody = byteArrayOf(3, 'a'.code.toByte(), 'r'.code.toByte(), 'a'.code.toByte(), 0) + lyricsBytes
        // ID3v2.4 Data Length Indicator flag (0x01) + 4-byte syncsafe length prefix
        val dli = byteArrayOf(
            ((usltBody.size shr 21) and 0x7F).toByte(),
            ((usltBody.size shr 14) and 0x7F).toByte(),
            ((usltBody.size shr 7) and 0x7F).toByte(),
            (usltBody.size and 0x7F).toByte(),
        )
        val usltPayloadWithDli = dli + usltBody
        val usltFrameV24 = byteArrayOf(
            'U'.code.toByte(), 'S'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte(),
            ((usltPayloadWithDli.size shr 21) and 0x7F).toByte(),
            ((usltPayloadWithDli.size shr 14) and 0x7F).toByte(),
            ((usltPayloadWithDli.size shr 7) and 0x7F).toByte(),
            (usltPayloadWithDli.size and 0x7F).toByte(),
            0, 0x01,
        ) + usltPayloadWithDli
        // Also include an unsynchronised v2.4 frame (0x02) that must be skipped safely
        val unsyncPayload = byteArrayOf(0x01, 0x02, 0x03)
        val unsyncFrame = byteArrayOf(
            'C'.code.toByte(), 'O'.code.toByte(), 'M'.code.toByte(), 'M'.code.toByte(),
            0, 0, 0, unsyncPayload.size.toByte(),
            0, 0x02,
        ) + unsyncPayload
        val tagBody = usltFrameV24 + unsyncFrame
        val origHeader = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            4, 0, 0,
            ((tagBody.size shr 21) and 0x7F).toByte(),
            ((tagBody.size shr 14) and 0x7F).toByte(),
            ((tagBody.size shr 7) and 0x7F).toByte(),
            (tagBody.size and 0x7F).toByte(),
        )

        val updated = Id3TagWriter.updateMp3Bytes(
            originalBytes = origHeader + tagBody + fakeAudio,
            title = "تلاوة",
            artist = "قارئ",
            album = "ألبوم",
        )

        assertEquals(3.toByte(), updated[3])
        val tail = updated.copyOfRange(updated.size - fakeAudio.size, updated.size)
        assertArrayEquals(fakeAudio, tail)

        val extracted = LyricsParser.extractId3Lyrics(ByteArrayInputStream(updated))
        assertNotNull(extracted)
        assertEquals("الحمد لله", extracted!!.lines.first().text)
    }

    @Test
    fun sanitizeFileName_replacesInvalidPathChars() {
        assertEquals("Surah_Al-Kahf_18", AudioFileEditor.sanitizeFileName("  Surah/Al-Kahf:18  "))
        assertEquals("تلاوة_خاشعة", AudioFileEditor.sanitizeFileName("تلاوة?خاشعة"))
    }

    @Test
    fun localization_returnsArabicAndEnglishStrings() {
        val ar = stringsFor(AppLanguage.ARABIC)
        val en = stringsFor(AppLanguage.ENGLISH)
        assertEquals("أُنس", ar.appName)
        assertEquals("Ons", en.appName)
        assertTrue(ar.selectedCount(3).contains("3"))
        assertTrue(en.selectedCount(3).contains("3"))
    }
}
