package com.tmtimbres.app.ui.tabs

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

private val MeterWell = Color(0xFF070B14)
private val MeterBorder = Color(0xFF1E2B42)
private val MeterCyanDim = Color(0xFF008394)
private val MeterGreen = Color(0xFF00E676)
private val MeterRed = Color(0xFFFF1744)
private val MeterText = Color(0xFFF1F5F9)
private val MeterMuted = Color(0xFF64748B)
private val MeterShape = RoundedCornerShape(6.dp)

internal fun formatDb(vol01: Float): String {
    val v = vol01.coerceIn(0f, 1f)
    if (v <= 0.002f) return "-∞"
    val db = (20.0 * log10(v.toDouble())).coerceIn(-60.0, 6.0)
    val formatted = String.format(Locale.getDefault(), "%.1f", db)
    return if (db > 0.0) "+${formatted}dB" else "${formatted}dB"
}

@Composable
internal fun ColorLedEncoderKnob(
    label: String,
    value01: Float,
    accentColor: Color,
    onChange01: (Float) -> Unit,
    onResetCenter: () -> Unit,
    onRequestMap: () -> Unit,
    modifier: Modifier = Modifier,
    knobSize: Dp = 24.dp
) {
    val clamped = value01.coerceIn(0f, 1f)
    val latestValue by rememberUpdatedState(clamped)
    val latestChange by rememberUpdatedState(onChange01)
    val latestReset by rememberUpdatedState(onResetCenter)
    val latestMap by rememberUpdatedState(onRequestMap)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Box(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { latestReset() },
                        onLongPress = { latestMap() }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount / 65f
                        latestChange((latestValue + delta).coerceIn(0f, 1f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 2.4.dp.toPx()
                val pad = strokeW * 0.75f
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                val startAngle = 135f
                val sweepFull = 270f

                drawArc(
                    color = Color(0xFF1A2538),
                    startAngle = startAngle,
                    sweepAngle = sweepFull,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = sweepFull * clamped,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val radius = size.minDimension * 0.30f
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF334155), Color(0xFF0B101B)),
                        center = Offset(cx - 2f, cy - 2f),
                        radius = radius * 1.4f
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.75f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )

                val angleRad = ((startAngle + (sweepFull * clamped)) * PI / 180.0)
                val px = cx + (radius * 0.78f * cos(angleRad)).toFloat()
                val py = cy + (radius * 0.78f * sin(angleRad)).toFloat()
                drawLine(
                    color = MeterText,
                    start = Offset(cx, cy),
                    end = Offset(px, py),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Box(
            modifier = Modifier
                .width(10.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )

        Text(
            text = label,
            fontSize = 6.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = MeterMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = onRequestMap)
        )
    }
}

@Composable
internal fun LiveTimbreWaveMeter(
    volume01: Float,
    isAudiblyActive: Boolean,
    isSoundingNow: Boolean,
    activeNoteCount: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val targetLevel = when {
        !isAudiblyActive -> 0f
        isSoundingNow -> (volume01.coerceIn(0f, 1f) * (0.78f + (activeNoteCount.coerceIn(1, 5) * 0.055f))).coerceIn(0.20f, 1f)
        else -> (volume01.coerceIn(0f, 1f) * 0.14f).coerceIn(0f, 0.14f)
    }

    val animatedLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = tween(durationMillis = if (isSoundingNow) 70 else 240),
        label = "vu_level"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSoundingNow) 380 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier
            .clip(MeterShape)
            .background(MeterWell)
            .border(
                width = 1.dp,
                color = if (isSoundingNow && isAudiblyActive) accentColor else MeterBorder,
                shape = MeterShape
            )
            .padding(3.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val fillHeight = h * animatedLevel.coerceIn(0f, 1f)
            val topY = h - fillHeight

            if (fillHeight > 1f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MeterGreen.copy(alpha = 0.35f),
                            accentColor.copy(alpha = 0.28f),
                            MeterCyanDim.copy(alpha = 0.12f)
                        ),
                        startY = topY,
                        endY = h
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(w, fillHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            val segments = 12
            val segGap = 1.5.dp.toPx()
            val segH = ((h - segGap * (segments - 1)) / segments).coerceAtLeast(1.5.dp.toPx())
            val litCount = (animatedLevel * segments).roundToInt().coerceIn(0, segments)

            for (i in 0 until segments) {
                val segIdxFromBottom = segments - 1 - i
                val y = i * (segH + segGap)
                val isLit = segIdxFromBottom < litCount
                val segColor = when {
                    !isLit -> Color(0xFF141E2E)
                    segIdxFromBottom >= 10 -> MeterRed
                    segIdxFromBottom >= 7 -> MeterGreen
                    else -> accentColor
                }
                drawRoundRect(
                    color = segColor.copy(alpha = if (isLit) 0.72f else 0.45f),
                    topLeft = Offset(1.dp.toPx(), y),
                    size = Size((w - 2.dp.toPx()).coerceAtLeast(1f), segH),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }

            val centerX = w * 0.5f
            val amp = if (isSoundingNow && isAudiblyActive) {
                (w * 0.35f * volume01.coerceIn(0.25f, 1f))
            } else if (isAudiblyActive) {
                w * 0.08f
            } else {
                0f
            }

            val wavePath = Path()
            val steps = 28
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val y = t * h
                val envelope = sin(t * PI.toFloat())
                val primaryWave = sin((t * 10f) + phase)
                val harmonicWave = sin((t * 19f) - (phase * 1.6f)) * 0.35f
                val x = centerX + ((primaryWave + harmonicWave) * amp * envelope)
                if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }

            drawPath(
                path = wavePath,
                color = when {
                    !isAudiblyActive -> MeterMuted.copy(alpha = 0.35f)
                    isSoundingNow -> MeterGreen
                    else -> accentColor.copy(alpha = 0.70f)
                },
                style = Stroke(
                    width = if (isSoundingNow && isAudiblyActive) 1.9.dp.toPx() else 1.1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}
