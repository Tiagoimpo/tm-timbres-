package com.tmtimbres.app.audio

import android.content.Context
import android.net.Uri
import com.tmtimbres.app.model.LayerUiState
import java.io.File
import java.io.FileOutputStream

class TmPlaybackController(
    private val context: Context,
    private val audioEngine: AudioEngineBridge
) {

    fun resolveLocalSf2File(
        layer: LayerUiState,
        uriOverride: Uri? = null,
        cachedUriByLabel: Map<String, Uri> = emptyMap(),
        folderUriString: String? = null
    ): File? {
        val label = layer.sfLabel.trim()
        val explicitPath = layer.sfPath.trim()

        if (explicitPath.isNotBlank()) {
            val f = File(explicitPath)
            if (f.exists() && f.isFile && f.length() > 0L) {
                return f
            }
        }

        if (label.isNotBlank()) {
            val directLocal = Sf2LibraryManager.buildLocalSf2File(context, label)
            if (directLocal.exists() && directLocal.isFile && directLocal.length() > 0L) {
                return directLocal
            }

            val sfDir = Sf2LibraryManager.getSoundFontsDir(context)
            val targetNorm = Sf2LibraryManager.normalizeLooseName(label)
            val matchedFile = sfDir.listFiles { file ->
                file.isFile && file.name.endsWith(".sf2", ignoreCase = true) && file.length() > 0L
            }.orEmpty().firstOrNull { file ->
                file.name.equals(label, ignoreCase = true) ||
                    (targetNorm.isNotEmpty() && Sf2LibraryManager.normalizeLooseName(file.name) == targetNorm)
            }
            if (matchedFile != null) {
                return matchedFile
            }
        }

        val resolvedUri = uriOverride ?: if (label.isNotBlank()) cachedUriByLabel[label] else null
        if (resolvedUri != null) {
            val fileName = if (label.isNotBlank()) {
                label
            } else {
                Sf2LibraryManager.queryDisplayName(context, resolvedUri)
            }
            val targetFile = Sf2LibraryManager.buildLocalSf2File(context, fileName)
            val copied = copyUriDirectly(resolvedUri, targetFile)
            if (copied != null && copied.exists() && copied.length() > 0L) {
                return copied
            }
        }

        if (!folderUriString.isNullOrBlank() && label.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(folderUriString) }.getOrNull()
            if (treeUri != null) {
                val targetNorm = Sf2LibraryManager.normalizeLooseName(label)
                val entries = runCatching {
                    Sf2LibraryManager.listSf2FilesFromFolder(context, treeUri)
                }.getOrDefault(emptyList())
                val matchedEntry = entries.firstOrNull { entry ->
                    entry.displayName.equals(label, ignoreCase = true) ||
                        (targetNorm.isNotEmpty() && Sf2LibraryManager.normalizeLooseName(entry.displayName) == targetNorm)
                }
                if (matchedEntry != null) {
                    val targetFile = Sf2LibraryManager.buildLocalSf2File(context, matchedEntry.displayName)
                    val copied = copyUriDirectly(matchedEntry.uri, targetFile)
                    if (copied != null && copied.exists() && copied.length() > 0L) {
                        return copied
                    }
                }
            }
        }

        return null
    }

    private fun copyUriDirectly(uri: Uri, targetFile: File): File? {
        return runCatching {
            Sf2LibraryManager.getSoundFontsDir(context)
            val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            } ?: return null

            if (!tmp.exists() || tmp.length() <= 0L) {
                tmp.delete()
                return null
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (tmp.renameTo(targetFile)) targetFile else tmp
        }.getOrNull()
    }

    fun loadLayerWithAutoRecovery(
        layer: LayerUiState,
        uriOverride: Uri? = null,
        cachedUriByLabel: Map<String, Uri> = emptyMap(),
        folderUriString: String? = null
    ): Pair<Boolean, File?> {
        val localFile = resolveLocalSf2File(
            layer = layer,
            uriOverride = uriOverride,
            cachedUriByLabel = cachedUriByLabel,
            folderUriString = folderUriString
        ) ?: return false to null

        val loaded = runCatching {
            audioEngine.loadLayerSoundFont(
                layerIndex = layer.index,
                path = localFile.absolutePath
            )
        }.getOrDefault(false)

        if (loaded) {
            applyLayerFxAndConfig(layer.copy(sfPath = localFile.absolutePath))
        }
        return loaded to localFile
    }

    fun applyLayerFxAndConfig(layer: LayerUiState) {
        runCatching {
            audioEngine.setLayerConfig(
                layerIndex = layer.index,
                enabled = layer.enabled,
                presetIndex = layer.presetIndex.coerceAtLeast(0),
                minKey = layer.minKey.coerceIn(0, 127),
                maxKey = layer.maxKey.coerceIn(0, 127),
                octaveOffset = layer.octaveOffset.coerceIn(-4, 4),
                volume01 = layer.volume01.coerceIn(0f, 1f)
            )
        }
        runCatching {
            audioEngine.setLayerToneFx(
                layerIndex = layer.index,
                pan = layer.pan.coerceIn(-1f, 1f),
                brightness01 = layer.brightness01.coerceIn(0f, 1f),
                bass01 = layer.bass01.coerceIn(0f, 1f),
                mid01 = layer.mid01.coerceIn(0f, 1f),
                treble01 = layer.treble01.coerceIn(0f, 1f),
                reverb01 = layer.reverb01.coerceIn(0f, 1f)
            )
        }
    }

    fun playNoteOnLayers(
        layers: List<LayerUiState>,
        note: Int,
        velocity: Float,
        muted: Boolean
    ) {
        if (muted) return
        val safeKey = note.coerceIn(0, 127)
        val vel = velocity.coerceIn(0.05f, 1f)
        val hasActiveLayer = layers.any { layer ->
            val low = layer.minKey.coerceIn(0, 127)
            val high = layer.maxKey.coerceIn(low, 127)
            layer.enabled && layer.volume01 > 0.001f && safeKey in low..high
        }
        if (!hasActiveLayer) return

        runCatching {
            audioEngine.noteOn(
                note = safeKey,
                velocity = vel
            )
        }
    }

    fun releaseNoteOnLayers(layerCount: Int, note: Int) {
        val safeKey = note.coerceIn(0, 127)
        runCatching {
            audioEngine.noteOff(note = safeKey)
        }
    }
}
