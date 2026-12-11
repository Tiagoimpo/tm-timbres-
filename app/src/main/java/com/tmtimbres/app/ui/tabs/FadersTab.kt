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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.tmtimbres.app.model.AudioDeviceEntry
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

private fun formatPanLabel(pan: Float): String {
    val p = pan.coerceIn(-1f, 1f)
    if (kotlin.math.abs(p) < 0.04f) return "C"
    val pct = (kotlin.math.abs(p) * 100f).roundToInt()
    return if (p < 0f) "E$pct" else "D$pct"
}

@Composable
fun TimbreSelectorModal(
    channelIndex: Int,
    currentPresetIndex: Int,
    currentPresetName: String,
    currentSfLabel: String,
    options: List<TimbrePresetOption>,
    isImporting: Boolean = false,
    startInsideGroup: Boolean = false,
    onImportSf: (() -> Unit)? = null,
    onPickSfFolder: (() -> Unit)? = null,
    onRescanSfFolder: (() -> Unit)? = null,
    onSelectPreset: (TimbrePresetOption) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val groupedBySf = remember(options) {
        options.groupBy { it.sfLabel.ifBlank { "Importados" } }
    }

    var viewingLibraryRoot by remember(channelIndex, startInsideGroup) {
        mutableStateOf(!startInsideGroup)
    }

    var activeGroupLabel by remember(channelIndex, currentSfLabel, groupedBySf) {
        mutableStateOf(
            currentSfLabel.ifBlank { groupedBySf.keys.firstOrNull().orEmpty() }
        )
    }

    var pendingOption by remember(channelIndex, currentPresetIndex, currentPresetName, currentSfLabel, options) {
        mutableStateOf(
            options.find { it.presetIndex == currentPresetIndex && it.sfLabel == currentSfLabel }
                ?: options.find { it.sfLabel == currentSfLabel }
                ?: options.firstOrNull()
                ?: TimbrePresetOption(
                    presetIndex = currentPresetIndex.coerceAtLeast(0),
                    presetName = currentPresetName,
                    sfLabel = currentSfLabel
                )
        )
    }

    val libraryEntries = remember(groupedBySf, searchQuery) {
        val q = searchQuery.trim().lowercase()
        groupedBySf.mapNotNull { (sfName, list) ->
            val first = list.first()
            val matches = q.isEmpty() ||
                sfName.lowercase().contains(q) ||
                list.any { it.presetName.lowercase().contains(q) }
            if (matches) {
                Triple(sfName, list, first)
            } else {
                null
            }
        }
    }

    val presetsInActiveGroup = remember(groupedBySf, activeGroupLabel, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val baseList = if (activeGroupLabel.isNotBlank()) {
            groupedBySf[activeGroupLabel].orEmpty()
        } else {
            emptyList()
        }
        baseList.filter { item ->
            q.isEmpty() || item.presetName.lowercase().contains(q)
        }
    }

    val rowsOfThreePresets = remember(presetsInActiveGroup) {
        presetsInActiveGroup.chunked(3)
    }

    val rowsOfThreeLibrary = remember(libraryEntries) {
        libraryEntries.chunked(3)
    }

    Dialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!viewingLibraryRoot) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCardActive)
                                .border(1.dp, MontageAmber, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isImporting) {
                                    viewingLibraryRoot = true
                                    searchQuery = ""
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "< PASTAS",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageAmber
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageCyan.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isImporting, onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "< FECHAR",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )
                    }

                    Text(
                        text = if (!viewingLibraryRoot && activeGroupLabel.isNotBlank()) {
                            "P${channelIndex + 1} · ${activeGroupLabel.substringAfterLast("/").substringBeforeLast(".")}"
                        } else {
                            "P${channelIndex + 1} · IMPORTADOS (${libraryEntries.size})"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (onRescanSfFolder != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageWell)
                                .border(1.dp, MontageAmber, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isImporting) {
                                    onRescanSfFolder.invoke()
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "LER PASTA",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageAmber
                            )
                        }
                    }

                    if (onPickSfFolder != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageWell)
                                .border(1.dp, MontageGreen, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isImporting) {
                                    onPickSfFolder.invoke()
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "PASTA SF2",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageGreen
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageCyan)
                            .clickable(enabled = !isImporting) {
                                onImportSf?.invoke()
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "+ SF2",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MontageInk
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        enabled = !isImporting,
                        singleLine = true,
                        placeholder = { Text("Buscar...", fontSize = 10.sp, color = MontageMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MontageText,
                            unfocusedTextColor = MontageText,
                            focusedBorderColor = MontageCyan,
                            unfocusedBorderColor = MontageBorder,
                            focusedContainerColor = MontageCard,
                            unfocusedContainerColor = MontageCard
                        ),
                        modifier = Modifier
                            .width(105.dp)
                            .height(40.dp)
                    )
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
                    if (isImporting) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "IMPORTANDO E CARREGANDO TIMBRE...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageAmber,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Aguarde concluir e guardar na biblioteca.",
                                fontSize = 10.sp,
                                color = MontageMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (viewingLibraryRoot) {
                                if (rowsOfThreeLibrary.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Nenhum ficheiro SoundFont (.sf2) importado ainda.",
                                            fontSize = 12.sp,
                                            color = MontageMuted,
                                            textAlign = TextAlign.Center
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (onPickSfFolder != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MontageGreen)
                                                        .clickable { onPickSfFolder.invoke() }
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = "ESCOLHER PASTA .SF2",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = MontageInk
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MontageCyan)
                                                    .clickable { onImportSf?.invoke() }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "IMPORTAR .SF2",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MontageInk
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    rowsOfThreeLibrary.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowItems.forEach { (groupName, groupPresets, firstOption) ->
                                                val isSingleSound = groupPresets.size <= 1
                                                val isSelectedGroup = pendingOption.sfLabel == groupName
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isSelectedGroup) MontageCardActive else MontageWell)
                                                        .border(
                                                            width = if (isSelectedGroup) 1.5.dp else 1.dp,
                                                            color = if (isSelectedGroup) MontageCyan else MontageBorder,
                                                            shape = RoundedCornerShape(6.dp)
                                                        )
                                                        .clickable {
                                                            if (isSingleSound) {
                                                                pendingOption = firstOption
                                                                onSelectPreset(firstOption)
                                                            } else {
                                                                activeGroupLabel = groupName
                                                                viewingLibraryRoot = false
                                                                searchQuery = ""
                                                            }
                                                        }
                                                        .padding(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = if (isSingleSound) {
                                                            "🎵 ${firstOption.presetName.ifBlank { groupName.substringAfterLast("/").substringBeforeLast(".") }}"
                                                        } else {
                                                            "📁 ${groupName.substringAfterLast("/").substringBeforeLast(".")}"
                                                        },
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelectedGroup) MontageCyan else MontageText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (isSingleSound) {
                                                            "Som único · tocar"
                                                        } else {
                                                            "${groupPresets.size} sons · abrir"
                                                        },
                                                        fontSize = 9.sp,
                                                        color = if (isSingleSound) MontageGreen else MontageAmber,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (rowsOfThreePresets.isEmpty()) {
                                    Text(
                                        text = "Nenhum timbre encontrado nesta pasta.",
                                        fontSize = 12.sp,
                                        color = MontageMuted,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    rowsOfThreePresets.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowItems.forEach { option ->
                                                val isChosen = option.presetIndex == pendingOption.presetIndex &&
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
                                                        .clickable {
                                                            pendingOption = option
                                                            onSelectPreset(option)
                                                        }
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
                                                            text = option.sfLabel.substringAfterLast("/").substringBeforeLast("."),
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
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageWell)
                                .border(1.dp, MontageBorder, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isImporting) {
                                    if (!viewingLibraryRoot) {
                                        viewingLibraryRoot = true
                                        searchQuery = ""
                                    } else {
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (!viewingLibraryRoot) "VOLTAR" else "FECHAR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MontageMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCyan)
                                .clickable(enabled = !isImporting) {
                                    onSelectPreset(pendingOption)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "CONCLUIR",
                                fontSize = 10.sp,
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

@Composable
private fun FaderAudioPlateModal(
    channelIndex: Int,
    channelMuted: Boolean,
    channelSolo: Boolean,
    channelPan: Float,
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioId: Int,
    bufferBursts: Int,
    latencyMs: Float,
    masterVol: Float,
    muted: Boolean,
    onRefreshAudio: () -> Unit,
    onSelectAudioDevice: (Int, Int) -> Unit,
    onChangeMasterVol: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleChannelMute: () -> Unit,
    onToggleChannelSolo: () -> Unit,
    onChangeChannelPan: (Float) -> Unit,
    onOpenChannelConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(12.dp),
            color = MontageBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, MontageCyan, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCardActive)
                                .border(1.dp, MontageCyan, RoundedCornerShape(6.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "< VOLTAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageCyan
                            )
                        }

                        Text(
                            text = "P${channelIndex + 1} · ÁUDIO, MUTE, SOLO & PAN",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCardActive)
                                .border(1.dp, MontageAmber, RoundedCornerShape(6.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenChannelConfig()
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "CFG P${channelIndex + 1}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageAmber
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageWell)
                                .border(1.dp, MontageGreen, RoundedCornerShape(6.dp))
                                .clickable(onClick = onRefreshAudio)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "ATUALIZAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageGreen
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MontageCard)
                            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CANAL P${channelIndex + 1} · MUTE, SOLO & PAN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (channelMuted) MontageRed else MontageWell)
                                    .border(1.dp, if (channelMuted) MontageRed else MontageBorder, RoundedCornerShape(6.dp))
                                    .clickable(onClick = onToggleChannelMute)
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (channelMuted) "MUTE: ON" else "MUTE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (channelMuted) MontageText else MontageRed
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (channelSolo) MontageAmber else MontageWell)
                                    .border(1.dp, MontageAmber, RoundedCornerShape(6.dp))
                                    .clickable(onClick = onToggleChannelSolo)
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (channelSolo) "SOLO: ON" else "SOLO",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (channelSolo) MontageInk else MontageAmber
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MontageWell)
                                    .border(1.dp, MontageCyan, RoundedCornerShape(6.dp))
                                    .clickable { onChangeChannelPan(0f) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "PAN: ${formatPanLabel(channelPan)}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = MontageCyan
                                )
                            }
                        }

                        Slider(
                            value = channelPan.coerceIn(-1f, 1f),
                            valueRange = -1f..1f,
                            onValueChange = onChangeChannelPan,
                            colors = SliderDefaults.colors(
                                thumbColor = MontageAmber,
                                activeTrackColor = MontageAmber,
                                inactiveTrackColor = MontageWell
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MontageCard)
                            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SAÍDA DE ÁUDIO (PLACA USB / DISPOSITIVO)",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageMuted
                        )

                        if (audioDevices.isEmpty()) {
                            Text(
                                text = "Nenhuma saída listada. Toque em ATUALIZAR.",
                                fontSize = 10.sp,
                                color = MontageMuted
                            )
                        } else {
                            audioDevices.forEach { dev ->
                                val isSelected = dev.id == selectedAudioId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) MontageCardActive else MontageWell)
                                        .border(
                                            width = if (isSelected) 1.2.dp else 1.dp,
                                            color = if (isSelected) MontageCyan else MontageBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onSelectAudioDevice(dev.id, bufferBursts) }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (dev.isUsbPlate) "🔌 ${dev.label}" else dev.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MontageCyan else MontageText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isSelected) "ATIVO" else "USAR",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isSelected) MontageGreen else MontageMuted
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MontageCard)
                            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "BUFFER (${bufferBursts}x)",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageMuted
                            )
                            Text(
                                text = "LATÊNCIA: ${String.format("%.1f", latencyMs)} ms",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageGreen
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..6).forEach { b ->
                                val active = b == bufferBursts
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) MontageCyan else MontageWell)
                                        .border(1.dp, if (active) MontageCyan else MontageBorder, RoundedCornerShape(6.dp))
                                        .clickable { onSelectAudioDevice(selectedAudioId, b) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${b}x",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (active) MontageInk else MontageText
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MASTER: ${(masterVol * 100f).roundToInt()}%",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageText
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (muted) MontageRed else MontageWell)
                                    .border(1.dp, if (muted) MontageRed else MontageAmber, RoundedCornerShape(5.dp))
                                    .clickable(onClick = onToggleMute)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (muted) "DESMUTAR" else "MUTE MASTER",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (muted) MontageText else MontageAmber
                                )
                            }
                        }

                        Slider(
                            value = masterVol.coerceIn(0f, 1f),
                            onValueChange = onChangeMasterVol,
                            colors = SliderDefaults.colors(
                                thumbColor = MontageCyan,
                                activeTrackColor = MontageCyan,
                                inactiveTrackColor = MontageWell
                            )
                        )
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
    onActivateChannel: () -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val safeHeight = faderHeight.coerceIn(48.dp, 210.dp)
    val thumbHeightDp = 18.dp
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
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            onActivateChannel()
                            updateFromY(offset.y)
                            onValueChangeFinished()
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            onActivateChannel()
                            onDraggingChange(true)
                            updateFromY(offset.y)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            updateFromY(change.position.y)
                        },
                        onDragEnd = {
                            onDraggingChange(false)
                            onValueChangeFinished()
                        },
                        onDragCancel = {
                            onDraggingChange(false)
                            onValueChangeFinished()
                        }
                    )
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MontageWell)
                    .border(0.5.dp, MontageBorder, RoundedCornerShape(2.dp))
            )

            Box(
                modifier = Modifier
                    .padding(vertical = 4.dp)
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
                .padding(vertical = 3.dp),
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
    canAddMoreFaders: Boolean,
    isSolo: Boolean,
    isAudiblyActive: Boolean,
    panValue: Float,
    onAddNextFader: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSolo: () -> Unit,
    onChangePan: (Float) -> Unit,
    onOpenAudioPlateForChannel: (Int) -> Unit,
    onOpenConfig: (Int) -> Unit,
    onOpenTimbre: (Int) -> Unit,
    onImportSlotSf: (Int) -> Unit,
    onChangeVolume: (Float) -> Unit,
    onSaveVolume: () -> Unit,
    onLearnMidi: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var localVolume by remember(layer.index) { mutableFloatStateOf(layer.volume01) }
    var isDragging by remember(layer.index) { mutableStateOf(false) }
    var showChannelShortcuts by remember(layer.index) { mutableStateOf(false) }
    var activeSubPanel by remember(layer.index) { mutableStateOf("NONE") }

    LaunchedEffect(layer.volume01, isDragging) {
        if (!isDragging) {
            localVolume = layer.volume01
        }
    }

    val isEnabled = layer.enabled
    val presetDisplayName = layer.presetName.ifBlank {
        layer.sfLabel.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Sem Timbre" }
    }

    val chNum = layer.index + 1
    val volPct = (localVolume.coerceIn(0f, 1f) * 100f).roundToInt()
    val dbText = formatDb(localVolume)
    val volKey = "slot_${chNum}_vol"
    val ccTag = midiMap[volKey]?.takeIf { it.isNotBlank() } ?: "CC:${10 + chNum}"
    val panLabel = formatPanLabel(panValue)

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isAudiblyActive) MontageCardActive else MontageCard)
            .border(
                width = if (isAudiblyActive || isSolo) 1.2.dp else 1.dp,
                color = if (isSolo) MontageAmber else if (isAudiblyActive) MontageCyan else MontageBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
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
                color = if (isAudiblyActive) MontageCyan else MontageText
            )

            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (!showChannelShortcuts) MontageCyan else MontageWell)
                        .border(0.8.dp, MontageCyan, RoundedCornerShape(4.dp))
                        .clickable {
                            showChannelShortcuts = false
                            activeSubPanel = "NONE"
                        }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "VOL",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (!showChannelShortcuts) MontageInk else MontageCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (showChannelShortcuts) MontageAmber else MontageWell)
                        .border(0.8.dp, MontageAmber, RoundedCornerShape(4.dp))
                        .clickable {
                            showChannelShortcuts = !showChannelShortcuts
                            if (!showChannelShortcuts) activeSubPanel = "NONE"
                        }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (showChannelShortcuts) MontageInk else MontageAmber
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (activeSubPanel == "AUDIO") MontageCardActive else MontageWell)
                        .border(0.8.dp, MontageCyan.copy(alpha = 0.8f), RoundedCornerShape(5.dp))
                        .clickable { onOpenAudioPlateForChannel(layer.index) }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ÁUDIO",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (!isEnabled) MontageRed else MontageWell)
                        .border(0.8.dp, if (!isEnabled) MontageRed else MontageBorder, RoundedCornerShape(5.dp))
                        .clickable { onToggleEnabled(!isEnabled) }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (!isEnabled) "MUTE ON" else "MUTE",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (!isEnabled) MontageText else MontageRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isSolo) MontageAmber else MontageWell)
                        .border(0.8.dp, MontageAmber, RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleSolo)
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSolo) "SOLO ON" else "SOLO",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isSolo) MontageInk else MontageAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (activeSubPanel == "PAN") MontageCardActive else MontageWell)
                        .border(
                            0.8.dp,
                            if (activeSubPanel == "PAN" || panLabel != "C") MontageGreen else MontageBorder,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable {
                            activeSubPanel = if (activeSubPanel == "PAN") "NONE" else "PAN"
                        }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PAN:$panLabel",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (activeSubPanel == "PAN" || panLabel != "C") MontageGreen else MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val innerAreaHeight = (faderHeight - 36.dp).coerceIn(44.dp, 180.dp)

        if (activeSubPanel == "PAN") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(innerAreaHeight)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MontageWell)
                    .border(1.dp, MontageGreen.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                    .padding(4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "BALANÇO · $panLabel",
                    fontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageGreen
                )
                Slider(
                    value = panValue.coerceIn(-1f, 1f),
                    valueRange = -1f..1f,
                    onValueChange = onChangePan,
                    colors = SliderDefaults.colors(
                        thumbColor = MontageGreen,
                        activeTrackColor = MontageGreen,
                        inactiveTrackColor = MontageCard
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MontageCard)
                            .clickable { onChangePan(-1f) }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("E", fontSize = 7.sp, fontWeight = FontWeight.Bold, color = MontageText)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MontageCard)
                            .clickable { onChangePan(0f) }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("C", fontSize = 7.sp, fontWeight = FontWeight.Bold, color = MontageCyan)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MontageCard)
                            .clickable { onChangePan(1f) }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("D", fontSize = 7.sp, fontWeight = FontWeight.Bold, color = MontageText)
                    }
                }
            }
        } else if (showChannelShortcuts) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(innerAreaHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageCardActive)
                        .border(1.dp, MontageCyan, RoundedCornerShape(5.dp))
                        .clickable {
                            showChannelShortcuts = false
                            if (!isEnabled) onToggleEnabled(true)
                            onOpenTimbre(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "1. TIMBRES",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )
                        Text(
                            text = presetDisplayName,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MontageText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageCyan.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                        .clickable {
                            showChannelShortcuts = false
                            onOpenAudioPlateForChannel(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "2. PLACA / BUFFER",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                        .clickable {
                            showChannelShortcuts = false
                            onOpenConfig(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "3. OITAVA / FAIXA",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                        .clickable {
                            showChannelShortcuts = false
                            onLearnMidi(volKey, "Volume P$chNum")
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "4. MIDI ($ccTag)",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                        .clickable {
                            showChannelShortcuts = false
                            onImportSlotSf(layer.index)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "5. IMPORTAR .SF2",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canAddMoreFaders) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(MontageWell)
                            .border(0.8.dp, MontageGreen.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                            .clickable {
                                showChannelShortcuts = false
                                onAddNextFader()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "6. + FADER",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            SlimMontageFader(
                value01 = localVolume,
                active = isAudiblyActive,
                faderHeight = innerAreaHeight,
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
                onValueChangeFinished = onSaveVolume
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (isAudiblyActive) MontageCardActive else MontageWell)
                    .border(
                        width = if (isAudiblyActive) 1.4.dp else 1.dp,
                        color = if (isAudiblyActive) MontageCyan else MontageBorder,
                        shape = RoundedCornerShape(7.dp)
                    )
                    .clickable {
                        if (!isEnabled) {
                            onToggleEnabled(true)
                        }
                        onOpenTimbre(layer.index)
                    }
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (isSolo) MontageAmber else if (isAudiblyActive) MontageCyan else MontageMuted)
                    )
                    Text(
                        text = presetDisplayName,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isAudiblyActive) MontageCyan else MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(
                text = "$volPct% · $dbText",
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (isAudiblyActive) MontageCyan else MontageMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FullWidthPianoStrip(
    baseMidi: Int,
    pressedNotes: List<Int>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24)
    val blackSpecs = listOf(
        0 to 1,
        1 to 3,
        3 to 6,
        4 to 8,
        5 to 10,
        7 to 13,
        8 to 15,
        10 to 18,
        11 to 20,
        12 to 22
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A101A), Color(0xFF05080F))
                )
            )
            .border(1.dp, MontageBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 3.dp, vertical = 3.dp)
    ) {
        val whiteWidth = maxWidth / whiteOffsets.size
        val blackWidth = whiteWidth * 0.56f
        val blackHeight = maxHeight * 0.58f

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            whiteOffsets.forEach { offset ->
                val note = (baseMidi + offset).coerceIn(0, 127)
                val isPressed = pressedNotes.contains(note)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(
                            if (isPressed) {
                                Brush.verticalGradient(listOf(MontageCyan, MontageCyanDim))
                            } else {
                                Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0)))
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (isPressed) MontageCyan else Color(0xFF94A3B8),
                            shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                        )
                        .pointerInput(note) {
                            detectTapGestures(
                                onPress = {
                                    onPressNote(note, 0.90f)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onReleaseNote(note)
                                    }
                                }
                            )
                        }
                        .padding(bottom = 3.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (offset % 12 == 0) {
                        Text(
                            text = "C${(note / 12) - 1}",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isPressed) MontageInk else Color(0xFF334155)
                        )
                    }
                }
            }
        }

        blackSpecs.forEach { (whiteIdx, semiOffset) ->
            val note = (baseMidi + semiOffset).coerceIn(0, 127)
            val isPressed = pressedNotes.contains(note)
            val leftOffset = whiteWidth * (whiteIdx + 1) - (blackWidth / 2f)
            Box(
                modifier = Modifier
                    .offset(x = leftOffset)
                    .width(blackWidth)
                    .height(blackHeight)
                    .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(
                        if (isPressed) {
                            Brush.verticalGradient(listOf(MontageAmber, Color(0xFFD97706)))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF070B12)))
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isPressed) MontageAmber else Color(0xFF020408),
                        shape = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                    )
                    .pointerInput(note) {
                        detectTapGestures(
                            onPress = {
                                onPressNote(note, 0.92f)
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    onReleaseNote(note)
                                }
                            }
                        )
                    }
            )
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
    val shownCount = visibleFaders.coerceIn(4, maxFaders)
    val visibleList = layers.take(shownCount)
    val pianoOctave by remember { mutableIntStateOf(3) }

    var audioModalChannelIdx by remember { mutableStateOf<Int?>(null) }
    var soloChannelIdx by remember { mutableStateOf<Int?>(null) }
    val channelPanMap = remember { mutableStateMapOf<Int, Float>() }
    val preSoloEnabledMap = remember { mutableStateMapOf<Int, Boolean>() }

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
                val shouldBeEnabled = if (layer.index == targetIdx) {
                    true
                } else {
                    false
                }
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
            if (isPortrait) {
                val topAreaHeight = screenHeight * 0.62f
                val faderHeight = (topAreaHeight - 86.dp).coerceIn(64.dp, 165.dp)
                val cardWidth = ((screenWidth - 12.dp) / 4f).coerceIn(82.dp, 115.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.68f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    visibleList.forEach { layer ->
                        val isSolo = soloChannelIdx == layer.index
                        val isAudiblyActive = layer.enabled && (soloChannelIdx == null || isSolo)
                        MontageChannelStrip(
                            layer = layer,
                            midiMap = midiMap,
                            cardWidth = cardWidth,
                            faderHeight = faderHeight,
                            canAddMoreFaders = shownCount < maxFaders,
                            isSolo = isSolo,
                            isAudiblyActive = isAudiblyActive,
                            panValue = channelPanMap[layer.index] ?: 0f,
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
                            onChangePan = { pan -> channelPanMap[layer.index] = pan.coerceIn(-1f, 1f) },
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
                            onLearnMidi = onStartMidiLearn
                        )
                    }
                }

                FullWidthPianoStrip(
                    baseMidi = (pianoOctave + 1) * 12,
                    pressedNotes = pressedNotes,
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.32f)
                )
            } else {
                val spacingDp = 4.dp
                val cols = shownCount.coerceAtMost(4)
                val availableWidth = screenWidth - (spacingDp * (cols - 1))
                val cardWidth = (availableWidth / cols.toFloat()).coerceIn(68.dp, 130.dp)
                val faderSectionHeight = screenHeight * 0.68f
                val faderHeight = (faderSectionHeight - 50.dp).coerceIn(52.dp, 150.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.70f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacingDp),
                    verticalAlignment = Alignment.Top
                ) {
                    visibleList.forEach { layer ->
                        val isSolo = soloChannelIdx == layer.index
                        val isAudiblyActive = layer.enabled && (soloChannelIdx == null || isSolo)
                        MontageChannelStrip(
                            layer = layer,
                            midiMap = midiMap,
                            cardWidth = cardWidth,
                            faderHeight = faderHeight,
                            canAddMoreFaders = shownCount < maxFaders,
                            isSolo = isSolo,
                            isAudiblyActive = isAudiblyActive,
                            panValue = channelPanMap[layer.index] ?: 0f,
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
                            onChangePan = { pan -> channelPanMap[layer.index] = pan.coerceIn(-1f, 1f) },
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
                            onLearnMidi = onStartMidiLearn
                        )
                    }
                }

                FullWidthPianoStrip(
                    baseMidi = (pianoOctave + 1) * 12,
                    pressedNotes = pressedNotes,
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.30f)
                )
            }
        }

        val activeAudioCh = audioModalChannelIdx
        if (activeAudioCh != null) {
            val targetLayer = layers.getOrNull(activeAudioCh) ?: LayerUiState(index = activeAudioCh)
            FaderAudioPlateModal(
                channelIndex = activeAudioCh,
                channelMuted = !targetLayer.enabled,
                channelSolo = soloChannelIdx == activeAudioCh,
                channelPan = channelPanMap[activeAudioCh] ?: 0f,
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
                onChangeChannelPan = { pan -> channelPanMap[activeAudioCh] = pan.coerceIn(-1f, 1f) },
                onOpenChannelConfig = { onOpenSlotConfig(activeAudioCh) },
                onDismiss = { audioModalChannelIdx = null }
            )
        }
    }
}
