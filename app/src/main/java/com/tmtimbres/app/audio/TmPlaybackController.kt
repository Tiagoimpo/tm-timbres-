package com.tmtimbres.app.audio

import android.content.Context
import android.net.Uri
import com.tmtimbres.app.model.LayerUiState
import java.io.File

class TmPlaybackController(
    private val context: Context,
    private val audioEngine: AudioEngineBridge
) {
    fun resolveExternalSfEntry(
        label: String,
        uriOverride: Uri?,
        cachedUriByLabel: MutableMap<String, Uri>,
        folderUriString: String?
    ): ExternalSfFileEntry? {
        if (uriOverride != null) {
            return ExternalSfFileEntry(displayName = label, uri = uriOverride)
        }
        val cachedUri = cachedUriByLabel[label]
        if (cachedUri != null) {
            return ExternalSfFileEntry(displayName = label, uri = cachedUri)
        }
        val targetNorm = Sf2LibraryManager.normalizeLooseName(label)
        val cachedLoose = cachedUriByLabel.entries.firstOrNull { (k, _) ->
            val kNorm = Sf2LibraryManager.normalizeLooseName(k)
            kNorm.isNotBlank() && (kNorm == targetNorm || kNorm.contains(targetNorm) || targetNorm.contains(kNorm))
        }
        if (cachedLoose != null) {
            return ExternalSfFileEntry(displayName = cachedLoose.key, uri = cachedLoose.value)
        }

        if (!folderUriString.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(folderUriString) }.getOrNull()
            if (treeUri != null) {
                val files = Sf2LibraryManager.listSf2FilesFromFolder(context, treeUri)
                files.forEach { cachedUriByLabel[it.displayName] = it.uri }
                val matched = files.firstOrNull { entry ->
                    entry.displayName.equals(label, ignoreCase = true) ||
                        entry.displayName.substringBeforeLast(".").equals(label.substringBeforeLast("."), ignoreCase = true) ||
                        (targetNorm.isNotBlank() && Sf2LibraryManager.normalizeLooseName(entry.displayName).let { n ->
                            n == targetNorm || n.contains(targetNorm) || targetNorm.contains(n)
                        })
                }
                if (matched != null) {
                    return matched
                }
            }
        }
        return null
    }

    fun loadLayerWithAutoRecovery(
        layer: LayerUiState,
        uriOverride: Uri?,
        cachedUriByLabel: MutableMap<String, Uri>,
        folderUriString: String?
    ): Pair<Boolean, File?> {
        val label = layer.sfLabel.trim()
        val expectedLocal = if (label.isNotBlank()) Sf2LibraryManager.buildLocalSf2File(context, label) else null

        var localFile: File? = when {
            layer.sfPath.isNotBlank() &&
                File(layer.sfPath).isFile &&
                File(layer.sfPath).length() > 0L &&
                (expectedLocal == null || File(layer.sfPath).name.equals(expectedLocal.name, ignoreCase = true)) ->
                File(layer.sfPath)
            expectedLocal != null && expectedLocal.isFile && expectedLocal.length() > 0L ->
                expectedLocal
            else -> null
        }

        var loadedOk = false
        if (localFile != null && localFile.isFile && localFile.length() > 0L) {
            loadedOk = audioEngine.loadLayerSoundFont(layer.index, localFile.absolutePath)
        }

        if (!loadedOk && label.isNotBlank()) {
            val resolved = resolveExternalSfEntry(label, uriOverride, cachedUriByLabel, folderUriString)
            if (resolved != null) {
                cachedUriByLabel[label] = resolved.uri
                cachedUriByLabel[resolved.displayName] = resolved.uri
                val copied = Sf2LibraryManager.copyUriToLocalSf2(context, resolved.uri, label)
                    ?: Sf2LibraryManager.copyUriToLocalSf2(context, resolved.uri, resolved.displayName)
                if (copied != null && copied.isFile && copied.length() > 0L) {
                    localFile = copied
                    loadedOk = audioEngine.loadLayerSoundFont(layer.index, copied.absolutePath)
                }
            }
        }

        return loadedOk to localFile
    }

    fun applyLayerFxAndConfig(layer: LayerUiState) {
        audioEngine.setLayerConfig(layer)
        audioEngine.setLayerToneFx(
            layerIndex = layer.index,
            pan = layer.pan,
            brightness01 = layer.brightness01,
            bass01 = layer.bass01,
            mid01 = layer.mid01,
            treble01 = layer.treble01,
            reverb01 = layer.reverb01
        )
    }

    fun playNoteOnLayers(layers: List<LayerUiState>, note: Int, velocity: Float, muted: Boolean) {
        if (muted) return
        if (!audioEngine.isAudioRunning) {
            audioEngine.startAudio()
        }
        val safeVel = velocity.coerceIn(0f, 1f)
        layers.forEach { layer ->
            val hasSource = layer.sfLabel.isNotBlank() || layer.sfPath.isNotBlank()
            if (layer.enabled && hasSource && note in layer.minKey..layer.maxKey) {
                val transposedKey = (note + layer.octaveOffset * 12).coerceIn(0, 127)
                audioEngine.noteOn(layer.index, transposedKey, safeVel)
            }
        }
    }

    fun releaseNoteOnLayers(layerCount: Int, note: Int) {
        for (i in 0 until layerCount) {
            audioEngine.noteOff(i, note)
        }
    }
}
