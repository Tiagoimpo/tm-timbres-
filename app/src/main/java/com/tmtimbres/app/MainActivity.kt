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
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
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
import com.tmtimbres.app.audio.DawWavExporter
import com.tmtimbres.app.data.PrefsRepository
import com.tmtimbres.app.model.AiChatMessage
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.GospelRhythm
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.model.PadPresetItem
import com.tmtimbres.app.model.RecordedEvent
import com.tmtimbres.app.model.SavedDawTake
import com.tmtimbres.app.model.SavedSfItem
import com.tmtimbres.app.model.StemTrackUi
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktLevelMeter
import com.tmtimbres.app.ui.KontaktModuleCard
import com.tmtimbres.app.ui.Mini61KeyVisualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

private data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkUrl: String
)

private fun currentVersionCode(context: Context): Int {
    return runCatching {
        val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        val rawCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkg.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            pkg.versionCode
        }
        rawCode.coerceAtLeast(1)
    }.getOrDefault(1)
}

private suspend fun checkRemoteUpdate(
    jsonUrl: String = "https://raw.githubusercontent.com/Tiagoimpo/tm-timbres-/main/version.json"
): AppUpdateInfo? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = (URL(jsonUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@runCatching null
        }
        val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        val obj = JSONObject(raw)
        AppUpdateInfo(
            versionCode = obj.optInt("versionCode", 1),
            versionName = obj.optString("versionName", ""),
            title = obj.optString("title", "Nova atualização disponível"),
            notes = obj.optString("notes", ""),
            apkUrl = obj.optString("apkUrl", "https://github.com/Tiagoimpo/tm-timbres-/releases")
                .ifBlank { "https://github.com/Tiagoimpo/tm-timbres-/releases" }
        )
    }.getOrNull()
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

    private lateinit var prefsRepo: PrefsRepository
    private lateinit var wavExporter: DawWavExporter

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

    companion object {
        init {
            System.loadLibrary("tmtimbres")
        }
        private val CATEGORIES = listOf("pianos", "strings", "pad", "outros")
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

        prefsRepo = PrefsRepository(this)
        wavExporter = DawWavExporter(
            context = this,
            scope = scope,
            onRequestMicPermission = {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1042)
                }
            }
        )

        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val orient = prefsRepo.getOrientation()
        applyOrientation(orient)

        val concurrent = prefsRepo.isConcurrentAudio()
        currentBufferBursts = prefsRepo.getBufferBursts()
        autoConnectMidiEnabled = prefsRepo.isAutoConnectMidi()

        requestAudioFocus(concurrent)
        nativeStartAudio()
        setupMidi()
        refreshAudio(autoPreferPlate = true)
        CATEGORIES.forEach { File(filesDir, "soundfonts/$it").mkdirs() }

        val vol = prefsRepo.getMasterVolume()
        val oct = prefsRepo.getBaseOctave()
        val layers = prefsRepo.getLayers()
        val legacyMap = prefsRepo.getLegacyMidiMap()
        val profiles = prefsRepo.getProfiles(legacyMap)
        val activeProf = prefsRepo.getActiveProfileName(profiles)
        val scenes = prefsRepo.getScenes(layers)
        val activeScene = prefsRepo.getActiveSceneName()

        nativeSetMasterGain(vol)
        applyLayersNative(layers)

        setContent {
            TmTimbresApp(
                initialChordsText = prefsRepo.getChordsText(),
                initialMasterVolume = vol,
                initialOctave = oct,
                initialLayers = layers,
                initialMidiMap = profiles[activeProf] ?: legacyMap,
                initialMidiProfiles = profiles,
                initialActiveProfileName = activeProf,
                initialScenes = scenes,
                initialActiveSceneName = activeScene,
                initialSelectedAudioId = prefsRepo.getSelectedAudioId(),
                initialBufferBursts = currentBufferBursts,
                initialAutoConnectMidi = autoConnectMidiEnabled,
                initialConcurrentAudio = concurrent,
                initialGeminiApiKey = prefsRepo.getGeminiApiKey(),
                initialOrientationMode = orient,
                onPasteClipboard = ::clipboardRead,
                onCopyClipboard = ::clipboardWrite,
                onSelectOrientationMode = { m ->
                    prefsRepo.setOrientation(m)
                    applyOrientation(m)
                },
                onSaveGeminiApiKey = { k -> prefsRepo.saveGeminiApiKey(k) },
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
                    prefsRepo.saveAudioSettings(id, currentBufferBursts, autoMidi, conc)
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
                    prefsRepo.saveAll(lList, mVol, bOct, mMap, profs, aProf, scns, aScn)
                },
                onExportBackupJson = prefsRepo::buildBackup,
                onImportBackupJson = prefsRepo::parseBackup,
                onNoteOn = ::nativeNoteOn,
                onNoteOff = ::nativeNoteOff,
                onPitchBend = ::nativeSetPitchBend,
                onSustain = ::nativeSetSustain,
                onMasterGain = { g ->
                    nativeSetMasterGain(g)
                    prefsRepo.saveMasterVolume(g)
                },
                onAllNotesOff = {
                    nativeSetSustain(false)
                    nativeAllNotesOff()
                },
                onSaveChords = { txt -> prefsRepo.saveChordsText(txt) },
                onStartMicCapture = wavExporter::startMicCapture,
                onStopMicCapture = wavExporter::stopMicCapture,
                onExportWav = wavExporter::renderAndExportWav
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
        list.forEach { l ->
            if (l.sfPath.isNotBlank() && File(l.sfPath).exists()) nativeLoadLayerSoundFont(l.index, l.sfPath)
            applySingleLayerNative(l)
        }
    }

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
                    AudioDeviceEntry(dev.id, if (prod != null && prod != typeName) "$prod ($typeName)" else typeName, typeName, isUsb)
                }
            } else emptyList()
            audioDevices.clear()
            audioDevices.addAll(list)

            if (autoPreferPlate) {
                val preferredPlate = list.firstOrNull { it.isUsbPlate }
                val savedId = prefsRepo.getSelectedAudioId()
                val chosen = preferredPlate ?: list.firstOrNull { it.id == savedId } ?: list.firstOrNull()
                if (chosen != null) {
                    val conc = prefsRepo.isConcurrentAudio()
                    prefsRepo.saveAudioSettings(chosen.id, currentBufferBursts, autoConnectMidiEnabled, conc)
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

    private fun listSavedSfs(): List<SavedSfItem> {
        val diskItems = CATEGORIES.flatMap { cat ->
            File(filesDir, "soundfonts/$cat").listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }
                ?.map { SavedSfItem(cat, it.name, it.absolutePath) } ?: emptyList()
        }
        val factoryAndSaved = prefsRepo.getSoundFontsWithFactory()
        val merged = LinkedHashMap<String, SavedSfItem>()
        factoryAndSaved.forEach { merged[it.path] = it }
        diskItems.forEach { merged[it.path] = it }
        return merged.values.toList()
    }

    private fun readPresets(layerIdx: Int): List<String> =
        (0 until nativeGetLayerPresetCount(layerIdx)).map { i ->
            nativeGetLayerPresetName(layerIdx, i).ifBlank { "Timbre ${i + 1}" }
        }

    private fun loadSfPath(layerIdx: Int, path: String, label: String, onResult: (LayerSfLoadResult) -> Unit) {
        val factoryPresets = prefsRepo.getPresetCacheWithFactory()[path]
        if (!factoryPresets.isNullOrEmpty() && !File(path).exists()) {
            onResult(LayerSfLoadResult(true, path, label, factoryPresets))
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    if (!nativeLoadLayerSoundFont(layerIdx, path)) {
                        if (!factoryPresets.isNullOrEmpty()) LayerSfLoadResult(true, path, label, factoryPresets)
                        else LayerSfLoadResult(false, path, label, emptyList())
                    } else {
                        val real = readPresets(layerIdx)
                        LayerSfLoadResult(true, path, label, real.ifEmpty { factoryPresets.orEmpty() })
                    }
                }.getOrElse {
                    if (!factoryPresets.isNullOrEmpty()) LayerSfLoadResult(true, path, label, factoryPresets)
                    else LayerSfLoadResult(false, path, label, emptyList())
                }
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
                    else {
                        val presets = readPresets(layerIdx)
                        val updatedSf = (prefsRepo.getSavedSoundFonts() + SavedSfItem(cat, name, out.absolutePath)).distinctBy { it.path }
                        prefsRepo.saveSavedSoundFonts(updatedSf)
                        prefsRepo.savePresetCache(prefsRepo.getPresetCache() + (out.absolutePath to presets))
                        LayerSfLoadResult(true, out.absolutePath, "$cat/$name", presets)
                    }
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
                    nativeSetSustain(false)
                    nativeAllNotesOff()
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
                activeMidiIds.removeAll { it !in ids }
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
            nativeSetSustain(false)
            nativeAllNotesOff()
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
                            nativeNoteOff(n)
                        } else {
                            mainHandler.post { onMidiCode?.invoke("NOTE:$n", v) }
                            nativeNoteOn(n, v / 127f)
                        }
                    }
                    i += 3
                }
                0x80 -> {
                    if (i + 2 < end) {
                        val n = msg[i + 1].toInt() and 0x7F
                        mainHandler.post { onMidiCode?.invoke("NOTE_OFF:$n", 0) }
                        nativeNoteOff(n)
                    }
                    i += 3
                }
                0xB0 -> {
                    if (i + 2 < end) {
                        val cc = msg[i + 1].toInt() and 0x7F
                        val v7 = msg[i + 2].toInt() and 0x7F
                        if (cc == 64) {
                            val down = v7 >= 64
                            nativeSetSustain(down)
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        } else if (cc == 120 || cc == 123) {
                            nativeSetSustain(false)
                            nativeAllNotesOff()
                            mainHandler.post { onMidiCode?.invoke("PANIC", 0) }
                        } else {
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        }
                    }
                    i += 3
                }
                0xE0 -> {
                    if (i + 2 < end) nativeSetPitchBend(((msg[i + 2].toInt() and 0x7F) shl 7) or (msg[i + 1].toInt() and 0x7F))
                    i += 3
                }
                else -> i++
            }
        }
    }

    override fun onPause() {
        super.onPause()
        nativeSetSustain(false)
        nativeAllNotesOff()
    }

    override fun onDestroy() {
        wavExporter.stopMicCapture()
        nativeSetSustain(false)
        nativeAllNotesOff()
        scope.cancel()
        openedMidiDevices.values.forEach { runCatching { it.close() } }
        openedMidiDevices.clear()
        deviceCallback?.let { midiManager?.unregisterDeviceCallback(it) }
        midiIoThread.quitSafely()
        nativeStopAudio()
        super.onDestroy()
    }
}

