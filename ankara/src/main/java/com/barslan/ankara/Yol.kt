package com.barslan.ankara

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val YURU_RENK = Color(0xFF8A94A6)

/** Seçilen yolculuk: haritası, sıradaki araç, zaman çizgisi, ücreti ve takibi. */
@Composable
fun YolEkrani(y: Sayfa.YolS, geri: () -> Unit, ac: (Sayfa) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val s = y.s
    var bacaklar by remember { mutableStateOf<List<TakipBacak>?>(null) }
    var yuru by remember { mutableStateOf<Map<Int, YuruYol>>(emptyMap()) }
    var gelen by remember { mutableStateOf<List<Otobus>?>(null) }
    LaunchedEffect(Unit) {
        val k = s.bacaklar.map { b ->
            val r = denet { Ego.rota(b.hat) }.orEmpty()
            val j = r.indices.firstOrNull { it >= b.durakSayisi && r[it].no == b.inis.no && r[it - b.durakSayisi].no == b.bin.no }
            b to if (j == null) emptyList() else r.subList(j - b.durakSayisi, j + 1)
        }
        fun yaz() { bacaklar = k.map { (b, l) ->
            TakipBacak(b, if (l.isEmpty()) listOf(b.bin.ad to b.bin.nokta, b.inis.ad to b.inis.nokta) else l.map { it.ad to Ego.bilinenKonum(it.no) }) } }
        yaz()
        for ((_, l) in k) if (l.isNotEmpty()) Ego.konumlariTamamla(l, ::yaz)
        yaz()
        // Yürüyüşler: baştan ilk durağa, aktarma, son duraktan hedefe
        val t = bacaklar.orEmpty()
        val u = buildList {
            add(Triple(0, y.bas.nokta, s.girBas?.nokta ?: t.first().duraklar.first().second))
            for (i in 1 until t.size) if (s.aktarmaYuru > 0) t[i - 1].duraklar.last().second?.let { a -> add(Triple(i, a, t[i].duraklar.first().second)) }
            (s.cikSon?.nokta ?: t.last().duraklar.last().second)?.let { a -> add(Triple(t.size, a, y.son.nokta)) }
        }
        for ((i, a, b) in u) if (b != null && a.metre(b) > 25) Yuruyus.al(a, b)?.let { yuru = yuru + (i to it) }
    }
    val ilk = s.bacaklar.first()
    if (!ilk.bin.istasyon) Yinele(ms = 15_000) { denet { Ego.gelisler(ilk.bin.no) }?.let { l -> gelen = l.firstOrNull { it.hat == ilk.hat }?.otobusler.orEmpty() } }

    val b = bacaklar
    val cizgiler = remember(b, yuru) {
        val l = b.orEmpty().map { t -> Cizgi(t.duraklar.mapNotNull { it.second }, hatRengi(t.b.hat)) }
        val uc = listOf(y.bas.nokta) + l.flatMap { listOfNotNull(it.noktalar.firstOrNull(), it.noktalar.lastOrNull()) } + y.son.nokta
        l + uc.chunked(2).mapIndexedNotNull { i, x -> (yuru[i]?.noktalar ?: x.takeIf { it.size == 2 })?.let { Cizgi(it, YURU_RENK, kesikli = true) } }
    }
    val isaretler = remember(b) {
        listOf(Isaret(y.son.nokta, Color(0xFF30B158), y.son.ad.substringBefore(',').take(28), buyuk = true)) + b.orEmpty().flatMap { t ->
            val tr = turu(t.b.hat)
            listOfNotNull(t.duraklar.first().second?.let { Isaret(it, tr.c, t.b.bin.ad, true, tr) }, t.duraklar.last().second?.let { Isaret(it, tr.c, t.b.inis.ad, false, tr) })
        }
    }
    // Rotadaki saate denk gelen otobüs; çok önceki ya da sonraki başka seferdir
    val bizim = gelen?.filter { abs(Saat.simdi() + it.saniye / 60 - ilk.kalkis) <= 8 && it.saniye / 60 >= s.yuruBas - 1 }?.minByOrNull { abs(Saat.simdi() + it.saniye / 60 - ilk.kalkis) }
    val aracL = remember(bizim, b) { araclar(listOfNotNull(bizim), emptyList(), b?.firstOrNull()?.duraklar?.firstOrNull()?.second) }
    val sinir = remember { listOf(y.bas.nokta, y.son.nokta) }
    // Son yürüyüşün gerçek yolu ölçülünce varış da ona göre düzelir
    val sonYuru = maxOf(s.yuruSon, yuru[s.bacaklar.size]?.let { Math.round(it.metre / 80f) } ?: 0); val ek = sonYuru - s.yuruSon
    val fav = remember(y) { FavRota(if (y.bas.ad == "Konumum") null else y.bas, y.son) }
    val favMi = Depo.rotalar.any { it.ayni(fav) }

    Box(Modifier.fillMaxSize()) {
        PanelliHarita(.58f, { bos -> Harita(Modifier.fillMaxSize(), isaretler, cizgiler, sinir, araclar = aracL, ben = y.bas.nokta, altBosluk = bos, duzBasla = true) }, {
                Row(Modifier.statusBarsPadding().padding(16.dp)) {
                    RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.weight(1f))
                    RoundIcon(if (favMi) Line.HEART_ON else Line.HEART, tint = if (favMi) p.red else p.ink) { Depo.rotaDegistir(fav); Toast.makeText(c, if (favMi) "Favorilerden çıkarıldı" else "Rota favorilere eklendi", Toast.LENGTH_SHORT).show() }
                    Spacer(Modifier.width(10.dp)); RoundIcon(Line.GEAR) { ac(Sayfa.AyarS) }
                }
        }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Title(Saat.sure(s.sure + ek), Modifier.weight(1f)); Text("Varış ~${Saat.yaz(s.varis + ek)}", color = p.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                SiradakiArac(ilk, bizim)
                Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 14.dp, vertical = 18.dp)) {
                    Cizelge(y.bas.ad, if (s.cikis <= Saat.simdi() + 1) "Şimdi" else "~${Saat.yaz(s.cikis)}", YURU_RENK, true) { YuruAdim(s.yuruBas, yuru[0], s.girBas?.ad?.let { "Giriş: $it" }) }
                    s.bacaklar.forEachIndexed { i, x ->
                        BinisAdimi(x, b?.getOrNull(i)?.duraklar.orEmpty().map { it.first }, ac)
                        if (i < s.bacaklar.lastIndex) Cizelge(x.inis.ad, "~${Saat.yaz(x.varis)}", YURU_RENK, true) {
                            if (s.aktarmaYuru > 0) YuruAdim(s.aktarmaYuru, yuru[i + 1], null); Hint("Aktarma, toplam ${s.bekleme} dk ara", Modifier.padding(bottom = 12.dp))
                        } else Cizelge(x.inis.ad, "~${Saat.yaz(x.varis)}", YURU_RENK, true) { YuruAdim(sonYuru, yuru[s.bacaklar.size], s.cikSon?.ad?.let { "Çıkış: $it" }) }
                    }
                    Cizelge(y.son.ad, "~${Saat.yaz(s.varis + ek)}", null, false) {}
                }
                UcretBolumu(s) { ac(Sayfa.UcretS(s.bacaklar.size - 1)) }
                s.sonSefer?.let { son ->
                    Btn("Son seferi hatırlat (${Saat.yaz(son)})", Modifier.fillMaxWidth(), Line.ALARM, filled = false) {
                        val t = SonSefer.kur(c, s)
                        Toast.makeText(c, if (t != null) "Saat $t'de hatırlatılacak" else "Son sefer için vakit çok az", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        val suruyor = Takip.durum != null
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp).then(if (suruyor) Modifier else Modifier.fillMaxWidth()).clip(CircleShape).background(if (suruyor) Color(0xFFE5483F) else p.accent.copy(alpha = if (b == null) .5f else 1f)).clickable(enabled = suruyor || b != null) {
            if (suruyor) Takip.bitir(c)
            else if (!Konum.tamIzin(c)) Toast.makeText(c, "Yolculuk takibi için kesin konum izni gerekiyor", Toast.LENGTH_LONG).show()
            else { Takip.basla(c, s, b!!); Toast.makeText(c, "Takip kilit ekranında; inmeden önce titreşir", Toast.LENGTH_LONG).show() }
        }.padding(horizontal = 34.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (suruyor) Box(Modifier.size(15.dp).clip(RoundedCornerShape(3.dp)).background(Color.White)) else LineIcon(Line.PLAY, Color.White, 18.dp)
            Spacer(Modifier.width(12.dp)); Text(if (suruyor) "Durdur" else "Başlat", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SiradakiArac(b: Bacak, canli: Otobus?) {
    val p = LocalPal.current; val t = turu(b.hat); val simdi = Saat.simdi()
    val an = canli?.let { simdi + it.saniye / 60 } ?: b.kalkis; val var_ = canli != null || b.canli; val kalan = an - simdi
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (p.dark) Color(0xFF14171E) else Color.White).background(t.c.copy(alpha = if (p.dark) .24f else .13f)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sıradaki ${if (t == Tur.OTOBUS) "otobüs" else "tren"} · " + if (var_) "Canlı" else "Tarifeye göre", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Saat.yaz(an), color = p.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    if (kalan in 0..180) Text(if (kalan == 0) "şimdi" else Saat.sure(kalan), Modifier.padding(start = 10.dp, bottom = 5.dp), color = if (var_) canliRenk() else t.c, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            AracResmi(t, Modifier.width(if (t == Tur.OTOBUS) 128.dp else 150.dp))
        }
        Text("${b.bin.ad} · ${b.yon} yönü", Modifier.padding(top = 4.dp), color = p.ink, fontSize = 14.sp)
        b.sonSefer?.let { Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.MOON, p.muted, 16.dp); Text("Son sefer ${Saat.yaz(it)}", Modifier.padding(start = 7.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) } }
    }
}

/** Zaman çizgisinin bir durağı ve altındaki parça. [renk] null ise çizgi burada biter. */
@Composable
private fun Cizelge(ad: String, saat: String, renk: Color?, noktali: Boolean, alt: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(24.dp).fillMaxHeight()) {
            val x = size.width / 2; val y0 = 11.dp.toPx()
            if (renk != null) drawLine(renk, Offset(x, y0), Offset(x, size.height + y0), if (noktali) 3.dp.toPx() else 6.dp.toPx(), if (noktali) StrokeCap.Round else StrokeCap.Butt, if (noktali) PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx())) else null)
            drawCircle(p.ink, 6.5.dp.toPx(), Offset(x, y0)); drawCircle(if (p.dark) Color(0xFF1C1F27) else Color.White, 3.5.dp.toPx(), Offset(x, y0))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row { Text(ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis); if (saat == "Şimdi") Text(saat, Modifier.padding(start = 8.dp).clip(CircleShape).background(p.accent.copy(alpha = .15f)).padding(horizontal = 11.dp, vertical = 3.dp), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) else Text(saat, Modifier.padding(start = 8.dp), color = p.muted, fontSize = 14.sp) }
            alt()
        }
    }
}

