package com.barslan.maclar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import android.content.Intent
import android.net.Uri

@Composable
fun MacEkrani(s: Sayfa.MacS, geri: () -> Unit) {
    val r = R_; val c = LocalContext.current; val yasam = LocalLifecycleOwner.current; val simdi = simdiki(10_000)
    var d by remember { mutableStateOf<Detay?>(null) }; var hata by remember { mutableStateOf(false) }; var tur by remember { mutableIntStateOf(0) }
    var ozet by remember { mutableStateOf("") }; var sekme by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tur) { yasam.repeatOnLifecycle(Lifecycle.State.STARTED) {
        var ilk = true
        while (true) {
            try { d = (if ((s.ilk?.lig?.id ?: 0) < 0) Depo.io { Tff.detay(s.id, d?.mac ?: s.ilk) } else Depo.detay(s.id, s.ev, s.dep, if (ilk) 20_000 else 0)) ?: d; hata = d == null } catch (e: CancellationException) { throw e } catch (e: Exception) { hata = d == null }
            ilk = false; val m = d?.mac; val t = System.currentTimeMillis()
            delay(if (m == null) 15_000 else if (m.canli || (m.baslamadi && t > m.ts - 300_000 && t < m.ts + 5_400_000)) 20_000 else if (m.bitti) 600_000 else 120_000)
        }
    } }
    val bitti = d?.mac?.bitti == true
    LaunchedEffect(bitti) { if (bitti && (s.ilk?.lig?.id ?: 0) >= 0) ozet = Depo.ozetYolu(s.id) }
    // Ayrıntıda takımın lig sıralaması için sayfa adı yoksa listeden gelen lig kullanılır
    val m = d?.mac?.let { if (it.lig?.slug.isNullOrEmpty() && s.ilk?.lig != null) it.copy(lig = s.ilk.lig) else it } ?: s.ilk
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
        item { UstCubuk(m?.lig?.ad ?: "Maç", geri) { if (m?.lig?.slug?.isNotEmpty() == true) Dugme(Ik.LIG) { Yol.lig(m.lig!!) } } }
        if (m == null) { item { if (hata) Bos("Maç alınamadı.", dugme = "Tekrar dene") { tur++ } else Bekle() }; return@LazyColumn }
        item { Afis(m, d, simdi) }
        val sek = listOf("Olaylar", "Kadro", "İstatistik", "Puan", "Bilgi")
        item { Sekmeler(sek, sekme, Modifier.padding(vertical = 12.dp)) { sekme = it } }
        val x = d; if (x == null) { item { if (hata) Bos("Ayrıntı alınamadı.", dugme = "Tekrar dene") { tur++ } else Bekle() }; return@LazyColumn }
        when (sekme) {
            0 -> {
                if (ozet.isNotEmpty()) item { Row(Modifier.padding(bottom = 12.dp).fillMaxWidth().kart(r, 18.dp).clickable { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE + ozet))) } }.padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) { Ikon(Ik.VIDEO, r.vurgu); Spacer(Modifier.width(10.dp)); Yazi("Maç özetini izle", Modifier.weight(1f), kalin = FontWeight.SemiBold); Yazi("beIN Sports", renk = r.soluk, boy = 12.sp) } }
                if (x.olaylar.isEmpty()) { if (m.baslamadi) item { MacOncesi(m, simdi) } else item { Bos("Bu maç için olay bilgisi yok.") } } else item { Olaylar(x) }
            }
            1 -> if (x.ev.oyuncular.isEmpty() && x.dep.oyuncular.isEmpty()) item { Bos(if (m.baslamadi) "Kadrolar maça yaklaşık bir saat kala açıklanır." else "Bu maç için kadro yok.") } else { if ((x.ev.oyuncular + x.dep.oyuncular).any { it.yer > 0 }) item { Saha(x) } else item { Listeler(x, true) }; item { Listeler(x, false) } }
            2 -> if (x.ista.isEmpty()) item { if (m.baslamadi) Bos("İstatistikler maç başlayınca gelir.") else EkIstatistik(m) } else item { IstaKarti(x.ista) }
            3 -> if (m.lig == null || m.lig.slug.isEmpty()) item { Bos("Bu lig için puan durumu yok.") } else if (m.lig.id < 0) item { val p = m.lig.slug.split(":"); Goster(yukle(m.lig.slug) { Depo.io { Tff.sayfa(TFF_LIGLER.first { it.sayfa == p[1].toInt() }, p[2].toInt(), 0, 300_000) } }) { PuanTablosu(it.puan, setOf(m.ev.id, m.dep.id), false) } } else item { Goster(yukle(m.lig.slug) { Depo.lig(m.lig.slug) }) { b -> if (b == null || b.genel.isEmpty()) Bos("Bu kupada puan tablosu yok.") else PuanTablosu(b.genel, setOf(m.ev.id, m.dep.id), false) } }
            4 -> item { Bilgi(x) }
        }
    }
}

