package com.barslan.iptv

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as izgaraOgeleri
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Ekran { val ad: String }
data class Detay(val o: Oge) : Ekran { override val ad get() = "d" + o.anahtar }
data class Akis(val o: Oge) : Ekran { override val ad get() = "a" + o.anahtar }
data object KaynakEkle : Ekran { override val ad = "kaynakekle" }
data object Esles : Ekran { override val ad = "esles" }
data object Kumanda : Ekran { override val ad = "kumanda" }
data object Coklu : Ekran { override val ad = "coklu" }
data object Kutuphane : Ekran { override val ad = "kutuphane" }
data class Oyuncu(val kisi: String) : Ekran { override val ad get() = "oy$kisi" }
data object SuAn : Ekran { override val ad = "suan" }
data class Grupla(val tur: Int) : Ekran { override val ad get() = "grup$tur" }

val ALT_BOSLUK get() = if (TV) 40.dp else 150.dp

@Composable
fun genis() = TV || LocalConfiguration.current.screenWidthDp >= 700

/** Kanal/film için uzun basma menüsü. */
fun ogeMenu(o: Oge, git: (Ekran) -> Unit) = Menu.ac(Merkez.ad(o), buildList {
    val fav = Merkez.favori(o); add(Sec(if (fav) "Favorilerden çıkar" else "Favorilere ekle", if (fav) Icons.Outlined.StarOutline else Icons.Outlined.Star) { Merkez.favoriCevir(o) })
    if (fav) { add(Sec("Favorilerde öne al", Icons.Outlined.ArrowUpward) { Merkez.favoriTasi(o, -1) }); add(Sec("Favorilerde geriye al", Icons.Outlined.ArrowDownward) { Merkez.favoriTasi(o, 1) }) }
    if (o.tur == CANLI) { add(Sec("Yayın akışı", Icons.Outlined.CalendarViewDay) { git(Akis(o)) }); add(Sec("Kendi grubuma ekle", Icons.Outlined.CreateNewFolder, kapat = false) { grubaEkle(o) }); add(Sec("Çoklu ekrana ekle", Icons.Outlined.GridView) { CokluDurum.ekle(o); git(Coklu) }); add(kayitSec(o)) }
    if (o.tur == FILM || o.tur == BOLUM) add(Sec("İndir", Icons.Outlined.Download) { Indir.film(o) })
    if (o.tur != DIZI) Ag.esler.filter { it.tv }.forEach { e -> add(Sec("${e.ad} cihazında oynat", Icons.Outlined.Tv) { tvdeOynat(e, o, null); git(Kumanda) }) }
    if (o.tur != DIZI) add(Sec("Başka oynatıcıyla aç", Icons.Outlined.OpenInNew) { disOynat(o) })
    if (Merkez.son(o.anahtar) != null) add(Sec("Geçmişten sil", Icons.Outlined.DeleteOutline) { Merkez.sonSil(o) })
}, o.grup)

fun grubaEkle(o: Oge) = Menu.ac("Kendi grubum", Merkez.gruplarim().map { g -> val v = o.anahtar in g.l; Sec(g.ad, Icons.Outlined.Folder, v) { Merkez.grubumYaz(g.copy(l = if (v) g.l - o.anahtar else g.l + o.anahtar)) } } + Sec("Yeni grup", Icons.Outlined.Add) { YeniGrup.icin = o }, Merkez.ad(o))
object YeniGrup { var icin by mutableStateOf<Oge?>(null); var duzen by mutableStateOf<Merkez.Grubum?>(null) }
@Composable
fun YeniGrupPaneli() { val o = YeniGrup.icin; val d = YeniGrup.duzen; if (o == null && d == null) return; fun kapat() { YeniGrup.icin = null; YeniGrup.duzen = null }
    Panel(::kapat) { var a by remember { mutableStateOf(d?.ad.orEmpty()) }; Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Yazi1(if (d != null) "Grubun adı" else "Yeni grup", 20.sp, kalin = FontWeight.Bold); Alan("Ad, ör. Spor", a, ilk = true) { a = it }; Dugme("Kaydet", Icons.Outlined.Check, true, m = Modifier.fillMaxWidth()) { if (a.isNotBlank()) { if (d != null) Merkez.grubumYaz(d.copy(ad = a.trim())) else Merkez.grubumYaz(Merkez.Grubum(Merkez.yeniId(), a.trim(), listOf(o!!.anahtar))); kapat() } } } } }
const val BENIM = "◆ "

fun kayitSec(o: Oge): Sec { val k = Indir.kayitta(o); return if (k != null) Sec("Kaydı bitir", Icons.Outlined.StopCircle, renk = Renk.kirmizi) { Indir.durdur(k) } else Sec("Kaydet", Icons.Outlined.FiberManualRecord, alt = "Film ve programı cihaza kaydeder", kapat = false) {
    Menu.ac("Ne kadar kaydedilsin?", listOf(30, 60, 120, 180, 240).map { d -> Sec(if (d < 60) "$d dakika" else "${d / 60} saat") { Indir.kaydet(o, Merkez.ad(o) + " · " + gun(System.currentTimeMillis()) + " " + saat(System.currentTimeMillis()), System.currentTimeMillis(), System.currentTimeMillis() + d * 60_000L) } }) } }

fun tvdeOynat(e: Ag.Es, o: Oge, konum: Long?, p: Program? = null) { val j = org.json.JSONObject().put("t", "oynat").put("oge", o.json()); if (konum != null) j.put("ko", konum) else if (o.tur != CANLI) Merkez.son(o.anahtar)?.takeIf { !it.bitti }?.let { j.put("ko", it.konum) }
    if (p != null) j.put("p", org.json.JSONObject().put("b", p.bas).put("s", p.bit).put("a", p.ad))
    Ag.komutGonder(e, j) { Merkez.ileti(if (it == null) "TV'ye ulaşılamadı. TV'de $AD açık olmalı." else "${e.ad} cihazında açıldı") } }

fun disOynat(o: Oge) { Merkez.havuz.execute { val u = Merkez.adres(o); Merkez.ana.post { runCatching { Merkez.ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(u), "video/*"), "Oynatıcı seç").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Merkez.ileti("Başka oynatıcı bulunamadı") } } } }

fun ac(o: Oge, l: List<Oge>, git: (Ekran) -> Unit) { if (o.tur == CANLI) Motor.oynat(o, l) else if (o.tur == BOLUM) Motor.oynat(o, null) else git(Detay(o)) }

@Composable
fun Bos(ikon: androidx.compose.ui.graphics.vector.ImageVector, t: String, alt: String, dugme: String? = null, tik: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(84.dp).clip(RoundedCornerShape(28.dp)).background(Renk.cam), contentAlignment = Alignment.Center) { Icon(ikon, null, Modifier.size(42.dp), tint = Renk.vurgu) }
    Spacer(Modifier.height(16.dp)); Yazi1(t, 20.sp, kalin = FontWeight.Bold); Spacer(Modifier.height(6.dp)); androidx.compose.material3.Text(alt, color = Renk.soluk, fontSize = 15.sp, lineHeight = 21.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (dugme != null) { Spacer(Modifier.height(18.dp)); Dugme(dugme, dolu = true, ilk = true, tik = tik) }
}

