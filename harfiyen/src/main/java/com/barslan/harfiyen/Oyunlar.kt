package com.barslan.harfiyen

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DURUM = listOf("yok", "yeri yanlış", "yeri doğru")

/** Harf kutusu. d: -1 yazılmamış, 0 yok, 1 yeri yanlış (çerçeve ve nokta), 2 yeri doğru (dolu) */
@Composable
fun Kutu(h: String, d: Int, boy: Dp, t: Tema, yaziliyor: Boolean = false, m: Modifier = Modifier) {
    val k = RoundedCornerShape(boy * .28f)
    Box(m.size(boy).clip(k).background(when (d) { 2 -> t.dogru; 0 -> t.yok; else -> t.kutu })
        .border(if (d == 1) boy * .055f else 2.dp, when { d == 2 -> t.dogru; d == 1 -> t.yanlis; d == 0 -> Color.Transparent; yaziliyor -> t.yazi; else -> t.cizgi }, k)
        .clearAndSetSemantics { if (h.isNotBlank()) contentDescription = if (d >= 0) "$h, ${DURUM[d]}" else h }, contentAlignment = Alignment.Center) {
        if (d == 1) Box(Modifier.align(Alignment.TopEnd).padding(boy * .11f).size(boy * .14f).background(t.yanlis, CircleShape))
        val b = with(LocalDensity.current) { (boy * .5f).toSp() }
        Text(h, color = when (d) { 2 -> t.dogruYazi; 0 -> t.yokYazi; else -> t.yazi }, fontSize = b, lineHeight = b * 1.1f, fontWeight = FontWeight.Bold)
    }
}

/** Tahmin tablosu; yeni satır harf harf çevrilerek açılır, bitince [acildi] çağrılır. */
@Composable
fun Tablo(o: Tahmin, yazilan: String, t: Tema, boy: Dp, satir: Int = HAK, acildi: (Int) -> Unit = {}) {
    val n = o.gizli.length
    var gorunen by remember(o.gizli) { mutableIntStateOf(o.tahminler.size) }
    val cevir = remember { Animatable(0f) }
    LaunchedEffect(o.gizli, o.tahminler.size) {
        if (o.tahminler.size > gorunen) { cevir.snapTo(0f); cevir.animateTo(n.toFloat() + .4f, tween(n * 170, easing = LinearEasing)); gorunen = o.tahminler.size }
        acildi(o.tahminler.size)
    }
    val sal = remember { Animatable(0f) }
    LaunchedEffect(Kontrol.salla) { if (Kontrol.salla > 0) { for (x in listOf(10f, -9f, 7f, -5f, 0f)) sal.animateTo(x, tween(45)) } }
    Column(verticalArrangement = Arrangement.spacedBy(boy * .13f)) {
        val bas = if (satir >= HAK) 0 else (o.tahminler.size - satir + 1).coerceIn(0, HAK - satir)
        for (r in bas until minOf(HAK, bas + satir)) Row(Modifier.graphicsLayer { translationX = if (r == o.tahminler.size) sal.value * density else 0f }, horizontalArrangement = Arrangement.spacedBy(boy * .13f)) {
            val g = o.tahminler.getOrNull(r)
            val renk = g?.let { renkler(it, o.gizli) }
            for (i in 0 until n) {
                if (g != null) {
                    val acan = r >= gorunen
                    val p = if (acan) (cevir.value - i).coerceIn(0f, 1f) else 1f
                    Kutu(g[i].toString().buyuk(), if (p >= .5f) renk!![i] else -1, boy, t, true, Modifier.graphicsLayer { scaleY = if (acan) maxOf(.04f, kotlin.math.abs(1 - 2 * p)) else 1f })
                } else Kutu(if (r == o.tahminler.size) yazilan.getOrNull(i)?.toString()?.buyuk() ?: "" else "", -1, boy, t, r == o.tahminler.size && i < yazilan.length)
            }
        }
    }
}

