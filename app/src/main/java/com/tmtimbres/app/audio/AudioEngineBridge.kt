package com.tmtimbres.app.audio

import android.util.Log

object AudioEngineBridge {

    private const val TAG = "AudioEngineBridge"

    @Volatile
    private var libraryLoaded = false

    init {
        ensureLibraryLoaded()
    }

    fun ensureLibraryLoaded(): Boolean {
        if (libraryLoaded) return true
        return try {
            System.loadLibrary("tmtimbres")
            libraryLoaded = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Falha ao carregar biblioteca nativa tmtimbres", t)
            false
        }
    }

    fun startAudio(): Boolean {
        if (!ensureLibraryLoaded()) return false
        return try {
            nativeStartAudio()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em startAudio", t)
            false
        }
    }

    fun stopAudio() {
        if (!libraryLoaded) return
        try {
            nativeStopAudio()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em stopAudio", t)
        }
    }

    fun setAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean {
        if (!ensureLibraryLoaded()) return false
        return try {
            nativeSetAudioOutputConfig(deviceId, bufferBursts)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setAudioOutputConfig", t)
            false
        }
    }

    fun getEstimatedLatencyMs(): Float {
        if (!libraryLoaded) return 0f
        return try {
            nativeGetEstimatedLatencyMs()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em getEstimatedLatencyMs", t)
            0f
        }
    }

    fun getSampleRate(): Int {
        if (!libraryLoaded) return 48000
        return try {
            nativeGetSampleRate()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em getSampleRate", t)
            48000
        }
    }

    fun loadLayerSoundFont(layerIndex: Int, path: String): Boolean {
        if (!ensureLibraryLoaded() || path.isBlank()) return false
        return try {
            nativeLoadLayerSoundFont(layerIndex, path)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em loadLayerSoundFont", t)
            false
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
        if (!libraryLoaded) return
        try {
            nativeSetLayerConfig(
                layerIndex,
                enabled,
                presetIndex,
                minKey,
                maxKey,
                octaveOffset,
                volume01
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setLayerConfig", t)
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
        if (!libraryLoaded) return
        try {
            nativeSetLayerToneFx(
                layerIndex,
                pan,
                brightness01,
                bass01,
                mid01,
                treble01,
                reverb01
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setLayerToneFx", t)
        }
    }

    fun noteOn(note: Int, velocity: Float) {
        if (!libraryLoaded) return
        try {
            nativeNoteOn(note, velocity)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em noteOn", t)
        }
    }

    fun noteOff(note: Int) {
        if (!libraryLoaded) return
        try {
            nativeNoteOff(note)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em noteOff", t)
        }
    }

    fun setPitchBend(bend: Float) {
        if (!libraryLoaded) return
        try {
            nativeSetPitchBend(bend)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setPitchBend", t)
        }
    }

    fun setSustain(enabled: Boolean) {
        if (!libraryLoaded) return
        try {
            nativeSetSustain(enabled)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setSustain", t)
        }
    }

    fun setMuted(muted: Boolean) {
        if (!libraryLoaded) return
        try {
            nativeSetMuted(muted)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setMuted", t)
        }
    }

    fun setMasterGain(gain: Float) {
        if (!libraryLoaded) return
        try {
            nativeSetMasterGain(gain)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em setMasterGain", t)
        }
    }

    fun setMasterVolume(volume: Float) {
        setMasterGain(volume)
    }

    fun allNotesOff() {
        if (!libraryLoaded) return
        try {
            nativeAllNotesOff()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em allNotesOff", t)
        }
    }

    fun getLayerPresetCount(layerIndex: Int): Int {
        if (!libraryLoaded) return 0
        return try {
            nativeGetLayerPresetCount(layerIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em getLayerPresetCount", t)
            0
        }
    }

    fun getLayerPresetName(layerIndex: Int, presetIndex: Int): String {
        if (!libraryLoaded) return ""
        return try {
            nativeGetLayerPresetName(layerIndex, presetIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro em getLayerPresetName", t)
            ""
        }
    }

    private external fun nativeStartAudio(): Boolean
    private external fun nativeStopAudio()
    private external fun nativeSetAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean
    private external fun nativeGetEstimatedLatencyMs(): Float
    private external fun nativeGetSampleRate(): Int

    private external fun nativeLoadLayerSoundFont(layerIndex: Int, path: String): Boolean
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

    private external fun nativeNoteOn(note: Int, velocity: Float)
    private external fun nativeNoteOff(note: Int)
    private external fun nativeSetPitchBend(bend: Float)
    private external fun nativeSetSustain(enabled: Boolean)
    private external fun nativeSetMuted(muted: Boolean)
    private external fun nativeSetMasterGain(gain: Float)
    private external fun nativeAllNotesOff()

    private external fun nativeGetLayerPresetCount(layerIndex: Int): Int
    private external fun nativeGetLayerPresetName(layerIndex: Int, presetIndex: Int): String
}
