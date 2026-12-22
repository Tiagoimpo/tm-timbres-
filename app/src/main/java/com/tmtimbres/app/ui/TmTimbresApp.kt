@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui

import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField

import androidx.compose.foundation.lazy.itemsIndexed

import androidx.compose.foundation.lazy.LazyColumn

import com.tmtimbres.app.model.MidiPortOption

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.audio.AudioEngineBridge
import com.tmtimbres.app.audio.ExternalSfFileEntry
import com.tmtimbres.app.audio.SavedScenePreset
import com.tmtimbres.app.audio.ScenesLibraryManager
import com.tmtimbres.app.audio.Sf2LibraryManager
import com.tmtimbres.app.audio.TmPlaybackController
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.instrument.FadersTab
import com.tmtimbres.app.ui.instrument.KnobsTab
import com.tmtimbres.app.ui.instrument.StudioFxTab
import com.tmtimbres.app.ui.theme.TmPalette
import com.tmtimbres.app.ui.theme.TmThemeProvider
import com.tmtimbres.app.ui.instrument.SlotConfigDialog
import com.tmtimbres.app.ui.instrument.TimbrePresetOption
import com.tmtimbres.app.ui.instrument.TimbreSelectorModal
import com.tmtimbres.app.ui.setups.AudioMidiDialog
import com.tmtimbres.app.ui.setups.SetupsTab
import com.tmtimbres.app.ui.setups.StartupAudioMidiConfirmDialog
import com.tmtimbres.app.ui.setups.PersistentWebHubController
import com.tmtimbres.app.ui.setups.WebMediaHubScreen
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.findActivity(): Activity? {
    var curr: Context? = this
    while (curr is ContextWrapper) {
        if (curr is Activity) return curr
        curr = curr.baseContext
    }
    return null
}

