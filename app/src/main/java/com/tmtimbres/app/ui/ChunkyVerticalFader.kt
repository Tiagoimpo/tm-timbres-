package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun ChunkyVerticalFader(
    value: Float,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF00E5FF),
    trackWidth: Dp = 10.dp,
    knobWidth: Dp = 38.dp,
    knobHeight: Dp = 18.dp
) {
    val clamped = value.coerceIn(0f, 1f)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF070B14))
            .border(1.dp, Color(0xFF1E2B42), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val totalHeightPx = with(density) { maxHeight.toPx() }
        val knobHeightPx = with(density) { knobHeight.toPx() }
        val usableTravelPx = (totalHeightPx - knobHeightPx).coerceAtLeast(1f)

        // 1.0f = topo (y = 0), 0.0f = base (y = usableTravelPx)
        val knobOffsetYpx = ((1f - clamped) * usableTravelPx).coerceIn(0f, usableTravelPx)
        val activeFillHeightDp = with(density) {
            ((usableTravelPx - knobOffsetYpx) + (knobHeightPx / 2f))
                .coerceIn(0f, totalHeightPx)
                .toDp()
        }

        fun updateFromY(localY: Float) {
            val posInTravel = (localY - (knobHeightPx / 2f)).coerceIn(0f, usableTravelPx)
            val newVal = 1f - (posInTravel / usableTravelPx)
            onValueChange(newVal.coerceIn(0f, 1f))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(usableTravelPx) {
                    detectTapGestures { offset ->
                        updateFromY(offset.y)
                        onDragEnd()
                    }
                }
                .pointerInput(usableTravelPx) {
                    detectDragGestures(
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() }
                    ) { change, _ ->
                        change.consume()
                        updateFromY(change.position.y)
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Trilho traseiro bem visível
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(trackWidth)
                    .clip(RoundedCornerShape(trackWidth / 2))
                    .background(Color(0xFF111827))
                    .border(1.dp, Color(0xFF26334D), RoundedCornerShape(trackWidth / 2))
            )

            // Preenchimento ativo subindo de baixo até o knob
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(trackWidth)
                    .height(activeFillHeightDp)
                    .clip(RoundedCornerShape(trackWidth / 2))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.95f),
                                accentColor.copy(alpha = 0.45f)
                            )
                        )
                    )
            )

            // Knob largo e preenchido
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, knobOffsetYpx.roundToInt()) }
                    .width(knobWidth)
                    .height(knobHeight)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF283548),
                                Color(0xFF141C2B)
                            )
                        )
                    )
                    .border(1.5.dp, accentColor, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                // Risco central do knob
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(accentColor)
                )
            }
        }
    }
}
