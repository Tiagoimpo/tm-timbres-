@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChunkyVerticalFader
import kotlin.math.log10
import kotlin.math.roundToInt

internal fun formatDb(volume01: Float): String {
    val v = volume01.coerceIn(0f, 1f)
    if (v <= 0.0001f) return "-∞dB"
    val db = 20.0 * log10(v.toDouble())
    val rounded = db.roundToInt()
    return if (rounded >= 0) "+${rounded}dB" else "${rounded}dB"
}

private val StripCard = Color(0xFF0D1322)
private val StripCardActive = Color(0xFF101D34)
private val StripWell = Color(0xFF070B14)
private val StripBorder = Color(0xFF1E2B42)
private val StripCyan = Color(0xFF00E5FF)
private val StripAmber = Color(0xFFFFB300)
private val StripGreen = Color(0xFF00E676)
private val StripRed = Color(0xFFFF1744)
private val StripMagenta = Color(0xFFE040FB)
private val StripBlueGlow = Color(0xFF40C4FF)
private val StripText = Color(0xFFF1F5F9)
private val StripMuted = Color(0xFF64748B)
private val StripInk = Color(0xFF050811)

private val StripShape = RoundedCornerShape(10.dp)
private val StripPanelShape = RoundedCornerShape(6.dp)
private val StripActionShape = RoundedCornerShape(5.dp)
private val StripBadgeShape = RoundedCornerShape(4.dp)

