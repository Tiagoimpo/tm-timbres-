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
import com.tmtimbres.app.network.AppUpdateInfo
import com.tmtimbres.app.ui.KontaktModuleCard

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
    var apiKeyDraft by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "audio" to "Áudio",
                "midi" to "MIDI",
                "cenas" to "Cenas & Tela",
                "estudo" to "Cifras & IA",
                "sistema" to "Sistema"
            ).forEach { (sec, lbl) ->
                FilterChip(
                    selected = configSection == sec,
                    onClick = { onOpenSection(sec) },
                    label = { Text(lbl, fontSize = 10.sp) }
                )
            }
        }

        KontaktModuleCard(
            title = "ÁUDIO & LATÊNCIA",
            badge = "BURSTS: $bufferBursts · ${latencyMs.toInt()}ms",
            accent = Color(0xFF4FC3F7)
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = audioId == -1,
                    onClick = { onSelectAudioId(-1) },
                    label = { Text("Saída Padrão", fontSize = 10.sp) }
                )
                audioDevices.forEach { dev ->
                    FilterChip(
                        selected = audioId == dev.id,
                        onClick = { onSelectAudioId(dev.id) },
                        label = {
                            Text(
                                if (dev.isUsbPlate) "USB • ${dev.label}" else dev.label,
                                fontSize = 10.sp
                            )
                        }
                    )
                }
                OutlinedButton(onClick = onRefreshAudio) {
                    Text("Atualizar Áudio", fontSize = 10.sp)
                }
            }

            Text("Volume Mestre: ${(masterVol * 100).toInt()}%${if (muted) " (MUDO)" else ""}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = masterVol,
                onValueChange = onMasterVolChange,
                onValueChangeFinished = onMasterVolDone
            )

            Text("Buffer / Bursts: $bufferBursts", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = bufferBursts.toFloat(),
                onValueChange = { onSelectBufferBursts(it.toInt().coerceIn(1, 6)) },
                valueRange = 1f..6f
            )

            FilterChip(
                selected = concurrent,
                onClick = { onToggleConcurrent(!concurrent) },
                label = { Text("Áudio Concorrente", fontSize = 10.sp) }
            )
        }

        KontaktModuleCard(
            title = "DISPOSITIVOS MIDI",
            badge = "$activeProf · $lastMidiSignal",
            accent = Color(0xFFFFB300)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = autoMidi,
                    onClick = { onToggleAutoMidi(!autoMidi) },
                    label = { Text("Auto-conectar MIDI", fontSize = 10.sp) }
                )
                OutlinedButton(onClick = onRefreshMidi) {
                    Text("Atualizar MIDI", fontSize = 11.sp)
                }
            }

            if (profileNames.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profileNames.forEach { pName ->
                        FilterChip(
                            selected = pName == activeProf,
                            onClick = { onSwitchProfile(pName) },
                            label = { Text(pName, fontSize = 10.sp) }
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = onNewNameChange,
                    singleLine = true,
                    label = { Text("Nome (perfil ou cena)", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { if (newName.isNotBlank()) onCreateProfile(newName.trim()) }) {
                    Text("+ Perfil", fontSize = 10.sp)
                }
                OutlinedButton(onClick = { if (newName.isNotBlank()) onSaveScene(newName.trim()) }) {
                    Text("+ Cena", fontSize = 10.sp)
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
                        val isConn = activeMidiIds.contains(mDev.id)
                        FilterChip(
                            selected = isConn,
                            onClick = { onToggleMidiDevice(mDev, !isConn) },
                            label = { Text(mDev.name, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        KontaktModuleCard(
            title = "ECRÃ, ORIENTAÇÃO & CENAS",
            badge = "CENA: $activeScene",
            accent = Color(0xFF66BB6A)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("auto" to "Auto", "landscape" to "Horizontal", "portrait" to "Vertical").forEach { (mode, lbl) ->
                    FilterChip(
                        selected = orient == mode,
                        onClick = { onSelectOrientation(mode) },
                        label = { Text(lbl, fontSize = 10.sp) }
                    )
                }
            }

            if (sceneNames.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sceneNames.forEach { sName ->
                        FilterChip(
                            selected = sName == activeScene,
                            onClick = { onApplySceneAndReturn(sName) },
                            label = { Text(sName, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        KontaktModuleCard(
            title = "CIFRAS, BUSCA & ATALHOS",
            badge = "ESTUDO",
            accent = Color(0xFFA78BFA)
        ) {
            OutlinedTextField(
                value = chords,
                onValueChange = onChordsChange,
                minLines = 3,
                maxLines = 6,
                label = { Text("Cifras / Repertório") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = onSaveChords) {
                Text("Salvar Cifras")
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = ytQuery,
                    onValueChange = onYtQueryChange,
                    singleLine = true,
                    label = { Text("Buscar música / cifra", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = { onSearchYouTube(ytQuery) }) {
                    Text("YouTube", fontSize = 10.sp)
                }
                OutlinedButton(onClick = { onSearchWeb(ytQuery) }) {
                    Text("Web", fontSize = 10.sp)
                }
            }

            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = { apiKeyDraft = it },
                singleLine = true,
                label = { Text("Chave Gemini (via aba Estudo / IA)") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        KontaktModuleCard(
            title = "BACKUP & SISTEMA",
            badge = "v$localVersionCode",
            accent = Color(0xFFFF7043)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenBackup) {
                    Text("Backup / Restaurar JSON")
                }
                if (remoteUpdate != null && remoteUpdate.versionCode > localVersionCode) {
                    Button(onClick = { onOpenUpdateUrl(remoteUpdate.apkUrl) }) {
                        Text("Baixar Atualização")
                    }
                }
            }
        }
    }
}
