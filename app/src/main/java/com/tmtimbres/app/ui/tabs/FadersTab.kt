package com.tmtimbres.app.ui.tabs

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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

private val KnobTrackColor = Color(0xFF253042)
private val KnobPointerColor = Color(0xFFF8FAFC)
private val CardActiveBg = Color(0xFF1B2433)
private val CardIdleBg = Color(0xFF0E131B)
private val CardBorderIdle = Color(0xFF242E3E)
private val AmberAccent = Color(0xFFFFB300)
private val AmberBright = Color(0xFFFFCA28)
private val SoloBlue = Color(0xFF29B6F6)

@Composable
private fun CompactChannelKnob(
    label: String,
    value01: Float,
    accent: Color,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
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
                    onChange((clamped + (-dragAmount / 96f)).coerceIn(0f, 1f))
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
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 2.6.dp.toPx()
                val pad = strokeW / 2f + 1.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                val startAngle = 135f
                val sweepMax = 270f

                drawArc(
                    color = KnobTrackColor,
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
                val r = (size.minDimension / 2f) - 3.5.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val tip = Offset(
                    x = center.x + (r * cos(angleRad)).toFloat(),
                    y = center.y + (r * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = KnobPointerColor,
                    start = center,
                    end = tip,
                    strokeWidth = 1.8.dp.toPx(),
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
private fun MiniChannelChip(
    label: String,
    active: Boolean = false,
    activeColor: Color = AmberAccent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color(0xFF161E2C))
            .border(
                width = 1.dp,
                color = if (active) activeColor else Color(0xFF28354B),
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else Color(0xFFE2E8F0),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
    var soloIdx by remember { mutableIntStateOf(-1) }
    val reverbValues = remember { mutableStateMapOf<Int, Float>() }
    val brightnessValues = remember { mutableStateMapOf<Int, Float>() }

    val safeSelectedIdx = selectedIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
    val shownLayers = remember(layers, visibleFaders) {
        layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth >= maxHeight

        if (!isLandscape) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0E15))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF131A26))
                        .border(1.dp, Color(0xFF2B384E), RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MODO HORIZONTAL",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AmberBright
                    )
                    Text(
                        text = "Gire o aparelho na horizontal para usar os faders da mesa.",
                        fontSize = 12.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
            return@BoxWithConstraints
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KontaktModuleCard(
                title = "FADERS DE CAMADA (${shownLayers.size})",
                badge = "C${safeSelectedIdx + 1}",
                accent = Color(0xFF66BB6A),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    shownLayers.forEach { layer ->
                        val idx = layer.index
                        val isSelected = idx == safeSelectedIdx
                        val isSolo = soloIdx == idx
                        val ccBadge = midiMap["slot_${idx + 1}_vol"] ?: "CC"
                        val revVal = reverbValues[idx] ?: 0.15f
                        val briVal = brightnessValues[idx] ?: 0.50f
                        val splitLabel = when {
                            layer.minKey <= 0 && layer.maxKey >= 127 -> "Full"
                            layer.maxKey <= 60 -> "Esq"
                            layer.minKey >= 60 -> "Dir"
                            else -> "Split"
                        }

                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) CardActiveBg else CardIdleBg)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = when {
                                        isSolo -> SoloBlue
                                        isSelected -> AmberAccent
                                        else -> CardBorderIdle
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedIdx = idx }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Topo: Canal + ON/OFF
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "C${idx + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (layer.enabled) AmberBright else Color(0xFF78909C)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (layer.enabled) Color(0xFF1B5E20) else Color(0xFF37474F))
                                        .clickable {
                                            selectedIdx = idx
                                            if (soloIdx == idx) soloIdx = -1
                                            val next = !layer.enabled
                                            onLayerChanged(layer.copy(enabled = next))
                                            onSaveAll()
                                            if (!next) onExecControl("panic")
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (layer.enabled) "ON" else "OFF",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            // Timbre
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF182234))
                                    .border(1.dp, Color(0xFF2E3D56), RoundedCornerShape(5.dp))
                                    .clickable {
                                        selectedIdx = idx
                                        onOpenSfSelector(idx)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (layer.presetName.isNotBlank()) layer.presetName else "+ Timbre",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = AmberBright
                                )
                            }

                            // Knobs internos (REV e BRILHO)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF121822))
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactChannelKnob(
                                    label = "REV",
                                    value01 = revVal,
                                    accent = AmberAccent,
                                    onChange = { v ->
                                        selectedIdx = idx
                                        reverbValues[idx] = v
                                    },
                                    onDone = onSaveAll
                                )
                                CompactChannelKnob(
                                    label = "BRILHO",
                                    value01 = briVal,
                                    accent = SoloBlue,
                                    onChange = { v ->
                                        selectedIdx = idx
                                        brightnessValues[idx] = v
                                    },
                                    onDone = onSaveAll
                                )
                            }

                            // Controles diretos dentro do fader: SOLO e MUTE/ATIVAR
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                MiniChannelChip(
                                    label = if (isSolo) "SOLO*" else "SOLO",
                                    active = isSolo,
                                    activeColor = SoloBlue,
                                    onClick = {
                                        selectedIdx = idx
                                        if (isSolo) {
                                            soloIdx = -1
                                        } else {
                                            soloIdx = idx
                                            layers.forEachIndexed { i, item ->
                                                val shouldEnable = i == idx
                                                if (item.enabled != shouldEnable) {
                                                    onLayerChanged(item.copy(enabled = shouldEnable))
                                                }
                                            }
                                            onSaveAll()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                MiniChannelChip(
                                    label = if (layer.enabled) "MUTE" else "ATIVAR",
                                    active = !layer.enabled,
                                    activeColor = Color(0xFFEF5350),
                                    onClick = {
                                        selectedIdx = idx
                                        soloIdx = -1
                                        val next = !layer.enabled
                                        onLayerChanged(layer.copy(enabled = next))
                                        onSaveAll()
                                        if (!next) onExecControl("panic")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Oitava direta dentro do fader
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MiniChannelChip(
                                    label = "Oit-",
                                    onClick = {
                                        selectedIdx = idx
                                        onLayerChanged(
                                            layer.copy(octaveOffset = (layer.octaveOffset - 1).coerceIn(-3, 3))
                                        )
                                        onSaveAll()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${layer.octaveOffset}",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE2E8F0)
                                )
                                MiniChannelChip(
                                    label = "Oit+",
                                    onClick = {
                                        selectedIdx = idx
                                        onLayerChanged(
                                            layer.copy(octaveOffset = (layer.octaveOffset + 1).coerceIn(-3, 3))
                                        )
                                        onSaveAll()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Split rápido e Mais opções
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                MiniChannelChip(
                                    label = splitLabel,
                                    active = splitLabel != "Full",
                                    activeColor = Color(0xFF66BB6A),
                                    onClick = {
                                        selectedIdx = idx
                                        val nextRange = when {
                                            layer.minKey <= 0 && layer.maxKey >= 127 -> 24 to 60
                                            layer.maxKey <= 60 -> 60 to 96
                                            else -> 0 to 127
                                        }
                                        onLayerChanged(
                                            layer.copy(
                                                minKey = nextRange.first,
                                                maxKey = nextRange.second,
                                                enabled = true
                                            )
                                        )
                                        onSaveAll()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                MiniChannelChip(
                                    label = "More",
                                    onClick = {
                                        selectedIdx = idx
                                        onOpenSlotConfig(idx)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Fader de volume (toque/arraste na tela + sincronizado com MIDI)
                            ChannelFader(
                                value = layer.volume01,
                                active = layer.enabled && layer.presetIndex >= 0,
                                onChange = { v ->
                                    selectedIdx = idx
                                    onLayerChanged(layer.copy(volume01 = v, enabled = true))
                                },
                                onDone = onSaveAll,
                                onLongPress = {
                                    selectedIdx = idx
                                    onStartMidiLearn("slot_${idx + 1}_vol", "C${idx + 1} Volume")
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
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color(0xFF90CAF9),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = "${(layer.volume01 * 100).toInt()}%",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
