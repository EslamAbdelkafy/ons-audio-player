package com.ons.audioplayer.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaybackSnapshot(
    val title: String = "",
    val artist: String = "",
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val hasActiveTrack: Boolean = false,
)

object AudioSessionHolder {
    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    private val _playbackSnapshot = MutableStateFlow(PlaybackSnapshot())
    val playbackSnapshot: StateFlow<PlaybackSnapshot> = _playbackSnapshot.asStateFlow()

    fun update(sessionId: Int) {
        if (sessionId > 0) {
            _audioSessionId.value = sessionId
        }
    }

    fun updateSnapshot(snapshot: PlaybackSnapshot) {
        _playbackSnapshot.value = snapshot
    }

    fun clear() {
        _audioSessionId.value = 0
        _playbackSnapshot.value = PlaybackSnapshot()
    }
}
