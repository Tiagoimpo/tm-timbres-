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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

    companion object {
        init {
            System.loadLibrary("tmtimbres")
        }

        private const val PREFS_NAME = "tm_timbres_prefs"
        private const val KEY_SF_PATH = "last_sf_path"
        private const val KEY_SF_NAME = "last_sf_name"
        private const val KEY_PRESET_IDX = "last_preset_idx"
        private const val KEY_CHORDS_TEXT = "chords_notepad_text"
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

        setContent {
            TmTimbresApp(
                initialSfPath = savedSfPath,
                initialSfName = savedSfName,
                initialPresetIndex = savedPresetIdx,
                initialChordsText = savedChords,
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
                onNoteOn = { key, vel -> nativeNoteOn(key, vel) },
                onNoteOff = { key -> nativeNoteOff(key) },
                onPitchBend = { bend -> nativeSetPitchBend(bend) },
                onSustain = { down -> nativeSetSustain(down) },
                onMasterGain = { gain -> nativeSetMasterGain(gain) },
                onAllNotesOff = { nativeAllNotesOff() },
                onSaveChords = { text ->
                    prefs.edit().putString(KEY_CHORDS_TEXT, text).apply()
                }
            )
        }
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
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                nativeAllNotesOff()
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
            @Suppress("DEPRECATION")
            manager.devices.forEach { openMidiDevice(it) }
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
fun TmTimbresApp(
    initialSfPath: String?,
    initialSfName: String,
    initialPresetIndex: Int,
    initialChordsText: String,
    onPickSoundFont: (Uri, (Boolean, String, List<String>) -> Unit) -> Unit,
    onSelectPreset: (Int, String?, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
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

    var baseOctave by remember { mutableIntStateOf(3) }
    var sustainActive by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableFloatStateOf(0.85f) }
    var muted by remember { mutableStateOf(false) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            for (i in 0 until 12) {
                add(
                    LayerUiState(
                        index = i,
                        enabled = (i == 0),
                        presetIndex = initialPresetIndex,
                        minKey = 0,
                        maxKey = 127,
                        octaveOffset = 0,
                        volume01 = 1.0f
                    )
                )
            }
        }
    }

    var activeDialog by remember { mutableStateOf<String?>(null) }
    var pickingForLayerIndex by remember { mutableIntStateOf(0) }
    var chordsText by remember { mutableStateOf(initialChordsText) }
    var searchQuery by remember { mutableStateOf("") }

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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "TM TIMBRES",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )

                Button(
                    onClick = { sfPickerLauncher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLoadingSf) "A carregar..." else "Carregar SF2", fontSize = 11.sp)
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
                    onClick = { activeDialog = "chords" },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "Cifras", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = { activeDialog = "web_yt" },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Pesquisar", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = {
                        muted = !muted
                        onMasterGain(if (muted) 0f else masterVolume)
                        if (muted) onAllNotesOff()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Áudio",
                        tint = if (muted) Color(0xFFFF5252) else Color(0xFF66BB6A),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                layers.forEachIndexed { idx, layer ->
                    val presetLabel = presets.getOrNull(layer.presetIndex) ?: "Timbre ${layer.presetIndex + 1}"
                    Row(
                        modifier = Modifier
                            .width(204.dp)
                            .background(
                                if (layer.enabled) Color(0xFF1F2736) else Color(0xFF12161D),
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                width = if (layer.enabled) 2.dp else 1.dp,
                                color = if (layer.enabled) Color(0xFFFFB300) else Color(0xFF263040),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Slot ${idx + 1}",
                                    color = if (layer.enabled) Color(0xFFFFB300) else Color(0xFF90A4AE),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )

                                Button(
                                    onClick = {
                                        val nextState = !layer.enabled
                                        val updated = layer.copy(enabled = nextState)
                                        layers[idx] = updated
                                        onLayerChanged(updated)
                                        if (!nextState) onAllNotesOff()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (layer.enabled) Color(0xFF2E7D32) else Color(0xFF37474F),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(
                                        text = if (layer.enabled) "LIGADO" else "DESLIG.",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    pickingForLayerIndex = idx
                                    activeDialog = "pick_layer_preset"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (layer.enabled) presetLabel else "+ Add Timbre",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .width(44.dp)
                                .height(72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${(layer.volume01 * 100).toInt()}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFCA28)
                            )

                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Slider(
                                    value = layer.volume01,
                                    onValueChange = { vol ->
                                        val updated = layer.copy(volume01 = vol, enabled = true)
                                        layers[idx] = updated
                                        onLayerChanged(updated)
                                    },
                                    modifier = Modifier
                                        .width(56.dp)
                                        .graphicsLayer(rotationZ = -90f)
                                )
                            }

                            Text(
                                text = "VOL",
                                fontSize = 9.sp,
                                color = Color(0xFFB0BEC5)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Oitava: $baseOctave", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave - 1).coerceIn(1, 6)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(32.dp)
                        ) { Text("-") }
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave + 1).coerceIn(1, 6)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(32.dp)
                        ) { Text("+") }
                    }

                    FilterChip(
                        selected = sustainActive,
                        onClick = {
                            sustainActive = !sustainActive
                            onSustain(sustainActive)
                        },
                        label = { Text("Sustain", fontSize = 11.sp) }
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Geral: ${(masterVolume * 100).toInt()}%", fontSize = 10.sp)
                        Slider(
                            value = masterVolume,
                            onValueChange = {
                                masterVolume = it
                                if (!muted) onMasterGain(it)
                            },
                            modifier = Modifier.height(22.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        OutlinedButton(
                            onClick = { onPitchBend(4096) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("PB-", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(8192) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("0", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(12288) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("PB+", fontSize = 10.sp) }
                    }
                }

                val startMidi = (baseOctave + 1) * 12
                val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
                val blackAfterWhiteIndex = mapOf(
                    0 to 1,
                    1 to 3,
                    3 to 6,
                    4 to 8,
                    5 to 10,
                    7 to 13,
                    8 to 15,
                    10 to 18,
                    11 to 20,
                    12 to 22
                )
                val pressedKeys = remember { mutableStateListOf<Int>() }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF090B0E), RoundedCornerShape(10.dp))
                        .padding(4.dp)
                ) {
                    val whiteCount = whiteOffsets.size
                    val whiteWidth = maxWidth / whiteCount
                    val blackWidth = whiteWidth * 0.62f
                    val blackHeight = maxHeight * 0.56f

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        whiteOffsets.forEach { offset ->
                            val midiNote = (startMidi + offset).coerceIn(0, 127)
                            val isPressed = pressedKeys.contains(midiNote)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        if (isPressed) Color(0xFFFFD54F) else Color(0xFFF5F7FA),
                                        RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                                    )
                                    .clickable {
                                        if (isPressed) {
                                            pressedKeys.remove(midiNote)
                                            onNoteOff(midiNote)
                                        } else {
                                            pressedKeys.add(midiNote)
                                            onNoteOn(midiNote, 0.85f)
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(
                                    text = midiToNoteName(midiNote),
                                    color = Color.DarkGray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                    }

                    blackAfterWhiteIndex.forEach { (wIdx, bOffset) ->
                        val midiNote = (startMidi + bOffset).coerceIn(0, 127)
                        val isPressed = pressedKeys.contains(midiNote)
                        val leftOffset = (whiteWidth * (wIdx + 1)) - (blackWidth / 2f)
                        Box(
                            modifier = Modifier
                                .offset(x = leftOffset, y = 0.dp)
                                .width(blackWidth)
                                .height(blackHeight)
                                .zIndex(2f)
                                .background(
                                    if (isPressed) Color(0xFFFF8F00) else Color(0xFF1C212B),
                                    RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                                )
                                .border(1.dp, Color(0xFF37474F), RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                                .clickable {
                                    if (isPressed) {
                                        pressedKeys.remove(midiNote)
                                        onNoteOff(midiNote)
                                    } else {
                                        pressedKeys.add(midiNote)
                                        onNoteOn(midiNote, 0.85f)
                                    }
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Text(
                                text = midiToNoteName(midiNote),
                                color = Color(0xFFE0E0E0),
                                fontSize = 8.sp,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (activeDialog == "pick_layer_preset") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Adicionar Timbre — Slot ${pickingForLayerIndex + 1}") },
                text = {
                    if (presets.isEmpty()) {
                        Text("Carrega primeiro um ficheiro .sf2 através do botão 'Carregar SF2'.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            itemsIndexed(presets) { presetIdx, name ->
                                val currentLayer = layers[pickingForLayerIndex]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = currentLayer.copy(
                                                presetIndex = presetIdx,
                                                enabled = true
                                            )
                                            layers[pickingForLayerIndex] = updated
                                            if (pickingForLayerIndex == 0) {
                                                selectedPreset = presetIdx
                                                onSelectPreset(presetIdx, sfPath, sfName)
                                            }
                                            onLayerChanged(updated)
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
                        placeholder = { Text("Escreve aqui as tuas cifras...") }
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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

    companion object {
        init {
            System.loadLibrary("tmtimbres")
        }

        private const val PREFS_NAME = "tm_timbres_prefs"
        private const val KEY_SF_PATH = "last_sf_path"
        private const val KEY_SF_NAME = "last_sf_name"
        private const val KEY_PRESET_IDX = "last_preset_idx"
        private const val KEY_CHORDS_TEXT = "chords_notepad_text"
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

        setContent {
            TmTimbresApp(
                initialSfPath = savedSfPath,
                initialSfName = savedSfName,
                initialPresetIndex = savedPresetIdx,
                initialChordsText = savedChords,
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
                onNoteOn = { key, vel -> nativeNoteOn(key, vel) },
                onNoteOff = { key -> nativeNoteOff(key) },
                onPitchBend = { bend -> nativeSetPitchBend(bend) },
                onSustain = { down -> nativeSetSustain(down) },
                onMasterGain = { gain -> nativeSetMasterGain(gain) },
                onAllNotesOff = { nativeAllNotesOff() },
                onSaveChords = { text ->
                    prefs.edit().putString(KEY_CHORDS_TEXT, text).apply()
                }
            )
        }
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
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                nativeAllNotesOff()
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
            @Suppress("DEPRECATION")
            manager.devices.forEach { openMidiDevice(it) }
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
fun TmTimbresApp(
    initialSfPath: String?,
    initialSfName: String,
    initialPresetIndex: Int,
    initialChordsText: String,
    onPickSoundFont: (Uri, (Boolean, String, List<String>) -> Unit) -> Unit,
    onSelectPreset: (Int, String?, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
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

    var baseOctave by remember { mutableIntStateOf(3) }
    var sustainActive by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableFloatStateOf(0.85f) }
    var muted by remember { mutableStateOf(false) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            for (i in 0 until 12) {
                add(
                    LayerUiState(
                        index = i,
                        enabled = (i == 0),
                        presetIndex = initialPresetIndex,
                        minKey = 0,
                        maxKey = 127,
                        octaveOffset = 0,
                        volume01 = 1.0f
                    )
                )
            }
        }
    }

    var activeDialog by remember { mutableStateOf<String?>(null) }
    var pickingForLayerIndex by remember { mutableIntStateOf(0) }
    var chordsText by remember { mutableStateOf(initialChordsText) }
    var searchQuery by remember { mutableStateOf("") }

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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "TM TIMBRES",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )

                Button(
                    onClick = { sfPickerLauncher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLoadingSf) "A carregar..." else "Carregar SF2", fontSize = 11.sp)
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
                    onClick = { activeDialog = "chords" },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "Cifras", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = { activeDialog = "web_yt" },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Pesquisar", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = {
                        muted = !muted
                        onMasterGain(if (muted) 0f else masterVolume)
                        if (muted) onAllNotesOff()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Áudio",
                        tint = if (muted) Color(0xFFFF5252) else Color(0xFF66BB6A),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                layers.forEachIndexed { idx, layer ->
                    val presetLabel = presets.getOrNull(layer.presetIndex) ?: "Timbre ${layer.presetIndex + 1}"
                    Row(
                        modifier = Modifier
                            .width(204.dp)
                            .background(
                                if (layer.enabled) Color(0xFF1F2736) else Color(0xFF12161D),
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                width = if (layer.enabled) 2.dp else 1.dp,
                                color = if (layer.enabled) Color(0xFFFFB300) else Color(0xFF263040),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Slot ${idx + 1}",
                                    color = if (layer.enabled) Color(0xFFFFB300) else Color(0xFF90A4AE),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )

                                Button(
                                    onClick = {
                                        val nextState = !layer.enabled
                                        val updated = layer.copy(enabled = nextState)
                                        layers[idx] = updated
                                        onLayerChanged(updated)
                                        if (!nextState) onAllNotesOff()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (layer.enabled) Color(0xFF2E7D32) else Color(0xFF37474F),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(
                                        text = if (layer.enabled) "LIGADO" else "DESLIG.",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    pickingForLayerIndex = idx
                                    activeDialog = "pick_layer_preset"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (layer.enabled) presetLabel else "+ Add Timbre",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .width(44.dp)
                                .height(72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${(layer.volume01 * 100).toInt()}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFCA28)
                            )

                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Slider(
                                    value = layer.volume01,
                                    onValueChange = { vol ->
                                        val updated = layer.copy(volume01 = vol, enabled = true)
                                        layers[idx] = updated
                                        onLayerChanged(updated)
                                    },
                                    modifier = Modifier
                                        .width(56.dp)
                                        .graphicsLayer(rotationZ = -90f)
                                )
                            }

                            Text(
                                text = "VOL",
                                fontSize = 9.sp,
                                color = Color(0xFFB0BEC5)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Oitava: $baseOctave", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave - 1).coerceIn(1, 6)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(32.dp)
                        ) { Text("-") }
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave + 1).coerceIn(1, 6)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(32.dp)
                        ) { Text("+") }
                    }

                    FilterChip(
                        selected = sustainActive,
                        onClick = {
                            sustainActive = !sustainActive
                            onSustain(sustainActive)
                        },
                        label = { Text("Sustain", fontSize = 11.sp) }
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Geral: ${(masterVolume * 100).toInt()}%", fontSize = 10.sp)
                        Slider(
                            value = masterVolume,
                            onValueChange = {
                                masterVolume = it
                                if (!muted) onMasterGain(it)
                            },
                            modifier = Modifier.height(22.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        OutlinedButton(
                            onClick = { onPitchBend(4096) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("PB-", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(8192) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("0", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(12288) },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) { Text("PB+", fontSize = 10.sp) }
                    }
                }

                val startMidi = (baseOctave + 1) * 12
                val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
                val blackAfterWhiteIndex = mapOf(
                    0 to 1,
                    1 to 3,
                    3 to 6,
                    4 to 8,
                    5 to 10,
                    7 to 13,
                    8 to 15,
                    10 to 18,
                    11 to 20,
                    12 to 22
                )
                val pressedKeys = remember { mutableStateListOf<Int>() }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF090B0E), RoundedCornerShape(10.dp))
                        .padding(4.dp)
                ) {
                    val whiteCount = whiteOffsets.size
                    val whiteWidth = maxWidth / whiteCount
                    val blackWidth = whiteWidth * 0.62f
                    val blackHeight = maxHeight * 0.56f

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        whiteOffsets.forEach { offset ->
                            val midiNote = (startMidi + offset).coerceIn(0, 127)
                            val isPressed = pressedKeys.contains(midiNote)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        if (isPressed) Color(0xFFFFD54F) else Color(0xFFF5F7FA),
                                        RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                                    )
                                    .clickable {
                                        if (isPressed) {
                                            pressedKeys.remove(midiNote)
                                            onNoteOff(midiNote)
                                        } else {
                                            pressedKeys.add(midiNote)
                                            onNoteOn(midiNote, 0.85f)
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(
                                    text = midiToNoteName(midiNote),
                                    color = Color.DarkGray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                    }

                    blackAfterWhiteIndex.forEach { (wIdx, bOffset) ->
                        val midiNote = (startMidi + bOffset).coerceIn(0, 127)
                        val isPressed = pressedKeys.contains(midiNote)
                        val leftOffset = (whiteWidth * (wIdx + 1)) - (blackWidth / 2f)
                        Box(
                            modifier = Modifier
                                .offset(x = leftOffset, y = 0.dp)
                                .width(blackWidth)
                                .height(blackHeight)
                                .zIndex(2f)
                                .background(
                                    if (isPressed) Color(0xFFFF8F00) else Color(0xFF1C212B),
                                    RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                                )
                                .border(1.dp, Color(0xFF37474F), RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                                .clickable {
                                    if (isPressed) {
                                        pressedKeys.remove(midiNote)
                                        onNoteOff(midiNote)
                                    } else {
                                        pressedKeys.add(midiNote)
                                        onNoteOn(midiNote, 0.85f)
                                    }
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Text(
                                text = midiToNoteName(midiNote),
                                color = Color(0xFFE0E0E0),
                                fontSize = 8.sp,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (activeDialog == "pick_layer_preset") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Adicionar Timbre — Slot ${pickingForLayerIndex + 1}") },
                text = {
                    if (presets.isEmpty()) {
                        Text("Carrega primeiro um ficheiro .sf2 através do botão 'Carregar SF2'.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            itemsIndexed(presets) { presetIdx, name ->
                                val currentLayer = layers[pickingForLayerIndex]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = currentLayer.copy(
                                                presetIndex = presetIdx,
                                                enabled = true
                                            )
                                            layers[pickingForLayerIndex] = updated
                                            if (pickingForLayerIndex == 0) {
                                                selectedPreset = presetIdx
                                                onSelectPreset(presetIdx, sfPath, sfName)
                                            }
                                            onLayerChanged(updated)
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
                        placeholder = { Text("Escreve aqui as tuas cifras...") }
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