@Composable
private fun Afis(m: Mac, d: Detay?, simdi: Long) {
    val r = R_; val ak = Color.White; val soluk = Color(0xCCFFFFFF)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(r.afis).padding(vertical = 18.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (m.hafta > 0) Yazi("${m.hafta}. hafta", Modifier.padding(bottom = 10.dp), soluk, 13.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            @Composable fun RowScope.takim(t: Takim) = Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { Yol.takim(t) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { Logo(t, 58.dp) }
                Yazi(t.ad, Modifier.padding(top = 8.dp), ak, 15.sp, FontWeight.Bold, TextAlign.Center, 2)
            }
            takim(m.ev)
            Column(Modifier.widthIn(min = 112.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (m.skorlu) Yazi("${m.skorEv}-${m.skorDep}", renk = ak, boy = 46.sp, kalin = FontWeight.Black) else Yazi(if (m.saatsiz) "Saat ?" else saat(m.ts), Modifier.padding(vertical = 8.dp), ak, 34.sp, FontWeight.ExtraBold)
                if (d?.penEv != null) Yazi("pen. ${d.penEv}-${d.penDep}", renk = soluk, boy = 13.sp, kalin = FontWeight.SemiBold)
                if (m.canli) Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(if (r.koyu) r.vurgu else Color(0xFFE30B2C)).padding(10.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { val y = if (r.koyu) r.vurguUstu else ak; Nokta(y, 6.dp); Spacer(Modifier.width(6.dp)); Yazi(if (m.durum == "halfTime") "Devre arası" else dakikaYazi(m, simdi), renk = y, boy = 13.sp, kalin = FontWeight.Bold) }
                else Yazi(when { m.durum == "decided" -> "Hükmen"; m.bitti -> if (d?.bitis == "ExtraTime") "Uzatmada bitti" else "Maç bitti"; m.durum == "postponed" -> "Ertelendi"; m.durum == "canceled" -> "İptal"; else -> gunYazi(m.ts, simdi) }, Modifier.padding(top = 2.dp), soluk, 13.sp, FontWeight.SemiBold)
                if (m.skorlu && m.iyEv != null && m.iyDep != null && m.durum != "firstHalf") Yazi("İY ${m.iyEv}-${m.iyDep}", Modifier.padding(top = 2.dp), soluk, 12.sp)
            }
            takim(m.dep)
        }
        GolSatiri(d, soluk)
        val alt = listOf(if (m.skorlu) bic(m.ts, "d MMMM HH:mm") else "", d?.stat.orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  ")
        if (alt.isNotEmpty()) Yazi(alt, Modifier.padding(top = 12.dp), Color(0xB3FFFFFF), 12.sp)
    }
}

/** Golleri atanlar, iki yanda. */
@Composable
fun GolSatiri(d: Detay?, soluk: Color) {
    val goller = d?.olaylar.orEmpty().filter { it.tur == Tur.GOL || it.tur == Tur.PENALTI || it.tur == Tur.KENDI }
    if (goller.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp)) { for (ev in listOf(true, false)) Column(Modifier.weight(1f), horizontalAlignment = if (ev) Alignment.End else Alignment.Start) {
        goller.filter { it.ev == ev }.groupBy { it.kisi?.id to it.tur }.values.forEach { g -> Yazi(soyad(g[0].kisi?.ad.orEmpty()) + " " + g.joinToString(", ") { "${it.dk}'" } + when (g[0].tur) { Tur.PENALTI -> " (P)"; Tur.KENDI -> " (KK)"; else -> "" }, Modifier.padding(horizontal = 9.dp, vertical = 1.dp), soluk, 12.sp, satir = 2, hiza = if (ev) TextAlign.End else TextAlign.Start) } } }
}

@Composable
private fun MacOncesi(m: Mac, simdi: Long) {
    val r = R_; val k = m.ts - simdi
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (m.durum == "preMatch" && !m.saatsiz && k > 0) Column(Modifier.fillMaxWidth().kart(r).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Yazi("Maça kalan", renk = r.soluk, boy = 13.sp); val g = k / 86_400_000; val s = k / 3_600_000 % 24; val dk = k / 60_000 % 60
            Yazi(if (g > 0) "$g gün $s saat" else if (s > 0) "$s saat $dk dakika" else "$dk dakika", boy = 24.sp, kalin = FontWeight.ExtraBold)
        }
        if (m.lig?.slug?.isNotEmpty() == true && m.lig.id > 0) Goster(yukle(m.lig.slug) { Depo.lig(m.lig.slug) }) { b ->
            val l = listOf(m.ev, m.dep).mapNotNull { t -> b?.genel?.firstOrNull { it.takim.id == t.id } }
            if (l.size == 2) Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi("Son maçları", Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold)
                l.forEach { x -> Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Logo(x.takim, 28.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Yazi(x.takim.ad, kalin = FontWeight.SemiBold); Yazi("${x.sira}. sıra, ${x.p} puan", renk = r.soluk, boy = 12.sp) }; FormCizgisi(x.form, 22) } } }
        }
    }
}

