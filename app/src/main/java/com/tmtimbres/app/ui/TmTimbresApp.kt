@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.audio.AudioEngineBridge
import com.tmtimbres.app.audio.ExternalSfFileEntry
import com.tmtimbres.app.audio.SavedScenePreset
import com.tmtimbres.app.audio.ScenesLibraryManager
import com.tmtimbres.app.audio.Sf2LibraryManager
import com.tmtimbres.app.audio.TmPlaybackController
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import com.tmtimbres.app.ui.tabs.TimbreSelectorModal
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AppBg = Color(0xFF050811)
private val AppTopBar = Color(0xFF0B1120)
private val AppCard = Color(0xFF0D1424)
private val AppScanBanner = Color(0xFF142238)
private val AppWell = Color(0xFF070B14)
private val AppBorder = Color(0xFF1E2B42)
private val AppCyan = Color(0xFF00E5FF)
private val AppAmber = Color(0xFFFFB300)
private val AppGreen = Color(0xFF00E676)
private val AppRedSoft = Color(0xFFFF6B6B)
private val AppText = Color(0xFFF1F5F9)
private val AppMuted = Color(0xFF64748B)
private val AppInk = Color(0xFF050811)

private val BackgroundDownloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private data class GalleryDownloadPreset(
    val id: String,
    val fileName: String,
    val presetName: String,
    val category: String
)

private val GalleryCatalogPresets = listOf(
    GalleryDownloadPreset("piano_worship", "tm_worship_piano.sf2", "Worship Grand Piano", "PIANOS"),
    GalleryDownloadPreset("epiano_dx", "tm_dx_epiano.sf2", "DX7 Classic E.Piano", "PIANOS"),
    GalleryDownloadPreset("warm_pad", "tm_warm_pad.sf2", "Warm Pad Lush", "PADS"),
    GalleryDownloadPreset("synth_strings", "tm_synth_strings.sf2", "Stage Strings", "STRINGS")
)

private fun writeMinimalGallerySf2(targetFile: File, presetName: String): Result<File> {
    return runCatching {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            error("Falha ao criar pasta ${parent.absolutePath}")
        }
        val pdtaPayload = buildPdtaChunk(presetName)
        val sdtaPayload = ByteArray(16)
        val infoPayload = buildInfoChunk(presetName)

        val riffSize = 4 + (8 + infoPayload.size) + (8 + sdtaPayload.size) + (8 + pdtaPayload.size)
        val out = ByteBuffer.allocate(8 + riffSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(riffSize)
        out.put("sfbk".toByteArray(Charsets.US_ASCII))

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + infoPayload.size)
        out.put("INFO".toByteArray(Charsets.US_ASCII))
        out.put(infoPayload)

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + sdtaPayload.size)
        out.put("sdta".toByteArray(Charsets.US_ASCII))
        out.put(sdtaPayload)

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + pdtaPayload.size)
        out.put("pdta".toByteArray(Charsets.US_ASCII))
        out.put(pdtaPayload)

        FileOutputStream(targetFile).use { it.write(out.array()) }
        if (!targetFile.exists() || targetFile.length() <= 64L) {
            error("Arquivo SF2 inválido ou vazio")
        }
        targetFile
    }
}

private fun padAscii20(text: String): ByteArray {
    val bytes = ByteArray(20)
    val raw = text.filter { it.code in 32..126 }.take(19).toByteArray(Charsets.US_ASCII)
    raw.copyInto(bytes, 0, 0, raw.size)
    return bytes
}

private fun evenNullTerminatedAscii(text: String, maxChars: Int): ByteArray {
    val clean = text.filter { it.code in 32..126 }.take(maxChars)
    val raw = (clean + "\u0000").toByteArray(Charsets.US_ASCII)
    return if (raw.size % 2 == 0) raw else raw + byteArrayOf(0)
}

private fun buildInfoChunk(presetName: String): ByteArray {
    val ifil = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putShort(2).putShort(1).array()
    val isng = evenNullTerminatedAscii("EMU8000", 16)
    val inam = evenNullTerminatedAscii(presetName, 24)
    return wrapSubChunk("ifil", ifil) + wrapSubChunk("isng", isng) + wrapSubChunk("INAM", inam)
}

private fun buildPdtaChunk(presetName: String): ByteArray {
    val phdr = ByteBuffer.allocate(38 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20(presetName))
        putShort(0); putShort(0); putShort(0); putInt(0); putInt(0); putInt(0)
        put(padAscii20("EOP"))
        putShort(255); putShort(255); putShort(1); putInt(0); putInt(0); putInt(0)
    }.array()

    val pbag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(0).putShort(0).putShort(1).putShort(1).array()

    val pmod = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).array()

    val pgen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(41).putShort(0).putShort(0).putShort(0).array()

    val inst = ByteBuffer.allocate(22 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20(presetName))
        putShort(0)
        put(padAscii20("EOI"))
        putShort(1)
    }.array()

    val ibag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(0).putShort(0).putShort(1).putShort(1).array()

    val imod = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).array()

    val igen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(53).putShort(0).putShort(0).putShort(0).array()

    val shdr = ByteBuffer.allocate(46 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20("Sil"))
        putInt(0); putInt(8); putInt(0); putInt(8); putInt(44100)
        put(60.toByte()); put(0.toByte()); putShort(0); putShort(0); putShort(1)
        put(padAscii20("EOS"))
        putInt(0); putInt(0); putInt(0); putInt(0); putInt(44100)
        put(60.toByte()); put(0.toByte()); putShort(0); putShort(0); putShort(0)
    }.array()

    return wrapSubChunk("phdr", phdr) +
        wrapSubChunk("pbag", pbag) +
        wrapSubChunk("pmod", pmod) +
        wrapSubChunk("pgen", pgen) +
        wrapSubChunk("inst", inst) +
        wrapSubChunk("ibag", ibag) +
        wrapSubChunk("imod", imod) +
        wrapSubChunk("igen", igen) +
        wrapSubChunk("shdr", shdr)
}

private fun wrapSubChunk(tag: String, payload: ByteArray): ByteArray {
    val buf = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
    buf.put(tag.toByteArray(Charsets.US_ASCII))
    buf.putInt(payload.size)
    buf.put(payload)
    return buf.array()
}

