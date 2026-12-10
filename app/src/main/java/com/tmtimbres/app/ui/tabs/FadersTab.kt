package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktLevelMeter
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
private fun Piano88KeysBar(
    pressedNotes: List<Int>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val startMidi = 21 // A0
    val endMidi = 108  // C8 (88 teclas: 21..108)
    val whiteNotes = (startMidi..endMidi).filter { !isBlackKey(it) }
    val whiteWidth = 22.dp
    val blackWidth = 14.dp
    val totalHeight = 96.dp
    val blackHeight = 58.dp
    val pressedSet = remember(pressedNotes) { pressedNotes.toSet() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0A0D12))
                .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.Top
        ) {
            whiteNotes.forEachIndexed { idx, wMidi ->
                val hasSharpAfter = (wMidi + 1) <= endMidi && isBlackKey(wMidi + 1)
                val bMidi = wMidi + 1
                val wPressed = wMidi in pressedSet
                val bPressed = bMidi in pressedSet

                Box(
                    modifier = Modifier
                        .width(whiteWidth)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 1.dp)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (wPressed) Color(0xFFFFB300) else Color(0xFFF8FAFC))
                            .pointerInput(wMidi) {
                                detectTapGestures(
                                    onPress = {
                                        onPressNote(wMidi, 0.85f)
                                        tryAwaitRelease()
                                        onReleaseNote(wMidi)
                                    }
                                )
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (wMidi % 12 == 0 || wMidi == startMidi) {
                            Text(
                                text = noteName(wMidi),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (wPressed) Color(0xFF0F172A) else Color(0xFF475569),
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }

                    if (hasSharpAfter && idx < whiteNotes.lastIndex) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = -(blackWidth / 2))
                                .width(blackWidth)
                                .height(blackHeight)
                                .zIndex(2f)
                                .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(if (bPressed) Color(0xFFFF7043) else Color(0xFF141A24))
                                .border(1.dp, Color(0xFF05070A), RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                                .pointerInput(bMidi) {
                                    detectTapGestures(
                                        onPress = {
                                            onPressNote(bMidi, 0.85f)
                                            tryAwaitRelease()
                                            onReleaseNote(bMidi)
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }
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
    var selectedIdx by remember { mutableStateOf(0) }
    val safeSelectedIdx = selectedIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val selLayer = layers.getOrNull(safeSelectedIdx)
    val shownLayers = layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))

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
                onClick = { onExecControl("panic") },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
            ) { Text("PANIC", fontWeight = FontWeight.Bold) }

            Text("VOL ${(masterVol * 100).toInt()}%", fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
            Slider(
                value = masterVol,
                onValueChange = onMasterVolChange,
                onValueChangeFinished = onMasterVolDone,
                modifier = Modifier.width(120.dp)
            )

            OutlinedButton(onClick = { onUpdateVisibleFaders((visibleFaders - 1).coerceIn(1, 12)) }) {
                Text("- Fader", fontSize = 10.sp)
            }
            Text("${shownLayers.size} Faders", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { onUpdateVisibleFaders((visibleFaders + 1).coerceIn(1, 12)) }) {
                Text("+ Fader", fontSize = 10.sp)
            }
        }

        KontaktLevelMeter(level01 = if (muted) 0f else masterVol, muted = muted)

        if (sceneNames.isNotEmpty()) {
            KontaktModuleCard(title = "CENAS RÁPIDAS", badge = activeScene, accent = Color(0xFF4FC3F7)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sceneNames.forEach { sName ->
                        FilterChip(
                            selected = sName == activeScene,
                            onClick = { onApplyScene(sName) },
                            label = { Text(sName, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        KontaktModuleCard(
            title = "FADERS DE CAMADA (${shownLayers.size})",
            badge = "C${safeSelectedIdx + 1}",
            accent = Color(0xFF66BB6A)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shownLayers.forEach { l ->
                    val isSel = l.index == safeSelectedIdx
                    val ccBadge = midiMap["slot_${l.index + 1}_vol"] ?: "CC"
                    Column(
                        Modifier
                            .width(76.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) Color(0xFF202A3B) else Color(0xFF0E131B))
                            .border(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) Color(0xFFFFB300) else Color(0xFF242E3E),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedIdx = l.index }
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1A2232))
                                .clickable {
                                    selectedIdx = l.index
                                    onOpenSfSelector(l.index)
                                }
                                .padding(horizontal = 3.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (l.presetName.isNotBlank()) l.presetName else "+ Timbre",
                                fontSize = 8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color(0xFFFFCA28)
                            )
                        }
                        ChannelFader(
                            value = l.volume01,
                            active = l.enabled && l.presetIndex >= 0,
                            onChange = { v ->
                                onLayerChanged(l.copy(volume01 = v, enabled = true))
                            },
                            onDone = onSaveAll,
                            onLongPress = {
                                selectedIdx = l.index
                                onStartMidiLearn("slot_${l.index + 1}_vol", "C${l.index + 1} Volume")
                            },
                            modifier = Modifier.weight(1f).padding(vertical = 3.dp)
                        )
                        Text(
                            ccBadge,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color(0xFF90CAF9)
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

        if (selLayer != null) {
            val volControlId = "slot_${safeSelectedIdx + 1}_vol"
            val toggleControlId = "slot_${safeSelectedIdx + 1}_toggle"

            KontaktModuleCard(
                title = "CAMADA C${safeSelectedIdx + 1} — TIMBRE & CONTROLE",
                badge = if (selLayer.enabled) "ATIVA" else "MUTE",
                accent = Color(0xFFFF7043)
            ) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { onOpenSfSelector(safeSelectedIdx) }) {
                        Text("Escolher Timbre")
                    }
                    OutlinedButton(onClick = { onOpenSlotConfig(safeSelectedIdx) }) {
                        Text("Config / Duplicar")
                    }
                    OutlinedButton(onClick = {
                        onStartMidiLearn(toggleControlId, "C${safeSelectedIdx + 1} Liga/Desl")
                    }) {
                        Text("MIDI: ${midiMap[toggleControlId] ?: "Learn"}")
                    }
                    OutlinedButton(onClick = {
                        onStartMidiLearn(volControlId, "C${safeSelectedIdx + 1} Volume")
                    }) {
                        Text("CC Vol: ${midiMap[volControlId] ?: "Learn"}")
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Min: ${noteName(selLayer.minKey)} (${selLayer.minKey})", fontSize = 11.sp)
                    Text("Max: ${noteName(selLayer.maxKey)} (${selLayer.maxKey})", fontSize = 11.sp)
                    Text("Oitava: ${selLayer.octaveOffset}", fontSize = 11.sp)
                }

                Text(
                    "Timbre: ${selLayer.presetName.ifBlank { "Sem timbre" }}",
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(4.dp))
            }
        }

        KontaktModuleCard(
            title = "TECLADO (88 TECLAS)",
            badge = if (pressedNotes.isEmpty()) "A0–C8" else "${pressedNotes.size} NOTA(S)",
            accent = Color(0xFFFFB300)
        ) {
            Piano88KeysBar(
                pressedNotes = pressedNotes,
                onPressNote = onPressNote,
                onReleaseNote = onReleaseNote
            )
        }
    }
}
