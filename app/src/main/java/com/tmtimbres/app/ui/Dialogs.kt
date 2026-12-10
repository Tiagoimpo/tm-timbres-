package com.tmtimbres.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.BackupBundle
import com.tmtimbres.app.model.LayerSfLoadResult
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.model.SavedSfItem

@Composable
fun TmAppDialogs(
    ctx: Context,
    dialog: String?,
    slotIdx: Int,
    layers: MutableList<LayerUiState>,
    visibleFaders: Int,
    onUpdateVisibleFaders: (Int) -> Unit,
    sfItems: List<SavedSfItem>,
    presetsCache: MutableMap<Int, List<String>>,
    previewLayerBackup: LayerUiState?,
    onClearPreviewBackup: () -> Unit,
    selectedSfGroup: String?,
    onSelectSfGroup: (String?) -> Unit,
    insideSfPresets: Boolean,
    onSetInsideSfPresets: (Boolean) -> Unit,
    onLaunchSfPicker: () -> Unit,
    onLoadLayerSfPath: (Int, String, String, (LayerSfLoadResult) -> Unit) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onSaveAll: () -> Unit,
    learnId: String?,
    learnLabel: String,
    lastMidiSignal: String,
    midiMap: MutableMap<String, String>,
    ccInput: String,
    onCcInputChange: (String) -> Unit,
    onClearLearn: () -> Unit,
    backupText: String,
    onBackupTextChange: (String) -> Unit,
    onCopyClipboard: (String, String) -> Unit,
    onPasteClipboard: () -> String,
    onImportBackupJson: (String) -> BackupBundle?,
    onSwitchProfile: (String, Boolean) -> Unit,
    onReplaceProfiles: (Map<String, Map<String, String>>) -> Unit,
    onReplaceScenes: (Map<String, List<LayerUiState>>) -> Unit,
    onApplyScene: (String) -> Unit,
    onCloseDialog: () -> Unit
) {
    when (dialog) {
        "pick_sf" -> {
            val l = layers[slotIdx]
            val activeSfLabel = if (insideSfPresets) {
                selectedSfGroup ?: l.sfLabel.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val ps = presetsCache[slotIdx].orEmpty()

            AlertDialog(
                onDismissRequest = {
                    previewLayerBackup?.let { orig ->
                        layers[slotIdx] = orig
                        onLayerChanged(orig)
                    }
                    onClearPreviewBackup()
                    onSelectSfGroup(null)
                    onSetInsideSfPresets(false)
                    onCloseDialog()
                },
                containerColor = Color(0xFF10141C),
                title = {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (activeSfLabel != null) "Slot ${slotIdx + 1} · $activeSfLabel"
                            else "Slot ${slotIdx + 1} · Timbres",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFFFFCA28),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (activeSfLabel != null) {
                                OutlinedButton(
                                    onClick = {
                                        onSetInsideSfPresets(false)
                                        onSelectSfGroup(null)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(28.dp)
                                ) { Text("Voltar", fontSize = 10.sp) }
                            }
                            FilledTonalButton(
                                onClick = {
                                    onSetInsideSfPresets(false)
                                    onCloseDialog()
                                    onLaunchSfPicker()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.height(28.dp)
                            ) { Text("+ .sf2", fontSize = 10.sp) }
                        }
                    }
                },
                text = {
                    LazyColumn(
                        Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (activeSfLabel != null) {
                            itemsIndexed(ps) { pi, pn ->
                                val selectedPreset = l.presetIndex == pi
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selectedPreset) Color(0xFF243146) else Color(0xFF161C27))
                                        .border(
                                            1.dp,
                                            if (selectedPreset) Color(0xFFFFB300) else Color(0xFF263042),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            val updated = l.copy(presetIndex = pi, presetName = pn, enabled = true)
                                            layers[slotIdx] = updated
                                            onLayerChanged(updated)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${pi + 1}. $pn",
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedPreset) FontWeight.Bold else FontWeight.Normal,
                                        color = Color(0xFFF8FAFC),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selectedPreset) {
                                        Text(
                                            "ATIVO",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFFCA28)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(sfItems) { item ->
                                val lbl = "${item.category}/${item.name}"
                                val isSingleDirect = item.category.equals("timbres", ignoreCase = true) ||
                                    item.category.equals("avulsos", ignoreCase = true) ||
                                    item.category.equals("diretos", ignoreCase = true) ||
                                    item.name.endsWith(".tmsf", ignoreCase = true) ||
                                    item.name.endsWith(".inst", ignoreCase = true)
                                val isSelectedNow = l.sfPath == item.path && l.enabled

                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelectedNow) Color(0xFF243146) else Color(0xFF161C27))
                                        .border(
                                            1.dp,
                                            if (isSelectedNow) Color(0xFFFFB300) else Color(0xFF263042),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            if (isSingleDirect) {
                                                val cleanTitle = item.name.substringBeforeLast(".")
                                                val updated = l.copy(
                                                    sfPath = item.path,
                                                    sfLabel = lbl,
                                                    presetIndex = 0,
                                                    presetName = cleanTitle,
                                                    enabled = true
                                                )
                                                layers[slotIdx] = updated
                                                onLayerChanged(updated)
                                                onLoadLayerSfPath(slotIdx, item.path, lbl) { r ->
                                                    if (r.ok && r.presets.isNotEmpty()) {
                                                        presetsCache[slotIdx] = r.presets
                                                    }
                                                }
                                            } else {
                                                onSelectSfGroup(lbl)
                                                onSetInsideSfPresets(true)
                                                onLoadLayerSfPath(slotIdx, item.path, lbl) { r ->
                                                    if (r.ok) {
                                                        presetsCache[slotIdx] = r.presets
                                                        val updated = l.copy(
                                                            sfPath = r.path,
                                                            sfLabel = r.label,
                                                            presetIndex = 0,
                                                            presetName = r.presets.firstOrNull() ?: "Timbre 1",
                                                            enabled = true
                                                        )
                                                        layers[slotIdx] = updated
                                                        onLayerChanged(updated)
                                                    }
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isSingleDirect) item.name.substringBeforeLast(".") else "[${item.category}] ${item.name}",
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelectedNow) FontWeight.Bold else FontWeight.Normal,
                                        color = Color(0xFFF8FAFC),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSingleDirect) {
                                        Text(
                                            if (isSelectedNow) "SELECIONADO" else "USAR",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF4CAF50)
                                        )
                                    } else {
                                        Text(
                                            "ABRIR >",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFFCA28)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveAll()
                        onClearPreviewBackup()
                        onSelectSfGroup(null)
                        onSetInsideSfPresets(false)
                        onCloseDialog()
                        Toast.makeText(ctx, "Timbre confirmado!", Toast.LENGTH_SHORT).show()
                    }) { Text("Concluir") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        previewLayerBackup?.let { orig ->
                            layers[slotIdx] = orig
                            onLayerChanged(orig)
                        }
                        onClearPreviewBackup()
                        onSelectSfGroup(null)
                        onSetInsideSfPresets(false)
                        onCloseDialog()
                    }) { Text("Cancelar") }
                }
            )
        }

        "slot_config" -> {
            val l = layers[slotIdx]
            AlertDialog(
                onDismissRequest = onCloseDialog,
                containerColor = Color(0xFF10141C),
                title = { Text("Fader ${slotIdx + 1}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Volume: ${(l.volume01 * 100).toInt()}%")
                        androidx.compose.material3.Slider(
                            l.volume01,
                            { layers[slotIdx] = l.copy(volume01 = it, enabled = true).also(onLayerChanged) },
                            onValueChangeFinished = onSaveAll
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val target = (0 until 11).firstOrNull { it != slotIdx && !layers[it].enabled && layers[it].sfPath.isBlank() }
                                        ?: ((slotIdx + 1) % 11)
                                    layers[target] = l.copy(index = target, enabled = true).also(onLayerChanged)
                                    if (target >= visibleFaders) onUpdateVisibleFaders((target + 1).coerceAtMost(11))
                                    onSaveAll()
                                    onCloseDialog()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Duplicar", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = {
                                    layers[slotIdx] = LayerUiState(slotIdx, enabled = false, presetIndex = -1).also(onLayerChanged)
                                    if (visibleFaders > 4 && slotIdx == visibleFaders - 1) onUpdateVisibleFaders(visibleFaders - 1)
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
                title = { Text("MIDI LEARN · $learnLabel", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
                text = {
                    KontaktModuleCard(title = "SINAL RECEBIDO", badge = lastMidiSignal, accent = Color(0xFF4FC3F7)) {
                        Text("Mova um fader/botão no controlador ou informe o CC manualmente (atual: ${midiMap[id] ?: "Nenhum"}).", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                        OutlinedTextField(ccInput, { onCcInputChange(it.filter(Char::isDigit)) }, singleLine = true, label = { Text("CC (0-127)") })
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
                        backupText,
                        onBackupTextChange,
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { onCopyClipboard("TM Backup", backupText) }, Modifier.weight(1f)) { Text("Copiar", fontSize = 11.sp) }
                        FilledTonalButton(onClick = { onPasteClipboard().takeIf { p -> p.isNotBlank() }?.let(onBackupTextChange) }, Modifier.weight(1f)) { Text("Colar", fontSize = 11.sp) }
                        Button(onClick = {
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
                        }, Modifier.weight(1f)) { Text("Restaurar", fontSize = 11.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onCloseDialog) { Text("Fechar") } }
        )
    }
}
