@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tmtimbres.app.model.AiChatMessage
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.GospelRhythm
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.model.SavedDawTake
import com.tmtimbres.app.model.StemTrackUi

@Stable
data class InternalSoundFontEntry(
    val id: String,
    val displayName: String,
    val internalPath: String,
    val sourceUri: String = "",
    val sizeBytes: Long = 0L,
    val presetCount: Int = 0,
    val importedAtMillis: Long = 0L
)

@Stable
class TmTimbresState(
    initialChordsText: String,
    initialMasterVolume: Float,
    initialOctave: Int,
    initialLayers: List<LayerUiState>,
    initialActiveProfileName: String,
    initialSelectedAudioId: Int,
    initialOrientationMode: String
) {
    var tab by mutableIntStateOf(0)
    var studyTab by mutableIntStateOf(0)
    var webZoom by mutableIntStateOf(85)
    var desktopMode by mutableStateOf(false)
    var performanceLock by mutableStateOf(false)

    var configSection by mutableStateOf("audio")
    var orient by mutableStateOf(initialOrientationMode.ifBlank { "auto" })
    var octave by mutableIntStateOf(initialOctave.coerceIn(-4, 4))
    var sustain by mutableStateOf(false)
    var masterVol by mutableFloatStateOf(initialMasterVolume.coerceIn(0f, 1f))
    var muted by mutableStateOf(false)
    var audioId by mutableIntStateOf(initialSelectedAudioId)
    var bufferBursts by mutableIntStateOf(3)
    var autoMidi by mutableStateOf(true)
    var concurrent by mutableStateOf(false)
    var latencyMs by mutableFloatStateOf(0f)
    var pendingMidi by mutableStateOf<MidiDeviceEntry?>(null)
    var disconnectMsg by mutableStateOf<String?>(null)
    var disconnectSeq by mutableIntStateOf(0)
    var lastMidiSignal by mutableStateOf("AGUARDANDO")
    var midiSignalSeq by mutableIntStateOf(0)
    var lastNoteKey by mutableIntStateOf(-1)
    var lastNoteVelocity by mutableFloatStateOf(0f)
    var rhythm by mutableStateOf(GospelRhythm.ADORA_4_4)
    var rhythmOn by mutableStateOf(false)
    var bpm by mutableIntStateOf(GospelRhythm.ADORA_4_4.defaultBpm)
    var rhythmVol by mutableFloatStateOf(0.55f)
    var step by mutableIntStateOf(0)

    val layers = mutableStateListOf<LayerUiState>().apply {
        val normalized = List(12) { idx ->
            val found = initialLayers.getOrNull(idx)
            (found ?: LayerUiState(index = idx)).copy(index = idx)
        }
        addAll(normalized)
    }
    var visibleFaders by mutableIntStateOf(4)

    val padSlotIndex = 11
    var padVolume01 by mutableFloatStateOf(0.75f)
    var activePadKey by mutableStateOf<String?>(null)
    val activePadNotes = mutableStateListOf<Int>()
    val customEffectUris = mutableStateMapOf<String, String>()

    // Biblioteca interna persistida de SoundFonts (.sf2) copiados para o armazenamento do app
    val internalSoundFonts = mutableStateListOf<InternalSoundFontEntry>()
    var internalLibraryDirPath by mutableStateOf("")
    var isImportingSoundFonts by mutableStateOf(false)
    var soundFontImportStatus by mutableStateOf("BIBLIOTECA INTERNA PRONTA")
    var lastSoundFontError by mutableStateOf<String?>(null)

    val presetsCache = mutableStateMapOf<Int, List<String>>()
    var previewLayerBackup by mutableStateOf<LayerUiState?>(null)
    var selectedSfGroup by mutableStateOf<String?>(null)
    var insideSfPresets by mutableStateOf(false)

    var activeProf by mutableStateOf(initialActiveProfileName.ifBlank { "Padrão" })
    val profiles = mutableStateMapOf<String, MutableMap<String, String>>()
    val midiMap = mutableStateMapOf<String, String>()
    val scenes = mutableStateMapOf<String, List<LayerUiState>>()

    val pressed = mutableStateListOf<Int>()
    val pendingRelease = mutableStateListOf<Int>()

    val tracks = mutableStateListOf(
        DawTrackState(1, "Canal 1 · Piano/MIDI", "MIDI / TECLADO", armed = true),
        DawTrackState(2, "Canal 2 · Voz/Mic", "VOZ / MIC", armed = false),
        DawTrackState(3, "Canal 3 · Base/Synth", "MIDI / TECLADO", armed = false),
        DawTrackState(4, "Canal 4 · Solo/Extra", "MIDI / TECLADO", armed = false)
    )
    val savedTakes = mutableStateListOf<SavedDawTake>()
    var projectTitle by mutableStateOf("Musica_Louvor_01")
    var recording by mutableStateOf(false)
    var playingDaw by mutableStateOf(false)
    var recStart by mutableLongStateOf(0L)

    var chords by mutableStateOf(initialChordsText)
    var webUrl by mutableStateOf("https://www.cifraclub.com.br/")
    var searchUrl by mutableStateOf("https://www.google.com/")
    var ytUrl by mutableStateOf("https://m.youtube.com/")
    var ytQuery by mutableStateOf("")
    var webQuery by mutableStateOf("")
    var apiKey by mutableStateOf("")
    var aiInput by mutableStateOf("")
    var aiLoading by mutableStateOf(false)
    val aiMsgs = mutableStateListOf(AiChatMessage("assistant", "Peça cifras, rearmonização ou plano de treino."))

    val stems = mutableStateListOf(
        StemTrackUi(0, "VOZ"),
        StemTrackUi(1, "BATERIA"),
        StemTrackUi(2, "BAIXO"),
        StemTrackUi(3, "BASE")
    )
    var playingStems by mutableStateOf(false)
    var pickStemIdx by mutableIntStateOf(0)

    var dialog by mutableStateOf<String?>(null)
    var slotIdx by mutableIntStateOf(0)
    var learnId by mutableStateOf<String?>(null)
    var learnLabel by mutableStateOf("")
    var ccInput by mutableStateOf("7")
    var newName by mutableStateOf("")
    var backupText by mutableStateOf("")

    fun effectiveMasterGain(): Float = if (muted) 0f else masterVol.coerceIn(0f, 1f)

    fun updateLayerSafe(index: Int, transform: (LayerUiState) -> LayerUiState) {
        if (index !in layers.indices) return
        layers[index] = transform(layers[index]).copy(index = index)
    }

    fun recordMidiSignal(signal: String) {
        lastMidiSignal = signal
        midiSignalSeq++
    }

    fun reportDisconnect(message: String?) {
        disconnectMsg = message
        disconnectSeq++
    }

    fun clearTransientDialogs() {
        dialog = null
        learnId = null
        learnLabel = ""
        newName = ""
    }

    fun clearLiveNotesState() {
        sustain = false
        pressed.clear()
        pendingRelease.clear()
        activePadKey = null
        activePadNotes.clear()
    }
}
