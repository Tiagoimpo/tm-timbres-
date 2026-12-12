@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.tabs.ColorLedEncoderKnob
import com.tmtimbres.app.ui.tabs.MappableTarget
import com.tmtimbres.app.ui.tabs.formatDb
import kotlin.math.abs
import kotlin.math.roundToInt

private val StageCard = Color(0xFF0D1322)
private val StageWell = Color(0xFF070B14)
private val StageBorder = Color(0xFF1E2B42)
private val StageCyan = Color(0xFF00E5FF)
private val StageAmber = Color(0xFFFFB300)
private val StageGreen = Color(0xFF00E676)
private val StageMagenta = Color(0xFFE040FB)
private val StageBlueGlow = Color(0xFF40C4FF)
private val StageRed = Color(0xFFFF1744)
private val StageText = Color(0xFFF1F5F9)
private val StageMuted = Color(0xFF64748B)
private val StageInk = Color(0xFF050811)

private val NOTE_NAMES_PT = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun noteNamePt(note: Int): String {
    val safe = note.coerceIn(0, 127)
    return "${NOTE_NAMES_PT[safe % 12]}${(safe / 12) - 1}"
}

private fun formatStagePanLabel(pan: Float): String {
    val p = pan.coerceIn(-1f, 1f)
    if (abs(p) < 0.04f) return "C"
    val pct = (abs(p) * 100f).roundToInt()
    return if (p < 0f) "L$pct" else "R$pct"
}

private fun build49KeyWhiteOffsets(): List<Int> {
    val offsets = ArrayList<Int>(29)
    for (oct in 0 until 4) {
        val base = oct * 12
        offsets.add(base + 0)  // C
        offsets.add(base + 2)  // D
        offsets.add(base + 4)  // E
        offsets.add(base + 5)  // F
        offsets.add(base + 7)  // G
        offsets.add(base + 9)  // A
        offsets.add(base + 11) // B
    }
    offsets.add(48) // C final (49 teclas: 0..48 semitons)
    return offsets
}

private fun build49KeyBlackSpecs(): List<Pair<Int, Int>> {
    val specs = ArrayList<Pair<Int, Int>>(20)
    for (oct in 0 until 4) {
        val whiteBase = oct * 7
        val semiBase = oct * 12
        specs.add((whiteBase + 0) to (semiBase + 1))  // C#
        specs.add((whiteBase + 1) to (semiBase + 3))  // D#
        specs.add((whiteBase + 3) to (semiBase + 6))  // F#
        specs.add((whiteBase + 4) to (semiBase + 8))  // G#
        specs.add((whiteBase + 5) to (semiBase + 10)) // A#
    }
    return specs
}

