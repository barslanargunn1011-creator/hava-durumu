package com.barslan.izlesem

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val Beyaz = Color.White
private val Soluk = Color(0xFFC3CCDE)
private val Koyu = Color(0xFF111727)
private val Odak = Color(0xFF7FB0FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Resim.kur(this); Liste.yukle(this)
        setContent { MaterialTheme(darkColorScheme(primary = Odak, surface = Color(0xFF1B2338))) { Uygulama() } }
    }
    override fun onStart() { super.onStart(); Liste.esitlemeyiBaslat(this) }
    override fun onStop() { super.onStop(); Liste.esitlemeyiBitir(); android.net.http.HttpResponseCache.getInstalled()?.flush() }
}

private val SEKME = listOf("Sana göre", "Listem", "Film", "Dizi", "Ara", "Platformlarım")

@Composable
private fun Uygulama() {
    val c = LocalContext.current
    var anahtarSor by remember { mutableStateOf(Tmdb.anahtar(c).isBlank()) }
    var sekme by remember { mutableIntStateOf(0) }
    var acik by remember { mutableStateOf<Yapim?>(null) }
    var platformlar by remember { mutableStateOf(Tmdb.secili(c)) }
    var sonuc by remember { mutableStateOf<List<Yapim>>(emptyList()) }
    var durum by remember { mutableStateOf("") }
    var arama by remember { mutableStateOf("") }
    var soru by remember { mutableStateOf("") }
    var yenile by remember { mutableIntStateOf(0) }
    val zemin = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A2348), Koyu, Color(0xFF2B4076))))
    if (anahtarSor) { Anahtar(zemin) { anahtarSor = false; yenile++ }; return }

    LaunchedEffect(sekme, platformlar, yenile, soru) {
        if (sekme == 1 || sekme == 5) return@LaunchedEffect
        if (sekme == 4 && soru.isBlank()) { sonuc = emptyList(); durum = ""; return@LaunchedEffect }
        durum = "Yükleniyor"; sonuc = emptyList()
        val listem = Liste.gorunen.toList()
        val r = withContext(Dispatchers.IO) { runCatching {
            when (sekme) {
                0 -> { val tur = listem.flatMap { it.turler }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
                    val sayfa = if (yenile == 0) 1 else (1..4).random()
                    val f = Tmdb.kesfet(c, false, platformlar, tur, sayfa); val d = Tmdb.kesfet(c, true, platformlar, tur, sayfa)
                    (f + d).filter { y -> listem.none { it.anahtar == y.anahtar } }.shuffled() }
                2, 3 -> (1..2).flatMap { Tmdb.kesfet(c, sekme == 3, platformlar, sayfa = it) }
                else -> Tmdb.ara(c, soru)
            }.distinctBy { it.anahtar }
        } }
        sonuc = r.getOrDefault(emptyList())
        durum = when { r.exceptionOrNull() is Tmdb.AnahtarHatasi -> { anahtarSor = true; "" }; r.isFailure -> "Bağlantı kurulamadı"; sonuc.isEmpty() -> "Bir şey bulunamadı"; else -> "" }
    }

    acik?.let { y -> Sayfa(y, zemin) { acik = null }; return }
    if (sekme != 0) BackHandler { sekme = 0 }

    BoxWithConstraints(zemin.statusBarsPadding()) {
        val genis = maxWidth > 700.dp
        val kenar = if (genis) 44.dp else 16.dp
        Column(Modifier.fillMaxSize().padding(top = if (genis) 26.dp else 10.dp)) {
            if (!genis) Text("Ne İzlesem", Modifier.padding(start = kenar, bottom = 10.dp), color = Beyaz, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, contentPadding = PaddingValues(horizontal = kenar, vertical = 4.dp)) {
                if (genis) item { Text("Ne İzlesem", Modifier.padding(end = 14.dp), color = Beyaz, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                items(SEKME.size) { i -> Dugme(SEKME[i], i == sekme) { sekme = i } }
            }
            val liste = if (sekme == 1) Liste.gorunen.toList() else sonuc
            when (sekme) {
                5 -> Platformlar(platformlar, kenar) { platformlar = it; Tmdb.p(c).edit().putStringSet("platform", it.map { x -> "$x" }.toSet()).apply() }
                else -> LazyVerticalGrid(GridCells.Adaptive(if (genis) 200.dp else 150.dp), Modifier.fillMaxSize().padding(top = 10.dp), contentPadding = PaddingValues(start = kenar, end = kenar, top = 8.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (sekme == 4) item(span = { GridItemSpan(maxLineSpan) }) {
                        OutlinedTextField(arama, { arama = it }, Modifier.fillMaxWidth(), placeholder = { Text("Film ya da dizi adı") }, singleLine = true, shape = RoundedCornerShape(20.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { soru = arama.trim() }))
                    }
                    val on = if (sekme == 0) liste.firstOrNull { it.genis.isNotBlank() } else null
                    if (on != null) item(span = { GridItemSpan(maxLineSpan) }) { Buyuk(on, genis, { acik = on }) { yenile++ } }
                    if (sekme == 0 && liste.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text(if (Liste.gorunen.isEmpty()) "Bugün izleyebileceklerin" else "Listene göre seçtiklerimiz", color = Beyaz, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
                    items(liste.filter { it != on }, key = { it.anahtar }) { y -> Kart(y) { acik = y } }
                    val yazi = if (sekme == 1 && liste.isEmpty()) "Listen boş. Bir filme gir, Listeme ekle'ye bas. Telefonda ve TV'de aynı liste görünür." else if (sekme == 1) "" else durum
                    if (yazi.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) { Text(yazi, Modifier.padding(vertical = 30.dp), color = Soluk, fontSize = 18.sp) }
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Film bilgisi: TMDB. Platform bilgisi: JustWatch.", color = Soluk, fontSize = 13.sp) }
                }
            }
        }
    }
}

@Composable
private fun Afis(yol: String, boy: String, m: Modifier) {
    val u = boy + yol
    val b by produceState(Resim.hazir(u), u) { if (value == null && yol.isNotBlank()) value = withContext(Dispatchers.IO) { Resim.al(u) } }
    Box(m.background(Color(0xFF27314C))) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

private fun puan(p: Double) = String.format(Locale("tr", "TR"), "%.1f", p)
private fun alt(y: Yapim) = listOfNotNull(if (y.dizi) "Dizi" else "Film", y.yil.ifBlank { null }, if (y.puan > 0) "${puan(y.puan)} puan" else null).joinToString(", ")

@Composable
private fun Kart(y: Yapim, tikla: () -> Unit) {
    val s = remember { MutableInteractionSource() }; val on by s.collectIsFocusedAsState()
    Column(Modifier.scale(if (on) 1.05f else 1f).clickable(s, null, onClick = tikla)) {
        Afis(if (y.genis.isNotBlank()) y.genis else y.afis, "w500", Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp)).border(3.dp, if (on) Odak else Color.Transparent, RoundedCornerShape(18.dp)))
        Text(y.ad, Modifier.padding(top = 8.dp), color = Beyaz, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(alt(y), color = Soluk, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun Buyuk(y: Yapim, genis: Boolean, ac: () -> Unit, baska: () -> Unit) {
    val c = LocalContext.current
    Box(Modifier.fillMaxWidth().height(if (genis) 260.dp else 340.dp).clip(RoundedCornerShape(28.dp)).border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(28.dp))) {
        Afis(y.genis, "w1280", Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(if (genis) Brush.horizontalGradient(listOf(Color(0xF0111727), Color(0xB3111727), Color.Transparent)) else Brush.verticalGradient(listOf(Color.Transparent, Color(0xF2111727)))))
        Column(Modifier.align(if (genis) Alignment.CenterStart else Alignment.BottomStart).widthIn(max = 560.dp).padding(24.dp)) {
            Text("Bu akşam için önerimiz", color = Soluk, fontSize = 15.sp)
            Text(y.ad, color = Beyaz, fontSize = if (genis) 34.sp else 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text((y.turler.mapNotNull { TURLER[it] }.distinct().take(2) + alt(y)).joinToString(", "), Modifier.padding(top = 4.dp), color = Soluk, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dugme("Nerede izlenir", true, tikla = ac)
                Dugme("Başka öner", false, tikla = baska)
            }
        }
    }
}

@Composable
private fun Dugme(t: String, dolu: Boolean, m: Modifier = Modifier, tikla: () -> Unit) {
    val s = remember { MutableInteractionSource() }; val on by s.collectIsFocusedAsState()
    Box(m.scale(if (on) 1.05f else 1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (dolu) Beyaz else Color(0x2EFFFFFF)).border(3.dp, if (on) Odak else Color.Transparent, RoundedCornerShape(24.dp))
        .clickable(s, null, onClick = tikla).padding(horizontal = 20.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(t, color = if (dolu) Koyu else Beyaz, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sayfa(y: Yapim, zemin: Modifier, kapat: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = kapat)
    var hata by remember { mutableStateOf(false) }
    val a by produceState<Ayrinti?>(null, y.anahtar) { value = withContext(Dispatchers.IO) { runCatching { Tmdb.ayrinti(c, y) }.getOrNull() }; hata = value == null }
    val odak = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { odak.requestFocus() } }
    BoxWithConstraints(zemin) {
        val genis = maxWidth > 700.dp
        Afis(y.genis.ifBlank { y.afis }, "w1280", Modifier.fillMaxWidth().then(if (genis) Modifier.fillMaxHeight() else Modifier.aspectRatio(16f / 11)))
        Box(Modifier.fillMaxSize().background(if (genis) Brush.horizontalGradient(listOf(Color(0xFA111727), Color(0xD9111727), Color(0x40111727))) else Brush.verticalGradient(0f to Color.Transparent, 0.34f to Koyu)))
        Column(Modifier.fillMaxHeight().widthIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(start = if (genis) 48.dp else 18.dp, end = 18.dp, top = if (genis) 44.dp else maxHeight * 0.24f, bottom = 40.dp)) {
            Text(y.ad, color = Beyaz, fontSize = if (genis) 40.sp else 32.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
            Text(listOf(alt(y), a?.sure.orEmpty()).filter { it.isNotBlank() }.joinToString(", "), Modifier.padding(top = 6.dp), color = Soluk, fontSize = 17.sp)
            Text("Nerede izlenir", Modifier.padding(top = 22.dp, bottom = 10.dp), color = Beyaz, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            val v = a
            if (v == null) Text(if (hata) "Bağlantı kurulamadı" else "Bakılıyor", color = Soluk, fontSize = 17.sp)
            else if (v.abonelik.isEmpty()) Text(if (v.kirala.isEmpty()) "Türkiye'de şu an hiçbir platformda görünmüyor." else "Abonelikle izlenmiyor, kiralık: " + v.kirala.joinToString(", ") { it.ad }, color = Soluk, fontSize = 17.sp)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                v.abonelik.forEach { p -> Dugme(p.ad, true) { Toast.makeText(c, "${p.ad} açılıyor. Aranacak: ${y.ad}", Toast.LENGTH_LONG).show(); if (!platformAc(c, p, y)) Toast.makeText(c, "${p.ad} açılamadı", Toast.LENGTH_SHORT).show() } }
            }
            val listede = Liste.var1(y)
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dugme(if (listede) "Listemden çıkar" else "Listeme ekle", false, Modifier.focusRequester(odak)) { Liste.degistir(y) }
                Dugme("Geri", false, tikla = kapat)
            }
            if (y.ozet.isNotBlank()) Text(y.ozet, Modifier.padding(top = 22.dp), color = Beyaz, fontSize = 17.sp, lineHeight = 26.sp)
            if (!v?.oyuncular.isNullOrBlank()) Text("Oyuncular: ${v?.oyuncular}", Modifier.padding(top = 14.dp), color = Soluk, fontSize = 16.sp, lineHeight = 23.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Platformlar(secili: Set<Int>, kenar: Dp, degis: (Set<Int>) -> Unit) {
    val c = LocalContext.current
    var hata by remember { mutableStateOf(false) }
    val l by produceState<List<Platform>>(emptyList()) { val r = withContext(Dispatchers.IO) { runCatching { Tmdb.platformlar(c) } }; hata = r.isFailure; value = r.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = kenar, vertical = 20.dp)) {
        Text("Üye olduklarını seç, yalnızca onlarda olanları önerelim.", color = Beyaz, fontSize = 18.sp)
        Text("Hiçbirini seçmezsen hepsine bakılır.", Modifier.padding(top = 4.dp, bottom = 18.dp), color = Soluk, fontSize = 16.sp)
        if (hata) Text("Bağlantı kurulamadı", color = Soluk, fontSize = 17.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            l.forEach { p -> val on = p.id in secili; Dugme(p.ad, on) { degis(if (on) secili - p.id else secili + p.id) } }
        }
    }
}

/** Uygulama anahtarsız derlendiyse TMDB anahtarını bir kez sorar. */
@Composable
private fun Anahtar(zemin: Modifier, tamam: () -> Unit) {
    val c = LocalContext.current; val k = rememberCoroutineScope()
    var a by remember { mutableStateOf("") }; var mesaj by remember { mutableStateOf("") }
    Column(zemin.statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(28.dp).widthIn(max = 640.dp)) {
        Text("Ne İzlesem", color = Beyaz, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Film bilgileri themoviedb.org'dan gelir ve ücretsiz bir anahtar ister. Sitede üye ol, Ayarlar, API bölümündeki anahtarı buraya yapıştır. Bir kez yeter.", Modifier.padding(vertical = 16.dp), color = Soluk, fontSize = 17.sp, lineHeight = 25.sp)
        OutlinedTextField(a, { a = it.trim() }, Modifier.fillMaxWidth(), label = { Text("TMDB anahtarı") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        if (mesaj.isNotBlank()) Text(mesaj, Modifier.padding(top = 10.dp), color = Color(0xFFFFB4A8), fontSize = 16.sp)
        Dugme("Kaydet", true, Modifier.padding(top = 18.dp)) {
            if (a.isBlank()) mesaj = "Anahtarı yapıştır" else { Tmdb.p(c).edit().putString("tmdb", a).apply(); mesaj = "Deneniyor"
                k.launch { val r = withContext(Dispatchers.IO) { runCatching { Tmdb.platformlar(c) } }
                    if (r.isSuccess) tamam() else { mesaj = if (r.exceptionOrNull() is Tmdb.AnahtarHatasi) "Bu anahtar kabul edilmedi" else "Bağlantı kurulamadı"; Tmdb.p(c).edit().remove("tmdb").apply() } } }
        }
    }
}
