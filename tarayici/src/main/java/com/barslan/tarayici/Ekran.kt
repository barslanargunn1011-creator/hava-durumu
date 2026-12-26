package com.barslan.tarayici

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

val Mavi = Color(0xFF1F6FEB); val AcikMavi = Color(0xFFDCE8FD); val Zemin = Color(0xFFF7F9FC); val Yazi = Color(0xFF1B1F27); val Soluk = Color(0xFF5F6877)
private val Kutu = Color(0xFFE9EEF6); private val Mor = Color(0xFF2B2540); private val MorKutu = Color(0xFF40385C)
val TR = Locale("tr", "TR")
fun sayi(n: Long): String = String.format(TR, "%,d", n)

@Composable
fun Dugme(ic: ImageVector, ad: String, renk: Color = Yazi, acik: Boolean = true, m: Modifier = Modifier, tik: () -> Unit) =
    Box(m.size(48.dp).clip(CircleShape).clickable(enabled = acik, onClick = tik), contentAlignment = Alignment.Center) { Icon(ic, ad, Modifier.size(25.dp), tint = if (acik) renk else renk.copy(alpha = 0.3f)) }

@Composable
fun Ekran(m: Motor) {
    val s = m.sekme; val a = m.veri.ayar
    var pano by remember { mutableStateOf("") }
    LaunchedEffect(m.secili) { m.hazirla() }
    // Gizli sekmede ekran görüntüsü alınamaz, son uygulamalarda görünmez
    LaunchedEffect(s.gizli) { m.act.window.run { if (s.gizli) addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) } }
    val koyu = s.gizli; val zemin = if (koyu) Mor else Zemin; val renk = if (koyu) Color.White else Yazi
    val kapat = { pano = "" }

    Box(Modifier.fillMaxSize().background(zemin)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            if (!a.altta && !s.ev) AdresCubugu(m, s, renk, { pano = "adres" }, { pano = "video" }) { pano = "kalkan" }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (s.ev) AnaSayfa(m, s) { pano = it }
                else {
                    AndroidView({ FrameLayout(it) }, Modifier.fillMaxSize()) { k ->
                        val w = s.web
                        if (k.getChildAt(0) !== w) { k.removeAllViews(); if (w != null) { (w.parent as? ViewGroup)?.removeView(w); k.addView(w, FrameLayout.LayoutParams(-1, -1)) } }
                    }
                    s.hata?.let { h -> Hata(m, h) }
                }
                if (s.ilerleme < 100 && !s.ev) LinearProgressIndicator({ s.ilerleme / 100f }, Modifier.fillMaxWidth().height(3.dp).align(if (a.altta) Alignment.BottomCenter else Alignment.TopCenter), color = Mavi, trackColor = Color.Transparent, drawStopIndicator = {})
            }
            if (!s.ev && s.hata == null && !a.jsVar(s.host)) Row(Modifier.fillMaxWidth().background(Color(0xFFFFE9C7)).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Scriptler kapalı, sayfa düzgün çalışmayabilir", Modifier.weight(1f), color = Yazi, fontSize = 14.sp); TextButton({ m.scriptAc() }) { Text("Aç") }
            }
            if (!s.ev && a.tasarruf) Row(Modifier.fillMaxWidth().background(AcikMavi).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text("Veri tasarrufu açık, resimler yüklenmiyor", Modifier.weight(1f), color = Yazi, fontSize = 14.sp); TextButton({ m.ayarla { it.copy(tasarruf = false) }; m.yenile() }) { Text("Kapat") } }
            if (pano == "bul") Bul(m, s) { pano = "" }
            if (a.altta && !s.ev) AdresCubugu(m, s, renk, { pano = "adres" }, { pano = "video" }) { pano = "kalkan" }
            // Klavye açıkken sayfaya yer kalsın
            if (WindowInsets.ime.asPaddingValues().calculateBottomPadding() < 80.dp) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (s.ev) Dugme(Icons.Outlined.StarBorder, "Yer imleri", renk) { pano = "imler" } else Dugme(Icons.Outlined.ArrowBack, "Geri", renk) { m.geri() }
                if (s.ev) Dugme(Icons.Outlined.History, "Geçmiş", renk) { pano = "gecmis" } else Dugme(Icons.Outlined.ArrowForward, "İleri", renk, s.ileri) { s.web?.goForward() }
                Dugme(Icons.Outlined.Add, "Yeni sekme", renk) { m.yeni(gizli = s.gizli) }
                Box(Modifier.size(48.dp).clip(CircleShape).clickable { m.cek(s); pano = "sekmeler" }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(24.dp).border(2.dp, renk, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) { Text("${m.sekmeler.size}", color = renk, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                Dugme(Icons.Outlined.MoreVert, "Menü", renk) { pano = "menu" }
            }
        }
        BackHandler { if (!m.geri()) m.act.moveTaskToBack(true) }

        when (pano) {
            "adres" -> AdresYaz(m, s, kapat)
            "sekmeler" -> Sekmeler(m, kapat)
            "imler" -> Liste(m, if (s.gizli) "Gizli yer imleri" else "Yer imleri", m.imler(s.gizli), kapat, { x -> m.imDegis(s.gizli) { it - x } }, null)
            "gecmis" -> Liste(m, "Geçmiş", m.veri.gecmis, kapat, { x -> m.degis { it.copy(gecmis = it.gecmis - x) } }) { m.degis { it.copy(gecmis = emptyList()) } }
            "ayar" -> Ayarlar(m, kapat)
            "oku" -> Oku(m, s, kapat)
            "menu" -> Menu(m, s, { pano = it }, kapat)
            "video" -> Videolar(m, s, kapat)
            "kalkan" -> Kalkan(m, s, { pano = it }, kapat)
        }
        m.kapandi?.let { y -> Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp, start = 16.dp, end = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Yazi).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Kapatıldı: ${y.ad}", Modifier.weight(1f), color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); TextButton({ m.geriAc(y); pano = "" }) { Text("Geri aç", color = Color(0xFF9CC2FF)) } } }
        if (m.kilitli) Column(Modifier.fillMaxSize().background(Mor).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Lock, null, Modifier.size(56.dp), tint = Color.White); Text("Gizli sekmeler kilitli", Modifier.padding(16.dp), color = Color.White, fontSize = 20.sp)
            Button({ m.kilitAc() }) { Text("Kilidi aç") }; TextButton({ val n = m.sekmeler.firstOrNull { !it.gizli }; if (n != null) m.sec(n) else m.yeni() }) { Text("Normal sekmelere dön", color = Color(0xFF9CC2FF)) }
            LaunchedEffect(Unit) { m.kilitAc() }
        }
        m.tam?.let { v -> AndroidView({ v }, Modifier.fillMaxSize().background(Color.Black)); BackHandler { m.geri() } }
        m.soru?.let { q -> AlertDialog({ m.soru = null; q.yanit(false) }, { TextButton({ m.soru = null; q.yanit(true) }) { Text(q.evet) } }, dismissButton = { TextButton({ m.soru = null; q.yanit(false) }) { Text("Vazgeç") } }, text = { Text(q.metin, fontSize = 16.sp) }) }
        m.uzun?.let { u -> UzunBas(m, s, u) }
    }
}

