package com.tmtimbres.app.ui.tabs

import androidx.compose.animation.AnimatedVisibility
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
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktModuleCard

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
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
    var expandedFaderIdx by remember { mutableStateOf<Int?>(0) }

    val safeSelectedIdx = selectedIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val shownLayers = layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))
    val activeDetailIdx = expandedFaderIdx?.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val detailLayer = activeDetailIdx?.let { layers.getOrNull(it) }

    Column(
        modifier = modifier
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
                Modifier
                    .fillMaxWidth()
                    .height(232.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shownLayers.forEach { l ->
                    val isSel = l.index == safeSelectedIdx
                    val isExpanded = expandedFaderIdx == l.index
                    val ccBadge = midiMap["slot_${l.index + 1}_vol"] ?: "CC"
                    val toggleId = "slot_${l.index + 1}_toggle"

                    Column(
                        Modifier
                            .width(82.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) Color(0xFF202A3B) else Color(0xFF0E131B))
                            .border(
                                width = if (isExpanded || isSel) 1.5.dp else 1.dp,
                                color = when {
                                    isExpanded -> Color(0xFFFFB300)
                                    isSel -> Color(0xFFFFCA28)
                                    else -> Color(0xFF242E3E)
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                selectedIdx = l.index
                                expandedFaderIdx = if (expandedFaderIdx == l.index) null else l.index
                            }
                            .padding(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "C${l.index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (l.enabled) Color(0xFFFFCA28) else Color(0xFF78909C)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (l.enabled) Color(0xFF1B5E20) else Color(0xFF37474F))
                                    .clickable {
                                        selectedIdx = l.index
                                        val next = !l.enabled
                                        onLayerChanged(l.copy(enabled = next))
                                        onSaveAll()
                                        if (!next) onExecControl("panic")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (l.enabled) "ON" else "OFF",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1A2232))
                                .clickable {
                                    selectedIdx = l.index
                                    expandedFaderIdx = l.index
                                    onOpenSfSelector(l.index)
                                }
                                .padding(horizontal = 3.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (l.presetName.isNotBlank()) l.presetName else "+ Timbre",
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
                                selectedIdx = l.index
                                onLayerChanged(l.copy(volume01 = v, enabled = true))
                            },
                            onDone = onSaveAll,
                            onLongPress = {
                                selectedIdx = l.index
                                expandedFaderIdx = l.index
                                onStartMidiLearn("slot_${l.index + 1}_vol", "C${l.index + 1} Volume")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 2.dp)
                        )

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
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedIdx = l.index
                                        expandedFaderIdx = l.index
                                        onStartMidiLearn(toggleId, "C${l.index + 1} Liga/Desl")
                                    }
                            )
                            Text(
                                text = "${(l.volume01 * 100).toInt()}%",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = detailLayer != null) {
                detailLayer?.let { layer ->
                    val volControlId = "slot_${layer.index + 1}_vol"
                    val toggleControlId = "slot_${layer.index + 1}_toggle"

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF131A26))
                            .border(1.dp, Color(0xFF2B384E), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "C${layer.index + 1} · ${layer.presetName.ifBlank { "Sem timbre" }}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFCA28),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val next = !layer.enabled
                                    onLayerChanged(layer.copy(enabled = next))
                                    onSaveAll()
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
                                onStartMidiLearn(toggleControlId, "C${layer.index + 1} Liga/Desl")
                            }) {
                                Text("MIDI: ${midiMap[toggleControlId] ?: "Learn"}", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = {
                                onStartMidiLearn(volControlId, "C${layer.index + 1} Volume")
                            }) {
                                Text("CC Vol: ${midiMap[volControlId] ?: "Learn"}", fontSize = 11.sp)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Faixa: ${noteName(layer.minKey)} (${layer.minKey}) até ${noteName(layer.maxKey)} (${layer.maxKey})",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = "Fechar",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFCA28),
                                modifier = Modifier.clickable { expandedFaderIdx = null }
                            )
                        }
                    }
                }
            }
        }
    }
}
