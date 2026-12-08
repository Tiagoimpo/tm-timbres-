package com.tmtimbres.app

import android.content.Context
import android.content.Intent
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class LayerUiState(
    val index: Int,
    val enabled: Boolean = false,
    val presetIndex: Int = 0,
    val minKey: Int = 0,
    val maxKey: Int = 127,
    val octaveOffset: Int = 0,
    val volume01: Float = 1.0f
)

class MainActivity : ComponentActivity() {

    private external fun nativeStartAudio(): Boolean
    private external fun nativeStopAudio()
    private external fun nativeLoadSoundFont(path: String): Boolean
    private external fun nativeGetPresetCount(): Int
    private external fun nativeGetPresetName(index: Int): String
    private external fun nativeNoteOn(key: Int, velocity: Float)
    private external fun nativeNoteOff(key: Int)
    private external fun nativeSetMainPreset(presetIndex: Int)
    private external fun nativeSetLayerConfig(
        layerIndex: Int,
        enabled: Boolean,
        presetIndex: Int,
        minKey: Int,
        maxKey: Int,
        octaveOffset: Int,
        volume01: Float
    )
    private external fun nativeSetPitchBend(pitchWheel14Bit: Int)
    private external fun nativeSetSustain(down: Boolean)
    private external fun nativeSetMasterGain(gain: Float)
    private external fun nativeAllNotesOff()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var midiManager: MidiManager? = null
    private var connectedDeviceCallback: MidiManager.DeviceCallback? = null
    private val connectedMidiNames = mutableStateListOf<String>()

    private var onIncomingMidiAction: ((String) -> Unit)? = null

