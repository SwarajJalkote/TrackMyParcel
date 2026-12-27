package dev.trackmyparcel.android.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.trackmyparcel.android.ui.theme.AppPalette
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive

/**
 * Fast, opt-in sandboxed WebView for sites behind login walls (e.g., Amazon, Tata 1mg).
 *
 * - Persists cookies locally via `CookieManager` (flushed on load & close) so subsequent opens stay signed in.
 * - Uses hardware acceleration & normal HTTP caching for snappy page loads.
 * - Auto-checks visible text once the page finishes rendering to highlight when ETA/status is ready to apply.
 * - Never automates logins or bypasses CAPTCHAs; HTTPS only; file/content access disabled.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserSyncDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onReadPageText: (currentUrl: String, visibleText: String) -> Unit
) {
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var detectedHintText by remember { mutableStateOf<String?>(null) }

    val displayHost = remember(currentUrl) {
        runCatching { Uri.parse(currentUrl).host?.removePrefix("www.") }.getOrNull() ?: "Browser"
    }

    val readAndEmit: () -> Unit = {
        val wv = webViewRef
        if (wv != null) {
            wv.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { rawJson ->
                val text = decodeJsString(rawJson).take(32768)
                CookieManager.getInstance().flush()
                onReadPageText(wv.url ?: currentUrl, text)
            }
        }
    }

    Dialog(
        onDismissRequest = {
            runCatching { CookieManager.getInstance().flush() }
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: Close | Back | Reload | lock + host | "Read page" button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                GlassCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close browser",
                    onClick = {
                        runCatching { CookieManager.getInstance().flush() }
                        onDismiss()
                    },
                    size = 36.dp
                )
                GlassCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                    size = 34.dp
                )
                GlassCircleIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Reload",
                    onClick = { webViewRef?.reload() },
                    size = 34.dp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = AppPalette.Emerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = displayHost,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (detectedHintText != null) {
                                Brush.horizontalGradient(listOf(AppPalette.TealStart, AppPalette.Emerald))
                            } else {
                                Brush.horizontalGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandVioletLight))
                            }
                        )
                        .clickable(onClick = readAndEmit)
                        .padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = if (detectedHintText != null) "Apply" else "Read page",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = AppPalette.BrandVioletLight,
                    trackColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().height(2.5.dp)
                )
            } else {
                Spacer(Modifier.height(2.5.dp))
            }

            AnimatedVisibility(visible = detectedHintText != null, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppPalette.TealStart.copy(alpha = 0.25f))
                        .clickable(onClick = readAndEmit)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AppPalette.Emerald, modifier = Modifier.size(16.dp))
                    Text(
                        text = detectedHintText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (detectedHintText == null) {
                Text(
                    text = "Sign in once (stays saved locally), open your order page, then tap \"Read page\".",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }

            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                            loadsImagesAutomatically = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url ?: return true
                                return !url.scheme.equals("https", ignoreCase = true)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                runCatching { CookieManager.getInstance().flush() }
                                // Quick non-intrusive probe to light up the "Apply" button when ETA/order text appears.
                                view?.postDelayed({
                                    view.evaluateJavascript(
                                        "(function(){var t=(document.body?document.body.innerText:'').toLowerCase();" +
                                            "return (t.includes('arriving')||t.includes('delivered on')||t.includes('out for delivery')||t.includes('expected delivery'));})()"
                                    ) { result ->
                                        if (result?.trim() == "true") {
                                            detectedHintText = "Order status detected — tap Apply to read & fill fields"
                                        }
                                    }
                                }, 450L)
                            }
                        }
                        if (initialUrl.startsWith("https://", ignoreCase = true)) {
                            loadUrl(initialUrl)
                        }
                        webViewRef = this
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }
}

private fun decodeJsString(rawJson: String?): String {
    if (rawJson.isNullOrBlank() || rawJson == "null") return ""
    return runCatching { Json.parseToJsonElement(rawJson).jsonPrimitive.content }
        .getOrElse { rawJson.trim('"') }
}
