package com.tmtimbres.app.data

import android.content.Context
import android.content.SharedPreferences
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.SavedSfItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class PrefsRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getChordsText(): String =
        prefs.getString(KEY_CHORDS, "C - G/B - Am7 - F9\nDm7 - G7 - Cmaj7") ?: ""

    fun saveChordsText(text: String) {
        prefs.edit().putString(KEY_CHORDS, text).apply()
    }

    fun getMasterVolume(): Float =
        prefs.getFloat(KEY_MASTER_VOL, 0.85f).coerceIn(0f, 1f)

    fun saveMasterVolume(vol: Float) {
        prefs.edit().putFloat(KEY_MASTER_VOL, vol.coerceIn(0f, 1f)).apply()
    }

    fun getBaseOctave(): Int =
        prefs.getInt(KEY_BASE_OCTAVE, 3).coerceIn(1, 6)

    fun getSelectedAudioId(): Int =
        prefs.getInt(KEY_AUDIO_ID, -1)

    fun getBufferBursts(): Int =
        prefs.getInt(KEY_BUFFER_BURSTS, 2).coerceIn(1, 6)

    fun isAutoConnectMidi(): Boolean =
        prefs.getBoolean(KEY_AUTO_MIDI, true)

    fun isConcurrentAudio(): Boolean =
        prefs.getBoolean(KEY_CONCURRENT_AUDIO, true)

    fun saveAudioSettings(deviceId: Int, bursts: Int, autoMidi: Boolean, concurrent: Boolean) {
        prefs.edit()
            .putInt(KEY_AUDIO_ID, deviceId)
            .putInt(KEY_BUFFER_BURSTS, bursts.coerceIn(1, 6))
            .putBoolean(KEY_AUTO_MIDI, autoMidi)
            .putBoolean(KEY_CONCURRENT_AUDIO, concurrent)
            .apply()
    }

    fun getGeminiApiKey(): String =
        prefs.getString(KEY_AI_KEY, "") ?: ""

    fun saveGeminiApiKey(key: String) {
        prefs.edit().putString(KEY_AI_KEY, key.trim()).apply()
    }

    fun getOrientation(): String =
        prefs.getString(KEY_ORIENTATION, "auto") ?: "auto"

    fun setOrientation(mode: String) {
        prefs.edit().putString(KEY_ORIENTATION, mode).apply()
    }

    fun getSavedSoundFonts(): List<SavedSfItem> {
        val raw = prefs.getString(KEY_SAVED_SF, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val path = obj.optString("path", "").trim()
                    val category = obj.optString("category", "OUTROS").trim().ifBlank { "OUTROS" }
                    if (name.isNotEmpty() && path.isNotEmpty()) {
                        add(SavedSfItem(name = name, path = path, category = category))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSavedSoundFonts(items: List<SavedSfItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("path", item.path)
                    put("category", item.category)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_SF, arr.toString()).apply()
    }

    fun getPresetCache(): Map<String, List<String>> {
        val raw = prefs.getString(KEY_PRESET_CACHE, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val out = mutableMapOf<String, List<String>>()
            root.keys().forEach { key ->
                val arr = root.optJSONArray(key) ?: return@forEach
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val p = arr.optString(i, "").trim()
                        if (p.isNotEmpty()) add(p)
                    }
                }
                if (key.isNotBlank()) out[key] = list
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun savePresetCache(cache: Map<String, List<String>>) {
        val root = JSONObject()
        cache.forEach { (key, presets) ->
            root.put(key, JSONArray(presets))
        }
        prefs.edit().putString(KEY_PRESET_CACHE, root.toString()).apply()
    }

    fun getSoundFontsWithFactory(
        extractPresetsFromFile: (File) -> List<String> = { emptyList() }
    ): List<SavedSfItem> {
        val factoryCatalog = runCatching {
            FactorySoundFonts.installAndLoadCatalog(
                context = appContext,
                extractPresetsFromFile = extractPresetsFromFile
            )
        }.getOrNull()
        val existing = getSavedSoundFonts()
        val merged = LinkedHashMap<String, SavedSfItem>()
        factoryCatalog?.items?.forEach { merged[it.path] = it }
        existing.forEach { merged[it.path] = it }
        return merged.values.toList()
    }

    fun getPresetCacheWithFactory(
        extractPresetsFromFile: (File) -> List<String> = { emptyList() }
    ): Map<String, List<String>> {
        val factoryCatalog = runCatching {
            FactorySoundFonts.installAndLoadCatalog(
                context = appContext,
                extractPresetsFromFile = extractPresetsFromFile
            )
        }.getOrNull()
        return (factoryCatalog?.presetsByPath ?: emptyMap()) + getPresetCache()
    }

    fun getLegacyMidiMap(): MutableMap<String, String> =
        parseMap(prefs.getString(KEY_MIDI_MAP, null))

    fun getProfiles(fallback: Map<String, String>): MutableMap<String, MutableMap<String, String>> {
        val out = mutableMapOf<String, MutableMap<String, String>>()
        prefs.getString(KEY_PROFILES, null)?.let { raw ->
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
        prefs.getString(KEY_ACTIVE_PROFILE, null)?.trim()?.takeIf { it.isNotBlank() }
            ?: profiles.keys.firstOrNull()?.toString()
            ?: "Controlador Padrão"

    fun getScenes(defaultLayers: List<LayerUiState>): MutableMap<String, List<LayerUiState>> {
        val out = mutableMapOf<String, List<LayerUiState>>()
        prefs.getString(KEY_SCENES, null)?.let { raw ->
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

    fun getActiveSceneName(): String =
        prefs.getString(KEY_ACTIVE_SCENE, "Cena Padrão") ?: "Cena Padrão"

    fun getLayers(): List<LayerUiState> =
        runCatching { deserializeLayers(prefs.getString(KEY_LAYERS, null)) }
            .getOrElse { List(12) { LayerUiState(it, enabled = false, presetIndex = -1) } }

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
        prefs.edit()
            .putString(KEY_LAYERS, serializeLayers(layers))
            .putString(KEY_MIDI_MAP, serializeMap(midiMap))
            .putFloat(KEY_MASTER_VOL, masterVol.coerceIn(0f, 1f))
            .putInt(KEY_BASE_OCTAVE, baseOctave.coerceIn(1, 6))
            .apply()
        saveProfiles(profiles, activeProfile)
        saveScenes(scenes, activeScene)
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
        BackupBundle(
            profiles = profs,
            scenes = scns,
            activeProfile = root.optString("activeProfile", ""),
            activeScene = root.optString("activeScene", "")
        )
    }.getOrNull()

    private fun sanitizeMapToken(raw: String): String =
        raw.replace(";", "").replace("=", "").trim()

    private fun parseMap(raw: String?): MutableMap<String, String> =
        raw?.split(";")?.mapNotNull {
            val i = it.indexOf("=")
            if (i > 0) {
                val k = sanitizeMapToken(it.substring(0, i))
                val v = sanitizeMapToken(it.substring(i + 1))
                if (k.isNotEmpty()) k to v else null
            } else null
        }?.toMap()?.toMutableMap() ?: mutableMapOf()

    private fun serializeMap(map: Map<String, String>): String =
        map.entries.mapNotNull { (k, v) ->
            val cleanK = sanitizeMapToken(k)
            if (cleanK.isNotEmpty()) "$cleanK=${sanitizeMapToken(v)}" else null
        }.joinToString(";")

    private fun serializeLayers(list: List<LayerUiState>): String =
        list.joinToString("|") { l ->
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
                l.volume01,
                l.pan,
                l.brightness01,
                l.bass01,
                l.mid01,
                l.treble01,
                l.reverb01
            ).joinToString("~~")
        }

    private fun deserializeLayers(raw: String?): List<LayerUiState> {
        val base = MutableList(12) { LayerUiState(it, enabled = false, presetIndex = -1) }
        raw?.split("|")?.forEach { entry ->
            val p = entry.split("~~")
            val idx = p.getOrNull(0)?.toIntOrNull()
            if (p.size >= 9 && idx != null && idx in 0 until 12) {
                val pIdx = p[4].toIntOrNull() ?: -1
                val safeMin = (p[6].toIntOrNull() ?: 0).coerceIn(0, 127)
                val safeMax = (p[7].toIntOrNull() ?: 127).coerceIn(safeMin, 127)
                base[idx] = LayerUiState(
                    index = idx,
                    enabled = p[1] == "1",
                    sfPath = p[2],
                    sfLabel = p[3],
                    presetIndex = if (pIdx >= 0) pIdx else -1,
                    presetName = p[5],
                    minKey = safeMin,
                    maxKey = safeMax,
                    octaveOffset = (p[8].toIntOrNull() ?: 0).coerceIn(-3, 3),
                    volume01 = (p.getOrNull(9)?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f),
                    pan = (p.getOrNull(10)?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f),
                    brightness01 = (p.getOrNull(11)?.toFloatOrNull() ?: 0.55f).coerceIn(0f, 1f),
                    bass01 = (p.getOrNull(12)?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
                    mid01 = (p.getOrNull(13)?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
                    treble01 = (p.getOrNull(14)?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
                    reverb01 = (p.getOrNull(15)?.toFloatOrNull() ?: 0.25f).coerceIn(0f, 1f)
                )
            }
        }
        return base
    }

    private fun saveProfiles(profs: Map<String, Map<String, String>>, active: String) {
        val obj = JSONObject().apply { profs.forEach { (k, v) -> put(k, serializeMap(v)) } }
        prefs.edit().putString(KEY_PROFILES, obj.toString()).putString(KEY_ACTIVE_PROFILE, active).apply()
    }

    private fun saveScenes(scenes: Map<String, List<LayerUiState>>, active: String) {
        val obj = JSONObject().apply { scenes.forEach { (k, v) -> put(k, serializeLayers(v)) } }
        prefs.edit().putString(KEY_SCENES, obj.toString()).putString(KEY_ACTIVE_SCENE, active).apply()
    }

    companion object {
        private const val PREFS_NAME = "tm_timbres_prefs"
        private const val KEY_CHORDS = "chords_notepad_text"
        private const val KEY_LAYERS = "layers_state_v3"
        private const val KEY_MASTER_VOL = "master_volume_01"
        private const val KEY_BASE_OCTAVE = "base_octave"
        private const val KEY_MIDI_MAP = "midi_control_map_v1"
        private const val KEY_PROFILES = "midi_controller_profiles_v1"
        private const val KEY_ACTIVE_PROFILE = "active_midi_profile_name_v1"
        private const val KEY_SCENES = "sound_scene_presets_v1"
        private const val KEY_ACTIVE_SCENE = "active_sound_scene_v1"
        private const val KEY_AUDIO_ID = "selected_audio_device_id"
        private const val KEY_BUFFER_BURSTS = "audio_buffer_bursts_v1"
        private const val KEY_AUTO_MIDI = "auto_connect_midi_v1"
        private const val KEY_CONCURRENT_AUDIO = "concurrent_audio_mode"
        private const val KEY_AI_KEY = "gemini_api_key_v1"
        private const val KEY_ORIENTATION = "screen_orientation_mode"
        private const val KEY_SAVED_SF = "saved_soundfonts_v1"
        private const val KEY_PRESET_CACHE = "preset_cache_v1"
    }
}
