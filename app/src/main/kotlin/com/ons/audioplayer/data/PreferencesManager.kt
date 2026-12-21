package com.ons.audioplayer.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.PlayerLayoutStyle
import com.ons.audioplayer.model.RepeatModeUi
import com.ons.audioplayer.model.SortOption
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onsDataStore by preferencesDataStore(name = "ons_preferences")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ARABIC,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.BARS,
    val sortOption: SortOption = SortOption.TITLE_ASC,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeUi = RepeatModeUi.OFF,
    val playbackSpeed: Float = 1.0f,
    val eqEnabled: Boolean = false,
    val eqPresetId: Int = 0,
    val eqBandLevelsCsv: String = "0,0,0,0,0",
    val bassBoostStrength: Int = 0,
    val lastTrackId: String? = null,
    val lastPositionMs: Long = 0L,
    val hideShortClips: Boolean = true,
    val hideWhatsAppAudio: Boolean = true,
    val inAppIslandEnabled: Boolean = true,
    val floatingIslandEnabled: Boolean = false,
    val playerLayoutStyle: PlayerLayoutStyle = PlayerLayoutStyle.SPACIOUS,
    val lastLibraryFingerprint: String = "",
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET_ID = intPreferencesKey("eq_preset_id")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val HIDE_SHORT_CLIPS = booleanPreferencesKey("hide_short_clips")
        val HIDE_WHATSAPP_AUDIO = booleanPreferencesKey("hide_whatsapp_audio")
        val IN_APP_ISLAND = booleanPreferencesKey("in_app_island")
        val FLOATING_ISLAND = booleanPreferencesKey("floating_island")
        val PLAYER_LAYOUT = stringPreferencesKey("player_layout_style")
        val LIBRARY_FINGERPRINT = stringPreferencesKey("library_fingerprint")
    }

    val preferencesFlow: Flow<UserPreferences> = context.onsDataStore.data.map { prefs ->
        UserPreferences(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ARABIC,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            visualizerStyle = prefs[Keys.VISUALIZER_STYLE]?.let { runCatching { VisualizerStyle.valueOf(it) }.getOrNull() }
                ?: VisualizerStyle.BARS,
            sortOption = prefs[Keys.SORT_OPTION]?.let { runCatching { SortOption.valueOf(it) }.getOrNull() }
                ?: SortOption.TITLE_ASC,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE]?.let { runCatching { RepeatModeUi.valueOf(it) }.getOrNull() }
                ?: RepeatModeUi.OFF,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetId = prefs[Keys.EQ_PRESET_ID] ?: 0,
            eqBandLevelsCsv = prefs[Keys.EQ_BAND_LEVELS] ?: "0,0,0,0,0",
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            lastTrackId = prefs[Keys.LAST_TRACK_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            hideShortClips = prefs[Keys.HIDE_SHORT_CLIPS] ?: true,
            hideWhatsAppAudio = prefs[Keys.HIDE_WHATSAPP_AUDIO] ?: true,
            inAppIslandEnabled = prefs[Keys.IN_APP_ISLAND] ?: true,
            floatingIslandEnabled = prefs[Keys.FLOATING_ISLAND] ?: false,
            playerLayoutStyle = prefs[Keys.PLAYER_LAYOUT]?.let { runCatching { PlayerLayoutStyle.valueOf(it) }.getOrNull() }
                ?: PlayerLayoutStyle.SPACIOUS,
            lastLibraryFingerprint = prefs[Keys.LIBRARY_FINGERPRINT] ?: "",
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.onsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.onsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.onsDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setSortOption(option: SortOption) {
        context.onsDataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.onsDataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeUi) {
        context.onsDataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.onsDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed }
    }

    suspend fun saveEqualizer(enabled: Boolean, presetId: Int, bandLevels: List<Int>, bassBoost: Int) {
        context.onsDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET_ID] = presetId
            it[Keys.EQ_BAND_LEVELS] = bandLevels.joinToString(",")
            it[Keys.BASS_BOOST] = bassBoost
        }
    }

    suspend fun saveLastPlayback(trackId: String, positionMs: Long) {
        context.onsDataStore.edit {
            it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POSITION_MS] = positionMs
        }
    }

    suspend fun setHideShortClips(hide: Boolean) {
        context.onsDataStore.edit { it[Keys.HIDE_SHORT_CLIPS] = hide }
    }

    suspend fun setHideWhatsAppAudio(hide: Boolean) {
        context.onsDataStore.edit { it[Keys.HIDE_WHATSAPP_AUDIO] = hide }
    }

    suspend fun setInAppIslandEnabled(enabled: Boolean) {
        context.onsDataStore.edit { it[Keys.IN_APP_ISLAND] = enabled }
    }

    suspend fun setFloatingIslandEnabled(enabled: Boolean) {
        context.onsDataStore.edit { it[Keys.FLOATING_ISLAND] = enabled }
    }

    suspend fun setPlayerLayoutStyle(style: PlayerLayoutStyle) {
        context.onsDataStore.edit { it[Keys.PLAYER_LAYOUT] = style.name }
    }

    suspend fun setLibraryFingerprint(fingerprint: String) {
        context.onsDataStore.edit { it[Keys.LIBRARY_FINGERPRINT] = fingerprint }
    }
}
