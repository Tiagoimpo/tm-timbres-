package com.tmtimbres.app.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

private val MapCard = Color(0xFF0D1322)
private val MapWell = Color(0xFF070B14)
private val MapBorder = Color(0xFF1E2B42)
private val MapCyan = Color(0xFF00E5FF)
private val MapAmber = Color(0xFFFFB300)
private val MapText = Color(0xFFF1F5F9)
private val MapMuted = Color(0xFF64748B)
private val MapInk = Color(0xFF050811)

private val MapDialogShape = RoundedCornerShape(12.dp)
private val MapBtnShape = RoundedCornerShape(7.dp)

internal data class MappableTarget(
    val key: String,
    val title: String,
    val currentMapping: String
)

@Composable
internal fun QuickMapDialog(
    target: MappableTarget,
    onConfirmMap: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val displayTitle = target.title.ifBlank { target.key }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MapDialogShape,
            color = MapCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, MapAmber, MapDialogShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "MAPEAR CONTROLE MIDI",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = MapAmber
                )

                Text(
                    text = displayTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MapText
                )

                Text(
                    text = if (target.currentMapping.isNotBlank()) {
                        "Atual: ${target.currentMapping}"
                    } else {
                        "Sem mapeamento definido ainda"
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MapCyan
                )

                Text(
                    text = "Toque em MAPEAR e mova um fader, knob ou botão no seu controlador.",
                    fontSize = 11.sp,
                    color = MapMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MapBtnShape)
                            .background(MapWell)
                            .border(1.dp, MapBorder, MapBtnShape)
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MapMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MapBtnShape)
                            .background(MapAmber)
                            .clickable {
                                onDismiss()
                                onConfirmMap(target.key, displayTitle)
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MAPEAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = MapInk
                        )
                    }
                }
            }
        }
    }
}
