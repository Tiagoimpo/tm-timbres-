package com.tmtimbres.app.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktModuleCard

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

private fun isBlackKey(midi: Int): Boolean {
    return when (midi % 12) {
        1, 3, 6, 8, 10 -> true
        else -> false
    }
}

@Composable
fun FadersTab(
    layers: List<LayerUiState>,
    visibleFaders: Int,
    onUpdateVisibleFaders: (Int) -> Unit,
    sceneNames: List<String>,
    activeScene: String,
    onApplyScene: (String) -> Unit,
    masterVol: Float,
    muted: Boolean,
    onMasterVolChange: (Float) -> Unit,
    onMasterVolDone: () -> Unit,
    onToggleMute: () -> Unit,
    midiMap: Map<String, String>,
    pressedNotes: List<Int>,
    onExecControl: (String) -> Unit,
    onOpenSlotConfig: (Int) -> Unit,
    onOpenSfSelector: (Int) -> Unit,
    onStartMidiLearn: (String, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onSaveAll: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember { mutableIntStateOf(0) }
    var openMenuIdx by remember { mutableStateOf<Int?>(null) }
    var soloLayerIdx by remember { mutableStateOf<Int?>(null) }
    var baseOctaveOffset by remember { mutableIntStateOf(0) }
    var sustainLatch by remember { mutableStateOf(false) }

    val safeSelectedIdx = selectedIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val shownLayers = layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))
    val menuLayer = openMenuIdx
        ?.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
        ?.let { layers.getOrNull(it) }

    // Launchkey 49: C2 (36) até C6 (84) -> 49 notas (29 brancas, 20 pretas)
    val startMidi = (36 + baseOctaveOffset * 12).coerceIn(12, 72)
    val endMidi = (startMidi + 48).coerceIn(24, 120)
    val all49Notes = remember(startMidi, endMidi) { (startMidi..endMidi).toList() }
    val whiteNotes = remember(all49Notes) { all49Notes.filter { !isBlackKey(it) } }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val isLandscape = maxWidth > maxHeight
        val faderRowHeight = if (isLandscape) 182.dp else 224.dp
        val keyboardHeight = if (isLandscape) 88.dp else 108.dp
        val whiteKeyWidth = if (isLandscape) 32.dp else 34.dp
        val blackKeyWidth = (whiteKeyWidth * 0.62f)
        val blackKeyHeight = (keyboardHeight * 0.60f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KontaktModuleCard(
                title = "FADERS DE CAMADA (${shownLayers.size})",
                badge = "C${safeSelectedIdx + 1}",
                accent = Color(0xFF66BB6A)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(faderRowHeight)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shownLayers.forEach { layer ->
                        val isSelected = layer.index == safeSelectedIdx
                        val isMenuOpen = openMenuIdx == layer.index
                        val ccBadge = midiMap["slot_${layer.index + 1}_vol"] ?: "CC"
                        val isSolo = soloLayerIdx == layer.index

                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected || isMenuOpen) Color(0xFF202A3B) else Color(0xFF0E131B))
                                .border(
                                    width = if (isMenuOpen || isSelected) 1.5.dp else 1.dp,
                                    color = when {
                                        isSolo -> Color(0xFF29B6F6)
                                        isMenuOpen || isSelected -> Color(0xFFFFB300)
                                        else -> Color(0xFF242E3E)
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    selectedIdx = layer.index
                                    openMenuIdx = if (openMenuIdx == layer.index) null else layer.index
                                }
                                .padding(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            // Topo: Camada + ON/OFF
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "C${layer.index + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (layer.enabled) Color(0xFFFFCA28) else Color(0xFF78909C)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (layer.enabled) Color(0xFF1B5E20) else Color(0xFF37474F))
                                        .clickable {
                                            selectedIdx = layer.index
                                            val next = !layer.enabled
                                            onLayerChanged(layer.copy(enabled = next))
                                            onSaveAll()
                                            if (!next) onExecControl("panic")
                                        }
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = if (layer.enabled) "ON" else "OFF",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            // Botão de timbre
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF1A2232))
                                    .clickable {
                                        selectedIdx = layer.index
                                        onOpenSfSelector(layer.index)
                                    }
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (layer.presetName.isNotBlank()) layer.presetName else "+ Timbre",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color(0xFFFFCA28)
                                )
                            }

                            // Botão de opções no mesmo estilo do seletor de timbre
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isMenuOpen) Color(0xFF2D3B52) else Color(0xFF151C28))
                                    .border(
                                        width = 1.dp,
                                        color = if (isMenuOpen) Color(0xFFFFCA28) else Color(0xFF2C3A4F),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .clickable {
                                        selectedIdx = layer.index
                                        openMenuIdx = if (openMenuIdx == layer.index) null else layer.index
                                    }
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isMenuOpen) "Opções ▴" else "Opções ▾",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color(0xFFE2E8F0)
                                )
                            }

                            // Fader vertical
                            ChannelFader(
                                value = layer.volume01,
                                active = layer.enabled && layer.presetIndex >= 0,
                                onChange = { v ->
                                    selectedIdx = layer.index
                                    onLayerChanged(layer.copy(volume01 = v, enabled = true))
                                },
                                onDone = onSaveAll,
                                onLongPress = {
                                    selectedIdx = layer.index
                                    openMenuIdx = layer.index
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 1.dp)
                            )

                            // Rodapé: CC + %
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ccBadge,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color(0xFF90CAF9),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(layer.volume01 * 100).toInt()}%",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                // Painel de opções da camada selecionada (abre ao tocar em Opções ▾ ou no fader)
                AnimatedVisibility(visible = menuLayer != null) {
                    menuLayer?.let { layer ->
                        val volControlId = "slot_${layer.index + 1}_vol"
                        val toggleControlId = "slot_${layer.index + 1}_toggle"
                        val isSolo = soloLayerIdx == layer.index

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF131A26))
                                .border(1.dp, Color(0xFF2B384E), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "C${layer.index + 1} · ${layer.presetName.ifBlank { "Sem timbre" }} (${noteName(layer.minKey)}..${noteName(layer.maxKey)})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFCA28),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = {
                                        if (isSolo) {
                                            soloLayerIdx = null
                                        } else {
                                            soloLayerIdx = layer.index
                                            layers.forEachIndexed { i, item ->
                                                val shouldEnable = i == layer.index
                                                if (item.enabled != shouldEnable) {
                                                    val updated = item.copy(enabled = shouldEnable)
                                                    onLayerChanged(updated)
                                                }
                                            }
                                            onSaveAll()
                                        }
                                    }
                                ) {
                                    Text(if (isSolo) "SOLO ON" else "SOLO", fontSize = 10.sp)
                                }
                                Spacer(Modifier.width(4.dp))
                                Button(
                                    onClick = {
                                        soloLayerIdx = null
                                        val next = !layer.enabled
                                        onLayerChanged(layer.copy(enabled = next))
                                        onSaveAll()
                                        if (!next) onExecControl("panic")
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (layer.enabled) Color(0xFF2E7D32) else Color(0xFF455A64)
                                    )
                                ) {
                                    Text(if (layer.enabled) "ATIVA" else "MUTE", fontSize = 10.sp)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(onClick = { onOpenSfSelector(layer.index) }) {
                                    Text("Timbre", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { onOpenSlotConfig(layer.index) }) {
                                    Text("Config / Duplicar", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = {
                                    val nextOct = (layer.octaveOffset - 1).coerceIn(-3, 3)
                                    onLayerChanged(layer.copy(octaveOffset = nextOct))
                                    onSaveAll()
                                }) {
                                    Text("Oit -", fontSize = 11.sp)
                                }
                                Text(
                                    text = "Oct ${layer.octaveOffset}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE2E8F0)
                                )
                                OutlinedButton(onClick = {
                                    val nextOct = (layer.octaveOffset + 1).coerceIn(-3, 3)
                                    onLayerChanged(layer.copy(octaveOffset = nextOct))
                                    onSaveAll()
                                }) {
                                    Text("Oit +", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = {
                                    soloLayerIdx = null
                                    onLayerChanged(
                                        layer.copy(
                                            octaveOffset = 0,
                                            minKey = 0,
                                            maxKey = 127,
                                            volume01 = 0.80f,
                                            enabled = true
                                        )
                                    )
                                    onSaveAll()
                                }) {
                                    Text("Reset", fontSize = 11.sp)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = {
                                    onStartMidiLearn(toggleControlId, "C${layer.index + 1} Liga/Desl")
                                }) {
                                    Text("MIDI On/Off: ${midiMap[toggleControlId] ?: "Learn"}", fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = {
                                    onStartMidiLearn(volControlId, "C${layer.index + 1} Volume")
                                }) {
                                    Text("CC Vol: ${midiMap[volControlId] ?: "Learn"}", fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = {
                                    onLayerChanged(layer.copy(minKey = 24, maxKey = 60, enabled = true))
                                    onSaveAll()
                                }) {
                                    Text("Split Esq", fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = {
                                    onLayerChanged(layer.copy(minKey = 60, maxKey = 96, enabled = true))
                                    onSaveAll()
                                }) {
                                    Text("Split Dir", fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = {
                                    onLayerChanged(layer.copy(minKey = 0, maxKey = 127, enabled = true))
                                    onSaveAll()
                                }) {
                                    Text("Full", fontSize = 10.sp)
                                }
                                Text(
                                    text = "Fechar",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFCA28),
                                    modifier = Modifier
                                        .clickable { openMenuIdx = null }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Teclado de 49 teclas (C2 - C6) com altura controlada para vertical e horizontal
            KontaktModuleCard(
                title = "TECLADO 49 TECLAS (${noteName(startMidi)} – ${noteName(endMidi)})",
                badge = if (sustainLatch) "SUSTAIN ON" else "49 KEYS",
                accent = Color(0xFFFFB300)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val next = !sustainLatch
                                sustainLatch = next
                                onExecControl(if (next) "sustain" else "panic")
                                if (!next) onReleaseNote(0)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sustainLatch) Color(0xFFE65100) else Color(0xFF1E293B)
                            )
                        ) {
                            Text("SUSTAIN", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = {
                            baseOctaveOffset = (baseOctaveOffset - 1).coerceIn(-1, 2)
                        }) {
                            Text("Oit -", fontSize = 10.sp)
                        }
                        Text(
                            text = "Oct ${if (baseOctaveOffset >= 0) "+$baseOctaveOffset" else "$baseOctaveOffset"}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE2E8F0)
                        )
                        OutlinedButton(onClick = {
                            baseOctaveOffset = (baseOctaveOffset + 1).coerceIn(-1, 2)
                        }) {
                            Text("Oit +", fontSize = 10.sp)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(keyboardHeight)
                        .horizontalScroll(rememberScrollState())
                ) {
                    Row(modifier = Modifier.height(keyboardHeight)) {
                        whiteNotes.forEach { wNote ->
                            val isPressed = pressedNotes.contains(wNote)
                            val hasBlackAfter = (wNote + 1) <= endMidi && isBlackKey(wNote + 1)
                            val blackPressed = pressedNotes.contains(wNote + 1)

                            Box(modifier = Modifier.width(whiteKeyWidth).fillMaxHeight()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(end = 1.dp)
                                        .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                                        .background(if (isPressed) Color(0xFFFFCA28) else Color(0xFFF1F5F9))
                                        .clickable(
                                            onClick = {
                                                onPressNote(wNote, 0.85f)
                                                if (!sustainLatch) onReleaseNote(wNote)
                                            }
                                        ),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    if (wNote % 12 == 0) {
                                        Text(
                                            text = noteName(wNote),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF334155),
                                            modifier = Modifier.padding(bottom = 3.dp)
                                        )
                                    }
                                }

                                if (hasBlackAfter) {
                                    Box(
                                        modifier = Modifier
                                            .width(blackKeyWidth)
                                            .height(blackKeyHeight)
                                            .align(Alignment.TopEnd)
                                            .offset(x = blackKeyWidth * 0.5f)
                                            .zIndex(2f)
                                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .background(if (blackPressed) Color(0xFFFF8F00) else Color(0xFF0F172A))
                                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .clickable(
                                                onClick = {
                                                    onPressNote(wNote + 1, 0.85f)
                                                    if (!sustainLatch) onReleaseNote(wNote + 1)
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
