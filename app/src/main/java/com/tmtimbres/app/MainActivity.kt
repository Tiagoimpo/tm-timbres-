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
    for (item in source) {
        if (item.index in 0 until TOTAL_LAYER_SLOTS) {
            val safeMin = item.minKey.coerceIn(0, 127)
            val safeMax = item.maxKey.coerceIn(safeMin, 127)
            result[item.index] = item.copy(
                minKey = safeMin,
                maxKey = safeMax,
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
    @Volatile private var invertSustainPolarity = false
    private val noteLock = Any()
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
        private const val K_INV_SUSTAIN = "invert_sustain_polarity_v1"
        private val CATEGORIES = listOf("pianos", "strings", "pad", "outros")
    }

    fun isSustainInverted(): Boolean = invertSustainPolarity

    fun setSustainInverted(invert: Boolean) {
        invertSustainPolarity = invert
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(K_INV_SUSTAIN, invert)
            .apply()
        safeAllNotesOff()
    }

    fun safeNoteOn(key: Int, velocity: Float) {
        val k = key.coerceIn(0, 127)
        synchronized(noteLock) {
            heldNotes.add(k)
            sustainedNotes.remove(k)
        }
        nativeNoteOn(k, velocity.coerceIn(0.05f, 1.0f))
    }

    fun safeNoteOff(key: Int) {
        val k = key.coerceIn(0, 127)
        synchronized(noteLock) {
            heldNotes.remove(k)
            if (sustainDownState) {
                sustainedNotes.add(k)
                return
            }
        }
        nativeNoteOff(k)
    }

    fun safeSetSustain(down: Boolean) {
        val effectiveDown = if (invertSustainPolarity) !down else down
        if (sustainDownState == effectiveDown) return
        sustainDownState = effectiveDown
        nativeSetSustain(effectiveDown)
        if (!effectiveDown) {
            val toRelease: List<Int>
            synchronized(noteLock) {
                toRelease = sustainedNotes.filter { !heldNotes.contains(it) }
                sustainedNotes.clear()
            }
            for (note in toRelease) {
                nativeNoteOff(note)
            }
        }
    }

    fun safeAllNotesOff() {
        val allToRelease: List<Int>
        synchronized(noteLock) {
            sustainDownState = false
            allToRelease = (heldNotes + sustainedNotes).distinct()
            heldNotes.clear()
            sustainedNotes.clear()
        }
        nativeSetSustain(false)
        for (note in allToRelease) {
            nativeNoteOff(note)
        }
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
                synchronized(micBufferOut) { micBufferOut.reset() }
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

                    for (tr in tracks) {
                        if (!tr.muted && tr.sourceType == "VOZ / MIC" && tr.pcmBytes.size >= 2) {
                            val bb = ByteBuffer.wrap(tr.pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                            var i = 0
                            while (bb.remaining() >= 2 && i < totalSamples) {
                                val s = bb.short / 32768.0
                                mixBuffer[i] += s * 0.85
                                i++
                            }
                        }
                    }

                    for (tr in tracks) {
                        if (!tr.muted && tr.sourceType != "VOZ / MIC") {
                            val activeMap = mutableMapOf<Int, Pair<Long, Float>>()
                            val sorted = tr.events.sortedBy { it.timeMs }
                            for (ev in sorted) {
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
                            for ((key, startPair) in activeMap.entries) {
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

        invertSustainPolarity = prefs.getBoolean(K_INV_SUSTAIN, false)
        val concurrent = prefs.getBoolean(K_CONCURRENT, true)
        currentBufferBursts = prefs.getInt(K_BUFFER_BURSTS, 2).coerceIn(1, 6)
        autoConnectMidiEnabled = prefs.getBoolean(K_AUTO_MIDI, true)

        requestAudioFocus(concurrent)
        nativeStartAudio()
        setupMidi()
        refreshAudio(autoPreferPlate = true)
        for (cat in CATEGORIES) {
            File(filesDir, "soundfonts/$cat").mkdirs()
        }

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
                initialInvertSustain = invertSustainPolarity,
                onToggleInvertSustain = ::setSustainInverted,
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
        for (l in ensureTwelveLayers(list)) {
            if (l.sfPath.isNotBlank() && File(l.sfPath).exists()) {
                nativeLoadLayerSoundFont(l.index, l.sfPath)
            }
            applySingleLayerNative(l)
        }
    }

    private fun parseMap(raw: String?): MutableMap<String, String> {
        val result = mutableMapOf<String, String>()
        if (raw != null) {
            for (part in raw.split(";")) {
                val i = part.indexOf("=")
                if (i > 0) {
                    result[part.substring(0, i).trim()] = part.substring(i + 1).trim()
                }
            }
        }
        return result
    }

    private fun serializeMap(map: Map<String, String>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    private fun loadProfiles(prefs: SharedPreferences, fallback: Map<String, String>): MutableMap<String, MutableMap<String, String>> {
        val out = mutableMapOf<String, MutableMap<String, String>>()
        prefs.getString(K_PROFILES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.isNotBlank()) out[k.trim()] = parseMap(obj.optString(k, ""))
                }
            }
        }
        if (out.isEmpty()) out["Controlador Padrão"] = fallback.toMutableMap()
        return out
    }

    private fun saveProfiles(prefs: SharedPreferences, profs: Map<String, Map<String, String>>, active: String) {
        val obj = JSONObject()
        for (entry in profs.entries) {
            obj.put(entry.key, serializeMap(entry.value))
        }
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
        if (raw != null) {
            for (entry in raw.split("|")) {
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
        }
        return base
    }

    private fun loadScenes(prefs: SharedPreferences): MutableMap<String, List<LayerUiState>> {
        val out = mutableMapOf<String, List<LayerUiState>>()
        prefs.getString(K_SCENES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.isNotBlank()) out[k.trim()] = ensureTwelveLayers(deserializeLayers(obj.optString(k, "")))
                }
            }
        }
        return out
    }

    private fun saveScenes(prefs: SharedPreferences, scenes: Map<String, List<LayerUiState>>, active: String) {
        val obj = JSONObject()
        for (entry in scenes.entries) {
            obj.put(entry.key, serializeLayers(entry.value))
        }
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
        for (s in list) {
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
    ): String {
        val profObj = JSONObject()
        for (entry in profs.entries) {
            profObj.put(entry.key, serializeMap(entry.value))
        }
        val scnObj = JSONObject()
        for (entry in scns.entries) {
            scnObj.put(entry.key, serializeLayers(entry.value))
        }
        return JSONObject().apply {
            put("version", 1)
            put("activeProfile", activeProf)
            put("activeScene", activeScn)
            put("midiProfiles", profObj)
            put("scenes", scnObj)
        }.toString()
    }

    private fun parseBackup(raw: String): BackupBundle? = runCatching {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return@runCatching null
        val root = JSONObject(trimmed)
        val profs = mutableMapOf<String, MutableMap<String, String>>().apply {
            root.optJSONObject("midiProfiles")?.let { o ->
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.isNotBlank()) put(k.trim(), parseMap(o.optString(k, "")))
                }
            }
        }
        val scns = mutableMapOf<String, List<LayerUiState>>().apply {
            root.optJSONObject("scenes")?.let { o ->
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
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
                    midiIoHandler.post { runCatching { openedMidiDevices.remove(d.id)?.close() } }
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
                for (e in entries) {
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
            midiIoHandler.post { runCatching { openedMidiDevices.remove(entry.id)?.close() } }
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
                        when (cc) {
                            64, 66 -> {
                                val rawDown = v7 >= 64
                                val effectiveDown = if (invertSustainPolarity) !rawDown else rawDown
                                safeSetSustain(rawDown)
                                mainHandler.post { onMidiCode?.invoke("CC:$cc", if (effectiveDown) 127 else 0) }
                            }
                            120, 123 -> {
                                safeAllNotesOff()
                                mainHandler.post { onMidiCode?.invoke("PANIC", 0) }
                            }
                            else -> {
                                mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                            }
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
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        for (dev in openedMidiDevices.values) {
            runCatching { dev.close() }
        }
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
            for (mark in listOf("100", "75", "50", "25", "0")) {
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
        val kw = if (computedWidth < minKeyWidth) minKeyWidth else computedWidth
        val bw = kw * 0.62f
        val bh = maxHeight * 0.58f
        val scrollState = rememberScrollState()

        Box(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
        ) {
            Box(Modifier.width(kw * whiteNotes.size).fillMaxHeight()) {
                Row(Modifier.fillMaxSize()) {
                    for (n in whiteNotes) {
                        val down = pressedNotes.contains(n)
                        val matchingZones = activeLayers.filter { n in it.minKey..it.maxKey }
                        val whiteBg = if (down) {
                            Brush.verticalGradient(listOf(Color(0xFFFFCA28), Color(0xFFF59E0B)))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1)))
                        }
                        Box(
                            Modifier
                                .width(kw)
                                .fillMaxHeight()
                                .padding(horizontal = 0.5.dp)
                                .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                                .background(whiteBg)
                                .pointerInput(n) {
                                    detectTapGestures(
                                        onPress = {
                                            onPressNote(n, 0.78f)
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                onReleaseNote(n)
                                            }
                                        }
                                    )
                                }
                        ) {
                            if (matchingZones.isNotEmpty()) {
                                Row(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 2.dp, start = 2.dp, end = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    for (z in matchingZones.take(3)) {
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(1.5.dp))
                                                .background(zoneColors[z.index % zoneColors.size])
                                        )
                                    }
                                }
                            }
                            Text(
                                noteName(n),
                                color = if (down) Color(0xFF090C10) else Color(0xFF334155),
                                fontSize = if (n % 12 == 0) 8.sp else 7.sp,
                                fontWeight = if (down || n % 12 == 0) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 3.dp)
                            )
                        }
                    }
                }

                for ((wi, n) in blackNotes) {
                    val down = pressedNotes.contains(n)
                    val blackBg = if (down) {
                        Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16)))
                    }
                    Box(
                        Modifier
                            .offset(x = kw * (wi + 1) - bw / 2f)
                            .width(bw)
                            .height(bh)
                            .zIndex(3f)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(blackBg)
                            .border(0.8.dp, if (down) Color(0xFF7DD3FC) else Color(0xFF334155), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .pointerInput(n) {
                                detectTapGestures(
                                    onPress = {
                                        onPressNote(n, 0.82f)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            onReleaseNote(n)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (down) {
                            Text(
                                noteName(n),
                                color = Color.White,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KontaktLevelMeter(
    level01: Float,
    muted: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clamped = if (muted) 0f else level01.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF090C11))
            .border(1.dp, Color(0xFF28303D), RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (!compact) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("SAÍDA / SINAL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1))
                Text(
                    if (muted) "MUTED" else "${(clamped * 100).toInt()}%",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (muted) Color(0xFFEF5350) else Color(0xFFFFB300)
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (compact) 6.dp else 10.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF151B24))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF2E7D32), Color(0xFFFFB300), Color(0xFFE53935))
                        )
                    )
            )
        }
    }
}

