package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import kotlin.math.log10
import kotlin.math.roundToInt

private val FaderCanvas = Color(0xFF090D14)
private val FaderCard = Color(0xFF121A26)
private val FaderCardActive = Color(0xFF172233)
private val FaderInner = Color(0xFF0D131D)
private val FaderBorder = Color(0xFF243247)
private val FaderAmber = Color(0xFFFFB300)
private val FaderAmberSoft = Color(0xFFFFD54F)
private val FaderCyan = Color(0xFF29B6F6)
private val FaderGreen = Color(0xFF22C55E)
private val FaderRed = Color(0xFFEF4444)
private val FaderText = Color(0xFFF8FAFC)
private val FaderMutedText = Color(0xFF94A3B8)
private val FaderDarkInk = Color(0xFF090C10)

private fun midiKeyToName(midi: Int): String {
    val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val safe = midi.coerceIn(0, 127)
    return "${notes[safe % 12]}${(safe / 12) - 1}"
}

private fun volumeToDbLabel(vol01: Float): String {
    val v = vol01.coerceIn(0f, 1f)
    if (v <= 0.002f) return "-inf"
    val db = (20.0 * log10(v.toDouble())).coerceIn(-60.0, 6.0)
    return if (db > 0.0) "+${String.format("%.1f", db)}dB" else "${String.format("%.1f", db)}dB"
}

@Composable
private fun MidiTagBadge(
    label: String,
    activeColor: Color = FaderAmberSoft,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(FaderCard)
            .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = activeColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerticalConsoleFader(
    value01: Float,
    active: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val thumbHeightDp = 24.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Escala de dB à esquerda do fader
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text("+6dB", fontSize = 8.sp, color = FaderMutedText)
            Text("0dB", fontSize = 8.sp, color = FaderAmberSoft, fontWeight = FontWeight.Bold)
            Text("-1dB", fontSize = 8.sp, color = FaderMutedText)
            Text("-2dB", fontSize = 8.sp, color = FaderMutedText)
            Text("-4dB", fontSize = 8.sp, color = FaderMutedText)
            Text("-inf", fontSize = 8.sp, color = FaderMutedText)
        }

        // Trilho deslizante vertical do fader
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                .clip(RoundedCornerShape(10.dp))
                .background(FaderCard)
                .border(1.dp, FaderBorder, RoundedCornerShape(10.dp))
                .pointerInput(active) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> updateFromY(offset.y) },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            updateFromY(change.position.y)
                        },
                        onDragEnd = { onValueChangeFinished() },
                        onDragCancel = { onValueChangeFinished() }
                    )
                }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(FaderInner)
            )

            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) FaderAmber else FaderMutedText.copy(alpha = 0.4f))
            )

            val usablePx = (trackHeightPx - thumbHeightPx - with(density) { 12.dp.toPx() }).coerceAtLeast(0f)
            val topOffsetPx = ((1f - clamped) * usablePx).roundToInt()

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, topOffsetPx) }
                    .fillMaxWidth()
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) FaderAmberSoft else FaderMutedText)
                    .border(1.dp, FaderDarkInk, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(FaderDarkInk)
                )
            }
        }

        // Medidor de nível vertical ao lado direito do fader
        Box(
            modifier = Modifier
                .width(12.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                .padding(2.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight((clamped * if (active) 0.92f else 0.15f).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) FaderAmber else FaderMutedText.copy(alpha = 0.35f))
            )
        }
    }
}

