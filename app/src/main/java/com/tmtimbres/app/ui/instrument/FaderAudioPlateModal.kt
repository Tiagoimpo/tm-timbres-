package com.tmtimbres.app.ui.instrument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.AudioDeviceEntry
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val PlateBg = Color(0xFF050811)
private val PlateCard = Color(0xFF0D1322)
private val PlateCardActive = Color(0xFF101D34)
private val PlateWell = Color(0xFF070B14)
private val PlateBorder = Color(0xFF1E2B42)
private val PlateCyan = Color(0xFF00E5FF)
private val PlateAmber = Color(0xFFFFB300)
private val PlateGreen = Color(0xFF00E676)
private val PlateRed = Color(0xFFFF1744)
private val PlateText = Color(0xFFF1F5F9)
private val PlateMuted = Color(0xFF64748B)
private val PlateInk = Color(0xFF050811)

private val PlateDialogShape = RoundedCornerShape(12.dp)
private val PlateCardShape = RoundedCornerShape(8.dp)
private val PlateBtnShape = RoundedCornerShape(6.dp)
private val PlateMiniBtnShape = RoundedCornerShape(5.dp)

internal fun formatPanLabel(pan: Float): String {
    val p = pan.coerceIn(-1f, 1f)
    if (abs(p) < 0.04f) return "C"
    val pct = (abs(p) * 100f).roundToInt()
    return if (p < 0f) "E$pct" else "D$pct"
}

@Composable
internal fun FaderAudioPlateModal(
    channelIndex: Int,
    channelMuted: Boolean,
    channelSolo: Boolean,
    channelPan: Float,
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioId: Int,
    bufferBursts: Int,
    latencyMs: Float,
    masterVol: Float,
    muted: Boolean,
    onRefreshAudio: () -> Unit,
    onSelectAudioDevice: (Int, Int) -> Unit,
    onChangeMasterVol: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleChannelMute: () -> Unit,
    onToggleChannelSolo: () -> Unit,
    onChangeChannelPan: (Float) -> Unit,
    onOpenChannelConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    val formattedLatency = String.format(Locale.getDefault(), "%.1f", latencyMs)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = PlateDialogShape,
            color = PlateBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, PlateCyan, PlateDialogShape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(PlateBtnShape)
                                .background(PlateCardActive)
                                .border(1.dp, PlateCyan, PlateBtnShape)
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "< VOLTAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateCyan
                            )
                        }

                        Text(
                            text = "P${channelIndex + 1} · ÁUDIO, MUTE, SOLO & PAN",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = PlateText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(PlateBtnShape)
                                .background(PlateCardActive)
                                .border(1.dp, PlateAmber, PlateBtnShape)
                                .clickable {
                                    onDismiss()
                                    onOpenChannelConfig()
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "CFG P${channelIndex + 1}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateAmber
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(PlateBtnShape)
                                .background(PlateWell)
                                .border(1.dp, PlateGreen, PlateBtnShape)
                                .clickable(onClick = onRefreshAudio)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "ATUALIZAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateGreen
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PlateCardShape)
                            .background(PlateCard)
                            .border(1.dp, PlateBorder, PlateCardShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CANAL P${channelIndex + 1} · MUTE, SOLO & PAN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = PlateCyan
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(PlateBtnShape)
                                    .background(if (channelMuted) PlateRed else PlateWell)
                                    .border(1.dp, if (channelMuted) PlateRed else PlateBorder, PlateBtnShape)
                                    .clickable(onClick = onToggleChannelMute)
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (channelMuted) "MUTE: ON" else "MUTE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (channelMuted) PlateText else PlateRed
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(PlateBtnShape)
                                    .background(if (channelSolo) PlateAmber else PlateWell)
                                    .border(1.dp, PlateAmber, PlateBtnShape)
                                    .clickable(onClick = onToggleChannelSolo)
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (channelSolo) "SOLO: ON" else "SOLO",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (channelSolo) PlateInk else PlateAmber
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(PlateBtnShape)
                                    .background(PlateWell)
                                    .border(1.dp, PlateCyan, PlateBtnShape)
                                    .clickable { onChangeChannelPan(0f) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "PAN: ${formatPanLabel(channelPan)}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = PlateCyan
                                )
                            }
                        }

                        Slider(
                            value = channelPan.coerceIn(-1f, 1f),
                            valueRange = -1f..1f,
                            onValueChange = onChangeChannelPan,
                            colors = SliderDefaults.colors(
                                thumbColor = PlateAmber,
                                activeTrackColor = PlateAmber,
                                inactiveTrackColor = PlateWell
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PlateCardShape)
                            .background(PlateCard)
                            .border(1.dp, PlateBorder, PlateCardShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SAÍDA DE ÁUDIO (PLACA USB / DISPOSITIVO)",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = PlateMuted
                        )

                        if (audioDevices.isEmpty()) {
                            Text(
                                text = "Nenhuma saída listada. Toque em ATUALIZAR.",
                                fontSize = 10.sp,
                                color = PlateMuted
                            )
                        } else {
                            audioDevices.forEach { dev ->
                                val isSelected = dev.id == selectedAudioId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(PlateBtnShape)
                                        .background(if (isSelected) PlateCardActive else PlateWell)
                                        .border(
                                            width = if (isSelected) 1.2.dp else 1.dp,
                                            color = if (isSelected) PlateCyan else PlateBorder,
                                            shape = PlateBtnShape
                                        )
                                        .clickable { onSelectAudioDevice(dev.id, bufferBursts) }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = dev.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) PlateCyan else PlateText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isSelected) "ATIVO" else "USAR",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isSelected) PlateGreen else PlateMuted
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PlateCardShape)
                            .background(PlateCard)
                            .border(1.dp, PlateBorder, PlateCardShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "BUFFER (${bufferBursts}x)",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateMuted
                            )
                            Text(
                                text = "LATÊNCIA: $formattedLatency ms",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateGreen
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..6).forEach { b ->
                                val active = b == bufferBursts
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(PlateBtnShape)
                                        .background(if (active) PlateCyan else PlateWell)
                                        .border(1.dp, if (active) PlateCyan else PlateBorder, PlateBtnShape)
                                        .clickable { onSelectAudioDevice(selectedAudioId, b) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${b}x",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (active) PlateInk else PlateText
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MASTER: ${(masterVol * 100f).roundToInt()}%",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = PlateText
                            )
                            Box(
                                modifier = Modifier
                                    .clip(PlateMiniBtnShape)
                                    .background(if (muted) PlateRed else PlateWell)
                                    .border(1.dp, if (muted) PlateRed else PlateAmber, PlateMiniBtnShape)
                                    .clickable(onClick = onToggleMute)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (muted) "DESMUTAR" else "MUTE MASTER",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (muted) PlateText else PlateAmber
                                )
                            }
                        }

                        Slider(
                            value = masterVol.coerceIn(0f, 1f),
                            onValueChange = onChangeMasterVol,
                            colors = SliderDefaults.colors(
                                thumbColor = PlateCyan,
                                activeTrackColor = PlateCyan,
                                inactiveTrackColor = PlateWell
                            )
                        )
                    }
                }
            }
        }
    }
}
