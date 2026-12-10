package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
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

@Composable
private fun VerticalChannelColumn(
    layer: LayerUiState,
    soloIndex: Int?,
    midiCode: String?,
    onToggleSolo: (Int) -> Unit,
    onToggleEnabled: (LayerUiState) -> Unit,
    onOpenTimbre: (Int) -> Unit,
    onChangeOctave: (LayerUiState, Int) -> Unit,
    onFullRange: (LayerUiState) -> Unit,
    onOpenConfig: (Int) -> Unit,
    onChangeVolume: (LayerUiState, Float) -> Unit,
    onSaveVolume: () -> Unit,
    onLearnMidi: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSolo = soloIndex == layer.index
    val effectivelyActive = layer.enabled && (soloIndex == null || isSolo)
    val volPct = (layer.volume01.coerceIn(0f, 1f) * 100f).roundToInt()
    val octText = when {
        layer.octaveOffset > 0 -> "+${layer.octaveOffset}"
        else -> "${layer.octaveOffset}"
    }
    val timbreLabel = layer.presetName.ifBlank {
        layer.sfLabel.ifBlank { "Selecionar Timbre" }
    }
    val volControlId = "slot_${layer.index + 1}_vol"

    Column(
        modifier = modifier
            .width(176.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(if (effectivelyActive) FaderCardActive else FaderCard)
            .border(
                width = if (effectivelyActive) 1.5.dp else 1.dp,
                color = if (effectivelyActive) FaderAmber else FaderBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Cabeçalho vertical: Canal + único botão Liga/Desliga
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "C${layer.index + 1}",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (effectivelyActive) FaderAmberSoft else FaderText
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (layer.enabled) FaderGreen.copy(alpha = 0.20f) else FaderRed.copy(alpha = 0.16f))
                    .border(
                        width = 1.dp,
                        color = if (layer.enabled) FaderGreen else FaderRed.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(7.dp)
                    )
                    .clickable { onToggleEnabled(layer) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (layer.enabled) "ON" else "OFF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (layer.enabled) FaderGreen else FaderRed
                )
            }
        }

        // 2. Seletor de Timbre do canal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .clickable { onOpenTimbre(layer.index) }
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "TIMBRE",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = FaderCyan
            )
            Text(
                text = timbreLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = FaderText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 3. Linha vertical: SOLO
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSolo) FaderAmber else FaderInner)
                .border(1.dp, if (isSolo) FaderAmberSoft else FaderBorder, RoundedCornerShape(8.dp))
                .clickable { onToggleSolo(layer.index) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isSolo) "SOLO ATIVO" else "SOLO",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isSolo) FaderDarkInk else FaderText
            )
        }

        // 4. Linha vertical: Oitava (- / valor / +)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "OITAVA",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = FaderMutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onChangeOctave(layer, (layer.octaveOffset - 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Oit -", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }

                Text(
                    text = octText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderAmberSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(28.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FaderCard)
                        .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                        .clickable { onChangeOctave(layer, (layer.octaveOffset + 1).coerceIn(-3, 3)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Oit +", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FaderText)
                }
            }
        }

        // 5. Linha vertical: Alcance Full + Ajustes (Split / Faixa)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderInner)
                    .border(1.dp, FaderBorder, RoundedCornerShape(7.dp))
                    .clickable { onFullRange(layer) },
                contentAlignment = Alignment.Center
            ) {
                Text("FULL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderInner)
                    .border(1.dp, FaderCyan.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                    .clickable { onOpenConfig(layer.index) },
                contentAlignment = Alignment.Center
            ) {
                Text("SPLIT / CFG", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderCyan)
            }
        }

        // 6. Bloco vertical de Volume do canal + barra visual + MIDI Learn
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(FaderInner)
                .border(1.dp, FaderBorder, RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VOLUME",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = FaderMutedText
                )
                Text(
                    text = "$volPct%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderAmberSoft
                )
            }

            // Medidor de nível vertical
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(FaderCard)
                    .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                    .padding(3.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(layer.volume01.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (effectivelyActive) FaderAmber else FaderMutedText.copy(alpha = 0.45f))
                )
            }

            Slider(
                value = layer.volume01.coerceIn(0f, 1f),
                onValueChange = { newVol -> onChangeVolume(layer, newVol) },
                onValueChangeFinished = onSaveVolume,
                colors = SliderDefaults.colors(
                    thumbColor = FaderAmberSoft,
                    activeTrackColor = FaderAmber,
                    inactiveTrackColor = FaderCard
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(FaderCard)
                    .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
                    .clickable { onLearnMidi(volControlId, "Volume C${layer.index + 1}") }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (!midiCode.isNullOrBlank()) midiCode else "MIDI: Sem vínculo",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!midiCode.isNullOrBlank()) FaderCyan else FaderMutedText,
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
    val activeSolo: Int? = soloIndex.takeIf { it in layers.indices }
    val shownCount = visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1))
    val visibleList = remember(layers, shownCount) { layers.take(shownCount) }
    val masterPct = if (muted) 0 else (masterVol.coerceIn(0f, 1f) * 100f).roundToInt()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FaderCanvas)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Barra superior: quantidade de faders + Master + Mudo + Pânico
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
                val maxAvailable = layers.size.coerceAtLeast(1)
                if (count <= maxAvailable) {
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
        }

        // Lista horizontal das colunas verticais de cada canal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleList.forEach { layer ->
                val volKey = "slot_${layer.index + 1}_vol"
                VerticalChannelColumn(
                    layer = layer,
                    soloIndex = activeSolo,
                    midiCode = midiMap[volKey],
                    onToggleSolo = { idx ->
                        soloIndex = if (soloIndex == idx) -1 else idx
                    },
                    onToggleEnabled = { current ->
                        val nextEnabled = !current.enabled
                        val updated = current.copy(enabled = nextEnabled)
                        onLayerChanged(updated)
                        onSaveAll()
                    },
                    onOpenTimbre = { idx ->
                        onOpenSfSelector(idx)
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
    }
}
