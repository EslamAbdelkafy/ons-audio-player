package com.ons.audioplayer.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import com.ons.audioplayer.model.DefaultEqualizerPresets
import com.ons.audioplayer.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin

class AudioEffectsManager(private val context: Context) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0

    private val _equalizerState = MutableStateFlow(EqualizerState())
    val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _visualizerMagnitudes = MutableStateFlow(List(BAR_COUNT) { 0.08f })
    val visualizerMagnitudes: StateFlow<List<Float>> = _visualizerMagnitudes.asStateFlow()

    private val _isLiveVisualizer = MutableStateFlow(false)
    val isLiveVisualizer: StateFlow<Boolean> = _isLiveVisualizer.asStateFlow()

    private var smoothedBars = FloatArray(BAR_COUNT) { 0.08f }

    fun attachToSession(
        sessionId: Int,
        savedEnabled: Boolean,
        savedPresetId: Int,
        savedBandLevels: List<Int>,
        savedBassBoost: Int,
    ) {
        if (sessionId <= 0 || sessionId == attachedSessionId) return
        release()
        attachedSessionId = sessionId

        var minMb = -1500
        var maxMb = 1500
        var freqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
        var numBands = 5
        var supported = false

        runCatching {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            supported = true
            numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            minMb = range[0].toInt()
            maxMb = range[1].toInt()
            freqLabels = (0 until numBands).map { idx ->
                formatFrequencyLabel(eq.getCenterFreq(idx.toShort()) / 1000)
            }
            eq.enabled = savedEnabled
        }

        runCatching {
            val bb = BassBoost(0, sessionId)
            bassBoost = bb
            if (bb.strengthSupported) {
                bb.enabled = savedEnabled && savedBassBoost > 0
                bb.setStrength(savedBassBoost.coerceIn(0, 1000).toShort())
            }
        }

        val normalizedLevels = List(numBands) { idx ->
            savedBandLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
        }
        applyBandLevelsToHardware(normalizedLevels)

        _equalizerState.value = EqualizerState(
            isSupported = supported,
            enabled = savedEnabled,
            presetId = savedPresetId,
            bandFreqLabels = freqLabels,
            bandLevelsMb = normalizedLevels,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bassBoostStrength = savedBassBoost.coerceIn(0, 1000),
        )

        tryAttachVisualizer(sessionId)
    }

    fun tryAttachVisualizer(sessionId: Int = attachedSessionId) {
        if (sessionId <= 0) return
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            _isLiveVisualizer.value = false
            return
        }

        runCatching { visualizer?.release() }
        visualizer = null

        runCatching {
            val vis = Visualizer(sessionId)
            val captureRange = Visualizer.getCaptureSizeRange()
            val captureSize = captureRange.lastOrNull()?.coerceAtMost(1024) ?: 256
            vis.captureSize = captureSize
            vis.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int,
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int,
                    ) {
                        if (fft == null || fft.size < 4) return
                        val bars = computeFftBars(fft, BAR_COUNT)
                        for (i in 0 until BAR_COUNT) {
                            smoothedBars[i] = smoothedBars[i] * 0.55f + bars[i] * 0.45f
                        }
                        _visualizerMagnitudes.value = smoothedBars.toList()
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true,
            )
            vis.enabled = true
            visualizer = vis
            _isLiveVisualizer.value = true
        }.onFailure {
            _isLiveVisualizer.value = false
        }
    }

    fun setVisualizerCaptureActive(isPlaying: Boolean) {
        runCatching {
            visualizer?.enabled = isPlaying
        }
        if (!isPlaying) {
            smoothedBars = FloatArray(BAR_COUNT) { 0.08f }
            _visualizerMagnitudes.value = smoothedBars.toList()
        }
    }

    /**
     * Smooth fallback visualizer frame when live FFT capture is unavailable or permission is not granted.
     */
    fun tickFallbackVisualizer(isPlaying: Boolean, positionMs: Long) {
        if (_isLiveVisualizer.value) return
        if (!isPlaying) {
            val decayed = smoothedBars.map { (it * 0.8f).coerceAtLeast(0.08f) }
            decayed.forEachIndexed { idx, v -> smoothedBars[idx] = v }
            _visualizerMagnitudes.value = decayed
            return
        }
        val t = positionMs / 160.0
        val next = FloatArray(BAR_COUNT) { idx ->
            val norm = idx.toFloat() / (BAR_COUNT - 1).coerceAtLeast(1)
            val bell = 1.0f - kotlin.math.abs(norm - 0.5f) * 1.15f
            val wave1 = (sin(t + idx * 0.45) + 1.0) * 0.5
            val wave2 = (sin(t * 1.7 - idx * 0.28) + 1.0) * 0.5
            val target = (0.14f + (wave1 * 0.48 + wave2 * 0.34).toFloat() * bell).coerceIn(0.08f, 0.96f)
            smoothedBars[idx] * 0.45f + target * 0.55f
        }
        smoothedBars = next
        _visualizerMagnitudes.value = next.toList()
    }

    fun setEqualizerEnabled(enabled: Boolean): EqualizerState {
        runCatching { equalizer?.enabled = enabled }
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.enabled = enabled && _equalizerState.value.bassBoostStrength > 0
                }
            }
        }
        val updated = _equalizerState.value.copy(enabled = enabled)
        _equalizerState.value = updated
        return updated
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int): EqualizerState {
        val current = _equalizerState.value
        val clamped = levelMb.coerceIn(current.minLevelMb, current.maxLevelMb)
        val newLevels = current.bandLevelsMb.toMutableList()
        if (bandIndex in newLevels.indices) {
            newLevels[bandIndex] = clamped
            runCatching {
                equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
            }
        }
        val updated = current.copy(
            enabled = true,
            presetId = 5, // Custom preset
            bandLevelsMb = newLevels,
        )
        runCatching { equalizer?.enabled = true }
        _equalizerState.value = updated
        return updated
    }

    fun applyPreset(presetId: Int): EqualizerState {
        val current = _equalizerState.value
        if (presetId == 5) {
            applyBandLevelsToHardware(current.bandLevelsMb)
            runCatching { equalizer?.enabled = true }
            runCatching {
                bassBoost?.let { bb ->
                    if (bb.strengthSupported) {
                        bb.enabled = current.bassBoostStrength > 0
                        bb.setStrength(current.bassBoostStrength.coerceIn(0, 1000).toShort())
                    }
                }
            }
            val updated = current.copy(
                enabled = true,
                presetId = 5,
            )
            _equalizerState.value = updated
            return updated
        }
        val preset = DefaultEqualizerPresets.all.firstOrNull { it.id == presetId }
            ?: DefaultEqualizerPresets.all.first()
        val maxAbs = maxOf(kotlin.math.abs(current.minLevelMb), kotlin.math.abs(current.maxLevelMb))
        val newLevels = current.bandLevelsMb.indices.map { idx ->
            val ratio = preset.bandRatios.getOrElse(idx) { 0f }
            (ratio * maxAbs).toInt().coerceIn(current.minLevelMb, current.maxLevelMb)
        }
        applyBandLevelsToHardware(newLevels)
        runCatching { equalizer?.enabled = true }
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.enabled = preset.bassBoost > 0
                    bb.setStrength(preset.bassBoost.coerceIn(0, 1000).toShort())
                }
            }
        }
        val updated = current.copy(
            enabled = true,
            presetId = preset.id,
            bandLevelsMb = newLevels,
            bassBoostStrength = preset.bassBoost,
        )
        _equalizerState.value = updated
        return updated
    }

    fun setBassBoost(strength: Int): EqualizerState {
        val clamped = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.enabled = _equalizerState.value.enabled && clamped > 0
                    bb.setStrength(clamped.toShort())
                }
            }
        }
        val updated = _equalizerState.value.copy(bassBoostStrength = clamped)
        _equalizerState.value = updated
        return updated
    }

    private fun applyBandLevelsToHardware(levels: List<Int>) {
        val eq = equalizer ?: return
        levels.forEachIndexed { idx, level ->
            runCatching { eq.setBandLevel(idx.toShort(), level.toShort()) }
        }
    }

    fun release() {
        runCatching { visualizer?.release() }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        visualizer = null
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
        _isLiveVisualizer.value = false
    }

    companion object {
        const val BAR_COUNT = 32

        fun computeFftBars(fft: ByteArray, barCount: Int): FloatArray {
            val result = FloatArray(barCount) { 0.08f }
            val usableBins = (fft.size / 2) - 1
            if (usableBins <= 1) return result

            val step = (usableBins.toFloat() / barCount).coerceAtLeast(1f)
            for (i in 0 until barCount) {
                val binIndex = (1 + (i * step).toInt()).coerceIn(1, usableBins)
                val real = fft[2 * binIndex].toDouble()
                val imag = fft.getOrElse(2 * binIndex + 1) { 0 }.toDouble()
                val mag = hypot(real, imag)
                val db = if (mag > 0.0) 20.0 * log10(mag) else 0.0
                val normalized = (db / 42.0).toFloat().coerceIn(0.08f, 1.0f)
                result[i] = normalized
            }
            return result
        }

        fun formatFrequencyLabel(hz: Int): String {
            return if (hz >= 1000) {
                val khz = hz / 1000.0
                if (khz % 1.0 == 0.0) "${khz.toInt()}kHz" else String.format(java.util.Locale.US, "%.1fkHz", khz)
            } else {
                "${hz}Hz"
            }
        }
    }
}