@Composable
private fun AdresCubugu(m: Motor, s: Sekme, renk: Color, yaz: () -> Unit, video: () -> Unit, kalkan: () -> Unit) {
    val a = m.veri.ayar
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (s.gizli) MorKutu else Kutu)
        .pointerInput(Unit) {
            var x = 0f
            detectDragGestures({ x = 0f }, { if (x > 140) m.yan(-1) else if (x < -140) m.yan(1) }) { _, d -> x += d.x }
        }.clickable(onClick = yaz), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(14.dp))
        Icon(if (s.gizli) Icons.Outlined.VisibilityOff else if (s.url.startsWith("https")) Icons.Outlined.Lock else Icons.Outlined.Info, if (s.url.startsWith("https")) "Güvenli bağlantı" else "Güvenli değil", Modifier.size(18.dp), tint = if (s.url.startsWith("http:")) Color(0xFFC4441C) else renk.copy(alpha = 0.7f))
        Text(s.host.removePrefix("www.").ifEmpty { s.url }, Modifier.weight(1f).padding(horizontal = 10.dp), color = renk, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s.videolar.isNotEmpty()) Box(Modifier.fillMaxHeight().width(42.dp).clip(CircleShape).clickable(onClick = video), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Download, "Videoyu indir", Modifier.size(24.dp), tint = Color(0xFFD9423B)) }
        if (m.vpnDurum == "Açık") Text("VPN", Modifier.clip(RoundedCornerShape(8.dp)).background(Mavi).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        val kapali = a.kapaliMi(s.host); val r = if (kapali) renk.copy(alpha = 0.5f) else if (s.gizli) Color(0xFF9CC2FF) else Mavi
        Row(Modifier.fillMaxHeight().clip(RoundedCornerShape(24.dp)).clickable(onClick = kalkan).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (kapali) Icons.Outlined.RemoveModerator else Icons.Outlined.Shield, "Koruma", Modifier.size(21.dp), tint = r)
            if (!kapali && s.engel > 0) Text("${s.engel}", Modifier.padding(start = 3.dp), color = r, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxHeight().width(44.dp).clip(CircleShape).clickable { if (s.ilerleme < 100) s.web?.stopLoading() else m.yenile() }, contentAlignment = Alignment.Center) { Icon(if (s.ilerleme < 100) Icons.Outlined.Close else Icons.Outlined.Refresh, if (s.ilerleme < 100) "Durdur" else "Yenile", Modifier.size(22.dp), tint = renk) }
    }
}