    companion object {
        init {
            System.loadLibrary("tmtimbres")
        }

        private const val PREFS_NAME = "tm_timbres_prefs"
        private const val KEY_SF_PATH = "last_sf_path"
        private const val KEY_SF_NAME = "last_sf_name"
        private const val KEY_PRESET_IDX = "last_preset_idx"
        private const val KEY_CHORDS_TEXT = "chords_notepad_text"
        private const val KEY_LAYERS_STATE = "layers_state_v1"
        private const val KEY_MASTER_VOL = "master_volume_01"
        private const val KEY_BASE_OCTAVE = "base_octave"
        private const val KEY_MIDI_MAP = "midi_control_map_v1"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nativeStartAudio()
        setupMidiListener()

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedSfPath = prefs.getString(KEY_SF_PATH, null)
        val savedSfName = prefs.getString(KEY_SF_NAME, "Nenhum SoundFont (.sf2)") ?: "Nenhum SoundFont (.sf2)"
        val savedPresetIdx = prefs.getInt(KEY_PRESET_IDX, 0)
        val savedChords = prefs.getString(KEY_CHORDS_TEXT, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: ""
        val savedMasterVol = prefs.getFloat(KEY_MASTER_VOL, 0.85f).coerceIn(0f, 1f)
        val savedOctave = prefs.getInt(KEY_BASE_OCTAVE, 3).coerceIn(1, 6)
        val savedLayers = loadLayersFromPrefs(prefs, savedPresetIdx)
        val savedMidiMap = loadMidiMapFromPrefs(prefs)

        nativeSetMasterGain(savedMasterVol)
        savedLayers.forEach { layer ->
            nativeSetLayerConfig(
                layer.index,
                layer.enabled,
                layer.presetIndex,
                layer.minKey,
                layer.maxKey,
                layer.octaveOffset,
                layer.volume01
            )
        }

        setContent {
            TmTimbresApp(
                initialSfPath = savedSfPath,
                initialSfName = savedSfName,
                initialPresetIndex = savedPresetIdx,
                initialChordsText = savedChords,
                initialMasterVolume = savedMasterVol,
                initialOctave = savedOctave,
                initialLayers = savedLayers,
                initialMidiMap = savedMidiMap,
                midiDevices = connectedMidiNames,
                onRegisterMidiHandler = { handler -> onIncomingMidiAction = handler },
                onRefreshMidi = { refreshConnectedMidiDevices() },
                onPickSoundFont = { uri, onResult ->
                    importAndLoadSoundFont(uri, onResult)
                },
                onSelectPreset = { idx, sfPath, sfName ->
                    nativeSetMainPreset(idx)
                    prefs.edit()
                        .putInt(KEY_PRESET_IDX, idx)
                        .putString(KEY_SF_PATH, sfPath)
                        .putString(KEY_SF_NAME, sfName)
                        .apply()
                },
                onLayerChanged = { layer ->
                    nativeSetLayerConfig(
                        layer.index,
                        layer.enabled,
                        layer.presetIndex,
                        layer.minKey,
                        layer.maxKey,
                        layer.octaveOffset,
                        layer.volume01
                    )
                },
                onSaveAllConfig = { layersList, masterVol, octave, midiMap ->
                    saveLayersToPrefs(prefs, layersList)
                    saveMidiMapToPrefs(prefs, midiMap)
                    prefs.edit()
                        .putFloat(KEY_MASTER_VOL, masterVol)
                        .putInt(KEY_BASE_OCTAVE, octave)
                        .apply()
                },
                onNoteOn = { key, vel -> nativeNoteOn(key, vel) },
                onNoteOff = { key -> nativeNoteOff(key) },
                onPitchBend = { bend -> nativeSetPitchBend(bend) },
                onSustain = { down -> nativeSetSustain(down) },
                onMasterGain = { gain ->
                    nativeSetMasterGain(gain)
                    prefs.edit().putFloat(KEY_MASTER_VOL, gain.coerceIn(0f, 1f)).apply()
                },
                onAllNotesOff = { nativeAllNotesOff() },
                onSaveChords = { text ->
                    prefs.edit().putString(KEY_CHORDS_TEXT, text).apply()
                }
            )
        }
    }

    private fun loadMidiMapFromPrefs(prefs: android.content.SharedPreferences): MutableMap<String, String> {
        val map = mutableMapOf<String, String>()
        val raw = prefs.getString(KEY_MIDI_MAP, null) ?: return map
        raw.split(";").forEach { item ->
            val idx = item.indexOf("=")
            if (idx > 0) {
                val controlId = item.substring(0, idx)
                val midiCode = item.substring(idx + 1)
                if (controlId.isNotBlank() && midiCode.isNotBlank()) {
                    map[controlId] = midiCode
                }
            }
        }
        return map
    }

    private fun saveMidiMapToPrefs(prefs: android.content.SharedPreferences, map: Map<String, String>) {
        val serialized = map.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString(KEY_MIDI_MAP, serialized).apply()
    }

    private fun loadLayersFromPrefs(
        prefs: android.content.SharedPreferences,
        defaultPreset: Int
    ): List<LayerUiState> {
        val raw = prefs.getString(KEY_LAYERS_STATE, null)
        val baseList = MutableList(12) { idx ->
            LayerUiState(
                index = idx,
                enabled = (idx == 0),
                presetIndex = defaultPreset,
                minKey = 0,
                maxKey = 127,
                octaveOffset = 0,
                volume01 = 1.0f
            )
        }
        if (raw.isNullOrBlank()) return baseList

        raw.split(";").forEach { entry ->
            val parts = entry.split(",")
            if (parts.size >= 7) {
                val idx = parts[0].toIntOrNull() ?: return@forEach
                if (idx in 0 until 12) {
                    baseList[idx] = LayerUiState(
                        index = idx,
                        enabled = parts[1] == "1",
                        presetIndex = (parts[2].toIntOrNull() ?: defaultPreset).coerceAtLeast(0),
                        minKey = (parts[3].toIntOrNull() ?: 0).coerceIn(0, 127),
                        maxKey = (parts[4].toIntOrNull() ?: 127).coerceIn(0, 127),
                        octaveOffset = (parts[5].toIntOrNull() ?: 0).coerceIn(-3, 3),
                        volume01 = (parts[6].toFloatOrNull() ?: 1.0f).coerceIn(0f, 1f)
                    )
                }
            }
        }
        return baseList
    }

    private fun saveLayersToPrefs(
        prefs: android.content.SharedPreferences,
        layersList: List<LayerUiState>
    ) {
        val serialized = layersList.joinToString(";") { l ->
            val en = if (l.enabled) 1 else 0
            "${l.index},$en,${l.presetIndex},${l.minKey},${l.maxKey},${l.octaveOffset},${l.volume01}"
        }
        prefs.edit().putString(KEY_LAYERS_STATE, serialized).apply()
    }

    private fun importAndLoadSoundFont(
        uri: Uri,
        onResult: (Boolean, String, List<String>) -> Unit
    ) {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val displayName = queryDisplayName(uri) ?: "soundfont.sf2"
                    val sfDir = File(filesDir, "soundfonts").apply { mkdirs() }
                    val outFile = File(sfDir, displayName)
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: return@withContext Triple(false, displayName, emptyList<String>())

                    val ok = nativeLoadSoundFont(outFile.absolutePath)
                    if (!ok) {
                        return@withContext Triple(false, displayName, emptyList<String>())
                    }

                    val count = nativeGetPresetCount()
                    val names = (0 until count).map { i ->
                        nativeGetPresetName(i).ifBlank { "Timbre ${i + 1}" }
                    }
                    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_SF_PATH, outFile.absolutePath)
                        .putString(KEY_SF_NAME, displayName)
                        .apply()

                    Triple(true, displayName, names)
                } catch (_: Exception) {
                    Triple(false, "Erro ao carregar .sf2", emptyList())
                }
            }
            onResult(result.first, result.second, result.third)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun setupMidiListener() {
        val manager = getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
        midiManager = manager

        val callback = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) {
                openMidiDevice(device)
                refreshConnectedMidiDevices()
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                nativeAllNotesOff()
                refreshConnectedMidiDevices()
            }
        }
        connectedDeviceCallback = callback

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, { cmd ->
                mainHandler.post(cmd)
            }, callback)
        } else {
            @Suppress("DEPRECATION")
            manager.registerDeviceCallback(callback, mainHandler)
        }
        refreshConnectedMidiDevices()
    }

    private fun refreshConnectedMidiDevices() {
        val manager = midiManager ?: return
        mainHandler.post {
            connectedMidiNames.clear()
            @Suppress("DEPRECATION")
            val infos = manager.devices
            infos.forEach { info ->
                val label = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
                    ?: "Dispositivo MIDI #${info.id}"
                if (!connectedMidiNames.contains(label)) {
                    connectedMidiNames.add(label)
                }
                openMidiDevice(info)
            }
        }
    }

    private fun openMidiDevice(deviceInfo: MidiDeviceInfo) {
        val manager = midiManager ?: return
        manager.openDevice(deviceInfo, { device ->
            if (device == null) return@openDevice
            val portCount = deviceInfo.outputPortCount
            for (portIndex in 0 until portCount) {
                val outPort = device.openOutputPort(portIndex) ?: continue
                outPort.connect(object : android.media.midi.MidiReceiver() {
                    override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                        parseMidiBytes(msg, offset, count)
                    }
                })
            }
        }, mainHandler)
    }

    private fun dispatchMidiCode(code: String) {
        mainHandler.post {
            onIncomingMidiAction?.invoke(code)
        }
    }

    private fun parseMidiBytes(msg: ByteArray, offset: Int, count: Int) {
        var i = offset
        val end = offset + count
        while (i < end) {
            val statusByte = msg[i].toInt() and 0xFF
            if (statusByte >= 0xF8) {
                i += 1
                continue
            }
            val msgType = statusByte and 0xF0
            when (msgType) {
                0x90 -> {
                    if (i + 2 < end) {
                        val note = msg[i + 1].toInt() and 0x7F
                        val vel = msg[i + 2].toInt() and 0x7F
                        if (vel == 0) {
                            nativeNoteOff(note)
                        } else {
                            dispatchMidiCode("NOTE:$note")
                            nativeNoteOn(note, vel / 127f)
                        }
                    }
                    i += 3
                }
                0x80 -> {
                    if (i + 2 < end) {
                        val note = msg[i + 1].toInt() and 0x7F
                        nativeNoteOff(note)
                    }
                    i += 3
                }
                0xB0 -> {
                    if (i + 2 < end) {
                        val cc = msg[i + 1].toInt() and 0x7F
                        val val7 = msg[i + 2].toInt() and 0x7F
                        if (val7 >= 64) {
                            dispatchMidiCode("CC:$cc")
                        }
                        if (cc == 64) {
                            nativeSetSustain(val7 >= 64)
                        } else if (cc == 120 || cc == 123) {
                            nativeAllNotesOff()
                        }
                    }
                    i += 3
                }
                0xE0 -> {
                    if (i + 2 < end) {
                        val lsb = msg[i + 1].toInt() and 0x7F
                        val msb = msg[i + 2].toInt() and 0x7F
                        val bend14 = (msb shl 7) or lsb
                        nativeSetPitchBend(bend14)
                    }
                    i += 3
                }
                else -> i += 1
            }
        }
    }

    override fun onPause() {
        super.onPause()
        nativeAllNotesOff()
    }

    override fun onDestroy() {
        nativeAllNotesOff()
        connectedDeviceCallback?.let { cb ->
            midiManager?.unregisterDeviceCallback(cb)
        }
        nativeStopAudio()
        super.onDestroy()
    }
}

