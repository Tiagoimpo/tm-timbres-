package com.tmtimbres.app.ui.setups
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.SavedSfItem
import java.util.Locale

private val DialogCardShape = RoundedCornerShape(10.dp)
private val DialogPanelShape = RoundedCornerShape(8.dp)

@Composable
private fun KontaktModuleCard(
    title: String,
    badge: String,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DialogPanelShape)
            .background(Color(0xFF0A0F1A))
            .border(1.dp, accent.copy(alpha = 0.65f), DialogPanelShape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badge.isNotBlank()) {
                Text(
                    text = badge,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        content()
    }
}

private fun timbreIconForItem(item: SavedSfItem): String {
    val text = "${item.category} ${item.name}".lowercase(Locale.ROOT)
    return when {
        "piano" in text || "grand" in text || "rhodes" in text || "dx7" in text -> "🎹"
        "string" in text || "viol" in text || "orchest" in text -> "🎻"
        "pad" in text || "choir" in text || "ambient" in text -> "🌊"
        "synth" in text || "lead" in text || "brass" in text -> "🎛️"
        "organ" in text || "hammond" in text -> "🎹"
        else -> "🎵"
    }
}

private fun isFactoryTimbre(item: SavedSfItem): Boolean {
    val text = "${item.category} ${item.name} ${item.path}".lowercase(Locale.ROOT)
    return "factory" in text ||
        "fabrica" in text ||
        "fábrica" in text ||
        "builtin" in text ||
        "built-in" in text ||
        "default" in text ||
        "padrão" in text ||
        "padrao" in text ||
        text.startsWith("assets/") ||
        "/assets/" in text
}

