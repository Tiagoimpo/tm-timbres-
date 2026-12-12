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
    fun startAudio(): Boolean {
        return onStartAudioNative?.invoke() ?: true
    }

    fun stopAudio() {
        onStopAudioNative?.invoke()
    }

    fun setAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean {
        return onSetAudioOutputConfigNative?.invoke(deviceId, bufferBursts) ?: true
    }

    fun getEstimatedLatencyMs(): Float {
        return onGetEstimatedLatencyMsNative?.invoke() ?: 0f
    }

    fun loadLayerSoundFont(layerIndex: Int, path: String): Boolean {
        if (layerIndex < 0 || path.isBlank()) return false
        return onLoadLayerSoundFontNative?.invoke(layerIndex, path) ?: false
    }

    fun setLayerConfig(layer: LayerUiState) {
        onSetLayerConfigNative?.invoke(
            layer.index,
            layer.enabled,
            layer.presetIndex,
            layer.minKey,
            layer.maxKey,
            layer.octaveOffset,
            layer.volume01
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
        if (layerIndex < 0) return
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
        onNoteOnNative?.invoke(key.coerceIn(0, 127), velocity.coerceIn(0f, 1f))
    }

    fun noteOff(layerIndex: Int, key: Int) {
        onNoteOffNative?.invoke(key.coerceIn(0, 127))
    }

    fun setMasterVolume(gain: Float) {
        onSetMasterGainNative?.invoke(gain.coerceIn(0f, 1f))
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
