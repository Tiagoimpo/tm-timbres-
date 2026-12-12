package com.tmtimbres.app.audio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONArray
import org.json.JSONObject

data class ExternalSfFileEntry(
    val displayName: String,
    val uri: Uri
)

object Sf2LibraryManager {

    private const val SF_DIR_NAME = "soundfonts"
    private const val LIBRARY_FILE_NAME = "sf2_timbres_library.json"

    fun getSoundFontsDir(context: Context): File {
        return File(context.filesDir, SF_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    internal fun buildLocalSf2File(context: Context, displayName: String): File {
        val safeName = sanitizeFileName(
            if (displayName.endsWith(".sf2", ignoreCase = true)) displayName else "$displayName.sf2"
        )
        return File(getSoundFontsDir(context), safeName)
    }

    internal fun normalizeLooseName(raw: String): String {
        val noExt = raw.substringBeforeLast('.').lowercase()
        return noExt.replace(Regex("[^a-z0-9]"), "")
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (colIdx >= 0) {
                        name = cursor.getString(colIdx)
                    }
                }
            }
        }
        val raw = name?.trim().orEmpty().ifBlank {
            uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "soundfont.sf2"
        }
        return if (raw.endsWith(".sf2", ignoreCase = true)) raw else "$raw.sf2"
    }

    fun copyUriToLocalSf2(context: Context, uri: Uri, displayName: String): File? {
        val outFile = buildLocalSf2File(context, displayName)
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                writeStreamToFile(input, outFile)
            } ?: return null
        }.getOrNull()
    }

    fun listSf2FilesFromFolder(context: Context, treeUri: Uri): List<ExternalSfFileEntry> {
        val docId = runCatching {
            android.provider.DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return emptyList()

        val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val results = mutableListOf<ExternalSfFileEntry>()

        runCatching {
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val childId = if (idCol >= 0) cursor.getString(idCol) else null ?: continue
                    val childName = if (nameCol >= 0) cursor.getString(nameCol) else null ?: childId
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    val childUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) {
                        results.addAll(listSf2FilesFromFolder(context, childUri))
                    } else if (childName.endsWith(".sf2", ignoreCase = true)) {
                        results.add(ExternalSfFileEntry(displayName = childName, uri = childUri))
                    }
                }
            }
        }
        return results
    }

    fun parseSf2Presets(context: Context, entry: ExternalSfFileEntry): List<TimbrePresetOption> {
        val localFile = buildLocalSf2File(context, entry.displayName)
        if (!localFile.exists() || localFile.length() <= 0L) {
            runCatching {
                context.contentResolver.openInputStream(entry.uri)?.use { input ->
                    writeStreamToFile(input, localFile)
                }
            }
        }

        val parsedFromFile: List<TimbrePresetOption> = if (localFile.exists() && localFile.length() > 0L) {
            readPresetsFromSf2File(localFile, entry.displayName)
        } else {
            runCatching<List<TimbrePresetOption>> {
                context.contentResolver.openInputStream(entry.uri)?.use { stream ->
                    readPresetsFromStream(stream, entry.displayName)
                } ?: emptyList()
            }.getOrDefault(emptyList())
        }

        if (parsedFromFile.isNotEmpty()) {
            return parsedFromFile
        }

        val fallbackName = entry.displayName.substringBeforeLast('.').ifBlank { "Timbre SF2" }
        return listOf(
            TimbrePresetOption(
                presetIndex = 0,
                presetName = fallbackName,
                sfLabel = entry.displayName
            )
        )
    }

    private fun readPresetsFromSf2File(file: File, sfLabel: String): List<TimbrePresetOption> {
        return runCatching<List<TimbrePresetOption>> {
            FileInputStream(file).use { fis ->
                readPresetsFromStream(fis, sfLabel)
            }
        }.getOrDefault(emptyList())
    }

    private fun readPresetsFromStream(input: InputStream, sfLabel: String): List<TimbrePresetOption> {
        val bytes = input.readBytes()
        if (bytes.size < 12) return emptyList()

        val riffId = String(bytes, 0, 4, Charsets.US_ASCII)
        val formType = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riffId != "RIFF" || formType != "sfbk") return emptyList()

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        val limit = bytes.size

        while (offset + 8 <= limit) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(offset + 4).toLong() and 0xFFFFFFFFL
            val dataStart = offset + 8
            val paddedSize = chunkSize + (chunkSize and 1L)
            val nextOffset = (dataStart.toLong() + paddedSize).coerceAtMost(limit.toLong()).toInt()

            if (chunkId == "LIST" && dataStart + 4 <= limit) {
                val listType = String(bytes, dataStart, 4, Charsets.US_ASCII)
                if (listType == "pdta") {
                    val subStart = dataStart + 4
                    val presets = parsePhdrFromPdta(bytes, buf, subStart, nextOffset, sfLabel)
                    if (presets.isNotEmpty()) {
                        return presets
                    }
                }
            }

            if (nextOffset <= offset) break
            offset = nextOffset
        }
        return emptyList()
    }

    private fun parsePhdrFromPdta(
        bytes: ByteArray,
        buf: ByteBuffer,
        start: Int,
        end: Int,
        sfLabel: String
    ): List<TimbrePresetOption> {
        var pos = start
        while (pos + 8 <= end) {
            val subId = String(bytes, pos, 4, Charsets.US_ASCII)
            val subSize = buf.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val subDataStart = pos + 8
            val padded = subSize + (subSize and 1L)
            val subNext = (subDataStart.toLong() + padded).coerceAtMost(end.toLong()).toInt()

            if (subId == "phdr") {
                val recordSize = 38
                val totalRecords = ((subNext - subDataStart) / recordSize).coerceAtLeast(0)
                if (totalRecords <= 1) return emptyList()

                val list = mutableListOf<TimbrePresetOption>()
                val usableCount = totalRecords - 1
                for (i in 0 until usableCount) {
                    val recOffset = subDataStart + (i * recordSize)
                    if (recOffset + 24 > subNext) break

                    val rawNameBytes = bytes.copyOfRange(recOffset, recOffset + 20)
                    val nullIdx = rawNameBytes.indexOf(0.toByte()).let { if (it < 0) 20 else it }
                    val cleanName = String(rawNameBytes, 0, nullIdx, Charsets.ISO_8859_1)
                        .trim()
                        .ifBlank { "Preset ${i + 1}" }

                    val presetNum = buf.getShort(recOffset + 20).toInt() and 0xFFFF
                    val bankNum = buf.getShort(recOffset + 22).toInt() and 0xFFFF

                    val displayPresetName = if (bankNum > 0) {
                        "$cleanName (B$bankNum:P$presetNum)"
                    } else {
                        cleanName
                    }

                    list.add(
                        TimbrePresetOption(
                            presetIndex = i,
                            presetName = displayPresetName,
                            sfLabel = sfLabel
                        )
                    )
                }
                return list
            }

            if (subNext <= pos) break
            pos = subNext
        }
        return emptyList()
    }

    fun saveLibraryToDisk(context: Context, options: List<TimbrePresetOption>) {
        val arr = JSONArray()
        options.forEach { opt ->
            val obj = JSONObject().apply {
                put("presetIndex", opt.presetIndex)
                put("presetName", opt.presetName)
                put("sfLabel", opt.sfLabel)
            }
            arr.put(obj)
        }
        val target = File(context.filesDir, LIBRARY_FILE_NAME)
        target.writeText(arr.toString(), Charsets.UTF_8)
    }

    fun loadLibraryFromDisk(context: Context): List<TimbrePresetOption> {
        val target = File(context.filesDir, LIBRARY_FILE_NAME)
        if (!target.exists() || !target.isFile) return emptyList()
        return runCatching<List<TimbrePresetOption>> {
            val content = target.readText(Charsets.UTF_8)
            val arr = JSONArray(content)
            val result = mutableListOf<TimbrePresetOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val presetIndex = obj.optInt("presetIndex", 0)
                val presetName = obj.optString("presetName", "").trim()
                val sfLabel = obj.optString("sfLabel", "").trim()
                if (presetName.isNotEmpty() && sfLabel.isNotEmpty()) {
                    result.add(
                        TimbrePresetOption(
                            presetIndex = presetIndex,
                            presetName = presetName,
                            sfLabel = sfLabel
                        )
                    )
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun writeStreamToFile(input: InputStream, outFile: File): File? {
        val tmpFile = File(outFile.parentFile, "${outFile.name}.part")
        FileOutputStream(tmpFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
        }
        if (!tmpFile.exists() || tmpFile.length() <= 0L) {
            tmpFile.delete()
            return null
        }
        if (outFile.exists()) {
            outFile.delete()
        }
        return if (tmpFile.renameTo(outFile)) outFile else tmpFile
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "soundfont.sf2" }
    }
}
