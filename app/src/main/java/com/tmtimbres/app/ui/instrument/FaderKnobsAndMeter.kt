@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.tmtimbres.app.ui.instrument
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.tmtimbres.app.ui.theme.LocalTmPalette

@Composable
fun ColorLedEncoderKnob(
    label: String,
    value01: Float,
    accentColor: Color,
    knobSize: Dp = 32.dp,
    isLearningMidi: Boolean = false,
    onChange01: (Float) -> Unit,
    onResetCenter: () -> Unit = {},
    onRequestMap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTmPalette.current
    val KnobBg = palette.well
    val KnobCap = palette.card
    val KnobBorder = palette.border
    val KnobGreen = palette.green
    val KnobText = palette.text
    val KnobMuted = palette.muted
    val clampedValue = value01.coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragAccumulator by remember { mutableFloatStateOf(clampedValue) }
    val latestValue by rememberUpdatedState(clampedValue)
    val latestOnChange by rememberUpdatedState(onChange01)

    val animatedLevel by animateFloatAsState(
        targetValue = clampedValue,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "knob_level"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "knob_waves")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isDragging) 480 else 1100,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val activeColor = if (isLearningMidi) KnobGreen else accentColor
    val pctText = "${(clampedValue * 100f).roundToInt()}%"

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(knobSize)
                .clip(CircleShape)
                .background(KnobBg)
                .border(
                    width = if (isLearningMidi || isDragging) 1.5.dp else 1.dp,
                    color = if (isLearningMidi) KnobGreen else activeColor.copy(alpha = 0.85f),
                    shape = CircleShape
                )
                .combinedClickable(
                    onClick = {},
                    onDoubleClick = onRequestMap,
                    onLongClick = onRequestMap
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragAccumulator = latestValue
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaNorm = (-dragAmount / 110f)
                            dragAccumulator = (dragAccumulator + deltaNorm).coerceIn(0f, 1f)
                            latestOnChange(dragAccumulator)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val radius = (minOf(w, h) * 0.5f) - 2.dp.toPx()
                val center = Offset(w * 0.5f, h * 0.5f)

                // Arco externo de valor
                val startAngle = 135f
                val sweepTotal = 270f
                val sweepActive = sweepTotal * animatedLevel
                drawArc(
                    color = activeColor.copy(alpha = 0.22f),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = sweepActive,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round)
                )

                // Miolo interno com ondas subindo conforme o nível
                val innerRadius = radius * 0.78f
                drawCircle(
                    color = KnobCap,
                    radius = innerRadius,
                    center = center
                )

                // Nível que sobe dentro do knob (de baixo para cima)
                val riseHeight = innerRadius * 2f * animatedLevel
                val waveBaseY = center.y + innerRadius - riseHeight

                if (animatedLevel > 0.01f) {
                    val waveAmp = (1.5.dp.toPx() + (animatedLevel * 2.5.dp.toPx())) *
                        (if (isDragging) 1.35f else 1.0f)

                    val fillPath = Path().apply {
                        val steps = 24
                        val leftX = center.x - innerRadius
                        val rightX = center.x + innerRadius
                        moveTo(leftX, center.y + innerRadius)
                        for (s in 0..steps) {
                            val t = s.toFloat() / steps.toFloat()
                            val x = leftX + (rightX - leftX) * t
                            val waveOffset = sin((t * 2.0 * PI).toFloat() + wavePhase) * waveAmp
                            val y = (waveBaseY + waveOffset).coerceIn(
                                center.y - innerRadius,
                                center.y + innerRadius
                            )
                            lineTo(x, y)
                        }
                        lineTo(rightX, center.y + innerRadius)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        color = activeColor.copy(alpha = 0.34f)
                    )

                    // Segunda onda mais fina dentro do knob
                    val waveLine = Path().apply {
                        val steps = 24
                        val leftX = center.x - innerRadius * 0.85f
                        val rightX = center.x + innerRadius * 0.85f
                        for (s in 0..steps) {
                            val t = s.toFloat() / steps.toFloat()
                            val x = leftX + (rightX - leftX) * t
                            val waveOffset = cos((t * 2.0 * PI).toFloat() - wavePhase) * (waveAmp * 0.75f)
                            val y = (waveBaseY + waveOffset).coerceIn(
                                center.y - innerRadius * 0.85f,
                                center.y + innerRadius * 0.85f
                            )
                            if (s == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = waveLine,
                        color = activeColor.copy(alpha = 0.9f),
                        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Ponteiro do knob
                val angleRad = ((startAngle + sweepActive) * PI / 180.0).toFloat()
                val pointerStart = Offset(
                    x = center.x + cos(angleRad) * (innerRadius * 0.35f),
                    y = center.y + sin(angleRad) * (innerRadius * 0.35f)
                )
                val pointerEnd = Offset(
                    x = center.x + cos(angleRad) * (innerRadius * 0.92f),
                    y = center.y + sin(angleRad) * (innerRadius * 0.92f)
                )
                drawLine(
                    color = KnobText,
                    start = pointerStart,
                    end = pointerEnd,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = KnobBorder,
                    radius = innerRadius,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }

            if (isLearningMidi) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(KnobGreen)
                )
            }
        }

        Text(
            text = label,
            fontSize = 6.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = if (isLearningMidi) KnobGreen else KnobText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = pctText,
            fontSize = 6.sp,
            fontFamily = FontFamily.Monospace,
            color = if (isLearningMidi) KnobGreen else KnobMuted,
            maxLines = 1
        )
    }
}
