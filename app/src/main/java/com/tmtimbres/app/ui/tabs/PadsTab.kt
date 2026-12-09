package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.tmtimbres.app.model.GospelRhythm
import com.tmtimbres.app.model.PadPresetItem

@Composable
fun PadsTab(
    padOctave: Int,
    onChangePadOctave: (Int) -> Unit,
    padVolume01: Float,
    onChangePadVolume: (Float) -> Unit,
    rhythmRunning: Boolean,
    selectedRhythm: GospelRhythm,
    bpm: Int,
    onSelectRhythm: (GospelRhythm) -> Unit,
    onChangeBpm: (Int) -> Unit,
    onToggleRhythm: () -> Unit,
    onTriggerPadNotes: (List<Int>, Float) -> Unit,
    onReleasePadNotes: (List<Int>) -> Unit,
    onStopAllPads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val base = (padOctave * 12).coerceIn(24, 72)
    val pads = remember(base) {
        listOf(
            PadPresetItem("C Maj9", listOf(base, base + 4, base + 7, base + 11, base + 14), Color(0xFFFFB300)),
            PadPresetItem("C/E", listOf(base - 8, base, base + 7, base + 12), Color(0xFF38BDF8)),
            PadPresetItem("Dm9", listOf(base + 2, base + 5, base + 9, base + 12, base + 16), Color(0xFF4CAF50)),
            PadPresetItem("Em7", listOf(base + 4, base + 7, base + 11, base + 14), Color(0xFFA78BFA)),
            PadPresetItem("F Maj7#11", listOf(base + 5, base + 9, base + 12, base + 16, base + 23), Color(0xFFF472B6)),
            PadPresetItem("F/G", listOf(base - 5, base + 5, base + 9, base + 12), Color(0xFFFB7185)),
            PadPresetItem("G6/9", listOf(base + 7, base + 11, base + 14, base + 16, base + 21), Color(0xFF26A69A)),
            PadPresetItem("Am9", listOf(base + 9, base + 12, base + 16, base + 19, base + 23), Color(0xFFFF7043)),
            PadPresetItem("Bb Maj7", listOf(base + 10, base + 14, base + 17, base + 21), Color(0xFF29B6F6)),
            PadPresetItem("C Sus2", listOf(base, base + 2, base + 7, base + 12), Color(0xFFD4E157)),
            PadPresetItem("F#m7b5", listOf(base + 6, base + 9, base + 12, base + 16), Color(0xFF7E57C2)),
            PadPresetItem("Drone Sol", listOf(base - 5, base + 7, base + 14), Color(0xFFEC407A))
        )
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
            OutlinedButton(onClick = { onChangePadOctave((padOctave - 1).coerceIn(2, 6)) }) { Text("-Oit") }
            Text("Pad Oit $padOctave", fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
            OutlinedButton(onClick = { onChangePadOctave((padOctave + 1).coerceIn(2, 6)) }) { Text("+Oit") }
            Button(
                onClick = onStopAllPads,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
            ) { Text("SOLTAR PADS", fontWeight = FontWeight.Bold) }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("PAD VOL ${(padVolume01 * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = padVolume01,
                onValueChange = onChangePadVolume,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GospelRhythm.entries.forEach { rh ->
                FilterChip(
                    selected = rh == selectedRhythm,
                    onClick = { onSelectRhythm(rh) },
                    label = { Text(rh.title, fontSize = 10.sp) }
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onToggleRhythm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (rhythmRunning) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                )
            ) { Text(if (rhythmRunning) "PARAR RITMO" else "INICIAR RITMO", fontWeight = FontWeight.Bold) }

            OutlinedButton(onClick = { onChangeBpm((bpm - 2).coerceIn(45, 220)) }) { Text("-BPM") }
            Text("$bpm BPM", fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
            OutlinedButton(onClick = { onChangeBpm((bpm + 2).coerceIn(45, 220)) }) { Text("+BPM") }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(pads, key = { it.title }) { pad ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.25f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(pad.accent.copy(alpha = 0.28f), Color(0xFF121822))
                            )
                        )
                        .border(1.5.dp, pad.accent.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                        .clickable { onTriggerPadNotes(pad.notes, padVolume01) }
                        .pointerInput(pad.title, padVolume01) {
                            detectTapGestures(
                                onPress = {
                                    onTriggerPadNotes(pad.notes, padVolume01)
                                    try { tryAwaitRelease() } finally { onReleasePadNotes(pad.notes) }
                                }
                            )
                        }
                        .padding(8.dp)
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            pad.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${pad.notes.size} notas",
                            fontSize = 10.sp,
                            color = pad.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
