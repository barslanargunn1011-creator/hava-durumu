package com.barslan.tvtarayici

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val START = "https://www.google.com"

// Çerez ve gizlilik onay pencerelerini gizler: bilinen onay araçlarının kutularını ve
// anahtar kelimeli sabit pencereleri kaldırır, ekranı kaplayan perdeyi ve kaydırma kilidini de açar.
private const val HIDE_COOKIE_JS = """
(function () {
  if (window.__tvCerezGizle) return;
  window.__tvCerezGizle = true;
  var KNOWN = '#onetrust-banner-sdk,#onetrust-consent-sdk,#CybotCookiebotDialog,#CybotCookiebotDialogBodyUnderlay,#didomi-host,[id^="sp_message_container"],[id*="cookie-banner"],[id*="cookieBanner"],[id*="cookie-consent"],[id*="cookieConsent"],[class*="cookie-banner"],[class*="cookieBanner"],[class*="cookie-consent"],[class*="cookieConsent"],[class*="qc-cmp2"]';
  var WORDS = /çerez|cookie|gdpr|kabul et|tümünü kabul|accept all/i;
  var timer = null;
  function gizle(el) {
    if (el.style.display === 'none') return false;
    el.style.setProperty('display', 'none', 'important');
    return true;
  }
  function tara() {
    var degisti = false;
    try {
      document.querySelectorAll(KNOWN).forEach(function (el) { if (gizle(el)) degisti = true; });
      document.querySelectorAll('div,section,aside,dialog,form,[role="dialog"],[role="alertdialog"]').forEach(function (el) {
        var konum = getComputedStyle(el).position;
        if (konum !== 'fixed' && konum !== 'sticky') return;
        var metin = (el.innerText || '').trim();
        if (metin.length > 0 && metin.length <= 800 && WORDS.test(metin) && gizle(el)) degisti = true;
      });
      if (degisti) {
        document.querySelectorAll('div').forEach(function (el) {
          if (getComputedStyle(el).position !== 'fixed') return;
          var r = el.getBoundingClientRect();
          if (r.width >= innerWidth * 0.95 && r.height >= innerHeight * 0.95 && !(el.innerText || '').trim()) gizle(el);
        });
        document.documentElement.style.overflow = '';
        if (document.body) document.body.style.overflow = '';
      }
    } catch (e) {}
  }
  function planla() {
    if (timer) return;
    timer = setTimeout(function () { timer = null; tara(); }, 1500);
  }
  tara();
  setTimeout(tara, 2500);
  setTimeout(tara, 6000);
  if (document.body) new MutationObserver(planla).observe(document.body, { childList: true, subtree: true });
})();
"""

// Hızlı erişim siteleri: ad, adres ve alan adı (logo alan adından alınır).
private class Site(val name: String, val url: String, val domain: String)

private val SITES = listOf(
    Site("Google", "https://www.google.com", "google.com"),
    Site("Hava durumu", "https://www.mgm.gov.tr", "mgm.gov.tr"),
    Site("YouTube", "https://www.youtube.com", "youtube.com")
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
                            view?.evaluateJavascript(HIDE_COOKIE_JS, null)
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
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(26.dp).camIkon())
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
        SiteLogo(site.domain, site.name)
        Spacer(Modifier.width(12.dp))
        Text(site.name, color = Color.White, fontSize = 16.sp)
    }
}

// Sitenin kendi logosu: ikon, sitenin alan adından (favicon servisi) indirilir.
// İnternet yoksa ya da ikon gelmezse sitenin adının baş harfi gösterilir.
@Composable
private fun SiteLogo(domain: String, name: String) {
    val logo by produceState<ImageBitmap?>(initialValue = null, domain) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://www.google.com/s2/favicons?domain=$domain&sz=128")
                    .openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()?.asImageBitmap()
        }
    }
    Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
        val img = logo
        if (img != null) {
            Image(bitmap = img, contentDescription = name, modifier = Modifier.size(26.dp))
        } else {
            Text(name.take(1), color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
