package com.ons.audioplayer.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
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
import com.ons.audioplayer.data.AudioFileEditor
import com.ons.audioplayer.data.FileOperationResult
import com.ons.audioplayer.data.LyricsParser
import com.ons.audioplayer.data.MediaScanner
import com.ons.audioplayer.data.OnsDatabase
import com.ons.audioplayer.data.PreferencesManager
import com.ons.audioplayer.data.UserPreferences
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.LyricsContent
import com.ons.audioplayer.model.PlayerLayoutStyle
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
import java.io.ByteArrayOutputStream
import java.io.File

sealed interface PendingFileAction {
    data class Delete(val tracks: List<Track>, val intentSender: IntentSender) : PendingFileAction
    data class Edit(
        val track: Track,
        val newBaseFileName: String,
        val newTitle: String,
        val newArtist: String,
        val newAlbum: String,
        val intentSender: IntentSender,
    ) : PendingFileAction
}

class OnsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = OnsDatabase(appContext)
    private val preferencesManager = PreferencesManager(appContext)
    private val mediaScanner = MediaScanner(appContext)
    private val audioFileEditor = AudioFileEditor(appContext)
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

    private val _pendingFileAction = MutableStateFlow<PendingFileAction?>(null)
    val pendingFileAction: StateFlow<PendingFileAction?> = _pendingFileAction.asStateFlow()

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

    private fun isArabic(): Boolean = preferences.value.language == AppLanguage.ARABIC

    private fun localized(ar: String, en: String): String = if (isArabic()) ar else en

    private fun loadInitialData() {
        viewModelScope.launch {
            refreshPlaylistsAndSources()
            // 1. Load cached library instantly from SQLite (~20ms) — zero startup wait!
            val cached = withContext(Dispatchers.IO) {
                val stats = database.getAllTrackStats()
                val overrides = database.getAllMetadataOverrides()
                database.getCachedTracks(stats, overrides)
            }
            if (cached.isNotEmpty()) {
                _allTracks.value = cached
                maybeRestoreLastTrack()
            }

            // 2. Ultra-fast fingerprint check (~5ms): only re-scan if device files actually changed or cache is empty
            val prefs = preferencesManager.preferencesFlow.first()
            val sources = _importedSources.value
            val currentFp = withContext(Dispatchers.IO) {
                mediaScanner.computeLibraryFingerprint(sources, prefs.hideShortClips, prefs.hideWhatsAppAudio)
            }
            if (cached.isEmpty() || currentFp != prefs.lastLibraryFingerprint) {
                scanLibrary(showSpinner = cached.isEmpty())
            }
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

    fun scanLibrary(showSpinner: Boolean = true) {
        viewModelScope.launch {
            if (showSpinner && _allTracks.value.isEmpty()) {
                _isScanning.value = true
            }
            val prefs = preferencesManager.preferencesFlow.first()
            val (tracks, fingerprint) = withContext(Dispatchers.IO) {
                val sources = database.getImportedSources()
                val stats = database.getAllTrackStats()
                val overrides = database.getAllMetadataOverrides()
                _importedSources.value = sources
                val scanned = mediaScanner.scanAllTracks(
                    sources,
                    stats,
                    overrides,
                    prefs.hideShortClips,
                    prefs.hideWhatsAppAudio,
                )
                database.replaceCachedTracks(scanned)
                val fp = mediaScanner.computeLibraryFingerprint(sources, prefs.hideShortClips, prefs.hideWhatsAppAudio)
                scanned to fp
            }
            preferencesManager.setLibraryFingerprint(fingerprint)
            _allTracks.value = tracks
            // Keep current track metadata synced with newly scanned values
            val tracksById = tracks.associateBy { it.id }
            _playerState.update { state ->
                state.copy(
                    currentTrack = state.currentTrack?.let { tracksById[it.id] ?: it },
                    queue = state.queue.mapNotNull { tracksById[it.id] },
                )
            }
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
                val mediaItems = withContext(Dispatchers.IO) { tracks.map { it.toMediaItem(appContext) } }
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
        viewModelScope.launch {
            runCatching { appContext.startService(Intent(appContext, OnsPlaybackService::class.java)) }
            val mediaItems = withContext(Dispatchers.IO) { tracks.map { it.toMediaItem(appContext) } }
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
            withContext(Dispatchers.IO) {
                database.recordPlay(selected.id)
                refreshTrackStatsOnly()
            }
            loadLyricsAndArtworkColorForTrackId(selected.id)
        }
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
            runCatching { appContext.startService(Intent(appContext, OnsPlaybackService::class.java)) }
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
        addTracksToQueue(listOf(track))
    }

    fun addTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(tracks, 0)
            return
        }
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { tracks.map { it.toMediaItem(appContext) } }
            ctrl.addMediaItems(items)
            _playerState.update { it.copy(queue = it.queue + tracks) }
            showMessage(
                if (tracks.size == 1) {
                    localized("تمت إضافة «${tracks.first().title}» لقائمة الانتظار", "Added \"${tracks.first().title}\" to queue")
                } else {
                    localized("تمت إضافة ${tracks.size} مقاطع لقائمة الانتظار", "Added ${tracks.size} tracks to queue")
                },
            )
        }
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
            showMessage(localized("تم إلغاء مؤقت النوم", "Sleep timer cancelled"))
            return
        }
        val totalMs = minutes * 60_000L
        _playerState.update { it.copy(sleepTimerRemainingMs = totalMs) }
        showMessage(localized("سيتم إيقاف التشغيل بعد $minutes دقيقة", "Playback will pause in $minutes min"))
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1_000L)
                remaining -= 1_000L
                _playerState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            mediaController?.pause()
            _playerState.update { it.copy(sleepTimerRemainingMs = null) }
            showMessage(localized("انتهى مؤقت النوم — تم إيقاف التشغيل", "Sleep timer ended — paused"))
        }
    }
    // endregion

    // region File Delete, Rename & Edit ID3
    fun deleteTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { audioFileEditor.requestDeleteTracks(tracks) }
            when (result) {
                is FileOperationResult.Success -> finishDeletingTracks(tracks)
                is FileOperationResult.NeedsUserConsent -> {
                    _pendingFileAction.value = PendingFileAction.Delete(tracks, result.intentSender)
                }
                is FileOperationResult.Failure -> {
                    showMessage(localized("تعذر حذف الملف: ${result.reason}", "Could not delete file: ${result.reason}"))
                }
            }
        }
    }

    fun editTrackMetadataAndRename(
        track: Track,
        newBaseFileName: String,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
    ) {
        viewModelScope.launch {
            val writeConsent = withContext(Dispatchers.IO) { audioFileEditor.requestWriteConsentIfNeeded(track) }
            if (writeConsent != null) {
                _pendingFileAction.value = PendingFileAction.Edit(
                    track = track,
                    newBaseFileName = newBaseFileName,
                    newTitle = newTitle,
                    newArtist = newArtist,
                    newAlbum = newAlbum,
                    intentSender = writeConsent,
                )
            } else {
                performEditNow(track, newBaseFileName, newTitle, newArtist, newAlbum)
            }
        }
    }

    fun onFileConsentResult(granted: Boolean) {
        val action = _pendingFileAction.value ?: return
        _pendingFileAction.value = null
        if (!granted) {
            showMessage(localized("تم إلغاء العملية", "Operation cancelled"))
            return
        }
        when (action) {
            is PendingFileAction.Delete -> finishDeletingTracks(action.tracks)
            is PendingFileAction.Edit -> {
                viewModelScope.launch {
                    performEditNow(
                        track = action.track,
                        newBaseFileName = action.newBaseFileName,
                        newTitle = action.newTitle,
                        newArtist = action.newArtist,
                        newAlbum = action.newAlbum,
                    )
                }
            }
        }
    }

    private suspend fun performEditNow(
        track: Track,
        newBaseFileName: String,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
    ) {
        val cleanTitle = newTitle.trim().ifEmpty { track.title }
        val cleanArtist = newArtist.trim().ifEmpty { track.artist }
        val cleanAlbum = newAlbum.trim().ifEmpty { track.album }

        val result = withContext(Dispatchers.IO) {
            database.saveMetadataOverride(track.id, cleanTitle, cleanArtist, cleanAlbum)
            audioFileEditor.applyRenameAndMetadata(
                track = track,
                newBaseFileName = newBaseFileName,
                newTitle = cleanTitle,
                newArtist = cleanArtist,
                newAlbum = cleanAlbum,
            )
        }

        when (result) {
            is FileOperationResult.Success -> {
                showMessage(localized("تم حفظ تعديلات الملف بنجاح", "File renamed & tags updated"))
                scanLibrary()
            }
            is FileOperationResult.NeedsUserConsent -> {
                _pendingFileAction.value = PendingFileAction.Edit(
                    track = track,
                    newBaseFileName = newBaseFileName,
                    newTitle = cleanTitle,
                    newArtist = cleanArtist,
                    newAlbum = cleanAlbum,
                    intentSender = result.intentSender,
                )
            }
            is FileOperationResult.Failure -> {
                // Even if OS prevented rewriting raw file, DB override is saved
                showMessage(localized("تم تحديث البيانات داخل التطبيق", "Metadata updated in library"))
                scanLibrary()
            }
        }
    }

    private fun finishDeletingTracks(tracks: List<Track>) {
        val deletedIds = tracks.map { it.id }.toSet()
        // Remove from active queue / stop if currently playing
        mediaController?.let { ctrl ->
            val currentQueue = _playerState.value.queue
            val remaining = currentQueue.filterNot { it.id in deletedIds }
            if (remaining.size != currentQueue.size) {
                for (i in ctrl.mediaItemCount - 1 downTo 0) {
                    if (ctrl.getMediaItemAt(i).mediaId in deletedIds) {
                        ctrl.removeMediaItem(i)
                    }
                }
                _playerState.update { state ->
                    val nextCurrent = if (state.currentTrack?.id in deletedIds) {
                        remaining.firstOrNull()
                    } else {
                        state.currentTrack
                    }
                    state.copy(queue = remaining, currentTrack = nextCurrent)
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            deletedIds.forEach { database.deleteTrackReferences(it) }
            refreshPlaylistsAndSources()
        }
        showMessage(
            if (tracks.size == 1) {
                localized("تم حذف «${tracks.first().title}»", "Deleted \"${tracks.first().title}\"")
            } else {
                localized("تم حذف ${tracks.size} ملفات بنجاح", "Deleted ${tracks.size} files")
            },
        )
        scanLibrary()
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
        showMessage(localized("تم إنشاء قائمة «${name.trim()}»", "Created playlist \"${name.trim()}\""))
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
        showMessage(localized("تم حذف القائمة", "Playlist deleted"))
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        addTracksToPlaylist(playlistId, listOf(track))
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            database.addTracksToPlaylist(playlistId, tracks.map { it.id })
            refreshPlaylistsAndSources()
        }
        showMessage(
            if (tracks.size == 1) {
                localized("تمت الإضافة إلى القائمة", "Added to playlist")
            } else {
                localized("تمت إضافة ${tracks.size} مقاطع إلى القائمة", "Added ${tracks.size} tracks to playlist")
            },
        )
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
        val name = runCatching { DocumentFile.fromTreeUri(appContext, treeUri)?.name }.getOrNull()
            ?: localized("مجلد مستورد", "Imported Folder")
        viewModelScope.launch(Dispatchers.IO) {
            database.addImportedSource(treeUri.toString(), "FOLDER", name)
            refreshPlaylistsAndSources()
        }
        showMessage(localized("تم استيراد المجلد «$name»", "Imported folder \"$name\""))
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
                val name = runCatching { DocumentFile.fromSingleUri(appContext, uri)?.name }.getOrNull()
                    ?: localized("ملف صوتي", "Audio File")
                database.addImportedSource(uri.toString(), "FILE", name)
            }
            refreshPlaylistsAndSources()
        }
        showMessage(localized("تم استيراد ${uris.size} ملف صوتي", "Imported ${uris.size} audio files"))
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
        database.getCustomLyrics(track.id)?.let { saved ->
            if (saved.isNotBlank()) {
                return LyricsParser.parse(saved, sourceLabel = localized("محفوظة في أُنس", "Saved in Ons"))
            }
        }
        LyricsParser.readSiblingLrcFile(track.filePath)?.let { return it }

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
            val parsed = if (text.isBlank()) {
                resolveLyrics(track)
            } else {
                LyricsParser.parse(text, localized("محفوظة في أُنس", "Saved in Ons"))
            }
            _playerState.update { it.copy(lyrics = parsed) }
        }
        showMessage(localized("تم حفظ النص / الكلمات", "Lyrics saved"))
    }

    fun importLyricsFileForCurrentTrack(uri: Uri) {
        val track = _playerState.value.currentTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                database.saveCustomLyrics(track.id, content)
                _playerState.update {
                    it.copy(lyrics = LyricsParser.parse(content, localized("ملف مستورد", "Imported file")))
                }
                showMessage(localized("تم استيراد ملف الكلمات بنجاح", "Lyrics file imported"))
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

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesManager.setLanguage(language) }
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

    fun setHideWhatsAppAudio(hide: Boolean) {
        viewModelScope.launch {
            preferencesManager.setHideWhatsAppAudio(hide)
            scanLibrary()
        }
    }

    fun setPlayerLayoutStyle(style: PlayerLayoutStyle) {
        viewModelScope.launch { preferencesManager.setPlayerLayoutStyle(style) }
    }

    fun showTransientMessage(msg: String) {
        _statusMessage.value = msg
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

private var cachedDefaultArtworkBytes: ByteArray? = null

private fun getDefaultArtworkBytes(): ByteArray {
    cachedDefaultArtworkBytes?.let { return it }
    val size = 256
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0B2E2B") }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#E2B963")
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    canvas.drawCircle(size / 2f, size / 2f, 92f, ringPaint)

    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val heights = floatArrayOf(46f, 82f, 114f, 82f, 46f)
    val colors = intArrayOf(
        android.graphics.Color.parseColor("#10B981"),
        android.graphics.Color.parseColor("#E2B963"),
        android.graphics.Color.WHITE,
        android.graphics.Color.parseColor("#E2B963"),
        android.graphics.Color.parseColor("#10B981"),
    )
    val barWidth = 14f
    val gap = 12f
    val totalWidth = heights.size * barWidth + (heights.size - 1) * gap
    var x = (size - totalWidth) / 2f
    heights.forEachIndexed { idx, h ->
        barPaint.color = colors[idx]
        val top = (size - h) / 2f
        canvas.drawRoundRect(x, top, x + barWidth, top + h, 7f, 7f, barPaint)
        x += barWidth + gap
    }

    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
    bmp.recycle()
    return out.toByteArray().also { cachedDefaultArtworkBytes = it }
}

private fun Track.toMediaItem(context: android.content.Context): MediaItem {
    val artBytes = albumArtUri?.let { artStr ->
        runCatching {
            val parsed = Uri.parse(artStr)
            if (parsed.scheme == "file") {
                val f = File(parsed.path.orEmpty())
                if (f.exists() && f.length() in 1..(1024 * 1024)) f.readBytes() else null
            } else {
                context.contentResolver.openInputStream(parsed)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size <= 1024 * 1024) bytes else null
                }
            }
        }.getOrNull()
    } ?: getDefaultArtworkBytes()

    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setDisplayTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .apply {
            albumArtUri?.let { setArtworkUri(Uri.parse(it)) }
            setArtworkData(artBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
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
