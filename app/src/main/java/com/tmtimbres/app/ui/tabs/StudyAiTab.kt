package com.tmtimbres.app.ui.tabs

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserPane(
    url: String,
    onUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputUrl by remember(url) { mutableStateOf(url) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0D121A))
            .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputUrl,
                onValueChange = { inputUrl = it },
                singleLine = true,
                label = { Text("URL / Pesquisa", fontSize = 10.sp) },
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val normalized = normalizeWebUrl(inputUrl)
                    inputUrl = normalized
                    onUrlChange(normalized)
                    webViewRef?.loadUrl(normalized)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("Ir", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "YouTube" to "https://m.youtube.com",
                "Cifra Club" to "https://www.cifraclub.com.br",
                "Gemini" to "https://gemini.google.com"
            ).forEach { (label, target) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF17202E))
                        .border(1.dp, Color(0xFF2D3A4E), RoundedCornerShape(6.dp))
                        .clickable {
                            inputUrl = target
                            onUrlChange(target)
                            webViewRef?.loadUrl(target)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(label, fontSize = 10.sp, color = Color(0xFFE2E8F0), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            loadedUrl?.let {
                                inputUrl = it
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
                val target = normalizeWebUrl(url)
                if (wv.url != target && target.isNotBlank()) {
                    wv.loadUrl(target)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    }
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
    var showBrowser by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141A24))
                .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "BLOCO DE CIFRAS & PROGRESSÕES",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFFB300)
            )
            OutlinedTextField(
                value = chordsText,
                onValueChange = onChordsChange,
                minLines = 3,
                maxLines = 6,
                label = { Text("Cifras / Letras", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141A24))
                .border(1.dp, Color(0xFF283244), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "ASSISTENTE IA DE ESTUDO MUSICAL",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF38BDF8)
            )
            OutlinedTextField(
                value = aiPrompt,
                onValueChange = onAiPromptChange,
                minLines = 2,
                maxLines = 4,
                label = { Text("Pergunta sobre harmonia, escalas ou timbres", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAskAi,
                    enabled = !aiLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (aiLoading) "A gerar..." else "Perguntar à IA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(onClick = onClearAi) {
                    Text("Limpar", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                }
            }
            if (aiResponse.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0B0F17))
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "NAVEGADOR INTEGRADO",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4CAF50)
            )
            OutlinedButton(onClick = { showBrowser = !showBrowser }) {
                Text(
                    if (showBrowser) "Ocultar navegador" else "Mostrar navegador",
                    fontSize = 11.sp,
                    color = Color(0xFFE2E8F0)
                )
            }
        }

        if (showBrowser) {
            WebBrowserPane(
                url = browserUrl,
                onUrlChange = onBrowserUrlChange,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
