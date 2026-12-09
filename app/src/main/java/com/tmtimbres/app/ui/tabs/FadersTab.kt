package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.SavedSfItem
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktLevelMeter
import com.tmtimbres.app.ui.KontaktModuleCard
import com.tmtimbres.app.ui.Mini61KeyVisualizer

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@Composable
fun FadersTab(
    layers: List<LayerUiState>,
    selectedLayerIdx: Int,
    onSelectLayer: (Int) -> Unit,
    masterVol: Float,
    masterMeter01: Float,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onChangeMasterVol: (Float) -> Unit,
    onSaveMasterVol: (Float) -> Unit,
    panicAllNotes: () -> Unit,
    pressedNotes: List<Int>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    scenes: Map<String, List<LayerUiState>>,
    activeScene: String,
    onApplyScene: (String) -> Unit,
    onSaveScene: (String) -> Unit,
    profiles: Map<String, Map<String, String>>,
    activeProfile: String,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    savedSfList: List<SavedSfItem>,
    presetCache: Map<String, List<String>>,
    onPickSfForLayer: (Int) -> Unit,
    onSelectSfItemForLayer: (Int, SavedSfItem) -> Unit,
    onSelectPresetForLayer: (Int, Int, String) -> Unit,
    onToggleLayer: (Int, Boolean) -> Unit,
    onUpdateLayerRange: (Int, Int, Int) -> Unit,
    onUpdateLayerOctave: (Int, Int) -> Unit,
    onChangeLayerVol: (Int, Float) -> Unit,
    onSaveLayerVol: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selLayer = layers.getOrElse(selectedLayerIdx) { layers.first() }
    var sfSearch by remember { mutableStateOf("") }
    var sfFolderFilter by remember { mutableStateOf("TODOS") }
    var sfBrowserItem by remember { mutableStateOf<SavedSfItem?>(null) }
    var sceneInput by remember { mutableStateOf(activeScene) }
    var profileInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onToggleMute,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (muted) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                )
            ) { Text(if (muted) "MUTED" else "AUDIO ON", fontWeight = FontWeight.Bold) }

            Button(
                onClick = panicAllNotes,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
            ) { Text("PANIC", fontWeight = FontWeight.Bold) }

            Text("VOL ${(masterVol * 100).toInt()}%", fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
            Slider(
                value = masterVol,
                onValueChange = onChangeMasterVol,
                onValueChangeFinished = { onSaveMasterVol(masterVol) },
                modifier = Modifier.width(120.dp)
            )
        }

        KontaktLevelMeter(level01 = masterMeter01, muted = muted)

        Mini61KeyVisualizer(
            pressedNotes = pressedNotes,
            activeLayers = layers.filter { it.enabled && it.presetIndex >= 0 },
            onPressNote = onPressNote,
            onReleaseNote = onReleaseNote
        )

        KontaktModuleCard(title = "CENAS RÁPIDAS", badge = activeScene, accent = Color(0xFF4FC3F7)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                scenes.keys.forEach { sName ->
                    FilterChip(
                        selected = sName == activeScene,
                        onClick = { sceneInput = sName; onApplyScene(sName) },
                        label = { Text(sName, fontSize = 11.sp) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = sceneInput,
                    onValueChange = { sceneInput = it },
                    singleLine = true,
                    label = { Text("Nome da cena") },
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { if (sceneInput.isNotBlank()) onSaveScene(sceneInput.trim()) }) { Text("Salvar") }
            }
        }

        KontaktModuleCard(title = "PERFIS MIDI", badge = activeProfile, accent = Color(0xFFFFB300)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                profiles.keys.forEach { pName ->
                    FilterChip(
                        selected = pName == activeProfile,
                        onClick = { onSelectProfile(pName) },
                        label = { Text(pName, fontSize = 11.sp) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = profileInput,
                    onValueChange = { profileInput = it },
                    singleLine = true,
                    label = { Text("Novo perfil MIDI") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    if (profileInput.isNotBlank()) {
                        onCreateProfile(profileInput.trim())
                        profileInput = ""
                    }
                }) { Text("Criar") }
            }
        }

        KontaktModuleCard(title = "FADERS DE CAMADA (12)", badge = "C${selectedLayerIdx + 1}", accent = Color(0xFF66BB6A)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                layers.forEach { l ->
                    val isSel = l.index == selectedLayerIdx
                    Column(
                        Modifier
                            .width(70.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) Color(0xFF202A3B) else Color(0xFF0E131B))
                            .border(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) Color(0xFFFFB300) else Color(0xFF242E3E),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectLayer(l.index); sfBrowserItem = null }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "C${l.index + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (l.enabled) Color(0xFFFFCA28) else Color(0xFF78909C)
                        )
                        ChannelFader(
                            value = l.volume01,
                            active = l.enabled && l.presetIndex >= 0,
                            onChange = { v -> onChangeLayerVol(l.index, v) },
                            onDone = onSaveLayerVol,
                            onLongPress = { onToggleLayer(l.index, !l.enabled) },
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                        )
                        Text(
                            if (l.presetName.isNotBlank()) l.presetName else "Vazio",
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color(0xFFE2E8F0)
                        )
                        Text(
                            "${(l.volume01 * 100).toInt()}%",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }

        KontaktModuleCard(
            title = "CAMADA C${selectedLayerIdx + 1} — TIMBRES & ZONA",
            badge = if (selLayer.enabled) "ATIVA" else "MUTE",
            accent = Color(0xFFFF7043)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onToggleLayer(selectedLayerIdx, !selLayer.enabled) }) {
                    Text(if (selLayer.enabled) "Desativar Camada" else "Ativar Camada")
                }
                OutlinedButton(onClick = { onPickSfForLayer(selectedLayerIdx) }) {
                    Text("Arquivo .SF2")
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("TODOS", "PIANO", "PAD", "SYNTH", "LEAD", "BASS", "ORGAN", "OUTROS").forEach { cat ->
                    FilterChip(
                        selected = sfFolderFilter == cat,
                        onClick = { sfFolderFilter = cat; sfBrowserItem = null },
                        label = { Text(cat, fontSize = 10.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = sfSearch,
                onValueChange = { sfSearch = it },
                singleLine = true,
                label = { Text("Buscar timbre ou SoundFont...") },
                modifier = Modifier.fillMaxWidth()
            )

            val activeFolder = sfBrowserItem
            if (activeFolder != null) {
                val folderPresets = presetCache[activeFolder.path].orEmpty()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { sfBrowserItem = null },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("← Voltar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        activeFolder.name,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFCA28),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    Text("${folderPresets.size} timbres", fontSize = 10.sp, color = Color(0xFF94A3B8))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0A0E14))
                        .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(8.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(folderPresets) { idx, pName ->
                        val isCur = selLayer.sfPath == activeFolder.path && selLayer.presetIndex == idx
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isCur) Color(0xFF233046) else Color(0xFF131923))
                                .clickable {
                                    onSelectSfItemForLayer(selectedLayerIdx, activeFolder)
                                    onSelectPresetForLayer(selectedLayerIdx, idx, pName)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${idx + 1}. $pName",
                                fontSize = 11.sp,
                                fontWeight = if (isCur) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isCur) Color(0xFFFFCA28) else Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isCur) {
                                Text("EM USO", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF66BB6A))
                            }
                        }
                    }
                }
            } else {
                val filteredSf = remember(savedSfList, sfFolderFilter, sfSearch) {
                    savedSfList.filter { item ->
                        val catOk = sfFolderFilter == "TODOS" || item.category.equals(sfFolderFilter, true)
                        val q = sfSearch.trim()
                        val qOk = q.isEmpty() ||
                            item.name.contains(q, true) ||
                            item.category.contains(q, true)
                        catOk && qOk
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0A0E14))
                        .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(8.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filteredSf.isEmpty()) {
                        item {
                            Text(
                                "Nenhum SoundFont encontrado.",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        items(filteredSf, key = { it.path }) { item ->
                            val presets = presetCache[item.path].orEmpty()
                            val hasMultiplePresets = presets.size > 1
                            val isSelectedSingle = selLayer.sfPath == item.path && !hasMultiplePresets

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelectedSingle) Color(0xFF233046) else Color(0xFF131923))
                                    .clickable {
                                        if (hasMultiplePresets) {
                                            sfBrowserItem = item
                                        } else {
                                            onSelectSfItemForLayer(selectedLayerIdx, item)
                                            if (presets.isNotEmpty()) {
                                                onSelectPresetForLayer(selectedLayerIdx, 0, presets.first())
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelectedSingle) Color(0xFFFFCA28) else Color(0xFFF1F5F9),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (hasMultiplePresets) {
                                            "PASTA (${presets.size}) >"
                                        } else {
                                            presets.firstOrNull() ?: item.category
                                        },
                                        fontSize = 9.sp,
                                        fontWeight = if (hasMultiplePresets) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (hasMultiplePresets) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Min: ${noteName(selLayer.minKey)} (${selLayer.minKey})", fontSize = 11.sp)
                Text("Max: ${noteName(selLayer.maxKey)} (${selLayer.maxKey})", fontSize = 11.sp)
                Text("Oitava: ${selLayer.octaveOffset}", fontSize = 11.sp)
            }
            Slider(
                value = selLayer.minKey.toFloat(),
                onValueChange = { v ->
                    val minV = v.toInt().coerceIn(0, selLayer.maxKey)
                    onUpdateLayerRange(selectedLayerIdx, minV, selLayer.maxKey)
                },
                valueRange = 0f..127f
            )
            Slider(
                value = selLayer.maxKey.toFloat(),
                onValueChange = { v ->
                    val maxV = v.toInt().coerceIn(selLayer.minKey, 127)
                    onUpdateLayerRange(selectedLayerIdx, selLayer.minKey, maxV)
                },
                valueRange = 0f..127f
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onUpdateLayerOctave(selectedLayerIdx, (selLayer.octaveOffset - 1).coerceIn(-3, 3)) }) {
                    Text("-1 Oit")
                }
                OutlinedButton(onClick = { onUpdateLayerOctave(selectedLayerIdx, (selLayer.octaveOffset + 1).coerceIn(-3, 3)) }) {
                    Text("+1 Oit")
                }
                Text("Camada: ${selLayer.presetName.ifBlank { "Sem timbre" }}", fontSize = 11.sp, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
