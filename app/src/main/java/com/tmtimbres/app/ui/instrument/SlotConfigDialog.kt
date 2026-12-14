package com.tmtimbres.app.ui.instrument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tmtimbres.app.model.LayerUiState

private val DialogCard = Color(0xFF0D1322)
private val DialogWell = Color(0xFF070B14)
private val DialogBorder = Color(0xFF1E2B42)
private val DialogCyan = Color(0xFF00E5FF)
private val DialogAmber = Color(0xFFFFB300)
private val DialogText = Color(0xFFF1F5F9)
private val DialogMuted = Color(0xFF64748B)
private val DialogInk = Color(0xFF050811)

@Composable
internal fun SlotConfigDialog(
    layer: LayerUiState,
    onUpdateLayer: (LayerUiState) -> Unit,
    onDismiss: () -> Unit
) {
    var minKey by remember(layer.index, layer.minKey, layer.maxKey) {
        mutableIntStateOf(layer.minKey.coerceIn(0, 127))
    }
    var maxKey by remember(layer.index, layer.minKey, layer.maxKey) {
        mutableIntStateOf(layer.maxKey.coerceIn(minKey, 127))
    }
    var octaveOffset by remember(layer.index, layer.octaveOffset) {
        mutableIntStateOf(layer.octaveOffset.coerceIn(-3, 3))
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = DialogCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, DialogAmber, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CONFIGURAÇÃO DO CANAL P${layer.index + 1}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = DialogAmber
                )

                Text(
                    text = "Oitava: ${if (octaveOffset >= 0) "+$octaveOffset" else "$octaveOffset"}",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = DialogText
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-3, -2, -1, 0, 1, 2, 3).forEach { oct ->
                        val active = octaveOffset == oct
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) DialogCyan else DialogWell)
                                .border(1.dp, if (active) DialogCyan else DialogBorder, RoundedCornerShape(6.dp))
                                .clickable { octaveOffset = oct }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (oct > 0) "+$oct" else "$oct",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (active) DialogInk else DialogText
                            )
                        }
                    }
                }

                Text(
                    text = "Faixa de notas: $minKey até $maxKey",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = DialogText
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(DialogWell)
                            .border(1.dp, DialogBorder, RoundedCornerShape(6.dp))
                            .clickable { minKey = (minKey - 12).coerceIn(0, maxKey) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÍN -12",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(DialogWell)
                            .border(1.dp, DialogBorder, RoundedCornerShape(6.dp))
                            .clickable { minKey = (minKey + 1).coerceIn(0, maxKey) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÍN +1",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(DialogWell)
                            .border(1.dp, DialogBorder, RoundedCornerShape(6.dp))
                            .clickable { maxKey = (maxKey - 1).coerceIn(minKey, 127) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÁX -1",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(DialogWell)
                            .border(1.dp, DialogBorder, RoundedCornerShape(6.dp))
                            .clickable { maxKey = (maxKey + 12).coerceIn(minKey, 127) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MÁX +12",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogText
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(DialogWell)
                            .border(1.dp, DialogBorder, RoundedCornerShape(7.dp))
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(DialogCyan)
                            .clickable {
                                val finalMin = minKey.coerceIn(0, 127)
                                val finalMax = maxKey.coerceIn(finalMin, 127)
                                onUpdateLayer(
                                    layer.copy(
                                        minKey = finalMin,
                                        maxKey = finalMax,
                                        octaveOffset = octaveOffset.coerceIn(-3, 3)
                                    )
                                )
                                onDismiss()
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SALVAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = DialogInk
                        )
                    }
                }
            }
        }
    }
}
