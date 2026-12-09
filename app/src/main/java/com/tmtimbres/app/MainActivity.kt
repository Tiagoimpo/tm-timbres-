@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.OpenableColumns
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private const val TOTAL_LAYER_SLOTS = 12
private const val FADER_SLOT_COUNT = 11
private const val PAD_SLOT_INDEX = 11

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
)
data class SavedDawTake(val name: String, val wavPath: String, val events: List<RecordedEvent>)
data class LayerSfLoadResult(val ok: Boolean, val path: String, val label: String, val presets: List<String>)
data class MidiDeviceEntry(val id: Int, val name: String, val info: MidiDeviceInfo)
data class AudioDeviceEntry(val id: Int, val label: String, val typeName: String, val isUsbPlate: Boolean = false)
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
data class SetlistSong(
    val title: String,
    val songKey: String,
    val bpm: Int,
    val sceneName: String,
    val chords: String
)
data class BackupBundle(
    val profiles: Map<String, MutableMap<String, String>>,
    val scenes: Map<String, List<LayerUiState>>,
    val activeProfile: String,
    val activeScene: String
)

private data class PadPresetItem(val title: String, val degree: String, val notes: List<Int>, val accent: Color)

enum class GospelRhythm(val title: String, val defaultBpm: Int) {
    ADORA_4_4("Adoração 4/4", 72),
    PENTEC_6_8("Pentecostal 6/8", 112),
    MARCHA_FORTE("Marcha / Corinho", 128),
    BALLAD_GOSPEL("Balada Gospel", 80)
}

private fun ensureTwelveLayers(source: List<LayerUiState>): List<LayerUiState> {
    val result = MutableList(TOTAL_LAYER_SLOTS) { idx ->
        LayerUiState(index = idx, enabled = false, presetIndex = -1)
    }
    source.forEach { item ->
        if (item.index in 0 until TOTAL_LAYER_SLOTS) {
            result[item.index] = item.copy(
                minKey = item.minKey.coerceIn(0, 127),
                maxKey = item.maxKey.coerceIn(item.minKey.coerceIn(0, 127), 127),
                octaveOffset = item.octaveOffset.coerceIn(-3, 3),
                volume01 = item.volume01.coerceIn(0f, 1f)
            )
        }
    }
    return result
}

class MainActivity : ComponentActivity() {

