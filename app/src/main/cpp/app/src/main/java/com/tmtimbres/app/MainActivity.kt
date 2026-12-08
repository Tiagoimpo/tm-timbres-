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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val scope = rememberCoroutineScope()

    var sfPath by remember { mutableStateOf(initialSfPath) }
    var sfName by remember { mutableStateOf(initialSfName) }
    var presets by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedPreset by remember { mutableIntStateOf(initialPresetIndex) }
    var isLoadingSf by remember { mutableStateOf(false) }

    var baseOctave by remember { mutableIntStateOf(4) }
    var sustainActive by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableFloatStateOf(0.85f) }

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

    LaunchedEffect(initialSfPath) {
        if (!initialSfPath.isNullOrBlank() && File(initialSfPath).exists()) {
            isLoadingSf = true
            withContext(Dispatchers.IO) {
                // Tenta carregar o último SoundFont salvo
                val activity = context as? MainActivity
                activity?.let {
                    // Recarrega via intent/caminho se necessário
                }
            }
            isLoadingSf = false
        }
    }

    val darkColorScheme = darkColorScheme(
        primary = Color(0xFF4FC3F7),
        secondary = Color(0xFFFFB74D),
        background = Color(0xFF0E1116),
        surface = Color(0xFF161B22),
        onPrimary = Color.Black,
        onBackground = Color.White,
        onSurface = Color.White
    )

    MaterialTheme(colorScheme = darkColorScheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(8.dp)
        ) {
            // Barra superior compacta para modo paisagem
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TM TIMBRES",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                Button(
                    onClick = { sfPickerLauncher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLoadingSf) "Carregando..." else "SF2", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = { activeDialog = "presets" },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    val currentLabel = presets.getOrNull(selectedPreset) ?: "Timbre ${selectedPreset + 1}"
                    Text(
                        text = "$sfName • $currentLabel",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp
                    )
                }

                OutlinedButton(
                    onClick = { activeDialog = "layers" },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    val activeCount = layers.count { it.enabled }
                    Text("Camadas ($activeCount)", fontSize = 12.sp)
                }

                IconButton(
                    onClick = { activeDialog = "chords" },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "Cifras")
                }

                IconButton(
                    onClick = { activeDialog = "web_yt" },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Web e YouTube")
                }

                IconButton(
                    onClick = { onAllNotesOff() },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.VolumeOff, contentDescription = "Silenciar", tint = Color(0xFFFF7043))
                }
            }

            Spacer(Modifier.height(6.dp))

            // Controles laterais e teclado multitoque na tela
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Oitava: $baseOctave", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave - 1).coerceIn(1, 7)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(36.dp)
                        ) { Text("-") }
                        FilledTonalButton(
                            onClick = {
                                onAllNotesOff()
                                baseOctave = (baseOctave + 1).coerceIn(1, 7)
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(36.dp)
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
                        Text("Vol: ${(masterVolume * 100).toInt()}%", fontSize = 11.sp)
                        Slider(
                            value = masterVolume,
                            onValueChange = {
                                masterVolume = it
                                onMasterGain(it)
                            },
                            modifier = Modifier.height(24.dp)
                        )
                    }

                    // Pitch Bend centralizado rápido
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { onPitchBend(4096) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("PB-", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(8192) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("0", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { onPitchBend(12288) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("PB+", fontSize = 10.sp) }
                    }
                }

                // Teclado de 14 teclas brancas visíveis a partir da oitava base
                val startMidi = (baseOctave + 1) * 12
                val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
                val pressedKeys = remember { mutableStateListOf<Int>() }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF090B0E), RoundedCornerShape(10.dp))
                        .padding(4.dp),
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
                                    if (isPressed) Color(0xFF81D4FA) else Color(0xFFF5F7FA),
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
                                text = "N$midiNote",
                                color = Color.DarkGray,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Diálogo Seletor de Timbres
        if (activeDialog == "presets") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Selecionar Timbre (.sf2)") },
                text = {
                    if (presets.isEmpty()) {
                        Text("Carregue um arquivo .sf2 para listar os timbres disponíveis.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            itemsIndexed(presets) { index, name ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedPreset = index
                                            layers[0] = layers[0].copy(presetIndex = index, enabled = true)
                                            onSelectPreset(index, sfPath, sfName)
                                            onLayerChanged(layers[0])
                                            activeDialog = null
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = (index == selectedPreset),
                                        onClick = null
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("${index + 1}. $name", maxLines = 1, overflow = TextOverflow.Ellipsis)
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

        // Diálogo das 12 Camadas (Split / Oitava / Volume)
        if (activeDialog == "layers") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Configurar 12 Camadas") },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        layers.forEachIndexed { idx, layer ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1F2630), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Camada ${idx + 1}", fontWeight = FontWeight.Bold)
                                    Switch(
                                        checked = layer.enabled,
                                        onCheckedChange = { checked ->
                                            val updated = layer.copy(enabled = checked)
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                        }
                                    )
                                }
                                Text(
                                    "Faixa: ${layer.minKey}..${layer.maxKey} | Oitava: ${layer.octaveOffset} | Vol: ${(layer.volume01 * 100).toInt()}%",
                                    fontSize = 11.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val updated = layer.copy(octaveOffset = (layer.octaveOffset - 1).coerceIn(-3, 3))
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text("Oit -1", fontSize = 11.sp) }
                                    OutlinedButton(
                                        onClick = {
                                            val updated = layer.copy(octaveOffset = (layer.octaveOffset + 1).coerceIn(-3, 3))
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text("Oit +1", fontSize = 11.sp) }
                                    OutlinedButton(
                                        onClick = {
                                            val nextVol = if (layer.volume01 > 0.5f) 0.5f else 1.0f
                                            val updated = layer.copy(volume01 = nextVol)
                                            layers[idx] = updated
                                            onLayerChanged(updated)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text("Vol 50/100%", fontSize = 11.sp) }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Concluir") }
                }
            )
        }

        // Diálogo Bloco de Cifras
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
                        placeholder = { Text("Digite suas cifras aqui...") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onSaveChords(chordsText)
                        activeDialog = null
                    }) { Text("Salvar") }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancelar") }
                }
            )
        }

        // Diálogo Pesquisa Web e YouTube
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
