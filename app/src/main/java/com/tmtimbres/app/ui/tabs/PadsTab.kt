package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState

data class DrumEffectPadItem(
    val id: String,
    val title: String,
    val tag: String,
    val accent: Color,
    val customAudioUri: String? = null,
    val customAudioName: String? = null
)

private val CHROMATIC_NOTES = listOf(
    "C" to 0,
    "C#" to 1,
    "D" to 2,
    "D#" to 3,
    "E" to 4,
    "F" to 5,
    "F#" to 6,
    "G" to 7,
    "G#" to 8,
    "A" to 9,
    "A#" to 10,
    "B" to 11
)

private fun defaultFactoryDrumEffects(): List<DrumEffectPadItem> = listOf(
    DrumEffectPadItem("fx_kick", "Kick Grave", "FÁBRICA", Color(0xFFFFB300)),
    DrumEffectPadItem("fx_snare", "Caixa Rim", "FÁBRICA", Color(0xFF38BDF8)),
    DrumEffectPadItem("fx_hat_c", "Chimbal Fech.", "FÁBRICA", Color(0xFF4CAF50)),
    DrumEffectPadItem("fx_hat_o", "Chimbal Aber.", "FÁBRICA", Color(0xFFF472B6)),
    DrumEffectPadItem("fx_clap", "Clap Palmo", "FÁBRICA", Color(0xFFA78BFA)),
    DrumEffectPadItem("fx_tom", "Tom Virada", "FÁBRICA", Color(0xFFFB7185)),
    DrumEffectPadItem("fx_crash", "Prato Ataque", "FÁBRICA", Color(0xFF26A69A)),
    DrumEffectPadItem("fx_impact", "Impacto / Rise", "FÁBRICA", Color(0xFFFF7043))
)

