package com.tmtimbres.app.ui.setups
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmtimbres.app.model.AudioDeviceEntry
import java.util.Locale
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

private fun isInternalCallOrEarpiece(dev: AudioDeviceEntry): Boolean {
    val combined = "${dev.label} ${dev.typeName}".lowercase(Locale.ROOT)
    val blockedTokens = listOf(
        "earpiece",
        "voice",
        "telephony",
        "sco",
        "in-call",
        "incall",
        "chamada",
        "fone interno",
        "auricular interno"
    )
    return blockedTokens.any { combined.contains(it) }
}

private fun formatAudioDisplayTitle(dev: AudioDeviceEntry): String {
    val cleanLabel = dev.label.trim()
    val cleanType = dev.typeName.trim()
    return when {
        dev.isUsbPlate -> "Placa USB · $cleanLabel"
        cleanType.contains("alto-falante", ignoreCase = true) -> {
            if (cleanLabel.contains("alto-falante", ignoreCase = true)) cleanLabel
            else "Alto-falante · $cleanLabel"
        }
        cleanType.contains("bluetooth", ignoreCase = true) -> {
            if (cleanLabel.contains("bluetooth", ignoreCase = true)) cleanLabel
            else "Bluetooth · $cleanLabel"
        }
        cleanType.contains("fone", ignoreCase = true) || cleanType.contains("headset", ignoreCase = true) -> {
            if (cleanLabel.contains("fone", ignoreCase = true) || cleanLabel.contains("headset", ignoreCase = true)) {
                cleanLabel
            } else {
                "Fone com fio · $cleanLabel"
            }
        }
        cleanType.isNotBlank() && !cleanLabel.equals(cleanType, ignoreCase = true) -> {
            "$cleanType · $cleanLabel"
        }
        else -> cleanLabel.ifBlank { cleanType.ifBlank { "Saída de Áudio #${dev.id}" } }
    }
}

private fun filterPreferredAudioDevices(devices: List<AudioDeviceEntry>): List<AudioDeviceEntry> {
    val seen = LinkedHashSet<String>()
    val filtered = mutableListOf<AudioDeviceEntry>()

    devices.forEach { dev ->
        if (isInternalCallOrEarpiece(dev)) return@forEach
        val displayTitle = formatAudioDisplayTitle(dev)
        val key = "${displayTitle.lowercase(Locale.ROOT)}|${dev.typeName.trim().lowercase(Locale.ROOT)}|${dev.isUsbPlate}"
        if (seen.add(key)) {
            filtered.add(dev)
        }
    }

    return filtered.sortedByDescending { dev ->
        when {
            dev.isUsbPlate -> 4
            dev.typeName.contains("bluetooth", ignoreCase = true) -> 3
            dev.typeName.contains("fone", ignoreCase = true) || dev.typeName.contains("headset", ignoreCase = true) -> 2
            dev.typeName.contains("alto-falante", ignoreCase = true) -> 1
            else -> 0
        }
    }
}

private fun parseSavedMidiIds(raw: String?): List<Int> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it >= 0 }
        .distinct()
}