@Composable
fun FormCizgisi(l: List<Form>, boy: Int = 16) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { val r = R_
    l.takeLast(5).forEach { f -> Box(Modifier.size(boy.dp).clip(RoundedCornerShape((boy * .3f).dp)).background(when (f.harf) { "W" -> Color(0xFF1C9A55); "L" -> Color(0xFFD63A45); else -> if (r.koyu) Color(0xFF55616B) else Color(0xFF8A94A2) }), contentAlignment = Alignment.Center) { Yazi(when (f.harf) { "W" -> "G"; "L" -> "M"; else -> "B" }, renk = Color.White, boy = (boy * .55f).sp, kalin = FontWeight.Bold) } } }

/** Olayın küçük işareti: gol, kart, değişiklik, VAR. */
@Composable
fun Isaret(t: Tur, m: Modifier = Modifier) { val r = R_
    when (t) {
        Tur.GOL, Tur.PENALTI, Tur.SERI -> Ikon(Ik.TOP, r.yazi, 16.dp, m); Tur.KENDI -> Ikon(Ik.TOP, r.kirmizi, 16.dp, m); Tur.IPTAL -> Ikon(Ik.TOP, r.soluk, 16.dp, m)
        Tur.VAR -> Box(m.clip(RoundedCornerShape(5.dp)).background(r.kart2).padding(4.dp, 1.dp)) { Yazi("VAR", renk = r.soluk, boy = 9.sp, kalin = FontWeight.Bold) }
        Tur.DEGISIM -> Canvas(m.size(16.dp)) { val w = 1.9.dp.toPx(); val s = size.width / 16
            drawLine(r.yesil, Offset(5 * s, 14 * s), Offset(5 * s, 3 * s), w); drawLine(r.yesil, Offset(1.8f * s, 6 * s), Offset(5 * s, 2.6f * s), w); drawLine(r.yesil, Offset(8.2f * s, 6 * s), Offset(5 * s, 2.6f * s), w)
            drawLine(r.kirmizi, Offset(11 * s, 2 * s), Offset(11 * s, 13 * s), w); drawLine(r.kirmizi, Offset(7.8f * s, 10 * s), Offset(11 * s, 13.4f * s), w); drawLine(r.kirmizi, Offset(14.2f * s, 10 * s), Offset(11 * s, 13.4f * s), w) }
        else -> Canvas(m.size(16.dp)) { val k = CornerRadius(2.dp.toPx()); val e = Size(size.width * .6f, size.height * .84f)
            if (t == Tur.IKINCI_SARI) drawRoundRect(Color(0xFFFFC400), Offset(size.width * .06f, size.height * .04f), e, k)
            drawRoundRect(if (t == Tur.SARI) Color(0xFFFFC400) else Color(0xFFE5202E), Offset(size.width * if (t == Tur.IKINCI_SARI) .3f else .2f, size.height * if (t == Tur.IKINCI_SARI) .14f else .08f), e, k) }
    }
}

