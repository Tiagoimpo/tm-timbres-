package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ChordPadItem(
    val id: String,
    val title: String,
    val notesLabel: String,
    val midiNotes: List<Int>,
    val accent: Color
)

val defaultChordPads: List<ChordPadItem> = listOf(
    ChordPadItem("C", "C Pad", "C2 · G2 · C3 · E3", listOf(36, 43, 48, 52), Color(0xFFFFB300)),
    ChordPadItem("G", "G Pad", "G2 · D3 · G3 · B3", listOf(43, 50, 55, 59), Color(0xFF38BDF8)),
    ChordPadItem("Am", "Am Pad", "A2 · E3 · A3 · C4", listOf(45, 52, 57, 60), Color(0xFF4CAF50)),
    ChordPadItem("F", "F Pad", "F2 · C3 · F3 · A3", listOf(41, 48, 53, 57), Color(0xFFF472B6)),
    ChordPadItem("Dm", "Dm Pad", "D2 · A2 · D3 · F3", listOf(38, 45, 50, 53), Color(0xFFA78BFA)),
    ChordPadItem("Em", "Em Pad", "E2 · B2 · E3 · G3", listOf(40, 47, 52, 55), Color(0xFFFB7185)),
    ChordPadItem("Bb", "Bb Pad", "Bb2 · F3 · Bb3 · D4", listOf(46, 53, 58, 62), Color(0xFF2DD4BF)),
    ChordPadItem("D", "D Pad", "D2 · A2 · D3 · F#3", listOf(38, 45, 50, 54), Color(0xFFFBBF24))
)

@Composable
fun PadsTab(
    padVolume: Float,
    onPadVolumeChange: (Float) -> Unit,
    holdEnabled: Boolean,
    onToggleHold: () -> Unit,
    activePadId: String?,
    padTimbreName: String,
    onCyclePadTimbre: () -> Unit,
    onTriggerPad: (ChordPadItem) -> Unit,
    onStopPad: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E15))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Barra superior compacta de controle do Pad
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF131923))
                .border(1.dp, Color(0xFF242E40), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PAD ISOLADO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFFB300)
                )
                OutlinedButton(
                    onClick = onCyclePadTimbre,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Timbre: $padTimbreName",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onToggleHold,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (holdEnabled) Color(0xFFFFB300) else Color(0xFF1E293B)
                    ),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (holdEnabled) "HOLD ON" else "HOLD OFF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (holdEnabled) Color(0xFF0A0E15) else Color(0xFFCBD5E1),
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onStopPad,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B)),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "PARAR",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // Controle fino de volume do Pad
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF111620))
                .border(1.dp, Color(0xFF1E2736), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Vol Pad: ${(padVolume * 100).toInt()}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF38BDF8),
                maxLines = 1
            )
            Slider(
                value = padVolume,
                onValueChange = onPadVolumeChange,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFFFB300),
                    activeTrackColor = Color(0xFFFFB300),
                    inactiveTrackColor = Color(0xFF283244)
                )
            )
        }

        // Grade estilo Drum Pads (4 colunas no landscape / 2 no retrato)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 145.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            items(defaultChordPads, key = { it.id }) { pad ->
                val isPlaying = activePadId == pad.id
                val bgBrush = if (isPlaying) {
                    Brush.verticalGradient(
                        listOf(pad.accent.copy(alpha = 0.45f), Color(0xFF1E293B))
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(Color(0xFF18202E), Color(0xFF0F141E))
                    )
                }

                Box(
                    modifier = Modifier
                        .height(92.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgBrush)
                        .border(
                            width = if (isPlaying) 2.dp else 1.dp,
                            color = if (isPlaying) pad.accent else Color(0xFF2A3548),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onTriggerPad(pad) }
                        .padding(10.dp)
                ) {
                    // LED superior direito tipo drum pad
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) pad.accent else Color(0xFF334155))
                    )

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = pad.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isPlaying) Color.White else Color(0xFFF1F5F9),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pad.notesLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isPlaying) pad.accent else Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
