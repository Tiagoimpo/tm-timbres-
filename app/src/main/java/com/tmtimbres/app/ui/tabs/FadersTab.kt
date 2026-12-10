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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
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

private val FaderCanvas = Color(0xFF0A0E14)
private val FaderColumnBg = Color(0xFF131820)
private val FaderColumnActiveBg = Color(0xFF17202C)
private val FaderSlotBg = Color(0xFF0D1117)
private val FaderBorder = Color(0xFF283242)
private val FaderCapTop = Color(0xFF343E4E)
private val FaderCapMid = Color(0xFF1D2430)
private val FaderCapBot = Color(0xFF0E131A)
private val FaderGlowCyan = Color(0xFF38BDF8)
private val FaderCyan = Color(0xFF29B6F6)
private val FaderAmber = Color(0xFFFFB300)
private val FaderAmberSoft = Color(0xFFFFD54F)
private val FaderGreen = Color(0xFF22C55E)
private val FaderRed = Color(0xFFEF4444)
private val FaderText = Color(0xFFF1F5F9)
private val FaderMuted = Color(0xFF94A3B8)
private val FaderDarkInk = Color(0xFF090D12)

private fun midiKeyToName(midi: Int): String {
    val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val safe = midi.coerceIn(0, 127)
    return "${notes[safe % 12]}${(safe / 12) - 1}"
}

private fun volumeToDbLabel(vol01: Float): String {
    val v = vol01.coerceIn(0f, 1f)
    if (v <= 0.002f) return "-∞"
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
            .background(FaderSlotBg)
            .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = activeColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioConsoleFader(
    value01: Float,
    active: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val faderHeightDp = 184.dp
    val thumbHeightDp = 34.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(faderHeightDp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Trilho central + pega física estilo mesa de estúdio
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                .clip(RoundedCornerShape(8.dp))
                .background(FaderSlotBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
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
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Sulco do fader
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF070A0E))
            )

            // Preenchimento iluminado abaixo da pega
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        if (active) FaderGlowCyan else FaderMuted.copy(alpha = 0.35f)
                    )
            )

            val usablePx = (trackHeightPx - thumbHeightPx - with(density) { 12.dp.toPx() }).coerceAtLeast(0f)
            val topOffsetPx = ((1f - clamped) * usablePx).roundToInt()

            // Cap / pega larga estilo console
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, topOffsetPx) }
                    .fillMaxWidth()
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(FaderCapTop, FaderCapMid, FaderCapBot)
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (active) Color(0xFF5A687E) else FaderBorder,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(1.5.dp)
                            .background(Color(0xFF64748B))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) FaderGlowCyan else FaderMuted)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(1.5.dp)
                            .background(Color(0xFF64748B))
                    )
                }
            }
        }

        // Escala de dB com marcações
        Column(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24", "-∞").forEach { mark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(1.dp)
                            .background(
                                if (mark == "0") FaderGlowCyan else FaderMuted.copy(alpha = 0.6f)
                            )
                    )
                    Text(
                        text = mark,
                        fontSize = 8.sp,
                        fontWeight = if (mark == "0") FontWeight.Bold else FontWeight.Normal,
                        color = if (mark == "0") FaderGlowCyan else FaderMuted,
                        maxLines = 1
                    )
                }
            }
        }

        // Medidor de nível vertical ao lado
        Box(
            modifier = Modifier
                .width(12.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(5.dp))
                .background(FaderSlotBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
                .padding(2.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight((clamped * if (active) 0.92f else 0.1f).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (active) FaderGreen else FaderMuted.copy(alpha = 0.3f))
            )
        }
    }
}

