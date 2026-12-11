package com.tmtimbres.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.audio.TmPlaybackController
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.model.RecordedEvent
import com.tmtimbres.app.model.SavedSfItem
import com.tmtimbres.app.network.AppUpdateInfo
import com.tmtimbres.app.network.checkRemoteUpdate
import com.tmtimbres.app.network.currentVersionCode
import com.tmtimbres.app.ui.tabs.ConfigTab
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import com.tmtimbres.app.ui.tabs.TimbreSelectorModal
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@Composable
private fun SfLoadingBanner(
    statusText: String,
    progress01: Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1624), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "⏳ $statusText",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFFFB300),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(progress01.coerceIn(0f, 1f) * 100f).toInt()}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF00E5FF)
            )
        }
        LinearProgressIndicator(
            progress = { progress01.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF00E5FF),
            trackColor = Color(0xFF1A2436)
        )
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
    onImportSoundFontsBatch: (Int, List<Uri>, (LayerSfLoadResult) -> Unit) -> Unit = { _, _, _ -> },
    onStartInfinitePad: (String, Float) -> Unit = { _, _ -> },
    onSetInfinitePadNote: (String) -> Unit = {},
    onSetInfinitePadVolume: (Float) -> Unit = {},
    onStopInfinitePad: () -> Unit = {},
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
    val prefs = remember(ctx) { ctx.getSharedPreferences("tm_timbres_folder_prefs", 0) }
    var sfFolderUriStr by rememberSaveable { mutableStateOf(prefs.getString("sf_folder_uri", "").orEmpty()) }

    var sfLoadingActive by remember { mutableStateOf(false) }
    var sfLoadingText by remember { mutableStateOf("") }
    var sfLoadingProgress by remember { mutableFloatStateOf(0f) }

    val localVersionCode = remember(ctx) { runCatching { currentVersionCode(ctx) }.getOrDefault(0) }
    var remoteUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            val info = checkRemoteUpdate()
            if (info != null && info.versionCode > localVersionCode) {
                remoteUpdate = info
            }
        }
    }

    val safeInitialLayers = remember(initialLayers) {
        List(12) { idx -> initialLayers.getOrNull(idx) ?: LayerUiState(index = idx) }
    }

    val state = remember {
        TmTimbresState(
            initialChordsText = initialChordsText,
            initialMasterVolume = initialMasterVolume,
            initialOctave = initialOctave,
            initialLayers = safeInitialLayers,
            initialActiveProfileName = initialActiveProfileName,
            initialSelectedAudioId = initialSelectedAudioId,
            initialOrientationMode = initialOrientationMode
        ).apply {
            while (layers.size < 12) {
                layers.add(LayerUiState(index = layers.size))
            }
            tab = 0
            visibleFaders = 4
            bufferBursts = initialBufferBursts.coerceIn(1, 6)
            autoMidi = initialAutoConnectMidi
            concurrent = initialConcurrentAudio
            latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
            apiKey = initialGeminiApiKey
            initialMidiProfiles.forEach { (k, v) -> profiles[k] = v.toMutableMap() }
            midiMap.putAll(profiles[initialActiveProfileName] ?: initialMidiMap)
            scenes.putAll(initialScenes)
            if (scenes.isEmpty()) scenes["Cena Padrão"] = layers.toList()
        }
    }

    var activeScene by rememberSaveable { mutableStateOf(initialActiveSceneName) }
    var pendingEffectTarget by remember { mutableStateOf<Triple<String, Boolean, String>?>(null) }
    val players = remember { mutableMapOf<Int, MediaPlayer>() }
    var pickStemIdx by remember { mutableIntStateOf(0) }

    val mirrorDir = remember(ctx) {
        File(ctx.filesDir, "sf_folder_cache").apply { if (!exists()) mkdirs() }
    }

    fun readCachedFolderSfItems(): List<SavedSfItem> {
        if (!mirrorDir.exists()) return emptyList()
        val results = mutableListOf<SavedSfItem>()
        fun walkCached(dir: File, relFolder: String) {
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) {
                    val nextRel = if (relFolder.isBlank()) f.name else "$relFolder/${f.name}"
                    walkCached(f, nextRel)
                } else if (f.isFile && f.name.endsWith(".sf2", ignoreCase = true) && f.length() > 0L) {
                    results.add(
                        SavedSfItem(
                            category = relFolder.ifBlank { "Pasta SF2" },
                            name = f.name,
                            path = f.absolutePath
                        )
                    )
                }
            }
        }
        walkCached(mirrorDir, "")
        return results.sortedBy { it.name.lowercase() }
    }

    var sfItems by remember {
        mutableStateOf(
            (runCatching { onListSavedSfs() }.getOrDefault(emptyList()) + readCachedFolderSfItems())
                .filter { it.path.isNotBlank() && it.name.isNotBlank() }
                .distinctBy { it.path.ifBlank { "${it.category}/${it.name}" } }
        )
    }
    val sfPresetsByPath = remember { mutableStateMapOf<String, List<String>>() }
    var isImportingSf by remember { mutableStateOf(false) }
    var startSelectorInsideGroup by remember { mutableStateOf(false) }

    fun saveAll() {
        state.profiles[state.activeProf] = state.midiMap.toMutableMap()
        onSaveAllConfig(
            state.layers.toList(),
            state.masterVol,
            state.octave,
            state.midiMap.toMap(),
            state.profiles.mapValues { it.value.toMap() },
            state.activeProf,
            state.scenes.toMap(),
            activeScene
        )
    }

    fun updateLayerImmediate(idx: Int, persistNow: Boolean = false, transform: (LayerUiState) -> LayerUiState) {
        if (idx !in state.layers.indices) return
        val updated = transform(state.layers[idx])
        state.layers[idx] = updated
        onLayerChanged(updated)
        if (persistNow) {
            saveAll()
        }
    }

    suspend fun loadSfPresetsAsync(slot: Int, path: String, label: String): LayerSfLoadResult {
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                onLoadLayerSfPath(slot, path, label) { res ->
                    if (cont.isActive) cont.resume(res)
                }
            }
        }
    }

    data class DiscoveredDocSf(
        val docId: String,
        val cleanName: String,
        val relFolder: String,
        val docSize: Long
    )

    suspend fun syncFolderSfFilesAsync(treeUri: Uri, targetSlotForScan: Int): List<SavedSfItem> {
        val discovered = withContext(Dispatchers.IO) {
            val rootDocId = runCatching {
                DocumentsContract.getTreeDocumentId(treeUri)
            }.getOrNull() ?: return@withContext emptyList<DiscoveredDocSf>()

            val list = mutableListOf<DiscoveredDocSf>()
            val resolver = ctx.contentResolver
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )

            fun walkDocId(docId: String, relFolder: String) {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext()) {
                        val childId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                        val cleanName = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                        val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                        val docSize = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L

                        if (childId.isBlank() || cleanName.isBlank()) continue

                        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val nextRel = if (relFolder.isBlank()) cleanName else "$relFolder/$cleanName"
                            walkDocId(childId, nextRel)
                        } else if (cleanName.endsWith(".sf2", ignoreCase = true)) {
                            list.add(DiscoveredDocSf(childId, cleanName, relFolder, docSize))
                        }
                    }
                }
            }

            walkDocId(rootDocId, "")
            list.sortedBy { it.cleanName.lowercase() }
        }

        val foundItems = mutableListOf<SavedSfItem>()
        val total = discovered.size.coerceAtLeast(1)

        discovered.forEachIndexed { index, docSf ->
            sfLoadingActive = true
            sfLoadingText = "CARREGANDO TIMBRES (${index + 1}/${discovered.size}): ${docSf.cleanName}"
            sfLoadingProgress = index.toFloat() / total.toFloat()

            val localFile = withContext(Dispatchers.IO) {
                val safeSubDir = if (docSf.relFolder.isBlank()) {
                    mirrorDir
                } else {
                    File(mirrorDir, docSf.relFolder).apply { mkdirs() }
                }
                val targetFile = File(safeSubDir, docSf.cleanName)
                val shouldCopy = !targetFile.exists() ||
                    (docSf.docSize > 0L && targetFile.length() != docSf.docSize)
                if (shouldCopy) {
                    runCatching {
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docSf.docId)
                        ctx.contentResolver.openInputStream(childUri)?.use { input ->
                            FileOutputStream(targetFile).use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                }
                if (targetFile.exists() && targetFile.length() > 0L) targetFile else null
            }

            if (localFile != null) {
                val item = SavedSfItem(
                    category = docSf.relFolder.ifBlank { "Pasta SF2" },
                    name = docSf.cleanName,
                    path = localFile.absolutePath
                )
                foundItems.add(item)

                if (!sfPresetsByPath.containsKey(item.path)) {
                    sfLoadingText = "LENDO PRESETS (${index + 1}/${discovered.size}): ${docSf.cleanName}"
                    val r = loadSfPresetsAsync(targetSlotForScan, item.path, "${item.category}/${item.name}")
                    if (r.ok && r.presets.isNotEmpty()) {
                        sfPresetsByPath[item.path] = r.presets
                    }
                }
            }
        }

        val activePaths = foundItems.map { it.path }.toSet()
        sfPresetsByPath.keys.toList().forEach { oldPath ->
            if (oldPath.startsWith(mirrorDir.absolutePath) && oldPath !in activePaths) {
                sfPresetsByPath.remove(oldPath)
            }
        }

        sfLoadingProgress = 1f
        return foundItems
    }

    fun loadLocalSavedSfLibrary(targetSlotForScan: Int, scanFolderNow: Boolean, showBanner: Boolean) {
        scope.launch {
            if (showBanner) {
                sfLoadingActive = true
                sfLoadingText = if (scanFolderNow) "LENDO PASTA SF2..." else "CARREGANDO TIMBRES SALVOS..."
                sfLoadingProgress = 0.05f
            }

            val savedList = withContext(Dispatchers.IO) {
                runCatching { onListSavedSfs() }
                    .getOrDefault(emptyList())
                    .filter { it.path.isNotBlank() && it.name.isNotBlank() }
            }

            val folderList = if (scanFolderNow && sfFolderUriStr.isNotBlank()) {
                runCatching { syncFolderSfFilesAsync(Uri.parse(sfFolderUriStr), targetSlotForScan) }
                    .getOrDefault(emptyList())
            } else {
                withContext(Dispatchers.IO) { readCachedFolderSfItems() }
            }

            val merged = (folderList + savedList)
                .distinctBy { it.path.ifBlank { "${it.category}/${it.name}" } }

            sfItems = merged

            val validPaths = merged.map { it.path }.filter { it.isNotBlank() }.toSet()
            sfPresetsByPath.keys.toList().forEach { cachedPath ->
                if (cachedPath !in validPaths) {
                    sfPresetsByPath.remove(cachedPath)
                }
            }

            if (scanFolderNow) {
                merged.forEachIndexed { idx, item ->
                    if (!sfPresetsByPath.containsKey(item.path)) {
                        if (showBanner) {
                            sfLoadingActive = true
                            sfLoadingText = "CARREGANDO TIMBRES (${idx + 1}/${merged.size}): ${item.name}"
                            sfLoadingProgress = (idx.toFloat() / merged.size.coerceAtLeast(1).toFloat())
                        }
                        val lbl = "${item.category}/${item.name}"
                        val r = loadSfPresetsAsync(targetSlotForScan, item.path, lbl)
                        if (r.ok && r.presets.isNotEmpty()) {
                            sfPresetsByPath[item.path] = r.presets
                        }
                    }
                }
            }

            sfLoadingActive = false
            sfLoadingText = ""
            sfLoadingProgress = 0f
            isImportingSf = false
        }
    }

    val sfFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, takeFlags)
            }
            sfFolderUriStr = uri.toString()
            prefs.edit().putString("sf_folder_uri", sfFolderUriStr).apply()
            isImportingSf = true
            sfLoadingActive = true
            sfLoadingText = "CARREGANDO TIMBRES DA PASTA..."
            sfLoadingProgress = 0.05f
            val target = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            state.dialog = "pick_sf"
            loadLocalSavedSfLibrary(target, scanFolderNow = true, showBanner = true)
            Toast.makeText(ctx, "Pasta vinculada! Carregando timbres...", Toast.LENGTH_SHORT).show()
        }
    }

    val playback = remember(ctx) {
        TmPlaybackController(
            context = ctx,
            onNoteOn = onNoteOn,
            onNoteOff = onNoteOff,
            onAllNotesOff = onAllNotesOff
        )
    }

    fun openUpdateUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }.onFailure {
            Toast.makeText(ctx, "Não foi possível abrir o link de atualização.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openSettings(section: String = "audio") {
        if (section == "audio") {
            runCatching { onRefreshAudioDevices() }
            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
        } else if (section == "midi") {
            runCatching { onRefreshMidi() }
        }
        state.configSection = section
        state.tab = 7
    }

    fun switchProfile(name: String, copy: Boolean = false) {
        val clean = name.trim().ifBlank { "Controlador Padrão" }
        state.profiles[state.activeProf] = state.midiMap.toMutableMap()
        if (!state.profiles.containsKey(clean)) {
            state.profiles[clean] = if (copy) state.midiMap.toMutableMap() else mutableMapOf()
        }
        state.activeProf = clean
        state.midiMap.clear()
        state.midiMap.putAll(state.profiles[clean].orEmpty())
    }

    fun applyScene(name: String) {
        val l = state.scenes[name] ?: return
        activeScene = name
        state.layers.clear()
        state.layers.addAll(List(12) { idx -> l.getOrNull(idx) ?: LayerUiState(index = idx) })
        state.pressed.clear()
        state.pendingRelease.clear()
        playback.panicNotes()
        onApplyFullLayers(state.layers.toList())
        saveAll()
    }

    fun setSust(down: Boolean) {
        state.sustain = down
        playback.setSustainPedal(down)
        onSustain(down)
        if (!down) {
            state.pendingRelease.clear()
        }
    }

    fun noteDown(k: Int, v: Float) {
        val vel = v.coerceIn(0.25f, 1f)
        val note = k.coerceIn(0, 127)
        state.pendingRelease.remove(note)
        if (!state.pressed.contains(note)) state.pressed.add(note)
        playback.noteOn(note, vel)
        if (state.recording) {
            val t = (System.currentTimeMillis() - state.recStart).coerceAtLeast(0L)
            state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                state.tracks[i] = state.tracks[i].copy(events = state.tracks[i].events + RecordedEvent(t, true, note, vel))
            }
        }
    }

    fun noteUp(k: Int) {
        val note = k.coerceIn(0, 127)
        state.pressed.remove(note)
        if (state.sustain) {
            if (!state.pendingRelease.contains(note)) state.pendingRelease.add(note)
            playback.noteOff(note)
        } else {
            state.pendingRelease.remove(note)
            playback.noteOff(note)
        }
        if (state.recording) {
            val t = (System.currentTimeMillis() - state.recStart).coerceAtLeast(0L)
            state.tracks.indices.filter { state.tracks[it].armed && state.tracks[it].sourceType != "VOZ / MIC" }.forEach { i ->
                state.tracks[i] = state.tracks[i].copy(events = state.tracks[i].events + RecordedEvent(t, false, note, 0f))
            }
        }
    }

    val effectAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingEffectTarget
        pendingEffectTarget = null
        if (uri != null && target != null) {
            val (effectId, _, _) = target
            state.customEffectUris[effectId] = uri.toString()
            Toast.makeText(ctx, "Áudio selecionado para o efeito!", Toast.LENGTH_SHORT).show()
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
                state.stems[pickStemIdx] = state.stems[pickStemIdx].copy(fileName = name, uriString = uri.toString(), muted = false)
                playback.syncStems(state.tracks, players)
            }
        }
    }

    fun openSfSelectorFor(targetSlot: Int) {
        val safeSlot = targetSlot.coerceIn(0, state.layers.lastIndex)
        loadLocalSavedSfLibrary(safeSlot, scanFolderNow = false, showBanner = false)
        state.slotIdx = safeSlot
        state.previewLayerBackup = state.layers[safeSlot]
        state.selectedSfGroup = null
        state.insideSfPresets = false
        startSelectorInsideGroup = false
        isImportingSf = false
        val layer = state.layers[safeSlot]
        if (layer.sfPath.isNotBlank() && state.presetsCache[safeSlot] == null) {
            onLoadLayerSfPath(safeSlot, layer.sfPath, layer.sfLabel) { r ->
                if (r.ok) {
                    state.presetsCache[safeSlot] = r.presets
                    if (r.presets.isNotEmpty()) {
                        sfPresetsByPath[layer.sfPath] = r.presets
                    }
                }
            }
        }
        state.dialog = "pick_sf"
    }

    fun setLayerVolumeRealtime(slotIndex: Int, vol01: Float) {
        val clamped = vol01.coerceIn(0f, 1f)
        updateLayerImmediate(slotIndex, persistNow = false) { it.copy(volume01 = clamped) }
    }

    fun execControl(id: String, ccVal: Int = 127) {
        if (id.startsWith("slot_") && id.endsWith("_vol")) {
            val i = id.removePrefix("slot_").removeSuffix("_vol").toIntOrNull()?.minus(1)
            if (i != null && i in state.layers.indices) {
                setLayerVolumeRealtime(i, ccVal.coerceIn(0, 127) / 127f)
            }
            return
        }
        if (id.startsWith("slot_") && id.endsWith("_toggle")) {
            val i = id.removePrefix("slot_").removeSuffix("_toggle").toIntOrNull()?.minus(1)
            if (i != null && i in state.layers.indices && ccVal >= 64) {
                val next = !state.layers[i].enabled
                updateLayerImmediate(i, persistNow = true) { it.copy(enabled = next) }
                if (!next) onAllNotesOff()
            }
            return
        }
        when (id) {
            "octave_down" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                playback.panicNotes()
                state.octave = (state.octave - 1).coerceIn(1, 6)
            }
            "octave_up" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                playback.panicNotes()
                state.octave = (state.octave + 1).coerceIn(1, 6)
            }
            "sustain" -> setSust(ccVal >= 64)
            "sustain_toggle" -> if (ccVal >= 64) setSust(!state.sustain)
            "gospel_toggle" -> if (ccVal >= 64) {
                if (playback.rhythmOn) playback.stopRhythm()
                else playback.startRhythm(state.rhythm.name, state.bpm, state.rhythmVol, state.muted)
            }
            "mute" -> if (ccVal >= 64) {
                state.muted = !state.muted
                onMasterGain(if (state.muted) 0f else state.masterVol)
                if (state.muted) {
                    playback.stopRhythm()
                    onAllNotesOff()
                }
            }
            "panic" -> if (ccVal >= 64) {
                state.pressed.clear()
                state.pendingRelease.clear()
                onStopInfinitePad()
                playback.releaseActivePads()
                playback.stopDaw()
                playback.stopRhythm()
                setSust(false)
                playback.panicNotes()
            }
        }
    }

    DisposableEffect(Unit) {
        onRegisterAutoAudioSelected { id, label ->
            state.audioId = id
            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
            Toast.makeText(ctx, "Áudio: $label", Toast.LENGTH_SHORT).show()
        }
        onRegisterMidiDetected {
            state.disconnectMsg = null
            if (!state.autoMidi) state.pendingMidi = it
        }
        onRegisterMidiDisconnected { state.disconnectMsg = "MIDI desconectado: $it" }
        onRegisterMidiHandler { code, cc ->
            when {
                code.startsWith("NOTE:") -> {
                    val n = code.removePrefix("NOTE:").toIntOrNull()
                    if (n != null) {
                        state.lastMidiSignal = "${noteName(n)} ($cc)"
                        state.pendingRelease.remove(n)
                        if (!state.pressed.contains(n)) state.pressed.add(n)
                    }
                    if (state.dialog == "midi_learn" && state.learnId != null) {
                        state.midiMap[state.learnId!!] = code
                        saveAll()
                        state.dialog = null
                        state.learnId = null
                    } else {
                        state.midiMap.entries.firstOrNull { it.value == code }?.key?.let { execControl(it, cc) }
                    }
                }
                code.startsWith("NOTE_OFF:") -> {
                    val n = code.removePrefix("NOTE_OFF:").toIntOrNull()
                    if (n != null) {
                        state.pressed.remove(n)
                        if (state.sustain) {
                            if (!state.pendingRelease.contains(n)) state.pendingRelease.add(n)
                            playback.noteOff(n)
                        } else {
                            state.pendingRelease.remove(n)
                            playback.noteOff(n)
                        }
                    }
                }
                code == "PANIC" -> {
                    state.pressed.clear()
                    state.pendingRelease.clear()
                    onStopInfinitePad()
                    playback.panicNotes()
                }
                else -> {
                    state.lastMidiSignal = "$code ($cc)"
                    val sustainMapped = state.midiMap["sustain"] ?: "CC:64"
                    if (state.dialog == "midi_learn" && state.learnId != null) {
                        state.midiMap[state.learnId!!] = code
                        saveAll()
                        state.dialog = null
                        state.learnId = null
                    } else if (code == "CC:64" || code == sustainMapped) {
                        setSust(cc >= 64)
                    } else {
                        val mappedKey = state.midiMap.entries.firstOrNull { it.value == code }?.key
                        if (mappedKey != null) {
                            execControl(mappedKey, cc)
                        } else if (code.startsWith("CC:")) {
                            val ccNum = code.removePrefix("CC:").toIntOrNull()
                            if (ccNum != null && ccNum in 11..18) {
                                setLayerVolumeRealtime(ccNum - 11, cc.coerceIn(0, 127) / 127f)
                            } else if (ccNum != null && ccNum in 21..28) {
                                setLayerVolumeRealtime(ccNum - 21, cc.coerceIn(0, 127) / 127f)
                            }
                        }
                    }
                }
            }
        }
        onDispose {
            onRegisterAutoAudioSelected(null)
            onRegisterMidiDetected(null)
            onRegisterMidiDisconnected(null)
            onRegisterMidiHandler(null)
            onStopInfinitePad()
            playback.releaseAll(players)
            onAllNotesOff()
        }
    }

    val batchSfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val target = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            isImportingSf = true
            sfLoadingActive = true
            sfLoadingText = "CARREGANDO TIMBRES IMPORTADOS..."
            sfLoadingProgress = 0.25f
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
            onImportSoundFontsBatch(target, uris) { res ->
                loadLocalSavedSfLibrary(target, scanFolderNow = false, showBanner = true)
                var hasMultiplePresets = false
                if (res.ok && target in state.layers.indices && res.path.isNotBlank()) {
                    if (res.presets.isNotEmpty()) {
                        state.presetsCache[target] = res.presets
                        sfPresetsByPath[res.path] = res.presets
                    }
                    hasMultiplePresets = res.presets.size > 1
                    val chosenPresetName = res.presets.firstOrNull()
                        ?: res.label.substringAfterLast("/").substringBeforeLast(".")
                    updateLayerImmediate(target, persistNow = true) {
                        it.copy(
                            sfPath = res.path,
                            sfLabel = res.label,
                            presetIndex = 0,
                            presetName = chosenPresetName,
                            enabled = true
                        )
                    }
                }
                isImportingSf = false
                if (uris.size == 1 && res.ok && hasMultiplePresets) {
                    state.selectedSfGroup = res.label
                    state.insideSfPresets = true
                    startSelectorInsideGroup = true
                } else {
                    state.insideSfPresets = false
                    startSelectorInsideGroup = false
                }
                state.dialog = "pick_sf"
            }
        } else {
            isImportingSf = false
            sfLoadingActive = false
            startSelectorInsideGroup = false
            state.dialog = "pick_sf"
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
            TmTopBar(
                currentTab = if (state.tab == 7) 7 else 0,
                onSelectTab = { i ->
                    if (i == 7) openSettings(state.configSection) else state.tab = 0
                },
                onSave = {
                    saveAll()
                    Toast.makeText(ctx, "Salvo!", Toast.LENGTH_SHORT).show()
                },
                onPanic = { execControl("panic") }
            )

            if (sfLoadingActive) {
                SfLoadingBanner(
                    statusText = sfLoadingText.ifBlank { "CARREGANDO TIMBRES..." },
                    progress01 = sfLoadingProgress
                )
            }

            val pendingUpdate = remoteUpdate
            if (pendingUpdate != null && pendingUpdate.versionCode > localVersionCode && !updateDismissed) {
                TmUpdateBanner(
                    update = pendingUpdate,
                    onUpdateClick = ::openUpdateUrl,
                    onDismiss = { updateDismissed = true }
                )
            }

            state.disconnectMsg?.let { msg ->
                TmDisconnectBanner(
                    message = msg,
                    onDismiss = { state.disconnectMsg = null }
                )
            }

            when (state.tab) {
                7 -> {
                    ConfigTab(
                        configSection = state.configSection,
                        onOpenSection = ::openSettings,
                        activeProf = state.activeProf,
                        lastMidiSignal = state.lastMidiSignal,
                        autoMidi = state.autoMidi,
                        onToggleAutoMidi = { enabled ->
                            state.autoMidi = enabled
                            onSelectAudioDevice(state.audioId, state.bufferBursts, state.autoMidi, state.concurrent)
                        },
                        profileNames = state.profiles.keys.sorted(),
                        onSwitchProfile = { name ->
                            switchProfile(name, false)
                            saveAll()
                        },
                        newName = state.newName,
                        onNewNameChange = { state.newName = it },
                        onCreateProfile = { name ->
                            switchProfile(name, true)
                            state.newName = ""
                            saveAll()
                        },
                        midiDevices = midiDevices,
                        activeMidiIds = activeMidiIds,
                        onToggleMidiDevice = onToggleMidiDevice,
                        onRefreshMidi = { onRefreshMidi() },
                        onOpenBackup = {
                            state.backupText = onExportBackupJson(
                                state.profiles.mapValues { it.value.toMap() },
                                state.activeProf,
                                state.scenes.toMap(),
                                activeScene
                            )
                            state.dialog = "backup"
                        },
                        activeScene = activeScene,
                        orient = state.orient,
                        onSelectOrientation = { mode ->
                            state.orient = mode
                            onSelectOrientationMode(mode)
                        },
                        onSaveScene = { name ->
                            state.scenes[name] = state.layers.toList()
                            activeScene = name
                            state.newName = ""
                            saveAll()
                        },
                        sceneNames = state.scenes.keys.toList().sorted(),
                        onApplySceneAndReturn = { s ->
                            applyScene(s)
                            state.tab = 0
                        },
                        chords = state.chords,
                        onChordsChange = { state.chords = it },
                        onSaveChords = {
                            onSaveChords(state.chords)
                            Toast.makeText(ctx, "Cifras salvas!", Toast.LENGTH_SHORT).show()
                        },
                        ytQuery = state.ytQuery,
                        onYtQueryChange = { state.ytQuery = it },
                        onSearchWeb = { query ->
                            state.webQuery = query
                            state.searchUrl = "https://www.google.com/search?q=${Uri.encode(query.ifBlank { "cifra teclado" })}"
                            state.tab = 0
                        },
                        onSearchYouTube = { query ->
                            state.ytUrl = "https://m.youtube.com/results?search_query=${Uri.encode(query.ifBlank { "tutorial teclado" })}"
                            state.tab = 0
                        },
                        latencyMs = state.latencyMs,
                        bufferBursts = state.bufferBursts,
                        onSelectBufferBursts = { bursts ->
                            state.bufferBursts = bursts
                            onSelectAudioDevice(state.audioId, bursts, state.autoMidi, state.concurrent)
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        masterVol = state.masterVol,
                        muted = state.muted,
                        onMasterVolChange = { v ->
                            state.masterVol = v
                            state.muted = v <= 0.01f
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        concurrent = state.concurrent,
                        onToggleConcurrent = { conc ->
                            state.concurrent = conc
                            onSelectAudioDevice(state.audioId, state.bufferBursts, state.autoMidi, state.concurrent)
                        },
                        audioDevices = audioDevices,
                        audioId = state.audioId,
                        onSelectAudioId = { id ->
                            state.audioId = id
                            onSelectAudioDevice(id, state.bufferBursts, state.autoMidi, state.concurrent)
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        onRefreshAudio = {
                            onRefreshAudioDevices()
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        remoteUpdate = remoteUpdate,
                        localVersionCode = localVersionCode,
                        onOpenUpdateUrl = ::openUpdateUrl,
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    FadersTab(
                        layers = state.layers,
                        visibleFaders = state.visibleFaders,
                        onUpdateVisibleFaders = { state.visibleFaders = it },
                        sceneNames = state.scenes.keys.toList(),
                        activeScene = activeScene,
                        onApplyScene = ::applyScene,
                        masterVol = state.masterVol,
                        muted = state.muted,
                        sustain = state.sustain,
                        onToggleSustain = { setSust(!state.sustain) },
                        onMasterVolChange = { v ->
                            state.masterVol = v
                            state.muted = v <= 0.01f
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                        },
                        onMasterVolDone = ::saveAll,
                        onToggleMute = {
                            state.muted = !state.muted
                            onMasterGain(if (state.muted) 0f else state.masterVol)
                            if (state.muted) {
                                playback.stopRhythm()
                                onAllNotesOff()
                            }
                        },
                        midiMap = state.midiMap,
                        pressedNotes = state.pressed,
                        onExecControl = { execControl(it) },
                        onOpenSlotConfig = { idx ->
                            state.slotIdx = idx
                            state.dialog = "slot_config"
                        },
                        onOpenSfSelector = ::openSfSelectorFor,
                        onImportSfForSlot = { target ->
                            state.slotIdx = target.coerceIn(0, state.layers.lastIndex)
                            batchSfPicker.launch(arrayOf("*/*"))
                        },
                        onStartMidiLearn = { id, lbl ->
                            state.learnId = id
                            state.learnLabel = lbl
                            state.dialog = "midi_learn"
                        },
                        onLayerChanged = { updated ->
                            if (updated.index in state.layers.indices) {
                                state.layers[updated.index] = updated
                            }
                            onLayerChanged(updated)
                        },
                        onSaveAll = ::saveAll,
                        onPressNote = ::noteDown,
                        onReleaseNote = ::noteUp,
                        audioDevices = audioDevices,
                        selectedAudioId = state.audioId,
                        bufferBursts = state.bufferBursts,
                        latencyMs = state.latencyMs,
                        onRefreshAudio = {
                            runCatching { onRefreshAudioDevices() }
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        onSelectAudioDevice = { devId, bursts ->
                            state.audioId = devId
                            state.bufferBursts = bursts.coerceIn(1, 6)
                            onSelectAudioDevice(devId, state.bufferBursts, state.autoMidi, state.concurrent)
                            state.latencyMs = runCatching { onGetLatencyMs() }.getOrDefault(0f)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        state.pendingMidi?.let { d ->
            TmPendingMidiDialog(
                device = d,
                onDismiss = { state.pendingMidi = null },
                onConnect = { dev ->
                    state.disconnectMsg = null
                    onToggleMidiDevice(dev, true)
                    switchProfile(dev.name, false)
                    saveAll()
                    state.pendingMidi = null
                },
                onIgnore = { dev ->
                    onToggleMidiDevice(dev, false)
                    state.pendingMidi = null
                }
            )
        }

        if (state.dialog != "pick_sf") {
            TmAppDialogs(
                ctx = ctx,
                dialog = state.dialog,
                slotIdx = state.slotIdx,
                layers = state.layers,
                visibleFaders = state.visibleFaders,
                onUpdateVisibleFaders = { v: Int -> state.visibleFaders = v },
                sfItems = sfItems,
                savedSfList = sfItems,
                presetsCache = state.presetsCache,
                presetCache = state.presetsCache.mapKeys { it.key.toString() }.toMap(),
                previewLayerBackup = state.previewLayerBackup,
                onClearPreviewBackup = { state.previewLayerBackup = null },
                selectedSfGroup = state.selectedSfGroup,
                onSelectSfGroup = { grp: String? -> state.selectedSfGroup = grp },
                insideSfPresets = state.insideSfPresets,
                onSetInsideSfPresets = { inside: Boolean -> state.insideSfPresets = inside },
                onLaunchSfPicker = { batchSfPicker.launch(arrayOf("*/*")) },
                onLoadLayerSfPath = onLoadLayerSfPath,
                onLayerChanged = { updated ->
                    if (updated.index in state.layers.indices) {
                        state.layers[updated.index] = updated
                    }
                    onLayerChanged(updated)
                },
                onSaveAll = ::saveAll,
                masterMeter01 = if (state.muted) 0f else state.masterVol,
                onChangeMasterVol = { v: Float ->
                    state.masterVol = v
                    state.muted = v <= 0.01f
                    onMasterGain(if (state.muted) 0f else state.masterVol)
                },
                onSaveMasterVol = ::saveAll,
                panicAllNotes = { execControl("panic") },
                scenes = state.scenes.toMap(),
                onSaveScene = { name: String ->
                    state.scenes[name] = state.layers.toList()
                    activeScene = name
                    saveAll()
                },
                profiles = state.profiles.mapValues { it.value.toMap() },
                activeProfile = state.activeProf,
                onSelectProfile = { name: String ->
                    switchProfile(name, false)
                    saveAll()
                },
                onCreateProfile = { name: String ->
                    switchProfile(name, true)
                    saveAll()
                },
                learnId = state.learnId,
                learnLabel = state.learnLabel,
                lastMidiSignal = state.lastMidiSignal,
                midiMap = state.midiMap,
                ccInput = state.ccInput,
                onCcInputChange = { cc: String -> state.ccInput = cc },
                onClearLearn = { state.learnId = null },
                backupText = state.backupText,
                onBackupTextChange = { txt: String -> state.backupText = txt },
                onCopyClipboard = onCopyClipboard,
                onPasteClipboard = onPasteClipboard,
                onImportBackupJson = onImportBackupJson,
                onSwitchProfile = { name: String, copy: Boolean -> switchProfile(name, copy) },
                onReplaceProfiles = { newProfs: Map<String, Map<String, String>> ->
                    state.profiles.clear()
                    newProfs.forEach { (k, v) -> state.profiles[k] = v.toMutableMap() }
                },
                onReplaceScenes = { newScenes: Map<String, List<LayerUiState>> ->
                    state.scenes.clear()
                    state.scenes.putAll(newScenes)
                },
                onApplyScene = ::applyScene,
                onPickSfForLayer = { target: Int ->
                    state.slotIdx = target
                    batchSfPicker.launch(arrayOf("*/*"))
                },
                onSelectSfItemForLayer = { idx: Int, item: SavedSfItem ->
                    val lbl = "${item.category}/${item.name}"
                    updateLayerImmediate(idx, persistNow = true) {
                        it.copy(
                            sfPath = item.path,
                            sfLabel = lbl,
                            presetIndex = 0,
                            presetName = item.name.substringBeforeLast("."),
                            enabled = true
                        )
                    }
                    onLoadLayerSfPath(idx, item.path, lbl) { r ->
                        if (r.ok && idx in state.layers.indices) {
                            state.presetsCache[idx] = r.presets
                            if (r.presets.isNotEmpty()) {
                                sfPresetsByPath[item.path] = r.presets
                            }
                            updateLayerImmediate(idx, persistNow = true) {
                                it.copy(
                                    sfPath = item.path,
                                    sfLabel = r.label,
                                    presetIndex = 0,
                                    presetName = r.presets.firstOrNull() ?: item.name.substringBeforeLast("."),
                                    enabled = true
                                )
                            }
                        }
                    }
                },
                onSelectPresetForLayer = { idx: Int, pi: Int, pn: String ->
                    updateLayerImmediate(idx, persistNow = true) {
                        it.copy(presetIndex = pi, presetName = pn, enabled = true)
                    }
                },
                onToggleLayer = { idx: Int, enabled: Boolean ->
                    updateLayerImmediate(idx, persistNow = true) { it.copy(enabled = enabled) }
                    if (!enabled) onAllNotesOff()
                },
                onUpdateLayerRange = { idx: Int, minK: Int, maxK: Int ->
                    updateLayerImmediate(idx, persistNow = true) { it.copy(minKey = minK, maxKey = maxK) }
                },
                onUpdateLayerOctave = { idx: Int, octOffset: Int ->
                    updateLayerImmediate(idx, persistNow = true) { it.copy(octaveOffset = octOffset) }
                },
                onChangeLayerVol = { idx: Int, vol: Float ->
                    updateLayerImmediate(idx, persistNow = false) { it.copy(volume01 = vol) }
                },
                onSaveLayerVol = ::saveAll,
                onCloseDialog = { state.dialog = null }
            )
        } else {
            val activeSlot = state.slotIdx.coerceIn(0, state.layers.lastIndex)
            val currentLayer = state.layers[activeSlot]
            val cachedPresets = state.presetsCache[activeSlot].orEmpty()

            val timbreOptions = remember(activeSlot, cachedPresets, sfItems, sfPresetsByPath.size, currentLayer.sfPath) {
                val combined = mutableListOf<TimbrePresetOption>()
                val seenKeys = mutableSetOf<String>()

                sfItems.forEachIndexed { idx, sf ->
                    val lbl = "${sf.category}/${sf.name}"
                    val presetsForSf = sfPresetsByPath[sf.path]
                        ?.takeIf { it.isNotEmpty() }
                        ?: if (sf.path == currentLayer.sfPath && cachedPresets.isNotEmpty()) cachedPresets else emptyList()

                    if (presetsForSf.isNotEmpty()) {
                        presetsForSf.forEachIndexed { pIdx, pName ->
                            val k = "$lbl#$pIdx#$pName"
                            if (seenKeys.add(k)) {
                                combined.add(
                                    TimbrePresetOption(
                                        presetIndex = pIdx,
                                        presetName = pName,
                                        sfLabel = lbl
                                    )
                                )
                            }
                        }
                    } else {
                        val k = "$lbl#0#${sf.name}"
                        if (seenKeys.add(k)) {
                            combined.add(
                                TimbrePresetOption(
                                    presetIndex = idx,
                                    presetName = sf.name.substringBeforeLast("."),
                                    sfLabel = lbl
                                )
                            )
                        }
                    }
                }

                combined
            }

            TimbreSelectorModal(
                channelIndex = activeSlot,
                currentPresetIndex = currentLayer.presetIndex,
                currentPresetName = currentLayer.presetName,
                currentSfLabel = currentLayer.sfLabel,
                options = timbreOptions,
                isImporting = isImportingSf || sfLoadingActive,
                startInsideGroup = startSelectorInsideGroup,
                onImportSf = {
                    state.slotIdx = activeSlot
                    batchSfPicker.launch(arrayOf("*/*"))
                },
                onPickSfFolder = {
                    state.slotIdx = activeSlot
                    sfFolderPicker.launch(null)
                },
                onRescanSfFolder = {
                    if (sfFolderUriStr.isNotBlank()) {
                        state.slotIdx = activeSlot
                        isImportingSf = true
                        loadLocalSavedSfLibrary(activeSlot, scanFolderNow = true, showBanner = true)
                    } else {
                        state.slotIdx = activeSlot
                        sfFolderPicker.launch(null)
                    }
                },
                onSelectPreset = { chosen ->
                    val matchedSf = sfItems.firstOrNull {
                        "${it.category}/${it.name}" == chosen.sfLabel
                    }
                    val activeLayerNow = state.layers[activeSlot]
                    val sfFileExists = matchedSf?.path?.isNotBlank() == true && File(matchedSf.path).exists()
                    val alreadySameSfLoaded = sfFileExists && activeLayerNow.sfPath == matchedSf!!.path

                    updateLayerImmediate(activeSlot, persistNow = true) {
                        it.copy(
                            sfPath = if (sfFileExists) matchedSf!!.path else it.sfPath,
                            sfLabel = chosen.sfLabel.ifBlank { it.sfLabel },
                            presetIndex = chosen.presetIndex.coerceAtLeast(0),
                            presetName = chosen.presetName.ifBlank { it.presetName },
                            enabled = true
                        )
                    }

                    if (!alreadySameSfLoaded && sfFileExists) {
                        sfLoadingActive = true
                        sfLoadingText = "CARREGANDO TIMBRE: ${chosen.presetName.ifBlank { chosen.sfLabel }}"
                        sfLoadingProgress = 0.5f
                        onLoadLayerSfPath(activeSlot, matchedSf!!.path, chosen.sfLabel) { r ->
                            sfLoadingActive = false
                            sfLoadingText = ""
                            sfLoadingProgress = 0f
                            val targetPresetIdx = if (r.ok && r.presets.indices.contains(chosen.presetIndex)) {
                                chosen.presetIndex
                            } else {
                                0
                            }
                            val targetPresetName = if (r.ok && r.presets.indices.contains(targetPresetIdx)) {
                                r.presets[targetPresetIdx]
                            } else {
                                chosen.presetName
                            }
                            updateLayerImmediate(activeSlot, persistNow = true) {
                                it.copy(
                                    sfPath = matchedSf.path,
                                    sfLabel = if (r.ok) r.label else chosen.sfLabel,
                                    presetIndex = targetPresetIdx,
                                    presetName = targetPresetName,
                                    enabled = true
                                )
                            }
                        }
                    }
                },
                onDismiss = {
                    if (!isImportingSf && !sfLoadingActive) {
                        saveAll()
                        startSelectorInsideGroup = false
                        state.dialog = null
                    }
                }
            )
        }
    }
}
