package com.tmtimbres.app.ui.tabs

import android.os.SystemClock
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

private val ModalBg = Color(0xFF060A14)
private val ModalHeaderBg = Color(0xFF0B1120)
private val ModalCardBg = Color(0xFF0A101D)
private val ModalSelectedBg = Color(0xFF0E1B30)
private val ModalBorder = Color(0xFF1E2B42)
private val ModalCyan = Color(0xFF00E5FF)
private val ModalAmber = Color(0xFFFFB300)
private val ModalGreen = Color(0xFF00E676)
private val ModalText = Color(0xFFF1F5F9)
private val ModalMuted = Color(0xFF64748B)
private val ModalInk = Color(0xFF050811)

private val ModalShape = RoundedCornerShape(14.dp)
private val ModalChipShape = RoundedCornerShape(6.dp)
private val ModalItemShape = RoundedCornerShape(8.dp)

private const val DOUBLE_TAP_WINDOW_MS = 350L

@Composable
fun TimbreSelectorModal(
    channelIndex: Int,
    currentPresetIndex: Int,
    currentPresetName: String,
    currentSfLabel: String,
    options: List<TimbrePresetOption>,
    isImporting: Boolean = false,
    startInsideGroup: Boolean = false,
    onImportSf: () -> Unit,
    onPickSfFolder: () -> Unit,
    onRescanSfFolder: () -> Unit,
    onSelectPreset: (TimbrePresetOption) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingOption by remember(channelIndex, currentPresetIndex, currentPresetName, currentSfLabel) {
        mutableStateOf(
            options.firstOrNull {
                it.presetName == currentPresetName && it.sfLabel == currentSfLabel
            } ?: options.firstOrNull {
                it.presetIndex == currentPresetIndex && it.sfLabel == currentSfLabel
            }
        )
    }

    var selectedSfFilter by remember(channelIndex, currentSfLabel) {
        mutableStateOf<String?>(if (startInsideGroup && currentSfLabel.isNotBlank()) currentSfLabel else null)
    }

    var lastTapKey by remember { mutableStateOf<String?>(null) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }

    val sfGroups = remember(options) {
        options.map { it.sfLabel }
            .filter { it.isNotBlank() }
            .distinct()
    }

    val visibleOptions = remember(options, selectedSfFilter) {
        if (selectedSfFilter == null) {
            options
        } else {
            options.filter { it.sfLabel.equals(selectedSfFilter, ignoreCase = true) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.88f),
            shape = ModalShape,
            color = ModalBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, ModalCyan.copy(alpha = 0.7f), ModalShape)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ModalHeaderBg)
                        .border(0.8.dp, ModalBorder)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalCardBg)
                            .border(1.dp, ModalBorder, ModalChipShape)
                            .clickable {
                                if (selectedSfFilter != null) {
                                    selectedSfFilter = null
                                } else {
                                    onDismiss()
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "< VOLTAR",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalCardBg)
                            .border(1.dp, ModalBorder, ModalChipShape)
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "FECHAR",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalCyan)
                            .clickable {
                                pendingOption?.let { onSelectPreset(it) }
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "CONCLUIR",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalInk
                        )
                    }

                    Text(
                        text = "P${channelIndex + 1} · ${selectedSfFilter ?: "TIMBRES"} (${visibleOptions.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = ModalCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalCardBg)
                            .border(1.dp, ModalAmber, ModalChipShape)
                            .clickable(onClick = onRescanSfFolder)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "LER PASTA",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalAmber
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalGreen)
                            .clickable(onClick = onPickSfFolder)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "PASTA SF2",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalInk
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(ModalChipShape)
                            .background(ModalCardBg)
                            .border(1.dp, ModalCyan, ModalChipShape)
                            .clickable(onClick = onImportSf)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isImporting) "A IMPORTAR..." else "+ SF2",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = ModalCyan
                        )
                    }
                }

                if (sfGroups.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allSelected = selectedSfFilter == null
                        Box(
                            modifier = Modifier
                                .clip(ModalChipShape)
                                .background(if (allSelected) ModalCyan else ModalCardBg)
                                .border(1.dp, if (allSelected) ModalCyan else ModalBorder, ModalChipShape)
                                .clickable { selectedSfFilter = null }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "TODOS (${options.size})",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (allSelected) ModalInk else ModalText
                            )
                        }

                        sfGroups.forEach { groupName ->
                            val isSelected = selectedSfFilter.equals(groupName, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(ModalChipShape)
                                    .background(if (isSelected) ModalCyan else ModalCardBg)
                                    .border(1.dp, if (isSelected) ModalCyan else ModalBorder, ModalChipShape)
                                    .clickable {
                                        selectedSfFilter = if (isSelected) null else groupName
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = groupName,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isSelected) ModalInk else ModalText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (visibleOptions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum timbre carregado. Use PASTA SF2 ou + SF2.",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = ModalMuted
                        )
                    }
                } else {
                    val rows = visibleOptions.chunked(2)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = rows,
                            key = { pair ->
                                pair.joinToString("||") { "${it.sfLabel}:${it.presetIndex}:${it.presetName}" }
                            }
                        ) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { option ->
                                    val itemKey = "${option.sfLabel}|${option.presetIndex}|${option.presetName}"
                                    val isSelected = pendingOption?.let {
                                        it.sfLabel == option.sfLabel &&
                                            it.presetIndex == option.presetIndex &&
                                            it.presetName == option.presetName
                                    } ?: (
                                        currentSfLabel == option.sfLabel &&
                                            currentPresetName == option.presetName
                                        )

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(ModalItemShape)
                                            .background(if (isSelected) ModalSelectedBg else ModalCardBg)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) ModalCyan else ModalBorder,
                                                shape = ModalItemShape
                                            )
                                            .clickable {
                                                val now = SystemClock.elapsedRealtime()
                                                val isDoubleTap = lastTapKey == itemKey &&
                                                    (now - lastTapTimeMs) <= DOUBLE_TAP_WINDOW_MS

                                                lastTapKey = itemKey
                                                lastTapTimeMs = now
                                                pendingOption = option
                                                onSelectPreset(option)

                                                if (isDoubleTap) {
                                                    lastTapKey = null
                                                    lastTapTimeMs = 0L
                                                    onDismiss()
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = option.presetName,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (isSelected) ModalCyan else ModalText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = option.sfLabel,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = ModalMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
