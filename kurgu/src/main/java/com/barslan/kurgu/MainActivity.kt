package com.barslan.kurgu

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Zemin = Color(0xFF0D0F14); val Kart = Color(0xFF1A1E27); val Soluk = Color(0xFF9AA2B2)

class MainActivity : ComponentActivity() {
    /** Galeri'den paylaşılan dosyalar. */
    private var gelen by mutableStateOf<List<Uri>>(emptyList())
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val bar = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT); enableEdgeToEdge(bar, bar); if (b == null) al(intent)
        setContent { MaterialTheme(darkColorScheme(primary = Vurgu, onPrimary = Color.White, background = Zemin, surface = Kart)) { CompositionLocalProvider(LocalContentColor provides Color.White) { Box(Modifier.fillMaxSize().background(Zemin)) { Uygulama(gelen) { gelen = emptyList() } } } } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); al(i) }
    @Suppress("DEPRECATION") private fun al(i: Intent?) { gelen = when (i?.action) { Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra(Intent.EXTRA_STREAM)); Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty(); else -> gelen } }
}

@Composable
private fun Uygulama(gelen: List<Uri>, alindi: () -> Unit) {
    val c = LocalContext.current; val s = rememberCoroutineScope(); var e by remember { mutableStateOf<Editor?>(null) }; var liste by remember { mutableStateOf<List<Proje>>(emptyList()) }; var hazirlaniyor by remember { mutableStateOf(false) }
    LaunchedEffect(e) { if (e == null) liste = withContext(Dispatchers.IO) { Depo.hepsi(c) } }
    fun ac(p: Proje) { e = Editor(c.applicationContext, p, s) }
    fun yeni(l: List<Uri>) { if (l.isEmpty() || hazirlaniyor) return; hazirlaniyor = true; s.launch { val k = withContext(Dispatchers.IO) { l.mapNotNull { Depo.klipYap(c, it) } }; hazirlaniyor = false
        if (k.isEmpty()) android.widget.Toast.makeText(c, "Seçilen dosyalar açılamadı", android.widget.Toast.LENGTH_LONG).show() else { val p = Proje(Depo.yeniId(), k, oran = tahmin(k[0]), degisti = System.currentTimeMillis()); withContext(Dispatchers.IO) { Depo.yaz(c, p) }; ac(p) } } }
    LaunchedEffect(gelen) { if (gelen.isNotEmpty()) { val l = gelen; alindi(); e?.ekle(l) ?: yeni(l) } }
    val x = e
    if (x == null) AnaEkran(liste, hazirlaniyor, ::yeni, ::ac) { p -> s.launch { withContext(Dispatchers.IO) { Depo.sil(c, p) }; liste = liste - p } }
    else { DisposableEffect(x) { onDispose { x.oynat.kapat() } }; EditorEkrani(x) { s.launch { x.oynat.dur(); x.hemenYaz(); e = null } } }
    Kaydediliyor()
}
private fun tahmin(k: Klip): Oran { val o = k.en.toFloat() / k.boy; return if (o > 1.2f) Oran.YATAY else if (o > .9f) Oran.KARE else Oran.DIK }

@Composable
private fun AnaEkran(l: List<Proje>, mesgul: Boolean, yeni: (List<Uri>) -> Unit, ac: (Proje) -> Unit, sil: (Proje) -> Unit) {
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { yeni(it) }; var silinecek by remember { mutableStateOf<Proje?>(null) }
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(18.dp, 18.dp, 18.dp, 60.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) { Column {
            Text("Video Düzenleyici", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.padding(top = 18.dp, bottom = 10.dp).fillMaxWidth().height(128.dp).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFF8A3FFC)))).clickable(enabled = !mesgul) { sec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f)), contentAlignment = Alignment.Center) { if (mesgul) CircularProgressIndicator(Modifier.size(28.dp), Color.White) else Simge(S.ARTI, boy = 30.dp) }
                Column(Modifier.padding(start = 18.dp)) { Text(if (mesgul) "Hazırlanıyor" else "Yeni video", fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("Fotoğraf ve videoları seç", fontSize = 15.sp, color = Color.White.copy(alpha = .88f)) }
            }
            if (l.isNotEmpty()) Text("Taslaklar", Modifier.padding(top = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        } }
        items(l, key = { it.id }) { p -> Taslak(p, { ac(p) }) { silinecek = p } }
        if (l.isEmpty()) item(span = { GridItemSpan(2) }) { Text("Başladığın videolar burada durur, istediğin zaman kaldığın yerden devam edersin.", color = Soluk, fontSize = 15.sp, lineHeight = 21.sp) }
    }
    silinecek?.let { p -> AlertDialog({ silinecek = null }, { TextButton({ sil(p); silinecek = null }) { Text("Sil", color = Vurgu) } }, dismissButton = { TextButton({ silinecek = null }) { Text("Vazgeç") } }, title = { Text("Taslak silinsin mi?") }, text = { Text("Galerideki fotoğraf ve videoların silinmez.") }) }
}