    private external fun nativeStartAudio(): Boolean
    private external fun nativeStopAudio()
    private external fun nativeSetAudioOutputConfig(deviceId: Int, bufferBursts: Int): Boolean
    private external fun nativeGetEstimatedLatencyMs(): Float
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
    private val midiIoThread = HandlerThread("TmMidiIoThread").apply { start() }
    private val midiIoHandler = Handler(midiIoThread.looper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var midiManager: MidiManager? = null
    private var deviceCallback: MidiManager.DeviceCallback? = null
    private val midiDevices = mutableStateListOf<MidiDeviceEntry>()
    private val activeMidiIds = mutableStateListOf<Int>()
    private val openedMidiDevices = mutableMapOf<Int, MidiDevice>()
    private var onMidiCode: ((String, Int) -> Unit)? = null
    private var onMidiAdded: ((MidiDeviceEntry) -> Unit)? = null
    private var onMidiRemoved: ((String) -> Unit)? = null

    private var audioManager: AudioManager? = null
    private val audioDevices = mutableStateListOf<AudioDeviceEntry>()
    private var currentBufferBursts = 2
    private var autoConnectMidiEnabled = true
    private var onAutoAudioSelected: ((Int, String) -> Unit)? = null

    private var audioRecord: AudioRecord? = null
    private var micThread: Thread? = null
    @Volatile private var recordingMic = false
    private val micBufferOut = ByteArrayOutputStream()

    @Volatile private var sustainDownState = false
    private val heldNotes = mutableSetOf<Int>()
    private val sustainedNotes = mutableSetOf<Int>()

    companion object {
        init {
            System.loadLibrary("tmtimbres")
        }

        private const val PREFS = "tm_timbres_prefs"
        private const val K_CHORDS = "chords_notepad_text"
        private const val K_LAYERS = "layers_state_v3"
        private const val K_VOL = "master_volume_01"
        private const val K_OCT = "base_octave"
        private const val K_MIDI_MAP = "midi_control_map_v1"
        private const val K_PROFILES = "midi_controller_profiles_v1"
        private const val K_ACTIVE_PROF = "active_midi_profile_name_v1"
        private const val K_SCENES = "sound_scene_presets_v1"
        private const val K_ACTIVE_SCENE = "active_sound_scene_v1"
        private const val K_SETLIST = "setlist_songs_v1"
        private const val K_AUDIO_ID = "selected_audio_device_id"
        private const val K_BUFFER_BURSTS = "audio_buffer_bursts_v1"
        private const val K_AUTO_MIDI = "auto_connect_midi_v1"
        private const val K_CONCURRENT = "concurrent_audio_mode"
        private const val K_AI_KEY = "gemini_api_key_v1"
        private const val K_ORIENT = "screen_orientation_mode"
        private val CATEGORIES = listOf("pianos", "strings", "pad", "outros")
    }

    fun safeNoteOn(key: Int, velocity: Float) {
        val k = key.coerceIn(0, 127)
        synchronized(heldNotes) {
            heldNotes.add(k)
            sustainedNotes.remove(k)
        }
        nativeNoteOn(k, velocity.coerceIn(0.05f, 1.0f))
    }

    fun safeNoteOff(key: Int) {
        val k = key.coerceIn(0, 127)
        synchronized(heldNotes) {
            heldNotes.remove(k)
            if (sustainDownState) {
                sustainedNotes.add(k)
                return
            }
        }
        nativeNoteOff(k)
    }

    fun safeSetSustain(down: Boolean) {
        sustainDownState = down
        nativeSetSustain(down)
        if (!down) {
            val toRelease: List<Int>
            synchronized(heldNotes) {
                toRelease = sustainedNotes.filter { !heldNotes.contains(it) }
                sustainedNotes.clear()
            }
            toRelease.forEach { nativeNoteOff(it) }
        }
    }

    fun safeAllNotesOff() {
        synchronized(heldNotes) {
            sustainDownState = false
            heldNotes.clear()
            sustainedNotes.clear()
        }
        nativeSetSustain(false)
        nativeAllNotesOff()
    }

    fun startMicCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1042)
            Toast.makeText(this, "Permita o uso do microfone para gravar voz.", Toast.LENGTH_SHORT).show()
            return
        }
        stopMicCapture()
        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        runCatching {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                micBufferOut.reset()
                recordingMic = true
                audioRecord = rec
                rec.startRecording()
                micThread = Thread {
                    val buf = ByteArray(minBuf)
                    while (recordingMic) {
                        val read = runCatching { rec.read(buf, 0, buf.size) }.getOrDefault(0)
                        if (read > 0) {
                            synchronized(micBufferOut) {
                                micBufferOut.write(buf, 0, read)
                            }
                        }
                    }
                }.apply {
                    name = "TmMicCaptureThread"
                    start()
                }
            } else {
                rec.release()
                Toast.makeText(this, "Falha ao inicializar o microfone.", Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            Toast.makeText(this, "Erro ao acessar o microfone: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopMicCapture(): ByteArray {
        recordingMic = false
        runCatching { micThread?.join(400) }
        micThread = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        synchronized(micBufferOut) {
            val out = micBufferOut.toByteArray()
            micBufferOut.reset()
            return out
        }
    }

    fun renderAndExportWav(
        projectName: String,
        tracks: List<DawTrackState>,
        onDone: (File?) -> Unit
    ) {
        scope.launch {
            val file = withContext(Dispatchers.Default) {
                runCatching {
                    val sampleRate = 44100
                    val maxMidiMs = tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }
                        .flatMap { it.events }
                        .maxOfOrNull { it.timeMs } ?: 0L
                    val micSamples = tracks.filter { !it.muted && it.sourceType == "VOZ / MIC" }
                        .maxOfOrNull { it.pcmBytes.size / 2 } ?: 0
                    val totalMs = maxOf(maxMidiMs + 1200L, (micSamples * 1000L) / sampleRate, 2000L)
                    val totalSamples = ((totalMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
                    val mixBuffer = DoubleArray(totalSamples)

                    tracks.filter { !it.muted && it.sourceType == "VOZ / MIC" && it.pcmBytes.size >= 2 }.forEach { tr ->
                        val bb = ByteBuffer.wrap(tr.pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                        var i = 0
                        while (bb.remaining() >= 2 && i < totalSamples) {
                            val s = bb.short / 32768.0
                            mixBuffer[i] += s * 0.85
                            i++
                        }
                    }

                    tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.forEach { tr ->
                        val activeMap = mutableMapOf<Int, Pair<Long, Float>>()
                        val sorted = tr.events.sortedBy { it.timeMs }
                        sorted.forEach { ev ->
                            if (ev.isNoteOn) {
                                activeMap[ev.key] = ev.timeMs to ev.velocity
                            } else {
                                val startPair = activeMap.remove(ev.key)
                                if (startPair != null) {
                                    addSynthNoteToMix(
                                        mixBuffer = mixBuffer,
                                        sampleRate = sampleRate,
                                        midiNote = ev.key,
                                        velocity = startPair.second,
                                        startMs = startPair.first,
                                        endMs = ev.timeMs.coerceAtLeast(startPair.first + 90L)
                                    )
                                }
                            }
                        }
                        activeMap.forEach { (key, startPair) ->
                            addSynthNoteToMix(
                                mixBuffer = mixBuffer,
                                sampleRate = sampleRate,
                                midiNote = key,
                                velocity = startPair.second,
                                startMs = startPair.first,
                                endMs = (startPair.first + 450L).coerceAtMost(totalMs)
                            )
                        }
                    }

                    val safeTitle = projectName.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "musica_tm" }
                    val exportsDir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "TMTimbres"
                    ).apply { mkdirs() }
                    val outFile = File(exportsDir, "${safeTitle}.wav")
                    writePcm16Wav(outFile, mixBuffer, sampleRate)
                    outFile
                }.getOrNull()
            }
            onDone(file)
        }
    }

    private fun addSynthNoteToMix(
        mixBuffer: DoubleArray,
        sampleRate: Int,
        midiNote: Int,
        velocity: Float,
        startMs: Long,
        endMs: Long
    ) {
        if (mixBuffer.isEmpty()) return
        val startIdx = ((startMs * sampleRate) / 1000L).toInt().coerceIn(0, mixBuffer.size - 1)
        val releaseTailSamples = (sampleRate * 0.25).toInt().coerceAtLeast(1)
        val endIdx = (((endMs * sampleRate) / 1000L).toInt() + releaseTailSamples).coerceIn(startIdx + 1, mixBuffer.size)
        val noteOffIdx = ((endMs * sampleRate) / 1000L).toInt().coerceIn(startIdx + 1, endIdx)
        val freq = 440.0 * 2.0.pow((midiNote - 69) / 12.0)
        val amp = velocity.coerceIn(0.1f, 1.0f) * 0.24

        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toDouble() / sampleRate
            val env = if (i < noteOffIdx) {
                val attack = ((i - startIdx) / (sampleRate * 0.015).coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
                attack * (0.65 + 0.35 * exp(-t * 1.4))
            } else {
                val rem = (endIdx - i).toDouble() / releaseTailSamples
                rem.coerceIn(0.0, 1.0) * 0.5
            }
            val wave = sin(2.0 * PI * freq * t) * 0.72 +
                sin(2.0 * PI * freq * 2.0 * t) * 0.20 +
                sin(2.0 * PI * freq * 3.0 * t) * 0.08
            mixBuffer[i] += wave * amp * env
        }
    }

    private fun writePcm16Wav(outFile: File, mixBuffer: DoubleArray, sampleRate: Int) {
        val dataSize = mixBuffer.size * 2
        FileOutputStream(outFile).use { fos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRate)
            header.putInt(sampleRate * 2)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            fos.write(header.array())

            val chunk = ByteArray(8192)
            val bb = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < mixBuffer.size) {
                bb.clear()
                while (bb.remaining() >= 2 && idx < mixBuffer.size) {
                    val sample = mixBuffer[idx].coerceIn(-1.0, 1.0)
                    bb.putShort((sample * Short.MAX_VALUE).toInt().toShort())
                    idx++
                }
                fos.write(chunk, 0, bb.position())
            }
        }
        runCatching {
            RandomAccessFile(outFile, "rw").use { raf ->
                raf.seek(4)
                raf.writeInt(Integer.reverseBytes(36 + dataSize))
            }
        }
    }

    private fun clipboardRead(): String {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        return cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
    }

    private fun clipboardWrite(label: String, text: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun hideBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applyOrientation(mode: String) {
        requestedOrientation = when (mode) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hideBars()

        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val orient = prefs.getString(K_ORIENT, "auto") ?: "auto"
        applyOrientation(orient)

        val concurrent = prefs.getBoolean(K_CONCURRENT, true)
        currentBufferBursts = prefs.getInt(K_BUFFER_BURSTS, 2).coerceIn(1, 6)
        autoConnectMidiEnabled = prefs.getBoolean(K_AUTO_MIDI, true)

        requestAudioFocus(concurrent)
        nativeStartAudio()
        setupMidi()
        refreshAudio(autoPreferPlate = true)
        CATEGORIES.forEach { File(filesDir, "soundfonts/$it").mkdirs() }

        val vol = prefs.getFloat(K_VOL, 0.85f).coerceIn(0f, 1f)
        val oct = prefs.getInt(K_OCT, 3).coerceIn(1, 6)
        val layers = ensureTwelveLayers(deserializeLayers(prefs.getString(K_LAYERS, null)))
        val legacyMap = parseMap(prefs.getString(K_MIDI_MAP, null))
        val profiles = loadProfiles(prefs, legacyMap)
        val activeProf = prefs.getString(K_ACTIVE_PROF, null)?.trim()?.takeIf { it.isNotBlank() }
            ?: profiles.keys.firstOrNull() ?: "Controlador Padrão"
        val scenes = loadScenes(prefs)
        val activeScene = prefs.getString(K_ACTIVE_SCENE, "Cena Padrão") ?: "Cena Padrão"
        val setlist = loadSetlist(prefs)

        nativeSetMasterGain(vol)
        applyLayersNative(layers)

        setContent {
            TmTimbresApp(
                initialChordsText = prefs.getString(K_CHORDS, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: "",
                initialMasterVolume = vol,
                initialOctave = oct,
                initialLayers = layers,
                initialMidiMap = profiles[activeProf] ?: legacyMap,
                initialMidiProfiles = profiles,
                initialActiveProfileName = activeProf,
                initialScenes = scenes,
                initialActiveSceneName = activeScene,
                initialSetlist = setlist,
                initialSelectedAudioId = prefs.getInt(K_AUDIO_ID, -1),
                initialBufferBursts = currentBufferBursts,
                initialAutoConnectMidi = autoConnectMidiEnabled,
                initialConcurrentAudio = concurrent,
                initialGeminiApiKey = prefs.getString(K_AI_KEY, "") ?: "",
                initialOrientationMode = orient,
                onPasteClipboard = ::clipboardRead,
                onCopyClipboard = ::clipboardWrite,
                onSelectOrientationMode = { m ->
                    prefs.edit().putString(K_ORIENT, m).apply()
                    applyOrientation(m)
                },
                onSaveGeminiApiKey = { k -> prefs.edit().putString(K_AI_KEY, k.trim()).apply() },
                midiDevices = midiDevices,
                activeMidiIds = activeMidiIds,
                audioDevices = audioDevices,
                onToggleMidiDevice = ::toggleMidi,
                onRegisterMidiDetected = { onMidiAdded = it },
                onRegisterMidiDisconnected = { onMidiRemoved = it },
                onRegisterAutoAudioSelected = { onAutoAudioSelected = it },
                onRefreshAudioDevices = { refreshAudio(autoPreferPlate = true) },
                onGetLatencyMs = ::nativeGetEstimatedLatencyMs,
                onSelectAudioDevice = { id, bursts, autoMidi, conc ->
                    currentBufferBursts = bursts.coerceIn(1, 6)
                    autoConnectMidiEnabled = autoMidi
                    prefs.edit()
                        .putInt(K_AUDIO_ID, id)
                        .putInt(K_BUFFER_BURSTS, currentBufferBursts)
                        .putBoolean(K_AUTO_MIDI, autoMidi)
                        .putBoolean(K_CONCURRENT, conc)
                        .apply()
                    applyAudio(id, currentBufferBursts, conc)
                },
                onListSavedSfs = ::listSavedSfs,
                onLoadLayerSfPath = ::loadSfPath,
                onRegisterMidiHandler = { onMidiCode = it },
                onRefreshMidi = { refreshMidi(false) },
                onPickSoundFontForLayer = ::importSf,
                onLayerChanged = ::applySingleLayerNative,
                onApplyFullLayers = ::applyLayersNative,
                onSaveAllConfig = { lList, mVol, bOct, mMap, profs, aProf, scns, aScn ->
                    prefs.edit()
                        .putString(K_LAYERS, serializeLayers(ensureTwelveLayers(lList)))
                        .putString(K_MIDI_MAP, serializeMap(mMap))
                        .putFloat(K_VOL, mVol)
                        .putInt(K_OCT, bOct)
                        .apply()
                    saveProfiles(prefs, profs, aProf)
                    saveScenes(prefs, scns, aScn)
                },
                onSaveSetlist = { list -> saveSetlist(prefs, list) },
                onExportBackupJson = ::buildBackup,
                onImportBackupJson = ::parseBackup,
                onNoteOn = ::safeNoteOn,
                onNoteOff = ::safeNoteOff,
                onPitchBend = ::nativeSetPitchBend,
                onSustain = ::safeSetSustain,
                onMasterGain = { g ->
                    nativeSetMasterGain(g)
                    prefs.edit().putFloat(K_VOL, g.coerceIn(0f, 1f)).apply()
                },
                onAllNotesOff = ::safeAllNotesOff,
                onSaveChords = { txt -> prefs.edit().putString(K_CHORDS, txt).apply() },
                onStartMicCapture = ::startMicCapture,
                onStopMicCapture = ::stopMicCapture,
                onExportWav = ::renderAndExportWav
            )
        }
    }

    private fun applySingleLayerNative(l: LayerUiState) {
        nativeSetLayerConfig(
            l.index,
            l.enabled,
            l.presetIndex.coerceAtLeast(0),
            l.minKey,
            l.maxKey,
            l.octaveOffset,
            l.volume01
        )
    }

    private fun applyLayersNative(list: List<LayerUiState>) {
        ensureTwelveLayers(list).forEach { l ->
            if (l.sfPath.isNotBlank() && File(l.sfPath).exists()) {
                nativeLoadLayerSoundFont(l.index, l.sfPath)
            }
            applySingleLayerNative(l)
        }
    }

    private fun parseMap(raw: String?): MutableMap<String, String> =
        raw?.split(";")?.mapNotNull {
            val i = it.indexOf("=")
            if (i > 0) it.substring(0, i).trim() to it.substring(i + 1).trim() else null
        }?.toMap()?.toMutableMap() ?: mutableMapOf()

    private fun serializeMap(map: Map<String, String>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    private fun loadProfiles(prefs: SharedPreferences, fallback: Map<String, String>): MutableMap<String, MutableMap<String, String>> {
        val out = mutableMapOf<String, MutableMap<String, String>>()
        prefs.getString(K_PROFILES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { k -> if (k.isNotBlank()) out[k.trim()] = parseMap(obj.optString(k, "")) }
            }
        }
        if (out.isEmpty()) out["Controlador Padrão"] = fallback.toMutableMap()
        return out
    }

    private fun saveProfiles(prefs: SharedPreferences, profs: Map<String, Map<String, String>>, active: String) {
        val obj = JSONObject().apply { profs.forEach { (k, v) -> put(k, serializeMap(v)) } }
        prefs.edit().putString(K_PROFILES, obj.toString()).putString(K_ACTIVE_PROF, active).apply()
    }

    private fun serializeLayers(list: List<LayerUiState>): String =
        ensureTwelveLayers(list).joinToString("|") { l ->
            listOf(
                l.index,
                if (l.enabled) 1 else 0,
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

    private fun deserializeLayers(raw: String?): List<LayerUiState> {
        val base = MutableList(TOTAL_LAYER_SLOTS) { LayerUiState(it, enabled = false, presetIndex = -1) }
        raw?.split("|")?.forEach { entry ->
            val p = entry.split("~~")
            val idx = p.getOrNull(0)?.toIntOrNull()
            if (p.size >= 9 && idx != null && idx in 0 until TOTAL_LAYER_SLOTS) {
                val pIdx = p[4].toIntOrNull() ?: -1
                val minK = (p[6].toIntOrNull() ?: 0).coerceIn(0, 127)
                val maxK = (p[7].toIntOrNull() ?: 127).coerceIn(minK, 127)
                base[idx] = LayerUiState(
                    index = idx,
                    enabled = p[1] == "1",
                    sfPath = p[2],
                    sfLabel = p[3],
                    presetIndex = if (pIdx >= 0) pIdx else -1,
                    presetName = p[5],
                    minKey = minK,
                    maxKey = maxK,
                    octaveOffset = (p[8].toIntOrNull() ?: 0).coerceIn(-3, 3),
                    volume01 = (p.getOrNull(9)?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                )
            }
        }
        return base
    }

    private fun loadScenes(prefs: SharedPreferences): MutableMap<String, List<LayerUiState>> {
        val out = mutableMapOf<String, List<LayerUiState>>()
        prefs.getString(K_SCENES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { k ->
                    if (k.isNotBlank()) out[k.trim()] = ensureTwelveLayers(deserializeLayers(obj.optString(k, "")))
                }
            }
        }
        return out
    }

    private fun saveScenes(prefs: SharedPreferences, scenes: Map<String, List<LayerUiState>>, active: String) {
        val obj = JSONObject().apply { scenes.forEach { (k, v) -> put(k, serializeLayers(v)) } }
        prefs.edit().putString(K_SCENES, obj.toString()).putString(K_ACTIVE_SCENE, active).apply()
    }

    private fun loadSetlist(prefs: SharedPreferences): MutableList<SetlistSong> {
        val out = mutableListOf<SetlistSong>()
        prefs.getString(K_SETLIST, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    if (title.isNotBlank()) {
                        out.add(
                            SetlistSong(
                                title = title,
                                songKey = o.optString("songKey", "C"),
                                bpm = o.optInt("bpm", 72).coerceIn(50, 190),
                                sceneName = o.optString("sceneName", "Cena Padrão"),
                                chords = o.optString("chords", "")
                            )
                        )
                    }
                }
            }
        }
        return out
    }

    private fun saveSetlist(prefs: SharedPreferences, list: List<SetlistSong>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("title", s.title)
                    put("songKey", s.songKey)
                    put("bpm", s.bpm)
                    put("sceneName", s.sceneName)
                    put("chords", s.chords)
                }
            )
        }
        prefs.edit().putString(K_SETLIST, arr.toString()).apply()
    }

    private fun buildBackup(
        profs: Map<String, Map<String, String>>,
        activeProf: String,
        scns: Map<String, List<LayerUiState>>,
        activeScn: String
    ): String = JSONObject().apply {
        put("version", 1)
        put("activeProfile", activeProf)
        put("activeScene", activeScn)
        put("midiProfiles", JSONObject().apply { profs.forEach { (k, v) -> put(k, serializeMap(v)) } })
        put("scenes", JSONObject().apply { scns.forEach { (k, v) -> put(k, serializeLayers(v)) } })
    }.toString()

    private fun parseBackup(raw: String): BackupBundle? = runCatching {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return@runCatching null
        val root = JSONObject(trimmed)
        val profs = mutableMapOf<String, MutableMap<String, String>>().apply {
            root.optJSONObject("midiProfiles")?.let { o ->
                o.keys().forEach { k -> if (k.isNotBlank()) put(k.trim(), parseMap(o.optString(k, ""))) }
            }
        }
        val scns = mutableMapOf<String, List<LayerUiState>>().apply {
            root.optJSONObject("scenes")?.let { o ->
                o.keys().forEach { k ->
                    if (k.isNotBlank()) put(k.trim(), ensureTwelveLayers(deserializeLayers(o.optString(k, ""))))
                }
            }
        }
        BackupBundle(profs, scns, root.optString("activeProfile", ""), root.optString("activeScene", ""))
    }.getOrNull()

    private fun requestAudioFocus(concurrent: Boolean) {
        val am = audioManager ?: return
        am.mode = AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
            null,
            AudioManager.STREAM_MUSIC,
            if (concurrent) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK else AudioManager.AUDIOFOCUS_GAIN
        )
    }

    private fun refreshAudio(autoPreferPlate: Boolean = false) {
        val am = audioManager ?: return
        scope.launch {
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { dev ->
                    val isUsb = dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                        dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY ||
                        dev.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    val typeName = when (dev.type) {
                        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Placa / Áudio USB"
                        AudioDeviceInfo.TYPE_USB_HEADSET -> "Placa / DAC USB"
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Áudio"
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Fone com Fio"
                        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset com Fio"
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Alto-falante do Celular"
                        else -> "Saída (${dev.type})"
                    }
                    val prod = dev.productName?.toString()?.takeIf { it.isNotBlank() }
                    AudioDeviceEntry(
                        id = dev.id,
                        label = if (prod != null && prod != typeName) "$prod ($typeName)" else typeName,
                        typeName = typeName,
                        isUsbPlate = isUsb
                    )
                }
            } else emptyList()
            audioDevices.clear()
            audioDevices.addAll(list)

            if (autoPreferPlate) {
                val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val preferredPlate = list.firstOrNull { it.isUsbPlate }
                val savedId = prefs.getInt(K_AUDIO_ID, -1)
                val chosen = preferredPlate ?: list.firstOrNull { it.id == savedId } ?: list.firstOrNull()
                if (chosen != null) {
                    val conc = prefs.getBoolean(K_CONCURRENT, true)
                    prefs.edit().putInt(K_AUDIO_ID, chosen.id).apply()
                    applyAudio(chosen.id, currentBufferBursts, conc)
                    onAutoAudioSelected?.invoke(chosen.id, chosen.label)
                }
            }
        }
    }

    private fun applyAudio(devId: Int, bursts: Int, concurrent: Boolean) {
        requestAudioFocus(concurrent)
        @Suppress("DEPRECATION")
        audioManager?.isSpeakerphoneOn = (devId <= 0)
        nativeSetAudioOutputConfig(if (devId > 0) devId else 0, bursts.coerceIn(1, 6))
    }

    private fun listSavedSfs(): List<SavedSfItem> = CATEGORIES.flatMap { cat ->
        File(filesDir, "soundfonts/$cat").listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }
            ?.map { SavedSfItem(cat, it.name, it.absolutePath) } ?: emptyList()
    }

    private fun readPresets(layerIdx: Int): List<String> =
        (0 until nativeGetLayerPresetCount(layerIdx).coerceAtLeast(0)).map { i ->
            nativeGetLayerPresetName(layerIdx, i).ifBlank { "Timbre ${i + 1}" }
        }

    private fun loadSfPath(layerIdx: Int, path: String, label: String, onResult: (LayerSfLoadResult) -> Unit) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    if (!nativeLoadLayerSoundFont(layerIdx, path)) LayerSfLoadResult(false, path, label, emptyList())
                    else LayerSfLoadResult(true, path, label, readPresets(layerIdx))
                }.getOrElse { LayerSfLoadResult(false, path, label, emptyList()) }
            }
            onResult(res)
        }
    }

    private fun importSf(layerIdx: Int, uri: Uri, onResult: (LayerSfLoadResult) -> Unit) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val name = contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (i >= 0 && c.moveToFirst()) c.getString(i) else null
                    } ?: (uri.lastPathSegment ?: "soundfont.sf2")
                    val lower = name.lowercase()
                    val cat = when {
                        listOf("piano", "rhodes", "upright", "grand").any { lower.contains(it) } -> "pianos"
                        listOf("string", "viol", "cello", "orch").any { lower.contains(it) } -> "strings"
                        listOf("pad", "ambient", "synth", "choir").any { lower.contains(it) } -> "pad"
                        else -> "outros"
                    }
                    val out = File(filesDir, "soundfonts/$cat").apply { mkdirs() }.resolve(name)
                    contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { inp.copyTo(it) } }
                        ?: return@withContext LayerSfLoadResult(false, "", name, emptyList())
                    if (!nativeLoadLayerSoundFont(layerIdx, out.absolutePath)) LayerSfLoadResult(false, out.absolutePath, name, emptyList())
                    else LayerSfLoadResult(true, out.absolutePath, "$cat/$name", readPresets(layerIdx))
                }.getOrElse { LayerSfLoadResult(false, "", "Erro ao carregar .sf2", emptyList()) }
            }
            onResult(res)
        }
    }

    private fun makeMidi(info: MidiDeviceInfo) =
        MidiDeviceEntry(info.id, info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Teclado MIDI #${info.id}", info)

    private fun setupMidi() {
        val mgr = getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
        midiManager = mgr
        val cb = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(d: MidiDeviceInfo) {
                val e = makeMidi(d)
                mainHandler.post {
                    if (midiDevices.none { it.id == e.id }) midiDevices.add(e)
                    if (autoConnectMidiEnabled) {
                        toggleMidi(e, true)
                        Toast.makeText(this@MainActivity, "MIDI conectado: ${e.name}", Toast.LENGTH_SHORT).show()
                    }
                    onMidiAdded?.invoke(e)
                }
            }

            override fun onDeviceRemoved(d: MidiDeviceInfo) {
                val nm = d.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI #${d.id}"
                mainHandler.post {
                    val active = activeMidiIds.remove(d.id)
                    openedMidiDevices.remove(d.id)?.close()
                    midiDevices.removeAll { it.id == d.id }
                    safeAllNotesOff()
                    if (active) onMidiRemoved?.invoke(nm)
                }
            }
        }
        deviceCallback = cb
        @Suppress("DEPRECATION")
        mgr.registerDeviceCallback(cb, midiIoHandler)
        refreshMidi(notify = false, autoConnectOnStart = autoConnectMidiEnabled)
    }

    private fun refreshMidi(notify: Boolean, autoConnectOnStart: Boolean = false) {
        val mgr = midiManager ?: return
        midiIoHandler.post {
            @Suppress("DEPRECATION")
            val entries = mgr.devices.map(::makeMidi)
            val ids = entries.map { it.id }.toSet()
            mainHandler.post {
                midiDevices.removeAll { it.id !in ids }
                activeMidiIds.removeAll { it.id !in ids }
                entries.forEach { e ->
                    if (midiDevices.none { it.id == e.id }) {
                        midiDevices.add(e)
                        if (autoConnectOnStart) {
                            toggleMidi(e, true)
                        } else if (notify) {
                            onMidiAdded?.invoke(e)
                        }
                    }
                }
            }
        }
    }

    private fun toggleMidi(entry: MidiDeviceEntry, enable: Boolean) {
        val mgr = midiManager ?: return
        if (enable) {
            if (!activeMidiIds.contains(entry.id)) activeMidiIds.add(entry.id)
            if (!openedMidiDevices.containsKey(entry.id)) {
                mgr.openDevice(entry.info, { dev ->
                    if (dev == null) return@openDevice
                    openedMidiDevices[entry.id] = dev
                    for (p in 0 until entry.info.outputPortCount) {
                        dev.openOutputPort(p)?.connect(object : MidiReceiver() {
                            override fun onSend(msg: ByteArray, off: Int, cnt: Int, ts: Long) {
                                if (activeMidiIds.contains(entry.id)) parseMidi(msg, off, cnt)
                            }
                        })
                    }
                }, midiIoHandler)
            }
        } else {
            activeMidiIds.remove(entry.id)
            midiIoHandler.post { openedMidiDevices.remove(entry.id)?.close() }
            safeAllNotesOff()
        }
    }

    private fun parseMidi(msg: ByteArray, offset: Int, count: Int) {
        var i = offset
        val end = offset + count
        while (i < end) {
            val st = msg[i].toInt() and 0xFF
            if (st >= 0xF8) {
                i++
                continue
            }
            when (st and 0xF0) {
                0x90 -> {
                    if (i + 2 < end) {
                        val n = msg[i + 1].toInt() and 0x7F
                        val v = msg[i + 2].toInt() and 0x7F
                        if (v == 0) {
                            mainHandler.post { onMidiCode?.invoke("NOTE_OFF:$n", 0) }
                            safeNoteOff(n)
                        } else {
                            mainHandler.post { onMidiCode?.invoke("NOTE:$n", v) }
                            safeNoteOn(n, v / 127f)
                        }
                    }
                    i += 3
                }

                0x80 -> {
                    if (i + 2 < end) {
                        val n = msg[i + 1].toInt() and 0x7F
                        mainHandler.post { onMidiCode?.invoke("NOTE_OFF:$n", 0) }
                        safeNoteOff(n)
                    }
                    i += 3
                }

                0xB0 -> {
                    if (i + 2 < end) {
                        val cc = msg[i + 1].toInt() and 0x7F
                        val v7 = msg[i + 2].toInt() and 0x7F
                        if (cc == 64 || cc == 66) {
                            val down = v7 >= 64
                            safeSetSustain(down)
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        } else if (cc == 120 || cc == 123) {
                            safeAllNotesOff()
                            mainHandler.post { onMidiCode?.invoke("PANIC", 0) }
                        } else {
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        }
                    }
                    i += 3
                }

                0xE0 -> {
                    if (i + 2 < end) {
                        nativeSetPitchBend(((msg[i + 2].toInt() and 0x7F) shl 7) or (msg[i + 1].toInt() and 0x7F))
                    }
                    i += 3
                }

                else -> i++
            }
        }
    }

    override fun onPause() {
        super.onPause()
        safeAllNotesOff()
    }

    override fun onDestroy() {
        stopMicCapture()
        safeAllNotesOff()
        scope.cancel()
        openedMidiDevices.values.forEach { runCatching { it.close() } }
        openedMidiDevices.clear()
        deviceCallback?.let { runCatching { midiManager?.unregisterDeviceCallback(it) } }
        midiIoThread.quitSafely()
        nativeStopAudio()
        super.onDestroy()
    }
}