@Composable
fun Klavye(durum: Map<Char, Int>, t: Tema) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("ertyuıopğü", "asdfghjklşi", "<zcvbnmöç>").forEach { s ->
            Row(Modifier.fillMaxWidth().padding(horizontal = if (s.length == 10 && s[0] == 'e') 14.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in s) {
                    val ozel = c == '<' || c == '>'
                    val d = if (ozel) -1 else durum[c] ?: -1
                    val k = RoundedCornerShape(9.dp)
                    val ad = if (c == '<') "Gir" else if (c == '>') "Sil" else c.toString().buyuk()
                    Box(Modifier.weight(if (ozel) 1.6f else 1f).height(52.dp).clip(k).background(when (d) { 2 -> t.dogru; 0 -> t.yok; else -> t.tus }).border(if (d == 1) 2.5.dp else 1.dp, when (d) { 1 -> t.yanlis; 2, 0 -> Color.Transparent; else -> t.cizgi }, k)
                        .clickable { if (c == '<') Kontrol.gir() else if (c == '>') Kontrol.sil() else Kontrol.harf(c) }.semantics { contentDescription = "Tuş $ad" + if (d >= 0) ", ${DURUM[d]}" else "" }, contentAlignment = Alignment.Center) {
                        Text(ad, Modifier.clearAndSetSemantics {}, color = when (d) { 2 -> t.dogruYazi; 0 -> t.yokYazi; else -> t.yazi }, fontSize = if (ozel) 14.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun Ust(sol: String, baslik: String, sag: String, t: Tema, geri: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).height(48.dp)) {
        Row(Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(50)).clickable { geri() }.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", Modifier.semantics { contentDescription = "Geri" }, color = t.yazi, fontSize = 28.sp, lineHeight = 34.sp); Text(sol, Modifier.padding(start = 8.dp), color = t.yazi, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Text(baslik, Modifier.align(Alignment.Center), color = t.yazi, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(sag, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), color = t.yazi, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Aciklama(t: Tema) = Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    listOf("Yeri doğru" to 2, "Yeri yanlış" to 1, "Yok" to 0).forEach { (s, d) -> Row(verticalAlignment = Alignment.CenterVertically) { Kutu("", d, 14.dp, t); Text(s, Modifier.padding(start = 6.dp), color = t.yazi.copy(alpha = .85f), fontSize = 12.sp) } }
}

@Composable
private fun boyBul(n: Int, w: Dp, h: Dp, satir: Int): Dp = minOf((w - 36.dp) / (n + (n - 1) * .13f), h / (satir + (satir - 1) * .13f), 62.dp)

fun paylas(c: android.content.Context, o: Tahmin) {
    val g = java.time.LocalDate.now()
    val s = "Harfiyen ${g.dayOfMonth}.${g.monthValue}.${g.year} · ${if (o.bulundu) o.tahminler.size else "X"}/$HAK\n" + o.tahminler.joinToString("\n") { x -> renkler(x, o.gizli).joinToString("") { listOf("⬜", "🟠", "🟦")[it] } }
    runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), "Sonucu paylaş")) }
}
fun anlam(c: android.content.Context, k: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sozluk.gov.tr/?ara=" + Uri.encode(k)))) }.onFailure { Kontrol.soyle("Tarayıcı açılamadı") } }

@Composable
fun TahminEkrani(t: Tema) {
    val c = LocalContext.current
    val gun = Kontrol.ekran == Ekran.GUN
    val o = Kontrol.simdiki()
    var acilan by remember(o.gizli) { mutableIntStateOf(o.tahminler.size) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val g = java.time.LocalDate.ofEpochDay(Kontrol.gun)
        Ust(if (gun) "${g.dayOfMonth} ${g.month.getDisplayName(java.time.format.TextStyle.FULL, TR)}" else "", if (gun) "Günün kelimesi" else "Serbest", "${minOf(o.tahminler.size + if (o.bitti) 0 else 1, HAK)}/$HAK", t) { Kontrol.git(Ekran.ANA) }
        if (!gun) Secenek(listOf("4 harf", "5 harf", "6 harf", "7 harf"), o.gizli.length - 4, t, Modifier.padding(horizontal = 18.dp)) { if (it + 4 != o.gizli.length) Kontrol.yeniSerbest(it + 4) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = boyBul(o.gizli.length, maxWidth, maxHeight - 50.dp, HAK)
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Tablo(o, Kontrol.yazilan, t, b) { acilan = it }; Aciklama(t) }
        }
        if (o.bitti && acilan >= o.tahminler.size) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(26.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(26.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (o.bulundu) listOf("Tek seferde!", "Harika!", "Çok iyi!", "Güzel!", "Buldun!", "Son anda!")[o.tahminler.size - 1] else "Bu sefer olmadı", color = t.yazi, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Kelime: ${o.gizli.buyuk()}" + if (gun && o.bulundu && Kontrol.seri > 1) " · ${Kontrol.seri} gündür üst üste" else "", Modifier.padding(top = 4.dp), color = t.yazi, fontSize = 15.sp)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Dugme("Anlamı", t, Modifier.weight(1f)) { anlam(c, o.gizli) }
                    if (gun) Dugme("Paylaş", t, Modifier.weight(1f), true) { paylas(c, o) } else Dugme("Yeni kelime", t, Modifier.weight(1.4f), true) { Kontrol.yeniSerbest(o.gizli.length) }
                }
                if (gun) Text("Yeni kelime gece yarısı gelir", Modifier.padding(top = 10.dp), color = t.yazi.copy(alpha = .7f), fontSize = 13.sp)
            }
        } else Klavye(harfler(o.tahminler.take(acilan), o.gizli), t)
    }
}