@Composable
private fun Hata(m: Motor, h: String) = Column(Modifier.fillMaxSize().background(Zemin).verticalScroll(rememberScrollState()).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(Icons.Outlined.CloudOff, null, Modifier.size(56.dp), tint = Soluk); Spacer(Modifier.height(16.dp))
    Text(h, color = Yazi, fontSize = 17.sp, textAlign = TextAlign.Center); Spacer(Modifier.height(20.dp))
    Button({ if (m.vpnEngel) m.vpnAc(); m.yenile() }) { Text("Yeniden dene") }
    if (m.veri.ayar.vpn != 0 && m.vpnDurum != "Kapalı") TextButton({ m.vpnKapat() }) { Text("VPN'i kapatıp aç") }
}

val KARE = listOf(Color(0xFF1F6FEB), Color(0xFFD9423B), Color(0xFF1E8E5A), Color(0xFFB36B00), Color(0xFF7A45C9), Color(0xFF0E7F92))
fun kareRengi(u: String) = KARE[Math.floorMod((Uri.parse(u).host ?: u).hashCode(), KARE.size)]
@Composable
fun Harf(ad: String, url: String, boy: Int) = Box(Modifier.size(boy.dp).clip(RoundedCornerShape((boy * 0.32f).dp)).background(kareRengi(url).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
    Text((ad.firstOrNull { it.isLetterOrDigit() } ?: '•').uppercase(), color = kareRengi(url), fontSize = (boy * 0.44f).sp, fontWeight = FontWeight.Bold) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnaSayfa(m: Motor, s: Sekme, ac: (String) -> Unit) {
    val v = m.veri; var ekle by remember { mutableStateOf(false) }; var sil by remember { mutableStateOf<Yer?>(null) }
    val renk = if (s.gizli) Color.White else Yazi; val kart = if (s.gizli) MorKutu else Color.White
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        if (s.gizli) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(kart).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(28.dp), tint = Color.White); Text("Gizli sekme", Modifier.padding(start = 12.dp), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Text("Geçmişe yazılmaz; son gizli sekme kapanınca çerezler silinir. İnternet sağlayıcın ve girdiğin siteler seni yine görebilir.", Modifier.padding(top = 8.dp), color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        } else Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF2A7BF2), Color(0xFF5A4FE0)))).clickable { ac("ayar") }.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Shield, null, Modifier.size(42.dp), tint = Color.White); Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { Text(sayi(v.engellenen), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold); Text("reklam ve izleyici engellendi", color = Color.White, fontSize = 14.sp) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(sayi(v.cerez), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("çerez penceresi", color = Color.White, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(29.dp)).background(kart).border(1.dp, renk.copy(alpha = 0.1f), RoundedCornerShape(29.dp)).clickable { ac("adres") }.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, tint = renk); Text("Ara ya da adres yaz", Modifier.weight(1f).padding(start = 12.dp), color = renk.copy(alpha = 0.65f), fontSize = 17.sp)
            Dugme(Icons.Outlined.Mic, "Sesle ara", renk) { m.act.konus() }
        }
        Spacer(Modifier.height(22.dp))
        (v.kisa + null).chunked(4).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                r.forEach { y ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = { if (y != null) sil = y }) { if (y == null) ekle = true else m.git(y.url) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (y != null) Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) { Harf(y.ad, y.url, 54) }
                        else Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(renk.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, null, tint = renk) }
                        Text(y?.ad ?: "Ekle", Modifier.padding(top = 6.dp), color = renk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!s.gizli) v.gecmis.firstOrNull()?.let { y ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { m.git(y.url) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Harf(y.ad, y.url, 42); Column(Modifier.weight(1f).padding(start = 12.dp)) { Text("Kaldığın yer", color = Soluk, fontSize = 13.sp); Text(y.ad, color = Yazi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (ekle) {
        var ad by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }
        AlertDialog({ ekle = false }, { TextButton({ if (u.isNotBlank()) { val x = m.adres(u, false); m.degis { it.copy(kisa = it.kisa + Yer(ad.ifBlank { Uri.parse(x).host?.removePrefix("www.") ?: u }, x)) } }; ekle = false }) { Text("Ekle") } }, dismissButton = { TextButton({ ekle = false }) { Text("Vazgeç") } },
            title = { Text("Kısayol ekle") }, text = { Column { OutlinedTextField(ad, { ad = it }, label = { Text("Ad") }, singleLine = true); Spacer(Modifier.height(8.dp)); OutlinedTextField(u, { u = it }, label = { Text("Adres") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)) } })
    }
    sil?.let { y -> AlertDialog({ sil = null }, { TextButton({ m.degis { it.copy(kisa = it.kisa - y) }; sil = null }) { Text("Kaldır") } }, dismissButton = { TextButton({ sil = null }) { Text("Vazgeç") } }, text = { Text("${y.ad} kısayolu kaldırılsın mı?") }) }
}

/** Tam ekran sayfa: üstte geri ve başlık. */
@Composable
fun Sayfa(ad: String, kapat: () -> Unit, sag: @Composable RowScope.() -> Unit = {}, ic: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Zemin).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) { Dugme(Icons.Outlined.ArrowBack, "Geri", tik = kapat); Text(ad, Modifier.weight(1f).padding(start = 6.dp), color = Yazi, fontSize = 22.sp, fontWeight = FontWeight.Bold); sag() }
        ic()
    }
    BackHandler(onBack = kapat)
}

