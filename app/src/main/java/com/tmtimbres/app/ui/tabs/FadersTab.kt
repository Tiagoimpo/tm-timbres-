package com.tmtimbres.app.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFader
import com.tmtimbres.app.ui.KontaktModuleCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@Composable
private fun MixerMiniKnob(
    label: String,
    value01: Float,
    accent: Color,
    onChange: (Float) -> Unit,
    onDone: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .pointerInput(label) {
                detectVerticalDragGestures(
                    onDragEnd = { onDone() },
                    onDragCancel = { onDone() }
                ) { change, dragAmount ->
                    change.consume()
                    val delta = (-dragAmount / 90f)
                    onChange((clamped + delta).coerceIn(0f, 1f))
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 3.dp.toPx()
                val pad = strokeW / 2f + 1.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                val startAngle = 135f
                val sweepMax = 270f

                drawArc(
                    color = Color(0xFF253042),
                    startAngle = startAngle,
                    sweepAngle = sweepMax,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = startAngle,
                    sweepAngle = sweepMax * clamped,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val angleRad = ((startAngle + sweepMax * clamped) * PI / 180.0)
                val r = (size.minDimension / 2f) - 4.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val tip = Offset(
                    x = center.x + (r * cos(angleRad)).toFloat(),
                    y = center.y + (r * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = Color.White,
                    start = center,
                    end = tip,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Text(
            text = "${(clamped * 100).toInt()}%",
            fontSize = 7.sp,
            color = Color(0xFFCBD5E1),
            maxLines = 1
        )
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
    val reverbMap = remember { mutableStateMapOf<Int, Float>() }
    val toneMap = remember { mutableStateMapOf<Int, Float>() }

    val safeSelectedIdx = selectedIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val shownLayers = layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))
    val menuLayer = openMenuIdx
        ?.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
        ?.let { layers.getOrNull(it) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val isLandscape = maxWidth > maxHeight
        val faderCardWidth = if (isLandscape) 108.dp else 94.dp
        val faderStripHeight = if (isLandscape) 248.dp else 284.dp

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
                        .height(faderStripHeight)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shownLayers.forEach { layer ->
                        val isSelected = layer.index == safeSelectedIdx
                        val isMenuOpen = openMenuIdx == layer.index
                        val isSolo = soloLayerIdx == layer.index
                        val ccBadge = midiMap["slot_${layer.index + 1}_vol"] ?: "CC"
                        val reverbVal by remember(layer.index) {
                            mutableFloatStateOf(reverbMap[layer.index] ?: 0.15f)
                        }
                        val currentReverb = reverbMap[layer.index] ?: reverbVal
                        val currentTone = toneMap[layer.index] ?: 0.50f

                        Column(
                            modifier = Modifier
                                .width(faderCardWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected || isMenuOpen) Color(0xFF1B2433) else Color(0xFF0E131B))
                                .border(
                                    width = if (isMenuOpen || isSelected) 1.5.dp else 1.dp,
                                    color = when {
                                        isSolo -> Color(0xFF29B6F6)
                                        isMenuOpen || isSelected -> Color(0xFFFFB300)
                                        else -> Color(0xFF242E3E)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedIdx = layer.index
                                    openMenuIdx = if (openMenuIdx == layer.index) null else layer.index
                                }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Cabeçalho: C1 + ON/OFF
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
                                            soloLayerIdx = null
                                            val next = !layer.enabled
                                            onLayerChanged(layer.copy(enabled = next))
                                            onSaveAll()
                                            if (!next) onExecControl("panic")
                                        }
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (layer.enabled) "ON" else "OFF",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            // Botão de timbre (abre a grade de timbres)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF182234))
                                    .border(1.dp, Color(0xFF2E3D56), RoundedCornerShape(5.dp))
                                    .clickable {
                                        selectedIdx = layer.index
                                        onOpenSfSelector(layer.index)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (layer.presetName.isNotBlank()) layer.presetName else "+ Timbre",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color(0xFFFFCA28)
                                )
                            }

                            // Knobs de efeito/ajuste estilo mesa digital dentro do fader
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF121822))
                                    .padding(horizontal = 3.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MixerMiniKnob(
                                    label = "REV",
                                    value01 = currentReverb,
                                    accent = Color(0xFFFFB300),
                                    onChange = { v ->
                                        selectedIdx = layer.index
                                        reverbMap[layer.index] = v
                                    },
                                    onDone = onSaveAll
                                )
                                MixerMiniKnob(
                                    label = "BRILHO",
                                    value01 = currentTone,
                                    accent = Color(0xFF4FC3F7),
                                    onChange = { v ->
                                        selectedIdx = layer.index
                                        toneMap[layer.index] = v
                                    },
                                    onDone = onSaveAll
                                )
                            }

                            // Botão Opções da camada (no mesmo estilo)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (isMenuOpen) Color(0xFF2A3950) else Color(0xFF151C28))
                                    .border(
                                        width = 1.dp,
                                        color = if (isMenuOpen) Color(0xFFFFCA28) else Color(0xFF2C3A4F),
                                        shape = RoundedCornerShape(5.dp)
                                    )
                                    .clickable {
                                        selectedIdx = layer.index
                                        openMenuIdx = if (openMenuIdx == layer.index) null else layer.index
                                    }
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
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

                // Painel de opções da camada aberta (sem barra fixa quando fechado)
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
                                                    onLayerChanged(item.copy(enabled = shouldEnable))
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
                                    reverbMap[layer.index] = 0.15f
                                    toneMap[layer.index] = 0.50f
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
        }
    }
}