private suspend fun askGemini(apiKey: String, prompt: String, chords: String): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) return@withContext "Cole sua chave da API Gemini acima para usar o assistente."
    runCatching {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${Uri.encode(apiKey.trim())}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }
        val text = buildString {
            append("Assistente de teclado e harmonia em português.\n")
            if (chords.isNotBlank()) append("Cifras atuais:\n$chords\n\n")
            append("Pedido: $prompt")
        }
        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text))))
        )
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
            it.write(body.toString())
            it.flush()
        }
        val code = conn.responseCode
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.use { BufferedReader(InputStreamReader(it)).readText() }
            .orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            "Erro da API ($code)."
        } else {
            JSONObject(raw)
                .optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                ?.optString("text")?.trim()
                .takeUnless { it.isNullOrBlank() } ?: "Sem resposta."
        }
    }.getOrElse { "Falha de rede: ${it.message}" }
}

private fun noteName(midi: Int): String {
    val safeMidi = midi.coerceIn(0, 127)
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[safeMidi % 12]}${(safeMidi / 12) - 1}"
}

private fun buildPadsForKey(rootKey: String): List<PadPresetItem> {
    val rootOffsets = mapOf(
        "C" to 0,
        "D" to 2,
        "E" to 4,
        "F" to 5,
        "G" to 7,
        "A" to 9,
        "B" to 11,
        "Bb" to 10
    )
    val base = rootOffsets[rootKey] ?: 0
    fun chordNotes(semi: Int, intervals: List<Int>): List<Int> =
        intervals.map { (36 + base + semi + it).coerceIn(24, 84) }

    fun degreeLabel(semi: Int, suffix: String): String {
        val names = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        return "${names[(base + semi) % 12]}$suffix"
    }

    return listOf(
        PadPresetItem("${degreeLabel(0, "")} Pad", "I", chordNotes(0, listOf(0, 12, 19, 24, 28)), Color(0xFFFFB300)),
        PadPresetItem("${degreeLabel(7, "")} Pad", "V", chordNotes(7, listOf(0, 12, 19, 24, 28)), Color(0xFF38BDF8)),
        PadPresetItem("${degreeLabel(9, "m")} Pad", "vi", chordNotes(9, listOf(0, 12, 15, 19, 24)), Color(0xFF4CAF50)),
        PadPresetItem("${degreeLabel(5, "")} Pad", "IV", chordNotes(5, listOf(0, 12, 19, 24, 28)), Color(0xFFF472B6)),
        PadPresetItem("${degreeLabel(2, "m")} Pad", "ii", chordNotes(2, listOf(0, 12, 15, 19, 24)), Color(0xFFA78BFA)),
        PadPresetItem("${degreeLabel(4, "m")} Pad", "iii", chordNotes(4, listOf(0, 12, 15, 19, 24)), Color(0xFFFB7185)),
        PadPresetItem("${degreeLabel(10, "")} Pad", "bVII", chordNotes(10, listOf(0, 12, 19, 24, 28)), Color(0xFF26A69A)),
        PadPresetItem("${degreeLabel(0, "sus2")} Pad", "Isus2", chordNotes(0, listOf(0, 7, 12, 14, 19)), Color(0xFFFF7043))
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TunedWebView(
    url: String,
    zoomPercent: Int,
    desktopUserAgent: Boolean,
    hideYouTubeHeader: Boolean = false,
    modifier: Modifier = Modifier
) {
    val mobileUa = remember {
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
    val desktopUa = remember {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
    val targetUa = if (desktopUserAgent) desktopUa else mobileUa

    fun injectYtCleanCss(wv: WebView?, loadedUrl: String?) {
        if (!hideYouTubeHeader) return
        if (loadedUrl?.contains("youtube.com", ignoreCase = true) == true || wv?.url?.contains("youtube.com", ignoreCase = true) == true) {
            wv?.evaluateJavascript(
                """
                (function() {
                    var style = document.createElement('style');
                    style.innerHTML = 'ytm-mobile-topbar-renderer, #masthead, .mobile-topbar-header { display: none !important; }';
                    document.head.appendChild(style);
                })();
                """.trimIndent(),
                null
            )
        }
    }

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportZoom(true)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString = targetUa
                setInitialScale(zoomPercent.coerceIn(45, 150))
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                        super.onPageFinished(view, loadedUrl)
                        view?.setInitialScale(zoomPercent.coerceIn(45, 150))
                        injectYtCleanCss(view, loadedUrl)
                    }
                }
                loadUrl(url)
            }
        },
        update = { wv ->
            if (wv.settings.userAgentString != targetUa) {
                wv.settings.userAgentString = targetUa
                wv.reload()
            } else if (wv.url != url) {
                wv.loadUrl(url)
            }
            wv.setInitialScale(zoomPercent.coerceIn(45, 150))
            injectYtCleanCss(wv, wv.url)
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
    )
}

