@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import com.tmtimbres.app.audio.AudioEngineBridge
import com.tmtimbres.app.audio.ExternalSfFileEntry
import com.tmtimbres.app.audio.SavedScenePreset
import com.tmtimbres.app.audio.ScenesLibraryManager
import com.tmtimbres.app.audio.Sf2LibraryManager
import com.tmtimbres.app.audio.TmPlaybackController
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import com.tmtimbres.app.ui.tabs.TimbreSelectorModal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val AppBg = Color(0xFF050811)
private val AppTopBar = Color(0xFF0B1120)
private val AppScanBanner = Color(0xFF142238)
private val AppWell = Color(0xFF070B14)
private val AppBorder = Color(0xFF1E2B42)
private val AppCyan = Color(0xFF00E5FF)
private val AppAmber = Color(0xFFFFB300)
private val AppGreen = Color(0xFF00E676)
private val AppRedSoft = Color(0xFFFF6B6B)
private val AppText = Color(0xFFF1F5F9)
private val AppMuted = Color(0xFF64748B)
private val AppInk = Color(0xFF050811)

@Composable
fun TmTimbresApp(
    audioEngine: AudioEngineBridge = remember { AudioEngineBridge() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("tm_timbres_prefs", Context.MODE_PRIVATE) }
    val prefStore = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", Context.MODE_PRIVATE) }
    val playback = remember(context, audioEngine) { TmPlaybackController(context, audioEngine) }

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
    var showAudioMidi by remember { mutableStateOf(false) }
    var showStartupConfirm by remember { mutableStateOf(false) }
    var audioMidiConfirmed by remember { mutableStateOf(false) }
    var masterVol by remember { mutableFloatStateOf(prefs.getFloat("master_vol", 0.85f).coerceIn(0f, 1f)) }
    var muted by remember { mutableStateOf(prefs.getBoolean("master_muted", false)) }
    var sustain by remember { mutableStateOf(false) }

    val pressedNotes = remember { mutableStateListOf<Int>() }
    val midiMap = remember { mutableStateMapOf<String, String>() }
    val sfUriByLabel = remember { mutableStateMapOf<String, Uri>() }
    val localSfPathByLabel = remember { mutableStateMapOf<String, String>() }

    val savedScenes = remember { mutableStateListOf<SavedScenePreset>() }
    var activeSceneName by remember { mutableStateOf("CENA 1") }

    var isListeningMidi by remember { mutableStateOf(false) }
    var midiLearnKey by remember { mutableStateOf<String?>(null) }
    var midiLearnLabel by remember { mutableStateOf<String?>(null) }
    var pendingConfirmTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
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

    val timbreOptions = remember { mutableStateListOf<TimbrePresetOption>() }

    val audioDevices = remember { mutableStateListOf<AudioDeviceEntry>() }
    val midiPorts = remember { mutableStateListOf<MidiPortOption>() }
    val openedMidiDevices = remember { mutableStateMapOf<Int, MidiDevice>() }
    var selectedAudioId by remember { mutableIntStateOf(-1) }
    var selectedMidiId by remember { mutableIntStateOf(-1) }
    var bufferBursts by remember { mutableIntStateOf(3) }
    var latencyMs by remember { mutableFloatStateOf(18.0f) }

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
        scope.launch(Dispatchers.IO) {
            runCatching {
                Sf2LibraryManager.saveLibraryToDisk(context, snapshot)
            }
        }
    }

    fun indexLocalSoundFontsFromDisk(): Int {
        val sfDir = File(context.filesDir, "soundfonts")
        if (!sfDir.exists() || !sfDir.isDirectory) return 0
        val files = sfDir.listFiles { f -> f.isFile && f.name.endsWith(".sf2", ignoreCase = true) && f.length() > 0L }
            .orEmpty()
            .sortedBy { it.name.lowercase() }
        files.forEach { file ->
            localSfPathByLabel[file.name] = file.absolutePath
        }
        return files.size
    }

    fun updateFaderCount(newCount: Int) {
        val clamped = newCount.coerceIn(1, layers.size)
        visibleFaders = clamped
        prefs.edit().putInt("visible_faders", clamped).apply()
    }

    fun applyLayerToEngine(updatedLayer: LayerUiState, uriOverride: Uri? = null) {
        if (updatedLayer.index in layers.indices) {
            layers[updatedLayer.index] = updatedLayer
        }
        audioEngine.setLayerToneFx(
            layerIndex = updatedLayer.index,
            pan = updatedLayer.pan,
            brightness01 = updatedLayer.brightness01,
            bass01 = updatedLayer.bass01,
            mid01 = updatedLayer.mid01,
            treble01 = updatedLayer.treble01,
            reverb01 = updatedLayer.reverb01
        )
        scope.launch(Dispatchers.IO) {
            val label = updatedLayer.sfLabel.trim()
            val cachedLocalPath = updatedLayer.sfPath.trim().ifBlank {
                localSfPathByLabel[label].orEmpty()
            }
            val existingLocalFile = cachedLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }

            val layerWithLocal = if (existingLocalFile != null) {
                updatedLayer.copy(sfPath = existingLocalFile.absolutePath)
            } else {
                updatedLayer
            }

            val (loadedOk, localFile) = playback.loadLayerWithAutoRecovery(
                layer = layerWithLocal,
                uriOverride = uriOverride ?: sfUriByLabel[label],
                cachedUriByLabel = sfUriByLabel,
                folderUriString = externalFolderUriString
            )

            if (loadedOk && localFile != null) {
                val activePath = localFile.absolutePath
                if (label.isNotBlank()) {
                    localSfPathByLabel[label] = activePath
                }
                withContext(Dispatchers.Main) {
                    if (updatedLayer.index in layers.indices) {
                        layers[updatedLayer.index] = layers[updatedLayer.index].copy(
                            sfPath = activePath,
                            enabled = updatedLayer.enabled
                        )
                    }
                    lastMidiStatus = "P${updatedLayer.index + 1} OK (${localFile.length() / 1024} KB)"
                }
            } else if (label.isNotBlank()) {
                val hasFolder = !externalFolderUriString.isNullOrBlank()
                withContext(Dispatchers.Main) {
                    if (updatedLayer.index in layers.indices) {
                        layers[updatedLayer.index] = layers[updatedLayer.index].copy(enabled = false)
                    }
                    lastMidiStatus = if (!hasFolder) {
                        "Selecione a pasta .SF2 para importar $label"
                    } else {
                        "Falha ao ler $label"
                    }
                    Toast.makeText(
                        context,
                        if (!hasFolder) {
                            "Abra SETUPS e escolha a pasta .SF2 para salvar '$label' no app."
                        } else {
                            "Não foi possível carregar '$label'."
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val finalLayer = withContext(Dispatchers.Main) {
                if (updatedLayer.index in layers.indices) layers[updatedLayer.index] else updatedLayer
            }
            playback.applyLayerFxAndConfig(finalLayer)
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
            val updatedList = ScenesLibraryManager.saveOrUpdateScene(context, preset)
            withContext(Dispatchers.Main) {
                savedScenes.clear()
                savedScenes.addAll(updatedList)
                prefs.edit().putString("active_scene_name", cleanName).apply()
                lastMidiStatus = "Cena salva: $cleanName"
                Toast.makeText(context, "Cena '$cleanName' salva!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun applySceneByName(sceneName: String) {
        val cleanName = sceneName.trim()
        if (cleanName.isBlank()) return
        val preset = savedScenes.find { it.name.equals(cleanName, ignoreCase = true) }
        if (preset == null) {
            activeSceneName = cleanName
            prefs.edit().putString("active_scene_name", cleanName).apply()
            lastMidiStatus = "Cena selecionada: $cleanName"
            return
        }

        activeSceneName = preset.name
        updateFaderCount(preset.visibleFaders)
        masterVol = preset.masterVol.coerceIn(0f, 1f)
        audioEngine.setMasterVolume(if (muted) 0f else masterVol)
        prefs.edit()
            .putString("active_scene_name", preset.name)
            .putFloat("master_vol", masterVol)
            .apply()

        preset.layers.forEach { savedLayer ->
            if (savedLayer.index in layers.indices) {
                val restored = savedLayer.copy(
                    sfPath = savedLayer.sfPath.ifBlank {
                        localSfPathByLabel[savedLayer.sfLabel].orEmpty()
                    }
                )
                layers[savedLayer.index] = restored
                if (restored.sfLabel.isNotBlank() || restored.sfPath.isNotBlank()) {
                    applyLayerToEngine(restored, sfUriByLabel[restored.sfLabel])
                } else {
                    audioEngine.setLayerToneFx(
                        layerIndex = restored.index,
                        pan = restored.pan,
                        brightness01 = restored.brightness01,
                        bass01 = restored.bass01,
                        mid01 = restored.mid01,
                        treble01 = restored.treble01,
                        reverb01 = restored.reverb01
                    )
                    playback.applyLayerFxAndConfig(restored)
                }
            }
        }

        lastMidiStatus = "Cena carregada: ${preset.name}"
        Toast.makeText(context, "Cena '${preset.name}' carregada!", Toast.LENGTH_SHORT).show()
    }

    fun pressNote(note: Int, velocity: Float) {
        if (!pressedNotes.contains(note)) {
            pressedNotes.add(note)
        }
        playback.playNoteOnLayers(layers, note, velocity, muted)
    }

    fun releaseNote(note: Int) {
        pressedNotes.remove(note)
        playback.releaseNoteOnLayers(layers.size, note)
    }

    fun handleIncomingMidiControl(controlTag: String, normalizedValue: Float) {
        if (isListeningMidi && midiLearnKey != null) {
            val targetKey = midiLearnKey!!
            val targetTitle = midiLearnLabel ?: targetKey
            midiMap[targetKey] = controlTag
            saveMidiMapToPrefs()
            val confirmMsg = "Mapeado: $targetTitle -> $controlTag"
            lastMidiStatus = confirmMsg
            isListeningMidi = false
            midiLearnKey = null
            midiLearnLabel = null
            pendingConfirmTarget = null
            Toast.makeText(context, confirmMsg, Toast.LENGTH_SHORT).show()
            return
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
                    applyLayerToEngine(
                        current.copy(
                            volume01 = v,
                            enabled = if (v > 0.01f && current.sfLabel.isNotBlank()) true else current.enabled
                        )
                    )
                }
                "pan" -> {
                    val panVal = (normalizedValue.coerceIn(0f, 1f) * 2f) - 1f
                    applyLayerToEngine(current.copy(pan = panVal))
                }
                "tone" -> {
                    val toneVal = normalizedValue.coerceIn(0f, 1f)
                    applyLayerToEngine(current.copy(brightness01 = toneVal, treble01 = toneVal))
                }
                "bass" -> {
                    applyLayerToEngine(current.copy(bass01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mid" -> {
                    applyLayerToEngine(current.copy(mid01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "treble" -> {
                    applyLayerToEngine(current.copy(treble01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "reverb" -> {
                    applyLayerToEngine(current.copy(reverb01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mute" -> {
                    if (normalizedValue > 0.5f) {
                        applyLayerToEngine(current.copy(enabled = !current.enabled))
                    }
                }
                "solo" -> {
                    if (normalizedValue > 0.5f) {
                        layers.forEachIndexed { idx, l ->
                            applyLayerToEngine(l.copy(enabled = idx == slotIdx && l.sfLabel.isNotBlank()))
                        }
                    }
                }
                "preset" -> {
                    if (normalizedValue > 0.5f && timbreOptions.isNotEmpty()) {
                        val nextIdx = (timbreOptions.indexOfFirst {
                            it.presetName == current.presetName && it.sfLabel == current.sfLabel
                        } + 1) % timbreOptions.size
                        val chosen = timbreOptions[nextIdx]
                        val sfChanged = !current.sfLabel.equals(chosen.sfLabel, ignoreCase = true)
                        applyLayerToEngine(
                            current.copy(
                                enabled = true,
                                presetIndex = chosen.presetIndex,
                                presetName = chosen.presetName,
                                sfLabel = chosen.sfLabel,
                                sfPath = if (sfChanged) {
                                    localSfPathByLabel[chosen.sfLabel].orEmpty()
                                } else {
                                    current.sfPath
                                }
                            ),
                            sfUriByLabel[chosen.sfLabel]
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
                                val vel = msg[i + 2].toInt() and 0x7F
                                if (vel > 0) {
                                    val tag = "note_$note"
                                    mainHandler.post {
                                        if (isListeningMidi && midiLearnKey != null) {
                                            handleIncomingMidiControl(tag, 1f)
                                        }
                                    }
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0x80 -> {
                            if (i + 2 < end) i += 3 else break
                        }
                        0xC0, 0xD0 -> {
                            if (i + 1 < end) i += 2 else break
                        }
                        0xE0 -> {
                            if (i + 2 < end) i += 3 else break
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

    fun startMidiLearnFlow(key: String, label: String) {
        midiLearnKey = key
        midiLearnLabel = label
        isListeningMidi = true
        pendingConfirmTarget = null
        lastMidiStatus = "Aguardando sinal MIDI para $label..."
        openMidiInputsForListening()
    }

    fun requestDoubleClickMapConfirm(key: String, label: String) {
        pendingConfirmTarget = key to label
    }

    fun refreshMidiPortsList() {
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
        openMidiInputsForListening()
    }

    fun refreshAudioDevicesList() {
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
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Alto-falante do Celular"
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

        val audioOk = if (selectedAudioId > 0) {
            audioEngine.setAudioOutputConfig(selectedAudioId, bufferBursts) || audioEngine.startAudio()
        } else {
            audioEngine.startAudio()
        }
        audioMidiConfirmed = audioOk
        val nativeLatency = audioEngine.getEstimatedLatencyMs()
        if (nativeLatency > 0f) {
            latencyMs = nativeLatency
        }
        audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
                sfUriByLabel[entry.displayName] = entry.uri
                scanCurrentIndex = idx + 1
                scanCurrentFileName = "A guardar: ${entry.displayName}"

                val localFile = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.copyUriToLocalSf2(context, entry.uri, entry.displayName) }
                        .getOrNull()
                }
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    localSfPathByLabel[entry.displayName] = localFile.absolutePath
                    copiedCount++
                }

                val parsed = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.parseSf2Presets(context, entry) }
                        .getOrDefault(emptyList())
                }
                val newForFile = mutableListOf<TimbrePresetOption>()
                parsed.forEach { opt ->
                    val dedupKey = "${opt.sfLabel}|${opt.presetIndex}|${opt.presetName}"
                    if (existingKeys.add(dedupKey)) {
                        newForFile.add(opt)
                    }
                }
                if (newForFile.isNotEmpty()) {
                    timbreOptions.addAll(newForFile)
                }
            }

            persistLibrary()
            isScanningFolder = false
            scanCurrentFileName = ""
            lastMidiStatus = "Salvos no app: $copiedCount SF2 · ${timbreOptions.size} timbres"
            Toast.makeText(
                context,
                "Salvos no app: $copiedCount arquivos (${timbreOptions.size} timbres)",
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
            activeTab = 0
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
                        if (timbreOptions.none { it.sfLabel == opt.sfLabel && it.presetIndex == opt.presetIndex && it.presetName == opt.presetName }) {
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
                        applyLayerToEngine(updated, uri)
                    }
                }
                isImportingPreset = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            openedMidiDevices.values.forEach { dev ->
                runCatching { dev.close() }
            }
            openedMidiDevices.clear()
        }
    }

    LaunchedEffect(Unit) {
        loadMidiMapFromPrefs()
        val localCount = withContext(Dispatchers.IO) { indexLocalSoundFontsFromDisk() }
        val loadedScenes = withContext(Dispatchers.IO) {
            ScenesLibraryManager.loadScenes(context)
        }
        val savedItems = withContext(Dispatchers.IO) {
            runCatching { Sf2LibraryManager.loadLibraryFromDisk(context) }
                .getOrDefault(emptyList())
        }
        if (savedItems.isNotEmpty() && timbreOptions.isEmpty()) {
            timbreOptions.addAll(savedItems)
            lastMidiStatus = "Salvos no app: ${timbreOptions.size} timbres ($localCount SF2)"
        }

        if (loadedScenes.isNotEmpty()) {
            savedScenes.clear()
            savedScenes.addAll(loadedScenes)
            val prefScene = prefs.getString("active_scene_name", null)
            val initialScene = loadedScenes.find { it.name.equals(prefScene, ignoreCase = true) }
                ?: loadedScenes.first()
            activeSceneName = initialScene.name
        }

        refreshAudioDevicesList()
        val started = audioEngine.startAudio()
        audioEngine.setMasterVolume(if (muted) 0f else masterVol)
        if (savedItems.isEmpty()) {
            lastMidiStatus = if (started) "Áudio pronto · Salve .SF2 no app" else "Áudio inativo · Abra ÁUDIO & MIDI"
        }
        showStartupConfirm = true
    }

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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TM TIMBRES",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppCyan
            )

            listOf(0 to "FADERS", 2 to "PIANO", 1 to "SETUPS").forEach { (tabIdx, tabTitle) ->
                val active = activeTab == tabIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) AppCyan else AppWell)
                        .border(1.dp, if (active) AppCyan else AppBorder, RoundedCornerShape(6.dp))
                        .clickable { activeTab = tabIdx }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = tabTitle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (active) AppInk else AppText
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (showAudioMidi) AppCyan else AppWell)
                    .border(
                        1.dp,
                        if (audioMidiConfirmed) AppGreen else AppCyan,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable {
                        refreshAudioDevicesList()
                        showAudioMidi = true
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (audioMidiConfirmed) AppGreen else AppAmber)
                    )
                    Text(
                        text = if (audioMidiConfirmed) "ÁUDIO & MIDI OK" else "ÁUDIO & MIDI",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (showAudioMidi) AppInk else if (audioMidiConfirmed) AppGreen else AppCyan
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppWell)
                    .border(1.dp, AppBorder, RoundedCornerShape(6.dp))
                    .clickable { updateFaderCount(visibleFaders - 1) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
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
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppText
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppWell)
                    .border(1.dp, AppGreen, RoundedCornerShape(6.dp))
                    .clickable { updateFaderCount(visibleFaders + 1) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "+",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppGreen
                )
            }

            if (isListeningMidi) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppAmber)
                        .clickable {
                            isListeningMidi = false
                            midiLearnKey = null
                            midiLearnLabel = null
                            lastMidiStatus = "Mapeamento cancelado"
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "A MAPEAR: ${midiLearnLabel ?: ""} (TOCAR PARA CANCELAR)",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppInk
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
                            audioEngine.setSustain(sustain)
                        },
                        onMasterVolChange = { v ->
                            masterVol = v.coerceIn(0f, 1f)
                            audioEngine.setMasterVolume(if (muted) 0f else masterVol)
                        },
                        onMasterVolDone = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                            saveCurrentSceneSnapshot(activeSceneName)
                        },
                        onToggleMute = {
                            muted = !muted
                            prefs.edit().putBoolean("master_muted", muted).apply()
                            audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
                            requestDoubleClickMapConfirm(key, label)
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
                            latencyMs = bursts * 6.0f
                            audioMidiConfirmed = false
                            if (devId > 0) {
                                audioEngine.setAudioOutputConfig(devId, bursts)
                            }
                        }
                    )
                }

                2 -> {
                    ColorfulPianoStage(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        midiMap = midiMap,
                        pressedNotes = pressedNotes,
                        sustain = sustain,
                        onToggleSustain = {
                            sustain = !sustain
                            audioEngine.setSustain(sustain)
                        },
                        onLayerChanged = { updated ->
                            applyLayerToEngine(updated)
                        },
                        onOpenTimbreGallery = { slotIdx ->
                            sfSelectorSlot = slotIdx
                        },
                        onGoToFadersTab = {
                            activeTab = 0
                        },
                        onSaveAll = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                            saveMidiMapToPrefs()
                            saveCurrentSceneSnapshot(activeSceneName)
                            Toast.makeText(context, "Configuração e cena salvas!", Toast.LENGTH_SHORT).show()
                        },
                        onRequestMapTarget = { target ->
                            requestDoubleClickMapConfirm(target.key, target.title)
                        },
                        onPressNote = ::pressNote,
                        onReleaseNote = ::releaseNote
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "BIBLIOTECA DE TIMBRES (.SF2) · ${timbreOptions.size} SALVOS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppCyan
                        )

                        Text(
                            text = "Cenas salvas no disco: ${savedScenes.size}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AppAmber
                        )

                        Text(
                            text = "Armazenamento interno: ${File(context.filesDir, "soundfonts").absolutePath}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AppGreen
                        )

                        Text(
                            text = externalFolderUriString ?: "Nenhuma pasta externa selecionada ainda.",
                            fontSize = 11.sp,
                            color = AppMuted
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(AppGreen)
                                    .clickable { folderPickerLauncher.launch(null) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "IMPORTAR PASTA SF2",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AppInk
                                )
                            }

                            val savedUri = externalFolderUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            if (savedUri != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(AppWell)
                                        .border(1.dp, AppAmber, RoundedCornerShape(7.dp))
                                        .clickable {
                                            activeTab = 0
                                            startExternalFolderScan(savedUri)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "SINCRONIZAR PASTA",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = AppAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val confirmPair = pendingConfirmTarget
    if (confirmPair != null) {
        val (targetKey, targetTitle) = confirmPair
        val existingCc = midiMap[targetKey]
        Dialog(onDismissRequest = { pendingConfirmTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppTopBar)
                    .border(1.5.dp, AppAmber, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "MAPEAR CONTROLE MIDI",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppAmber
                )
                Text(
                    text = "Deseja mapear esta função MIDI?\nFunção: $targetTitle",
                    fontSize = 11.sp,
                    color = AppText
                )
                if (!existingCc.isNullOrBlank()) {
                    Text(
                        text = "Atual: $existingCc",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AppGreen
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppWell)
                            .border(1.dp, AppBorder, RoundedCornerShape(8.dp))
                            .clickable { pendingConfirmTarget = null }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppText
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppGreen)
                            .clickable {
                                pendingConfirmTarget = null
                                startMidiLearnFlow(targetKey, targetTitle)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MAPEAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppInk
                        )
                    }
                }
            }
        }
    }

    if (isListeningMidi && midiLearnKey != null) {
        val listeningTitle = midiLearnLabel ?: midiLearnKey.orEmpty()
        Dialog(onDismissRequest = {
            isListeningMidi = false
            midiLearnKey = null
            midiLearnLabel = null
            lastMidiStatus = "Mapeamento cancelado"
        }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppTopBar)
                    .border(1.5.dp, AppCyan, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "AGUARDANDO SINAL MIDI",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppCyan
                )
                Text(
                    text = "Mexa o fader, knob ou aperte o botão no seu teclado MIDI para:\n$listeningTitle",
                    fontSize = 11.sp,
                    color = AppText
                )
                Text(
                    text = "Assim que o sinal chegar, a janela fecha e confirma automaticamente.",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = AppGreen
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppWell)
                        .border(1.dp, AppRedSoft, RoundedCornerShape(8.dp))
                        .clickable {
                            isListeningMidi = false
                            midiLearnKey = null
                            midiLearnLabel = null
                            lastMidiStatus = "Mapeamento cancelado"
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CANCELAR",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppRedSoft
                    )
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
                latencyMs = bursts * 6.0f
                audioMidiConfirmed = false
                if (devId > 0) {
                    audioEngine.setAudioOutputConfig(devId, bursts)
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
                audioEngine.setMasterVolume(if (muted) 0f else masterVol)
                prefs.edit().putFloat("master_vol", masterVol).apply()
            },
            onToggleMute = {
                muted = !muted
                prefs.edit().putBoolean("master_muted", muted).apply()
                audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
        val savedUri = externalFolderUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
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
                sfSelectorSlot = null
                folderPickerLauncher.launch(null)
            },
            onRescanSfFolder = {
                if (savedUri != null) {
                    startExternalFolderScan(savedUri)
                } else {
                    sfSelectorSlot = null
                    folderPickerLauncher.launch(null)
                }
            },
            onSelectPreset = { option ->
                val sfChanged = !currentLayer.sfLabel.equals(option.sfLabel, ignoreCase = true)
                val updated = currentLayer.copy(
                    enabled = true,
                    presetIndex = option.presetIndex,
                    presetName = option.presetName,
                    sfLabel = option.sfLabel,
                    sfPath = if (sfChanged) {
                        localSfPathByLabel[option.sfLabel].orEmpty()
                    } else {
                        currentLayer.sfPath
                    }
                )
                applyLayerToEngine(updated, sfUriByLabel[option.sfLabel])
            },
            onDoubleSelectPreset = { option ->
                val sfChanged = !currentLayer.sfLabel.equals(option.sfLabel, ignoreCase = true)
                val updated = currentLayer.copy(
                    enabled = true,
                    presetIndex = option.presetIndex,
                    presetName = option.presetName,
                    sfLabel = option.sfLabel,
                    sfPath = if (sfChanged) {
                        localSfPathByLabel[option.sfLabel].orEmpty()
                    } else {
                        currentLayer.sfPath
                    }
                )
                applyLayerToEngine(updated, sfUriByLabel[option.sfLabel])
                sfSelectorSlot = null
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
