package com.tmtimbres.app.ui.instrument

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.LayerUiState
import com.tmtimbres.app.ui.theme.LocalTmPalette

@Composable
fun StudioFxTab(
    layers: List<LayerUiState>,
    onLayerChanged: (LayerUiState) -> Unit,
    onStartMidiLearn: (String, String) -> Unit,
    midiMap: Map<String, String>
) {
    val palette = LocalTmPalette.current
    Column(
        modifier = Modifier.fillMaxSize().background(palette.bg).padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("STUDIO FX", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Text("ROOM REVERB · processamento no áudio nativo", color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("Ajuste a quantidade de ambiência por canal. O processamento usa memória pré-alocada no motor de áudio.", color = palette.muted, fontSize = 10.sp)
        layers.forEach { layer ->
            val channel = layer.index + 1
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(palette.card).border(1.dp, palette.border, RoundedCornerShape(12.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("P$channel · ${layer.presetName.ifBlank { "Sem timbre" }}", color = palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(if (layer.enabled) "Canal ativo" else "Canal desativado", color = palette.muted, fontSize = 9.sp)
                    Text(if (midiMap.containsKey("slot_${channel}_reverb")) "MIDI mapeado" else "Segure o knob para mapear MIDI", color = palette.accent, fontSize = 9.sp)
                }
                ColorLedEncoderKnob(
                    label = "REVERB",
                    value01 = layer.reverb01,
                    accentColor = palette.green,
                    knobSize = 64.dp,
                    onChange01 = { onLayerChanged(layer.copy(reverb01 = it)) },
                    onRequestMap = { onStartMidiLearn("slot_${channel}_reverb", "P$channel REVERB") }
                )
            }
        }
        Text("Delay, chorus e equalizador paramétrico serão adicionados como módulos DSP separados; não aparecem como controles ativos nesta versão.", color = palette.muted, fontSize = 10.sp)
    }
}
