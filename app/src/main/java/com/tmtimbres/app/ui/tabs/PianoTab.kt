package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.GospelRhythm
import com.tmtimbres.app.model.LayerUiState

private val PianoBgDark = Color(0xFF070B10)
private val PianoCardDark = Color(0xFF0E1520)
private val PianoControlDark = Color(0xFF141E2C)
private val PianoBorderIdle = Color(0xFF283446)
private val PianoCyanBright = Color(0xFF1CC8FF)
private val PianoAmber = Color(0xFFFFB300)
private val PianoGreen = Color(0xFF22C55E)
private val PianoRed = Color(0xFFDC2626)
private val PianoText = Color(0xFFF8FAFC)
private val PianoMuted = Color(0xFF94A3B8)
private val PianoInkDark = Color(0xFF070B10)

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

private fun velocityFromVerticalPos(y: Float, height: Float): Float {
    if (height <= 1f) return 0.85f
    val ratio = (y / height).coerceIn(0f, 1f)
    return (0.45f + ratio * 0.50f).coerceIn(0.45f, 0.98f)
}

@Composable
private fun PianoActionPill(
    text: String,
    active: Boolean = false,
    accentColor: Color = PianoCyanBright,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accentColor.copy(alpha = 0.20f) else PianoControlDark)
            .border(
                width = 1.dp,
                color = if (active) accentColor else PianoBorderIdle,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (active) accentColor else PianoText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PianoTab(
    layers: List<LayerUiState>,
    visibleFaders: Int,
    octave: Int,
    sustain: Boolean,
    rhythm: GospelRhythm,
    rhythmOn: Boolean,
    bpm: Int,
    pressedNotes: List<Int>,
    onSelectRhythm: (GospelRhythm) -> Unit,
    onToggleRhythm: () -> Unit,
    onExecControl: (String) -> Unit,
    onToggleLayerEnabled: (Int) -> Unit,
    onOpenSfSelector: (Int) -> Unit,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shownLayers = remember(layers, visibleFaders) {
        layers.take(visibleFaders.coerceIn(1, layers.size.coerceAtLeast(1)))
    }
    val activeLayersCount = remember(shownLayers) {
        shownLayers.count { it.enabled && it.presetIndex >= 0 }
    }

    val startMidi = (octave * 12).coerceIn(12, 84)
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

    var currentPointerMidi by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PianoBgDark)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra superior: Oitava, Sustain, Ritmo, Panic
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(PianoCardDark)
                .border(1.dp, PianoBorderIdle, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PianoActionPill(
                text = "-Oit",
                onClick = { onExecControl("octave_down") }
            )
            Text(
                text = "OIT $octave",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PianoAmber
            )
            PianoActionPill(
                text = "+Oit",
                onClick = { onExecControl("octave_up") }
            )

            PianoActionPill(
                text = if (sustain) "SUSTAIN ON" else "SUSTAIN OFF",
                active = sustain,
                accentColor = PianoGreen,
                onClick = { onExecControl("sustain_toggle") }
            )

            PianoActionPill(
                text = if (rhythmOn) "${rhythm.label} · ${bpm} BPM" else "RITMO: ${rhythm.label}",
                active = rhythmOn,
                accentColor = PianoAmber,
                onClick = onToggleRhythm
            )

            Spacer(modifier = Modifier.width(2.dp))

            Button(
                onClick = { onExecControl("panic") },
                colors = ButtonDefaults.buttonColors(containerColor = PianoRed),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = "PANIC",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PianoText
                )
            }
        }

        // Linha de ritmos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GospelRhythm.entries.forEach { r ->
                val selected = rhythm == r
                PianoActionPill(
                    text = r.label,
                    active = selected,
                    accentColor = PianoAmber,
                    onClick = { onSelectRhythm(r) }
                )
            }
        }

        // Linha de camadas / timbres rápidos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            shownLayers.forEach { l ->
                val labelName = l.presetName.ifBlank { l.sfLabel.ifBlank { "Timbre" } }
                PianoActionPill(
                    text = "C${l.index + 1}: $labelName",
                    active = l.enabled,
                    accentColor = PianoCyanBright,
                    onClick = { onToggleLayerEnabled(l.index) }
                )
                PianoActionPill(
                    text = "SF C${l.index + 1}",
                    onClick = { onOpenSfSelector(l.index) }
                )
            }
        }

        // Status compacto de camadas e notas ativas
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Camadas: $activeLayersCount/${shownLayers.size}",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = PianoMuted
            )
            Text(
                text = "Notas: ${pressedNotes.joinToString(", ") { noteName(it) }.ifBlank { "—" }}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (pressedNotes.isNotEmpty()) PianoCyanBright else PianoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Teclado com suporte a glissando e velocidade por altura do toque
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(PianoCardDark)
                .border(1.5.dp, PianoBorderIdle, RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val whiteCount = whiteNotes.size.coerceAtLeast(1)
            val kw = maxWidth / whiteCount.toFloat()
            val bw = kw * 0.64f
            val bh = maxHeight * 0.58f
            val blackHeightPx = totalHeightPx * 0.58f

            fun resolveMidiAt(pos: Offset): Int? {
                val x = pos.x.coerceIn(0f, totalWidthPx - 0.01f)
                val y = pos.y.coerceIn(0f, totalHeightPx)
                val whiteWidthPx = totalWidthPx / whiteCount.toFloat()
                val blackWidthPx = whiteWidthPx * 0.64f

                if (y <= blackHeightPx) {
                    for ((wIdx, midi) in blackNotes) {
                        val centerX = (wIdx + 1) * whiteWidthPx
                        val left = centerX - blackWidthPx / 2f
                        val right = centerX + blackWidthPx / 2f
                        if (x in left..right) {
                            return midi
                        }
                    }
                }

                val whiteIdx = (x / whiteWidthPx).toInt().coerceIn(0, whiteCount - 1)
                return whiteNotes.getOrNull(whiteIdx)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(whiteNotes, blackNotes, totalWidthPx, totalHeightPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val initialMidi = resolveMidiAt(down.position)
                            if (initialMidi != null) {
                                currentPointerMidi = initialMidi
                                val vel = velocityFromVerticalPos(down.position.y, totalHeightPx)
                                onPressNote(initialMidi, vel)
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    currentPointerMidi?.let { activeMidi ->
                                        onReleaseNote(activeMidi)
                                    }
                                    currentPointerMidi = null
                                    break
                                }

                                val nextMidi = resolveMidiAt(change.position)
                                if (nextMidi != currentPointerMidi) {
                                    currentPointerMidi?.let { prevMidi ->
                                        onReleaseNote(prevMidi)
                                    }
                                    currentPointerMidi = nextMidi
                                    if (nextMidi != null) {
                                        val vel = velocityFromVerticalPos(change.position.y, totalHeightPx)
                                        onPressNote(nextMidi, vel)
                                    }
                                }
                            }
                        }
                    }
            ) {
                Row(Modifier.fillMaxSize()) {
                    whiteNotes.forEach { midi ->
                        val isDown = pressedNotes.contains(midi) || currentPointerMidi == midi
                        val isC = midi % 12 == 0
                        val bg = if (isDown) {
                            Brush.verticalGradient(listOf(PianoAmber, Color(0xFFF59E0B)))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1)))
                        }
                        Box(
                            modifier = Modifier
                                .width(kw)
                                .fillMaxHeight()
                                .padding(horizontal = 0.5.dp)
                                .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .background(bg)
                        ) {
                            Text(
                                text = noteName(midi),
                                fontSize = 9.sp,
                                fontWeight = if (isC || isDown) FontWeight.ExtraBold else FontWeight.Medium,
                                color = when {
                                    isDown -> PianoInkDark
                                    isC -> Color(0xFF0284C7)
                                    else -> Color(0xFF334155)
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            )
                        }
                    }
                }

                blackNotes.forEach { (wIdx, midi) ->
                    val isDown = pressedNotes.contains(midi) || currentPointerMidi == midi
                    val bg = if (isDown) {
                        Brush.verticalGradient(listOf(PianoCyanBright, Color(0xFF0284C7)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16)))
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = kw * (wIdx + 1) - bw / 2f)
                            .width(bw)
                            .height(bh)
                            .zIndex(3f)
                            .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .background(bg)
                            .border(
                                width = 1.dp,
                                color = if (isDown) PianoCyanBright else Color(0xFF334155),
                                shape = RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                            ),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (isDown) {
                            Text(
                                text = noteName(midi),
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Bold,
                                color = PianoText,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