@Composable
fun TmAppDialogs(
    ctx: Context,
    dialog: String?,
    slotIdx: Int = 0,
    selectedLayerIdx: Int = slotIdx,
    onSelectLayer: (Int) -> Unit = {},
    layers: MutableList<LayerUiState>,
    visibleFaders: Int = 4,
    onUpdateVisibleFaders: (Int) -> Unit = {},
    sfItems: List<SavedSfItem> = emptyList(),
    savedSfList: List<SavedSfItem> = sfItems,
    presetsCache: MutableMap<Int, List<String>> = mutableMapOf(),
    presetCache: Map<String, List<String>> = emptyMap(),
    previewLayerBackup: LayerUiState? = null,
    onClearPreviewBackup: () -> Unit = {},
    selectedSfGroup: String? = null,
    onSelectSfGroup: (String?) -> Unit = {},
    insideSfPresets: Boolean = false,
    onSetInsideSfPresets: (Boolean) -> Unit = {},
    onLaunchSfPicker: () -> Unit = {},
    onLoadLayerSfPath: (Int, String, String, (LayerSfLoadResult) -> Unit) -> Unit = { _, _, _, _ -> },
    onLayerChanged: (LayerUiState) -> Unit = {},
    onSaveAll: () -> Unit = {},
    masterMeter01: Float = 0f,
    onChangeMasterVol: (Float) -> Unit = {},
    onSaveMasterVol: () -> Unit = onSaveAll,
    panicAllNotes: () -> Unit = {},
    scenes: Map<String, List<LayerUiState>> = emptyMap(),
    onSaveScene: (String) -> Unit = {},
    profiles: Map<String, Map<String, String>> = emptyMap(),
    activeProfile: String = "",
    onSelectProfile: (String) -> Unit = {},
    onCreateProfile: (String) -> Unit = {},
    learnId: String? = null,
    learnLabel: String = "",
    lastMidiSignal: String = "AGUARDANDO",
    midiMap: MutableMap<String, String> = mutableMapOf(),
    ccInput: String = "",
    onCcInputChange: (String) -> Unit = {},
    onClearLearn: () -> Unit = {},
    backupText: String = "",
    onBackupTextChange: (String) -> Unit = {},
    onCopyClipboard: (String, String) -> Unit = { _, _ -> },
    onPasteClipboard: () -> String = { "" },
    onImportBackupJson: (String) -> BackupBundle? = { null },
    onSwitchProfile: (String, Boolean) -> Unit = { _, _ -> },
    onReplaceProfiles: (Map<String, Map<String, String>>) -> Unit = {},
    onReplaceScenes: (Map<String, List<LayerUiState>>) -> Unit = {},
    onApplyScene: (String) -> Unit = {},
    onPickSfForLayer: (Int) -> Unit = { onLaunchSfPicker() },
    onSelectSfItemForLayer: (Int, SavedSfItem) -> Unit = { idx, item ->
        val lbl = "${item.category}/${item.name}"
        onLoadLayerSfPath(idx, item.path, lbl) { r ->
            if (r.ok && idx in layers.indices) {
                presetsCache[idx] = r.presets
                val updated = layers[idx].copy(
                    sfPath = r.path,
                    sfLabel = r.label,
                    presetIndex = 0,
                    presetName = r.presets.firstOrNull() ?: item.name.substringBeforeLast("."),
                    enabled = true
                )
                layers[idx] = updated
                onLayerChanged(updated)
            }
        }
    },
    onSelectPresetForLayer: (Int, Int, String) -> Unit = { idx, pi, pn ->
        if (idx in layers.indices) {
            val updated = layers[idx].copy(presetIndex = pi, presetName = pn, enabled = true)
            layers[idx] = updated
            onLayerChanged(updated)
        }
    },
    onToggleLayer: (Int, Boolean) -> Unit = { idx, enabled ->
        if (idx in layers.indices) {
            val updated = layers[idx].copy(enabled = enabled)
            layers[idx] = updated
            onLayerChanged(updated)
            onSaveAll()
        }
    },
    onUpdateLayerRange: (Int, Int, Int) -> Unit = { idx, minK, maxK ->
        if (idx in layers.indices) {
            val safeMin = minK.coerceIn(0, 127)
            val safeMax = maxK.coerceIn(0, 127)
            val orderedMin = minOf(safeMin, safeMax)
            val orderedMax = maxOf(safeMin, safeMax)
            val updated = layers[idx].copy(minKey = orderedMin, maxKey = orderedMax, enabled = true)
            layers[idx] = updated
            onLayerChanged(updated)
            onSaveAll()
        }
    },
    onUpdateLayerOctave: (Int, Int) -> Unit = { idx, octOffset ->
        if (idx in layers.indices) {
            val updated = layers[idx].copy(octaveOffset = octOffset.coerceIn(-4, 4), enabled = true)
            layers[idx] = updated
            onLayerChanged(updated)
            onSaveAll()
        }
    },
    onChangeLayerVol: (Int, Float) -> Unit = { idx, vol ->
        if (idx in layers.indices) {
            val updated = layers[idx].copy(volume01 = vol.coerceIn(0f, 1f), enabled = true)
            layers[idx] = updated
            onLayerChanged(updated)
        }
    },
    onSaveLayerVol: () -> Unit = onSaveAll,
    onCloseDialog: () -> Unit = {}
) {
    val activeSlot = if (selectedLayerIdx != slotIdx && selectedLayerIdx in layers.indices) selectedLayerIdx else slotIdx
    val safeIdx = activeSlot.coerceIn(0, (layers.size - 1).coerceAtLeast(0))

    val effectiveSfList = remember(sfItems, savedSfList) {
        val raw = if (sfItems.isNotEmpty()) sfItems else savedSfList
        raw.filterNot(::isFactoryTimbre)
    }

    when (dialog) {
        "pick_sf" -> {
            if (layers.isEmpty() || safeIdx !in layers.indices) return
            val l = layers[safeIdx]
            val activeSfLabel = if (insideSfPresets) {
                selectedSfGroup ?: l.sfLabel.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val ps = presetsCache[safeIdx].orEmpty().ifEmpty {
                presetCache[l.sfPath].orEmpty()
            }

            var searchQuery by remember(dialog, safeIdx, activeSfLabel) { mutableStateOf("") }
            var selectedCategory by remember(dialog, safeIdx) { mutableStateOf("BIBLIOTECA") }
            var favorites by remember { mutableStateOf(setOf<String>()) }

            LaunchedEffect(dialog, safeIdx) {
                onSelectLayer(safeIdx)
                selectedCategory = "BIBLIOTECA"
            }

            val categories = listOf(
                "BIBLIOTECA",
                "TUDO",
                "PIANOS",
                "STRINGS",
                "PADS",
                "SYNTHS",
                "ÓRGÃOS / OUTROS",
                "FAVORITOS",
                "IMPORTADOS"
            )

            val filteredItems = remember(effectiveSfList, searchQuery, selectedCategory, favorites) {
                effectiveSfList.filter { item ->
                    val text = "${item.category} ${item.name} ${item.path}".lowercase(Locale.ROOT)
                    val isImported = "import" in text ||
                        item.path.startsWith("/storage") ||
                        item.path.startsWith("content://") ||
                        item.path.startsWith("/")
                    val keyId = item.path.ifBlank { item.name }
                    val isFav = favorites.contains(keyId)

                    val catMatch = when (selectedCategory) {
                        "BIBLIOTECA", "TUDO" -> true
                        "IMPORTADOS" -> isImported
                        "FAVORITOS" -> isFav
                        "PIANOS" -> "piano" in text || "grand" in text || "rhodes" in text || "dx7" in text
                        "STRINGS" -> "string" in text || "viol" in text || "orchest" in text
                        "PADS" -> "pad" in text || "choir" in text || "ambient" in text
                        "SYNTHS" -> "synth" in text || "lead" in text || "brass" in text
                        "ÓRGÃOS / OUTROS" -> "organ" in text || "hammond" in text ||
                            ("piano" !in text && "string" !in text && "pad" !in text && "synth" !in text)
                        else -> true
                    }

                    val q = searchQuery.trim()
                    val queryMatch = q.isBlank() ||
                        item.name.contains(q, ignoreCase = true) ||
                        item.category.contains(q, ignoreCase = true)

                    catMatch && queryMatch
                }
            }

            val filteredPresets = remember(ps, searchQuery) {
                val q = searchQuery.trim()
                ps.mapIndexedNotNull { idx, name ->
                    if (q.isBlank() || name.contains(q, ignoreCase = true)) idx to name else null
                }
            }

            fun dismissPickSf(restorePreview: Boolean) {
                if (restorePreview && safeIdx in layers.indices) {
                    previewLayerBackup?.let { orig ->
                        val restored = orig.copy(index = safeIdx)
                        layers[safeIdx] = restored
                        onLayerChanged(restored)
                    }
                }
                onClearPreviewBackup()
                onSelectSfGroup(null)
                onSetInsideSfPresets(false)
                onCloseDialog()
            }

            fun selectSoundFontItem(item: SavedSfItem, isSingleDirect: Boolean, groupLabel: String) {
                if (!isSingleDirect) {
                    onSelectSfGroup(groupLabel)
                    onSetInsideSfPresets(true)
                }
                onSelectSfItemForLayer(safeIdx, item)
            }

            Dialog(
                onDismissRequest = { dismissPickSf(restorePreview = true) },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.90f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E141F))
                        .border(1.5.dp, Color(0xFFFFB300), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF261E0D))
                                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(text = "🎛️", fontSize = 14.sp)
                        }

                        Text(
                            text = if (activeSfLabel != null) {
                                "Biblioteca de Timbres · $activeSfLabel"
                            } else {
                                "Biblioteca de Timbres · C${safeIdx + 1}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFCA28),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (activeSfLabel != null) {
                            OutlinedButton(
                                onClick = {
                                    onSetInsideSfPresets(false)
                                    onSelectSfGroup(null)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Voltar", fontSize = 10.sp)
                            }
                        }

                        Button(
                            onClick = {
                                onSetInsideSfPresets(false)
                                onCloseDialog()
                                onPickSfForLayer(safeIdx)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF8F00)),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "+ IMPORTAR VÁRIOS SF2",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF090C10)
                            )
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = { Text("Buscar na biblioteca...", fontSize = 11.sp) },
                            modifier = Modifier.width(180.dp)
                        )

                        OutlinedButton(
                            onClick = { dismissPickSf(restorePreview = true) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("✕", fontSize = 12.sp)
                        }
                    }

                    if (activeSfLabel == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.forEach { cat ->
                                val active = selectedCategory == cat
                                val isImportedChip = cat == "IMPORTADOS"
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            when {
                                                active -> Color(0xFFFFB300)
                                                isImportedChip -> Color(0xFF102A24)
                                                else -> Color(0xFF182234)
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isImportedChip) Color(0xFF26A69A) else Color(0xFF28354B),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable { selectedCategory = cat }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isImportedChip && !active) "• IMPORTADOS" else cat,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            active -> Color(0xFF090C10)
                                            isImportedChip -> Color(0xFF4DB6AC)
                                            else -> Color(0xFFCBD5E1)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (activeSfLabel != null) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 175.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(filteredPresets.size) { idx ->
                                val (pi, pn) = filteredPresets[idx]
                                val selectedPreset = l.presetIndex == pi
                                Row(
                                    modifier = Modifier
                                        .clip(DialogCardShape)
                                        .background(if (selectedPreset) Color(0xFF252419) else Color(0xFF141C2B))
                                        .border(
                                            width = if (selectedPreset) 2.dp else 1.dp,
                                            color = if (selectedPreset) Color(0xFFFFCA28) else Color(0xFF28354B),
                                            shape = DialogCardShape
                                        )
                                        .clickable {
                                            onSelectPresetForLayer(safeIdx, pi, pn)
                                        }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color(0xFF1D283B)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🎹", fontSize = 14.sp)
                                    }
                                    Text(
                                        text = "${pi + 1}. $pn",
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedPreset) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selectedPreset) Color(0xFFFFCA28) else Color(0xFFF8FAFC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selectedPreset) {
                                        Text(
                                            text = "✓",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFFCA28)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 185.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(filteredItems.size) { idx ->
                                val item = filteredItems[idx]
                                val lbl = "${item.category}/${item.name}"
                                val isSingleDirect = item.category.equals("timbres", ignoreCase = true) ||
                                    item.category.equals("avulsos", ignoreCase = true) ||
                                    item.category.equals("diretos", ignoreCase = true) ||
                                    item.name.endsWith(".tmsf", ignoreCase = true) ||
                                    item.name.endsWith(".inst", ignoreCase = true)
                                val isSelectedNow = l.sfPath == item.path && l.enabled
                                val keyId = item.path.ifBlank { item.name }
                                val isFav = favorites.contains(keyId)

                                Row(
                                    modifier = Modifier
                                        .clip(DialogCardShape)
                                        .background(if (isSelectedNow) Color(0xFF252419) else Color(0xFF141C2B))
                                        .border(
                                            width = if (isSelectedNow) 2.dp else 1.dp,
                                            color = if (isSelectedNow) Color(0xFFFFCA28) else Color(0xFF28354B),
                                            shape = DialogCardShape
                                        )
                                        .clickable {
                                            selectSoundFontItem(item, isSingleDirect, lbl)
                                        }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1D283B)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = timbreIconForItem(item), fontSize = 16.sp)
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (isSingleDirect) item.name.substringBeforeLast(".") else item.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelectedNow) Color(0xFFFFCA28) else Color(0xFFF8FAFC),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.category.ifBlank { "SoundFont" },
                                            fontSize = 10.sp,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Text(
                                        text = if (isSelectedNow) "✓" else if (isFav) "★" else "☆",
                                        fontSize = 13.sp,
                                        color = if (isSelectedNow || isFav) Color(0xFFFFCA28) else Color(0xFF64748B),
                                        modifier = Modifier.clickable {
                                            favorites = if (isFav) favorites - keyId else favorites + keyId
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Biblioteca de Timbres · C${safeIdx + 1}: ${l.presetName.ifBlank { "Sem timbre" }}",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (activeSfLabel != null) {
                                "${filteredPresets.size} timbres"
                            } else {
                                "${filteredItems.size} de ${effectiveSfList.size}"
                            },
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Button(
                            onClick = {
                                onSaveAll()
                                onClearPreviewBackup()
                                onSelectSfGroup(null)
                                onSetInsideSfPresets(false)
                                onCloseDialog()
                                Toast.makeText(ctx, "Timbre confirmado!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB300))
                        ) {
                            Text(
                                text = "[ Fechar e Usar ]",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF090C10)
                            )
                        }
                    }
                }
            }
        }

        "slot_config" -> {
            if (layers.isEmpty() || safeIdx !in layers.indices) return
            val l = layers[safeIdx]
            AlertDialog(
                onDismissRequest = onCloseDialog,
                containerColor = Color(0xFF10141C),
                title = { Text("Fader ${safeIdx + 1}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Volume: ${(l.volume01.coerceIn(0f, 1f) * 100).toInt()}%")
                        Slider(
                            value = l.volume01.coerceIn(0f, 1f),
                            onValueChange = { onChangeLayerVol(safeIdx, it.coerceIn(0f, 1f)) },
                            onValueChangeFinished = onSaveLayerVol
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onToggleLayer(safeIdx, !l.enabled) },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (l.enabled) "Desativar" else "Ativar", fontSize = 11.sp) }

                            OutlinedButton(
                                onClick = {
                                    val nextOct = if (l.octaveOffset >= 3) -3 else l.octaveOffset + 1
                                    onUpdateLayerOctave(safeIdx, nextOct.coerceIn(-3, 3))
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Oit (${l.octaveOffset})", fontSize = 11.sp) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateLayerRange(safeIdx, 0, 127)
                                    val maxSlot = layers.size.coerceAtMost(11)
                                    if (maxSlot > 0) {
                                        val target = (0 until maxSlot).firstOrNull {
                                            it != safeIdx && !layers[it].enabled && layers[it].sfPath.isBlank()
                                        } ?: ((safeIdx + 1) % maxSlot)
                                        if (target in layers.indices && target != safeIdx) {
                                            val dup = l.copy(index = target, enabled = true)
                                            layers[target] = dup
                                            onLayerChanged(dup)
                                            if (target >= visibleFaders) {
                                                onUpdateVisibleFaders((target + 1).coerceAtMost(maxSlot))
                                            }
                                        }
                                    }
                                    onSaveAll()
                                    onCloseDialog()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Duplicar", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = {
                                    val cleared = LayerUiState(safeIdx, enabled = false, presetIndex = -1)
                                    layers[safeIdx] = cleared
                                    onLayerChanged(cleared)
                                    if (visibleFaders > 4 && safeIdx == visibleFaders - 1) {
                                        onUpdateVisibleFaders(visibleFaders - 1)
                                    }
                                    onSaveAll()
                                    onCloseDialog()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Limpar", fontSize = 11.sp) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onCloseDialog) { Text("OK") } }
            )
        }

        "midi_learn" -> learnId?.let { id ->
            AlertDialog(
                onDismissRequest = {
                    onCloseDialog()
                    onClearLearn()
                },
                containerColor = Color(0xFF10141C),
                title = {
                    Text(
                        text = "MIDI LEARN · $learnLabel",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB300)
                    )
                },
                text = {
                    KontaktModuleCard(
                        title = "SINAL RECEBIDO",
                        badge = lastMidiSignal,
                        accent = Color(0xFF4FC3F7)
                    ) {
                        Text(
                            text = "Mova um fader/botão no controlador ou informe o CC manualmente (atual: ${midiMap[id] ?: "Nenhum"}).",
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1)
                        )
                        OutlinedTextField(
                            value = ccInput,
                            onValueChange = { onCcInputChange(it.filter(Char::isDigit)) },
                            singleLine = true,
                            label = { Text("CC (0-127)") }
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        ccInput.toIntOrNull()?.coerceIn(0, 127)?.let {
                            midiMap[id] = "CC:$it"
                            onSaveAll()
                        }
                        onCloseDialog()
                        onClearLearn()
                    }) { Text("Salvar") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onCloseDialog()
                        onClearLearn()
                    }) { Text("Cancelar") }
                }
            )
        }

        "backup" -> AlertDialog(
            onDismissRequest = onCloseDialog,
            containerColor = Color(0xFF10141C),
            title = { Text("Backup JSON", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = backupText,
                        onValueChange = onBackupTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { onCopyClipboard("TM Backup", backupText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Copiar", fontSize = 11.sp) }
                        FilledTonalButton(
                            onClick = { onPasteClipboard().takeIf { p -> p.isNotBlank() }?.let(onBackupTextChange) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Colar", fontSize = 11.sp) }
                        Button(
                            onClick = {
                                onImportBackupJson(backupText)?.let { b ->
                                    if (b.profiles.isNotEmpty()) {
                                        onReplaceProfiles(b.profiles)
                                        onSwitchProfile(b.activeProfile.ifBlank { b.profiles.keys.first() }, false)
                                    }
                                    if (b.scenes.isNotEmpty()) {
                                        onReplaceScenes(b.scenes)
                                        onApplyScene(b.activeScene.ifBlank { b.scenes.keys.first() })
                                    }
                                    onSaveAll()
                                    onCloseDialog()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restaurar", fontSize = 11.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onCloseDialog) { Text("Fechar") } }
        )
    }
}
