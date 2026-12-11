package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

enum class DawSourceMode {
    TIMBRE_SLOT,
    MIC_VOICE
}

data class DawTrackFxState(
    val reverbEnabled: Boolean = true,
    val reverbMix: Float = 0.25f,
    val compressorEnabled: Boolean = true,
    val compressorAmount: Float = 0.45f
)

data class DawClipUi(
    val id: String,
    val label: String,
    val startMs: Long,
    val durationMs: Long,
    val peaks: List<Float> = listOf(0.3f, 0.8f, 0.5f, 0.9f, 0.4f, 0.7f, 0.2f, 0.6f)
)

data class DawChannelUi(
    val id: Int,
    val title: String,
    val sourceMode: DawSourceMode = DawSourceMode.TIMBRE_SLOT,
    val linkedSlotIndex: Int = 0, // 0..7 -> P1..P8
    val armed: Boolean = false,
    val solo: Boolean = false,
    val muted: Boolean = false,
    val eventCount: Int = 0,
    val fx: DawTrackFxState = DawTrackFxState(),
    val clips: List<DawClipUi> = emptyList()
)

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
    projectName: String,
    onProjectNameChange: (String) -> Unit,
    positionMs: Long,
    isRecording: Boolean,
    isPlaying: Boolean,
    layers: List<LayerUiState>,
    channels: List<DawChannelUi>,
    onRecordToggle: () -> Unit,
    onPlayToggle: () -> Unit,
    onStop: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onSaveProject: () -> Unit,
    onExportWav: () -> Unit,
    onToggleArm: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onCycleSourceOrSlot: (Int) -> Unit,
    onUpdateFx: (Int, DawTrackFxState) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedChannelId by remember { mutableStateOf(channels.firstOrNull()?.id ?: 1) }
    var fxEditingChannelId by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DawBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra superior de transporte, nome do projeto, salvar e exportar WAV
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
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "PROJETO / WAV",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = DawMuted
                )
                Text(
                    text = projectName,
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
                    color = if (isRecording) DawRed else DawCyan
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isRecording) Color(0xFF7F1D1D) else DawRed)
                    .clickable(onClick = onRecordToggle)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isRecording) "● GRAVANDO" else "● REC",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isPlaying) DawAmber else DawGreen)
                    .clickable(onClick = onPlayToggle)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isPlaying) "PAUSAR" else "PLAY",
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
                    .clickable(onClick = onStop)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "STOP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = DawText
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawWell)
                    .border(1.dp, DawCyan.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .clickable(onClick = onSaveProject)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "SALVAR PROJ",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = DawCyan
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DawAmber)
                    .clickable(onClick = onExportWav)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "EXPORTAR WAV",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }
        }

        // Lista de canais com controles de ligação ao Fader/Mic, FX e linha do tempo com ondas
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            channels.forEach { ch ->
                val isSelected = ch.id == selectedChannelId
                val linkedLayer = layers.getOrNull(ch.linkedSlotIndex)
                val sourceBadge = if (ch.sourceMode == DawSourceMode.MIC_VOICE) {
                    "MIC / VOZ"
                } else {
                    val pName = linkedLayer?.presetName?.takeIf { it.isNotBlank() } ?: "Sem Timbre"
                    "P${ch.linkedSlotIndex + 1}: $pName"
                }
                val fxCount = (if (ch.fx.reverbEnabled) 1 else 0) + (if (ch.fx.compressorEnabled) 1 else 0)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) DawCardActive else DawCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) DawAmber else DawBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedChannelId = ch.id }
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Coluna esquerda do canal: nome, origem (Fader P1..P8 ou Voz/Mic), ARM/S/M e FX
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
                                text = ch.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DawText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${ch.eventCount} ev",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (ch.eventCount > 0) DawCyan else DawAmber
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
                                    .background(if (ch.armed) DawRed else DawWell)
                                    .border(1.dp, if (ch.armed) DawRed else DawBorder, RoundedCornerShape(5.dp))
                                    .clickable { onToggleArm(ch.id) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "ARM",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (ch.armed) Color.White else DawMuted
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (ch.solo) DawAmber else DawWell)
                                    .border(1.dp, if (ch.solo) DawAmber else DawBorder, RoundedCornerShape(5.dp))
                                    .clickable { onToggleSolo(ch.id) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "S",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ch.solo) Color.Black else DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (ch.muted) DawRed.copy(alpha = 0.25f) else DawWell)
                                    .border(1.dp, if (ch.muted) DawRed else DawBorder, RoundedCornerShape(5.dp))
                                    .clickable { onToggleMute(ch.id) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "M",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ch.muted) DawRed else DawText
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (fxCount > 0) Color(0xFF0D2838) else DawWell)
                                    .border(
                                        1.dp,
                                        if (fxCount > 0) DawCyan else DawBorder,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable { fxEditingChannelId = ch.id }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "FX ($fxCount)",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (fxCount > 0) DawCyan else DawText
                                )
                            }
                        }

                        // Botão para alternar entre Slots dos Faders (P1..P8) ou Voz/Mic
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(DawWell)
                                .border(1.dp, DawBorder, RoundedCornerShape(6.dp))
                                .clickable { onCycleSourceOrSlot(ch.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = sourceBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (ch.sourceMode == DawSourceMode.MIC_VOICE) DawCyan else DawAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Grade da timeline com ondas de gravação + cursor de reprodução (toque para posicionar)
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

                            ch.clips.forEach { clip ->
                                val startX = ((clip.startMs.toFloat() / totalWindowMs) * size.width)
                                    .coerceIn(0f, size.width)
                                val widthPx = ((clip.durationMs.toFloat() / totalWindowMs) * size.width)
                                    .coerceAtLeast(16f)
                                    .coerceAtMost(size.width - startX)

                                drawRect(
                                    color = Color(0xFF0A2A3D),
                                    topLeft = Offset(startX, 8f),
                                    size = androidx.compose.ui.geometry.Size(widthPx, size.height - 16f)
                                )

                                val waveList = clip.peaks.ifEmpty { listOf(0.4f, 0.8f, 0.5f, 0.7f) }
                                val barStep = widthPx / waveList.size.coerceAtLeast(1)
                                waveList.forEachIndexed { wIdx, amp ->
                                    val hBar = (amp.coerceIn(0.1f, 1f) * (size.height - 24f))
                                    val cx = startX + (wIdx + 0.5f) * barStep
                                    val topY = (size.height - hBar) / 2f
                                    drawLine(
                                        color = DawCyan,
                                        start = Offset(cx, topY),
                                        end = Offset(cx, topY + hBar),
                                        strokeWidth = 2f
                                    )
                                }
                            }

                            val playheadX = ((positionMs.toFloat() / totalWindowMs) * size.width)
                                .coerceIn(0f, size.width)
                            drawLine(
                                color = if (isRecording) DawRed else DawAmber,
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

    // Diálogo de efeitos (Reverb e Compressor) do canal selecionado
    val editingChannel = channels.firstOrNull { it.id == fxEditingChannelId }
    if (editingChannel != null) {
        var revOn by remember(editingChannel.id) { mutableStateOf(editingChannel.fx.reverbEnabled) }
        var revMix by remember(editingChannel.id) { mutableFloatStateOf(editingChannel.fx.reverbMix) }
        var compOn by remember(editingChannel.id) { mutableStateOf(editingChannel.fx.compressorEnabled) }
        var compAmt by remember(editingChannel.id) { mutableFloatStateOf(editingChannel.fx.compressorAmount) }

        AlertDialog(
            onDismissRequest = { fxEditingChannelId = null },
            containerColor = DawCard,
            title = {
                Text(
                    text = "Efeitos (FX) — ${editingChannel.title}",
                    color = DawText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reverb", color = DawText, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (revOn) DawCyan else DawWell)
                                .clickable { revOn = !revOn }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (revOn) "LIGADO" else "DESLIGADO",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (revOn) Color.Black else DawMuted
                            )
                        }
                    }
                    Slider(
                        value = revMix,
                        onValueChange = { revMix = it },
                        enabled = revOn
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Compressor", color = DawText, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (compOn) DawAmber else DawWell)
                                .clickable { compOn = !compOn }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (compOn) "LIGADO" else "DESLIGADO",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (compOn) Color.Black else DawMuted
                            )
                        }
                    }
                    Slider(
                        value = compAmt,
                        onValueChange = { compAmt = it },
                        enabled = compOn
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateFx(
                        editingChannel.id,
                        DawTrackFxState(
                            reverbEnabled = revOn,
                            reverbMix = revMix,
                            compressorEnabled = compOn,
                            compressorAmount = compAmt
                        )
                    )
                    fxEditingChannelId = null
                }) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { fxEditingChannelId = null }) {
                    Text("Cancelar", color = DawMuted)
                }
            }
        )
    }
}