private suspend fun askGemini(apiKey: String, prompt: String, chords: String): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) return@withContext "Cole sua chave da API Gemini para usar o assistente."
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
            if (chords.isNotBlank()) append("Cifras:\n$chords\n\n")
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
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
        }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) "Erro da API ($code)."
        else JSONObject(raw).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim().takeUnless { it.isNullOrBlank() } ?: "Sem resposta."
    }.getOrElse { "Falha de rede: ${it.message}" }
}

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TunedWebView(
    url: String,
    zoomPercent: Int,
    desktopUserAgent: Boolean,
    modifier: Modifier = Modifier
) {
    val mobileUa = remember {
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
    val desktopUa = remember {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
    val targetUa = if (desktopUserAgent) desktopUa else mobileUa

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
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
    )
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
    val localVersionCode = remember(ctx) { currentVersionCode(ctx) }
    var remoteUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val info = checkRemoteUpdate()
        if (info != null && info.versionCode > localVersionCode) {
            remoteUpdate = info
        }
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var studyTab by rememberSaveable { mutableIntStateOf(0) }
    var webZoom by rememberSaveable { mutableIntStateOf(85) }
    var desktopMode by rememberSaveable { mutableStateOf(false) }

    var configSection by rememberSaveable { mutableStateOf("audio") }
    var orient by rememberSaveable { mutableStateOf(initialOrientationMode) }
    var sfItems by remember { mutableStateOf(onListSavedSfs()) }
    var octave by rememberSaveable { mutableIntStateOf(initialOctave) }
    var sustain by remember { mutableStateOf(false) }
    var masterVol by rememberSaveable { mutableFloatStateOf(initialMasterVolume) }
    var muted by remember { mutableStateOf(false) }
    var audioId by rememberSaveable { mutableIntStateOf(initialSelectedAudioId) }
    var bufferBursts by rememberSaveable { mutableIntStateOf(initialBufferBursts.coerceIn(1, 6)) }
    var autoMidi by rememberSaveable { mutableStateOf(initialAutoConnectMidi) }
    var concurrent by rememberSaveable { mutableStateOf(initialConcurrentAudio) }
    var latencyMs by remember { mutableFloatStateOf(onGetLatencyMs()) }
    var pendingMidi by remember { mutableStateOf<MidiDeviceEntry?>(null) }
    var disconnectMsg by remember { mutableStateOf<String?>(null) }
    var lastMidiSignal by remember { mutableStateOf("AGUARDANDO") }
    var rhythm by rememberSaveable { mutableStateOf(GospelRhythm.ADORA_4_4) }
    var rhythmOn by remember { mutableStateOf(false) }
    var bpm by rememberSaveable { mutableIntStateOf(GospelRhythm.ADORA_4_4.defaultBpm) }
    var rhythmVol by rememberSaveable { mutableFloatStateOf(0.55f) }
    var step by remember { mutableIntStateOf(0) }
    val rhythmHandler = remember { Handler(Looper.getMainLooper()) }

    val layers = remember { mutableStateListOf<LayerUiState>().apply { addAll(initialLayers.take(12)) } }
    var visibleFaders by rememberSaveable { mutableIntStateOf(4) }

    val padSlotIndex = 11
    var padVolume01 by rememberSaveable { mutableFloatStateOf(0.75f) }
    var activePadKey by remember { mutableStateOf<String?>(null) }
    val activePadNotes = remember { mutableStateListOf<Int>() }

    val presetsCache = remember { mutableStateMapOf<Int, List<String>>() }
    var previewLayerBackup by remember { mutableStateOf<LayerUiState?>(null) }
    var selectedSfGroup by remember { mutableStateOf<String?>(null) }
    var insideSfPresets by remember { mutableStateOf(false) }

    var activeProf by rememberSaveable { mutableStateOf(initialActiveProfileName) }
    val profiles = remember {
        mutableStateMapOf<String, MutableMap<String, String>>().apply {
            initialMidiProfiles.forEach { (k, v) -> put(k, v.toMutableMap()) }
        }
    }
    val midiMap = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(profiles[initialActiveProfileName] ?: initialMidiMap)
        }
    }
    var activeScene by rememberSaveable { mutableStateOf(initialActiveSceneName) }
    val scenes = remember {
        mutableStateMapOf<String, List<LayerUiState>>().apply {
            putAll(initialScenes)
            if (isEmpty()) put("Cena Padrão", initialLayers.take(12))
        }
    }

    val pressed = remember { mutableStateListOf<Int>() }
    val pendingRelease = remember { mutableSetOf<Int>() }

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
    var micPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun openUpdateUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }.onFailure {
            Toast.makeText(ctx, "Não foi possível abrir o link de atualização.", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveAll() {
        profiles[activeProf] = midiMap.toMutableMap()
        onSaveAllConfig(
            layers.toList(),
            masterVol,
            octave,
            midiMap.toMap(),
            profiles.mapValues { it.value.toMap() },
            activeProf,
            scenes.toMap(),
            activeScene
        )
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
        profiles[activeProf] = midiMap.toMutableMap()
        if (!profiles.containsKey(clean)) profiles[clean] = if (copy) midiMap.toMutableMap() else mutableMapOf()
        activeProf = clean
        midiMap.clear()
        midiMap.putAll(profiles[clean].orEmpty())
    }

    fun applyScene(name: String) {
        val l = scenes[name] ?: return
        activeScene = name
        layers.clear()
        layers.addAll(l.take(12))
        pressed.clear()
        pendingRelease.clear()
        onAllNotesOff()
        onApplyFullLayers(layers.toList())
        saveAll()
    }

    fun setSust(down: Boolean) {
        sustain = down
        onSustain(down)
        if (!down) {
            val rel = pendingRelease.filter { !pressed.contains(it) }
            pendingRelease.clear()
            rel.forEach(onNoteOff)
        }
    }

    fun noteDown(k: Int, v: Float) {
        val vel = v.coerceIn(0.25f, 1f)
        pendingRelease.remove(k)
        if (!pressed.contains(k)) pressed.add(k)
        onNoteOn(k, vel)
        if (recording) {
            val t = (System.currentTimeMillis() - recStart).coerceAtLeast(0L)
            tracks.indices.filter { tracks[it].armed && tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                tracks[i] = tracks[i].copy(events = tracks[i].events + RecordedEvent(t, true, k, vel))
            }
        }
    }

    fun noteUp(k: Int) {
        pressed.remove(k)
        if (sustain) {
            pendingRelease.add(k)
        } else {
            onNoteOff(k)
        }
        if (recording) {
            val t = (System.currentTimeMillis() - recStart).coerceAtLeast(0L)
            tracks.indices.filter { tracks[it].armed && tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                tracks[i] = tracks[i].copy(events = tracks[i].events + RecordedEvent(t, false, k, 0f))
            }
        }
    }

    fun releaseActivePads() {
        activePadNotes.toList().forEach { n -> onNoteOff(n) }
        activePadNotes.clear()
        activePadKey = null
    }

    fun triggerPad(pad: PadPresetItem, vel: Float = padVolume01) {
        releaseActivePads()
        activePadKey = pad.title
        val effectiveVel = (padVolume01 * vel).coerceIn(0.15f, 1.0f)
        pad.notes.forEach { n ->
            val clamped = n.coerceIn(0, 127)
            activePadNotes.add(clamped)
            onNoteOn(clamped, effectiveVel)
        }
    }

    fun stopRhythm() {
        rhythmHandler.removeCallbacksAndMessages(null)
        rhythmOn = false
        step = 0
        onNoteOff(36)
        onNoteOff(42)
    }

    fun startRhythm() {
        stopRhythm()
        if (muted || rhythmVol <= 0.02f) return
        rhythmOn = true
        rhythmHandler.post(object : Runnable {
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
        })
    }

    fun stopDaw() {
        dawHandler.removeCallbacksAndMessages(null)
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
        tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.forEach { tr ->
            tr.events.forEach { ev ->
                if (ev.timeMs > maxT) maxT = ev.timeMs
                dawHandler.postDelayed({ if (playingDaw) if (ev.isNoteOn) onNoteOn(ev.key, ev.velocity) else onNoteOff(ev.key) }, ev.timeMs)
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
                samples.forEach { bb.putShort((it * Short.MAX_VALUE).toInt().toShort()) }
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
        dawHandler.postDelayed({ if (playingDaw) stopDaw() }, maxT + 250L)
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
    val aiMsgs = remember { mutableStateListOf(AiChatMessage("assistant", "Peça cifras, rearmonização ou plano de treino.")) }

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
        stems.forEach { st ->
            val g = if (st.uriString.isBlank() || st.muted || (hasSolo && !st.solo)) 0f else st.volume01.coerceIn(0f, 1f)
            runCatching { players[st.id]?.setVolume(g, g) }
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
                stems[pickStemIdx] = stems[pickStemIdx].copy(fileName = name, uriString = uri.toString(), muted = false)
                syncStems()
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
        sfItems = onListSavedSfs()
        slotIdx = targetSlot
        previewLayerBackup = layers[targetSlot]
        selectedSfGroup = null
        insideSfPresets = false
        if (layers[targetSlot].sfPath.isNotBlank() && presetsCache[targetSlot] == null) {
            onLoadLayerSfPath(targetSlot, layers[targetSlot].sfPath, layers[targetSlot].sfLabel) { r ->
                if (r.ok) presetsCache[targetSlot] = r.presets
            }
        }
        dialog = "pick_sf"
    }

    fun execControl(id: String, ccVal: Int = 127) {
        if (id.startsWith("slot_") && id.endsWith("_vol")) {
            val i = id.removePrefix("slot_").removeSuffix("_vol").toIntOrNull()?.minus(1)
            if (i != null && i in 0 until 12) {
                val v = ccVal.coerceIn(0, 127) / 127f
                layers[i] = layers[i].copy(volume01 = v, enabled = if (v > 0.01f) true else layers[i].enabled).also(onLayerChanged)
            }
            return
        }
        if (id.startsWith("slot_") && id.endsWith("_toggle")) {
            val i = id.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (i != null && i in 0 until 12 && ccVal >= 64) {
                val next = !layers[i].enabled
                layers[i] = layers[i].copy(enabled = next).also(onLayerChanged)
                saveAll()
                if (!next) onAllNotesOff()
            }
            return
        }
        when (id) {
            "octave_down" -> if (ccVal >= 64) {
                pressed.clear()
                pendingRelease.clear()
                onAllNotesOff()
                octave = (octave - 1).coerceIn(1, 6)
                saveAll()
            }
            "octave_up" -> if (ccVal >= 64) {
                pressed.clear()
                pendingRelease.clear()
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
                pendingRelease.clear()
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
                    }
                    if (dialog == "midi_learn" && learnId != null) {
                        midiMap[learnId!!] = code
                        saveAll()
                        dialog = null
                        learnId = null
                    } else {
                        midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                    }
                }
                code.startsWith("NOTE_OFF:") -> {
                    val n = code.removePrefix("NOTE_OFF:").toIntOrNull()
                    if (n != null) pressed.remove(n)
                }
                code == "PANIC" -> {
                    pressed.clear()
                    pendingRelease.clear()
                }
                else -> {
                    lastMidiSignal = "$code ($cc)"
                    if (dialog == "midi_learn" && learnId != null) {
                        midiMap[learnId!!] = code
                        saveAll()
                        dialog = null
                        learnId = null
                    } else if (code == "CC:64" && midiMap["sustain"] == null) setSust(cc >= 64)
                    else midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                }
            }
        }
        onDispose {
            onRegisterAutoAudioSelected(null)
            onRegisterMidiDetected(null)
            onRegisterMidiDisconnected(null)
            onRegisterMidiHandler(null)
            dawHandler.removeCallbacksAndMessages(null)
            rhythmHandler.removeCallbacksAndMessages(null)
            runCatching {
                micPlayer?.stop()
                micPlayer?.release()
            }
            players.values.forEach { runCatching { it.release() } }
            players.clear()
            onAllNotesOff()
        }
    }

    val sfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val target = slotIdx
            onPickSoundFontForLayer(target, uri) { res ->
                if (res.ok) {
                    sfItems = onListSavedSfs()
                    presetsCache[target] = res.presets
                    layers[target] = layers[target].copy(
                        sfPath = res.path,
                        sfLabel = res.label,
                        presetIndex = 0,
                        presetName = res.presets.firstOrNull() ?: "Timbre 1",
                        enabled = true
                    ).also(onLayerChanged)
                    selectedSfGroup = res.label
                    insideSfPresets = true
                    dialog = "pick_sf"
                }
            }
        } else {
            dialog = "pick_sf"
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141A24))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("TM TIMBRES", color = Color(0xFFFFB300), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                listOf(
                    0 to "Faders",
                    3 to "Piano",
                    6 to "Pads",
                    1 to "DAW",
                    2 to "Estudo / IA",
                    7 to "Config"
                ).forEach { (i, lbl) ->
                    FilterChip(
                        selected = tab == i,
                        onClick = { if (i == 7) openSettings(configSection) else tab = i },
                        label = { Text(lbl, fontSize = 11.sp) }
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

            val pendingUpdate = remoteUpdate
            if (pendingUpdate != null && pendingUpdate.versionCode > localVersionCode && !updateDismissed) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF28200B))
                        .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (pendingUpdate.versionName.isNotBlank()) "${pendingUpdate.title} (${pendingUpdate.versionName})"
                            else pendingUpdate.title,
                            color = Color(0xFFFFCA28),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pendingUpdate.notes.isNotBlank()) {
                            Text(
                                pendingUpdate.notes,
                                color = Color(0xFFF8FAFC),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = { openUpdateUrl(pendingUpdate.apkUrl) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(28.dp)
                    ) { Text("Atualizar", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    TextButton(
                        onClick = { updateDismissed = true },
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.height(28.dp)
                    ) { Text("Depois", fontSize = 10.sp) }
                }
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
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "audio" to "Áudio & Placa",
                                "midi" to "MIDI (${activeMidiIds.size}/${midiDevices.size})",
                                "scenes" to "Cenas & Tela",
                                "chords" to "Cifras & Atalhos"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = configSection == key,
                                    onClick = { openSettings(key) },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }

                        LazyColumn(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (configSection) {
                                "midi" -> {
                                    item {
                                        KontaktModuleCard(title = "MIDI · $activeProf", badge = lastMidiSignal, accent = Color(0xFF66BB6A)) {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        autoMidi = !autoMidi
                                                        onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Conectar MIDI automaticamente", fontSize = 12.sp)
                                                Checkbox(autoMidi, {
                                                    autoMidi = it
                                                    onSelectAudioDevice(audioId, bufferBursts, it, concurrent)
                                                })
                                            }
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                profiles.keys.sorted().forEach { p ->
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
                                                OutlinedTextField(
                                                    newName,
                                                    { newName = it },
                                                    singleLine = true,
                                                    label = { Text("Novo perfil") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Button(onClick = {
                                                    if (newName.isNotBlank()) {
                                                        switchProfile(newName, true)
                                                        newName = ""
                                                        saveAll()
                                                    }
                                                }) { Text("Criar") }
                                            }
                                            midiDevices.forEach { d ->
                                                val on = activeMidiIds.contains(d.id)
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            onToggleMidiDevice(d, !on)
                                                            if (!on) {
                                                                switchProfile(d.name)
                                                                saveAll()
                                                            }
                                                        }
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(d.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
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
                                                    backupText = onExportBackupJson(
                                                        profiles.mapValues { it.value.toMap() },
                                                        activeProf,
                                                        scenes.toMap(),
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
                                        KontaktModuleCard(title = "TELA E CENAS", badge = activeScene, accent = Color(0xFFFFB300)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Orientação:", fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                listOf("auto" to "Auto", "landscape" to "Horiz.", "portrait" to "Vert.").forEach { (m, lbl) ->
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
                                                OutlinedTextField(
                                                    newName,
                                                    { newName = it },
                                                    singleLine = true,
                                                    label = { Text("Nome da cena") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Button(onClick = {
                                                    if (newName.isNotBlank()) {
                                                        scenes[newName.trim()] = layers.toList()
                                                        activeScene = newName.trim()
                                                        newName = ""
                                                        saveAll()
                                                    }
                                                }) { Text("Salvar cena") }
                                            }
                                            scenes.keys.toList().sorted().forEach { s ->
                                                Text(
                                                    s,
                                                    fontSize = 12.sp,
                                                    color = if (s == activeScene) Color(0xFFFFCA28) else Color.White,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            applyScene(s)
                                                            tab = 0
                                                        }
                                                        .padding(vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                "chords" -> {
                                    item {
                                        KontaktModuleCard(title = "CIFRAS E PESQUISA RÁPIDA", badge = "REPERTÓRIO", accent = Color(0xFF38BDF8)) {
                                            OutlinedTextField(
                                                chords,
                                                { chords = it },
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(150.dp),
                                                label = { Text("Cifras / Sequência") }
                                            )
                                            Button(onClick = {
                                                onSaveChords(chords)
                                                Toast.makeText(ctx, "Cifras salvas!", Toast.LENGTH_SHORT).show()
                                            }) { Text("Salvar cifras") }
                                            HorizontalDivider(color = Color(0xFF232C3C))
                                            OutlinedTextField(
                                                ytQuery,
                                                { ytQuery = it },
                                                singleLine = true,
                                                label = { Text("Música ou assunto") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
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
                                            val upd = remoteUpdate
                                            if (upd != null && upd.versionCode > localVersionCode) {
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF28200B))
                                                        .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
                                                        .padding(8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        "Versão ${upd.versionName.ifBlank { upd.versionCode.toString() }} disponível",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFFFCA28),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Button(
                                                        onClick = { openUpdateUrl(upd.apkUrl) },
                                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                                        modifier = Modifier.height(28.dp)
                                                    ) { Text("Atualizar", fontSize = 10.sp) }
                                                }
                                            }
                                            KontaktLevelMeter(level01 = masterVol, muted = muted)
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(1 to "1x Ultra", 2 to "2x Padrão", 4 to "4x Estável").forEach { (b, lbl) ->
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
                                                masterVol,
                                                {
                                                    masterVol = it
                                                    muted = it <= 0.01f
                                                    onMasterGain(if (muted) 0f else masterVol)
                                                },
                                                onValueChangeFinished = ::saveAll
                                            )
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        concurrent = !concurrent
                                                        onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Tocar junto com outros apps", fontSize = 12.sp)
                                                Checkbox(concurrent, {
                                                    concurrent = it
                                                    onSelectAudioDevice(audioId, bufferBursts, autoMidi, it)
                                                })
                                            }
                                            audioDevices.forEach { d ->
                                                val sel = audioId == d.id
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            audioId = d.id
                                                            onSelectAudioDevice(d.id, bufferBursts, autoMidi, concurrent)
                                                            latencyMs = onGetLatencyMs()
                                                        }
                                                        .padding(vertical = 3.dp),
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
                    val quickSlots = layers.take(visibleFaders.coerceIn(1, 12))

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

                            GospelRhythm.entries.forEach { r ->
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

                            OutlinedButton(
                                onClick = { execControl("panic") },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("PANIC", fontSize = 10.sp) }
                        }

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF171E2B), Color(0xFF10151F))))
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
                                    color = Color(0xFF94A3B8)
                                )
                            }

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickSlots.forEach { layer ->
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
                                                layers[idx] = layers[idx].copy(enabled = next).also(onLayerChanged)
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
                                                color = if (isOn) zoneColor else Color(0xFF64748B),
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
                                            whites.forEach { off ->
                                                val n = (start + oct * 12 + off).coerceIn(0, 127)
                                                val down = pressed.contains(n)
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
                                                            matchingZones.take(3).forEach { z ->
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
                                        blacks.forEach { (wi, bo) ->
                                            val n = (start + oct * 12 + bo).coerceIn(0, 127)
                                            val down = pressed.contains(n)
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
                    val padPresets = listOf(
                        PadPresetItem("C Pad", listOf(36, 48, 55, 60, 64), Color(0xFFFFB300)),
                        PadPresetItem("G Pad", listOf(43, 47, 50, 59, 62), Color(0xFF38BDF8)),
                        PadPresetItem("Am Pad", listOf(45, 48, 52, 57, 64), Color(0xFF4CAF50)),
                        PadPresetItem("F Pad", listOf(41, 45, 48, 53, 60), Color(0xFFF472B6)),
                        PadPresetItem("Dm Pad", listOf(38, 41, 45, 50, 62), Color(0xFFA78BFA)),
                        PadPresetItem("Em Pad", listOf(40, 43, 47, 52, 64), Color(0xFFFB7185)),
                        PadPresetItem("Bb Pad", listOf(46, 50, 53, 58, 62), Color(0xFF26A69A)),
                        PadPresetItem("Dsus2 Pad", listOf(38, 45, 50, 52, 57), Color(0xFFFF7043))
                    )
                    val padLayer = layers[padSlotIndex]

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
                            Text("DRUM PADS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))
                            OutlinedButton(
                                onClick = { openSfSelectorFor(padSlotIndex) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(padLayer.presetName.ifBlank { "Timbre Pad" }, fontSize = 10.sp, maxLines = 1)
                            }
                            Button(
                                onClick = { setSust(!sustain) },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text(if (sustain) "HOLD ON" else "HOLD / SUST", fontSize = 10.sp) }
                            OutlinedButton(
                                onClick = { releaseActivePads() },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("PARAR PAD", fontSize = 10.sp) }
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
                                    layers[padSlotIndex] = layers[padSlotIndex].copy(volume01 = v, enabled = true).also(onLayerChanged)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 135.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(padPresets) { pad ->
                                val isPlaying = activePadKey == pad.title
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isPlaying) Brush.verticalGradient(listOf(pad.accent.copy(alpha = 0.45f), Color(0xFF1A2230)))
                                            else Brush.verticalGradient(listOf(Color(0xFF18202E), Color(0xFF10151F)))
                                        )
                                        .border(1.5.dp, if (isPlaying) pad.accent else Color(0xFF2B3548), RoundedCornerShape(12.dp))
                                        .pointerInput(pad.title) {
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
                                        Text(pad.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF8FAFC))
                                        Text(
                                            pad.notes.joinToString(" ") { noteName(it) },
                                            fontSize = 10.sp,
                                            color = pad.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .size(10.dp)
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
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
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
                                        tracks.indices.filter { tracks[it].armed && tracks[it].sourceType == "VOZ / MIC" }.forEach { i ->
                                            tracks[i] = tracks[i].copy(pcmBytes = capturedPcm)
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
                                        tracks.indices.filter { tracks[it].armed && tracks[it].sourceType == "VOZ / MIC" }.forEach { i ->
                                            tracks[i] = tracks[i].copy(pcmBytes = capturedPcm)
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
                                onExportWav(titleClean, tracks.toList()) { exportedLocation ->
                                    val allEvents = tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.flatMap { it.events }
                                    savedTakes.add(0, SavedDawTake(titleClean, exportedLocation ?: "", allEvents))
                                    Toast.makeText(
                                        ctx,
                                        if (exportedLocation != null) "WAV salvo em: $exportedLocation" else "Gravação salva na sessão: $titleClean",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }) { Text("Salvar / WAV", fontSize = 11.sp) }
                        }

                        LazyColumn(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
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
                                            color = if (hasAudioData) Color(0xFF4CAF50) else Color(0xFF94A3B8)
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
                                    Text(
                                        "MÚSICAS SALVAS / EXPORTADAS",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFFB300),
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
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
                                                color = Color(0xFF94A3B8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                stopDaw()
                                                playingDaw = true
                                                var maxT = 0L
                                                take.events.forEach { ev ->
                                                    if (ev.timeMs > maxT) maxT = ev.timeMs
                                                    dawHandler.postDelayed({ if (playingDaw) if (ev.isNoteOn) onNoteOn(ev.key, ev.velocity) else onNoteOff(ev.key) }, ev.timeMs)
                                                }
                                                dawHandler.postDelayed({ if (playingDaw) stopDaw() }, maxT + 250L)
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
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                0 to "YouTube",
                                1 to "Cifras & Sites",
                                2 to "Pesquisa",
                                3 to "IA",
                                4 to "Stems"
                            ).forEach { (i, l) ->
                                FilterChip(selected = studyTab == i, onClick = { studyTab = i }, label = { Text(l, fontSize = 11.sp) })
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
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { webUrl = "https://www.cifraclub.com.br/" }) { Text("Cifra Club", fontSize = 10.sp) }
                                    OutlinedButton(onClick = { webUrl = "https://www.letras.mus.br/" }) { Text("Letras", fontSize = 10.sp) }
                                }
                                TunedWebView(
                                    url = webUrl,
                                    zoomPercent = webZoom,
                                    desktopUserAgent = desktopMode,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            2 -> {
                                TunedWebView(
                                    url = searchUrl,
                                    zoomPercent = webZoom,
                                    desktopUserAgent = desktopMode,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            3 -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        apiKey,
                                        {
                                            apiKey = it
                                            onSaveGeminiApiKey(it)
                                        },
                                        singleLine = true,
                                        label = { Text("API Key Gemini") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(onClick = {
                                        onPasteClipboard().takeIf { p -> p.isNotBlank() }?.let {
                                            apiKey = it
                                            onSaveGeminiApiKey(it)
                                        }
                                    }) { Text("Colar") }
                                }
                                LazyColumn(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    items(aiMsgs) { m -> Text("${if (m.role == "user") "Você" else "IA"}: ${m.text}", fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) }
                                    if (aiLoading) item { Text("Gerando...", fontSize = 11.sp, color = Color(0xFFFFCA28)) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(aiInput, { aiInput = it }, singleLine = true, modifier = Modifier.weight(1f))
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
                                            players.values.forEach {
                                                runCatching {
                                                    it.pause()
                                                    it.seekTo(0)
                                                }
                                            }
                                        } else {
                                            syncStems()
                                            playingStems = players.values.any { runCatching { it.start() }.isSuccess }
                                        }
                                    }) { Text(if (playingStems) "PAUSAR" else "TOCAR STEMS", fontSize = 11.sp) }
                                }
                                stems.forEachIndexed { i, st ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(st.label, fontSize = 11.sp, modifier = Modifier.width(70.dp))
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
                                }
                            }
                        }
                    }
                }

                else -> {
                    val shownLayers = layers.take(visibleFaders.coerceIn(1, 11))
                    val activeLayers = layers.filter { it.enabled && (it.presetName.isNotBlank() || it.sfPath.isNotBlank()) }
                    val faderCards: List<@Composable () -> Unit> = buildList {
                        shownLayers.forEach { l ->
                            val idx = l.index
                            add {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (l.enabled) Brush.verticalGradient(listOf(Color(0xFF1D2738), Color(0xFF121824)))
                                            else Brush.verticalGradient(listOf(Color(0xFF141923), Color(0xFF0E121A)))
                                        )
                                        .border(
                                            if (l.enabled) 1.5.dp else 1.dp,
                                            if (l.enabled) Color(0xFFFFB300) else Color(0xFF232C3B),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("F${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (l.enabled) Color(0xFFFFCA28) else Color(0xFF94A3B8))
                                        Text("${noteName(l.minKey)}-${noteName(l.maxKey)}", fontSize = 8.sp, color = Color(0xFF64748B))
                                        IconButton(onClick = {
                                            slotIdx = idx
                                            dialog = "slot_config"
                                        }, modifier = Modifier.size(20.dp)) { Icon(Icons.Default.Settings, null, Modifier.size(13.dp)) }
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(26.dp)
                                    ) {
                                        if (l.presetName.isBlank()) Icon(Icons.Default.Add, null, Modifier.size(12.dp))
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
                                        onChange = { v -> layers[idx] = l.copy(volume01 = v, enabled = true).also(onLayerChanged) },
                                        onDone = ::saveAll,
                                        onLongPress = {
                                            learnId = "slot_${idx + 1}_vol"
                                            learnLabel = "Vol ${idx + 1}"
                                            dialog = "midi_learn"
                                        },
                                        modifier = Modifier
                                            .width(52.dp)
                                            .weight(1f)
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("-1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                            layers[idx] = l.copy(octaveOffset = (l.octaveOffset - 1).coerceIn(-3, 3), enabled = true).also(onLayerChanged)
                                            saveAll()
                                        })
                                        Text("OCT ${if (l.octaveOffset >= 0) "+${l.octaveOffset}" else "${l.octaveOffset}"}", fontSize = 9.sp, color = Color(0xFFCBD5E1))
                                        Text("+1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                            layers[idx] = l.copy(octaveOffset = (l.octaveOffset + 1).coerceIn(-3, 3), enabled = true).also(onLayerChanged)
                                            saveAll()
                                        })
                                    }
                                }
                            }
                        }

                        if (visibleFaders < 11) {
                            add {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF131924))
                                        .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(12.dp))
                                        .clickable {
                                            val nextIdx = visibleFaders
                                            visibleFaders = (visibleFaders + 1).coerceAtMost(11)
                                            layers[nextIdx] = layers[nextIdx].copy(enabled = true).also(onLayerChanged)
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
                    }

                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF10151E))
                            .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(12.dp))
                            .padding(6.dp)
                    ) {
                        val isPortrait = maxWidth < maxHeight

                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("FADERS ($visibleFaders)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))
                                scenes.keys.take(4).forEach { scName ->
                                    FilterChip(
                                        selected = scName == activeScene,
                                        onClick = { applyScene(scName) },
                                        label = { Text(scName, fontSize = 10.sp, maxLines = 1) }
                                    )
                                }
                                OutlinedButton(
                                    onClick = { execControl("panic") },
                                    modifier = Modifier.height(28.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) { Text("PANIC", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF5350)) }
                            }

                            if (isPortrait) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF161E2B))
                                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "MASTER · ${if (muted) 0 else (masterVol * 100).toInt()}%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFFCA28)
                                        )
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (muted) Color(0xFFB71C1C) else Color(0xFF263244))
                                                .clickable {
                                                    muted = !muted
                                                    onMasterGain(if (muted) 0f else masterVol)
                                                    if (muted) {
                                                        stopRhythm()
                                                        onAllNotesOff()
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(if (muted) "MUDO" else "SOM ON", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Slider(
                                        value = if (muted) 0f else masterVol,
                                        onValueChange = { v ->
                                            masterVol = v
                                            muted = v <= 0.01f
                                            onMasterGain(if (muted) 0f else masterVol)
                                        },
                                        onValueChangeFinished = ::saveAll
                                    )
                                    KontaktLevelMeter(level01 = masterVol, muted = muted)
                                }

                                val pairedRows = faderCards.chunked(2)
                                LazyColumn(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(pairedRows) { pair ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            pair.forEach { card ->
                                                Box(Modifier.weight(1f)) { card() }
                                            }
                                            if (pair.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        faderCards.forEach { card ->
                                            Box(Modifier.width(122.dp).fillMaxHeight()) { card() }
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
                                        verticalArrangement = Arrangement.SpaceBetween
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
                                            modifier = Modifier
                                                .width(52.dp)
                                                .weight(1f)
                                        )
                                        KontaktLevelMeter(level01 = masterVol, muted = muted)
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(24.dp)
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
                                            Text(if (muted) "MUDO" else "SOM ON", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Mini61KeyVisualizer(
                                pressedNotes = pressed,
                                activeLayers = activeLayers,
                                onPressNote = ::noteDown,
                                onReleaseNote = ::noteUp
                            )
                        }
                    }
                }
            }
        }

        pendingMidi?.let { d ->
            AlertDialog(
                onDismissRequest = { pendingMidi = null },
                containerColor = Color(0xFF10141C),
                title = { Text("MIDI DETECTADO", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
                text = { Text("Conectar controlador ${d.name}?", fontSize = 12.sp) },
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
                val l = layers[slotIdx]
                val activeSfLabel = if (insideSfPresets) {
                    selectedSfGroup ?: l.sfLabel.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val ps = presetsCache[slotIdx].orEmpty()

                AlertDialog(
                    onDismissRequest = {
                        previewLayerBackup?.let { orig ->
                            layers[slotIdx] = orig
                            onLayerChanged(orig)
                        }
                        previewLayerBackup = null
                        selectedSfGroup = null
                        insideSfPresets = false
                        dialog = null
                    },
                    containerColor = Color(0xFF10141C),
                    title = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (activeSfLabel != null) "Slot ${slotIdx + 1} · $activeSfLabel"
                                else "Slot ${slotIdx + 1} · Timbres",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFFFFCA28),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (activeSfLabel != null) {
                                    OutlinedButton(
                                        onClick = {
                                            insideSfPresets = false
                                            selectedSfGroup = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text("Voltar", fontSize = 10.sp) }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        insideSfPresets = false
                                        dialog = null
                                        sfPicker.launch(arrayOf("*/*"))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(28.dp)
                                ) { Text("+ .sf2", fontSize = 10.sp) }
                            }
                        }
                    },
                    text = {
                        LazyColumn(
                            Modifier.heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (activeSfLabel != null) {
                                itemsIndexed(ps) { pi, pn ->
                                    val selectedPreset = l.presetIndex == pi
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selectedPreset) Color(0xFF243146) else Color(0xFF161C27))
                                            .border(
                                                1.dp,
                                                if (selectedPreset) Color(0xFFFFB300) else Color(0xFF263042),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                val updated = l.copy(presetIndex = pi, presetName = pn, enabled = true)
                                                layers[slotIdx] = updated
                                                onLayerChanged(updated)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${pi + 1}. $pn",
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedPreset) FontWeight.Bold else FontWeight.Normal,
                                            color = Color(0xFFF8FAFC),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (selectedPreset) {
                                            Text(
                                                "ATIVO",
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
                                    val isSingleDirect = item.category.equals("timbres", ignoreCase = true) ||
                                        item.category.equals("avulsos", ignoreCase = true) ||
                                        item.category.equals("diretos", ignoreCase = true) ||
                                        item.name.endsWith(".tmsf", ignoreCase = true) ||
                                        item.name.endsWith(".inst", ignoreCase = true)
                                    val isSelectedNow = l.sfPath == item.path && l.enabled

                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelectedNow) Color(0xFF243146) else Color(0xFF161C27))
                                            .border(
                                                1.dp,
                                                if (isSelectedNow) Color(0xFFFFB300) else Color(0xFF263042),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                if (isSingleDirect) {
                                                    val cleanTitle = item.name.substringBeforeLast(".")
                                                    val updated = l.copy(
                                                        sfPath = item.path,
                                                        sfLabel = lbl,
                                                        presetIndex = 0,
                                                        presetName = cleanTitle,
                                                        enabled = true
                                                    )
                                                    layers[slotIdx] = updated
                                                    onLayerChanged(updated)
                                                    onLoadLayerSfPath(slotIdx, item.path, lbl) { r ->
                                                        if (r.ok && r.presets.isNotEmpty()) {
                                                            presetsCache[slotIdx] = r.presets
                                                        }
                                                    }
                                                } else {
                                                    selectedSfGroup = lbl
                                                    insideSfPresets = true
                                                    onLoadLayerSfPath(slotIdx, item.path, lbl) { r ->
                                                        if (r.ok) {
                                                            presetsCache[slotIdx] = r.presets
                                                            val updated = l.copy(
                                                                sfPath = r.path,
                                                                sfLabel = r.label,
                                                                presetIndex = 0,
                                                                presetName = r.presets.firstOrNull() ?: "Timbre 1",
                                                                enabled = true
                                                            )
                                                            layers[slotIdx] = updated
                                                            onLayerChanged(updated)
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isSingleDirect) item.name.substringBeforeLast(".") else "[${item.category}] ${item.name}",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelectedNow) FontWeight.Bold else FontWeight.Normal,
                                            color = Color(0xFFF8FAFC),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSingleDirect) {
                                            Text(
                                                if (isSelectedNow) "SELECIONADO" else "USAR",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF4CAF50)
                                            )
                                        } else {
                                            Text(
                                                "ABRIR >",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFFCA28)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            saveAll()
                            previewLayerBackup = null
                            selectedSfGroup = null
                            insideSfPresets = false
                            dialog = null
                            Toast.makeText(ctx, "Timbre confirmado!", Toast.LENGTH_SHORT).show()
                        }) { Text("Concluir") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            previewLayerBackup?.let { orig ->
                                layers[slotIdx] = orig
                                onLayerChanged(orig)
                            }
                            previewLayerBackup = null
                            selectedSfGroup = null
                            insideSfPresets = false
                            dialog = null
                        }) { Text("Cancelar") }
                    }
                )
            }
            "slot_config" -> {
                val l = layers[slotIdx]
                AlertDialog(
                    onDismissRequest = { dialog = null },
                    containerColor = Color(0xFF10141C),
                    title = { Text("Fader ${slotIdx + 1}", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Volume: ${(l.volume01 * 100).toInt()}%")
                            Slider(l.volume01, { layers[slotIdx] = l.copy(volume01 = it, enabled = true).also(onLayerChanged) }, onValueChangeFinished = ::saveAll)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val target = (0 until 11).firstOrNull { it != slotIdx && !layers[it].enabled && layers[it].sfPath.isBlank() }
                                            ?: ((slotIdx + 1) % 11)
                                        layers[target] = l.copy(index = target, enabled = true).also(onLayerChanged)
                                        if (target >= visibleFaders) visibleFaders = (target + 1).coerceAtMost(11)
                                        saveAll()
                                        dialog = null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Duplicar", fontSize = 11.sp) }
                                OutlinedButton(
                                    onClick = {
                                        layers[slotIdx] = LayerUiState(slotIdx, enabled = false, presetIndex = -1).also(onLayerChanged)
                                        if (visibleFaders > 4 && slotIdx == visibleFaders - 1) visibleFaders -= 1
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
            "midi_learn" -> learnId?.let { id ->
                AlertDialog(
                    onDismissRequest = {
                        dialog = null
                        learnId = null
                    },
                    containerColor = Color(0xFF10141C),
                    title = { Text("MIDI LEARN · $learnLabel", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
                    text = {
                        KontaktModuleCard(title = "SINAL RECEBIDO", badge = lastMidiSignal, accent = Color(0xFF4FC3F7)) {
                            Text("Mova um fader/botão no controlador ou informe o CC manualmente (atual: ${midiMap[id] ?: "Nenhum"}).", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            OutlinedTextField(ccInput, { ccInput = it.filter(Char::isDigit) }, singleLine = true, label = { Text("CC (0-127)") })
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            ccInput.toIntOrNull()?.coerceIn(0, 127)?.let {
                                midiMap[id] = "CC:$it"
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
            "backup" -> AlertDialog(
                onDismissRequest = { dialog = null },
                containerColor = Color(0xFF10141C),
                title = { Text("Backup JSON", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            backupText,
                            { backupText = it },
                            Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(onClick = { onCopyClipboard("TM Backup", backupText) }, Modifier.weight(1f)) { Text("Copiar", fontSize = 11.sp) }
                            FilledTonalButton(onClick = { onPasteClipboard().takeIf { it.isNotBlank() }?.let { backupText = it } }, Modifier.weight(1f)) { Text("Colar", fontSize = 11.sp) }
                            Button(onClick = {
                                onImportBackupJson(backupText)?.let { b ->
                                    if (b.profiles.isNotEmpty()) {
                                        profiles.clear()
                                        b.profiles.forEach { (k, v) -> profiles[k] = v.toMutableMap() }
                                        switchProfile(b.activeProfile.ifBlank { profiles.keys.first() })
                                    }
                                    if (b.scenes.isNotEmpty()) {
                                        scenes.clear()
                                        scenes.putAll(b.scenes)
                                        applyScene(b.activeScene.ifBlank { scenes.keys.first() })
                                    }
                                    saveAll()
                                    dialog = null
                                }
                            }, Modifier.weight(1f)) { Text("Restaurar", fontSize = 11.sp) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Fechar") } }
            )
        }
    }
}