@Composable
private fun Olaylar(d: Detay) {
    val r = R_
    Column(Modifier.kart(r).padding(horizontal = 12.dp, vertical = 6.dp)) {
        val gr = d.olaylar.groupBy { it.devre }.toSortedMap(reverseOrder())
        gr.entries.forEachIndexed { i, (dv, l) ->
            if (i > 0) Cizgi()
            Yazi(listOf("İlk yarı", "İkinci yarı", "Uzatma 1. devre", "Uzatma 2. devre", "Seri penaltılar")[dv], Modifier.fillMaxWidth().padding(vertical = 9.dp), r.soluk, 12.sp, FontWeight.Bold, TextAlign.Center)
            l.reversed().forEach { o ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable fun RowScope.yan(var_: Boolean, ev: Boolean) = Box(Modifier.weight(1f), contentAlignment = if (ev) Alignment.CenterEnd else Alignment.CenterStart) { if (var_) {
                        val hiza = if (ev) TextAlign.End else TextAlign.Start
                        val metin: @Composable () -> Unit = { Column(horizontalAlignment = if (ev) Alignment.End else Alignment.Start) {
                            val gol = o.tur == Tur.GOL || o.tur == Tur.PENALTI || o.tur == Tur.KENDI
                            Yazi(o.kisi?.ad ?: if (o.tur == Tur.VAR) "VAR incelemesi" else "", Modifier.clickable(o.kisi?.slug?.isNotEmpty() == true) { o.kisi?.let(Yol::oyuncu) }, boy = 14.sp, kalin = if (gol) FontWeight.Bold else FontWeight.Medium, hiza = hiza, satir = 2)
                            val alt = when (o.tur) { Tur.GOL -> o.diger?.let { "Asist: ${it.ad}" }; Tur.PENALTI -> "Penaltı"; Tur.KENDI -> "Kendi kalesine"; Tur.IPTAL -> "Gol VAR ile iptal"; Tur.DEGISIM -> o.diger?.let { "Çıkan: ${it.ad}" }; Tur.VAR -> o.not; Tur.IKINCI_SARI -> "İkinci sarı"; Tur.SERI -> if (o.gordu) "Gol" else "Kaçırdı"; else -> null }
                            if (!alt.isNullOrEmpty()) Yazi(alt, renk = r.soluk, boy = 12.sp, hiza = hiza, satir = 2)
                        } }
                        val im = if (o.tur == Tur.SERI && !o.gordu) Tur.IPTAL else o.tur
                        Row(verticalAlignment = Alignment.CenterVertically) { if (ev) { Box(Modifier.weight(1f, false)) { metin() }; Spacer(Modifier.width(7.dp)); Isaret(im) } else { Isaret(im); Spacer(Modifier.width(7.dp)); Box(Modifier.weight(1f, false)) { metin() } } }
                    } }
                    yan(o.ev, true); Yazi(if (o.tur == Tur.SERI) "•" else "${o.dk}'", Modifier.width(44.dp), boy = 13.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); yan(!o.ev, false)
                }
            }
        }
    }
}

private class Iz(val gol: Int, val asist: Int, val kendi: Int, val sari: Boolean, val kirmizi: Boolean, val cikti: Int, val girdi: Int)
private fun izler(d: Detay, id: Int): Iz { val o = d.olaylar; return Iz(o.count { (it.tur == Tur.GOL || it.tur == Tur.PENALTI) && it.kisi?.id == id }, o.count { it.tur == Tur.GOL && it.diger?.id == id }, o.count { it.tur == Tur.KENDI && it.kisi?.id == id },
    o.any { it.tur == Tur.SARI && it.kisi?.id == id }, o.any { (it.tur == Tur.KIRMIZI || it.tur == Tur.IKINCI_SARI) && it.kisi?.id == id }, o.firstOrNull { it.tur == Tur.DEGISIM && it.diger?.id == id }?.dk ?: 0, o.firstOrNull { it.tur == Tur.DEGISIM && it.kisi?.id == id }?.dk ?: 0) }
private fun duzenYazi(s: String) = s.toList().joinToString("-")