@Composable
private fun ColumnScope.YuruAdim(dk: Int, yol: YuruYol?, not: String?) {
    val p = LocalPal.current; var acik by remember { mutableStateOf(false) }
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = yol != null) { acik = !acik }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(Line.WALK, p.muted, 20.dp); Spacer(Modifier.width(8.dp))
        Text((yol?.let { "${it.metre} m yürü · " } ?: "Yürü · ") + "$dk dk", color = p.muted, fontSize = 14.sp)
        if (yol != null) Text(if (acik) "Gizle" else "Tarif", Modifier.padding(start = 12.dp), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    if (not != null) Hint(not, Modifier.padding(bottom = 8.dp))
    if (acik) yol?.adimlar?.forEachIndexed { i, a -> Text("${i + 1}. $a", Modifier.padding(bottom = 7.dp), color = p.ink, fontSize = 14.sp) }
}

@Composable
private fun BinisAdimi(x: Bacak, duraklar: List<String>, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current; var acik by remember { mutableStateOf(false) }
    Cizelge(x.bin.ad, (if (x.canli) "" else "~") + Saat.yaz(x.kalkis), hatRengi(x.hat), false) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { ac(Sayfa.HatS(x.hat, "", x.bin.no)) }) { HatEtiketi(x.hat) }
            Text("${x.yon} yönü", Modifier.padding(start = 10.dp), color = p.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (x.digerleri.isNotEmpty()) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ya da", color = p.muted, fontSize = 14.sp); x.digerleri.forEach { h -> Box(Modifier.clickable { ac(Sayfa.HatS(h, "", x.bin.no)) }) { HatEtiketi(h) } }
        }
        val ara = duraklar.drop(1).dropLast(1)
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = ara.isNotEmpty()) { acik = !acik }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${x.durakSayisi} durak · ~${x.sure} dk", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (ara.isNotEmpty()) Text(if (acik) "Gizle" else "Durakları gör", Modifier.padding(start = 12.dp), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        if (acik) ara.forEach { Text(it, Modifier.padding(bottom = 9.dp), color = p.muted, fontSize = 14.sp) }
        Spacer(Modifier.height(6.dp))
    }
}
