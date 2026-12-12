@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val ModalBg = Color(0xFF060A14)
private val ModalCardUnselected = Color(0xFF0A0F1C)
private val ModalCardSelected = Color(0xFF0B291A)
private val ModalWell = Color(0xFF050811)
private val ModalBorder = Color(0xFF1A253A)
private val ModalCyan = Color(0xFF00E5FF)
private val ModalAmber = Color(0xFFFFB300)
private val ModalGreen = Color(0xFF00E676)
private val ModalText = Color(0xFFF1F5F9)
private val ModalMuted = Color(0xFF8A99B3)
private val ModalInk = Color(0xFF04070D)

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
    isImporting: Boolean = false,
    startInsideGroup: Boolean = false,
    onImportSf: () -> Unit,
    onPickSfFolder: () -> Unit = {},
    onRescanSfFolder: () -> Unit = {},
    onSelectPreset: (TimbrePresetOption) -> Unit,
    onDoubleSelectPreset: (TimbrePresetOption) -> Unit = { opt ->
        onSelectPreset(opt)
    },
    onDeletePreset: (TimbrePresetOption) -> Unit = {},
    onPreviewPresetNote: ((TimbrePresetOption) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val chNum = channelIndex + 1
    var selectedSfFilter by remember { mutableStateOf<String?>(null) }

    val sfFiles = remember(options) {
        options.map { it.sfLabel }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
    }

    val presetCountBySf = remember(options) {
        options.groupBy { it.sfLabel }.mapValues { it.value.size }
    }

    val visibleOptions = remember(options, selectedSfFilter, startInsideGroup, currentSfLabel) {
        when {
            selectedSfFilter != null -> {
                options.filter { it.sfLabel.equals(selectedSfFilter, ignoreCase = true) }
            }
            startInsideGroup && currentSfLabel.isNotBlank() -> {
                options.filter { it.sfLabel.equals(currentSfLabel, ignoreCase = true) }
            }
            else -> options
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ModalBg)
                .border(1.2.dp, ModalCyan.copy(alpha = 0.55f))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ModalWell)
                        .border(1.dp, ModalBorder, RoundedCornerShape(6.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "FECHAR",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = ModalText
                    )
                }

                Text(
                    text = "P$chNum · TIMBRES (${visibleOptions.size})",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = ModalCyan
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ModalGreen)
                        .clickable(onClick = onImportSf)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "+SF2",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = ModalInk
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allSelected = selectedSfFilter == null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (allSelected) ModalGreen else ModalWell)
                        .border(
                            1.dp,
                            if (allSelected) ModalGreen else ModalBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { selectedSfFilter = null }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "TODOS (${options.size})",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (allSelected) ModalInk else ModalText
                    )
                }

                sfFiles.forEach { fileLabel ->
                    val isFilterActive = selectedSfFilter.equals(fileLabel, ignoreCase = true)
                    val innerCount = presetCountBySf[fileLabel] ?: 1
                    val labelText = if (innerCount > 1) "$fileLabel ($innerCount)" else fileLabel

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isFilterActive) ModalGreen else ModalWell)
                            .border(
                                1.dp,
                                if (isFilterActive) ModalGreen else ModalBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                selectedSfFilter = if (isFilterActive) null else fileLabel
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = labelText,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isFilterActive) ModalInk else ModalText,
                            maxLines = 1
                        )
                    }
                }
            }

            if (isImporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ModalWell),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Baixando e salvando no app...",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = ModalAmber
                    )
                }
            } else if (visibleOptions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ModalWell),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Toque em +SF2 para baixar e salvar seus timbres no app.",
                        fontSize = 10.sp,
                        color = ModalMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val rowTriples = visibleOptions.chunked(3)
                    items(rowTriples) { triple ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            triple.forEach { option ->
                                val isSelected = option.sfLabel.equals(currentSfLabel, ignoreCase = true) &&
                                    (
                                        option.presetName.equals(currentPresetName, ignoreCase = true) ||
                                            (currentPresetName.isBlank() && option.presetIndex == currentPresetIndex)
                                        )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(35.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) ModalCardSelected else ModalCardUnselected)
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.8.dp,
                                            color = if (isSelected) ModalGreen else ModalBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                onSelectPreset(option)
                                                onPreviewPresetNote?.invoke(option)
                                            },
                                            onDoubleClick = {
                                                onDoubleSelectPreset(option)
                                            },
                                            onLongClick = {
                                                onDeletePreset(option)
                                            }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = option.presetName,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) ModalGreen else ModalText,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat(3 - triple.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "1 clique: roda na hora · 2 cliques: abre/volta · Segurar: apagar",
                    fontSize = 7.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ModalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