@Composable
fun PadsTab(
    padLayer: LayerUiState,
    padVolume01: Float,
    sustain: Boolean,
    activePadKey: String?,
    onOpenPadSfSelector: () -> Unit,
    onToggleHold: () -> Unit,
    onStopPads: () -> Unit,
    onPadVolumeChange: (Float) -> Unit,
    onTriggerChromaticNote: (notes: List<Int>, label: String, velocity: Float) -> Unit,
    onReleaseChromaticNote: () -> Unit,
    onTriggerDrumEffect: (DrumEffectPadItem, Float) -> Unit,
    onRequestPickEffectAudio: (effectId: String, isNewEffect: Boolean, suggestedTitle: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var padOctave by rememberSaveable { mutableIntStateOf(3) }
    var chordMode by rememberSaveable { mutableStateOf(false) }
    var effectsVol01 by rememberSaveable { mutableFloatStateOf(0.85f) }
    var activeEffectId by remember { mutableStateOf<String?>(null) }

    val effectPads = remember {
        mutableStateListOf<DrumEffectPadItem>().apply { addAll(defaultFactoryDrumEffects()) }
    }

    var renamingEffect by remember { mutableStateOf<DrumEffectPadItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    fun notesForSemitone(semitone: Int): List<Int> {
        val root = ((padOctave + 1) * 12 + semitone).coerceIn(12, 115)
        return if (chordMode) {
            listOf(root, (root + 7).coerceIn(0, 127), (root + 12).coerceIn(0, 127)).distinct()
        } else {
            listOf(root)
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E131C))
            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(12.dp))
            .padding(8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Barra superior: Oitava cromática, modo Nota/Acorde, Hold e Parar
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("PADS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFB300))

            OutlinedButton(
                onClick = { padOctave = (padOctave - 1).coerceIn(1, 6) },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("OCT -", fontSize = 10.sp) }

            Text("C$padOctave-B$padOctave", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))

            OutlinedButton(
                onClick = { padOctave = (padOctave + 1).coerceIn(1, 6) },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("OCT +", fontSize = 10.sp) }

            FilterChip(
                selected = chordMode,
                onClick = { chordMode = !chordMode },
                label = { Text(if (chordMode) "Modo: 5ª+8ª" else "Modo: Nota", fontSize = 10.sp) }
            )

            Button(
                onClick = onToggleHold,
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text(if (sustain) "HOLD ON" else "HOLD", fontSize = 10.sp) }

            OutlinedButton(
                onClick = {
                    activeEffectId = null
                    onStopPads()
                },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("PARAR", fontSize = 10.sp) }
        }

        // Bloco 1: Pads Cromáticos (Dó a Si)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF131924))
                .border(1.dp, Color(0xFF263145), RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "NOTAS CROMÁTICAS (C · C# · D · D# · E · F · F# · G · G# · A · A# · B)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFFCA28),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Timbre: ${padLayer.presetName.ifBlank { "Padrão" }} · Vol: ${(padVolume01 * 100).toInt()}%",
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
                OutlinedButton(
                    onClick = onOpenPadSfSelector,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("Timbre", fontSize = 10.sp) }
            }

            Slider(
                value = padVolume01,
                onValueChange = onPadVolumeChange,
                modifier = Modifier.fillMaxWidth()
            )

            val noteRows = CHROMATIC_NOTES.chunked(4)
            noteRows.forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowItems.forEach { (noteLabel, semitone) ->
                        val displayName = "$noteLabel$padOctave"
                        val isActive = activePadKey == displayName
                        val accent = if (noteLabel.contains("#")) Color(0xFF38BDF8) else Color(0xFFFFB300)

                        Box(
                            Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), Color(0xFF1E293B)))
                                    else Brush.verticalGradient(listOf(Color(0xFF192232), Color(0xFF101622)))
                                )
                                .border(1.2.dp, if (isActive) accent else Color(0xFF2B364B), RoundedCornerShape(10.dp))
                                .pointerInput(displayName, padOctave, chordMode) {
                                    detectTapGestures(
                                        onPress = {
                                            onTriggerChromaticNote(notesForSemitone(semitone), displayName, padVolume01)
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                if (!sustain) onReleaseChromaticNote()
                                            }
                                        }
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Column(Modifier.align(Alignment.CenterStart)) {
                                Text(
                                    noteLabel,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFF8FAFC)
                                )
                                Text(
                                    if (chordMode) "$displayName + 5ª/8ª" else displayName,
                                    fontSize = 9.sp,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isActive) accent else Color(0xFF334155))
                            )
                        }
                    }
                }
            }
        }

        // Bloco 2: Efeitos de Drums ao Vivo (Fábrica + Substituir + Adicionar)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF131924))
                .border(1.dp, Color(0xFF263145), RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "EFEITOS DE DRUMS AO VIVO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF38BDF8)
                    )
                    Text(
                        "Kit de fábrica pronto · Vol Efeitos: ${(effectsVol01 * 100).toInt()}%",
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }

                Button(
                    onClick = {
                        val newId = "fx_custom_${System.currentTimeMillis()}"
                        val nextNum = effectPads.size + 1
                        onRequestPickEffectAudio(newId, true, "Efeito $nextNum")
                    },
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Slider(
                value = effectsVol01,
                onValueChange = { effectsVol01 = it },
                modifier = Modifier.fillMaxWidth()
            )

            val effectRows = effectPads.chunked(2)
            effectRows.forEach { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { fx ->
                        val isTriggered = activeEffectId == fx.id
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isTriggered) Brush.verticalGradient(listOf(fx.accent.copy(alpha = 0.42f), Color(0xFF1B2434)))
                                    else Brush.verticalGradient(listOf(Color(0xFF18202F), Color(0xFF10151F)))
                                )
                                .border(1.2.dp, if (isTriggered) fx.accent else Color(0xFF2B3548), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeEffectId = fx.id
                                        onTriggerDrumEffect(fx, effectsVol01)
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        fx.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFF8FAFC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        fx.customAudioName ?: fx.tag,
                                        fontSize = 9.sp,
                                        color = fx.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (isTriggered) fx.accent else Color(0xFF334155))
                                )
                            }

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onRequestPickEffectAudio(fx.id, false, fx.title) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(26.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text("Substituir", fontSize = 9.sp) }

                                OutlinedButton(
                                    onClick = {
                                        renamingEffect = fx
                                        renameDraft = fx.title
                                    },
                                    modifier = Modifier.height(26.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text("Nome", fontSize = 9.sp) }
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    renamingEffect?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingEffect = null },
            containerColor = Color(0xFF10141C),
            title = { Text("Renomear efeito", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300)) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Nome do pad") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val idx = effectPads.indexOfFirst { it.id == target.id }
                    if (idx >= 0 && renameDraft.isNotBlank()) {
                        effectPads[idx] = effectPads[idx].copy(title = renameDraft.trim())
                    }
                    renamingEffect = null
                }) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(onClick = { renamingEffect = null }) { Text("Cancelar") }
            }
        )
    }
}
