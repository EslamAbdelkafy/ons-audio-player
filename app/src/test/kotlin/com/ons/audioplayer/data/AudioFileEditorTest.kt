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
