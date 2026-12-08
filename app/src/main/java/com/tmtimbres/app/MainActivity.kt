@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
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
import android.webkit.WebChromeClient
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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

data class MidiDeviceEntry(
    val id: Int,
    val name: String,
    val info: MidiDeviceInfo
)

data class AudioDeviceEntry(
    val id: Int,
    val label: String,
    val typeName: String
)

data class AiChatMessage(
    val role: String,
    val text: String
)

data class StemTrackUi(
    val id: Int,
    val label: String,
    val fileName: String = "",
    val uriString: String = "",
    val volume01: Float = 0.85f,
    val muted: Boolean = false,
    val solo: Boolean = false
)

enum class GospelRhythm(val title: String, val defaultBpm: Int) {
    ADORA_4_4("Adoração 4/4", 72),
    PENTEC_6_8("Pentecostal 6/8", 112),
    MARCHA_FORTE("Marcha / Corinho", 128),
    BALLAD_GOSPEL("Balada Gospel", 80)
}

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
    private val midiIoThread = HandlerThread("TmMidiIoThread").apply { start() }
    private val midiIoHandler = Handler(midiIoThread.looper)
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var midiManager: MidiManager? = null
    private var connectedDeviceCallback: MidiManager.DeviceCallback? = null
    private val availableMidiDevices = mutableStateListOf<MidiDeviceEntry>()
    private val activeMidiDeviceIds = mutableStateListOf<Int>()
    private val openedMidiDevices = mutableMapOf<Int, MidiDevice>()
    private var onIncomingMidiCode: ((code: String, ccValue: Int) -> Unit)? = null
    private var onMidiDeviceDetectedCallback: ((MidiDeviceEntry) -> Unit)? = null
    private var onMidiDeviceDisconnectedCallback: ((String) -> Unit)? = null

    private var audioManager: AudioManager? = null
    private val availableAudioDevices = mutableStateListOf<AudioDeviceEntry>()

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
        private const val KEY_MIDI_PROFILES = "midi_controller_profiles_v1"
        private const val KEY_ACTIVE_MIDI_PROFILE = "active_midi_profile_name_v1"
        private const val KEY_SCENE_PRESETS = "sound_scene_presets_v1"
        private const val KEY_ACTIVE_SCENE = "active_sound_scene_v1"
        private const val KEY_SELECTED_AUDIO_ID = "selected_audio_device_id"
        private const val KEY_CONCURRENT_AUDIO = "concurrent_audio_mode"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key_v1"
        private const val KEY_ORIENTATION_MODE = "screen_orientation_mode"
        private val SF_CATEGORIES = listOf("pianos", "strings", "pad", "outros")
    }

    private fun readOptionalBuildConfigGeminiKey(): String {
        return try {
            val clazz = Class.forName("$packageName.BuildConfig")
            val field = clazz.getField("GEMINI_API_KEY")
            (field.get(null) as? String)?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun readClipboardText(): String {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        if (!clipboard.hasPrimaryClip()) return ""
        val desc = clipboard.primaryClipDescription
        if (desc != null && !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) &&
            !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        ) {
            return ""
        }
        val item = clipboard.primaryClip?.getItemAt(0) ?: return ""
        return item.coerceToText(this)?.toString()?.trim().orEmpty()
    }

    private fun writeClipboardText(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun hideSystemBarsImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun applyScreenOrientation(mode: String) {
        requestedOrientation = when (mode) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBarsImmersive()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hideSystemBarsImmersive()

        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedOrientation = prefs.getString(KEY_ORIENTATION_MODE, "auto") ?: "auto"
        applyScreenOrientation(savedOrientation)

        val concurrentMode = prefs.getBoolean(KEY_CONCURRENT_AUDIO, true)
        requestSharedAudioFocus(concurrentMode)

        nativeStartAudio()
        setupMidiListener()
        refreshAudioDevices()
        ensureSfFoldersExist()

        val savedChords = prefs.getString(KEY_CHORDS_TEXT, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: ""
        val savedMasterVol = prefs.getFloat(KEY_MASTER_VOL, 0.85f).coerceIn(0f, 1f)
        val savedOctave = prefs.getInt(KEY_BASE_OCTAVE, 3).coerceIn(1, 6)
        val savedAudioId = prefs.getInt(KEY_SELECTED_AUDIO_ID, -1)
        val buildConfigApiKey = readOptionalBuildConfigGeminiKey()
        val savedApiKey = prefs.getString(KEY_GEMINI_API_KEY, null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: buildConfigApiKey
        val savedLayers = loadLayersFromPrefs(prefs)
        val legacyMidiMap = loadMidiMapFromPrefs(prefs)
        val savedProfiles = loadMidiProfilesFromPrefs(prefs, legacyMidiMap)
        val savedActiveProfile = prefs.getString(KEY_ACTIVE_MIDI_PROFILE, null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: savedProfiles.keys.firstOrNull()
            ?: "Controlador Padrão"

        val savedScenes = loadScenesFromPrefs(prefs)
        val savedActiveScene = prefs.getString(KEY_ACTIVE_SCENE, "Cena Padrão") ?: "Cena Padrão"
        val activeProfileMap = savedProfiles[savedActiveProfile] ?: legacyMidiMap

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
                initialMidiMap = activeProfileMap,
                initialMidiProfiles = savedProfiles,
                initialActiveProfileName = savedActiveProfile,
                initialScenes = savedScenes,
                initialActiveSceneName = savedActiveScene,
                initialSelectedAudioId = savedAudioId,
                initialConcurrentAudio = concurrentMode,
                initialGeminiApiKey = savedApiKey,
                initialOrientationMode = savedOrientation,
                onPasteClipboard = { readClipboardText() },
                onCopyClipboard = { label, text -> writeClipboardText(label, text) },
                onSelectOrientationMode = { mode ->
                    prefs.edit().putString(KEY_ORIENTATION_MODE, mode).apply()
                    applyScreenOrientation(mode)
                },
                onSaveGeminiApiKey = { key ->
                    prefs.edit().putString(KEY_GEMINI_API_KEY, key.trim()).apply()
                },
                midiDevices = availableMidiDevices,
                activeMidiIds = activeMidiDeviceIds,
                audioDevices = availableAudioDevices,
                onToggleMidiDevice = { entry, enable ->
                    setMidiDeviceEnabled(entry, enable)
                },
                onRegisterMidiDetected = { cb -> onMidiDeviceDetectedCallback = cb },
                onRegisterMidiDisconnected = { cb -> onMidiDeviceDisconnectedCallback = cb },
                onRefreshAudioDevices = { refreshAudioDevices() },
                onSelectAudioDevice = { devId, concurrent ->
                    prefs.edit()
                        .putInt(KEY_SELECTED_AUDIO_ID, devId)
                        .putBoolean(KEY_CONCURRENT_AUDIO, concurrent)
                        .apply()
                    applyAudioRouting(devId, concurrent)
                },
                onListSavedSoundFonts = { listSavedSoundFonts() },
                onLoadLayerSfPath = { layerIdx, path, label, onResult ->
                    loadSoundFontForLayer(layerIdx, path, label, onResult)
                },
                onRegisterMidiHandler = { handler -> onIncomingMidiCode = handler },
                onRefreshMidi = { refreshConnectedMidiDevices(notifyNew = false) },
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
                onApplyFullLayers = { newLayers ->
                    newLayers.forEach { layer ->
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
                },
                onSaveAllConfig = { layersList, masterVol, octave, midiMap, profiles, activeProfile, scenesMap, activeScene ->
                    saveLayersToPrefs(prefs, layersList)
                    saveMidiMapToPrefs(prefs, midiMap)
                    saveMidiProfilesToPrefs(prefs, profiles, activeProfile)
                    saveScenesToPrefs(prefs, scenesMap, activeScene)
                    prefs.edit()
                        .putFloat(KEY_MASTER_VOL, masterVol)
                        .putInt(KEY_BASE_OCTAVE, octave)
                        .apply()
                },
                onExportBackupJson = { profiles, activeProfile, scenesMap, activeScene ->
                    buildBackupJson(profiles, activeProfile, scenesMap, activeScene)
                },
                onImportBackupJson = { jsonStr ->
                    parseBackupJson(jsonStr)
                },
                onNoteOn = { key, vel -> nativeNoteOn(key, vel) },
                onNoteOff = { key -> nativeNoteOff(key) },
                onPitchBend = { bend -> nativeSetPitchBend(bend) },
                onSustain = { down -> nativeSetSustain(down) },
                onMasterGain = { gain ->
                    nativeSetMasterGain(gain)
                    prefs.edit().putFloat(KEY_MASTER_VOL, gain.coerceIn(0f, 1f)).apply()
                },
                onAllNotesOff = {
                    nativeSetSustain(false)
                    nativeAllNotesOff()
                },
                onSaveChords = { text ->
                    prefs.edit().putString(KEY_CHORDS_TEXT, text).apply()
                }
            )
        }
    }

    private fun parseMapString(raw: String?): MutableMap<String, String> {
        val map = mutableMapOf<String, String>()
        if (raw.isNullOrBlank()) return map
        raw.split(";").forEach { item ->
            val idx = item.indexOf("=")
            if (idx > 0) {
                val controlId = item.substring(0, idx).trim()
                val midiCode = item.substring(idx + 1).trim()
                if (controlId.isNotBlank() && midiCode.isNotBlank()) {
                    map[controlId] = midiCode
                }
            }
        }
        return map
    }

    private fun serializeMap(map: Map<String, String>): String {
        return map.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    private fun loadMidiProfilesFromPrefs(
        prefs: android.content.SharedPreferences,
        fallbackMap: Map<String, String>
    ): MutableMap<String, MutableMap<String, String>> {
        val profiles = mutableMapOf<String, MutableMap<String, String>>()
        val raw = prefs.getString(KEY_MIDI_PROFILES, null)
        if (!raw.isNullOrBlank()) {
            try {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val profileName = keys.next().trim()
                    if (profileName.isNotBlank()) {
                        profiles[profileName] = parseMapString(obj.optString(profileName, ""))
                    }
                }
            } catch (_: Exception) {
            }
        }
        if (profiles.isEmpty()) {
            profiles["Controlador Padrão"] = fallbackMap.toMutableMap()
        }
        return profiles
    }

    private fun saveMidiProfilesToPrefs(
        prefs: android.content.SharedPreferences,
        profiles: Map<String, Map<String, String>>,
        activeProfileName: String
    ) {
        val obj = JSONObject()
        profiles.forEach { (profileName, map) ->
            obj.put(profileName, serializeMap(map))
        }
        prefs.edit()
            .putString(KEY_MIDI_PROFILES, obj.toString())
            .putString(KEY_ACTIVE_MIDI_PROFILE, activeProfileName)
            .apply()
    }

    private fun serializeLayersList(layersList: List<LayerUiState>): String {
        return layersList.joinToString("|") { l ->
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
    }

    private fun deserializeLayersList(raw: String?): List<LayerUiState> {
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

    private fun loadScenesFromPrefs(prefs: android.content.SharedPreferences): MutableMap<String, List<LayerUiState>> {
        val scenes = mutableMapOf<String, List<LayerUiState>>()
        val raw = prefs.getString(KEY_SCENE_PRESETS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val sceneName = keys.next().trim()
                    if (sceneName.isNotBlank()) {
                        scenes[sceneName] = deserializeLayersList(obj.optString(sceneName, ""))
                    }
                }
            } catch (_: Exception) {
            }
        }
        return scenes
    }

    private fun saveScenesToPrefs(
        prefs: android.content.SharedPreferences,
        scenes: Map<String, List<LayerUiState>>,
        activeSceneName: String
    ) {
        val obj = JSONObject()
        scenes.forEach { (name, list) ->
            obj.put(name, serializeLayersList(list))
        }
        prefs.edit()
            .putString(KEY_SCENE_PRESETS, obj.toString())
            .putString(KEY_ACTIVE_SCENE, activeSceneName)
            .apply()
    }

    private fun buildBackupJson(
        profiles: Map<String, Map<String, String>>,
        activeProfile: String,
        scenes: Map<String, List<LayerUiState>>,
        activeScene: String
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("activeProfile", activeProfile)
        root.put("activeScene", activeScene)

        val profilesObj = JSONObject()
        profiles.forEach { (k, v) -> profilesObj.put(k, serializeMap(v)) }
        root.put("midiProfiles", profilesObj)

        val scenesObj = JSONObject()
        scenes.forEach { (k, v) -> scenesObj.put(k, serializeLayersList(v)) }
        root.put("scenes", scenesObj)
        return root.toString()
    }

    private fun parseBackupJson(
        rawJson: String
    ): Triple>, Map<String, List<LayerUiState>>, Pair<String, String>>? {
        return try {
            val root = JSONObject(rawJson.trim())
            val profiles = mutableMapOf<String, MutableMap<String, String>>()
            val profilesObj = root.optJSONObject("midiProfiles")
            if (profilesObj != null) {
                val keys = profilesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    if (k.isNotBlank()) {
                        profiles[k] = parseMapString(profilesObj.optString(k, ""))
                    }
                }
            }
            val scenes = mutableMapOf<String, List<LayerUiState>>()
            val scenesObj = root.optJSONObject("scenes")
            if (scenesObj != null) {
                val keys = scenesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    if (k.isNotBlank()) {
                        scenes[k] = deserializeLayersList(scenesObj.optString(k, ""))
                    }
                }
            }
            val activeProf = root.optString("activeProfile", "")
            val activeScn = root.optString("activeScene", "")
            Triple(profiles, scenes, activeProf to activeScn)
        } catch (_: Exception) {
            null
        }
    }

    private fun requestSharedAudioFocus(concurrent: Boolean) {
        val am = audioManager ?: return
        am.mode = AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
            null,
            AudioManager.STREAM_MUSIC,
            if (concurrent) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK else AudioManager.AUDIOFOCUS_GAIN
        )
    }

    private fun refreshAudioDevices() {
        val am = audioManager ?: return
        activityScope.launch {
            val found = mutableListOf<AudioDeviceEntry>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                outputs.forEach { dev ->
                    val typeLabel = when (dev.type) {
                        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Placa / Áudio USB"
                        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset / DAC"
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Áudio"
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Fone com Fio"
                        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset com Fio"
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Alto-falante do Celular"
                        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Cápsula do Celular"
                        else -> "Saída de Áudio (${dev.type})"
                    }
                    val prodName = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
                    found.add(
                        AudioDeviceEntry(
                            id = dev.id,
                            label = if (prodName == typeLabel) typeLabel else "$prodName ($typeLabel)",
                            typeName = typeLabel
                        )
                    )
                }
            }
            availableAudioDevices.clear()
            availableAudioDevices.addAll(found)
        }
    }

    private fun applyAudioRouting(selectedDeviceId: Int, concurrent: Boolean) {
        requestSharedAudioFocus(concurrent)
        val am = audioManager ?: return
        am.mode = AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        am.isSpeakerphoneOn = (selectedDeviceId <= 0)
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
        activityScope.launch {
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
        activityScope.launch {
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
        return parseMapString(prefs.getString(KEY_MIDI_MAP, null))
    }

    private fun saveMidiMapToPrefs(prefs: android.content.SharedPreferences, map: Map<String, String>) {
        prefs.edit().putString(KEY_MIDI_MAP, serializeMap(map)).apply()
    }

    private fun loadLayersFromPrefs(prefs: android.content.SharedPreferences): List<LayerUiState> {
        return deserializeLayersList(prefs.getString(KEY_LAYERS_STATE, null))
    }

    private fun saveLayersToPrefs(
        prefs: android.content.SharedPreferences,
        layersList: List<LayerUiState>
    ) {
        prefs.edit().putString(KEY_LAYERS_STATE, serializeLayersList(layersList)).apply()
    }

    private fun makeMidiEntry(info: MidiDeviceInfo): MidiDeviceEntry {
        val label = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: "Teclado MIDI #${info.id}"
        return MidiDeviceEntry(id = info.id, name = label, info = info)
    }

    private fun setupMidiListener() {
        val manager = getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
        midiManager = manager

        val callback = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) {
                val entry = makeMidiEntry(device)
                mainHandler.post {
                    if (availableMidiDevices.none { it.id == entry.id }) {
                        availableMidiDevices.add(entry)
                    }
                    onMidiDeviceDetectedCallback?.invoke(entry)
                }
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                val removedName = device.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
                    ?: "Dispositivo MIDI #${device.id}"
                mainHandler.post {
                    val wasActive = activeMidiDeviceIds.contains(device.id)
                    activeMidiDeviceIds.remove(device.id)
                    openedMidiDevices.remove(device.id)?.close()
                    availableMidiDevices.removeAll { it.id == device.id }
                    nativeSetSustain(false)
                    nativeAllNotesOff()
                    if (wasActive) {
                        onMidiDeviceDisconnectedCallback?.invoke(removedName)
                    }
                }
            }
        }
        connectedDeviceCallback = callback

        @Suppress("DEPRECATION")
        manager.registerDeviceCallback(callback, midiIoHandler)
        refreshConnectedMidiDevices(notifyNew = false)
    }

    private fun refreshConnectedMidiDevices(notifyNew: Boolean) {
        val manager = midiManager ?: return
        midiIoHandler.post {
            @Suppress("DEPRECATION")
            val infos = manager.devices.toList()
            val entries = infos.map { makeMidiEntry(it) }
            val currentIds = entries.map { it.id }.toSet()

            mainHandler.post {
                availableMidiDevices.removeAll { it.id !in currentIds }
                activeMidiDeviceIds.removeAll { it.id !in currentIds }

                entries.forEach { entry ->
                    val isNew = availableMidiDevices.none { it.id == entry.id }
                    if (isNew) {
                        availableMidiDevices.add(entry)
                        if (notifyNew) {
                            onMidiDeviceDetectedCallback?.invoke(entry)
                        }
                    }
                }
            }
        }
    }

    private fun setMidiDeviceEnabled(entry: MidiDeviceEntry, enable: Boolean) {
        val manager = midiManager ?: return
        if (enable) {
            if (!activeMidiDeviceIds.contains(entry.id)) {
                activeMidiDeviceIds.add(entry.id)
            }
            if (!openedMidiDevices.containsKey(entry.id)) {
                manager.openDevice(entry.info, { device ->
                    if (device == null) return@openDevice
                    openedMidiDevices[entry.id] = device
                    val portCount = entry.info.outputPortCount
                    for (portIndex in 0 until portCount) {
                        val outPort = device.openOutputPort(portIndex) ?: continue
                        outPort.connect(object : MidiReceiver() {
                            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                                if (activeMidiDeviceIds.contains(entry.id)) {
                                    parseMidiBytes(msg, offset, count)
                                }
                            }
                        })
                    }
                }, midiIoHandler)
            }
        } else {
            activeMidiDeviceIds.remove(entry.id)
            midiIoHandler.post {
                openedMidiDevices.remove(entry.id)?.close()
            }
            nativeSetSustain(false)
            nativeAllNotesOff()
        }
    }

    private fun dispatchMidiCode(code: String, ccValue: Int = 127) {
        mainHandler.post {
            onIncomingMidiCode?.invoke(code, ccValue)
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
                            dispatchMidiCode("NOTE:$note", vel)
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
                            val down = val7 >= 64
                            nativeSetSustain(down)
                            dispatchMidiCode("CC:$cc", val7)
                        } else if (cc == 120 || cc == 123) {
                            nativeSetSustain(false)
                            nativeAllNotesOff()
                        } else {
                            dispatchMidiCode("CC:$cc", val7)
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
        nativeSetSustain(false)
        nativeAllNotesOff()
    }

    override fun onDestroy() {
        nativeSetSustain(false)
        nativeAllNotesOff()
        activityScope.cancel()
        openedMidiDevices.values.forEach {
            try {
                it.close()
            } catch (_: Exception) {
            }
        }
        openedMidiDevices.clear()
        connectedDeviceCallback?.let { cb ->
            midiManager?.unregisterDeviceCallback(cb)
        }
        midiIoThread.quitSafely()
        nativeStopAudio()
        super.onDestroy()
    }
}

