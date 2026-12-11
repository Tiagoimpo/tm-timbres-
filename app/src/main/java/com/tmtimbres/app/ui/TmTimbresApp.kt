package com.tmtimbres.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tmtimbres.app.audio.TmPlaybackController
import com.tmtimbres.app.model.AiChatMessage
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.model.RecordedEvent
import com.tmtimbres.app.model.SavedDawTake
import com.tmtimbres.app.model.SavedSfItem
import com.tmtimbres.app.network.AppUpdateInfo
import com.tmtimbres.app.network.askGemini
import com.tmtimbres.app.network.checkRemoteUpdate
import com.tmtimbres.app.network.currentVersionCode
import com.tmtimbres.app.ui.tabs.ConfigTab
import com.tmtimbres.app.ui.tabs.DawTab
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.PadsTab
import com.tmtimbres.app.ui.tabs.PianoTab
import com.tmtimbres.app.ui.tabs.StudyAiTab
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import com.tmtimbres.app.ui.tabs.TimbreSelectorModal
import kotlinx.coroutines.launch

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TmTimbresApp(
    initialChordsText: String,
    initialMasterVolume: Float,
    initialOctave: Int,
    initialLayers: List<LayerUiState>,
    initialMidiMap: Map<String, String>,
    initialMidiProfiles: Map<String, Map<String, String>>,
    initialActiveProfileName: String,
    initialScenes: Map<String, List<LayerUiState>>,
    initialActiveSceneName: String,
    initialSelectedAudioId: Int,
    initialBufferBursts: Int,
    initialAutoConnectMidi: Boolean,
    initialConcurrentAudio: Boolean,
    initialGeminiApiKey: String,
    initialOrientationMode: String,
    onPasteClipboard: () -> String,
    onCopyClipboard: (String, String) -> Unit,
    onSelectOrientationMode: (String) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    midiDevices: List<MidiDeviceEntry>,
    activeMidiIds: List<Int>,
    audioDevices: List<AudioDeviceEntry>,
    onToggleMidiDevice: (MidiDeviceEntry, Boolean) -> Unit,
    onRegisterMidiDetected: (((MidiDeviceEntry) -> Unit)?) -> Unit,
    onRegisterMidiDisconnected: (((String) -> Unit)?) -> Unit,
    onRegisterAutoAudioSelected: (((Int, String) -> Unit)?) -> Unit,
    onRefreshAudioDevices: () -> Unit,
    onGetLatencyMs: () -> Float,
    onSelectAudioDevice: (Int, Int, Boolean, Boolean) -> Unit,
    onListSavedSfs: () -> List<SavedSfItem>,
    onLoadLayerSfPath: (Int, String, String, (LayerSfLoadResult) -> Unit) -> Unit,
    onRegisterMidiHandler: (((String, Int) -> Unit)?) -> Unit,
    onRefreshMidi: () -> Unit,
    onPickSoundFontForLayer: (Int, Uri, (LayerSfLoadResult) -> Unit) -> Unit,
    onImportSoundFontsBatch: (Int, List<Uri>, (LayerSfLoadResult) -> Unit) -> Unit = { _, _, _ -> },
    onStartInfinitePad: (String, Float) -> Unit = { _, _ -> },
    onSetInfinitePadNote: (String) -> Unit = {},
    onSetInfinitePadVolume: (Float) -> Unit = {},
    onStopInfinitePad: () -> Unit = {},
    onLayerChanged: (LayerUiState) -> Unit,
    onApplyFullLayers: (List<LayerUiState>) -> Unit,
    onSaveAllConfig: (List<LayerUiState>, Float, Int, Map<String, String>, Map<String, Map<String, String>>, String, Map<String, List<LayerUiState>>, String) -> Unit,
    onExportBackupJson: (Map<String, Map<String, String>>, String, Map<String, List<LayerUiState>>, String) -> String,
    onImportBackupJson: (String) -> BackupBundle?,
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
    onPitchBend: (Int) -> Unit,
    onSustain: (Boolean) -> Unit,
    onMasterGain: (Float) -> Unit,
    onAllNotesOff: () -> Unit,
    onSaveChords: (String) -> Unit,
    onStartMicCapture: () -> Unit = {},
    onStopMicCapture: () -> ByteArray = { ByteArray(0) },
    onExportWav: (String, List<DawTrackState>, (String?) -> Unit) -> Unit = { _, _, cb -> cb(null) }
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localVersionCode = remember(ctx) { runCatching { currentVersionCode(ctx) }.getOrDefault(0) }
    var remoteUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            val info = checkRemoteUpdate()
            if (info != null && info.versionCode > localVersionCode) {
                remoteUpdate = info
            }
        }
    }

    val safeInitialLayers = remember(initialLayers) {
        List(12) { idx -> initialLayers.getOrNull(idx) ?: LayerUiState(index = idx) }
    }

    val state = remember {
        TmTimbresState(
            initialChordsText = initialChordsText,
            initialMasterVolume = initialMasterVolume,
            initialOctave = initialOctave,
            initialLayers = safeInitialLayers,
            initialActiveProfileName = initialActiveProfileName,
            initialSelectedAudioId = initialSelectedAudioId,
            initialOrientationMode = initialOrientationMode
        ).apply {
            while (layers.size < 12) {
                layers.add(LayerUiState(index = layers.size))
            }
            bufferBursts = initialBufferBursts.coerceIn(1, 6)
            autoMidi = initialAutoConnectMidi
            concurrent = initialConcurrentAudio
            latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
            apiKey = initialGeminiApiKey
            initialMidiProfiles.forEach { (k, v) -> profiles[k] = v.toMutableMap() }
            midiMap.putAll(profiles[initialActiveProfileName] ?: initialMidiMap)
            scenes.putAll(initialScenes)
            if (scenes.isEmpty()) scenes["Cena Padrão"] = layers.toList()
        }
    }

    var activeScene by rememberSaveable { mutableStateOf(initialActiveSceneName) }
    var pendingEffectTarget by remember { mutableStateOf<Triple<String, Boolean, String>?>(null) }
    val players = remember { mutableMapOf<Int, MediaPlayer>() }
    var pickStemIdx by remember { mutableIntStateOf(0) }
    var sfItems by remember { mutableStateOf(runCatching { onListSavedSfs() }.getOrDefault(emptyList())) }
    val sfPresetsByPath = remember { mutableStateMapOf<String, List<String>>() }
    var isImportingSf by remember { mutableStateOf(false) }
    var startSelectorInsideGroup by remember { mutableStateOf(false) }

    fun refreshSavedSfLibrary(targetSlotForScan: Int) {
        val items = runCatching { onListSavedSfs() }.getOrDefault(emptyList())
        sfItems = items
        items.forEach { item ->
            val lbl = "${item.category}/${item.name}"
            if (item.path.isNotBlank() && !sfPresetsByPath.containsKey(item.path)) {
                onLoadLayerSfPath(targetSlotForScan, item.path, lbl) { r ->
                    if (r.ok && r.presets.isNotEmpty()) {
                        sfPresetsByPath[item.path] = r.presets
                    }
                }
            }
        }
    }

    val playback = remember(ctx) {
        TmPlaybackController(
            context = ctx,
            onNoteOn = onNoteOn,
            onNoteOff = onNoteOff,
            onAllNotesOff = onAllNotesOff
        )
    }

    fun openUpdateUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }.onFailure {
            Toast.makeText(ctx, "Não foi possível abrir o link de atualização.", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveAll() {
        state.profiles[state.activeProf] = state.midiMap.toMutableMap()
        onSaveAllConfig(
            state.layers.toList(),
            state.masterVol,
            state.octave,
            state.midiMap.toMap(),
            state.profiles.mapValues { it.value.toMap() },
            state.activeProf,
            state.scenes.toMap(),
            activeScene
        )
    }

    fun openSettings(section: String = "audio") {
        if (section == "audio") {
            runCatching { onRefreshAudioDevices() }
            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
        } else if (section == "midi") {
            runCatching { onRefreshMidi() }
        }
        state.configSection = section
        state.tab = 7
    }

    fun switchProfile(name: String, copy: Boolean = false) {
        val clean = name.trim().ifBlank { "Controlador Padrão" }
        state.profiles[state.activeProf] = state.midiMap.toMutableMap()
        if (!state.profiles.containsKey(clean)) {
            state.profiles[clean] = if (copy) state.midiMap.toMutableMap() else mutableMapOf()
        }
        state.activeProf = clean
        state.midiMap.clear()
        state.midiMap.putAll(state.profiles[clean].orEmpty())
    }

    fun applyScene(name: String) {
        val l = state.scenes[name] ?: return
        activeScene = name
        state.layers.clear()
        state.layers.addAll(List(12) { idx -> l.getOrNull(idx) ?: LayerUiState(index = idx) })
        state.pressed.clear()
        state.pendingRelease.clear()
        playback.panicNotes()
        onApplyFullLayers(state.layers.toList())
        saveAll()
    }

    fun setSust(down: Boolean) {
        state.sustain = down
        onSustain(down)
        playback.setSustainPedal(down)
        if (!down) {
            val toRelease = state.pendingRelease.filter { !state.pressed.contains(it) }
            state.pendingRelease.removeAll(toRelease.toSet())
            toRelease.forEach { note ->
                playback.noteOff(note)
                onNoteOff(note)
            }
        }
    }

    fun noteDown(k: Int, v: Float) {
        val vel = v.coerceIn(0.25f, 1f)
        val note = k.coerceIn(0, 127)
        state.pendingRelease.remove(note)
        if (!state.pressed.contains(note)) state.pressed.add(note)
        playback.noteOn(note, vel)
        if (state.recording) {
            val t = (System.currentTimeMillis() - state.recStart).coerceAtLeast(0L)
            state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                state.tracks[i] = state.tracks[i].copy(events = state.tracks[i].events + RecordedEvent(t, true, note, vel))
            }
        }
    }

    fun noteUp(k: Int) {
        val note = k.coerceIn(0, 127)
        state.pressed.remove(note)
        if (state.sustain) {
            if (!state.pendingRelease.contains(note)) state.pendingRelease.add(note)
            playback.noteOff(note)
        } else {
            state.pendingRelease.remove(note)
            playback.noteOff(note)
            onNoteOff(note)
        }
        if (state.recording) {
            val t = (System.currentTimeMillis() - state.recStart).coerceAtLeast(0L)
            state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                state.tracks[i] = state.tracks[i].copy(events = state.tracks[i].events + RecordedEvent(t, false, note, 0f))
            }
        }
    }

    val effectAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingEffectTarget
        pendingEffectTarget = null
        if (uri != null && target != null) {
            val (effectId, _, _) = target
            state.customEffectUris[effectId] = uri.toString()
            Toast.makeText(ctx, "Áudio selecionado para o efeito!", Toast.LENGTH_SHORT).show()
        }
    }

    val stemPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            } ?: "faixa"
            players[pickStemIdx]?.release()
            runCatching {
                players[pickStemIdx] = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(ctx, uri)
                    isLooping = true
                    prepare()
                }
                state.stems[pickStemIdx] = state.stems[pickStemIdx].copy(fileName = name, uriString = uri.toString(), muted = false)
                playback.syncStems(state.stems, players)
            }
        }
    }

    fun openSfSelectorFor(targetSlot: Int) {
        val safeSlot = targetSlot.coerceIn(0, state.layers.lastIndex)
        refreshSavedSfLibrary(safeSlot)
        state.slotIdx = safeSlot
        state.previewLayerBackup = state.layers[safeSlot]
        state.selectedSfGroup = null
        state.insideSfPresets = false
        startSelectorInsideGroup = false
        isImportingSf = false
        val layer = state.layers[safeSlot]
        if (layer.sfPath.isNotBlank() && state.presetsCache[safeSlot] == null) {
            onLoadLayerSfPath(safeSlot, layer.sfPath, layer.sfLabel) { r ->
                if (r.ok) {
                    state.presetsCache[safeSlot] = r.presets
                    if (r.presets.isNotEmpty()) {
                        sfPresetsByPath[layer.sfPath] = r.presets
                    }
                }
            }
        }
        state.dialog = "pick_sf"
    }

    fun setLayerVolumeRealtime(slotIndex: Int, vol01: Float) {
        if (slotIndex !in state.layers.indices) return
        val clamped = vol01.coerceIn(0f, 1f)
        val current = state.layers[slotIndex]
        val updated = current.copy(volume01 = clamped)
        state.layers[slotIndex] = updated
        onLayerChanged(updated)
    }

    fun execControl(id: String, ccVal: Int = 127) {
        if (id.startsWith("slot_") && id.endsWith("_vol")) {
            val i = id.removePrefix("slot_").removeSuffix("_vol").toIntOrNull()?.minus(1)
            if (i != null && i in state.layers.indices) {
                setLayerVolumeRealtime(i, ccVal.coerceIn(0, 127) / 127f)
            }
            return
        }
        if (id.startsWith("slot_") && id.endsWith("_toggle")) {
            val i = id.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (i != null && i in state.layers.indices && ccVal >= 64) {
                val next = !state.layers[i].enabled
                state.layers[i] = state.layers[i].copy(enabled = next).also(onLayerChanged)
                saveAll()
                if (!next) onAllNotesOff()
            }
            return
        }
        when (id) {
            "octave_down" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                playback.panicNotes()
                state.octave = (state.octave - 1).coerceIn(1, 6)
                saveAll()
            }
            "octave_up" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                playback.panicNotes()
                state.octave = (state.octave + 1).coerceIn(1, 6)
                saveAll()
            }
            "sustain" -> setSust(ccVal >= 64)
            "sustain_toggle" -> if (ccVal >= 64) setSust(!state.sustain)
            "gospel_toggle" -> if (ccVal >= 64) {
                if (playback.rhythmOn) playback.stopRhythm()
                else playback.startRhythm(state.rhythm, state.bpm, state.rhythmVol, state.muted)
            }
            "mute" -> if (ccVal >= 64) {
                state.muted = !state.muted
                onMasterGain(if (state.muted) 0f else state.masterVol)
                if (state.muted) {
                    playback.stopRhythm()
                    onAllNotesOff()
                }
            }
            "panic" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                onStopInfinitePad()
                playback.releaseActivePads()
                playback.stopDaw()
                playback.stopRhythm()
                setSust(false)
                playback.panicNotes()
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterAutoAudioSelected { id, label ->
            state.audioId = id
            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
            Toast.makeText(ctx, "Áudio: $label", Toast.LENGTH_SHORT).show()
        }
        onRegisterMidiDetected {
            state.disconnectMsg = null
            if (!state.autoMidi) state.pendingMidi = it
        }
        onRegisterMidiDisconnected { state.disconnectMsg = "MIDI desconectado: $it" }
        onRegisterMidiHandler { code, cc ->
            when {
                code.startsWith("NOTE:") -> {
                    val n = code.removePrefix("NOTE:").toIntOrNull()
                    if (n != null) {
                        state.lastMidiSignal = "${noteName(n)} ($cc)"
                        state.pendingRelease.remove(n)
                        if (!state.pressed.contains(n)) state.pressed.add(n)
                    }
                    if (state.dialog == "midi_learn" && state.learnId != null) {
                        state.midiMap[state.learnId!!] = code
                        saveAll()
                        state.dialog = null
                        state.learnId = null
                    } else {
                        state.midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                    }
                }
                code.startsWith("NOTE_OFF:") -> {
                    val n = code.removePrefix("NOTE_OFF:").toIntOrNull()
                    if (n != null) {
                        state.pressed.remove(n)
                        if (state.sustain) {
                            if (!state.pendingRelease.contains(n)) state.pendingRelease.add(n)
                        } else {
                            state.pendingRelease.remove(n)
                        }
                    }
                }
                code == "PANIC" -> {
                    state.pressed.clear()
                    state.pendingRelease.clear()
                    onStopInfinitePad()
                    playback.panicNotes()
                }
                else -> {
                    state.lastMidiSignal = "$code ($cc)"
                    val sustainMapped = state.midiMap["sustain"] ?: "CC:64"
                    if (state.dialog == "midi_learn" && state.learnId != null) {
                        state.midiMap[state.learnId!!] = code
                        saveAll()
                        state.dialog = null
                        state.learnId = null
                    } else if (code == "CC:64" || code == sustainMapped) {
                        setSust(cc >= 64)
                    } else {
                        val mappedKey = state.midiMap.entries.firstOrNull { it.value == code }?.key
                        if (mappedKey != null) {
                            execControl(mappedKey, cc)
                        } else if (code.startsWith("CC:")) {
                            val ccNum = code.removePrefix("CC:").toIntOrNull()
                            if (ccNum != null && ccNum in 11..18) {
                                setLayerVolumeRealtime(ccNum - 11, cc.coerceIn(0, 127) / 127f)
                            } else if (ccNum != null && ccNum in 21..28) {
                                setLayerVolumeRealtime(ccNum - 21, cc.coerceIn(0, 127) / 127f)
                            }
                        }
                    }
                }
            }
        }
        onDispose {
            onRegisterAutoAudioSelected(null)
            onRegisterMidiDetected(null)
            onRegisterMidiDisconnected(null)
            onRegisterMidiHandler(null)
            onStopInfinitePad()
            playback.releaseAll(players)
            onAllNotesOff()
        }
    }

    val batchSfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val target = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            isImportingSf = true
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
            onImportSoundFontsBatch(target, uris) { res ->
                refreshSavedSfLibrary(target)
                var hasMultiplePresets = false
                if (res.ok && target in state.layers.indices && res.path.isNotBlank()) {
                    if (res.presets.isNotEmpty()) {
                        state.presetsCache[target] = res.presets
                        sfPresetsByPath[res.path] = res.presets
                    }
                    hasMultiplePresets = res.presets.size > 1
                    val chosenPresetName = res.presets.firstOrNull()
                        ?: res.label.substringAfterLast("/").substringBeforeLast(".")
                    state.layers[target] = state.layers[target].copy(
                        sfPath = res.path,
                        sfLabel = res.label,
                        presetIndex = 0,
                        presetName = chosenPresetName,
                        enabled = true
                    ).also(onLayerChanged)
                    saveAll()
                }
                isImportingSf = false
                if (uris.size == 1 && res.ok && hasMultiplePresets) {
                    state.selectedSfGroup = res.label
                    state.insideSfPresets = true
                    startSelectorInsideGroup = true
                    state.dialog = "pick_sf"
                } else if (uris.size == 1 && res.ok && !hasMultiplePresets) {
                    state.insideSfPresets = false
                    startSelectorInsideGroup = false
                    state.dialog = null
                } else {
                    startSelectorInsideGroup = false
                    state.dialog = "pick_sf"
                }
            }
        } else {
            isImportingSf = false
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
        }
    }

    val sfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val target = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            isImportingSf = true
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
            onPickSoundFontForLayer(target, uri) { res ->
                if (res.ok && target in state.layers.indices) {
                    refreshSavedSfLibrary(target)
                    state.presetsCache[target] = res.presets
                    if (res.path.isNotBlank() && res.presets.isNotEmpty()) {
                        sfPresetsByPath[res.path] = res.presets
                    }
                    val chosenPresetName = res.presets.firstOrNull()
                        ?: res.label.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Timbre 1" }
                    state.layers[target] = state.layers[target].copy(
                        sfPath = res.path,
                        sfLabel = res.label,
                        presetIndex = 0,
                        presetName = chosenPresetName,
                        enabled = true
                    ).also(onLayerChanged)
                    saveAll()
                }
                isImportingSf = false
                if (res.ok && res.presets.size > 1) {
                    state.selectedSfGroup = res.label
                    state.insideSfPresets = true
                    startSelectorInsideGroup = true
                    state.dialog = "pick_sf"
                } else if (res.ok) {
                    state.insideSfPresets = false
                    startSelectorInsideGroup = false
                    state.dialog = null
                } else {
                    startSelectorInsideGroup = false
                    state.dialog = "pick_sf"
                }
            }
        } else {
            isImportingSf = false
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFFB300),
            background = Color(0xFF090C10),
            surface = Color(0xFF131821)
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF090C10))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TmTopBar(
                currentTab = state.tab,
                onSelectTab = { i -> if (i == 7) openSettings(state.configSection) else state.tab = i },
                onSave = {
                    saveAll()
                    Toast.makeText(ctx, "Salvo!", Toast.LENGTH_SHORT).show()
                },
                onPanic = { execControl("panic") }
            )

            val pendingUpdate = remoteUpdate
            if (pendingUpdate != null && pendingUpdate.versionCode > localVersionCode && !updateDismissed) {
                TmUpdateBanner(
                    update = pendingUpdate,
                    onUpdateClick = ::openUpdateUrl,
                    onDismiss = { updateDismissed = true }
                )
            }

            state.disconnectMsg?.let { msg ->
                TmDisconnectBanner(
                    message = msg,
                    onDismiss = { state.disconnectMsg = null }
                )
            }

            when (state.tab) {
                7 -> {
                    ConfigTab(
                        configSection = state.configSection,
                        onOpenSection = ::openSettings,
                        activeProf = state.activeProf,
                        lastMidiSignal = state.lastMidiSignal,
                        autoMidi = state.autoMidi,
                        onToggleAutoMidi = { enabled ->
                            state.autoMidi = enabled
                            onSelectAudioDevice(state.audioId, state.bufferBursts, state.autoMidi, state.concurrent)
                        },
                        profileNames = state.profiles.keys.sorted(),
                        onSwitchProfile = { name ->
                            switchProfile(name, false)
                            saveAll()
                        },
                        newName = state.newName,
                        onNewNameChange = { state.newName = it },
                        onCreateProfile = { name ->
                            switchProfile(name, true)
                            state.newName = ""
                            saveAll()
                        },
                        midiDevices = midiDevices,
                        activeMidiIds = activeMidiIds,
                        onToggleMidiDevice = onToggleMidiDevice,
                        onRefreshMidi = { onRefreshMidi() },
                        onOpenBackup = {
                            state.backupText = onExportBackupJson(
                                state.profiles.mapValues { it.value.toMap() },
                                state.activeProf,
                                state.scenes.toMap(),
                                activeScene
                            )
                            state.dialog = "backup"
                        },
                        activeScene = activeScene,
                        orient = state.orient,
                        onSelectOrientation = { mode ->
                            state.orient = mode
                            onSelectOrientationMode(mode)
                        },
                        onSaveScene = { name ->
                            state.scenes[name] = state.layers.toList()
                            activeScene = name
                            state.newName = ""
                            saveAll()
                        },
                        sceneNames = state.scenes.keys.toList().sorted(),
                        onApplySceneAndReturn = { s ->
                            applyScene(s)
                            state.tab = 0
                        },
                        chords = state.chords,
                        onChordsChange = { state.chords = it },
                        onSaveChords = {
                            onSaveChords(state.chords)
                            Toast.makeText(ctx, "Cifras salvas!", Toast.LENGTH_SHORT).show()
                        },
                        ytQuery = state.ytQuery,
                        onYtQueryChange = { state.ytQuery = it },
                        onSearchWeb = { query ->
                            state.webQuery = query
                            state.searchUrl = "https://www.google.com/search?q=${Uri.encode(query.ifBlank { "cifra teclado" })}"
                            state.studyTab = 2
                            state.tab = 2
                        },
                        onSearchYouTube = { query ->
                            state.ytUrl = "https://m.youtube.com/results?search_query=${Uri.encode(query.ifBlank { "tutorial teclado" })}"
                            state.studyTab = 0
                            state.tab = 2
                        },
                        latencyMs = state.latencyMs,
                        bufferBursts = state.bufferBursts,
                        onSelectBufferBursts = { bursts ->
                            state.bufferBursts = bursts
                            onSelectAudioDevice(state.audioId, bursts, state.autoMidi, state.concurrent)
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        masterVol = state.masterVol,
                        muted = state.muted,
                        onMasterVolChange = { v ->
                            state.masterVol = v
                            state.muted = v <= 0.01f
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        concurrent = state.concurrent,
                        onToggleConcurrent = { conc ->
                            state.concurrent = conc
                            onSelectAudioDevice(state.audioId, state.bufferBursts, state.autoMidi, state.concurrent)
                        },
                        audioDevices = audioDevices,
                        audioId = state.audioId,
                        onSelectAudioId = { id ->
                            state.audioId = id
                            onSelectAudioDevice(id, state.bufferBursts, state.autoMidi, state.concurrent)
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        onRefreshAudio = {
                            onRefreshAudioDevices()
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        remoteUpdate = remoteUpdate,
                        localVersionCode = localVersionCode,
                        onOpenUpdateUrl = ::openUpdateUrl,
                        modifier = Modifier.weight(1f)
                    )
                }

                3 -> {
                    PianoTab(
                        layers = state.layers,
                        visibleFaders = state.visibleFaders,
                        octave = state.octave,
                        sustain = state.sustain,
                        rhythm = state.rhythm,
                        rhythmOn = playback.rhythmOn,
                        bpm = state.bpm,
                        pressedNotes = state.pressed,
                        onSelectRhythm = { r ->
                            state.rhythm = r
                            state.bpm = r.defaultBpm
                            if (playback.rhythmOn) playback.startRhythm(state.rhythm, state.bpm, state.rhythmVol, state.muted)
                        },
                        onToggleRhythm = {
                            if (playback.rhythmOn) playback.stopRhythm()
                            else playback.startRhythm(state.rhythm, state.bpm, state.rhythmVol, state.muted)
                        },
                        onExecControl = { execControl(it) },
                        onToggleLayerEnabled = { idx ->
                            if (idx in state.layers.indices) {
                                val next = !state.layers[idx].enabled
                                state.layers[idx] = state.layers[idx].copy(enabled = next).also(onLayerChanged)
                                saveAll()
                                if (!next) onAllNotesOff()
                            }
                        },
                        onOpenSfSelector = ::openSfSelectorFor,
                        onImportSf = { batchSfPicker.launch(arrayOf("*/*")) },
                        onStartPad = { note, vol -> onStartInfinitePad(note, vol) },
                        onChangePadNote = { note -> onSetInfinitePadNote(note) },
                        onStopPad = { onStopInfinitePad() },
                        onPressNote = ::noteDown,
                        onReleaseNote = ::noteUp,
                        modifier = Modifier.weight(1f)
                    )
                }

                6 -> {
                    val safePadIdx = state.padSlotIndex.coerceIn(0, state.layers.lastIndex)
                    PadsTab(
                        padLayer = state.layers[safePadIdx],
                        padVolume01 = state.padVolume01,
                        sustain = state.sustain,
                        activePadKey = playback.activePadKey,
                        onOpenPadSfSelector = { openSfSelectorFor(safePadIdx) },
                        onToggleHold = { setSust(!state.sustain) },
                        onStopPads = playback::releaseActivePads,
                        onPadVolumeChange = { v ->
                            state.padVolume01 = v
                            state.layers[safePadIdx] = state.layers[safePadIdx].copy(volume01 = v).also(onLayerChanged)
                        },
                        onTriggerChromaticNote = { notes, lbl, vel ->
                            playback.triggerChromaticNotes(notes, lbl, vel)
                        },
                        onReleaseChromaticNote = playback::releaseActivePads,
                        onTriggerDrumEffect = { fx, vol ->
                            playback.triggerDrumEffectPad(fx, vol, state.customEffectUris)
                        },
                        onRequestPickEffectAudio = { effectId, isNew, suggestedTitle ->
                            pendingEffectTarget = Triple(effectId, isNew, suggestedTitle)
                            effectAudioPicker.launch(arrayOf("audio/*"))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                1 -> {
                    DawTab(
                        tracks = state.tracks,
                        savedTakes = state.savedTakes,
                        projectTitle = state.projectTitle,
                        onProjectTitleChange = { state.projectTitle = it },
                        recording = state.recording,
                        playingDaw = playback.playingDaw,
                        onToggleRecord = {
                            if (!state.recording) {
                                playback.stopDaw()
                                state.recStart = System.currentTimeMillis()
                                state.recording = true
                                if (state.tracks.any { it.armed && it.sourceType == "VOZ / MIC" }) {
                                    onStartMicCapture()
                                }
                            } else {
                                state.recording = false
                                val capturedPcm = onStopMicCapture()
                                if (capturedPcm.isNotEmpty()) {
                                    state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType == "VOZ / MIC" }.forEach { i ->
                                        state.tracks[i] = state.tracks[i].copy(pcmBytes = capturedPcm)
                                    }
                                }
                                onAllNotesOff()
                            }
                        },
                        onTogglePlay = {
                            if (playback.playingDaw) playback.stopDaw() else {
                                state.recording = false
                                playback.startDaw(state.tracks)
                            }
                        },
                        onStopAll = {
                            playback.stopDaw()
                            if (state.recording) {
                                state.recording = false
                                val capturedPcm = onStopMicCapture()
                                if (capturedPcm.isNotEmpty()) {
                                    state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType == "VOZ / MIC" }.forEach { i ->
                                        state.tracks[i] = state.tracks[i].copy(pcmBytes = capturedPcm)
                                    }
                                }
                            }
                        },
                        onSaveExportWav = {
                            val titleClean = state.projectTitle.trim().ifBlank { "Musica_${state.savedTakes.size + 1}" }
                            onExportWav(titleClean, state.tracks.toList()) { exportedLocation ->
                                val allEvents = state.tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.flatMap { it.events }
                                state.savedTakes.add(0, SavedDawTake(titleClean, exportedLocation ?: "", allEvents))
                                Toast.makeText(
                                    ctx,
                                    if (exportedLocation != null) "WAV salvo em: $exportedLocation" else "Gravação salva na sessão: $titleClean",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onToggleTrackSource = { idx ->
                            val tr = state.tracks[idx]
                            val nextType = if (tr.sourceType == "MIDI / TECLADO") "VOZ / MIC" else "MIDI / TECLADO"
                            state.tracks[idx] = tr.copy(sourceType = nextType)
                        },
                        onToggleTrackArmed = { idx ->
                            state.tracks[idx] = state.tracks[idx].copy(armed = !state.tracks[idx].armed)
                        },
                        onToggleTrackMuted = { idx ->
                            state.tracks[idx] = state.tracks[idx].copy(muted = !state.tracks[idx].muted)
                        },
                        onPlayTake = { take ->
                            val savedTake = take as? SavedDawTake
                            if (savedTake != null) {
                                playback.playTake(savedTake.events)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                2 -> {
                    StudyAiTab(
                        studyTab = state.studyTab,
                        onSelectStudyTab = { state.studyTab = it },
                        webZoom = state.webZoom,
                        onWebZoomChange = { state.webZoom = it },
                        desktopMode = state.desktopMode,
                        onToggleDesktopMode = { state.desktopMode = !state.desktopMode },
                        ytUrl = state.ytUrl,
                        webUrl = state.webUrl,
                        onWebUrlChange = { state.webUrl = it },
                        searchUrl = state.searchUrl,
                        apiKey = state.apiKey,
                        onApiKeyChange = {
                            state.apiKey = it
                            onSaveGeminiApiKey(it)
                        },
                        onPasteClipboard = onPasteClipboard,
                        aiMsgs = state.aiMsgs,
                        aiLoading = state.aiLoading,
                        aiInput = state.aiInput,
                        onAiInputChange = { state.aiInput = it },
                        onSendAiMessage = { q ->
                            state.aiInput = ""
                            state.aiMsgs.add(AiChatMessage("user", q))
                            state.aiLoading = true
                            scope.launch {
                                state.aiMsgs.add(AiChatMessage("assistant", askGemini(state.apiKey, q, state.chords)))
                                state.aiLoading = false
                            }
                        },
                        playingStems = state.playingStems,
                        onTogglePlayStems = {
                            if (state.playingStems) {
                                state.playingStems = false
                                players.values.forEach {
                                    runCatching {
                                        it.pause()
                                        it.seekTo(0)
                                    }
                                }
                            } else {
                                playback.syncStems(state.stems, players)
                                state.playingStems = players.values.any { runCatching { it.start() }.isSuccess }
                            }
                        },
                        stems = state.stems,
                        onPickStemAudio = { idx ->
                            pickStemIdx = idx
                            stemPicker.launch(arrayOf("audio/*"))
                        },
                        onStemVolumeChange = { idx, v ->
                            state.stems[idx] = state.stems[idx].copy(volume01 = v)
                            playback.syncStems(state.stems, players)
                        },
                        onToggleStemMute = { idx ->
                            state.stems[idx] = state.stems[idx].copy(muted = !state.stems[idx].muted)
                            playback.syncStems(state.stems, players)
                        },
                        onToggleStemSolo = { idx ->
                            state.stems[idx] = state.stems[idx].copy(solo = !state.stems[idx].solo)
                            playback.syncStems(state.stems, players)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    FadersTab(
                        layers = state.layers,
                        visibleFaders = state.visibleFaders,
                        onUpdateVisibleFaders = { state.visibleFaders = it },
                        sceneNames = state.scenes.keys.toList(),
                        activeScene = activeScene,
                        onApplyScene = ::applyScene,
                        masterVol = state.masterVol,
                        muted = state.muted,
                        onMasterVolChange = { v ->
                            state.masterVol = v
                            state.muted = v <= 0.01f
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        onToggleMute = {
                            state.muted = !state.muted
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                            if (state.muted) {
                                playback.stopRhythm()
                                onAllNotesOff()
                            }
                        },
                        midiMap = state.midiMap,
                        pressedNotes = state.pressed,
                        onExecControl = { execControl(it) },
                        onOpenSlotConfig = { idx ->
                            state.slotIdx = idx
                            state.dialog = "slot_config"
                        },
                        onOpenSfSelector = ::openSfSelectorFor,
                        onImportSfForSlot = { target ->
                            state.slotIdx = target.coerceIn(0, state.layers.lastIndex)
                            batchSfPicker.launch(arrayOf("*/*"))
                        },
                        onStartMidiLearn = { id, lbl ->
                            state.learnId = id
                            state.learnLabel = lbl
                            state.dialog = "midi_learn"
                        },
                        onLayerChanged = { updated ->
                            if (updated.index in state.layers.indices) {
                                state.layers[updated.index] = updated
                            }
                            onLayerChanged(updated)
                        },
                        onSaveAll = ::saveAll,
                        onPressNote = ::noteDown,
                        onReleaseNote = ::noteUp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        state.pendingMidi?.let { d ->
            TmPendingMidiDialog(
                device = d,
                onDismiss = { state.pendingMidi = null },
                onConnect = { dev ->
                    state.disconnectMsg = null
                    onToggleMidiDevice(dev, true)
                    switchProfile(dev.name, false)
                    saveAll()
                    state.pendingMidi = null
                },
                onIgnore = { dev ->
                    onToggleMidiDevice(dev, false)
                    state.pendingMidi = null
                }
            )
        }

        if (state.dialog != "pick_sf") {
            TmAppDialogs(
                ctx = ctx,
                dialog = state.dialog,
                slotIdx = state.slotIdx,
                layers = state.layers,
                visibleFaders = state.visibleFaders,
                onUpdateVisibleFaders = { v: Int -> state.visibleFaders = v },
                sfItems = sfItems,
                savedSfList = sfItems,
                presetsCache = state.presetsCache,
                presetCache = state.presetsCache.mapKeys { it.key.toString() }.toMap(),
                previewLayerBackup = state.previewLayerBackup,
                onClearPreviewBackup = { state.previewLayerBackup = null },
                selectedSfGroup = state.selectedSfGroup,
                onSelectSfGroup = { grp: String? -> state.selectedSfGroup = grp },
                insideSfPresets = state.insideSfPresets,
                onSetInsideSfPresets = { inside: Boolean -> state.insideSfPresets = inside },
                onLaunchSfPicker = { batchSfPicker.launch(arrayOf("*/*")) },
                onLoadLayerSfPath = onLoadLayerSfPath,
                onLayerChanged = { updated ->
                    if (updated.index in state.layers.indices) {
                        state.layers[updated.index] = updated
                    }
                    onLayerChanged(updated)
                },
                onSaveAll = ::saveAll,
                masterMeter01 = if (state.muted) 0f else state.masterVol,
                onChangeMasterVol = { v: Float ->
                    state.masterVol = v
                    state.muted = v <= 0.01f
                    onMasterGain(if (state.muted) 0f else state.masterVol)
                },
                onSaveMasterVol = ::saveAll,
                panicAllNotes = { execControl("panic") },
                scenes = state.scenes.toMap(),
                onSaveScene = { name: String ->
                    state.scenes[name] = state.layers.toList()
                    activeScene = name
                    saveAll()
                },
                profiles = state.profiles.mapValues { it.value.toMap() },
                activeProfile = state.activeProf,
                onSelectProfile = { name: String ->
                    switchProfile(name, false)
                    saveAll()
                },
                onCreateProfile = { name: String ->
                    switchProfile(name, true)
                    saveAll()
                },
                learnId = state.learnId,
                learnLabel = state.learnLabel,
                lastMidiSignal = state.lastMidiSignal,
                midiMap = state.midiMap,
                ccInput = state.ccInput,
                onCcInputChange = { cc: String -> state.ccInput = cc },
                onClearLearn = { state.learnId = null },
                backupText = state.backupText,
                onBackupTextChange = { txt: String -> state.backupText = txt },
                onCopyClipboard = onCopyClipboard,
                onPasteClipboard = onPasteClipboard,
                onImportBackupJson = onImportBackupJson,
                onSwitchProfile = { name: String, copy: Boolean -> switchProfile(name, copy) },
                onReplaceProfiles = { newProfs: Map<String, Map<String, String>> ->
                    state.profiles.clear()
                    newProfs.forEach { (k, v) -> state.profiles[k] = v.toMutableMap() }
                },
                onReplaceScenes = { newScenes: Map<String, List<LayerUiState>> ->
                    state.scenes.clear()
                    state.scenes.putAll(newScenes)
                },
                onApplyScene = ::applyScene,
                onPickSfForLayer = { target: Int ->
                    state.slotIdx = target
                    batchSfPicker.launch(arrayOf("*/*"))
                },
                onSelectSfItemForLayer = { idx: Int, item: SavedSfItem ->
                    val lbl = "${item.category}/${item.name}"
                    onLoadLayerSfPath(idx, item.path, lbl) { r ->
                        if (r.ok && idx in state.layers.indices) {
                            state.presetsCache[idx] = r.presets
                            if (r.presets.isNotEmpty()) {
                                sfPresetsByPath[item.path] = r.presets
                            }
                            val updated = state.layers[idx].copy(
                                sfPath = item.path,
                                sfLabel = r.label,
                                presetIndex = 0,
                                presetName = r.presets.firstOrNull() ?: item.name.substringBeforeLast("."),
                                enabled = true
                            )
                            state.layers[idx] = updated
                            onLayerChanged(updated)
                            saveAll()
                        }
                    }
                },
                onSelectPresetForLayer = { idx: Int, pi: Int, pn: String ->
                    if (idx in state.layers.indices) {
                        val updated = state.layers[idx].copy(presetIndex = pi, presetName = pn)
                        state.layers[idx] = updated
                        onLayerChanged(updated)
                        saveAll()
                    }
                },
                onToggleLayer = { idx: Int, enabled: Boolean ->
                    if (idx in state.layers.indices) {
                        val updated = state.layers[idx].copy(enabled = enabled)
                        state.layers[idx] = updated
                        onLayerChanged(updated)
                        saveAll()
                        if (!enabled) onAllNotesOff()
                    }
                },
                onUpdateLayerRange = { idx: Int, minK: Int, maxK: Int ->
                    if (idx in state.layers.indices) {
                        val updated = state.layers[idx].copy(minKey = minK, maxKey = maxK)
                        state.layers[idx] = updated
                        onLayerChanged(updated)
                        saveAll()
                    }
                },
                onUpdateLayerOctave = { idx: Int, octOffset: Int ->
                    if (idx in state.layers.indices) {
                        val updated = state.layers[idx].copy(octaveOffset = octOffset)
                        state.layers[idx] = updated
                        onLayerChanged(updated)
                        saveAll()
                    }
                },
                onChangeLayerVol = { idx: Int, vol: Float ->
                    if (idx in state.layers.indices) {
                        val updated = state.layers[idx].copy(volume01 = vol)
                        state.layers[idx] = updated
                        onLayerChanged(updated)
                    }
                },
                onSaveLayerVol = ::saveAll,
                onCloseDialog = { state.dialog = null }
            )
        } else {
            val activeSlot = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            val currentLayer = state.layers[activeSlot]
            val cachedPresets = state.presetsCache[activeSlot].orEmpty()

            val timbreOptions = remember(activeSlot, cachedPresets, sfItems, sfPresetsByPath.size, currentLayer.sfLabel, currentLayer.sfPath) {
                val combined = mutableListOf<TimbrePresetOption>()
                val seenKeys = mutableSetOf<String>()

                sfItems.forEachIndexed { idx, sf ->
                    val lbl = "${sf.category}/${sf.name}"
                    val presetsForSf = sfPresetsByPath[sf.path].orEmpty().toList()
                    if (presetsForSf.isNotEmpty()) {
                        presetsForSf.forEachIndexed { pIdx, pName ->
                            val k = "$lbl#$pIdx#$pName"
                            if (seenKeys.add(k)) {
                                combined.add(
                                    TimbrePresetOption(
                                        presetIndex = pIdx,
                                        presetName = pName,
                                        sfLabel = lbl
                                    )
                                )
                            }
                        }
                    } else {
                        val k = "$lbl#0#${sf.name}"
                        if (seenKeys.add(k)) {
                            combined.add(
                                TimbrePresetOption(
                                    presetIndex = idx,
                                    presetName = sf.name.substringBeforeLast("."),
                                    sfLabel = lbl
                                )
                            )
                        }
                    }
                }

                if (cachedPresets.isNotEmpty() && currentLayer.sfLabel.isNotBlank()) {
                    cachedPresets.forEachIndexed { pIdx, pName ->
                        val k = "${currentLayer.sfLabel}#$pIdx#$pName"
                        if (seenKeys.add(k)) {
                            combined.add(
                                TimbrePresetOption(
                                    presetIndex = pIdx,
                                    presetName = pName,
                                    sfLabel = currentLayer.sfLabel
                                )
                            )
                        }
                    }
                }

                combined
            }

            TimbreSelectorModal(
                channelIndex = activeSlot,
                currentPresetIndex = currentLayer.presetIndex,
                currentPresetName = currentLayer.presetName,
                currentSfLabel = currentLayer.sfLabel,
                options = timbreOptions,
                isImporting = isImportingSf,
                startInsideGroup = startSelectorInsideGroup,
                onImportSf = {
                    state.slotIdx = activeSlot
                    batchSfPicker.launch(arrayOf("*/*"))
                },
                onSelectPreset = { chosen ->
                    val matchedSf = sfItems.firstOrNull {
                        "${it.category}/${it.name}" == chosen.sfLabel
                    }
                    if (matchedSf != null) {
                        onLoadLayerSfPath(activeSlot, matchedSf.path, chosen.sfLabel) { r ->
                            val targetPresetIdx = if (r.ok && r.presets.indices.contains(chosen.presetIndex)) {
                                chosen.presetIndex
                            } else {
                                0
                            }
                            val targetPresetName = if (r.ok && r.presets.indices.contains(targetPresetIdx)) {
                                r.presets[targetPresetIdx]
                            } else {
                                chosen.presetName
                            }
                            val updated = state.layers[activeSlot].copy(
                                sfPath = matchedSf.path,
                                sfLabel = if (r.ok) r.label else chosen.sfLabel,
                                presetIndex = targetPresetIdx,
                                presetName = targetPresetName,
                                enabled = true
                            )
                            state.layers[activeSlot] = updated
                            onLayerChanged(updated)
                            saveAll()
                        }
                    } else {
                        val updated = state.layers[activeSlot].copy(
                            presetIndex = chosen.presetIndex,
                            presetName = chosen.presetName,
                            enabled = true
                        )
                        state.layers[activeSlot] = updated
                        onLayerChanged(updated)
                        saveAll()
                    }
                },
                onDismiss = {
                    if (!isImportingSf) {
                        startSelectorInsideGroup = false
                        state.dialog = null
                    }
                }
            )
        }
    }
}
