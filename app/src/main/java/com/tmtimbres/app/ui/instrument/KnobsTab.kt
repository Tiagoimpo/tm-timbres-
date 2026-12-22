package com.tmtimbres.app.ui.instrument

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
fun KnobsTab(
    layers: List<LayerUiState>,
    onLayerChanged: (LayerUiState) -> Unit,
    onStartMidiLearn: (String, String) -> Unit,
    midiMap: Map<String, String>
) {
    val palette = LocalTmPalette.current
    Column(
        modifier = Modifier.fillMaxSize().background(palette.bg).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("KNOBS DE CONTROLE", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text("Arraste para ajustar. Toque duas vezes ou segure para mapear no controlador MIDI.", color = palette.muted, fontSize = 10.sp)
        Column(
            modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            layers.forEach { layer ->
                val index = layer.index + 1
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(palette.card).border(1.dp, palette.border, RoundedCornerShape(10.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("CANAL P$index", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (layer.enabled) "ATIVO" else "DESATIVADO", color = if (layer.enabled) palette.green else palette.muted, fontSize = 9.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        ColorLedEncoderKnob("VOLUME", layer.volume01, palette.accent, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(volume01 = it)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_volume", "P$index VOLUME") })
                        ColorLedEncoderKnob("PAN", (layer.pan + 1f) / 2f, palette.secondary, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(pan = it * 2f - 1f)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_pan", "P$index PAN") })
                        ColorLedEncoderKnob("BRILHO", layer.brightness01, palette.green, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(brightness01 = it)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_brightness", "P$index BRILHO") })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        ColorLedEncoderKnob("GRAVE", layer.bass01, palette.secondary, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(bass01 = it)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_bass", "P$index GRAVE") })
                        ColorLedEncoderKnob("MÉDIO", layer.mid01, palette.text, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(mid01 = it)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_mid", "P$index MÉDIO") })
                        ColorLedEncoderKnob("AGUDO", layer.treble01, palette.accent, knobSize = 48.dp,
                            onChange01 = { onLayerChanged(layer.copy(treble01 = it)) },
                            onRequestMap = { onStartMidiLearn("slot_${index}_treble", "P$index AGUDO") })
                    }
                    val mapped = listOf("volume", "pan", "brightness", "bass", "mid", "treble").count { key -> midiMap.containsKey("slot_${index}_$key") }
                    Text("$mapped controles com MIDI mapeado", color = palette.muted, fontSize = 9.sp)
                }
            }
        }
    }
}