@Composable
private fun ChannelFader(
    value: Float,
    active: Boolean,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .pointerInput(active) {
                detectVerticalDragGestures(onDragEnd = onDone, onDragCancel = onDone) { ch, dy ->
                    ch.consume()
                    onChange((value - dy / size.height.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .combinedClickable(
                onClick = {
                    onChange(if (value > 0.05f) 0f else 1f)
                    onDone()
                },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        val travel = (maxHeight - 20.dp).coerceAtLeast(1.dp)
        Column(
            Modifier.fillMaxHeight().align(Alignment.CenterStart),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("100", "75", "50", "25", "0").forEach { mark ->
                Text(mark, fontSize = 7.sp, color = Color(0xFF94A3B8), lineHeight = 8.sp)
            }
        }
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0C1017))
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = travel * (1f - value.coerceIn(0f, 1f)))
                .width(36.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (active) Color(0xFFFFB300) else Color(0xFF78909C))
        )
    }
}

@Composable
private fun Mini61KeyVisualizer(
    pressedNotes: List<Int>,
    activeLayers: List<LayerUiState>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val startMidi = 36
    val endMidi = 96
    val whiteNotes = remember {
        (startMidi..endMidi).filter { (it % 12) in setOf(0, 2, 4, 5, 7, 9, 11) }
    }
    val blackNotes = remember {
        whiteNotes.mapIndexedNotNull { whiteIdx, midi ->
            val next = midi + 1
            if (next <= endMidi && (next % 12) in setOf(1, 3, 6, 8, 10)) whiteIdx to next else null
        }
    }
    val zoneColors = listOf(
        Color(0xFFFFB300),
        Color(0xFF38BDF8),
        Color(0xFF4CAF50),
        Color(0xFFF472B6),
        Color(0xFFA78BFA),
        Color(0xFFFB7185)
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF070A0F))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
            .padding(3.dp)
    ) {
        val minKeyWidth = 22.dp
        val computedWidth = maxWidth / whiteNotes.size.toFloat()
        val kw = if (computed