@Composable
fun TmTimbresApp(
    audioEngine: AudioEngineBridge = AudioEngineBridge
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("tm_timbres_prefs", Context.MODE_PRIVATE) }
    val prefStore = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", Context.MODE_PRIVATE) }
    val playback = remember(context, audioEngine) { TmPlaybackController(context, audioEngine) }
    val webHubController = remember { PersistentWebHubController() }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            for (i in 0 until 12) {
                add(
                    LayerUiState(
                        index = i,
                        enabled = false,
                        volume01 = 0.85f,
                        presetName = "Sem Timbre",
                        sfLabel = ""
                    )
                )
            }
        }
    }

    var visibleFaders by remember { mutableIntStateOf(prefs.getInt("visible_faders", 4).coerceIn(1, 12)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedThemeId by remember { mutableStateOf(prefs.getString("ui_theme", "studio") ?: "studio") }
    val selectedPalette = TmPalette.fromId(selectedThemeId)
    val AppBg = selectedPalette.bg
    val AppTopBar = selectedPalette.topBar
    val AppScanBanner = selectedPalette.scanBanner
    val AppWell = selectedPalette.well
    val AppBorder = selectedPalette.border
    val AppCyan = selectedPalette.accent
    val AppAmber = selectedPalette.secondary
    val AppGreen = selectedPalette.green
    val AppRedSoft = selectedPalette.red
    val AppText = selectedPalette.text
    val AppMuted = selectedPalette.muted
    val AppInk = selectedPalette.ink
    var showQuickMenu by remember { mutableStateOf(false) }
    var showAudioMidi by remember { mutableStateOf(false) }
    var showStartupConfirm by remember { mutableStateOf(false) }
    var audioMidiConfirmed by remember { mutableStateOf(false) }
    var masterVol by remember { mutableFloatStateOf(prefs.getFloat("master_vol", 0.85f).coerceIn(0f, 1f)) }
    var muted by remember { mutableStateOf(prefs.getBoolean("master_muted", false)) }
    var sustain by remember { mutableStateOf(false) }
    var freeAllSidesMode by remember {
        mutableStateOf(prefs.getBoolean("screen_orientation_free_all_sides", false))
    }

    fun applyScreenOrientation(freeAllSides: Boolean) {
        freeAllSidesMode = freeAllSides
        prefs.edit().putBoolean("screen_orientation_free_all_sides", freeAllSides).apply()
        activity?.requestedOrientation = if (freeAllSides) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val pressedNotes = remember { mutableStateListOf<Int>() }
    val midiMap = remember { mutableStateMapOf<String, String>() }
    val sfUriByLabel = remember { mutableStateMapOf<String, Uri>() }
    val localSfPathByLabel = remember { mutableStateMapOf<String, String>() }
    val layerLoadJobs = remember { mutableMapOf<Int, Job>() }
    var sceneLoadJob by remember { mutableStateOf<Job?>(null) }
    val layerLoadVersion = remember { mutableMapOf<Int, Long>() }
    val lastNoteTriggerMs = remember { mutableMapOf<String, Long>() }

    val savedScenes = remember { mutableStateListOf<SavedScenePreset>() }
    var activeSceneName by remember { mutableStateOf("CENA 1") }

    var isListeningMidi by remember { mutableStateOf(false) }
    var midiLearnKey by remember { mutableStateOf<String?>(null) }
    var midiLearnLabel by remember { mutableStateOf<String?>(null) }
    var lastMidiStatus by remember { mutableStateOf("Biblioteca interna pronta") }

    var externalFolderUriString by remember { mutableStateOf(prefs.getString("external_sf_folder_uri", null)) }
    var isScanningFolder by remember { mutableStateOf(false) }
    var scanCurrentIndex by remember { mutableIntStateOf(0) }
    var scanTotalCount by remember { mutableIntStateOf(0) }
    var scanCurrentFileName by remember { mutableStateOf("") }

    var sfSelectorSlot by remember { mutableStateOf<Int?>(null) }
    var configSlotIndex by remember { mutableStateOf<Int?>(null) }
    var importTargetSlot by remember { mutableStateOf<Int?>(null) }
    var isImportingPreset by remember { mutableStateOf(false) }
    val activeDownloads = remember { mutableStateListOf<String>() }

    val timbreOptions = remember { mutableStateListOf<TimbrePresetOption>() }

    val audioDevices = remember { mutableStateListOf<AudioDeviceEntry>() }
    val midiPorts = remember { mutableStateListOf<MidiPortOption>() }
    val openedMidiDevices = remember { mutableStateMapOf<Int, MidiDevice>() }
    var selectedAudioId by remember { mutableIntStateOf(-1) }
    var selectedMidiId by remember { mutableIntStateOf(-1) }
    var bufferBursts by remember { mutableIntStateOf(3) }
    var latencyMs by remember { mutableFloatStateOf(18.0f) }

    fun estimateLatencyMs(bursts: Int): Float {
        val nativeLatency = runCatching { audioEngine.getEstimatedLatencyMs() }.getOrDefault(0f)
        return if (nativeLatency > 0f) nativeLatency else (bursts.coerceAtLeast(1) * 6.0f)
    }

    fun releaseAllPressedNotes() {
        val snapshot = pressedNotes.toList()
        pressedNotes.clear()
        snapshot.forEach { note ->
            runCatching { playback.releaseNoteOnLayers(layers.size, note) }
        }
        runCatching { audioEngine.allNotesOff() }
    }

    fun saveMidiMapToPrefs() {
        val serialized = midiMap.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString("midi_map_entries", serialized).apply()
    }

    fun loadMidiMapFromPrefs() {
        val raw = prefs.getString("midi_map_entries", "").orEmpty()
        if (raw.isBlank()) return
        midiMap.clear()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0 && idx < entry.length - 1) {
                val k = entry.substring(0, idx).trim()
                val v = entry.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    midiMap[k] = v
                }
            }
        }
    }

    fun persistLibrary() {
        val snapshot = timbreOptions.toList()
        scope.launch {
            runCatching {
                Sf2LibraryManager.saveLibraryToDisk(appContext, snapshot)
            }
        }
    }

    fun indexLocalSoundFontsFromDisk(): Int {
        val sfDir = Sf2LibraryManager.getSoundFontsDir(context)
        if (!sfDir.exists() || !sfDir.isDirectory) return 0
        val files = sfDir.walkTopDown()
            .filter { f -> f.isFile && f.name.endsWith(".sf2", ignoreCase = true) && f.length() > 0L }
            .sortedBy { it.path.lowercase() }
            .toList()
        files.forEach { file ->
            val relPath = file.relativeTo(sfDir).path.replace("\\", "/")
            localSfPathByLabel[relPath] = file.absolutePath
            localSfPathByLabel[file.name] = file.absolutePath
            localSfPathByLabel[file.name.substringBeforeLast(".")] = file.absolutePath
        }
        return files.size
    }

    fun resolveLocalPathForLabel(label: String): String {
        val clean = label.trim().replace("\\", "/")
        if (clean.isBlank()) return ""
        return localSfPathByLabel[clean]
            ?: localSfPathByLabel[clean.substringAfterLast("/")]
            ?: localSfPathByLabel[clean.substringAfterLast("/").substringBeforeLast(".")]
            ?: ""
    }

    fun updateFaderCount(newCount: Int) {
        val clamped = newCount.coerceIn(1, layers.size)
        visibleFaders = clamped
        prefs.edit().putInt("visible_faders", clamped).apply()
    }

    fun buildLayerWithPreset(baseLayer: LayerUiState, option: TimbrePresetOption): LayerUiState {
        val sfChanged = !baseLayer.sfLabel.equals(option.sfLabel, ignoreCase = true)
        val resolvedPath = resolveLocalPathForLabel(option.sfLabel)
        return baseLayer.copy(
            enabled = true,
            presetIndex = option.presetIndex,
            presetName = option.presetName,
            sfLabel = option.sfLabel,
            sfPath = if (sfChanged) {
                resolvedPath
            } else {
                baseLayer.sfPath.ifBlank { resolvedPath }
            }
        )
    }

    fun applyFxAndStateOnly(updatedLayer: LayerUiState) {
        if (updatedLayer.index !in layers.indices) return
        val current = layers[updatedLayer.index]
        val merged = updatedLayer.copy(
            sfPath = updatedLayer.sfPath.ifBlank {
                current.sfPath.ifBlank { resolveLocalPathForLabel(updatedLayer.sfLabel) }
            }
        )
        layers[updatedLayer.index] = merged
        runCatching { playback.applyLayerFxAndConfig(merged) }
    }

    fun loadAndApplySoundFontLayer(
        updatedLayer: LayerUiState,
        uriOverride: Uri? = null,
        showErrorToast: Boolean = true
    ) {
        if (updatedLayer.index !in layers.indices) return
        val idx = updatedLayer.index
        val label = updatedLayer.sfLabel.trim()
        val cachedLocalPath = updatedLayer.sfPath.trim().ifBlank {
            resolveLocalPathForLabel(label)
        }
        val existingLocalFile = cachedLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }

        val immediateLayer = if (existingLocalFile != null) {
            updatedLayer.copy(sfPath = existingLocalFile.absolutePath)
        } else {
            updatedLayer
        }
        layers[idx] = immediateLayer
        runCatching { playback.applyLayerFxAndConfig(immediateLayer) }

        if (label.isBlank() && immediateLayer.sfPath.isBlank()) {
            return
        }

        val nextVersion = (layerLoadVersion[idx] ?: 0L) + 1L
        layerLoadVersion[idx] = nextVersion
        layerLoadJobs[idx]?.cancel()

        layerLoadJobs[idx] = scope.launch(Dispatchers.IO) {
            val (loadedOk, localFile) = runCatching {
                playback.loadLayerWithAutoRecovery(
                    layer = immediateLayer,
                    uriOverride = uriOverride ?: sfUriByLabel[label],
                    cachedUriByLabel = sfUriByLabel,
                    folderUriString = externalFolderUriString
                )
            }.getOrDefault(false to null)

            withContext(Dispatchers.Main) {
                if (layerLoadVersion[idx] != nextVersion || idx !in layers.indices) {
                    return@withContext
                }
                val latestUiLayer = layers[idx]
                if (loadedOk && localFile != null) {
                    val activePath = localFile.absolutePath
                    if (label.isNotBlank()) {
                        localSfPathByLabel[label] = activePath
                        localSfPathByLabel[label.substringAfterLast("/")] = activePath
                    }
                    val synced = latestUiLayer.copy(
                        sfPath = activePath,
                        enabled = latestUiLayer.enabled
                    )
                    layers[idx] = synced
                    runCatching { playback.applyLayerFxAndConfig(synced) }
                    lastMidiStatus = "P${idx + 1} OK (${localFile.length() / 1024} KB)"
                } else if (label.isNotBlank()) {
                    val disabledLayer = latestUiLayer.copy(enabled = false)
                    layers[idx] = disabledLayer
                    runCatching { playback.applyLayerFxAndConfig(disabledLayer) }
                    lastMidiStatus = "Falha ao ler $label"
                    if (showErrorToast) {
                        Toast.makeText(
                            context,
                            "Não foi possível carregar '$label'. Baixe na galeria ou use +SF2.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    fun applyLayerToEngine(updatedLayer: LayerUiState, uriOverride: Uri? = null) {
        if (updatedLayer.index !in layers.indices) return
        val previous = layers[updatedLayer.index]
        val sfOrPresetChanged =
            !previous.sfLabel.equals(updatedLayer.sfLabel, ignoreCase = true) ||
                !previous.sfPath.equals(updatedLayer.sfPath, ignoreCase = true) ||
                previous.presetIndex != updatedLayer.presetIndex ||
                uriOverride != null

        if (sfOrPresetChanged) {
            loadAndApplySoundFontLayer(updatedLayer, uriOverride = uriOverride)
        } else {
            applyFxAndStateOnly(updatedLayer)
        }
    }

    fun saveCurrentSceneSnapshot(sceneName: String = activeSceneName) {
        val cleanName = sceneName.trim().ifBlank { "CENA 1" }
        activeSceneName = cleanName
        val snapshotLayers = layers.map { it.copy() }
        val preset = SavedScenePreset(
            name = cleanName,
            visibleFaders = visibleFaders,
            masterVol = masterVol,
            layers = snapshotLayers
        )
        scope.launch(Dispatchers.IO) {
            val updatedList = runCatching {
                ScenesLibraryManager.saveOrUpdateScene(context, preset)
            }.getOrDefault(savedScenes.toList())
            withContext(Dispatchers.Main) {
                savedScenes.clear()
                savedScenes.addAll(updatedList)
                prefs.edit().putString("active_scene_name", cleanName).apply()
                lastMidiStatus = "Cena salva: $cleanName"
                Toast.makeText(context, "Cena '$cleanName' salva!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun applySceneByName(sceneName: String, showToast: Boolean = true, loadInactiveLayers: Boolean = true) {
        val cleanName = sceneName.trim()
        if (cleanName.isBlank()) return
        val preset = savedScenes.find { it.name.equals(cleanName, ignoreCase = true) }
        if (preset == null) {
            activeSceneName = cleanName
            prefs.edit().putString("active_scene_name", cleanName).apply()
            lastMidiStatus = "Cena selecionada: $cleanName"
            return
        }

        releaseAllPressedNotes()
        activeSceneName = preset.name
        updateFaderCount(preset.visibleFaders)
        masterVol = preset.masterVol.coerceIn(0f, 1f)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
        prefs.edit()
            .putString("active_scene_name", preset.name)
            .putFloat("master_vol", masterVol)
            .apply()

        // Load scene SF2 files one at a time to keep native memory use bounded.
        sceneLoadJob?.cancel()
        layerLoadJobs.values.toList().forEach { it.cancel() }
        sceneLoadJob = scope.launch {
            preset.layers.forEach { savedLayer ->
                val idx = savedLayer.index
                if (idx in layers.indices) {
                    val restored = savedLayer.copy(
                        sfPath = savedLayer.sfPath.ifBlank {
                            resolveLocalPathForLabel(savedLayer.sfLabel)
                        }
                    )
                    val shouldLoadSf = (restored.sfLabel.isNotBlank() || restored.sfPath.isNotBlank()) &&
                        (loadInactiveLayers || (restored.enabled && restored.volume01 > 0.001f))
                    if (shouldLoadSf) {
                        loadAndApplySoundFontLayer(
                            updatedLayer = restored,
                            uriOverride = sfUriByLabel[restored.sfLabel],
                            showErrorToast = false
                        )
                        layerLoadJobs[idx]?.join()
                    } else {
                        applyFxAndStateOnly(restored)
                    }
                }
            }
            lastMidiStatus = "Cena carregada: ${preset.name}"
        }

        lastMidiStatus = "Cena carregada: ${preset.name}"
        if (showToast) {
            Toast.makeText(context, "Cena '${preset.name}' carregada!", Toast.LENGTH_SHORT).show()
        }
    }

    fun pressNote(note: Int, velocity: Float) {
        val safeNote = note.coerceIn(0, 127)
        val safeVel = velocity.coerceIn(0f, 1f)
        if (!pressedNotes.contains(safeNote)) {
            pressedNotes.add(safeNote)
        }
        runCatching { playback.playNoteOnLayers(layers, safeNote, safeVel, muted) }
    }

    fun releaseNote(note: Int) {
        val safeNote = note.coerceIn(0, 127)
        pressedNotes.remove(safeNote)
        runCatching { playback.releaseNoteOnLayers(layers.size, safeNote) }
    }

    fun handleIncomingMidiControl(controlTag: String, normalizedValue: Float) {
        if (isListeningMidi && midiLearnKey != null) {
            val targetKey = midiLearnKey!!
            val targetTitle = midiLearnLabel ?: targetKey
            midiMap[targetKey] = controlTag
            saveMidiMapToPrefs()
            val confirmMsg = "MIDI OK: $targetTitle -> $controlTag"
            lastMidiStatus = confirmMsg
            isListeningMidi = false
            midiLearnKey = null
            midiLearnLabel = null
            Toast.makeText(context, confirmMsg, Toast.LENGTH_SHORT).show()
            return
        }

        if (controlTag.equals("cc_64", ignoreCase = true)) {
            val sustDown = normalizedValue >= 0.5f
            sustain = sustDown
            runCatching { audioEngine.setSustain(sustDown) }
        }

        val mappedEntry = midiMap.entries.find { it.value.equals(controlTag, ignoreCase = true) } ?: return
        val key = mappedEntry.key

        val slotMatch = Regex("^slot_(\\d+)_(vol|pan|tone|bass|mid|treble|reverb|solo|mute|preset)$").find(key)
        if (slotMatch != null) {
            val slotNum = slotMatch.groupValues[1].toIntOrNull() ?: return
            val slotIdx = slotNum - 1
            if (slotIdx !in layers.indices) return
            val action = slotMatch.groupValues[2]
            val current = layers[slotIdx]

            when (action) {
                "vol" -> {
                    val v = normalizedValue.coerceIn(0f, 1f)
                    applyFxAndStateOnly(
                        current.copy(
                            volume01 = v,
                            enabled = if (v > 0.01f && current.sfLabel.isNotBlank()) true else current.enabled
                        )
                    )
                }
                "pan" -> {
                    val panVal = (normalizedValue.coerceIn(0f, 1f) * 2f) - 1f
                    applyFxAndStateOnly(current.copy(pan = panVal))
                }
                "tone" -> {
                    val toneVal = normalizedValue.coerceIn(0f, 1f)
                    applyFxAndStateOnly(current.copy(brightness01 = toneVal, treble01 = toneVal))
                }
                "bass" -> {
                    applyFxAndStateOnly(current.copy(bass01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mid" -> {
                    applyFxAndStateOnly(current.copy(mid01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "treble" -> {
                    applyFxAndStateOnly(current.copy(treble01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "reverb" -> {
                    applyFxAndStateOnly(current.copy(reverb01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mute" -> {
                    if (normalizedValue > 0.5f) {
                        applyFxAndStateOnly(current.copy(enabled = !current.enabled))
                    }
                }
                "solo" -> {
                    if (normalizedValue > 0.5f) {
                        layers.forEachIndexed { idx, l ->
                            applyFxAndStateOnly(l.copy(enabled = idx == slotIdx && l.sfLabel.isNotBlank()))
                        }
                    }
                }
                "preset" -> {
                    if (normalizedValue > 0.5f && timbreOptions.isNotEmpty()) {
                        val nextIdx = (timbreOptions.indexOfFirst {
                            it.presetName == current.presetName && it.sfLabel == current.sfLabel
                        } + 1) % timbreOptions.size
                        val chosen = timbreOptions[nextIdx]
                        loadAndApplySoundFontLayer(
                            buildLayerWithPreset(current, chosen),
                            uriOverride = sfUriByLabel[chosen.sfLabel]
                        )
                    }
                }
            }
        }
    }

    fun attachMidiReceiverToDevice(device: MidiDevice) {
        val portCount = device.info.outputPortCount
        if (portCount <= 0) return
        val receiver = object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                var i = offset
                val end = offset + count
                while (i < end) {
                    val statusByte = msg[i].toInt() and 0xFF
                    if (statusByte == 0xF8 || statusByte == 0xFE) {
                        i++
                        continue
                    }
                    if ((statusByte and 0x80) == 0) {
                        i++
                        continue
                    }
                    val msgType = statusByte and 0xF0
                    when (msgType) {
                        0xB0 -> {
                            if (i + 2 < end) {
                                val ccNum = msg[i + 1].toInt() and 0x7F
                                val ccVal = msg[i + 2].toInt() and 0x7F
                                val norm = (ccVal / 127f).coerceIn(0f, 1f)
                                val tag = "cc_$ccNum"
                                // Pedal sustain is a performance-critical MIDI event.
                                // Apply it on the MIDI callback thread instead of waiting
                                // for the Compose main thread.
                                if (ccNum == 64) {
                                    runCatching { audioEngine.setSustain(ccVal >= 64) }
                                }
                                mainHandler.post {
                                    handleIncomingMidiControl(tag, norm)
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0x90 -> {
                            if (i + 2 < end) {
                                val note = msg[i + 1].toInt() and 0x7F
                                val velocity = msg[i + 2].toInt() and 0x7F
                                val isNoteOn = velocity > 0
                                if (isNoteOn) {
                                    val tag = "note_$note"
                                    val normalizedVelocity = (velocity / 127f).coerceIn(0.05f, 1f)
                                    // Send the note to the native synth immediately from
                                    // the MIDI receiver thread, without waiting for Compose.
                                    if (!muted) {
                                        audioEngine.noteOn(note, normalizedVelocity)
                                    }
                                    mainHandler.post {
                                        if (isListeningMidi && midiLearnKey != null) {
                                            handleIncomingMidiControl(tag, normalizedVelocity)
                                        } else {
                                            val mappedKey = midiMap.entries.find {
                                                it.value.equals(tag, ignoreCase = true)
                                            }?.key
                                            if (mappedKey != null && (
                                                    mappedKey.endsWith("_mute") ||
                                                        mappedKey.endsWith("_solo") ||
                                                        mappedKey.endsWith("_preset")
                                                    )
                                            ) {
                                                val now = SystemClock.elapsedRealtime()
                                                val prev = lastNoteTriggerMs[tag] ?: 0L
                                                if (now - prev > 80L) {
                                                    lastNoteTriggerMs[tag] = now
                                                    handleIncomingMidiControl(tag, 1f)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    audioEngine.noteOff(note)
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0xE0 -> {
                            if (i + 2 < end) {
                                val lsb = msg[i + 1].toInt() and 0x7F
                                val msb = msg[i + 2].toInt() and 0x7F
                                val bend14 = ((msb shl 7) or lsb).coerceIn(0, 16383)
                                val bendFloat = ((bend14 - 8192) / 8192f).coerceIn(-1f, 1f)
                                // Apply pitch bend immediately; do not queue it behind UI work.
                                runCatching { audioEngine.setPitchBend(bendFloat) }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0x80 -> {
                            if (i + 2 < end) {
                                val note = msg[i + 1].toInt() and 0x7F
                                i += 3
                                audioEngine.noteOff(note)
                            } else {
                                break
                            }
                        }
                        0xC0, 0xD0 -> {
                            if (i + 1 < end) i += 2 else break
                        }
                        else -> i++
                    }
                }
            }
        }
        for (p in 0 until portCount) {
            runCatching {
                device.openOutputPort(p)?.connect(receiver)
            }
        }
    }

    fun openMidiInputsForListening() {
        runCatching {
            val mm = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            } else {
                @Suppress("DEPRECATION")
                mm.devices.orEmpty().toList()
            }
            infos.filter { it.outputPortCount > 0 }.forEach { info ->
                if (!openedMidiDevices.containsKey(info.id)) {
                    mm.openDevice(info, { opened ->
                        if (opened != null) {
                            openedMidiDevices[info.id] = opened
                            attachMidiReceiverToDevice(opened)
                        }
                    }, mainHandler)
                } else {
                    openedMidiDevices[info.id]?.let { attachMidiReceiverToDevice(it) }
                }
            }
        }
    }

    fun startMidiLearnFlow(key: String, label: String) {
        midiLearnKey = key
        midiLearnLabel = label
        isListeningMidi = true
        lastMidiStatus = "MIDI: $label (TOCA NO CONTROLADOR)"
        openMidiInputsForListening()
    }

    fun refreshMidiPortsList() {
        runCatching {
            val mm = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
            midiPorts.clear()
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            } else {
                @Suppress("DEPRECATION")
                mm.devices.orEmpty().toList()
            }
            infos.forEachIndexed { idx, info ->
                val name = info.properties?.getString(MidiDeviceInfo.PROPERTY_NAME)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Controlador MIDI ${idx + 1}"
                midiPorts.add(MidiPortOption(id = info.id, label = name))
            }
            val savedMidiIds = prefStore.getString("preferred_midi_ids", null)
                .orEmpty()
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            val preferredId = savedMidiIds.firstOrNull { id -> midiPorts.any { it.id == id } }
            if (preferredId != null) {
                selectedMidiId = preferredId
            } else if (selectedMidiId == -1 && midiPorts.isNotEmpty()) {
                selectedMidiId = midiPorts.first().id
            }
        }
    }

    fun refreshAudioDevicesList() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            audioDevices.clear()
            outs.forEach { dev ->
                val isUsb = dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
                val typeName = when (dev.type) {
                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Placa / Áudio USB"
                    AudioDeviceInfo.TYPE_USB_HEADSET -> "Placa / DAC USB"
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Áudio"
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Fone com Fio"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset com Fio"
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Alto-falante do Telemóvel"
                    else -> "Saída (${dev.type})"
                }
                val label = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeName
                audioDevices.add(
                    AudioDeviceEntry(
                        id = dev.id,
                        label = label,
                        typeName = typeName,
                        isUsbPlate = isUsb
                    )
                )
            }
            val savedAudioId = prefStore.getInt("preferred_audio_id", -1)
            if (savedAudioId > 0 && audioDevices.any { it.id == savedAudioId }) {
                selectedAudioId = savedAudioId
            } else if (selectedAudioId == -1 && audioDevices.isNotEmpty()) {
                selectedAudioId = audioDevices.firstOrNull { it.typeName.contains("Alto-falante", ignoreCase = true) }?.id
                    ?: audioDevices.first().id
            }
        }
        refreshMidiPortsList()
    }

    fun confirmAudioAndMidi() {
        val chosenAudio = audioDevices.find { it.id == selectedAudioId }?.label ?: "Padrão"
        val chosenMidi = midiPorts.find { it.id == selectedMidiId }?.label ?: "Sem MIDI"
        prefs.edit()
            .putInt("selected_audio_id", selectedAudioId)
            .putInt("selected_midi_id", selectedMidiId)
            .apply()
        if (selectedAudioId > 0) {
            prefStore.edit().putInt("preferred_audio_id", selectedAudioId).apply()
        }

        val audioOk = runCatching {
            if (selectedAudioId > 0) {
                audioEngine.setAudioOutputConfig(selectedAudioId, bufferBursts) || audioEngine.startAudio()
            } else {
                audioEngine.startAudio()
            }
        }.getOrDefault(false)

        audioMidiConfirmed = audioOk
        latencyMs = estimateLatencyMs(bufferBursts)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
        openMidiInputsForListening()
        lastMidiStatus = if (audioOk) {
            "OK: $chosenAudio · $chosenMidi"
        } else {
            "Áudio falhou: $chosenAudio"
        }
    }

    fun startExternalFolderScan(uri: Uri) {
        sfSelectorSlot = null

        scope.launch {
            isScanningFolder = true
            scanCurrentIndex = 0
            scanTotalCount = 0
            scanCurrentFileName = "A procurar ficheiros .sf2..."

            val entries = withContext(Dispatchers.IO) {
                runCatching { Sf2LibraryManager.listSf2FilesFromFolder(context, uri) }
                    .getOrDefault(emptyList())
            }

            if (entries.isEmpty()) {
                isScanningFolder = false
                scanCurrentIndex = 0
                scanTotalCount = 0
                scanCurrentFileName = ""
                lastMidiStatus = "Pasta sem ficheiros .sf2 ou sem permissão"
                Toast.makeText(context, "Nenhum .sf2 encontrado na pasta.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            scanTotalCount = entries.size
            val existingKeys = timbreOptions.map { "${it.sfLabel}|${it.presetIndex}|${it.presetName}" }.toMutableSet()
            var copiedCount = 0

            entries.forEachIndexed { idx, entry ->
                val cleanLabel = entry.displayName.replace("\\", "/").trim()
                sfUriByLabel[cleanLabel] = entry.uri
                sfUriByLabel[cleanLabel.substringAfterLast("/")] = entry.uri
                scanCurrentIndex = idx + 1
                scanCurrentFileName = "A guardar: $cleanLabel"

                val localFile = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.copyUriToLocalSf2(context, entry.uri, cleanLabel) }
                        .getOrNull()
                }
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    localSfPathByLabel[cleanLabel] = localFile.absolutePath
                    localSfPathByLabel[cleanLabel.substringAfterLast("/")] = localFile.absolutePath
                    copiedCount++
                }

                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        Sf2LibraryManager.parseSf2Presets(
                            context,
                            ExternalSfFileEntry(displayName = cleanLabel, uri = entry.uri)
                        )
                    }.getOrDefault(emptyList())
                }
                val newForFile = mutableListOf<TimbrePresetOption>()
                parsed.forEach { opt ->
                    val normalizedOpt = opt.copy(sfLabel = cleanLabel)
                    val dedupKey = "${normalizedOpt.sfLabel}|${normalizedOpt.presetIndex}|${normalizedOpt.presetName}"
                    if (existingKeys.add(dedupKey)) {
                        newForFile.add(normalizedOpt)
                    }
                }
                if (newForFile.isNotEmpty()) {
                    timbreOptions.addAll(newForFile)
                }
            }

            persistLibrary()
            isScanningFolder = false
            scanCurrentFileName = ""
            lastMidiStatus = "Guardados na app: $copiedCount SF2 · ${timbreOptions.size} timbres"
            Toast.makeText(
                context,
                "Guardados na app: $copiedCount ficheiros (${timbreOptions.size} timbres)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            externalFolderUriString = treeUri.toString()
            prefs.edit().putString("external_sf_folder_uri", treeUri.toString()).apply()
            startExternalFolderScan(treeUri)
        }
    }

    val singleSfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetSlot = importTargetSlot
        importTargetSlot = null
        if (uri != null) {
            scope.launch {
                isImportingPreset = true
                runCatching {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                }
                val docName = Sf2LibraryManager.queryDisplayName(context, uri)
                sfUriByLabel[docName] = uri
                val entry = ExternalSfFileEntry(displayName = docName, uri = uri)
                val localFile = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.copyUriToLocalSf2(context, uri, docName) }
                        .getOrNull()
                }
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    localSfPathByLabel[docName] = localFile.absolutePath
                }
                val parsed = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.parseSf2Presets(context, entry) }
                        .getOrDefault(emptyList())
                }
                if (parsed.isNotEmpty()) {
                    var addedAny = false
                    parsed.forEach { opt ->
                        if (timbreOptions.none {
                                it.sfLabel.equals(opt.sfLabel, ignoreCase = true) &&
                                    it.presetIndex == opt.presetIndex &&
                                    it.presetName.equals(opt.presetName, ignoreCase = true)
                            }) {
                            timbreOptions.add(opt)
                            addedAny = true
                        }
                    }
                    if (addedAny) {
                        persistLibrary()
                    }
                    if (targetSlot != null && targetSlot in layers.indices) {
                        val first = parsed.first()
                        val updated = layers[targetSlot].copy(
                            enabled = true,
                            presetIndex = first.presetIndex,
                            presetName = first.presetName,
                            sfLabel = first.sfLabel,
                            sfPath = localFile?.absolutePath.orEmpty()
                        )
                        loadAndApplySoundFontLayer(updated, uriOverride = uri)
                    }
                    Toast.makeText(
                        context,
                        "Guardado na app: $docName (${parsed.size} timbre(s))",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                isImportingPreset = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            layerLoadJobs.values.forEach { it.cancel() }
            layerLoadJobs.clear()
            lastNoteTriggerMs.clear()
            pressedNotes.clear()
            openedMidiDevices.values.forEach { dev ->
                runCatching { dev.close() }
            }
            openedMidiDevices.clear()
        }
    }

    LaunchedEffect(Unit) {
        if (prefs.contains("screen_orientation_free_all_sides")) {
            applyScreenOrientation(freeAllSidesMode)
        }
        runCatching { loadMidiMapFromPrefs() }
        val localCount = withContext(Dispatchers.IO) {
            runCatching { indexLocalSoundFontsFromDisk() }.getOrDefault(0)
        }
        val loadedScenes = withContext(Dispatchers.IO) {
            runCatching { ScenesLibraryManager.loadScenes(context) }.getOrDefault(emptyList())
        }
        val savedItems = withContext(Dispatchers.IO) {
            runCatching { Sf2LibraryManager.loadLibraryFromDisk(context) }
                .getOrDefault(emptyList<TimbrePresetOption>())
        }

        if (savedItems.isNotEmpty() && timbreOptions.isEmpty()) {
            timbreOptions.addAll(savedItems)
            lastMidiStatus = "Guardados na app: ${timbreOptions.size} timbres ($localCount SF2)"
        }

        refreshAudioDevicesList()
        val started = runCatching { audioEngine.startAudio() }.getOrDefault(false)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }

        if (loadedScenes.isNotEmpty()) {
            savedScenes.clear()
            savedScenes.addAll(loadedScenes)
            val prefScene = prefs.getString("active_scene_name", null)
            val initialScene = loadedScenes.find { it.name.equals(prefScene, ignoreCase = true) }
                ?: loadedScenes.first()
            runCatching { applySceneByName(initialScene.name, showToast = false, loadInactiveLayers = false) }
        } else if (savedItems.isEmpty()) {
            lastMidiStatus = if (started) "Áudio pronto · Baixa na galeria ou usa +SF2" else "Áudio inativo · Abre ÁUDIO & MIDI"
        }
    }

    TmThemeProvider(selectedPalette) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBg)
        ) {
            if (isScanningFolder) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppScanBanner)
                        .border(0.8.dp, AppAmber.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "A IMPORTAR ($scanCurrentIndex/$scanTotalCount): $scanCurrentFileName",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppTopBar)
                    .border(0.8.dp, AppBorder)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TM TIMBRES",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppCyan
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (showQuickMenu) AppCyan else AppWell)
                        .border(1.dp, AppCyan, RoundedCornerShape(6.dp))
                        .clickable { showQuickMenu = !showQuickMenu }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (showQuickMenu) "FECHAR MENU" else "MENUS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (showQuickMenu) AppInk else AppCyan
                    )
                }

                Text(
                    text = when (activeTab) {
                        0 -> "FADERS · $visibleFaders/${layers.size}"
                        2 -> "PIANO"
                        3 -> "Apenas YouTube"
                        4 -> "APARÊNCIA"
                        5 -> "KNOBS"
                        6 -> "STUDIO FX"
                        else -> "SETUPS"
                    },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppText,
                    maxLines = 1
                )

                if (isListeningMidi) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppWell)
                            .border(1.dp, AppGreen, RoundedCornerShape(6.dp))
                            .clickable {
                                isListeningMidi = false
                                midiLearnKey = null
                                midiLearnLabel = null
                                lastMidiStatus = "Mapeamento cancelado"
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AppGreen)
                        )
                        Text(
                            text = "MIDI: ${midiLearnLabel ?: ""} (TOCA NO CONTROLADOR)",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppGreen
                        )
                    }
                } else {
                    Text(
                        text = lastMidiStatus,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (audioMidiConfirmed) AppGreen else AppMuted,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (activeTab) {
                    0 -> {
                        val displayScenes = remember(savedScenes.toList()) {
                            if (savedScenes.isNotEmpty()) {
                                savedScenes.map { it.name }
                            } else {
                                listOf("CENA 1", "CENA 2", "CENA 3")
                            }
                        }
                        FadersTab(
                            layers = layers,
                            visibleFaders = visibleFaders,
                            onUpdateVisibleFaders = { count -> updateFaderCount(count) },
                            sceneNames = displayScenes,
                            activeScene = activeSceneName,
                            onApplyScene = { chosenScene -> applySceneByName(chosenScene) },
                            masterVol = masterVol,
                            muted = muted,
                            sustain = sustain,
                            onToggleSustain = {
                                sustain = !sustain
                                runCatching { audioEngine.setSustain(sustain) }
                            },
                            onMasterVolChange = { v ->
                                masterVol = v.coerceIn(0f, 1f)
                                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                            },
                            onMasterVolDone = {
                                prefs.edit().putFloat("master_vol", masterVol).apply()
                                saveCurrentSceneSnapshot(activeSceneName)
                            },
                            onToggleMute = {
                                muted = !muted
                                prefs.edit().putBoolean("master_muted", muted).apply()
                                if (muted) {
                                    releaseAllPressedNotes()
                                }
                                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                            },
                            midiMap = midiMap,
                            pressedNotes = pressedNotes,
                            onExecControl = { ctrl -> handleIncomingMidiControl(ctrl, 1f) },
                            onOpenSlotConfig = { slotIdx -> configSlotIndex = slotIdx },
                            onOpenSfSelector = { slotIdx -> sfSelectorSlot = slotIdx },
                            onImportSfForSlot = { slotIdx ->
                                importTargetSlot = slotIdx
                                singleSfPickerLauncher.launch(arrayOf("*/*"))
                            },
                            onStartMidiLearn = { key, label ->
                                startMidiLearnFlow(key, label)
                            },
                            onLayerChanged = { updated ->
                                applyLayerToEngine(updated)
                            },
                            onSaveAll = {
                                prefs.edit().putFloat("master_vol", masterVol).apply()
                                saveMidiMapToPrefs()
                                saveCurrentSceneSnapshot(activeSceneName)
                            },
                            onPressNote = ::pressNote,
                            onReleaseNote = ::releaseNote,
                            audioDevices = audioDevices,
                            selectedAudioId = selectedAudioId,
                            bufferBursts = bufferBursts,
                            latencyMs = latencyMs,
                            onRefreshAudio = ::refreshAudioDevicesList,
                            onSelectAudioDevice = { devId, bursts ->
                                selectedAudioId = devId
                                bufferBursts = bursts
                                latencyMs = estimateLatencyMs(bursts)
                                audioMidiConfirmed = false
                                if (devId > 0) {
                                    prefStore.edit().putInt("preferred_audio_id", devId).apply()
                                    runCatching { audioEngine.setAudioOutputConfig(devId, bursts) }
                                }
                            }
                        )
                    }

                    2 -> {
                    var timbreSearch by remember { mutableStateOf("") }
                    val filteredTimbres = remember(timbreOptions.size, timbreSearch) {
                        val q = timbreSearch.trim().lowercase()
                        if (q.isEmpty()) timbreOptions.toList()
                        else timbreOptions.filter {
                            it.presetName.lowercase().contains(q) ||
                                it.sfLabel.lowercase().contains(q) ||
                                it.presetIndex.toString().contains(q)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Timbres baixados (${filteredTimbres.size}/${timbreOptions.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = AppAmber
                            )
                            Button(
                                onClick = { activeTab = 0 }
                            ) {
                                Text("Voltar ao Piano / Faders", fontSize = 12.sp)
                            }
                        }
                        OutlinedTextField(
                            value = timbreSearch,
                            onValueChange = { timbreSearch = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            singleLine = true,
                            placeholder = { Text("Filtrar por nome, pasta/SF2 ou índice...") }
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(
                                items = filteredTimbres,
                                key = { idx, opt -> "${opt.stableKey}#$idx" }
                            ) { idx, opt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AppTopBar)
                                        .clickable {
                                            val targetSlot = layers.indexOfFirst { it.enabled }.takeIf { it >= 0 } ?: 0
                                            val current = layers[targetSlot]
                                            val updated = current.copy(
                                                enabled = true,
                                                sfLabel = opt.sfLabel,
                                                sfPath = localSfPathByLabel[opt.sfLabel] ?: current.sfPath,
                                                presetIndex = opt.presetIndex,
                                                presetName = opt.presetName
                                            )
                                            loadAndApplySoundFontLayer(
                                                updated,
                                                uriOverride = sfUriByLabel[opt.sfLabel]
                                            )
                                            activeTab = 0
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${opt.presetName}",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = AppCyan
                                        )
                                        Text(
                                            text = "${opt.sfLabel} · #${opt.presetIndex}",
                                            fontSize = 11.sp,
                                            color = Color.LightGray
                                        )
                                    }
                                    Text(
                                        text = "USAR",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = AppAmber
                                    )
                                }
                            }
                        }
                    }
                }

                    3 -> {
                        WebMediaHubScreen(controller = webHubController)
                    }

                    6 -> {
                        StudioFxTab(
                            layers = layers.take(visibleFaders),
                            onLayerChanged = { updated -> applyLayerToEngine(updated) },
                            onStartMidiLearn = { key, label -> startMidiLearnFlow(key, label) },
                            midiMap = midiMap
                        )
                    }
                    5 -> {
                        KnobsTab(
                            layers = layers.take(visibleFaders),
                            onLayerChanged = { updated -> applyLayerToEngine(updated) },
                            onStartMidiLearn = { key, label -> startMidiLearnFlow(key, label) },
                            midiMap = midiMap
                        )
                    }
                    4 -> {
                        AppearanceTab(
                            selectedThemeId = selectedThemeId,
                            onSelectTheme = { id ->
                                selectedThemeId = id
                                prefs.edit().putString("ui_theme", id).apply()
                            }
                        )
                    }
                    else -> {
                        SetupsTab(
                            timbreCount = timbreOptions.size,
                            activeSceneName = activeSceneName,
                            savedScenesCount = savedScenes.size,
                            soundFontsDirPath = File(context.filesDir, "soundfonts").absolutePath,
                            onImportSingleSf2 = {
                                importTargetSlot = null
                                singleSfPickerLauncher.launch(arrayOf("*/*"))
                            },
                            onPickSf2Folder = {
                                folderPickerLauncher.launch(null)
                            }
                        )
                    }
                }
            }
        }

        if (showQuickMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBg.copy(alpha = 0.82f))
                    .clickable { showQuickMenu = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppTopBar)
                        .border(1.2.dp, AppCyan, RoundedCornerShape(12.dp))
                        .clickable(enabled = false) {}
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MENUS DO APP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppCyan
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AppWell)
                                .border(1.dp, AppRedSoft, RoundedCornerShape(6.dp))
                                .clickable { showQuickMenu = false }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "FECHAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AppRedSoft
                            )
                        }
                    }

                    Text(
                        text = "TELAS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppMuted
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0 to "FADERS",
                            2 to "PIANO",
                            1 to "SETUPS",
                            3 to "Apenas YouTube",
                            4 to "APARÊNCIA",
                            5 to "KNOBS",
                            6 to "STUDIO FX"
                        ).forEach { (tabIdx, tabTitle) ->
                            val selected = activeTab == tabIdx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AppCyan else AppWell)
                                    .border(1.dp, if (selected) AppCyan else AppBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        activeTab = tabIdx
                                        showQuickMenu = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = tabTitle,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (selected) AppInk else AppText
                                )
                            }
                        }
                    }

                    Text(
                        text = "CONTROLES RÁPIDOS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppMuted
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (freeAllSidesMode) AppAmber else AppWell)
                                .border(1.dp, if (freeAllSidesMode) AppAmber else AppCyan, RoundedCornerShape(8.dp))
                                .clickable {
                                    applyScreenOrientation(!freeAllSidesMode)
                                    showQuickMenu = false
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (freeAllSidesMode) "GIRAR: 4 LADOS" else "GIRAR: EM PÉ",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (freeAllSidesMode) AppInk else AppCyan
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AppWell)
                                .border(1.dp, if (audioMidiConfirmed) AppGreen else AppCyan, RoundedCornerShape(8.dp))
                                .clickable {
                                    showQuickMenu = false
                                    refreshAudioDevicesList()
                                    showAudioMidi = true
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (audioMidiConfirmed) "ÁUDIO & MIDI OK" else "ÁUDIO & MIDI",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (audioMidiConfirmed) AppGreen else AppCyan
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AppWell)
                                .border(1.dp, AppBorder, RoundedCornerShape(8.dp))
                                .clickable { updateFaderCount(visibleFaders - 1) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "x",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AppRedSoft
                            )
                        }

                        Text(
                            text = "$visibleFaders/${layers.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppText
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AppWell)
                                .border(1.dp, AppGreen, RoundedCornerShape(8.dp))
                                .clickable { updateFaderCount(visibleFaders + 1) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "+",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AppGreen
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStartupConfirm) {
        StartupAudioMidiConfirmDialog(
            audioDevices = audioDevices,
            selectedAudioId = selectedAudioId,
            midiPorts = midiPorts,
            selectedMidiId = selectedMidiId,
            onRefreshDevices = ::refreshAudioDevicesList,
            onSelectAudio = { id ->
                selectedAudioId = id
                audioMidiConfirmed = false
            },
            onSelectMidi = { id ->
                selectedMidiId = id
                audioMidiConfirmed = false
            },
            onConfirm = {
                confirmAudioAndMidi()
                showStartupConfirm = false
            },
            onSkip = {
                confirmAudioAndMidi()
                showStartupConfirm = false
            }
        )
    }

    if (showAudioMidi) {
        AudioMidiDialog(
            audioDevices = audioDevices,
            selectedAudioId = selectedAudioId,
            midiPorts = midiPorts,
            selectedMidiId = selectedMidiId,
            isConfirmedReady = audioMidiConfirmed,
            bufferBursts = bufferBursts,
            latencyMs = latencyMs,
            masterVol = masterVol,
            muted = muted,
            midiStatusText = lastMidiStatus,
            isListeningMidi = isListeningMidi,
            onRefreshAudio = ::refreshAudioDevicesList,
            onSelectAudioDevice = { devId, bursts ->
                selectedAudioId = devId
                bufferBursts = bursts
                latencyMs = estimateLatencyMs(bursts)
                audioMidiConfirmed = false
                if (devId > 0) {
                    prefStore.edit().putInt("preferred_audio_id", devId).apply()
                    runCatching { audioEngine.setAudioOutputConfig(devId, bursts) }
                }
            },
            onSelectMidiPort = { midiId ->
                selectedMidiId = midiId
                audioMidiConfirmed = false
            },
            onConfirmSetup = {
                confirmAudioAndMidi()
                showAudioMidi = false
            },
            onChangeMasterVol = { v ->
                masterVol = v.coerceIn(0f, 1f)
                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                prefs.edit().putFloat("master_vol", masterVol).apply()
            },
            onToggleMute = {
                muted = !muted
                prefs.edit().putBoolean("master_muted", muted).apply()
                if (muted) {
                    releaseAllPressedNotes()
                }
                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
            },
            onCancelMidiLearn = {
                isListeningMidi = false
                midiLearnKey = null
                midiLearnLabel = null
                lastMidiStatus = "Mapeamento cancelado"
            },
            onDismiss = { showAudioMidi = false }
        )
    }

    val activeSelectorSlot = sfSelectorSlot
    if (activeSelectorSlot != null && activeSelectorSlot in layers.indices) {
        val currentLayer = layers[activeSelectorSlot]
        TimbreSelectorModal(
            channelIndex = activeSelectorSlot,
            currentPresetIndex = currentLayer.presetIndex,
            currentPresetName = currentLayer.presetName,
            currentSfLabel = currentLayer.sfLabel,
            options = timbreOptions,
            isImporting = isImportingPreset,
            startInsideGroup = false,
            onImportSf = {
                importTargetSlot = activeSelectorSlot
                singleSfPickerLauncher.launch(arrayOf("*/*"))
            },
            onPickSfFolder = {
                folderPickerLauncher.launch(null)
            },
            onSelectPreset = { option ->
                val updated = buildLayerWithPreset(currentLayer, option)
                loadAndApplySoundFontLayer(updated, uriOverride = sfUriByLabel[option.sfLabel])
            },
            onDoubleSelectPreset = { option ->
                val updated = buildLayerWithPreset(currentLayer, option)
                loadAndApplySoundFontLayer(updated, uriOverride = sfUriByLabel[option.sfLabel])
                sfSelectorSlot = null
            },
            onDeletePreset = { option ->
                timbreOptions.removeAll {
                    it.sfLabel.equals(option.sfLabel, ignoreCase = true) &&
                        it.presetIndex == option.presetIndex
                }
                persistLibrary()
                val stillUsed = timbreOptions.any { it.sfLabel.equals(option.sfLabel, ignoreCase = true) }
                if (!stillUsed) {
                    val pathToDelete = localSfPathByLabel.remove(option.sfLabel)
                    if (!pathToDelete.isNullOrBlank()) {
                        scope.launch(Dispatchers.IO) {
                            runCatching { File(pathToDelete).takeIf { it.exists() }?.delete() }
                        }
                    }
                }
                Toast.makeText(context, "Apagado: ${option.presetName}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { sfSelectorSlot = null }
        )
    }

    val activeCfgSlot = configSlotIndex
    if (activeCfgSlot != null && activeCfgSlot in layers.indices) {
        SlotConfigDialog(
            layer = layers[activeCfgSlot],
            onUpdateLayer = { updated -> applyLayerToEngine(updated) },
            onDismiss = { configSlotIndex = null }
        )
    }
    }

}