// ---------- Ana sayfa ----------
@Composable
fun AnaSayfa(git: (Ekran) -> Unit, sekme: (Int) -> Unit) {
    val s = Merkez.surum; val ks = Merkez.katSurum; val t = simdi()
    val devam = remember(s) { Merkez.devam() }; val fav = remember(s) { Merkez.favoriler(CANLI) }; val son = remember(s) { Merkez.sonlar().filter { it.oge.tur == CANLI }.map { it.oge }.take(20) }
    val favF = remember(s) { Merkez.favoriler().filter { it.tur == FILM || it.tur == DIZI } }
    val film by oku(emptyList<Oge>(), ks) { Merkez.kat.getir(FILM, null, 2, adet = 24) }; val dizi by oku(emptyList<Oge>(), ks) { Merkez.kat.getir(DIZI, null, 2, adet = 24) }; val canli by oku(emptyList<Oge>(), ks) { Merkez.kat.getir(CANLI, null, adet = 24) }
    val oneri by oku(emptyList<Oge>(), ks, Merkez.profilId, devam.size) { Merkez.oneri() }
    val vitrin by oku(emptyList<Oge>(), ks) { (Merkez.kat.getir(FILM, null, 2, adet = 60) + Merkez.kat.getir(DIZI, null, 2, adet = 30)).filter { it.logo.startsWith("http") || (it.puan.toFloatOrNull() ?: 0f) > 0 }.sortedByDescending { it.puan.toFloatOrNull() ?: 0f }.take(6) }
    val alisik by oku(emptyList<Oge>(), ks, Merkez.profilId, t / 1_800_000) { Merkez.aliskin() }
    val kanal = (fav + son + canli + alisik).distinctBy { it.anahtar }; val prog by oku(emptyMap<String, List<Program>>(), kanal.map { it.epg }, ks, t) { Merkez.kat.akislar(kanal.map { it.epg }, t, t + 1) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK)) {
        item { SayfaBasi(AD, Merkez.durum.ifEmpty { null }) { ProfilDugmesi(); if (!TV) { YuvarlakDugme(Icons.Outlined.VideoLibrary, "Kitaplığım", 46) { git(Kutuphane) }; YuvarlakDugme(if (Ag.esler.any { it.tv }) Icons.Outlined.SettingsRemote else Icons.Outlined.Tv, "TV", 46, if (Ag.esler.any { it.tv }) Renk.canliYesil else Renk.yazi) { git(if (Ag.bagli) Kumanda else Esles) } } } }
        if (Merkez.tarama.isNotEmpty()) item { Cam(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).fillMaxWidth()) { Yazi1("Kanallar deneniyor", 15.sp, kalin = FontWeight.SemiBold); Yazi1(Merkez.tarama, 13.sp, Renk.soluk); Spacer(Modifier.height(8.dp)); Dugme("Durdur") { Merkez.taramaDur() } } }
        if (Merkez.bitis.isNotEmpty()) item { Cam(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.EventBusy, null, Modifier.size(24.dp), tint = Renk.sari); Yazi1(Merkez.bitis, 15.sp, kalin = FontWeight.Medium, m = Modifier.padding(start = 12.dp)) } } }
        if (Merkez.hata.isNotEmpty()) item { Cam(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { Yazi1(Merkez.hata, 14.sp, Renk.kirmizi); Spacer(Modifier.height(8.dp)); Dugme("Tamam") { Merkez.hata = "" } } }
        if (Merkez.kaynaklar.isEmpty()) item {
            if (TV) Bos(Icons.Outlined.PhoneAndroid, "Telefonundan ekle, burada görünsün", "Telefondaki $AD uygulamasını bu TV'ye bağla. Listeler, favoriler ve kaldığın yer kendiliğinden gelir.", "Telefonu bağla") { git(Esles) }
            else Bos(Icons.Outlined.PlaylistAdd, "Listeni ekle", "Yayın sağlayıcının verdiği Xtream hesabını, M3U adresini ya da dosyasını ekle. Uygulamanın içinde kanal yoktur.", "Liste ekle") { git(KaynakEkle) }
        }
        if (Merkez.kaynaklar.isEmpty()) item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { if (TV) Dugme("Listeyi TV'de yaz", Icons.Outlined.Keyboard) { git(KaynakEkle) } else Dugme("Listem TV'de var, TV'ye bağlan", Icons.Outlined.Tv) { git(Esles) } } }
        if (vitrin.isNotEmpty()) item { Vitrin(vitrin, devam.isEmpty(), git) }
        if (devam.isNotEmpty()) { item { Baslik("İzlemeye devam et") }; item { Serit(devam.size) { i -> val x = devam[i]; DevamKarti(x, "dv" + x.oge.anahtar, i == 0 && TV && Odak.son != null, { ogeMenu(x.oge, git) }) { Motor.oynat(x.oge) } } } }
        if (alisik.isNotEmpty()) { item { Baslik("Bu saatte izlediklerin") }; item { Serit(alisik.size) { i -> KanalKarti(alisik[i], prog[alisik[i].epg]?.firstOrNull(), t, "al", false, git) { Motor.oynat(alisik[i], alisik) } } } }
        if (fav.isNotEmpty()) { item { Baslik("Favori kanallar") { Dugme("Şu an yayında", Icons.Outlined.LiveTv) { git(SuAn) } } }; item { Serit(fav.size) { i -> KanalKarti(fav[i], prog[fav[i].epg]?.firstOrNull(), t, "fk", i == 0 && TV && devam.isEmpty(), git) { Motor.oynat(fav[i], fav) } } } }
        if (son.isNotEmpty()) { item { Baslik("Son izlenen kanallar") }; item { Serit(son.size) { i -> KanalKarti(son[i], prog[son[i].epg]?.firstOrNull(), t, "sk", false, git) { Motor.oynat(son[i], son) } } } }
        if (canli.isNotEmpty() && fav.size + son.size < 4) { item { Baslik("Canlı kanallar") { Dugme("Tümü") { sekme(1) } } }; item { Serit(canli.size) { i -> KanalKarti(canli[i], prog[canli[i].epg]?.firstOrNull(), t, "ck", i == 0 && TV && fav.isEmpty() && son.isEmpty() && devam.isEmpty(), git) { Motor.oynat(canli[i], canli) } } } }
        if (favF.isNotEmpty()) { item { Baslik("Listem") }; item { AfisSeridi(favF, "lf", git) } }
        if (oneri.isNotEmpty()) { item { Baslik("Sana göre") }; item { AfisSeridi(oneri, "on", git) } }
        if (film.isNotEmpty()) { item { Baslik("Yeni filmler") { Dugme("Tümü") { sekme(2) } } }; item { AfisSeridi(film, "yf", git) } }
        if (dizi.isNotEmpty()) { item { Baslik("Yeni diziler") { Dugme("Tümü") { sekme(3) } } }; item { AfisSeridi(dizi, "yd", git) } }
    }
}
@Composable fun Serit(n: Int, f: @Composable (Int) -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (TV) 8.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(n) { f(it) } }
@Composable fun AfisSeridi(l: List<Oge>, on: String, git: (Ekran) -> Unit) = Serit(l.size) { i -> Afis(l[i], if (TV) 132.dp else 116.dp, on + l[i].anahtar, uzun = { ogeMenu(l[i], git) }) { git(Detay(l[i])) } }

@Composable
fun KanalKarti(o: Oge, p: Program?, t: Long, on: String, ilk: Boolean, git: (Ekran) -> Unit, tik: () -> Unit) = Kutu(Modifier.width(168.dp), RoundedCornerShape(22.dp), Renk.cam, on + o.anahtar, ilk, 1.05f, { ogeMenu(o, git) }, tik = tik) {
    Column(Modifier.padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { Logo(o, Modifier.size(76.dp, 50.dp)); Spacer(Modifier.weight(1f)); Rozet(Metin.kalite(o.ad)) }
        Yazi1(Merkez.ad(o), 15.sp, kalin = FontWeight.SemiBold, m = Modifier.padding(top = 9.dp), satir = 1); Yazi1(p?.ad ?: o.grup, 12.sp, Renk.soluk, satir = 1)
        Spacer(Modifier.height(7.dp)); if (p != null) Cubuk((t - p.bas).toFloat() / (p.bit - p.bas), Modifier.fillMaxWidth(), kalinlik = 3.dp) else Spacer(Modifier.height(3.dp))
    }
}
@Composable
fun DevamKarti(s: Merkez.Son, odak: String, ilk: Boolean, uzun: () -> Unit, tik: () -> Unit) = Column(Modifier.width(220.dp)) {
    val o = s.oge; val dizi by oku<Oge?>(null, o.ust) { if (o.ust.isEmpty()) null else Merkez.kat.bul(o.ust) }
    Kutu(Modifier.fillMaxWidth().aspectRatio(1.78f), RoundedCornerShape(20.dp), Renk.cam, odak, ilk, 1.05f, uzun, tik = tik) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF33448F), Color(0xFF5B3C8C)))))
        val g = o.logo.ifEmpty { dizi?.logo.orEmpty() }; if (g.startsWith("http")) AsyncImage(g, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB0000000)))))
        Icon(Icons.Outlined.PlayCircle, null, Modifier.align(Alignment.Center).size(46.dp), tint = Color.White); Cubuk(s.oran, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp), Color.White)
    }
    Yazi1(if (o.tur == BOLUM) dizi?.let { Merkez.ad(it) } ?: o.ad else Merkez.ad(o), 14.sp, kalin = FontWeight.SemiBold, m = Modifier.padding(top = 7.dp, start = 2.dp), satir = 1)
    Yazi1((if (o.tur == BOLUM) "${o.sezon}. sezon ${o.bolum}. bölüm · " else "") + sureYazi(s.sure - s.konum) + " kaldı", 12.sp, Renk.soluk, m = Modifier.padding(start = 2.dp), satir = 1)
}

