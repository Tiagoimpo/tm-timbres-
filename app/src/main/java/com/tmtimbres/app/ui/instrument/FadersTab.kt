package com.tmtimbres.app.ui.instrument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.ui.theme.LocalTmPalette
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.instrument.ChunkyVerticalFader
import kotlin.math.log10
import kotlin.math.roundToInt

@Composable
private fun FaderMiniKnob(
    label: String,
    value01: Float,
    ringColor: Color,
    onValueChange: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = LocalTmPalette.current
    val TabWellBg = palette.well
    val TabPanelBg = palette.card
    val TabWhite = palette.text
    val TabSilver = palette.muted
    val safeVal = value01.coerceIn(0f, 1f)
    val pct = (safeVal * 100f).roundToInt()
    var dragValue by remember { mutableFloatStateOf(safeVal) }
    val latestSafeValue by rememberUpdatedState(safeVal)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnDragFinished by rememberUpdatedState(onDragFinished)

    Column(
        modifier = Modifier
            .pointerInput(safeVal, ringColor) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                    onTap = {
                        val nextVal = if (safeVal < 0.45f) {
                            0.5f
                        } else if (safeVal < 0.95f) {
                            1.0f
                        } else {
                            0.0f
                        }
                        onValueChange(nextVal)
                        onDragFinished()
                    }
                )
            }
            .pointerInput(ringColor) {
                detectDragGestures(
                    onDragStart = { dragValue = latestSafeValue },
                    onDragEnd = { latestOnDragFinished() },
                    onDragCancel = { latestOnDragFinished() }
                ) { change, dragAmount ->
                    change.consume()
                    val delta = (dragAmount.x - dragAmount.y) / 140f
                    dragValue = (dragValue + delta).coerceIn(0f, 1f)
                    latestOnValueChange(dragValue)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(TabWellBg)
                .border(1.8.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(TabPanelBg)
                    .border(1.dp, TabWhite.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$pct%",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TabWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }

        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = TabSilver,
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
    sustain: Boolean,
    onToggleSustain: () -> Unit,
    onMasterVolChange: (Float) -> Unit,
    onMasterVolDone: () -> Unit,
    onToggleMute: () -> Unit,
    midiMap: Map<String, String>,
    pressedNotes: List<Int>,
    onExecControl: (String) -> Unit,
    onOpenSlotConfig: (Int) -> Unit,
    onOpenSfSelector: (Int) -> Unit,
    onImportSfForSlot: (Int) -> Unit,
    onStartMidiLearn: (String, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onSaveAll: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioId: Int,
    bufferBursts: Int,
    latencyMs: Float,
    onRefreshAudio: () -> Unit,
    onSelectAudioDevice: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTmPalette.current
    val TabBg = palette.bg
    val TabBarBg = palette.topBar
    val TabPanelBg = palette.card
    val TabWellBg = palette.well
    val TabBorder = palette.border
    val TabBlue = palette.accent
    val TabBlueDeep = palette.accent.copy(alpha = 0.35f)
    val TabRed = palette.red
    val TabWhite = palette.text
    val TabSilver = palette.muted
    val TabInk = palette.ink
    val activeCount = visibleFaders.coerceIn(1, layers.size)
    var soloSlotIndex by remember { mutableStateOf<Int?>(null) }

    val availableScenes = remember(sceneNames, activeScene) {
        if (sceneNames.isNotEmpty()) sceneNames else listOf(activeScene.ifBlank { "CENA 1" })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TabBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(TabBarBg)
                .border(1.dp, TabBorder, RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CENAS",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = TabBlue
            )

            availableScenes.forEach { sceneName ->
                val isCurrent = sceneName.equals(activeScene, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isCurrent) TabBlue else TabWellBg)
                        .border(
                            1.dp,
                            if (isCurrent) TabBlue else TabWhite.copy(alpha = 0.35f),
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { onApplyScene(sceneName) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = sceneName,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isCurrent) TabInk else TabWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TabWellBg)
                    .border(1.dp, TabBlue, RoundedCornerShape(6.dp))
                    .clickable {
                        val nextIndex = availableScenes.size + 1
                        val nextName = "CENA $nextIndex"
                        onApplyScene(nextName)
                        onSaveAll()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "+ CENA",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TabBlue
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TabWellBg)
                    .border(1.dp, TabWhite.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .clickable { onSaveAll() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "SALVAR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TabWhite
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sustain) TabBlue else TabWellBg)
                    .border(
                        1.dp,
                        if (sustain) TabBlue else TabWhite.copy(alpha = 0.35f),
                        RoundedCornerShape(6.dp)
                    )
                    .clickable { onToggleSustain() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (sustain) "SUSTAIN ON" else "SUSTAIN OFF",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (sustain) TabInk else TabSilver
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (muted) TabRed else TabWellBg)
                    .border(1.dp, TabRed, RoundedCornerShape(6.dp))
                    .clickable { onToggleMute() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (muted) "MASTER MUTE" else "MASTER ON",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TabWhite
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (idx in 0 until activeCount) {
                val layer: LayerUiState = layers[idx]
                val channelNumber = idx + 1
                val isSolo = soloSlotIndex == idx
                val isChannelMuted = !layer.enabled || muted || (soloSlotIndex != null && !isSolo)
                val primaryAccent = if (channelNumber % 2 == 1) TabBlue else TabRed
                val vol01 = layer.volume01.coerceIn(0f, 1f)
                val pan01 = ((layer.pan + 1f) * 0.5f).coerceIn(0f, 1f)
                val bright01 = layer.brightness01.coerceIn(0f, 1f)
                val bass01 = layer.bass01.coerceIn(0f, 1f)
                val mid01 = layer.mid01.coerceIn(0f, 1f)
                val treble01 = layer.treble01.coerceIn(0f, 1f)
                val reverb01 = layer.reverb01.coerceIn(0f, 1f)
                val pct = (vol01 * 100f).roundToInt()
                val dbText = if (vol01 <= 0.001f) {
                    "-∞dB"
                } else {
                    val dbVal = (20.0 * log10(vol01.toDouble())).coerceIn(-48.0, 6.0)
                    val sign = if (dbVal > 0.05) "+" else ""
                    "$sign${dbVal.roundToInt()}dB"
                }

                Column(
                    modifier = Modifier
                        .width(160.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TabPanelBg)
                        .border(
                            width = 1.2.dp,
                            color = if (isChannelMuted) TabRed else primaryAccent.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "P$channelNumber",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = TabWhite
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TabBlueDeep.copy(alpha = 0.35f))
                                    .border(1.dp, TabBlue, RoundedCornerShape(4.dp))
                                    .clickable { onOpenSfSelector(idx) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "TIMBRE",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = TabWhite
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TabWellBg)
                                    .border(1.dp, TabWhite.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                    .clickable { onOpenSlotConfig(idx) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "CFG",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = TabWhite
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(TabWellBg)
                            .border(0.8.dp, TabBorder, RoundedCornerShape(6.dp))
                            .clickable { onOpenSfSelector(idx) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isChannelMuted) TabRed else TabBlue)
                            )
                            Text(
                                text = layer.presetName.ifBlank { "Sem Timbre" },
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = TabWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (layer.sfLabel.isNotBlank()) {
                            Text(
                                text = layer.sfLabel,
                                fontSize = 7.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TabSilver.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+6",
                                fontSize = 7.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TabSilver
                            )
                            ChunkyVerticalFader(
                                value01 = vol01,
                                accentColor = primaryAccent,
                                isMuted = isChannelMuted,
                                onValueChange = { newVol: Float ->
                                    onLayerChanged(
                                        layer.copy(
                                            volume01 = newVol,
                                            enabled = if (newVol > 0.01f && layer.sfLabel.isNotBlank()) true else layer.enabled
                                        )
                                    )
                                },
                                onDragFinished = { onSaveAll() },
                                onLongPress = {
                                    onStartMidiLearn("slot_${channelNumber}_vol", "P$channelNumber VOLUME")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "-24",
                                fontSize = 7.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TabSilver
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FaderMiniKnob(
                                    label = "PAN",
                                    value01 = pan01,
                                    ringColor = TabBlue,
                                    onValueChange = { newPan01: Float ->
                                        onLayerChanged(layer.copy(pan = (newPan01 * 2f) - 1f))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_pan", "P$channelNumber PAN")
                                    }
                                )
                                FaderMiniKnob(
                                    label = "BRILHO",
                                    value01 = bright01,
                                    ringColor = TabWhite,
                                    onValueChange = { newBright: Float ->
                                        onLayerChanged(layer.copy(brightness01 = newBright))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_tone", "P$channelNumber BRILHO")
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FaderMiniKnob(
                                    label = "GRAVE",
                                    value01 = bass01,
                                    ringColor = TabBlue,
                                    onValueChange = { newBass: Float ->
                                        onLayerChanged(layer.copy(bass01 = newBass))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_bass", "P$channelNumber GRAVE")
                                    }
                                )
                                FaderMiniKnob(
                                    label = "MÉDIO",
                                    value01 = mid01,
                                    ringColor = TabWhite,
                                    onValueChange = { newMid: Float ->
                                        onLayerChanged(layer.copy(mid01 = newMid))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_mid", "P$channelNumber MÉDIO")
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FaderMiniKnob(
                                    label = "AGUDO",
                                    value01 = treble01,
                                    ringColor = TabBlue,
                                    onValueChange = { newTreble: Float ->
                                        onLayerChanged(layer.copy(treble01 = newTreble))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_treble", "P$channelNumber AGUDO")
                                    }
                                )
                                FaderMiniKnob(
                                    label = "REVERB",
                                    value01 = reverb01,
                                    ringColor = TabRed,
                                    onValueChange = { newReverb: Float ->
                                        onLayerChanged(layer.copy(reverb01 = newReverb))
                                    },
                                    onDragFinished = { onSaveAll() },
                                    onLongPress = {
                                        onStartMidiLearn("slot_${channelNumber}_reverb", "P$channelNumber REVERB")
                                    }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isSolo) TabBlue else TabWellBg)
                            .border(1.dp, TabBlue, RoundedCornerShape(5.dp))
                            .clickable { soloSlotIndex = if (soloSlotIndex == idx) null else idx },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SOLO",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isSolo) TabInk else TabWhite
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isChannelMuted) TabRed else TabWellBg)
                            .border(1.dp, TabRed, RoundedCornerShape(5.dp))
                            .clickable { onLayerChanged(layer.copy(enabled = !layer.enabled)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MUTE",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = TabWhite
                        )
                    }

                    Text(
                        text = "$pct% · $dbText",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isChannelMuted) TabRed else TabWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}
