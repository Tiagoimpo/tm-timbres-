package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.LayerUiState
import kotlin.math.log10
import kotlin.math.roundToInt

private val FaderBgDark = Color(0xFF070B10)
private val FaderCardDark = Color(0xFF0E1520)
private val FaderCardActiveBg = Color(0xFF0B1928)
private val FaderControlDark = Color(0xFF141E2C)
private val FaderBorderIdle = Color(0xFF283446)
private val FaderCyanBright = Color(0xFF1CC8FF)
private val FaderCyanMid = Color(0xFF0EA5E9)
private val FaderCapTop = Color(0xFF334155)
private val FaderCapBot = Color(0xFF111827)
private val FaderAmber = Color(0xFFFFB300)
private val FaderAmberSoft = Color(0xFFFFD54F)
private val FaderGreen = Color(0xFF22C55E)
private val FaderRed = Color(0xFFDC2626)
private val FaderRedDark = Color(0xFF7F1D1D)
private val FaderText = Color(0xFFF8FAFC)
private val FaderMuted = Color(0xFF94A3B8)
private val FaderInkDark = Color(0xFF070B10)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String,
    val category: String = "Geral"
)

private val StudioCategories = listOf(
    "Todos",
    "Piano",
    "Keyboard",
    "Organ",
    "Vintage",
    "Acoustic",
    "Strings",
    "Brass",
    "Synth",
    "Lead",
    "Pad"
)

