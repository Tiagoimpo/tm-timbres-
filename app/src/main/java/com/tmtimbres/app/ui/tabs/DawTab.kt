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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = projectTitle,
            onValueChange = onProjectTitleChange,
            singleLine = true,
            label = { Text("Nome do projeto / WAV") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onToggleRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (recording) Color(0xFFD32F2F) else Color(0xFFB71C1C)
                )
            ) { Text(if (recording) "PARAR REC" else "REC", fontWeight = FontWeight.Bold) }

            Button(
                onClick = onTogglePlay,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (playingDaw) Color(0xFFF59E0B) else Color(0xFF2E7D32)
                )
            ) { Text(if (playingDaw) "STOP" else "PLAY", fontWeight = FontWeight.Bold) }

            OutlinedButton(onClick = onStopAll) {
                Text("STOP ALL", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(onClick = onSaveExportWav) {
                Text("Salvar / WAV", fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(tracks, key = { idx, tr -> "${tr.id}_$idx" }) { idx, tr ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF10151E))
                        .border(1.dp, Color(0xFF242E3E), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${tr.sourceType} • ${tr.events.size} ev",
                            fontSize = 10.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = tr.armed,
                            onClick = { onToggleTrackArmed(idx) },
                            label = { Text("ARM", fontSize = 10.sp) }
                        )
                        FilterChip(
                            selected = tr.muted,
                            onClick = { onToggleTrackMuted(idx) },
                            label = { Text("MUTE", fontSize = 10.sp) }
                        )
                        OutlinedButton(onClick = { onToggleTrackSource(idx) }) {
                            Text(
                                if (tr.sourceType == "MIDI / TECLADO") "Fonte: MIDI" else "Fonte: MIC",
                                fontSize = 10.sp
                            )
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
                itemsIndexed(savedTakes, key = { idx, take -> "${take.name}_$idx" }) { _, take ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0C1017))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable { onPlayTake(take) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                take.name,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (take.wavPath.isNotBlank()) {
                                Text(
                                    take.wavPath,
                                    fontSize = 10.sp,
                                    color = Color(0xFF4ADE80),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text("Tocar", fontSize = 10.sp, color = Color(0xFF38BDF8))
                    }
                }
            }
        }
    }
}
