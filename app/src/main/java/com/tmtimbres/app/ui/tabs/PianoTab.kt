package com.tmtimbres.app.ui.tabs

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@Composable
fun PianoTab(
    baseOctave: Int,
    onChangeOctave: (Int) -> Unit,
    sustainHeld: Boolean,
    onToggleSustain: () -> Unit,
    pressedNotes: List<Int>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    panicAllNotes: () -> Unit,
    activeLayers: List<LayerUiState>,
    chordsText: String,
    onSaveChordsText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var localChords by remember(chordsText) { mutableStateOf(chordsText) }
    var showChordsPad by remember { mutableStateOf(false) }

    val startMidi = (baseOctave * 12).coerceIn(12, 84)
    val endMidi = (startMidi + 36).coerceIn(startMidi + 12, 120)
    val whiteNotes = remember(startMidi, endMidi) {
        (startMidi..endMidi).filter { (it % 12) in setOf(0, 2, 4, 5, 7, 9, 11) }
    }
    val blackNotes = remember(whiteNotes, endMidi) {
        whiteNotes.mapIndexedNotNull { idx, midi ->
            val next = midi + 1
            if (next <= endMidi && (next % 12) in setOf(1, 3, 6, 8, 10)) idx to next else null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { onChangeOctave((baseOctave - 1).coerceIn(1, 6)) }) {
                Text("-Oit")
            }
            Text("Oitava $baseOctave", fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
            OutlinedButton(onClick = { onChangeOctave((baseOctave + 1).coerceIn(1, 6)) }) {
                Text("+Oit")
            }
            FilterChip(
                selected = sustainHeld,
                onClick = onToggleSustain,
                label = { Text(if (sustainHeld) "SUSTAIN ON" else "SUSTAIN OFF", fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = showChordsPad,
                onClick = { showChordsPad = !showChordsPad },
                label = { Text("Cifras", fontWeight = FontWeight.Bold) }
            )
            Button(
                onClick = panicAllNotes,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
            ) { Text("PANIC", fontWeight = FontWeight.Bold) }
        }

        Text(
            "Camadas ativas: ${activeLayers.size} | Notas: ${pressedNotes.joinToString(", ") { noteName(it) }.ifBlank { "—" }}",
            fontSize = 11.sp,
            color = Color(0xFF94A3B8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (showChordsPad) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF121721))
                    .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = localChords,
                    onValueChange = { localChords = it },
                    label = { Text("Cifras / Sequência da música") },
                    modifier = Modifier.fillMaxWidth().height(90.dp)
                )
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { onSaveChordsText(localChords) }) { Text("Salvar Cifras") }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF070A0F))
                .border(1.dp, Color(0xFF283244), RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            val kw = maxWidth / whiteNotes.size.coerceAtLeast(1).toFloat()
            val bw = kw * 0.64f
            val bh = maxHeight * 0.58f

            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize()) {
                    whiteNotes.forEach { midi ->
                        val isDown = pressedNotes.contains(midi)
                        val bg = if (isDown) {
                            Brush.verticalGradient(listOf(Color(0xFFFFCA28), Color(0xFFF59E0B)))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1)))
                        }
                        Box(
                            Modifier
                                .width(kw)
                                .fillMaxHeight()
                                .padding(horizontal = 0.5.dp)
                                .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .background(bg)
                                .pointerInput(midi) {
                                    detectTapGestures(
                                        onPress = {
                                            onPressNote(midi, 0.85f)
                                            try { tryAwaitRelease() } finally { onReleaseNote(midi) }
                                        }
                                    )
                                }
                        ) {
                            Text(
                                noteName(midi),
                                fontSize = 9.sp,
                                fontWeight = if (midi % 12 == 0 || isDown) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isDown) Color(0xFF090C10) else Color(0xFF334155),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            )
                        }
                    }
                }

                blackNotes.forEach { (wIdx, midi) ->
                    val isDown = pressedNotes.contains(midi)
                    val bg = if (isDown) {
                        Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16)))
                    }
                    Box(
                        Modifier
                            .offset(x = kw * (wIdx + 1) - bw / 2f)
                            .width(bw)
                            .height(bh)
                            .zIndex(3f)
                            .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .background(bg)
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .pointerInput(midi) {
                                detectTapGestures(
                                    onPress = {
                                        onPressNote(midi, 0.88f)
                                        try { tryAwaitRelease() } finally { onReleaseNote(midi) }
                                    }
                                )
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (isDown) {
                            Text(
                                noteName(midi),
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
