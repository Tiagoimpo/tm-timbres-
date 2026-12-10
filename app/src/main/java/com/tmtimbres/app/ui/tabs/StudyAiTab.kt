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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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

private enum class StudySubTab(val index: Int, val label: String) {
    YOUTUBE(0, "YouTube"),
    CHORDS(2, "Cifras & Sites"),
    AI(1, "IA"),
    STEMS(3, "Stems")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserPane(
    url: String,
    onUrlChange: (String) -> Unit,
    zoomPercent: Int = 100,
    desktopMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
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
                        loadedUrl?.let { onUrlChange(it) }
                    }
                }
                webChromeClient = WebChromeClient()
                loadUrl(normalizeWebUrl(url))
                webViewRef = this
            }
        },
        update = { wv ->
            wv.settings.textZoom = zoomPercent
            val targetUa = if (desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            } else {
                null
            }
            if (wv.settings.userAgentString != targetUa && targetUa != null) {
                wv.settings.userAgentString = targetUa
                wv.reload()
            } else if (!desktopMode && wv.settings.userAgentString.contains("X11; Linux x86_64")) {
                wv.settings.userAgentString = null
                wv.reload()
            }

            val target = normalizeWebUrl(url)
            if (wv.url != target && target.isNotBlank()) {
                wv.loadUrl(target)
            }
        },
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
    )
}

private fun normalizeWebUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return "https://m.youtube.com"
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
    return "https://www.google.com/search?q=${trimmed.replace(" ", "+")}"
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F17))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF131923))
                .border(1.dp, Color(0xFF232D3F), RoundedCornerShape(10.dp))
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
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) Color(0xFF334155) else Color(0xFF1A2230))
                            .border(
                                width = 1.dp,
                                color = if (selected) Color(0xFFFFB300) else Color(0xFF2B3548),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                onSelectStudyTab(tab.index)
                                if (tab == StudySubTab.YOUTUBE && !currentYtUrl.contains("youtube.com")) {
                                    currentYtUrl = "https://m.youtube.com"
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFFCBD5E1),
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
                        onWebZoomChange((webZoom - 10).coerceIn(40, 150))
                    }
                    Text(
                        text = "$webZoom%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB300)
                    )
                    CompactPillButton(text = "Z+") {
                        onWebZoomChange((webZoom + 10).coerceIn(40, 150))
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Cifra Club" to "https://www.cifraclub.com.br",
                            "Letras.mus" to "https://www.letras.mus.br",
                            "Busca" to searchUrl.ifBlank { "https://www.google.com/" }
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
                        .background(Color(0xFF131923))
                        .border(1.dp, Color(0xFF232D3F), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ASSISTENTE IA DE ESTUDO MUSICAL",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF38BDF8)
                    )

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
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val pasted = onPasteClipboard()
                                if (pasted.isNotBlank()) onApiKeyChange(pasted)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("Colar", fontSize = 10.sp)
                        }
                    }

                    OutlinedTextField(
                        value = aiInput,
                        onValueChange = onAiInputChange,
                        minLines = 2,
                        maxLines = 4,
                        placeholder = { Text("Ex: Sugira acordes de passagem para C - Am - F - G", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (aiInput.isNotBlank()) onSendAiMessage(aiInput.trim())
                        },
                        enabled = !aiLoading,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (aiLoading) "Gerando..." else "Perguntar à IA",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    aiMsgs.forEach { msg ->
                        val isUser = msg.role == "user"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isUser) Color(0xFF1E293B) else Color(0xFF0A0E15))
                                .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = msg.text,
                                fontSize = 12.sp,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }

            StudySubTab.STEMS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF131923))
                        .border(1.dp, Color(0xFF232D3F), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "STEMS / MULTITRACK",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFB300)
                        )
                        Button(
                            onClick = onTogglePlayStems,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(if (playingStems) "Parar Stems" else "Tocar Stems", fontSize = 10.sp)
                        }
                    }

                    stems.forEach { stem ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0E141E))
                                .border(1.dp, Color(0xFF232D3F), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stem.label} · ${stem.fileName.ifBlank { "Sem áudio" }}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CompactPillButton("Áudio") { onPickStemAudio(stem.index) }
                                    CompactPillButton("M", highlighted = stem.muted) { onToggleStemMute(stem.index) }
                                    CompactPillButton("S", highlighted = stem.solo) { onToggleStemSolo(stem.index) }
                                }
                            }
                            Slider(
                                value = stem.volume01,
                                onValueChange = { onStemVolumeChange(stem.index, it) },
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
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) Color(0xFF0284C7) else Color(0xFF1A2230))
            .border(
                width = 1.dp,
                color = if (highlighted) Color(0xFF38BDF8) else Color(0xFF2B3548),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}