/** Öne çıkanlar: büyük görsel, kendiliğinden sırayla değişir. */
@Composable
fun Vitrin(l: List<Oge>, ilk: Boolean, git: (Ekran) -> Unit) {
    var i by remember(l) { mutableIntStateOf(0) }; var dokun by remember { mutableIntStateOf(0) }; LaunchedEffect(l, dokun) { while (l.size > 1) { kotlinx.coroutines.delay(8000); i = (i + 1) % l.size } }
    val o = l[i % l.size]; val s = Merkez.surum; val g = genis()
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(if (g) 290.dp else 410.dp)) {
    androidx.compose.animation.Crossfade(o, Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)), androidx.compose.animation.core.tween(600), "vitrin") { x ->
        val a by oku(Ayrinti(), x.anahtar) { Merkez.ayrinti(x) }
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2C3E9E), Color(0xFF6A3FA8), Color(0xFFB04A8C))))) {
            val r = a.arka.ifEmpty { a.afis.ifEmpty { x.logo } }; if (r.startsWith("http")) AsyncImage(r, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x33000000), Color(0xE6080B18)))))
            Column(Modifier.align(Alignment.BottomStart).padding(22.dp).widthIn(max = 620.dp)) {
                Yazi1(Merkez.ad(x), if (g) 32.sp else 28.sp, Color.White, FontWeight.Bold, satir = 2, sira = 36.sp); val p = a.puan.ifEmpty { x.puan }.toFloatOrNull() ?: 0f
                Yazi1(listOf(if (p > 0) "★ %.1f".format(Metin.TR, p) else "", a.yil, a.turu.ifEmpty { x.grup }).filter { it.isNotBlank() }.joinToString(" · "), 14.sp, Color(0xE6FFFFFF), FontWeight.Medium, Modifier.padding(top = 4.dp), 1)
                if (a.konu.isNotEmpty()) Yazi1(a.konu, 14.sp, Color(0xCCFFFFFF), m = Modifier.padding(top = 6.dp), satir = 2, sira = 20.sp); Spacer(Modifier.height(64.dp)) } } }
    Row(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 18.dp, bottom = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Dugme(if (o.tur == FILM) "Oynat" else "Bölümler", Icons.Outlined.PlayArrow, true, ilk = ilk && Odak.son == null) { dokun++; if (o.tur == FILM) Motor.oynat(o, listOf(o)) else git(Detay(o)) }
        val f = remember(s, o) { Merkez.favori(o) }; YuvarlakDugme(if (f) Icons.Outlined.Check else Icons.Outlined.Add, "Listeme ekle", 46, Color.White, Color(0x40FFFFFF)) { dokun++; Merkez.favoriCevir(o) }; YuvarlakDugme(Icons.Outlined.Info, "Ayrıntı", 46, Color.White, Color(0x40FFFFFF)) { git(Detay(o)) }
        Spacer(Modifier.weight(1f)); l.indices.forEach { n -> Box(Modifier.size(if (n == i) 18.dp else 6.dp, 6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = if (n == i) 1f else 0.4f))) } }
    }
}

// ---------- Profiller ----------
@Composable
fun ProfilDugmesi() { var yeni by remember { mutableStateOf<Merkez.Profil?>(null) }; var pin by remember { mutableStateOf<(() -> Unit)?>(null) }; Merkez.surum; val p = Merkez.profil
    fun gec(x: Merkez.Profil) { if (Merkez.cocuk && !x.cocuk && Merkez.pinVar) pin = { Merkez.profilSec(x.id) } else Merkez.profilSec(x.id) }
    fun duzen(x: Merkez.Profil) = Menu.ac(x.ad, buildList { add(Sec("Adını değiştir", Icons.Outlined.Edit) { yeni = x }); if (x.id.isNotEmpty()) { add(Sec("Çocuk profili", Icons.Outlined.ChildCare, x.cocuk, "Yalnızca çocuk, çizgi ve animasyon grupları görünür") { Merkez.profilYaz(x.copy(cocuk = !x.cocuk)); if (Merkez.profilId == x.id) Merkez.profilSec(x.id) }); add(Sec("Günlük süre", Icons.Outlined.Timer, alt = if (x.dk == 0) "Sınır yok" else "${x.dk} dakika", kapat = false) { Menu.ac("Günlük süre", listOf(0, 30, 45, 60, 90, 120, 180).map { d -> Sec(if (d == 0) "Sınır yok" else "$d dakika", secili = d == x.dk) { Merkez.profilYaz(x.copy(dk = d)) } }, "Yalnızca çocuk profilinde geçerli. Süre dolunca şifreyle 30 dakika eklenebilir.") }); add(Sec("Profili sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Merkez.profilSil(x) }) } })
    Kutu(Modifier.size(46.dp), RoundedCornerShape(50), if (p.cocuk) Color(0xFF2B8C6B) else Color(0xFF7A5AE0), "profil", buyume = 1.1f, tik = { Menu.ac("Kim izliyor?", Merkez.profiller.map { x -> Sec(x.ad, if (x.cocuk) Icons.Outlined.ChildCare else Icons.Outlined.Person, x.id == p.id) { gec(x) } } + if (Merkez.cocuk) emptyList() else listOf(Sec("Profil ekle", Icons.Outlined.PersonAdd) { yeni = Merkez.Profil(Merkez.yeniId(), "", false) }, Sec("Bu profili düzenle", Icons.Outlined.Edit, kapat = false) { duzen(p) }), "Favoriler, geçmiş ve hatırlatmalar kişiye özeldir") }) { Yazi1(p.ad.take(1).uppercase(Metin.TR), 18.sp, Color.White, FontWeight.Bold, Modifier.align(Alignment.Center)) }
    yeni?.let { y -> Panel({ yeni = null }) { var a by remember { mutableStateOf(y.ad) }; var c by remember { mutableStateOf(y.cocuk) }; val yeniMi = y.ad.isEmpty(); Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Yazi1(if (yeniMi) "Yeni profil" else "Profil adı", 20.sp, kalin = FontWeight.Bold); Alan("Ad", a, ilk = true) { a = it }; if (y.id.isNotEmpty()) Cip("Çocuk profili", c) { c = !c }; Dugme("Kaydet", Icons.Outlined.Check, true, m = Modifier.fillMaxWidth()) { if (a.isNotBlank()) { Merkez.profilYaz(y.copy(ad = a.trim(), cocuk = c)); if (yeniMi) Merkez.profilSec(y.id); yeni = null } } } } }
    pin?.let { f -> PinPaneli("Şifre", { pin = null }) { if (Merkez.kilitAc(it)) { Merkez.kilitle(); pin = null; f(); true } else false } }
}

// ---------- Oyuncu ----------
@Composable
fun OyuncuSayfa(kisi: String, git: (Ekran) -> Unit, geri: () -> Unit) { val l by oku<List<Oge>?>(null, kisi, Merkez.katSurum) { Tmdb.kisi(kisi).flatMap { (ad, t) -> listOfNotNull(Merkez.kat.tamAd(ad, t)) }.distinctBy { it.anahtar } }
    Column(Modifier.fillMaxSize()) { SayfaBasi(kisi, if (l == null) "Listende aranıyor…" else "Listende ${l!!.size} yapım", geri); if (l?.isEmpty() == true) Bos(Icons.Outlined.PersonSearch, "Listende başka yapımı yok", "Bu oyuncunun filmlerinden listende bulunanlar burada görünür.")
        LazyVerticalGrid(GridCells.Adaptive(if (TV) 126.dp else 106.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, ALT_BOSLUK), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { izgaraOgeleri(l.orEmpty(), key = { _, o -> o.anahtar }) { i, o -> Afis(o, null, "oy" + o.anahtar, ilk = i == 0) { git(Detay(o)) } } } } }

// ---------- Şu an yayında ----------
@Composable
fun SuAnSayfa(git: (Ekran) -> Unit, geri: () -> Unit) { val t = simdi(); val s = Merkez.surum; val ks = Merkez.katSurum; var tum by rememberSaveable { mutableStateOf(false) }
    val l by oku(emptyList<Pair<Oge, List<Program>>>(), t / 60_000, s, ks, tum) { val k = if (tum) Merkez.kat.getir(CANLI, null, adet = 1500) else Merkez.favoriler(CANLI); val a = Merkez.kat.akislar(k.map { it.epg }, t, t + 4 * 3_600_000); k.mapNotNull { o -> a[o.epg]?.let { o to it } } }
    Column(Modifier.fillMaxSize()) { SayfaBasi("Şu an yayında", geri = geri); Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Cip("Favorilerim", !tum, ilk = true) { tum = false }; Cip("Bütün kanallar", tum) { tum = true } }
        LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, ALT_BOSLUK), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { izgaraOgeleri(l, key = { _, x -> x.first.anahtar }) { _, (o, p) -> val n = p.first()
            Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), Renk.cam, "su" + o.anahtar, buyume = 1.02f, uzun = { ogeMenu(o, git) }, tik = { Motor.oynat(o, l.map { it.first }) }) { Column(Modifier.padding(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Logo(o, Modifier.size(60.dp, 42.dp), 10.dp); Yazi1(Merkez.ad(o), 13.sp, Renk.soluk, FontWeight.Medium, Modifier.weight(1f).padding(horizontal = 10.dp), 1); Yazi1("${(n.bit - t) / 60_000} dk kaldı", 12.sp, Renk.vurgu, FontWeight.SemiBold) }; Yazi1(n.ad, 19.sp, kalin = FontWeight.Bold, m = Modifier.padding(top = 10.dp, bottom = 8.dp), satir = 2); Cubuk((t - n.bas).toFloat() / (n.bit - n.bas), Modifier.fillMaxWidth()); Yazi1(p.getOrNull(1)?.let { "Sonra ${saat(it.bas)}  ${it.ad}" } ?: " ", 13.sp, Renk.soluk, m = Modifier.padding(top = 8.dp), satir = 1) } } } } } }

// ---------- Canlı ----------
const val FAVORI = "★ Favoriler"
const val SONLAR = "⟲ Son izlenenler"
const val TUMU = "Tümü"

@Composable
fun CanliSayfa(git: (Ekran) -> Unit, rehber: () -> Unit) {
    val ks = Merkez.katSurum; val s = Merkez.surum; val g by oku(emptyList<Pair<String, Int>>(), ks) { Merkez.kat.gruplar(CANLI) }
    var secili by rememberSaveable { mutableStateOf("") }; val fav = remember(s) { Merkez.favoriler(CANLI) }
    val benim = remember(s) { Merkez.gruplarim().distinctBy { it.ad } }; val grup = secili.ifEmpty { if (fav.isNotEmpty()) FAVORI else TUMU }
    val l by oku<List<Oge>?>(null, grup, ks, if (grup == FAVORI || grup == SONLAR || grup.startsWith(BENIM)) s else 0) { when (grup) { FAVORI -> Merkez.favoriler(CANLI); SONLAR -> Merkez.sonlar().map { it.oge }.filter { it.tur == CANLI }; in benim.map { BENIM + it.ad } -> benim.first { BENIM + it.ad == grup }.l.mapNotNull { Merkez.kat.bul(it) }; TUMU -> Merkez.kat.getir(CANLI, null, adet = 6000); else -> Merkez.kat.getir(CANLI, grup, adet = 6000) } }
    val t = simdi(); var izgara by remember(s) { mutableStateOf(Merkez.yerel("izgara") == "1") }
    val liste = l.orEmpty(); val prog by oku(emptyMap<String, List<Program>>(), liste, ks, t / 60_000) { Merkez.kat.akislar(liste.take(1500).map { it.epg }, t, t + 3 * 3_600_000) }
    val adlar = listOf(FAVORI to fav.size, SONLAR to -1) + benim.map { (BENIM + it.ad) to it.l.size } + listOf(TUMU to g.sumOf { it.second }) + g.filter { it.first != TUMU }
    var odakli by remember { mutableStateOf<Oge?>(null) }
    val basi: @Composable () -> Unit = { SayfaBasi("Canlı", if (Merkez.durum.isNotEmpty()) Merkez.durum else "%,d kanal".format(Metin.TR, g.sumOf { it.second })) {
        YuvarlakDugme(Icons.Outlined.CalendarViewWeek, "Yayın akışı", 46, tik = rehber); YuvarlakDugme(if (izgara) Icons.Outlined.ViewList else Icons.Outlined.GridView, "Görünüm", 46) { izgara = !izgara; Merkez.yerelYaz("izgara", if (izgara) "1" else "0") } } }
    val icerik: @Composable (Modifier) -> Unit = { m ->
        if (l != null && liste.isEmpty()) Box(m) { Bos(if (grup == FAVORI) Icons.Outlined.Star else Icons.Outlined.LiveTv, if (grup == FAVORI) "Favori kanal yok" else "Kanal yok", if (grup == FAVORI) "Bir kanala uzun basıp favorilere ekle." else "Liste eklenmemiş ya da bu grup boş.") }
        else if (izgara) LazyVerticalGrid(GridCells.Adaptive(150.dp), m, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, ALT_BOSLUK), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { izgaraOgeleri(liste, key = { _, o -> o.anahtar }) { _, o -> KanalKarti(o, prog[o.epg]?.firstOrNull(), t, "k", false, git) { Motor.oynat(o, liste) } } }
        else LazyColumn(m, contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, ALT_BOSLUK), verticalArrangement = Arrangement.spacedBy(6.dp)) { itemsIndexed(liste, key = { _, o -> o.anahtar }) { i, o -> KanalSatiri(o, prog[o.epg].orEmpty(), t, { odakli = o }, { ogeMenu(o, git) }) { Motor.oynat(o, liste) } } }
    }
    if (genis()) Row(Modifier.fillMaxSize()) {
        GrupSutunu(CANLI, adlar, grup, git) { secili = it }
        Column(Modifier.weight(1f)) { basi(); icerik(Modifier.weight(1f).fillMaxWidth()) }
        if (TV && !izgara) Onizleme(odakli ?: liste.firstOrNull(), t)
    } else Column(Modifier.fillMaxSize()) { basi(); GrupSeridi(CANLI, adlar, grup, git) { secili = it }; icerik(Modifier.weight(1f).fillMaxWidth()) }
}

