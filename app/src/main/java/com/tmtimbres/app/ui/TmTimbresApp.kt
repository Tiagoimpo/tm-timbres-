@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tmtimbres.app.audio.AudioEngineBridge
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.tabs.FadersTab
import com.tmtimbres.app.ui.tabs.TimbrePresetOption
import com.tmtimbres.app.ui.tabs.TimbreSelectorModal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.Normalizer

private val AppBg = Color(0xFF050811)
private val AppTopBar = Color(0xFF0B1120)
private val AppScanBanner = Color(0xFF142238)
private val AppCard = Color(0xFF0D1322)
private val AppWell = Color(0xFF070B14)
private val AppBorder = Color(0xFF1E2B42)
private val AppCyan = Color(0xFF00E5FF)
private val AppAmber = Color(0xFFFFB300)
private val AppGreen = Color(0xFF00E676)
private val AppMagenta = Color(0xFFE040FB)
private val AppRedSoft = Color(0xFFFF6B6B)
private val AppText = Color(0xFFF1F5F9)
private val AppMuted = Color(0xFF64748B)
private val AppInk = Color(0xFF050811)

private data class ExternalSfEntry(
    val displayName: String,
    val uri: Uri
)

private fun midiNoteNamePt(note: Int): String {
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val safe = note.coerceIn(0, 127)
    return "${names[safe % 12]}${(safe / 12) - 1}"
}

private fun normalizeLooseName(input: String): String {
    val noExt = input.substringBeforeLast(".").trim()
    val decomposed = Normalizer.normalize(noExt, Normalizer.Form.NFD)
    val withoutMarks = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    return withoutMarks.lowercase().replace(Regex("[^a-z0-9]"), "")
}

private fun getTimbreLibraryFile(context: Context): File {
    return File(context.filesDir, "saved_timbres_library.json")
}

private fun saveTimbreLibraryToDisk(context: Context, options: List<TimbrePresetOption>) {
    runCatching {
        val arr = JSONArray()
        options.forEach { opt ->
            val obj = JSONObject()
            obj.put("presetIndex", opt.presetIndex)
            obj.put("presetName", opt.presetName)
            obj.put("sfLabel", opt.sfLabel)
            arr.put(obj)
        }
        val root = JSONObject()
        root.put("items", arr)
        val file = getTimbreLibraryFile(context)
        file.writeText(root.toString(), Charsets.UTF_8)
    }
}

private fun loadTimbreLibraryFromDisk(context: Context): List<TimbrePresetOption> {
    return runCatching {
        val file = getTimbreLibraryFile(context)
        if (!file.isFile || file.length() <= 0L) return@runCatching emptyList()
        val text = file.readText(Charsets.UTF_8)
        val root = JSONObject(text)
        val arr = root.optJSONArray("items") ?: return@runCatching emptyList()
        val list = mutableListOf<TimbrePresetOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val presetIndex = obj.optInt("presetIndex", 0)
            val presetName = obj.optString("presetName", "").trim()
            val sfLabel = obj.optString("sfLabel", "").trim()
            if (sfLabel.isNotBlank()) {
                list.add(
                    TimbrePresetOption(
                        presetIndex = presetIndex,
                        presetName = presetName.ifBlank { sfLabel.substringBeforeLast(".") },
                        sfLabel = sfLabel
                    )
                )
            }
        }
        list
    }.getOrElse { emptyList() }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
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

private fun parseExternalSf2Options(context: Context, entry: ExternalSfEntry): List<TimbrePresetOption> {
    val fallbackName = entry.displayName.substringBeforeLast(".").ifBlank { entry.displayName }
    val fallbackOption = listOf(
        TimbrePresetOption(
            presetIndex = 0,
            presetName = fallbackName,
            sfLabel = entry.displayName
        )
    )

    return runCatching {
        val stream = context.contentResolver.openInputStream(entry.uri) ?: return@runCatching fallbackOption
        stream.use { input ->
            val header12 = ByteArray(12)
            if (input.readNBytesCompat(header12, 0, 12) < 12) return@runCatching fallbackOption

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
        }
    }.getOrElse {
        fallbackOption
    }
}

private fun listSf2FilesFromTreeUri(context: Context, treeUri: Uri): List<ExternalSfEntry> {
    val result = mutableListOf<ExternalSfEntry>()
    val visitedDocs = mutableSetOf<String>()

    runCatching {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<String>().apply { add(rootDocId) }

        while (queue.isNotEmpty()) {
            val currentDocId = queue.removeFirst()
            if (!visitedDocs.add(currentDocId)) continue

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

                    while (cursor.moveToNext()) {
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
                                result.add(ExternalSfEntry(displayName = name, uri = itemUri))
                            }
                        }
                    }
                }
            }
        }
    }

    return result.sortedBy { it.displayName.lowercase() }
}

