package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val StageCard = Color(0xFF0D1322)
private val StageWell = Color(0xFF070B14)
private val StageBorder = Color(0xFF1E2B42)
private val StageCyan = Color(0xFF00E5FF)
private val StageAmber = Color(0xFFFFB300)
private val StageGreen = Color(0xFF00E676)
private val StageMagenta = Color(0xFFE040FB)
private val StageText = Color(0xFFF1F5F9)
private val StageInk = Color(0xFF050811)

private val NOTE_NAMES_PT = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun noteNamePt(note: Int): String {
    val safe = note.coerceIn(0, 127)
    return "${NOTE_NAMES_PT[safe % 12]}${(safe / 12) - 1}"
}

private fun build49KeyWhiteOffsets(): List<Int> {
    val offsets = ArrayList<Int>(29)
    for (oct in 0 until 4) {
        val base = oct * 12
        offsets.add(base + 0)  // C
        offsets.add(base + 2)  // D
        offsets.add(base + 4)  // E
        offsets.add(base + 5)  // F
        offsets.add(base + 7)  // G
        offsets.add(base + 9)  // A
        offsets.add(base + 11) // B
    }
    offsets.add(48) // C final (49.ª tecla: 0..48 semitons)
    return offsets
}

private fun build49KeyBlackSpecs(): List<Pair<Int, Int>> {
    val specs = ArrayList<Pair<Int, Int>>(20)
    for (oct in 0 until 4) {
        val whiteBase = oct * 7
        val semiBase = oct * 12
        specs.add((whiteBase + 0) to (semiBase + 1))  // C#
        specs.add((whiteBase + 1) to (semiBase + 3))  // D#
        specs.add((whiteBase + 3) to (semiBase + 6))  // F#
        specs.add((whiteBase + 4) to (semiBase + 8))  // G#
        specs.add((whiteBase + 5) to (semiBase + 10)) // A#
    }
    return specs
}