@Composable
private fun CompleteMidiChannelColumn(
    layer: LayerUiState,
    soloIndex: Int?,
    midiMap: Map<String, String>,
    onToggleSolo: (Int) -> Unit,
    onToggleEnabled: (LayerUiState) -> Unit,
    onOpenTimbre: (Int) -> Unit,
    onStepPreset: (LayerUiState, Int) -> Unit,
    onChangeOctave: (LayerUiState, Int) -> Unit,
    onFullRange: (LayerUiState) -> Unit,
    onOpenConfig: (Int) -> Unit,
    onChangeVolume: (LayerUiState, Float) -> Unit,
    onSaveVolume: () -> Unit,
    onLearnMidi: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val chNum = layer.index + 1
    val isSolo = soloIndex == layer.index
    val effectivelyActive = layer.enabled && (soloIndex == null || isSolo)
    val volPct = (layer.volume01.coerceIn(0f, 1f) * 100f).roundToInt()
    val dbLabel = volumeToDbLabel(layer.volume01)
    val octText = if (layer.octaveOffset > 0) "+${layer.octaveOffset}" else "${layer.octaveOffset}"
    val timbreLabel = layer.presetName.ifBlank {
        layer.sfLabel.ifBlank { "Escolher Timbre" }
    }
    val rangeLabel = if (layer.minKey <= 0 && layer.maxKey >= 127) {
        "FULL"
    } else {
        "${midiKeyToName(layer.minKey)}..${midiKeyToName(layer.maxKey)}"
    }

    val onOffKey = "slot_${chNum}_enabled"
    val presetKey = "slot_${chNum}_preset"
    val soloKey = "slot_${chNum}_solo"
    val octKey = "slot_${chNum}_octave"
    val splitKey = "slot_${chNum}_split"
    val volKey = "slot_${chNum}_vol"

    val onOffTag = midiMap[onOffKey]?.takeIf { it.isNotBlank() } ?: "CC:${19 + chNum}"
    val pcTag = midiMap[presetKey]?.takeIf { it.isNotBlank() } ?: "PC:$chNum"
    val soloTag = midiMap[soloKey]?.takeIf { it.isNotBlank() } ?: "CC:${29 + chNum}"
    val octTag = midiMap[octKey]?.takeIf { it.isNotBlank() } ?: "CC:${39 + chNum}"
    val splitTag = midiMap[splitKey]?.takeIf { it.isNotBlank() } ?: "CC:${49 + chNum}"
    val volTag = midiMap[volKey]?.takeIf { it.isNotBlank() } ?: "CC:${10 + chNum}"

    Column(
        modifier = modifier
            .width(210.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(if (effectivelyActive) FaderCardActive else FaderCard)
            .border(
                width = if (effectivelyActive) 1.5.dp else 1.dp,
                color = if (effectivelyActive) FaderAmber else FaderBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Cabeçalho: Canal + ON/OFF + Tag CC
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "C$chNum",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (effectivelyActive) FaderAmberSoft else FaderText
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (layer.enabled) FaderGreen else FaderRed.copy(alpha = 0.22f))
                    .border(
                        width = 1.dp,
                        color = if (layer.enabled) FaderGreen else FaderRed,
                        shape = RoundedCornerShape(7.dp)
                    )
                    .clickable { onToggleEnabled(layer) }
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (layer.enabled) "ON" else "OFF",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (layer.enabled) FaderDarkInk else FaderRed
                )
            }

            MidiTagBadge(
                label = onOffTag,
                onClick = { onLearnMidi(onOffKey, "Ligar/Desligar C$chNum") }
            )
        }

        // Bloco de Timbre + PC + < / LISTA / >
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (layer.sfLabel.isNotBlank()) layer.sfLabel else "TIMBRE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = FaderCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                MidiTagBadge(
                    label = pcTag,
                    activeColor = FaderCyan,
                    onClick = { onLearnMidi(presetKey, "Timbre/PC C$chNum") }
                )
            }

            Text(
                text = timbreLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = FaderText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onOpenTimbre(layer.index) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onStepPreset(layer, -1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("<", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = FaderText)
                }

                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderCyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable { onOpenTimbre(layer.index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("LISTA", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = FaderCyan)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onStepPreset(layer, 1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(">", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = FaderText)
                }
            }
        }

        // SOLO + Tag CC
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSolo) FaderAmber.copy(alpha = 0.25f) else FaderInner)
                .border(1.dp, if (isSolo) FaderAmber else FaderBorder, RoundedCornerShape(8.dp))
                .clickable { onToggleSolo(layer.index) }
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSolo) "SOLO ATIVO" else "SOLO",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isSolo) FaderAmberSoft else FaderText
            )
            MidiTagBadge(
                label = soloTag,
                onClick = { onLearnMidi(soloKey, "Solo C$chNum") }
            )
        }

        // OITAVA + Tag CC
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OITAVA",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = FaderMutedText
                )
                MidiTagBadge(
                    label = octTag,
                    onClick = { onLearnMidi(octKey, "Oitava C$chNum") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onChangeOctave(layer, (layer.octaveOffset - 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Oit-", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }

                Text(
                    text = octText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderAmberSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(26.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onChangeOctave(layer, (layer.octaveOffset + 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Oit+", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }
            }
        }

        // FAIXA: FULL / SPLIT + Tag CC
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FAIXA: $rangeLabel",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = FaderMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                MidiTagBadge(
                    label = splitTag,
                    onClick = { onLearnMidi(splitKey, "Split/Faixa C$chNum") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onFullRange(layer) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("FULL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onOpenConfig(layer.index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("SPLIT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderCyan)
                }
            }
        }

        // VOLUME VERTICAL + dB + % + Tag CC
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VOLUME: $volPct%",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderAmberSoft
                )
                Text(
                    text = dbLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderMutedText
                )
            }

            MidiTagBadge(
                label = volTag,
                activeColor = FaderCyan,
                onClick = { onLearnMidi(volKey, "Volume C$chNum") },
                modifier = Modifier.fillMaxWidth()
            )

            VerticalConsoleFader(
                value01 = layer.volume01,
                active = effectivelyActive,
                onValueChange = { newVol -> onChangeVolume(layer, newVol) },
                onValueChangeFinished = onSaveVolume
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(FaderCard)
                    .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                    .clickable { onLearnMidi(volKey, "Volume C$chNum") }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MIDI: $volTag · Volume C$chNum",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    var soloIndex by remember { mutableIntStateOf(-1) }
    var savedVolumesBeforeSolo by remember { mutableStateOf>(emptyMap()) }
    val activeSolo: Int? = soloIndex.takeIf { it in layers.indices }
    val shownCount = visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1))
    val visibleList = remember(layers, shownCount) { layers.take(shownCount) }
    val masterPct = if (muted) 0 else (masterVol.coerceIn(0f, 1f) * 100f).roundToInt()
    val masterMidiTag = midiMap["master_vol"]?.takeIf { it.isNotBlank() } ?: "CC:7 (Master)"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FaderCanvas)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra superior: Canais + Master + Mudo + Limpar + MIDI Map
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(FaderCard)
                .border(1.dp, FaderBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CANAIS:",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FaderAmberSoft
            )

            listOf(2, 4, 6, 8, 12).forEach { count ->
                if (count <= layers.size.coerceAtLeast(1)) {
                    val selected = shownCount == count
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) FaderAmber else FaderInner)
                            .border(1.dp, if (selected) FaderAmberSoft else FaderBorder, RoundedCornerShape(6.dp))
                            .clickable { onUpdateVisibleFaders(count) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$count",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) FaderDarkInk else FaderText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "MASTER $masterPct%",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (muted) FaderRed else FaderCyan
            )

            Slider(
                value = if (muted) 0f else masterVol.coerceIn(0f, 1f),
                onValueChange = onMasterVolChange,
                onValueChangeFinished = onMasterVolDone,
                colors = SliderDefaults.colors(
                    thumbColor = FaderCyan,
                    activeTrackColor = FaderCyan,
                    inactiveTrackColor = FaderInner
                ),
                modifier = Modifier.width(120.dp)
            )

            OutlinedButton(
                onClick = onToggleMute,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = if (muted) "SEM SOM" else "MUDO",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (muted) FaderRed else FaderText
                )
            }

            Button(
                onClick = {
                    if (soloIndex != -1 && savedVolumesBeforeSolo.isNotEmpty()) {
                        layers.forEach { l ->
                            val prev = savedVolumesBeforeSolo[l.index]
                            if (prev != null) onLayerChanged(l.copy(volume01 = prev))
                        }
                        savedVolumesBeforeSolo = emptyMap()
                    }
                    soloIndex = -1
                    onExecControl("panic")
                },
                colors = ButtonDefaults.buttonColors(containerColor = FaderRed),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = "LIMPAR",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderText
                )
            }

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderInner)
                    .border(1.dp, FaderBorder, RoundedCornerShape(7.dp))
                    .clickable { onStartMidiLearn("master_vol", "Master Volume") }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MIDI MAP", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = FaderMutedText)
                Text(masterMidiTag, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = FaderCyan)
            }
        }

        // Barra de cenas salvas
        if (sceneNames.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CENAS:",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderMutedText
                )
                sceneNames.forEach { sceneName ->
                    val isCurrent = sceneName == activeScene
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isCurrent) FaderCyan.copy(alpha = 0.22f) else FaderCard)
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) FaderCyan else FaderBorder,
                                shape = RoundedCornerShape(7.dp)
                            )
                            .clickable {
                                soloIndex = -1
                                savedVolumesBeforeSolo = emptyMap()
                                onApplyScene(sceneName)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = sceneName,
                            fontSize = 10.sp,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isCurrent) FaderCyan else FaderText
                        )
                    }
                }
            }
        }

        // Colunas verticais por canal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleList.forEach { layer ->
                CompleteMidiChannelColumn(
                    layer = layer,
                    soloIndex = activeSolo,
                    midiMap = midiMap,
                    onToggleSolo = { idx ->
                        if (soloIndex == idx) {
                            layers.forEach { l ->
                                val prev = savedVolumesBeforeSolo[l.index]
                                if (prev != null) onLayerChanged(l.copy(volume01 = prev))
                            }
                            savedVolumesBeforeSolo = emptyMap()
                            soloIndex = -1
                        } else {
                            val backup = if (soloIndex == -1) {
                                layers.associate { it.index to it.volume01 }
                            } else {
                                savedVolumesBeforeSolo
                            }
                            savedVolumesBeforeSolo = backup
                            soloIndex = idx
                            layers.forEach { l ->
                                val targetVol = if (l.index == idx) {
                                    (backup[l.index] ?: l.volume01).coerceAtLeast(0.85f)
                                } else {
                                    0f
                                }
                                onLayerChanged(
                                    l.copy(
                                        volume01 = targetVol,
                                        enabled = if (l.index == idx) true else l.enabled
                                    )
                                )
                            }
                        }
                    },
                    onToggleEnabled = { current ->
                        val updated = current.copy(enabled = !current.enabled)
                        onLayerChanged(updated)
                        onSaveAll()
                    },
                    onOpenTimbre = { idx ->
                        onOpenSfSelector(idx)
                    },
                    onStepPreset = { current, delta ->
                        val nextIdx = (current.presetIndex + delta).coerceAtLeast(0)
                        val updated = current.copy(
                            presetIndex = nextIdx,
                            presetName = "Timbre ${nextIdx + 1}",
                            enabled = true
                        )
                        onLayerChanged(updated)
                        onSaveAll()
                    },
                    onChangeOctave = { current, nextOct ->
                        val updated = current.copy(octaveOffset = nextOct, enabled = true)
                        onLayerChanged(updated)
                        onSaveAll()
                    },
                    onFullRange = { current ->
                        val updated = current.copy(minKey = 0, maxKey = 127, enabled = true)
                        onLayerChanged(updated)
                        onSaveAll()
                    },
                    onOpenConfig = { idx ->
                        onOpenSlotConfig(idx)
                    },
                    onChangeVolume = { current, newVol ->
                        val clamped = newVol.coerceIn(0f, 1f)
                        val updated = current.copy(
                            volume01 = clamped,
                            enabled = if (clamped > 0.005f) true else current.enabled
                        )
                        onLayerChanged(updated)
                    },
                    onSaveVolume = onSaveAll,
                    onLearnMidi = onStartMidiLearn
                )
            }
        }

        // Barra inferior de estado MIDI / notas ativas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderCard)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (pressedNotes.isNotEmpty()) FaderGreen else FaderCyan)
                )
                Text(
                    text = if (pressedNotes.isNotEmpty()) {
                        "MIDI ATIVO · Notas: ${pressedNotes.joinToString(", ") { midiKeyToName(it) }}"
                    } else {
                        "CONTROLADOR MIDI PRONTO · Toque num crachá CC/PC para mapear"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "Cenas: ${sceneNames.size}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = FaderAmberSoft
            )
        }
    }
}