private fun buildLocalSf2File(context: Context, displayName: String): File? {
    val cleaned = displayName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
    if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return null
    val fileName = if (cleaned.endsWith(".sf2", ignoreCase = true)) cleaned else "$cleaned.sf2"
    val dir = File(context.filesDir, "sf2_library").apply { mkdirs() }
    val target = File(dir, fileName)
    return if (target.absolutePath == dir.absolutePath) null else target
}

private fun copyUriToLocalSf2(context: Context, uri: Uri, displayName: String): File? {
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

@Composable
private fun PianoOctaveDeck(
    deckIndex: Int,
    baseMidi: Int,
    whiteOffsets: List<Int>,
    blackSpecs: List<Pair<Int, Int>>,
    whiteKeyAccents: List<Color>,
    whiteKeyWidth: Dp,
    pressedNotes: List<Int>,
    activeNoteLabel: String,
    onChangeBaseMidi: (Int) -> Unit,
    onNoteDown: (Int) -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val deckAccent = listOf(AppCyan, AppGreen, AppMagenta)[deckIndex % 3]
    val totalWhiteWidth = (whiteKeyWidth * whiteOffsets.size) + (3.dp * (whiteOffsets.size - 1))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AppCard)
            .border(1.dp, deckAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "P${deckIndex + 1}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = deckAccent
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi - 12).coerceAtLeast(12)) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "OCT -",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = deckAccent
                    )
                }

                Text(
                    text = midiNoteNamePt(baseMidi),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppText
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi + 12).coerceAtMost(96)) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "OCT +",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = deckAccent
                    )
                }
            }

            Text(
                text = "NOTA: $activeNoteLabel",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppGreen
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(AppWell)
                .border(1.2.dp, deckAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp)
        ) {
            val blackWidth = whiteKeyWidth * 0.62f
            val blackHeight = maxHeight * 0.56f

            Box(
                modifier = Modifier
                    .width(totalWhiteWidth)
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    whiteOffsets.forEachIndexed { idx, offset ->
                        val note = (baseMidi + offset).coerceIn(0, 127)
                        val isPressed = pressedNotes.contains(note)
                        val accent = whiteKeyAccents[idx % whiteKeyAccents.size]

                        Box(
                            modifier = Modifier
                                .width(whiteKeyWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                                .background(
                                    if (isPressed) {
                                        Brush.verticalGradient(
                                            colors = listOf(accent, accent.copy(alpha = 0.45f))
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colors = listOf(Color(0xFFFFFFFF), Color(0xFFD8E2F0))
                                        )
                                    }
                                )
                                .border(
                                    width = if (isPressed) 2.dp else 1.dp,
                                    color = if (isPressed) accent else Color(0xFF475569),
                                    shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                                )
                                .pointerInput(note) {
                                    detectTapGestures(
                                        onPress = {
                                            onNoteDown(note)
                                            onPressNote(note, 0.94f)
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                onReleaseNote(note)
                                            }
                                        }
                                    )
                                }
                                .padding(bottom = 6.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (isPressed) AppInk else accent)
                                )
                                if (offset % 12 == 0) {
                                    Text(
                                        text = midiNoteNamePt(note),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isPressed) AppInk else Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    }
                }

                blackSpecs.forEach { (whiteIdx, semiOffset) ->
                    val note = (baseMidi + semiOffset).coerceIn(0, 127)
                    val isPressed = pressedNotes.contains(note)
                    val leftOffset = (whiteKeyWidth + 3.dp) * (whiteIdx + 1) - (blackWidth / 2f)

                    Box(
                        modifier = Modifier
                            .offset(x = leftOffset)
                            .width(blackWidth)
                            .height(blackHeight)
                            .clip(RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp))
                            .background(
                                if (isPressed) {
                                    Brush.verticalGradient(listOf(AppMagenta, Color(0xFF7E22CE)))
                                } else {
                                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF050811)))
                                }
                            )
                            .border(
                                width = if (isPressed) 1.8.dp else 1.dp,
                                color = if (isPressed) AppMagenta else AppCyan.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)
                            )
                            .pointerInput(note) {
                                detectTapGestures(
                                    onPress = {
                                        onNoteDown(note)
                                        onPressNote(note, 0.96f)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            onReleaseNote(note)
                                        }
                                    }
                                )
                            }
                            .padding(bottom = 5.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isPressed) AppAmber else AppCyan.copy(alpha = 0.65f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorfulPianoStage(
    pressedNotes: List<Int>,
    sustain: Boolean,
    onToggleSustain: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var deckCount by remember { mutableIntStateOf(3) }
    var baseMidi1 by remember { mutableIntStateOf(36) }
    var baseMidi2 by remember { mutableIntStateOf(48) }
    var baseMidi3 by remember { mutableIntStateOf(60) }
    var activeNoteLabel by remember { mutableStateOf("--") }

    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24)
    val blackSpecs = listOf(
        0 to 1,
        1 to 3,
        3 to 6,
        4 to 8,
        5 to 10,
        7 to 13,
        8 to 15,
        10 to 18,
        11 to 20,
        12 to 22
    )
    val whiteKeyAccents = listOf(
        AppCyan,
        AppGreen,
        AppAmber,
        AppMagenta,
        AppCyan,
        AppGreen,
        AppAmber
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF070C1A), Color(0xFF04060E))
                )
            )
            .padding(6.dp)
    ) {
        val isPortrait = maxHeight > maxWidth
        val activeCount = if (isPortrait) deckCount.coerceIn(1, 3) else 1
        val fingerKeyWidth = if (isPortrait) 45.dp else ((maxWidth - 48.dp) / whiteOffsets.size).coerceAtLeast(36.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppCard)
                    .border(1.dp, AppCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPortrait) {
                    Text(
                        text = "PIANOS:",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppCyan
                    )

                    listOf(1, 2, 3).forEach { count ->
                        val selected = deckCount == count
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) AppCyan else AppWell)
                                .border(1.dp, if (selected) AppCyan else AppBorder, RoundedCornerShape(6.dp))
                                .clickable { deckCount = count }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${count}x",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (selected) AppInk else AppText
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(AppWell)
                            .border(1.dp, AppCyan, RoundedCornerShape(7.dp))
                            .clickable { baseMidi2 = (baseMidi2 - 12).coerceAtLeast(12) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT -",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppCyan
                        )
                    }

                    Text(
                        text = "OITAVA ${midiNoteNamePt(baseMidi2)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppText
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(AppWell)
                            .border(1.dp, AppCyan, RoundedCornerShape(7.dp))
                            .clickable { baseMidi2 = (baseMidi2 + 12).coerceAtMost(96) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT +",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppCyan
                        )
                    }
                }

                Text(
                    text = "NOTA: $activeNoteLabel",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppGreen
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (sustain) AppAmber else AppWell)
                        .border(1.dp, AppAmber, RoundedCornerShape(7.dp))
                        .clickable(onClick = onToggleSustain)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (sustain) "SUSTAIN ON" else "SUSTAIN",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (sustain) AppInk else AppAmber
                    )
                }
            }

            if (isPortrait) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeCount >= 1) {
                        PianoOctaveDeck(
                            deckIndex = 0,
                            baseMidi = baseMidi1,
                            whiteOffsets = whiteOffsets,
                            blackSpecs = blackSpecs,
                            whiteKeyAccents = whiteKeyAccents,
                            whiteKeyWidth = fingerKeyWidth,
                            pressedNotes = pressedNotes,
                            activeNoteLabel = activeNoteLabel,
                            onChangeBaseMidi = { baseMidi1 = it },
                            onNoteDown = { activeNoteLabel = midiNoteNamePt(it) },
                            onPressNote = onPressNote,
                            onReleaseNote = onReleaseNote,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeCount >= 2) {
                        PianoOctaveDeck(
                            deckIndex = 1,
                            baseMidi = baseMidi2,
                            whiteOffsets = whiteOffsets,
                            blackSpecs = blackSpecs,
                            whiteKeyAccents = whiteKeyAccents,
                            whiteKeyWidth = fingerKeyWidth,
                            pressedNotes = pressedNotes,
                            activeNoteLabel = activeNoteLabel,
                            onChangeBaseMidi = { baseMidi2 = it },
                            onNoteDown = { activeNoteLabel = midiNoteNamePt(it) },
                            onPressNote = onPressNote,
                            onReleaseNote = onReleaseNote,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeCount >= 3) {
                        PianoOctaveDeck(
                            deckIndex = 2,
                            baseMidi = baseMidi3,
                            whiteOffsets = whiteOffsets,
                            blackSpecs = blackSpecs,
                            whiteKeyAccents = whiteKeyAccents,
                            whiteKeyWidth = fingerKeyWidth,
                            pressedNotes = pressedNotes,
                            activeNoteLabel = activeNoteLabel,
                            onChangeBaseMidi = { baseMidi3 = it },
                            onNoteDown = { activeNoteLabel = midiNoteNamePt(it) },
                            onPressNote = onPressNote,
                            onReleaseNote = onReleaseNote,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                PianoOctaveDeck(
                    deckIndex = 0,
                    baseMidi = baseMidi2,
                    whiteOffsets = whiteOffsets,
                    blackSpecs = blackSpecs,
                    whiteKeyAccents = whiteKeyAccents,
                    whiteKeyWidth = fingerKeyWidth,
                    pressedNotes = pressedNotes,
                    activeNoteLabel = activeNoteLabel,
                    onChangeBaseMidi = { baseMidi2 = it },
                    onNoteDown = { activeNoteLabel = midiNoteNamePt(it) },
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SlotConfigDialog(
    layer: LayerUiState,
    onUpdateLayer: (LayerUiState) -> Unit,
    onDismiss: () -> Unit
) {
    var minKey by remember(layer.index) { mutableIntStateOf(layer.minKey) }
    var maxKey by remember(layer.index) { mutableIntStateOf(layer.maxKey) }
    var octaveOffset by remember(layer.index) { mutableIntStateOf(layer.octaveOffset) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AppCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, AppAmber, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CONFIGURAÇÃO DO CANAL P${layer.index + 1}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = AppAmber
                )

                Text(
                    text = "Oitava: ${if (octaveOffset >= 0) "+$octaveOffset" else "$octaveOffset"}",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = AppText
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-2, -1, 0, 1, 2).forEach { oct ->
                        val active = octaveOffset == oct
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) AppCyan else AppWell)
                                .border(1.dp, if (active) AppCyan else AppBorder, RoundedCornerShape(6.dp))
                                .clickable { octaveOffset = oct }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (oct > 0) "+$oct" else "$oct",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (active) AppInk else AppText
                            )
                        }
                    }
                }

                Text(
                    text = "Faixa de notas: $minKey até $maxKey",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = AppText
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppWell)
                            .border(1.dp, AppBorder, RoundedCornerShape(6.dp))
                            .clickable { minKey = (minKey - 12).coerceIn(0, maxKey) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÍN -12",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AppText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppWell)
                            .border(1.dp, AppBorder, RoundedCornerShape(6.dp))
                            .clickable { maxKey = (maxKey + 12).coerceIn(minKey, 127) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÁX +12",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AppText
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(AppWell)
                            .border(1.dp, AppBorder, RoundedCornerShape(7.dp))
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(AppCyan)
                            .clickable {
                                onUpdateLayer(
                                    layer.copy(
                                        minKey = minKey,
                                        maxKey = maxKey,
                                        octaveOffset = octaveOffset
                                    )
                                )
                                onDismiss()
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SALVAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TmTimbresApp(
    audioEngine: AudioEngineBridge = remember { AudioEngineBridge() }
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("tm_timbres_prefs", Context.MODE_PRIVATE) }
    val prefStore = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", Context.MODE_PRIVATE) }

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

    var visibleFaders by remember { mutableIntStateOf(prefs.getInt("visible_faders", 4).coerceAtLeast(1)) }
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

    var isListeningMidi by remember { mutableStateOf(false) }
    var midiLearnKey by remember { mutableStateOf<String?>(null) }
    var midiLearnLabel by remember { mutableStateOf<String?>(null) }
    var lastMidiStatus by remember { mutableStateOf("Biblioteca pronta · Carregue .SF2") }

    var externalFolderUriString by remember { mutableStateOf(prefs.getString("external_sf_folder_uri", null)) }
    var isScanningFolder by remember { mutableStateOf(false) }
    var scanCurrentIndex by remember { mutableIntStateOf(0) }
    var scanTotalCount by remember { mutableIntStateOf(0) }
    var scanCurrentFileName by remember { mutableStateOf("") }

    var sfSelectorSlot by remember { mutableStateOf<Int?>(null) }
    var configSlotIndex by remember { mutableStateOf<Int?>(null) }
    var importTargetSlot by remember { mutableStateOf<Int?>(null) }
    var isImportingPreset by remember { mutableStateOf(false) }

    val timbreOptions = remember { mutableStateListOf<TimbrePresetOption>() }

    val audioDevices = remember { mutableStateListOf<AudioDeviceEntry>() }
    val midiPorts = remember { mutableStateListOf<MidiPortOption>() }
    var selectedAudioId by remember { mutableIntStateOf(-1) }
    var selectedMidiId by remember { mutableIntStateOf(-1) }
    var bufferBursts by remember { mutableIntStateOf(3) }
    var latencyMs by remember { mutableFloatStateOf(18.0f) }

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
            scope.launch {
                isScanningFolder = true
                scanCurrentIndex = 0
                scanTotalCount = 0
                scanCurrentFileName = "A procurar ficheiros .sf2..."

                val entries = withContext(Dispatchers.IO) {
                    listSf2FilesFromTreeUri(context, treeUri)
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

                entries.forEachIndexed { idx, entry ->
                    sfUriByLabel[entry.displayName] = entry.uri
                    scanCurrentIndex = idx + 1
                    scanCurrentFileName = entry.displayName

                    val parsed = withContext(Dispatchers.IO) {
                        parseExternalSf2Options(context, entry)
                    }
                    val newForFile = mutableListOf<TimbrePresetOption>()
                    parsed.forEach { opt ->
                        val dedupKey = "${opt.sfLabel}|${opt.presetIndex}|${opt.presetName}"
                        if (existingKeys.add(dedupKey)) {
                            newForFile.add(opt)
                        }
                    }
                    if (newForFile.isEmpty()) {
                        val fallbackName = entry.displayName.substringBeforeLast(".").ifBlank { entry.displayName }
                        val fallbackKey = "${entry.displayName}|0|$fallbackName"
                        if (existingKeys.add(fallbackKey)) {
                            newForFile.add(
                                TimbrePresetOption(
                                    presetIndex = 0,
                                    presetName = fallbackName,
                                    sfLabel = entry.displayName
                                )
                            )
                        }
                    }
                    if (newForFile.isNotEmpty()) {
                        timbreOptions.addAll(newForFile)
                    }
                }

                val snapshot = timbreOptions.toList()
                withContext(Dispatchers.IO) {
                    saveTimbreLibraryToDisk(context, snapshot)
                }
                isScanningFolder = false
                scanCurrentFileName = ""
                lastMidiStatus = "Salvos: ${timbreOptions.size} timbres"
                Toast.makeText(
                    context,
                    "Salvos no app: ${entries.size} arquivos (${timbreOptions.size} timbres no total)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun persistLibrary() {
        val snapshot = timbreOptions.toList()
        scope.launch(Dispatchers.IO) {
            saveTimbreLibraryToDisk(context, snapshot)
        }
    }

    fun updateFaderCount(newCount: Int) {
        val clamped = newCount.coerceIn(1, layers.size)
        visibleFaders = clamped
        prefs.edit().putInt("visible_faders", clamped).apply()
    }

    fun resolveExternalSfEntry(label: String, uriOverride: Uri?): ExternalSfEntry? {
        if (uriOverride != null) {
            return ExternalSfEntry(displayName = label, uri = uriOverride)
        }
        val cachedUri = sfUriByLabel[label]
        if (cachedUri != null) {
            return ExternalSfEntry(displayName = label, uri = cachedUri)
        }
        val targetNorm = normalizeLooseName(label)
        val cachedLoose = sfUriByLabel.entries.firstOrNull { (k, _) ->
            val kNorm = normalizeLooseName(k)
            kNorm.isNotBlank() && (kNorm == targetNorm || kNorm.contains(targetNorm) || targetNorm.contains(kNorm))
        }
        if (cachedLoose != null) {
            return ExternalSfEntry(displayName = cachedLoose.key, uri = cachedLoose.value)
        }

        val folderStr = externalFolderUriString
        if (!folderStr.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(folderStr) }.getOrNull()
            if (treeUri != null) {
                val files = listSf2FilesFromTreeUri(context, treeUri)
                files.forEach { sfUriByLabel[it.displayName] = it.uri }
                val matched = files.firstOrNull { entry ->
                    entry.displayName.equals(label, ignoreCase = true) ||
                        entry.displayName.substringBeforeLast(".").equals(label.substringBeforeLast("."), ignoreCase = true) ||
                        (targetNorm.isNotBlank() && normalizeLooseName(entry.displayName).let { n ->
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

    fun applyLayerToEngine(updatedLayer: LayerUiState, uriOverride: Uri? = null) {
        if (updatedLayer.index in layers.indices) {
            layers[updatedLayer.index] = updatedLayer
        }
        audioEngine.setLayerToneFx(
            layerIndex = updatedLayer.index,
            pan = updatedLayer.pan,
            brightness01 = updatedLayer.brightness01,
            bass01 = updatedLayer.bass01,
            mid01 = updatedLayer.mid01,
            treble01 = updatedLayer.treble01,
            reverb01 = updatedLayer.reverb01
        )
        scope.launch(Dispatchers.IO) {
            val label = updatedLayer.sfLabel.trim()
            val expectedLocal = if (label.isNotBlank()) buildLocalSf2File(context, label) else null

            var localFile: File? = when {
                updatedLayer.sfPath.isNotBlank() &&
                    File(updatedLayer.sfPath).isFile &&
                    File(updatedLayer.sfPath).length() > 0L &&
                    (expectedLocal == null || File(updatedLayer.sfPath).name.equals(expectedLocal.name, ignoreCase = true)) ->
                    File(updatedLayer.sfPath)
                expectedLocal != null && expectedLocal.isFile && expectedLocal.length() > 0L ->
                    expectedLocal
                else -> null
            }

            var loadedOk = false
            if (localFile != null && localFile.isFile && localFile.length() > 0L) {
                loadedOk = audioEngine.loadLayerSoundFont(updatedLayer.index, localFile.absolutePath)
            }

            if (!loadedOk && label.isNotBlank()) {
                val resolvedEntry = resolveExternalSfEntry(label, uriOverride)
                if (resolvedEntry != null) {
                    sfUriByLabel[label] = resolvedEntry.uri
                    sfUriByLabel[resolvedEntry.displayName] = resolvedEntry.uri
                    val copied = copyUriToLocalSf2(context, resolvedEntry.uri, label)
                        ?: copyUriToLocalSf2(context, resolvedEntry.uri, resolvedEntry.displayName)
                    if (copied != null && copied.isFile && copied.length() > 0L) {
                        localFile = copied
                        loadedOk = audioEngine.loadLayerSoundFont(updatedLayer.index, copied.absolutePath)
                    }
                }
            }

            if (loadedOk && localFile != null) {
                val activePath = localFile.absolutePath
                withContext(Dispatchers.Main) {
                    if (updatedLayer.index in layers.indices) {
                        layers[updatedLayer.index] = layers[updatedLayer.index].copy(
                            sfPath = activePath,
                            enabled = updatedLayer.enabled
                        )
                    }
                    lastMidiStatus = "P${updatedLayer.index + 1} OK (${localFile.length() / 1024} KB)"
                }
            } else if (label.isNotBlank()) {
                val hasFolder = !externalFolderUriString.isNullOrBlank()
                withContext(Dispatchers.Main) {
                    if (updatedLayer.index in layers.indices) {
                        layers[updatedLayer.index] = layers[updatedLayer.index].copy(enabled = false)
                    }
                    if (!hasFolder) {
                        lastMidiStatus = "Selecione a pasta .SF2 para ler $label"
                        folderPickerLauncher.launch(null)
                    } else {
                        lastMidiStatus = "Não foi possível ler $label"
                        Toast.makeText(
                            context,
                            "Timbre '$label' não pôde ser lido automaticamente.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            val finalLayer = if (updatedLayer.index in layers.indices) layers[updatedLayer.index] else updatedLayer
            audioEngine.setLayerConfig(finalLayer)
            audioEngine.setLayerToneFx(
                layerIndex = finalLayer.index,
                pan = finalLayer.pan,
                brightness01 = finalLayer.brightness01,
                bass01 = finalLayer.bass01,
                mid01 = finalLayer.mid01,
                treble01 = finalLayer.treble01,
                reverb01 = finalLayer.reverb01
            )
        }
    }

    fun pressNote(note: Int, velocity: Float) {
        if (!pressedNotes.contains(note)) {
            pressedNotes.add(note)
        }
        if (!muted) {
            audioEngine.startAudio()
            layers.forEach { layer ->
                if (layer.enabled && layer.sfLabel.isNotBlank() && note in layer.minKey..layer.maxKey) {
                    audioEngine.noteOn(layer.index, note, velocity.coerceIn(0f, 1f))
                }
            }
        }
    }

    fun releaseNote(note: Int) {
        pressedNotes.remove(note)
        layers.forEach { layer ->
            audioEngine.noteOff(layer.index, note)
        }
    }

    fun handleIncomingMidiControl(controlTag: String, normalizedValue: Float) {
        if (isListeningMidi && midiLearnKey != null) {
            val targetKey = midiLearnKey!!
            midiMap[targetKey] = controlTag
            lastMidiStatus = "Mapeado: ${midiLearnLabel ?: targetKey} -> $controlTag"
            isListeningMidi = false
            midiLearnKey = null
            midiLearnLabel = null
            return
        }

        val mappedEntry = midiMap.entries.find { it.value.equals(controlTag, ignoreCase = true) } ?: return
        val key = mappedEntry.key

        val slotMatch = Regex("^slot_(\\d+)_(vol|pan|tone|solo|mute|preset)$").find(key)
        if (slotMatch != null) {
            val slotNum = slotMatch.groupValues[1].toIntOrNull() ?: return
            val slotIdx = slotNum - 1
            if (slotIdx !in layers.indices) return
            val action = slotMatch.groupValues[2]
            val current = layers[slotIdx]

            when (action) {
                "vol" -> {
                    val v = normalizedValue.coerceIn(0f, 1f)
                    applyLayerToEngine(
                        current.copy(
                            volume01 = v,
                            enabled = if (v > 0.01f && current.sfLabel.isNotBlank()) true else current.enabled
                        )
                    )
                }
                "pan" -> {
                    val panVal = (normalizedValue.coerceIn(0f, 1f) * 2f) - 1f
                    applyLayerToEngine(current.copy(pan = panVal))
                }
                "tone" -> {
                    val toneVal = normalizedValue.coerceIn(0f, 1f)
                    applyLayerToEngine(current.copy(brightness01 = toneVal, treble01 = toneVal))
                }
                "mute" -> {
                    if (normalizedValue > 0.5f) {
                        applyLayerToEngine(current.copy(enabled = !current.enabled))
                    }
                }
                "solo" -> {
                    if (normalizedValue > 0.5f) {
                        layers.forEachIndexed { idx, l ->
                            applyLayerToEngine(l.copy(enabled = idx == slotIdx && l.sfLabel.isNotBlank()))
                        }
                    }
                }
                "preset" -> {
                    if (normalizedValue > 0.5f && timbreOptions.isNotEmpty()) {
                        val nextIdx = (timbreOptions.indexOfFirst {
                            it.presetName == current.presetName && it.sfLabel == current.sfLabel
                        } + 1) % timbreOptions.size
                        val chosen = timbreOptions[nextIdx]
                        val sfChanged = !current.sfLabel.equals(chosen.sfLabel, ignoreCase = true)
                        applyLayerToEngine(
                            current.copy(
                                enabled = true,
                                presetIndex = chosen.presetIndex,
                                presetName = chosen.presetName,
                                sfLabel = chosen.sfLabel,
                                sfPath = if (sfChanged) "" else current.sfPath
                            ),
                            sfUriByLabel[chosen.sfLabel]
                        )
                    }
                }
            }
        }
    }

    fun refreshMidiPortsList() {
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

    fun refreshAudioDevicesList() {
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

        val audioOk = if (selectedAudioId > 0) {
            audioEngine.setAudioOutputConfig(selectedAudioId, bufferBursts) || audioEngine.startAudio()
        } else {
            audioEngine.startAudio()
        }
        audioMidiConfirmed = audioOk
        audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
                listSf2FilesFromTreeUri(context, uri)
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

            entries.forEachIndexed { idx, entry ->
                sfUriByLabel[entry.displayName] = entry.uri
                scanCurrentIndex = idx + 1
                scanCurrentFileName = entry.displayName

                val parsed = withContext(Dispatchers.IO) {
                    parseExternalSf2Options(context, entry)
                }
                val newForFile = mutableListOf<TimbrePresetOption>()
                parsed.forEach { opt ->
                    val dedupKey = "${opt.sfLabel}|${opt.presetIndex}|${opt.presetName}"
                    if (existingKeys.add(dedupKey)) {
                        newForFile.add(opt)
                    }
                }
                if (newForFile.isEmpty()) {
                    val fallbackName = entry.displayName.substringBeforeLast(".").ifBlank { entry.displayName }
                    val fallbackKey = "${entry.displayName}|0|$fallbackName"
                    if (existingKeys.add(fallbackKey)) {
                        newForFile.add(
                            TimbrePresetOption(
                                presetIndex = 0,
                                presetName = fallbackName,
                                sfLabel = entry.displayName
                            )
                        )
                    }
                }
                if (newForFile.isNotEmpty()) {
                    timbreOptions.addAll(newForFile)
                }
            }

            persistLibrary()
            isScanningFolder = false
            scanCurrentFileName = ""
            lastMidiStatus = "Salvos: ${timbreOptions.size} timbres"
            Toast.makeText(
                context,
                "Salvos no app: ${entries.size} arquivos (${timbreOptions.size} timbres no total)",
                Toast.LENGTH_SHORT
            ).show()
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
                val docName = queryDisplayName(context, uri)
                sfUriByLabel[docName] = uri
                val entry = ExternalSfEntry(displayName = docName, uri = uri)
                val localFile = withContext(Dispatchers.IO) {
                    copyUriToLocalSf2(context, uri, docName)
                }
                val parsed = withContext(Dispatchers.IO) {
                    parseExternalSf2Options(context, entry)
                }
                if (parsed.isNotEmpty()) {
                    var addedAny = false
                    parsed.forEach { opt ->
                        if (timbreOptions.none { it.sfLabel == opt.sfLabel && it.presetIndex == opt.presetIndex && it.presetName == opt.presetName }) {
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
                        applyLayerToEngine(updated, uri)
                    }
                }
                isImportingPreset = false
            }
        }
    }

    LaunchedEffect(Unit) {
        val savedItems = withContext(Dispatchers.IO) {
            loadTimbreLibraryFromDisk(context)
        }
        if (savedItems.isNotEmpty() && timbreOptions.isEmpty()) {
            timbreOptions.addAll(savedItems)
            lastMidiStatus = "Salvos: ${savedItems.size} timbres"
        }

        refreshAudioDevicesList()
        val started = audioEngine.startAudio()
        audioEngine.setMasterVolume(if (muted) 0f else masterVol)
        if (savedItems.isEmpty()) {
            lastMidiStatus = if (started) "Áudio pronto · Carregue .SF2" else "Áudio inativo · Abra ÁUDIO & MIDI"
        }
        showStartupConfirm = true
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
                    text = "A LER PASTA ($scanCurrentIndex/$scanTotalCount): $scanCurrentFileName",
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppAmber)
                        .clickable {
                            isListeningMidi = false
                            midiLearnKey = null
                            midiLearnLabel = null
                            lastMidiStatus = "Mapeamento cancelado"
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "A MAPEAR: ${midiLearnLabel ?: ""} (TOCAR PARA CANCELAR)",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppInk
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
                    FadersTab(
                        layers = layers,
                        visibleFaders = visibleFaders,
                        onUpdateVisibleFaders = { count -> updateFaderCount(count) },
                        sceneNames = emptyList(),
                        activeScene = "",
                        onApplyScene = {},
                        masterVol = masterVol,
                        muted = muted,
                        sustain = sustain,
                        onToggleSustain = {
                            sustain = !sustain
                            audioEngine.setSustain(sustain)
                        },
                        onMasterVolChange = { v ->
                            masterVol = v.coerceIn(0f, 1f)
                            audioEngine.setMasterVolume(if (muted) 0f else masterVol)
                        },
                        onMasterVolDone = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
                        },
                        onToggleMute = {
                            muted = !muted
                            prefs.edit().putBoolean("master_muted", muted).apply()
                            audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
                            midiLearnKey = key
                            midiLearnLabel = label
                            isListeningMidi = true
                            lastMidiStatus = "A aguardar sinal MIDI para $label..."
                        },
                        onLayerChanged = { updated ->
                            applyLayerToEngine(updated)
                        },
                        onSaveAll = {
                            prefs.edit().putFloat("master_vol", masterVol).apply()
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
                            latencyMs = bursts * 6.0f
                            audioMidiConfirmed = false
                            if (devId > 0) {
                                audioEngine.setAudioOutputConfig(devId, bursts)
                            }
                        }
                    )
                }

                2 -> {
                    ColorfulPianoStage(
                        pressedNotes = pressedNotes,
                        sustain = sustain,
                        onToggleSustain = {
                            sustain = !sustain
                            audioEngine.setSustain(sustain)
                        },
                        onPressNote = ::pressNote,
                        onReleaseNote = ::releaseNote
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "BIBLIOTECA DE TIMBRES (.SF2) · ${timbreOptions.size} SALVOS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AppCyan
                        )

                        Text(
                            text = externalFolderUriString ?: "Nenhuma pasta externa selecionada ainda.",
                            fontSize = 11.sp,
                            color = AppMuted
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(AppGreen)
                                    .clickable { folderPickerLauncher.launch(null) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "ESCOLHER PASTA SF2",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AppInk
                                )
                            }

                            val savedUri = externalFolderUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            if (savedUri != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(AppWell)
                                        .border(1.dp, AppAmber, RoundedCornerShape(7.dp))
                                        .clickable {
                                            activeTab = 0
                                            startExternalFolderScan(savedUri)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "LER PASTA",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = AppAmber
                                    )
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
                latencyMs = bursts * 6.0f
                audioMidiConfirmed = false
                if (devId > 0) {
                    audioEngine.setAudioOutputConfig(devId, bursts)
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
                audioEngine.setMasterVolume(if (muted) 0f else masterVol)
                prefs.edit().putFloat("master_vol", masterVol).apply()
            },
            onToggleMute = {
                muted = !muted
                prefs.edit().putBoolean("master_muted", muted).apply()
                audioEngine.setMasterVolume(if (muted) 0f else masterVol)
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
        val savedUri = externalFolderUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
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
            onPickSfFolder = {
                sfSelectorSlot = null
                folderPickerLauncher.launch(null)
            },
            onRescanSfFolder = {
                if (savedUri != null) {
                    startExternalFolderScan(savedUri)
                } else {
                    sfSelectorSlot = null
                    folderPickerLauncher.launch(null)
                }
            },
            onSelectPreset = { option ->
                val sfChanged = !currentLayer.sfLabel.equals(option.sfLabel, ignoreCase = true)
                val updated = currentLayer.copy(
                    enabled = true,
                    presetIndex = option.presetIndex,
                    presetName = option.presetName,
                    sfLabel = option.sfLabel,
                    sfPath = if (sfChanged) "" else currentLayer.sfPath
                )
                applyLayerToEngine(updated, sfUriByLabel[option.sfLabel])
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

    LaunchedEffect(activity) { }
}
