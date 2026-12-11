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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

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
    if (abs(p) < 0.04f) return "C"
    val pct = (abs(p) * 100f).roundToInt()
    return if (p < 0f) "E$pct" else "D$pct"
}

private fun detectAutoCategory(presetName: String, sfLabel: String): String {
    val text = "${presetName.lowercase()} ${sfLabel.lowercase()}"
    return when {
        listOf("pad", "cama", "shineonpad", "bellspad", "warm", "ambient", "atmosphere", "swirl").any { text.contains(it) } -> "PADS"
        listOf("piano", "grand", "upright", "amber", "blugrand", "c7", "keyscape", "aevopianos", "rhodes", "epiano", "e.piano").any { text.contains(it) } -> "PIANOS"
        listOf("organ", "b3", "hammond", "nord", "worship", "keys", "clav", "synth", "lead", "arp", "brass").any { text.contains(it) } -> "ORGAN & KEYS"
        listOf("guitar", "violao", "violão", "ambguitar", "acoustic", "strat", "les paul", "clean", "overdrive").any { text.contains(it) } -> "GUITARRAS"
        listOf("string", "strings", "violino", "cello", "choir", "orchestra").any { text.contains(it) } -> "STRINGS & CHOIR"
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
            "PADS",
            "PIANOS",
            "ORGAN & KEYS",
            "GUITARRAS",
            "STRINGS & CHOIR",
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
                                text = "< PASTAS",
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
                            "P${channelIndex + 1} · CATEGORIAS (${visibleCategories.size})"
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
                                text = "Separando automaticamente por categoria.",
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
                                                            color = if (isActiveCat) MontageCyan else MontageAmber.copy(alpha = 0.65f),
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
                                                        text = "📁 $catName (${catItems.size})",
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
private fun LiveTimbreWaveMeter(
    volume01: Float,
    isAudiblyActive: Boolean,
    isSoundingNow: Boolean,
    activeNoteCount: Int,
    modifier: Modifier = Modifier
) {
    val targetLevel = when {
        !isAudiblyActive -> 0f
        isSoundingNow -> (volume01.coerceIn(0f, 1f) * (0.78f + (activeNoteCount.coerceIn(1, 5) * 0.055f))).coerceIn(0.18f, 1f)
        else -> (volume01.coerceIn(0f, 1f) * 0.14f).coerceIn(0f, 0.14f)
    }

    val animatedLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = tween(durationMillis = if (isSoundingNow) 75 else 240),
        label = "vu_level"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSoundingNow) 420 else 1800, easing = LinearEasing),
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
                color = if (isSoundingNow && isAudiblyActive) MontageCyan else MontageBorder,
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
                            MontageGreen.copy(alpha = 0.32f),
                            MontageCyan.copy(alpha = 0.24f),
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
                    segIdxFromBottom >= 10 -> MontageAmber
                    segIdxFromBottom >= 7 -> MontageGreen
                    else -> MontageCyan
                }
                drawRoundRect(
                    color = segColor.copy(alpha = if (isLit) 0.55f else 0.45f),
                    topLeft = Offset(1.dp.toPx(), y),
                    size = Size((w - 2.dp.toPx()).coerceAtLeast(1f), segH),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }

            val centerX = w * 0.5f
            val amp = if (isSoundingNow && isAudiblyActive) {
                (w * 0.34f * volume01.coerceIn(0.25f, 1f))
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
                    isSoundingNow -> MontageCyan
                    else -> MontageCyanDim.copy(alpha = 0.65f)
                },
                style = Stroke(
                    width = if (isSoundingNow && isAudiblyActive) 1.8.dp.toPx() else 1.1.dp.toPx(),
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
    val safeHeight = faderHeight.coerceIn(54.dp, 210.dp)
    val thumbHeightDp = 18.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    fun updateFromY(y: Float) {
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val normalized = 1f - ((y - thumbHeightPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange(normalized)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(safeHeight),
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
                Text(
                    text = mark,
                    fontSize = 6.5.sp,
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
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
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
    var activeTopPanel by remember(layer.index) { mutableStateOf("NONE") }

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
                width = if (isSoundingNow && isAudiblyActive) 1.5.dp else if (isAudiblyActive || isSolo) 1.1.dp else 1.dp,
                color = when {
                    isSoundingNow && isAudiblyActive -> MontageCyan
                    isSolo -> MontageAmber
                    isAudiblyActive -> MontageCyan.copy(alpha = 0.7f)
                    else -> MontageBorder
                },
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // CAMADA SUPERIOR 1: Canal + Atalhos de Configurações
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "P$chNum",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (isAudiblyActive) MontageCyan else MontageText
            )

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (activeTopPanel == "CFG") MontageAmber else MontageWell)
                        .border(0.8.dp, MontageAmber, RoundedCornerShape(4.dp))
                        .clickable {
                            activeTopPanel = if (activeTopPanel == "CFG") "NONE" else "CFG"
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (activeTopPanel == "CFG") MontageInk else MontageAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (activeTopPanel == "MIX") MontageCyan else MontageWell)
                        .border(0.8.dp, MontageCyan, RoundedCornerShape(4.dp))
                        .clickable {
                            activeTopPanel = if (activeTopPanel == "MIX") "NONE" else "MIX"
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "MIX",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (activeTopPanel == "MIX") MontageInk else MontageCyan
                    )
                }
            }
        }

        // CAMADA SUPERIOR 2: Linha rápida de status/configuração (ÁUDIO / MUTE / SOLO / PAN)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MontageWell)
                    .border(0.7.dp, MontageCyan.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                    .clickable { onOpenAudioPlateForChannel(layer.index) }
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ÁUDIO",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MontageCyan,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (!isEnabled) MontageRed else MontageWell)
                    .border(0.7.dp, if (!isEnabled) MontageRed else MontageBorder, RoundedCornerShape(4.dp))
                    .clickable { onToggleEnabled(!isEnabled) }
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (!isEnabled) "M:ON" else "MUTE",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (!isEnabled) MontageText else MontageRed,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSolo) MontageAmber else MontageWell)
                    .border(0.7.dp, MontageAmber, RoundedCornerShape(4.dp))
                    .clickable(onClick = onToggleSolo)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isSolo) "S:ON" else "SOLO",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (isSolo) MontageInk else MontageAmber,
                    maxLines = 1
                )
            }
        }

        // CAMADA LOGO ACIMA DO FADER: Nome do timbre que está rodando
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(if (isAudiblyActive) MontageWell else MontageBg)
                .border(
                    width = if (isSoundingNow && isAudiblyActive) 1.2.dp else 0.9.dp,
                    color = if (isSoundingNow && isAudiblyActive) MontageGreen else if (isAudiblyActive) MontageCyan else MontageBorder,
                    shape = RoundedCornerShape(6.dp)
                )
                .clickable {
                    if (!isEnabled) onToggleEnabled(true)
                    onOpenTimbre(layer.index)
                }
                .padding(horizontal = 5.dp, vertical = 4.dp)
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
                        .background(
                            when {
                                isSoundingNow && isAudiblyActive -> MontageGreen
                                isSolo -> MontageAmber
                                isAudiblyActive -> MontageCyan
                                else -> MontageMuted
                            }
                        )
                )
                Text(
                    text = presetDisplayName,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isAudiblyActive) MontageCyan else MontageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val innerAreaHeight = (faderHeight - 16.dp).coerceIn(50.dp, 185.dp)

        // CORPO DO FADER: Configurações expandidas OU Fader de Volume + Ondas do Timbre
        when (activeTopPanel) {
            "CFG" -> {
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
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "1. TROCAR TIMBRE",
                            fontSize = 7.5.sp,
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
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "2. OITAVA / FAIXA",
                            fontSize = 7.5.sp,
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
                            .border(0.8.dp, MontageBorder, RoundedCornerShape(5.dp))
                            .clickable {
                                activeTopPanel = "NONE"
                                onLearnMidi(volKey, "Volume P$chNum")
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "3. MIDI ($ccTag)",
                            fontSize = 7.5.sp,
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
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "4. IMPORTAR .SF2",
                            fontSize = 7.5.sp,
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
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "5. + FADER",
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MontageGreen,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            "MIX" -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(innerAreaHeight)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MontageWell)
                        .border(1.dp, MontageCyan.copy(alpha = 0.75f), RoundedCornerShape(7.dp))
                        .padding(5.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PAN · $panLabel",
                        fontSize = 7.5.sp,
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

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MontageCardActive)
                            .border(0.8.dp, MontageCyan, RoundedCornerShape(4.dp))
                            .clickable {
                                activeTopPanel = "NONE"
                                onOpenAudioPlateForChannel(layer.index)
                            }
                            .padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PLACA / BUFFER",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MontageCyan
                        )
                    }
                }
            }

            else -> {
                SlimMontageFader(
                    value01 = localVolume,
                    active = isAudiblyActive,
                    isSoundingNow = isSoundingNow,
                    activeNoteCount = activeNoteCount,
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
        }

        // RODAPÉ DO CANAL: Volume % + dB + Pan atual
        Text(
            text = "$volPct% · $dbText · $panLabel",
            fontSize = 6.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = if (isSoundingNow && isAudiblyActive) MontageGreen else if (isAudiblyActive) MontageCyan else MontageMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
            if (isPortrait) {
                val topAreaHeight = screenHeight * 0.62f
                val faderHeight = (topAreaHeight - 92.dp).coerceIn(60.dp, 165.dp)
                val cardWidth = ((screenWidth - 12.dp) / 4f).coerceIn(84.dp, 118.dp)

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
                        val isAudiblyActive = layer.enabled && !muted && (soloChannelIdx == null || isSolo)
                        val matchingNotes = pressedNotes.count { n -> n in layer.minKey..layer.maxKey }
                        val isSoundingNow = isAudiblyActive && matchingNotes > 0 && layer.volume01 > 0.01f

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
                val cardWidth = (availableWidth / cols.toFloat()).coerceIn(72.dp, 136.dp)
                val faderSectionHeight = screenHeight * 0.68f
                val faderHeight = (faderSectionHeight - 58.dp).coerceIn(54.dp, 150.dp)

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
                        val isAudiblyActive = layer.enabled && !muted && (soloChannelIdx == null || isSolo)
                        val matchingNotes = pressedNotes.count { n -> n in layer.minKey..layer.maxKey }
                        val isSoundingNow = isAudiblyActive && matchingNotes > 0 && layer.volume01 > 0.01f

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
