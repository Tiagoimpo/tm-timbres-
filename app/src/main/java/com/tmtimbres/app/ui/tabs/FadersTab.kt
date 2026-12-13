package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChannelFaderStrip

private val TabBg = Color(0xFF050811)
private val TabBarBg = Color(0xFF0B1120)
private val TabWellBg = Color(0xFF070B14)
private val TabBorder = Color(0xFF23324D)
private val TabBlue = Color(0xFF38BDF8)
private val TabRed = Color(0xFFFF4D4F)
private val TabWhite = Color(0xFFF8FAFC)
private val TabSilver = Color(0xFFCBD5E1)
private val TabInk = Color(0xFF050811)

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
                val layer = layers[idx]
                val isSolo = soloSlotIndex == idx
                val effectiveMuted = !layer.enabled || muted || (soloSlotIndex != null && !isSolo)

                ChannelFaderStrip(
                    channelNumber = idx + 1,
                    presetName = layer.presetName,
                    sfLabel = layer.sfLabel,
                    volume01 = layer.volume01,
                    pan01 = ((layer.pan + 1f) * 0.5f).coerceIn(0f, 1f),
                    brightness01 = layer.brightness01.coerceIn(0f, 1f),
                    bass01 = layer.bass01.coerceIn(0f, 1f),
                    mid01 = layer.mid01.coerceIn(0f, 1f),
                    treble01 = layer.treble01.coerceIn(0f, 1f),
                    reverb01 = layer.reverb01.coerceIn(0f, 1f),
                    isSolo = isSolo,
                    isMuted = effectiveMuted,
                    onVolumeChange = { newVol ->
                        onLayerChanged(
                            layer.copy(
                                volume01 = newVol,
                                enabled = if (newVol > 0.01f && layer.sfLabel.isNotBlank()) true else layer.enabled
                            )
                        )
                    },
                    onVolumeFinished = {
                        onSaveAll()
                    },
                    onPanChange = { newPan01 ->
                        val mappedPan = (newPan01 * 2f) - 1f
                        onLayerChanged(layer.copy(pan = mappedPan))
                    },
                    onBrightnessChange = { newBright ->
                        onLayerChanged(layer.copy(brightness01 = newBright))
                    },
                    onBassChange = { newBass ->
                        onLayerChanged(layer.copy(bass01 = newBass))
                    },
                    onMidChange = { newMid ->
                        onLayerChanged(layer.copy(mid01 = newMid))
                    },
                    onTrebleChange = { newTreble ->
                        onLayerChanged(layer.copy(treble01 = newTreble))
                    },
                    onReverbChange = { newReverb ->
                        onLayerChanged(layer.copy(reverb01 = newReverb))
                    },
                    onToggleSolo = {
                        soloSlotIndex = if (soloSlotIndex == idx) null else idx
                    },
                    onToggleMute = {
                        onLayerChanged(layer.copy(enabled = !layer.enabled))
                    },
                    onOpenTimbre = {
                        onOpenSfSelector(idx)
                    },
                    onOpenConfig = {
                        onOpenSlotConfig(idx)
                    },
                    onLongPressControl = { ctrlKey, ctrlLabel ->
                        onStartMidiLearn(ctrlKey, ctrlLabel)
                    },
                    modifier = Modifier
                        .width(176.dp)
                        .fillMaxHeight()
                )
            }
        }
    }
}