// ---- çember ----
@Composable
fun CemberEkrani(t: Tema) {
    val b = Kontrol.b
    val acik = Kontrol.acikGozler()
    val gozler = remember(b) { HashMap<Pair<Int, Int>, Char>().also { m -> b.yerler.forEach { y -> y.gozler().forEachIndexed { i, g -> m[g] = y.kelime[i] } } } }
    val harf = Kontrol.sirala
    var sec by remember(b) { mutableStateOf(listOf<Int>()) }
    var uc by remember { mutableStateOf(Offset.Zero) }
    val sal = remember { Animatable(0f) }
    LaunchedEffect(Kontrol.salla) { if (Kontrol.salla > 0) { for (x in listOf(10f, -9f, 7f, -5f, 0f)) sal.animateTo(x, tween(45)) } }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ust("${Kontrol.bolum + 1}. bölüm", "Harf çemberi", "${b.yerler.count { it.kelime in Kontrol.bulunan }}/${b.yerler.size}", t) { Kontrol.git(Ekran.ANA) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            val k = minOf(maxWidth / (b.en * 1.12f), maxHeight / (b.boy * 1.12f), 48.dp)
            Box(Modifier.size(k * 1.12f * b.en, k * 1.12f * b.boy)) { gozler.forEach { (g, h) -> Kutu(if (g in acik) h.toString().buyuk() else "", if (g in acik) 2 else -1, k, t, m = Modifier.offset(k * 1.12f * g.first, k * 1.12f * g.second)) } }
        }
        Text(sec.joinToString("") { harf[it].toString() }.buyuk(), Modifier.padding(top = 10.dp).height(42.dp).graphicsLayer { translationX = sal.value * density }, color = t.yazi, fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        if (Kontrol.bolumBitti) Column(Modifier.fillMaxWidth().height(330.dp).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Bölüm bitti!", color = t.yazi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(if (Kontrol.fazla.isEmpty()) "1 ipucu kazandın" else "1 ipucu kazandın · ${Kontrol.fazla.size} ek kelime buldun", Modifier.padding(top = 6.dp, bottom = 18.dp), color = t.yazi.copy(alpha = .8f), fontSize = 15.sp)
            Dugme("Sonraki bölüm", t, Modifier.fillMaxWidth(.7f), true) { Kontrol.bolumAc(Kontrol.bolum + 1) }
        } else {
            val cap = 268.dp
            val px = with(LocalDensity.current) { cap.toPx() }
            val n = harf.length
            fun yer(i: Int) = Offset(px / 2 + px * .345f * sin(2 * PI * i / n).toFloat(), px / 2 - px * .345f * cos(2 * PI * i / n).toFloat())
            val r = px * (if (n > 6) .108f else .122f)
            Box(Modifier.size(cap).clip(CircleShape).background(t.kart).border(1.dp, t.cizgi, CircleShape).pointerInput(harf, b) {
                fun bul(p: Offset) = (0 until n).firstOrNull { (yer(it) - p).getDistance() < r * 1.12f }
                awaitEachGesture {
                    val d = awaitFirstDown()
                    sec = listOfNotNull(bul(d.position)); uc = d.position
                    if (sec.isNotEmpty()) { Kontrol.titre(8); Kontrol.mesaj = null }
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == d.id } ?: break
                        // Hızlı kaydırmada aradaki harf atlanmasın
                        val onceki = uc
                        for (a in 1..8) bul(onceki + (c.position - onceki) * (a / 8f))?.let { i ->
                            if (i !in sec) { sec = sec + i; Kontrol.titre(8) } else if (sec.size > 1 && i == sec[sec.size - 2]) sec = sec.dropLast(1)
                        }
                        uc = c.position; c.consume()
                        if (!c.pressed) break
                    }
                    val k = sec.joinToString("") { harf[it].toString() }
                    Kontrol.cemberDene(k); sec = emptyList()
                }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    val q = sec.map { yer(it) } + if (sec.isNotEmpty()) listOf(uc) else emptyList()
                    for (i in 1 until q.size) drawLine(t.dogru.copy(alpha = .55f), q[i - 1], q[i], 9.dp.toPx(), StrokeCap.Round)
                }
                val rd = with(LocalDensity.current) { r.toDp() }
                for (i in 0 until n) { val p = yer(i); val s = i in sec
                    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((p.x - r).roundToInt(), (p.y - r).roundToInt()) }.size(rd * 2).background(if (s) t.dogru else Color.Transparent, CircleShape).semantics { contentDescription = "Çember ${harf[i].toString().buyuk()}" }, contentAlignment = Alignment.Center) {
                        Text(harf[i].toString().buyuk(), Modifier.clearAndSetSemantics {}, color = if (s) t.dogruYazi else t.yazi, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    } }
            }
            Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Dugme("Karıştır", t, Modifier.width(130.dp)) { Kontrol.karistir() }
                Dugme("İpucu · ${Kontrol.ipucu}", t, Modifier.width(130.dp)) { Kontrol.ipucuAc() }
            }
        }
    }
}

