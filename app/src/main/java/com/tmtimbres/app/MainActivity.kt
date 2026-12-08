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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
    val sfPath: String = "",
    val sfLabel: String = "",
    val presetIndex: Int = -1,
    val presetName: String = "",
    val minKey: Int = 0,
    val maxKey: Int = 127,
    val octaveOffset: Int = 0,
    val volume01: Float = 1.0f
)

data class SavedSfItem(
    val category: String,
    val name: String,
    val path: String
)

data class RecordedEvent(
    val timeMs: Long,
    val isNoteOn: Boolean,
    val key: Int,
    val velocity: Float
)

data class DawTrackState(
    val id: Int,
    val name: String,
    val armed: Boolean = false,
    val muted: Boolean = false,
    val events: List<RecordedEvent> = emptyList()
)

data class LayerSfLoadResult(
    val ok: Boolean,
    val path: String,
    val label: String,
    val presets: List<String>
)

class MainActivity : ComponentActivity() {

    private external fun nativeStartAudio(): Boolean
    private external fun nativeStopAudio()
    private external fun nativeLoadLayerSoundFont(layerIndex: Int, path: String): Boolean
    private external fun nativeGetLayerPresetCount(layerIndex: Int): Int
    private external fun nativeGetLayerPresetName(layerIndex: Int, presetIndex: Int): String
    private external fun nativeNoteOn(key: Int, velocity: Float)
    private external fun nativeNoteOff(key: Int)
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
        private const val KEY_CHORDS_TEXT = "chords_notepad_text"
        private const val KEY_LAYERS_STATE = "layers_state_v3"
        private const val KEY_MASTER_VOL = "master_volume_01"
        private const val KEY_BASE_OCTAVE = "base_octave"
        private const val KEY_MIDI_MAP = "midi_control_map_v1"
        private val SF_CATEGORIES = listOf("pianos", "strings", "pad", "outros")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nativeStartAudio()
        setupMidiListener()
        ensureSfFoldersExist()

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedChords = prefs.getString(KEY_CHORDS_TEXT, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: ""
        val savedMasterVol = prefs.getFloat(KEY_MASTER_VOL, 0.85f).coerceIn(0f, 1f)
        val savedOctave = prefs.getInt(KEY_BASE_OCTAVE, 3).coerceIn(1, 6)
        val savedLayers = loadLayersFromPrefs(prefs)
        val savedMidiMap = loadMidiMapFromPrefs(prefs)

        nativeSetMasterGain(savedMasterVol)
        savedLayers.forEach { layer ->
            if (layer.sfPath.isNotBlank() && File(layer.sfPath).exists()) {
                nativeLoadLayerSoundFont(layer.index, layer.sfPath)
            }
            nativeSetLayerConfig(
                layer.index,
                layer.enabled,
                layer.presetIndex.coerceAtLeast(0),
                layer.minKey,
                layer.maxKey,
                layer.octaveOffset,
                layer.volume01
            )
        }

        setContent {
            TmTimbresApp(
                initialChordsText = savedChords,
                initialMasterVolume = savedMasterVol,
                initialOctave = savedOctave,
                initialLayers = savedLayers,
                initialMidiMap = savedMidiMap,
                midiDevices = connectedMidiNames,
                onListSavedSoundFonts = { listSavedSoundFonts() },
                onLoadLayerSfPath = { layerIdx, path, label, onResult ->
                    loadSoundFontForLayer(layerIdx, path, label, onResult)
                },
                onRegisterMidiHandler = { handler -> onIncomingMidiAction = handler },
                onRefreshMidi = { refreshConnectedMidiDevices() },
                onPickSoundFontForLayer = { layerIdx, uri, onResult ->
                    importAndLoadSoundFontForLayer(layerIdx, uri, onResult)
                },
                onLayerChanged = { layer ->
                    nativeSetLayerConfig(
                        layer.index,
                        layer.enabled,
                        layer.presetIndex.coerceAtLeast(0),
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

    private fun ensureSfFoldersExist() {
        val baseDir = File(filesDir, "soundfonts")
        SF_CATEGORIES.forEach { cat ->
            File(baseDir, cat).mkdirs()
        }
    }

    private fun detectCategoryFromName(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.contains("piano") || lower.contains("rhodes") || lower.contains("upright") || lower.contains("grand") -> "pianos"
            lower.contains("string") || lower.contains("viol") || lower.contains("cello") || lower.contains("orch") -> "strings"
            lower.contains("pad") || lower.contains("ambient") || lower.contains("synth") || lower.contains("choir") -> "pad"
            else -> "outros"
        }
    }

    private fun listSavedSoundFonts(): List<SavedSfItem> {
        ensureSfFoldersExist()
        val baseDir = File(filesDir, "soundfonts")
        val items = mutableListOf<SavedSfItem>()
        SF_CATEGORIES.forEach { cat ->
            val catDir = File(baseDir, cat)
            catDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }?.forEach { file ->
                items.add(SavedSfItem(category = cat, name = file.name, path = file.absolutePath))
            }
        }
        return items
    }

    private fun loadSoundFontForLayer(
        layerIndex: Int,
        path: String,
        label: String,
        onResult: (LayerSfLoadResult) -> Unit
    ) {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val ok = nativeLoadLayerSoundFont(layerIndex, path)
                    if (!ok) {
                        return@withContext LayerSfLoadResult(false, path, label, emptyList())
                    }
                    val count = nativeGetLayerPresetCount(layerIndex)
                    val names = (0 until count).map { i ->
                        nativeGetLayerPresetName(layerIndex, i).ifBlank { "Timbre ${i + 1}" }
                    }
                    LayerSfLoadResult(true, path, label, names)
                } catch (_: Exception) {
                    LayerSfLoadResult(false, path, label, emptyList())
                }
            }
            onResult(result)
        }
    }