@Composable
fun KanalSatiri(o: Oge, p: List<Program>, t: Long, odakta: () -> Unit, uzun: () -> Unit, tik: () -> Unit) = Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), Renk.cam, "k" + o.anahtar, buyume = 1.02f, uzun = uzun, odakta = odakta, tik = tik) {
    val s = p.firstOrNull { it.bit > t }
    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(o, Modifier.size(66.dp, 50.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Yazi1(Merkez.ad(o), 16.sp, kalin = FontWeight.SemiBold, m = Modifier.weight(1f, false), satir = 1); Spacer(Modifier.width(7.dp)); Rozet(Metin.kalite(o.ad)); if (o.arsiv > 0) { Spacer(Modifier.width(5.dp)); Icon(Icons.Outlined.History, "Geriye dönük izlenir", Modifier.size(16.dp), tint = Renk.soluk) } }
            if (s != null) { Yazi1("${saat(s.bas)}  ${s.ad}", 13.sp, Renk.soluk, satir = 1); Spacer(Modifier.height(5.dp)); Cubuk((t - s.bas).toFloat() / (s.bit - s.bas), Modifier.fillMaxWidth(0.9f), kalinlik = 3.dp) } else Yazi1(o.grup, 13.sp, Renk.soluk, satir = 1)
        }
        if (Merkez.favori(o)) Icon(Icons.Outlined.Star, "Favori", Modifier.padding(start = 8.dp).size(20.dp), tint = Renk.sari)
    }
}

/** Kanalın üstünde biraz durunca sessiz küçük görüntü. Kayıt sürerken açılmaz: sağlayıcının bağlantı sınırı kayda kalsın. */
@Composable
private fun OnizleGoruntu(o: Oge) {
    var x by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }; var hazir by remember { mutableStateOf(false) }
    LaunchedEffect(o.anahtar) {
        hazir = false; x?.release(); x = null; kotlinx.coroutines.delay(1100)
        if (Indir.isler.any { it.durum == 1 } || Motor.oge != null) return@LaunchedEffect
        val u = withContext(Dispatchers.IO) { runCatching { Merkez.adres(o) }.getOrNull() } ?: return@LaunchedEffect
        x = Motor.yeniOynatici(o, false).apply { volume = 0f; addListener(object : androidx.media3.common.Player.Listener { override fun onRenderedFirstFrame() { hazir = true } }); setMediaItem(Motor.medya(o, u)); prepare(); play() }
    }
    DisposableEffect(Unit) { onDispose { x?.release() } }
    Box(Modifier.fillMaxWidth().aspectRatio(1.78f).clip(RoundedCornerShape(16.dp)).background(Color(0x26000000)), contentAlignment = Alignment.Center) { if (x != null) Goruntu(x, Modifier.fillMaxSize(), altyazi = false, kucuk = true); if (!hazir) Logo(o, Modifier.size(120.dp, 76.dp)) }
}

/** TV'de odaktaki kanalın şimdi ve sonrası. */
@Composable
private fun Onizleme(o: Oge?, t: Long) { if (o == null) return
    val p by oku(emptyList<Program>(), o.anahtar, t / 60_000) { kotlinx.coroutines.delay(250); Merkez.akis(o, t, t + 12 * 3_600_000) }
    Cam(Modifier.padding(top = 20.dp, end = 24.dp, bottom = 24.dp).width(262.dp).fillMaxHeight(), ic = 16.dp) {
        if (Merkez.yerel("onizle", "1") == "1") OnizleGoruntu(o) else Logo(o, Modifier.size(120.dp, 76.dp)); Yazi1(Merkez.ad(o), 21.sp, kalin = FontWeight.Bold, m = Modifier.padding(top = 12.dp), satir = 2); Yazi1(o.grup, 13.sp, Renk.soluk, satir = 1)
        p.firstOrNull()?.let { s -> Spacer(Modifier.height(14.dp)); Yazi1("${saat(s.bas)} – ${saat(s.bit)}", 13.sp, Renk.vurgu, FontWeight.SemiBold); Yazi1(s.ad, 17.sp, kalin = FontWeight.SemiBold, satir = 2); Spacer(Modifier.height(6.dp)); Cubuk((t - s.bas).toFloat() / (s.bit - s.bas), Modifier.fillMaxWidth()); if (s.acik.isNotEmpty()) Yazi1(s.acik, 13.sp, Renk.soluk, m = Modifier.padding(top = 8.dp), satir = 5, sira = 18.sp) }
        Spacer(Modifier.height(12.dp)); p.drop(1).take(4).forEach { Row(Modifier.padding(vertical = 4.dp)) { Yazi1(saat(it.bas), 13.sp, Renk.vurgu, m = Modifier.width(48.dp)); Yazi1(it.ad, 13.sp, satir = 1) } }
        if (p.isEmpty()) Yazi1("Yayın akışı bilgisi yok", 13.sp, Renk.soluk, m = Modifier.padding(top = 14.dp))
    }
}

