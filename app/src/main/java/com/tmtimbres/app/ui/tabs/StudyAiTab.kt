package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.AiChatMessage
import com.tmtimbres.app.ui.WebBrowserPane

@Composable
fun StudyAiTab(
    chordsText: String,
    onSaveChordsText: (String) -> Unit,
    aiPrompt: String,
    onChangeAiPrompt: (String) -> Unit,
    aiMessages: List<AiChatMessage>,
    aiLoading: Boolean,
    onSendAiPrompt: (String) -> Unit,
    ytQuery: String,
    ytUrl: String,
    ytReloadKey: Int,
    onChangeYtQuery: (String) -> Unit,
    onSearchYt: (String) -> Unit,
    onOpenYtHome: () -> Unit,
    cifraQuery: String,
    cifraUrl: String,
    cifraReloadKey: Int,
    onChangeCifraQuery: (String) -> Unit,
    onSearchCifra: (String) -> Unit,
    webZoomPercent: Int,
    onChangeWebZoom: (Int) -> Unit,
    webDesktopMode: Boolean,
    onToggleWebDesktopMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf("CIFRAS") }
    var localChords by remember(chordsText) { mutableStateOf(chordsText) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("CIFRAS", "YOUTUBE", "IA / ESTUDO").forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(m, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        when (mode) {
            "CIFRAS" -> {
                OutlinedTextField(
                    value = localChords,
                    onValueChange = { localChords = it },
                    label = { Text("Bloco de cifras / anotações") },
                    modifier = Modifier.fillMaxWidth().height(92.dp)
                )
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { onSaveChordsText(localChords) }) {
                        Text("Salvar Bloco")
                    }
                }
                WebBrowserPane(
                    inputValue = cifraQuery,
                    onInputChange = onChangeCifraQuery,
                    inputLabel = "Buscar música ou cifra",
                    actionLabel = "Buscar",
                    onAction = { onSearchCifra(cifraQuery) },
                    url = cifraUrl,
                    zoomPercent = webZoomPercent,
                    onZoomChange = onChangeWebZoom,
                    desktopMode = webDesktopMode,
                    onToggleDesktopMode = onToggleWebDesktopMode,
                    reloadKey = cifraReloadKey,
                    modifier = Modifier.weight(1f)
                )
            }

            "YOUTUBE" -> {
                WebBrowserPane(
                    inputValue = ytQuery,
                    onInputChange = onChangeYtQuery,
                    inputLabel = "Buscar no YouTube",
                    actionLabel = "Ir",
                    onAction = { onSearchYt(ytQuery) },
                    url = ytUrl,
                    zoomPercent = webZoomPercent,
                    onZoomChange = onChangeWebZoom,
                    desktopMode = webDesktopMode,
                    onToggleDesktopMode = onToggleWebDesktopMode,
                    reloadKey = ytReloadKey,
                    onHomeClick = onOpenYtHome,
                    shortcuts = listOf(
                        "Playback Gospel" to { onSearchYt("playback gospel") },
                        "Aula Teclado" to { onSearchYt("aula teclado acordes gospel") }
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(aiMessages) { msg ->
                        val isUser = msg.role.equals("user", true)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isUser) Color(0xFF1E293B) else Color(0xFF10151E))
                                .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                if (isUser) "VOCÊ" else "ASSISTENTE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isUser) Color(0xFFFFCA28) else Color(0xFF38BDF8)
                            )
                            Text(msg.text, fontSize = 12.sp, color = Color(0xFFE2E8F0))
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = onChangeAiPrompt,
                        singleLine = true,
                        label = { Text("Perguntar sobre harmonia, escalas ou timbres...") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !aiLoading && aiPrompt.isNotBlank(),
                        onClick = { onSendAiPrompt(aiPrompt.trim()) }
                    ) {
                        Text(if (aiLoading) "..." else "Enviar")
                    }
                }
            }
        }
    }
}
