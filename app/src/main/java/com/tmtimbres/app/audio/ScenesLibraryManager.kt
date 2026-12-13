package com.tmtimbres.app.audio

import android.content.Context
import com.tmtimbres.app.model.LayerUiState
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class SavedScenePreset(
    val name: String,
    val visibleFaders: Int,
    val masterVol: Float,
    val layers: List<LayerUiState>
)

object ScenesLibraryManager {

    private fun scenesFile(context: Context): File {
        return File(context.filesDir, "saved_scenes.json")
    }

    fun loadScenes(context: Context): List<SavedScenePreset> {
        return runCatching {
            val file = scenesFile(context)
            if (!file.isFile || file.length() <= 0L) return@runCatching emptyList()
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("scenes") ?: return@runCatching emptyList()
            val result = mutableListOf<SavedScenePreset>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sceneName = obj.optString("name", "").trim()
                if (sceneName.isBlank()) continue

                val visibleFaders = obj.optInt("visibleFaders", 4).coerceIn(1, 12)
                val masterVol = obj.optDouble("masterVol", 0.85).toFloat().coerceIn(0f, 1f)
                val layersArr = obj.optJSONArray("layers") ?: JSONArray()

                val parsedLayers = MutableList(12) { idx ->
                    LayerUiState(
                        index = idx,
                        enabled = false,
                        volume01 = 0.85f,
                        presetName = "Sem Timbre",
                        sfLabel = ""
                    )
                }

                for (j in 0 until minOf(12, layersArr.length())) {
                    val lObj = layersArr.optJSONObject(j) ?: continue
                    val idx = lObj.optInt("index", j).coerceIn(0, 11)
                    val sfLabel = lObj.optString("sfLabel", "").trim()
                    val sfPath = lObj.optString("sfPath", "").trim()
                    val presetName = lObj.optString("presetName", "").trim().ifBlank {
                        if (sfLabel.isNotBlank()) sfLabel.substringBeforeLast(".") else "Sem Timbre"
                    }
                    parsedLayers[idx] = LayerUiState(
                        index = idx,
                        enabled = lObj.optBoolean("enabled", false),
                        presetIndex = lObj.optInt("presetIndex", 0),
                        presetName = presetName,
                        sfLabel = sfLabel,
                        sfPath = sfPath,
                        minKey = lObj.optInt("minKey", 0).coerceIn(0, 127),
                        maxKey = lObj.optInt("maxKey", 127).coerceIn(0, 127),
                        octaveOffset = lObj.optInt("octaveOffset", 0).coerceIn(-4, 4),
                        volume01 = lObj.optDouble("volume01", 0.85).toFloat().coerceIn(0f, 1f),
                        pan = lObj.optDouble("pan", 0.0).toFloat().coerceIn(-1f, 1f),
                        brightness01 = lObj.optDouble("brightness01", 0.55).toFloat().coerceIn(0f, 1f),
                        bass01 = lObj.optDouble("bass01", 0.45).toFloat().coerceIn(0f, 1f),
                        mid01 = lObj.optDouble("mid01", 0.45).toFloat().coerceIn(0f, 1f),
                        treble01 = lObj.optDouble("treble01", 0.55).toFloat().coerceIn(0f, 1f),
                        reverb01 = lObj.optDouble("reverb01", 0.0).toFloat().coerceIn(0f, 1f)
                    )
                }

                result.add(
                    SavedScenePreset(
                        name = sceneName,
                        visibleFaders = visibleFaders,
                        masterVol = masterVol,
                        layers = parsedLayers
                    )
                )
            }
            result
        }.getOrElse { emptyList() }
    }

    fun saveOrUpdateScene(context: Context, preset: SavedScenePreset): List<SavedScenePreset> {
        val current = loadScenes(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.name.equals(preset.name, ignoreCase = true) }
        if (existingIdx >= 0) {
            current[existingIdx] = preset
        } else {
            current.add(preset)
        }
        writeScenes(context, current)
        return current
    }

    private fun writeScenes(context: Context, list: List<SavedScenePreset>) {
        runCatching {
            val scenesArr = JSONArray()
            list.forEach { scene ->
                val obj = JSONObject()
                obj.put("name", scene.name)
                obj.put("visibleFaders", scene.visibleFaders)
                obj.put("masterVol", scene.masterVol.toDouble())

                val layersArr = JSONArray()
                scene.layers.forEach { l ->
                    val lObj = JSONObject()
                    lObj.put("index", l.index)
                    lObj.put("enabled", l.enabled)
                    lObj.put("presetIndex", l.presetIndex)
                    lObj.put("presetName", l.presetName)
                    lObj.put("sfLabel", l.sfLabel)
                    lObj.put("sfPath", l.sfPath)
                    lObj.put("minKey", l.minKey)
                    lObj.put("maxKey", l.maxKey)
                    lObj.put("octaveOffset", l.octaveOffset)
                    lObj.put("volume01", l.volume01.toDouble())
                    lObj.put("pan", l.pan.toDouble())
                    lObj.put("brightness01", l.brightness01.toDouble())
                    lObj.put("bass01", l.bass01.toDouble())
                    lObj.put("mid01", l.mid01.toDouble())
                    lObj.put("treble01", l.treble01.toDouble())
                    lObj.put("reverb01", l.reverb01.toDouble())
                    layersArr.put(lObj)
                }
                obj.put("layers", layersArr)
                scenesArr.put(obj)
            }
            val root = JSONObject()
            root.put("scenes", scenesArr)

            val target = scenesFile(context)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (tmp.exists() && tmp.length() > 0L) {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    target.writeText(root.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }
}