private fun grupMenu(tur: Int, g: String, git: (Ekran) -> Unit) { val b = if (g.startsWith(BENIM)) Merkez.gruplarim().firstOrNull { BENIM + it.ad == g } else null
    if (b != null) Menu.ac(b.ad, listOf(Sec("Adını değiştir", Icons.Outlined.Edit) { YeniGrup.duzen = b }, Sec("Grubu sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi, alt = "Kanallar silinmez") { Merkez.grubumSil(b) })) else if (g == FAVORI || g == SONLAR || g == TUMU) git(Grupla(tur)) else Menu.ac(g, listOf(Sec("Bu grubu gizle", Icons.Outlined.VisibilityOff) { Merkez.grupYaz(tur, g, 1) }, Sec("Şifreyle kilitle", Icons.Outlined.Lock, alt = if (Merkez.pinVar) null else "Önce Ayarlar'dan bir şifre belirle") { if (Merkez.pinVar) Merkez.grupYaz(tur, g, 2) else Merkez.ileti("Ayarlar › Çocuk kilidi'nden şifre belirle") }, Sec("Grupları düzenle", Icons.Outlined.Tune) { git(Grupla(tur)) }) + if (tur == CANLI) listOf(Sec("Çalışmayanları bul", Icons.Outlined.HealthAndSafety, alt = "Kanalları tek tek dener, uzun sürebilir") { Merkez.havuz.execute { val k = Merkez.kat.getir(CANLI, g, adet = 3000); Merkez.olulariBul(k) { b -> Menu.ac(if (b.isEmpty()) "Hepsi çalışıyor" else "${b.size} kanal açılmadı", if (b.isEmpty()) listOf(Sec("Tamam") {}) else listOf(Sec("Gizle", Icons.Outlined.VisibilityOff) { Merkez.oluKoy(Merkez.olu + b.map { it.anahtar }) }, Sec("Olduğu gibi bırak") {}), b.take(12).joinToString(", ") { Merkez.ad(it) } + if (b.isEmpty()) "" else "\nAyarlar'dan geri getirebilirsin.") } } }) else emptyList()) }

@Composable
fun GrupSeridi(tur: Int, l: List<Pair<String, Int>>, secili: String, git: (Ekran) -> Unit, sec: (String) -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) { items(l, key = { it.first }) { (g, n) -> Cip(g, g == secili, "g$g", uzun = { grupMenu(tur, g, git) }) { sec(g) } } }

@Composable
fun GrupSutunu(tur: Int, l: List<Pair<String, Int>>, secili: String, git: (Ekran) -> Unit, sec: (String) -> Unit) {
    val i = l.indexOfFirst { it.first == secili }.coerceAtLeast(0); val st = rememberLazyListState((i - 3).coerceAtLeast(0))
    LazyColumn(Modifier.width(if (TV) 196.dp else 230.dp).fillMaxHeight(), st, contentPadding = PaddingValues(12.dp, 20.dp, 8.dp, ALT_BOSLUK), verticalArrangement = Arrangement.spacedBy(4.dp)) { items(l, key = { it.first }) { (g, n) ->
        Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), if (g == secili) Renk.dolu.copy(alpha = 0.85f) else Color.Transparent, "g$tur$g", buyume = 1.02f, uzun = { grupMenu(tur, g, git) }, tik = { sec(g) }) { Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Yazi1(g, 15.sp, if (g == secili) Color.White else Renk.yazi, if (g == secili) FontWeight.SemiBold else FontWeight.Normal, Modifier.weight(1f), 1); if (n >= 0) Yazi1("$n", 12.sp, if (g == secili) Color.White else Renk.soluk) } } } }
}

// ---------- Filmler ve diziler ----------
@Composable
fun ArsivSayfa(tur: Int, git: (Ekran) -> Unit) {
    val ks = Merkez.katSurum; val s = Merkez.surum; val g by oku(emptyList<Pair<String, Int>>(), ks, tur) { Merkez.kat.gruplar(tur) }
    var grup by rememberSaveable(tur) { mutableStateOf(TUMU) }; var sirala by rememberSaveable(tur) { mutableIntStateOf(2) }; var adet by remember(grup, sirala) { mutableIntStateOf(300) }
    val l by oku<List<Oge>?>(null, grup, sirala, adet, ks, if (grup == FAVORI) s else 0) { if (grup == FAVORI) Merkez.favoriler(tur) else Merkez.kat.getir(tur, grup.takeIf { it != TUMU }, sirala, adet = adet) }
    val adlar = listOf(TUMU to g.sumOf { it.second }, FAVORI to -1) + g.filter { it.first != TUMU }; val liste = l.orEmpty()
    val siralar = listOf(2 to "En yeni", 3 to "Puana göre", 1 to "A'dan Z'ye", 0 to "Listedeki sıra")
    val basi: @Composable () -> Unit = { SayfaBasi(if (tur == FILM) "Filmler" else "Diziler", "%,d %s".format(Metin.TR, g.sumOf { it.second }, if (tur == FILM) "film" else "dizi")) { YuvarlakDugme(Icons.Outlined.Casino, "Ne izlesem?", 46) { Merkez.havuz.execute { val a = Merkez.kat.getir(tur, grup.takeIf { it != TUMU && it != FAVORI }, 3, adet = 400).filter { Merkez.son(it.anahtar) == null }; val x = a.take((a.size / 2).coerceAtLeast(20)).randomOrNull(); Merkez.ana.post { if (x != null) git(Detay(x)) else Merkez.ileti("Seçecek bir şey bulunamadı") } } }; Dugme(siralar.first { it.first == sirala }.second, Icons.Outlined.Sort) { Menu.ac("Sırala", siralar.map { (k, a) -> Sec(a, secili = k == sirala) { sirala = k } }) } } }
    val icerik: @Composable (Modifier) -> Unit = { m -> if (l != null && liste.isEmpty()) Box(m) { Bos(if (tur == FILM) Icons.Outlined.Movie else Icons.Outlined.VideoLibrary, "Burada içerik yok", if (grup == FAVORI) "Uzun basıp favorilere ekleyebilirsin." else "Listende ${if (tur == FILM) "film" else "dizi"} bulunmuyor.") } else
        LazyVerticalGrid(GridCells.Adaptive(if (TV) 126.dp else 106.dp), m, contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, ALT_BOSLUK), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { izgaraOgeleri(liste, key = { _, o -> o.anahtar }) { i, o -> if (i == liste.size - 20 && liste.size >= adet) SideEffect { adet += 300 }; Afis(o, null, "f" + o.anahtar, uzun = { ogeMenu(o, git) }) { git(Detay(o)) } } } }
    if (genis()) Row(Modifier.fillMaxSize()) { GrupSutunu(tur, adlar, grup, git) { grup = it }; Column(Modifier.weight(1f)) { basi(); icerik(Modifier.weight(1f).fillMaxWidth()) } }
    else Column(Modifier.fillMaxSize()) { basi(); GrupSeridi(tur, adlar, grup, git) { grup = it }; icerik(Modifier.weight(1f).fillMaxWidth()) }
}

// ---------- Film / dizi ayrıntısı ----------
@Composable
fun DetaySayfa(o0: Oge, git: (Ekran) -> Unit, geri: () -> Unit) {
    val s = Merkez.surum; val o = o0; var yuk by remember { mutableStateOf(true) }; var ay by remember { mutableStateOf(Ayrinti()) }; var bol by remember { mutableStateOf<List<Oge>>(emptyList()) }; var benzer by remember { mutableStateOf<List<Oge>>(emptyList()) }
    LaunchedEffect(o.anahtar) { withContext(Dispatchers.IO) { bol = if (o.tur == DIZI) Merkez.kat.bolumler(o.anahtar) else emptyList(); benzer = runCatching { Merkez.kat.benzer(o) }.getOrDefault(emptyList()); ay = runCatching { Merkez.ayrinti(o) }.getOrDefault(Ayrinti()); if (o.tur == DIZI) bol = Merkez.kat.bolumler(o.anahtar); yuk = false } }
    val sonlar = remember(s, bol) { bol.mapNotNull { b -> Merkez.son(b.anahtar)?.let { b.anahtar to it } }.toMap() }
    val siradaki = remember(sonlar, bol) { val e = sonlar.maxByOrNull { it.value.zaman }; if (e == null) bol.firstOrNull() else { val i = bol.indexOfFirst { it.anahtar == e.key }; if (e.value.bitti) bol.getOrNull(i + 1) ?: bol[i] else bol[i] } }
    val sezonlar = bol.map { it.sezon }.distinct(); var sezon by rememberSaveable { mutableIntStateOf(-1) }; val sz = if (sezon in sezonlar) sezon else siradaki?.sezon ?: 1
    val son = remember(s) { Merkez.son(o.anahtar)?.takeIf { !it.bitti && it.konum > 15_000 } }; val g = genis()
    Box(Modifier.fillMaxSize()) {
        val arka = ay.arka.ifEmpty { ay.afis.ifEmpty { o.logo } }
        Box(Modifier.fillMaxWidth().fillMaxHeight(if (g) 0.85f else 0.45f)) { if (arka.startsWith("http")) AsyncImage(arka, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (g) 0.45f else 0.8f)
            val z = if (Renk.koyu) Color(0xFF0E1325) else Color(0xFFEDF1FC); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(z.copy(alpha = 0.15f), z.copy(alpha = 0.6f), z)))) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK)) {
            item { Box(Modifier.statusBarsPadding().padding(16.dp)) { YuvarlakDugme(Icons.Outlined.ArrowBackIosNew, "Geri", 44, zemin = Renk.panel.copy(alpha = 0.7f), tik = geri) } }
            item { Row(Modifier.padding(start = 20.dp, end = 20.dp, top = if (g) 6.dp else 70.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.width(if (g) 170.dp else 112.dp).aspectRatio(0.68f).clip(RoundedCornerShape(20.dp)).background(Renk.dolu.copy(alpha = 0.4f))) { AsyncImage(ay.afis.ifEmpty { o.logo }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Spacer(Modifier.width(18.dp)); Column(Modifier.weight(1f)) { Yazi1(Merkez.ad(o), if (g) 34.sp else 25.sp, kalin = FontWeight.Bold, satir = 3, sira = if (g) 40.sp else 30.sp); Spacer(Modifier.height(6.dp))
                    Yazi1(listOf(ay.yil.ifEmpty { o.yil }, ay.sure, ay.turu, if (sezonlar.isNotEmpty()) "${sezonlar.size} sezon" else "").filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { o.grup }, 14.sp, Renk.soluk, satir = 2)
                    val pn = ay.puan.ifEmpty { o.puan }.toFloatOrNull() ?: 0f; if (pn > 0) Yazi1("★ %.1f".format(Metin.TR, pn), 15.sp, if (Renk.koyu) Renk.sari else Color(0xFF9A6A00), FontWeight.Bold, Modifier.padding(top = 4.dp)) } } }
            item { FlowRow(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (o.tur == FILM) { Dugme(if (son != null) "Devam et · ${sureYazi(son.konum)}" else "Oynat", Icons.Outlined.PlayArrow, true, ilk = true) { Motor.oynat(o, listOf(o)) }; if (son != null) Dugme("Baştan", Icons.Outlined.Replay) { Motor.oynat(o, listOf(o), 0) } }
                else if (siradaki != null) Dugme(if (sonlar.isEmpty()) "Oynat" else "${siradaki.sezon}. sezon ${siradaki.bolum}. bölüm", Icons.Outlined.PlayArrow, true, ilk = true) { Motor.oynat(siradaki, bol) }
                val f = remember(s) { Merkez.favori(o) }; Dugme(if (f) "Listemde" else "Listeme ekle", if (f) Icons.Outlined.Check else Icons.Outlined.Add) { Merkez.favoriCevir(o) }
                if (o.tur == FILM) { val d = Indir.isler.firstOrNull { !it.kayit && it.oge.anahtar == o.anahtar }; Dugme(when (d?.durum) { 2 -> "İndirildi"; 0, 1 -> if (d.boy > 0) "%${d.inen * 100 / d.boy}" else "İndiriliyor"; else -> "İndir" }, Icons.Outlined.Download) { if (d != null && d.durum != 3) git(Kutuphane) else Indir.film(o) }
                    Ag.esler.filter { it.tv }.forEach { e -> Dugme("TV'de oynat", Icons.Outlined.Tv) { tvdeOynat(e, o, null); git(Kumanda) } } }
                if (ay.fragman.isNotEmpty()) Dugme("Fragman", Icons.Outlined.OndemandVideo) { val u = if (ay.fragman.startsWith("http")) ay.fragman else "https://www.youtube.com/watch?v=${ay.fragman}"; runCatching { Merkez.ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            } }
            if (ay.konu.isNotEmpty() || ay.oyuncular.isNotEmpty()) item { Column(Modifier.padding(horizontal = 20.dp).widthIn(max = 900.dp)) { if (ay.konu.isNotEmpty()) Yazi1(ay.konu, 15.sp, sira = 22.sp, satir = 9); if (ay.yonetmen.isNotEmpty()) Yazi1("Yönetmen: ${ay.yonetmen}", 14.sp, Renk.soluk, m = Modifier.padding(top = 10.dp)); if (ay.oyuncular.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ay.oyuncular.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8).forEach { k -> Cip(k, false) { git(Oyuncu(k)) } } } } }
            if (yuk && bol.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Renk.vurgu) } }
            if (o.tur == DIZI && !yuk && bol.isEmpty()) item { Yazi1("Bölümler alınamadı. İnterneti kontrol edip yeniden aç.", 15.sp, Renk.soluk, m = Modifier.padding(20.dp)) }
            if (sezonlar.size > 1) item { LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(sezonlar) { x -> Cip("$x. sezon", x == sz) { sezon = x } } } } else if (bol.isNotEmpty()) item { Baslik("Bölümler") }
            items(bol.filter { it.sezon == sz }, key = { it.anahtar }) { b -> val x = sonlar[b.anahtar]
                Kutu(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), RoundedCornerShape(18.dp), Renk.cam, "b" + b.anahtar, buyume = 1.01f, uzun = { ogeMenu(b, git) }, tik = { Motor.oynat(b, bol) }) { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(104.dp, 60.dp).clip(RoundedCornerShape(12.dp)).background(Renk.dolu.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) { if (b.logo.startsWith("http")) AsyncImage(b.logo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Icon(Icons.Outlined.PlayArrow, null, Modifier.size(30.dp), tint = Color.White) }
                    Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi1("${b.bolum}. bölüm", 13.sp, Renk.vurgu, FontWeight.SemiBold); Yazi1(b.ad, 15.sp, satir = 2); if (x != null) Cubuk(if (x.bitti) 1f else x.oran, Modifier.fillMaxWidth(0.8f).padding(top = 6.dp)) }
                    if (x?.bitti == true) Icon(Icons.Outlined.CheckCircle, "İzlendi", Modifier.size(22.dp), tint = Renk.canliYesil)
                    if (Indir.dosyasi(b) != null) Icon(Icons.Outlined.DownloadDone, "İndirildi", Modifier.size(22.dp), tint = Renk.soluk) else if (!TV) YuvarlakDugme(Icons.Outlined.Download, "İndir", 40, zemin = Color.Transparent) { Indir.film(b) }
                } } }
            if (benzer.isNotEmpty()) { item { Baslik("Benzerleri") }; item { AfisSeridi(benzer, "bz", git) } }
        }
    }
}

