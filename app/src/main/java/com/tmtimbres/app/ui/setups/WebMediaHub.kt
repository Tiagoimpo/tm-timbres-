package com.tmtimbres.app.ui.setups
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

private val AD_HOST_KEYWORDS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google",
    "pagead2.googlesyndication.com",
    "stats.g.doubleclick.net",
    "youtube.com/api/stats/ads",
    "youtube.com/pagead/"
)

private fun isAdRequest(url: String): Boolean {
    val lower = url.lowercase()
    return AD_HOST_KEYWORDS.any { lower.contains(it) }
}

class PersistentWebHubController {
    private var attachedWebView: WebView? = null

    var currentUrl by mutableStateOf("https://m.youtube.com")
        private set

    var isDesktopMode by mutableStateOf(false)
        private set

    var pageTitle by mutableStateOf("YouTube")
        private set

    var isLoading by mutableStateOf(false)
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(ctx: Context): WebView {
        attachedWebView?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }

        return WebView(ctx.applicationContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.parseColor("#0B1120"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString = if (isDesktopMode) DESKTOP_UA else MOBILE_UA
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        pageTitle = title.trim()
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val url = request?.url?.toString().orEmpty()
                    if (url.isNotBlank() && isAdRequest(url)) {
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val targetUrl = request?.url?.toString().orEmpty()
                    if (targetUrl.isBlank()) return false
                    return isAdRequest(targetUrl)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoading = true
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                    }
                    val cleanupJs = """
                        (function() {
                            const selectors = [
                                'ytd-ad-slot-renderer',
                                'ytm-promoted-sparkles-web-renderer',
                                '.video-ads',
                                '.ytp-ad-module',
                                '[id*="ad-container"]'
                            ];
                            for (const sel of selectors) {
                                document.querySelectorAll(sel).forEach(el => el.remove());
                            }
                        })();
                    """.trimIndent()
                    view?.evaluateJavascript(cleanupJs, null)
                }
            }

            loadUrl(currentUrl)
            attachedWebView = this
        }
    }

    fun detachFromParent() {
        val wv = attachedWebView ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
    }

    fun openYouTube() {
        val target = if (isDesktopMode) "https://www.youtube.com" else "https://m.youtube.com"
        currentUrl = target
        attachedWebView?.loadUrl(target)
    }

    fun openGoogle() {
        val target = "https://www.google.com"
        currentUrl = target
        attachedWebView?.loadUrl(target)
    }

    fun setDesktopUserAgent(desktop: Boolean) {
        isDesktopMode = desktop
        attachedWebView?.settings?.apply {
            userAgentString = if (desktop) DESKTOP_UA else MOBILE_UA
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        attachedWebView?.reload()
    }

    fun goBack(): Boolean {
        val wv = attachedWebView ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun reload() {
        attachedWebView?.reload()
    }

    fun destroy() {
        val wv = attachedWebView ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
        attachedWebView = null
    }
}

@Composable
fun WebMediaHubScreen(
    controller: PersistentWebHubController,
    modifier: Modifier = Modifier
) {
    val bg = Color(0xFF050811)
    val barBg = Color(0xFF0B1120)
    val wellBg = Color(0xFF070B14)
    val borderColor = Color(0xFF1E2B42)
    val cyan = Color(0xFF00E5FF)
    val amber = Color(0xFFFFB300)
    val green = Color(0xFF00E676)
    val textColor = Color(0xFFF1F5F9)
    val ink = Color(0xFF050811)

    DisposableEffect(controller) {
        onDispose { controller.detachFromParent() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg)
                .border(0.8.dp, borderColor)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (controller.currentUrl.contains("youtube", ignoreCase = true)) cyan else wellBg)
                    .border(1.dp, cyan, RoundedCornerShape(6.dp))
                    .clickable { controller.openYouTube() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "YOUTUBE (SEM AD)",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (controller.currentUrl.contains("youtube", ignoreCase = true)) ink else cyan
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (controller.currentUrl.contains("google", ignoreCase = true)) cyan else wellBg)
                    .border(1.dp, cyan, RoundedCornerShape(6.dp))
                    .clickable { controller.openGoogle() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "GOOGLE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (controller.currentUrl.contains("google", ignoreCase = true)) ink else textColor
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (controller.isDesktopMode) amber else wellBg)
                    .border(1.dp, if (controller.isDesktopMode) amber else green, RoundedCornerShape(6.dp))
                    .clickable { controller.setDesktopUserAgent(!controller.isDesktopMode) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (controller.isDesktopMode) "MODO: PC" else "MODO: MOBILE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (controller.isDesktopMode) ink else green
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(wellBg)
                    .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                    .clickable { controller.goBack() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "VOLTAR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = textColor
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(wellBg)
                    .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                    .clickable { controller.reload() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (controller.isLoading) "CARREGANDO..." else "ATUALIZAR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = textColor
                )
            }

            Text(
                text = controller.pageTitle,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = textColor.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(barBg)
        ) {
            AndroidView(
                factory = { ctx -> controller.getOrCreateWebView(ctx) },
                update = { view ->
                    view.visibility = View.VISIBLE
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun rememberPersistentWebHubController(): PersistentWebHubController {
    val ctrl = remember { PersistentWebHubController() }
    DisposableEffect(ctrl) {
        onDispose { ctrl.destroy() }
    }
    return ctrl
}