private fun inferCategory(name: String, explicit: String): String {
    if (explicit.isNotBlank() && explicit != "Geral") return explicit
    val lower = name.lowercase()
    return when {
        "piano" in lower || "grand" in lower || "cfx" in lower || "ep " in lower -> "Piano"
        "rhodes" in lower || "wurli" in lower || "dx7" in lower || "key" in lower -> "Keyboard"
        "organ" in lower || "hammond" in lower || "bars" in lower || "church" in lower || "shorgan" in lower -> "Organ"
        "vintage" in lower || "cassotto" in lower || "tango" in lower || "musette" in lower || "sanfona" in lower -> "Vintage"
        "guitar" in lower || "violao" in lower || "acoustic" in lower || "pluck" in lower -> "Acoustic"
        "string" in lower || "violin" in lower || "cello" in lower || "ensemble" in lower -> "Strings"
        "brass" in lower || "trumpet" in lower || "sax" in lower || "horn" in lower -> "Brass"
        "pad" in lower || "shine" in lower || "warm" in lower || "choir" in lower -> "Pad"
        "lead" in lower || "solo" in lower -> "Lead"
        "synth" in lower || "saw" in lower || "sub" in lower || "arp" in lower -> "Synth"
        else -> "Todos"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimbreSelectorModal(
    channelIndex: Int,
    currentPresetIndex: Int,
    currentPresetName: String,
    currentSfLabel: String,
    options: List<TimbrePresetOption>,
    onSelectPreset: (TimbrePresetOption) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Todos") }
    var searchQuery by remember { mutableStateOf("") }
    var pendingOption by remember(channelIndex, currentPresetIndex, currentPresetName, currentSfLabel, options) {
        mutableStateOf(
            options.find { it.presetIndex == currentPresetIndex }
                ?: TimbrePresetOption(
                    presetIndex = currentPresetIndex.coerceAtLeast(0),
                    presetName = currentPresetName.ifBlank { "Timbre ${currentPresetIndex + 1}" },
                    sfLabel = currentSfLabel
                )
        )
    }

    val effectiveOptions = remember(options, currentPresetIndex, currentPresetName, currentSfLabel) {
        if (options.isNotEmpty()) options
        else (0 until 16).map { idx ->
            TimbrePresetOption(
                presetIndex = idx,
                presetName = if (idx == currentPresetIndex && currentPresetName.isNotBlank()) {
                    currentPresetName
                } else {
                    "Timbre ${idx + 1}"
                },
                sfLabel = currentSfLabel
            )
        }
    }

    val filteredOptions = remember(effectiveOptions, selectedCategory, searchQuery) {
        effectiveOptions.filter { item ->
            val cat = inferCategory(item.presetName, item.category)
            val matchesCategory = selectedCategory == "Todos" || cat.equals(selectedCategory, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.presetName.lowercase().contains(q) ||
                item.sfLabel.lowercase().contains(q) ||
                "${item.presetIndex + 1}".contains(q)
            matchesCategory && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(14.dp),
            color = FaderBgDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, FaderBorderIdle, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "C${channelIndex + 1} · TIMBRES",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = FaderAmber
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text("Buscar timbre ou SF2...", fontSize = 11.sp, color = FaderMuted)
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FaderText,
                            unfocusedTextColor = FaderText,
                            focusedBorderColor = FaderCyanBright,
                            unfocusedBorderColor = FaderBorderIdle,
                            focusedContainerColor = FaderCardDark,
                            unfocusedContainerColor = FaderCardDark
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(FaderControlDark)
                            .border(1.dp, FaderBorderIdle, RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("FECHAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FaderCardDark)
                        .border(1.5.dp, FaderBorderIdle, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioCategories.forEach { category ->
                            val isSelected = selectedCategory == category
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) FaderAmber else FaderControlDark)
                                    .border(
                                        1.dp,
                                        if (isSelected) FaderAmberSoft else FaderBorderIdle,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { selectedCategory = category }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = category,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) FaderInkDark else FaderText
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            maxItemsInEachRow = 4
                        ) {
                            filteredOptions.forEach { option ->
                                val isChosen = option.presetIndex == pendingOption.presetIndex &&
                                    option.presetName == pendingOption.presetName
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isChosen) FaderCardActiveBg else FaderControlDark)
                                        .border(
                                            width = if (isChosen) 1.5.dp else 1.dp,
                                            color = if (isChosen) FaderCyanBright else FaderBorderIdle,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { pendingOption = option }
                                        .padding(7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${option.presetIndex + 1}: ${option.presetName}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isChosen) FaderCyanBright else FaderText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = option.sfLabel.ifBlank { "SoundFont" },
                                        fontSize = 9.sp,
                                        color = FaderGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(FaderControlDark)
                            .border(1.dp, FaderBorderIdle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pendingOption.presetIndex + 1}: ${pendingOption.presetName}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = FaderText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingOption.sfLabel.isNotBlank()) {
                                Text(
                                    text = pendingOption.sfLabel,
                                    fontSize = 9.sp,
                                    color = FaderMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(FaderCyanBright)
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
                                color = FaderInkDark
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (rowStart in listOf(0, 8)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (offset in 0 until 8) {
                                val padIndex = rowStart + offset
                                val option = effectiveOptions.getOrNull(padIndex)
                                val isActivePad = option != null &&
                                    option.presetIndex == pendingOption.presetIndex &&
                                    option.presetName == pendingOption.presetName
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isActivePad) FaderCyanBright else FaderControlDark)
                                        .border(
                                            1.dp,
                                            if (isActivePad) FaderCyanBright else FaderBorderIdle,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = option != null) {
                                            if (option != null) {
                                                pendingOption = option
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${padIndex + 1}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActivePad) FaderInkDark else FaderText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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
private fun MidiMiniPill(
    text: String,
    tint: Color = FaderCyanBright,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(FaderBgDark.copy(alpha = 0.75f))
            .border(1.dp, FaderBorderIdle, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReferenceStyleVerticalFader(
    value01: Float,
    active: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val faderHeightDp = 156.dp
    val thumbHeightDp = 30.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier.height(faderHeightDp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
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
                    .padding(vertical = 10.dp)
                    .width(9.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(FaderControlDark)
                    .border(1.dp, FaderBorderIdle, RoundedCornerShape(5.dp))
            )

            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(9.dp)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (active) {
                                listOf(FaderCyanBright, FaderCyanMid)
                            } else {
                                listOf(FaderMuted, Color(0xFF475569))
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(FaderCapTop, FaderCapBot)
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (active) FaderCyanBright else FaderMuted,
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (active) FaderCyanBright else FaderMuted)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24").forEach { label ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(1.5.dp)
                            .background(FaderMuted)
                    )
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FaderText.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceChannelCard(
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
    val timbreTitle = layer.presetName.ifBlank {
        layer.sfLabel.ifBlank { "Vazio" }
    }
    val hasTimbre = layer.presetName.isNotBlank() || layer.sfLabel.isNotBlank()
    val rangeShort = if (layer.minKey <= 0 && layer.maxKey >= 127) {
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
            .width(282.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (effectivelyActive) FaderCardActiveBg else FaderCardDark)
            .border(
                width = if (effectivelyActive) 2.dp else 1.5.dp,
                color = if (effectivelyActive) FaderCyanBright else FaderBorderIdle,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "C$chNum",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = if (effectivelyActive) FaderCyanBright else FaderText
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasTimbre) FaderControlDark else FaderRedDark.copy(alpha = 0.65f))
                    .border(
                        width = 1.dp,
                        color = if (hasTimbre) FaderBorderIdle else FaderRed,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onOpenTimbre(layer.index) }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timbreTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "▾",
                    fontSize = 11.sp,
                    color = FaderMuted
                )
            }

            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (layer.enabled) FaderGreen else FaderRed.copy(alpha = 0.25f))
                    .border(
                        width = 1.dp,
                        color = if (layer.enabled) FaderGreen else FaderRed,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onToggleEnabled(layer) }
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (layer.enabled) "ON" else "OFF",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (layer.enabled) FaderInkDark else FaderRed
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ReferenceStyleVerticalFader(
                    value01 = layer.volume01,
                    active = effectivelyActive,
                    onValueChange = { newVol -> onChangeVolume(layer, newVol) },
                    onValueChangeFinished = onSaveVolume
                )
                MidiMiniPill(
                    text = "$volPct% · $dbLabel · $volTag",
                    onClick = { onLearnMidi(volKey, "Volume C$chNum") }
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(FaderControlDark)
                        .border(1.dp, FaderBorderIdle, RoundedCornerShape(9.dp))
                        .clickable { onOpenConfig(layer.index) }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("✂", fontSize = 12.sp, color = FaderCyanBright)
                        Column {
                            Text(
                                text = "Corte · $rangeShort",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = FaderText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Toque p/ SPLIT",
                                fontSize = 8.sp,
                                color = FaderMuted
                            )
                        }
                    }
                    MidiMiniPill(
                        text = splitTag,
                        onClick = { onLearnMidi(splitKey, "Split/Faixa C$chNum") }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSolo) FaderAmber.copy(alpha = 0.22f) else FaderControlDark)
                        .border(
                            width = 1.dp,
                            color = if (isSolo) FaderAmber else FaderBorderIdle,
                            shape = RoundedCornerShape(9.dp)
                        )
                        .clickable { onToggleSolo(layer.index) }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎧",
                            fontSize = 12.sp,
                            color = if (isSolo) FaderAmberSoft else FaderCyanBright
                        )
                        Text(
                            text = if (isSolo) "Solo ON" else "Solo",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSolo) FaderAmberSoft else FaderText
                        )
                    }
                    MidiMiniPill(
                        text = soloTag,
                        tint = if (isSolo) FaderAmberSoft else FaderCyanBright,
                        onClick = { onLearnMidi(soloKey, "Solo C$chNum") }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(FaderControlDark)
                        .border(1.dp, FaderBorderIdle, RoundedCornerShape(9.dp))
                        .padding(horizontal = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("∿", fontSize = 12.sp, color = FaderCyanBright)
                        Text(
                            text = "Oit $octText",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = FaderText
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(FaderCardDark)
                                .border(1.dp, FaderBorderIdle, RoundedCornerShape(5.dp))
                                .clickable { onChangeOctave(layer, (layer.octaveOffset - 1).coerceIn(-3, 3)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("-", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                        }
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(FaderCardDark)
                                .border(1.dp, FaderBorderIdle, RoundedCornerShape(5.dp))
                                .clickable { onChangeOctave(layer, (layer.octaveOffset + 1).coerceIn(-3, 3)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FaderText)
                        }
                    }
                    MidiMiniPill(
                        text = octTag,
                        onClick = { onLearnMidi(octKey, "Oitava C$chNum") }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(FaderControlDark)
                        .border(1.dp, FaderBorderIdle, RoundedCornerShape(9.dp))
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(FaderCardDark)
                            .border(1.dp, FaderBorderIdle, RoundedCornerShape(6.dp))
                            .clickable { onFullRange(layer) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text("FULL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = FaderText)
                    }
                    MidiMiniPill(
                        text = onOffTag,
                        onClick = { onLearnMidi(onOffKey, "Ligar/Desligar C$chNum") }
                    )
                    MidiMiniPill(
                        text = pcTag,
                        onClick = { onLearnMidi(presetKey, "Timbre/PC C$chNum") }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(FaderControlDark)
                .border(1.dp, FaderBorderIdle, RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, -1) },
                contentAlignment = Alignment.Center
            ) {
                Text("<", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FaderText)
            }

            Box(
                modifier = Modifier
                    .height(20.dp)
                    .width(1.dp)
                    .background(FaderBorderIdle)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onOpenTimbre(layer.index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Timbre",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FaderText,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .height(20.dp)
                    .width(1.dp)
                    .background(FaderBorderIdle)
            )

            Box(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .clickable { onStepPreset(layer, 1) },
                contentAlignment = Alignment.Center
            ) {
                Text(">", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FaderText)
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
    var focusedSlot by remember { mutableIntStateOf(0) }
    val savedVolumesBeforeSolo = remember { mutableStateMapOf<Int, Float>() }
    val activeSolo: Int? = soloIndex.takeIf { it in layers.indices }
    val maxLayers = layers.size.coerceAtLeast(1)
    val shownCount = visibleFaders.coerceIn(1, maxLayers)
    val visibleList = remember(layers, shownCount) { layers.take(shownCount) }
    val masterPct = if (muted) 0 else (masterVol.coerceIn(0f, 1f) * 100f).roundToInt()
    val masterMidiTag = midiMap["master_vol"]?.takeIf { it.isNotBlank() } ?: "CC:7 (Master)"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FaderBgDark)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(FaderCardDark)
                .border(1.dp, FaderBorderIdle, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderCyanBright)
                    .clickable {
                        val nextCount = if (shownCount < maxLayers) shownCount + 1 else 2.coerceAtMost(maxLayers)
                        onUpdateVisibleFaders(nextCount)
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (shownCount < maxLayers) "+ Fader" else "2 Faders",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderInkDark
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(FaderControlDark)
                    .border(1.dp, FaderCyanBright, RoundedCornerShape(7.dp))
                    .clickable {
                        val targetSlot = focusedSlot.coerceIn(0, (maxLayers - 1).coerceAtLeast(0))
                        onOpenSfSelector(targetSlot)
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "+ Timbre",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FaderCyanBright
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "MASTER $masterPct%",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (muted) FaderRed else FaderCyanBright
            )

            Slider(
                value = if (muted) 0f else masterVol.coerceIn(0f, 1f),
                onValueChange = onMasterVolChange,
                onValueChangeFinished = onMasterVolDone,
                colors = SliderDefaults.colors(
                    thumbColor = FaderCyanBright,
                    activeTrackColor = FaderCyanBright,
                    inactiveTrackColor = FaderControlDark
                ),
                modifier = Modifier.width(96.dp)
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
                    .background(FaderControlDark)
                    .border(1.dp, FaderBorderIdle, RoundedCornerShape(7.dp))
                    .clickable { onStartMidiLearn("master_vol", "Master Volume") }
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MIDI MAP", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = FaderMuted)
                Text(masterMidiTag, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = FaderCyanBright)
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
                            .background(if (isCurrent) FaderCyanMid.copy(alpha = 0.25f) else FaderCardDark)
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) FaderCyanBright else FaderBorderIdle,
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
                            color = if (isCurrent) FaderCyanBright else FaderText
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            visibleList.forEach { layer ->
                ReferenceChannelCard(
                    layer = layer,
                    soloIndex = activeSolo,
                    midiMap = midiMap,
                    onToggleSolo = { idx ->
                        focusedSlot = idx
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
                        focusedSlot = current.index
                        onLayerChanged(current.copy(enabled = !current.enabled))
                        onSaveAll()
                    },
                    onOpenTimbre = { idx ->
                        focusedSlot = idx
                        onOpenSfSelector(idx)
                    },
                    onStepPreset = { current, delta ->
                        focusedSlot = current.index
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
                        focusedSlot = current.index
                        onLayerChanged(current.copy(octaveOffset = nextOct))
                        onSaveAll()
                    },
                    onFullRange = { current ->
                        focusedSlot = current.index
                        onLayerChanged(current.copy(minKey = 0, maxKey = 127))
                        onSaveAll()
                    },
                    onOpenConfig = { idx ->
                        focusedSlot = idx
                        onOpenSlotConfig(idx)
                    },
                    onChangeVolume = { current, newVol ->
                        focusedSlot = current.index
                        onLayerChanged(current.copy(volume01 = newVol.coerceIn(0f, 1f)))
                    },
                    onSaveVolume = onSaveAll,
                    onLearnMidi = { id, lbl ->
                        focusedSlot = layer.index
                        onStartMidiLearn(id, lbl)
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FaderCardDark)
                .border(1.dp, FaderBorderIdle, RoundedCornerShape(8.dp))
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
                        .background(if (pressedNotes.isNotEmpty()) FaderGreen else FaderCyanBright)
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
                color = FaderCyanBright
            )
        }
    }
}