private fun midiToNoteName(midi: Int): String {
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val octave = (midi / 12) - 1
    val pitch = names[(midi % 12).coerceIn(0, 11)]
    return "$pitch$octave"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TmTimbresApp(
    initialSfPath: String?,
    initialSfName: String,
    initialPresetIndex: Int,
    initialChordsText: String,
    initialMasterVolume: Float,
    initialOctave: Int,
    initialLayers: List<LayerUiState>,
    initialMidiMap: Map<String, String>,
    midiDevices: List<String>,
    onRegisterMidiHandler: (((String) -> Unit)?) -> Unit,
    onRefreshMidi: () -> Unit,
    onPickSoundFont: (Uri, (Boolean, String, List<String>) -> Unit) -> Unit,
    onSelectPreset: (Int, String?, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onSaveAllConfig: (List<LayerUiState>, Float, Int, Map<String, String>) -> Unit,
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
    onPitchBend: (Int) -> Unit,
    onSustain: (Boolean) -> Unit,
    onMasterGain: (Float) -> Unit,
    onAllNotesOff: () -> Unit,
    onSaveChords: (String) -> Unit
) {
    val context = LocalContext.current

    var sfPath by remember { mutableStateOf(initialSfPath) }
    var sfName by remember { mutableStateOf(initialSfName) }
    var presets by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedPreset by remember { mutableIntStateOf(initialPresetIndex) }
    var isLoadingSf by remember { mutableStateOf(false) }

    var baseOctave by remember { mutableIntStateOf(initialOctave) }
    var sustainActive by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableFloatStateOf(initialMasterVolume) }
    var muted by remember { mutableStateOf(false) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            addAll(initialLayers.take(12))
            while (size < 12) {
                add(LayerUiState(index = size, enabled = (size == 0), presetIndex = initialPresetIndex))
            }
        }
    }

    val midiMap = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(initialMidiMap)
        }
    }

    var activeDialog by remember { mutableStateOf<String?>(null) }
    var configLayerIndex by remember { mutableIntStateOf(0) }
    var learningControlId by remember { mutableStateOf<String?>(null) }
    var learningControlLabel by remember { mutableStateOf("") }
    var manualCcInput by remember { mutableStateOf("74") }
    var chordsText by remember { mutableStateOf(initialChordsText) }
    var searchQuery by remember { mutableStateOf("") }

    fun persistNow() {
        onSaveAllConfig(layers.toList(), masterVolume, baseOctave, midiMap.toMap())
    }

    fun openMidiLearn(controlId: String, label: String) {
        learningControlId = controlId
        learningControlLabel = label
        val currentCode = midiMap[controlId]
        if (currentCode != null && currentCode.startsWith("CC:")) {
            manualCcInput = currentCode.removePrefix("CC:")
        }
        activeDialog = "midi_learn"
    }

    fun executeControlAction(controlId: String) {
        if (controlId.startsWith("slot_") && controlId.endsWith("_toggle")) {
            val idx = controlId.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (idx != null && idx in 0 until 12) {
                val layer = layers[idx]
                val nextState = !layer.enabled
                val updated = layer.copy(enabled = nextState)
                layers[idx] = updated
                onLayerChanged(updated)
                persistNow()
                if (!nextState) onAllNotesOff()
            }
            return
        }
        when (controlId) {
            "octave_down" -> {
                onAllNotesOff()
                baseOctave = (baseOctave - 1).coerceIn(1, 6)
                persistNow()
            }
            "octave_up" -> {
                onAllNotesOff()
                baseOctave = (baseOctave + 1).coerceIn(1, 6)
                persistNow()
            }
            "sustain" -> {
                sustainActive = !sustainActive
                onSustain(sustainActive)
            }
            "mute" -> {
                muted = !muted
                onMasterGain(if (muted) 0f else masterVolume)
                if (muted) onAllNotesOff()
            }
            "panic" -> {
                onAllNotesOff()
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterMidiHandler { code ->
            if (activeDialog == "midi_learn" && learningControlId != null) {
                val targetId = learningControlId!!
                midiMap[targetId] = code
                persistNow()
                Toast.makeText(context, "MIDI vinculado: $code", Toast.LENGTH_SHORT).show()
                activeDialog = null
                learningControlId = null
                return@onRegisterMidiHandler
            }
            val matchedControl = midiMap.entries.firstOrNull { it.value == code }?.key
            if (matchedControl != null) {
                executeControlAction(matchedControl)
            }
        }
        onDispose {
            onRegisterMidiHandler(null)
        }
    }

    val sfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isLoadingSf = true
            onPickSoundFont(uri) { ok, loadedName, loadedPresets ->
                isLoadingSf = false
                if (ok) {
                    sfName = loadedName
                    presets = loadedPresets
                    val validIdx = selectedPreset.coerceIn(0, (loadedPresets.size - 1).coerceAtLeast(0))
                    selectedPreset = validIdx
                    onSelectPreset(validIdx, sfPath, loadedName)
                    Toast.makeText(context, "SF2 carregado (${loadedPresets.size} timbres)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Falha ao ler o arquivo .sf2", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val darkColorScheme = darkColorScheme(
        primary = Color(0xFFFFB300),
        secondary = Color(0xFF29B6F6),
        background = Color(0xFF0B0E13),
        surface = Color(0xFF151A22),
        onPrimary = Color.Black,
        onBackground = Color.White,
        onSurface = Color.White
    )

    MaterialTheme(colorScheme = darkColorScheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "TM TIMBRES",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )

                Button(
                    onClick = { sfPickerLauncher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLoadingSf) "A carregar..." else "SF2", fontSize = 11.sp)
                }

                Text(
                    text = sfName,
                    color = Color(0xFFB0BEC5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        persistNow()
                        Toast.makeText(context, "Configuração dos 12 slots e MIDI salva!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Salvar", tint = Color(0xFFFFCA28), modifier = Modifier.size(18.dp))
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .combinedClickable(
                            onClick = { activeDialog = "audio_config" },
                            onLongClick = { openMidiLearn("mute", "Silenciar / Áudio") }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Áudio",
                        tint = if (muted) Color(0xFFFF5252) else Color(0xFF6
