package com.ons.audioplayer.model

import java.util.Locale

data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val folderName: String,
    val folderPath: String,
    val albumArtUri: String?,
    val dateAddedSec: Long,
    val filePath: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long = 0L,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
)

data class Playlist(
    val id: Long,
    val name: String,
    val trackIds: List<String>,
    val createdAt: Long,
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String,
)

data class LyricsContent(
    val rawText: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val sourceLabel: String = "",
)

enum class AppLanguage {
    ARABIC,
    ENGLISH,
}

enum class PlayerLayoutStyle {
    SPACIOUS,
    COMPACT,
}

enum class ThemeMode(val labelAr: String) {
    SYSTEM("تلقائي (حسب النظام)"),
    DARK("الوضع الليلي"),
    LIGHT("الوضع النهاري"),
}

enum class VisualizerStyle(val labelAr: String) {
    BARS("أعمدة طيفية"),
    WAVE("موجات ناعمة"),
    ORBIT("هالة دائرية"),
}

enum class SortOption(val labelAr: String) {
    TITLE_ASC("الاسم (أ - ي)"),
    ARTIST_ASC("القارئ / المؤدي"),
    DATE_ADDED_DESC("الأحدث إضافة"),
    DURATION_DESC("الأطول مدة"),
}

enum class RepeatModeUi(val labelAr: String) {
    OFF("بدون تكرار"),
    ALL("تكرار القائمة"),
    ONE("تكرار المقطع"),
}

enum class LibraryTab(val labelAr: String) {
    TRACKS("المقاطع"),
    FOLDERS("المجلدات"),
    ARTISTS("القارئ / المؤدي"),
    ALBUMS("الألبومات"),
}

enum class MainDestination(val labelAr: String) {
    LIBRARY("المكتبة"),
    PLAYLISTS("القوائم"),
    SETTINGS("الإعدادات"),
}

data class EqualizerPreset(
    val id: Int,
    val nameAr: String,
    /** Relative gains in range -1.0f..1.0f across 5 bands (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz). */
    val bandRatios: List<Float>,
    val bassBoost: Int,
)

object DefaultEqualizerPresets {
    val all: List<EqualizerPreset> = listOf(
        EqualizerPreset(0, "عادي", listOf(0f, 0f, 0f, 0f, 0f), 0),
        EqualizerPreset(1, "صوت واضح / دروس", listOf(-0.25f, 0.2f, 0.65f, 0.5f, 0.1f), 100),
        EqualizerPreset(2, "تلاوة دافئة", listOf(0.25f, 0.35f, 0.3f, 0.15f, -0.1f), 250),
        EqualizerPreset(3, "كلاسيك", listOf(0.35f, 0.15f, -0.1f, 0.25f, 0.4f), 200),
        EqualizerPreset(4, "عمق صوتي", listOf(0.75f, 0.45f, 0.0f, 0.15f, 0.3f), 650),
        EqualizerPreset(5, "مخصص", listOf(0f, 0f, 0f, 0f, 0f), 0),
    )
}

data class EqualizerState(
    val isSupported: Boolean = true,
    val enabled: Boolean = false,
    val presetId: Int = 0,
    val bandFreqLabels: List<String> = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz"),
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bassBoostStrength: Int = 0, // 0..1000
)

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeUi = RepeatModeUi.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long? = null,
    val equalizer: EqualizerState = EqualizerState(),
    val visualizerMagnitudes: List<Float> = List(32) { 0.08f },
    val isUsingLiveVisualizer: Boolean = false,
    val lyrics: LyricsContent? = null,
)

fun formatDuration(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", kb)
    }
}

fun <T> reorderList(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) {
        return items
    }
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}
