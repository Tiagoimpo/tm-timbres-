package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState

private val PianoBg = Color(0xFF04070C)
private val PianoCard = Color(0xFF0D1420)
private val PianoWell = Color(0xFF080D15)
private val PianoBorder = Color(0xFF1E2B3D)
private val PianoCyan = Color(0xFF00E5FF)
private val PianoAmber = Color(0xFFFFB300)
private val PianoRed = Color(0xFFFF1744)
private val PianoText = Color(0xFFE2E8F0)
private val PianoMuted = Color(0xFF64748B)

private fun noteLabel(midi: Int): String {
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val oct = (midi / 12) - 1
    return "${names[(midi % 12).coerceIn(0, 11)]}$oct"
}

@Composable
fun PianoTab(
    layers: List<LayerUiState>,
    baseOctave: Int,
    sustainOn: Boolean,
    onOctaveChange: (Int) -> Unit,
    onToggleSustain: () -> Unit,
    onPanic: () -> Unit,
    onToggleLayer: (Int, Boolean) -> Unit,
    onOpenTimbresForSlot: (Int) -> Unit,
    onImportSf: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val slotCount = 4
    val visibleLayers = remember(layers) {
        (0 until slotCount).map { idx ->
            layers.getOrNull(idx) ?: LayerUiState(index = idx, enabled = false, presetIndex = -1)
        }
    }

    var activeSlotIndex by remember { mutableStateOf(0) }
    var showExtrasMenu by remember { mutableStateOf(false) }
    val activeLayersCount = visibleLayers.count { it.enabled }
    val pressedNotes = remember { mutableStateListOf<Int>() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PianoBg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra superior limpa: oitava, sustain, panic e menu discreto com funções secundárias
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(PianoCard)
                .border(1.dp, PianoBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(PianoWell)
                    .border(1.dp, PianoBorder, RoundedCornerShape(6.dp))
                    .clickable { onOctaveChange((baseOctave - 1).coerceIn(1, 6)) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("-Oit", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PianoText)
            }

            Text(
                text = "OIT $baseOctave",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = PianoAmber,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(PianoWell)
                    .border(1.dp, PianoBorder, RoundedCornerShape(6.dp))
                    .clickable { onOctaveChange((baseOctave + 1).coerceIn(1, 6)) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("+Oit", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PianoText)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sustainOn) PianoAmber else PianoWell)
                    .border(
                        1.dp,
                        if (sustainOn) PianoAmber else PianoBorder,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleSustain)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (sustainOn) "SUSTAIN ON" else "SUSTAIN OFF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (sustainOn) Color.Black else PianoText
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Funções secundárias escondidas num menu para manter a tela limpa sem perder nada
            Box {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(PianoWell)
                        .border(1.dp, PianoBorder, RoundedCornerShape(6.dp))
                        .clickable { showExtrasMenu = true }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Mais",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PianoMuted
                    )
                }

                DropdownMenu(
                    expanded = showExtrasMenu,
                    onDismissRequest = { showExtrasMenu = false },
                    modifier = Modifier
                        .background(PianoCard)
                        .border(1.dp, PianoBorder, RoundedCornerShape(8.dp))
                ) {
                    DropdownMenuItem(
                        text = { Text("Importar SoundFont (.sf2)", fontSize = 12.sp, color = PianoCyan) },
                        onClick = {
                            showExtrasMenu = false
                            onImportSf()
                        },
                        colors = MenuDefaults.itemColors()
                    )
                    DropdownMenuItem(
                        text = { Text("Abrir Lista de Timbres", fontSize = 12.sp, color = PianoText) },
                        onClick = {
                            showExtrasMenu = false
                            onOpenTimbresForSlot(activeSlotIndex)
                        },
                        colors = MenuDefaults.itemColors()
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(PianoRed)
                    .clickable(onClick = onPanic)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "PANIC",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }

        // Faixa de instrumentos: clicar no nome liga/desliga na hora; botões diretos para Timbres e Importar SF2
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visibleLayers.forEachIndexed { idx, layer ->
                val isSelectedSlot = idx == activeSlotIndex
                val title = layer.presetName.ifBlank {
                    layer.sfLabel.ifBlank { "C${idx + 1}: Timbre" }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                layer.enabled -> Color(0xFF0A2438)
                                isSelectedSlot -> PianoCard
                                else -> PianoWell
                            }
                        )
                        .border(
                            width = if (layer.enabled || isSelectedSlot) 1.5.dp else 1.dp,
                            color = when {
                                layer.enabled -> PianoCyan
                                isSelectedSlot -> PianoAmber.copy(alpha = 0.7f)
                                else -> PianoBorder
                            },
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            activeSlotIndex = idx
                            onToggleLayer(idx, !layer.enabled)
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (layer.enabled) "● $title" else title,
                        fontSize = 11.sp,
                        fontWeight = if (layer.enabled) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (layer.enabled) PianoCyan else PianoText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PianoCard)
                    .border(1.dp, PianoCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable { onOpenTimbresForSlot(activeSlotIndex) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Timbres",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PianoCyan
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PianoAmber)
                    .clickable(onClick = onImportSf)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "+ Importar",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }
        }

        // Linha discreta de status
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Camadas: $activeLayersCount/$slotCount",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = PianoMuted
            )
            Text(
                text = if (pressedNotes.isEmpty()) {
                    "Notas: —"
                } else {
                    "Notas: ${pressedNotes.takeLast(4).joinToString(" ") { noteLabel(it) }}"
                },
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = PianoMuted
            )
        }

        // Teclado principal
        val startMidi = (baseOctave + 1) * 12
        val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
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
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF07090D))
                .border(1.dp, PianoBorder, RoundedCornerShape(10.dp))
                .padding(3.dp)
        ) {
            val whiteWidth = maxWidth / whiteOffsets.size
            val blackWidth = whiteWidth * 0.60f
            val blackHeight = maxHeight * 0.58f

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                whiteOffsets.forEach { offset ->
                    val midi = (startMidi + offset).coerceIn(0, 127)
                    val isDown = pressedNotes.contains(midi)
                    val isC = (midi % 12) == 0

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp))
                            .background(if (isDown) PianoAmber else Color(0xFFF3F5F8))
                            .border(
                                1.dp,
                                if (isDown) Color(0xFFFF8F00) else Color(0xFFCBD5E1),
                                RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)
                            )
                            .clickable {
                                if (isDown) {
                                    pressedNotes.remove(midi)
                                    onReleaseNote(midi)
                                } else {
                                    pressedNotes.add(midi)
                                    onPressNote(midi, 0.88f)
                                }
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Text(
                            text = noteLabel(midi),
                            fontSize = 10.sp,
                            fontWeight = if (isC) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isC) Color(0xFF0284C7) else Color(0xFF334155),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
            }

            blackSpecs.forEach { (wIdx, bOffset) ->
                val midi = (startMidi + bOffset).coerceIn(0, 127)
                val isDown = pressedNotes.contains(midi)
                val leftOffset = (whiteWidth * (wIdx + 1)) - (blackWidth / 2f)

                Box(
                    modifier = Modifier
                        .offset(x = leftOffset, y = 0.dp)
                        .width(blackWidth)
                        .height(blackHeight)
                        .zIndex(3f)
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(if (isDown) Color(0xFFFF9800) else Color(0xFF141820))
                        .border(
                            1.dp,
                            if (isDown) Color(0xFFFFE082) else Color(0xFF2D3748),
                            RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                        )
                        .clickable {
                            if (isDown) {
                                pressedNotes.remove(midi)
                                onReleaseNote(midi)
                            } else {
                                pressedNotes.add(midi)
                                onPressNote(midi, 0.90f)
                            }
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Text(
                        text = noteLabel(midi),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDown) Color.Black else Color(0xFFCBD5E1),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        }
    }
}
