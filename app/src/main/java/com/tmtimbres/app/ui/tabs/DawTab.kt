package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.SavedDawTake
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private val DawBg = Color(0xFF090D14)
private val DawPanel = Color(0xFF111824)
private val DawTrackBg = Color(0xFF141D2B)
private val DawLaneBg = Color(0xFF0A0F17)
private val DawBorder = Color(0xFF233247)
private val DawAmber = Color(0xFFFFB300)
private val DawAmberSoft = Color(0xFFFFD54F)
private val DawCyan = Color(0xFF29B6F6)
private val DawGreen = Color(0xFF22C55E)
private val DawRed = Color(0xFFEF4444)
private val DawText = Color(0xFFF8FAFC)
private val DawMuted = Color(0xFF94A3B8)
private val DawDarkInk = Color(0xFF090C10)

@Composable
private fun TrackWaveformLane(
    track: DawTrackState,
    isRecording: Boolean,
    isPlaying: Boolean,
    liveElapsedMs: Long,
    soloTrackIdx: Int?,
    trackIndex: Int,
    modifier: Modifier = Modifier
) {
    val isSoloedOut = soloTrackIdx != null && soloTrackIdx != trackIndex
    val events = track.events
    val maxEventTime = remember(events) {
        events.maxOfOrNull { it.timeMs } ?: 0L
    }
    val timelineSpanMs = max(12000L, max(liveElapsedMs + 2000L, maxEventTime + 2000L))
    val laneWidthDp = max(560, ((timelineSpanMs / 1000L) * 42).toInt().coerceAtMost(3600))
    val waveColor = when {
        track.muted || isSoloedOut -> DawMuted.copy(alpha = 0.35f)
        track.sourceType == "VOZ / MIC" -> DawCyan
        else -> DawAmber
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .horizontalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .width(laneWidthDp.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(DawLaneBg)
                .border(1.dp, DawBorder, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                val gridSteps = 12
                for (i in 1 until gridSteps) {
                    val x = (w / gridSteps) * i
                    drawLine(
                        color = DawBorder.copy(alpha = 0.32f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1f
                    )
                }

                drawLine(
                    color = DawBorder.copy(alpha = 0.55f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1f
                )

                events.forEachIndexed { idx, ev ->
                    val xStart = ((ev.timeMs.toFloat() / timelineSpanMs.toFloat()) * w).coerceIn(0f, w - 4f)
                    val nextEv = events.getOrNull(idx + 1)
                    val endMs = if (ev.isNoteOn) {
                        nextEv?.timeMs?.coerceAtLeast(ev.timeMs + 240L) ?: (ev.timeMs + 420L)
                    } else {
                        ev.timeMs + 120L
                    }
                    val xEnd = ((endMs.toFloat() / timelineSpanMs.toFloat()) * w).coerceIn(xStart + 6f, w)
                    val segWidth = max(6f, xEnd - xStart)
                    val ampNorm = (ev.velocity.takeIf { it > 0f } ?: 0.65f).coerceIn(0.2f, 1f)
                    val pitchFactor = ((ev.key - 36).coerceIn(0, 60) / 60f) * 0.35f + 0.65f
                    val barHeight = (h * 0.72f) * ampNorm * pitchFactor

                    drawRoundRect(
                        color = waveColor.copy(alpha = 0.22f),
                        topLeft = Offset(xStart, midY - barHeight / 2f),
                        size = Size(segWidth, barHeight),
                        cornerRadius = CornerRadius(4f, 4f)
                    )

                    val wavePath = Path()
                    val samples = max(4, (segWidth / 5f).toInt())
                    for (s in 0..samples) {
                        val frac = s.toFloat() / samples.toFloat()
                        val sx = xStart + frac * segWidth
                        val env = sin(frac * Math.PI).toFloat().coerceIn(0.25f, 1f)
                        val osc = sin((sx * 0.28f) + ev.key * 0.7f).toFloat()
                        val sy = midY + osc * (barHeight * 0.42f) * env
                        if (s == 0) wavePath.moveTo(sx, sy) else wavePath.lineTo(sx, sy)
                    }
                    drawPath(
                        path = wavePath,
                        color = waveColor,
                        style = Stroke(width = 2f, cap = StrokeCap.Round)
                    )
                }

                if (isRecording && track.armed && track.sourceType == "VOZ / MIC") {
                    val activeX = ((liveElapsedMs.toFloat() / timelineSpanMs.toFloat()) * w).coerceIn(0f, w)
                    val startX = max(0f, activeX - (w * 0.22f))
                    if (activeX > startX) {
                        val livePath = Path()
                        val steps = 28
                        for (i in 0..steps) {
                            val f = i.toFloat() / steps.toFloat()
                            val lx = startX + f * (activeX - startX)
                            val env = sin(f * Math.PI).toFloat()
                            val mod = abs(sin((liveElapsedMs * 0.014f) + i * 0.65f)).toFloat()
                            val ly = midY + sin(i * 1.15f + liveElapsedMs * 0.02f).toFloat() * (h * 0.36f) * env * (0.35f + 0.65f * mod)
                            if (i == 0) livePath.moveTo(lx, ly) else livePath.lineTo(lx, ly)
                        }
                        drawPath(
                            path = livePath,
                            color = DawCyan,
                            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                        )
                    }
                }

                if (isRecording || isPlaying) {
                    val cursorX = (((liveElapsedMs % timelineSpanMs).toFloat() / timelineSpanMs.toFloat()) * w).coerceIn(0f, w)
                    drawLine(
                        color = if (isRecording) DawRed else DawGreen,
                        start = Offset(cursorX, 0f),
                        end = Offset(cursorX, h),
                        strokeWidth = 2f
                    )
                }
            }
        }
    }
}

@Composable
fun DawTab(
    tracks: List<DawTrackState>,
    savedTakes: List<SavedDawTake>,
    projectTitle: String,
    onProjectTitleChange: (String) -> Unit,
    recording: Boolean,
    playingDaw: Boolean,
    onToggleRecord: () -> Unit,
    onTogglePlay: () -> Unit,
    onStopAll: () -> Unit,
    onSaveExportWav: () -> Unit,
    onToggleTrackSource: (Int) -> Unit,
    onToggleTrackArmed: (Int) -> Unit,
    onToggleTrackMuted: (Int) -> Unit,
    onPlayTake: (SavedDawTake) -> Unit,
    modifier: Modifier = Modifier
) {
    var soloTrackIndex by remember { mutableIntStateOf(-1) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(recording, playingDaw) {
        if (!recording && !playingDaw) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        val startAt = System.currentTimeMillis() - elapsedMs
        while (recording || playingDaw) {
            elapsedMs = (System.currentTimeMillis() - startAt).coerceAtLeast(0L)
            delay(50L)
        }
    }

    val activeSolo: Int? = soloTrackIndex.takeIf { it in tracks.indices }
    val totalSeconds = (elapsedMs / 1000L) % 60L
    val totalMinutes = (elapsedMs / 60000L)
    val tenths = (elapsedMs / 100L) % 10L
    val timeFormatted = String.format("%02d:%02d.%d", totalMinutes, totalSeconds, tenths)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DawBg)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Barra superior de transporte e projeto
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DawPanel)
                .border(1.dp, DawBorder, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = projectTitle,
                onValueChange = onProjectTitleChange,
                singleLine = true,
                label = { Text("Projeto / WAV", fontSize = 10.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = DawText,
                    unfocusedTextColor = DawText,
                    focusedBorderColor = DawAmber,
                    unfocusedBorderColor = DawBorder,
                    focusedLabelColor = DawAmberSoft,
                    unfocusedLabelColor = DawMuted
                ),
                modifier = Modifier.width(170.dp)
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DawLaneBg)
                    .border(1.dp, DawBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = timeFormatted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (recording) DawRed else if (playingDaw) DawGreen else DawCyan
                )
            }

            Button(
                onClick = onToggleRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (recording) DawAmber else DawRed
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (recording) DawDarkInk else DawText)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (recording) "GRAVANDO" else "REC",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (recording) DawDarkInk else DawText
                )
            }

            Button(
                onClick = onTogglePlay,
                colors = ButtonDefaults.buttonColors(containerColor = DawGreen),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    text = if (playingDaw) "PAUSAR" else "PLAY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DawDarkInk
                )
            }

            OutlinedButton(
                onClick = {
                    soloTrackIndex = -1
                    elapsedMs = 0L
                    onStopAll()
                },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("STOP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DawText)
            }

            Button(
                onClick = onSaveExportWav,
                colors = ButtonDefaults.buttonColors(containerColor = DawAmber),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("EXPORTAR WAV", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = DawDarkInk)
            }
        }

        // Lista de pistas + takes salvos
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tracks.forEachIndexed { idx, track ->
                val isSolo = activeSolo == idx
                val isSilenced = track.muted || (activeSolo != null && !isSolo)
                val isMic = track.sourceType == "VOZ / MIC"
                val eventsCount = track.events.size

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSilenced) DawTrackBg.copy(alpha = 0.65f) else DawTrackBg)
                        .border(
                            width = if (track.armed) 1.5.dp else 1.dp,
                            color = if (track.armed) DawAmber else DawBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(235.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = track.name.ifBlank { "Pista ${idx + 1}" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSilenced) DawMuted else DawText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isMic) "MIC" else "$eventsCount ev",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isMic) DawCyan else DawAmberSoft
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (track.armed) DawRed else DawLaneBg)
                                    .border(1.dp, if (track.armed) DawRed else DawBorder, RoundedCornerShape(6.dp))
                                    .clickable { onToggleTrackArmed(idx) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "ARM",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSolo) DawAmber else DawLaneBg)
                                    .border(1.dp, if (isSolo) DawAmberSoft else DawBorder, RoundedCornerShape(6.dp))
                                    .clickable { soloTrackIndex = if (soloTrackIndex == idx) -1 else idx }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "S",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSolo) DawDarkInk else DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (track.muted) DawAmber.copy(alpha = 0.25f) else DawLaneBg)
                                    .border(1.dp, if (track.muted) DawAmber else DawBorder, RoundedCornerShape(6.dp))
                                    .clickable { onToggleTrackMuted(idx) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "M",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (track.muted) DawAmberSoft else DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(DawLaneBg)
                                    .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                                    .clickable { onToggleTrackSource(idx) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isMic) "MIC" else "MIDI",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMic) DawCyan else DawAmberSoft,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    TrackWaveformLane(
                        track = track,
                        isRecording = recording,
                        isPlaying = playingDaw,
                        liveElapsedMs = elapsedMs,
                        soloTrackIdx = activeSolo,
                        trackIndex = idx,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (savedTakes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DawPanel)
                        .border(1.dp, DawBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "TAKES SALVOS (${savedTakes.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = DawAmberSoft
                    )
                    savedTakes.forEach { take ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(DawTrackBg)
                                .border(1.dp, DawBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = take.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DawText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (take.wavPath.isNotBlank()) take.wavPath else "${take.events.size} eventos gravados",
                                    fontSize = 10.sp,
                                    color = DawMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onPlayTake(take) },
                                colors = ButtonDefaults.buttonColors(containerColor = DawGreen),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("OUVIR", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = DawDarkInk)
                            }
                        }
                    }
                }
            }
        }
    }
}