// ---------- Yayın akışı ----------
fun programMenu(o: Oge, p: Program, liste: List<Oge>) { val t = System.currentTimeMillis()
    Menu.ac(p.ad, buildList {
        if (p.bas <= t && p.bit > t) { add(Sec("Şimdi izle", Icons.Outlined.PlayArrow) { Motor.oynat(o, liste) }); if (o.arsiv > 0) add(Sec("Baştan izle", Icons.Outlined.Replay) { Motor.oynat(o, liste, p = p) }) }
        if (Merkez.arsivde(o, p)) add(Sec("Geçmişten izle", Icons.Outlined.History) { Motor.oynat(o, liste, p = p) })
        if (p.bas > t) { val h = Merkez.hatirli(o, p); add(Sec(if (h) "Hatırlatmayı kaldır" else "Başlamadan hatırlat", if (h) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive, alt = if (h) null else "5 dakika önce haber verir") { Merkez.hatirCevir(o, p); if (!h) Merkez.ileti("Hatırlatılacak: ${p.ad}") }) }
        if (p.bit > t) add(Sec("Kaydet", Icons.Outlined.FiberManualRecord, alt = "${saat(p.bas)} – ${saat(p.bit)}") { Indir.kaydet(o, p.ad, p.bas, p.bit + 120_000) })
        if (p.ad.isNotBlank()) { val k = Indir.kuralVar(o, p.ad); add(Sec(if (k) "Dizi kaydını kaldır" else "Her yayınlandığında kaydet", Icons.Outlined.VideoCall, alt = if (k) null else "Bu cihaz o saatte açık olmalı") { Indir.kuralCevir(o, p.ad) }) }
        if (p.bas > t || isEmpty()) add(Sec("Kanalı aç", Icons.Outlined.LiveTv) { Motor.oynat(o, liste) })
    }, "${Merkez.ad(o)} · ${gun(p.bas)} ${saat(p.bas)} – ${saat(p.bit)}" + if (p.acik.isNotEmpty()) "\n${p.acik}" else "") }

