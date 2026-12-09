package com.tmtimbres.app.data

import android.content.Context
import android.content.SharedPreferences
import com.tmtimbres.app.BackupBundle
import com.tmtimbres.app.LayerUiState
import org.json.JSONObject

class PrefsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "tm_timbres_prefs"
        private const val K_CHORDS = "chords_notepad_text"
        private const val K_LAYERS = "layers_state_v3"
        private const val K_VOL = "master_volume_01"
        private const val K_OCT = "base_octave"
        private const val K_MIDI_MAP = "midi_control_map_v1"
        private const val K_PROFILES = "midi_controller_profiles_v1"
        private const val K_ACTIVE_PROF = "active_midi_profile_name_v1"
        private const val K_SCENES = "sound_scene_presets_v1"
        private const val K_ACTIVE_SCENE = "active_sound_scene_v1"
        private const val K_AUDIO_ID = "selected_audio_device_id"
        private const val K_BUFFER_BURSTS = "audio_buffer_bursts_v1"
        private const val K_AUTO_MIDI = "auto_connect_midi_v1"
        private const val K_CONCURRENT = "concurrent_audio_mode"
        private const val K_AI_KEY = "gemini_api_key_v1"
        private const val K_ORIENT = "screen_orientation_mode"
    }

    fun getOrientation(): String = prefs.getString(K_ORIENT, "auto") ?: "auto"
    fun setOrientation(mode: String) = prefs.edit().putString(K_ORIENT, mode).apply()

    fun isConcurrentAudio(): Boolean = prefs.getBoolean(K_CONCURRENT, true)
    fun getBufferBursts(): Int = prefs.getInt(K_BUFFER_BURSTS, 2).coerceIn(1, 6)
    fun isAutoConnectMidi(): Boolean = prefs.getBoolean(K_AUTO_MIDI, true)
    fun getSelectedAudioId(): Int = prefs.getInt(K_AUDIO_ID, -1)

    fun saveAudioSettings(deviceId: Int, bursts: Int, autoMidi: Boolean, concurrent: Boolean) {
        prefs.edit()
            .putInt(K_AUDIO_ID, deviceId)
            .putInt(K_BUFFER_BURSTS, bursts.coerceIn(1, 6))
            .putBoolean(K_AUTO_MIDI, autoMidi)
            .putBoolean(K_CONCURRENT, concurrent)
            .apply()
    }

    fun getMasterVolume(): Float = prefs.getFloat(K_VOL, 0.85f).coerceIn(0f, 1f)
    fun saveMasterVolume(vol: Float) = prefs.edit().putFloat(K_VOL, vol.coerceIn(0f, 1f)).apply()

    fun getBaseOctave(): Int = prefs.getInt(K_OCT, 3).coerceIn(1, 6)
    fun getChordsText(): String =
        prefs.getString(K_CHORDS, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: ""
    fun saveChordsText(text: String) = prefs.edit().putString(K_CHORDS, text).apply()

    fun getGeminiApiKey(): String = prefs.getString(K_AI_KEY, "") ?: ""
    fun saveGeminiApiKey(key: String) = prefs.edit().putString(K_AI_KEY, key.trim()).apply()

    fun getLayers(): List<LayerUiState> = deserializeLayers(prefs.getString(K_LAYERS, null))

    fun getLegacyMidiMap(): MutableMap<String, String> = parseMap(prefs.getString(K_MIDI_MAP, null))

    fun getProfiles(fallback: Map<String, String>): MutableMap<String, MutableMap<String, String>> {
        val out = mutableMapOf<String, MutableMap<String, String>>()
        prefs.getString(K_PROFILES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { k ->
                    if (k.isNotBlank()) out[k.trim()] = parseMap(obj.optString(k, ""))
                }
            }
        }
        if (out.isEmpty()) out["Controlador Padrão"] = fallback.toMutableMap()
        return out
    }

    fun getActiveProfileName(profiles: Map<String, *>): String =
        prefs.getString(K_ACTIVE_PROF, null)?.trim()?.takeIf { it.isNotBlank() }
            ?: profiles.keys.firstOrNull()
            ?: "Controlador Padrão"

    fun getScenes(defaultLayers: List<LayerUiState>): MutableMap<String, List<LayerUiState>> {
        val out = mutableMapOf<String, List<LayerUiState>>()
        prefs.getString(K_SCENES, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { k ->
                    if (k.isNotBlank()) out[k.trim()] = deserializeLayers(obj.optString(k, ""))
                }
            }
        }
        if (out.isEmpty()) out["Cena Padrão"] = defaultLayers.take(12)
        return out
    }

    fun getActiveSceneName(): String = prefs.getString(K_ACTIVE_SCENE, "Cena Padrão") ?: "Cena Padrão"

    fun saveAll(
        layers: List<LayerUiState>,
        masterVol: Float,
        baseOctave: Int,
        midiMap: Map<String, String>,
        profiles: Map<String, Map<String, String>>,
        activeProfile: String,
        scenes: Map<String, List<LayerUiState>>,
        activeScene: String
    ) {
        val profObj = JSONObject().apply { profiles.forEach { (k, v) -> put(k, serializeMap(v)) } }
        val scnObj = JSONObject().apply { scenes.forEach { (k, v) -> put(k, serializeLayers(v)) } }
        prefs.edit()
            .putString(K_LAYERS, serializeLayers(layers))
            .putString(K_MIDI_MAP, serializeMap(midiMap))
            .putFloat(K_VOL, masterVol)
            .putInt(K_OCT, baseOctave)
            .putString(K_PROFILES, profObj.toString())
            .putString(K_ACTIVE_PROF, activeProfile)
            .putString(K_SCENES, scnObj.toString())
            .putString(K_ACTIVE_SCENE, activeScene)
            .apply()
    }

    fun buildBackup(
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

    fun parseBackup(raw: String): BackupBundle? = runCatching {
        val root = JSONObject(raw.trim())
        val profs = mutableMapOf<String, MutableMap<String, String>>().apply {
            root.optJSONObject("midiProfiles")?.let { o ->
                o.keys().forEach { k -> if (k.isNotBlank()) put(k.trim(), parseMap(o.optString(k, ""))) }
            }
        }
        val scns = mutableMapOf<String, List<LayerUiState>>().apply {
            root.optJSONObject("scenes")?.let { o ->
                o.keys().forEach { k -> if (k.isNotBlank()) put(k.trim(), deserializeLayers(o.optString(k, ""))) }
            }
        }
        BackupBundle(profs, scns, root.optString("activeProfile", ""), root.optString("activeScene", ""))
    }.getOrNull()

    private fun parseMap(raw: String?): MutableMap<String, String> =
        raw?.split(";")?.mapNotNull {
            val i = it.indexOf("=")
            if (i > 0) it.substring(0, i).trim() to it.substring(i + 1).trim() else null
        }?.toMap()?.toMutableMap() ?: mutableMapOf()

    private fun serializeMap(map: Map<String, String>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    private fun serializeLayers(list: List<LayerUiState>): String =
        list.joinToString("|") { l ->
            listOf(
                l.index, if (l.enabled) 1 else 0,
                l.sfPath.replace("|", "").replace("~~", ""),
                l.sfLabel.replace("|", "").replace("~~", ""),
                l.presetIndex, l.presetName.replace("|", "").replace("~~", ""),
                l.minKey, l.maxKey, l.octaveOffset, l.volume01
            ).joinToString("~~")
        }

    private fun deserializeLayers(raw: String?): List<LayerUiState> {
        val base = MutableList(12) { LayerUiState(it, enabled = false, presetIndex = -1) }
        raw?.split("|")?.forEach { entry ->
            val p = entry.split("~~")
            val idx = p.getOrNull(0)?.toIntOrNull()
            if (p.size >= 9 && idx != null && idx in 0 until 12) {
                val pIdx = p[4].toIntOrNull() ?: -1
                base[idx] = LayerUiState(
                    index = idx,
                    enabled = p[1] == "1",
                    sfPath = p[2],
                    sfLabel = p[3],
                    presetIndex = if (pIdx >= 0) pIdx else -1,
                    presetName = p[5],
                    minKey = (p[6].toIntOrNull() ?: 0).coerceIn(0, 127),
                    maxKey = (p[7].toIntOrNull() ?: 127).coerceIn(0, 127),
                    octaveOffset = (p[8].toIntOrNull() ?: 0).coerceIn(-3, 3),
                    volume01 = (p.getOrNull(9)?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                )
            }
        }
        return base
    }
}