    private fun importAndLoadSoundFontForLayer(
        layerIndex: Int,
        uri: Uri,
        onResult: (LayerSfLoadResult) -> Unit
    ) {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    ensureSfFoldersExist()
                    val displayName = queryDisplayName(uri) ?: "soundfont.sf2"
                    val category = detectCategoryFromName(displayName)
                    val sfDir = File(filesDir, "soundfonts/$category").apply { mkdirs() }
                    val outFile = File(sfDir, displayName)
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: return@withContext LayerSfLoadResult(false, "", displayName, emptyList())

                    val ok = nativeLoadLayerSoundFont(layerIndex, outFile.absolutePath)
                    if (!ok) {
                        return@withContext LayerSfLoadResult(false, outFile.absolutePath, displayName, emptyList())
                    }

                    val count = nativeGetLayerPresetCount(layerIndex)
                    val names = (0 until count).map { i ->
                        nativeGetLayerPresetName(layerIndex, i).ifBlank { "Timbre ${i + 1}" }
                    }
                    LayerSfLoadResult(true, outFile.absolutePath, "$category/$displayName", names)
                } catch (_: Exception) {
                    LayerSfLoadResult(false, "", "Erro ao carregar .sf2", emptyList())
                }
            }
            onResult(result)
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

    private fun loadLayersFromPrefs(prefs: android.content.SharedPreferences): List<LayerUiState> {
        val raw = prefs.getString(KEY_LAYERS_STATE, null)
        val baseList = MutableList(12) { idx ->
            LayerUiState(
                index = idx,
                enabled = false,
                sfPath = "",
                sfLabel = "",
                presetIndex = -1,
                presetName = "",
                minKey = 0,
                maxKey = 127,
                octaveOffset = 0,
                volume01 = 1.0f
            )
        }
        if (raw.isNullOrBlank()) return baseList

        raw.split("|").forEach { entry ->
            val parts = entry.split("~~")
            if (parts.size >= 9) {
                val idx = parts[0].toIntOrNull() ?: return@forEach
                if (idx in 0 until 12) {
                    val pIdx = parts[4].toIntOrNull() ?: -1
                    baseList[idx] = LayerUiState(
                        index = idx,
                        enabled = parts[1] == "1",
                        sfPath = parts[2],
                        sfLabel = parts[3],
                        presetIndex = if (pIdx >= 0) pIdx else -1,
                        presetName = parts[5],
                        minKey = (parts[6].toIntOrNull() ?: 0).coerceIn(0, 127),
                        maxKey = (parts[7].toIntOrNull() ?: 127).coerceIn(0, 127),
                        octaveOffset = (parts[8].toIntOrNull() ?: 0).coerceIn(-3, 3),
                        volume01 = (parts.getOrNull(9)?.toFloatOrNull() ?: 1.0f).coerceIn(0f, 1f)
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
        val serialized = layersList.joinToString("|") { l ->
            val en = if (l.enabled) 1 else 0
            listOf(
                l.index,
                en,
                l.sfPath.replace("|", "").replace("~~", ""),
                l.sfLabel.replace("|", "").replace("~~", ""),
                l.presetIndex,
                l.presetName.replace("|", "").replace("~~", ""),
                l.minKey,
                l.maxKey,
                l.octaveOffset,
                l.volume01
            ).joinToString("~~")
        }
        prefs.edit().putString(KEY_LAYERS_STATE, serialized).apply()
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

@Composable
private fun VerticalChannelFader(
    value: Float,
    active: Boolean,
    onValueChange: (Float) -> Unit,
    onDragFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .pointerInput(active) {
                detectVerticalDragGestures(
                    onDragEnd = { onDragFinished() },
                    onDragCancel = { onDragFinished() }
                ) { change, dragAmount ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val delta = -dragAmount / h
                    onValueChange((value + delta).coerceIn(0f, 1f))
                }
            }
            .clickable {
                onValueChange(if (value > 0.05f) 0f else 1f)
                onDragFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        val trackHeight = maxHeight
        val thumbHeight = 16.dp
        val usableTravel = (trackHeight - thumbHeight).coerceAtLeast(1.dp)
        val thumbTop = usableTravel * (1f - value.coerceIn(0f, 1f))

        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(Color(0xFF0C1017), RoundedCornerShape(3.dp))
                .border(0.5.dp, Color(0xFF283447), RoundedCornerShape(3.dp))
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(5.dp)
                .fillMaxHeight(value.coerceIn(0f, 1f))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (active) Color(0xFFFFD54F) else Color(0xFF607D8B),
                            if (active) Color(0xFFFF8F00) else Color(0xFF37474F)
                        )
                    ),
                    RoundedCornerShape(3.dp)
                )
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = thumbTop)
                .width(30.dp)
                .height(thumbHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (active) Color(0xFFFFE082) else Color(0xFFCFD8DC),
                            if (active) Color(0xFFFFA000) else Color(0xFF78909C)
                        )
                    ),
                    RoundedCornerShape(4.dp)
                )
                .border(1.dp, Color(0xFF090C10), RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun MiniLevelMeter(
    level: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val clamped = if (active) level.coerceIn(0f, 1f) else 0f
    val bars = 6
    val litBars = (clamped * bars).toInt().coerceIn(0, bars)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for (i in (bars - 1) downTo 0) {
            val isLit = i < litBars
            val color = when {
                !isLit -> Color(0xFF1D2532)
                i >= 4 -> Color(0xFFEF5350)
                i >= 2 -> Color(0xFFFFCA28)
                else -> Color(0xFF66BB6A)
            }
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(3.dp)
                    .background(color, RoundedCornerShape(1.dp))
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TmTimbresApp(
    initialChordsText: String,
    initialMasterVolume: Float,
    initialOctave: Int,
    initialLayers: List<LayerUiState>,
    initialMidiMap: Map<String, String>,
    midiDevices: List<String>,
    onListSavedSoundFonts: () -> List<SavedSfItem>,
    onLoadLayerSfPath: (Int, String, String, (LayerSfLoadResult) -> Unit) -> Unit,
    onRegisterMidiHandler: (((String) -> Unit)?) -> Unit,
    onRefreshMidi: () -> Unit,
    onPickSoundFontForLayer: (Int, Uri, (LayerSfLoadResult) -> Unit) -> Unit,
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

    var selectedTab by remember { mutableIntStateOf(0) }
    var isLoadingSf by remember { mutableStateOf(false) }
    var savedSfItems by remember { mutableStateOf(onListSavedSoundFonts()) }

    var baseOctave by remember { mutableIntStateOf(initialOctave) }
    var sustainActive by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableFloatStateOf(initialMasterVolume) }
    var muted by remember { mutableStateOf(false) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            addAll(initialLayers.take(12))
            while (size < 12) {
                add(LayerUiState(index = size, enabled = false, presetIndex = -1))
            }
        }
    }

    val layerPresetsCache = remember {
        mutableStateMapOf<Int, List<String>>()
    }

    val midiMap = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(initialMidiMap)
        }
    }

    val dawTracks = remember {
        mutableStateListOf(
            DawTrackState(1, "Pista 1", armed = true),
            DawTrackState(2, "Pista 2"),
            DawTrackState(3, "Pista 3"),
            DawTrackState(4, "Pista 4")
        )
    }
    var isRecording by remember { mutableStateOf(false) }
    var isPlayingDaw by remember { mutableStateOf(false) }
    var recordStartMs by remember { mutableLongStateOf(0L) }
    val dawHandler = remember { Handler(Looper.getMainLooper()) }

    fun stopDawPlayback() {
        dawHandler.removeCallbacksAndMessages(null)
        isPlayingDaw = false
        onAllNotesOff()
    }

    fun startDawPlayback() {
        stopDawPlayback()
        isPlayingDaw = true
        var maxTime = 0L
        dawTracks.filter { !it.muted }.forEach { track ->
            track.events.forEach { ev ->
                if (ev.timeMs > maxTime) maxTime = ev.timeMs
                dawHandler.postDelayed({
                    if (!isPlayingDaw) return@postDelayed
                    if (ev.isNoteOn) {
                        onNoteOn(ev.key, ev.velocity)
                    } else {
                        onNoteOff(ev.key)
                    }
                }, ev.timeMs)
            }
        }
        dawHandler.postDelayed({
            if (isPlayingDaw) {
                isPlayingDaw = false
                onAllNotesOff()
            }
        }, maxTime + 250L)
    }

    val pressedKeys = remember { mutableStateListOf<Int>() }

    fun triggerNoteOn(key: Int, vel: Float) {
        val clampedVel = vel.coerceIn(0.25f, 1.0f)
        if (!pressedKeys.contains(key)) {
            pressedKeys.add(key)
        }
        onNoteOn(key, clampedVel)
        if (isRecording) {
            val elapsed = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(0L)
            for (i in dawTracks.indices) {
                if (dawTracks[i].armed) {
                    dawTracks[i] = dawTracks[i].copy(
                        events = dawTracks[i].events + RecordedEvent(elapsed, true, key, clampedVel)
                    )
                }
            }
        }
    }

    fun triggerNoteOff(key: Int) {
        pressedKeys.remove(key)
        onNoteOff(key)
        if (isRecording) {
            val elapsed = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(0L)
            for (i in dawTracks.indices) {
                if (dawTracks[i].armed) {
                    dawTracks[i] = dawTracks[i].copy(
                        events = dawTracks[i].events + RecordedEvent(elapsed, false, key, 0f)
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dawHandler.removeCallbacksAndMessages(null)
            onAllNotesOff()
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

    fun onSfLoadedForTargetLayer(targetIdx: Int, res: LayerSfLoadResult) {
        isLoadingSf = false
        if (!res.ok) {
            Toast.makeText(context, "Falha ao carregar o ficheiro .sf2", Toast.LENGTH_SHORT).show()
            return
        }
        savedSfItems = onListSavedSoundFonts()
        layerPresetsCache[targetIdx] = res.presets
        val firstName = res.presets.firstOrNull() ?: "Timbre 1"
        val updated = layers[targetIdx].copy(
            sfPath = res.path,
            sfLabel = res.label,
            presetIndex = 0,
            presetName = firstName,
            enabled = true
        )
        layers[targetIdx] = updated
        onLayerChanged(updated)
        persistNow()
        Toast.makeText(context, "Slot ${targetIdx + 1}: $firstName", Toast.LENGTH_SHORT).show()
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
                pressedKeys.clear()
                onAllNotesOff()
                baseOctave = (baseOctave - 1).coerceIn(1, 6)
                persistNow()
            }
            "octave_up" -> {
                pressedKeys.clear()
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
                if (muted) {
                    pressedKeys.clear()
                    onAllNotesOff()
                }
            }
            "panic" -> {
                pressedKeys.clear()
                stopDawPlayback()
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
            val targetIdx = configLayerIndex
            isLoadingSf = true
            onPickSoundFontForLayer(targetIdx, uri) { res ->
                onSfLoadedForTargetLayer(targetIdx, res)
            }
        }
    }

    val darkColorScheme = darkColorScheme(
        primary = Color(0xFFFFB300),
        secondary = Color(0xFF29B6F6),
        background = Color(0xFF090C10),
        surface = Color(0xFF131821),
        onPrimary = Color.Black,
        onBackground = Color.White,
        onSurface = Color.White
    )

    MaterialTheme(colorScheme = darkColorScheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0C1016), Color(0xFF07090D))
                    )
                )
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141A24), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(10.dp))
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

                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Ao Vivo", fontSize = 11.sp) }
                )

                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("DAW", fontSize = 11.sp) }
                )

                Text(
                    text = "12 Slots Independentes",
                    color = Color(0xFFB0BEC5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )

                FilledTonalButton(
                    onClick = {
                        persistNow()
                        Toast.makeText(context, "Configuração salva!", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Salvar", fontSize = 11.sp)
                }

                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .background(
                            if (muted) Color(0xFFB71C1C) else Color(0xFF222E42),
                            RoundedCornerShape(8.dp)
                        )
                        .combinedClickable(
                            onClick = { activeDialog = "audio_config" },
                            onLongClick = { openMidiLearn("mute", "Áudio / Silenciar") }
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (muted) "MUDO" else "Áudio",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                FilledTonalButton(
                    onClick = {
                        onRefreshMidi()
                        activeDialog = "midi_config"
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("MIDI", fontSize = 11.sp)
                }

                FilledTonalButton(
                    onClick = { activeDialog = "chords" },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Cifras", fontSize = 11.sp)
                }

                IconButton(
                    onClick = { activeDialog = "web_yt" },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Pesquisar", modifier = Modifier.size(16.dp))
                }
            }

            if (selectedTab == 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141A24), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (!isRecording) {
                                stopDawPlayback()
                                recordStartMs = System.currentTimeMillis()
                                isRecording = true
                                Toast.makeText(context, "A gravar nas pistas armadas...", Toast.LENGTH_SHORT).show()
                            } else {
                                isRecording = false
                                onAllNotesOff()
                                Toast.makeText(context, "Gravação pausada", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) Color(0xFFD32F2F) else Color(0xFF283548),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (isRecording) "A GRAVAR" else "REC", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            if (isPlayingDaw) {
                                stopDawPlayback()
                            } else {
                                isRecording = false
                                startDawPlayback()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPlayingDaw) Color(0xFFFFB300) else Color(0xFF2E7D32),
                            contentColor = if (isPlayingDaw) Color.Black else Color.White
                        ),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (isPlayingDaw) "PARAR" else "PLAY", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            stopDawPlayback()
                            isRecording = false
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("STOP", fontSize = 11.sp)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dawTracks.forEachIndexed { tIdx, track ->
                            Row(
                                modifier = Modifier
                                    .background(Color(0xFF0E131B), RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (track.armed) 1.5.dp else 1.dp,
                                        color = if (track.armed) Color(0xFFEF5350) else Color(0xFF242E3E),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(track.name, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("${track.events.size / 2}n", fontSize = 10.sp, color = Color(0xFF90A4AE))
                                Box(
                                    modifier = Modifier
                                        .clickable { dawTracks[tIdx] = track.copy(armed = !track.armed) }
                                        .background(
                                            if (track.armed) Color(0xFF8E2424) else Color(0xFF1E2736),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) { Text("ARM", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            val nextMute = !track.muted
                                            dawTracks[tIdx] = track.copy(muted = nextMute)
                                            if (nextMute) onAllNotesOff()
                                        }
                                        .background(
                                            if (track.muted) Color(0xFF455A64) else Color(0xFF1E2736),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) { Text(if (track.muted) "MUD" else "SOM", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }

            val startMidi = (baseOctave + 1) * 12
            val miniWhiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11)
            val miniBlackSpecs = listOf(
                0 to 1,
                1 to 3,
                3 to 6,
                4 to 8,
                5 to 10
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(126.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF131821), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(12.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(Color(0xFF222C3D), RoundedCornerShape(7.dp))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_down") },
                                        onLongClick = { openMidiLearn("octave_down", "Oitava -") }
                                    ),
                                contentAlignment = Alignment.Center
                            ) { Text("-", fontWeight = FontWeight.Bold, fontSize = 13.sp) }

                            Text("OCT: $baseOctave", fontSize = 11.sp, fontWeight = FontWeight.Bold)

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(Color(0xFF222C3D), RoundedCornerShape(7.dp))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_up") },
                                        onLongClick = { openMidiLearn("octave_up", "Oitava +") }
                                    ),
                                contentAlignment = Alignment.Center
                            ) { Text("+", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(
                                    if (sustainActive) Color(0xFFFFB300) else Color(0xFF1E2634),
                                    RoundedCornerShape(7.dp)
                                )
                                .border(
                                    1.dp,
                                    if (sustainActive) Color(0xFFFFE082) else Color(0xFF334155),
                                    RoundedCornerShape(7.dp)
                                )
                                .combinedClickable(
                                    onClick = { executeControlAction("sustain") },
                                    onLongClick = { openMidiLearn("sustain", "Sustain") }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "SUSTAIN",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (sustainActive) Color.Black else Color.White
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPitchBend(4096) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                            ) { Text("PB-", fontSize = 9.sp) }
                            OutlinedButton(
                                onClick = { onPitchBend(8192) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                            ) { Text("0", fontSize = 9.sp) }
                            OutlinedButton(
                                onClick = { onPitchBend(12288) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                            ) { Text("PB+", fontSize = 9.sp) }
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(94.dp)
                            .background(Color(0xFF06080B), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF2B3648), RoundedCornerShape(8.dp))
                            .padding(2.dp)
                    ) {
                        val wCount = miniWhiteOffsets.size
                        val wWidth = maxWidth / wCount
                        val bWidth = wWidth * 0.62f
                        val bHeight = maxHeight * 0.58f

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            miniWhiteOffsets.forEach { offset ->
                                val midiNote = (startMidi + offset).coerceIn(0, 127)
                                val isPressed = pressedKeys.contains(midiNote)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            if (isPressed) {
                                                Brush.verticalGradient(listOf(Color(0xFFFFCA28), Color(0xFFFF8F00)))
                                            } else {
                                                Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFDDE3EC)))
                                            },
                                            RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                                        )
                                        .border(
                                            width = 0.6.dp,
                                            color = Color(0xFF94A3B8),
                                            shape = RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                                        )
                                        .pointerInput(midiNote) {
                                            detectTapGestures(
                                                onPress = { pressOffset ->
                                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                                    val ratio = (pressOffset.y / h).coerceIn(0f, 1f)
                                                    val vel = 0.42f + (ratio * 0.58f)
                                                    triggerNoteOn(midiNote, vel)
                                                    try {
                                                        tryAwaitRelease()
                                                    } finally {
                                                        triggerNoteOff(midiNote)
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Text(
                                        text = midiToNoteName(midiNote),
                                        color = if (isPressed) Color.Black else Color(0xFF334155),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }
                            }
                        }

                        miniBlackSpecs.forEach { (wIdx, bOffset) ->
                            val midiNote = (startMidi + bOffset).coerceIn(0, 127)
                            val isPressed = pressedKeys.contains(midiNote)
                            val leftPos = (wWidth * (wIdx + 1)) - (bWidth / 2f)
                            Box(
                                modifier = Modifier
                                    .offset(x = leftPos, y = 0.dp)
                                    .width(bWidth)
                                    .height(bHeight)
                                    .zIndex(3f)
                                    .background(
                                        if (isPressed) {
                                            Brush.verticalGradient(listOf(Color(0xFFFFA726), Color(0xFFE65100)))
                                        } else {
                                            Brush.verticalGradient(listOf(Color(0xFF232A36), Color(0xFF0C0F14)))
                                        },
                                        RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                                    )
                                    .border(
                                        width = 0.6.dp,
                                        color = if (isPressed) Color(0xFFFFE082) else Color(0xFF374151),
                                        shape = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                                    )
                                    .pointerInput(midiNote) {
                                        detectTapGestures(
                                            onPress = { pressOffset ->
                                                val h = size.height.toFloat().coerceAtLeast(1f)
                                                val ratio = (pressOffset.y / h).coerceIn(0f, 1f)
                                                val vel = 0.48f + (ratio * 0.52f)
                                                triggerNoteOn(midiNote, vel)
                                                try {
                                                    tryAwaitRelease()
                                                } finally {
                                                    triggerNoteOff(midiNote)
                                                }
                                            }
                                        )
                                    }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    layers.forEachIndexed { idx, layer ->
                        val presetLabel = if (layer.presetName.isNotBlank()) {
                            layer.presetName
                        } else {
                            "+ Add Timbre"
                        }
                        val controlId = "slot_${idx + 1}_toggle"
                        val mappedMidi = midiMap[controlId]

                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.verticalGradient(
                                        if (layer.enabled) {
                                            listOf(Color(0xFF1A2230), Color(0xFF10151E))
                                        } else {
                                            listOf(Color(0xFF12161F), Color(0xFF0B0E14))
                                        }
                                    ),
                                    RoundedCornerShape(12.dp)
                                )
                                .border(
                                    width = if (layer.enabled) 1.5.dp else 1.dp,
                                    color = if (layer.enabled) Color(0xFFFFB300) else Color(0xFF232C3B),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Slot ${idx + 1}${if (mappedMidi != null) " *" else ""}",
                                        color = if (layer.enabled) Color(0xFFFFCA28) else Color(0xFF90A4AE),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    IconButton(
                                        onClick = {
                                            configLayerIndex = idx
                                            activeDialog = "slot_config"
                                        },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Config Timbre",
                                            tint = Color(0xFFB0BEC5),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp)
                                        .background(
                                            if (layer.enabled) Color(0xFF2E7D32) else Color(0xFF26323E),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .combinedClickable(
                                            onClick = { executeControlAction(controlId) },
                                            onLongClick = { openMidiLearn(controlId, "Slot ${idx + 1} LIGADO/DESLIG.") }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (layer.enabled) "LIGADO" else "DESLIG.",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        savedSfItems = onListSavedSoundFonts()
                                        configLayerIndex = idx
                                        if (layer.sfPath.isNotBlank() && layerPresetsCache[idx] == null) {
                                            onLoadLayerSfPath(idx, layer.sfPath, layer.sfLabel) { res ->
                                                if (res.ok) layerPresetsCache[idx] = res.presets
                                            }
                                        }
                                        activeDialog = "pick_layer_preset"
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                ) {
                                    if (layer.presetName.isBlank()) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(2.dp))
                                    }
                                    Text(
                                        text = presetLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Text(
                                text = "${(layer.volume01 * 100).toInt()}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (layer.enabled) Color(0xFFFFCA28) else Color(0xFF78909C)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VerticalChannelFader(
                                    value = layer.volume01,
                                    active = layer.enabled,
                                    onValueChange = { vol ->
                                        val updated = layer.copy(volume01 = vol, enabled = true)
                                        layers[idx] = updated
                                        onLayerChanged(updated)
                                    },
                                    onDragFinished = { persistNow() },
                                    modifier = Modifier
                                        .width(44.dp)
                                        .fillMaxHeight()
                                )

                                Spacer(Modifier.width(4.dp))

                                MiniLevelMeter(
                                    level = layer.volume01 * (if (pressedKeys.isNotEmpty()) 1f else 0.55f),
                                    active = layer.enabled,
                                    modifier = Modifier.height(34.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(Color(0xFF1D2635), RoundedCornerShape(6.dp))
                                        .border(0.6.dp, Color(0xFF334155), RoundedCornerShape(6.dp))
                                        .clickable {
                                            val nextOct = (layer.octaveOffset - 1).coerceIn(-3, 3)
                                            val updated = layer.copy(octaveOffset = nextOct, enabled = true)
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                            persistNow()
                                        },
                                    contentAlignment = Alignment.Center
                                ) { Text("-1", fontSize = 9.sp, fontWeight = FontWeight.Bold) }

                                Text(
                                    text = "OCT ${if (layer.octaveOffset >= 0) "+${layer.octaveOffset}" else "${layer.octaveOffset}"}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB0BEC5)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(Color(0xFF1D2635), RoundedCornerShape(6.dp))
                                        .border(0.6.dp, Color(0xFF334155), RoundedCornerShape(6.dp))
                                        .clickable {
                                            val nextOct = (layer.octaveOffset + 1).coerceIn(-3, 3)
                                            val updated = layer.copy(octaveOffset = nextOct, enabled = true)
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                            persistNow()
                                        },
                                    contentAlignment = Alignment.Center
                                ) { Text("+1", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }

        if (activeDialog == "midi_learn" && learningControlId != null) {
            val targetId = learningControlId!!
            AlertDialog(
                onDismissRequest = {
                    activeDialog = null
                    learningControlId = null
                },
                title = { Text("Controlar via MIDI — $learningControlLabel") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Prima um botão/pad no seu controlador MIDI agora para capturar automaticamente, ou indique um número CC abaixo:",
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Atual: ${midiMap[targetId] ?: "Nenhum"}",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFCA28)
                        )
                        OutlinedTextField(
                            value = manualCcInput,
                            onValueChange = { manualCcInput = it.filter { ch -> ch.isDigit() } },
                            singleLine = true,
                            label = { Text("Número CC (0-127)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (midiMap.containsKey(targetId)) {
                            TextButton(onClick = {
                                midiMap.remove(targetId)
                                persistNow()
                                activeDialog = null
                                learningControlId = null
                            }) { Text("Remover") }
                        }
                        Button(onClick = {
                            val ccNum = manualCcInput.toIntOrNull()?.coerceIn(0, 127)
                            if (ccNum != null) {
                                midiMap[targetId] = "CC:$ccNum"
                                persistNow()
                                Toast.makeText(context, "Salvo em CC:$ccNum", Toast.LENGTH_SHORT).show()
                            }
                            activeDialog = null
                            learningControlId = null
                        }) { Text("Guardar CC") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        activeDialog = null
                        learningControlId = null
                    }) { Text("Cancelar") }
                }
            )
        }

        if (activeDialog == "pick_layer_preset") {
            val currentLayer = layers[configLayerIndex]
            val slotPresets = layerPresetsCache[configLayerIndex] ?: emptyList()

            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Slot ${configLayerIndex + 1} — Ficheiro SF2 e Timbre") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        item {
                            Button(
                                onClick = {
                                    activeDialog = null
                                    sfPickerLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isLoadingSf) "A importar..." else "Importar novo .sf2 para este Slot")
                            }
                            if (currentLayer.sfLabel.isNotBlank()) {
                                Text(
                                    text = "SF2 atual do Slot ${configLayerIndex + 1}: ${currentLayer.sfLabel}",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB0BEC5),
                                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        }

                        if (savedSfItems.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Ficheiros guardados no app (pianos / strings / pad / outros):",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFFFFCA28),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            items(savedSfItems) { sfItem ->
                                val isCurrentSf = currentLayer.sfPath == sfItem.path
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isCurrentSf) Color(0xFF1F2B3D) else Color.Transparent,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            isLoadingSf = true
                                            onLoadLayerSfPath(
                                                configLayerIndex,
                                                sfItem.path,
                                                "${sfItem.category}/${sfItem.name}"
                                            ) { res ->
                                                onSfLoadedForTargetLayer(configLayerIndex, res)
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "[${sfItem.category}] ${sfItem.name}",
                                        fontSize = 12.sp,
                                        color = if (isCurrentSf) Color(0xFFFFCA28) else Color(0xFF81D4FA),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                        }

                        if (slotPresets.isEmpty()) {
                            item {
                                Text("Escolha ou importe um ficheiro .sf2 acima para listar os timbres deste slot.")
                            }
                        } else {
                            item {
                                Text(
                                    text = "Timbres deste ficheiro (.sf2):",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            itemsIndexed(slotPresets) { presetIdx, name ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = currentLayer.copy(
                                                presetIndex = presetIdx,
                                                presetName = name,
                                                enabled = true
                                            )
                                            layers[configLayerIndex] = updated
                                            onLayerChanged(updated)
                                            persistNow()
                                            activeDialog = null
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = (presetIdx == currentLayer.presetIndex),
                                        onClick = null
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("${presetIdx + 1}. $name", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Fechar") }
                }
            )
        }

        if (activeDialog == "slot_config") {
            val currentLayer = layers[configLayerIndex]
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Configurações — Slot ${configLayerIndex + 1}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Timbre: ${currentLayer.presetName.ifBlank { "Não definido" }}",
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Oitava do timbre: ${currentLayer.octaveOffset}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        val nextOct = (currentLayer.octaveOffset - 1).coerceIn(-3, 3)
                                        val updated = currentLayer.copy(octaveOffset = nextOct, enabled = true)
                                        layers[configLayerIndex] = updated
                                        onLayerChanged(updated)
                                        persistNow()
                                    }
                                ) { Text("-1") }
                                FilledTonalButton(
                                    onClick = {
                                        val nextOct = (currentLayer.octaveOffset + 1).coerceIn(-3, 3)
                                        val updated = currentLayer.copy(octaveOffset = nextOct, enabled = true)
                                        layers[configLayerIndex] = updated
                                        onLayerChanged(updated)
                                        persistNow()
                                    }
                                ) { Text("+1") }
                            }
                        }

                        Column {
                            Text("Volume do timbre: ${(currentLayer.volume01 * 100).toInt()}%")
                            Slider(
                                value = currentLayer.volume01,
                                onValueChange = { vol ->
                                    val updated = layers[configLayerIndex].copy(volume01 = vol, enabled = true)
                                    layers[configLayerIndex] = updated
                                    onLayerChanged(updated)
                                },
                                onValueChangeFinished = { persistNow() }
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val resetLayer = currentLayer.copy(
                                    sfPath = "",
                                    sfLabel = "",
                                    presetIndex = -1,
                                    presetName = "",
                                    enabled = false,
                                    minKey = 0,
                                    maxKey = 127,
                                    octaveOffset = 0,
                                    volume01 = 1.0f
                                )
                                layers[configLayerIndex] = resetLayer
                                onLayerChanged(resetLayer)
                                persistNow()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Limpar e resetar este slot")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Concluir") }
                }
            )
        }

        if (activeDialog == "audio_config") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Configurações de Áudio") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Volume Geral: ${(masterVolume * 100).toInt()}%")
                        Slider(
                            value = masterVolume,
                            onValueChange = { vol ->
                                masterVolume = vol
                                if (!muted) onMasterGain(vol)
                            },
                            onValueChangeFinished = { persistNow() }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    muted = !muted
                                    onMasterGain(if (muted) 0f else masterVolume)
                                    if (muted) {
                                        pressedKeys.clear()
                                        onAllNotesOff()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (muted) "Ativar Som" else "Silenciar")
                            }

                            Button(
                                onClick = {
                                    pressedKeys.clear()
                                    stopDawPlayback()
                                    onAllNotesOff()
                                    Toast.makeText(context, "Todas as notas paradas", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Parar Notas")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Fechar") }
                }
            )
        }

        if (activeDialog == "midi_config") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Configurações MIDI") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (midiDevices.isEmpty()) {
                            Text("Nenhum controlador MIDI detetado. Ligue via cabo USB OTG ou Bluetooth e toque em Atualizar.")
                        } else {
                            midiDevices.forEach { devName ->
                                Text("• $devName", fontWeight = FontWeight.Medium)
                            }
                        }

                        if (midiMap.isNotEmpty()) {
                            Text("Atalhos mapeados: ${midiMap.entries.joinToString(", ") { "${it.key}=${it.value}" }}", fontSize = 11.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onRefreshMidi() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Atualizar MIDI")
                            }
                            Button(
                                onClick = {
                                    pressedKeys.clear()
                                    stopDawPlayback()
                                    onAllNotesOff()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Panic MIDI")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Fechar") }
                }
            )
        }

        if (activeDialog == "chords") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Bloco de Cifras") },
                text = {
                    OutlinedTextField(
                        value = chordsText,
                        onValueChange = { chordsText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        placeholder = { Text("Escreva aqui as suas cifras...") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onSaveChords(chordsText)
                        activeDialog = null
                    }) { Text("Guardar") }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancelar") }
                }
            )
        }

        if (activeDialog == "web_yt") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Pesquisar Cifra / Aula") },
                text = {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        label = { Text("Música ou timbre") },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val q = Uri.encode(searchQuery.ifBlank { "cifra teclado" })
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q"))
                            context.startActivity(intent)
                            activeDialog = null
                        }) { Text("Web") }

                        TextButton(onClick = {
                            val q = Uri.encode(searchQuery.ifBlank { "tutorial teclado" })
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))
                            context.startActivity(intent)
                            activeDialog = null
                        }) { Text("YouTube") }
                    }
                }
            )
        }
    }
}
