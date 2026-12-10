package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktLevelMeter
import com.tmtimbres.app.ui.Mini61KeyVisualizer

private fun faderNoteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@Composable
fun FadersTab(
    layers: MutableList<LayerUiState>,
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
    val shownLayers = layers.take(visibleFaders.coerceIn(1, 11))
    val activeLayers = layers.filter { it.enabled && (it.presetName.isNotBlank() || it.sfPath.isNotBlank()) }
    val faderCards: List<@Composable () -> Unit> = buildList {
        shownLayers.forEach { l ->
            val idx = l.index
            add {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (l.enabled) Brush.verticalGradient(listOf(Color(0xFF1D2738), Color(0xFF121824)))
                            else Brush.verticalGradient(listOf(Color(0xFF141923), Color(0xFF0E121A)))
                        )
                        .border(
                            if (l.enabled) 1.5.dp else 1.dp,
                            if (l.enabled) Color(0xFFFFB300) else Color(0xFF232C3B),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("F${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (l.enabled) Color(0xFFFFCA28) else Color(0xFF94A3B8))
                        Text("${faderNoteName(l.minKey)}-${faderNoteName(l.maxKey)}", fontSize = 8.sp, color = Color(0xFF64748B))
                        IconButton(onClick = { onOpenSlotConfig(idx) }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Settings, null, Modifier.size(13.dp))
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (l.enabled) Color(0xFF2E7D32) else Color(0xFF26323E))
                            .combinedClickable(
                                onClick = { onExecControl("slot_${idx + 1}_toggle") },
                                onLongClick = {
                                    onStartMidiLearn("slot_${idx + 1}_toggle", "Fader ${idx + 1} Liga/Desl")
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (l.enabled) "LIGADO" else "DESLIG.", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onOpenSfSelector(idx) },
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    ) {
                        if (l.presetName.isBlank()) Icon(Icons.Default.Add, null, Modifier.size(12.dp))
                        Text(l.presetName.ifBlank { "Timbre" }, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "${(l.volume01 * 100).toInt()}%${midiMap["slot_${idx + 1}_vol"]?.let { " · $it" } ?: ""}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFCA28),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ChannelFader(
                        value = l.volume01,
                        active = l.enabled,
                        onChange = { v -> layers[idx] = l.copy(volume01 = v, enabled = true).also(onLayerChanged) },
                        onDone = onSaveAll,
                        onLongPress = {
                            onStartMidiLearn("slot_${idx + 1}_vol", "Vol ${idx + 1}")
                        },
                        modifier = Modifier
                            .width(52.dp)
                            .weight(1f)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("-1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                            layers[idx] = l.copy(octaveOffset = (l.octaveOffset - 1).coerceIn(-3, 3), enabled = true).also(onLayerChanged)
                            onSaveAll()
                        })
                        Text("OCT ${if (l.octaveOffset >= 0) "+${l.octaveOffset}" else "${l.octaveOffset}"}", fontSize = 9.sp, color = Color(0xFFCBD5E1))
                        Text("+1", fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                            layers[idx] = l.copy(octaveOffset = (l.octaveOffset + 1).coerceIn(-3, 3), enabled = true).also(onLayerChanged)
                            onSaveAll()
                        })
                    }
                }
            }
        }

        if (visibleFaders < 11) {
            add {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF131924))
                        .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(12.dp))
                        .clickable {
                            val nextIdx = visibleFaders
                            onUpdateVisibleFaders((visibleFaders + 1).coerceAtMost(11))
                            layers[nextIdx] = layers[nextIdx].copy(enabled = true).also(onLayerChanged)
                            onSaveAll()
                        }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Criar fader", tint = Color(0xFFFFB300), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("CRIAR", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFCA28))
                    Text("Fader ${visibleFaders + 1}", fontSize = 10.sp, color = Color(0xFFCBD5E1))
                }
            }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF10151E))
            .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(12.dp))
            .padding(6.dp)
    ) {
        val isPortrait = maxWidth < maxHeight

        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FADERS ($visibleFaders)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))
                sceneNames.take(4).forEach { scName ->
                    FilterChip(
                        selected = scName == activeScene,
                        onClick = { onApplyScene(scName) },
                        label = { Text(scName, fontSize = 10.sp, maxLines = 1) }
                    )
                }
                OutlinedButton(
                    onClick = { onExecControl("panic") },
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("PANIC", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF5350)) }
            }

            if (isPortrait) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E2B))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "MASTER · ${if (muted) 0 else (masterVol * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFCA28)
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (muted) Color(0xFFB71C1C) else Color(0xFF263244))
                                .clickable(onClick = onToggleMute)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(if (muted) "MUDO" else "SOM ON", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Slider(
                        value = if (muted) 0f else masterVol,
                        onValueChange = onMasterVolChange,
                        onValueChangeFinished = onMasterVolDone
                    )
                    KontaktLevelMeter(level01 = masterVol, muted = muted)
                }

                val pairedRows = faderCards.chunked(2)
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pairedRows) { pair ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { card ->
                                Box(Modifier.weight(1f)) { card() }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        faderCards.forEach { card ->
                            Box(Modifier.width(122.dp).fillMaxHeight()) { card() }
                        }
                    }

                    Column(
                        Modifier
                            .width(92.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF1A2230), Color(0xFF0E131C))))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("MASTER", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFCA28))
                        Text("${if (muted) 0 else (masterVol * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                        ChannelFader(
                            value = if (muted) 0f else masterVol,
                            active = !muted,
                            onChange = onMasterVolChange,
                            onDone = onMasterVolDone,
                            onLongPress = {
                                onStartMidiLearn("mute", "Master Mute")
                            },
                            modifier = Modifier
                                .width(52.dp)
                                .weight(1f)
                        )
                        KontaktLevelMeter(level01 = masterVol, muted = muted)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (muted) Color(0xFFB71C1C) else Color(0xFF263244))
                                .clickable(onClick = onToggleMute),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (muted) "MUDO" else "SOM ON", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Mini61KeyVisualizer(
                pressedNotes = pressedNotes,
                activeLayers = activeLayers,
                onPressNote = onPressNote,
                onReleaseNote = onReleaseNote
            )
        }
    }
}
