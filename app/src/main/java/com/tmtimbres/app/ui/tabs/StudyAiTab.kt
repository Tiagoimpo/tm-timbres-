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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

private enum class StudySubTab(val label: String) {
    YOUTUBE("YouTube"),
    CHORDS("Cifras & Sites"),
    AI("IA"),
    STEMS("Stems")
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
    chordsText: String,
    onChordsChange: (String) -> Unit,
    aiPrompt: String,
    onAiPromptChange: (String) -> Unit,
    aiResponse: String,
    aiLoading: Boolean,
    onAskAi: () -> Unit,
    onClearAi: () -> Unit,
    browserUrl: String,
    onBrowserUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSubTab by remember { mutableStateOf(StudySubTab.YOUTUBE) }
    var zoomPercent by remember { mutableIntStateOf(85) }
    var desktopMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F17))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra única, compacta e limpa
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
            // Abas principais à esquerda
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
                                activeSubTab = tab
                                if (tab == StudySubTab.YOUTUBE && !browserUrl.contains("youtube.com")) {
                                    onBrowserUrlChange("https://m.youtube.com")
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

            // Controles compactos de Zoom e Modo de Tela à direita (apenas quando o navegador está visível)
            if (activeSubTab == StudySubTab.YOUTUBE || activeSubTab == StudySubTab.STEMS) {
                Spacer(Modifier.width(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactPillButton(text = "Z-") {
                        zoomPercent = (zoomPercent - 10).coerceIn(40, 150)
                    }
                    Text(
                        text = "$zoomPercent%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB300)
                    )
                    CompactPillButton(text = "Z+") {
                        zoomPercent = (zoomPercent + 10).coerceIn(40, 150)
                    }
                    CompactPillButton(
                        text = if (desktopMode) "PC" else "Mobile",
                        highlighted = desktopMode
                    ) {
                        desktopMode = !desktopMode
                    }
                }
            }
        }

        // Área principal ocupando todo o restante da tela
        when (activeSubTab) {
            StudySubTab.YOUTUBE -> {
                WebBrowserPane(
                    url = browserUrl.ifBlank { "https://m.youtube.com" },
                    onUrlChange = onBrowserUrlChange,
                    zoomPercent = zoomPercent,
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
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Atalhos rápidos de sites musicais
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Cifra Club" to "https://www.cifraclub.com.br",
                            "Letras.mus" to "https://www.letras.mus.br",
                            "Ultimate Guitar" to "https://www.ultimate-guitar.com"
                        ).forEach { (label, siteUrl) ->
                            CompactPillButton(text = label) {
                                onBrowserUrlChange(siteUrl)
                                activeSubTab = StudySubTab.YOUTUBE
                            }
                        }
                    }

                    // Bloco de notas de cifras
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF131923))
                            .border(1.dp, Color(0xFF232D3F), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BLOCO DE CIFRAS & PROGRESSÕES",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFB300)
                        )
                        OutlinedTextField(
                            value = chordsText,
                            onValueChange = onChordsChange,
                            minLines = 6,
                            maxLines = 14,
                            placeholder = { Text("Cole ou escreva suas cifras aqui...", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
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
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = onAiPromptChange,
                        minLines = 2,
                        maxLines = 4,
                        placeholder = { Text("Ex: Sugira acordes de passagem para C - Am - F - G", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAskAi,
                            enabled = !aiLoading,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.weight(1f)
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
                        OutlinedButton(
                            onClick = onClearAi,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Limpar", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                        }
                    }
                    if (aiResponse.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0A0E15))
                                .border(1.dp, Color(0xFF232C3B), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = aiResponse,
                                fontSize = 12.sp,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }

            StudySubTab.STEMS -> {
                WebBrowserPane(
                    url = "https://vocalremover.org/pt/",
                    onUrlChange = onBrowserUrlChange,
                    zoomPercent = zoomPercent,
                    desktopMode = desktopMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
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
