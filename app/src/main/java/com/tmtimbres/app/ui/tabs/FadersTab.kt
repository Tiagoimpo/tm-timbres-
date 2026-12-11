package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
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

private val MontageBg = Color(0xFF04070C)
private val MontageCard = Color(0xFF0E1420)
private val MontageCardActive = Color(0xFF0C1B2C)
private val MontageWell = Color(0xFF080D15)
private val MontageBorder = Color(0xFF1B2738)
private val MontageCyan = Color(0xFF00E5FF)
private val MontageCyanDim = Color(0xFF008394)
private val MontageAmber = Color(0xFFFFB300)
private val MontageGreen = Color(0xFF00E676)
private val MontageRed = Color(0xFFFF1744)
private val MontageText = Color(0xFFE2E8F0)
private val MontageMuted = Color(0xFF64748B)
private val MontageInk = Color(0xFF04070C)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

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

    val rowsOfThree = remember(filteredOptions) {
        filteredOptions.chunked(3)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(12.dp),
            color = MontageBg,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, MontageBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PART ${channelIndex + 1} · TIMBRES",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )

                    if (onImportSf != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCyan)
                                .clickable { onImportSf() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "IMPORTAR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MontageInk
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Procurar som...", fontSize = 11.sp, color = MontageMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MontageText,
                            unfocusedTextColor = MontageText,
                            focusedBorderColor = MontageCyan,
                            unfocusedBorderColor = MontageBorder,
                            focusedContainerColor = MontageCard,
                            unfocusedContainerColor = MontageCard
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageBorder, RoundedCornerShape(6.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("FECHAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MontageMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MontageCard)
                        .border(1.dp, MontageBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (rowsOfThree.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (onImportSf != null) {
                                        "Nenhum som importado. Clique em IMPORTAR."
                                    } else {
                                        "Nenhum som carregado."
                                    },
                                    fontSize = 11.sp,
                                    color = MontageMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            rowsOfThree.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowItems.forEach { option ->
                                        val isChosen = option.presetIndex == pendingOption.presetIndex &&
                                            option.presetName == pendingOption.presetName &&
                                            option.sfLabel == pendingOption.sfLabel
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isChosen) MontageCardActive else MontageWell)
                                                .border(
                                                    width = if (isChosen) 1.5.dp else 1.dp,
                                                    color = if (isChosen) MontageCyan else MontageBorder,
                                                    shape = RoundedCornerShape(6.dp)
                                                )
                                                .clickable { pendingOption = option }
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = option.presetName.ifBlank { option.sfLabel },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isChosen) MontageCyan else MontageText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (option.sfLabel.isNotBlank()) {
                                                Text(
                                                    text = option.sfLabel,
                                                    fontSize = 9.sp,
                                                    color = MontageGreen,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingOption.presetName.ifBlank { pendingOption.sfLabel },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MontageText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingOption.sfLabel.isNotBlank()) {
                                Text(
                                    text = pendingOption.sfLabel,
                                    fontSize = 9.sp,
                                    color = MontageMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCyan)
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
                                color = MontageInk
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
private fun SlimMontageFader(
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
    val safeHeight = faderHeight.coerceAtLeast(80.dp)
    val thumbHeightDp = 22.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier.height(safeHeight),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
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
                    .padding(vertical = 6.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MontageWell)
                    .border(0.5.dp, MontageBorder, RoundedCornerShape(2.dp))
            )

            Box(
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .width(4.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (active) {
                                listOf(MontageCyan, MontageCyanDim)
                            } else {
                                listOf(MontageMuted, Color(0xFF2C394B))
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
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF212E3D), Color(0xFF090E16))
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        color = if (active) MontageCyan else MontageMuted,
                        shape = RoundedCornerShape(5.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (active) MontageCyan else MontageMuted)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24").forEach { mark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(1.dp)
                            .background(MontageMuted.copy(alpha = 0.6f))
                    )
                    Text(
                        text = mark,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MontageMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun MontageChannelStrip(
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
    val timbreName = layer.presetName.ifBlank { layer.sfLabel.ifBlank { "Sem Timbre" } }

    var showHoldMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (layer.enabled) MontageCardActive else MontageCard)
            .border(
                width = if (layer.enabled) 1.2.dp else 1.dp,
                color = if (layer.enabled) MontageCyan else MontageBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "P$chNum",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) MontageCyan else MontageText
            )

            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(4.dp))
                        .clickable { onOpenConfig(layer.index) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (layer.enabled) MontageGreen else MontageRed.copy(alpha = 0.22f))
                        .border(0.8.dp, if (layer.enabled) MontageGreen else MontageRed, RoundedCornerShape(4.dp))
                        .clickable { onToggleEnabled(layer) }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (layer.enabled) "ON" else "OFF",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (layer.enabled) MontageInk else MontageRed
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, -1) },
                contentAlignment = Alignment.Center
            ) {
                Text("<", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MontageText)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onOpenTimbre(layer.index) }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = timbreName,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = MontageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, 1) },
                contentAlignment = Alignment.Center
            ) {
                Text(">", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MontageText)
            }
        }

        SlimMontageFader(
            value01 = layer.volume01,
            active = layer.enabled,
            faderHeight = faderHeight,
            onValueChange = { newVol -> onChangeVolume(layer, newVol) },
            onValueChangeFinished = onSaveVolume
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { showHoldMenu = true },
                        onTap = { onLearnMidi(volKey, "Volume P$chNum") }
                    )
                }
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$volPct% · $dbText · $ccTag",
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) MontageCyan else MontageMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            DropdownMenu(
                expanded = showHoldMenu,
                onDismissRequest = { showHoldMenu = false },
                modifier = Modifier
                    .background(MontageCard)
                    .border(1.dp, MontageCyan, RoundedCornerShape(6.dp))
            ) {
                DropdownMenuItem(
                    text = { Text("0 dB (100%)", fontSize = 11.sp, color = MontageText) },
                    onClick = {
                        onChangeVolume(layer, 1.0f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("Mudo / Zero", fontSize = 11.sp, color = MontageRed) },
                    onClick = {
                        onChangeVolume(layer, 0.0f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("MIDI Learn", fontSize = 11.sp, color = MontageCyan) },
                    onClick = {
                        onLearnMidi(volKey, "Volume P$chNum")
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("Reset (Default)", fontSize = 11.sp, color = MontageAmber) },
                    onClick = {
                        onChangeVolume(layer, 0.75f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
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
    val shownCount = 8
    val visibleList = remember(layers) { layers.take(shownCount) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MontageBg)
            .padding(4.dp)
    ) {
        val spacingDp = 4.dp
        val availableWidth = maxWidth - (spacingDp * (shownCount - 1))
        val cardWidth = (availableWidth / shownCount.toFloat()).coerceIn(40.dp, 120.dp)
        val faderHeight = (maxHeight - 74.dp).coerceAtLeast(80.dp)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacingDp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleList.forEach { layer ->
                MontageChannelStrip(
                    layer = layer,
                    midiMap = midiMap,
                    cardWidth = cardWidth,
                    faderHeight = faderHeight,
                    onToggleEnabled = { current ->
                        onLayerChanged(current.copy(enabled = !current.enabled))
                        onSaveAll()
                    },
                    onOpenConfig = onOpenSlotConfig,
                    onOpenTimbre = onOpenSfSelector,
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
package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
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

private val MontageBg = Color(0xFF04070C)
private val MontageCard = Color(0xFF0E1420)
private val MontageCardActive = Color(0xFF0C1B2C)
private val MontageWell = Color(0xFF080D15)
private val MontageBorder = Color(0xFF1B2738)
private val MontageCyan = Color(0xFF00E5FF)
private val MontageCyanDim = Color(0xFF008394)
private val MontageAmber = Color(0xFFFFB300)
private val MontageGreen = Color(0xFF00E676)
private val MontageRed = Color(0xFFFF1744)
private val MontageText = Color(0xFFE2E8F0)
private val MontageMuted = Color(0xFF64748B)
private val MontageInk = Color(0xFF04070C)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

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

    val rowsOfThree = remember(filteredOptions) {
        filteredOptions.chunked(3)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(12.dp),
            color = MontageBg,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, MontageBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PART ${channelIndex + 1} · TIMBRES",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )

                    if (onImportSf != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCyan)
                                .clickable { onImportSf() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "IMPORTAR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MontageInk
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Procurar som...", fontSize = 11.sp, color = MontageMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MontageText,
                            unfocusedTextColor = MontageText,
                            focusedBorderColor = MontageCyan,
                            unfocusedBorderColor = MontageBorder,
                            focusedContainerColor = MontageCard,
                            unfocusedContainerColor = MontageCard
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageBorder, RoundedCornerShape(6.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("FECHAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MontageMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MontageCard)
                        .border(1.dp, MontageBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (rowsOfThree.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (onImportSf != null) {
                                        "Nenhum som importado. Clique em IMPORTAR."
                                    } else {
                                        "Nenhum som carregado."
                                    },
                                    fontSize = 11.sp,
                                    color = MontageMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            rowsOfThree.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowItems.forEach { option ->
                                        val isChosen = option.presetIndex == pendingOption.presetIndex &&
                                            option.presetName == pendingOption.presetName &&
                                            option.sfLabel == pendingOption.sfLabel
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isChosen) MontageCardActive else MontageWell)
                                                .border(
                                                    width = if (isChosen) 1.5.dp else 1.dp,
                                                    color = if (isChosen) MontageCyan else MontageBorder,
                                                    shape = RoundedCornerShape(6.dp)
                                                )
                                                .clickable { pendingOption = option }
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = option.presetName.ifBlank { option.sfLabel },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isChosen) MontageCyan else MontageText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (option.sfLabel.isNotBlank()) {
                                                Text(
                                                    text = option.sfLabel,
                                                    fontSize = 9.sp,
                                                    color = MontageGreen,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingOption.presetName.ifBlank { pendingOption.sfLabel },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MontageText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingOption.sfLabel.isNotBlank()) {
                                Text(
                                    text = pendingOption.sfLabel,
                                    fontSize = 9.sp,
                                    color = MontageMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCyan)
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
                                color = MontageInk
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
private fun SlimMontageFader(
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
    val safeHeight = faderHeight.coerceAtLeast(80.dp)
    val thumbHeightDp = 22.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier.height(safeHeight),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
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
                    .padding(vertical = 6.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MontageWell)
                    .border(0.5.dp, MontageBorder, RoundedCornerShape(2.dp))
            )

            Box(
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .width(4.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (active) {
                                listOf(MontageCyan, MontageCyanDim)
                            } else {
                                listOf(MontageMuted, Color(0xFF2C394B))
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
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF212E3D), Color(0xFF090E16))
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        color = if (active) MontageCyan else MontageMuted,
                        shape = RoundedCornerShape(5.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (active) MontageCyan else MontageMuted)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24").forEach { mark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(1.dp)
                            .background(MontageMuted.copy(alpha = 0.6f))
                    )
                    Text(
                        text = mark,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MontageMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun MontageChannelStrip(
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
    val timbreName = layer.presetName.ifBlank { layer.sfLabel.ifBlank { "Sem Timbre" } }

    var showHoldMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (layer.enabled) MontageCardActive else MontageCard)
            .border(
                width = if (layer.enabled) 1.2.dp else 1.dp,
                color = if (layer.enabled) MontageCyan else MontageBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "P$chNum",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) MontageCyan else MontageText
            )

            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(4.dp))
                        .clickable { onOpenConfig(layer.index) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (layer.enabled) MontageGreen else MontageRed.copy(alpha = 0.22f))
                        .border(0.8.dp, if (layer.enabled) MontageGreen else MontageRed, RoundedCornerShape(4.dp))
                        .clickable { onToggleEnabled(layer) }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (layer.enabled) "ON" else "OFF",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (layer.enabled) MontageInk else MontageRed
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, -1) },
                contentAlignment = Alignment.Center
            ) {
                Text("<", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MontageText)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onOpenTimbre(layer.index) }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = timbreName,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = MontageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, 1) },
                contentAlignment = Alignment.Center
            ) {
                Text(">", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MontageText)
            }
        }

        SlimMontageFader(
            value01 = layer.volume01,
            active = layer.enabled,
            faderHeight = faderHeight,
            onValueChange = { newVol -> onChangeVolume(layer, newVol) },
            onValueChangeFinished = onSaveVolume
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { showHoldMenu = true },
                        onTap = { onLearnMidi(volKey, "Volume P$chNum") }
                    )
                }
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$volPct% · $dbText · $ccTag",
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (layer.enabled) MontageCyan else MontageMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            DropdownMenu(
                expanded = showHoldMenu,
                onDismissRequest = { showHoldMenu = false },
                modifier = Modifier
                    .background(MontageCard)
                    .border(1.dp, MontageCyan, RoundedCornerShape(6.dp))
            ) {
                DropdownMenuItem(
                    text = { Text("0 dB (100%)", fontSize = 11.sp, color = MontageText) },
                    onClick = {
                        onChangeVolume(layer, 1.0f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("Mudo / Zero", fontSize = 11.sp, color = MontageRed) },
                    onClick = {
                        onChangeVolume(layer, 0.0f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("MIDI Learn", fontSize = 11.sp, color = MontageCyan) },
                    onClick = {
                        onLearnMidi(volKey, "Volume P$chNum")
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
                )
                DropdownMenuItem(
                    text = { Text("Reset (Default)", fontSize = 11.sp, color = MontageAmber) },
                    onClick = {
                        onChangeVolume(layer, 0.75f)
                        onSaveVolume()
                        showHoldMenu = false
                    },
                    colors = MenuDefaults.itemColors()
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
    val shownCount = 8
    val visibleList = remember(layers) { layers.take(shownCount) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MontageBg)
            .padding(4.dp)
    ) {
        val spacingDp = 4.dp
        val availableWidth = maxWidth - (spacingDp * (shownCount - 1))
        val cardWidth = (availableWidth / shownCount.toFloat()).coerceIn(40.dp, 120.dp)
        val faderHeight = (maxHeight - 74.dp).coerceAtLeast(80.dp)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacingDp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleList.forEach { layer ->
                MontageChannelStrip(
                    layer = layer,
                    midiMap = midiMap,
                    cardWidth = cardWidth,
                    faderHeight = faderHeight,
                    onToggleEnabled = { current ->
                        onLayerChanged(current.copy(enabled = !current.enabled))
                        onSaveAll()
                    },
                    onOpenConfig = onOpenSlotConfig,
                    onOpenTimbre = onOpenSfSelector,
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
