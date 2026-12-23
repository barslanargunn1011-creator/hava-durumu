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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder

private const val START = "https://www.google.com"

// Hızlı erişim siteleri: ad, adres ve simge.
private enum class SiteIcon { GOOGLE, WEATHER, YOUTUBE, BJK, KARTAL }

private class Site(val name: String, val url: String, val icon: SiteIcon)

private val SITES = listOf(
    Site("Google", "https://www.google.com", SiteIcon.GOOGLE),
    Site("Hava durumu", "https://www.mgm.gov.tr", SiteIcon.WEATHER),
    Site("YouTube", "https://www.youtube.com", SiteIcon.YOUTUBE),
    Site("BJK", "https://www.bjk.com.tr", SiteIcon.BJK),
    Site("Kartal Yuvası", "https://www.kartalyuvasi.com.tr", SiteIcon.KARTAL)
)

// Renkler: koyu lacivert zemin, cam yüzeyler, mavi-turkuaz vurgu.
private val BgTop = Color(0xFF0B1020)
private val BgBottom = Color(0xFF111827)
private val Glass = Color(0x1FFFFFFF)
private val Accent = Color(0xFF3B82F6)
private val Accent2 = Color(0xFF22D3EE)
private val Dim = Color(0xFF9CA3AF)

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
    var progress by remember { mutableFloatStateOf(0f) }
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
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .padding(horizontal = 32.dp, vertical = 24.dp)
    ) {
        // Üst çubuk: gezinme düğmeleri (cam), adres kutusu, Git.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(30.dp))
                    .background(Glass)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NavChip(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") { holder.web?.goBack() }
                NavChip(Icons.AutoMirrored.Rounded.ArrowForward, "İleri") { holder.web?.goForward() }
                NavChip(Icons.Rounded.Refresh, "Yenile") { holder.web?.reload() }
                NavChip(Icons.Rounded.Home, "Ana sayfa") { go(START) }
            }
            TextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(28.dp),
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                placeholder = { Text("Adres yaz veya ara", color = Dim, fontSize = 18.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Dim) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Glass,
                    unfocusedContainerColor = Glass,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = Accent2,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go(field) })
            )
            PillButton("Git") { go(field) }
        }

        // Hızlı siteler: yatay kaydırmalı cam çipler.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SITES.forEach { site -> SiteChip(site) { go(site.url) } }
        }

        // Sayfa yüklenirken ince ilerleme çubuğu.
        if (loading) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                color = Accent2,
                trackColor = Glass
            )
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black),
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
                            progress = 0f
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            canBack = view?.canGoBack() == true
                            if (url != null) field = url
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress / 100f
                        }
                    }
                    holder.web = this
                    loadUrl(START)
                }
            }
        )
    }
}

// Kumandayla odaklanınca büyüyen, mavi halka alan yuvarlak gezinme düğmesi.
@Composable
private fun NavChip(icon: ImageVector, description: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.12f else 1f, spring(dampingRatio = 0.7f, stiffness = 400f), label = "navScale"
    )
    Box(
        Modifier
            .size(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (focused) Accent else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

// Git gibi ana eylem: mavi-turkuaz gradyan, odakta beyaz halka.
@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.06f else 1f, spring(dampingRatio = 0.7f, stiffness = 400f), label = "pillScale"
    )
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.horizontalGradient(listOf(Accent, Accent2)))
            .border(3.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

// Site kısayolu: marka simgesi + ad. Odakta mavi dolar.
@Composable
private fun SiteChip(site: Site, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.06f else 1f, spring(dampingRatio = 0.7f, stiffness = 400f), label = "siteScale"
    )
    Row(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(24.dp))
            .background(if (focused) Accent else Glass)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SiteLogo(site.icon)
        Spacer(Modifier.width(12.dp))
        Text(site.name, color = Color.White, fontSize = 16.sp)
    }
}

// Marka simgesi: logo dosyası gerektirmeden çizilen sade rozet.
@Composable
private fun SiteLogo(icon: SiteIcon) {
    val bg = when (icon) {
        SiteIcon.GOOGLE, SiteIcon.KARTAL -> Color.White
        SiteIcon.WEATHER -> Color(0xFF0EA5E9)
        SiteIcon.BJK -> Color.Black
        SiteIcon.YOUTUBE -> Color.Transparent
    }
    Box(Modifier.size(34.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        when (icon) {
            SiteIcon.GOOGLE -> Text("G", color = Color(0xFF4285F4), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            SiteIcon.KARTAL -> Text("KY", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            SiteIcon.BJK -> Text("BJK", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            SiteIcon.WEATHER -> Canvas(Modifier.size(24.dp)) {
                drawCircle(Color(0xFFFACC15), radius = size.minDimension * 0.28f)
            }
            SiteIcon.YOUTUBE -> Canvas(Modifier.size(34.dp)) {
                drawRoundRect(
                    color = Color(0xFFFF0000),
                    topLeft = Offset(0f, size.height * 0.2f),
                    size = Size(size.width, size.height * 0.6f),
                    cornerRadius = CornerRadius(size.height * 0.15f)
                )
                val play = Path().apply {
                    moveTo(size.width * 0.4f, size.height * 0.36f)
                    lineTo(size.width * 0.4f, size.height * 0.64f)
                    lineTo(size.width * 0.64f, size.height * 0.5f)
                    close()
                }
                drawPath(play, Color.White)
            }
        }
    }
}
