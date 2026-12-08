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

data class BackupBundle(
    val profiles: Map<String, MutableMap<String, String>>,
    val scenes: Map<String, List<LayerUiState>>,
    val activeProfile: String,
    val activeScene: String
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
    private external fun nativeSetOutputDeviceId(deviceId: Int)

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

    private fun parseBackupJson(rawJson: String): BackupBundle? {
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
            BackupBundle(
                profiles = profiles,
                scenes = scenes,
                activeProfile = activeProf,
                activeScene = activeScn
            )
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
        nativeSetOutputDeviceId(if (selectedDeviceId > 0) selectedDeviceId else 0)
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
                activeMidiDeviceIds.removeAll { it !in currentIds }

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
        if (!isChangingConfigurations) {
            nativeStopAudio()
        }
        super.onDestroy()
    }
}

private suspend fun askGeminiMusicAssistant(
    apiKey: String,
    prompt: String,
    chordsContext: String
): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
        return@withContext "Cole sua chave da API Gemini no campo acima (ou toque em Colar) para usar o assistente musical."
    }
    var conn: HttpURLConnection? = null
    try {
        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${Uri.encode(apiKey.trim())}")
        conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }

        val fullPrompt = buildString {
            append("Você é um assistente de teclado, harmonia, cifras e treino musical. Responda de forma clara e prática em português.\n")
            if (chordsContext.isNotBlank()) {
                append("Cifras atuais do usuário:\n$chordsContext\n\n")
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

        if (code !in 200..299) {
            return@withContext "Erro da API ($code): verifique sua chave ou conexão de internet."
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
    } finally {
        conn?.disconnect()
    }
}
