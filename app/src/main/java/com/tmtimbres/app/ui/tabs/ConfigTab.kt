package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.network.AppUpdateInfo
import kotlin.math.roundToInt

private val BgCanvas = Color(0xFF090D14)
private val CardSurface = Color(0xFF121A26)
private val CardElevated = Color(0xFF182232)
private val BorderSubtle = Color(0xFF263449)
private val AmberMain = Color(0xFFFFB300)
private val AmberSoft = Color(0xFFFFD54F)
private val CyanAccent = Color(0xFF29B6F6)
private val GreenAccent = Color(0xFF22C55E)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFFCBD5E1)
private val DarkInk = Color(0xFF090C10)

private fun resolveUpdateUrl(info: AppUpdateInfo?): String {
    if (info == null) return ""
    val candidates = listOf("downloadUrl", "url", "apkUrl", "updateUrl")
    for (prop in candidates) {
        val value = runCatching {
            val getterName = "get" + prop.replaceFirstChar { it.uppercase() }
            val method = info.javaClass.methods.firstOrNull { it.name == getterName && it.parameterCount == 0 }
            method?.invoke(info) as? String
        }.getOrNull()
        if (!value.isNullOrBlank()) return value
    }
    return ""
}

@Composable
private fun ConfigSectionCard(
    title: String,
    badge: String? = null,
    badgeColor: Color = CyanAccent,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AmberSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            badge?.let {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .border(1.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = it,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun ConfigTab(
    configSection: String,
    onOpenSection: (String) -> Unit,
    activeProf: String,
    lastMidiSignal: String,
    autoMidi: Boolean,
    onToggleAutoMidi: (Boolean) -> Unit,
    profileNames: List<String>,
    onSwitchProfile: (String) -> Unit,
    newName: String,
    onNewNameChange: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    midiDevices: List<MidiDeviceEntry>,
    activeMidiIds: List<Int>,
    onToggleMidiDevice: (MidiDeviceEntry, Boolean) -> Unit,
    onRefreshMidi: () -> Unit,
    onOpenBackup: () -> Unit,
    activeScene: String,
    orient: String,
    onSelectOrientation: (String) -> Unit,
    onSaveScene: (String) -> Unit,
    sceneNames: List<String>,
    onApplySceneAndReturn: (String) -> Unit,
    chords: String,
    onChordsChange: (String) -> Unit,
    onSaveChords: () -> Unit,
    ytQuery: String,
    onYtQueryChange: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onSearchYouTube: (String) -> Unit,
    latencyMs: Float,
    bufferBursts: Int,
    onSelectBufferBursts: (Int) -> Unit,
    masterVol: Float,
    muted: Boolean,
    onMasterVolChange: (Float) -> Unit,
    onMasterVolDone: () -> Unit,
    concurrent: Boolean,
    onToggleConcurrent: (Boolean) -> Unit,
    audioDevices: List<AudioDeviceEntry>,
    audioId: Int,
    onSelectAudioId: (Int) -> Unit,
    onRefreshAudio: () -> Unit,
    remoteUpdate: AppUpdateInfo?,
    localVersionCode: Int,
    onOpenUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val section = remember(configSection) {
        when (configSection) {
            "midi" -> "midi"
            "backup" -> "backup"
            else -> "audio"
        }
    }

    val externalDevice = remember(audioDevices) {
        audioDevices.firstOrNull { dev ->
            val label = dev.label.lowercase()
            dev.id != 0 &&
                "alto-falante" !in label &&
                "speaker" !in label &&
                ("usb" in label || "placa" in label || "interface" in label || "dac" in label || "fone" in label || "headset" in label || "extern" in label || "bluetooth" in label)
        }
    }

    val speakerDevice = remember(audioDevices) {
        audioDevices.firstOrNull { dev ->
            val label = dev.label.lowercase()
            "alto-falante" in label || "speaker" in label || dev.id == 0
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgCanvas)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Navegação de seções + resumo rápido
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "audio" to "Áudio & Latência",
                "midi" to "MIDI",
                "backup" to "Backup"
            ).forEach { (key, label) ->
                val selected = section == key
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) AmberMain else CardSurface)
                        .border(1.dp, if (selected) AmberSoft else BorderSubtle, RoundedCornerShape(9.dp))
                        .clickable { onOpenSection(key) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) DarkInk else TextPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (section) {
                "midi" -> {
                    ConfigSectionCard(
                        title = "PERFIL & SINAL MIDI",
                        badge = lastMidiSignal.ifBlank { "AGUARDANDO" },
                        badgeColor = if (lastMidiSignal.isNotBlank()) GreenAccent else CyanAccent
                    ) {
                        Text(
                            text = "Perfil ativo: ${activeProf.ifBlank { "Padrão" }}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Conexão automática MIDI",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Conecta automaticamente ao plugar o controlador",
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = autoMidi,
                                onCheckedChange = onToggleAutoMidi,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = DarkInk,
                                    checkedTrackColor = AmberMain
                                )
                            )
                        }

                        if (profileNames.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                profileNames.forEach { pName ->
                                    val isCurrent = pName == activeProf
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isCurrent) AmberMain else CardElevated)
                                            .border(1.dp, if (isCurrent) AmberSoft else BorderSubtle, RoundedCornerShape(8.dp))
                                            .clickable { onSwitchProfile(pName) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = pName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCurrent) DarkInk else TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newName,
                                onValueChange = onNewNameChange,
                                singleLine = true,
                                label = { Text("Novo perfil MIDI", fontSize = 11.sp) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedBorderColor = AmberMain,
                                    unfocusedBorderColor = BorderSubtle,
                                    focusedLabelColor = AmberSoft,
                                    unfocusedLabelColor = TextSecondary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val clean = newName.trim()
                                    if (clean.isNotEmpty()) {
                                        onCreateProfile(clean)
                                        onNewNameChange("")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberMain)
                            ) {
                                Text("Criar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkInk)
                            }
                        }
                    }

                    ConfigSectionCard(
                        title = "DISPOSITIVOS MIDI CONECTADOS",
                        badge = "${activeMidiIds.size} ATIVOS",
                        badgeColor = AmberSoft
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = onRefreshMidi) {
                                Text("Atualizar MIDI", fontSize = 11.sp, color = TextPrimary)
                            }
                        }

                        if (midiDevices.isEmpty()) {
                            Text(
                                text = "Nenhum dispositivo MIDI detectado no momento.",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        } else {
                            midiDevices.forEach { dev ->
                                val connected = dev.id in activeMidiIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardElevated)
                                        .border(1.dp, if (connected) AmberMain else BorderSubtle, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name.ifBlank { "Controlador MIDI #${dev.id}" },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (connected) "Conectado" else "Desconectado",
                                            fontSize = 10.sp,
                                            color = if (connected) GreenAccent else TextSecondary
                                        )
                                    }
                                    Switch(
                                        checked = connected,
                                        onCheckedChange = { onToggleMidiDevice(dev, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = DarkInk,
                                            checkedTrackColor = AmberMain
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                "backup" -> {
                    ConfigSectionCard(
                        title = "BACKUP & RESTAURAÇÃO",
                        badge = "JSON",
                        badgeColor = AmberSoft
                    ) {
                        Text(
                            text = "Exporte ou restaure seus perfis MIDI e configurações de forma rápida.",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onOpenBackup,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberMain)
                        ) {
                            Text(
                                text = "Abrir Backup JSON",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkInk
                            )
                        }
                    }

                    val updateUrl = resolveUpdateUrl(remoteUpdate)
                    if (remoteUpdate != null && remoteUpdate.versionCode > localVersionCode && updateUrl.isNotBlank()) {
                        ConfigSectionCard(
                            title = "ATUALIZAÇÃO DISPONÍVEL",
                            badge = "v${remoteUpdate.versionCode}",
                            badgeColor = CyanAccent
                        ) {
                            Text(
                                text = "Há uma nova versão do aplicativo disponível.",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { onOpenUpdateUrl(updateUrl) },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberMain)
                            ) {
                                Text(
                                    text = "Baixar Atualização",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkInk
                                )
                            }
                        }
                    }
                }

                else -> {
                    ConfigSectionCard(
                        title = "SAÍDA DE ÁUDIO & LATÊNCIA",
                        badge = "LATÊNCIA: ${latencyMs.roundToInt()} ms",
                        badgeColor = CyanAccent
                    ) {
                        Text(
                            text = "Prioridade: Placa / Saída Externa -> Alto-falante do Celular",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val extSelected = externalDevice != null && audioId == externalDevice.id
                            val spkSelected = speakerDevice != null && audioId == speakerDevice.id

                            Button(
                                onClick = {
                                    externalDevice?.let { onSelectAudioId(it.id) } ?: onRefreshAudio()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (extSelected) AmberMain else CardElevated,
                                    contentColor = if (extSelected) DarkInk else TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = if (externalDevice != null) "Placa Externa" else "Placa Externa (Auto)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            FilledTonalButton(
                                onClick = {
                                    speakerDevice?.let { onSelectAudioId(it.id) } ?: onSelectAudioId(0)
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (spkSelected) AmberMain else CardElevated,
                                    contentColor = if (spkSelected) DarkInk else TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = "Alto-falante Celular",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = onRefreshAudio,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = "Atualizar Áudio",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            }
                        }

                        if (audioDevices.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                audioDevices.forEach { dev ->
                                    val selected = dev.id == audioId
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) AmberMain.copy(alpha = 0.20f) else CardElevated)
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) AmberMain else BorderSubtle,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onSelectAudioId(dev.id) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = dev.label.ifBlank { "Saída #${dev.id}" },
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) AmberSoft else TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ConfigSectionCard(
                        title = "VOLUME, BUFFER & RESPOSTA",
                        badge = "BURSTS: $bufferBursts",
                        badgeColor = AmberSoft
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Volume Mestre",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = if (muted) "MUDO (0%)" else "${(masterVol * 100).roundToInt()}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberSoft
                            )
                        }
                        Slider(
                            value = if (muted) 0f else masterVol.coerceIn(0f, 1f),
                            onValueChange = onMasterVolChange,
                            onValueChangeFinished = onMasterVolDone,
                            colors = SliderDefaults.colors(
                                thumbColor = AmberSoft,
                                activeTrackColor = AmberMain,
                                inactiveTrackColor = CardElevated
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Buffer / Bursts",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Menor = menor latência | Maior = mais estabilidade",
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = "$bufferBursts",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CyanAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Baixa (1)" to 1,
                                "Equilibrado (2)" to 2,
                                "Estável (4)" to 4
                            ).forEach { (presetLabel, burstVal) ->
                                val isPresetActive = bufferBursts == burstVal
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (isPresetActive) CyanAccent.copy(alpha = 0.20f) else CardElevated)
                                        .border(
                                            1.dp,
                                            if (isPresetActive) CyanAccent else BorderSubtle,
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable { onSelectBufferBursts(burstVal) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = presetLabel,
                                        fontSize = 10.sp,
                                        fontWeight = if (isPresetActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetActive) CyanAccent else TextPrimary
                                    )
                                }
                            }
                        }

                        Slider(
                            value = bufferBursts.coerceIn(1, 6).toFloat(),
                            valueRange = 1f..6f,
                            steps = 4,
                            onValueChange = { onSelectBufferBursts(it.roundToInt().coerceIn(1, 6)) },
                            colors = SliderDefaults.colors(
                                thumbColor = CyanAccent,
                                activeTrackColor = CyanAccent,
                                inactiveTrackColor = CardElevated
                            )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardElevated)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Áudio Concorrente",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Permite som junto com outros apps de áudio",
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = concurrent,
                                onCheckedChange = onToggleConcurrent,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = DarkInk,
                                    checkedTrackColor = AmberMain
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