@Composable
private fun AdresYaz(m: Motor, s: Sekme, kapat: () -> Unit) {
    var t by remember { mutableStateOf(TextFieldValue(s.url, TextRange(0, s.url.length))) }; val odak = remember { FocusRequester() }
    val git = { x: String -> if (x.isNotBlank()) { kapat(); m.git(x) } }
    LaunchedEffect(Unit) { odak.requestFocus() }
    val oneri = remember(t.text) {
        val q = t.text.trim(); if (q.isEmpty() || q == s.url) m.veri.gecmis.distinctBy { it.url }.take(12)
        else (m.imler(s.gizli) + m.veri.gecmis).filter { it.ad.contains(q, true) || it.url.contains(q, true) }.distinctBy { it.url }.take(20)
    }
    var gelen by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(t.text) {
        val q = t.text.trim(); val a = m.veri.ayar
        // Gizli sekmede, VPN açıkken ve adres yazarken dışarı bir şey sorulmaz
        if (!a.oneri || s.gizli || a.vpn != 0 || q.length < 2 || q == s.url || q.contains("://")) { gelen = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(220); gelen = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Oneriler.al(q, a.motor) }
    }
    val cubuk: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(10.dp).height(54.dp).clip(RoundedCornerShape(27.dp)).background(Kutu).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (t.text.isEmpty()) Text("Ara ya da adres yaz", color = Soluk, fontSize = 17.sp)
                BasicTextField(t, { t = it }, Modifier.fillMaxWidth().focusRequester(odak), singleLine = true, textStyle = TextStyle(color = Yazi, fontSize = 17.sp), cursorBrush = SolidColor(Mavi),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onGo = { git(t.text) }))
            }
            if (t.text.isNotEmpty()) Dugme(Icons.Outlined.Close, "Temizle") { t = TextFieldValue("") } else Dugme(Icons.Outlined.Mic, "Sesle ara") { kapat(); m.act.konus() }
        }
    }
    val alt = m.veri.ayar.altta
    Column(Modifier.fillMaxSize().background(Zemin).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (!alt) cubuk()
        LazyColumn(Modifier.weight(1f), reverseLayout = alt) {
            if (t.text.isNotBlank() && t.text != s.url) item { Oneri(Icons.Outlined.Search, t.text.trim(), MOTORLAR[if (s.gizli) m.veri.ayar.gizliMotor else m.veri.ayar.motor].first + " ile ara") { kapat(); m.git(m.ayar.ara(t.text.trim(), s.gizli)) } }
            items(gelen) { x -> Oneri(Icons.Outlined.Search, x, "Arama önerisi") { kapat(); m.git(m.ayar.ara(x, false)) } }
            items(oneri) { y -> Oneri(if (y in m.imler(s.gizli)) Icons.Outlined.StarBorder else Icons.Outlined.History, y.ad, y.url.removePrefix("https://")) { git(y.url) } }
        }
        if (alt) cubuk()
    }
    BackHandler(onBack = kapat)
}
@Composable
private fun Oneri(ic: ImageVector, ust: String, alt: String, tik: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = tik).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(ic, null, tint = Soluk); Column(Modifier.padding(start = 16.dp)) { Text(ust, color = Yazi, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(alt, color = Soluk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Sekmeler(m: Motor, kapat: () -> Unit) {
    var gizli by remember { mutableStateOf(m.sekme.gizli) }; val sakla = gizli && m.ayar.kilit && !m.gizliAcik; val l = m.sekmeler.filter { it.gizli == gizli && !sakla }
    Sayfa(if (gizli) "Gizli sekmeler" else "Sekmeler", kapat, {
        Dugme(if (gizli) Icons.Outlined.Tab else Icons.Outlined.VisibilityOff, if (gizli) "Normal sekmeler" else "Gizli sekmeler") { gizli = !gizli }
        if (l.isNotEmpty()) Dugme(Icons.Outlined.DeleteSweep, "Hepsini kapat") { m.soru = Soru("${l.size} sekme kapatılsın mı?", "Kapat") { if (it) m.hepsiniKapat(gizli) } }
    }) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (l.isEmpty()) { if (sakla) Button({ m.kilitAc() }, Modifier.align(Alignment.Center)) { Text("Gizli sekmelerin kilidini aç") } else Text("Açık ${if (gizli) "gizli " else ""}sekme yok", Modifier.align(Alignment.Center), color = Soluk) }
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(l, key = { it.id }) { s ->
                    val sec = s.id == m.secili
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(if (gizli) Mor else Color.White).border(if (sec) 3.dp else 1.dp, if (sec) Mavi else Yazi.copy(alpha = 0.1f), RoundedCornerShape(18.dp)).clickable { m.sec(s); kapat() }) {
                        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (s.ev) "Yeni sekme" else s.baslik.ifBlank { s.host }, Modifier.weight(1f), color = if (gizli) Color.White else Yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Dugme(Icons.Outlined.Close, "Kapat", if (gizli) Color.White else Yazi, m = Modifier.size(42.dp)) { m.kapat(s) }
                        }
                        Box(Modifier.fillMaxWidth().aspectRatio(0.86f).background(if (gizli) MorKutu else Kutu), contentAlignment = Alignment.Center) {
                            val r = s.resim; if (r != null) Image(r.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) else if (s.ev) Icon(Icons.Outlined.Home, null, Modifier.size(40.dp), tint = Soluk) else Harf(s.baslik.ifBlank { s.host }, s.url, 60)
                        }
                    }
                }
            }
            ExtendedFloatingActionButton({ m.yeni(gizli = gizli); kapat() }, Modifier.align(Alignment.BottomCenter).padding(20.dp), containerColor = Mavi, contentColor = Color.White) { Icon(Icons.Outlined.Add, null); Text(if (gizli) "Yeni gizli sekme" else "Yeni sekme", Modifier.padding(start = 8.dp)) }
        }
    }
}