@Composable
private fun KontaktModuleCard(
    title: String,
    badge: String,
    accent: Color = Color(0xFFFFB300),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1A202C), Color(0xFF11151D)))
            )
            .border(1.dp, Color(0xFF2C3545), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF3F6FA))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0A0D12))
                    .border(1.dp, Color(0xFF2A3342), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badge, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            }
        }
        content()
    }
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
    initialSetlist: List<SetlistSong>,
    initialSelectedAudioId: Int,
    initialBufferBursts: Int,
    initialAutoConnectMidi: Boolean,
    initialConcurrentAudio: Boolean,
    initialGeminiApiKey: String,
    initialOrientationMode: String,
    initialInvertSustain: Boolean = false,
    onToggleInvertSustain: (Boolean) -> Unit = {},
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
    onLayerChanged: (LayerUiState) -> Unit,
    onApplyFullLayers: (List<LayerUiState>) -> Unit,
    onSaveAllConfig: (List<LayerUiState>, Float, Int, Map<String, String>, Map<String, Map<String, String>>, String, Map<String, List<LayerUiState>>, String) -> Unit,
    onSaveSetlist: (List<SetlistSong>) -> Unit,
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
    onExportWav: (String, List<DawTrackState>, (File?) -> Unit) -> Unit = { _, _, cb -> cb(null) }
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var studyTab by rememberSaveable { mutableIntStateOf(0) }
    var webZoom by rememberSaveable { mutableIntStateOf(78) }
    var desktopMode by remember { mutableStateOf(false) }

    var configSection by rememberSaveable { mutableStateOf("audio") }
    var orient by rememberSaveable { mutableStateOf(initialOrientationMode) }
    var invertSustain by rememberSaveable { mutableStateOf(initialInvertSustain) }
    var sfItems by remember { mutableStateOf(onListSavedSfs()) }
    var octave by remember { mutableIntStateOf(initialOctave.coerceIn(1, 6)) }
    var sustain by remember { mutableStateOf(false) }
    var masterVol by remember { mutableFloatStateOf(initialMasterVolume.coerceIn(0f, 1f)) }
    var muted by remember { mutableStateOf(false) }
    var audioId by remember { mutableIntStateOf(initialSelectedAudioId) }
    var bufferBursts by remember { mutableIntStateOf(initialBufferBursts.coerceIn(1, 6)) }
    var autoMidi by remember { mutableStateOf(initialAutoConnectMidi) }
    var concurrent by remember { mutableStateOf(initialConcurrentAudio) }
    var latencyMs by remember { mutableFloatStateOf(onGetLatencyMs()) }
    var pendingMidi by remember { mutableStateOf<MidiDeviceEntry?>(null) }
    var disconnectMsg by remember { mutableStateOf<String?>(null) }
    var lastMidiSignal by remember { mutableStateOf("AGUARDANDO") }
    var rhythm by rememberSaveable { mutableStateOf(GospelRhythm.ADORA_4_4) }
    var rhythmOn by remember { mutableStateOf(false) }
    var bpm by remember { mutableIntStateOf(GospelRhythm.ADORA_4_4.defaultBpm) }
    var rhythmVol by remember { mutableFloatStateOf(0.55f) }
    var step by remember { mutableIntStateOf(0) }
    val rhythmHandler = remember { Handler(Looper.getMainLooper()) }
    var rhythmRunnable by remember { mutableStateOf<Runnable?>(null) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply { addAll(ensureTwelveLayers(initialLayers)) }
    }
    var visibleFaders by rememberSaveable { mutableIntStateOf(4) }
    val faderSavedStates = remember { mutableStateMapOf<Int, Boolean>() }
    var padOnlyMode by remember { mutableStateOf(false) }
    var padVolume01 by remember { mutableFloatStateOf(0.75f) }
    var padOctaveOffset by remember { mutableIntStateOf(0) }
    var padSongKey by rememberSaveable { mutableStateOf("C") }
    var activePadKey by remember { mutableStateOf<String?>(null) }
    val activePadNotes = remember { mutableStateListOf<Int>() }
    var fadeJob by remember { mutableStateOf<Job?>(null) }
    var fadingOutPad by remember { mutableStateOf(false) }

    fun updateLayerAt(index: Int, transform: (LayerUiState) -> LayerUiState) {
        if (index !in layers.indices) return
        val base = layers[index]
        val candidate = transform(base)
        val updated = candidate.copy(
            index = index,
            volume01 = candidate.volume01.coerceIn(0f, 1f),
            octaveOffset = candidate.octaveOffset.coerceIn(-3, 3)
        )
        layers[index] = updated
        onLayerChanged(updated)
    }

    fun togglePadOnlyMode(enablePadOnly: Boolean) {
        if (enablePadOnly) {
            faderSavedStates.clear()
            for (i in 0 until FADER_SLOT_COUNT) {
                val prevEnabled = layers[i].enabled
                faderSavedStates[i] = prevEnabled
                if (prevEnabled) {
                    updateLayerAt(i) { it.copy(enabled = false) }
                }
            }
            updateLayerAt(PAD_SLOT_INDEX) {
                it.copy(
                    enabled = true,
                    volume01 = padVolume01,
                    octaveOffset = padOctaveOffset
                )
            }
            padOnlyMode = true
        } else {
            for (idx in 0 until FADER_SLOT_COUNT) {
                val wasEnabled = faderSavedStates[idx]
                if (wasEnabled != null && layers[idx].enabled != wasEnabled) {
                    updateLayerAt(idx) { it.copy(enabled = wasEnabled) }
                }
            }
            faderSavedStates.clear()
            padOnlyMode = false
        }
    }

    val presetsCache = remember { mutableStateMapOf<Int, List<String>>() }
    var previewLayerBackup by remember { mutableStateOf<LayerUiState?>(null) }
    var selectedSfGroup by remember { mutableStateOf<String?>(null) }

    var activeProf by remember { mutableStateOf(initialActiveProfileName) }
    val profiles = remember {
        mutableStateMapOf<String, MutableMap<String, String>>().apply {
            for (entry in initialMidiProfiles.entries) {
                val inner = mutableMapOf<String, String>()
                for (sub in entry.value.entries) {
                    inner[sub.key] = sub.value
                }
                put(entry.key, inner)
            }
        }
    }
    val midiMap = remember {
        mutableStateMapOf<String, String>().apply {
            val sourceMap = profiles[initialActiveProfileName] ?: initialMidiMap
            for (entry in sourceMap.entries) {
                put(entry.key, entry.value)
            }
        }
    }
    var activeScene by remember { mutableStateOf(initialActiveSceneName) }
    val scenes = remember {
        mutableStateMapOf<String, List<LayerUiState>>().apply {
            for (entry in initialScenes.entries) {
                put(entry.key, ensureTwelveLayers(entry.value))
            }
            if (isEmpty()) put("Cena Padrão", ensureTwelveLayers(initialLayers))
        }
    }
    val setlist = remember { mutableStateListOf<SetlistSong>().apply { addAll(initialSetlist) } }

    var newSongTitle by remember { mutableStateOf("") }
    var newSongKey by remember { mutableStateOf("C") }
    var newSongBpm by remember { mutableStateOf("72") }

    val pressed = remember { mutableStateListOf<Int>() }
    val heldBySustain = remember { mutableStateListOf<Int>() }

    val dynamicSignalLevel = remember(pressed.size, heldBySustain.size, activePadNotes.size, rhythmOn, masterVol, muted) {
        if (muted) 0f
        else {
            val activity = (((pressed.size + heldBySustain.size) * 0.16f) + (if (activePadNotes.isNotEmpty()) 0.32f else 0f) + (if (rhythmOn) 0.25f else 0f))
                .coerceIn(0.12f, 1.0f)
            (masterVol * activity).coerceIn(0f, 1f)
        }
    }

    val tracks = remember {
        mutableStateListOf(
            DawTrackState(1, "Canal 1 · Piano/MIDI", "MIDI / TECLADO", armed = true),
            DawTrackState(2, "Canal 2 · Voz/Mic", "VOZ / MIC", armed = false),
            DawTrackState(3, "Canal 3 · Base/Synth", "MIDI / TECLADO", armed = false),
            DawTrackState(4, "Canal 4 · Solo/Extra", "MIDI / TECLADO", armed = false)
        )
    }
    val savedTakes = remember { mutableStateListOf<SavedDawTake>() }
    var projectTitle by rememberSaveable { mutableStateOf("Musica_Louvor_01") }
    var recording by remember { mutableStateOf(false) }
    var playingDaw by remember { mutableStateOf(false) }
    var recStart by remember { mutableLongStateOf(0L) }
    val dawHandler = remember { Handler(Looper.getMainLooper()) }
    var dawStopRunnable by remember { mutableStateOf<Runnable?>(null) }
    var micPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun saveAll() {
        val currentMapSnapshot = mutableMapOf<String, String>()
        for (entry in midiMap.entries) {
            currentMapSnapshot[entry.key] = entry.value
        }
        profiles[activeProf] = currentMapSnapshot

        val profilesSnapshot = mutableMapOf<String, Map<String, String>>()
        val profNames: List<String> = profiles.keys.toList()
        for (profName in profNames) {
            val srcInner: Map<String, String>? = profiles[profName]
            val innerCopy = mutableMapOf<String, String>()
            if (srcInner != null) {
                for (subKey in srcInner.keys) {
                    val subVal: String? = srcInner[subKey]
                    if (subVal != null) {
                        innerCopy[subKey] = subVal
                    }
                }
            }
            profilesSnapshot[profName] = innerCopy
        }

        val scenesSnapshot = mutableMapOf<String, List<LayerUiState>>()
        for (entry in scenes.entries) {
            scenesSnapshot[entry.key] = ensureTwelveLayers(entry.value)
        }

        onSaveAllConfig(
            ensureTwelveLayers(layers.toList()),
            masterVol,
            octave,
            currentMapSnapshot,
            profilesSnapshot,
            activeProf,
            scenesSnapshot,
            activeScene
        )
        onSaveSetlist(setlist.toList())
    }

    fun openSettings(section: String = "audio") {
        if (section == "audio") {
            onRefreshAudioDevices()
            latencyMs = onGetLatencyMs()
        } else if (section == "midi") {
            onRefreshMidi()
        }
        configSection = section
        tab = 7
    }

    fun switchProfile(name: String, copy: Boolean = false) {
        val clean = name.trim().ifBlank { "Controlador Padrão" }
        val savedCurrent = mutableMapOf<String, String>()
        for (entry in midiMap.entries) {
            savedCurrent[entry.key] = entry.value
        }
        profiles[activeProf] = savedCurrent

        if (!profiles.containsKey(clean)) {
            val freshMap = mutableMapOf<String, String>()
            if (copy) {
                for (entry in savedCurrent.entries) {
                    freshMap[entry.key] = entry.value
                }
            }
            profiles[clean] = freshMap
        }
        activeProf = clean
        midiMap.clear()
        val targetMap = profiles[clean]
        if (targetMap != null) {
            for (entry in targetMap.entries) {
                midiMap[entry.key] = entry.value
            }
        }
    }

    fun applyScene(name: String) {
        val rawScene = scenes[name] ?: return
        val normalized = ensureTwelveLayers(rawScene)
        activeScene = name
        layers.clear()
        layers.addAll(normalized)
        pressed.clear()
        heldBySustain.clear()
        onAllNotesOff()
        onApplyFullLayers(layers.toList())
        saveAll()
    }

    fun setSust(down: Boolean) {
        val effectiveDown = if (invertSustain) !down else down
        sustain = effectiveDown
        onSustain(down)
        if (!effectiveDown) {
            val releasedKeys = heldBySustain.toList()
            heldBySustain.clear()
            for (k in releasedKeys) {
                if (!pressed.contains(k)) onNoteOff(k)
            }
        }
    }

    fun noteDown(k: Int, v: Float) {
        val vel = v.coerceIn(0.25f, 1f)
        if (!pressed.contains(k)) pressed.add(k)
        heldBySustain.remove(k)
        onNoteOn(k, vel)
        if (recording) {
            val t = (System.currentTimeMillis() - recStart).coerceAtLeast(0L)
            for (i in tracks.indices) {
                if (tracks[i].armed && tracks[i].sourceType != "VOZ / MIC") {
                    tracks[i] = tracks[i].copy(events = tracks[i].events + RecordedEvent(t, true, k, vel))
                }
            }
        }
    }

    fun noteUp(k: Int) {
        pressed.remove(k)
        if (sustain) {
            if (!heldBySustain.contains(k)) heldBySustain.add(k)
        } else {
            onNoteOff(k)
        }
        if (recording) {
            val t = (System.currentTimeMillis() - recStart).coerceAtLeast(0L)
            for (i in tracks.indices) {
                if (tracks[i].armed && tracks[i].sourceType != "VOZ / MIC") {
                    tracks[i] = tracks[i].copy(events = tracks[i].events + RecordedEvent(t, false, k, 0f))
                }
            }
        }
    }

    fun releaseActivePads() {
        fadeJob?.cancel()
        fadeJob = null
        fadingOutPad = false
        for (n in activePadNotes.toList()) {
            onNoteOff(n)
        }
        activePadNotes.clear()
        activePadKey = null
        updateLayerAt(PAD_SLOT_INDEX) { it.copy(volume01 = padVolume01) }
    }

    fun fadeOutActivePads() {
        if (activePadNotes.isEmpty() || fadingOutPad) return
        fadeJob?.cancel()
        fadingOutPad = true
        fadeJob = scope.launch {
            try {
                val startVol = padVolume01
                val steps = 10
                for (s in steps downTo 1) {
                    val v = (startVol * (s / steps.toFloat())).coerceIn(0.02f, 1.0f)
                    updateLayerAt(PAD_SLOT_INDEX) { it.copy(volume01 = v) }
                    delay(70L)
                }
            } finally {
                fadingOutPad = false
                for (n in activePadNotes.toList()) {
                    onNoteOff(n)
                }
                activePadNotes.clear()
                activePadKey = null
                updateLayerAt(PAD_SLOT_INDEX) { it.copy(volume01 = padVolume01) }
            }
        }
    }

    fun triggerPad(pad: PadPresetItem, vel: Float = padVolume01) {
        releaseActivePads()
        activePadKey = pad.title
        val effectiveVel = (padVolume01 * vel).coerceIn(0.15f, 1.0f)
        val shift = padOctaveOffset * 12
        for (n in pad.notes) {
            val clamped = (n + shift).coerceIn(0, 127)
            activePadNotes.add(clamped)
            onNoteOn(clamped, effectiveVel)
        }
    }

    fun stopRhythm() {
        rhythmRunnable?.let { rhythmHandler.removeCallbacks(it) }
        rhythmRunnable = null
        rhythmOn = false
        step = 0
        onNoteOff(36)
        onNoteOff(42)
    }

    fun startRhythm() {
        stopRhythm()
        if (muted || rhythmVol <= 0.02f) return
        rhythmOn = true
        val runner = object : Runnable {
            override fun run() {
                if (!rhythmOn) return
                val total = if (rhythm == GospelRhythm.PENTEC_6_8) 6 else 8
                val s = step % total
                val v = (rhythmVol * if (s % 4 == 0) 0.9f else 0.55f).coerceIn(0.15f, 1f)
                onNoteOff(36)
                onNoteOff(42)
                val kick = when (rhythm) {
                    GospelRhythm.ADORA_4_4 -> s == 0 || s == 5
                    GospelRhythm.PENTEC_6_8 -> s == 0 || s == 3
                    GospelRhythm.MARCHA_FORTE -> s % 2 == 0
                    GospelRhythm.BALLAD_GOSPEL -> s == 0 || s == 4 || s == 6
                }
                if (kick) onNoteOn(36, v)
                if (s % 2 == 1 || s == 0) onNoteOn(42, (v * 0.65f).coerceIn(0.12f, 0.85f))
                step = (s + 1) % total
                rhythmHandler.postDelayed(this, ((60_000L / bpm.coerceIn(50, 190)) / 2L).coerceAtLeast(90L))
            }
        }
        rhythmRunnable = runner
        rhythmHandler.post(runner)
    }

    fun stopDaw() {
        dawHandler.removeCallbacksAndMessages(null)
        dawStopRunnable = null
        playingDaw = false
        runCatching {
            micPlayer?.stop()
            micPlayer?.release()
        }
        micPlayer = null
        onAllNotesOff()
    }

    fun startDaw() {
        stopDaw()
        playingDaw = true
        var maxT = 0L
        for (tr in tracks) {
            if (!tr.muted && tr.sourceType != "VOZ / MIC") {
                for (ev in tr.events) {
                    if (ev.timeMs > maxT) maxT = ev.timeMs
                    dawHandler.postDelayed({
                        if (playingDaw) {
                            if (ev.isNoteOn) onNoteOn(ev.key, ev.velocity) else onNoteOff(ev.key)
                        }
                    }, ev.timeMs)
                }
            }
        }
        val micTrack = tracks.firstOrNull { !it.muted && it.sourceType == "VOZ / MIC" && it.pcmBytes.isNotEmpty() }
        if (micTrack != null) {
            runCatching {
                val tempWav = File(ctx.cacheDir, "daw_preview_${micTrack.id}.wav")
                val samples = DoubleArray(micTrack.pcmBytes.size / 2) { idx ->
                    val lo = micTrack.pcmBytes[idx * 2].toInt() and 0xFF
                    val hi = micTrack.pcmBytes[idx * 2 + 1].toInt()
                    val s = ((hi shl 8) or lo).toShort().toDouble()
                    (s / 32768.0).coerceIn(-1.0, 1.0)
                }
                val bb = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                val dataSize = samples.size * 2
                bb.put("RIFF".toByteArray(Charsets.US_ASCII))
                bb.putInt(36 + dataSize)
                bb.put("WAVE".toByteArray(Charsets.US_ASCII))
                bb.put("fmt ".toByteArray(Charsets.US_ASCII))
                bb.putInt(16)
                bb.putShort(1)
                bb.putShort(1)
                bb.putInt(44100)
                bb.putInt(88200)
                bb.putShort(2)
                bb.putShort(16)
                bb.put("data".toByteArray(Charsets.US_ASCII))
                bb.putInt(dataSize)
                for (sample in samples) {
                    bb.putShort((sample * Short.MAX_VALUE).toInt().toShort())
                }
                FileOutputStream(tempWav).use { it.write(bb.array()) }
                val mp = MediaPlayer().apply {
                    setDataSource(tempWav.absolutePath)
                    prepare()
                    start()
                }
                micPlayer = mp
                maxT = maxOf(maxT, mp.duration.toLong())
            }
        }
        val stopRunner = Runnable { if (playingDaw) stopDaw() }
        dawStopRunnable = stopRunner
        dawHandler.postDelayed(stopRunner, maxT + 250L)
    }

    var chords by remember { mutableStateOf(initialChordsText) }
    var webUrl by rememberSaveable { mutableStateOf("https://www.cifraclub.com.br/") }
    var searchUrl by rememberSaveable { mutableStateOf("https://www.google.com/") }
    var ytUrl by rememberSaveable { mutableStateOf("https://m.youtube.com/") }
    var ytQuery by rememberSaveable { mutableStateOf("") }
    var webQuery by rememberSaveable { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(initialGeminiApiKey) }
    var aiInput by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }
    val aiMsgs = remember { mutableStateListOf(AiChatMessage("assistant", "Peça cifras, rearmonização, timbres ou plano de treino.")) }

    val stems = remember {
        mutableStateListOf(
            StemTrackUi(0, "VOZ"),
            StemTrackUi(1, "BATERIA"),
            StemTrackUi(2, "BAIXO"),
            StemTrackUi(3, "BASE")
        )
    }
    val players = remember { mutableMapOf<Int, MediaPlayer>() }
    var playingStems by remember { mutableStateOf(false) }
    var pickStemIdx by remember { mutableIntStateOf(0) }

    fun syncStems() {
        val hasSolo = stems.any { it.solo && it.uriString.isNotBlank() }
        for (st in stems) {
            val g = if (st.uriString.isBlank() || st.muted || (hasSolo && !st.solo)) 0f else st.volume01.coerceIn(0f, 1f)
            runCatching { players[st.id]?.setVolume(g, g) }
        }
    }

    val stemPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val targetIdx = pickStemIdx.coerceIn(0, stems.lastIndex)
            val stemItem = stems[targetIdx]
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            } ?: "faixa"
            runCatching { players[stemItem.id]?.release() }
            runCatching {
                players[stemItem.id] = MediaPlayer().apply {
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
                stems[targetIdx] = stemItem.copy(fileName = name, uriString = uri.toString(), muted = false)
                syncStems()
                Toast.makeText(ctx, "Faixa carregada: $name", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(ctx, "Não foi possível carregar o áudio.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var dialog by remember { mutableStateOf<String?>(null) }
    var slotIdx by remember { mutableIntStateOf(0) }
    var learnId by remember { mutableStateOf<String?>(null) }
    var learnLabel by remember { mutableStateOf("") }
    var ccInput by remember { mutableStateOf("7") }
    var newName by remember { mutableStateOf("") }
    var backupText by remember { mutableStateOf("") }

    fun openSfSelectorFor(targetSlot: Int) {
        val safeSlot = targetSlot.coerceIn(0, TOTAL_LAYER_SLOTS - 1)
        sfItems = onListSavedSfs()
        slotIdx = safeSlot
        previewLayerBackup = layers[safeSlot]
        selectedSfGroup = null
        if (layers[safeSlot].sfPath.isNotBlank() && presetsCache[safeSlot] == null) {
            onLoadLayerSfPath(safeSlot, layers[safeSlot].sfPath, layers[safeSlot].sfLabel) { r ->
                if (r.ok) presetsCache[safeSlot] = r.presets
            }
        }
        dialog = "pick_sf"
    }

    fun execControl(id: String, ccVal: Int = 127) {
        if (id.startsWith("slot_") && id.endsWith("_vol")) {
            val i = id.removePrefix("slot_").removeSuffix("_vol").toIntOrNull()?.minus(1)
            if (i != null && i in 0 until TOTAL_LAYER_SLOTS) {
                val v = ccVal.coerceIn(0, 127) / 127f
                updateLayerAt(i) { it.copy(volume01 = v, enabled = if (v > 0.01f) true else it.enabled) }
            }
            return
        }
        if (id.startsWith("slot_") && id.endsWith("_toggle")) {
            val i = id.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (i != null && i in 0 until TOTAL_LAYER_SLOTS && ccVal >= 64) {
                val next = !layers[i].enabled
                updateLayerAt(i) { it.copy(enabled = next) }
                saveAll()
                if (!next) onAllNotesOff()
            }
            return
        }
        when (id) {
            "octave_down" -> if (ccVal >= 64) {
                pressed.clear()
                heldBySustain.clear()
                onAllNotesOff()
                octave = (octave - 1).coerceIn(1, 6)
                saveAll()
            }

            "octave_up" -> if (ccVal >= 64) {
                pressed.clear()
                heldBySustain.clear()
                onAllNotesOff()
                octave = (octave + 1).coerceIn(1, 6)
                saveAll()
            }

            "sustain" -> setSust(ccVal >= 64)
            "sustain_toggle" -> if (ccVal >= 64) setSust(!sustain)
            "gospel_toggle" -> if (ccVal >= 64) if (rhythmOn) stopRhythm() else startRhythm()
            "mute" -> if (ccVal >= 64) {
                muted = !muted
                onMasterGain(if (muted) 0f else masterVol)
                if (muted) {
                    stopRhythm()
                    onAllNotesOff()
                }
            }

            "panic" -> if (ccVal >= 64) {
                pressed.clear()
                heldBySustain.clear()
                releaseActivePads()
                stopDaw()
                stopRhythm()
                setSust(false)
                onAllNotesOff()
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterAutoAudioSelected { id, label ->
            audioId = id
            latencyMs = onGetLatencyMs()
            Toast.makeText(ctx, "Áudio: $label", Toast.LENGTH_SHORT).show()
        }
        onRegisterMidiDetected {
            disconnectMsg = null
            if (!autoMidi) pendingMidi = it
        }
        onRegisterMidiDisconnected { disconnectMsg = "MIDI desconectado: $it" }
        onRegisterMidiHandler { code, cc ->
            when {
                code.startsWith("NOTE:") -> {
                    val n = code.removePrefix("NOTE:").toIntOrNull()
                    if (n != null) {
                        lastMidiSignal = "${noteName(n)} ($cc)"
                        if (!pressed.contains(n)) pressed.add(n)
                        heldBySustain.remove(n)
                    }
                    val targetLearnId = learnId
                    if (dialog == "midi_learn" && targetLearnId != null) {
                        midiMap[targetLearnId] = code
                        saveAll()
                        dialog = null
                        learnId = null
                    } else {
                        midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                    }
                }

                code.startsWith("NOTE_OFF:") -> {
                    val n = code.removePrefix("NOTE_OFF:").toIntOrNull()
                    if (n != null) {
                        pressed.remove(n)
                        if (sustain && !heldBySustain.contains(n)) {
                            heldBySustain.add(n)
                        }
                    }
                }

                code == "PANIC" -> {
                    pressed.clear()
                    heldBySustain.clear()
                }

                else -> {
                    lastMidiSignal = "$code ($cc)"
                    val targetLearnId = learnId
                    if (dialog == "midi_learn" && targetLearnId != null) {
                        midiMap[targetLearnId] = code
                        saveAll()
                        dialog = null
                        learnId = null
                    } else if ((code == "CC:64" || code == "CC:66") && midiMap["sustain"] == null) {
                        val rawDown = cc >= 64
                        sustain = if (invertSustain) !rawDown else rawDown
                        if (!sustain) {
                            val releasedKeys = heldBySustain.toList()
                            heldBySustain.clear()
                            for (k in releasedKeys) {
                                if (!pressed.contains(k)) onNoteOff(k)
                            }
                        }
                    } else {
                        midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                    }
                }
            }
        }
        onDispose {
            fadeJob?.cancel()
            onRegisterAutoAudioSelected(null)
            onRegisterMidiDetected(null)
            onRegisterMidiDisconnected(null)
            onRegisterMidiHandler(null)
            stopDaw()
            stopRhythm()
            for (mp in players.values) {
                runCatching { mp.release() }
            }
            players.clear()
            onAllNotesOff()
        }
    }

    val sfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val target = slotIdx.coerceIn(0, TOTAL_LAYER_SLOTS - 1)
            onPickSoundFontForLayer(target, uri) { res ->
                if (res.ok) {
                    sfItems = onListSavedSfs()
                    presetsCache[target] = res.presets
                    updateLayerAt(target) {
                        it.copy(
                            sfPath = res.path,
                            sfLabel = res.label,
                            presetIndex = 0,
                            presetName = res.presets.firstOrNull() ?: "Timbre 1",
                            enabled = true
                        )
                    }
                    selectedSfGroup = res.label
                    dialog = "pick_sf"
                } else {
                    Toast.makeText(ctx, res.label.ifBlank { "Erro ao importar .sf2" }, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val activeAudioEntry = audioDevices.firstOrNull { it.id == audioId }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFFB300),
            background = Color(0xFF090C10),
            surface = Color(0xFF131821),
            onSurface = Color(0xFFF1F5F9),
            onBackground = Color(0xFFF1F5F9)
        )
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF090C10)).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141A24))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("TM TIMBRES", color = Color(0xFFFFB300), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)

                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0D1118))
                        .border(1.dp, Color(0xFF263042), RoundedCornerShape(6.dp))
                        .clickable { openSettings(if (activeMidiIds.isEmpty()) "midi" else "audio") }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (activeMidiIds.isNotEmpty()) Color(0xFF4CAF50) else Color(0xFF64748B))
                    )
                    Text(
                        text = if (activeMidiIds.isNotEmpty()) "MIDI ON" else "SEM MIDI",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activeMidiIds.isNotEmpty()) Color(0xFF81C784) else Color(0xFFCBD5E1)
                    )
                    Text("·", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(
                        text = "${if (activeAudioEntry?.isUsbPlate == true) "USB " else ""}${String.format("%.1f", latencyMs)}ms",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8)
                    )
                }

                for ((i, lbl) in listOf(
                    0 to "Faders",
                    3 to "Piano",
                    6 to "Pads",
                    1 to "DAW",
                    2 to "Estudo / IA",
                    7 to "Config"
                )) {
                    FilterChip(
                        selected = tab == i,
                        onClick = { if (i == 7) openSettings(configSection) else tab = i },
                        label = { Text(lbl, fontSize = 11.sp, color = Color(0xFFF1F5F9)) }
                    )
                }
                FilledTonalButton(
                    onClick = {
                        saveAll()
                        Toast.makeText(ctx, "Salvo!", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Salvar", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { execControl("panic") },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("PANIC", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF5350)) }
            }

            disconnectMsg?.let { msg ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF3B1518))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, color = Color(0xFFFFCDD2), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { disconnectMsg = null }) { Text("OK", fontSize = 10.sp) }
                }
            }

            when (tab) {
                7 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E131C))
                            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for ((key, label) in listOf(
                                "audio" to "Áudio & Placa",
                                "midi" to "MIDI (${activeMidiIds.size}/${midiDevices.size})",
                                "scenes" to "Setlist & Cenas",
                                "chords" to "Cifras & Atalhos"
                            )) {
                                FilterChip(
                                    selected = configSection == key,
                                    onClick = { openSettings(key) },
                                    label = { Text(label, fontSize = 11.sp, color = Color(0xFFF1F5F9)) }
                                )
                            }
                        }

                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (configSection) {
                                "midi" -> {
                                    item {
                                        KontaktModuleCard(title = "MIDI · $activeProf", badge = lastMidiSignal, accent = Color(0xFF66BB6A)) {
                                            Row(
                                                Modifier.fillMaxWidth().clickable {
                                                    autoMidi = !autoMidi
                                                    onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                                                },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Conectar MIDI automaticamente", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                Checkbox(autoMidi, {
                                                    autoMidi = it
                                                    onSelectAudioDevice(audioId, bufferBursts, it, concurrent)
                                                })
                                            }
                                            Row(
                                                Modifier.fillMaxWidth().clickable {
                                                    invertSustain = !invertSustain
                                                    onToggleInvertSustain(invertSustain)
                                                },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Inverter polaridade do pedal Sustain", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                Checkbox(invertSustain, {
                                                    invertSustain = it
                                                    onToggleInvertSustain(it)
                                                })
                                            }
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                for (p in profiles.keys.sorted()) {
                                                    FilterChip(
                                                        selected = p == activeProf,
                                                        onClick = {
                                                            switchProfile(p)
                                                            saveAll()
                                                        },
                                                        label = { Text(p, fontSize = 10.sp) }
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("Novo perfil") }, modifier = Modifier.weight(1f))
                                                Button(onClick = {
                                                    if (newName.isNotBlank()) {
                                                        switchProfile(newName, true)
                                                        newName = ""
                                                        saveAll()
                                                    }
                                                }) { Text("Criar") }
                                            }
                                            for (d in midiDevices) {
                                                val on = activeMidiIds.contains(d.id)
                                                Row(
                                                    Modifier.fillMaxWidth().clickable {
                                                        onToggleMidiDevice(d, !on)
                                                        if (!on) {
                                                            switchProfile(d.name)
                                                            saveAll()
                                                        }
                                                    }.padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(d.name, fontSize = 12.sp, color = Color(0xFFF1F5F9), modifier = Modifier.weight(1f))
                                                    Checkbox(on, {
                                                        onToggleMidiDevice(d, it)
                                                        if (it) {
                                                            switchProfile(d.name)
                                                            saveAll()
                                                        }
                                                    })
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(onClick = { onRefreshMidi() }, Modifier.weight(1f)) { Text("Atualizar MIDI") }
                                                OutlinedButton(onClick = {
                                                    val profsExport = mutableMapOf<String, Map<String, String>>()
                                                    for (entry in profiles.entries) {
                                                        val inner = mutableMapOf<String, String>()
                                                        for (sub in entry.value.entries) {
                                                            inner[sub.key] = sub.value
                                                        }
                                                        profsExport[entry.key] = inner
                                                    }
                                                    val scenesExport = mutableMapOf<String, List<LayerUiState>>()
                                                    for (entry in scenes.entries) {
                                                        scenesExport[entry.key] = ensureTwelveLayers(entry.value)
                                                    }
                                                    backupText = onExportBackupJson(
                                                        profsExport,
                                                        activeProf,
                                                        scenesExport,
                                                        activeScene
                                                    )
                                                    dialog = "backup"
                                                }, Modifier.weight(1f)) { Text("Backup JSON") }
                                            }
                                        }
                                    }
                                }

                                "scenes" -> {
                                    item {
                                        KontaktModuleCard(title = "SETLIST DE LOUVOR (1 TOQUE)", badge = "${setlist.size} MÚSICAS", accent = Color(0xFF38BDF8)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(
                                                    value = newSongTitle,
                                                    onValueChange = { newSongTitle = it },
                                                    singleLine = true,
                                                    label = { Text("Nome da música") },
                                                    modifier = Modifier.weight(1.6f)
                                                )
                                                OutlinedTextField(
                                                    value = newSongKey,
                                                    onValueChange = { newSongKey = it.take(3) },
                                                    singleLine = true,
                                                    label = { Text("Tom") },
                                                    modifier = Modifier.width(66.dp)
                                                )
                                                OutlinedTextField(
                                                    value = newSongBpm,
                                                    onValueChange = { newSongBpm = it.filter(Char::isDigit).take(3) },
                                                    singleLine = true,
                                                    label = { Text("BPM") },
                                                    modifier = Modifier.width(72.dp)
                                                )
                                                Button(onClick = {
                                                    if (newSongTitle.isNotBlank()) {
                                                        setlist.add(
                                                            SetlistSong(
                                                                title = newSongTitle.trim(),
                                                                songKey = newSongKey.trim().ifBlank { "C" },
                                                                bpm = (newSongBpm.toIntOrNull() ?: bpm).coerceIn(50, 190),
                                                                sceneName = activeScene,
                                                                chords = chords
                                                            )
                                                        )
                                                        newSongTitle = ""
                                                        saveAll()
                                                    }
                                                }) { Text("+") }
                                            }
                                            setlist.forEachIndexed { idx, song ->
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF161D2A))
                                                        .clickable {
                                                            applyScene(song.sceneName)
                                                            bpm = song.bpm
                                                            padSongKey = song.songKey
                                                            if (song.chords.isNotBlank()) {
                                                                chords = song.chords
                                                                onSaveChords(chords)
                                                            }
                                                            Toast.makeText(ctx, "${song.title} (${song.songKey} · ${song.bpm} BPM)", Toast.LENGTH_SHORT).show()
                                                            tab = 0
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text("${idx + 1}. ${song.title}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                                                        Text("Tom: ${song.songKey} · ${song.bpm} BPM · Cena: ${song.sceneName}", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                                    }
                                                    TextButton(onClick = {
                                                        setlist.removeAt(idx)
                                                        saveAll()
                                                    }) {
                                                        Text("Remover", fontSize = 10.sp, color = Color(0xFFEF5350))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        KontaktModuleCard(title = "TELA E CENAS", badge = activeScene, accent = Color(0xFFFFB300)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Orientação:", fontSize = 12.sp, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                                                for ((m, lbl) in listOf("auto" to "Auto", "landscape" to "Horiz.", "portrait" to "Vert.")) {
                                                    FilterChip(
                                                        selected = orient == m,
                                                        onClick = {
                                                            orient = m
                                                            onSelectOrientationMode(m)
                                                        },
                                                        label = { Text(lbl, fontSize = 10.sp) }
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("Nome da cena") }, modifier = Modifier.weight(1f))
                                                Button(onClick = {
                                                    if (newName.isNotBlank()) {
                                                        val cleanScene = newName.trim()
                                                        scenes[cleanScene] = ensureTwelveLayers(layers.toList())
                                                        activeScene = cleanScene
                                                        newName = ""
                                                        saveAll()
                                                    }
                                                }) { Text("Salvar cena") }
                                            }
                                            for (s in scenes.keys.toList().sorted()) {
                                                Text(
                                                    s,
                                                    fontSize = 12.sp,
                                                    color = if (s == activeScene) Color(0xFFFFCA28) else Color(0xFFE2E8F0),
                                                    modifier = Modifier.fillMaxWidth().clickable {
                                                        applyScene(s)
                                                        tab = 0
                                                    }.padding(vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                "chords" -> {
                                    item {
                                        KontaktModuleCard(title = "CIFRAS E PESQUISA RÁPIDA", badge = "REPERTÓRIO", accent = Color(0xFF38BDF8)) {
                                            OutlinedTextField(chords, { chords = it }, Modifier.fillMaxWidth().height(150.dp), label = { Text("Cifras / Sequência") })
                                            Button(onClick = {
                                                onSaveChords(chords)
                                                Toast.makeText(ctx, "Cifras salvas!", Toast.LENGTH_SHORT).show()
                                            }) { Text("Salvar cifras") }
                                            HorizontalDivider(color = Color(0xFF232C3C))
                                            OutlinedTextField(ytQuery, { ytQuery = it }, singleLine = true, label = { Text("Música ou assunto") }, modifier = Modifier.fillMaxWidth())
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(onClick = {
                                                    webQuery = ytQuery
                                                    searchUrl = "https://www.google.com/search?q=${Uri.encode(ytQuery.ifBlank { "cifra teclado" })}"
                                                    studyTab = 2
                                                    tab = 2
                                                }, Modifier.weight(1f)) { Text("Pesquisar Web") }
                                                OutlinedButton(onClick = {
                                                    ytUrl = "https://m.youtube.com/results?search_query=${Uri.encode(ytQuery.ifBlank { "tutorial teclado" })}"
                                                    studyTab = 0
                                                    tab = 2
                                                }, Modifier.weight(1f)) { Text("Abrir no YouTube") }
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    item {
                                        KontaktModuleCard(
                                            title = "ÁUDIO, BUFFER E PLACA USB",
                                            badge = "~${String.format("%.1f", latencyMs)} ms · ${bufferBursts}x",
                                            accent = Color(0xFF4FC3F7)
                                        ) {
                                            KontaktLevelMeter(level01 = dynamicSignalLevel, muted = muted)
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                for ((b, lbl) in listOf(1 to "1x Ultra", 2 to "2x Padrão", 4 to "4x Estável")) {
                                                    FilterChip(
                                                        selected = bufferBursts == b,
                                                        onClick = {
                                                            bufferBursts = b
                                                            onSelectAudioDevice(audioId, b, autoMidi, concurrent)
                                                            latencyMs = onGetLatencyMs()
                                                        },
                                                        label = { Text(lbl, fontSize = 10.sp) }
                                                    )
                                                }
                                            }
                                            Slider(
                                                value = masterVol,
                                                onValueChange = {
                                                    masterVol = it
                                                    muted = it <= 0.01f
                                                    onMasterGain(if (muted) 0f else masterVol)
                                                },
                                                onValueChangeFinished = ::saveAll
                                            )
                                            Row(
                                                Modifier.fillMaxWidth().clickable {
                                                    concurrent = !concurrent
                                                    onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                                                },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Tocar junto com outros apps", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                Checkbox(concurrent, {
                                                    concurrent = it
                                                    onSelectAudioDevice(audioId, bufferBursts, autoMidi, it)
                                                })
                                            }
                                            for (d in audioDevices) {
                                                val sel = audioId == d.id
                                                Row(
                                                    Modifier.fillMaxWidth().clickable {
                                                        audioId = d.id
                                                        onSelectAudioDevice(d.id, bufferBursts, autoMidi, concurrent)
                                                        latencyMs = onGetLatencyMs()
                                                    }.padding(vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RadioButton(sel, {
                                                        audioId = d.id
                                                        onSelectAudioDevice(d.id, bufferBursts, autoMidi, concurrent)
                                                        latencyMs = onGetLatencyMs()
                                                    })
                                                    Text(
                                                        if (d.isUsbPlate) "★ ${d.label}" else d.label,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFF1F5F9),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            OutlinedButton(onClick = {
                                                onRefreshAudioDevices()
                                                latencyMs = onGetLatencyMs()
                                            }, Modifier.fillMaxWidth()) {
                                                Text("Detectar Placa USB / Atualizar")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    val zoneColors = listOf(
                        Color(0xFFFFB300),
                        Color(0xFF38BDF8),
                        Color(0xFF4CAF50),
                        Color(0xFFF472B6),
                        Color(0xFFA78BFA),
                        Color(0xFFFB7185)
                    )
                    val activeLayers = layers.filter { it.enabled && (it.presetName.isNotBlank() || it.sfPath.isNotBlank()) }
                    val quickSlots = layers.take(visibleFaders.coerceIn(1, FADER_SLOT_COUNT))

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E131C))
                            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { execControl("octave_down") },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("OCT -", fontSize = 10.sp) }

                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1A2230))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("OCT $octave", color = Color(0xFFFFCA28), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { execControl("octave_up") },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("OCT +", fontSize = 10.sp) }

                            Button(
                                onClick = { execControl("sustain_toggle") },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (sustain) "SUSTAIN ON" else "SUSTAIN", fontSize = 10.sp) }

                            Button(
                                onClick = { if (rhythmOn) stopRhythm() else startRhythm() },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (rhythmOn) "PARAR RITMO" else "RITMO", fontSize = 10.sp) }

                            for (r in GospelRhythm.entries) {
                                FilterChip(
                                    selected = rhythm == r,
                                    onClick = {
                                        rhythm = r
                                        bpm = r.defaultBpm
                                        if (rhythmOn) startRhythm()
                                    },
                                    label = { Text(r.title, fontSize = 10.sp) }
                                )
                            }

                            Text("$bpm BPM", fontSize = 11.sp, color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                        }

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.verticalGradient(listOf(Color(0xFF171E2B), Color(0xFF10151F)))
                                )
                                .border(1.dp, Color(0xFF2B3548), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (activeLayers.isEmpty()) "TIMBRES · NENHUM SLOT ATIVO"
                                    else "TIMBRES & ZONAS (${activeLayers.size} ATIVO${if (activeLayers.size > 1) "S" else ""})",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFFB300)
                                )
                                Text(
                                    "Toque = Liga/Desl. · + = Subpastas",
                                    fontSize = 9.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                            }

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (layer in quickSlots) {
                                    val idx = layer.index
                                    val zoneColor = zoneColors[idx % zoneColors.size]
                                    val title = layer.presetName.ifBlank {
                                        layer.sfLabel.substringAfterLast("/").ifBlank { "Slot ${idx + 1}" }
                                    }
                                    val isOn = layer.enabled
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isOn) Color(0xFF1E293B) else Color(0xFF0C1017))
                                            .border(1.dp, if (isOn) zoneColor else Color(0xFF232C3C), RoundedCornerShape(8.dp))
                                            .clickable {
                                                val next = !layers[idx].enabled
                                                updateLayerAt(idx) { it.copy(enabled = next) }
                                                saveAll()
                                                if (!next) onAllNotesOff()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .width(4.dp)
                                                .height(24.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (isOn) zoneColor else Color(0xFF334155))
                                        )
                                        Column {
                                            Text(
                                                "S${idx + 1} · $title",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isOn) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${(layer.volume01 * 100).toInt()}% · OCT ${if (layer.octaveOffset >= 0) "+${layer.octaveOffset}" else "${layer.octaveOffset}"} · ${noteName(layer.minKey)}-${noteName(layer.maxKey)}",
                                                fontSize = 9.sp,
                                                color = if (isOn) zoneColor else Color(0xFF94A3B8),
                                                maxLines = 1
                                            )
                                        }
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF263244))
                                                .clickable { openSfSelectorFor(idx) }
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
                                        }
                                    }
                                }
                            }
                        }

                        val start = (octave * 12).coerceIn(12, 96)
                        val whites = listOf(0, 2, 4, 5, 7, 9, 11)
                        val blacks = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)
                        BoxWithConstraints(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF06080C))
                                .border(1.dp, Color(0xFF232B3B), RoundedCornerShape(12.dp))
                                .padding(4.dp)
                        ) {
                            val kw = (maxWidth / 9f).coerceAtLeast(46.dp)
                            val bw = kw * 0.62f
                            val bh = maxHeight * 0.58f
                            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                                Box(Modifier.width(kw * 14).fillMaxHeight()) {
                                    Row(Modifier.fillMaxSize()) {
                                        repeat(2) { oct ->
                                            for (off in whites) {
                                                val n = (start + oct * 12 + off).coerceIn(0, 127)
                                                val down = pressed.contains(n) || heldBySustain.contains(n)
                                                val matchingZones = activeLayers.filter { n in it.minKey..it.maxKey }
                                                val whiteBg = if (down) {
                                                    Brush.verticalGradient(listOf(Color(0xFFFFB300), Color(0xFFF59E0B)))
                                                } else {
                                                    Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0)))
                                                }
                                                Box(
                                                    Modifier
                                                        .width(kw)
                                                        .fillMaxHeight()
                                                        .padding(0.6.dp)
                                                        .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                                                        .background(whiteBg)
                                                        .pointerInput(n) {
                                                            detectTapGestures(
                                                                onPress = {
                                                                    noteDown(n, 0.45f + (it.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f) * 0.55f)
                                                                    try {
                                                                        tryAwaitRelease()
                                                                    } finally {
                                                                        noteUp(n)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                ) {
                                                    if (matchingZones.isNotEmpty()) {
                                                        Row(
                                                            Modifier
                                                                .align(Alignment.TopCenter)
                                                                .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            for (z in matchingZones.take(3)) {
                                                                Box(
                                                                    Modifier
                                                                        .weight(1f)
                                                                        .height(5.dp)
                                                                        .clip(RoundedCornerShape(2.dp))
                                                                        .background(zoneColors[z.index % zoneColors.size])
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        noteName(n),
                                                        color = if (down) Color(0xFF090C10) else Color(0xFF0F172A),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .align(Alignment.BottomCenter)
                                                            .padding(bottom = 10.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    repeat(2) { oct ->
                                        for ((wi, bo) in blacks) {
                                            val n = (start + oct * 12 + bo).coerceIn(0, 127)
                                            val down = pressed.contains(n) || heldBySustain.contains(n)
                                            val blackBg = if (down) {
                                                Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
                                            } else {
                                                Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
                                            }
                                            Box(
                                                Modifier
                                                    .offset(x = kw * (oct * 7 + wi + 1) - bw / 2f)
                                                    .width(bw)
                                                    .height(bh)
                                                    .zIndex(3f)
                                                    .clip(RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp))
                                                    .background(blackBg)
                                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp))
                                                    .pointerInput(n) {
                                                        detectTapGestures(
                                                            onPress = {
                                                                noteDown(n, 0.5f + (it.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f) * 0.5f)
                                                                try {
                                                                    tryAwaitRelease()
                                                                } finally {
                                                                    noteUp(n)
                                                                }
                                                            }
                                                        )
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                6 -> {
                    val padPresets = remember(padSongKey) { buildPadsForKey(padSongKey) }
                    val padLayer = layers[PAD_SLOT_INDEX]

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E131C))
                            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("PADS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))

                            for (k in listOf("C", "D", "E", "F", "G", "A", "B", "Bb")) {
                                FilterChip(
                                    selected = padSongKey == k,
                                    onClick = { padSongKey = k },
                                    label = { Text(k, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                )
                            }

                            FilterChip(
                                selected = padOnlyMode,
                                onClick = { togglePadOnlyMode(!padOnlyMode) },
                                label = { Text(if (padOnlyMode) "SÓ PAD" else "ISOLAR PAD", fontSize = 10.sp) }
                            )

                            OutlinedButton(
                                onClick = { openSfSelectorFor(PAD_SLOT_INDEX) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("Timbre: ${padLayer.presetName.ifBlank { "Padrão" }}", fontSize = 10.sp, maxLines = 1)
                            }

                            Button(
                                onClick = { setSust(!sustain) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (sustain) "HOLD ON" else "HOLD / SUST", fontSize = 10.sp) }

                            FilledTonalButton(
                                onClick = { fadeOutActivePads() },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (fadingOutPad) "SUAVIZANDO..." else "FADE OUT", fontSize = 10.sp) }

                            OutlinedButton(
                                onClick = { releaseActivePads() },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("PARAR", fontSize = 10.sp) }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Vol Pad: ${(padVolume01 * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                            Slider(
                                value = padVolume01,
                                onValueChange = { v ->
                                    padVolume01 = v
                                    updateLayerAt(PAD_SLOT_INDEX) { it.copy(volume01 = v) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { padOctaveOffset = (padOctaveOffset - 1).coerceIn(-2, 2) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("O-", fontSize = 10.sp) }
                            Text("OCT $padOctaveOffset", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
                            OutlinedButton(
                                onClick = { padOctaveOffset = (padOctaveOffset + 1).coerceIn(-2, 2) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("O+", fontSize = 10.sp) }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(padPresets) { pad ->
                                val isPlaying = activePadKey == pad.title
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isPlaying) Brush.verticalGradient(listOf(pad.accent.copy(alpha = 0.45f), Color(0xFF1A2230)))
                                            else Brush.verticalGradient(listOf(Color(0xFF18202E), Color(0xFF10151F)))
                                        )
                                        .border(1.5.dp, if (isPlaying) pad.accent else Color(0xFF2B3548), RoundedCornerShape(12.dp))
                                        .pointerInput(pad.title, padSongKey) {
                                            detectTapGestures(
                                                onPress = {
                                                    triggerPad(pad)
                                                    try {
                                                        tryAwaitRelease()
                                                    } finally {
                                                        if (!sustain) releaseActivePads()
                                                    }
                                                }
                                            )
                                        }
                                        .padding(10.dp)
                                ) {
                                    Column(Modifier.align(Alignment.CenterStart), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(pad.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF8FAFC))
                                            Text(pad.degree, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = pad.accent)
                                        }
                                        Text(
                                            pad.notes.joinToString(" ") { noteName((it + padOctaveOffset * 12).coerceIn(0, 127)) },
                                            fontSize = 10.sp,
                                            color = Color(0xFFCBD5E1),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(if (isPlaying) pad.accent else Color(0xFF334155))
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E131C))
                            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = {
                                if (!recording) {
                                    stopDaw()
                                    recStart = System.currentTimeMillis()
                                    recording = true
                                    if (tracks.any { it.armed && it.sourceType == "VOZ / MIC" }) {
                                        onStartMicCapture()
                                    }
                                } else {
                                    recording = false
                                    val capturedPcm = onStopMicCapture()
                                    if (capturedPcm.isNotEmpty()) {
                                        for (i in tracks.indices) {
                                            if (tracks[i].armed && tracks[i].sourceType == "VOZ / MIC") {
                                                tracks[i] = tracks[i].copy(pcmBytes = capturedPcm)
                                            }
                                        }
                                    }
                                    onAllNotesOff()
                                }
                            }) { Text(if (recording) "PARAR REC" else "REC", fontSize = 11.sp) }

                            Button(onClick = {
                                if (playingDaw) stopDaw() else {
                                    recording = false
                                    startDaw()
                                }
                            }) {
                                Text(if (playingDaw) "PAUSAR" else "PLAY", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = {
                                stopDaw()
                                if (recording) {
                                    recording = false
                                    val capturedPcm = onStopMicCapture()
                                    if (capturedPcm.isNotEmpty()) {
                                        for (i in tracks.indices) {
                                            if (tracks[i].armed && tracks[i].sourceType == "VOZ / MIC") {
                                                tracks[i] = tracks[i].copy(pcmBytes = capturedPcm)
                                            }
                                        }
                                    }
                                }
                            }) { Text("STOP", fontSize = 11.sp) }

                            OutlinedTextField(
                                value = projectTitle,
                                onValueChange = { projectTitle = it },
                                singleLine = true,
                                label = { Text("Nome da música") },
                                modifier = Modifier.width(165.dp)
                            )

                            FilledTonalButton(onClick = {
                                val titleClean = projectTitle.trim().ifBlank { "Musica_${savedTakes.size + 1}" }
                                onExportWav(titleClean, tracks.toList()) { wavFile ->
                                    val allEvents = tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.flatMap { it.events }
                                    savedTakes.add(0, SavedDawTake(titleClean, wavFile?.absolutePath ?: "", allEvents))
                                    Toast.makeText(
                                        ctx,
                                        if (wavFile != null) "Salvo e exportado WAV: ${wavFile.name}" else "Gravação salva: $titleClean",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }) { Text("Salvar / WAV", fontSize = 11.sp) }
                        }

                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(tracks) { idx, tr ->
                                val hasAudioData = if (tr.sourceType == "VOZ / MIC") tr.pcmBytes.isNotEmpty() else tr.events.isNotEmpty()
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (tr.armed) Color(0xFF1D2636) else Color(0xFF131822))
                                        .border(1.dp, if (tr.armed) Color(0xFFEF5350) else Color(0xFF263042), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tr.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                                        Text(
                                            "${tr.sourceType} · ${if (hasAudioData) "Gravado" else "Vazio"}",
                                            fontSize = 10.sp,
                                            color = if (hasAudioData) Color(0xFF4CAF50) else Color(0xFFCBD5E1)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val nextType = if (tr.sourceType == "MIDI / TECLADO") "VOZ / MIC" else "MIDI / TECLADO"
                                            tracks[idx] = tr.copy(sourceType = nextType)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text(if (tr.sourceType == "VOZ / MIC") "Mic" else "MIDI", fontSize = 10.sp) }

                                    Button(
                                        onClick = { tracks[idx] = tr.copy(armed = !tr.armed) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text(if (tr.armed) "ARMADO" else "ARMAR", fontSize = 10.sp) }

                                    OutlinedButton(
                                        onClick = { tracks[idx] = tr.copy(muted = !tr.muted) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text(if (tr.muted) "MUDO" else "SOM", fontSize = 10.sp) }
                                }
                            }

                            if (savedTakes.isNotEmpty()) {
                                item {
                                    Text("MÚSICAS SALVAS / EXPORTADAS", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300), modifier = Modifier.padding(top = 4.dp))
                                }
                                items(savedTakes) { take ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF161D2A))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(take.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                                            Text(
                                                if (take.wavPath.isNotBlank()) "WAV: ${take.wavPath}" else "Salvo na sessão",
                                                fontSize = 9.sp,
                                                color = Color(0xFFCBD5E1),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                stopDaw()
                                                projectTitle = take.name
                                                playingDaw = true
                                                var maxT = 0L
                                                for (ev in take.events) {
                                                    if (ev.timeMs > maxT) maxT = ev.timeMs
                                                    dawHandler.postDelayed({
                                                        if (playingDaw) {
                                                            if (ev.isNoteOn) onNoteOn(ev.key, ev.velocity) else onNoteOff(ev.key)
                                                        }
                                                    }, ev.timeMs)
                                                }
                                                val stopRunner = Runnable { if (playingDaw) stopDaw() }
                                                dawStopRunnable = stopRunner
                                                dawHandler.postDelayed(stopRunner, maxT + 250L)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) { Text("Ouvir", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E131C))
                            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for ((i, l) in listOf(
                                0 to "YouTube",
                                1 to "Cifras & Sites",
                                2 to "Pesquisa",
                                3 to "IA",
                                4 to "Stems"
                            )) {
                                FilterChip(selected = studyTab == i, onClick = { studyTab = i }, label = { Text(l, fontSize = 11.sp, color = Color(0xFFF1F5F9)) })
                            }
                            if (studyTab in 0..2) {
                                OutlinedButton(
                                    onClick = { webZoom = (webZoom - 10).coerceIn(45, 130) },
                                    modifier = Modifier.height(28.dp),
                                    contentPadding = PaddingValues(horizontal = 7.dp)
                                ) { Text("Z-", fontSize = 10.sp) }
                                Text("$webZoom%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
                                OutlinedButton(
                                    onClick = { webZoom = (webZoom + 10).coerceIn(45, 130) },
                                    modifier = Modifier.height(28.dp),
                                    contentPadding = PaddingValues(horizontal = 7.dp)
                                ) { Text("Z+", fontSize = 10.sp) }
                                FilterChip(
                                    selected = desktopMode,
                                    onClick = { desktopMode = !desktopMode },
                                    label = { Text(if (desktopMode) "PC" else "Mobile", fontSize = 10.sp) }
                                )
                            }
                        }

                        when (studyTab) {
                            0 -> {
                                TunedWebView(
                                    url = ytUrl,
                                    zoomPercent = webZoom,
                                    desktopUserAgent = desktopMode,
                                    hideYouTubeHeader = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            1 -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        webUrl,
                                        { webUrl = it },
                                        singleLine = true,
                                        label = { Text("Site ou cifras") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        val raw = webUrl.trim()
                                        webUrl = when {
                                            raw.isBlank() -> "https://www.cifraclub.com.br/"
                                            raw.startsWith("http://") || raw.startsWith("https://") -> raw
                                            else -> "https://$raw"
                                        }
                                    }) { Text("Abrir") }
                                }
                                TunedWebView(
                                    url = webUrl,
                                    zoomPercent = webZoom,
                                    desktopUserAgent = desktopMode,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            2 -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        webQuery,
                                        { webQuery = it },
                                        singleLine = true,
                                        label = { Text("Pesquisar na Internet") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        searchUrl = if (webQuery.isBlank()) "https://www.google.com/"
                                        else "https://www.google.com/search?q=${Uri.encode(webQuery.trim())}"
                                    }) { Text("Pesquisar") }
                                }
                                TunedWebView(
                                    url = searchUrl,
                                    zoomPercent = webZoom,
                                    desktopUserAgent = desktopMode,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            3 -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(apiKey, { apiKey = it; onSaveGeminiApiKey(it) }, singleLine = true, label = { Text("API Key Gemini") }, modifier = Modifier.weight(1f))
                                    FilledTonalButton(onClick = {
                                        onPasteClipboard().takeIf { p -> p.isNotBlank() }?.let {
                                            apiKey = it
                                            onSaveGeminiApiKey(it)
                                        }
                                    }) { Text("Colar") }
                                }
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for ((chipLabel, promptText) in listOf(
                                        "Gerar cifra gospel" to "Monte uma progressão de acordes de adoração em $padSongKey com passagens bonitas.",
                                        "Rearmonizar" to "Rearmonize minhas cifras atuais mantendo a melodia fluida para teclado.",
                                        "Sugerir timbres" to "Quais camadas (piano, pad, strings) combinam melhor para louvor congregacional?",
                                        "Treino BPM" to "Crie um exercício curto de independência das mãos em $bpm BPM."
                                    )) {
                                        AssistChip(
                                            onClick = {
                                                if (!aiLoading) {
                                                    aiMsgs.add(AiChatMessage("user", promptText))
                                                    aiLoading = true
                                                    scope.launch {
                                                        aiMsgs.add(AiChatMessage("assistant", askGemini(apiKey, promptText, chords)))
                                                        aiLoading = false
                                                    }
                                                }
                                            },
                                            label = { Text(chipLabel, fontSize = 10.sp, color = Color(0xFFFFCA28)) }
                                        )
                                    }
                                }
                                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                    items(aiMsgs) { m ->
                                        Text(
                                            text = "${if (m.role == "user") "Você" else "IA"}: ${m.text}",
                                            fontSize = 12.sp,
                                            color = if (m.role == "user") Color(0xFFFFCA28) else Color(0xFFE2E8F0),
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )
                                    }
                                    if (aiLoading) item { Text("Gerando...", fontSize = 11.sp, color = Color(0xFFFFCA28)) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = aiInput,
                                        onValueChange = { aiInput = it },
                                        singleLine = true,
                                        placeholder = { Text("Pergunte sobre cifras, acordes ou timbres...", color = Color(0xFF94A3B8)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(enabled = !aiLoading && aiInput.isNotBlank(), onClick = {
                                        val q = aiInput.trim()
                                        aiInput = ""
                                        aiMsgs.add(AiChatMessage("user", q))
                                        aiLoading = true
                                        scope.launch {
                                            aiMsgs.add(AiChatMessage("assistant", askGemini(apiKey, q, chords)))
                                            aiLoading = false
                                        }
                                    }) { Text("Enviar") }
                                }
                            }

                            else -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        if (playingStems) {
                                            playingStems = false
                                            for (mp in players.values) {
                                                runCatching { mp.pause(); mp.seekTo(0) }
                                            }
                                        } else {
                                            syncStems()
                                            playingStems = players.values.any { runCatching { it.start() }.isSuccess }
                                        }
                                    }) { Text(if (playingStems) "PAUSAR" else "TOCAR STEMS", fontSize = 11.sp) }
                                }
                                stems.forEachIndexed { i, st ->
                                    val stemId = st.id
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(st.label, fontSize = 11.sp, color = Color(0xFFF1F5F9), modifier = Modifier.width(70.dp))
                                        OutlinedButton(onClick = {
                                            pickStemIdx = i
                                            stemPicker.launch(arrayOf("audio/*"))
                                        }) { Text("Áudio", fontSize = 10.sp) }
                                        Slider(st.volume01, {
                                            stems[i] = st.copy(volume01 = it)
                                            syncStems()
                                        }, modifier = Modifier.weight(1f))
                                        Text(
                                            "MUD",
                                            fontSize = 10.sp,
                                            color = if (st.muted) Color.Red else Color.White,
                                            modifier = Modifier.clickable {
                                                stems[i] = st.copy(muted = !st.muted)
                                                syncStems()
                                            }
                                        )
                                        Text(
                                            "SOLO",
                                            fontSize = 10.sp,
                                            color = if (st.solo) Color(0xFFFFB300) else Color.White,
                                            modifier = Modifier.clickable {
                                                stems[i] = st.copy(solo = !st.solo)
                                                syncStems()
                                            }
                                        )
                                    }
                                    runCatching { players[stemId]?.isPlaying }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val shownLayers = layers.take(visibleFaders.coerceIn(1, FADER_SLOT_COUNT))
                    val activeLayers = layers.filter { it.enabled && (it.presetName.isNotBlank() || it.sfPath.isNotBlank()) }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF10151E))
                            .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(12.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("FADERS ($visibleFaders)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))
                            Button(
                                onClick = { setSust(!sustain) },
                                modifier = Modifier.height(26.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (sustain) "SUSTAIN ON" else "SUSTAIN", fontSize = 9.sp) }
                            for (scName in scenes.keys.take(4)) {
                                FilterChip(
                                    selected = scName == activeScene,
                                    onClick = { applyScene(scName) },
                                    label = { Text(scName, fontSize = 10.sp, maxLines = 1) }
                                )
                            }
                            if (setlist.isNotEmpty()) {
                                Text("· SETLIST:", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                for (song in setlist.take(3)) {
                                    AssistChip(
                                        onClick = {
                                            applyScene(song.sceneName)
                                            bpm = song.bpm
                                            padSongKey = song.songKey
                                        },
                                        label = { Text("${song.title} (${song.songKey})", fontSize = 9.sp) }
                                    )
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (l in shownLayers) {
                                    val idx = l.index
                                    Column(
                                        Modifier
                                            .width(122.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (l.enabled) Brush.verticalGradient(listOf(Color(0xFF1D2738), Color(0xFF121824)))
                                                else Brush.verticalGradient(listOf(Color(0xFF141923), Color(0xFF0E121A)))
                                            )
                                            .border(if (l.enabled) 1.5.dp else 1.dp, if (l.enabled) Color(0xFFFFB300) else Color(0xFF232C3B), RoundedCornerShape(12.dp))
                                            .padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("F${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (l.enabled) Color(0xFFFFCA28) else Color(0xFF94A3B8))
                                            Text("${noteName(l.minKey)}-${noteName(l.maxKey)}", fontSize = 8.sp, color = Color(0xFF94A3B8))
                                            IconButton(onClick = {
                                                slotIdx = idx
                                                dialog = "slot_config"
                                            }, modifier = Modifier.size(20.dp)) {
                                                Icon(Icons.Default.Settings, contentDescription = "Configurar fader", modifier = Modifier.size(13.dp))
                                            }
                                        }
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(22.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (l.enabled) Color(0xFF2E7D32) else Color(0xFF26323E))
                                                .combinedClickable(
                                                    onClick = { execControl("slot_${idx + 1}_toggle") },
                                                    onLongClick = {
                                                        learnId = "slot_${idx + 1}_toggle"
                                                        learnLabel = "Fader ${idx + 1} Liga/Desl"
                                                        dialog = "midi_learn"
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(if (l.enabled) "LIGADO" else "DESLIG.", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { openSfSelectorFor(idx) },
                                            contentPadding = PaddingValues(horizontal = 4.dp),
                                            modifier = Modifier.fillMaxWidth().height(26.dp)
                                        ) {
                                            if (l.presetName.isBlank()) Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp))
                                            Text(l.presetName.ifBlank { "Timbre" }, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(
                                            "${(l.volume01 * 100).toInt()}%${midiMap["slot_${idx + 1}_vol"]?.let { " · $it" } ?: ""}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFFCA28),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        ChannelFader(
                                            value = l.volume01,
                                            active = l.enabled,
                                            onChange = { v -> updateLayerAt(idx) { it.copy(volume01 = v, enabled = true) } },
                                            onDone = ::saveAll,
                                            onLongPress = {
                                                learnId = "slot_${idx + 1}_vol"
                                                learnLabel = "Vol ${idx + 1}"
                                                dialog = "midi_learn"
                                            },
                                            modifier = Modifier.width(56.dp).weight(1f)
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("-1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                                updateLayerAt(idx) { it.copy(octaveOffset = (it.octaveOffset - 1).coerceIn(-3, 3), enabled = true) }
                                                saveAll()
                                            })
                                            Text("OCT ${if (l.octaveOffset >= 0) "+${l.octaveOffset}" else "${l.octaveOffset}"}", fontSize = 9.sp, color = Color(0xFFCBD5E1))
                                            Text("+1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                                updateLayerAt(idx) { it.copy(octaveOffset = (it.octaveOffset + 1).coerceIn(-3, 3), enabled = true) }
                                                saveAll()
                                            })
                                        }
                                    }
                                }

                                if (visibleFaders < FADER_SLOT_COUNT) {
                                    Column(
                                        Modifier
                                            .width(96.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF131924))
                                            .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(12.dp))
                                            .clickable {
                                                val nextIdx = visibleFaders.coerceIn(0, FADER_SLOT_COUNT - 1)
                                                visibleFaders = (visibleFaders + 1).coerceAtMost(FADER_SLOT_COUNT)
                                                updateLayerAt(nextIdx) { it.copy(enabled = true) }
                                                saveAll()
                                            }
                                            .padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Criar fader", tint = Color(0xFFFFB300), modifier = Modifier.size(28.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text("CRIAR", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFCA28))
                                        Text("Fader ${visibleFaders + 1}", fontSize = 10.sp, color = Color(0xFFCBD5E1))
                                    }
                                }
                            }

                            Column(
                                Modifier
                                    .width(92.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.verticalGradient(listOf(Color(0xFF1A2230), Color(0xFF0E131C))))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("MASTER", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFCA28))
                                Text("${if (muted) 0 else (masterVol * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                                ChannelFader(
                                    value = if (muted) 0f else masterVol,
                                    active = !muted,
                                    onChange = { v ->
                                        masterVol = v
                                        muted = v <= 0.01f
                                        onMasterGain(if (muted) 0f else masterVol)
                                    },
                                    onDone = ::saveAll,
                                    onLongPress = {
                                        learnId = "mute"
                                        learnLabel = "Master Mute"
                                        dialog = "midi_learn"
                                    },
                                    modifier = Modifier.width(52.dp).weight(1f)
                                )
                                KontaktLevelMeter(level01 = dynamicSignalLevel, muted = muted, compact = true)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (muted) Color(0xFFB71C1C) else Color(0xFF263244))
                                        .clickable {
                                            muted = !muted
                                            onMasterGain(if (muted) 0f else masterVol)
                                            if (muted) {
                                                stopRhythm()
                                                onAllNotesOff()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (muted) "MUDO" else "SOM ON", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        Mini61KeyVisualizer(
                            pressedNotes = pressed + heldBySustain,
                            activeLayers = activeLayers,
                            onPressNote = ::noteDown,
                            onReleaseNote = ::noteUp
                        )
                    }
                }
            }
        }

        pendingMidi?.let { d ->
            AlertDialog(
                onDismissRequest = { pendingMidi = null },
                containerColor = Color(0xFF10141C),
                title = { Text("MIDI DETECTADO", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
                text = { Text("Conectar controlador ${d.name}?", fontSize = 12.sp, color = Color(0xFFE2E8F0)) },
                confirmButton = {
                    Button(onClick = {
                        disconnectMsg = null
                        onToggleMidiDevice(d, true)
                        switchProfile(d.name)
                        saveAll()
                        pendingMidi = null
                    }) { Text("Conectar") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onToggleMidiDevice(d, false)
                        pendingMidi = null
                    }) { Text("Ignorar") }
                }
            )
        }

        when (dialog) {
            "pick_sf" -> {
                val safeSlot = slotIdx.coerceIn(0, TOTAL_LAYER_SLOTS - 1)
                val l = layers[safeSlot]
                val activeSfLabel = selectedSfGroup ?: l.sfLabel.takeIf { it.isNotBlank() }
                val ps = presetsCache[safeSlot].orEmpty()

                fun restoreAndCloseSfDialog() {
                    previewLayerBackup?.let { orig ->
                        val restored = orig.copy(index = safeSlot)
                        layers[safeSlot] = restored
                        onLayerChanged(restored)
                    }
                    previewLayerBackup = null
                    selectedSfGroup = null
                    dialog = null
                }

                AlertDialog(
                    onDismissRequest = { restoreAndCloseSfDialog() },
                    containerColor = Color(0xFF10141C),
                    title = {
                        Text(
                            text = if (activeSfLabel != null) {
                                "Slot ${safeSlot + 1} · $activeSfLabel"
                            } else {
                                "Slot ${safeSlot + 1} · Pastas / SF2"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFFFFCA28)
                        )
                    },
                    text = {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 340.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item {
                                Button(
                                    onClick = {
                                        previewLayerBackup = null
                                        selectedSfGroup = null
                                        dialog = null
                                        sfPicker.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Importar .sf2")
                                }
                            }

                            if (activeSfLabel != null) {
                                item {
                                    Text(
                                        text = "Toque no teclado/MIDI para testar e escolha o instrumento:",
                                        fontSize = 11.sp,
                                        color = Color(0xFFCBD5E1),
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }

                                itemsIndexed(ps) { pi, pn ->
                                    val selectedPreset = l.presetIndex == pi
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selectedPreset) Color(0xFF243146) else Color(0xFF161C27))
                                            .border(
                                                1.dp,
                                                if (selectedPreset) Color(0xFFFFB300) else Color(0xFF263042),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                updateLayerAt(safeSlot) {
                                                    it.copy(
                                                        presetIndex = pi,
                                                        presetName = pn,
                                                        enabled = true
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${pi + 1}. $pn",
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedPreset) FontWeight.Bold else FontWeight.Normal,
                                            color = Color(0xFFF8FAFC)
                                        )
                                        if (selectedPreset) {
                                            Text(
                                                text = "TESTANDO",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFFFCA28)
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(sfItems) { item ->
                                    val lbl = "${item.category}/${item.name}"
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF161C27))
                                            .clickable {
                                                selectedSfGroup = lbl
                                                onLoadLayerSfPath(safeSlot, item.path, lbl) { r ->
                                                    if (r.ok) {
                                                        presetsCache[safeSlot] = r.presets
                                                        updateLayerAt(safeSlot) {
                                                            it.copy(
                                                                sfPath = r.path,
                                                                sfLabel = r.label,
                                                                presetIndex = 0,
                                                                presetName = r.presets.firstOrNull() ?: "Timbre 1",
                                                                enabled = true
                                                            )
                                                        }
                                                    } else {
                                                        Toast.makeText(ctx, "Falha ao abrir $lbl", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "[${item.category}] ${item.name}",
                                            fontSize = 12.sp,
                                            color = Color(0xFFF8FAFC),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "ABRIR >",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFFCA28)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeSfLabel != null) {
                                TextButton(
                                    onClick = {
                                        previewLayerBackup?.let { orig ->
                                            val restored = orig.copy(index = safeSlot)
                                            layers[safeSlot] = restored
                                            onLayerChanged(restored)
                                        }
                                        selectedSfGroup = null
                                    }
                                ) {
                                    Text("Voltar", fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = {
                                    saveAll()
                                    previewLayerBackup = null
                                    selectedSfGroup = null
                                    dialog = null
                                    Toast.makeText(ctx, "Timbre confirmado!", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("Concluir", fontSize = 12.sp)
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { restoreAndCloseSfDialog() }) {
                            Text("Cancelar", fontSize = 12.sp)
                        }
                    }
                )
            }

            "slot_config" -> {
                val safeSlot = slotIdx.coerceIn(0, TOTAL_LAYER_SLOTS - 1)
                val l = layers[safeSlot]
                AlertDialog(
                    onDismissRequest = { dialog = null },
                    containerColor = Color(0xFF10141C),
                    title = { Text("Fader ${safeSlot + 1}", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Volume: ${(l.volume01 * 100).toInt()}%", color = Color(0xFFE2E8F0))
                            Slider(
                                value = l.volume01,
                                onValueChange = { v -> updateLayerAt(safeSlot) { it.copy(volume01 = v, enabled = true) } },
                                onValueChangeFinished = ::saveAll
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val target = (0 until FADER_SLOT_COUNT).firstOrNull {
                                            it != safeSlot && !layers[it].enabled && layers[it].sfPath.isBlank()
                                        } ?: ((safeSlot + 1) % FADER_SLOT_COUNT)
                                        updateLayerAt(target) { l.copy(index = target, enabled = true) }
                                        if (target >= visibleFaders) visibleFaders = (target + 1).coerceAtMost(FADER_SLOT_COUNT)
                                        saveAll()
                                        dialog = null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Duplicar", fontSize = 11.sp) }
                                OutlinedButton(
                                    onClick = {
                                        updateLayerAt(safeSlot) { LayerUiState(safeSlot, enabled = false, presetIndex = -1) }
                                        saveAll()
                                        dialog = null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Limpar", fontSize = 11.sp) }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { dialog = null }) { Text("OK") } }
                )
            }

            "midi_learn" -> learnId?.let { targetId ->
                AlertDialog(
                    onDismissRequest = {
                        dialog = null
                        learnId = null
                    },
                    containerColor = Color(0xFF10141C),
                    title = { Text("MIDI LEARN · $learnLabel", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
                    text = {
                        KontaktModuleCard(title = "SINAL RECEBIDO", badge = lastMidiSignal, accent = Color(0xFF4FC3F7)) {
                            Text(
                                "Mova um fader/botão no controlador ou informe o CC manualmente (atual: ${midiMap[targetId] ?: "Nenhum"}).",
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1)
                            )
                            OutlinedTextField(
                                value = ccInput,
                                onValueChange = { ccInput = it.filter(Char::isDigit) },
                                singleLine = true,
                                label = { Text("CC (0-127)") }
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            ccInput.toIntOrNull()?.coerceIn(0, 127)?.let { ccNum ->
                                midiMap[targetId] = "CC:$ccNum"
                                saveAll()
                            }
                            dialog = null
                            learnId = null
                        }) { Text("Salvar") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            dialog = null
                            learnId = null
                        }) { Text("Cancelar") }
                    }
                )
            }

            "backup" -> {
                val currentBackupText = backupText
                AlertDialog(
                    onDismissRequest = { dialog = null },
                    containerColor = Color(0xFF10141C),
                    title = { Text("Backup JSON", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = currentBackupText,
                                onValueChange = { updated -> backupText = updated },
                                modifier = Modifier.fillMaxWidth().height(150.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        onCopyClipboard("TM Backup", backupText)
                                        Toast.makeText(ctx, "Backup copiado!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Copiar", fontSize = 11.sp) }

                                FilledTonalButton(
                                    onClick = {
                                        val pasted = onPasteClipboard()
                                        if (pasted.isNotBlank()) backupText = pasted
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Colar", fontSize = 11.sp) }

                                Button(
                                    onClick = {
                                        val imported = onImportBackupJson(backupText)
                                        if (imported != null) {
                                            if (imported.profiles.isNotEmpty()) {
                                                profiles.clear()
                                                for (profEntry in imported.profiles.entries) {
                                                    val copiedMap = mutableMapOf<String, String>()
                                                    for (subEntry in profEntry.value.entries) {
                                                        copiedMap[subEntry.key] = subEntry.value
                                                    }
                                                    profiles[profEntry.key] = copiedMap
                                                }
                                                val targetProf = imported.activeProfile.ifBlank {
                                                    profiles.keys.firstOrNull() ?: "Controlador Padrão"
                                                }
                                                switchProfile(targetProf)
                                            }
                                            if (imported.scenes.isNotEmpty()) {
                                                scenes.clear()
                                                for (sceneEntry in imported.scenes.entries) {
                                                    scenes[sceneEntry.key] = ensureTwelveLayers(sceneEntry.value)
                                                }
                                                val targetScene = imported.activeScene.ifBlank {
                                                    scenes.keys.firstOrNull() ?: "Cena Padrão"
                                                }
                                                if (scenes.containsKey(targetScene)) {
                                                    applyScene(targetScene)
                                                }
                                            }
                                            saveAll()
                                            dialog = null
                                            Toast.makeText(ctx, "Backup restaurado!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(ctx, "JSON inválido para restauração.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Restaurar", fontSize = 11.sp) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { dialog = null }) { Text("Fechar") }
                    }
                )
            }
        }
    }
}