@Composable
private fun Taslak(p: Proje, ac: () -> Unit, sil: () -> Unit) {
    val c = LocalContext.current; val r by produceState<android.graphics.Bitmap?>(null, p.klipler.first()) { value = withContext(Dispatchers.IO) { Kareler.al(c, p.klipler.first(), p.klipler.first().bas, 360) } }
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Kart).clickable(onClick = ac)) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(Color(0xFF262B36))) { r?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Text(sureYaz(p.toplam), Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB3000000)).padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(java.text.SimpleDateFormat("d MMMM, HH:mm", java.util.Locale("tr")).format(p.degisti), Modifier.weight(1f), fontSize = 14.sp, color = Soluk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Taslağı sil", onClick = sil), contentAlignment = Alignment.Center) { Simge(S.COP, Soluk, 19.dp) } }
    }
}

/** Kayıt ilerlemesi ve bitince izleme, paylaşma. */
@Composable
private fun Kaydediliyor() {
    val c = LocalContext.current; val d = Kayit.durum ?: return; val biten = d.bitti != null || d.hata != null
    BackHandler { if (biten) Kayit.durum = null }
    DisposableEffect(Unit) { val w = (c as ComponentActivity).window; w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); onDispose { w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    Column(Modifier.fillMaxSize().background(Zemin).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.systemBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (d.bitti != null) {
            Box(Modifier.size(92.dp).clip(CircleShape).background(Color(0xFF30B158)), contentAlignment = Alignment.Center) { Simge(S.TAMAM, boy = 46.dp) }
            Text("Video hazır", Modifier.padding(top = 22.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold); Text("Galeriye kaydedildi, filigran yok.", Modifier.padding(top = 6.dp, bottom = 28.dp), color = Soluk, fontSize = 16.sp)
            Buton("İzle", S.OYNAT, true) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(d.bitti, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }
            Buton("Paylaş", S.PAYLAS, false) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, d.bitti).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Paylaş")) }
            Buton("Düzenlemeye dön", null, false) { Kayit.durum = null }
        } else if (d.hata != null) { Text("Olmadı", fontSize = 26.sp, fontWeight = FontWeight.Bold); Text(d.hata, Modifier.padding(top = 8.dp, bottom = 28.dp), color = Soluk, fontSize = 16.sp, textAlign = TextAlign.Center); Buton("Tamam", null, true) { Kayit.durum = null } }
        else {
            Box(contentAlignment = Alignment.Center) { CircularProgressIndicator({ d.yuzde / 100f }, Modifier.size(150.dp), Vurgu, 9.dp, Kart); Text("%${d.yuzde}", fontSize = 34.sp, fontWeight = FontWeight.Bold) }
            Text("Kaydediliyor", Modifier.padding(top = 24.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("Başka uygulamaya geçebilirsin, arkada sürer.", Modifier.padding(top = 6.dp, bottom = 28.dp), color = Soluk, fontSize = 15.sp, textAlign = TextAlign.Center); Buton("Vazgeç", null, false) { Kayit.iptal(c) }
        }
    }
}
@Composable
fun Buton(t: String, s: S?, dolu: Boolean, m: Modifier = Modifier, tik: () -> Unit) = Row(m.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (dolu) Vurgu else Kart).clickable(onClick = tik).padding(vertical = 15.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
    if (s != null) { Simge(s, boy = 20.dp); Spacer(Modifier.width(8.dp)) }; Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }

/** Kaydetmeden önce boyut seçimi. */
@Composable
fun KaydetPenceresi(e: Editor, kapat: () -> Unit) {
    val c = LocalContext.current; var kisa by remember { mutableIntStateOf(1080) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Kayit.basla(c, e.p, kisa); kapat() }
    AlertDialog(kapat, { TextButton({ e.oynat.dur(); if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) izin.launch(Manifest.permission.POST_NOTIFICATIONS) else { Kayit.basla(c, e.p, kisa); kapat() } }) { Text("Kaydet", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(kapat) { Text("Vazgeç") } }, title = { Text("Videoyu kaydet") }, text = { Column {
            Text("Kalite", color = Soluk, fontSize = 14.sp); Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(720 to "720p", 1080 to "1080p").forEach { (k, ad) -> Text(ad, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (kisa == k) Vurgu else Color(0xFF2A303C)).clickable { kisa = k }.padding(vertical = 13.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, color = Color.White) } }
            val (w, h) = e.p.boyut(kisa); Text("${sureYaz(e.p.toplam)} · $w × $h", Modifier.padding(top = 14.dp), color = Soluk, fontSize = 14.sp) } })
}