@Composable
private fun Liste(m: Motor, ad: String, l: List<Yer>, kapat: () -> Unit, sil: (Yer) -> Unit, temizle: (() -> Unit)?) {
    var q by remember { mutableStateOf("") }; val g = if (q.isBlank()) l else l.filter { it.ad.contains(q, true) || it.url.contains(q, true) }
    Sayfa(ad, kapat, { if (temizle != null && l.isNotEmpty()) Dugme(Icons.Outlined.DeleteSweep, "Hepsini sil") { m.soru = Soru("Bütün geçmiş silinsin mi? Geri alınamaz.", "Sil") { if (it) temizle() } } }) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Ara") }, singleLine = true, shape = RoundedCornerShape(26.dp), leadingIcon = { Icon(Icons.Outlined.Search, null) })
        if (g.isEmpty()) Text(if (l.isEmpty()) "Burada henüz bir şey yok." else "Sonuç yok.", Modifier.padding(28.dp), color = Soluk)
        LazyColumn(Modifier.weight(1f)) {
            items(g) { y ->
                Row(Modifier.fillMaxWidth().clickable { kapat(); m.git(y.url) }.padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Harf(y.ad, y.url, 42)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(y.ad, color = Yazi, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (temizle != null && y.zaman > 0) java.text.SimpleDateFormat("d MMM HH:mm", TR).format(java.util.Date(y.zaman)) + " · " else "") + y.url.removePrefix("https://").removePrefix("www."), color = Soluk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Dugme(Icons.Outlined.Close, "Sil", Soluk) { sil(y) }
                }
            }
        }
    }
}