@Composable
fun AkisSayfa(o: Oge, geri: () -> Unit) {
    val t = simdi(); val s = Merkez.surum; val l by oku<List<Program>?>(null, o.anahtar) { val b = System.currentTimeMillis() - o.arsiv.coerceIn(0, 7) * 86_400_000L; Merkez.akis(o, b, System.currentTimeMillis() + 7 * 86_400_000L, true) }
    val st = rememberLazyListState(); LaunchedEffect(l) { val i = l?.indexOfFirst { it.bit > t } ?: -1; if (i > 0) st.scrollToItem(i) }
    Column(Modifier.fillMaxSize()) { SayfaBasi(Merkez.ad(o), if (o.arsiv > 0) "Son ${o.arsiv} gün geriye dönük izlenir" else o.grup, geri) { Dugme("İzle", Icons.Outlined.PlayArrow, true, ilk = true) { Motor.oynat(o) } }
        if (l?.isEmpty() == true) Bos(Icons.Outlined.CalendarViewDay, "Yayın akışı yok", "Sağlayıcın bu kanal için bilgi vermiyor.")
        LazyColumn(Modifier.fillMaxSize(), st, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, ALT_BOSLUK), verticalArrangement = Arrangement.spacedBy(6.dp)) { itemsIndexed(l.orEmpty()) { i, p -> val simdiki = p.bas <= t && p.bit > t
            if (i == 0 || gun(l!![i - 1].bas) != gun(p.bas)) Yazi1(gun(p.bas), 17.sp, kalin = FontWeight.Bold, m = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 6.dp))
            Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), if (simdiki) Renk.dolu.copy(alpha = 0.35f) else Renk.cam, buyume = 1.01f, tik = { programMenu(o, p, listOf(o)) }) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Yazi1(saat(p.bas), 15.sp, Renk.vurgu, FontWeight.Bold, Modifier.width(56.dp)); Column(Modifier.weight(1f)) { Yazi1(p.ad, 16.sp, if (p.bit < t && !Merkez.arsivde(o, p)) Renk.soluk else Renk.yazi, FontWeight.Medium, satir = 2); if (p.acik.isNotEmpty()) Yazi1(p.acik, 13.sp, Renk.soluk, satir = 2) }
                if (Merkez.arsivde(o, p)) Icon(Icons.Outlined.History, "Geçmişten izlenir", Modifier.size(22.dp), tint = Renk.soluk); if (s >= 0 && Merkez.hatirli(o, p)) Icon(Icons.Outlined.NotificationsActive, "Hatırlatma var", Modifier.size(22.dp), tint = Renk.sari) } } } }
    }
}

/** Kanallar satır satır, saatler yan yana. */
@Composable
fun RehberSayfa(git: (Ekran) -> Unit, geri: (() -> Unit)?) {
    val ks = Merkez.katSurum; val s = Merkez.surum; val g by oku(emptyList<Pair<String, Int>>(), ks) { Merkez.kat.gruplar(CANLI) }; val t = simdi()
    var grup by rememberSaveable { mutableStateOf("") }; val fav = remember(s) { Merkez.favoriler(CANLI) }; val gr = grup.ifEmpty { if (fav.isNotEmpty()) FAVORI else g.firstOrNull()?.first ?: TUMU }; var gunF by rememberSaveable { mutableIntStateOf(0) }
    val l by oku(emptyList<Oge>(), gr, ks, if (gr == FAVORI) s else 0) { when (gr) { FAVORI -> Merkez.favoriler(CANLI); TUMU -> Merkez.kat.getir(CANLI, null, adet = 500); else -> Merkez.kat.getir(CANLI, gr, adet = 500) } }
    val bas = remember(gunF) { val y = System.currentTimeMillis() - 3_600_000; if (gunF == 0) y - y % 1_800_000 else java.time.LocalDate.now().plusDays(gunF.toLong()).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 6 * 3_600_000 }; val bit = bas + 18 * 3_600_000L
    val prog by oku(emptyMap<String, List<Program>>(), l, bas, ks) { Merkez.kat.akislar(l.map { it.epg }, bas, bit) }
    val dk = if (TV) 5f else 4f; val kay = rememberScrollState(); val yog = LocalDensity.current; val kanalEn = if (TV) 190.dp else 92.dp
    LaunchedEffect(gunF) { kay.scrollTo(if (gunF == 0) with(yog) { (40 * dk).dp.roundToPx() } else 0) }
    Column(Modifier.fillMaxSize()) {
        SayfaBasi("Yayın akışı", gun(bas + 3_600_000), geri) { Dugme(gun(bas + 3_600_000), Icons.Outlined.CalendarMonth) { Menu.ac("Gün", (-3..4).map { d -> val m = System.currentTimeMillis() + d * 86_400_000L; Sec(gun(m), secili = d == gunF) { gunF = d } }) } }
        GrupSeridi(CANLI, (if (fav.isNotEmpty()) listOf(FAVORI to fav.size) else emptyList()) + g, gr, git) { grup = it }
        Row { Spacer(Modifier.width(kanalEn)); Row(Modifier.horizontalScroll(kay, !TV)) { repeat(36) { i -> Yazi1(saat(bas + i * 1_800_000L), 13.sp, Renk.soluk, FontWeight.SemiBold, Modifier.width((30 * dk).dp).padding(start = 6.dp, bottom = 6.dp)) } } }
        if (l.isNotEmpty() && l.none { it.epg in prog }) Bos(Icons.Outlined.CalendarViewWeek, "Bu grupta yayın akışı yok", "Ayarlar'dan listene bir yayın akışı (XMLTV) adresi ekleyebilirsin.")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK), verticalArrangement = Arrangement.spacedBy(6.dp)) { items(l, key = { it.anahtar }) { o -> Row(Modifier.height(66.dp)) {
            Kutu(Modifier.width(kanalEn).fillMaxHeight().padding(start = 10.dp, end = 6.dp), RoundedCornerShape(16.dp), Renk.cam, "r" + o.anahtar, buyume = 1.02f, uzun = { ogeMenu(o, git) }, tik = { Motor.oynat(o, l) }) { Row(Modifier.fillMaxSize().padding(6.dp), verticalAlignment = Alignment.CenterVertically) { Logo(o, Modifier.width(if (TV) 60.dp else 64.dp).fillMaxHeight(), 10.dp); if (TV) Yazi1(Merkez.ad(o), 14.sp, m = Modifier.padding(start = 8.dp), satir = 2) } }
            Row(Modifier.horizontalScroll(kay)) { Box(Modifier.width((18 * 60 * dk).dp).fillMaxHeight()) {
                prog[o.epg].orEmpty().forEach { p -> val x = ((maxOf(p.bas, bas) - bas) / 60_000f * dk).dp; val w = ((minOf(p.bit, bit) - maxOf(p.bas, bas)) / 60_000f * dk).dp; if (w > 6.dp) Kutu(Modifier.offset(x = x).width(w).fillMaxHeight().padding(end = 4.dp), RoundedCornerShape(14.dp), if (p.bas <= t && p.bit > t) Renk.dolu.copy(alpha = if (Renk.koyu) 0.45f else 0.22f) else Renk.cam, buyume = 1f, tik = { programMenu(o, p, l) }) { Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { if (s >= 0 && Merkez.hatirli(o, p)) Icon(Icons.Outlined.NotificationsActive, "Hatırlatma var", Modifier.padding(end = 4.dp).size(15.dp), tint = Renk.sari); Yazi1(p.ad, 14.sp, if (p.bit < t && o.arsiv == 0) Renk.soluk else Renk.yazi, FontWeight.Medium, satir = 1) }; Yazi1("${saat(p.bas)} – ${saat(p.bit)}", 12.sp, Renk.soluk, satir = 1) } } }
                if (t in bas..bit) Box(Modifier.offset(x = ((t - bas) / 60_000f * dk).dp).width(2.dp).fillMaxHeight().background(Renk.kirmizi)) } }
        } } }
    }
}

