package com.ons.audioplayer.viewmodel

import com.ons.audioplayer.audio.AudioEffectsManager
import com.ons.audioplayer.data.MediaScanner
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.SortOption
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.formatDuration
import com.ons.audioplayer.model.formatFileSize
import com.ons.audioplayer.model.reorderList
import com.ons.audioplayer.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {

    private val sampleTracks = listOf(
        Track(
            id = "1",
            uri = "content://1",
            title = "سورة الكهف",
            artist = "ماهر المعيقلي",
            album = "المصحف المرتل",
            durationMs = 1_800_000L,
            folderName = "القرآن",
            folderPath = "/Music/Quran",
            albumArtUri = null,
            dateAddedSec = 100L,
        ),
        Track(
            id = "2",
            uri = "content://2",
            title = "أذكار الصباح",
            artist = "مشاري العفاسي",
            album = "الأذكار اليومية",
            durationMs = 420_000L,
            folderName = "الأذكار",
            folderPath = "/Music/Azkar",
            albumArtUri = null,
            dateAddedSec = 300L,
        ),
        Track(
            id = "3",
            uri = "content://3",
            title = "درس في التزكية",
            artist = "أحمد السيد",
            album = "دروس مختارة",
            durationMs = 2_400_000L,
            folderName = "الدروس",
            folderPath = "/Music/Lectures",
            albumArtUri = null,
            dateAddedSec = 200L,
        ),
    )

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("03:05", formatDuration(185_000L))
        assertEquals("1:02:09", formatDuration(3_729_000L))
    }

    @Test
    fun formatFileSize_formatsKbAndMb() {
        assertEquals("—", formatFileSize(0L))
        assertEquals("512 KB", formatFileSize(512 * 1024L))
        assertEquals("4.5 MB", formatFileSize((4.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun filterAndSortTracks_matchesArabicQueryAndSortsCorrectly() {
        val bySearch = OnsViewModel.filterAndSortTracks(sampleTracks, "العفاسي", SortOption.TITLE_ASC)
        assertEquals(1, bySearch.size)
        assertEquals("2", bySearch.first().id)

        val byDuration = OnsViewModel.filterAndSortTracks(sampleTracks, "", SortOption.DURATION_DESC)
        assertEquals(listOf("3", "1", "2"), byDuration.map { it.id })

        val byRecent = OnsViewModel.filterAndSortTracks(sampleTracks, "", SortOption.DATE_ADDED_DESC)
        assertEquals(listOf("2", "3", "1"), byRecent.map { it.id })
    }

    @Test
    fun audioEffectsHelpers_formatFreqAndComputeFftBars() {
        assertEquals("60Hz", AudioEffectsManager.formatFrequencyLabel(60))
        assertEquals("1kHz", AudioEffectsManager.formatFrequencyLabel(1000))
        assertEquals("3.6kHz", AudioEffectsManager.formatFrequencyLabel(3600))

        val fakeFft = ByteArray(128) { idx -> if (idx % 2 == 0) 40 else 20 }
        val bars = AudioEffectsManager.computeFftBars(fakeFft, 16)
        assertEquals(16, bars.size)
        assertTrue(bars.all { it in 0.08f..1.0f })
    }

    @Test
    fun mediaScannerFilter_excludesWhatsAppAndSystemFoldersOnly() {
        assertTrue(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/AUD-2026.mp3",
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio",
                "WhatsApp Audio",
            ),
        )
        assertTrue(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/WhatsApp/Media/WhatsApp Voice Notes/202601/PTT-001.opus",
                "/storage/emulated/0/WhatsApp/Media/WhatsApp Voice Notes/202601",
                "202601",
            ),
        )
        assertTrue(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/Notifications/ping.mp3",
                "/storage/emulated/0/Notifications",
                "Notifications",
            ),
        )
        assertFalse(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/Music/Quran/018_AlKahf.mp3",
                "/storage/emulated/0/Music/Quran",
                "Quran",
            ),
        )
        assertFalse(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/Music/Private/recitation.mp3",
                "/storage/emulated/0/Music/Private",
                "Private",
            ),
        )
        assertTrue(
            MediaScanner.shouldExcludeSystemOrWhatsApp(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/Sent/AUD-001.mp3",
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/Sent",
                "Sent",
            ),
        )
        assertEquals("Unknown", stringsFor(AppLanguage.ENGLISH).displayArtist("غير معروف"))
        assertEquals("No Album", stringsFor(AppLanguage.ENGLISH).displayAlbum("بدون ألبوم"))
    }

    @Test
    fun reorderList_movesItemsUpAndDownCleanly() {
        val original = listOf("A", "B", "C", "D")
        assertEquals(listOf("C", "A", "B", "D"), reorderList(original, 2, 0))
        assertEquals(listOf("B", "C", "A", "D"), reorderList(original, 0, 2))
        assertEquals(original, reorderList(original, -1, 2))
        assertEquals(original, reorderList(original, 1, 9))
    }
}