@Composable
private fun ConsoleChannelStrip(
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
        layer.sfLabel.ifBlank { "VAZIO" }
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
            .width(226.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (effectivelyActive) FaderColumnActiveBg else FaderColumnBg)
            .border(
                width = if (effectivelyActive) 1.5.dp else 1.dp,
                color = if (effectivelyActive) FaderCyan else FaderBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Topo do canal: C1 + ON/OFF + CC
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "C$chNum",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (effectivelyActive) FaderGlowCyan else FaderText
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (layer.enabled) FaderGreen else FaderRed.copy(alpha = 0.25f))
                    .border(
                        width = 1.dp,
                        color = if (layer.enabled) FaderGreen else FaderRed,
                        shape = RoundedCornerShape(6.dp)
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

        // Bloco de timbre estilo slot de console
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(FaderSlotBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(7.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (layer.sfLabel.isNotBlank()) layer.sfLabel else "SF2 / TIMBRE",
                    fontSize = 8.sp,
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
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(FaderColumnBg)
                        .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
                        .clickable { onStepPreset(layer, -1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("<", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = FaderText)
                }

                Box(
                    modifier = Modifier
                        .weight(1.5f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(FaderColumnBg)
                        .border(1.dp, FaderCyan.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                        .clickable { onOpenTimbre(layer.index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("LISTA", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = FaderCyan)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(FaderColumnBg)
                        .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
                        .clickable { onStepPreset(layer, 1) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(">", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = FaderText)
                }
            }
        }

        // Solo e Oitava
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSolo) FaderAmber.copy(alpha = 0.25f) else FaderSlotBg)
                    .border(1.dp, if (isSolo) FaderAmber else FaderBorder, RoundedCornerShape(6.dp))
                    .clickable { onToggleSolo(layer.index) }
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSolo) "SOLO ON" else "S",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSolo) FaderAmberSoft else FaderText
                )
                MidiTagBadge(
                    label = soloTag,
                    onClick = { onLearnMidi(soloKey, "Solo C$chNum") }
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(FaderSlotBg)
                    .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("OIT", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = FaderMuted)
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(FaderColumnBg)
                        .clickable { onChangeOctave(layer, (layer.octaveOffset - 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("-", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }
                Text(
                    text = octText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderGlowCyan,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(20.dp)
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(FaderColumnBg)
                        .clickable { onChangeOctave(layer, (layer.octaveOffset + 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }
                MidiTagBadge(
                    label = octTag,
                    onClick = { onLearnMidi(octKey, "Oitava C$chNum") }
                )
            }
        }

        // Faixa / Split
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(FaderSlotBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = rangeLabel,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = FaderMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(FaderColumnBg)
                    .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
                    .clickable { onFullRange(layer) },
                contentAlignment = Alignment.Center
            ) {
                Text("FULL", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = FaderText)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(FaderColumnBg)
                    .border(1.dp, FaderCyan.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                    .clickable { onOpenConfig(layer.index) },
                contentAlignment = Alignment.Center
            ) {
                Text("KEY/TOM", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = FaderCyan)
            }
            MidiTagBadge(
                label = splitTag,
                onClick = { onLearnMidi(splitKey, "Split/Faixa C$chNum") }
            )
        }

        // Volume + Fader estilo console
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderSlotBg)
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
                    text = "$volPct%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderText
                )
                Text(
                    text = dbLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderGlowCyan
                )
            }

            StudioConsoleFader(
                value01 = layer.volume01,
                active = effectivelyActive,
                onValueChange = { newVol -> onChangeVolume(layer, newVol) },
                onValueChangeFinished = onSaveVolume
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .background(FaderColumnBg)
                    .border(1.dp, FaderBorder, RoundedCornerShape(5.dp))
                    .clickable { onLearnMidi(volKey, "Volume C$chNum") }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$volTag · Fader C$chNum",
                    fontSize = 8.sp,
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
    val savedVolumesBeforeSolo = remember { mutableStateMapOf<Int, Float>() }
    val activeSolo: Int? = soloIndex.takeIf { it in layers.indices }
    val shownCount = visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1))
    val visibleList = remember(layers, shownCount) { layers.take(shownCount) }
    val masterPct = if (muted) 0 else (masterVol.coerceIn(0f, 1f) * 100f).roundToInt()
    val masterMidiTag = midiMap["master_vol"]?.takeIf { it.isNotBlank() } ?: "CC:7 (Master)"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FaderCanvas)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(FaderColumnBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(9.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CANAIS:",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FaderGlowCyan
            )

            listOf(2, 4, 6, 8, 12).forEach { count ->
                if (count <= layers.size.coerceAtLeast(1)) {
                    val selected = shownCount == count
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) FaderCyan else FaderSlotBg)
                            .border(1.dp, if (selected) FaderGlowCyan else FaderBorder, RoundedCornerShape(6.dp))
                            .clickable { onUpdateVisibleFaders(count) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "$count",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) FaderDarkInk else FaderText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "MASTER $masterPct%",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (muted) FaderRed else FaderGlowCyan
            )

            Slider(
                value = if (muted) 0f else masterVol.coerceIn(0f, 1f),
                onValueChange = onMasterVolChange,
                onValueChangeFinished = onMasterVolDone,
                colors = SliderDefaults.colors(
                    thumbColor = FaderGlowCyan,
                    activeTrackColor = FaderGlowCyan,
                    inactiveTrackColor = FaderSlotBg
                ),
                modifier = Modifier.width(105.dp)
            )

            OutlinedButton(
                onClick = onToggleMute,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text(
                    text = if (muted) "SEM SOM" else "MUDO",
                    fontSize = 9.sp,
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
                        savedVolumesBeforeSolo.clear()
                    }
                    soloIndex = -1
                    onExecControl("panic")
                },
                colors = ButtonDefaults.buttonColors(containerColor = FaderRed),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text(
                    text = "LIMPAR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderText
                )
            }

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderSlotBg)
                    .border(1.dp, FaderBorder, RoundedCornerShape(7.dp))
                    .clickable { onStartMidiLearn("master_vol", "Master Volume") }
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MIDI MAP", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = FaderMuted)
                Text(masterMidiTag, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = FaderGlowCyan)
            }
        }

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
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderMuted
                )
                sceneNames.forEach { sceneName ->
                    val isCurrent = sceneName == activeScene
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isCurrent) FaderCyan.copy(alpha = 0.22f) else FaderColumnBg)
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) FaderGlowCyan else FaderBorder,
                                shape = RoundedCornerShape(7.dp)
                            )
                            .clickable {
                                soloIndex = -1
                                savedVolumesBeforeSolo.clear()
                                onApplyScene(sceneName)
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = sceneName,
                            fontSize = 9.sp,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isCurrent) FaderGlowCyan else FaderText
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            visibleList.forEach { layer ->
                ConsoleChannelStrip(
                    layer = layer,
                    soloIndex = activeSolo,
                    midiMap = midiMap,
                    onToggleSolo = { idx ->
                        if (soloIndex == idx) {
                            layers.forEach { l ->
                                val prev = savedVolumesBeforeSolo[l.index]
                                if (prev != null) onLayerChanged(l.copy(volume01 = prev))
                            }
                            savedVolumesBeforeSolo.clear()
                            soloIndex = -1
                        } else {
                            if (soloIndex == -1) {
                                savedVolumesBeforeSolo.clear()
                                layers.forEach { savedVolumesBeforeSolo[it.index] = it.volume01 }
                            }
                            soloIndex = idx
                            layers.forEach { l ->
                                val targetVol = if (l.index == idx) {
                                    (savedVolumesBeforeSolo[l.index] ?: l.volume01).coerceAtLeast(0.85f)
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
                        onLayerChanged(current.copy(enabled = !current.enabled))
                        onSaveAll()
                    },
                    onOpenTimbre = { idx ->
                        onOpenSfSelector(idx)
                    },
                    onStepPreset = { current, delta ->
                        val nextIdx = (current.presetIndex + delta).coerceAtLeast(0)
                        onLayerChanged(
                            current.copy(
                                presetIndex = nextIdx,
                                presetName = "Timbre ${nextIdx + 1}"
                            )
                        )
                        onSaveAll()
                    },
                    onChangeOctave = { current, nextOct ->
                        onLayerChanged(current.copy(octaveOffset = nextOct))
                        onSaveAll()
                    },
                    onFullRange = { current ->
                        onLayerChanged(current.copy(minKey = 0, maxKey = 127))
                        onSaveAll()
                    },
                    onOpenConfig = { idx ->
                        onOpenSlotConfig(idx)
                    },
                    onChangeVolume = { current, newVol ->
                        onLayerChanged(current.copy(volume01 = newVol.coerceIn(0f, 1f)))
                    },
                    onSaveVolume = onSaveAll,
                    onLearnMidi = onStartMidiLearn
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderColumnBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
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
                        .background(if (pressedNotes.isNotEmpty()) FaderGreen else FaderGlowCyan)
                )
                Text(
                    text = if (pressedNotes.isNotEmpty()) {
                        "MIDI ATIVO · Notas: ${pressedNotes.joinToString(", ") { midiKeyToName(it) }}"
                    } else {
                        "CONTROLADOR MIDI PRONTO · Toque num crachá CC/PC para mapear"
                    },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "Cenas: ${sceneNames.size}",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = FaderGlowCyan
            )
        }
    }
}
