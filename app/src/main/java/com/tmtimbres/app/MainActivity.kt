@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tmtimbres.app.audio.DawWavExporter
import com.tmtimbres.app.audio.InfinitePadController
import com.tmtimbres.app.data.PrefsRepository
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.model.SavedSfItem
import com.tmtimbres.app.ui.TmTimbresApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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
    private val infinitePad = InfinitePadController()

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

    private val loadedSfPathByLayer = mutableMapOf<Int, String>()
    private val layerMutexes = Array(12) { Mutex() }

    companion object {
        init {
            runCatching { System.loadLibrary("tmtimbres") }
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
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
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

        val chordsInit = runCatching { prefsRepo.getChordsText() }.getOrDefault("")
        val volInit = runCatching { prefsRepo.getMasterVolume() }.getOrDefault(0.85f).coerceIn(0f, 1f)
        val octInit = runCatching { prefsRepo.getBaseOctave() }.getOrDefault(3).coerceIn(1, 6)
        val layersInit = runCatching { prefsRepo.getLayers() }.getOrElse {
            List(12) { idx -> LayerUiState(index = idx) }
        }
        val midiMapInit = runCatching { prefsRepo.getLegacyMidiMap() }.getOrElse { mutableMapOf() }
        val profilesInit = runCatching { prefsRepo.getProfiles(midiMapInit) }.getOrElse {
            mutableMapOf("Controlador Padrão" to midiMapInit.toMutableMap())
        }
        val activeProfInit = runCatching { prefsRepo.getActiveProfileName(profilesInit) }
            .getOrDefault("Controlador Padrão")
        val scenesInit = runCatching { prefsRepo.getScenes(layersInit) }.getOrElse {
            mutableMapOf("Cena Padrão" to layersInit.take(12))
        }
        val activeSceneInit = runCatching { prefsRepo.getActiveSceneName() }.getOrDefault("Cena Padrão")
        val audioIdInit = runCatching { prefsRepo.getSelectedAudioId() }.getOrDefault(-1)
        val burstsInit = runCatching { prefsRepo.getBufferBursts() }.getOrDefault(2).coerceIn(1, 6)
        val autoMidiInit = runCatching { prefsRepo.isAutoConnectMidi() }.getOrDefault(true)
        val concurrentInit = runCatching { prefsRepo.isConcurrentAudio() }.getOrDefault(true)
        val apiKeyInit = runCatching { prefsRepo.getGeminiApiKey() }.getOrDefault("")
        val orientInit = runCatching { prefsRepo.getOrientation() }.getOrDefault("auto")

        currentBufferBursts = burstsInit
        autoConnectMidiEnabled = autoMidiInit
        applyOrientation(orientInit)

        setContent {
            TmTimbresApp(
                initialChordsText = chordsInit,
                initialMasterVolume = volInit,
                initialOctave = octInit,
                initialLayers = layersInit,
                initialMidiMap = midiMapInit,
                initialMidiProfiles = profilesInit.mapValues { it.value.toMap() },
                initialActiveProfileName = activeProfInit,
                initialScenes = scenesInit,
                initialActiveSceneName = activeSceneInit,
                initialSelectedAudioId = audioIdInit,
                initialBufferBursts = burstsInit,
                initialAutoConnectMidi = autoMidiInit,
                initialConcurrentAudio = concurrentInit,
                initialGeminiApiKey = apiKeyInit,
                initialOrientationMode = orientInit,
                onPasteClipboard = ::clipboardRead,
                onCopyClipboard = ::clipboardWrite,
                onSelectOrientationMode = { mode ->
                    runCatching { prefsRepo.setOrientation(mode) }
                    applyOrientation(mode)
                },
                onSaveGeminiApiKey = { key ->
                    runCatching { prefsRepo.saveGeminiApiKey(key) }
                },
                midiDevices = midiDevices,
                activeMidiIds = activeMidiIds,
                audioDevices = audioDevices,
                onToggleMidiDevice = ::toggleMidi,
                onRegisterMidiDetected = { onMidiAdded = it },
                onRegisterMidiDisconnected = { onMidiRemoved = it },
                onRegisterAutoAudioSelected = { onAutoAudioSelected = it },
                onRefreshAudioDevices = { refreshAudio(autoPreferPlate = false) },
                onGetLatencyMs = { runCatching { nativeGetEstimatedLatencyMs() }.getOrDefault(0f) },
                onSelectAudioDevice = { devId, bursts, autoMidi, conc ->
                    currentBufferBursts = bursts.coerceIn(1, 6)
                    autoConnectMidiEnabled = autoMidi
                    runCatching { prefsRepo.saveAudioSettings(devId, currentBufferBursts, autoMidi, conc) }
                    applyAudio(devId, currentBufferBursts, conc)
                },
                onListSavedSfs = ::listSavedSfs,
                onLoadLayerSfPath = ::loadSfPath,
                onRegisterMidiHandler = { onMidiCode = it },
                onRefreshMidi = { refreshMidi(notify = true, autoConnectOnStart = false) },
                onPickSoundFontForLayer = ::importSf,
                onImportSoundFontsBatch = ::importSfBatch,
                onStartInfinitePad = ::startInfinitePad,
                onSetInfinitePadNote = ::setInfinitePadNote,
                onSetInfinitePadVolume = ::setInfinitePadVolume,
                onStopInfinitePad = ::stopInfinitePad,
                onLayerChanged = ::applySingleLayerNative,
                onApplyFullLayers = ::applyLayersNative,
                onSaveAllConfig = { layers, vol, oct, map, profs, actProf, scns, actScn ->
                    runCatching {
                        prefsRepo.saveAll(layers, vol, oct, map, profs, actProf, scns, actScn)
                    }
                },
                onExportBackupJson = { profs, actProf, scns, actScn ->
                    prefsRepo.buildBackup(profs, actProf, scns, actScn)
                },
                onImportBackupJson = { raw ->
                    prefsRepo.parseBackup(raw)
                },
                onNoteOn = { key, vel -> runCatching { nativeNoteOn(key, vel) } },
                onNoteOff = { key -> runCatching { nativeNoteOff(key) } },
                onPitchBend = { bend -> runCatching { nativeSetPitchBend(bend) } },
                onSustain = { down -> runCatching { nativeSetSustain(down) } },
                onMasterGain = { gain -> runCatching { nativeSetMasterGain(gain) } },
                onAllNotesOff = {
                    runCatching { infinitePad.stop() }
                    runCatching { nativeAllNotesOff() }
                },
                onSaveChords = { txt -> runCatching { prefsRepo.saveChordsText(txt) } },
                onStartMicCapture = { runCatching { wavExporter.startMicCapture() } },
                onStopMicCapture = {
                    runCatching { wavExporter.stopMicCapture() }.getOrDefault(ByteArray(0))
                },
                onExportWav = { _, _, cb ->
                    cb(null)
                }
            )
        }

        scope.launch(Dispatchers.IO) {
            runCatching { CATEGORIES.forEach { File(filesDir, "soundfonts/$it").mkdirs() } }
            runCatching { nativeStartAudio() }
            runCatching { nativeSetMasterGain(if (volInit <= 0.01f) 0f else volInit) }

            layersInit.forEach { l ->
                val mutex = layerMutexes.getOrNull(l.index)
                if (mutex != null) {
                    mutex.withLock {
                        if (l.enabled && l.sfPath.isNotBlank() && File(l.sfPath).exists()) {
                            runCatching {
                                if (nativeLoadLayerSoundFont(l.index, l.sfPath)) {
                                    loadedSfPathByLayer[l.index] = l.sfPath
                                }
                            }
                        }
                        pushLayerConfigDirect(l)
                    }
                } else {
                    pushLayerConfigDirect(l)
                }
            }

            withContext(Dispatchers.Main) {
                runCatching { refreshAudio(autoPreferPlate = true) }
                runCatching { setupMidi() }
            }
        }
    }

    fun startInfinitePad(noteName: String = "C", volume01: Float = 0.75f) {
        runCatching { infinitePad.start(noteName = noteName, volume01 = volume01) }
    }

    fun setInfinitePadNote(noteName: String) {
        runCatching { infinitePad.setRootNote(noteName) }
    }

    fun setInfinitePadVolume(volume01: Float) {
        runCatching { infinitePad.setVolume01(volume01) }
    }

    fun stopInfinitePad() {
        runCatching { infinitePad.stop() }
    }

    private fun pushLayerConfigDirect(l: LayerUiState) {
        runCatching {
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
    }

    private fun applySingleLayerNative(l: LayerUiState) {
        val mutex = layerMutexes.getOrNull(l.index)
        val sfPath = l.sfPath
        val alreadyLoaded = loadedSfPathByLayer[l.index] == sfPath
        val needsSfLoad = sfPath.isNotBlank() && !alreadyLoaded && File(sfPath).exists()

        if (!needsSfLoad && mutex == null) {
            pushLayerConfigDirect(l)
            return
        }

        scope.launch(Dispatchers.IO) {
            val targetMutex = mutex ?: return@launch
            targetMutex.withLock {
                if (needsSfLoad) {
                    runCatching {
                        if (nativeLoadLayerSoundFont(l.index, sfPath)) {
                            loadedSfPathByLayer[l.index] = sfPath
                        }
                    }
                }
                pushLayerConfigDirect(l)
            }
        }
    }

    private fun applyLayersNative(list: List<LayerUiState>) {
        list.forEach { l ->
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
        runCatching { requestAudioFocus(concurrent) }
        @Suppress("DEPRECATION")
        runCatching { audioManager?.isSpeakerphoneOn = (devId <= 0) }
        runCatching { nativeSetAudioOutputConfig(if (devId > 0) devId else 0, bursts.coerceIn(1, 6)) }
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
                val mutex = layerMutexes.getOrNull(layerIdx)
                val block: suspend () -> LayerSfLoadResult = {
                    runCatching {
                        if (!nativeLoadLayerSoundFont(layerIdx, path)) {
                            if (!factoryPresets.isNullOrEmpty()) LayerSfLoadResult(true, path, label, factoryPresets)
                            else LayerSfLoadResult(false, path, label, emptyList())
                        } else {
                            loadedSfPathByLayer[layerIdx] = path
                            val real = readPresets(layerIdx)
                            if (real.isNotEmpty()) {
                                prefsRepo.savePresetCache(prefsRepo.getPresetCache() + (path to real))
                            }
                            LayerSfLoadResult(true, path, label, real.ifEmpty { factoryPresets.orEmpty() })
                        }
                    }.getOrElse {
                        if (!factoryPresets.isNullOrEmpty()) LayerSfLoadResult(true, path, label, factoryPresets)
                        else LayerSfLoadResult(false, path, label, emptyList())
                    }
                }
                if (mutex != null) mutex.withLock { block() } else block()
            }
            onResult(res)
        }
    }

    private fun detectCategory(lowerName: String): String = when {
        listOf("piano", "rhodes", "upright", "grand").any { lowerName.contains(it) } -> "pianos"
        listOf("string", "viol", "cello", "orch").any { lowerName.contains(it) } -> "strings"
        listOf("pad", "ambient", "synth", "choir").any { lowerName.contains(it) } -> "pad"
        else -> "outros"
    }

    private fun resolveDisplayName(uri: Uri): String =
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        } ?: (uri.lastPathSegment ?: "soundfont_${System.currentTimeMillis()}.sf2")

    private fun importSf(layerIdx: Int, uri: Uri, onResult: (LayerSfLoadResult) -> Unit) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val mutex = layerMutexes.getOrNull(layerIdx)
                val block: suspend () -> LayerSfLoadResult = {
                    runCatching {
                        val name = resolveDisplayName(uri)
                        val cat = detectCategory(name.lowercase())
                        val out = File(filesDir, "soundfonts/$cat").apply { mkdirs() }.resolve(name)
                        contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { inp.copyTo(it) } }
                            ?: return@runCatching LayerSfLoadResult(false, "", name, emptyList())
                        if (!nativeLoadLayerSoundFont(layerIdx, out.absolutePath)) {
                            LayerSfLoadResult(false, out.absolutePath, name, emptyList())
                        } else {
                            loadedSfPathByLayer[layerIdx] = out.absolutePath
                            val presets = readPresets(layerIdx)
                            val updatedSf = (prefsRepo.getSavedSoundFonts() + SavedSfItem(cat, name, out.absolutePath)).distinctBy { it.path }
                            prefsRepo.saveSavedSoundFonts(updatedSf)
                            prefsRepo.savePresetCache(prefsRepo.getPresetCache() + (out.absolutePath to presets))
                            LayerSfLoadResult(true, out.absolutePath, "$cat/$name", presets)
                        }
                    }.getOrElse { LayerSfLoadResult(false, "", "Erro ao carregar .sf2", emptyList()) }
                }
                if (mutex != null) mutex.withLock { block() } else block()
            }
            onResult(res)
        }
    }

    private fun importSfBatch(layerIdx: Int, uris: List<Uri>, onResult: (LayerSfLoadResult) -> Unit) {
        if (uris.isEmpty()) {
            onResult(LayerSfLoadResult(false, "", "", emptyList()))
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val mutex = layerMutexes.getOrNull(layerIdx)
                val block: suspend () -> LayerSfLoadResult = {
                    runCatching {
                        val importedItems = mutableListOf<SavedSfItem>()
                        val cacheUpdates = mutableMapOf<String, List<String>>()
                        var lastLoaded: LayerSfLoadResult? = null

                        uris.forEachIndexed { idx, uri ->
                            runCatching {
                                val name = resolveDisplayName(uri)
                                val cat = detectCategory(name.lowercase())
                                val out = File(filesDir, "soundfonts/$cat").apply { mkdirs() }.resolve(name)
                                contentResolver.openInputStream(uri)?.use { inp ->
                                    FileOutputStream(out).use { inp.copyTo(it) }
                                }
                                if (out.exists() && out.length() > 0L) {
                                    val item = SavedSfItem(cat, name, out.absolutePath)
                                    importedItems.add(item)
                                    if (nativeLoadLayerSoundFont(layerIdx, out.absolutePath)) {
                                        loadedSfPathByLayer[layerIdx] = out.absolutePath
                                        val presets = readPresets(layerIdx)
                                        cacheUpdates[out.absolutePath] = presets
                                        if (idx == uris.lastIndex) {
                                            lastLoaded = LayerSfLoadResult(true, out.absolutePath, "$cat/$name", presets)
                                        }
                                    }
                                }
                            }
                        }

                        if (importedItems.isNotEmpty()) {
                            val updatedSf = (prefsRepo.getSavedSoundFonts() + importedItems).distinctBy { it.path }
                            prefsRepo.saveSavedSoundFonts(updatedSf)
                            if (cacheUpdates.isNotEmpty()) {
                                prefsRepo.savePresetCache(prefsRepo.getPresetCache() + cacheUpdates)
                            }
                        }

                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                this@MainActivity,
                                if (importedItems.isNotEmpty()) "${importedItems.size} arquivo(s) salvo(s) na biblioteca!"
                                else "Nenhum arquivo válido importado.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        lastLoaded ?: LayerSfLoadResult(
                            ok = importedItems.isNotEmpty(),
                            path = importedItems.lastOrNull()?.path.orEmpty(),
                            label = importedItems.lastOrNull()?.let { "${it.category}/${it.name}" }.orEmpty(),
                            presets = emptyList()
                        )
                    }.getOrElse {
                        LayerSfLoadResult(false, "", "Erro ao importar arquivos", emptyList())
                    }
                }
                if (mutex != null) mutex.withLock { block() } else block()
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
                    runCatching { nativeSetSustain(false) }
                    runCatching { nativeAllNotesOff() }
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
            runCatching { nativeSetSustain(false) }
            runCatching { nativeAllNotesOff() }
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
                            runCatching { nativeNoteOff(n) }
                        } else {
                            mainHandler.post { onMidiCode?.invoke("NOTE:$n", v) }
                            runCatching { nativeNoteOn(n, v / 127f) }
                        }
                    }
                    i += 3
                }
                0x80 -> {
                    if (i + 2 < end) {
                        val n = msg[i + 1].toInt() and 0x7F
                        mainHandler.post { onMidiCode?.invoke("NOTE_OFF:$n", 0) }
                        runCatching { nativeNoteOff(n) }
                    }
                    i += 3
                }
                0xB0 -> {
                    if (i + 2 < end) {
                        val cc = msg[i + 1].toInt() and 0x7F
                        val v7 = msg[i + 2].toInt() and 0x7F
                        if (cc == 64) {
                            val down = v7 >= 64
                            runCatching { nativeSetSustain(down) }
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        } else if (cc == 120 || cc == 123) {
                            runCatching { nativeSetSustain(false) }
                            runCatching { nativeAllNotesOff() }
                            mainHandler.post { onMidiCode?.invoke("PANIC", 0) }
                        } else {
                            mainHandler.post { onMidiCode?.invoke("CC:$cc", v7) }
                        }
                    }
                    i += 3
                }
                0xE0 -> {
                    if (i + 2 < end) {
                        runCatching {
                            nativeSetPitchBend(((msg[i + 2].toInt() and 0x7F) shl 7) or (msg[i + 1].toInt() and 0x7F))
                        }
                    }
                    i += 3
                }
                else -> i++
            }
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { infinitePad.stop() }
        runCatching { nativeSetSustain(false) }
        runCatching { nativeAllNotesOff() }
    }

    override fun onDestroy() {
        runCatching { infinitePad.stop() }
        runCatching { wavExporter.stopMicCapture() }
        runCatching { nativeSetSustain(false) }
        runCatching { nativeAllNotesOff() }
        scope.cancel()
        openedMidiDevices.values.forEach { runCatching { it.close() } }
        openedMidiDevices.clear()
        deviceCallback?.let { runCatching { midiManager?.unregisterDeviceCallback(it) } }
        midiIoThread.quitSafely()
        runCatching { nativeStopAudio() }
        super.onDestroy()
    }
}
