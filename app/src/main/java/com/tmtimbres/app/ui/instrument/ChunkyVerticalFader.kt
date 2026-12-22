package com.tmtimbres.app.ui.instrument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.tmtimbres.app.ui.theme.LocalTmPalette

@Composable
fun ChunkyVerticalFader(
    value01: Float? = null,
    value: Float? = null,
    accentColor: Color = Color(0xFF38BDF8),
    isMuted: Boolean = false,
    onValueChange: (Float) -> Unit,
    onDragFinished: (() -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    trackWidth: Dp = 12.dp,
    knobWidth: Dp = 34.dp,
    knobHeight: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalTmPalette.current
    val FaderTrackBg = palette.well
    val FaderBorder = palette.border
    val FaderBlueDeep = palette.accent.copy(alpha = 0.42f)
    val FaderRedBright = palette.red
    val FaderRedDeep = palette.red.copy(alpha = 0.55f)
    val FaderWhite = palette.text
    val FaderDarkInk = palette.ink
    val rawVal = value01 ?: value ?: 0f
    val safeValue = rawVal.coerceIn(0f, 1f)
    val finishCallback = onDragFinished ?: onDragEnd
    val activeTrackColor = if (isMuted) FaderRedBright else accentColor
    var trackHeightPx by remember { mutableStateOf(1f) }
    val knobHeightPx = knobHeight.value * 3f

    Box(
        modifier = modifier
            .width(46.dp)
            .fillMaxHeight()
            .onSizeChanged { size ->
                if (size.height > 0) {
                    trackHeightPx = size.height.toFloat()
                }
            }
            .pointerInput(isMuted, onLongPress) {
                detectTapGestures(
                    onLongPress = {
                        onLongPress?.invoke()
                    },
                    onTap = { offset ->
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val norm = (1f - (offset.y / h)).coerceIn(0f, 1f)
                        onValueChange(norm)
                        finishCallback?.invoke()
                    }
                )
            }
            .pointerInput(isMuted) {
                detectDragGestures(
                    onDragEnd = { finishCallback?.invoke() },
                    onDragCancel = { finishCallback?.invoke() }
                ) { change, dragAmount ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val deltaNorm = -dragAmount.y / h
                    onValueChange((safeValue + deltaNorm).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(trackWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(FaderTrackBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
        )

        Box(
            modifier = Modifier
                .width(trackWidth)
                .fillMaxHeight(safeValue)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            activeTrackColor,
                            if (isMuted) FaderRedDeep else FaderBlueDeep
                        )
                    )
                )
        )

        val thumbOffsetY = remember(safeValue, trackHeightPx, knobHeightPx) {
            val usableHeight = (trackHeightPx - knobHeightPx).coerceAtLeast(1f)
            ((1f - safeValue) * usableHeight - usableHeight * 0.5f).roundToInt()
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(x = 0, y = thumbOffsetY) }
                .width(knobWidth)
                .height(knobHeight)
                .clip(RoundedCornerShape(5.dp))
                .background(FaderWhite)
                .border(1.5.dp, activeTrackColor, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(FaderDarkInk)
            )
        }
    }
}
