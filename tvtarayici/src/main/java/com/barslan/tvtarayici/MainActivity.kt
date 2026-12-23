package com.barslan.tvtarayici

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder

private const val START = "https://www.google.com"

private val SITES = listOf(
    "Google" to "https://www.google.com",
    "Wikipedia" to "https://tr.wikipedia.org",
    "Hava durumu" to "https://www.mgm.gov.tr",
    "Haberler" to "https://www.trthaber.com",
    "YouTube" to "https://www.youtube.com"
)

private class WebHolder {
    var web: WebView? = null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Browser() }
    }
}

private fun toUrl(s: String): String {
    val t = s.trim()
    return when {
        t.startsWith("http://") || t.startsWith("https://") -> t
        t.contains('.') && !t.contains(' ') -> "https://$t"
        else -> "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Browser() {
    val holder = remember { WebHolder() }
    var field by remember { mutableStateOf(START) }
    var loading by remember { mutableStateOf(false) }
    var canBack by remember { mutableStateOf(false) }

    fun go(s: String) {
        val u = toUrl(s)
        field = u
        holder.web?.loadUrl(u)
    }

    // Geri tuşu: önce sayfa geçmişinde geri git, yoksa uygulamadan çık.
    BackHandler(enabled = canBack) { holder.web?.goBack() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0F1115))
            .padding(24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TvButton("← Geri") { holder.web?.goBack() }
            TvButton("İleri →") { holder.web?.goForward() }
            TvButton("Yenile") { holder.web?.reload() }
            TvButton("Ana sayfa") { go(START) }
            TextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go(field) })
            )
            TvButton("Git") { go(field) }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SITES.forEach { (name, url) -> TvButton(name) { go(url) } }
        }

        if (loading) {
            Text("Yükleniyor…", color = Color(0xFF9CA3AF), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(12.dp)),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            canBack = view?.canGoBack() == true
                            if (url != null) field = url
                        }
                    }
                    webChromeClient = WebChromeClient()
                    holder.web = this
                    loadUrl(START)
                }
            }
        )
    }
}

// Kumandayla odaklanınca mavi olan, büyük ve kolay basılan düğme.
@Composable
private fun TvButton(text: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color(0xFF3B82F6) else Color(0xFF1F2430))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 16.sp)
    }
}