@Composable
private fun Saha(d: Detay) {
    val r = R_; val cim = if (r.koyu) listOf(Color(0xFF14402C), Color(0xFF123726)) else listOf(Color(0xFF2E9E62), Color(0xFF2A9159))
    @Composable fun ust(t: Takim, z: Dizilis) = Row(Modifier.fillMaxWidth().padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Logo(t, 22.dp); Spacer(Modifier.width(8.dp)); Yazi(t.ad, Modifier.weight(1f), Color.White, 14.sp, FontWeight.Bold); Yazi(duzenYazi(z.duzen), renk = Color(0xDDFFFFFF), boy = 14.sp, kalin = FontWeight.SemiBold) }
    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(cim[1])) {
        ust(d.mac.ev, d.ev)
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) {
                val n = 12; val h = size.height / n; for (i in 0 until n) drawRect(cim[i % 2], Offset(0f, i * h), Size(size.width, h + 1))
                val c = Color(0x59FFFFFF); val k = Stroke(1.5.dp.toPx()); val p = 10.dp.toPx(); val w = size.width - 2 * p; val o = size.height / 2
                drawRect(c, Offset(p, 0f), Size(w, size.height), style = k); drawLine(c, Offset(p, o), Offset(p + w, o), 1.5.dp.toPx()); drawCircle(c, w * .14f, Offset(size.width / 2, o), style = k)
                for (a in 0..1) { val b1 = Size(w * .54f, size.height * .105f); val b2 = Size(w * .26f, size.height * .042f); for (b in listOf(b1, b2)) drawRect(c, Offset((size.width - b.width) / 2, if (a == 0) 0f else size.height - b.height), b, style = k) }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                val e = sahaSiralari(d.ev); val f = sahaSiralari(d.dep).reversed()
                // Ev sahibi yukarıdan aşağı, konuk aşağıdan yukarı hücum eder
                e.forEach { SahaSirasi(it, d) }; Spacer(Modifier.height(14.dp)); f.forEach { SahaSirasi(it.reversed(), d) }
            }
        }
        ust(d.mac.dep, d.dep)
    }
}
@Composable
private fun SahaSirasi(l: List<Oyuncu>, d: Detay) = Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
    l.forEach { o -> val z = remember(d, o) { izler(d, o.kisi.id) }
        Column(Modifier.weight(1f).clickable(o.kisi.slug.isNotEmpty()) { Yol.oyuncu(o.kisi) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(66.dp).height(46.dp), contentAlignment = Alignment.TopCenter) {
                Foto(o.foto, 44.dp, o.no, Color.White)
                Box(Modifier.align(Alignment.BottomStart).padding(start = 3.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xE6101418)).padding(4.dp, 0.dp)) { Yazi("${o.no}", renk = Color.White, boy = 10.sp, kalin = FontWeight.Bold) }
                Row(Modifier.align(Alignment.TopEnd)) { if (z.kirmizi || z.sari) Isaret(if (z.kirmizi) Tur.KIRMIZI else Tur.SARI) }
                if (z.gol + z.kendi > 0) Row(Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(Color.White).padding(2.dp), verticalAlignment = Alignment.CenterVertically) { Ikon(Ik.TOP, if (z.gol > 0) Color(0xFF101418) else Color(0xFFD3122A), 13.dp); if (z.gol > 1) Yazi("${z.gol}", Modifier.padding(horizontal = 2.dp), Color(0xFF101418), 10.sp, FontWeight.Bold) }
            }
            Yazi(soyad(o.kisi.ad), Modifier.padding(horizontal = 1.dp), Color.White, 11.sp, FontWeight.SemiBold, TextAlign.Center)
            if (z.cikti > 0) Yazi("↓ ${z.cikti}'", renk = Color(0xFFFFC9CC), boy = 10.sp, kalin = FontWeight.SemiBold)
        }
    }
}
@Composable
private fun Listeler(d: Detay, ilk: Boolean) { val r = R_
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for ((t, z) in listOf(d.mac.ev to d.ev, d.mac.dep to d.dep)) Column(Modifier.weight(1f).kart(r).padding(12.dp, 8.dp)) {
        Yazi(t.ad + if (ilk) " ilk 11" else " yedekler", Modifier.padding(vertical = 6.dp), r.soluk, 12.sp, FontWeight.Bold)
        z.oyuncular.filter { it.ilk == ilk }.sortedBy { o -> if (ilk) 0 else if (o.no > 0) o.no else 999 }.forEach { o -> val i = izler(d, o.kisi.id)
            Row(Modifier.fillMaxWidth().clickable(o.kisi.slug.isNotEmpty()) { Yol.oyuncu(o.kisi) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Foto(o.foto, 32.dp, o.no); Spacer(Modifier.width(8.dp)); Column(Modifier.weight(1f)) { Yazi(soyad(o.kisi.ad), boy = 13.sp, kalin = FontWeight.Medium); Row { if (o.no > 0) Yazi("${o.no}", Modifier.padding(end = 6.dp), r.soluk, 11.sp, FontWeight.Bold); if (i.girdi > 0) Yazi("↑ ${i.girdi}'", Modifier.padding(end = 6.dp), r.yesil, 11.sp); if (i.cikti > 0) Yazi("↓ ${i.cikti}'", renk = r.kirmizi, boy = 11.sp) } }
                if (i.gol > 0) Isaret(Tur.GOL); if (i.kirmizi) Isaret(Tur.KIRMIZI) else if (i.sari) Isaret(Tur.SARI)
            } }
        if (z.hoca.isNotEmpty() && !ilk) { Cizgi(); Yazi("Teknik direktör", Modifier.padding(top = 8.dp), r.soluk, 11.sp); Yazi(z.hoca, Modifier.padding(bottom = 6.dp), boy = 13.sp, kalin = FontWeight.SemiBold, satir = 2) }
    } }
}