private suspend fun askGeminiMusicAssistant(
    apiKey: String,
    prompt: String,
    chordsContext: String
): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
        return@withContext "Cole a sua chave da API Gemini no campo acima (ou toque em Colar) para usar o assistente musical."
    }
    try {
        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${Uri.encode(apiKey.trim())}")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }

        val fullPrompt = buildString {
            append("É um assistente de teclado, harmonia, cifras e treino musical. Responda de forma clara e prática em português.\n")
            if (chordsContext.isNotBlank()) {
                append("Cifras atuais do utilizador:\n$chordsContext\n\n")
            }
            append("Pedido: $prompt")
        }

        val bodyJson = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", fullPrompt))
                    })
                })
            })
        }

        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(bodyJson.toString())
            writer.flush()
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val responseText = stream?.use { s ->
            BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
        } ?: ""
        conn.disconnect()

        if (code !in 200..299) {
            return@withContext "Erro da API ($code): verifique a chave ou a ligação à internet."
        }

        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates")
        val firstPart = candidates
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")

        firstPart?.trim().takeIf { !it.isNullOrBlank() } ?: "Sem resposta de texto no momento."
    } catch (e: Exception) {
        "Falha ao consultar IA: ${e.message ?: "erro de rede"}"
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
    onLongPressFader: () -> Unit,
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
            .combinedClickable(
                onClick = {
                    onValueChange(if (value > 0.05f) 0f else 1f)
                    onDragFinished()
                },
                onLongClick = { onLongPressFader() }
            ),
        contentAlignment = Alignment.Center
    ) {
        val trackHeight = maxHeight
        val thumbHeight = 18.dp
        val usableTravel = (trackHeight - thumbHeight).coerceAtLeast(1.dp)
        val thumbTop = usableTravel * (1f - value.coerceIn(0f, 1f))

        Box(
            modifier = Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(Color(0xFF0C1017), RoundedCornerShape(3.dp))
                .border(0.5.dp, Color(0xFF283447), RoundedCornerShape(3.dp))
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(6.dp)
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
                .width(34.dp)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbeddedWebPanel(
    webView: WebView,
    url: String,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(url) {
        if (url.isNotBlank() && webView.url != url) {
            webView.loadUrl(url)
        }
    }
    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}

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
    onRefreshAudioDevices: () -> Unit,
    onSelectAudioDevice: (Int, Boolean) -> Unit,
    onListSavedSoundFonts: () -> List<SavedSfItem>,
    onLoadLayerSfPath: (Int, String, String, (LayerSfLoadResult) -> Unit) -> Unit,
    onRegisterMidiHandler: (((code: String, ccValue: Int) -> Unit)?) -> Unit,
    onRefreshMidi: () -> Unit,
    onPickSoundFontForLayer: (Int, Uri, (LayerSfLoadResult) -> Unit) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onApplyFullLayers: (List<LayerUiState>) -> Unit,
    onSaveAllConfig: (List<LayerUiState>, Float, Int, Map<String, String>, Map<String, Map<String, String>>, String, Map<String, List<LayerUiState>>, String) -> Unit,
    onExportBackupJson: (Map<String, Map<String, String>>, String, Map<String, List<LayerUiState>>, String) -> String,
    onImportBackupJson: (String) -> Triple>, Map<String, List<LayerUiState>>, Pair<String, String>>?,
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
    onPitchBend: (Int) -> Unit,
    onSustain: (Boolean) -> Unit,
    onMasterGain: (Float) -> Unit,
    onAllNotesOff: () -> Unit,
    onSaveChords: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var studySubMode by rememberSaveable { mutableIntStateOf(0) }
    var orientationMode by rememberSaveable { mutableStateOf(initialOrientationMode) }

    var isLoadingSf by remember { mutableStateOf(false) }
    var savedSfItems by remember { mutableStateOf(onListSavedSoundFonts()) }

    var baseOctave by remember { mutableIntStateOf(initialOctave) }
    var sustainActive by remember { mutableStateOf(false) }
    var reverbAmount by remember { mutableFloatStateOf(0.32f) }
    var chorusAmount by remember { mutableFloatStateOf(0.18f) }
    var delayAmount by remember { mutableFloatStateOf(0.15f) }
    var brightnessAmount by remember { mutableFloatStateOf(0.65f) }
    var showEffectsBar by remember { mutableStateOf(true) }
    var masterVolume by remember { mutableFloatStateOf(initialMasterVolume) }
    var muted by remember { mutableStateOf(false) }
    var selectedAudioId by remember { mutableIntStateOf(initialSelectedAudioId) }
    var concurrentAudio by remember { mutableStateOf(initialConcurrentAudio) }
    var pendingConfirmMidi by remember { mutableStateOf<MidiDeviceEntry?>(null) }
    var midiDisconnectBanner by remember { mutableStateOf<String?>(null) }

    var gospelRhythm by rememberSaveable { mutableStateOf(GospelRhythm.ADORA_4_4) }
    var gospelPlaying by remember { mutableStateOf(false) }
    var gospelBpm by remember { mutableIntStateOf(GospelRhythm.ADORA_4_4.defaultBpm) }
    var gospelVolume by remember { mutableFloatStateOf(0.55f) }
    var gospelStep by remember { mutableIntStateOf(0) }
    val rhythmHandler = remember { Handler(Looper.getMainLooper()) }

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

    var activeMidiProfile by remember { mutableStateOf(initialActiveProfileName) }
    val midiProfiles = remember {
        mutableStateMapOf<String, MutableMap<String, String>>().apply {
            initialMidiProfiles.forEach { (k, v) -> put(k, v.toMutableMap()) }
            if (isEmpty()) {
                put(initialActiveProfileName, initialMidiMap.toMutableMap())
            }
        }
    }

    val midiMap = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(midiProfiles[initialActiveProfileName] ?: initialMidiMap)
        }
    }

    var activeSceneName by remember { mutableStateOf(initialActiveSceneName) }
    val soundScenes = remember {
        mutableStateMapOf<String, List<LayerUiState>>().apply {
            putAll(initialScenes)
            if (isEmpty()) {
                put("Cena Padrão", initialLayers.take(12))
            }
        }
    }

    var newProfileNameInput by remember { mutableStateOf("") }
    var newSceneNameInput by remember { mutableStateOf("") }
    var backupTextInput by remember { mutableStateOf("") }

    fun syncCurrentMapToProfile(profileName: String = activeMidiProfile) {
        midiProfiles[profileName] = midiMap.toMutableMap()
    }

    fun switchToMidiProfile(profileName: String, copyFromCurrentIfNew: Boolean = false) {
        val cleanName = profileName.trim().ifBlank { "Controlador Padrão" }
        syncCurrentMapToProfile(activeMidiProfile)
        if (!midiProfiles.containsKey(cleanName)) {
            midiProfiles[cleanName] = if (copyFromCurrentIfNew) {
                midiMap.toMutableMap()
            } else {
                mutableMapOf()
            }
        }
        activeMidiProfile = cleanName
        midiMap.clear()
        midiMap.putAll(midiProfiles[cleanName].orEmpty())
    }

    val pressedKeys = remember { mutableStateListOf<Int>() }
    val sustainedPendingReleaseKeys = remember { mutableSetOf<Int>() }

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

    fun setSustainState(down: Boolean) {
        sustainActive = down
        onSustain(down)
        if (!down) {
            val toRelease = sustainedPendingReleaseKeys.filter { !pressedKeys.contains(it) }
            sustainedPendingReleaseKeys.clear()
            toRelease.forEach { k -> onNoteOff(k) }
        }
    }

    fun triggerNoteOn(key: Int, vel: Float) {
        val clampedVel = vel.coerceIn(0.25f, 1.0f)
        sustainedPendingReleaseKeys.remove(key)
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
        if (sustainActive) {
            sustainedPendingReleaseKeys.add(key)
        } else {
            onNoteOff(key)
        }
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

    fun stopGospelRhythm() {
        rhythmHandler.removeCallbacksAndMessages(null)
        gospelPlaying = false
        gospelStep = 0
        onNoteOff(36)
        onNoteOff(42)
    }

    fun startGospelRhythm() {
        stopGospelRhythm()
        if (muted || gospelVolume <= 0.02f) {
            Toast.makeText(context, "Aumente o volume do ritmo ou tire o mudo", Toast.LENGTH_SHORT).show()
            return
        }
        gospelPlaying = true
        val tickRunnable = object : Runnable {
            override fun run() {
                if (!gospelPlaying) return
                val stepsCount = if (gospelRhythm == GospelRhythm.PENTEC_6_8) 6 else 8
                val step = gospelStep % stepsCount
                val vel = (gospelVolume * (if (step % 4 == 0) 0.9f else 0.55f)).coerceIn(0.15f, 1.0f)

                onNoteOff(36)
                onNoteOff(42)

                val hitKick = when (gospelRhythm) {
                    GospelRhythm.ADORA_4_4 -> step == 0 || step == 5
                    GospelRhythm.PENTEC_6_8 -> step == 0 || step == 3
                    GospelRhythm.MARCHA_FORTE -> step % 2 == 0
                    GospelRhythm.BALLAD_GOSPEL -> step == 0 || step == 4 || step == 6
                }
                val hitHat = when (gospelRhythm) {
                    GospelRhythm.PENTEC_6_8 -> true
                    else -> step % 2 == 1 || step == 0
                }

                if (hitKick) onNoteOn(36, vel)
                if (hitHat) onNoteOn(42, (vel * 0.65f).coerceIn(0.12f, 0.85f))

                gospelStep = (step + 1) % stepsCount
                val baseQuarterMs = 60_000L / gospelBpm.coerceIn(50, 190)
                val stepDelayMs = (baseQuarterMs / 2L).coerceAtLeast(90L)
                rhythmHandler.postDelayed(this, stepDelayMs)
            }
        }
        rhythmHandler.post(tickRunnable)
    }

    var chordsText by remember { mutableStateOf(initialChordsText) }
    var webAddressInput by rememberSaveable { mutableStateOf("https://www.cifraclub.com.br/") }
    var activeWebUrl by rememberSaveable { mutableStateOf("https://www.cifraclub.com.br/") }
    var ytSearchInput by rememberSaveable { mutableStateOf("") }
    var activeYtUrl by rememberSaveable { mutableStateOf("https://m.youtube.com/") }

    @SuppressLint("SetJavaScriptEnabled")
    val chordsWebView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    super.onPageFinished(view, loadedUrl)
                    if (!loadedUrl.isNullOrBlank()) {
                        activeWebUrl = loadedUrl
                        webAddressInput = loadedUrl
                    }
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(activeWebUrl)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    val ytWebView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    super.onPageFinished(view, loadedUrl)
                    if (!loadedUrl.isNullOrBlank()) {
                        activeYtUrl = loadedUrl
                    }
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(activeYtUrl)
        }
    }

    var geminiApiKey by remember { mutableStateOf(initialGeminiApiKey) }
    var aiPromptInput by remember { mutableStateOf("") }
    var isAiLoading by remember { mutableStateOf(false) }
    val aiMessages = remember {
        mutableStateListOf(
            AiChatMessage(
                "assistant",
                "Olá! Peça para transpor cifras, sugerir progressões gospel ou tirar dúvidas de harmonia enquanto treina."
            )
        )
    }

    val stemTracks = remember {
        mutableStateListOf(
            StemTrackUi(0, "VOZ"),
            StemTrackUi(1, "BATERIA"),
            StemTrackUi(2, "BAIXO"),
            StemTrackUi(3, "BASE / OUTROS")
        )
    }
    val stemPlayers = remember { mutableMapOf<Int, MediaPlayer>() }
    var isPlayingStems by remember { mutableStateOf(false) }
    var pickingStemIndex by remember { mutableIntStateOf(0) }

    fun syncStemPlayersGain() {
        val hasSolo = stemTracks.any { it.solo && it.uriString.isNotBlank() }
        stemTracks.forEach { st ->
            val mp = stemPlayers[st.id] ?: return@forEach
            val audible = when {
                st.uriString.isBlank() -> false
                st.muted -> false
                hasSolo -> st.solo
                else -> true
            }
            val g = if (audible) st.volume01.coerceIn(0f, 1f) else 0f
            try {
                mp.setVolume(g, g)
            } catch (_: Exception) {
            }
        }
    }

    fun stopAllStems() {
        isPlayingStems = false
        stemPlayers.values.forEach { mp ->
            try {
                if (mp.isPlaying) mp.pause()
                mp.seekTo(0)
            } catch (_: Exception) {
            }
        }
    }

    fun startAllStems() {
        syncStemPlayersGain()
        var startedAny = false
        stemPlayers.values.forEach { mp ->
            try {
                if (!mp.isPlaying) mp.start()
                startedAny = true
            } catch (_: Exception) {
            }
        }
        isPlayingStems = startedAny
        if (!startedAny) {
            Toast.makeText(context, "Importe pelo menos uma faixa de áudio nos Stems", Toast.LENGTH_SHORT).show()
        }
    }

    val stemAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val idx = pickingStemIndex
            val name = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nIdx >= 0 && c.moveToFirst()) c.getString(nIdx) else null
            } ?: "faixa_audio"

            stemPlayers[idx]?.release()
            stemPlayers.remove(idx)

            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                }
                stemPlayers[idx] = mp
                stemTracks[idx] = stemTracks[idx].copy(fileName = name, uriString = uri.toString(), muted = false)
                syncStemPlayersGain()
                Toast.makeText(context, "${stemTracks[idx].label}: $name", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Não foi possível abrir este áudio", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterMidiDetected { detected ->
            midiDisconnectBanner = null
            pendingConfirmMidi = detected
        }
        onRegisterMidiDisconnected { removedName ->
            midiDisconnectBanner = "MIDI desconectado: $removedName — notas e sustain cortados"
        }
        onDispose {
            onRegisterMidiDetected(null)
            onRegisterMidiDisconnected(null)
            dawHandler.removeCallbacksAndMessages(null)
            rhythmHandler.removeCallbacksAndMessages(null)
            stemPlayers.values.forEach {
                try {
                    it.release()
                } catch (_: Exception) {
                }
            }
            stemPlayers.clear()
            try {
                chordsWebView.destroy()
            } catch (_: Exception) {
            }
            try {
                ytWebView.destroy()
            } catch (_: Exception) {
            }
            onAllNotesOff()
        }
    }

    var activeDialog by remember { mutableStateOf<String?>(null) }
    var configLayerIndex by remember { mutableIntStateOf(0) }
    var learningControlId by remember { mutableStateOf<String?>(null) }
    var learningControlLabel by remember { mutableStateOf("") }
    var manualCcInput by remember { mutableStateOf("7") }
    var searchQuery by remember { mutableStateOf("") }

    fun persistNow() {
        syncCurrentMapToProfile(activeMidiProfile)
        onSaveAllConfig(
            layers.toList(),
            masterVolume,
            baseOctave,
            midiMap.toMap(),
            midiProfiles.mapValues { it.value.toMap() },
            activeMidiProfile,
            soundScenes.toMap(),
            activeSceneName
        )
    }

    fun applyScenePreset(sceneName: String) {
        val sceneLayers = soundScenes[sceneName] ?: return
        activeSceneName = sceneName
        layers.clear()
        layers.addAll(sceneLayers.take(12))
        while (layers.size < 12) {
            layers.add(LayerUiState(index = layers.size, enabled = false, presetIndex = -1))
        }
        onAllNotesOff()
        onApplyFullLayers(layers.toList())
        persistNow()
        Toast.makeText(context, "Cena carregada: $sceneName", Toast.LENGTH_SHORT).show()
    }

    fun applyMasterVolume(vol: Float, isMute: Boolean) {
        masterVolume = vol.coerceIn(0f, 1f)
        muted = isMute
        onMasterGain(if (isMute) 0f else masterVolume)
        if (isMute) {
            pressedKeys.clear()
            sustainedPendingReleaseKeys.clear()
            stopGospelRhythm()
            onAllNotesOff()
        }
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

    fun openMidiLearn(controlId: String, label: String, defaultCc: String = "7") {
        learningControlId = controlId
        learningControlLabel = label
        val currentCode = midiMap[controlId]
        manualCcInput = when {
            currentCode != null && currentCode.startsWith("CC:") -> currentCode.removePrefix("CC:")
            controlId == "sustain" -> "64"
            controlId.endsWith("_vol") -> defaultCc
            else -> "74"
        }
        activeDialog = "midi_learn"
    }

    fun executeControlAction(controlId: String, ccValue: Int = 127) {
        if (controlId.startsWith("slot_") && controlId.endsWith("_vol")) {
            val idx = controlId.removePrefix("slot_").removeSuffix("_vol").toIntOrNull()?.minus(1)
            if (idx != null && idx in 0 until 12) {
                val newVol = (ccValue.coerceIn(0, 127) / 127f)
                val updated = layers[idx].copy(
                    volume01 = newVol,
                    enabled = if (newVol > 0.01f) true else layers[idx].enabled
                )
                layers[idx] = updated
                onLayerChanged(updated)
            }
            return
        }

        if (controlId.startsWith("slot_") && controlId.endsWith("_toggle")) {
            val idx = controlId.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (idx != null && idx in 0 until 12 && ccValue >= 64) {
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
                if (ccValue >= 64) {
                    pressedKeys.clear()
                    sustainedPendingReleaseKeys.clear()
                    onAllNotesOff()
                    baseOctave = (baseOctave - 1).coerceIn(1, 6)
                    persistNow()
                }
            }
            "octave_up" -> {
                if (ccValue >= 64) {
                    pressedKeys.clear()
                    sustainedPendingReleaseKeys.clear()
                    onAllNotesOff()
                    baseOctave = (baseOctave + 1).coerceIn(1, 6)
                    persistNow()
                }
            }
            "sustain" -> {
                setSustainState(ccValue >= 64)
            }
            "sustain_toggle" -> {
                if (ccValue >= 64) setSustainState(!sustainActive)
            }
            "gospel_toggle" -> {
                if (ccValue >= 64) {
                    if (gospelPlaying) stopGospelRhythm() else startGospelRhythm()
                }
            }
            "mute" -> {
                if (ccValue >= 64) {
                    applyMasterVolume(masterVolume, !muted)
                }
            }
            "panic" -> {
                if (ccValue >= 64) {
                    pressedKeys.clear()
                    sustainedPendingReleaseKeys.clear()
                    stopDawPlayback()
                    stopGospelRhythm()
                    setSustainState(false)
                    onAllNotesOff()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterMidiHandler { code, ccValue ->
            if (activeDialog == "midi_learn" && learningControlId != null) {
                val targetId = learningControlId!!
                midiMap[targetId] = code
                persistNow()
                Toast.makeText(
                    context,
                    "[$activeMidiProfile] $learningControlLabel -> $code",
                    Toast.LENGTH_SHORT
                ).show()
                activeDialog = null
                learningControlId = null
                return@onRegisterMidiHandler
            }
            if (code == "CC:64" && midiMap["sustain"] == null) {
                setSustainState(ccValue >= 64)
                return@onRegisterMidiHandler
            }
            val matchedControl = midiMap.entries.firstOrNull { it.value == code }?.key
            if (matchedControl != null) {
                executeControlAction(matchedControl, ccValue)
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
                    .horizontalScroll(rememberScrollState())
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
                    label = { Text("Faders", fontSize = 11.sp) }
                )

                FilterChip(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    label = { Text("Piano", fontSize = 11.sp) }
                )

                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("DAW", fontSize = 11.sp) }
                )

                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("Estudo / IA", fontSize = 11.sp) }
                )

                val nextOrientationLabel = when (orientationMode) {
                    "landscape" -> "Horiz."
                    "portrait" -> "Vert."
                    else -> "Auto"
                }
                OutlinedButton(
                    onClick = {
                        val nextMode = when (orientationMode) {
                            "auto" -> "landscape"
                            "landscape" -> "portrait"
                            else -> "auto"
                        }
                        orientationMode = nextMode
                        onSelectOrientationMode(nextMode)
                        val msg = when (nextMode) {
                            "landscape" -> "Orientação: Horizontal"
                            "portrait" -> "Orientação: Vertical"
                            else -> "Orientação: Automática"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(nextOrientationLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                FilledTonalButton(
                    onClick = {
                        onRefreshMidi()
                        activeDialog = "midi_config"
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Perfil: $activeMidiProfile (${activeMidiIds.size}/${midiDevices.size})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalButton(
                    onClick = { activeDialog = "scenes_dialog" },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Cena: $activeSceneName",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalButton(
                    onClick = {
                        persistNow()
                        Toast.makeText(context, "Perfil \"$activeMidiProfile\" e cena \"$activeSceneName\" guardados!", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Guardar", fontSize = 11.sp)
                }

                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .background(
                            if (muted) Color(0xFFB71C1C) else Color(0xFF222E42),
                            RoundedCornerShape(8.dp)
                        )
                        .combinedClickable(
                            onClick = {
                                onRefreshAudioDevices()
                                activeDialog = "audio_config"
                            },
                            onLongClick = { openMidiLearn("mute", "Áudio / Silenciar", "7") }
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

            if (midiDisconnectBanner != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF3B1518), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFEF5350), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = midiDisconnectBanner!!,
                        color = Color(0xFFFFCDD2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { midiDisconnectBanner = null },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("OK", fontSize = 10.sp, color = Color.White)
                    }
                }
            }

            when (selectedTab) {
                3 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFF151D2B), Color(0xFF0A0E15))),
                                RoundedCornerShape(14.dp)
                            )
                            .border(1.dp, Color(0xFF2D3B52), RoundedCornerShape(14.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(listOf(Color(0xFFFFC107), Color(0xFFFF8F00))),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "PIANO & FX",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                            }

                            FilterChip(
                                selected = showEffectsBar,
                                onClick = { showEffectsBar = !showEffectsBar },
                                label = { Text(if (showEffectsBar) "Ocultar FX" else "Efeitos FX", fontSize = 10.sp) }
                            )

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF1E293B), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_down") },
                                        onLongClick = { openMidiLearn("octave_down", "Oitava -", "74") }
                                    )
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("OCT -", fontSize = 10.sp, fontWeight = FontWeight.Bold) }

                            Text(
                                text = "Oitava $baseOctave",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFCA28)
                            )

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF1E293B), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_up") },
                                        onLongClick = { openMidiLearn("octave_up", "Oitava +", "75") }
                                    )
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("OCT +", fontSize = 10.sp, fontWeight = FontWeight.Bold) }

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(
                                        if (sustainActive) Color(0xFF22C55E) else Color(0xFF1E293B),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (sustainActive) Color(0xFF86EFAC) else Color(0xFF334155),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .combinedClickable(
                                        onClick = { executeControlAction("sustain_toggle") },
                                        onLongClick = { openMidiLearn("sustain", "Sustain CC", "64") }
                                    )
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val sustCc = midiMap["sustain"] ?: "CC:64"
                                Text(
                                    text = if (sustainActive) "SUSTAIN ON ($sustCc)" else "SUSTAIN ($sustCc)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (sustainActive) Color.Black else Color.White
                                )
                            }

                            OutlinedButton(
                                onClick = { onPitchBend(4096) },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) { Text("PB-", fontSize = 10.sp) }

                            OutlinedButton(
                                onClick = { onPitchBend(8192) },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) { Text("PB 0", fontSize = 10.sp) }

                            OutlinedButton(
                                onClick = { onPitchBend(12288) },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) { Text("PB+", fontSize = 10.sp) }

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF2B181B), RoundedCornerShape(7.dp))
                                    .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("panic") },
                                        onLongClick = { openMidiLearn("panic", "Panic / Parar Notas", "123") }
                                    )
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("PANIC", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171)) }
                        }

                        if (showEffectsBar) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .background(Color(0xFF0E141F), RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFF253247), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("REVERB ${(reverbAmount * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                Slider(
                                    value = reverbAmount,
                                    onValueChange = { reverbAmount = it.coerceIn(0f, 1f) },
                                    modifier = Modifier.width(86.dp)
                                )

                                Text("CHORUS ${(chorusAmount * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA78BFA))
                                Slider(
                                    value = chorusAmount,
                                    onValueChange = { chorusAmount = it.coerceIn(0f, 1f) },
                                    modifier = Modifier.width(86.dp)
                                )

                                Text("DELAY ${(delayAmount * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                                Slider(
                                    value = delayAmount,
                                    onValueChange = { delayAmount = it.coerceIn(0f, 1f) },
                                    modifier = Modifier.width(86.dp)
                                )

                                Text("BRILHO ${(brightnessAmount * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))
                                Slider(
                                    value = brightnessAmount,
                                    onValueChange = { brightnessAmount = it.coerceIn(0f, 1f) },
                                    modifier = Modifier.width(86.dp)
                                )

                                FilledTonalButton(
                                    onClick = {
                                        reverbAmount = 0.45f
                                        chorusAmount = 0.25f
                                        delayAmount = 0.20f
                                        brightnessAmount = 0.72f
                                        Toast.makeText(context, "Preset de efeitos Worship aplicado", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) { Text("Worship FX", fontSize = 10.sp) }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .background(Color(0xFF0A0E15), RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF222C3E), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "VOL: ${if (muted) "0%" else "${(masterVolume * 100).toInt()}%"}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )

                            Slider(
                                value = if (muted) 0f else masterVolume,
                                onValueChange = { v -> applyMasterVolume(v, v <= 0.01f) },
                                onValueChangeFinished = { persistNow() },
                                modifier = Modifier.width(105.dp)
                            )

                            Button(
                                onClick = {
                                    if (gospelPlaying) stopGospelRhythm() else startGospelRhythm()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (gospelPlaying) Color(0xFFDC2626) else Color(0xFF16A34A),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = if (gospelPlaying) "PARAR RITMO" else "RITMO GOSPEL",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            GospelRhythm.entries.forEach { r ->
                                FilterChip(
                                    selected = gospelRhythm == r,
                                    onClick = {
                                        gospelRhythm = r
                                        gospelBpm = r.defaultBpm
                                        if (gospelPlaying) startGospelRhythm()
                                    },
                                    label = { Text(r.title, fontSize = 10.sp) }
                                )
                            }

                            Text("BPM: $gospelBpm", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))

                            OutlinedButton(
                                onClick = { gospelBpm = (gospelBpm - 4).coerceIn(50, 190) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) { Text("-4", fontSize = 10.sp) }

                            OutlinedButton(
                                onClick = { gospelBpm = (gospelBpm + 4).coerceIn(50, 190) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) { Text("+4", fontSize = 10.sp) }

                            Text("RITMO: ${(gospelVolume * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFFCBD5E1))
                            Slider(
                                value = gospelVolume,
                                onValueChange = { gospelVolume = it.coerceIn(0f, 1f) },
                                modifier = Modifier.width(86.dp)
                            )
                        }

                        val pianoStartMidi = (baseOctave * 12).coerceIn(12, 96)
                        val octavesCount = 2
                        val whitePattern = listOf(0, 2, 4, 5, 7, 9, 11)
                        val blackPattern = listOf(
                            0 to 1,
                            1 to 3,
                            3 to 6,
                            4 to 8,
                            5 to 10
                        )

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .background(Color(0xFF05070A), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                                .padding(4.dp)
                        ) {
                            val totalWhiteKeys = octavesCount * whitePattern.size
                            val keyWidth = (maxWidth / 9f).coerceAtLeast(48.dp)
                            val blackWidth = keyWidth * 0.62f
                            val blackHeight = maxHeight * 0.58f
                            val stripWidth = keyWidth * totalWhiteKeys

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(stripWidth)
                                        .fillMaxHeight()
                                ) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        for (oct in 0 until octavesCount) {
                                            whitePattern.forEach { offset ->
                                                val midiNote = (pianoStartMidi + (oct * 12) + offset).coerceIn(0, 127)
                                                val isPressed = pressedKeys.contains(midiNote)
                                                val isSustained = sustainedPendingReleaseKeys.contains(midiNote)
                                                Box(
                                                    modifier = Modifier
                                                        .width(keyWidth)
                                                        .fillMaxHeight()
                                                        .padding(horizontal = 0.6.dp)
                                                        .background(
                                                            when {
                                                                isPressed -> Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
                                                                isSustained -> Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFFDE047)))
                                                                else -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0)))
                                                            },
                                                            RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                                                        )
                                                        .border(
                                                            0.7.dp,
                                                            if (isPressed || isSustained) Color(0xFF0284C7) else Color(0xFF94A3B8),
                                                            RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                                                        )
                                                        .pointerInput(midiNote) {
                                                            detectTapGestures(
                                                                onPress = { pressOffset ->
                                                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                                                    val vel = 0.42f + ((pressOffset.y / h).coerceIn(0f, 1f) * 0.58f)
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
                                                        color = if (isPressed) Color.White else Color(0xFF0F172A),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.padding(bottom = 10.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    for (oct in 0 until octavesCount) {
                                        val whiteBaseIndex = oct * whitePattern.size
                                        blackPattern.forEach { (wIdx, bOffset) ->
                                            val midiNote = (pianoStartMidi + (oct * 12) + bOffset).coerceIn(0, 127)
                                            val isPressed = pressedKeys.contains(midiNote)
                                            val isSustained = sustainedPendingReleaseKeys.contains(midiNote)
                                            val leftPos = (keyWidth * (whiteBaseIndex + wIdx + 1)) - (blackWidth / 2f)
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = leftPos, y = 0.dp)
                                                    .width(blackWidth)
                                                    .height(blackHeight)
                                                    .zIndex(3f)
                                                    .background(
                                                        when {
                                                            isPressed -> Brush.verticalGradient(listOf(Color(0xFFFBBF24), Color(0xFFD97706)))
                                                            isSustained -> Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
                                                            else -> Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16)))
                                                        },
                                                        RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)
                                                    )
                                                    .border(
                                                        0.8.dp,
                                                        if (isPressed) Color(0xFFFEF08A) else Color(0xFF475569),
                                                        RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)
                                                    )
                                                    .pointerInput(midiNote) {
                                                        detectTapGestures(
                                                            onPress = { pressOffset ->
                                                                val h = size.height.toFloat().coerceAtLeast(1f)
                                                                val vel = 0.48f + ((pressOffset.y / h).coerceIn(0f, 1f) * 0.52f)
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
                            }
                        }
                    }
                }

                1 -> {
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

                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFF121721), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = studySubMode == 0,
                                onClick = { studySubMode = 0 },
                                label = { Text("Cifras & Web", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = studySubMode == 1,
                                onClick = { studySubMode = 1 },
                                label = { Text("YouTube", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = studySubMode == 2,
                                onClick = { studySubMode = 2 },
                                label = { Text("Assistente IA", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = studySubMode == 3,
                                onClick = { studySubMode = 3 },
                                label = { Text("Stems / Treino", fontSize = 11.sp) }
                            )
                        }

                        when (studySubMode) {
                            0 -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = webAddressInput,
                                        onValueChange = { webAddressInput = it },
                                        singleLine = true,
                                        label = { Text("Site ou cifra") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        val raw = webAddressInput.trim()
                                        val target = when {
                                            raw.isBlank() -> "https://www.cifraclub.com.br/"
                                            raw.startsWith("http://") || raw.startsWith("https://") -> raw
                                            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
                                            else -> "https://www.google.com/search?q=${Uri.encode("$raw cifra acordes")}"
                                        }
                                        activeWebUrl = target
                                        chordsWebView.loadUrl(target)
                                    }) {
                                        Text("Abrir", fontSize = 11.sp)
                                    }
                                    FilledTonalButton(onClick = { activeDialog = "chords" }) {
                                        Text("Bloco Cifras", fontSize = 11.sp)
                                    }
                                }

                                EmbeddedWebPanel(
                                    webView = chordsWebView,
                                    url = activeWebUrl,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .background(Color.White, RoundedCornerShape(8.dp))
                                )
                            }

                            1 -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = ytSearchInput,
                                        onValueChange = { ytSearchInput = it },
                                        singleLine = true,
                                        label = { Text("Pesquisar música ou aula no YouTube") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        val q = ytSearchInput.trim()
                                        val target = if (q.isBlank()) {
                                            "https://m.youtube.com/"
                                        } else {
                                            "https://m.youtube.com/results?search_query=${Uri.encode(q)}"
                                        }
                                        activeYtUrl = target
                                        ytWebView.loadUrl(target)
                                    }) {
                                        Text("Pesquisar YT", fontSize = 11.sp)
                                    }
                                    FilledTonalButton(onClick = { activeDialog = "chords" }) {
                                        Text("Cifras", fontSize = 11.sp)
                                    }
                                }

                                EmbeddedWebPanel(
                                    webView = ytWebView,
                                    url = activeYtUrl,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .background(Color.Black, RoundedCornerShape(8.dp))
                                )
                            }

                            2 -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = geminiApiKey,
                                            onValueChange = {
                                                geminiApiKey = it
                                                onSaveGeminiApiKey(it)
                                            },
                                            singleLine = true,
                                            label = { Text("Chave API Gemini (guardada automaticamente)") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                val pasted = onPasteClipboard()
                                                if (pasted.isNotBlank()) {
                                                    geminiApiKey = pasted
                                                    onSaveGeminiApiKey(pasted)
                                                    Toast.makeText(context, "Chave API colada e guardada!", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "Área de transferência vazia", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Colar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilledTonalButton(onClick = {
                                            aiPromptInput = "Transponha estas cifras um tom acima e mostre os acordes principais."
                                        }) { Text("Transpor +1 Tom", fontSize = 10.sp) }
                                        FilledTonalButton(onClick = {
                                            aiPromptInput = "Sugira uma rearmonização gospel suave para estas cifras."
                                        }) { Text("Rearmonizar Gospel", fontSize = 10.sp) }
                                        FilledTonalButton(onClick = {
                                            aiPromptInput = "Monte um plano de treino de 15 minutos no teclado com estas cifras."
                                        }) { Text("Plano de Treino", fontSize = 10.sp) }
                                    }

                                    LazyColumn(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .background(Color(0xFF0C1018), RoundedCornerShape(8.dp))
                                            .border(1.dp, Color(0xFF222B3A), RoundedCornerShape(8.dp))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(aiMessages) { msg ->
                                            val isUser = msg.role == "user"
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        if (isUser) Color(0xFF1F2B3E) else Color(0xFF161D29),
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = if (isUser) "Você" else "IA Musical",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isUser) Color(0xFF81D4FA) else Color(0xFFFFCA28)
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(text = msg.text, fontSize = 12.sp)
                                            }
                                        }
                                        if (isAiLoading) {
                                            item {
                                                Text("A pensar na harmonia...", fontSize = 11.sp, color = Color(0xFFFFCA28))
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = aiPromptInput,
                                            onValueChange = { aiPromptInput = it },
                                            singleLine = true,
                                            placeholder = { Text("Pergunte sobre cifra, tom ou treino...") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            enabled = !isAiLoading && aiPromptInput.isNotBlank(),
                                            onClick = {
                                                val q = aiPromptInput.trim()
                                                aiPromptInput = ""
                                                aiMessages.add(AiChatMessage("user", q))
                                                isAiLoading = true
                                                coroutineScope.launch {
                                                    val reply = askGeminiMusicAssistant(geminiApiKey, q, chordsText)
                                                    aiMessages.add(AiChatMessage("assistant", reply))
                                                    isAiLoading = false
                                                }
                                            }
                                        ) {
                                            Text("Enviar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            3 -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                if (isPlayingStems) stopAllStems() else startAllStems()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isPlayingStems) Color(0xFFFFB300) else Color(0xFF2E7D32),
                                                contentColor = if (isPlayingStems) Color.Black else Color.White
                                            )
                                        ) {
                                            Text(if (isPlayingStems) "PAUSAR STEMS" else "TOCAR STEMS", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(onClick = { stopAllStems() }) {
                                            Text("PARAR", fontSize = 11.sp)
                                        }
                                        Text(
                                            text = "Importe faixas locais para isolar ou misturar voz/instrumentos ao treinar.",
                                            fontSize = 11.sp,
                                            color = Color(0xFFB0BEC5),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    LazyColumn(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        itemsIndexed(stemTracks) { sIdx, st ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(Color(0xFF0E131B), RoundedCornerShape(10.dp))
                                                    .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.width(120.dp)) {
                                                    Text(st.label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFCA28))
                                                    Text(
                                                        text = st.fileName.ifBlank { "Sem faixa" },
                                                        fontSize = 10.sp,
                                                        color = Color(0xFF90A4AE),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                OutlinedButton(
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(28.dp),
                                                    onClick = {
                                                        pickingStemIndex = sIdx
                                                        stemAudioPicker.launch(arrayOf("audio/*"))
                                                    }
                                                ) {
                                                    Text("Áudio", fontSize = 10.sp)
                                                }

                                                Slider(
                                                    value = st.volume01,
                                                    onValueChange = { v ->
                                                        stemTracks[sIdx] = st.copy(volume01 = v)
                                                        syncStemPlayersGain()
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .clickable {
                                                            stemTracks[sIdx] = st.copy(muted = !st.muted)
                                                            syncStemPlayersGain()
                                                        }
                                                        .background(
                                                            if (st.muted) Color(0xFFB71C1C) else Color(0xFF1E2736),
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                                ) { Text("MUD", fontSize = 10.sp, fontWeight = FontWeight.Bold) }

                                                Box(
                                                    modifier = Modifier
                                                        .clickable {
                                                            stemTracks[sIdx] = st.copy(solo = !st.solo)
                                                            syncStemPlayersGain()
                                                        }
                                                        .background(
                                                            if (st.solo) Color(0xFFFFB300) else Color(0xFF1E2736),
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                                ) {
                                                    Text(
                                                        text = "SOLO",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (st.solo) Color.Black else Color.White
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFF10151E), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF222C3E), RoundedCornerShape(12.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF1E283A), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_down") },
                                        onLongClick = { openMidiLearn("octave_down", "Oitava -", "74") }
                                    )
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "OCT -${midiMap["octave_down"]?.let { " ($it)" } ?: ""}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "OCT $baseOctave",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFFCA28)
                            )

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF1E283A), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("octave_up") },
                                        onLongClick = { openMidiLearn("octave_up", "Oitava +", "75") }
                                    )
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "OCT +${midiMap["octave_up"]?.let { " ($it)" } ?: ""}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(
                                        if (sustainActive) Color(0xFF22C55E) else Color(0xFF1E283A),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (sustainActive) Color(0xFF86EFAC) else Color(0xFF334155),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .combinedClickable(
                                        onClick = { executeControlAction("sustain_toggle") },
                                        onLongClick = { openMidiLearn("sustain", "Sustain", "64") }
                                    )
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val sCode = midiMap["sustain"] ?: "CC:64"
                                Text(
                                    text = if (sustainActive) "SUSTAIN ON ($sCode)" else "SUSTAIN ($sCode)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (sustainActive) Color.Black else Color.White
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(
                                        if (gospelPlaying) Color(0xFF16A34A) else Color(0xFF1E283A),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .combinedClickable(
                                        onClick = { executeControlAction("gospel_toggle") },
                                        onLongClick = { openMidiLearn("gospel_toggle", "Ritmo Gospel", "20") }
                                    )
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (gospelPlaying) "RITMO ON" else "RITMO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .background(Color(0xFF2A1619), RoundedCornerShape(7.dp))
                                    .combinedClickable(
                                        onClick = { executeControlAction("panic") },
                                        onLongClick = { openMidiLearn("panic", "Panic / Parar Notas", "123") }
                                    )
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("PANIC", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF5350))
                            }

                            Text(
                                text = "Perfil: $activeMidiProfile • Mantenha premido para mapear MIDI",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            layers.forEachIndexed { idx, layer ->
                                val presetLabel = if (layer.presetName.isNotBlank()) {
                                    layer.presetName
                                } else {
                                    "+ Add Timbre"
                                }
                                val toggleControlId = "slot_${idx + 1}_toggle"
                                val volControlId = "slot_${idx + 1}_vol"
                                val mappedToggle = midiMap[toggleControlId]
                                val mappedVol = midiMap[volControlId]

                                Column(
                                    modifier = Modifier
                                        .width(120.dp)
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
                                                text = "Slot ${idx + 1}${if (mappedToggle != null || mappedVol != null) " •" else ""}",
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
                                                    onClick = { executeControlAction(toggleControlId) },
                                                    onLongClick = {
                                                        openMidiLearn(toggleControlId, "Slot ${idx + 1} Liga/Desliga", "20")
                                                    }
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

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF192231), RoundedCornerShape(6.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    val nextVol = if (layer.volume01 > 0.05f) 0f else 1f
                                                    val updated = layer.copy(volume01 = nextVol, enabled = true)
                                                    layers[idx] = updated
                                                    onLayerChanged(updated)
                                                    persistNow()
                                                },
                                                onLongClick = {
                                                    openMidiLearn(
                                                        volControlId,
                                                        "Volume Slot ${idx + 1}",
                                                        (7 + idx).toString()
                                                    )
                                                }
                                            )
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${(layer.volume01 * 100).toInt()}%${mappedVol?.let { " · $it" } ?: ""}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (layer.enabled) Color(0xFFFFCA28) else Color(0xFF78909C)
                                        )
                                    }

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
                                            onLongPressFader = {
                                                openMidiLearn(
                                                    volControlId,
                                                    "Volume Slot ${idx + 1}",
                                                    (7 + idx).toString()
                                                )
                                            },
                                            modifier = Modifier
                                                .width(46.dp)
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
            }
        }

        if (pendingConfirmMidi != null) {
            val detected = pendingConfirmMidi!!
            AlertDialog(
                onDismissRequest = { pendingConfirmMidi = null },
                title = { Text("Teclado MIDI Detetado") },
                text = {
                    Text(
                        text = "Foi detetado o dispositivo \"${detected.name}\". Deseja ligar e ativar este MIDI agora?",
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        midiDisconnectBanner = null
                        onToggleMidiDevice(detected, true)
                        switchToMidiProfile(detected.name, copyFromCurrentIfNew = false)
                        persistNow()
                        Toast.makeText(
                            context,
                            "Ligado: ${detected.name} (perfil: $activeMidiProfile)",
                            Toast.LENGTH_SHORT
                        ).show()
                        pendingConfirmMidi = null
                    }) { Text("Ligar") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onToggleMidiDevice(detected, false)
                        pendingConfirmMidi = null
                    }) { Text("Ignorar") }
                }
            )
        }

        if (activeDialog == "scenes_dialog") {
            val sceneNames = soundScenes.keys.toList().sorted()
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Cenas / Presets dos 12 Slots") },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                text = "Cena ativa: $activeSceneName",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFFFCA28)
                            )
                            Text(
                                text = "Guarde combinações prontas dos 12 slots (timbres, volumes e oitavas) para alternar entre músicas.",
                                fontSize = 11.sp,
                                color = Color(0xFFB0BEC5)
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newSceneNameInput,
                                    onValueChange = { newSceneNameInput = it },
                                    singleLine = true,
                                    label = { Text("Ex: Adoração Pad+Piano") },
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val name = newSceneNameInput.trim()
                                        if (name.isNotBlank()) {
                                            soundScenes[name] = layers.toList()
                                            activeSceneName = name
                                            newSceneNameInput = ""
                                            persistNow()
                                            Toast.makeText(context, "Cena guardada: $name", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Guardar", fontSize = 11.sp)
                                }
                            }
                        }

                        item {
                            OutlinedButton(
                                onClick = {
                                    soundScenes[activeSceneName] = layers.toList()
                                    persistNow()
                                    Toast.makeText(context, "Cena \"$activeSceneName\" atualizada!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Atualizar cena atual ($activeSceneName)", fontSize = 11.sp)
                            }
                        }

                        items(sceneNames) { sName ->
                            val isCurrent = sName == activeSceneName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isCurrent) Color(0xFF1F2A3A) else Color(0xFF12161F),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        width = if (isCurrent) 1.dp else 0.5.dp,
                                        color = if (isCurrent) Color(0xFFFFB300) else Color(0xFF263040),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        applyScenePreset(sName)
                                        activeDialog = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isCurrent) Color(0xFFFFCA28) else Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                if (soundScenes.size > 1) {
                                    TextButton(
                                        onClick = {
                                            soundScenes.remove(sName)
                                            if (activeSceneName == sName) {
                                                activeSceneName = soundScenes.keys.firstOrNull() ?: "Cena Padrão"
                                            }
                                            persistNow()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(24.dp)
                                    ) {
                                        Text("Eliminar", fontSize = 10.sp, color = Color(0xFFEF5350))
                                    }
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

        if (activeDialog == "midi_learn" && learningControlId != null) {
            val targetId = learningControlId!!
            AlertDialog(
                onDismissRequest = {
                    activeDialog = null
                    learningControlId = null
                },
                title = { Text("Controlar MIDI ($activeMidiProfile): $learningControlLabel") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Mova o fader/knob ou prima o botão no controlador MIDI agora para vincular ao perfil \"$activeMidiProfile\", ou escolha/digite o CC:",
                            fontSize = 12.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("7" to "CC 7 (Volume)", "64" to "CC 64 (Sustain)", "1" to "CC 1 (Mod)", "74" to "CC 74 (Cutoff)").forEach { (ccVal, ccTitle) ->
                                FilledTonalButton(
                                    onClick = { manualCcInput = ccVal },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) { Text(ccTitle, fontSize = 10.sp) }
                            }
                        }
                        Text(
                            text = "Vinculado atual: ${midiMap[targetId] ?: "Nenhum (a aguardar controlador...)"}",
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    executeControlAction(targetId, 127)
                                    Toast.makeText(context, "Teste executado: $learningControlLabel", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Testar Ação", fontSize = 11.sp)
                            }
                            if (midiMap.containsKey(targetId)) {
                                OutlinedButton(
                                    onClick = {
                                        midiMap.remove(targetId)
                                        persistNow()
                                        Toast.makeText(context, "Mapeamento removido!", Toast.LENGTH_SHORT).show()
                                        activeDialog = null
                                        learningControlId = null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Limpar CC", fontSize = 11.sp, color = Color(0xFFEF5350))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val ccNum = manualCcInput.toIntOrNull()?.coerceIn(0, 127)
                        if (ccNum != null) {
                            midiMap[targetId] = "CC:$ccNum"
                            persistNow()
                            Toast.makeText(context, "[$activeMidiProfile] $learningControlLabel -> CC:$ccNum", Toast.LENGTH_SHORT).show()
                        }
                        activeDialog = null
                        learningControlId = null
                    }) { Text("Guardar CC") }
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
                                    text = "Ficheiros guardados na app (pianos / strings / pad / outros):",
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
                            Text("Limpar e repor este slot")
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
                title = { Text("Placa de Áudio e Uso Simultâneo") },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1A2230), RoundedCornerShape(8.dp))
                                    .clickable {
                                        concurrentAudio = !concurrentAudio
                                        onSelectAudioDevice(selectedAudioId, concurrentAudio)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tocar em conjunto com YouTube / Música",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFFFFCA28)
                                    )
                                    Text(
                                        text = "Mantém o foco de áudio partilhado para estudar e tocar ao mesmo tempo",
                                        fontSize = 10.sp,
                                        color = Color(0xFFB0BEC5)
                                    )
                                }
                                Checkbox(
                                    checked = concurrentAudio,
                                    onCheckedChange = { checked ->
                                        concurrentAudio = checked
                                        onSelectAudioDevice(selectedAudioId, checked)
                                    }
                                )
                            }
                        }

                        item {
                            Text("Volume Geral: ${(masterVolume * 100).toInt()}%", fontSize = 12.sp)
                            Slider(
                                value = masterVolume,
                                onValueChange = { vol -> applyMasterVolume(vol, vol <= 0.01f) },
                                onValueChangeFinished = { persistNow() }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Placas e Saídas de Áudio:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF81D4FA)
                                )
                                TextButton(onClick = { onRefreshAudioDevices() }) {
                                    Text("Atualizar", fontSize = 11.sp)
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAudioId = -1
                                        onSelectAudioDevice(-1, concurrentAudio)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedAudioId == -1,
                                    onClick = {
                                        selectedAudioId = -1
                                        onSelectAudioDevice(-1, concurrentAudio)
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Padrão do Sistema / Automático", fontSize = 12.sp)
                            }
                        }

                        items(audioDevices) { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAudioId = dev.id
                                        onSelectAudioDevice(dev.id, concurrentAudio)
                                        Toast.makeText(context, "Áudio: ${dev.label}", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedAudioId == dev.id,
                                    onClick = {
                                        selectedAudioId = dev.id
                                        onSelectAudioDevice(dev.id, concurrentAudio)
                                        Toast.makeText(context, "Áudio: ${dev.label}", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(dev.label, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { applyMasterVolume(masterVolume, !muted) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (muted) "Ativar Som" else "Silenciar")
                                }

                                Button(
                                    onClick = {
                                        executeControlAction("panic")
                                        Toast.makeText(context, "Todas as notas e sustain parados", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Parar Notas")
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

        if (activeDialog == "midi_config") {
            val profileNames = midiProfiles.keys.toList().sorted()
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Controladores MIDI e Perfis") },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 410.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                text = "Perfil ativo: $activeMidiProfile",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFFFCA28)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                profileNames.forEach { pName ->
                                    FilterChip(
                                        selected = pName == activeMidiProfile,
                                        onClick = {
                                            switchToMidiProfile(pName, copyFromCurrentIfNew = false)
                                            persistNow()
                                            Toast.makeText(context, "Perfil ativo: $pName", Toast.LENGTH_SHORT).show()
                                        },
                                        label = { Text(pName, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newProfileNameInput,
                                    onValueChange = { newProfileNameInput = it },
                                    singleLine = true,
                                    label = { Text("Novo nome de perfil / controlador") },
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val name = newProfileNameInput.trim()
                                        if (name.isNotBlank()) {
                                            switchToMidiProfile(name, copyFromCurrentIfNew = true)
                                            newProfileNameInput = ""
                                            persistNow()
                                            Toast.makeText(context, "Perfil criado: $name", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Criar", fontSize = 11.sp)
                                }
                            }
                        }

                        item {
                            HorizontalDivider()
                            Text(
                                text = "Dispositivos MIDI (toque para ligar e carregar o perfil do controlador):",
                                fontSize = 12.sp,
                                color = Color(0xFFB0BEC5)
                            )
                        }

                        if (midiDevices.isEmpty()) {
                            item {
                                Text(
                                    text = "Nenhum teclado MIDI detetado. Ligue o cabo USB OTG ou Bluetooth e toque em Atualizar.",
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            items(midiDevices, key = { it.id }) { dev ->
                                val isChecked = activeMidiIds.contains(dev.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isChecked) Color(0xFF1F2A3A) else Color(0xFF12161F),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            width = if (isChecked) 1.dp else 0.5.dp,
                                            color = if (isChecked) Color(0xFFFFB300) else Color(0xFF263040),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            val nextChecked = !isChecked
                                            onToggleMidiDevice(dev, nextChecked)
                                            if (nextChecked) {
                                                midiDisconnectBanner = null
                                                switchToMidiProfile(dev.name, copyFromCurrentIfNew = false)
                                                persistNow()
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (isChecked) Color(0xFFFFCA28) else Color.White
                                        )
                                        Text(
                                            text = if (isChecked) "Ativo • Perfil: ${dev.name}" else "Toque para ativar e usar perfil ${dev.name}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF90A4AE)
                                        )
                                    }
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            onToggleMidiDevice(dev, checked)
                                            if (checked) {
                                                midiDisconnectBanner = null
                                                switchToMidiProfile(dev.name, copyFromCurrentIfNew = false)
                                                persistNow()
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        item {
                            HorizontalDivider()
                            Text(
                                text = "Atalhos no perfil \"$activeMidiProfile\":",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFFFCA28)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "sustain" to "Sustain (${midiMap["sustain"] ?: "CC:64"})",
                                    "slot_1_vol" to "Vol 1 (${midiMap["slot_1_vol"] ?: "—"})",
                                    "slot_2_vol" to "Vol 2 (${midiMap["slot_2_vol"] ?: "—"})",
                                    "gospel_toggle" to "Ritmo (${midiMap["gospel_toggle"] ?: "—"})",
                                    "octave_down" to "Oct- (${midiMap["octave_down"] ?: "—"})",
                                    "octave_up" to "Oct+ (${midiMap["octave_up"] ?: "—"})"
                                ).forEach { (id, title) ->
                                    OutlinedButton(
                                        onClick = { openMidiLearn(id, title, "7") },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) { Text(title, fontSize = 10.sp) }
                                }
                            }
                        }

                        if (midiMap.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Mapeados em \"$activeMidiProfile\": ${midiMap.entries.joinToString(", ") { "${it.key}=${it.value}" }}",
                                    fontSize = 11.sp
                                )
                                OutlinedButton(
                                    onClick = {
                                        midiMap.clear()
                                        persistNow()
                                        Toast.makeText(context, "Mapeamentos de \"$activeMidiProfile\" limpos!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Limpar todos os CCs deste perfil", fontSize = 11.sp, color = Color(0xFFEF5350))
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onRefreshMidi() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Atualizar MIDI", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        syncCurrentMapToProfile(activeMidiProfile)
                                        backupTextInput = onExportBackupJson(
                                            midiProfiles.mapValues { it.value.toMap() },
                                            activeMidiProfile,
                                            soundScenes.toMap(),
                                            activeSceneName
                                        )
                                        activeDialog = "backup_dialog"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cópia / Importar", fontSize = 11.sp)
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

        if (activeDialog == "backup_dialog") {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Exportar / Importar Perfis e Cenas") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Copie este código para guardar todos os perfis MIDI e cenas, ou cole uma cópia de segurança de outro dispositivo:",
                            fontSize = 11.sp,
                            color = Color(0xFFB0BEC5)
                        )
                        OutlinedTextField(
                            value = backupTextInput,
                            onValueChange = { backupTextInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            placeholder = { Text("Cole aqui o JSON de cópia de segurança...") }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onCopyClipboard("TM Timbres Backup", backupTextInput)
                                    Toast.makeText(context, "Cópia de segurança copiada!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copiar", fontSize = 11.sp)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val pasted = onPasteClipboard()
                                    if (pasted.isNotBlank()) {
                                        backupTextInput = pasted
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Colar", fontSize = 11.sp)
                            }
                            Button(
                                onClick = {
                                    val parsed = onImportBackupJson(backupTextInput)
                                    if (parsed != null) {
                                        val (impProfiles, impScenes, activeNames) = parsed
                                        if (impProfiles.isNotEmpty()) {
                                            midiProfiles.clear()
                                            impProfiles.forEach { (k, v) -> midiProfiles[k] = v.toMutableMap() }
                                            val targetProf = activeNames.first.takeIf { it.isNotBlank() && midiProfiles.containsKey(it) }
                                                ?: midiProfiles.keys.first()
                                            activeMidiProfile = targetProf
                                            midiMap.clear()
                                            midiMap.putAll(midiProfiles[targetProf].orEmpty())
                                        }
                                        if (impScenes.isNotEmpty()) {
                                            soundScenes.clear()
                                            soundScenes.putAll(impScenes)
                                            val targetScn = activeNames.second.takeIf { it.isNotBlank() && soundScenes.containsKey(it) }
                                                ?: soundScenes.keys.first()
                                            applyScenePreset(targetScn)
                                        }
                                        persistNow()
                                        Toast.makeText(context, "Cópia de segurança restaurada com sucesso!", Toast.LENGTH_SHORT).show()
                                        activeDialog = null
                                    } else {
                                        Toast.makeText(context, "Texto de cópia de segurança inválido", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Restaurar", fontSize = 11.sp)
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
                            val target = "https://www.google.com/search?q=$q"
                            activeWebUrl = target
                            webAddressInput = target
                            chordsWebView.loadUrl(target)
                            studySubMode = 0
                            selectedTab = 2
                            activeDialog = null
                        }) { Text("Web na App") }

                        TextButton(onClick = {
                            val q = Uri.encode(searchQuery.ifBlank { "tutorial teclado" })
                            val target = "https://m.youtube.com/results?search_query=$q"
                            activeYtUrl = target
                            ytSearchInput = searchQuery
                            ytWebView.loadUrl(target)
                            studySubMode = 1
                            selectedTab = 2
                            activeDialog = null
                        }) { Text("YouTube na App") }
                    }
                }
            )
        }
    }
}
