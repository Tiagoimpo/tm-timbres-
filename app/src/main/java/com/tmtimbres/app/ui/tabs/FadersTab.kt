@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.tmtimbres.app.ui.tabs

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.ChunkyVerticalFader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

private val MontageBg = Color(0xFF050811)
private val MontageCard = Color(0xFF0D1322)
private val MontageCardActive = Color(0xFF101D34)
private val MontageWell = Color(0xFF070B14)
private val MontageBorder = Color(0xFF1E2B42)
private val MontageCyan = Color(0xFF00E5FF)
private val MontageCyanDim = Color(0xFF008394)
private val MontageAmber = Color(0xFFFFB300)
private val MontageGreen = Color(0xFF00E676)
private val MontageRed = Color(0xFFFF1744)
private val MontageMagenta = Color(0xFFE040FB)
private val MontageBlueGlow = Color(0xFF40C4FF)
private val MontageText = Color(0xFFF1F5F9)
private val MontageMuted = Color(0xFF64748B)
private val MontageInk = Color(0xFF050811)

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
)

private data class MappableTarget(
    val key: String,
    val title: String,
    val currentMapping: String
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

private fun formatPanLabel(pan: Float): String {
    val p = pan.coerceIn(-1f, 1f)
    if (abs(p) < 0.04f) return "C"
    val pct = (abs(p) * 100f).roundToInt()
    return if (p < 0f) "E$pct" else "D$pct"
}

private fun detectAutoCategory(presetName: String, sfLabel: String): String {
    val text = "${presetName.lowercase()} ${sfLabel.lowercase()}"
    val hasElectricPiano = listOf(
        "electric piano", "e.piano", "epiano", "dx7", "dx ", "dx-", "rhodes", "wurlitzer", "cp80", "stage piano"
    ).any { text.contains(it) }
    if (hasElectricPiano) return "PIANOS ELÉTRICOS"

    val hasPiano = listOf(
        "piano", "grand", "upright", "amber", "blugrand", "c7", "keyscape", "aevopianos"
    ).any { text.contains(it) }
    if (hasPiano) return "PIANOS"

    val hasStrings = listOf(
        "string", "strings", "violino", "violin", "cello", "viola", "choir", "orchestra"
    ).any { text.contains(it) }
    if (hasStrings) return "STRINGS"

    val hasPad = listOf(
        "pad", "cama", "shineonpad", "bellspad", "warm", "ambient", "atmosphere", "swirl"
    ).any { text.contains(it) }
    if (hasPad) return "PADS"

    return when {
        listOf("organ", "b3", "hammond", "nord", "worship", "keys", "clav", "synth", "lead", "arp", "brass").any { text.contains(it) } -> "ORGAN & KEYS"
        listOf("guitar", "violao", "violão", "ambguitar", "acoustic", "strat", "les paul", "clean", "overdrive").any { text.contains(it) } -> "GUITARRAS"
        listOf("bass", "baixo", "sub", "808", "slap", "fretless").any { text.contains(it) } -> "BAIXOS"
        listOf("drum", "bateria", "perc", "fx", "effect", "sfx").any { text.contains(it) } -> "FX & PERC"
        else -> "OUTROS"
    }
}

private fun cleanSingleTimbreTitle(option: TimbrePresetOption): String {
    val raw = option.presetName.ifBlank {
        option.sfLabel.substringAfterLast("/").substringBeforeLast(".")
    }
    return raw.substringBeforeLast(".").trim().ifBlank { "Timbre" }
}

private fun midiNoteLabel(note: Int): String {
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val safe = note.coerceIn(0, 127)
    return "${names[safe % 12]}${(safe / 12) - 1}"
}

@Composable
private fun QuickMapDialog(
    target: MappableTarget,
    onConfirmMap: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MontageCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, MontageAmber, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "MAPEAR CONTROLE MIDI",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageAmber
                )

                Text(
                    text = target.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MontageText
                )

                Text(
                    text = if (target.currentMapping.isNotBlank()) {
                        "Atual: ${target.currentMapping}"
                    } else {
                        "Sem mapeamento definido ainda"
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MontageCyan
                )

                Text(
                    text = "Toque em MAPEAR e mova um fader, knob ou botão no seu controlador.",
                    fontSize = 11.sp,
                    color = MontageMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MontageWell)
                            .border(1.dp, MontageBorder, RoundedCornerShape(7.dp))
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MontageAmber)
                            .clickable {
                                onDismiss()
                                onConfirmMap(target.key, target.title)
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MAPEAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageInk
                        )
                    }
                }
            }
        }
    }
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

    val groupedByCategory = remember(options) {
        val order = listOf(
            "PIANOS",
            "PIANOS ELÉTRICOS",
            "STRINGS",
            "PADS",
            "ORGAN & KEYS",
            "GUITARRAS",
            "BAIXOS",
            "FX & PERC",
            "OUTROS"
        )
        val rawMap = options.groupBy { opt ->
            detectAutoCategory(opt.presetName, opt.sfLabel)
        }
        val orderedMap = linkedMapOf<String, List<TimbrePresetOption>>()
        order.forEach { cat ->
            val list = rawMap[cat].orEmpty()
            if (list.isNotEmpty()) orderedMap[cat] = list
        }
        rawMap.forEach { (cat, list) ->
            if (!orderedMap.containsKey(cat) && list.isNotEmpty()) {
                orderedMap[cat] = list
            }
        }
        orderedMap
    }

    var viewingCategoriesRoot by remember(channelIndex, startInsideGroup) {
        mutableStateOf(!startInsideGroup)
    }

    var activeCategory by remember(channelIndex, currentPresetName, currentSfLabel, groupedByCategory) {
        mutableStateOf(
            detectAutoCategory(currentPresetName, currentSfLabel).takeIf { groupedByCategory.containsKey(it) }
                ?: groupedByCategory.keys.firstOrNull().orEmpty()
        )
    }

    val visibleCategories = remember(groupedByCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        groupedByCategory.mapNotNull { (categoryName, list) ->
            val matches = q.isEmpty() ||
                categoryName.lowercase().contains(q) ||
                list.any {
                    it.presetName.lowercase().contains(q) || it.sfLabel.lowercase().contains(q)
                }
            if (matches) categoryName to list else null
        }
    }

    val itemsInActiveCategory = remember(groupedByCategory, activeCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        groupedByCategory[activeCategory].orEmpty().filter { opt ->
            q.isEmpty() ||
                opt.presetName.lowercase().contains(q) ||
                opt.sfLabel.lowercase().contains(q)
        }
    }

    val categoryRows = remember(visibleCategories) {
        visibleCategories.chunked(4)
    }

    val presetRows = remember(itemsInActiveCategory) {
        itemsInActiveCategory.chunked(4)
    }

    Dialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.97f)
                .fillMaxHeight(0.94f),
            shape = RoundedCornerShape(12.dp),
            color = MontageBg,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, MontageBorder, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!viewingCategoriesRoot) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MontageCardActive)
                                .border(1.dp, MontageAmber, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isImporting) {
                                    viewingCategoriesRoot = true
                                    searchQuery = ""
                                }
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "< VOLTAR",
                                fontSize = 8.sp,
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
                            .border(1.dp, MontageCyan.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isImporting, onClick = onDismiss)
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "FECHAR",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageCyan)
                            .clickable(enabled = !isImporting) {
                                onSelectPreset(pendingOption)
                                onDismiss()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "CONCLUIR",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageInk
                        )
                    }

                    Text(
                        text = if (!viewingCategoriesRoot && activeCategory.isNotBlank()) {
                            "P${channelIndex + 1} · $activeCategory (${itemsInActiveCategory.size})"
                        } else {
                            "P${channelIndex + 1} · TIMBRES (${visibleCategories.size})"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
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
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "LER PASTA",
                                fontSize = 8.sp,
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
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "PASTA SF2",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageGreen
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MontageCardActive)
                            .border(1.dp, MontageCyan, RoundedCornerShape(6.dp))
                            .clickable(enabled = !isImporting) {
                                onImportSf?.invoke()
                            }
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "+ SF2",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        enabled = !isImporting,
                        singleLine = true,
                        placeholder = { Text("Buscar...", fontSize = 9.sp, color = MontageMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MontageText,
                            unfocusedTextColor = MontageText,
                            focusedBorderColor = MontageCyan,
                            unfocusedBorderColor = MontageBorder,
                            focusedContainerColor = MontageCard,
                            unfocusedContainerColor = MontageCard
                        ),
                        modifier = Modifier
                            .width(92.dp)
                            .height(35.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MontageCard)
                        .border(1.dp, MontageBorder, RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                text = "LENDO E ORGANIZANDO TIMBRES...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageAmber,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Separando automaticamente por tipo de som.",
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
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (viewingCategoriesRoot) {
                                if (categoryRows.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Nenhum timbre encontrado ainda.",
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
                                    categoryRows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            rowItems.forEach { (catName, catItems) ->
                                                val isActiveCat = catName == activeCategory
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isActiveCat) MontageCardActive else MontageWell)
                                                        .border(
                                                            width = if (isActiveCat) 1.5.dp else 1.dp,
                                                            color = if (isActiveCat) MontageCyan else MontageAmber.copy(alpha = 0.7f),
                                                            shape = RoundedCornerShape(6.dp)
                                                        )
                                                        .clickable {
                                                            activeCategory = catName
                                                            viewingCategoriesRoot = false
                                                            searchQuery = ""
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 9.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Text(
                                                        text = "$catName (${catItems.size})",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = if (isActiveCat) MontageCyan else MontageText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(4 - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (presetRows.isEmpty()) {
                                    Text(
                                        text = "Nenhum timbre nesta categoria.",
                                        fontSize = 12.sp,
                                        color = MontageMuted,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    presetRows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            rowItems.forEach { option ->
                                                val isChosen = option.presetIndex == pendingOption.presetIndex &&
                                                    option.sfLabel == pendingOption.sfLabel &&
                                                    option.presetName == pendingOption.presetName
                                                val singleName = cleanSingleTimbreTitle(option)
                                                Box(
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
                                                        .padding(horizontal = 7.dp, vertical = 8.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Text(
                                                        text = singleName,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isChosen) FontWeight.ExtraBold else FontWeight.Bold,
                                                        color = if (isChosen) MontageCyan else MontageText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(4 - rowItems.size) {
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
private fun ColorLedEncoderKnob(
    label: String,
    value01: Float,
    accentColor: Color,
    onChange01: (Float) -> Unit,
    onResetCenter: () -> Unit,
    onRequestMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .pointerInput(clamped) {
                    detectTapGestures(
                        onDoubleTap = { onResetCenter() },
                        onLongPress = { onRequestMap() }
                    )
                }
                .pointerInput(clamped) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount / 70f
                        onChange01((clamped + delta).coerceIn(0f, 1f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 2.6.dp.toPx()
                val pad = strokeW * 0.75f
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                val startAngle = 135f
                val sweepFull = 270f

                drawArc(
                    color = Color(0xFF1A2538),
                    startAngle = startAngle,
                    sweepAngle = sweepFull,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = sweepFull * clamped,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val radius = (size.minDimension * 0.30f)
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF334155), Color(0xFF0B101B)),
                        center = Offset(cx - 2f, cy - 2f),
                        radius = radius * 1.4f
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.75f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )

                val angleRad = ((startAngle + (sweepFull * clamped)) * PI / 180.0)
                val px = cx + (radius * 0.78f * cos(angleRad)).toFloat()
                val py = cy + (radius * 0.78f * sin(angleRad)).toFloat()
                drawLine(
                    color = MontageText,
                    start = Offset(cx, cy),
                    end = Offset(px, py),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Box(
            modifier = Modifier
                .width(12.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )

        Text(
            text = label,
            fontSize = 6.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = MontageMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = onRequestMap)
        )
    }
}

@Composable
private fun LiveTimbreWaveMeter(
    volume01: Float,
    isAudiblyActive: Boolean,
    isSoundingNow: Boolean,
    activeNoteCount: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val targetLevel = when {
        !isAudiblyActive -> 0f
        isSoundingNow -> (volume01.coerceIn(0f, 1f) * (0.78f + (activeNoteCount.coerceIn(1, 5) * 0.055f))).coerceIn(0.20f, 1f)
        else -> (volume01.coerceIn(0f, 1f) * 0.14f).coerceIn(0f, 0.14f)
    }

    val animatedLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = tween(durationMillis = if (isSoundingNow) 70 else 240),
        label = "vu_level"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSoundingNow) 380 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MontageWell)
            .border(
                width = 1.dp,
                color = if (isSoundingNow && isAudiblyActive) accentColor else MontageBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .padding(3.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val fillHeight = h * animatedLevel.coerceIn(0f, 1f)
            val topY = h - fillHeight

            if (fillHeight > 1f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MontageGreen.copy(alpha = 0.35f),
                            accentColor.copy(alpha = 0.28f),
                            MontageCyanDim.copy(alpha = 0.12f)
                        ),
                        startY = topY,
                        endY = h
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(w, fillHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            val segments = 12
            val segGap = 1.5.dp.toPx()
            val segH = ((h - segGap * (segments - 1)) / segments).coerceAtLeast(1.5.dp.toPx())
            val litCount = (animatedLevel * segments).roundToInt().coerceIn(0, segments)

            for (i in 0 until segments) {
                val segIdxFromBottom = segments - 1 - i
                val y = i * (segH + segGap)
                val isLit = segIdxFromBottom < litCount
                val segColor = when {
                    !isLit -> Color(0xFF141E2E)
                    segIdxFromBottom >= 10 -> MontageRed
                    segIdxFromBottom >= 7 -> MontageGreen
                    else -> accentColor
                }
                drawRoundRect(
                    color = segColor.copy(alpha = if (isLit) 0.72f else 0.45f),
                    topLeft = Offset(1.dp.toPx(), y),
                    size = Size((w - 2.dp.toPx()).coerceAtLeast(1f), segH),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }

            val centerX = w * 0.5f
            val amp = if (isSoundingNow && isAudiblyActive) {
                (w * 0.35f * volume01.coerceIn(0.25f, 1f))
            } else if (isAudiblyActive) {
                w * 0.08f
            } else {
                0f
            }

            val wavePath = Path()
            val steps = 28
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val y = t * h
                val envelope = sin(t * PI.toFloat())
                val primaryWave = sin((t * 10f) + phase)
                val harmonicWave = sin((t * 19f) - (phase * 1.6f)) * 0.35f
                val x = centerX + ((primaryWave + harmonicWave) * amp * envelope)
                if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }

            drawPath(
                path = wavePath,
                color = when {
                    !isAudiblyActive -> MontageMuted.copy(alpha = 0.35f)
                    isSoundingNow -> MontageGreen
                    else -> accentColor.copy(alpha = 0.70f)
                },
                style = Stroke(
                    width = if (isSoundingNow && isAudiblyActive) 1.9.dp.toPx() else 1.1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}

@Composable
private fun SlimMontageFader(
    value01: Float,
    active: Boolean,
    isSoundingNow: Boolean,
    activeNoteCount: Int,
    accentColor: Color,
    faderHeight: Dp,
    onActivateChannel: () -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onRequestMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value01.coerceIn(0f, 1f)
    val safeHeight = faderHeight.coerceIn(56.dp, 240.dp)
    val faderAccent = if (active) accentColor else MontageMuted

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(safeHeight),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChunkyVerticalFader(
            value = clamped,
            onValueChange = { newVal ->
                if (!active) onActivateChannel()
                onDraggingChange(true)
                onValueChange(newVal)
            },
            onDragEnd = {
                onDraggingChange(false)
                onValueChangeFinished()
            },
            accentColor = faderAccent,
            trackWidth = 12.dp,
            knobWidth = 40.dp,
            knobHeight = 20.dp,
            modifier = Modifier
                .width(50.dp)
                .fillMaxHeight()
                .combinedClickable(
                    onClick = {},
                    onLongClick = onRequestMap
                )
        )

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
                    color = MontageMuted
                )
            }
        }

        LiveTimbreWaveMeter(
            volume01 = clamped,
            isAudiblyActive = active,
            isSoundingNow = isSoundingNow,
            activeNoteCount = activeNoteCount,
            accentColor = accentColor,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .combinedClickable(
                    onClick = {},
                    onLongClick = onRequestMap
                )
        )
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
    var localVolume by remember(layer.index) { mutableFloatStateOf(layer.volume01) }
    var isDragging by remember(layer.index) { mutableStateOf(false) }
    var activeTopPanel by remember(layer.index) { mutableStateOf("NONE") }

    LaunchedEffect(layer.volume01, isDragging) {
        if (!isDragging) {
            localVolume = layer.volume01
        }
    }

    val channelAccent = remember(layer.index) {
        listOf(MontageCyan, MontageMagenta, MontageGreen, MontageAmber, MontageBlueGlow)[layer.index % 5]
    }

    val isEnabled = layer.enabled
    val presetDisplayName = layer.presetName.ifBlank {
        layer.sfLabel.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Sem Timbre" }
    }

    val chNum = layer.index + 1
    val volPct = (localVolume.coerceIn(0f, 1f) * 100f).roundToInt()
    val dbText = formatDb(localVolume)

    val volKey = "slot_${chNum}_vol"
    val panKey = "slot_${chNum}_pan"
    val toneKey = "slot_${chNum}_tone"
    val bassKey = "slot_${chNum}_bass"
    val midKey = "slot_${chNum}_mid"
    val trebleKey = "slot_${chNum}_treble"
    val reverbKey = "slot_${chNum}_reverb"
    val soloKey = "slot_${chNum}_solo"
    val muteKey = "slot_${chNum}_mute"
    val presetKey = "slot_${chNum}_preset"

    val panLabel = formatPanLabel(panValue)

    Column(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (isAudiblyActive) {
                        listOf(MontageCardActive, MontageCard)
                    } else {
                        listOf(MontageCard, MontageWell)
                    }
                )
            )
            .border(
                width = if (isSoundingNow && isAudiblyActive) 1.5.dp else if (isAudiblyActive || isSolo) 1.2.dp else 1.dp,
                color = when {
                    isSoundingNow && isAudiblyActive -> MontageGreen
                    isSolo -> MontageAmber
                    isAudiblyActive -> channelAccent.copy(alpha = 0.8f)
                    else -> MontageBorder
                },
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 5.dp),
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
                color = channelAccent
            )

            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MontageWell)
                        .border(0.7.dp, MontageCyan.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                        .clickable { onOpenAudioPlateForChannel(layer.index) }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "ÁUDIO",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (activeTopPanel == "CFG") MontageAmber else MontageWell)
                        .border(0.7.dp, MontageAmber, RoundedCornerShape(4.dp))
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
                        color = if (activeTopPanel == "CFG") MontageInk else MontageAmber
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(MontageWell)
                .border(0.7.dp, MontageBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 3.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorLedEncoderKnob(
                    label = "PAN:$panLabel",
                    value01 = ((panValue + 1f) * 0.5f).coerceIn(0f, 1f),
                    accentColor = MontageMagenta,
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
                    value01 = brightValue,
                    accentColor = channelAccent,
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

                ColorLedEncoderKnob(
                    label = "GRAVE",
                    value01 = bassValue,
                    accentColor = MontageGreen,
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
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorLedEncoderKnob(
                    label = "MÉDIO",
                    value01 = midValue,
                    accentColor = MontageAmber,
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

                ColorLedEncoderKnob(
                    label = "AGUDO",
                    value01 = trebleValue,
                    accentColor = MontageBlueGlow,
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
                    value01 = reverbValue,
                    accentColor = MontageGreen,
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(if (isAudiblyActive) MontageCardActive else MontageWell)
                .border(
                    width = if (isSoundingNow && isAudiblyActive) 1.2.dp else 0.9.dp,
                    color = if (isSoundingNow && isAudiblyActive) MontageGreen else channelAccent.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(6.dp)
                )
                .combinedClickable(
                    onClick = {
                        if (!isEnabled) onToggleEnabled(true)
                        onOpenTimbre(layer.index)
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
                        .background(if (isSoundingNow && isAudiblyActive) MontageGreen else channelAccent)
                )
                Text(
                    text = presetDisplayName,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isAudiblyActive) MontageText else MontageMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val innerAreaHeight = (faderHeight - 28.dp).coerceIn(56.dp, 210.dp)

        if (activeTopPanel == "CFG") {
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
                        .border(0.9.dp, MontageCyan, RoundedCornerShape(5.dp))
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
                        color = MontageCyan,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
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
                        color = MontageText,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageAmber, RoundedCornerShape(5.dp))
                        .clickable {
                            activeTopPanel = "NONE"
                            onRequestMapTarget(
                                MappableTarget(
                                    key = volKey,
                                    title = "Volume Fader P$chNum",
                                    currentMapping = midiMap[volKey].orEmpty()
                                )
                            )
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "3. MAPEAR (${midiMap[volKey]?.takeIf { it.isNotBlank() } ?: "MIDI"})",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageAmber,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MontageWell)
                        .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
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
                        color = MontageText,
                        maxLines = 1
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
                            color = MontageGreen,
                            maxLines = 1
                        )
                    }
                }
            }
        } else {
            SlimMontageFader(
                value01 = localVolume,
                active = isAudiblyActive,
                isSoundingNow = isSoundingNow,
                activeNoteCount = activeNoteCount,
                accentColor = channelAccent,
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
                onValueChangeFinished = onSaveVolume,
                onRequestMap = {
                    onRequestMapTarget(
                        MappableTarget(
                            key = volKey,
                            title = "Volume Fader P$chNum",
                            currentMapping = midiMap[volKey].orEmpty()
                        )
                    )
                }
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSolo) MontageAmber.copy(alpha = 0.22f) else MontageWell)
                    .border(0.8.dp, if (isSolo) MontageAmber else MontageBorder, RoundedCornerShape(4.dp))
                    .combinedClickable(
                        onClick = onToggleSolo,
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
                    Text(
                        text = if (isSolo) "SOLO ON" else "SOLO",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isSolo) MontageAmber else MontageText,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSolo) MontageAmber else MontageGreen.copy(alpha = 0.75f))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (!isEnabled) MontageRed.copy(alpha = 0.24f) else MontageWell)
                    .border(0.8.dp, if (!isEnabled) MontageRed else MontageBorder, RoundedCornerShape(4.dp))
                    .combinedClickable(
                        onClick = { onToggleEnabled(!isEnabled) },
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
                    Text(
                        text = if (!isEnabled) "MUTE ON" else "MUTE",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (!isEnabled) MontageRed else MontageText,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (!isEnabled) MontageRed else MontageMagenta.copy(alpha = 0.8f))
                    )
                }
            }
        }

        Text(
            text = "$volPct% · $dbText",
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = if (isSoundingNow && isAudiblyActive) MontageGreen else channelAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = {
                    onRequestMapTarget(
                        MappableTarget(
                            key = volKey,
                            title = "Volume Fader P$chNum",
                            currentMapping = midiMap[volKey].orEmpty()
                        )
                    )
                }
            )
        )
    }
}

@Composable
private fun FuturisticVerticalPianoStrip(
    baseMidi: Int,
    pressedNotes: List<Int>,
    sustain: Boolean,
    onToggleSustain: (() -> Unit)?,
    onOctaveChange: (Int) -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16)
    val blackSpecs = listOf(
        0 to 1,
        1 to 3,
        3 to 6,
        4 to 8,
        5 to 10,
        7 to 13,
        8 to 15
    )
    var lastNoteText by remember { mutableStateOf("--") }
    val currentOctave = (baseMidi / 12) - 1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A1120), Color(0xFF050811))
                )
            )
            .border(1.2.dp, MontageCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MontageCardActive)
                        .border(0.8.dp, MontageCyan, RoundedCornerShape(4.dp))
                        .clickable { onOctaveChange((baseMidi - 12).coerceAtLeast(12)) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "OCT -",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )
                }

                Text(
                    text = "C$currentOctave",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageText
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MontageCardActive)
                        .border(0.8.dp, MontageCyan, RoundedCornerShape(4.dp))
                        .clickable { onOctaveChange((baseMidi + 12).coerceAtMost(96)) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "OCT +",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MontageCyan
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NOTA: $lastNoteText",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageGreen
                )

                if (onToggleSustain != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sustain) MontageAmber else MontageCardActive)
                            .border(0.8.dp, MontageAmber, RoundedCornerShape(4.dp))
                            .clickable(onClick = onToggleSustain)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (sustain) "SUS ON" else "SUS",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (sustain) MontageInk else MontageAmber
                        )
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MontageWell)
                .border(0.8.dp, MontageBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            val whiteWidth = maxWidth / whiteOffsets.size
            val blackWidth = whiteWidth * 0.62f
            val blackHeight = maxHeight * 0.60f

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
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
                                    Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1)))
                                }
                            )
                            .border(
                                width = if (isPressed) 1.4.dp else 0.9.dp,
                                color = if (isPressed) MontageCyan else Color(0xFF64748B),
                                shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                            )
                            .pointerInput(note) {
                                detectTapGestures(
                                    onPress = {
                                        lastNoteText = midiNoteLabel(note)
                                        onPressNote(note, 0.92f)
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
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isPressed) MontageInk else Color(0xFF0F172A)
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
                        .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                        .background(
                            if (isPressed) {
                                Brush.verticalGradient(listOf(MontageAmber, Color(0xFFB45309)))
                            } else {
                                Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF050811)))
                            }
                        )
                        .border(
                            width = if (isPressed) 1.3.dp else 0.9.dp,
                            color = if (isPressed) MontageAmber else MontageCyan.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                        )
                        .pointerInput(note) {
                            detectTapGestures(
                                onPress = {
                                    lastNoteText = midiNoteLabel(note)
                                    onPressNote(note, 0.94f)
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
    val shownCount = visibleFaders.coerceIn(1, maxFaders)
    val visibleList = layers.take(shownCount)
    var pianoBaseMidi by remember { mutableIntStateOf(48) }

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
                val cardWidth = ((screenWidth - 12.dp) / 2f).coerceIn(136.dp, 210.dp)
                val faderHeight = (screenHeight * 0.24f).coerceIn(88.dp, 185.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.66f)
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

                FuturisticVerticalPianoStrip(
                    baseMidi = pianoBaseMidi,
                    pressedNotes = pressedNotes,
                    sustain = sustain,
                    onToggleSustain = onToggleSustain,
                    onOctaveChange = { pianoBaseMidi = it },
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.34f)
                )
            } else {
                val spacingDp = 6.dp
                val cols = shownCount.coerceAtMost(3)
                val availableWidth = screenWidth - (spacingDp * (cols - 1))
                val cardWidth = (availableWidth / cols.toFloat()).coerceIn(132.dp, 220.dp)
                val faderHeight = (screenHeight * 0.24f).coerceIn(72.dp, 165.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.68f)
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

                FuturisticVerticalPianoStrip(
                    baseMidi = pianoBaseMidi,
                    pressedNotes = pressedNotes,
                    sustain = sustain,
                    onToggleSustain = onToggleSustain,
                    onOctaveChange = { pianoBaseMidi = it },
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.32f)
                )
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
