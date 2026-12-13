package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private val FaderPanelBg = Color(0xFF060A14)
private val FaderTrackBg = Color(0xFF0E172A)
private val FaderBorder = Color(0xFF23324D)
private val FaderBlueBright = Color(0xFF38BDF8)
private val FaderBlueDeep = Color(0xFF1D4ED8)
private val FaderRedBright = Color(0xFFFF4D4F)
private val FaderRedDeep = Color(0xFFB91C1C)
private val FaderWhite = Color(0xFFF8FAFC)
private val FaderSilver = Color(0xFFCBD5E1)
private val FaderMuted = Color(0xFF64748B)
private val FaderDarkInk = Color(0xFF070B14)

@Composable
fun ChunkyVerticalFader(
    value01: Float,
    accentColor: Color,
    isMuted: Boolean = false,
    onValueChange: (Float) -> Unit,
    onDragFinished: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safeValue = value01.coerceIn(0f, 1f)
    val activeTrackColor = if (isMuted) FaderRedBright else accentColor
    var trackHeightPx by remember { mutableStateOf(1f) }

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
                        onDragFinished?.invoke()
                    }
                )
            }
            .pointerInput(isMuted) {
                detectDragGestures(
                    onDragEnd = { onDragFinished?.invoke() },
                    onDragCancel = { onDragFinished?.invoke() }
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
                .width(12.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(FaderTrackBg)
                .border(1.dp, FaderBorder, RoundedCornerShape(6.dp))
        )

        Box(
            modifier = Modifier
                .width(12.dp)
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

        val thumbOffsetY = remember(safeValue, trackHeightPx) {
            val usableHeight = (trackHeightPx - 22f).coerceAtLeast(1f)
            ((1f - safeValue) * usableHeight - usableHeight * 0.5f).roundToInt()
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(x = 0, y = thumbOffsetY) }
                .width(34.dp)
                .height(18.dp)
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

@Composable
fun CrispToneKnob(
    label: String,
    value01: Float,
    accentColor: Color,
    isDestructive: Boolean = false,
    onValueChange: (Float) -> Unit,
    onDragFinished: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safeVal = value01.coerceIn(0f, 1f)
    val ringColor = if (isDestructive) FaderRedBright else accentColor
    val pct = (safeVal * 100f).roundToInt()

    Column(
        modifier = modifier
            .pointerInput(isDestructive, onLongPress) {
                detectTapGestures(
                    onLongPress = { onLongPress?.invoke() },
                    onTap = {
                        val nextVal = if (safeVal < 0.45f) 0.5f else if (safeVal < 0.95f) 1.0f else 0.0f
                        onValueChange(nextVal)
                        onDragFinished?.invoke()
                    }
                )
            }
            .pointerInput(isDestructive) {
                detectDragGestures(
                    onDragEnd = { onDragFinished?.invoke() },
                    onDragCancel = { onDragFinished?.invoke() }
                ) { change, dragAmount ->
                    change.consume()
                    val delta = (dragAmount.x - dragAmount.y) / 140f
                    onValueChange((safeVal + delta).coerceIn(0f, 1f))
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(FaderTrackBg)
                .border(1.8.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(FaderPanelBg)
                    .border(1.dp, FaderWhite.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$pct%",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = FaderWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }

        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = FaderSilver,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ChannelFaderStrip(
    channelNumber: Int,
    presetName: String,
    sfLabel: String,
    volume01: Float,
    pan01: Float,
    brightness01: Float,
    bass01: Float,
    mid01: Float,
    treble01: Float,
    reverb01: Float,
    isSolo: Boolean,
    isMuted: Boolean,
    onVolumeChange: (Float) -> Unit,
    onVolumeFinished: () -> Unit,
    onPanChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onBassChange: (Float) -> Unit,
    onMidChange: (Float) -> Unit,
    onTrebleChange: (Float) -> Unit,
    onReverbChange: (Float) -> Unit,
    onToggleSolo: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenTimbre: () -> Unit,
    onOpenConfig: () -> Unit,
    onLongPressControl: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOddChannel = channelNumber % 2 == 1
    val primaryAccent = if (isOddChannel) FaderBlueBright else FaderRedBright
    val pct = (volume01 * 100f).roundToInt()
    val dbValue = if (volume01 <= 0.001f) {
        "-∞dB"
    } else {
        val db = (20.0 * kotlin.math.log10(volume01.toDouble())).coerceIn(-48.0, 6.0)
        val sign = if (db > 0.05) "+" else ""
        "$sign${db.roundToInt()}dB"
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(FaderPanelBg)
            .border(
                width = 1.2.dp,
                color = if (isMuted) FaderRedBright else primaryAccent.copy(alpha = 0.75f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "P$channelNumber",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = FaderWhite
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(FaderBlueDeep.copy(alpha = 0.35f))
                        .border(1.dp, FaderBlueBright, RoundedCornerShape(4.dp))
                        .clickable { onOpenTimbre() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "TIMBRE",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = FaderWhite
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(FaderTrackBg)
                        .border(1.dp, FaderWhite.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                        .clickable { onOpenConfig() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CFG",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = FaderWhite
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(FaderTrackBg)
                .border(0.8.dp, FaderBorder, RoundedCornerShape(6.dp))
                .clickable { onOpenTimbre() }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) FaderRedBright else FaderBlueBright)
                )
                Text(
                    text = presetName.ifBlank { "Sem Timbre" },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = FaderWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (sfLabel.isNotBlank()) {
                Text(
                    text = sfLabel,
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    color = FaderSilver.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "+6",
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    color = FaderSilver
                )
                ChunkyVerticalFader(
                    value01 = volume01,
                    accentColor = primaryAccent,
                    isMuted = isMuted,
                    onValueChange = onVolumeChange,
                    onDragFinished = onVolumeFinished,
                    onLongPress = {
                        onLongPressControl("slot_${channelNumber}_vol", "P$channelNumber VOLUME")
                    },
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "-24",
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    color = FaderSilver
                )
            }

            Column(
                modifier = Modifier.fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrispToneKnob(
                        label = "PAN",
                        value01 = pan01,
                        accentColor = FaderBlueBright,
                        onValueChange = onPanChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_pan", "P$channelNumber PAN")
                        }
                    )
                    CrispToneKnob(
                        label = "BRILHO",
                        value01 = brightness01,
                        accentColor = FaderWhite,
                        onValueChange = onBrightnessChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_tone", "P$channelNumber BRILHO")
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrispToneKnob(
                        label = "GRAVE",
                        value01 = bass01,
                        accentColor = FaderBlueBright,
                        onValueChange = onBassChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_bass", "P$channelNumber GRAVE")
                        }
                    )
                    CrispToneKnob(
                        label = "MÉDIO",
                        value01 = mid01,
                        accentColor = FaderWhite,
                        onValueChange = onMidChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_mid", "P$channelNumber MÉDIO")
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrispToneKnob(
                        label = "AGUDO",
                        value01 = treble01,
                        accentColor = FaderBlueBright,
                        onValueChange = onTrebleChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_treble", "P$channelNumber AGUDO")
                        }
                    )
                    CrispToneKnob(
                        label = "REVERB",
                        value01 = reverb01,
                        accentColor = FaderRedBright,
                        isDestructive = false,
                        onValueChange = onReverbChange,
                        onLongPress = {
                            onLongPressControl("slot_${channelNumber}_reverb", "P$channelNumber REVERB")
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (isSolo) FaderBlueBright else FaderTrackBg)
                .border(1.dp, FaderBlueBright, RoundedCornerShape(5.dp))
                .clickable { onToggleSolo() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SOLO",
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (isSolo) FaderDarkInk else FaderWhite
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (isMuted) FaderRedBright else FaderTrackBg)
                .border(1.dp, FaderRedBright, RoundedCornerShape(5.dp))
                .clickable { onToggleMute() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "MUTE",
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = FaderWhite
            )
        }

        Text(
            text = "$pct% · $dbValue",
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = if (isMuted) FaderRedBright else FaderWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
