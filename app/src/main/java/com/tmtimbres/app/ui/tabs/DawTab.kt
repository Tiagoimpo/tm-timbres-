package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.SavedDawTake
import com.tmtimbres.app.model.StemTrackUi

@Composable
fun DawTab(
    dawRecording: Boolean,
    dawPlaying: Boolean,
    dawTracks: List<DawTrackState>,
    selectedDawTrackId: Int,
    dawProjectName: String,
    dawExportStatus: String,
    savedTakes: List<SavedDawTake>,
    stems: List<StemTrackUi>,
    onChangeProjectName: (String) -> Unit,
    onSelectTrack: (Int) -> Unit,
    onAddTrack: (String) -> Unit,
    onToggleArmTrack: (Int) -> Unit,
    onToggleMuteTrack: (Int) -> Unit,
    onClearTrack: (Int) -> Unit,
    onToggleRecord: () -> Unit,
    onTogglePlay: () -> Unit,
    onExportWav: () -> Unit,
    onLoadTake: (SavedDawTake) -> Unit,
    onPickStemAudio: (Int) -> Unit,
    onToggleStemMute: (Int) -> Unit,
    onToggleStemSolo: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var newTrackSource by remember { mutableStateOf("MIDI / TECLADO") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = dawProjectName,
            onValueChange = onChangeProjectName,
            singleLine = true,
            label = { Text("Nome do projeto / WAV") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onToggleRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (dawRecording) Color(0xFFD32F2F) else Color(0xFFB71C1C)
                )
            ) { Text(if (dawRecording) "PARAR REC" else "REC", fontWeight = FontWeight.Bold) }

            Button(
                onClick = onTogglePlay,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (dawPlaying) Color(0xFFF59E0B) else Color(0xFF2E7D32)
                )
            ) { Text(if (dawPlaying) "STOP" else "PLAY", fontWeight = FontWeight.Bold) }

            OutlinedButton(onClick = onExportWav) {
                Text("Exportar WAV", fontWeight = FontWeight.Bold)
            }
        }

        if (dawExportStatus.isNotBlank()) {
            Text(
                dawExportStatus,
                fontSize = 11.sp,
                color = Color(0xFF4ADE80),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("MIDI / TECLADO", "VOZ / MIC").forEach { src ->
                FilterChip(
                    selected = newTrackSource == src,
                    onClick = { newTrackSource = src },
                    label = { Text(src, fontSize = 10.sp) }
                )
            }
            OutlinedButton(onClick = { onAddTrack(newTrackSource) }) {
                Text("+ Pista")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(dawTracks, key = { it.id }) { tr ->
                val isSel = tr.id == selectedDawTrackId
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSel) Color(0xFF1E293B) else Color(0xFF10151E))
                        .border(
                            if (isSel) 1.5.dp else 1.dp,
                            if (isSel) Color(0xFFFFB300) else Color(0xFF242E3E),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectTrack(tr.id) }
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                        Text("${tr.sourceType} • ${tr.events.size} ev", fontSize = 10.sp, color = Color(0xFF94A3B8))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = tr.armed,
                            onClick = { onToggleArmTrack(tr.id) },
                            label = { Text("ARM", fontSize = 10.sp) }
                        )
                        FilterChip(
                            selected = tr.muted,
                            onClick = { onToggleMuteTrack(tr.id) },
                            label = { Text("MUTE", fontSize = 10.sp) }
                        )
                        OutlinedButton(onClick = { onClearTrack(tr.id) }) {
                            Text("Limpar", fontSize = 10.sp)
                        }
                    }
                }
            }

            if (savedTakes.isNotEmpty()) {
                item {
                    Text(
                        "Takes salvos",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFCA28),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(savedTakes, key = { it.wavPath }) { take ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0C1017))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable { onLoadTake(take) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(take.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0))
                        Text("Carregar", fontSize = 10.sp, color = Color(0xFF38BDF8))
                    }
                }
            }

            if (stems.isNotEmpty()) {
                item {
                    Text(
                        "Stems / Backing Track",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(stems, key = { it.id }) { st ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0C1017))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(st.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                st.fileName.ifBlank { "Sem áudio" },
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(onClick = { onPickStemAudio(st.id) }) {
                                Text("Áudio", fontSize = 10.sp)
                            }
                            FilterChip(
                                selected = st.solo,
                                onClick = { onToggleStemSolo(st.id) },
                                label = { Text("S", fontSize = 10.sp) }
                            )
                            FilterChip(
                                selected = st.muted,
                                onClick = { onToggleStemMute(st.id) },
                                label = { Text("M", fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        }
    }
}