private fun formatSavedMidiIds(ids: List<Int>): String {
    return ids.filter { it >= 0 }.distinct().joinToString(",")
}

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
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", 0) }
    val filteredAudio = remember(audioDevices) { filterPreferredAudioDevices(audioDevices) }

    var audioExpanded by remember { mutableStateOf(false) }
    var midiExpanded by remember { mutableStateOf(false) }

    val preferredAudioId = remember(filteredAudio, selectedAudioId) {
        val savedId = prefs.getInt("preferred_audio_id", -1)
        when {
            filteredAudio.any { it.id == selectedAudioId } -> selectedAudioId
            filteredAudio.any { it.id == savedId } -> savedId
            filteredAudio.isNotEmpty() -> filteredAudio.first().id
            else -> selectedAudioId
        }
    }

    val preferredMidiId = remember(midiPorts, selectedMidiId) {
        val savedIds = parseSavedMidiIds(prefs.getString("preferred_midi_ids", null))
        when {
            selectedMidiId >= 0 && midiPorts.any { it.id == selectedMidiId } -> selectedMidiId
            savedIds.isNotEmpty() && midiPorts.any { it.id == savedIds.first() } -> savedIds.first()
            midiPorts.size == 1 -> midiPorts.first().id
            else -> selectedMidiId
        }
    }

    val activeAudioObj = filteredAudio.find { it.id == preferredAudioId }
        ?: audioDevices.find { it.id == preferredAudioId }
    val activeAudioLabel = activeAudioObj?.let(::formatAudioDisplayTitle) ?: "Alto-falante do Celular"

    val activeMidiLabel = midiPorts.find { it.id == preferredMidiId }?.label
        ?: if (midiPorts.isEmpty()) "Sem controlador MIDI" else "Selecionar MIDI"

    Dialog(
        onDismissRequest = onSkip,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f),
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
                        text = "PREFERÊNCIA DE ÁUDIO & MIDI",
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
                            .border(1.dp, if (audioExpanded) AccentCyan else PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { audioExpanded = !audioExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ÁUDIO (PREFERÊNCIA)",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentCyan
                                )
                                Text(
                                    text = activeAudioLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (audioExpanded) "FECHAR ▲" else "TROCAR ▼",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
                            )
                        }

                        AnimatedVisibility(visible = audioExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (filteredAudio.isEmpty()) {
                                    Text(
                                        text = "Nenhuma saída principal encontrada. Toque em ATUALIZAR.",
                                        fontSize = 10.sp,
                                        color = TextSub
                                    )
                                } else {
                                    filteredAudio.forEach { dev ->
                                        val active = dev.id == preferredAudioId
                                        val titleText = formatAudioDisplayTitle(dev)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (active) PanelActive else PanelWell)
                                                .border(
                                                    width = if (active) 1.2.dp else 1.dp,
                                                    color = if (active) AccentGreen else PanelBorder,
                                                    shape = RoundedCornerShape(6.dp)
                                                )
                                                .clickable {
                                                    prefs.edit().putInt("preferred_audio_id", dev.id).apply()
                                                    onSelectAudio(dev.id)
                                                    audioExpanded = false
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = titleText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) AccentGreen else TextMain,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (active) "PADRÃO" else "USAR",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (active) AccentGreen else TextSub
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, if (midiExpanded) AccentAmber else PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { midiExpanded = !midiExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MIDI (PRIORIDADE AUTOMÁTICA)",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentAmber
                                )
                                Text(
                                    text = activeMidiLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (midiExpanded) "FECHAR ▲" else "SELECIONAR ▼",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentAmber
                            )
                        }

                        AnimatedVisibility(visible = midiExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                val noneActive = preferredMidiId == -1
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (noneActive) PanelActive else PanelWell)
                                        .border(
                                            width = 1.dp,
                                            color = if (noneActive) AccentGreen else PanelBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            prefs.edit().remove("preferred_midi_ids").apply()
                                            onSelectMidi(-1)
                                            midiExpanded = false
                                        }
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
                                        text = if (noneActive) "ATIVO" else "USAR",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (noneActive) AccentGreen else TextSub
                                    )
                                }

                                midiPorts.forEach { port ->
                                    val active = port.id == preferredMidiId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (active) PanelActive else PanelWell)
                                            .border(
                                                width = if (active) 1.2.dp else 1.dp,
                                                color = if (active) AccentGreen else PanelBorder,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable {
                                                val updated = (listOf(port.id) + parseSavedMidiIds(prefs.getString("preferred_midi_ids", null))).distinct()
                                                prefs.edit().putString("preferred_midi_ids", formatSavedMidiIds(updated)).apply()
                                                onSelectMidi(port.id)
                                                midiExpanded = false
                                            }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "MIDI · ${port.label}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) AccentGreen else TextMain,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (active) "PRIORIDADE" else "USAR",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (active) AccentGreen else TextSub
                                        )
                                    }
                                }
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
                            .clickable {
                                if (preferredAudioId > 0) {
                                    prefs.edit().putInt("preferred_audio_id", preferredAudioId).apply()
                                    onSelectAudio(preferredAudioId)
                                }
                                if (preferredMidiId >= 0) {
                                    val updated = (listOf(preferredMidiId) + parseSavedMidiIds(prefs.getString("preferred_midi_ids", null))).distinct()
                                    prefs.edit().putString("preferred_midi_ids", formatSavedMidiIds(updated)).apply()
                                    onSelectMidi(preferredMidiId)
                                }
                                onConfirm()
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OK",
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
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tm_timbres_audio_midi_pref", 0) }
    val filteredAudio = remember(audioDevices) { filterPreferredAudioDevices(audioDevices) }

    var audioExpanded by remember { mutableStateOf(false) }
    var midiExpanded by remember { mutableStateOf(false) }

    val multiMidiIds = remember {
        mutableStateListOf<Int>().apply {
            addAll(parseSavedMidiIds(prefs.getString("preferred_midi_ids", null)))
            if (selectedMidiId >= 0 && !contains(selectedMidiId)) {
                add(0, selectedMidiId)
            }
        }
    }

    LaunchedEffect(selectedMidiId) {
        if (selectedMidiId >= 0 && !multiMidiIds.contains(selectedMidiId)) {
            multiMidiIds.add(0, selectedMidiId)
        }
    }

    val effectiveAudioId = remember(filteredAudio, selectedAudioId) {
        val savedAudio = prefs.getInt("preferred_audio_id", -1)
        when {
            filteredAudio.any { it.id == selectedAudioId } -> selectedAudioId
            filteredAudio.any { it.id == savedAudio } -> savedAudio
            filteredAudio.isNotEmpty() -> filteredAudio.first().id
            else -> selectedAudioId
        }
    }

    val primaryMidiId = remember(midiPorts, selectedMidiId, multiMidiIds.toList()) {
        when {
            selectedMidiId >= 0 && midiPorts.any { it.id == selectedMidiId } -> selectedMidiId
            multiMidiIds.isNotEmpty() && midiPorts.any { it.id == multiMidiIds.first() } -> multiMidiIds.first()
            midiPorts.size == 1 -> midiPorts.first().id
            else -> selectedMidiId
        }
    }

    val activeAudioObj = filteredAudio.find { it.id == effectiveAudioId }
        ?: audioDevices.find { it.id == effectiveAudioId }
    val activeAudioName = activeAudioObj?.let(::formatAudioDisplayTitle) ?: "Alto-falante do Celular"

    val selectedMidiPorts = midiPorts.filter { multiMidiIds.contains(it.id) || it.id == primaryMidiId }
    val activeMidiSummary = when {
        selectedMidiPorts.size > 1 -> "${selectedMidiPorts.first().label} (+${selectedMidiPorts.size - 1} MIDI)"
        selectedMidiPorts.size == 1 -> selectedMidiPorts.first().label
        midiPorts.isEmpty() -> "Sem controlador MIDI"
        else -> "Selecionar MIDI"
    }

    val audioModeLabel = when {
        bufferBursts >= 4 -> "MÁX. QUALIDADE (${bufferBursts}x)"
        bufferBursts <= 2 -> "MENOR LATÊNCIA (${bufferBursts}x)"
        else -> "EQUILIBRADO (${bufferBursts}x)"
    }

    val formattedLatency = String.format(Locale.getDefault(), "%.1f", latencyMs)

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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                            text = if (isConfirmedReady) "ÁUDIO & MIDI · OK" else "ÁUDIO & MIDI",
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
                                .background(AccentGreen)
                                .clickable {
                                    if (effectiveAudioId > 0) {
                                        prefs.edit().putInt("preferred_audio_id", effectiveAudioId).apply()
                                        onSelectAudioDevice(effectiveAudioId, bufferBursts)
                                    }
                                    prefs.edit().putString("preferred_midi_ids", formatSavedMidiIds(multiMidiIds)).apply()
                                    if (primaryMidiId >= 0) {
                                        onSelectMidiPort(primaryMidiId)
                                    }
                                    onConfirmSetup()
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "OK",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = InkDark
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
                            .border(1.dp, if (audioExpanded) AccentCyan else PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { audioExpanded = !audioExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ÁUDIO · $activeAudioName",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Perfil: $audioModeLabel · $formattedLatency ms",
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (audioExpanded) "RECOLHER ▲" else "EXPANDIR ▼",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
                            )
                        }

                        AnimatedVisibility(visible = audioExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (filteredAudio.isEmpty()) {
                                    Text(
                                        text = "Nenhuma saída encontrada. Ligue a placa ou toque em ATUALIZAR.",
                                        fontSize = 10.sp,
                                        color = TextSub
                                    )
                                } else {
                                    filteredAudio.forEach { dev ->
                                        val isSelected = dev.id == effectiveAudioId
                                        val titleText = formatAudioDisplayTitle(dev)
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
                                                .clickable {
                                                    prefs.edit().putInt("preferred_audio_id", dev.id).apply()
                                                    onSelectAudioDevice(dev.id, bufferBursts)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = titleText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) AccentGreen else TextMain,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (isSelected) "PREFERIDO" else "USAR",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (isSelected) AccentGreen else TextSub
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelCard)
                            .border(1.dp, if (midiExpanded) AccentAmber else PanelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { midiExpanded = !midiExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MIDI · $activeMidiSummary",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = midiStatusText,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (midiExpanded) "RECOLHER ▲" else "EXPANDIR ▼",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentAmber
                            )
                        }

                        AnimatedVisibility(visible = midiExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val noneActive = primaryMidiId == -1 && multiMidiIds.isEmpty()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (noneActive) PanelActive else PanelWell)
                                        .border(
                                            width = 1.dp,
                                            color = if (noneActive) AccentGreen else PanelBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            multiMidiIds.clear()
                                            prefs.edit().remove("preferred_midi_ids").apply()
                                            onSelectMidiPort(-1)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sem controlador MIDI",
                                        fontSize = 10.sp,
                                        color = if (noneActive) AccentGreen else TextMain
                                    )
                                    Text(
                                        text = if (noneActive) "ATIVO" else "USAR",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (noneActive) AccentGreen else TextSub
                                    )
                                }

                                midiPorts.forEach { port ->
                                    val isInMulti = multiMidiIds.contains(port.id)
                                    val isPrimary = port.id == primaryMidiId
                                    val isActive = isInMulti || isPrimary

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isActive) PanelActive else PanelWell)
                                            .border(
                                                width = if (isPrimary) 1.3.dp else 1.dp,
                                                color = if (isPrimary) AccentGreen else if (isInMulti) AccentAmber else PanelBorder,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable {
                                                if (multiMidiIds.contains(port.id)) {
                                                    multiMidiIds.remove(port.id)
                                                } else {
                                                    multiMidiIds.add(0, port.id)
                                                }
                                                prefs.edit()
                                                    .putString("preferred_midi_ids", formatSavedMidiIds(multiMidiIds))
                                                    .apply()
                                                val nextPrimary = multiMidiIds.firstOrNull() ?: -1
                                                onSelectMidiPort(nextPrimary)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "MIDI · ${port.label}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPrimary) AccentGreen else if (isInMulti) AccentAmber else TextMain,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = when {
                                                isPrimary -> "PRIORIDADE"
                                                isInMulti -> "MARCADO"
                                                else -> "MARCAR"
                                            },
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace,
                                            color = when {
                                                isPrimary -> AccentGreen
                                                isInMulti -> AccentAmber
                                                else -> TextSub
                                            }
                                        )
                                    }
                                }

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
                                text = "QUALIDADE & LATÊNCIA (${bufferBursts}x)",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
                            )
                            Text(
                                text = "LATÊNCIA: $formattedLatency ms",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = AccentGreen
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (bufferBursts >= 4) PanelActive else PanelWell)
                                    .border(1.dp, if (bufferBursts >= 4) AccentGreen else PanelBorder, RoundedCornerShape(6.dp))
                                    .clickable { onSelectAudioDevice(effectiveAudioId, 5) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "MÁX. QUALIDADE",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (bufferBursts >= 4) AccentGreen else TextMain,
                                    maxLines = 1
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (bufferBursts == 3) PanelActive else PanelWell)
                                    .border(1.dp, if (bufferBursts == 3) AccentCyan else PanelBorder, RoundedCornerShape(6.dp))
                                    .clickable { onSelectAudioDevice(effectiveAudioId, 3) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "EQUILIBRADO",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (bufferBursts == 3) AccentCyan else TextMain,
                                    maxLines = 1
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (bufferBursts <= 2) PanelActive else PanelWell)
                                    .border(1.dp, if (bufferBursts <= 2) AccentAmber else PanelBorder, RoundedCornerShape(6.dp))
                                    .clickable { onSelectAudioDevice(effectiveAudioId, 2) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "MENOR LATÊNCIA",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (bufferBursts <= 2) AccentAmber else TextMain,
                                    maxLines = 1
                                )
                            }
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
                                        .clickable { onSelectAudioDevice(effectiveAudioId, b) }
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