// ---------- Arama ----------
@Composable
fun AraSayfa(git: (Ekran) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }; val ks = Merkez.katSurum; val t = simdi(); val g = rememberSaveable { mutableStateOf("") }
    val ses = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { q = it } }
    data class Sonuc(val k: List<Oge> = emptyList(), val f: List<Oge> = emptyList(), val d: List<Oge> = emptyList(), val p: List<Pair<Program, Oge>> = emptyList(), val q: String = "")
    val r by oku(Sonuc(), q, ks) { kotlinx.coroutines.delay(180); if (Metin.ara(q).length < 2) Sonuc() else Sonuc(Merkez.kat.ara(q, CANLI, 40), Merkez.kat.ara(q, FILM), Merkez.kat.ara(q, DIZI), Merkez.kat.progAra(q), q) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK)) {
        item { SayfaBasi("Ara"); Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Alan("Kanal, film, dizi ya da program", q, Modifier.weight(1f)) { q = it }; Spacer(Modifier.width(10.dp)); YuvarlakDugme(Icons.Outlined.Mic, "Sesle ara", 52) { runCatching { ses.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Ne izlemek istersin?")) }.onFailure { Merkez.ileti("Bu cihazda sesle yazma yok") } } } }
        val gecmis = Merkez.ayar("aramalar").split('\n').filter { it.isNotBlank() }
        if (q.isEmpty() && gecmis.isNotEmpty()) item { FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { gecmis.forEach { a -> Cip(a, false) { q = a } } } }
        fun tut() { if (r.q.isNotBlank()) Merkez.ayarYaz("aramalar", (listOf(r.q.trim()) + gecmis.filter { !it.equals(r.q.trim(), true) }).take(8).joinToString("\n")) }
        if (r.q.isNotEmpty() && r.k.isEmpty() && r.f.isEmpty() && r.d.isEmpty() && r.p.isEmpty()) item { Bos(Icons.Outlined.SearchOff, "Sonuç yok", "\"${r.q}\" için bir şey bulunamadı.") }
        if (r.k.isNotEmpty()) { item { Baslik("Kanallar") }; item { Serit(r.k.size) { i -> KanalKarti(r.k[i], null, t, "ak", false, git) { tut(); Motor.oynat(r.k[i], r.k) } } } }
        if (r.f.isNotEmpty()) { item { Baslik("Filmler") }; item { Serit(r.f.size) { i -> Afis(r.f[i], 116.dp, "af" + r.f[i].anahtar, uzun = { ogeMenu(r.f[i], git) }) { tut(); git(Detay(r.f[i])) } } } }
        if (r.d.isNotEmpty()) { item { Baslik("Diziler") }; item { Serit(r.d.size) { i -> Afis(r.d[i], 116.dp, "ad" + r.d[i].anahtar, uzun = { ogeMenu(r.d[i], git) }) { tut(); git(Detay(r.d[i])) } } } }
        if (r.p.isNotEmpty()) { item { Baslik("Yayın akışında") }; items(r.p) { (p, o) -> Kutu(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), zemin = Renk.cam, buyume = 1.01f, tik = { tut(); programMenu(o, p, listOf(o)) }) { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) { Logo(o, Modifier.size(60.dp, 44.dp)); Spacer(Modifier.width(12.dp)); Column { Yazi1(p.ad, 16.sp, kalin = FontWeight.Medium, satir = 1); Yazi1("${Merkez.ad(o)} · ${gun(p.bas)} ${saat(p.bas)}", 13.sp, Renk.soluk, satir = 1) } } } } }
    }
}

// ---------- Kitaplık: indirilenler, kayıtlar, hatırlatmalar, geçmiş ----------
@Composable
fun KutuphaneSayfa(git: (Ekran) -> Unit, geri: (() -> Unit)?) {
    var sek by rememberSaveable { mutableIntStateOf(0) }; val s = Merkez.surum; val isler = Indir.isler
    Column(Modifier.fillMaxSize()) { SayfaBasi("Kitaplığım", geri = geri); Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("İndirilenler", "Kayıtlar", "Hatırlatmalar", "Geçmiş").forEachIndexed { i, a -> Cip(a, i == sek, ilk = i == 0) { sek = i } } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, ALT_BOSLUK), verticalArrangement = Arrangement.spacedBy(8.dp)) { when (sek) {
            0, 1 -> { val l = isler.filter { it.kayit == (sek == 1) }.reversed(); if (l.isEmpty() && (sek == 0 || Indir.kurallar.isEmpty())) item { Bos(if (sek == 0) Icons.Outlined.Download else Icons.Outlined.FiberManualRecord, if (sek == 0) "İndirilen yok" else "Kayıt yok", if (sek == 0) "Film ya da bölüm sayfasındaki İndir düğmesiyle internetsiz izleyebilirsin." else "Yayın akışında bir programı seçip Kaydet de; saati gelince kendiliğinden kaydeder.") }
                if (sek == 1) items(Indir.kurallar) { k -> Satir0(k.oge, k.ad, "Her yayınlandığında · ${Merkez.ad(k.oge)}", null, null) { Menu.ac(k.ad, listOf(Sec("Dizi kaydını kaldır", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Indir.kuralCevir(k.oge, k.ad) })) } }
                items(l, key = { it.id }) { x -> val mb = android.text.format.Formatter.formatShortFileSize(Merkez.ctx, x.inen)
                    val menu = { Menu.ac(x.ad, buildList { if (x.durum == 2 || (x.durum == 3 && x.kayit && x.inen > 0)) add(Sec("Oynat", Icons.Outlined.PlayArrow) { dosyaOynat(x) }); if (x.durum == 1) add(Sec("Durdur", Icons.Outlined.StopCircle) { Indir.durdur(x) }); if (x.durum == 3 && !x.kayit) add(Sec("Sürdür", Icons.Outlined.Refresh) { Indir.tekrar(x) }); add(Sec(if (x.durum == 4) "Planı iptal et" else "Sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Indir.sil(x) }) }) }
                    Satir0(x.oge, x.ad, when (x.durum) { 0 -> "Sırada"; 1 -> (if (x.kayit) "Kaydediliyor · " else "İndiriliyor · ") + mb + if (x.boy > 0) " · %${x.inen * 100 / x.boy}" else ""; 2 -> mb; 4 -> "Planlı · ${gun(x.bas)} ${saat(x.bas)}"; else -> x.not.ifEmpty { "Yarım kaldı" } }, if (x.durum == 1 && x.boy > 0) x.inen.toFloat() / x.boy else null, menu) { if (x.durum == 2) dosyaOynat(x) else menu() } } }
            2 -> { val l = Merkez.hatirlar().filter { it.p.bit > System.currentTimeMillis() }; if (l.isEmpty()) item { Bos(Icons.Outlined.NotificationsActive, "Hatırlatma yok", "Yayın akışında bir programı seçip \"Başlamadan hatırlat\" de.") }; items(l) { h -> Satir0(h.oge, h.p.ad, "${Merkez.ad(h.oge)} · ${gun(h.p.bas)} ${saat(h.p.bas)}", null, null) { programMenu(h.oge, h.p, listOf(h.oge)) } } }
            else -> { val l = Merkez.sonlar(); if (l.isEmpty()) item { Bos(Icons.Outlined.History, "Geçmiş boş", "İzlediklerin burada görünür.") } else item { Merkez.aylikOzet()?.let { z -> Cam(Modifier.fillMaxWidth()) { Yazi1(z, 15.sp, kalin = FontWeight.Medium, sira = 22.sp) }; Spacer(Modifier.height(10.dp)) }; Dugme("Geçmişi sil", Icons.Outlined.DeleteOutline) { Menu.ac("İzleme geçmişi silinsin mi?", listOf(Sec("Sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Merkez.gecmisiSil() }, Sec("Vazgeç") {}), "Bağlı cihazlardan da silinir.") } }; items(l) { x -> Satir0(x.oge, Merkez.ad(x.oge), if (x.oge.tur == CANLI) x.oge.grup else if (x.bitti) "İzlendi" else sureYazi(x.konum) + " / " + sureYazi(x.sure), if (x.sure > 0) x.oran else null, { ogeMenu(x.oge, git) }) { if (x.oge.tur == FILM) git(Detay(x.oge)) else Motor.oynat(x.oge) } } }
        } }
    }
}
fun dosyaOynat(x: Is) { if (!x.dosya.exists()) { Merkez.ileti("Dosya bulunamadı"); return }; Motor.oynat(if (x.kayit) Oge("kayit:" + x.id, x.oge.kaynak, FILM, x.ad, x.oge.logo, x.oge.grup, Uri.fromFile(x.dosya).toString()) else x.oge, listOf()) }
@Composable
fun Satir0(o: Oge, ad: String, alt: String, oran: Float?, uzun: (() -> Unit)?, tik: () -> Unit) = Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), Renk.cam, buyume = 1.01f, uzun = uzun, tik = tik) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Logo(o, Modifier.size(66.dp, 50.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi1(ad, 16.sp, kalin = FontWeight.SemiBold, satir = 2); Yazi1(alt, 13.sp, Renk.soluk, satir = 1); if (oran != null) Cubuk(oran, Modifier.fillMaxWidth().padding(top = 6.dp)) } } }
