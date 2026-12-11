package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.LayerUiState
import kotlin.math.log10
import kotlin.math.roundToInt

private val DigiBg = Color(0xFF05080D)
private val DigiCard = Color(0xFF0B111A)
private val DigiCardActive = Color(0xFF081726)
private val DigiWell = Color(0xFF101926)
private val DigiBorder = Color(0xFF1F2D40)
private val DigiCyan = Color(0xFF00E5FF)
private val DigiCyanSoft = Color(0xFF38BDF8)
private val DigiAmber = Color(0xFFFFB300)
private val DigiGreen = Color(0xFF22C55E)
private val DigiRed = Color(0xFFEF4444)
private val DigiText = Color(0xFFF8FAFC)
private val DigiMuted = Color(0xFF8FA3BA)
private val DigiInk = Color(0xFF05080D)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimbreSelectorModal(
    channelIndex: Int,
    currentPresetIndex: Int,
    currentPresetName: String,
    currentSfLabel: String,
    options: List<TimbrePresetOption>,
    onImportSf: (() -> Unit)? = null,
    onSelectPreset: (TimbrePresetOption) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var pendingOption by remember(channelIndex, currentPresetIndex, currentPresetName, currentSfLabel, options) {
        mutableStateOf(
            options.find { it.presetIndex == currentPresetIndex }
                ?: options.firstOrNull()
                ?: TimbrePresetOption(
                    presetIndex = currentPresetIndex.coerceAtLeast(0),
                    presetName = currentPresetName,
                    sfLabel = currentSfLabel
                )
        )
    }

    val filteredOptions = remember(options, searchQuery) {
        val q = searchQuery.trim().lowercase()
        options.filter { item ->
            q.isEmpty() ||
                item.presetName.lowercase().contains(q) ||
                item.sfLabel.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = DigiBg,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, DigiBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "C${channelIndex + 1}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = DigiAmber
                    )

                    if (onImportSf != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(DigiCyan)
                                .clickable { onImportSf() }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "IMPORTAR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DigiInk
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Buscar...", fontSize = 11.sp, color = DigiMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = DigiText,
                            unfocusedTextColor = DigiText,
                            focusedBorderColor = DigiCyan,
                            unfocusedBorderColor = DigiBorder,
                            focusedContainerColor = DigiCard,
                            unfocusedContainerColor = DigiCard
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DigiWell)
                            .border(1.dp, DigiBorder, RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("FECHAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DigiMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DigiCard)
                        .border(1.5.dp, DigiBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (filteredOptions.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (onImportSf != null) {
                                        "Nenhum arquivo carregado. Toque em IMPORTAR."
                                    } else {
                                        "Nenhum item disponível."
                                    },
                                    fontSize = 12.sp,
                                    color = DigiMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                maxItemsInEachRow = 3
                            ) {
                                filteredOptions.forEach { option ->
                                    val isChosen = option.presetIndex == pendingOption.presetIndex &&
                                        option.presetName == pendingOption.presetName &&
                                        option.sfLabel == pendingOption.sfLabel
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isChosen) DigiCardActive else DigiWell)
                                            .border(
                                                width = if (isChosen) 1.5.dp else 1.dp,
                                                color = if (isChosen) DigiCyan else DigiBorder,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { pendingOption = option }
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = option.presetName.ifBlank { option.sfLabel },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isChosen) DigiCyan else DigiText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (option.sfLabel.isNotBlank()) {
                                            Text(
                                                text = option.sfLabel,
                                                fontSize = 9.sp,
                                                color = DigiGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(DigiWell)
                            .border(1.dp, DigiBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingOption.presetName.ifBlank { pendingOption.sfLabel },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = DigiText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingOption.sfLabel.isNotBlank()) {
                                Text(
                                    text = pendingOption.sfLabel,
                                    fontSize = 9.sp,
                                    color = DigiMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(DigiCyan)
                                .clickable {
                                    onSelectPreset(pendingOption)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "OK",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DigiInk
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDb(vol01: Float): String {
    val v = vol01.coerceIn(0f, 1f)
    if (v <= 0.002f) return "-∞"
    val db = (20.0 * log10(v.toDouble())).coerceIn(-60.0, 6.0)
    return if (db > 0.0) "+${String.format("%.1f", db)}dB" else "${String.format("%.1f", db)}dB"
}

@Composable
private fun DigitalSlimFader(
    value01: Float,
    active: Boolean,
    faderHeight: Dp,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val safeHeight = faderHeight.coerceAtLeast(90.dp)
    val thumbHeightDp = 24.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier.height(safeHeight),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight()
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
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
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .width(5.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(DigiWell)
                    .border(0.5.dp, DigiBorder, RoundedCornerShape(3.dp))
            )

            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .width(5.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (active) {
                                listOf(DigiCyan, DigiCyanSoft)
                            } else {
                                listOf(DigiMuted, Color(0xFF334155))
                            }
                        )
                    )
            )

            val usablePx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
            val topOffsetPx = ((1f - clamped) * usablePx).roundToInt()

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, topOffsetPx) }
                    .fillMaxWidth()
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF1E293B), Color(0xFF0A0F18))
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        color = if (active) DigiCyan else DigiMuted,
                        shape = RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (active) DigiCyan else DigiMuted)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24").forEach { mark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(1.dp)
                            .background(DigiMuted.copy(alpha = 0.7f))
                    )
                    Text(
                        text = mark,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        color = DigiMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenDigitalFaderCard(
    layer: LayerUiState,
    midiMap: Map<String, String>,
    cardWidth: Dp,
    faderHeight: Dp,
    onToggleEnabled: (LayerUiState) -> Unit,
    onOpenConfig: (Int) -> Unit,
    onOpenTimbre: (Int) -> Unit,
    onStepPreset: (LayerUiState, Int) -> Unit,
    onChangeVolume: (LayerUiState, Float) -> Unit,
    onSaveVolume: () -> Unit,
    onLearnMidi: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val chNum = layer.index + 1
    val volPct = (layer.volume01.coerceIn(0f, 1f) * 100f).roundToInt()
    val dbText = formatDb(layer.volume01)
    val volKey = "slot_${chNum}_vol"
    val ccTag = midiMap[volKey]?.takeIf { it.isNotBlank() } ?: "CC:${10 + chNum}"

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(if (layer.enabled) DigiCardActive else DigiCard)
            .border(
                width = if (layer.enabled) 1.5.dp else 1.dp,
                color = if (layer.enabled) DigiCyan else DigiBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Topo interno: Canal + Config + Liga/Desliga
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "C$chNum",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) DigiCyan else DigiText
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(DigiWell)
                        .border(0.8.dp, DigiBorder, RoundedCornerShape(5.dp))
                        .clickable { onOpenConfig(layer.index) }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = DigiAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (layer.enabled) DigiGreen else DigiRed.copy(alpha = 0.22f))
                        .border(0.8.dp, if (layer.enabled) DigiGreen else DigiRed, RoundedCornerShape(5.dp))
                        .clickable { onToggleEnabled(layer) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (layer.enabled) "ON" else "OFF",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (layer.enabled) DigiInk else DigiRed
                    )
                }
            }
        }

        // Fader fino centralizado ocupando o espaço útil
        DigitalSlimFader(
            value01 = layer.volume01,
            active = layer.enabled,
            faderHeight = faderHeight,
            onValueChange = { newVol -> onChangeVolume(layer, newVol) },
            onValueChangeFinished = onSaveVolume
        )

        // Leitura digital + MIDI CC
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(DigiWell)
                .border(0.8.dp, DigiBorder, RoundedCornerShape(6.dp))
                .clickable { onLearnMidi(volKey, "Volume C$chNum") }
                .padding(horizontal = 4.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$volPct% · $dbText · $ccTag",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) DigiCyan else DigiMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Seletor de timbres na base do próprio fader
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(DigiWell)
                .border(0.8.dp, DigiBorder, RoundedCornerShape(7.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, -1) },
                contentAlignment = Alignment.Center
            ) {
                Text("<", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DigiText)
            }

            Box(
                modifier = Modifier
                    .height(14.dp)
                    .width(0.8.dp)
                    .background(DigiBorder)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onOpenTimbre(layer.index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Timbres",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = DigiText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .height(14.dp)
                    .width(0.8.dp)
                    .background(DigiBorder)
            )

            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, 1) },
                contentAlignment = Alignment.Center
            ) {
                Text(">", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DigiText)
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
    val maxLayers = layers.size.coerceAtLeast(1)
    val shownCount = visibleFaders.coerceIn(1, maxLayers)
    val visibleList = remember(layers, shownCount) { layers.take(shownCount) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(DigiBg)
            .padding(6.dp)
    ) {
        val spacingDp = 6.dp
        val columnsVisible = shownCount.coerceIn(1, 5)
        val availableWidth = maxWidth - (spacingDp * (columnsVisible - 1))
        val calculatedWidth = (availableWidth / columnsVisible.toFloat()).coerceAtLeast(108.dp)
        val faderHeight = (maxHeight - 86.dp).coerceIn(96.dp, 260.dp)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacingDp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleList.forEach { layer ->
                FullScreenDigitalFaderCard(
                    layer = layer,
                    midiMap = midiMap,
                    cardWidth = calculatedWidth,
                    faderHeight = faderHeight,
                    onToggleEnabled = { current ->
                        onLayerChanged(current.copy(enabled = !current.enabled))
                        onSaveAll()
                    },
                    onOpenConfig = { idx ->
                        onOpenSlotConfig(idx)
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
                    onChangeVolume = { current, newVol ->
                        onLayerChanged(current.copy(volume01 = newVol.coerceIn(0f, 1f)))
                    },
                    onSaveVolume = onSaveAll,
                    onLearnMidi = onStartMidiLearn
                )
            }
        }
    }
}
