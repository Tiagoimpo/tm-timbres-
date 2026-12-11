package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.DawRecordedEvent
import com.tmtimbres.app.model.DawSavedTake
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.LayerUiState
import java.util.Locale

private val DawBg = Color(0xFF04070C)
private val DawCard = Color(0xFF0E1420)
private val DawCardActive = Color(0xFF0D1B2A)
private val DawWell = Color(0xFF080D15)
private val DawBorder = Color(0xFF1E2B3D)
private val DawCyan = Color(0xFF00E5FF)
private val DawAmber = Color(0xFFFFB300)
private val DawGreen = Color(0xFF00E676)
private val DawRed = Color(0xFFFF1744)
private val DawText = Color(0xFFE2E8F0)
private val DawMuted = Color(0xFF64748B)

private fun formatClockMs(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalTenths = safeMs / 100L
    val tenths = totalTenths % 10L
    val totalSeconds = totalTenths / 10L
    val seconds = totalSeconds % 60L
    val minutes = totalSeconds / 60L
    return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
}

@Composable
fun DawTab(
    tracks: List<DawTrackState> = emptyList(),
    savedTakes: List<DawSavedTake> = emptyList(),
    projectTitle: String = "Musica_Louvor_01",
    onProjectTitleChange: (String) -> Unit = {},
    recording: Boolean = false,
    playingDaw: Boolean = false,
    positionMs: Long = 0L,
    layers: List<LayerUiState> = emptyList(),
    onToggleRecord: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onStopAll: () -> Unit = {},
    onSeekMs: (Long) -> Unit = {},
    onSaveExportWav: () -> Unit = {},
    onToggleTrackSource: (Int) -> Unit = {},
    onToggleTrackArmed: (Int) -> Unit = {},
    onToggleTrackMuted: (Int) -> Unit = {},
    onPlayTake: (DawSavedTake) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTrackId by remember { mutableStateOf(tracks.firstOrNull()?.id ?: 1) }
    var fxTrackId by remember { mutableStateOf<Int?>(null) }
    var reverbMix by remember { mutableFloatStateOf(0.25f) }
    var compressorAmt by remember { mutableFloatStateOf(0.45f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DawBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DawCard)
                .border(1.dp, DawBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawWell)
                    .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                    .clickable {
                        val nextName = if (projectTitle == "Musica_Louvor_01") "Louvor_Ao_Vivo" else "Musica_Louvor_01"
                        onProjectTitleChange(nextName)
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("PROJETO / WAV", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = DawMuted)
                Text(
                    text = projectTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = DawText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawWell)
                    .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    text = formatClockMs(positionMs),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (recording) DawRed else DawCyan
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (recording) Color(0xFF7F1D1D) else DawRed)
                    .clickable(onClick = onToggleRecord)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (recording) "● GRAVANDO" else "● REC",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (playingDaw) DawAmber else DawGreen)
                    .clickable(onClick = onTogglePlay)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (playingDaw) "PAUSAR" else "PLAY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawWell)
                    .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onStopAll)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text("STOP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DawText)
            }

            Spacer(modifier = Modifier.weight(1f))

            if (savedTakes.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(DawWell)
                        .border(1.dp, DawCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onPlayTake(savedTakes.last()) }
                        .padding(horizontal = 9.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "TAKE (${savedTakes.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DawCyan
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawAmber)
                    .clickable(onClick = onSaveExportWav)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "SALVAR / WAV",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tracks.forEach { tr ->
                val isSelected = tr.id == selectedTrackId
                val activeTimbreNames = layers.filter { it.enabled }
                    .joinToString(", ") { it.presetName.ifBlank { "Slot ${it.index + 1}" } }
                    .ifBlank { "Slots Faders" }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(98.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) DawCardActive else DawCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) DawAmber else DawBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedTrackId = tr.id }
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(225.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DawText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${tr.events.size} ev",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (tr.events.isNotEmpty()) DawCyan else DawAmber
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (tr.armed) DawRed else DawWell)
                                    .border(1.dp, if (tr.armed) DawRed else DawBorder, RoundedCornerShape(5.dp))
                                    .clickable { onToggleTrackArmed(tr.id) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "ARM",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (tr.armed) Color.White else DawMuted
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (tr.muted) DawRed.copy(alpha = 0.25f) else DawWell)
                                    .border(1.dp, if (tr.muted) DawRed else DawBorder, RoundedCornerShape(5.dp))
                                    .clickable { onToggleTrackMuted(tr.id) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "M",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tr.muted) DawRed else DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(DawWell)
                                    .border(1.dp, DawCyan.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                                    .clickable { fxTrackId = tr.id }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text("FX", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = DawCyan)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(DawWell)
                                .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                                .clickable { onToggleTrackSource(tr.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (tr.isMic) "MIC / VOZ" else "FADERS: $activeTimbreNames",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (tr.isMic) DawCyan else DawAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val totalWindowMs = 20_000L
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(DawWell)
                            .border(1.dp, DawBorder, RoundedCornerShape(8.dp))
                            .pointerInput(totalWindowMs) {
                                detectTapGestures { offset ->
                                    val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    onSeekMs((ratio * totalWindowMs).toLong())
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cols = 16
                            val stepX = size.width / cols
                            for (i in 1 until cols) {
                                val x = stepX * i
                                drawLine(
                                    color = Color(0xFF131D2B),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1f
                                )
                            }
                            drawLine(
                                color = Color(0xFF182436),
                                start = Offset(0f, size.height / 2f),
                                end = Offset(size.width, size.height / 2f),
                                strokeWidth = 1f
                            )

                            val noteEvents: List<DawRecordedEvent> = tr.events.filter { it.isNoteOn }
                            noteEvents.forEach { ev ->
                                val x = ((ev.timeMs.toFloat() / totalWindowMs) * size.width)
                                    .coerceIn(0f, size.width - 10f)
                                val barH = (ev.velocity.coerceIn(0.2f, 1f) * (size.height - 24f))
                                drawRect(
                                    color = DawCyan.copy(alpha = 0.25f),
                                    topLeft = Offset(x, (size.height - barH) / 2f),
                                    size = Size(12f, barH)
                                )
                                drawLine(
                                    color = DawCyan,
                                    start = Offset(x + 6f, (size.height - barH) / 2f),
                                    end = Offset(x + 6f, (size.height + barH) / 2f),
                                    strokeWidth = 2.5f
                                )
                            }

                            val playheadX = ((positionMs.toFloat() / totalWindowMs) * size.width)
                                .coerceIn(0f, size.width)
                            drawLine(
                                color = if (recording) DawRed else DawAmber,
                                start = Offset(playheadX, 0f),
                                end = Offset(playheadX, size.height),
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }
        }
    }

    if (fxTrackId != null) {
        AlertDialog(
            onDismissRequest = { fxTrackId = null },
            containerColor = DawCard,
            title = { Text("Reverb & Compressor", color = DawText, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Reverb (${(reverbMix * 100).toInt()}%)", color = DawCyan, fontSize = 12.sp)
                    Slider(value = reverbMix, onValueChange = { reverbMix = it })
                    Text("Compressor (${(compressorAmt * 100).toInt()}%)", color = DawAmber, fontSize = 12.sp)
                    Slider(value = compressorAmt, onValueChange = { compressorAmt = it })
                }
            },
            confirmButton = {
                Button(onClick = { fxTrackId = null }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { fxTrackId = null }) {
                    Text("Fechar", color = DawMuted)
                }
            }
        )
    }
}
