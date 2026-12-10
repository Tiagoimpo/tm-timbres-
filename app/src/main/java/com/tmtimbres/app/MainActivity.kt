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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.tmtimbres.app.network.AppUpdateInfo
import com.tmtimbres.app.network.askGemini
import com.tmtimbres.app.network.checkRemoteUpdate
import com.tmtimbres.app.network.currentVersionCode
import com.tmtimbres.app.ui.TmAppDialogs
import com.tmtimbres.app.ui.tabs.ConfigTab
import com.tmtimbres.app.ui.tabs.DawTab
import com.tmtimbres.app.ui.tabs.DrumEffectPadItem
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.PadsTab
import com.tmtimbres.app.ui.tabs.PianoTab
import com.tmtimbres.app.ui.tabs.StudyAiTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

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

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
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
    var effectPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var pendingEffectTarget by remember { mutableStateOf<Triple<String, Boolean, String>?>(null) }
    val customEffectUris = remember { mutableStateMapOf<String, String>() }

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
        runCatching {
            effectPlayer?.stop()
            effectPlayer?.release()
        }
        effectPlayer = null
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

    fun triggerChromaticNotes(notes: List<Int>, label: String, vel: Float) {
        releaseActivePads()
        activePadKey = label
        val effectiveVel = vel.coerceIn(0.15f, 1.0f)
        notes.forEach { n ->
            val clamped = n.coerceIn(0, 127)
            activePadNotes.add(clamped)
            onNoteOn(clamped, effectiveVel)
        }
    }

    fun triggerDrumEffectPad(fx: DrumEffectPadItem, vol: Float) {
        val g = vol.coerceIn(0.05f, 1.0f)
        val uriStr = fx.customAudioUri ?: customEffectUris[fx.id]
        if (!uriStr.isNullOrBlank()) {
            runCatching {
                effectPlayer?.stop()
                effectPlayer?.release()
                effectPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(ctx, Uri.parse(uriStr))
                    setVolume(g, g)
                    prepare()
                    start()
                }
            }
            return
        }
        val midiNote = when (fx.id) {
            "fx_kick" -> 36
            "fx_snare" -> 38
            "fx_hat_c" -> 42
            "fx_hat_o" -> 46
            "fx_clap" -> 39
            "fx_tom" -> 45
            "fx_crash" -> 49
            "fx_impact" -> 57
            else -> 36
        }
        onNoteOn(midiNote, g)
        dawHandler.postDelayed({ onNoteOff(midiNote) }, 220L)
    }

    val effectAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingEffectTarget
        pendingEffectTarget = null
        if (uri != null && target != null) {
            val (effectId, _, _) = target
            customEffectUris[effectId] = uri.toString()
            Toast.makeText(ctx, "Áudio selecionado para o efeito!", Toast.LENGTH_SHORT).show()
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
                effectPlayer?.stop()
                effectPlayer?.release()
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
                    ConfigTab(
                        configSection = configSection,
                        onOpenSection = ::openSettings,
                        activeProf = activeProf,
                        lastMidiSignal = lastMidiSignal,
                        autoMidi = autoMidi,
                        onToggleAutoMidi = { enabled ->
                            autoMidi = enabled
                            onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                        },
                        profileNames = profiles.keys.sorted(),
                        onSwitchProfile = { name ->
                            switchProfile(name, false)
                            saveAll()
                        },
                        newName = newName,
                        onNewNameChange = { newName = it },
                        onCreateProfile = { name ->
                            switchProfile(name, true)
                            newName = ""
                            saveAll()
                        },
                        midiDevices = midiDevices,
                        activeMidiIds = activeMidiIds,
                        onToggleMidiDevice = onToggleMidiDevice,
                        onRefreshMidi = { onRefreshMidi() },
                        onOpenBackup = {
                            backupText = onExportBackupJson(
                                profiles.mapValues { it.value.toMap() },
                                activeProf,
                                scenes.toMap(),
                                activeScene
                            )
                            dialog = "backup"
                        },
                        activeScene = activeScene,
                        orient = orient,
                        onSelectOrientation = { mode ->
                            orient = mode
                            onSelectOrientationMode(mode)
                        },
                        onSaveScene = { name ->
                            scenes[name] = layers.toList()
                            activeScene = name
                            newName = ""
                            saveAll()
                        },
                        sceneNames = scenes.keys.toList().sorted(),
                        onApplySceneAndReturn = { s ->
                            applyScene(s)
                            tab = 0
                        },
                        chords = chords,
                        onChordsChange = { chords = it },
                        onSaveChords = {
                            onSaveChords(chords)
                            Toast.makeText(ctx, "Cifras salvas!", Toast.LENGTH_SHORT).show()
                        },
                        ytQuery = ytQuery,
                        onYtQueryChange = { ytQuery = it },
                        onSearchWeb = { query ->
                            webQuery = query
                            searchUrl = "https://www.google.com/search?q=${Uri.encode(query.ifBlank { "cifra teclado" })}"
                            studyTab = 2
                            tab = 2
                        },
                        onSearchYouTube = { query ->
                            ytUrl = "https://m.youtube.com/results?search_query=${Uri.encode(query.ifBlank { "tutorial teclado" })}"
                            studyTab = 0
                            tab = 2
                        },
                        latencyMs = latencyMs,
                        bufferBursts = bufferBursts,
                        onSelectBufferBursts = { bursts ->
                            bufferBursts = bursts
                            onSelectAudioDevice(audioId, bursts, autoMidi, concurrent)
                            latencyMs = onGetLatencyMs()
                        },
                        masterVol = masterVol,
                        muted = muted,
                        onMasterVolChange = { v ->
                            masterVol = v
                            muted = v <= 0.01f
                            onMasterGain(if (muted) 0f else masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        concurrent = concurrent,
                        onToggleConcurrent = { conc ->
                            concurrent = conc
                            onSelectAudioDevice(audioId, bufferBursts, autoMidi, concurrent)
                        },
                        audioDevices = audioDevices,
                        audioId = audioId,
                        onSelectAudioId = { id ->
                            audioId = id
                            onSelectAudioDevice(id, bufferBursts, autoMidi, concurrent)
                            latencyMs = onGetLatencyMs()
                        },
                        onRefreshAudio = {
                            onRefreshAudioDevices()
                            latencyMs = onGetLatencyMs()
                        },
                        remoteUpdate = remoteUpdate,
                        localVersionCode = localVersionCode,
                        onOpenUpdateUrl = ::openUpdateUrl,
                        modifier = Modifier.weight(1f)
                    )
                }

                3 -> {
                    PianoTab(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        octave = octave,
                        sustain = sustain,
                        rhythm = rhythm,
                        rhythmOn = rhythmOn,
                        bpm = bpm,
                        pressedNotes = pressed,
                        onSelectRhythm = { r ->
                            rhythm = r
                            bpm = r.defaultBpm
                            if (rhythmOn) startRhythm()
                        },
                        onToggleRhythm = { if (rhythmOn) stopRhythm() else startRhythm() },
                        onExecControl = { execControl(it) },
                        onToggleLayerEnabled = { idx ->
                            val next = !layers[idx].enabled
                            layers[idx] = layers[idx].copy(enabled = next).also(onLayerChanged)
                            saveAll()
                            if (!next) onAllNotesOff()
                        },
                        onOpenSfSelector = ::openSfSelectorFor,
                        onPressNote = ::noteDown,
                        onReleaseNote = ::noteUp,
                        modifier = Modifier.weight(1f)
                    )
                }

                6 -> {
                    PadsTab(
                        padLayer = layers[padSlotIndex],
                        padVolume01 = padVolume01,
                        sustain = sustain,
                        activePadKey = activePadKey,
                        onOpenPadSfSelector = { openSfSelectorFor(padSlotIndex) },
                        onToggleHold = { setSust(!sustain) },
                        onStopPads = ::releaseActivePads,
                        onPadVolumeChange = { v ->
                            padVolume01 = v
                            layers[padSlotIndex] = layers[padSlotIndex].copy(volume01 = v, enabled = true).also(onLayerChanged)
                        },
                        onTriggerChromaticNote = { notes, lbl, vel ->
                            triggerChromaticNotes(notes, lbl, vel)
                        },
                        onReleaseChromaticNote = { releaseActivePads() },
                        onTriggerDrumEffect = { fx, vol ->
                            triggerDrumEffectPad(fx, vol)
                        },
                        onRequestPickEffectAudio = { effectId, isNew, suggestedTitle ->
                            pendingEffectTarget = Triple(effectId, isNew, suggestedTitle)
                            effectAudioPicker.launch(arrayOf("audio/*"))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                1 -> {
                    DawTab(
                        tracks = tracks,
                        savedTakes = savedTakes,
                        projectTitle = projectTitle,
                        onProjectTitleChange = { projectTitle = it },
                        recording = recording,
                        playingDaw = playingDaw,
                        onToggleRecord = {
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
                        },
                        onTogglePlay = {
                            if (playingDaw) stopDaw() else {
                                recording = false
                                startDaw()
                            }
                        },
                        onStopAll = {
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
                        },
                        onSaveExportWav = {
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
                        },
                        onToggleTrackSource = { idx ->
                            val tr = tracks[idx]
                            val nextType = if (tr.sourceType == "MIDI / TECLADO") "VOZ / MIC" else "MIDI / TECLADO"
                            tracks[idx] = tr.copy(sourceType = nextType)
                        },
                        onToggleTrackArmed = { idx ->
                            tracks[idx] = tracks[idx].copy(armed = !tracks[idx].armed)
                        },
                        onToggleTrackMuted = { idx ->
                            tracks[idx] = tracks[idx].copy(muted = !tracks[idx].muted)
                        },
                        onPlayTake = { take ->
                            stopDaw()
                            playingDaw = true
                            var maxT = 0L
                            take.events.forEach { ev ->
                                if (ev.timeMs > maxT) maxT = ev.timeMs
                                dawHandler.postDelayed({ if (playingDaw) if (ev.isNoteOn) onNoteOn(ev.key, ev.velocity) else onNoteOff(ev.key) }, ev.timeMs)
                            }
                            dawHandler.postDelayed({ if (playingDaw) stopDaw() }, maxT + 250L)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                2 -> {
                    StudyAiTab(
                        studyTab = studyTab,
                        onSelectStudyTab = { studyTab = it },
                        webZoom = webZoom,
                        onWebZoomChange = { webZoom = it },
                        desktopMode = desktopMode,
                        onToggleDesktopMode = { desktopMode = !desktopMode },
                        ytUrl = ytUrl,
                        webUrl = webUrl,
                        onWebUrlChange = { webUrl = it },
                        searchUrl = searchUrl,
                        apiKey = apiKey,
                        onApiKeyChange = {
                            apiKey = it
                            onSaveGeminiApiKey(it)
                        },
                        onPasteClipboard = onPasteClipboard,
                        aiMsgs = aiMsgs,
                        aiLoading = aiLoading,
                        aiInput = aiInput,
                        onAiInputChange = { aiInput = it },
                        onSendAiMessage = { q ->
                            aiInput = ""
                            aiMsgs.add(AiChatMessage("user", q))
                            aiLoading = true
                            scope.launch {
                                aiMsgs.add(AiChatMessage("assistant", askGemini(apiKey, q, chords)))
                                aiLoading = false
                            }
                        },
                        playingStems = playingStems,
                        onTogglePlayStems = {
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
                        },
                        stems = stems,
                        onPickStemAudio = { idx ->
                            pickStemIdx = idx
                            stemPicker.launch(arrayOf("audio/*"))
                        },
                        onStemVolumeChange = { idx, v ->
                            stems[idx] = stems[idx].copy(volume01 = v)
                            syncStems()
                        },
                        onToggleStemMute = { idx ->
                            stems[idx] = stems[idx].copy(muted = !stems[idx].muted)
                            syncStems()
                        },
                        onToggleStemSolo = { idx ->
                            stems[idx] = stems[idx].copy(solo = !stems[idx].solo)
                            syncStems()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    FadersTab(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        onUpdateVisibleFaders = { visibleFaders = it },
                        sceneNames = scenes.keys.toList(),
                        activeScene = activeScene,
                        onApplyScene = ::applyScene,
                        masterVol = masterVol,
                        muted = muted,
                        onMasterVolChange = { v ->
                            masterVol = v
                            muted = v <= 0.01f
                            onMasterGain(if (muted) 0f else masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        onToggleMute = {
                            muted = !muted
                            onMasterGain(if (muted) 0f else masterVol)
                            if (muted) {
                                stopRhythm()
                                onAllNotesOff()
                            }
                        },
                        midiMap = midiMap,
                        pressedNotes = pressed,
                        onExecControl = { execControl(it) },
                        onOpenSlotConfig = { idx ->
                            slotIdx = idx
                            dialog = "slot_config"
                        },
                        onOpenSfSelector = ::openSfSelectorFor,
                        onStartMidiLearn = { id, lbl ->
                            learnId = id
                            learnLabel = lbl
                            dialog = "midi_learn"
                        },
                        onLayerChanged = onLayerChanged,
                        onSaveAll = ::saveAll,
                        onPressNote = ::noteDown,
                        onReleaseNote = ::noteUp,
                        modifier = Modifier.weight(1f)
                    )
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
                        switchProfile(d.name, false)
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

                TmAppDialogs(
            ctx = ctx,
            dialog = dialog,
            slotIdx = slotIdx,
            layers = layers,
            visibleFaders = visibleFaders,
            onUpdateVisibleFaders = { visibleFaders = it },
            sfItems = sfItems,
            presetsCache = presetsCache,
            previewLayerBackup = previewLayerBackup,
            onClearPreviewBackup = { previewLayerBackup = null },
            selectedSfGroup = selectedSfGroup,
            onSelectSfGroup = { selectedSfGroup = it },
            insideSfPresets = insideSfPresets,
            onSetInsideSfPresets = { insideSfPresets = it },
            onLaunchSfPicker = { sfPicker.launch(arrayOf("*/*")) },
            onLoadLayerSfPath = onLoadLayerSfPath,
            onLayerChanged = onLayerChanged,
            onSaveAll = ::saveAll,
            learnId = learnId,
            learnLabel = learnLabel,
            lastMidiSignal = lastMidiSignal,
            midiMap = midiMap,
            ccInput = ccInput,
            onCcInputChange = { ccInput = it },
            onClearLearn = { learnId = null },
            backupText = backupText,
            onBackupTextChange = { backupText = it },
            onCopyClipboard = onCopyClipboard,
            onPasteClipboard = onPasteClipboard,
            onImportBackupJson = onImportBackupJson,
            onSwitchProfile = { name, copy -> switchProfile(name, copy) },
            onReplaceProfiles = { newProfs ->
                profiles.clear()
                newProfs.forEach { (k, v) -> profiles[k] = v.toMutableMap() }
            },
            onReplaceScenes = { newScenes ->
                scenes.clear()
                scenes.putAll(newScenes)
            },
            onApplyScene = ::applyScene,
            onPickSfForLayer = { target ->
                slotIdx = target
                sfPicker.launch(arrayOf("*/*"))
            },
            onSelectSfItemForLayer = { idx, item ->
                val lbl = "${item.category}/${item.name}"
                onLoadLayerSfPath(idx, item.path, lbl) { r ->
                    if (r.ok) {
                        presetsCache[idx] = r.presets
                        val updated = layers[idx].copy(
                            sfPath = r.path,
                            sfLabel = r.label,
                            presetIndex = 0,
                            presetName = r.presets.firstOrNull() ?: item.name.substringBeforeLast("."),
                            enabled = true
                        )
                        layers[idx] = updated
                        onLayerChanged(updated)
                    }
                }
            },
            onSelectPresetForLayer = { idx, pi, pn ->
                val updated = layers[idx].copy(presetIndex = pi, presetName = pn, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
            },
            onToggleLayer = { idx, enabled ->
                val updated = layers[idx].copy(enabled = enabled)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
                if (!enabled) onAllNotesOff()
            },
            onUpdateLayerRange = { idx, minK, maxK ->
                val updated = layers[idx].copy(minKey = minK, maxKey = maxK, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
            },
            onUpdateLayerOctave = { idx, octOffset ->
                val updated = layers[idx].copy(octaveOffset = octOffset, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
            },
            onChangeLayerVol = { idx, vol ->
                val updated = layers[idx].copy(volume01 = vol, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
            },
            onSaveLayerVol = ::saveAll,
            onCloseDialog = { dialog = null }
        )
            onApplyScene = ::applyScene,
            onPickSfForLayer = { target ->
                slotIdx = target
                sfPicker.launch(arrayOf("*/*"))
            },
            onSelectSfItemForLayer = { idx, item ->
                val lbl = "${item.category}/${item.name}"
                onLoadLayerSfPath(idx, item.path, lbl) { r ->
                    if (r.ok) {
                        presetsCache[idx] = r.presets
                        val updated = layers[idx].copy(
                            sfPath = r.path,
                            sfLabel = r.label,
                            presetIndex = 0,
                            presetName = r.presets.firstOrNull() ?: item.name.substringBeforeLast("."),
                            enabled = true
                        )
                        layers[idx] = updated
                        onLayerChanged(updated)
                    }
                }
            },
            onSelectPresetForLayer = { idx, pi, pn ->
                val updated = layers[idx].copy(presetIndex = pi, presetName = pn, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
            },
            onToggleLayer = { idx, enabled ->
                val updated = layers[idx].copy(enabled = enabled)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
                if (!enabled) onAllNotesOff()
            },
            onUpdateLayerRange = { idx, minK, maxK ->
                val updated = layers[idx].copy(minKey = minK, maxKey = maxK, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
            },
            onUpdateLayerOctave = { idx, octOffset ->
                val updated = layers[idx].copy(octaveOffset = octOffset, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
                saveAll()
            },
            onChangeLayerVol = { idx, vol ->
                val updated = layers[idx].copy(volume01 = vol, enabled = true)
                layers[idx] = updated
                onLayerChanged(updated)
            },
            onSaveLayerVol = ::saveAll,
            onCloseDialog = { dialog = null }
        )
    }
}
