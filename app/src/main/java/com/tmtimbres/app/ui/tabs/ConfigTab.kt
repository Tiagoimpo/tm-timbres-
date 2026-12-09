package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.AudioDeviceEntry
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.ui.KontaktModuleCard

@Composable
fun ConfigTab(
    audioDevices: List<AudioDeviceEntry>,
    selectedAudioDeviceId: Int,
    onSelectAudioDevice: (Int) -> Unit,
    bufferBursts: Int,
    onChangeBufferBursts: (Int) -> Unit,
    autoConnectMidi: Boolean,
    onToggleAutoConnectMidi: () -> Unit,
    concurrentAudioMode: Boolean,
    onToggleConcurrentAudioMode: () -> Unit,
    midiDevices: List<MidiDeviceEntry>,
    connectedMidiIds: Set<Int>,
    onToggleMidiDevice: (MidiDeviceEntry) -> Unit,
    onRescanMidi: () -> Unit,
    orientationMode: String,
    onChangeOrientationMode: (String) -> Unit,
    geminiApiKey: String,
    onSaveGeminiApiKey: (String) -> Unit,
    backupJsonText: String,
    onGenerateBackup: () -> Unit,
    onRestoreBackup: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var apiKeyInput by remember(geminiApiKey) { mutableStateOf(geminiApiKey) }
    var backupInput by remember(backupJsonText) { mutableStateOf(backupJsonText) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        KontaktModuleCard(title = "ÁUDIO & LATÊNCIA", badge = "BURSTS: $bufferBursts", accent = Color(0xFF4FC3F7)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedAudioDeviceId == -1,
                    onClick = { onSelectAudioDevice(-1) },
                    label = { Text("Saída Padrão", fontSize = 10.sp) }
                )
                audioDevices.forEach { dev ->
                    FilterChip(
                        selected = selectedAudioDeviceId == dev.id,
                        onClick = { onSelectAudioDevice(dev.id) },
                        label = {
                            Text(
                                if (dev.isUsbPlate) "USB • ${dev.label}" else dev.label,
                                fontSize = 10.sp
                            )
                        }
                    )
                }
            }

            Text("Buffer / Bursts: $bufferBursts", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = bufferBursts.toFloat(),
                onValueChange = { onChangeBufferBursts(it.toInt().coerceIn(1, 6)) },
                valueRange = 1f..6f
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = concurrentAudioMode,
                    onClick = onToggleConcurrentAudioMode,
                    label = { Text("Áudio Concorrente", fontSize = 10.sp) }
                )
            }
        }

        KontaktModuleCard(title = "DISPOSITIVOS MIDI", badge = "${connectedMidiIds.size} LIGADOS", accent = Color(0xFFFFB300)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = autoConnectMidi,
                    onClick = onToggleAutoConnectMidi,
                    label = { Text("Auto-conectar MIDI", fontSize = 10.sp) }
                )
                OutlinedButton(onClick = onRescanMidi) {
                    Text("Atualizar MIDI", fontSize = 11.sp)
                }
            }

            if (midiDevices.isEmpty()) {
                Text("Nenhum controlador MIDI detetado.", fontSize = 11.sp, color = Color(0xFF94A3B8))
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    midiDevices.forEach { mDev ->
                        val isConn = connectedMidiIds.contains(mDev.id)
                        FilterChip(
                            selected = isConn,
                            onClick = { onToggleMidiDevice(mDev) },
                            label = { Text(mDev.name, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        KontaktModuleCard(title = "ECRÃ & ORIENTAÇÃO", badge = orientationMode.uppercase(), accent = Color(0xFF66BB6A)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("auto" to "Auto", "landscape" to "Horizontal", "portrait" to "Vertical").forEach { (mode, lbl) ->
                    FilterChip(
                        selected = orientationMode == mode,
                        onClick = { onChangeOrientationMode(mode) },
                        label = { Text(lbl, fontSize = 10.sp) }
                    )
                }
            }
        }

        KontaktModuleCard(title = "CHAVE GEMINI (IA)", badge = if (geminiApiKey.isNotBlank()) "CONFIGURADA" else "VAZIA", accent = Color(0xFFA78BFA)) {
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                singleLine = true,
                label = { Text("Gemini API Key") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = { onSaveGeminiApiKey(apiKeyInput.trim()) }) {
                Text("Guardar Chave")
            }
        }

        KontaktModuleCard(title = "BACKUP & RESTAURO", badge = "JSON", accent = Color(0xFFFF7043)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onGenerateBackup) {
                    Text("Gerar Backup")
                }
                Button(onClick = { if (backupInput.isNotBlank()) onRestoreBackup(backupInput) }) {
                    Text("Restaurar")
                }
            }
            OutlinedTextField(
                value = backupInput,
                onValueChange = { backupInput = it },
                label = { Text("JSON de backup (perfis e cenas)") },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
