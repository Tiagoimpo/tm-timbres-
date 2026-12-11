package com.tmtimbres.app.ui.tabs

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tmtimbres.app.model.AiChatMessage
import com.tmtimbres.app.model.StemTrackUi
import kotlin.math.roundToInt

private val StudioBg = Color(0xFF070B10)
private val StudioCard = Color(0xFF0E1520)
private val StudioControl = Color(0xFF141E2C)
private val StudioBorder = Color(0xFF283446)
private val StudioCyan = Color(0xFF1CC8FF)
private val StudioBlue = Color(0xFF0284C7)
private val StudioAmber = Color(0xFFFFB300)
private val StudioGreen = Color(0xFF22C55E)
private val StudioText = Color(0xFFF8FAFC)
private val StudioMuted = Color(0xFF94A3B8)
private val StudioInk = Color(0xFF070B10)

private enum class StudySubTab(val index: Int, val label: String) {
    YOUTUBE(0, "YouTube"),
    CHORDS(2, "Cifras & Sites"),
    AI(1, "IA"),
    STEMS(3, "Stems")
}

private fun normalizeWebUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return "https://m.youtube.com"
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
    return "https://www.google.com/search?q=${trimmed.replace(" ", "+")}"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserPane(
    url: String,
    onUrlChange: (String) -> Unit,
    zoomPercent: Int = 100,
    desktopMode: Boolean = false,
    showToolbar: Boolean = true,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var addressInput by remember(url) { mutableStateOf(url) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioCard)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp)),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showToolbar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioControl)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactPillButton(
                    text = "◀",
                    onClick = { if (canGoBack) webViewRef?.goBack() }
                )
                CompactPillButton(
                    text = "▶",
                    onClick = { if (canGoForward) webViewRef?.goForward() }
                )
                CompactPillButton(
                    text = "↻",
                    onClick = { webViewRef?.reload() }
                )
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    singleLine = true,
                    placeholder = { Text("URL ou busca...", fontSize = 10.sp, color = StudioMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = StudioText,
                        unfocusedTextColor = StudioText,
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioBg,
                        unfocusedContainerColor = StudioBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                )
                CompactPillButton(
                    text = "Ir",
                    highlighted = true,
                    onClick = {
                        val normalized = normalizeWebUrl(addressInput)
                        addressInput = normalized
                        onUrlChange(normalized)
                        webViewRef?.loadUrl(normalized)
                    }
                )
            }
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.textZoom = zoomPercent
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                            loadedUrl?.let {
                                addressInput = it
                                onUrlChange(it)
                            }
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl(normalizeWebUrl(url))
                    webViewRef = this
                }
            },
            update = { wv ->
                wv.settings.textZoom = zoomPercent
                val desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                val currentUa = wv.settings.userAgentString ?: ""
                if (desktopMode && !currentUa.contains("X11; Linux x86_64")) {
                    wv.settings.userAgentString = desktopUa
                    wv.reload()
                } else if (!desktopMode && currentUa.contains("X11; Linux x86_64")) {
                    wv.settings.userAgentString = null
                    wv.reload()
                }

                canGoBack = wv.canGoBack()
                canGoForward = wv.canGoForward()

                val target = normalizeWebUrl(url)
                if (wv.url != target && target.isNotBlank()) {
                    wv.loadUrl(target)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
fun StudyAiTab(
    studyTab: Int,
    onSelectStudyTab: (Int) -> Unit,
    webZoom: Int,
    onWebZoomChange: (Int) -> Unit,
    desktopMode: Boolean,
    onToggleDesktopMode: () -> Unit,
    ytUrl: String,
    webUrl: String,
    onWebUrlChange: (String) -> Unit,
    searchUrl: String,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onPasteClipboard: () -> String,
    aiMsgs: List<AiChatMessage>,
    aiLoading: Boolean,
    aiInput: String,
    onAiInputChange: (String) -> Unit,
    onSendAiMessage: (String) -> Unit,
    playingStems: Boolean,
    onTogglePlayStems: () -> Unit,
    stems: List<StemTrackUi>,
    onPickStemAudio: (Int) -> Unit,
    onStemVolumeChange: (Int, Float) -> Unit,
    onToggleStemMute: (Int) -> Unit,
    onToggleStemSolo: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSubTab = StudySubTab.entries.firstOrNull { it.index == studyTab } ?: StudySubTab.YOUTUBE
    var currentYtUrl by remember(ytUrl) { mutableStateOf(ytUrl.ifBlank { "https://m.youtube.com" }) }
    val hiddenMsgKeys = remember { mutableStateListOf<String>() }

    val quickPrompts = listOf(
        "Campo harmônico de C maior e G maior",
        "Acordes de passagem para I - vi - IV - V",
        "Sugestão de timbres (Piano, Pad, Lead) para worship"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBg)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra superior de sub-abas + zoom/modo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioCard)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudySubTab.entries.forEach { tab ->
                    val selected = activeSubTab == tab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) StudioAmber else StudioControl)
                            .border(
                                width = 1.dp,
                                color = if (selected) StudioAmber else StudioBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onSelectStudyTab(tab.index)
                                if (tab == StudySubTab.YOUTUBE && !currentYtUrl.contains("youtube.com")) {
                                    currentYtUrl = "https://m.youtube.com"
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) StudioInk else StudioText,
                            maxLines = 1
                        )
                    }
                }
            }

            if (activeSubTab == StudySubTab.YOUTUBE || activeSubTab == StudySubTab.CHORDS) {
                Spacer(Modifier.width(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactPillButton(text = "Z-") {
                        onWebZoomChange((webZoom - 10).coerceIn(50, 160))
                    }
                    Text(
                        text = "$webZoom%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = StudioAmber
                    )
                    CompactPillButton(text = "Z+") {
                        onWebZoomChange((webZoom + 10).coerceIn(50, 160))
                    }
                    CompactPillButton(
                        text = if (desktopMode) "PC" else "Mobile",
                        highlighted = desktopMode,
                        onClick = onToggleDesktopMode
                    )
                }
            }
        }

        when (activeSubTab) {
            StudySubTab.YOUTUBE -> {
                WebBrowserPane(
                    url = currentYtUrl,
                    onUrlChange = { currentYtUrl = it },
                    zoomPercent = webZoom,
                    desktopMode = desktopMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            StudySubTab.CHORDS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "Cifra Club" to "https://www.cifraclub.com.br",
                            "Letras" to "https://www.letras.mus.br",
                            "Google" to searchUrl.ifBlank { "https://www.google.com/" }
                        ).forEach { (label, siteUrl) ->
                            CompactPillButton(text = label) {
                                onWebUrlChange(siteUrl)
                            }
                        }
                    }

                    WebBrowserPane(
                        url = webUrl.ifBlank { searchUrl.ifBlank { "https://www.cifraclub.com.br/" } },
                        onUrlChange = onWebUrlChange,
                        zoomPercent = webZoom,
                        desktopMode = desktopMode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            StudySubTab.AI -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCard)
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ESTÚDIO IA · HARMONIA & TIMBRES",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StudioCyan
                        )
                        if (aiMsgs.isNotEmpty()) {
                            CompactPillButton(text = "Ocultar chat") {
                                aiMsgs.forEachIndexed { i, m ->
                                    val key = "$i:${m.role}:${m.text.take(20)}"
                                    if (key !in hiddenMsgKeys) hiddenMsgKeys.add(key)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = onApiKeyChange,
                            singleLine = true,
                            label = { Text("Gemini API Key", fontSize = 10.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = StudioText,
                                unfocusedTextColor = StudioText,
                                focusedBorderColor = StudioCyan,
                                unfocusedBorderColor = StudioBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val pasted = onPasteClipboard()
                                if (pasted.isNotBlank()) onApiKeyChange(pasted)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("Colar", fontSize = 10.sp, color = StudioText)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPrompts.forEach { prompt ->
                            CompactPillButton(text = prompt) {
                                onAiInputChange(prompt)
                                onSendAiMessage(prompt)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = aiInput,
                        onValueChange = onAiInputChange,
                        minLines = 2,
                        maxLines = 4,
                        placeholder = {
                            Text(
                                "Ex: Sugira acordes de passagem para C - Am - F - G",
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = StudioText,
                            unfocusedTextColor = StudioText,
                            focusedBorderColor = StudioCyan,
                            unfocusedBorderColor = StudioBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (aiInput.isNotBlank()) onSendAiMessage(aiInput.trim())
                        },
                        enabled = !aiLoading,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (aiLoading) "Gerando resposta..." else "Perguntar à IA",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    aiMsgs.forEachIndexed { index, msg ->
                        val key = "$index:${msg.role}:${msg.text.take(20)}"
                        if (key !in hiddenMsgKeys) {
                            val isUser = msg.role == "user"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isUser) StudioControl else StudioBg)
                                    .border(
                                        1.dp,
                                        if (isUser) StudioCyan.copy(alpha = 0.4f) else StudioBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    fontSize = 12.sp,
                                    color = StudioText
                                )
                            }
                        }
                    }
                }
            }

            StudySubTab.STEMS -> {
                val hasSolo = stems.any { it.solo }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCard)
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "STEMS / MULTITRACK",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = StudioAmber
                            )
                            Text(
                                text = if (hasSolo) "Modo SOLO ativo" else "Mistura ativa",
                                fontSize = 9.sp,
                                color = if (hasSolo) StudioCyan else StudioMuted
                            )
                        }

                        Button(
                            onClick = onTogglePlayStems,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (playingStems) StudioGreen else StudioBlue
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = if (playingStems) "Parar Stems" else "Tocar Stems",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (playingStems) StudioInk else StudioText
                            )
                        }
                    }

                    stems.forEach { stem ->
                        val volPct = (stem.volume01.coerceIn(0f, 1f) * 100f).roundToInt()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioBg)
                                .border(
                                    1.dp,
                                    if (stem.solo) StudioCyan else StudioBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stem.label} · ${stem.fileName.ifBlank { "Sem áudio" }} ($volPct%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StudioText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CompactPillButton("Áudio") { onPickStemAudio(stem.id) }
                                    CompactPillButton("M", highlighted = stem.muted) { onToggleStemMute(stem.id) }
                                    CompactPillButton("S", highlighted = stem.solo) { onToggleStemSolo(stem.id) }
                                }
                            }
                            Slider(
                                value = stem.volume01.coerceIn(0f, 1f),
                                onValueChange = { onStemVolumeChange(stem.id, it) },
                                colors = SliderDefaults.colors(
                                    thumbColor = StudioCyan,
                                    activeTrackColor = StudioCyan,
                                    inactiveTrackColor = StudioControl
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPillButton(
    text: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) StudioBlue else StudioControl)
            .border(
                width = 1.dp,
                color = if (highlighted) StudioCyan else StudioBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = StudioText,
            maxLines = 1
        )
    }
}
