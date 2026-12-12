package com.tmtimbres.app.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import kotlin.math.roundToInt

private val PanelBg = Color(0xFF050811)
private val PanelCard = Color(0xFF0D1322)
private val PanelActive = Color(0xFF101D34)
private val PanelWell = Color(0xFF070B14)
private val PanelBorder = Color(0xFF1E2B42)
private val AccentCyan = Color(0xFF00E5FF)
private val AccentAmber = Color(0xFFFFB300)
private val AccentGreen = Color(0xFF00E676)
private val AccentRed = Color(0xFFFF1744)
private val TextMain = Color(0xFFF1F5F9)
private val TextSub = Color(0xFF64748B)
private val InkDark = Color(0xFF050811)

data class MidiPortOption(
    val id: Int,
    val label: String
)

@Composable
fun StartupAudioMidiConfirmDialog(
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioId: Int,
    midiPorts: List<MidiPortOption>,
    selectedMidiId: Int,
    onRefreshDevices: () -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectMidi: (Int) -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit
) {
    Dialog(
        onDismissRequest = onSkip,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(12.dp),
            color = PanelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, AccentGreen, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CONFIRMAR PLACA DE ÁUDIO & MIDI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AccentGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(PanelWell)
                            .border(1.dp, AccentCyan, RoundedCornerShape(6.dp))
                            .clickable(onClick = onRefreshDevices)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "ATUALIZAR",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = AccentCyan
                        )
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "1. QUAL PLACA / SAÍDA DE ÁUDIO USAR?",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AccentCyan
                        )

                        if (audioDevices.isEmpty()) {
                            Text(
                                text = "Nenhuma saída detectada. Conecte a placa USB e toque em ATUALIZAR.",
                                fontSize = 10.sp,
                                color = TextSub
                            )
                        } else {
                            audioDevices.forEach { dev ->
                                val active = dev.id == selectedAudioId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) PanelActive else PanelWell)
                                        .border(
                                            width = if (active) 1.3.dp else 1.dp,
                                            color = if (active) AccentGreen else PanelBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onSelectAudio(dev.id) }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (dev.isUsbPlate) "USB: ${dev.label}" else dev.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) AccentGreen else TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (active) "SELECIONADA" else "ESCOLHER",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (active) AccentGreen else TextSub
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "2. QUAL CONTROLADOR / PORTA MIDI USAR?",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AccentAmber
                        )

                        val noneActive = selectedMidiId == -1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (noneActive) PanelActive else PanelWell)
                                .border(
                                    width = if (noneActive) 1.2.dp else 1.dp,
                                    color = if (noneActive) AccentGreen else PanelBorder,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onSelectMidi(-1) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sem controlador MIDI (usar teclado na tela)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (noneActive) AccentGreen else TextMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (noneActive) "OK" else "USAR",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (noneActive) AccentGreen else TextSub
                            )
                        }

                        midiPorts.forEach { port ->
                            val active = port.id == selectedMidiId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) PanelActive else PanelWell)
                                    .border(
                                        width = if (active) 1.3.dp else 1.dp,
                                        color = if (active) AccentGreen else PanelBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectMidi(port.id) }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "MIDI: ${port.label}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) AccentGreen else TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (active) "SELECIONADO" else "ESCOLHER",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (active) AccentGreen else TextSub
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelWell)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                            .clickable(onClick = onSkip)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "DEPOIS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = TextSub
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AccentGreen)
                            .clickable(onClick = onConfirm)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CONFIRMAR E ATIVAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = InkDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioMidiDialog(
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioId: Int,
    midiPorts: List<MidiPortOption> = emptyList(),
    selectedMidiId: Int = -1,
    isConfirmedReady: Boolean = false,
    bufferBursts: Int,
    latencyMs: Float,
    masterVol: Float,
    muted: Boolean,
    midiStatusText: String,
    isListeningMidi: Boolean,
    onRefreshAudio: () -> Unit,
    onSelectAudioDevice: (Int, Int) -> Unit,
    onSelectMidiPort: (Int) -> Unit = {},
    onConfirmSetup: () -> Unit = {},
    onChangeMasterVol: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onCancelMidiLearn: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(12.dp),
            color = PanelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        1.5.dp,
                        if (isConfirmedReady) AccentGreen else AccentCyan,
                        RoundedCornerShape(12.dp)
                    )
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
                                .clip(RoundedCornerShape(6.dp))
                                .background(PanelActive)
                                .border(1.dp, AccentCyan, RoundedCornerShape(6.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "< VOLTAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isConfirmedReady) AccentGreen else AccentAmber)
                        )

                        Text(
                            text = if (isConfirmedReady) "ÁUDIO & MIDI · PRONTO" else "CONFIGURAÇÃO DE ÁUDIO & MIDI",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isConfirmedReady) AccentGreen else TextMain,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isConfirmedReady) AccentGreen else PanelWell)
                                .border(1.dp, AccentGreen, RoundedCornerShape(6.dp))
                                .clickable(onClick = onConfirmSetup)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isConfirmedReady) "CONFIRMADO" else "CONFIRMAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isConfirmedReady) InkDark else AccentGreen
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(PanelWell)
                                .border(1.dp, AccentCyan, RoundedCornerShape(6.dp))
                                .clickable(onClick = onRefreshAudio)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "ATUALIZAR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SAÍDA DE ÁUDIO / PLACA USB",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AccentCyan
                        )

                        if (audioDevices.isEmpty()) {
                            Text(
                                text = "Nenhuma saída encontrada. Ligue a placa ou toque em ATUALIZAR.",
                                fontSize = 10.sp,
                                color = TextSub
                            )
                        } else {
                            audioDevices.forEach { dev ->
                                val isSelected = dev.id == selectedAudioId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) PanelActive else PanelWell)
                                        .border(
                                            width = if (isSelected) 1.2.dp else 1.dp,
                                            color = if (isSelected) AccentGreen else PanelBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onSelectAudioDevice(dev.id, bufferBursts) }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (dev.isUsbPlate) "USB: ${dev.label}" else dev.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) AccentGreen else TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isSelected) "ATIVO" else "USAR",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isSelected) AccentGreen else TextSub
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PORTAS / CONTROLADORES MIDI",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = AccentAmber
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selectedMidiId == -1) PanelActive else PanelWell)
                                .border(
                                    width = 1.dp,
                                    color = if (selectedMidiId == -1) AccentGreen else PanelBorder,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onSelectMidiPort(-1) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sem controlador MIDI",
                                fontSize = 10.sp,
                                color = if (selectedMidiId == -1) AccentGreen else TextMain
                            )
                            Text(
                                text = if (selectedMidiId == -1) "ATIVO" else "USAR",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (selectedMidiId == -1) AccentGreen else TextSub
                            )
                        }

                        midiPorts.forEach { port ->
                            val isSelected = port.id == selectedMidiId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) PanelActive else PanelWell)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) AccentGreen else PanelBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectMidiPort(port.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = port.label,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) AccentGreen else TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (isSelected) "ATIVO" else "USAR",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isSelected) AccentGreen else TextSub
                                )
                            }
                        }

                        Text(
                            text = midiStatusText,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextMain
                        )

                        if (isListeningMidi) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AccentAmber)
                                    .clickable(onClick = onCancelMidiLearn)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "CANCELAR MIDI LEARN",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = InkDark
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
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
                                color = TextSub
                            )
                            Text(
                                text = "LATÊNCIA: ${String.format("%.1f", latencyMs)} ms",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentGreen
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
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) AccentCyan else PanelWell)
                                        .border(1.dp, if (active) AccentCyan else PanelBorder, RoundedCornerShape(6.dp))
                                        .clickable { onSelectAudioDevice(selectedAudioId, b) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${b}x",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (active) InkDark else TextMain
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
                                color = TextMain
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (muted) AccentRed else PanelWell)
                                    .border(1.dp, if (muted) AccentRed else AccentAmber, RoundedCornerShape(5.dp))
                                    .clickable(onClick = onToggleMute)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (muted) "DESMUTAR" else "MUTE MASTER",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (muted) TextMain else AccentAmber
                                )
                            }
                        }

                        Slider(
                            value = masterVol.coerceIn(0f, 1f),
                            onValueChange = onChangeMasterVol,
                            colors = SliderDefaults.colors(
                                thumbColor = AccentCyan,
                                activeTrackColor = AccentCyan,
                                inactiveTrackColor = PanelWell
                            )
                        )
                    }
                }
            }
        }
    }
}