@Composable
private fun PianoOctaveDeck(
    deckIndex: Int,
    baseMidi: Int,
    whiteOffsets: List<Int>,
    blackSpecs: List<Pair<Int, Int>>,
    whiteKeyAccents: List<Color>,
    whiteKeyWidth: Dp,
    pressedNotes: List<Int>,
    activeNoteLabel: String,
    onChangeBaseMidi: (Int) -> Unit,
    onNoteDown: (Int) -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val deckAccent = listOf(StageCyan, StageGreen, StageMagenta)[deckIndex % 3]
    val keySpacing = 3.dp
    val whiteCount = whiteOffsets.size.coerceAtLeast(1)
    val totalWhiteWidth = (whiteKeyWidth * whiteCount) + (keySpacing * (whiteCount - 1).coerceAtLeast(0))
    val endNote = (baseMidi + 48).coerceAtMost(127)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StageCard)
            .border(1.dp, deckAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "P${deckIndex + 1}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = deckAccent
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StageWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi - 12).coerceAtLeast(0)) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "OCT -",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = deckAccent
                    )
                }

                Text(
                    text = "${noteNamePt(baseMidi)}–${noteNamePt(endNote)} (49)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = StageText
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StageWell)
                        .border(1.dp, deckAccent, RoundedCornerShape(6.dp))
                        .clickable { onChangeBaseMidi((baseMidi + 12).coerceAtMost(79)) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "OCT +",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = deckAccent
                    )
                }
            }

            Text(
                text = "NOTA: $activeNoteLabel",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = StageGreen
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(StageWell)
                .border(1.2.dp, deckAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp)
        ) {
            val blackWidth = whiteKeyWidth * 0.62f
            val blackHeight = maxHeight * 0.56f
            val whiteShape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
            val blackShape = RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)

            Box(
                modifier = Modifier
                    .width(totalWhiteWidth)
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    whiteOffsets.forEachIndexed { idx, offset ->
                        val note = (baseMidi + offset).coerceIn(0, 127)
                        val isPressed = pressedNotes.contains(note)
                        val accent = whiteKeyAccents[idx % whiteKeyAccents.size]

                        Box(
                            modifier = Modifier
                                .width(whiteKeyWidth)
                                .fillMaxHeight()
                                .clip(whiteShape)
                                .background(
                                    if (isPressed) {
                                        Brush.verticalGradient(
                                            colors = listOf(accent, accent.copy(alpha = 0.45f))
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colors = listOf(Color(0xFFFFFFFF), Color(0xFFD8E2F0))
                                        )
                                    }
                                )
                                .border(
                                    width = if (isPressed) 2.dp else 1.dp,
                                    color = if (isPressed) accent else Color(0xFF475569),
                                    shape = whiteShape
                                )
                                .pointerInput(note) {
                                    detectTapGestures(
                                        onPress = {
                                            onNoteDown(note)
                                            onPressNote(note, 0.94f)
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                onReleaseNote(note)
                                            }
                                        }
                                    )
                                }
                                .padding(bottom = 6.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (isPressed) StageInk else accent)
                                )
                                if (offset % 12 == 0) {
                                    Text(
                                        text = noteNamePt(note),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isPressed) StageInk else Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    }
                }

                blackSpecs.forEach { (whiteIdx, semiOffset) ->
                    val note = (baseMidi + semiOffset).coerceIn(0, 127)
                    val isPressed = pressedNotes.contains(note)
                    val leftOffset = (whiteKeyWidth + keySpacing) * (whiteIdx + 1) - (blackWidth / 2f)

                    Box(
                        modifier = Modifier
                            .offset(x = leftOffset)
                            .width(blackWidth)
                            .height(blackHeight)
                            .clip(blackShape)
                            .background(
                                if (isPressed) {
                                    Brush.verticalGradient(listOf(StageMagenta, Color(0xFF7E22CE)))
                                } else {
                                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF050811)))
                                }
                            )
                            .border(
                                width = if (isPressed) 1.8.dp else 1.dp,
                                color = if (isPressed) StageMagenta else StageCyan.copy(alpha = 0.35f),
                                shape = blackShape
                            )
                            .pointerInput(note) {
                                detectTapGestures(
                                    onPress = {
                                        onNoteDown(note)
                                        onPressNote(note, 0.96f)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            onReleaseNote(note)
                                        }
                                    }
                                )
                            }
                            .padding(bottom = 5.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isPressed) StageAmber else StageCyan.copy(alpha = 0.65f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColorfulPianoStage(
    pressedNotes: List<Int>,
    sustain: Boolean,
    onToggleSustain: () -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var deckCount by remember { mutableIntStateOf(3) }
    val deckBaseMidis = remember { mutableStateListOf(24, 36, 48) }
    var activeNoteLabel by remember { mutableStateOf("--") }

    val whiteOffsets = remember { build49KeyWhiteOffsets() }
    val blackSpecs = remember { build49KeyBlackSpecs() }
    val whiteKeyAccents = listOf(
        StageCyan,
        StageGreen,
        StageAmber,
        StageMagenta,
        StageCyan,
        StageGreen,
        StageAmber
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF070C1A), Color(0xFF04060E))
                )
            )
            .padding(6.dp)
    ) {
        val isPortrait = maxHeight > maxWidth
        val activeCount = if (isPortrait) deckCount.coerceIn(1, 3) else 1
        val fingerKeyWidth = if (isPortrait) 48.dp else 46.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StageCard)
                    .border(1.dp, StageCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPortrait) {
                    Text(
                        text = "PIANOS:",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageCyan
                    )

                    listOf(1, 2, 3).forEach { count ->
                        val selected = deckCount == count
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) StageCyan else StageWell)
                                .border(1.dp, if (selected) StageCyan else StageBorder, RoundedCornerShape(6.dp))
                                .clickable { deckCount = count }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${count}x",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (selected) StageInk else StageText
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StageWell)
                            .border(1.dp, StageCyan, RoundedCornerShape(7.dp))
                            .clickable { deckBaseMidis[1] = (deckBaseMidis[1] - 12).coerceAtLeast(0) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT -",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = StageCyan
                        )
                    }

                    Text(
                        text = "OITAVA ${noteNamePt(deckBaseMidis[1])}–${noteNamePt((deckBaseMidis[1] + 48).coerceAtMost(127))}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = StageText
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StageWell)
                            .border(1.dp, StageCyan, RoundedCornerShape(7.dp))
                            .clickable { deckBaseMidis[1] = (deckBaseMidis[1] + 12).coerceAtMost(79) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "OCT +",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = StageCyan
                        )
                    }
                }

                Text(
                    text = "NOTA: $activeNoteLabel",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = StageGreen
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (sustain) StageAmber else StageWell)
                        .border(1.dp, StageAmber, RoundedCornerShape(7.dp))
                        .clickable(onClick = onToggleSustain)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (sustain) "SUSTAIN ON" else "SUSTAIN",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (sustain) StageInk else StageAmber
                    )
                }
            }

            if (isPortrait) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (idx in 0 until activeCount) {
                        PianoOctaveDeck(
                            deckIndex = idx,
                            baseMidi = deckBaseMidis[idx],
                            whiteOffsets = whiteOffsets,
                            blackSpecs = blackSpecs,
                            whiteKeyAccents = whiteKeyAccents,
                            whiteKeyWidth = fingerKeyWidth,
                            pressedNotes = pressedNotes,
                            activeNoteLabel = activeNoteLabel,
                            onChangeBaseMidi = { deckBaseMidis[idx] = it },
                            onNoteDown = { activeNoteLabel = noteNamePt(it) },
                            onPressNote = onPressNote,
                            onReleaseNote = onReleaseNote,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                PianoOctaveDeck(
                    deckIndex = 0,
                    baseMidi = deckBaseMidis[1],
                    whiteOffsets = whiteOffsets,
                    blackSpecs = blackSpecs,
                    whiteKeyAccents = whiteKeyAccents,
                    whiteKeyWidth = fingerKeyWidth,
                    pressedNotes = pressedNotes,
                    activeNoteLabel = activeNoteLabel,
                    onChangeBaseMidi = { deckBaseMidis[1] = it },
                    onNoteDown = { activeNoteLabel = noteNamePt(it) },
                    onPressNote = onPressNote,
                    onReleaseNote = onReleaseNote,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