@Composable
fun TmTimbresApp(
    audioEngine: AudioEngineBridge = remember { AudioEngineBridge() }
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("tm_timbres_prefs", Context.MODE_PRIVATE) }
    val prefStore = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", Context.MODE_PRIVATE) }
    val playback = remember(context, audioEngine) { TmPlaybackController(context, audioEngine) }

    val layers = remember {
        mutableStateListOf<LayerUiState>().apply {
            for (i in 0 until 12) {
                add(
                    LayerUiState(
                        index = i,
                        enabled = false,
                        volume01 = 0.85f,
                        presetName = "Sem Timbre",
                        sfLabel = ""
                    )
                )
            }
        }
    }

    var visibleFaders by remember { mutableIntStateOf(prefs.getInt("visible_faders", 4).coerceIn(1, 12)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var showAudioMidi by remember { mutableStateOf(false) }
    var showStartupConfirm by remember { mutableStateOf(false) }
    var audioMidiConfirmed by remember { mutableStateOf(false) }
    var masterVol by remember { mutableFloatStateOf(prefs.getFloat("master_vol", 0.85f).coerceIn(0f, 1f)) }
    var muted by remember { mutableStateOf(prefs.getBoolean("master_muted", false)) }
    var sustain by remember { mutableStateOf(false) }

    val pressedNotes = remember { mutableStateListOf<Int>() }
    val midiMap = remember { mutableStateMapOf<String, String>() }
    val sfUriByLabel = remember { mutableStateMapOf<String, Uri>() }
    val localSfPathByLabel = remember { mutableStateMapOf<String, String>() }
    val layerLoadJobs = remember { mutableMapOf<Int, Job>() }
    val layerLoadVersion = remember { mutableMapOf<Int, Long>() }
    val lastNoteTriggerMs = remember { mutableMapOf<String, Long>() }

    val savedScenes = remember { mutableStateListOf<SavedScenePreset>() }
    var activeSceneName by remember { mutableStateOf("CENA 1") }

    var isListeningMidi by remember { mutableStateOf(false) }
    var midiLearnKey by remember { mutableStateOf<String?>(null) }
    var midiLearnLabel by remember { mutableStateOf<String?>(null) }
    var lastMidiStatus by remember { mutableStateOf("Biblioteca interna pronta") }

    var externalFolderUriString by remember { mutableStateOf(prefs.getString("external_sf_folder_uri", null)) }
    var isScanningFolder by remember { mutableStateOf(false) }
    var scanCurrentIndex by remember { mutableIntStateOf(0) }
    var scanTotalCount by remember { mutableIntStateOf(0) }
    var scanCurrentFileName by remember { mutableStateOf("") }

    var sfSelectorSlot by remember { mutableStateOf<Int?>(null) }
    var configSlotIndex by remember { mutableStateOf<Int?>(null) }
    var importTargetSlot by remember { mutableStateOf<Int?>(null) }
    var isImportingPreset by remember { mutableStateOf(false) }
    val activeDownloads = remember { mutableStateListOf<String>() }

    val timbreOptions = remember { mutableStateListOf<TimbrePresetOption>() }

    val audioDevices = remember { mutableStateListOf<AudioDeviceEntry>() }
    val midiPorts = remember { mutableStateListOf<MidiPortOption>() }
    val openedMidiDevices = remember { mutableStateMapOf<Int, MidiDevice>() }
    var selectedAudioId by remember { mutableIntStateOf(-1) }
    var selectedMidiId by remember { mutableIntStateOf(-1) }
    var bufferBursts by remember { mutableIntStateOf(3) }
    var latencyMs by remember { mutableFloatStateOf(18.0f) }

    fun estimateLatencyMs(bursts: Int): Float {
        val nativeLatency = runCatching { audioEngine.getEstimatedLatencyMs() }.getOrDefault(0f)
        return if (nativeLatency > 0f) nativeLatency else (bursts.coerceAtLeast(1) * 6.0f)
    }

    fun releaseAllPressedNotes() {
        val snapshot = pressedNotes.toList()
        pressedNotes.clear()
        snapshot.forEach { note ->
            runCatching { playback.releaseNoteOnLayers(layers.size, note) }
        }
        runCatching { audioEngine.allNotesOff() }
    }

    fun saveMidiMapToPrefs() {
        val serialized = midiMap.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString("midi_map_entries", serialized).apply()
    }

    fun loadMidiMapFromPrefs() {
        val raw = prefs.getString("midi_map_entries", "").orEmpty()
        if (raw.isBlank()) return
        midiMap.clear()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0 && idx < entry.length - 1) {
                val k = entry.substring(0, idx).trim()
                val v = entry.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    midiMap[k] = v
                }
            }
        }
    }

    fun persistLibrary() {
        val snapshot = timbreOptions.toList()
        BackgroundDownloadScope.launch {
            runCatching {
                Sf2LibraryManager.saveLibraryToDisk(appContext, snapshot)
            }
        }
    }

    fun indexLocalSoundFontsFromDisk(): Int {
        val sfDir = Sf2LibraryManager.getSoundFontsDir(context)
        if (!sfDir.exists() || !sfDir.isDirectory) return 0
        val files = sfDir.listFiles { f ->
            f.isFile && f.name.endsWith(".sf2", ignoreCase = true) && f.length() > 0L
        }.orEmpty().sortedBy { it.name.lowercase() }
        files.forEach { file ->
            localSfPathByLabel[file.name] = file.absolutePath
            localSfPathByLabel[file.name.substringBeforeLast(".")] = file.absolutePath
        }
        return files.size
    }

    fun resolveLocalPathForLabel(label: String): String {
        val clean = label.trim()
        if (clean.isBlank()) return ""
        return localSfPathByLabel[clean]
            ?: localSfPathByLabel[clean.substringAfterLast("/")]
            ?: localSfPathByLabel[clean.substringAfterLast("/").substringBeforeLast(".")]
            ?: ""
    }

    fun downloadPresetToGallery(item: GalleryDownloadPreset) {
        if (activeDownloads.contains(item.id)) return
        activeDownloads.add(item.id)
        BackgroundDownloadScope.launch {
            val dir = Sf2LibraryManager.getSoundFontsDir(appContext)
            val outFile = File(dir, item.fileName)
            val writeResult = if (outFile.exists() && outFile.length() > 64L) {
                Result.success(outFile)
            } else {
                if (outFile.exists()) outFile.delete()
                writeMinimalGallerySf2(outFile, item.presetName)
            }

            withContext(Dispatchers.Main) {
                activeDownloads.remove(item.id)
                writeResult.onSuccess { destFile ->
                    localSfPathByLabel[item.fileName] = destFile.absolutePath
                    localSfPathByLabel[item.presetName] = destFile.absolutePath
                    val newOption = TimbrePresetOption(
                        sfLabel = item.fileName,
                        presetIndex = 0,
                        presetName = item.presetName
                    )
                    if (timbreOptions.none {
                            it.sfLabel.equals(newOption.sfLabel, ignoreCase = true) &&
                                it.presetIndex == newOption.presetIndex &&
                                it.presetName.equals(newOption.presetName, ignoreCase = true)
                        }) {
                        timbreOptions.add(newOption)
                        persistLibrary()
                    }
                    lastMidiStatus = "Baixou: ${item.presetName}"
                    Toast.makeText(
                        appContext,
                        "Baixou: ${item.presetName}",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    val reason = err.message?.take(36) ?: "erro de disco"
                    lastMidiStatus = "Falha galeria: $reason"
                    Toast.makeText(
                        appContext,
                        "Não foi possível baixar '${item.presetName}' ($reason).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun updateFaderCount(newCount: Int) {
        val clamped = newCount.coerceIn(1, layers.size)
        visibleFaders = clamped
        prefs.edit().putInt("visible_faders", clamped).apply()
    }

    fun buildLayerWithPreset(baseLayer: LayerUiState, option: TimbrePresetOption): LayerUiState {
        val sfChanged = !baseLayer.sfLabel.equals(option.sfLabel, ignoreCase = true)
        val resolvedPath = resolveLocalPathForLabel(option.sfLabel)
        return baseLayer.copy(
            enabled = true,
            presetIndex = option.presetIndex,
            presetName = option.presetName,
            sfLabel = option.sfLabel,
            sfPath = if (sfChanged) {
                resolvedPath
            } else {
                baseLayer.sfPath.ifBlank { resolvedPath }
            }
        )
    }

    fun applyFxAndStateOnly(updatedLayer: LayerUiState) {
        if (updatedLayer.index !in layers.indices) return
        val current = layers[updatedLayer.index]
        val merged = updatedLayer.copy(
            sfPath = updatedLayer.sfPath.ifBlank {
                current.sfPath.ifBlank { resolveLocalPathForLabel(updatedLayer.sfLabel) }
            }
        )
        layers[updatedLayer.index] = merged
        runCatching { playback.applyLayerFxAndConfig(merged) }
    }

    fun loadAndApplySoundFontLayer(
        updatedLayer: LayerUiState,
        uriOverride: Uri? = null,
        showErrorToast: Boolean = true
    ) {
        if (updatedLayer.index !in layers.indices) return
        val idx = updatedLayer.index
        val label = updatedLayer.sfLabel.trim()
        val cachedLocalPath = updatedLayer.sfPath.trim().ifBlank {
            resolveLocalPathForLabel(label)
        }
        val existingLocalFile = cachedLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }

        val immediateLayer = if (existingLocalFile != null) {
            updatedLayer.copy(sfPath = existingLocalFile.absolutePath)
        } else {
            updatedLayer
        }
        layers[idx] = immediateLayer
        runCatching { playback.applyLayerFxAndConfig(immediateLayer) }

        if (label.isBlank() && immediateLayer.sfPath.isBlank()) {
            return
        }

        val nextVersion = (layerLoadVersion[idx] ?: 0L) + 1L
        layerLoadVersion[idx] = nextVersion
        layerLoadJobs[idx]?.cancel()

        layerLoadJobs[idx] = scope.launch(Dispatchers.IO) {
            val (loadedOk, localFile) = runCatching {
                playback.loadLayerWithAutoRecovery(
                    layer = immediateLayer,
                    uriOverride = uriOverride ?: sfUriByLabel[label],
                    cachedUriByLabel = sfUriByLabel,
                    folderUriString = externalFolderUriString
                )
            }.getOrDefault(false to null)

            withContext(Dispatchers.Main) {
                if (layerLoadVersion[idx] != nextVersion || idx !in layers.indices) {
                    return@withContext
                }
                val latestUiLayer = layers[idx]
                if (loadedOk && localFile != null) {
                    val activePath = localFile.absolutePath
                    if (label.isNotBlank()) {
                        localSfPathByLabel[label] = activePath
                    }
                    val synced = latestUiLayer.copy(
                        sfPath = activePath,
                        enabled = latestUiLayer.enabled
                    )
                    layers[idx] = synced
                    runCatching { playback.applyLayerFxAndConfig(synced) }
                    lastMidiStatus = "P${idx + 1} OK (${localFile.length() / 1024} KB)"
                } else if (label.isNotBlank()) {
                    val disabledLayer = latestUiLayer.copy(enabled = false)
                    layers[idx] = disabledLayer
                    runCatching { playback.applyLayerFxAndConfig(disabledLayer) }
                    lastMidiStatus = "Falha ao ler $label"
                    if (showErrorToast) {
                        Toast.makeText(
                            context,
                            "Não foi possível carregar '$label'. Baixe na galeria ou use +SF2.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    fun applyLayerToEngine(updatedLayer: LayerUiState, uriOverride: Uri? = null) {
        if (updatedLayer.index !in layers.indices) return
        val previous = layers[updatedLayer.index]
        val sfOrPresetChanged =
            !previous.sfLabel.equals(updatedLayer.sfLabel, ignoreCase = true) ||
                !previous.sfPath.equals(updatedLayer.sfPath, ignoreCase = true) ||
                previous.presetIndex != updatedLayer.presetIndex ||
                uriOverride != null

        if (sfOrPresetChanged) {
            loadAndApplySoundFontLayer(updatedLayer, uriOverride = uriOverride)
        } else {
            applyFxAndStateOnly(updatedLayer)
        }
    }

    fun saveCurrentSceneSnapshot(sceneName: String = activeSceneName) {
        val cleanName = sceneName.trim().ifBlank { "CENA 1" }
        activeSceneName = cleanName
        val snapshotLayers = layers.map { it.copy() }
        val preset = SavedScenePreset(
            name = cleanName,
            visibleFaders = visibleFaders,
            masterVol = masterVol,
            layers = snapshotLayers
        )
        scope.launch(Dispatchers.IO) {
            val updatedList = runCatching {
                ScenesLibraryManager.saveOrUpdateScene(context, preset)
            }.getOrDefault(savedScenes.toList())
            withContext(Dispatchers.Main) {
                savedScenes.clear()
                savedScenes.addAll(updatedList)
                prefs.edit().putString("active_scene_name", cleanName).apply()
                lastMidiStatus = "Cena salva: $cleanName"
                Toast.makeText(context, "Cena '$cleanName' salva!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun applySceneByName(sceneName: String, showToast: Boolean = true, loadInactiveLayers: Boolean = true) {
        val cleanName = sceneName.trim()
        if (cleanName.isBlank()) return
        val preset = savedScenes.find { it.name.equals(cleanName, ignoreCase = true) }
        if (preset == null) {
            activeSceneName = cleanName
            prefs.edit().putString("active_scene_name", cleanName).apply()
            lastMidiStatus = "Cena selecionada: $cleanName"
            return
        }

        releaseAllPressedNotes()
        activeSceneName = preset.name
        updateFaderCount(preset.visibleFaders)
        masterVol = preset.masterVol.coerceIn(0f, 1f)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
        prefs.edit()
            .putString("active_scene_name", preset.name)
            .putFloat("master_vol", masterVol)
            .apply()

        preset.layers.forEach { savedLayer ->
            if (savedLayer.index in layers.indices) {
                val restored = savedLayer.copy(
                    sfPath = savedLayer.sfPath.ifBlank {
                        resolveLocalPathForLabel(savedLayer.sfLabel)
                    }
                )
                val shouldLoadSf = (restored.sfLabel.isNotBlank() || restored.sfPath.isNotBlank()) &&
                    (loadInactiveLayers || (restored.enabled && restored.volume01 > 0.001f))
                if (shouldLoadSf) {
                    loadAndApplySoundFontLayer(
                        updatedLayer = restored,
                        uriOverride = sfUriByLabel[restored.sfLabel],
                        showErrorToast = false
                    )
                } else {
                    applyFxAndStateOnly(restored)
                }
            }
        }

        lastMidiStatus = "Cena carregada: ${preset.name}"
        if (showToast) {
            Toast.makeText(context, "Cena '${preset.name}' carregada!", Toast.LENGTH_SHORT).show()
        }
    }

    fun pressNote(note: Int, velocity: Float) {
        val safeNote = note.coerceIn(0, 127)
        val safeVel = velocity.coerceIn(0f, 1f)
        if (!pressedNotes.contains(safeNote)) {
            pressedNotes.add(safeNote)
        }
        runCatching { playback.playNoteOnLayers(layers, safeNote, safeVel, muted) }
    }

    fun releaseNote(note: Int) {
        val safeNote = note.coerceIn(0, 127)
        pressedNotes.remove(safeNote)
        runCatching { playback.releaseNoteOnLayers(layers.size, safeNote) }
    }

    fun handleIncomingMidiControl(controlTag: String, normalizedValue: Float) {
        if (isListeningMidi && midiLearnKey != null) {
            val targetKey = midiLearnKey!!
            val targetTitle = midiLearnLabel ?: targetKey
            midiMap[targetKey] = controlTag
            saveMidiMapToPrefs()
            val confirmMsg = "MIDI OK: $targetTitle -> $controlTag"
            lastMidiStatus = confirmMsg
            isListeningMidi = false
            midiLearnKey = null
            midiLearnLabel = null
            Toast.makeText(context, confirmMsg, Toast.LENGTH_SHORT).show()
            return
        }

        if (controlTag.equals("cc_64", ignoreCase = true)) {
            val sustDown = normalizedValue >= 0.5f
            sustain = sustDown
            runCatching { audioEngine.setSustain(sustDown) }
        }

        val mappedEntry = midiMap.entries.find { it.value.equals(controlTag, ignoreCase = true) } ?: return
        val key = mappedEntry.key

        val slotMatch = Regex("^slot_(\\d+)_(vol|pan|tone|bass|mid|treble|reverb|solo|mute|preset)$").find(key)
        if (slotMatch != null) {
            val slotNum = slotMatch.groupValues[1].toIntOrNull() ?: return
            val slotIdx = slotNum - 1
            if (slotIdx !in layers.indices) return
            val action = slotMatch.groupValues[2]
            val current = layers[slotIdx]

            when (action) {
                "vol" -> {
                    val v = normalizedValue.coerceIn(0f, 1f)
                    applyFxAndStateOnly(
                        current.copy(
                            volume01 = v,
                            enabled = if (v > 0.01f && current.sfLabel.isNotBlank()) true else current.enabled
                        )
                    )
                }
                "pan" -> {
                    val panVal = (normalizedValue.coerceIn(0f, 1f) * 2f) - 1f
                    applyFxAndStateOnly(current.copy(pan = panVal))
                }
                "tone" -> {
                    val toneVal = normalizedValue.coerceIn(0f, 1f)
                    applyFxAndStateOnly(current.copy(brightness01 = toneVal, treble01 = toneVal))
                }
                "bass" -> {
                    applyFxAndStateOnly(current.copy(bass01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mid" -> {
                    applyFxAndStateOnly(current.copy(mid01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "treble" -> {
                    applyFxAndStateOnly(current.copy(treble01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "reverb" -> {
                    applyFxAndStateOnly(current.copy(reverb01 = normalizedValue.coerceIn(0f, 1f)))
                }
                "mute" -> {
                    if (normalizedValue > 0.5f) {
                        applyFxAndStateOnly(current.copy(enabled = !current.enabled))
                    }
                }
                "solo" -> {
                    if (normalizedValue > 0.5f) {
                        layers.forEachIndexed { idx, l ->
                            applyFxAndStateOnly(l.copy(enabled = idx == slotIdx && l.sfLabel.isNotBlank()))
                        }
                    }
                }
                "preset" -> {
                    if (normalizedValue > 0.5f && timbreOptions.isNotEmpty()) {
                        val nextIdx = (timbreOptions.indexOfFirst {
                            it.presetName == current.presetName && it.sfLabel == current.sfLabel
                        } + 1) % timbreOptions.size
                        val chosen = timbreOptions[nextIdx]
                        loadAndApplySoundFontLayer(
                            buildLayerWithPreset(current, chosen),
                            uriOverride = sfUriByLabel[chosen.sfLabel]
                        )
                    }
                }
            }
        }
    }

    fun attachMidiReceiverToDevice(device: MidiDevice) {
        val portCount = device.info.outputPortCount
        if (portCount <= 0) return
        val receiver = object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                var i = offset
                val end = offset + count
                while (i < end) {
                    val statusByte = msg[i].toInt() and 0xFF
                    if (statusByte == 0xF8 || statusByte == 0xFE) {
                        i++
                        continue
                    }
                    if ((statusByte and 0x80) == 0) {
                        i++
                        continue
                    }
                    val msgType = statusByte and 0xF0
                    when (msgType) {
                        0xB0 -> {
                            if (i + 2 < end) {
                                val ccNum = msg[i + 1].toInt() and 0x7F
                                val ccVal = msg[i + 2].toInt() and 0x7F
                                val norm = (ccVal / 127f).coerceIn(0f, 1f)
                                val tag = "cc_$ccNum"
                                mainHandler.post {
                                    handleIncomingMidiControl(tag, norm)
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0x90 -> {
                            if (i + 2 < end) {
                                val note = msg[i + 1].toInt() and 0x7F
                                val vel = msg[i + 2].toInt() and 0x7F
                                if (vel > 0) {
                                    val tag = "note_$note"
                                    mainHandler.post {
                                        val now = SystemClock.elapsedRealtime()
                                        val prev = lastNoteTriggerMs[tag] ?: 0L
                                        if (isListeningMidi && midiLearnKey != null) {
                                            lastNoteTriggerMs[tag] = now
                                            handleIncomingMidiControl(tag, 1f)
                                        } else if (now - prev > 80L) {
                                            lastNoteTriggerMs[tag] = now
                                            val mappedKey = midiMap.entries.find {
                                                it.value.equals(tag, ignoreCase = true)
                                            }?.key
                                            if (mappedKey != null && (
                                                    mappedKey.endsWith("_mute") ||
                                                        mappedKey.endsWith("_solo") ||
                                                        mappedKey.endsWith("_preset")
                                                    )
                                            ) {
                                                handleIncomingMidiControl(tag, 1f)
                                            }
                                        }
                                    }
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0xE0 -> {
                            if (i + 2 < end) {
                                val lsb = msg[i + 1].toInt() and 0x7F
                                val msb = msg[i + 2].toInt() and 0x7F
                                val bend14 = ((msb shl 7) or lsb).coerceIn(0, 16383)
                                mainHandler.post {
                                    runCatching { audioEngine.setPitchBend(bend14) }
                                }
                                i += 3
                            } else {
                                break
                            }
                        }
                        0x80 -> {
                            if (i + 2 < end) i += 3 else break
                        }
                        0xC0, 0xD0 -> {
                            if (i + 1 < end) i += 2 else break
                        }
                        else -> i++
                    }
                }
            }
        }
        for (p in 0 until portCount) {
            runCatching {
                device.openOutputPort(p)?.connect(receiver)
            }
        }
    }

    fun openMidiInputsForListening() {
        runCatching {
            val mm = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            } else {
                @Suppress("DEPRECATION")
                mm.devices.orEmpty().toList()
            }
            infos.filter { it.outputPortCount > 0 }.forEach { info ->
                if (!openedMidiDevices.containsKey(info.id)) {
                    mm.openDevice(info, { opened ->
                        if (opened != null) {
                            openedMidiDevices[info.id] = opened
                            attachMidiReceiverToDevice(opened)
                        }
                    }, mainHandler)
                } else {
                    openedMidiDevices[info.id]?.let { attachMidiReceiverToDevice(it) }
                }
            }
        }
    }

    fun startMidiLearnFlow(key: String, label: String) {
        midiLearnKey = key
        midiLearnLabel = label
        isListeningMidi = true
        lastMidiStatus = "MIDI PRONTO: $label"
        openMidiInputsForListening()
    }

    fun refreshMidiPortsList() {
        runCatching {
            val mm = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
            midiPorts.clear()
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            } else {
                @Suppress("DEPRECATION")
                mm.devices.orEmpty().toList()
            }
            infos.forEachIndexed { idx, info ->
                val name = info.properties?.getString(MidiDeviceInfo.PROPERTY_NAME)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Controlador MIDI ${idx + 1}"
                midiPorts.add(MidiPortOption(id = info.id, label = name))
            }
            val savedMidiIds = prefStore.getString("preferred_midi_ids", null)
                .orEmpty()
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            val preferredId = savedMidiIds.firstOrNull { id -> midiPorts.any { it.id == id } }
            if (preferredId != null) {
                selectedMidiId = preferredId
            } else if (selectedMidiId == -1 && midiPorts.isNotEmpty()) {
                selectedMidiId = midiPorts.first().id
            }
        }
    }

    fun refreshAudioDevicesList() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            audioDevices.clear()
            outs.forEach { dev ->
                val isUsb = dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
                val typeName = when (dev.type) {
                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Placa / Áudio USB"
                    AudioDeviceInfo.TYPE_USB_HEADSET -> "Placa / DAC USB"
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Áudio"
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Fone com Fio"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset com Fio"
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Alto-falante do Celular"
                    else -> "Saída (${dev.type})"
                }
                val label = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeName
                audioDevices.add(
                    AudioDeviceEntry(
                        id = dev.id,
                        label = label,
                        typeName = typeName,
                        isUsbPlate = isUsb
                    )
                )
            }
            val savedAudioId = prefStore.getInt("preferred_audio_id", -1)
            if (savedAudioId > 0 && audioDevices.any { it.id == savedAudioId }) {
                selectedAudioId = savedAudioId
            } else if (selectedAudioId == -1 && audioDevices.isNotEmpty()) {
                selectedAudioId = audioDevices.firstOrNull { it.typeName.contains("Alto-falante", ignoreCase = true) }?.id
                    ?: audioDevices.first().id
            }
        }
        refreshMidiPortsList()
    }

    fun confirmAudioAndMidi() {
        val chosenAudio = audioDevices.find { it.id == selectedAudioId }?.label ?: "Padrão"
        val chosenMidi = midiPorts.find { it.id == selectedMidiId }?.label ?: "Sem MIDI"
        prefs.edit()
            .putInt("selected_audio_id", selectedAudioId)
            .putInt("selected_midi_id", selectedMidiId)
            .apply()
        if (selectedAudioId > 0) {
            prefStore.edit().putInt("preferred_audio_id", selectedAudioId).apply()
        }

        val audioOk = runCatching {
            if (selectedAudioId > 0) {
                audioEngine.setAudioOutputConfig(selectedAudioId, bufferBursts) || audioEngine.startAudio()
            } else {
                audioEngine.startAudio()
            }
        }.getOrDefault(false)

        audioMidiConfirmed = audioOk
        latencyMs = estimateLatencyMs(bufferBursts)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
        openMidiInputsForListening()
        lastMidiStatus = if (audioOk) {
            "OK: $chosenAudio · $chosenMidi"
        } else {
            "Áudio falhou: $chosenAudio"
        }
    }

    fun startExternalFolderScan(uri: Uri) {
        sfSelectorSlot = null

        scope.launch {
            isScanningFolder = true
            scanCurrentIndex = 0
            scanTotalCount = 0
            scanCurrentFileName = "A procurar ficheiros .sf2..."

            val entries = withContext(Dispatchers.IO) {
                runCatching { Sf2LibraryManager.listSf2FilesFromFolder(context, uri) }
                    .getOrDefault(emptyList())
            }

            if (entries.isEmpty()) {
                isScanningFolder = false
                scanCurrentIndex = 0
                scanTotalCount = 0
                scanCurrentFileName = ""
                lastMidiStatus = "Pasta sem ficheiros .sf2 ou sem permissão"
                Toast.makeText(context, "Nenhum .sf2 encontrado na pasta.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            scanTotalCount = entries.size
            val existingKeys = timbreOptions.map { "${it.sfLabel}|${it.presetIndex}|${it.presetName}" }.toMutableSet()
            var copiedCount = 0

            entries.forEachIndexed { idx, entry ->
                sfUriByLabel[entry.displayName] = entry.uri
                scanCurrentIndex = idx + 1
                scanCurrentFileName = "A guardar: ${entry.displayName}"

                val localFile = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.copyUriToLocalSf2(context, entry.uri, entry.displayName) }
                        .getOrNull()
                }
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    localSfPathByLabel[entry.displayName] = localFile.absolutePath
                    copiedCount++
                }

                val parsed = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.parseSf2Presets(context, entry) }
                        .getOrDefault(emptyList())
                }
                val newForFile = mutableListOf<TimbrePresetOption>()
                parsed.forEach { opt ->
                    val dedupKey = "${opt.sfLabel}|${opt.presetIndex}|${opt.presetName}"
                    if (existingKeys.add(dedupKey)) {
                        newForFile.add(opt)
                    }
                }
                if (newForFile.isNotEmpty()) {
                    timbreOptions.addAll(newForFile)
                }
            }

            persistLibrary()
            isScanningFolder = false
            scanCurrentFileName = ""
            lastMidiStatus = "Salvos no app: $copiedCount SF2 · ${timbreOptions.size} timbres"
            Toast.makeText(
                context,
                "Salvos no app: $copiedCount arquivos (${timbreOptions.size} timbres)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            externalFolderUriString = treeUri.toString()
            prefs.edit().putString("external_sf_folder_uri", treeUri.toString()).apply()
            activeTab = 0
            startExternalFolderScan(treeUri)
        }
    }

    val singleSfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetSlot = importTargetSlot
        importTargetSlot = null
        if (uri != null) {
            scope.launch {
                isImportingPreset = true
                runCatching {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                }
                val docName = Sf2LibraryManager.queryDisplayName(context, uri)
                sfUriByLabel[docName] = uri
                val entry = ExternalSfFileEntry(displayName = docName, uri = uri)
                val localFile = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.copyUriToLocalSf2(context, uri, docName) }
                        .getOrNull()
                }
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    localSfPathByLabel[docName] = localFile.absolutePath
                }
                val parsed = withContext(Dispatchers.IO) {
                    runCatching { Sf2LibraryManager.parseSf2Presets(context, entry) }
                        .getOrDefault(emptyList())
                }
                if (parsed.isNotEmpty()) {
                    var addedAny = false
                    parsed.forEach { opt ->
                        if (timbreOptions.none {
                                it.sfLabel == opt.sfLabel &&
                                    it.presetIndex == opt.presetIndex &&
                                    it.presetName == opt.presetName
                            }) {
                            timbreOptions.add(opt)
                            addedAny = true
                        }
                    }
                    if (addedAny) {
                        persistLibrary()
                    }
                    if (targetSlot != null && targetSlot in layers.indices) {
                        val first = parsed.first()
                        val updated = layers[targetSlot].copy(
                            enabled = true,
                            presetIndex = first.presetIndex,
                            presetName = first.presetName,
                            sfLabel = first.sfLabel,
                            sfPath = localFile?.absolutePath.orEmpty()
                        )
                        loadAndApplySoundFontLayer(updated, uriOverride = uri)
                    }
                    Toast.makeText(
                        context,
                        "Salvo no app: $docName (${parsed.size} timbre(s))",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                isImportingPreset = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            layerLoadJobs.values.forEach { it.cancel() }
            layerLoadJobs.clear()
            lastNoteTriggerMs.clear()
            pressedNotes.clear()
            openedMidiDevices.values.forEach { dev ->
                runCatching { dev.close() }
            }
            openedMidiDevices.clear()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { loadMidiMapFromPrefs() }
        val localCount = withContext(Dispatchers.IO) {
            runCatching { indexLocalSoundFontsFromDisk() }.getOrDefault(0)
        }
        val loadedScenes = withContext(Dispatchers.IO) {
            runCatching { ScenesLibraryManager.loadScenes(context) }.getOrDefault(emptyList())
        }
        val savedItems = withContext(Dispatchers.IO) {
            runCatching { Sf2LibraryManager.loadLibraryFromDisk(context) }
                .getOrDefault(emptyList())
        }
        if (savedItems.isNotEmpty() && timbreOptions.isEmpty()) {
            timbreOptions.addAll(savedItems)
            lastMidiStatus = "Salvos no app: ${timbreOptions.size} timbres ($localCount SF2)"
        }

        refreshAudioDevicesList()
        val started = runCatching { audioEngine.startAudio() }.getOrDefault(false)
        runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }

        if (loadedScenes.isNotEmpty()) {
            savedScenes.clear()
            savedScenes.addAll(loadedScenes)
            val prefScene = prefs.getString("active_scene_name", null)
            val initialScene = loadedScenes.find { it.name.equals(prefScene, ignoreCase = true) }
                ?: loadedScenes.first()
            runCatching { applySceneByName(initialScene.name, showToast = false, loadInactiveLayers = false) }
        } else if (savedItems.isEmpty()) {
            lastMidiStatus = if (started) "Áudio pronto · Baixe na galeria ou use +SF2" else "Áudio inativo · Abra ÁUDIO & MIDI"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        if (isScanningFolder) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppScanBanner)
                    .border(0.8.dp, AppAmber.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "A IMPORTAR ($scanCurrentIndex/$scanTotalCount): $scanCurrentFileName",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppTopBar)
                .border(0.8.dp, AppBorder)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TM TIMBRES",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppCyan
            )

            listOf(0 to "FADERS", 2 to "PIANO", 1 to "SETUPS").forEach { (tabIdx, tabTitle) ->
                val active = activeTab == tabIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) AppCyan else AppWell)
                        .border(1.dp, if (active) AppCyan else AppBorder, RoundedCornerShape(6.dp))
                        .clickable { activeTab = tabIdx }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = tabTitle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (active) AppInk else AppText
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (showAudioMidi) AppCyan else AppWell)
                    .border(
                        1.dp,
                        if (audioMidiConfirmed) AppGreen else AppCyan,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable {
                        refreshAudioDevicesList()
                        showAudioMidi = true
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (audioMidiConfirmed) AppGreen else AppAmber)
                    )
                    Text(
                        text = if (audioMidiConfirmed) "ÁUDIO & MIDI OK" else "ÁUDIO & MIDI",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (showAudioMidi) AppInk else if (audioMidiConfirmed) AppGreen else AppCyan
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppWell)
                    .border(1.dp, AppBorder, RoundedCornerShape(6.dp))
                    .clickable { updateFaderCount(visibleFaders - 1) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "x",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppRedSoft
                )
            }

            Text(
                text = "$visibleFaders/${layers.size}",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppText
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppWell)
                    .border(1.dp, AppGreen, RoundedCornerShape(6.dp))
                    .clickable { updateFaderCount(visibleFaders + 1) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "+",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppGreen
                )
            }

            if (isListeningMidi) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppWell)
                        .border(1.dp, AppGreen, RoundedCornerShape(6.dp))
                        .clickable {
                            isListeningMidi = false
                            midiLearnKey = null
                            midiLearnLabel = null
                            lastMidiStatus = "Mapeamento cancelado"
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(AppGreen)
                    )
                    Text(
                        text = "MIDI: ${midiLearnLabel ?: ""} (TOQUE NO CONTROLADOR)",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppGreen
                    )
                }
            } else {
                Text(
                    text = lastMidiStatus,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (audioMidiConfirmed) AppGreen else AppMuted,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (activeTab) {
                0 -> {
                    val displayScenes = remember(savedScenes.toList()) {
                        if (savedScenes.isNotEmpty()) {
                            savedScenes.map { it.name }
                        } else {
                            listOf("CENA 1", "CENA 2", "CENA 3")
                        }
                    }
                    FadersTab(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        onUpdateVisibleFaders = { count -> updateFaderCount(count) },
                        sceneNames = displayScenes,
                        activeScene = activeSceneName,
                        onApplyScene = { chosenScene -> applySceneByName(chosenScene) },
                        masterVol = masterVol,
                        muted = muted,
                        sustain = sustain,
                        onToggleSustain = {
                            sustain = !sustain
                            runCatching { audioEngine.setSustain(sustain) }
                        },
                        onMasterVolChange = { v ->
                            masterVol = v.coerceIn(0f, 1f)
                            runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                        },
                        onMasterVolDone = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                            saveCurrentSceneSnapshot(activeSceneName)
                        },
                        onToggleMute = {
                            muted = !muted
                            prefs.edit().putBoolean("master_muted", muted).apply()
                            if (muted) {
                                releaseAllPressedNotes()
                            }
                            runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                        },
                        midiMap = midiMap,
                        pressedNotes = pressedNotes,
                        onExecControl = { ctrl -> handleIncomingMidiControl(ctrl, 1f) },
                        onOpenSlotConfig = { slotIdx -> configSlotIndex = slotIdx },
                        onOpenSfSelector = { slotIdx -> sfSelectorSlot = slotIdx },
                        onImportSfForSlot = { slotIdx ->
                            importTargetSlot = slotIdx
                            singleSfPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onStartMidiLearn = { key, label ->
                            startMidiLearnFlow(key, label)
                        },
                        onLayerChanged = { updated ->
                            applyLayerToEngine(updated)
                        },
                        onSaveAll = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                            saveMidiMapToPrefs()
                            saveCurrentSceneSnapshot(activeSceneName)
                        },
                        onPressNote = ::pressNote,
                        onReleaseNote = ::releaseNote,
                        audioDevices = audioDevices,
                        selectedAudioId = selectedAudioId,
                        bufferBursts = bufferBursts,
                        latencyMs = latencyMs,
                        onRefreshAudio = ::refreshAudioDevicesList,
                        onSelectAudioDevice = { devId, bursts ->
                            selectedAudioId = devId
                            bufferBursts = bursts
                            latencyMs = estimateLatencyMs(bursts)
                            audioMidiConfirmed = false
                            if (devId > 0) {
                                prefStore.edit().putInt("preferred_audio_id", devId).apply()
                                runCatching { audioEngine.setAudioOutputConfig(devId, bursts) }
                            }
                        }
                    )
                }

                2 -> {
                    ColorfulPianoStage(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        midiMap = midiMap,
                        pressedNotes = pressedNotes,
                        sustain = sustain,
                        onToggleSustain = {
                            sustain = !sustain
                            runCatching { audioEngine.setSustain(sustain) }
                        },
                        onLayerChanged = { updated ->
                            applyLayerToEngine(updated)
                        },
                        onOpenTimbreGallery = { slotIdx ->
                            sfSelectorSlot = slotIdx
                        },
                        onGoToFadersTab = {
                            activeTab = 0
                        },
                        onSaveAll = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                            saveMidiMapToPrefs()
                            saveCurrentSceneSnapshot(activeSceneName)
                            Toast.makeText(context, "Configuração e cena salvas!", Toast.LENGTH_SHORT).show()
                        },
                        onRequestMapTarget = { target ->
                            startMidiLearnFlow(target.key, target.title)
                        },
                        onPressNote = ::pressNote,
                        onReleaseNote = ::releaseNote
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(AppBg, Color(0xFF080E1C))
                                )
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AppCard)
                                .border(1.dp, AppCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "BIBLIOTECA DE TIMBRES (.SF2) · ${timbreOptions.size} SALVOS",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AppCyan
                            )

                            Text(
                                text = "Cena ativa: $activeSceneName · Cenas salvas no disco: ${savedScenes.size}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AppAmber
                            )

                            Text(
                                text = "Armazenamento interno: ${File(context.filesDir, "soundfonts").absolutePath}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AppGreen,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(AppGreen)
                                        .clickable {
                                            importTargetSlot = null
                                            singleSfPickerLauncher.launch(arrayOf("*/*"))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "+SF2 (IMPORTAR)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = AppInk
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(AppWell)
                                        .border(1.dp, AppCyan, RoundedCornerShape(7.dp))
                                        .clickable {
                                            folderPickerLauncher.launch(null)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "PASTA .SF2",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = AppCyan
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AppCard)
                                .border(1.dp, AppAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "BAIXAR TIMBRES PARA A GALERIA",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AppAmber
                            )

                            GalleryCatalogPresets.forEach { preset ->
                                val alreadyInGallery = timbreOptions.any {
                                    it.presetName.equals(preset.presetName, ignoreCase = true)
                                }
                                val isDownloading = activeDownloads.contains(preset.id)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AppWell)
                                        .border(0.8.dp, AppBorder, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = preset.presetName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AppText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${preset.category} · ${preset.fileName}",
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = AppMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (alreadyInGallery) AppWell else AppAmber)
                                            .border(
                                                0.9.dp,
                                                if (alreadyInGallery) AppGreen else AppAmber,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable(enabled = !isDownloading) {
                                                downloadPresetToGallery(preset)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isDownloading -> "BAIXANDO..."
                                                alreadyInGallery -> "NA GALERIA"
                                                else -> "BAIXAR P/ GALERIA"
                                            },
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (alreadyInGallery) AppGreen else AppInk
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

    if (showStartupConfirm) {
        StartupAudioMidiConfirmDialog(
            audioDevices = audioDevices,
            selectedAudioId = selectedAudioId,
            midiPorts = midiPorts,
            selectedMidiId = selectedMidiId,
            onRefreshDevices = ::refreshAudioDevicesList,
            onSelectAudio = { id ->
                selectedAudioId = id
                audioMidiConfirmed = false
            },
            onSelectMidi = { id ->
                selectedMidiId = id
                audioMidiConfirmed = false
            },
            onConfirm = {
                confirmAudioAndMidi()
                showStartupConfirm = false
            },
            onSkip = {
                confirmAudioAndMidi()
                showStartupConfirm = false
            }
        )
    }

    if (showAudioMidi) {
        AudioMidiDialog(
            audioDevices = audioDevices,
            selectedAudioId = selectedAudioId,
            midiPorts = midiPorts,
            selectedMidiId = selectedMidiId,
            isConfirmedReady = audioMidiConfirmed,
            bufferBursts = bufferBursts,
            latencyMs = latencyMs,
            masterVol = masterVol,
            muted = muted,
            midiStatusText = lastMidiStatus,
            isListeningMidi = isListeningMidi,
            onRefreshAudio = ::refreshAudioDevicesList,
            onSelectAudioDevice = { devId, bursts ->
                selectedAudioId = devId
                bufferBursts = bursts
                latencyMs = estimateLatencyMs(bursts)
                audioMidiConfirmed = false
                if (devId > 0) {
                    prefStore.edit().putInt("preferred_audio_id", devId).apply()
                    runCatching { audioEngine.setAudioOutputConfig(devId, bursts) }
                }
            },
            onSelectMidiPort = { midiId ->
                selectedMidiId = midiId
                audioMidiConfirmed = false
            },
            onConfirmSetup = {
                confirmAudioAndMidi()
                showAudioMidi = false
            },
            onChangeMasterVol = { v ->
                masterVol = v.coerceIn(0f, 1f)
                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
                prefs.edit().putFloat("master_vol", masterVol).apply()
            },
            onToggleMute = {
                muted = !muted
                prefs.edit().putBoolean("master_muted", muted).apply()
                if (muted) {
                    releaseAllPressedNotes()
                }
                runCatching { audioEngine.setMasterVolume(if (muted) 0f else masterVol) }
            },
            onCancelMidiLearn = {
                isListeningMidi = false
                midiLearnKey = null
                midiLearnLabel = null
                lastMidiStatus = "Mapeamento cancelado"
            },
            onDismiss = { showAudioMidi = false }
        )
    }

    val activeSelectorSlot = sfSelectorSlot
    if (activeSelectorSlot != null && activeSelectorSlot in layers.indices) {
        val currentLayer = layers[activeSelectorSlot]
        TimbreSelectorModal(
            channelIndex = activeSelectorSlot,
            currentPresetIndex = currentLayer.presetIndex,
            currentPresetName = currentLayer.presetName,
            currentSfLabel = currentLayer.sfLabel,
            options = timbreOptions,
            isImporting = isImportingPreset,
            startInsideGroup = false,
            onImportSf = {
                importTargetSlot = activeSelectorSlot
                singleSfPickerLauncher.launch(arrayOf("*/*"))
            },
            onSelectPreset = { option ->
                val updated = buildLayerWithPreset(currentLayer, option)
                loadAndApplySoundFontLayer(updated, uriOverride = sfUriByLabel[option.sfLabel])
            },
            onDoubleSelectPreset = { option ->
                val updated = buildLayerWithPreset(currentLayer, option)
                loadAndApplySoundFontLayer(updated, uriOverride = sfUriByLabel[option.sfLabel])
                sfSelectorSlot = null
            },
            onDeletePreset = { option ->
                timbreOptions.removeAll {
                    it.sfLabel.equals(option.sfLabel, ignoreCase = true) &&
                        it.presetIndex == option.presetIndex
                }
                persistLibrary()
                val stillUsed = timbreOptions.any { it.sfLabel.equals(option.sfLabel, ignoreCase = true) }
                if (!stillUsed) {
                    val pathToDelete = localSfPathByLabel.remove(option.sfLabel)
                    if (!pathToDelete.isNullOrBlank()) {
                        scope.launch(Dispatchers.IO) {
                            runCatching { File(pathToDelete).takeIf { it.exists() }?.delete() }
                        }
                    }
                }
                Toast.makeText(context, "Apagado: ${option.presetName}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { sfSelectorSlot = null }
        )
    }

    val activeCfgSlot = configSlotIndex
    if (activeCfgSlot != null && activeCfgSlot in layers.indices) {
        SlotConfigDialog(
            layer = layers[activeCfgSlot],
            onUpdateLayer = { updated -> applyLayerToEngine(updated) },
            onDismiss = { configSlotIndex = null }
        )
    }
}
