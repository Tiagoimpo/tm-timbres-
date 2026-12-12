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
        val ok = onStartAudioNative?.invoke() ?: runCatching { nativeStartAudio() }.getOrDefault(true)
        if (ok) {
            isAudioRunning = true
        }
        return ok
    }

    fun stopAudio() {
        if (onStopAudioNative != null) {
            onStopAudioNative.invoke()
        } else {
            runCatching { nativeStopAudio() }
        }
        isAudioRunning = false
    }

    fun setAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean {
        val safeBursts = bufferBursts.coerceIn(1, 6)
        return onSetAudioOutputConfigNative?.invoke(deviceId, safeBursts)
            ?: runCatching { nativeSetAudioOutputConfig(deviceId, safeBursts) }.getOrDefault(true)
    }

    fun getEstimatedLatencyMs(): Float {
        return onGetEstimatedLatencyMsNative?.invoke()
            ?: runCatching { nativeGetEstimatedLatencyMs() }.getOrDefault(0f)
    }

    fun loadLayerSoundFont(layerIndex: Int, path: String): Boolean {
        if (!isValidLayer(layerIndex) || path.isBlank()) return false
        return onLoadLayerSoundFontNative?.invoke(layerIndex, path)
            ?: runCatching { nativeLoadLayerSoundFont(layerIndex, path) }.getOrDefault(false)
    }

    fun setLayerConfig(layer: LayerUiState) {
        if (!isValidLayer(layer.index)) return
        val safeMin = layer.minKey.coerceIn(0, 127)
        val safeMax = layer.maxKey.coerceIn(safeMin, 127)
        val safeOctave = layer.octaveOffset.coerceIn(-4, 4)
        val safeVol = layer.volume01.coerceIn(0f, 1f)
        if (onSetLayerConfigNative != null) {
            onSetLayerConfigNative.invoke(
                layer.index,
                layer.enabled,
                layer.presetIndex.coerceAtLeast(-1),
                safeMin,
                safeMax,
                safeOctave,
                safeVol
            )
        } else {
            runCatching {
                nativeSetLayerConfig(
                    layer.index,
                    layer.enabled,
                    layer.presetIndex.coerceAtLeast(-1),
                    safeMin,
                    safeMax,
                    safeOctave,
                    safeVol
                )
            }
        }
    }

    fun setLayerConfig(
        layerIndex: Int,
        enabled: Boolean,
        presetIndex: Int,
        minKey: Int,
        maxKey: Int,
        octaveOffset: Int,
        volume01: Float
    ) {
        if (!isValidLayer(layerIndex)) return
        val safeMin = minKey.coerceIn(0, 127)
        val safeMax = maxKey.coerceIn(safeMin, 127)
        val safeOctave = octaveOffset.coerceIn(-4, 4)
        val safeVol = volume01.coerceIn(0f, 1f)
        if (onSetLayerConfigNative != null) {
            onSetLayerConfigNative.invoke(
                layerIndex,
                enabled,
                presetIndex.coerceAtLeast(-1),
                safeMin,
                safeMax,
                safeOctave,
                safeVol
            )
        } else {
            runCatching {
                nativeSetLayerConfig(
                    layerIndex,
                    enabled,
                    presetIndex.coerceAtLeast(-1),
                    safeMin,
                    safeMax,
                    safeOctave,
                    safeVol
                )
            }
        }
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
        val safePan = pan.coerceIn(-1f, 1f)
        val safeBright = brightness01.coerceIn(0f, 1f)
        val safeBass = bass01.coerceIn(0f, 1f)
        val safeMid = mid01.coerceIn(0f, 1f)
        val safeTreble = treble01.coerceIn(0f, 1f)
        val safeReverb = reverb01.coerceIn(0f, 1f)
        if (onSetLayerToneFxNative != null) {
            onSetLayerToneFxNative.invoke(
                layerIndex,
                safePan,
                safeBright,
                safeBass,
                safeMid,
                safeTreble,
                safeReverb
            )
        } else {
            runCatching {
                nativeSetLayerToneFx(
                    layerIndex,
                    safePan,
                    safeBright,
                    safeBass,
                    safeMid,
                    safeTreble,
                    safeReverb
                )
            }
        }
    }

    fun noteOn(layerIndex: Int, key: Int, velocity: Float) {
        if (!isValidLayer(layerIndex)) return
        val safeKey = key.coerceIn(0, 127)
        val safeVel = velocity.coerceIn(0f, 1f)
        if (onNoteOnNative != null) {
            onNoteOnNative.invoke(safeKey, safeVel)
        } else {
            runCatching { nativeNoteOn(safeKey, safeVel) }
        }
    }

    fun noteOn(key: Int, velocity: Float) {
        val safeKey = key.coerceIn(0, 127)
        val safeVel = velocity.coerceIn(0f, 1f)
        if (onNoteOnNative != null) {
            onNoteOnNative.invoke(safeKey, safeVel)
        } else {
            runCatching { nativeNoteOn(safeKey, safeVel) }
        }
    }

    fun noteOff(layerIndex: Int, key: Int) {
        if (!isValidLayer(layerIndex)) return
        val safeKey = key.coerceIn(0, 127)
        if (onNoteOffNative != null) {
            onNoteOffNative.invoke(safeKey)
        } else {
            runCatching { nativeNoteOff(safeKey) }
        }
    }

    fun noteOff(key: Int) {
        val safeKey = key.coerceIn(0, 127)
        if (onNoteOffNative != null) {
            onNoteOffNative.invoke(safeKey)
        } else {
            runCatching { nativeNoteOff(safeKey) }
        }
    }

    fun setMasterVolume(gain: Float) {
        val safeGain = gain.coerceIn(0f, 1f)
        currentMasterGain = safeGain
        if (onSetMasterGainNative != null) {
            onSetMasterGainNative.invoke(safeGain)
        } else {
            runCatching { nativeSetMasterGain(safeGain) }
        }
    }

    fun setSustain(down: Boolean) {
        if (onSetSustainNative != null) {
            onSetSustainNative.invoke(down)
        } else {
            runCatching { nativeSetSustain(down) }
        }
    }

    fun setPitchBend(pitchWheel14Bit: Int) {
        val safeBend = pitchWheel14Bit.coerceIn(0, 16383)
        if (onSetPitchBendNative != null) {
            onSetPitchBendNative.invoke(safeBend)
        } else {
            runCatching { nativeSetPitchBend(safeBend) }
        }
    }

    fun allNotesOff() {
        if (onAllNotesOffNative != null) {
            onAllNotesOffNative.invoke()
        } else {
            runCatching { nativeAllNotesOff() }
        }
    }

    private external fun nativeStartAudio(): Boolean
    private external fun nativeStopAudio()
    private external fun nativeSetAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean
    private external fun nativeGetEstimatedLatencyMs(): Float
    private external fun nativeLoadLayerSoundFont(layerIndex: Int, sfPath: String): Boolean
    private external fun nativeSetLayerConfig(
        layerIndex: Int,
        enabled: Boolean,
        presetIndex: Int,
        minKey: Int,
        maxKey: Int,
        octaveOffset: Int,
        volume01: Float
    )
    private external fun nativeSetLayerToneFx(
        layerIndex: Int,
        pan: Float,
        brightness01: Float,
        bass01: Float,
        mid01: Float,
        treble01: Float,
        reverb01: Float
    )
    private external fun nativeNoteOn(key: Int, velocity: Float)
    private external fun nativeNoteOff(key: Int)
    private external fun nativeSetMasterGain(gain: Float)
    private external fun nativeSetSustain(down: Boolean)
    private external fun nativeSetPitchBend(pitchWheel14Bit: Int)
    private external fun nativeAllNotesOff()

    companion object {
        init {
            runCatching { System.loadLibrary("tmtimbres") }
        }
    }
}