@Composable
private fun Bul(m: Motor, s: Sekme, kapat: () -> Unit) {
    var q by remember { mutableStateOf("") }; val odak = remember { FocusRequester() }; val bitir = { s.web?.clearMatches(); m.bulunan = ""; kapat() }
    LaunchedEffect(Unit) { odak.requestFocus() }
    Row(Modifier.fillMaxWidth().background(Kutu).padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(q, { q = it; if (it.isEmpty()) { s.web?.clearMatches(); m.bulunan = "" } else s.web?.findAllAsync(it) }, Modifier.weight(1f).focusRequester(odak), singleLine = true, textStyle = TextStyle(color = Yazi, fontSize = 17.sp), cursorBrush = SolidColor(Mavi),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { s.web?.findNext(true) }), decorationBox = { ic -> if (q.isEmpty()) Text("Sayfada bul", color = Soluk, fontSize = 17.sp); ic() })
        Text(m.bulunan, color = Soluk, fontSize = 14.sp); Dugme(Icons.Outlined.KeyboardArrowUp, "Önceki") { s.web?.findNext(false) }; Dugme(Icons.Outlined.KeyboardArrowDown, "Sonraki") { s.web?.findNext(true) }; Dugme(Icons.Outlined.Close, "Kapat", tik = bitir)
    }
    BackHandler(onBack = bitir)
}