// ---- yarış ----
@Composable
private fun Mini(ad: String, puan: Int, satirlar: List<IntArray>, n: Int, t: Tema, m: Modifier) {
    Column(m.clip(RoundedCornerShape(22.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(22.dp)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$ad · $puan", color = t.yazi, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Column(Modifier.padding(top = 8.dp).clearAndSetSemantics { contentDescription = "$ad ${satirlar.size} tahmin yaptı" }, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (r in 0 until HAK) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { for (i in 0 until n) { val d = satirlar.getOrNull(r)?.get(i) ?: 0; Box(Modifier.size(if (n > 5) 15.dp else 18.dp).clip(RoundedCornerShape(5.dp)).background(if (d == 2) t.dogru else if (d == 1) t.kutu else t.yok).then(if (d == 1) Modifier.border(2.dp, t.yanlis, RoundedCornerShape(5.dp)) else Modifier)) } }
        }
    }
}

@Composable
fun YarisEkrani(t: Tema) {
    val c = LocalContext.current
    val y = Yaris
    val cik = { Yaris.kapat(); Kontrol.git(Ekran.ANA) }
    if (y.hal == Yaris.Hal.BOS || y.hal == Yaris.Hal.KURULDU) {
        var adr by remember { mutableStateOf("") }
        Sayfa(t, "Yarış", cik) {
            if (y.hal == Yaris.Hal.KURULDU) {
                Metin("Diğer telefonda Harfiyen › Yarış'ı aç, burada görünürsün. Katılınca yarış kendiliğinden başlar.", t)
                if (y.adres.isNotEmpty()) Metin("Görünmezse şu adresi yazsın: ${y.adres}", t, .8f)
                Altbaslik("Bekleniyor…", t); Dugme("Vazgeç", t, Modifier.fillMaxWidth()) { Yaris.ara(c) }
            } else {
                Metin("Aynı Wi-Fi'daki iki telefona aynı kelime gelir. İlk bulan turu alır; harfleriniz görünmez, sadece ne kadar yaklaştığınız görünür.", t)
                Altbaslik("Rakibinin göreceği adın", t); Yazi(Kontrol.ad, "Adın", t) { Kontrol.ad = it.take(14); Kontrol.ayar.edit().putString("ad", Kontrol.ad).apply() }
                Altbaslik("Kelime uzunluğu", t); Secenek(listOf("4", "5", "6", "7"), y.uzunluk - 4, t) { y.uzunluk = it + 4 }
                Dugme("Yarış kur", t, Modifier.fillMaxWidth().padding(top = 14.dp), true) { Yaris.kur(c) }
                Altbaslik("Bulunan yarışlar", t)
                if (y.bulunan.isEmpty()) Metin("Aranıyor… Önce diğer telefonda yarış kurulmalı.", t, .75f)
                y.bulunan.forEach { m -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(20.dp)).clickable { Yaris.katil(m.ip, m.kapi) }.padding(18.dp, 15.dp)) { Text(m.ad, Modifier.weight(1f), color = t.yazi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text("Katıl", color = t.dogru, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
                Altbaslik("Yarış görünmüyorsa", t); Yazi(adr, "Adres, örnek 192.168.1.20", t, true) { adr = it }
                Dugme(if (y.baglaniyor) "Bağlanıyor…" else "Adresle katıl", t, Modifier.fillMaxWidth().padding(top = 10.dp)) { Yaris.katil(adr) }
            }
        }
        return
    }
    androidx.activity.compose.BackHandler { cik() }
    val o = y.oyun
    var simdi by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(y.basladi) { while (true) { simdi = SystemClock.elapsedRealtime(); delay(500) } }
    val sn = (if (y.hal == Yaris.Hal.OYUN) maxOf(0, simdi - y.basladi) else y.sure) / 1000
    var acilan by remember(o.gizli) { mutableIntStateOf(o.tahminler.size) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Ust("${y.tur}. tur", "Yarış", "%d:%02d".format(sn / 60, sn % 60), t, cik)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mini("Sen", y.puan.first, o.tahminler.take(acilan).map { renkler(it, o.gizli) }, o.gizli.length, t, Modifier.weight(1f))
            Mini(y.rakip.ifEmpty { "Rakip" }, y.puan.second, y.rakipSatir, o.gizli.length, t, Modifier.weight(1f))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val s = if (maxHeight > 330.dp) 5 else if (maxHeight > 230.dp) 4 else 3
            Tablo(o, Kontrol.yazilan, t, boyBul(o.gizli.length, maxWidth, maxHeight - 16.dp, s), s) { acilan = it }
        }
        if (y.hal == Yaris.Hal.TUR_BITTI) Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(26.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(26.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when (y.kazanan) { 1 -> "Bu tur senin!"; 2 -> "Bu turu ${y.rakip} aldı"; else -> "İkiniz de bulamadınız" }, color = t.yazi, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Kelime: ${o.gizli.buyuk()}", Modifier.padding(top = 4.dp, bottom = 14.dp), color = t.yazi, fontSize = 15.sp)
            if (y.kuran) Dugme("Sonraki tur", t, Modifier.fillMaxWidth(), true) { Yaris.yeniTur() } else Metin("Sonraki turu ${y.rakip} başlatacak", t, .8f)
        } else if (o.bitti) Metin("Hakların bitti, ${y.rakip} hâlâ deniyor", t, .8f, Modifier.padding(24.dp))
        else Klavye(harfler(o.tahminler.take(acilan), o.gizli), t)
    }
}
