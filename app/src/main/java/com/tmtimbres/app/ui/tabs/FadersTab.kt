@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState

private val MontageBg = Color(0xFF050811)
private val MontageCard = Color(0xFF0D1322)
private val MontageWell = Color(0xFF070B14)
private val MontageBorder = Color(0xFF1E2B42)
private val MontageCyan = Color(0xFF00E5FF)
private val MontageAmber = Color(0xFFFFB300)
private val MontageGreen = Color(0xFF00E676)
private val MontageText = Color(0xFFF1F5F9)
private val MontageMuted = Color(0xFF64748B)
private val MontageInk = Color(0xFF050811)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

private data class ScenePresetData(
    val name: String,
    val layers: List<LayerUiState>,
    val panByChannel: Map<Int, Float>,
    val brightByChannel: Map<Int, Float>,
    val bassByChannel: Map<Int, Float>,
    val midByChannel: Map<Int, Float>,
    val trebleByChannel: Map<Int, Float>,
    val reverbByChannel: Map<Int, Float>
)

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
    sustain: Boolean = false,
    onToggleSustain: (() -> Unit)? = null,
    onMasterVolChange: (Float) -> Unit,
    onMasterVolDone: () -> Unit,
    onToggleMute: () -> Unit,
    midiMap: Map<String, String>,
    pressedNotes: List<Int>,
    onExecControl: (String) -> Unit,
    onOpenSlotConfig: (Int) -> Unit,
    onOpenSfSelector: (Int) -> Unit,
    onImportSfForSlot: ((Int) -> Unit)? = null,
    onStartMidiLearn: (String, String) -> Unit,
    onLayerChanged: (LayerUiState) -> Unit,
    onSaveAll: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    audioDevices: List<AudioDeviceEntry> = emptyList(),
    selectedAudioId: Int = -1,
    bufferBursts: Int = 2,
    latencyMs: Float = 0f,
    onRefreshAudio: (() -> Unit)? = null,
    onSelectAudioDevice: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val maxFaders = layers.size.coerceAtLeast(1)
    val shownCount = visibleFaders.coerceIn(1, maxFaders)
    val visibleList = layers.take(shownCount)

    var audioModalChannelIdx by remember { mutableStateOf<Int?>(null) }
    var soloChannelIdx by remember { mutableStateOf<Int?>(null) }
    var pendingMapTarget by remember { mutableStateOf<MappableTarget?>(null) }

    val channelPanMap = remember { mutableStateMapOf<Int, Float>() }
    val channelBrightMap = remember { mutableStateMapOf<Int, Float>() }
    val channelBassMap = remember { mutableStateMapOf<Int, Float>() }
    val channelMidMap = remember { mutableStateMapOf<Int, Float>() }
    val channelTrebleMap = remember { mutableStateMapOf<Int, Float>() }
    val channelReverbMap = remember { mutableStateMapOf<Int, Float>() }
    val preSoloEnabledMap = remember { mutableStateMapOf<Int, Boolean>() }

    val scenes = remember {
        mutableStateListOf<ScenePresetData>().apply {
            val baseNames = if (sceneNames.isNotEmpty()) sceneNames else listOf("CENA 1", "CENA 2", "CENA 3")
            baseNames.forEach { sName ->
                add(
                    ScenePresetData(
                        name = sName,
                        layers = layers.map { it.copy() },
                        panByChannel = channelPanMap.toMap(),
                        brightByChannel = channelBrightMap.toMap(),
                        bassByChannel = channelBassMap.toMap(),
                        midByChannel = channelMidMap.toMap(),
                        trebleByChannel = channelTrebleMap.toMap(),
                        reverbByChannel = channelReverbMap.toMap()
                    )
                )
            }
        }
    }
    var selectedSceneIdx by remember { mutableIntStateOf(0) }
    var showRenameSceneDialog by remember { mutableStateOf(false) }
    var sceneNameDraft by remember { mutableStateOf("") }

    fun captureSceneAt(idx: Int) {
        if (idx in scenes.indices) {
            scenes[idx] = scenes[idx].copy(
                layers = layers.map { it.copy() },
                panByChannel = channelPanMap.toMap(),
                brightByChannel = channelBrightMap.toMap(),
                bassByChannel = channelBassMap.toMap(),
                midByChannel = channelMidMap.toMap(),
                trebleByChannel = channelTrebleMap.toMap(),
                reverbByChannel = channelReverbMap.toMap()
            )
            onSaveAll()
        }
    }

    fun applySceneAt(idx: Int) {
        if (idx in scenes.indices) {
            selectedSceneIdx = idx
            val preset = scenes[idx]
            channelPanMap.clear(); channelPanMap.putAll(preset.panByChannel)
            channelBrightMap.clear(); channelBrightMap.putAll(preset.brightByChannel)
            channelBassMap.clear(); channelBassMap.putAll(preset.bassByChannel)
            channelMidMap.clear(); channelMidMap.putAll(preset.midByChannel)
            channelTrebleMap.clear(); channelTrebleMap.putAll(preset.trebleByChannel)
            channelReverbMap.clear(); channelReverbMap.putAll(preset.reverbByChannel)
            preset.layers.forEach { saved ->
                if (saved.index in layers.indices) {
                    val ch = saved.index
                    onLayerChanged(
                        saved.copy(
                            pan = channelPanMap[ch] ?: saved.pan,
                            brightness01 = channelBrightMap[ch] ?: saved.brightness01,
                            bass01 = channelBassMap[ch] ?: saved.bass01,
                            mid01 = channelMidMap[ch] ?: saved.mid01,
                            treble01 = channelTrebleMap[ch] ?: saved.treble01,
                            reverb01 = channelReverbMap[ch] ?: saved.reverb01
                        )
                    )
                }
            }
            onApplyScene(preset.name)
        }
    }

    fun toggleSoloForChannel(targetIdx: Int) {
        if (soloChannelIdx == targetIdx) {
            soloChannelIdx = null
            layers.forEach { layer ->
                val prevEnabled = preSoloEnabledMap[layer.index]
                if (prevEnabled != null && layer.enabled != prevEnabled) {
                    onLayerChanged(layer.copy(enabled = prevEnabled))
                }
            }
            preSoloEnabledMap.clear()
        } else {
            if (soloChannelIdx == null) {
                preSoloEnabledMap.clear()
                layers.forEach { layer ->
                    preSoloEnabledMap[layer.index] = layer.enabled
                }
            }
            soloChannelIdx = targetIdx
            layers.forEach { layer ->
                val shouldBeEnabled = layer.index == targetIdx
                if (layer.enabled != shouldBeEnabled) {
                    onLayerChanged(layer.copy(enabled = shouldBeEnabled))
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MontageBg)
            .padding(4.dp)
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val isPortrait = screenHeight > screenWidth

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MontageCard)
                    .border(0.9.dp, MontageBorder, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CENAS",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageCyan
                )

                scenes.forEachIndexed { idx, sc ->
                    val active = idx == selectedSceneIdx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) MontageCyan else MontageWell)
                            .border(0.9.dp, if (active) MontageCyan else MontageBorder, RoundedCornerShape(5.dp))
                            .combinedClickable(
                                onClick = { applySceneAt(idx) },
                                onLongClick = {
                                    selectedSceneIdx = idx
                                    sceneNameDraft = sc.name
                                    showRenameSceneDialog = true
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = sc.name,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (active) MontageInk else MontageText,
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.9.dp, MontageGreen, RoundedCornerShape(5.dp))
                        .clickable {
                            val nextIdx = scenes.size + 1
                            val created = ScenePresetData(
                                name = "CENA $nextIdx",
                                layers = layers.map { it.copy() },
                                panByChannel = channelPanMap.toMap(),
                                brightByChannel = channelBrightMap.toMap(),
                                bassByChannel = channelBassMap.toMap(),
                                midByChannel = channelMidMap.toMap(),
                                trebleByChannel = channelTrebleMap.toMap(),
                                reverbByChannel = channelReverbMap.toMap()
                            )
                            scenes.add(created)
                            selectedSceneIdx = scenes.lastIndex
                            sceneNameDraft = created.name
                            showRenameSceneDialog = true
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "+ CENA",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageGreen
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.9.dp, MontageAmber, RoundedCornerShape(5.dp))
                        .clickable { captureSceneAt(selectedSceneIdx) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "SALVAR",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.9.dp, MontageBorder, RoundedCornerShape(5.dp))
                        .clickable {
                            sceneNameDraft = scenes.getOrNull(selectedSceneIdx)?.name ?: activeScene
                            showRenameSceneDialog = true
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "RENOMEAR",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText
                    )
                }
            }

            if (isPortrait) {
                val cardWidth = ((screenWidth - 12.dp) / 2f).coerceIn(142.dp, 220.dp)
                val faderHeight = (screenHeight * 0.36f).coerceIn(120.dp, 290.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    visibleList.forEach { layer ->
                        val isSolo = soloChannelIdx == layer.index
                        val isAudiblyActive = layer.enabled && !muted && (soloChannelIdx == null || isSolo)
                        val matchingNotes = pressedNotes.count { n -> n in layer.minKey..layer.maxKey }
                        val isSoundingNow = isAudiblyActive && matchingNotes > 0 && layer.volume01 > 0.01f

                        val panVal = channelPanMap[layer.index] ?: layer.pan
                        val brightVal = channelBrightMap[layer.index] ?: layer.brightness01
                        val bassVal = channelBassMap[layer.index] ?: layer.bass01
                        val midVal = channelMidMap[layer.index] ?: layer.mid01
                        val trebleVal = channelTrebleMap[layer.index] ?: layer.treble01
                        val reverbVal = channelReverbMap[layer.index] ?: layer.reverb01

                        MontageChannelStrip(
                            layer = layer,
                            midiMap = midiMap,
                            cardWidth = cardWidth,
                            faderHeight = faderHeight,
                            canAddMoreFaders = shownCount < maxFaders,
                            isSolo = isSolo,
                            isAudiblyActive = isAudiblyActive,
                            isSoundingNow = isSoundingNow,
                            activeNoteCount = matchingNotes,
                            panValue = panVal,
                            brightValue = brightVal,
                            bassValue = bassVal,
                            midValue = midVal,
                            trebleValue = trebleVal,
                            reverbValue = reverbVal,
                            onAddNextFader = {
                                if (shownCount < maxFaders) {
                                    onUpdateVisibleFaders(shownCount + 1)
                                }
                            },
                            onToggleEnabled = { nextEnabled ->
                                if (soloChannelIdx != null && soloChannelIdx != layer.index && nextEnabled) {
                                    soloChannelIdx = null
                                    preSoloEnabledMap.clear()
                                }
                                onLayerChanged(layer.copy(enabled = nextEnabled))
                            },
                            onToggleSolo = { toggleSoloForChannel(layer.index) },
                            onChangePan = { pan ->
                                val clamped = pan.coerceIn(-1f, 1f)
                                channelPanMap[layer.index] = clamped
                                onLayerChanged(layer.copy(pan = clamped))
                            },
                            onChangeBright = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelBrightMap[layer.index] = clamped
                                onLayerChanged(layer.copy(brightness01 = clamped))
                            },
                            onChangeBass = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelBassMap[layer.index] = clamped
                                onLayerChanged(layer.copy(bass01 = clamped))
                            },
                            onChangeMid = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelMidMap[layer.index] = clamped
                                onLayerChanged(layer.copy(mid01 = clamped))
                            },
                            onChangeTreble = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelTrebleMap[layer.index] = clamped
                                onLayerChanged(layer.copy(treble01 = clamped))
                            },
                            onChangeReverb = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelReverbMap[layer.index] = clamped
                                onLayerChanged(layer.copy(reverb01 = clamped))
                            },
                            onOpenAudioPlateForChannel = { idx ->
                                onRefreshAudio?.invoke()
                                audioModalChannelIdx = idx
                            },
                            onOpenConfig = onOpenSlotConfig,
                            onOpenTimbre = onOpenSfSelector,
                            onImportSlotSf = { slot ->
                                onImportSfForSlot?.invoke(slot) ?: onOpenSfSelector(slot)
                            },
                            onChangeVolume = { newVol ->
                                onLayerChanged(layer.copy(volume01 = newVol))
                            },
                            onSaveVolume = onSaveAll,
                            onRequestMapTarget = { pendingMapTarget = it }
                        )
                    }
                }
            } else {
                val spacingDp = 6.dp
                val cols = shownCount.coerceAtMost(4)
                val availableWidth = screenWidth - (spacingDp * (cols - 1))
                val cardWidth = (availableWidth / cols.toFloat()).coerceIn(138.dp, 240.dp)
                val faderHeight = (screenHeight * 0.36f).coerceIn(105.dp, 260.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacingDp),
                    verticalAlignment = Alignment.Top
                ) {
                    visibleList.forEach { layer ->
                        val isSolo = soloChannelIdx == layer.index
                        val isAudiblyActive = layer.enabled && !muted && (soloChannelIdx == null || isSolo)
                        val matchingNotes = pressedNotes.count { n -> n in layer.minKey..layer.maxKey }
                        val isSoundingNow = isAudiblyActive && matchingNotes > 0 && layer.volume01 > 0.01f

                        val panVal = channelPanMap[layer.index] ?: layer.pan
                        val brightVal = channelBrightMap[layer.index] ?: layer.brightness01
                        val bassVal = channelBassMap[layer.index] ?: layer.bass01
                        val midVal = channelMidMap[layer.index] ?: layer.mid01
                        val trebleVal = channelTrebleMap[layer.index] ?: layer.treble01
                        val reverbVal = channelReverbMap[layer.index] ?: layer.reverb01

                        MontageChannelStrip(
                            layer = layer,
                            midiMap = midiMap,
                            cardWidth = cardWidth,
                            faderHeight = faderHeight,
                            canAddMoreFaders = shownCount < maxFaders,
                            isSolo = isSolo,
                            isAudiblyActive = isAudiblyActive,
                            isSoundingNow = isSoundingNow,
                            activeNoteCount = matchingNotes,
                            panValue = panVal,
                            brightValue = brightVal,
                            bassValue = bassVal,
                            midValue = midVal,
                            trebleValue = trebleVal,
                            reverbValue = reverbVal,
                            onAddNextFader = {
                                if (shownCount < maxFaders) {
                                    onUpdateVisibleFaders(shownCount + 1)
                                }
                            },
                            onToggleEnabled = { nextEnabled ->
                                if (soloChannelIdx != null && soloChannelIdx != layer.index && nextEnabled) {
                                    soloChannelIdx = null
                                    preSoloEnabledMap.clear()
                                }
                                onLayerChanged(layer.copy(enabled = nextEnabled))
                            },
                            onToggleSolo = { toggleSoloForChannel(layer.index) },
                            onChangePan = { pan ->
                                val clamped = pan.coerceIn(-1f, 1f)
                                channelPanMap[layer.index] = clamped
                                onLayerChanged(layer.copy(pan = clamped))
                            },
                            onChangeBright = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelBrightMap[layer.index] = clamped
                                onLayerChanged(layer.copy(brightness01 = clamped))
                            },
                            onChangeBass = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelBassMap[layer.index] = clamped
                                onLayerChanged(layer.copy(bass01 = clamped))
                            },
                            onChangeMid = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelMidMap[layer.index] = clamped
                                onLayerChanged(layer.copy(mid01 = clamped))
                            },
                            onChangeTreble = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelTrebleMap[layer.index] = clamped
                                onLayerChanged(layer.copy(treble01 = clamped))
                            },
                            onChangeReverb = { v ->
                                val clamped = v.coerceIn(0f, 1f)
                                channelReverbMap[layer.index] = clamped
                                onLayerChanged(layer.copy(reverb01 = clamped))
                            },
                            onOpenAudioPlateForChannel = { idx ->
                                onRefreshAudio?.invoke()
                                audioModalChannelIdx = idx
                            },
                            onOpenConfig = onOpenSlotConfig,
                            onOpenTimbre = onOpenSfSelector,
                            onImportSlotSf = { slot ->
                                onImportSfForSlot?.invoke(slot) ?: onOpenSfSelector(slot)
                            },
                            onChangeVolume = { newVol ->
                                onLayerChanged(layer.copy(volume01 = newVol))
                            },
                            onSaveVolume = onSaveAll,
                            onRequestMapTarget = { pendingMapTarget = it }
                        )
                    }
                }
            }
        }

        val targetToMap = pendingMapTarget
        if (targetToMap != null) {
            QuickMapDialog(
                target = targetToMap,
                onConfirmMap = onStartMidiLearn,
                onDismiss = { pendingMapTarget = null }
            )
        }

        if (showRenameSceneDialog) {
            AlertDialog(
                onDismissRequest = { showRenameSceneDialog = false },
                containerColor = MontageCard,
                title = {
                    Text(
                        text = "NOME DA CENA",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )
                },
                text = {
                    OutlinedTextField(
                        value = sceneNameDraft,
                        onValueChange = { sceneNameDraft = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MontageText,
                            unfocusedTextColor = MontageText,
                            focusedBorderColor = MontageCyan,
                            unfocusedBorderColor = MontageBorder
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val clean = sceneNameDraft.trim().ifBlank { "CENA ${selectedSceneIdx + 1}" }
                            if (selectedSceneIdx in scenes.indices) {
                                scenes[selectedSceneIdx] = scenes[selectedSceneIdx].copy(name = clean)
                                captureSceneAt(selectedSceneIdx)
                                onApplyScene(clean)
                            }
                            showRenameSceneDialog = false
                        }
                    ) {
                        Text("SALVAR", color = MontageGreen, fontFamily = FontFamily.Monospace)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameSceneDialog = false }) {
                        Text("CANCELAR", color = MontageMuted, fontFamily = FontFamily.Monospace)
                    }
                }
            )
        }

        val activeAudioCh = audioModalChannelIdx
        if (activeAudioCh != null) {
            val targetLayer = layers.getOrNull(activeAudioCh) ?: LayerUiState(index = activeAudioCh)
            FaderAudioPlateModal(
                channelIndex = activeAudioCh,
                channelMuted = !targetLayer.enabled,
                channelSolo = soloChannelIdx == activeAudioCh,
                channelPan = channelPanMap[activeAudioCh] ?: targetLayer.pan,
                audioDevices = audioDevices,
                selectedAudioId = selectedAudioId,
                bufferBursts = bufferBursts,
                latencyMs = latencyMs,
                masterVol = masterVol,
                muted = muted,
                onRefreshAudio = { onRefreshAudio?.invoke() },
                onSelectAudioDevice = { devId, bursts ->
                    onSelectAudioDevice?.invoke(devId, bursts)
                },
                onChangeMasterVol = { v ->
                    onMasterVolChange(v)
                    onMasterVolDone()
                },
                onToggleMute = onToggleMute,
                onToggleChannelMute = {
                    val nextEnabled = !targetLayer.enabled
                    if (soloChannelIdx != null && soloChannelIdx != activeAudioCh && nextEnabled) {
                        soloChannelIdx = null
                        preSoloEnabledMap.clear()
                    }
                    onLayerChanged(targetLayer.copy(enabled = nextEnabled))
                },
                onToggleChannelSolo = { toggleSoloForChannel(activeAudioCh) },
                onChangeChannelPan = { pan ->
                    val clamped = pan.coerceIn(-1f, 1f)
                    channelPanMap[activeAudioCh] = clamped
                    onLayerChanged(targetLayer.copy(pan = clamped))
                },
                onOpenChannelConfig = { onOpenSlotConfig(activeAudioCh) },
                onDismiss = { audioModalChannelIdx = null }
            )
        }
    }
}
