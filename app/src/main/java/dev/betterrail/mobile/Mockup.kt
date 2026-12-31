package dev.betterrail.mobile

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

internal class PageRecovery {
    private var last: Long? = null
    fun allow(now: Long): Boolean {
        val previous = last
        if (previous != null && now - previous < 60_000L) return false
        last = now
        return true
    }
    fun reset() { last = null }
}

internal data class Mockup(val title: String, val content: String, val svg: Boolean) {
    fun document(): String {
        val policy = "default-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src data:; base-uri 'none'; form-action 'none'; frame-src 'none'"
        val header = """<!doctype html><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="$policy">"""
        return header + if (svg) "<style>body{margin:0}svg{max-width:100%;height:auto}</style>" + content else content
    }
}

@Composable
internal fun MockupScreen(model: Mockup, close: () -> Unit) {
    BackHandler(onBack = close)
    var wide by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад в чат") }
            Text(model.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = { wide = !wide }, shape = soft) {
                Text(if (wide) "По ширине" else "Как на ПК")
            }
        }
        key(model, wide) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.apply {
                            javaScriptEnabled = false
                            domStorageEnabled = false
                            allowFileAccess = false
                            allowContentAccess = false
                            blockNetworkLoads = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            useWideViewPort = wide
                            loadWithOverviewMode = true
                            cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                        }
                        isLongClickable = false
                        setOnLongClickListener { true }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                WebResourceResponse("text/plain", "utf-8", byteArrayOf().inputStream())
                        }
                        loadDataWithBaseURL("https://betterrail.invalid/", model.document(), "text/html", "utf-8", null)
                    }
                },
                onRelease = { it.stopLoading(); it.destroy() },
            )
        }
    }
}
