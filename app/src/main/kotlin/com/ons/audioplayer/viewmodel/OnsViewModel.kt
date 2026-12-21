package com.ons.audioplayer.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.google.common.util.concurrent.ListenableFuture
import com.ons.audioplayer.audio.AudioEffectsManager
import com.ons.audioplayer.data.LyricsParser
import com.ons.audioplayer.data.MediaScanner
import com.ons.audioplayer.data.OnsDatabase
import com.ons.audioplayer.data.PreferencesManager
import com.ons.audioplayer.data.UserPreferences
import com.ons.audioplayer.model.LyricsContent
import com.ons.audioplayer.model.PlayerUiState
import com.ons.audioplayer.model.Playlist
import com.ons.audioplayer.model.RepeatModeUi
import com.ons.audioplayer.model.SortOption
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.service.AudioSessionHolder
import com.ons.audioplayer.service.OnsPlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OnsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = OnsDatabase(appContext)
    private val preferencesManager = PreferencesManager(appContext)
    private val mediaScanner = MediaScanner(appContext)
    private val audioEffectsManager = AudioEffectsManager(appContext)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var sleepTimerJob: Job? = null
    private var hasRestoredLastTrack = false

    val preferences: StateFlow<UserPreferences> = preferencesManager.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences(),
    )

    private val _allTracks = MutableStateFlow<List<Track>>(emptyList())
    val allTracks: StateFlow<List<Track>> = _allTracks.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _importedSources = MutableStateFlow<List<OnsDatabase.ImportedSource>>(emptyList())
    val importedSources: StateFlow<List<OnsDatabase.ImportedSource>> = _importedSources.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerUiState())
    val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

    private val _dynamicAccentColor = MutableStateFlow<Color?>(null)
    val dynamicAccentColor: StateFlow<Color?> = _dynamicAccentColor.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val filteredTracks: StateFlow<List<Track>> = combine(
        _allTracks,
        _searchQuery,
        preferences,
    ) { tracks, query, prefs ->
        filterAndSortTracks(tracks, query, prefs.sortOption)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        connectToPlaybackService()
        observeAudioSessionAndEffects()
        startPositionAndVisualizerLoop()
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            refreshPlaylistsAndSources()
            scanLibrary()
        }
    }

    private fun connectToPlaybackService() {
        val token = SessionToken(appContext, ComponentName(appContext, OnsPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncSavedSettingsToController(controller)
                    syncPlayerStateFromController(controller)
                    maybeRestoreLastTrack()
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun syncSavedSettingsToController(controller: MediaController) {
        val prefs = preferences.value
        controller.shuffleModeEnabled = prefs.shuffleEnabled
        controller.repeatMode = prefs.repeatMode.toMedia3RepeatMode()
        controller.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
    }

    private fun observeAudioSessionAndEffects() {
        viewModelScope.launch {
            AudioSessionHolder.audioSessionId.collect { sessionId ->
                if (sessionId > 0) {
                    val prefs = preferencesManager.preferencesFlow.first()
                    val levels = prefs.eqBandLevelsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
                    audioEffectsManager.attachToSession(
                        sessionId = sessionId,
                        savedEnabled = prefs.eqEnabled,
                        savedPresetId = prefs.eqPresetId,
                        savedBandLevels = levels,
                        savedBassBoost = prefs.bassBoostStrength,
                    )
                }
            }
        }
        viewModelScope.launch {
            audioEffectsManager.equalizerState.collect { eq ->
                _playerState.update { it.copy(equalizer = eq) }
            }
        }
        viewModelScope.launch {
            audioEffectsManager.visualizerMagnitudes.collect { mags ->
                _playerState.update { it.copy(visualizerMagnitudes = mags) }
            }
        }
        viewModelScope.launch {
            audioEffectsManager.isLiveVisualizer.collect { live ->
                _playerState.update { it.copy(isUsingLiveVisualizer = live) }
            }
        }
    }

    private fun startPositionAndVisualizerLoop() {
        viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val isPlaying = ctrl.isPlaying
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: _playerState.value.currentTrack?.durationMs ?: 0L
                    _playerState.update { state ->
                        if (state.positionMs != pos || state.durationMs != dur || state.isPlaying != isPlaying) {
                            state.copy(positionMs = pos, durationMs = dur, isPlaying = isPlaying)
                        } else {
                            state
                        }
                    }
                    audioEffectsManager.tickFallbackVisualizer(isPlaying, pos)

                    // Periodically persist playback position every ~3 seconds while playing
                    tickCount++
                    if (isPlaying && tickCount % 30 == 0) {
                        _playerState.value.currentTrack?.id?.let { id ->
                            preferencesManager.saveLastPlayback(id, pos)
                        }
                    }
                }
                delay(100L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            audioEffectsManager.setVisualizerCaptureActive(isPlaying)
            _playerState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                val trackId = _playerState.value.currentTrack?.id
                val pos = mediaController?.currentPosition ?: 0L
                if (trackId != null) {
                    viewModelScope.launch { preferencesManager.saveLastPlayback(trackId, pos) }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaController?.let { syncPlayerStateFromController(it) }
            val currentId = mediaItem?.mediaId ?: return
            viewModelScope.launch(Dispatchers.IO) {
                database.recordPlay(currentId)
                refreshTrackStatsOnly()
            }
            loadLyricsAndArtworkColorForTrackId(currentId)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            mediaController?.let { syncPlayerStateFromController(it) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playerState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playerState.update { it.copy(repeatMode = repeatMode.toRepeatModeUi()) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _playerState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }
    }

    private fun syncPlayerStateFromController(controller: MediaController) {
        val currentId = controller.currentMediaItem?.mediaId
        val queue = _playerState.value.queue
        val track = queue.firstOrNull { it.id == currentId }
            ?: _allTracks.value.firstOrNull { it.id == currentId }
        val index = if (currentId != null) queue.indexOfFirst { it.id == currentId } else -1

        _playerState.update { state ->
            state.copy(
                currentTrack = track ?: state.currentTrack,
                currentQueueIndex = if (index >= 0) index else state.currentQueueIndex,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { it > 0L } ?: track?.durationMs ?: state.durationMs,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode.toRepeatModeUi(),
                playbackSpeed = controller.playbackParameters.speed,
            )
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            val prefs = preferencesManager.preferencesFlow.first()
            val tracks = withContext(Dispatchers.IO) {
                val sources = database.getImportedSources()
                val stats = database.getAllTrackStats()
                _importedSources.value = sources
                mediaScanner.scanAllTracks(sources, stats, prefs.hideShortClips)
            }
            _allTracks.value = tracks
            _isScanning.value = false
            maybeRestoreLastTrack()
        }
    }

    private fun maybeRestoreLastTrack() {
        if (hasRestoredLastTrack) return
        val tracks = _allTracks.value
        val ctrl = mediaController ?: return
        if (tracks.isEmpty()) return
        if (ctrl.mediaItemCount > 0) {
            hasRestoredLastTrack = true
            return
        }
        hasRestoredLastTrack = true

        viewModelScope.launch {
            val prefs = preferencesManager.preferencesFlow.first()
            val lastId = prefs.lastTrackId ?: return@launch
            val startIndex = tracks.indexOfFirst { it.id == lastId }
            if (startIndex >= 0) {
                val mediaItems = tracks.map { it.toMediaItem() }
                ctrl.setMediaItems(mediaItems, startIndex, prefs.lastPositionMs.coerceAtLeast(0L))
                ctrl.prepare()
                ctrl.pause()
                _playerState.update {
                    it.copy(
                        queue = tracks,
                        currentTrack = tracks[startIndex],
                        currentQueueIndex = startIndex,
                        positionMs = prefs.lastPositionMs.coerceAtLeast(0L),
                        durationMs = tracks[startIndex].durationMs,
                    )
                }
                loadLyricsAndArtworkColorForTrackId(lastId)
            }
        }
    }

    private suspend fun refreshPlaylistsAndSources() {
        withContext(Dispatchers.IO) {
            _playlists.value = database.getAllPlaylists()
            _importedSources.value = database.getImportedSources()
        }
    }

    private suspend fun refreshTrackStatsOnly() {
        val stats = withContext(Dispatchers.IO) { database.getAllTrackStats() }
        _allTracks.update { list ->
            list.map { track ->
                val st = stats[track.id]
                if (st != null) {
                    track.copy(
                        isFavorite = st.isFavorite,
                        playCount = st.playCount,
                        lastPlayedAt = st.lastPlayedAt,
                    )
                } else {
                    track
                }
            }
        }
        _playerState.update { state ->
            val updatedCurrent = state.currentTrack?.let { cur ->
                val st = stats[cur.id]
                if (st != null) cur.copy(isFavorite = st.isFavorite, playCount = st.playCount, lastPlayedAt = st.lastPlayedAt)
                else cur
            }
            val updatedQueue = state.queue.map { tr ->
                val st = stats[tr.id]
                if (st != null) tr.copy(isFavorite = st.isFavorite, playCount = st.playCount, lastPlayedAt = st.lastPlayedAt)
                else tr
            }
            state.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    // region Playback Controls
    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val ctrl = mediaController ?: return
        val mediaItems = tracks.map { it.toMediaItem() }
        ctrl.setMediaItems(mediaItems, safeIndex, 0L)
        ctrl.prepare()
        ctrl.play()

        val selected = tracks[safeIndex]
        _playerState.update {
            it.copy(
                queue = tracks,
                currentTrack = selected,
                currentQueueIndex = safeIndex,
                durationMs = selected.durationMs,
                positionMs = 0L,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            database.recordPlay(selected.id)
            refreshTrackStatsOnly()
        }
        loadLyricsAndArtworkColorForTrackId(selected.id)
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        setShuffleEnabled(true)
        playQueue(shuffled, 0)
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0 && _allTracks.value.isNotEmpty()) {
            playQueue(filteredTracks.value.ifEmpty { _allTracks.value }, 0)
            return
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            ctrl.play()
        }
    }

    fun skipNext() {
        mediaController?.let { ctrl ->
            if (ctrl.hasNextMediaItem()) {
                ctrl.seekToNextMediaItem()
            } else if (ctrl.mediaItemCount > 0) {
                ctrl.seekTo(0, 0L)
            }
            ctrl.play()
        }
    }

    fun skipPrevious() {
        mediaController?.let { ctrl ->
            if (ctrl.currentPosition > 3_500L) {
                ctrl.seekTo(0L)
            } else if (ctrl.hasPreviousMediaItem()) {
                ctrl.seekToPreviousMediaItem()
            } else {
                ctrl.seekTo(0L)
            }
            ctrl.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(safe)
        _playerState.update { it.copy(positionMs = safe) }
    }

    fun seekRelative(deltaMs: Long) {
        val current = mediaController?.currentPosition ?: _playerState.value.positionMs
        val duration = _playerState.value.durationMs
        val target = (current + deltaMs).coerceIn(0L, duration.coerceAtLeast(0L))
        seekTo(target)
    }

    fun toggleShuffle() {
        setShuffleEnabled(!_playerState.value.shuffleEnabled)
    }

    private fun setShuffleEnabled(enabled: Boolean) {
        mediaController?.shuffleModeEnabled = enabled
        _playerState.update { it.copy(shuffleEnabled = enabled) }
        viewModelScope.launch { preferencesManager.setShuffle(enabled) }
    }

    fun cycleRepeatMode() {
        val next = when (_playerState.value.repeatMode) {
            RepeatModeUi.OFF -> RepeatModeUi.ALL
            RepeatModeUi.ALL -> RepeatModeUi.ONE
            RepeatModeUi.ONE -> RepeatModeUi.OFF
        }
        mediaController?.repeatMode = next.toMedia3RepeatMode()
        _playerState.update { it.copy(repeatMode = next) }
        viewModelScope.launch { preferencesManager.setRepeatMode(next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        _playerState.update { it.copy(playbackSpeed = clamped) }
        viewModelScope.launch { preferencesManager.setPlaybackSpeed(clamped) }
    }

    fun addToQueue(track: Track) {
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        ctrl.addMediaItem(track.toMediaItem())
        _playerState.update { it.copy(queue = it.queue + track) }
        showMessage("تمت إضافة «${track.title}» لقائمة الانتظار")
    }

    fun jumpToQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekTo(index, 0L)
            ctrl.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        val currentQueue = _playerState.value.queue
        if (index !in currentQueue.indices || index >= ctrl.mediaItemCount) return
        ctrl.removeMediaItem(index)
        val updated = currentQueue.toMutableList().apply { removeAt(index) }
        _playerState.update { it.copy(queue = updated) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _playerState.update { it.copy(sleepTimerRemainingMs = null) }
            showMessage("تم إلغاء مؤقت النوم")
            return
        }
        val totalMs = minutes * 60_000L
        _playerState.update { it.copy(sleepTimerRemainingMs = totalMs) }
        showMessage("سيتم إيقاف التشغيل بعد $minutes دقيقة")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1_000L)
                remaining -= 1_000L
                _playerState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            mediaController?.pause()
            _playerState.update { it.copy(sleepTimerRemainingMs = null) }
            showMessage("انتهى مؤقت النوم — تم إيقاف التشغيل")
        }
    }
    // endregion

    // region Equalizer & Visualizer
    fun onRecordAudioPermissionGranted() {
        audioEffectsManager.tryAttachVisualizer()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val updated = audioEffectsManager.setEqualizerEnabled(enabled)
        persistEqualizer(updated)
    }

    fun setEqualizerBand(bandIndex: Int, levelMb: Int) {
        val updated = audioEffectsManager.setBandLevel(bandIndex, levelMb)
        persistEqualizer(updated)
    }

    fun applyEqualizerPreset(presetId: Int) {
        val updated = audioEffectsManager.applyPreset(presetId)
        persistEqualizer(updated)
    }

    fun setBassBoost(strength: Int) {
        val updated = audioEffectsManager.setBassBoost(strength)
        persistEqualizer(updated)
    }

    private fun persistEqualizer(state: com.ons.audioplayer.model.EqualizerState) {
        viewModelScope.launch {
            preferencesManager.saveEqualizer(
                enabled = state.enabled,
                presetId = state.presetId,
                bandLevels = state.bandLevelsMb,
                bassBoost = state.bassBoostStrength,
            )
        }
    }
    // endregion

    // region Favorites, Playlists & Import
    fun toggleFavorite(track: Track) {
        val newFav = !track.isFavorite
        viewModelScope.launch(Dispatchers.IO) {
            database.setFavorite(track.id, newFav)
            refreshTrackStatsOnly()
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            database.createPlaylist(name)
            refreshPlaylistsAndSources()
        }
        showMessage("تم إنشاء قائمة «${name.trim()}»")
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            database.renamePlaylist(playlistId, newName)
            refreshPlaylistsAndSources()
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            database.deletePlaylist(playlistId)
            refreshPlaylistsAndSources()
        }
        showMessage("تم حذف القائمة")
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            database.addTrackToPlaylist(playlistId, track.id)
            refreshPlaylistsAndSources()
        }
        showMessage("تمت الإضافة إلى القائمة")
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            database.removeTrackFromPlaylist(playlistId, trackId)
            refreshPlaylistsAndSources()
        }
    }

    fun importFolder(treeUri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val name = runCatching { DocumentFile.fromTreeUri(appContext, treeUri)?.name }.getOrNull() ?: "مجلد مستورد"
        viewModelScope.launch(Dispatchers.IO) {
            database.addImportedSource(treeUri.toString(), "FOLDER", name)
            refreshPlaylistsAndSources()
        }
        showMessage("تم استيراد المجلد «$name»")
        scanLibrary()
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val name = runCatching { DocumentFile.fromSingleUri(appContext, uri)?.name }.getOrNull() ?: "ملف صوتي"
                database.addImportedSource(uri.toString(), "FILE", name)
            }
            refreshPlaylistsAndSources()
        }
        showMessage("تم استيراد ${uris.size} ملف صوتي")
        scanLibrary()
    }

    fun removeImportedSource(uri: String) {
        viewModelScope.launch(Dispatchers.IO) {
            database.removeImportedSource(uri)
            refreshPlaylistsAndSources()
        }
        scanLibrary()
    }
    // endregion

    // region Lyrics & Artwork Color
    private fun loadLyricsAndArtworkColorForTrackId(trackId: String) {
        val track = _playerState.value.queue.firstOrNull { it.id == trackId }
            ?: _allTracks.value.firstOrNull { it.id == trackId }
            ?: return

        viewModelScope.launch(Dispatchers.IO) {
            val lyrics = resolveLyrics(track)
            _playerState.update { it.copy(lyrics = lyrics) }

            val accent = extractAccentColor(track.albumArtUri)
            _dynamicAccentColor.value = accent
        }
    }

    private fun resolveLyrics(track: Track): LyricsContent? {
        // 1. Custom lyrics saved by user in SQLite
        database.getCustomLyrics(track.id)?.let { saved ->
            if (saved.isNotBlank()) return LyricsParser.parse(saved, sourceLabel = "محفوظة في أُنس")
        }
        // 2. Sibling .lrc or .txt file next to audio file
        LyricsParser.readSiblingLrcFile(track.filePath)?.let { return it }

        // 3. Embedded ID3v2 USLT tag inside MP3
        return runCatching {
            appContext.contentResolver.openInputStream(Uri.parse(track.uri))?.use { stream ->
                LyricsParser.extractId3Lyrics(stream)
            }
        }.getOrNull()
    }

    fun saveCustomLyricsForCurrentTrack(text: String) {
        val track = _playerState.value.currentTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            database.saveCustomLyrics(track.id, text)
            val parsed = if (text.isBlank()) resolveLyrics(track) else LyricsParser.parse(text, "محفوظة في أُنس")
            _playerState.update { it.copy(lyrics = parsed) }
        }
        showMessage("تم حفظ النص / الكلمات")
    }

    fun importLyricsFileForCurrentTrack(uri: Uri) {
        val track = _playerState.value.currentTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                database.saveCustomLyrics(track.id, content)
                _playerState.update { it.copy(lyrics = LyricsParser.parse(content, "ملف مستورد")) }
                showMessage("تم استيراد ملف الكلمات بنجاح")
            }
        }
    }

    private fun extractAccentColor(albumArtUri: String?): Color? {
        if (albumArtUri.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(albumArtUri)
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null
            val palette = Palette.from(bitmap).generate()
            bitmap.recycle()
            val argb = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: return null
            Color(argb)
        }.getOrNull()
    }
    // endregion

    // region Search, Sort & Preferences
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { preferencesManager.setSortOption(option) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesManager.setThemeMode(mode) }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch { preferencesManager.setVisualizerStyle(style) }
    }

    fun setHideShortClips(hide: Boolean) {
        viewModelScope.launch {
            preferencesManager.setHideShortClips(hide)
            scanLibrary()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun showMessage(msg: String) {
        _statusMessage.value = msg
    }
    // endregion

    override fun onCleared() {
        audioEffectsManager.release()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }

    companion object {
        fun filterAndSortTracks(
            tracks: List<Track>,
            query: String,
            sortOption: SortOption,
        ): List<Track> {
            val trimmed = query.trim()
            val filtered = if (trimmed.isEmpty()) {
                tracks
            } else {
                tracks.filter { track ->
                    track.title.contains(trimmed, ignoreCase = true) ||
                        track.artist.contains(trimmed, ignoreCase = true) ||
                        track.album.contains(trimmed, ignoreCase = true) ||
                        track.folderName.contains(trimmed, ignoreCase = true)
                }
            }
            return when (sortOption) {
                SortOption.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
                SortOption.ARTIST_ASC -> filtered.sortedWith(
                    compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() },
                )
                SortOption.DATE_ADDED_DESC -> filtered.sortedByDescending { it.dateAddedSec }
                SortOption.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
            }
        }
    }
}

private fun Track.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .apply {
            albumArtUri?.let { setArtworkUri(Uri.parse(it)) }
        }
        .build()

    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(Uri.parse(uri))
        .setMediaMetadata(metadata)
        .build()
}

private fun RepeatModeUi.toMedia3RepeatMode(): Int = when (this) {
    RepeatModeUi.OFF -> Player.REPEAT_MODE_OFF
    RepeatModeUi.ALL -> Player.REPEAT_MODE_ALL
    RepeatModeUi.ONE -> Player.REPEAT_MODE_ONE
}

private fun Int.toRepeatModeUi(): RepeatModeUi = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatModeUi.ALL
    Player.REPEAT_MODE_ONE -> RepeatModeUi.ONE
    else -> RepeatModeUi.OFF
}
