package com.tmtimbres.app.audio

import com.tmtimbres.app.model.LayerUiState

class AudioEngineBridge(
    private val onStartAudioNative: (() -> Boolean)? = null,
    private val onStopAudioNative: (() -> Unit)? = null,
    private val onSetAudioOutputConfigNative: ((deviceId: Int, bufferBursts: Int) -> Boolean)? = null,
    private val onGetEstimatedLatencyMsNative: (() -> Float)? = null,
    private val onLoadLayerSoundFontNative: ((layerIndex: Int, path: String) -> Boolean)? = null,
    private val onSetLayerConfigNative: ((
        layerIndex: Int,
        enabled: Boolean,
        presetIndex: Int,
        minKey: Int,
        maxKey: Int,
        octaveOffset: Int,
        volume01: Float
    ) -> Unit)? = null,
    private val onSetLayerToneFxNative: ((
        layerIndex: Int,
        pan: Float,
        brightness01: Float,
        bass01: Float,
        mid01: Float,
        treble01: Float,
        reverb01: Float
    ) -> Unit)? = null,
    private val onNoteOnNative: ((key: Int, velocity: Float) -> Unit)? = null,
    private val onNoteOffNative: ((key: Int) -> Unit)? = null,
    private val onSetMasterGainNative: ((gain: Float) -> Unit)? = null,
    private val onSetSustainNative: ((down: Boolean) -> Unit)? = null,
    private val onSetPitchBendNative: ((pitchWheel14Bit: Int) -> Unit)? = null,
    private val onAllNotesOffNative: (() -> Unit)? = null
) {
    @Volatile
    var isAudioRunning: Boolean = false
        private set

    @Volatile
    var currentMasterGain: Float = 0.85f
        private set

    private fun isValidLayer(layerIndex: Int): Boolean = layerIndex in 0..11

    fun startAudio(): Boolean {
        val ok = onStartAudioNative?.invoke() ?: true
        if (ok) {
            isAudioRunning = true
        }
        return ok
    }

    fun stopAudio() {
        onStopAudioNative?.invoke()
        isAudioRunning = false
    }

    fun setAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean {
        val safeBursts = bufferBursts.coerceIn(1, 6)
        return onSetAudioOutputConfigNative?.invoke(deviceId, safeBursts) ?: true
    }

    fun getEstimatedLatencyMs(): Float {
        return onGetEstimatedLatencyMsNative?.invoke() ?: 0f
    }

    fun loadLayerSoundFont(layerIndex: Int, path: String): Boolean {
        if (!isValidLayer(layerIndex) || path.isBlank()) return false
        return onLoadLayerSoundFontNative?.invoke(layerIndex, path) ?: false
    }

    fun setLayerConfig(layer: LayerUiState) {
        if (!isValidLayer(layer.index)) return
        val safeMin = layer.minKey.coerceIn(0, 127)
        val safeMax = layer.maxKey.coerceIn(safeMin, 127)
        onSetLayerConfigNative?.invoke(
            layer.index,
            layer.enabled,
            layer.presetIndex.coerceAtLeast(-1),
            safeMin,
            safeMax,
            layer.octaveOffset.coerceIn(-3, 3),
            layer.volume01.coerceIn(0f, 1f)
        )
    }

    fun setLayerToneFx(
        layerIndex: Int,
        pan: Float,
        brightness01: Float,
        bass01: Float,
        mid01: Float,
        treble01: Float,
        reverb01: Float
    ) {
        if (!isValidLayer(layerIndex)) return
        onSetLayerToneFxNative?.invoke(
            layerIndex,
            pan.coerceIn(-1f, 1f),
            brightness01.coerceIn(0f, 1f),
            bass01.coerceIn(0f, 1f),
            mid01.coerceIn(0f, 1f),
            treble01.coerceIn(0f, 1f),
            reverb01.coerceIn(0f, 1f)
        )
    }

    fun noteOn(layerIndex: Int, key: Int, velocity: Float) {
        if (!isValidLayer(layerIndex)) return
        onNoteOnNative?.invoke(key.coerceIn(0, 127), velocity.coerceIn(0f, 1f))
    }

    fun noteOff(layerIndex: Int, key: Int) {
        if (!isValidLayer(layerIndex)) return
        onNoteOffNative?.invoke(key.coerceIn(0, 127))
    }

    fun setMasterVolume(gain: Float) {
        val safeGain = gain.coerceIn(0f, 1f)
        currentMasterGain = safeGain
        onSetMasterGainNative?.invoke(safeGain)
    }

    fun setSustain(down: Boolean) {
        onSetSustainNative?.invoke(down)
    }

    fun setPitchBend(pitchWheel14Bit: Int) {
        onSetPitchBendNative?.invoke(pitchWheel14Bit.coerceIn(0, 16383))
    }

    fun allNotesOff() {
        onAllNotesOffNative?.invoke()
    }
}