@Composable
private fun SlimMontageFaderWithPairedKnobs(
    chNum: Int,
    value01: Float,
    active: Boolean,
    accentColor: Color,
    panValue: Float,
    panLabel: String,
    brightValue: Float,
    bassValue: Float,
    midValue: Float,
    trebleValue: Float,
    reverbValue: Float,
    midiMap: Map<String, String>,
    activeMidiKey: String?,
    onActivateChannel: () -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onChangePan: (Float) -> Unit,
    onChangeBright: (Float) -> Unit,
    onChangeBass: (Float) -> Unit,
    onChangeMid: (Float) -> Unit,
    onChangeTreble: (Float) -> Unit,
    onChangeReverb: (Float) -> Unit,
    onRequestVolumeMap: () -> Unit,
    onRequestMapTarget: (MappableTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    val faderAccent = if (active) accentColor else StripMuted

    val volKey = "slot_${chNum}_vol"
    val panKey = "slot_${chNum}_pan"
    val toneKey = "slot_${chNum}_tone"
    val bassKey = "slot_${chNum}_bass"
    val midKey = "slot_${chNum}_mid"
    val trebleKey = "slot_${chNum}_treble"
    val reverbKey = "slot_${chNum}_reverb"

    val isVolLearning = activeMidiKey == volKey

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight()
                .combinedClickable(
                    onClick = {},
                    onDoubleClick = onRequestVolumeMap,
                    onLongClick = onRequestVolumeMap
                )
        ) {
            ChunkyVerticalFader(
                value = clamped,
                onValueChange = { newVal ->
                    if (!active) onActivateChannel()
                    onDraggingChange(true)
                    onValueChange(newVal.coerceIn(0f, 1f))
                },
                onDragEnd = {
                    onDraggingChange(false)
                    onValueChangeFinished()
                },
                accentColor = if (isVolLearning) StripGreen else faderAccent,
                trackWidth = 12.dp,
                knobWidth = 38.dp,
                knobHeight = 20.dp,
                modifier = Modifier.fillMaxSize()
            )

            if (isVolLearning) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 2.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StripGreen)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 3.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            listOf("+6", "0", "-12", "-24").forEach { mark ->
                Text(
                    text = mark,
                    fontSize = 6.sp,
                    fontFamily = FontFamily.Monospace,
                    color = StripMuted
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(StripPanelShape)
                .background(StripWell)
                .border(0.7.dp, StripBorder, StripPanelShape)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorLedEncoderKnob(
                    label = "PAN:$panLabel",
                    value01 = ((panValue + 1f) * 0.5f).coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == panKey) StripGreen else StripMagenta,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == panKey,
                    onChange01 = { norm -> onChangePan((norm * 2f) - 1f) },
                    onResetCenter = { onChangePan(0f) },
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
                    value01 = brightValue.coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == toneKey) StripGreen else accentColor,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == toneKey,
                    onChange01 = onChangeBright,
                    onResetCenter = { onChangeBright(0.55f) },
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
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorLedEncoderKnob(
                    label = "GRAVE",
                    value01 = bassValue.coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == bassKey) StripGreen else StripGreen,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == bassKey,
                    onChange01 = onChangeBass,
                    onResetCenter = { onChangeBass(0.5f) },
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

                ColorLedEncoderKnob(
                    label = "MÉDIO",
                    value01 = midValue.coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == midKey) StripGreen else StripAmber,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == midKey,
                    onChange01 = onChangeMid,
                    onResetCenter = { onChangeMid(0.5f) },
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
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorLedEncoderKnob(
                    label = "AGUDO",
                    value01 = trebleValue.coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == trebleKey) StripGreen else StripBlueGlow,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == trebleKey,
                    onChange01 = onChangeTreble,
                    onResetCenter = { onChangeTreble(0.5f) },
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
                    value01 = reverbValue.coerceIn(0f, 1f),
                    accentColor = if (activeMidiKey == reverbKey) StripGreen else StripGreen,
                    knobSize = 32.dp,
                    isLearningMidi = activeMidiKey == reverbKey,
                    onChange01 = onChangeReverb,
                    onResetCenter = { onChangeReverb(0.25f) },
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
}

@Composable
internal fun MontageChannelStrip(
    layer: LayerUiState,
    midiMap: Map<String, String>,
    activeMidiKey: String? = null,
    cardWidth: Dp,
    faderHeight: Dp,
    canAddMoreFaders: Boolean,
    isSolo: Boolean,
    isAudiblyActive: Boolean,
    isSoundingNow: Boolean,
    activeNoteCount: Int,
    panValue: Float,
    brightValue: Float,
    bassValue: Float,
    midValue: Float,
    trebleValue: Float,
    reverbValue: Float,
    onAddNextFader: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSolo: () -> Unit,
    onChangePan: (Float) -> Unit,
    onChangeBright: (Float) -> Unit,
    onChangeBass: (Float) -> Unit,
    onChangeMid: (Float) -> Unit,
    onChangeTreble: (Float) -> Unit,
    onChangeReverb: (Float) -> Unit,
    onOpenAudioPlateForChannel: (Int) -> Unit,
    onOpenConfig: (Int) -> Unit,
    onOpenTimbre: (Int) -> Unit,
    onImportSlotSf: (Int) -> Unit,
    onChangeVolume: (Float) -> Unit,
    onSaveVolume: () -> Unit,
    onRequestMapTarget: (MappableTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    var localVolume by remember(layer.index) { mutableFloatStateOf(layer.volume01.coerceIn(0f, 1f)) }
    var isDragging by remember(layer.index) { mutableStateOf(false) }
    var activeTopPanel by remember(layer.index) { mutableStateOf("NONE") }

    LaunchedEffect(layer.index, layer.volume01, isDragging) {
        if (!isDragging) {
            localVolume = layer.volume01.coerceIn(0f, 1f)
        }
    }

    val channelAccent = remember(layer.index) {
        listOf(StripCyan, StripMagenta, StripGreen, StripAmber, StripBlueGlow)[layer.index % 5]
    }

    val isEnabled = layer.enabled
    val presetDisplayName = layer.presetName.ifBlank {
        layer.sfLabel.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Sem Timbre" }
    }

    val chNum = layer.index + 1
    val volPct = (localVolume.coerceIn(0f, 1f) * 100f).roundToInt()
    val dbText = formatDb(localVolume)

    val volKey = "slot_${chNum}_vol"
    val soloKey = "slot_${chNum}_solo"
    val muteKey = "slot_${chNum}_mute"
    val presetKey = "slot_${chNum}_preset"

    val isSoloLearning = activeMidiKey == soloKey
    val isMuteLearning = activeMidiKey == muteKey
    val isPresetLearning = activeMidiKey == presetKey
    val isVolLearning = activeMidiKey == volKey

    fun requestVolumeMap() {
        onRequestMapTarget(
            MappableTarget(
                key = volKey,
                title = "Volume P$chNum",
                currentMapping = midiMap[volKey].orEmpty()
            )
        )
    }

    val panLabel = formatPanLabel(panValue)

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(StripShape)
            .background(
                Brush.verticalGradient(
                    colors = if (isAudiblyActive) {
                        listOf(StripCardActive, StripCard)
                    } else {
                        listOf(StripCard, StripWell)
                    }
                )
            )
            .border(
                width = if (isSoundingNow && isAudiblyActive) 1.5.dp else if (isAudiblyActive || isSolo) 1.2.dp else 1.dp,
                color = when {
                    isSoundingNow && isAudiblyActive -> StripGreen
                    isSolo -> StripAmber
                    isAudiblyActive -> channelAccent.copy(alpha = 0.8f)
                    else -> StripBorder
                },
                shape = StripShape
            )
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "P$chNum",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = channelAccent
            )

            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(StripBadgeShape)
                        .background(StripWell)
                        .border(0.7.dp, StripCyan.copy(alpha = 0.75f), StripBadgeShape)
                        .clickable { onOpenAudioPlateForChannel(layer.index) }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "ÁUDIO",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StripCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(StripBadgeShape)
                        .background(if (activeTopPanel == "CFG") StripAmber else StripWell)
                        .border(0.7.dp, StripAmber, StripBadgeShape)
                        .clickable {
                            activeTopPanel = if (activeTopPanel == "CFG") "NONE" else "CFG"
                        }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (activeTopPanel == "CFG") StripInk else StripAmber
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(StripPanelShape)
                .background(if (isAudiblyActive) StripCardActive else StripWell)
                .border(
                    width = if (isPresetLearning || (isSoundingNow && isAudiblyActive)) 1.3.dp else 0.9.dp,
                    color = if (isPresetLearning || (isSoundingNow && isAudiblyActive)) StripGreen else channelAccent.copy(alpha = 0.7f),
                    shape = StripPanelShape
                )
                .combinedClickable(
                    onClick = {
                        if (!isEnabled) onToggleEnabled(true)
                        onOpenTimbre(layer.index)
                    },
                    onDoubleClick = {
                        onRequestMapTarget(
                            MappableTarget(
                                key = presetKey,
                                title = "Timbre P$chNum",
                                currentMapping = midiMap[presetKey].orEmpty()
                            )
                        )
                    },
                    onLongClick = {
                        onRequestMapTarget(
                            MappableTarget(
                                key = presetKey,
                                title = "Timbre P$chNum",
                                currentMapping = midiMap[presetKey].orEmpty()
                            )
                        )
                    }
                )
                .padding(horizontal = 5.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isPresetLearning || (isSoundingNow && isAudiblyActive)) StripGreen else channelAccent)
                )
                Text(
                    text = presetDisplayName,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isAudiblyActive) StripText else StripMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (activeTopPanel == "CFG") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StripActionShape)
                        .background(StripCardActive)
                        .border(0.9.dp, StripCyan, StripActionShape)
                        .clickable {
                            activeTopPanel = "NONE"
                            if (!isEnabled) onToggleEnabled(true)
                            onOpenTimbre(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "1. TIMBRES",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StripCyan,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StripActionShape)
                        .background(StripWell)
                        .border(0.8.dp, StripBorder, StripActionShape)
                        .clickable {
                            activeTopPanel = "NONE"
                            onOpenConfig(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "2. OITAVA/FAIXA",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = StripText,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StripActionShape)
                        .background(StripWell)
                        .border(0.8.dp, StripAmber, StripActionShape)
                        .clickable {
                            activeTopPanel = "NONE"
                            requestVolumeMap()
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "3. MAPEAR (${midiMap[volKey]?.takeIf { it.isNotBlank() } ?: "MIDI"})",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = StripAmber,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StripActionShape)
                        .background(StripWell)
                        .border(0.8.dp, StripBorder, StripActionShape)
                        .clickable {
                            activeTopPanel = "NONE"
                            onImportSlotSf(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "4. IMPORTAR SF2",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = StripText,
                        maxLines = 1
                    )
                }

                if (canAddMoreFaders) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StripActionShape)
                            .background(StripWell)
                            .border(0.8.dp, StripGreen.copy(alpha = 0.7f), StripActionShape)
                            .clickable {
                                activeTopPanel = "NONE"
                                onAddNextFader()
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "5. + FADER",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = StripGreen,
                            maxLines = 1
                        )
                    }
                }
            }
        } else {
            SlimMontageFaderWithPairedKnobs(
                chNum = chNum,
                value01 = localVolume,
                active = isAudiblyActive,
                accentColor = channelAccent,
                panValue = panValue,
                panLabel = panLabel,
                brightValue = brightValue,
                bassValue = bassValue,
                midValue = midValue,
                trebleValue = trebleValue,
                reverbValue = reverbValue,
                midiMap = midiMap,
                activeMidiKey = activeMidiKey,
                onActivateChannel = {
                    if (!isEnabled) {
                        onToggleEnabled(true)
                    }
                },
                onDraggingChange = { isDragging = it },
                onValueChange = { newVol ->
                    val clampedVol = newVol.coerceIn(0f, 1f)
                    localVolume = clampedVol
                    onChangeVolume(clampedVol)
                },
                onValueChangeFinished = onSaveVolume,
                onChangePan = onChangePan,
                onChangeBright = onChangeBright,
                onChangeBass = onChangeBass,
                onChangeMid = onChangeMid,
                onChangeTreble = onChangeTreble,
                onChangeReverb = onChangeReverb,
                onRequestVolumeMap = ::requestVolumeMap,
                onRequestMapTarget = onRequestMapTarget,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StripBadgeShape)
                    .background(if (isSoloLearning) StripGreen.copy(alpha = 0.22f) else if (isSolo) StripAmber.copy(alpha = 0.22f) else StripWell)
                    .border(
                        0.9.dp,
                        if (isSoloLearning) StripGreen else if (isSolo) StripAmber else StripBorder,
                        StripBadgeShape
                    )
                    .combinedClickable(
                        onClick = onToggleSolo,
                        onDoubleClick = {
                            onRequestMapTarget(
                                MappableTarget(
                                    key = soloKey,
                                    title = "Botão SOLO P$chNum",
                                    currentMapping = midiMap[soloKey].orEmpty()
                                )
                            )
                        },
                        onLongClick = {
                            onRequestMapTarget(
                                MappableTarget(
                                    key = soloKey,
                                    title = "Botão SOLO P$chNum",
                                    currentMapping = midiMap[soloKey].orEmpty()
                                )
                            )
                        }
                    )
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSoloLearning) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(StripGreen)
                            )
                        }
                        Text(
                            text = if (isSolo) "SOLO ON" else "SOLO",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isSoloLearning) StripGreen else if (isSolo) StripAmber else StripText,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSoloLearning) StripGreen else if (isSolo) StripAmber else StripGreen.copy(alpha = 0.75f))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StripBadgeShape)
                    .background(if (isMuteLearning) StripGreen.copy(alpha = 0.22f) else if (!isEnabled) StripRed.copy(alpha = 0.24f) else StripWell)
                    .border(
                        0.9.dp,
                        if (isMuteLearning) StripGreen else if (!isEnabled) StripRed else StripBorder,
                        StripBadgeShape
                    )
                    .combinedClickable(
                        onClick = { onToggleEnabled(!isEnabled) },
                        onDoubleClick = {
                            onRequestMapTarget(
                                MappableTarget(
                                    key = muteKey,
                                    title = "Botão MUTE P$chNum",
                                    currentMapping = midiMap[muteKey].orEmpty()
                                )
                            )
                        },
                        onLongClick = {
                            onRequestMapTarget(
                                MappableTarget(
                                    key = muteKey,
                                    title = "Botão MUTE P$chNum",
                                    currentMapping = midiMap[muteKey].orEmpty()
                                )
                            )
                        }
                    )
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isMuteLearning) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(StripGreen)
                            )
                        }
                        Text(
                            text = if (!isEnabled) "MUTE ON" else "MUTE",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isMuteLearning) StripGreen else if (!isEnabled) StripRed else StripText,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isMuteLearning) StripGreen else if (!isEnabled) StripRed else StripMagenta.copy(alpha = 0.8f))
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onDoubleClick = ::requestVolumeMap,
                onLongClick = ::requestVolumeMap
            )
        ) {
            if (isVolLearning) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(StripGreen)
                )
            }
            Text(
                text = "$volPct% · $dbText",
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (isVolLearning || (isSoundingNow && isAudiblyActive)) StripGreen else channelAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
