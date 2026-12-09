package com.tmtimbres.app.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.tmtimbres.app.model.LayerUiState

private fun noteName(midi: Int): String {
    val n = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return "${n[(midi % 12).coerceIn(0, 11)]}${(midi / 12) - 1}"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TunedWebView(
    url: String,
    zoomPercent: Int,
    desktopUserAgent: Boolean,
    reloadKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val mobileUa = remember {
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
    val desktopUa = remember {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
    val targetUa = if (desktopUserAgent) desktopUa else mobileUa

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportZoom(true)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString = targetUa
                tag = reloadKey
                setInitialScale(zoomPercent.coerceIn(45, 150))
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                        super.onPageFinished(view, loadedUrl)
                        view?.setInitialScale(zoomPercent.coerceIn(45, 150))
                    }
                }
                loadUrl(url)
            }
        },
        update = { wv ->
            val uaChanged = wv.settings.userAgentString != targetUa
            if (uaChanged) {
                wv.settings.userAgentString = targetUa
            }
            if (uaChanged || wv.url != url || wv.tag != reloadKey) {
                wv.tag = reloadKey
                wv.loadUrl(url)
            }
            wv.setInitialScale(zoomPercent.coerceIn(45, 150))
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
    )
}

@Composable
fun WebBrowserPane(
    inputValue: String,
    onInputChange: (String) -> Unit,
    inputLabel: String,
    actionLabel: String,
    onAction: () -> Unit,
    url: String,
    zoomPercent: Int,
    onZoomChange: (Int) -> Unit,
    desktopMode: Boolean,
    onToggleDesktopMode: () -> Unit,
    reloadKey: Int = 0,
    onHomeClick: (() -> Unit)? = null,
    shortcuts: List<Pair<String, () -> Unit>> = emptyList(),
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onZoomChange((zoomPercent - 10).coerceIn(45, 130)) },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 7.dp)
            ) { Text("Z-", fontSize = 10.sp) }
            Text("$zoomPercent%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFCA28))
            OutlinedButton(
                onClick = { onZoomChange((zoomPercent + 10).coerceIn(45, 130)) },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 7.dp)
            ) { Text("Z+", fontSize = 10.sp) }
            FilterChip(
                selected = desktopMode,
                onClick = onToggleDesktopMode,
                label = { Text(if (desktopMode) "PC" else "Mobile", fontSize = 10.sp) }
            )
            shortcuts.forEach { (lbl, act) ->
                OutlinedButton(
                    onClick = act,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text(lbl, fontSize = 10.sp) }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = inputValue,
                onValueChange = onInputChange,
                singleLine = true,
                label = { Text(inputLabel) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onAction() }),
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onAction) { Text(actionLabel) }
            if (onHomeClick != null) {
                OutlinedButton(onClick = onHomeClick) { Text("Início") }
            }
        }

        TunedWebView(
            url = url,
            zoomPercent = zoomPercent,
            desktopUserAgent = desktopMode,
            reloadKey = reloadKey,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun ChannelFader(
    value: Float,
    active: Boolean,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .pointerInput(active) {
                detectVerticalDragGestures(onDragEnd = onDone, onDragCancel = onDone) { ch, dy ->
                    ch.consume()
                    onChange((value - dy / size.height.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .combinedClickable(
                onClick = { onChange(if (value > 0.05f) 0f else 1f); onDone() },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        val travel = (maxHeight - 20.dp).coerceAtLeast(1.dp)
        Column(
            Modifier.fillMaxHeight().align(Alignment.CenterStart),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("100", "75", "50", "25", "0").forEach { mark ->
                Text(mark, fontSize = 7.sp, color = Color(0xFF64748B), lineHeight = 8.sp)
            }
        }
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0C1017))
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = travel * (1f - value.coerceIn(0f, 1f)))
                .width(36.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (active) Color(0xFFFFB300) else Color(0xFF78909C))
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
    val startMidi = 36
    val endMidi = 96
    val whiteNotes = remember {
        (startMidi..endMidi).filter { (it % 12) in setOf(0, 2, 4, 5, 7, 9, 11) }
    }
    val blackNotes = remember {
        whiteNotes.mapIndexedNotNull { whiteIdx, midi ->
            val next = midi + 1
            if (next <= endMidi && (next % 12) in setOf(1, 3, 6, 8, 10)) whiteIdx to next else null
        }
    }
    val zoneColors = listOf(
        Color(0xFFFFB300),
        Color(0xFF38BDF8),
        Color(0xFF4CAF50),
        Color(0xFFF472B6),
        Color(0xFFA78BFA),
        Color(0xFFFB7185)
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF070A0F))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
            .padding(3.dp)
    ) {
        val minKeyWidth = 22.dp
        val computedWidth = maxWidth / whiteNotes.size.toFloat()
        val kw = if (computedWidth < minKeyWidth) minKeyWidth else computedWidth
        val bw = kw * 0.62f
        val bh = maxHeight * 0.58f
        val scrollState = rememberScrollState()

        Box(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
        ) {
            Box(Modifier.width(kw * whiteNotes.size).fillMaxHeight()) {
                Row(Modifier.fillMaxSize()) {
                    whiteNotes.forEach { n ->
                        val down = pressedNotes.contains(n)
                        val matchingZones = activeLayers.filter { n in it.minKey..it.maxKey }
                        val whiteBg = if (down) {
                            Brush.verticalGradient(listOf(Color(0xFFFFCA28), Color(0xFFF59E0B)))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1)))
                        }
                        Box(
                            Modifier
                                .width(kw)
                                .fillMaxHeight()
                                .padding(horizontal = 0.5.dp)
                                .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                                .background(whiteBg)
                                .pointerInput(n) {
                                    detectTapGestures(
                                        onPress = {
                                            onPressNote(n, 0.78f)
                                            try { tryAwaitRelease() } finally { onReleaseNote(n) }
                                        }
                                    )
                                }
                        ) {
                            if (matchingZones.isNotEmpty()) {
                                Row(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 2.dp, start = 2.dp, end = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    matchingZones.take(3).forEach { z ->
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(1.5.dp))
                                                .background(zoneColors[z.index % zoneColors.size])
                                        )
                                    }
                                }
                            }
                            Text(
                                noteName(n),
                                color = if (down) Color(0xFF090C10) else Color(0xFF334155),
                                fontSize = if (n % 12 == 0) 8.sp else 7.sp,
                                fontWeight = if (down || n % 12 == 0) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 3.dp)
                            )
                        }
                    }
                }

                blackNotes.forEach { (wi, n) ->
                    val down = pressedNotes.contains(n)
                    val blackBg = if (down) {
                        Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16)))
                    }
                    Box(
                        Modifier
                            .offset(x = kw * (wi + 1) - bw / 2f)
                            .width(bw)
                            .height(bh)
                            .zIndex(3f)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(blackBg)
                            .border(
                                0.8.dp,
                                if (down) Color(0xFF7DD3FC) else Color(0xFF334155),
                                RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                            )
                            .pointerInput(n) {
                                detectTapGestures(
                                    onPress = {
                                        onPressNote(n, 0.82f)
                                        try { tryAwaitRelease() } finally { onReleaseNote(n) }
                                    }
                                )
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (down) {
                            Text(
                                noteName(n),
                                color = Color.White,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KontaktLevelMeter(level01: Float, muted: Boolean, modifier: Modifier = Modifier) {
    val clamped = if (muted) 0f else level01.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF090C11))
            .border(1.dp, Color(0xFF28303D), RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MASTER BUS / PA", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9AA7B8))
            Text(
                if (muted) "MUTED" else "${(clamped * 100).toInt()}%",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (muted) Color(0xFFEF5350) else Color(0xFFFFB300)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF151B24))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF2E7D32), Color(0xFFFFB300), Color(0xFFE53935))
                        )
                    )
            )
        }
    }
}

@Composable
fun KontaktModuleCard(
    title: String,
    badge: String,
    accent: Color = Color(0xFFFFB300),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1A202C), Color(0xFF11151D)))
            )
            .border(1.dp, Color(0xFF2C3545), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF3F6FA))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0A0D12))
                    .border(1.dp, Color(0xFF2A3342), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badge, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        content()
    }
}
