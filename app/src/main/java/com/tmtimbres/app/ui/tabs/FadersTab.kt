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
import androidx.compose.runtime.LaunchedEffect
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

private val SceneBarShape = RoundedCornerShape(8.dp)
private val SceneChipShape = RoundedCornerShape(5.dp)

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
    activeMidiKey: String? = null,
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
    bufferBursts: Int = 3,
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

    LaunchedEffect(sceneNames) {
        if (sceneNames.isEmpty()) return@LaunchedEffect
        val updated = mutableListOf<ScenePresetData>()
        sceneNames.forEachIndexed { idx, sName ->
            val existing = scenes.getOrNull(idx)
            if (existing != null) {
                updated.add(existing.copy(name = sName))
            } else {
                updated.add(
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
        scenes.clear()
        scenes.addAll(updated)
    }

    LaunchedEffect(activeScene, scenes.size) {
        if (activeScene.isNotBlank()) {
            val matchedIdx = scenes.indexOfFirst { it.name.equals(activeScene, ignoreCase = true) }
            if (matchedIdx >= 0) {
                selectedSceneIdx = matchedIdx
            }
        }
    }

    val safeSceneIdx = selectedSceneIdx.coerceIn(0, (scenes.size - 1).coerceAtLeast(0))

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
            soloChannelIdx = null
            preSoloEnabledMap.clear()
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
                            pan = (channelPanMap[ch] ?: saved.pan).coerceIn(-1f, 1f),
                            brightness01 = (channelBrightMap[ch] ?: saved.brightness01).coerceIn(0f, 1f),
                            bass01 = (channelBassMap[ch] ?: saved.bass01).coerceIn(0f, 1f),
                            mid01 = (channelMidMap[ch] ?: saved.mid01).coerceIn(0f, 1f),
                            treble01 = (channelTrebleMap[ch] ?: saved.treble01).coerceIn(0f, 1f),
                            reverb01 = (channelReverbMap[ch] ?: saved.reverb01).coerceIn(0f, 1f)
                        )
                    )
                }
            }
            onApplyScene(preset.name)
        }
    }

    fun toggleSoloForChannel(targetIdx: Int) {
        if (targetIdx !in layers.indices) return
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
            .padding(3.dp)
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val isPortrait = screenHeight > screenWidth

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SceneBarShape)
                    .background(MontageCard)
                    .border(0.9.dp, MontageBorder, SceneBarShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CENAS",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageCyan
                )

                scenes.forEachIndexed { idx, sc ->
                    val active = idx == safeSceneIdx
                    Box(
                        modifier = Modifier
                            .clip(SceneChipShape)
                            .background(if (active) MontageCyan else MontageWell)
                            .border(0.9.dp, if (active) MontageCyan else MontageBorder, SceneChipShape)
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
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (active) MontageInk else MontageText,
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(SceneChipShape)
                        .background(MontageWell)
                        .border(0.9.dp, MontageGreen, SceneChipShape)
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
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageGreen
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(SceneChipShape)
                        .background(MontageWell)
                        .border(0.9.dp, MontageAmber, SceneChipShape)
                        .clickable { captureSceneAt(safeSceneIdx) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "SALVAR",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(SceneChipShape)
                        .background(MontageWell)
                        .border(0.9.dp, MontageBorder, SceneChipShape)
                        .clickable {
                            sceneNameDraft = scenes.getOrNull(safeSceneIdx)?.name ?: activeScene
                            showRenameSceneDialog = true
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "RENOMEAR",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText
                    )
                }

                if (onToggleSustain != null) {
                    Box(
                        modifier = Modifier
                            .clip(SceneChipShape)
                            .background(if (sustain) MontageAmber.copy(alpha = 0.22f) else MontageWell)
                            .border(0.9.dp, if (sustain) MontageAmber else MontageBorder, SceneChipShape)
                            .clickable(onClick = onToggleSustain)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (sustain) "SUSTAIN ON" else "SUSTAIN OFF",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (sustain) MontageAmber else MontageText
                        )
                    }
                }
            }

            val spacingDp = 5.dp
            val cardWidth = if (isPortrait) {
                val rawHalf = (screenWidth - 10.dp) / 2f
                rawHalf.coerceIn(144.dp, 260.dp)
            } else {
                val cols = shownCount.coerceAtMost(4).coerceAtLeast(1)
                val availableWidth = (screenWidth - (spacingDp * (cols - 1))).coerceAtLeast(140.dp)
                (availableWidth / cols.toFloat()).coerceIn(140.dp, 420.dp)
            }
            val faderHeight = if (isPortrait) {
                (screenHeight * 0.40f).coerceIn(130.dp, 320.dp)
            } else {
                (screenHeight * 0.44f).coerceIn(120.dp, 300.dp)
            }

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

                    MontageChannelStrip(
                        layer = layer,
                        midiMap = midiMap,
                        activeMidiKey = activeMidiKey,
                        cardWidth = cardWidth,
                        faderHeight = faderHeight,
                        canAddMoreFaders = shownCount < maxFaders,
                        isSolo = isSolo,
                        isAudiblyActive = isAudiblyActive,
                        isSoundingNow = isSoundingNow,
                        activeNoteCount = matchingNotes,
                        panValue = channelPanMap[layer.index] ?: layer.pan,
                        brightValue = channelBrightMap[layer.index] ?: layer.brightness01,
                        bassValue = channelBassMap[layer.index] ?: layer.bass01,
                        midValue = channelMidMap[layer.index] ?: layer.mid01,
                        trebleValue = channelTrebleMap[layer.index] ?: layer.treble01,
                        reverbValue = channelReverbMap[layer.index] ?: layer.reverb01,
                        onAddNextFader = {
                            if (shownCount < maxFaders) {
                                onUpdateVisibleFaders(shownCount + 1)
                            }
                        },
                        onToggleEnabled = { nextEnabled ->
                            if (soloChannelIdx != null && soloChannelIdx != layer.index && nextEnabled) {
                                soloChannelIdx = null
                                preSoloEnabledMap.clear()
                            } else if (soloChannelIdx == layer.index && !nextEnabled) {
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
                            onLayerChanged(layer.copy(volume01 = newVol.coerceIn(0f, 1f)))
                        },
                        onSaveVolume = onSaveAll,
                        onRequestMapTarget = { target ->
                            onStartMidiLearn(target.key, target.title)
                        }
                    )
                }
            }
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
                            val clean = sceneNameDraft.trim().ifBlank { "CENA ${safeSceneIdx + 1}" }
                            if (safeSceneIdx in scenes.indices) {
                                scenes[safeSceneIdx] = scenes[safeSceneIdx].copy(name = clean)
                                captureSceneAt(safeSceneIdx)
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
                    onMasterVolChange(v.coerceIn(0f, 1f))
                    onMasterVolDone()
                },
                onToggleMute = onToggleMute,
                onToggleChannelMute = {
                    val nextEnabled = !targetLayer.enabled
                    if (soloChannelIdx != null && soloChannelIdx != activeAudioCh && nextEnabled) {
                        soloChannelIdx = null
                        preSoloEnabledMap.clear()
                    } else if (soloChannelIdx == activeAudioCh && !nextEnabled) {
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
