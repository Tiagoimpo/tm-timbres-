package com.tmtimbres.app.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

data class ExternalSfFileEntry(
    val displayName: String,
    val uri: Uri,
    val localPath: String = ""
)

object Sf2LibraryManager {

    private const val MAX_TREE_FOLDERS = 250
    private const val MAX_TREE_FILES = 2000

    fun normalizeLooseName(input: String): String {
        val noExt = input.substringBeforeLast(".").trim()
        val decomposed = Normalizer.normalize(noExt, Normalizer.Form.NFD)
        val withoutMarks = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutMarks.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    fun getLibraryJsonFile(context: Context): File {
        return File(context.filesDir, "saved_timbres_library.json")
    }

    fun saveLibraryToDisk(
        context: Context,
        options: List<TimbrePresetOption>,
        pathByLabel: Map<String, String> = emptyMap()
    ) {
        runCatching {
            val arr = JSONArray()
            options.forEach { opt ->
                val resolvedPath = pathByLabel[opt.sfLabel]
                    ?: buildLocalSf2File(context, opt.sfLabel)?.takeIf { it.isFile && it.length() > 0L }?.absolutePath
                    ?: ""
                val obj = JSONObject()
                obj.put("presetIndex", opt.presetIndex)
                obj.put("presetName", opt.presetName)
                obj.put("sfLabel", opt.sfLabel)
                obj.put("internalPath", resolvedPath)
                arr.put(obj)
            }
            val root = JSONObject()
            root.put("items", arr)
            getLibraryJsonFile(context).writeText(root.toString(), Charsets.UTF_8)
        }
    }

    fun loadLibraryFromDisk(
        context: Context,
        onResolvedPaths: ((Map<String, String>) -> Unit)? = null
    ): List<TimbrePresetOption> {
        return runCatching {
            val file = getLibraryJsonFile(context)
            if (!file.isFile || file.length() <= 0L) return@runCatching emptyList()
            val text = file.readText(Charsets.UTF_8)
            val root = JSONObject(text)
            val arr = root.optJSONArray("items") ?: return@runCatching emptyList()
            val list = mutableListOf<TimbrePresetOption>()
            val resolvedPaths = mutableMapOf<String, String>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val presetIndex = obj.optInt("presetIndex", 0)
                val presetName = obj.optString("presetName", "").trim()
                val sfLabel = obj.optString("sfLabel", "").trim()
                val savedInternalPath = obj.optString("internalPath", "").trim()

                if (sfLabel.isNotBlank()) {
                    val localCandidate = savedInternalPath.takeIf { it.isNotBlank() }?.let { File(it) }
                        ?.takeIf { it.isFile && it.length() > 0L }
                        ?: buildLocalSf2File(context, sfLabel)?.takeIf { it.isFile && it.length() > 0L }

                    if (localCandidate != null) {
                        resolvedPaths[sfLabel] = localCandidate.absolutePath
                    }

                    list.add(
                        TimbrePresetOption(
                            presetIndex = presetIndex,
                            presetName = presetName.ifBlank { sfLabel.substringBeforeLast(".") },
                            sfLabel = sfLabel
                        )
                    )
                }
            }
            if (resolvedPaths.isNotEmpty()) {
                onResolvedPaths?.invoke(resolvedPaths)
            }
            list
        }.getOrElse { emptyList() }
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: (uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Timbre.sf2")
    }

    private fun readInt32LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun InputStream.readNBytesCompat(buffer: ByteArray, off: Int, len: Int): Int {
        var total = 0
        while (total < len) {
            val count = read(buffer, off + total, len - total)
            if (count <= 0) break
            total += count
        }
        return total
    }

    private fun InputStream.skipFullyCompat(bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val buf = ByteArray(minOf(remaining, 8192L).toInt())
                val read = read(buf)
                if (read <= 0) break
                remaining -= read.toLong()
            }
        }
    }

    private fun extractPresetNamesFromStream(input: InputStream): List<String> {
        val header12 = ByteArray(12)
        if (input.readNBytesCompat(header12, 0, 12) < 12) return emptyList()

        val presetNames = mutableListOf<String>()
        val chunkHeader = ByteArray(8)

        while (input.readNBytesCompat(chunkHeader, 0, 8) == 8) {
            val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
            val chunkSize = readInt32LE(chunkHeader, 4)
            if (chunkSize < 0) break

            val paddedSize = chunkSize.toLong() + (chunkSize % 2)
            if (chunkId == "LIST" && chunkSize >= 4) {
                val listTypeBytes = ByteArray(4)
                if (input.readNBytesCompat(listTypeBytes, 0, 4) < 4) break
                val listType = String(listTypeBytes, 0, 4, Charsets.US_ASCII)
                var remainingInList = chunkSize.toLong() - 4L

                if (listType == "pdta") {
                    while (remainingInList >= 8L) {
                        val subHeader = ByteArray(8)
                        if (input.readNBytesCompat(subHeader, 0, 8) < 8) {
                            remainingInList = 0L
                            break
                        }
                        remainingInList -= 8L
                        val subId = String(subHeader, 0, 4, Charsets.US_ASCII)
                        val subSize = readInt32LE(subHeader, 4)
                        if (subSize < 0) {
                            remainingInList = 0L
                            break
                        }
                        val subPadded = subSize.toLong() + (subSize % 2)

                        if (subId == "PHDR" && subSize >= 38) {
                            val phdrBytes = ByteArray(subSize)
                            val readPhdr = input.readNBytesCompat(phdrBytes, 0, subSize)
                            val count = readPhdr / 38
                            for (i in 0 until count) {
                                val recStart = i * 38
                                val zeroIdx = (0 until 20).firstOrNull { phdrBytes[recStart + it] == 0.toByte() } ?: 20
                                val presetName = String(phdrBytes, recStart, zeroIdx, Charsets.ISO_8859_1).trim()
                                if (presetName.isNotBlank() && presetName != "EOP") {
                                    presetNames.add(presetName)
                                }
                            }
                            val leftToSkip = subPadded - readPhdr.toLong()
                            if (leftToSkip > 0L) {
                                input.skipFullyCompat(leftToSkip)
                            }
                        } else {
                            input.skipFullyCompat(subPadded)
                        }
                        remainingInList -= subPadded
                    }
                    if (remainingInList > 0L) {
                        input.skipFullyCompat(remainingInList)
                    }
                    break
                } else {
                    input.skipFullyCompat(remainingInList + (chunkSize % 2))
                }
            } else {
                input.skipFullyCompat(paddedSize)
            }
        }

        return presetNames
    }

    fun parseSf2Presets(context: Context, entry: ExternalSfFileEntry): List<TimbrePresetOption> {
        val fallbackName = entry.displayName.substringBeforeLast(".").ifBlank { entry.displayName }
        val fallbackOption = listOf(
            TimbrePresetOption(
                presetIndex = 0,
                presetName = fallbackName,
                sfLabel = entry.displayName
            )
        )

        return runCatching {
            val localFile = entry.localPath.takeIf { it.isNotBlank() }?.let { File(it) }
                ?.takeIf { it.isFile && it.length() > 0L }
                ?: buildLocalSf2File(context, entry.displayName)?.takeIf { it.isFile && it.length() > 0L }

            val presetNames = if (localFile != null) {
                FileInputStream(localFile).use { extractPresetNamesFromStream(it) }
            } else {
                context.contentResolver.openInputStream(entry.uri)?.use { extractPresetNamesFromStream(it) }
                    ?: emptyList()
            }

            if (presetNames.isNotEmpty()) {
                presetNames.mapIndexed { index, pName ->
                    TimbrePresetOption(
                        presetIndex = index,
                        presetName = pName,
                        sfLabel = entry.displayName
                    )
                }
            } else {
                fallbackOption
            }
        }.getOrElse {
            fallbackOption
        }
    }

    fun listSf2FilesFromFolder(context: Context, treeUri: Uri): List<ExternalSfFileEntry> {
        val result = mutableListOf<ExternalSfFileEntry>()
        val visitedDocs = mutableSetOf<String>()
        var foldersScanned = 0

        runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val queue = ArrayDeque<String>().apply { add(rootDocId) }

            while (queue.isNotEmpty() && foldersScanned < MAX_TREE_FOLDERS && result.size < MAX_TREE_FILES) {
                val currentDocId = queue.removeFirst()
                if (!visitedDocs.add(currentDocId)) continue
                foldersScanned++

                val childrenUri = runCatching {
                    DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
                }.getOrNull() ?: continue

                runCatching {
                    context.contentResolver.query(
                        childrenUri,
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                        while (cursor.moveToNext() && result.size < MAX_TREE_FILES) {
                            val childDocId = if (idCol >= 0) cursor.getString(idCol) else null ?: continue
                            val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                            val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                if (!visitedDocs.contains(childDocId)) {
                                    queue.add(childDocId)
                                }
                            } else if (name.endsWith(".sf2", ignoreCase = true)) {
                                val itemUri = runCatching {
                                    DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                                }.getOrNull()
                                if (itemUri != null) {
                                    val existingLocal = buildLocalSf2File(context, name)
                                        ?.takeIf { it.isFile && it.length() > 0L }
                                        ?.absolutePath
                                        .orEmpty()
                                    result.add(
                                        ExternalSfFileEntry(
                                            displayName = name,
                                            uri = itemUri,
                                            localPath = existingLocal
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        return result.sortedBy { it.displayName.lowercase() }
    }

    fun buildLocalSf2File(context: Context, displayName: String): File? {
        val baseName = File(displayName.trim()).name
        val cleaned = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return null
        val fileName = if (cleaned.endsWith(".sf2", ignoreCase = true)) cleaned else "$cleaned.sf2"
        val dir = File(context.filesDir, "sf2_library").apply { mkdirs() }
        val target = File(dir, fileName)
        val dirCanonical = dir.canonicalPath + File.separator
        return if (target.canonicalPath.startsWith(dirCanonical)) target else null
    }

    fun copyUriToLocalSf2(context: Context, uri: Uri, displayName: String): File? {
        return runCatching {
            val targetFile = buildLocalSf2File(context, displayName) ?: return@runCatching null
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            if (targetFile.isFile && targetFile.length() > 0L) targetFile else null
        }.getOrNull()
    }
}
