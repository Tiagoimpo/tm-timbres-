package com.tmtimbres.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PianoBg = Color(0xFF050811)
private val PianoHud = Color(0xFF0B1222)
private val PianoBorder = Color(0xFF1E2D47)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonAmber = Color(0xFFFFB300)
private val WhiteKeyRest = Color(0xFFE6EEF8)
private val WhiteKeyActive = Color(0xFF00E5FF)
private val BlackKeyRest = Color(0xFF0D1424)
private val BlackKeyActive = Color(0xFF00B8D4)
private val TextLight = Color(0xFFF1F5F9)
private val TextDim = Color(0xFF7C8DA6)

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val VERTICAL_KEY_SHAPE = RoundedCornerShape(
    topEnd = 10.dp,
    bottomEnd = 10.dp,
    topStart = 5.dp,
    bottomStart = 5.dp
)

private fun midiNoteToName(midiNote: Int): String {
    val safe = midiNote.coerceIn(0, 127)
    val octave = (safe / 12) - 1
    return "${NOTE_NAMES[safe % 12]}$octave"
}

private fun isBlackMidiKey(midiNote: Int): Boolean {
    return when (midiNote % 12) {
        1, 3, 6, 8, 10 -> true
        else -> false
    }
}

@Composable
fun FuturisticVerticalPiano(
    pressedNotes: List<Int>,
    sustain: Boolean,
    baseOctave: Int = 3,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // Faixa fechada de uma oitava: do Dó (C) até o Si (B) (+11 semitons)
    val startNote = ((baseOctave + 1) * 12).coerceIn(0, 116)
    val endNote = (startNote + 11).coerceAtMost(127)
    val keys = remember(startNote, endNote) { (startNote..endNote).toList() }
    var lastPlayedLabel by remember { mutableStateOf("--") }

    LaunchedEffect(pressedNotes.lastOrNull()) {
        val latest = pressedNotes.lastOrNull()
        if (latest != null) {
            lastPlayedLabel = midiNoteToName(latest)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PianoBg)
            .border(1.dp, PianoBorder, RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(PianoHud)
                .border(1.dp, PianoBorder, RoundedCornerShape(7.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OCT ${if (baseOctave >= 0) "+$baseOctave" else "$baseOctave"}",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = NeonCyan
            )

            Text(
                text = if (sustain) "SUSTAIN ON" else "SUSTAIN OFF",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (sustain) NeonAmber else TextDim
            )

            Text(
                text = "NOTE: $lastPlayedLabel",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = TextLight
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            keys.forEach { note ->
                val isBlack = isBlackMidiKey(note)
                val isPressed = pressedNotes.contains(note)
                val noteLabel = midiNoteToName(note)

                val keyBrush = when {
                    isPressed && isBlack -> Brush.horizontalGradient(
                        listOf(NeonCyan.copy(alpha = 0.85f), BlackKeyActive)
                    )
                    isPressed && !isBlack -> Brush.horizontalGradient(
                        listOf(WhiteKeyActive, Color(0xFF80F2FF))
                    )
                    isBlack -> Brush.horizontalGradient(
                        listOf(BlackKeyRest, Color(0xFF131D33))
                    )
                    else -> Brush.horizontalGradient(
                        listOf(Color(0xFFD6E2F0), WhiteKeyRest)
                    )
                }

                val borderColor = when {
                    isPressed -> NeonCyan
                    isBlack -> Color(0xFF263859)
                    else -> Color(0xFF9FB0C7)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (isBlack) 0.84f else 1.18f)
                        .clip(VERTICAL_KEY_SHAPE)
                        .background(keyBrush)
                        .border(
                            width = if (isPressed) 1.5.dp else 1.dp,
                            color = borderColor,
                            shape = VERTICAL_KEY_SHAPE
                        )
                        .pointerInput(note) {
                            detectTapGestures(
                                onPress = {
                                    lastPlayedLabel = noteLabel
                                    onPressNote(note, 0.85f)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onReleaseNote(note)
                                    }
                                }
                            )
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isPressed) NeonAmber else NeonCyan.copy(alpha = if (isBlack) 0.45f else 0.7f))
                            )
                            Text(
                                text = noteLabel,
                                fontSize = if (isBlack) 11.sp else 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isPressed && !isBlack) PianoBg else if (isBlack) TextLight else PianoBg
                            )
                        }

                        if (note % 12 == 0) {
                            Text(
                                text = "C",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isPressed && !isBlack) PianoBg else NeonCyan
                            )
                        }
                    }
                }
            }
        }
    }
}