@Composable
private fun PianoQuickChannelFxDialog(
    layer: LayerUiState,
    midiMap: Map<String, String>,
    onLayerChanged: (LayerUiState) -> Unit,
    onOpenTimbreGallery: (Int) -> Unit,
    onGoToFadersTab: (Int) -> Unit,
    onSaveAll: () -> Unit,
    onRequestMapTarget: (MappableTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val chNum = layer.index + 1
    val accent = remember(layer.index) {
        listOf(StageCyan, StageMagenta, StageGreen, StageAmber, StageBlueGlow)[layer.index % 5]
    }
    var localVolume by remember(layer.index) { mutableFloatStateOf(layer.volume01.coerceIn(0f, 1f)) }
    var isDraggingVol by remember(layer.index) { mutableStateOf(false) }

    LaunchedEffect(layer.index, layer.volume01, isDraggingVol) {
        if (!isDraggingVol) {
            localVolume = layer.volume01.coerceIn(0f, 1f)
        }
    }

    val presetDisplayName = layer.presetName.ifBlank {
        layer.sfLabel.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Sem Timbre" }
    }
    val volPct = (localVolume * 100f).roundToInt()
    val dbText = formatDb(localVolume)

    val volKey = "slot_${chNum}_vol"
    val panKey = "slot_${chNum}_pan"
    val toneKey = "slot_${chNum}_tone"
    val bassKey = "slot_${chNum}_bass"
    val midKey = "slot_${chNum}_mid"
    val trebleKey = "slot_${chNum}_treble"
    val reverbKey = "slot_${chNum}_reverb"

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(StageCard)
                .border(1.5.dp, accent, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "P$chNum · EFEITOS & VOLUME",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = accent
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StageWell)
                            .border(1.dp, StageCyan, RoundedCornerShape(6.dp))
                            .clickable {
                                onDismiss()
                                onGoToFadersTab(layer.index)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "IR P/ FADER",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = StageCyan
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StageWell)
                        .border(1.dp, StageBorder, RoundedCornerShape(6.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "FECHAR",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageText
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StageWell)
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable {
                        onDismiss()
                        onOpenTimbreGallery(layer.index)
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (layer.enabled) StageGreen else StageMuted)
                    )
                    Text(
                        text = presetDisplayName,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = StageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "TROCAR TIMBRE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = StageCyan
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StageWell)
                        .border(1.dp, StageBorder, RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "VOLUME",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = accent
                    )

                    ChunkyVerticalFader(
                        value = localVolume,
                        onValueChange = { newVal ->
                            isDraggingVol = true
                            val clamped = newVal.coerceIn(0f, 1f)
                            localVolume = clamped
                            onLayerChanged(
                                layer.copy(
                                    volume01 = clamped,
                                    enabled = if (!layer.enabled && clamped > 0.01f && layer.sfLabel.isNotBlank()) true else layer.enabled
                                )
                            )
                        },
                        onDragEnd = {
                            isDraggingVol = false
                            onSaveAll()
                        },
                        accentColor = if (layer.enabled) accent else StageMuted,
                        trackWidth = 14.dp,
                        knobWidth = 44.dp,
                        knobHeight = 22.dp,
                        modifier = Modifier
                            .width(54.dp)
                            .weight(1f)
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    onRequestMapTarget(
                                        MappableTarget(
                                            key = volKey,
                                            title = "Volume Fader P$chNum",
                                            currentMapping = midiMap[volKey].orEmpty()
                                        )
                                    )
                                }
                            )
                    )

                    Text(
                        text = "$volPct% · $dbText",
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = accent,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StageWell)
                        .border(1.dp, StageBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ColorLedEncoderKnob(
                            label = "PAN:${formatStagePanLabel(layer.pan)}",
                            value01 = ((layer.pan + 1f) * 0.5f).coerceIn(0f, 1f),
                            accentColor = StageMagenta,
                            knobSize = 30.dp,
                            onChange01 = { norm ->
                                onLayerChanged(layer.copy(pan = (norm * 2f) - 1f))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(pan = 0f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = panKey,
                                        title = "Pan P$chNum",
                                        currentMapping = midiMap[panKey].orEmpty()
                                    )
                                )
                            }
                        )

                        ColorLedEncoderKnob(
                            label = "BRILHO",
                            value01 = layer.brightness01.coerceIn(0f, 1f),
                            accentColor = accent,
                            knobSize = 30.dp,
                            onChange01 = { v ->
                                onLayerChanged(layer.copy(brightness01 = v))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(brightness01 = 0.55f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = toneKey,
                                        title = "Brilho P$chNum",
                                        currentMapping = midiMap[toneKey].orEmpty()
                                    )
                                )
                            }
                        )

                        ColorLedEncoderKnob(
                            label = "GRAVE",
                            value01 = layer.bass01.coerceIn(0f, 1f),
                            accentColor = StageGreen,
                            knobSize = 30.dp,
                            onChange01 = { v ->
                                onLayerChanged(layer.copy(bass01 = v))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(bass01 = 0.5f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = bassKey,
                                        title = "Grave P$chNum",
                                        currentMapping = midiMap[bassKey].orEmpty()
                                    )
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ColorLedEncoderKnob(
                            label = "MÉDIO",
                            value01 = layer.mid01.coerceIn(0f, 1f),
                            accentColor = StageAmber,
                            knobSize = 30.dp,
                            onChange01 = { v ->
                                onLayerChanged(layer.copy(mid01 = v))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(mid01 = 0.5f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = midKey,
                                        title = "Médio P$chNum",
                                        currentMapping = midiMap[midKey].orEmpty()
                                    )
                                )
                            }
                        )

                        ColorLedEncoderKnob(
                            label = "AGUDO",
                            value01 = layer.treble01.coerceIn(0f, 1f),
                            accentColor = StageBlueGlow,
                            knobSize = 30.dp,
                            onChange01 = { v ->
                                onLayerChanged(layer.copy(treble01 = v))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(treble01 = 0.5f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = trebleKey,
                                        title = "Agudo P$chNum",
                                        currentMapping = midiMap[trebleKey].orEmpty()
                                    )
                                )
                            }
                        )

                        ColorLedEncoderKnob(
                            label = "REVERB",
                            value01 = layer.reverb01.coerceIn(0f, 1f),
                            accentColor = StageGreen,
                            knobSize = 30.dp,
                            onChange01 = { v ->
                                onLayerChanged(layer.copy(reverb01 = v))
                            },
                            onResetCenter = {
                                onLayerChanged(layer.copy(reverb01 = 0.25f))
                            },
                            onRequestMap = {
                                onRequestMapTarget(
                                    MappableTarget(
                                        key = reverbKey,
                                        title = "Reverb P$chNum",
                                        currentMapping = midiMap[reverbKey].orEmpty()
                                    )
                                )
                            }
                        )
                    }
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
                        .background(if (layer.enabled) StageGreen.copy(alpha = 0.22f) else StageRed.copy(alpha = 0.22f))
                        .border(1.dp, if (layer.enabled) StageGreen else StageRed, RoundedCornerShape(7.dp))
                        .clickable { onLayerChanged(layer.copy(enabled = !layer.enabled)) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (layer.enabled) "TIMBRE ATIVO (DESATIVAR)" else "TIMBRE DESATIVADO (ATIVAR)",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (layer.enabled) StageGreen else StageRed
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StageAmber)
                        .clickable {
                            onSaveAll()
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SALVAR",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageInk
                    )
                }
            }
        }
    }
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
    val deckAccent = listOf(StageCyan, StageGreen, StageMagenta)[deckIndex % 3]
    val keySpacing = 3.dp
    val whiteCount = whiteOffsets.size.coerceAtLeast(1)
    val totalWhiteWidth = (whiteKeyWidth * whiteCount) + (keySpacing * (whiteCount - 1).coerceAtLeast(0))
    val endNote = (baseMidi + 48).coerceAtMost(127)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StageCard)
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
                    text = "T${deckIndex + 1}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = deckAccent
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StageWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi - 12).coerceAtLeast(0)) }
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
                    text = "${noteNamePt(baseMidi)}–${noteNamePt(endNote)} (49)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = StageText
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StageWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi + 12).coerceAtMost(79)) }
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
                color = StageGreen
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(StageWell)
                .border(1.2.dp, deckAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp)
        ) {
            val blackWidth = whiteKeyWidth * 0.62f
            val blackHeight = maxHeight * 0.56f
            val whiteShape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
            val blackShape = RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)

            Box(
                modifier = Modifier
                    .width(totalWhiteWidth)
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    whiteOffsets.forEachIndexed { idx, offset ->
                        val note = (baseMidi + offset).coerceIn(0, 127)
                        val isPressed = pressedNotes.contains(note)
                        val accent = whiteKeyAccents[idx % whiteKeyAccents.size]

                        Box(
                            modifier = Modifier
                                .width(whiteKeyWidth)
                                .fillMaxHeight()
                                .clip(whiteShape)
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
                                    shape = whiteShape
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
                                        .background(if (isPressed) StageInk else accent)
                                )
                                if (offset % 12 == 0) {
                                    Text(
                                        text = noteNamePt(note),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isPressed) StageInk else Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    }
                }

                blackSpecs.forEach { (whiteIdx, semiOffset) ->
                    val note = (baseMidi + semiOffset).coerceIn(0, 127)
                    val isPressed = pressedNotes.contains(note)
                    val leftOffset = (whiteKeyWidth + keySpacing) * (whiteIdx + 1) - (blackWidth / 2f)

                    Box(
                        modifier = Modifier
                            .offset(x = leftOffset)
                            .width(blackWidth)
                            .height(blackHeight)
                            .clip(blackShape)
                            .background(
                                if (isPressed) {
                                    Brush.verticalGradient(listOf(StageMagenta, Color(0xFF7E22CE)))
                                } else {
                                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF050811)))
                                }
                            )
                            .border(
                                width = if (isPressed) 1.8.dp else 1.dp,
                                color = if (isPressed) StageMagenta else StageCyan.copy(alpha = 0.35f),
                                shape = blackShape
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
                                .background(if (isPressed) StageAmber else StageCyan.copy(alpha = 0.65f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColorfulPianoStage(
    layers: List<LayerUiState>,
    visibleFaders: Int,
    midiMap: Map<String, String>,
    pressedNotes: List<Int>,
    sustain: Boolean,
    onToggleSustain: () -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onOpenTimbreGallery: (Int) -> Unit,
    onGoToFadersTab: (Int) -> Unit,
    onSaveAll: () -> Unit,
    onRequestMapTarget: (MappableTarget) -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var deckCount by remember { mutableIntStateOf(3) }
    val deckBaseMidis = remember { mutableStateListOf(24, 36, 48) }
    var activeNoteLabel by remember { mutableStateOf("--") }
    var fxDialogSlotIndex by remember { mutableStateOf<Int?>(null) }

    val whiteOffsets = remember { build49KeyWhiteOffsets() }
    val blackSpecs = remember { build49KeyBlackSpecs() }
    val whiteKeyAccents = listOf(
        StageCyan,
        StageGreen,
        StageAmber,
        StageMagenta,
        StageCyan,
        StageGreen,
        StageAmber
    )

    val activeLayersCount = visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1))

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
        val fingerKeyWidth = if (isPortrait) 48.dp else 46.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StageCard)
                    .border(1.dp, StageCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPortrait) {
                    Text(
                        text = "PIANOS:",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageCyan
                    )

                    listOf(1, 2, 3).forEach { count ->
                        val selected = deckCount == count
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) StageCyan else StageWell)
                                .border(1.dp, if (selected) StageCyan else StageBorder, RoundedCornerShape(6.dp))
                                .clickable { deckCount = count }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${count}x",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (selected) StageInk else StageText
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StageWell)
                            .border(1.dp, StageCyan, RoundedCornerShape(7.dp))
                            .clickable { deckBaseMidis[1] = (deckBaseMidis[1] - 12).coerceAtLeast(0) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT -",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = StageCyan
                        )
                    }

                    Text(
                        text = "OITAVA ${noteNamePt(deckBaseMidis[1])}–${noteNamePt((deckBaseMidis[1] + 48).coerceAtMost(127))}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageText
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StageWell)
                            .border(1.dp, StageCyan, RoundedCornerShape(7.dp))
                            .clickable { deckBaseMidis[1] = (deckBaseMidis[1] + 12).coerceAtMost(79) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT +",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = StageCyan
                        )
                    }
                }

                Text(
                    text = "NOTA: $activeNoteLabel",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = StageGreen
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (sustain) StageAmber else StageWell)
                        .border(1.dp, StageAmber, RoundedCornerShape(7.dp))
                        .clickable(onClick = onToggleSustain)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (sustain) "SUSTAIN ON" else "SUSTAIN",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (sustain) StageInk else StageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StageWell)
                        .border(1.dp, StageGreen, RoundedCornerShape(7.dp))
                        .clickable(onClick = onSaveAll)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "SALVAR",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageGreen
                    )
                }
            }

            // Barra de botões dos timbres intercalada com os faders (com IR P/ FADER, ativar/desativar, galeria e EFEITOS)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until activeLayersCount) {
                    val layer = layers.getOrNull(i) ?: continue
                    val chNum = layer.index + 1
                    val accent = listOf(StageCyan, StageMagenta, StageGreen, StageAmber, StageBlueGlow)[layer.index % 5]
                    val presetDisplayName = layer.presetName.ifBlank {
                        layer.sfLabel.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Sem Timbre" }
                    }
                    val isActive = layer.enabled

                    Column(
                        modifier = Modifier
                            .width(138.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isActive) Color(0xFF101D34) else StageCard)
                            .border(
                                width = if (isActive) 1.3.dp else 0.9.dp,
                                color = if (isActive) accent else StageBorder,
                                shape = RoundedCornerShape(9.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Acima do botão: atalho direto para FADER + botão EFEITOS (abre volume e todos os knobs)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(StageWell)
                                    .border(0.7.dp, StageCyan.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                    .clickable { onGoToFadersTab(layer.index) }
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "IR P/ FADER",
                                    fontSize = 6.8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = StageCyan
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(StageWell)
                                    .border(0.7.dp, StageAmber.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                                    .clickable { fxDialogSlotIndex = layer.index }
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "EFEITOS",
                                    fontSize = 6.8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = StageAmber
                                )
                            }
                        }

                        // Botão principal: clique ativa/desativa o timbre na hora e mostra o nome do instrumento
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isActive) accent.copy(alpha = 0.22f) else StageWell)
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) accent else StageBorder,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    if (layer.sfLabel.isBlank() && !isActive) {
                                        onOpenTimbreGallery(layer.index)
                                    } else {
                                        onLayerChanged(layer.copy(enabled = !isActive))
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) StageGreen else StageMuted)
                                )
                                Text(
                                    text = "P$chNum",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = accent
                                )
                                Text(
                                    text = presetDisplayName,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isActive) StageText else StageMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Rodapé do botão: abrir galeria de timbres direto por aqui
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(StageWell)
                                .border(0.6.dp, StageBorder, RoundedCornerShape(4.dp))
                                .clickable { onOpenTimbreGallery(layer.index) }
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "GALERIA DE TIMBRES",
                                fontSize = 6.8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = StageText
                            )
                        }
                    }
                }
            }

            if (isPortrait) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (idx in 0 until activeCount) {
                        PianoOctaveDeck(
                            deckIndex = idx,
                            baseMidi = deckBaseMidis[idx],
                            whiteOffsets = whiteOffsets,
                            blackSpecs = blackSpecs,
                            whiteKeyAccents = whiteKeyAccents,
                            whiteKeyWidth = fingerKeyWidth,
                            pressedNotes = pressedNotes,
                            activeNoteLabel = activeNoteLabel,
                            onChangeBaseMidi = { deckBaseMidis[idx] = it },
                            onNoteDown = { activeNoteLabel = noteNamePt(it) },
                            onPressNote = onPressNote,
                            onReleaseNote = onReleaseNote,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                PianoOctaveDeck(
                    deckIndex = 0,
                    baseMidi = deckBaseMidis[1],
                    whiteOffsets = whiteOffsets,
                    blackSpecs = blackSpecs,
                    whiteKeyAccents = whiteKeyAccents,
                    whiteKeyWidth = fingerKeyWidth,
                    pressedNotes = pressedNotes,
                    activeNoteLabel = activeNoteLabel,
                    onChangeBaseMidi = { deckBaseMidis[1] = it },
                    onNoteDown = { activeNoteLabel = noteNamePt(it) },
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val openFxIdx = fxDialogSlotIndex
    if (openFxIdx != null && openFxIdx in layers.indices) {
        PianoQuickChannelFxDialog(
            layer = layers[openFxIdx],
            midiMap = midiMap,
            onLayerChanged = onLayerChanged,
            onOpenTimbreGallery = onOpenTimbreGallery,
            onGoToFadersTab = onGoToFadersTab,
            onSaveAll = onSaveAll,
            onRequestMapTarget = onRequestMapTarget,
            onDismiss = { fxDialogSlotIndex = null }
        )
    }
}