@Composable
fun IstaKarti(ista: List<Ista>) { val r = R_
    Column(Modifier.kart(r).padding(16.dp, 10.dp)) { ista.forEach { i ->
        val a = i.ev.removePrefix("%").replace(",", ".").toFloatOrNull() ?: 0f; val b = i.dep.removePrefix("%").replace(",", ".").toFloatOrNull() ?: 0f; val yuz = if (i.ad == "Topla Oynama") "%" else ""
        Column(Modifier.padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Yazi(yuz + i.ev.removeSuffix(".0"), Modifier.width(64.dp), boy = 16.sp, kalin = if (a >= b) FontWeight.ExtraBold else FontWeight.Medium); Yazi(i.ad, Modifier.weight(1f), r.soluk, 13.sp, hiza = TextAlign.Center); Yazi(yuz + i.dep.removeSuffix(".0"), Modifier.width(64.dp), boy = 16.sp, kalin = if (b >= a) FontWeight.ExtraBold else FontWeight.Medium, hiza = TextAlign.End) }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().height(7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { val t = (a + b).takeIf { it > 0 } ?: 1f
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(r.kart2), contentAlignment = Alignment.CenterEnd) { Box(Modifier.fillMaxHeight().fillMaxWidth(a / t).clip(CircleShape).background(if (a >= b) r.vurgu else r.soluk)) }
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(r.kart2)) { Box(Modifier.fillMaxHeight().fillMaxWidth(b / t).clip(CircleShape).background(if (b >= a) r.vurgu else r.soluk)) } }
        } } }
}

/** Asıl kaynakta istatistik yoksa kişinin Football API hesabından. */
@Composable
private fun EkIstatistik(m: Mac) { val r = R_
    if (Depo.ekAnahtar.isEmpty() || (m.lig?.id ?: 0) < 0) { Bos("Kaynak bu maç için istatistik vermiyor."); return }
    var tur by remember { mutableIntStateOf(0) }; var s by remember { mutableStateOf<EkVeri.Sonuc?>(null) }; var hata by remember { mutableStateOf("") }
    LaunchedEffect(tur, m.bitti) { hata = ""; try { s = Depo.io { EkVeri.al(m) } } catch (e: CancellationException) { throw e } catch (e: Exception) { hata = (e as? EkVeri.Hata)?.message ?: "Football API'ye ulaşılamadı." } }
    val x = s
    when { hata.isNotEmpty() -> Bos(hata, dugme = "Tekrar dene") { tur++ }; x == null -> Bekle(); x.ista.isEmpty() -> Bos("Football API'de de bu maçın istatistiği yok.")
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { IstaKarti(x.ista)
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Football API" + if (Depo.ekKredi >= 0) ", kalan kredi ${Depo.ekKredi}" else "", Modifier.weight(1f), r.soluk, 12.sp); if (m.canli) Yazi("Yenile", Modifier.clip(RoundedCornerShape(10.dp)).clickable { tur++ }.padding(8.dp, 4.dp), r.vurgu, 13.sp, FontWeight.Bold) } } }
}

@Composable
private fun Bilgi(d: Detay) { val r = R_; val simdi = System.currentTimeMillis()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.kart(r).padding(16.dp, 6.dp)) { (listOf("Tarih" to bic(d.mac.ts, if (d.mac.saatsiz) "d MMMM yyyy EEEE" else "d MMMM yyyy EEEE, HH:mm"), "Stadyum" to d.stat) + d.hakemler).filter { it.second.isNotEmpty() }.forEachIndexed { i, (a, b) -> if (i > 0) Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) { Yazi(a, Modifier.width(108.dp), r.soluk, 14.sp); Yazi(b, Modifier.weight(1f), boy = 14.sp, kalin = FontWeight.SemiBold, satir = 2) } } }
        if (d.gecmis.isNotEmpty()) Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi("Aralarındaki maçlar", Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold); d.gecmis.take(10).forEach { MacSatiri(it, simdi, tarih = true) } }
    }
}
