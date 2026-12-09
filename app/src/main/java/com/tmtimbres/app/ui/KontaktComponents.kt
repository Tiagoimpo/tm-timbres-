package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState

@Composable
fun KontaktModuleCard(
    title: String,
    badge: String,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF131924))
            .border(1.dp, Color(0xFF263042), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1))
        }
        content()
    }
}

@Composable
fun KontaktLevelMeter(
    level01: Float,
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    val clamped = if (muted) 0f else level01.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0A0E14))
            .border(1.dp, Color(0xFF252E3D), RoundedCornerShape(4.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF22C55E), Color(0xFFFBBF24), Color(0xFFEF4444))
                    )
                )
        )
    }
}

@Composable
fun ChannelFader(
    value: Float,
    active: Boolean,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0E14))
            .border(1.dp, if (active) Color(0xFF334155) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
            .pointerInput(onLongPress) {
                if (onLongPress != null) {
                    detectTapGestures(onLongPress = { onLongPress() })
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { onDone() },
                    onDragCancel = { onDone() }
                ) { change, dragAmount ->
                    change.consume()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    onChange((clamped - dragAmount / h).coerceIn(0f, 1f))
                }
            }
            .padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        val fillColor = if (active) Color(0xFFFFB300) else Color(0xFF475569)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.55f)
                .fillMaxHeight(clamped)
                .clip(RoundedCornerShape(4.dp))
                .background(fillColor.copy(alpha = 0.85f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = -(maxHeight * clamped - 5.dp).coerceIn(0.dp, (maxHeight - 10.dp).coerceAtLeast(0.dp)))
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFFF8FAFC))
                .border(1.dp, Color(0xFF0F172A), RoundedCornerShape(3.dp))
        )
    }
}

@Composable
fun Mini61KeyVisualizer(
    pressedNotes: List<Int>,
    activeLayers: List<LayerUiState>,
    onPressNote: (Int, Float) -> Unit,
    onReleaseNote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val whites = listOf(0, 2, 4, 5, 7, 9, 11)
    val blacks = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)
    val startNote = 36 // C2

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF06080C))
            .border(1.dp, Color(0xFF232B3B), RoundedCornerShape(8.dp))
            .padding(2.dp)
    ) {
        val kw = (maxWidth / 21f).coerceAtLeast(18.dp)
        val bw = kw * 0.62f
        val bh = maxHeight * 0.58f
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            Box(Modifier.width(kw * 36).fillMaxHeight()) {
                Row(Modifier.fillMaxSize()) {
                    repeat(5) { oct ->
                        whites.forEach { off ->
                            val n = (startNote + oct * 12 + off).coerceIn(0, 127)
                            val down = pressedNotes.contains(n)
                            val hasZone = activeLayers.any { n in it.minKey..it.maxKey }
                            Box(
                                Modifier
                                    .width(kw)
                                    .fillMaxHeight()
                                    .padding(0.5.dp)
                                    .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(if (down) Color(0xFFFFB300) else if (hasZone) Color(0xFFE2E8F0) else Color(0xFFCBD5E1))
                                    .pointerInput(n) {
                                        detectTapGestures(
                                            onPress = {
                                                onPressNote(n, 0.75f)
                                                try {
                                                    tryAwaitRelease()
                                                } finally {
                                                    onReleaseNote(n)
                                                }
                                            }
                                        )
                                    }
                            )
                        }
                    }
                    val topC = (startNote + 60).coerceIn(0, 127)
                    val topDown = pressedNotes.contains(topC)
                    Box(
                        Modifier
                            .width(kw)
                            .fillMaxHeight()
                            .padding(0.5.dp)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (topDown) Color(0xFFFFB300) else Color(0xFFE2E8F0))
                            .pointerInput(topC) {
                                detectTapGestures(
                                    onPress = {
                                        onPressNote(topC, 0.75f)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            onReleaseNote(topC)
                                        }
                                    }
                                )
                            }
                    )
                }
                repeat(5) { oct ->
                    blacks.forEach { (wi, bo) ->
                        val n = (startNote + oct * 12 + bo).coerceIn(0, 127)
                        val down = pressedNotes.contains(n)
                        Box(
                            Modifier
                                .offset(x = kw * (oct * 7 + wi + 1) - bw / 2f)
                                .width(bw)
                                .height(bh)
                                .zIndex(2f)
                                .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(if (down) Color(0xFF38BDF8) else Color(0xFF0F172A))
                                .pointerInput(n) {
                                    detectTapGestures(
                                        onPress = {
                                            onPressNote(n, 0.8f)
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                onReleaseNote(n)
                                            }
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }
    }
}