internal const val OKU_JS = """(function(){var a=[].slice.call(document.querySelectorAll('article,main,[itemprop=articleBody],[role=main],section,div')),e=null,p=0;
a.forEach(function(x){var n=0;[].forEach.call(x.children,function(c){if(/^(P|H2|H3|UL|OL|BLOCKQUOTE)$/.test(c.tagName))n+=(c.innerText||'').length});if(/^(ARTICLE)$/.test(x.tagName))n=n*1.3+[].reduce.call(x.querySelectorAll('p'),function(t,c){return t+(c.innerText||'').length},0)*0.9;if(n>p){p=n;e=x}});
if(!e||p<250)return '';var o=[];e.querySelectorAll('h2,h3,p,li,blockquote').forEach(function(x){if(x.closest('nav,aside,footer,form,figure')||(x.tagName=='P'&&x.closest('li,blockquote')))return;var t=(x.innerText||'').replace(/\s+/g,' ').trim();if(t.length>1)o.push([x.tagName,t])});
var h=document.querySelector('h1');return JSON.stringify({b:(h&&h.innerText||document.title).trim(),m:o.slice(0,900)})})()"""

@Composable
private fun Oku(m: Motor, s: Sekme, kapat: () -> Unit) {
    var baslik by remember { mutableStateOf("") }; var l by remember { mutableStateOf<List<Pair<String, String>>?>(null) }; var boy by remember { mutableIntStateOf(19) }
    LaunchedEffect(Unit) {
        val w = s.web
        if (w == null || !w.settings.javaScriptEnabled) l = emptyList()
        else w.evaluateJavascript(OKU_JS) { r ->
            l = runCatching { val o = org.json.JSONObject(org.json.JSONTokener(r).nextValue() as String); baslik = o.getString("b"); o.getJSONArray("m").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { x -> x.getString(0) to x.getString(1) } } } }.getOrDefault(emptyList()) }
    }
    var sesli by remember { mutableStateOf(false) }; val ses = remember { mutableStateOf<Okuyucu?>(null) }
    DisposableEffect(Unit) { onDispose { ses.value?.kapat() } }
    Sayfa("Okuma", kapat, { if (!l.isNullOrEmpty()) Dugme(if (sesli) Icons.Outlined.Stop else Icons.Outlined.VolumeUp, if (sesli) "Durdur" else "Sesli oku") { if (sesli) ses.value?.dur() else (ses.value ?: Okuyucu(m.act, { sesli = it }) { m.mesaj(it) }.also { ses.value = it }).oku(listOf(baslik) + l.orEmpty().map { it.second }) }; TextButton({ boy = maxOf(14, boy - 2) }) { Text("A", fontSize = 15.sp) }; TextButton({ boy = minOf(32, boy + 2) }) { Text("A", fontSize = 23.sp) } }) {
        val x = l
        if (x == null) Text("Hazırlanıyor…", Modifier.padding(28.dp), color = Soluk) else if (x.isEmpty()) Text("Bu sayfada okunacak bir yazı bulunamadı.", Modifier.padding(28.dp), color = Soluk)
        else SelectionContainer(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp)) {
                Text(baslik, color = Yazi, fontSize = (boy + 8).sp, lineHeight = (boy + 16).sp, fontWeight = FontWeight.Bold)
                x.forEach { (t, y) -> Text(if (t == "LI") "•  $y" else y, Modifier.padding(top = if (t.startsWith("H")) 24.dp else 14.dp), color = Yazi, fontSize = (if (t.startsWith("H")) boy + 3 else boy).sp, lineHeight = (boy * 1.6f).sp, fontWeight = if (t.startsWith("H")) FontWeight.Bold else FontWeight.Normal) }
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}
