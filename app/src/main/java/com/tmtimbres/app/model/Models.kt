package com.tmtimbres.app.model

import android.media.midi.MidiDeviceInfo
import androidx.compose.ui.graphics.Color

data class LayerUiState(
    val index: Int,
    val enabled: Boolean = false,
    val sfPath: String = "",
    val sfLabel: String = "",
    val presetIndex: Int = -1,
    val presetName: String = "",
    val minKey: Int = 0,
    val maxKey: Int = 127,
    val octaveOffset: Int = 0,
    val volume01: Float = 1.0f,
    val pan: Float = 0f,
    val brightness01: Float = 0.55f,
    val bass01: Float = 0.5f,
    val mid01: Float = 0.5f,
    val treble01: Float = 0.5f,
    val reverb01: Float = 0.25f
)

data class SavedSfItem(val category: String, val name: String, val path: String)

data class RecordedEvent(val timeMs: Long, val isNoteOn: Boolean, val key: Int, val velocity: Float)

data class DawTrackState(
    val id: Int,
    val name: String,
    val sourceType: String = "MIDI / TECLADO",
    val armed: Boolean = false,
    val muted: Boolean = false,
    val events: List<RecordedEvent> = emptyList(),
    val pcmBytes: ByteArray = ByteArray(0)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as DawTrackState
        return id == other.id &&
            name == other.name &&
            sourceType == other.sourceType &&
            armed == other.armed &&
            muted == other.muted &&
            events == other.events &&
            pcmBytes.contentEquals(other.pcmBytes)
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + name.hashCode()
        result = 31 * result + sourceType.hashCode()
        result = 31 * result + armed.hashCode()
        result = 31 * result + muted.hashCode()
        result = 31 * result + events.hashCode()
        result = 31 * result + pcmBytes.contentHashCode()
        return result
    }
}

data class SavedDawTake(val name: String, val wavPath: String, val events: List<RecordedEvent>)

data class LayerSfLoadResult(
    val ok: Boolean,
    val path: String,
    val label: String,
    val presets: List<String>
)

data class MidiDeviceEntry(val id: Int, val name: String, val info: MidiDeviceInfo)

data class AudioDeviceEntry(
    val id: Int,
    val label: String,
    val typeName: String,
    val isUsbPlate: Boolean = false
)

data class AiChatMessage(val role: String, val text: String)

data class StemTrackUi(
    val id: Int,
    val label: String,
    val fileName: String = "",
    val uriString: String = "",
    val volume01: Float = 0.85f,
    val muted: Boolean = false,
    val solo: Boolean = false
)

data class BackupBundle(
    val profiles: Map<String, MutableMap<String, String>>,
    val scenes: Map<String, List<LayerUiState>>,
    val activeProfile: String,
    val activeScene: String
)

data class PadPresetItem(val title: String, val notes: List<Int>, val accent: Color)

enum class GospelRhythm(val title: String, val defaultBpm: Int) {
    ADORA_4_4("Adoração 4/4", 72),
    PENTEC_6_8("Pentecostal 6/8", 112),
    MARCHA_FORTE("Marcha / Corinho", 128),
    BALLAD_GOSPEL("Balada Gospel", 80);

    val label: String get() = title
}
