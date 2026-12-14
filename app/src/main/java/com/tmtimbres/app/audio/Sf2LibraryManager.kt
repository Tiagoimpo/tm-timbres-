package com.tmtimbres.app.audio

import com.tmtimbres.app.ui.instrument.TimbrePresetOption

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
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
        val normalized = displayName.replace("\\", "/").trim()
        val withExt = if (normalized.endsWith(".sf2", ignoreCase = true)) {
            normalized
        } else {
            "$normalized.sf2"
        }
        val segments = withExt.split("/")
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .map { sanitizeFileName(it) }

        val baseDir = getSoundFontsDir(context)
        if (segments.size <= 1) {
            val fileName = segments.firstOrNull() ?: "soundfont.sf2"
            return File(baseDir, fileName)
        }

        val subDirs = segments.dropLast(1)
        val fileName = segments.last()
        var currentDir = baseDir
        subDirs.forEach { folder ->
            currentDir = File(currentDir, folder)
        }
        if (!currentDir.exists()) {
            currentDir.mkdirs()
        }
        return File(currentDir, fileName)
    }

    internal fun normalizeLooseName(raw: String): String {
        val baseName = raw.replace("\\", "/").substringAfterLast('/')
        val noExt = baseName.substringBeforeLast('.').lowercase()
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
        val rootDocId = runCatching {
            DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<ExternalSfFileEntry>()
        collectSf2Recursively(
            context = context,
            treeUri = treeUri,
            parentDocId = rootDocId,
            prefixPath = "",
            results = results
        )
        return results
    }

    private fun collectSf2Recursively(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        prefixPath: String,
        results: MutableList<ExternalSfFileEntry>
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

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

                while (cursor.moveToNext()) {
                    val childId = if (idCol >= 0) cursor.getString(idCol) else null ?: continue
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol) else null
                        ?: childId.substringAfterLast('/').substringAfterLast(':')
                    val cleanSegment = sanitizeFileName(rawName)
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    val nextRelPath = if (prefixPath.isBlank()) {
                        cleanSegment
                    } else {
                        "$prefixPath/$cleanSegment"
                    }

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        collectSf2Recursively(
                            context = context,
                            treeUri = treeUri,
                            parentDocId = childId,
                            prefixPath = nextRelPath,
                            results = results
                        )
                    } else if (rawName.endsWith(".sf2", ignoreCase = true)) {
                        results.add(
                            ExternalSfFileEntry(
                                displayName = nextRelPath,
                                uri = childUri
                            )
                        )
                    }
                }
            }
        }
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
            emptyList()
        }

        val parsedFromUri: List<TimbrePresetOption> = if (parsedFromFile.isEmpty()) {
            runCatching<List<TimbrePresetOption>> {
                context.contentResolver.openInputStream(entry.uri)?.use { stream ->
                    readPresetsFromStream(stream, entry.displayName)
                } ?: emptyList()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val bestParsed = if (parsedFromFile.size >= parsedFromUri.size) parsedFromFile else parsedFromUri
        if (bestParsed.isNotEmpty()) {
            return bestParsed
        }

        val fallbackName = entry.displayName
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .ifBlank { "Timbre SF2" }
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
            RandomAccessFile(file, "r").use { raf ->
                val fileLen = raf.length()
                if (fileLen < 16L) return emptyList()

                val header = ByteArray(12)
                raf.readFully(header)
                val riffId = ascii4(header, 0)
                val formType = ascii4(header, 8)
                if (!riffId.equals("RIFF", ignoreCase = true) || !formType.equals("sfbk", ignoreCase = true)) {
                    return emptyList()
                }

                val chunkHdr = ByteArray(8)
                val leBuf = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)
                var pos = 12L

                while (pos + 8L <= fileLen) {
                    raf.seek(pos)
                    raf.readFully(chunkHdr)
                    val chunkId = ascii4(chunkHdr, 0)
                    val rawSize = leBuf.getInt(4).toLong() and 0xFFFFFFFFL
                    val dataStart = pos + 8L
                    if (dataStart >= fileLen) break

                    val chunkEnd = (dataStart + rawSize).coerceAtMost(fileLen)
                    val paddedNext = (dataStart + rawSize + (rawSize and 1L)).coerceAtMost(fileLen)

                    if (chunkId.equals("LIST", ignoreCase = true) && dataStart + 4L <= fileLen) {
                        val listTypeBytes = ByteArray(4)
                        raf.readFully(listTypeBytes)
                        val listType = ascii4(listTypeBytes, 0)
                        if (listType.equals("pdta", ignoreCase = true)) {
                            val presets = parsePhdrFromRaf(raf, dataStart + 4L, chunkEnd, sfLabel)
                            if (presets.isNotEmpty()) {
                                return presets
                            }
                        }
                    }

                    if (paddedNext <= pos) break
                    pos = paddedNext
                }
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun parsePhdrFromRaf(
        raf: RandomAccessFile,
        start: Long,
        end: Long,
        sfLabel: String
    ): List<TimbrePresetOption> {
        val subHdr = ByteArray(8)
        val leBuf = ByteBuffer.wrap(subHdr).order(ByteOrder.LITTLE_ENDIAN)
        var pos = start

        while (pos + 8L <= end) {
            raf.seek(pos)
            raf.readFully(subHdr)
            val subId = ascii4(subHdr, 0)
            val subSize = leBuf.getInt(4).toLong() and 0xFFFFFFFFL
            val subDataStart = pos + 8L
            if (subDataStart > end) break

            val subEnd = (subDataStart + subSize).coerceAtMost(end)
            val subNext = (subDataStart + subSize + (subSize and 1L)).coerceAtMost(end)

            if (subId.equals("phdr", ignoreCase = true)) {
                val totalBytes = (subEnd - subDataStart).coerceAtLeast(0L)
                val recordSize = 38L
                val totalRecords = (totalBytes / recordSize).toInt()
                if (totalRecords <= 0) return emptyList()

                val phdrBytes = ByteArray((totalRecords * recordSize.toInt()).coerceAtMost(totalBytes.toInt()))
                raf.seek(subDataStart)
                val readBytes = raf.read(phdrBytes)
                if (readBytes <= 0) return emptyList()

                val buf = ByteBuffer.wrap(phdrBytes, 0, readBytes).order(ByteOrder.LITTLE_ENDIAN)
                return extractPresetsFromPhdrSlice(phdrBytes, buf, 0, readBytes, sfLabel)
            }

            if (subNext <= pos) break
            pos = subNext
        }
        return emptyList()
    }

    private fun readPresetsFromStream(input: InputStream, sfLabel: String): List<TimbrePresetOption> {
        val bytes = input.readBytes()
        if (bytes.size < 16) return emptyList()

        val riffId = ascii4(bytes, 0)
        val formType = ascii4(bytes, 8)
        if (!riffId.equals("RIFF", ignoreCase = true) || !formType.equals("sfbk", ignoreCase = true)) {
            return emptyList()
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val limit = bytes.size
        var offset = 12

        while (offset + 8 <= limit) {
            val chunkId = ascii4(bytes, offset)
            val rawSize = buf.getInt(offset + 4).toLong() and 0xFFFFFFFFL
            val dataStart = offset + 8
            if (dataStart >= limit) break

            val chunkEnd = (dataStart.toLong() + rawSize).coerceAtMost(limit.toLong()).toInt()
            val paddedNext = (dataStart.toLong() + rawSize + (rawSize and 1L))
                .coerceAtMost(limit.toLong())
                .toInt()

            if (chunkId.equals("LIST", ignoreCase = true) && dataStart + 4 <= limit) {
                val listType = ascii4(bytes, dataStart)
                if (listType.equals("pdta", ignoreCase = true)) {
                    val presets = parsePhdrFromPdta(bytes, buf, dataStart + 4, chunkEnd, sfLabel)
                    if (presets.isNotEmpty()) {
                        return presets
                    }
                }
            }

            if (paddedNext <= offset) break
            offset = paddedNext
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
            val subId = ascii4(bytes, pos)
            val subSize = buf.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val subDataStart = pos + 8
            if (subDataStart > end) break

            val subEnd = (subDataStart.toLong() + subSize).coerceAtMost(end.toLong()).toInt()
            val subNext = (subDataStart.toLong() + subSize + (subSize and 1L))
                .coerceAtMost(end.toLong())
                .toInt()

            if (subId.equals("phdr", ignoreCase = true)) {
                val extracted = extractPresetsFromPhdrSlice(bytes, buf, subDataStart, subEnd, sfLabel)
                if (extracted.isNotEmpty()) {
                    return extracted
                }
            }

            if (subNext <= pos) break
            pos = subNext
        }
        return emptyList()
    }

    private fun extractPresetsFromPhdrSlice(
        bytes: ByteArray,
        buf: ByteBuffer,
        start: Int,
        end: Int,
        sfLabel: String
    ): List<TimbrePresetOption> {
        val recordSize = 38
        val availableBytes = (end - start).coerceAtLeast(0)
        val totalRecords = availableBytes / recordSize
        if (totalRecords <= 0) return emptyList()

        val list = mutableListOf<TimbrePresetOption>()
        for (i in 0 until totalRecords) {
            val recOffset = start + (i * recordSize)
            if (recOffset + 24 > end) break

            val rawNameBytes = bytes.copyOfRange(recOffset, recOffset + 20)
            val nullIdx = rawNameBytes.indexOf(0.toByte()).let { if (it < 0) 20 else it }
            val cleanName = String(rawNameBytes, 0, nullIdx, Charsets.ISO_8859_1)
                .filter { ch -> ch.code in 32..126 || ch.code >= 160 }
                .trim()

            val presetNum = buf.getShort(recOffset + 20).toInt() and 0xFFFF
            val bankNum = buf.getShort(recOffset + 22).toInt() and 0xFFFF

            val isLastRecord = (i == totalRecords - 1)
            val isEopMarker = cleanName.equals("EOP", ignoreCase = true) &&
                (presetNum == 255 || presetNum == 0)

            if (isLastRecord && isEopMarker) {
                continue
            }

            if (cleanName.isBlank() && isLastRecord && presetNum == 0 && bankNum == 0) {
                continue
            }

            val resolvedName = cleanName.ifBlank { "Preset ${i + 1}" }
            val displayPresetName = if (bankNum > 0) {
                "$resolvedName (B$bankNum:P$presetNum)"
            } else {
                resolvedName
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

    private fun ascii4(bytes: ByteArray, offset: Int): String {
        if (offset < 0 || offset + 4 > bytes.size) return ""
        return String(bytes, offset, 4, Charsets.US_ASCII)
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
        val parent = outFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(outFile.parentFile, "${outFile.name}.part")
        FileOutputStream(tmpFile).use { output ->
            val buffer = ByteArray(32 * 1024)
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
