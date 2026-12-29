package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Calendar
import java.util.Locale

/**
 * Dünya Kupası tarihi ve eski futbolcular; liste uygulamayla gelir (assets/tarih).
 * Kupalar: 1930-2022 Fjelstul World Cup Database (CC BY-SA 4.0), 2026 martj42/international_results (CC0). Futbolcular: Wikidata (CC0).
 */
object Tarih {
    class Kupa(val yil: Int, val ev: String, val ilk: List<String>)
    class KMac(val no: Int, val tarih: String, val asama: String, val grup: String, val ev: String, val dep: String, val se: String, val sd: String, val ek: String, val sehir: String)
    class KGol(val takim: String, val ad: String, val dk: String, val tur: String)
    class KOyuncu(val takim: String, val no: String, val mevki: String, val ad: String)
    class Veri(val kupalar: List<Kupa>, val mac: Map<Int, List<KMac>>, val gol: Map<Int, Map<Int, List<KGol>>>, val kadro: Map<Int, List<KOyuncu>>, val ulke: Map<String, String>)
    class Kulup(val ad: String, val bas: String, val son: String, val mac: String, val gol: String) { val milli get() = ad.endsWith("★"); val temiz get() = ad.removeSuffix(" ★") }
    class Kisi(val q: String, val ad: String, val dogum: String, val olum: String, val ulke: String, val mevki: String, val un: Int, val yer: String, val kulup: List<Kulup>) {
        val yil get() = dogum.take(4) + if (olum.isEmpty()) "" else " - " + olum.take(4)
        /** Yalnız yılı bilinenler 1 Ocak yazılır; o zaman gün gösterilmez. */
        fun tarih(s: String) = if (s.endsWith("-01-01")) s.take(4) else bic(tarihTs(s), "d MMMM yyyy")
        val yas: Int? get() = runCatching { val a = dogum.split("-").map { it.toInt() }; val b = olum.split("-").map { it.toInt() }; if (dogum.endsWith("-01-01") || olum.endsWith("-01-01")) null else b[0] - a[0] - if (b[1] < a[1] || b[1] == a[1] && b[2] < a[2]) 1 else 0 }.getOrNull()
    }
    private var v: Veri? = null; private var k: List<Kisi>? = null
    suspend fun kupa(): Veri = v ?: Depo.io { val r = Depo.varlik("tarih/wc.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.toList() }.groupBy { it[0] }
        Veri(r["T"].orEmpty().map { Kupa(it[1].toInt(), it[2], it.drop(3)) }.sortedByDescending { it.yil }, r["M"].orEmpty().groupBy({ it[1].toInt() }) { KMac(it[2].toInt(), it[3], it[4], it[5], it[6], it[7], it[8], it[9], it[10], it[11]) },
            r["G"].orEmpty().groupBy { it[1].toInt() }.mapValues { (_, x) -> x.groupBy({ it[2].toInt() }) { KGol(it[3], it[4], it[5], it[6]) } }, r["K"].orEmpty().groupBy({ it[1].toInt() }) { KOyuncu(it[2], it[3], it[4], it[5]) }, r["U"].orEmpty().associate { it[1] to it[2] }).also { v = it } }
    suspend fun kisiler(): List<Kisi> = k ?: Depo.io { Depo.varlik("tarih/kisi.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.filter { it.size >= 9 }.map { p -> Kisi(p[0], p[1], p[2], p[3], p[4], p[5], p[6].toInt(), p[7], p[8].split('|').filter { it.isNotEmpty() }.map { x -> x.split(';').let { Kulup(it[0], it[1], it[2], it[3], it[4]) } }) }.toList() } }.also { k = it }
    fun bayrak(kod: String?): String = when { kod.isNullOrEmpty() -> ""; kod.length == 2 -> kod.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
        else -> "\uD83C\uDFF4" + "gb${kod.lowercase(Locale.ROOT)}".map { String(Character.toChars(0xE0000 + it.code)) }.joinToString("") + String(Character.toChars(0xE007F)) }
}

/** Eski futbolcunun fotoğrafı: Wikidata kaydındaki Wikimedia Commons dosyası, sayfa açılınca bulunur. */
object EskiFoto { private val m = mutableStateMapOf<String, String>(); private val kapi = kotlinx.coroutines.sync.Mutex(); private var bitti = false
    operator fun get(q: String) = m[q]
    fun adres(d: String, en: Int) = "https://commons.wikimedia.org/wiki/Special:FilePath/" + android.net.Uri.encode(d) + "?width=$en"
    /** Bütün listenin dosya adları birkaç toplu soruyla alınır ve iki ay telefonda kalır; tek tek sorulunca kaynak kesiyor. */
    suspend fun al() { if (bitti) return; kapi.lock()
        try { if (bitti) return; val l = Tarih.kisiler().map { it.q }; var hata = false
            for (x in l.chunked(150)) { var n = 0
                while (n < 3) try { val j = Depo.io { org.json.JSONObject(Depo.metin("https://query.wikidata.org/sparql?format=json&query=" + android.net.Uri.encode("SELECT ?o (SAMPLE(?r) AS ?f) WHERE { VALUES ?o { ${x.joinToString(" ") { "wd:$it" }} } ?o wdt:P18 ?r } GROUP BY ?o"), 60L * 86_400_000) { if ("bindings" !in it) error("Eksik liste"); it }).getJSONObject("results").getJSONArray("bindings") }
                    for (i in 0 until j.length()) j.getJSONObject(i).let { m[it.getJSONObject("o").getString("value").substringAfterLast('/')] = android.net.Uri.decode(it.getJSONObject("f").getString("value").substringAfterLast('/')) }; break }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { if (++n == 3) hata = true else kotlinx.coroutines.delay(2500L * n) } }
            bitti = !hata } finally { kapi.unlock() } } }

@Composable
private fun EskiResim(q: String, boy: Dp, siyahBeyaz: Boolean) { LaunchedEffect(Unit) { EskiFoto.al() }; val d = EskiFoto[q].orEmpty(); var yok by remember(q) { mutableStateOf(false) }; var deneme by remember(q) { mutableIntStateOf(0) }
    LaunchedEffect(yok) { if (yok && deneme < 3) { kotlinx.coroutines.delay(2500L * (deneme + 1)); deneme++; yok = false } }
    Box(Modifier.size(boy).clip(CircleShape).background(if (siyahBeyaz) Color(0xFF1C1C1C) else R_.kart2), contentAlignment = Alignment.Center) {
        if (d.isEmpty() || yok) Ikon(Ik.KISI, if (siyahBeyaz) Color(0xFF6B6B6B) else R_.soluk, boy * .56f)
        else AsyncImage(EskiFoto.adres(d, if (boy > 100.dp) 500 else 250), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -.75f), colorFilter = if (siyahBeyaz) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null, onError = { yok = true }) } }

@Composable
private fun Bayrak(v: Tarih.Veri, ulke: String, boy: Dp, m: Modifier = Modifier) { val b = Tarih.bayrak(v.ulke[ulke]); Box(m.width(boy * 1.3f), contentAlignment = Alignment.Center) { if (b.isNotEmpty()) Text(b, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { boy.toSp() }, maxLines = 1, softWrap = false) } }
/** Anma sayfalarındaki yas kurdelesi. */
@Composable
private fun Kurdele(boy: Dp, m: Modifier = Modifier) = androidx.compose.foundation.Canvas(m.size(boy * .72f, boy)) { val w = size.width; val h = size.height; val k = w * .235f
    fun serit(ayna: Boolean): androidx.compose.ui.graphics.Path {
        val x = { v: Float -> (if (ayna) 1f - v else v) * w }; val y = androidx.compose.ui.graphics.Path()
        y.moveTo(x(.13f), h * .97f); y.cubicTo(x(.38f), h * .66f, x(.86f), h * .46f, x(.84f), h * .24f); y.cubicTo(x(.83f), h * .10f, x(.68f), h * .075f, x(.5f), h * .075f); return y
    }
    val st = androidx.compose.ui.graphics.drawscope.Stroke(k, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    drawPath(serit(true), Color(0xFFB4B4B4), style = st); drawPath(serit(false), Color.Black, style = androidx.compose.ui.graphics.drawscope.Stroke(k * 1.35f)); drawContext.canvas.save(); drawContext.canvas.clipRect(0f, 0f, w, h * .22f); drawPath(serit(true), Color(0xFFB4B4B4), style = st); drawContext.canvas.restore(); drawPath(serit(false), Color(0xFFF2F2F2), style = st) }

private val BOSLUK = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp)

@Composable
fun TarihEkrani(geri: () -> Unit) { val r = R_; var sek by rememberSaveable { mutableIntStateOf(0) }; UstCubuk("Tarih", geri, { SeritSimge(Ik.KUPA) })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { Cip("Dünya Kupaları", sek == 0) { sek = 0 }; Cip("Efsaneler", sek == 1) { sek = 1 }; Cip("Anma", false) { Yol.git(Sayfa.AnmaS) } }
        if (sek == 0) Goster(yukle("wc") { Tarih.kupa() }) { v -> LazyColumn(Modifier.fillMaxSize(), contentPadding = BOSLUK) { item { Column(Modifier.kart(r).padding(vertical = 4.dp)) { v.kupalar.forEachIndexed { i, k -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
            Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.KupaS(k.yil)) }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("${k.yil}", Modifier.width(62.dp), boy = 20.sp, kalin = FontWeight.ExtraBold); Column(Modifier.weight(1f)) { Yazi(k.ilk[0], kalin = FontWeight.Bold); Yazi(k.ev, renk = r.soluk, boy = 12.sp) }; Bayrak(v, k.ilk[0], 28.dp) } } } } } }
        else Goster(yukle("kisi") { Tarih.kisiler().filter { it.olum.isEmpty() } to Tarih.kupa() }) { (l, v) -> val tr = l.filter { it.ulke == "Türkiye" }; var yalnizTr by rememberSaveable { mutableStateOf(false) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = BOSLUK) { item { Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { Cip("Dünya", !yalnizTr) { yalnizTr = false }; Cip("Türkiye", yalnizTr) { yalnizTr = true } } }
                kisiler(if (yalnizTr) tr else l, v, false) } }
    } }

private fun LazyListScope.kisiler(l: List<Tarih.Kisi>, v: Tarih.Veri, anma: Boolean) = itemsIndexed(l, key = { _, x -> x.q }) { i, k -> val r = R_; if (i > 0) if (anma) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF))) else Cizgi()
    Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.KisiS(k.q, k.olum.isNotEmpty())) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { EskiResim(k.q, 48.dp, anma); Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Yazi(k.ad, Modifier.weight(1f, false), if (anma) Color.White else r.yazi, kalin = FontWeight.SemiBold, satir = 2); if (anma) Kurdele(17.dp, Modifier.padding(start = 7.dp)) }; Yazi(listOf(Tarih.bayrak(v.ulke[k.ulke]), k.ulke).filter { it.isNotEmpty() }.joinToString(" "), renk = if (anma) Color(0xFF9A9A9A) else r.soluk, boy = 12.sp) }
        Yazi(k.yil, Modifier.padding(start = 8.dp), if (anma) Color(0xFF9A9A9A) else r.soluk, 13.sp) } }

private val ASAMA = listOf("Final", "Üçüncülük maçı", "Yarı final", "Çeyrek final", "Son 16", "Son 32", "Final grubu", "İkinci grup", "Grup")
@Composable
fun KupaEkrani(yil: Int, geri: () -> Unit) { val r = R_; UstCubuk("$yil Dünya Kupası", geri, { SeritSimge(Ik.KUPA) }, kapak = Kapak("", "", renk = Color(0xFF6B4E12) to Color(0xFFFFD66B), simge = Ik.KUPA)); var sek by rememberSaveable { mutableIntStateOf(0) }; var acik by rememberSaveable { mutableIntStateOf(-1) }; var takim by rememberSaveable { mutableStateOf("") }
    Goster(yukle("wc") { Tarih.kupa() }) { v -> val k = v.kupalar.first { it.yil == yil }; val mac = v.mac[yil].orEmpty(); val gol = v.gol[yil].orEmpty(); val kadro = v.kadro[yil].orEmpty(); val l = listOf("Maçlar", "Goller") + if (kadro.isEmpty()) emptyList() else listOf("Kadrolar")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = BOSLUK, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("bas") { Column(Modifier.kart(r).fillMaxWidth().padding(12.dp, 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) { for ((i, ad) in listOf(1 to "İkinci", 0 to "Şampiyon", 2 to "Üçüncü")) { val u = k.ilk.getOrElse(i) { "" }; Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Bayrak(v, u, if (i == 0) 54.dp else 36.dp); Yazi(u, boy = if (i == 0) 16.sp else 13.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); Yazi(ad, renk = if (i == 0) r.vurgu else r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold) } } }
                val f = mac.lastOrNull { it.asama == "Final" }; Yazi(f?.let { "Final: ${it.ev} ${it.se}-${it.sd} ${it.dep}${ek(it.ek)}" } ?: "Şampiyon dörtlü final grubunda belli oldu", Modifier.padding(top = 12.dp), kalin = FontWeight.Bold, hiza = TextAlign.Center, satir = 2); Yazi(f?.let { bic(tarihTs(it.tarih), "d MMMM yyyy") + ", " + it.sehir } ?: k.ev, Modifier.padding(top = 2.dp), r.soluk, 12.sp) } }
            item("sek") { Sekmeler(l, sek) { sek = it } }
            when (sek) {
                0 -> { fun LazyListScope.liste(ad: String, x: List<Tarih.KMac>) { if (x.isNotEmpty()) item(ad) { Column(Modifier.kart(r)) { Yazi(ad, Modifier.padding(14.dp, 11.dp), r.vurgu, 14.sp, FontWeight.Bold); x.forEach { m -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }; MacSatiri(v, m, gol[m.no].orEmpty(), acik == m.no) { acik = if (acik == m.no) -1 else m.no } } } } }
                    liste("Türkiye'nin maçları", mac.filter { it.ev == "Türkiye" || it.dep == "Türkiye" }.takeIf { it.isNotEmpty() }.orEmpty())
                    ASAMA.forEach { a -> val x = mac.filter { it.asama == a }; if (a == "Grup" || a == "İkinci grup") x.groupBy { it.grup }.toSortedMap().forEach { (g, y) -> liste(if (g.isEmpty()) "Grup maçları" else if (a == "Grup") "$g Grubu" else "İkinci tur, $g Grubu", y) } else liste(a, x) } }
                1 -> item("gol") { val say = gol.values.flatten().filter { it.tur != "k" }.groupBy { it.ad to it.takim }.mapValues { it.value.size }.entries.sortedByDescending { it.value }.take(40)
                    Column(Modifier.kart(r).padding(vertical = 4.dp)) { Yazi("${mac.size} maç, ${gol.values.sumOf { it.size }} gol", Modifier.padding(14.dp, 9.dp), r.soluk, 13.sp); say.forEach { (o, n) -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }; Row(Modifier.fillMaxWidth().padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Bayrak(v, o.second, 22.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Yazi(o.first, kalin = FontWeight.SemiBold); Yazi(o.second, renk = r.soluk, boy = 12.sp) }; Yazi("$n", boy = 18.sp, kalin = FontWeight.ExtraBold) } } } }
                else -> { val tk = kadro.map { it.takim }.distinct().sortedWith(compareBy({ it != "Türkiye" }, { k.ilk.indexOf(it).let { n -> if (n < 0) 9 else n } }, { it })); val s = takim.ifEmpty { tk.first() }
                    item("tk") { LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) { items(tk) { Cip(it, it == s) { takim = it } } } }
                    item("kad") { Column(Modifier.kart(r).padding(vertical = 4.dp)) { kadro.filter { it.takim == s }.sortedBy { "KDOF".indexOf(it.mevki) * 100 + (it.no.toIntOrNull() ?: 0) }.groupBy { it.mevki }.forEach { (m, x) -> Yazi(when (m) { "K" -> "Kaleciler"; "D" -> "Savunma"; "O" -> "Orta saha"; "F" -> "Forvet"; else -> "Diğer" }, Modifier.padding(start = 14.dp, top = 11.dp, bottom = 4.dp), r.vurgu, 13.sp, FontWeight.Bold)
                        x.forEach { o -> Row(Modifier.fillMaxWidth().padding(14.dp, 7.dp)) { Yazi(if (o.no == "0") "" else o.no, Modifier.width(32.dp), r.soluk, 14.sp, FontWeight.Bold); Yazi(o.ad, Modifier.weight(1f), kalin = FontWeight.Medium); val n = gol.values.flatten().count { it.ad == o.ad && it.takim == s && it.tur != "k" }; if (n > 0) Yazi("$n gol", renk = r.vurgu, boy = 13.sp, kalin = FontWeight.Bold) } } } } } }
            }
        } } }
private fun ek(e: String) = when { e.startsWith("p ") -> " (pen. ${e.drop(2).removeSuffix(" t")})"; e.startsWith("u") -> " (uz.)"; else -> "" }
@Composable
private fun MacSatiri(v: Tarih.Veri, m: Tarih.KMac, g: List<Tarih.KGol>, acik: Boolean, bas: () -> Unit) { val r = R_; val a = m.se.toIntOrNull() ?: 0; val b = m.sd.toIntOrNull() ?: 0
    Column(Modifier.fillMaxWidth().clickable(onClick = bas).padding(12.dp, 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Yazi(m.ev, Modifier.weight(1f), if (a < b) r.soluk else r.yazi, 14.sp, FontWeight.SemiBold, TextAlign.End, 2); Spacer(Modifier.width(5.dp)); Bayrak(v, m.ev, 20.dp); Yazi("$a - $b", Modifier.width(54.dp), boy = 16.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.Center); Bayrak(v, m.dep, 20.dp); Spacer(Modifier.width(5.dp)); Yazi(m.dep, Modifier.weight(1f), if (b < a) r.soluk else r.yazi, 14.sp, FontWeight.SemiBold, satir = 2) }
        Yazi(bic(tarihTs(m.tarih), "d MMMM") + ", " + m.sehir + ek(m.ek) + if (m.ek.endsWith("t")) " tekrar maçı" else "", Modifier.fillMaxWidth().padding(top = 3.dp), r.soluk, 11.sp, hiza = TextAlign.Center)
        if (acik) { if (g.isEmpty()) Yazi("Gol yok.", Modifier.fillMaxWidth().padding(top = 6.dp), r.soluk, 12.sp, hiza = TextAlign.Center); g.forEach { x -> val ev = x.takim == m.ev; Yazi("${x.dk}' ${x.ad}" + when (x.tur) { "p" -> " (P)"; "k" -> " (K.K.)"; else -> "" }, Modifier.fillMaxWidth().padding(top = 4.dp, start = if (ev) 8.dp else 0.dp, end = if (ev) 0.dp else 8.dp), r.yazi, 12.sp, hiza = if (ev) TextAlign.Start else TextAlign.End) } } } }

/** Siyah sayfada üst çubuktaki saat ve pil açık renk olur; çıkınca eski hâline döner. */
@Composable
private fun SiyahUst() { val w = (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)?.window ?: return; val g = androidx.compose.ui.platform.LocalView.current; val acik = !R_.koyu
    DisposableEffect(Unit) { val c = androidx.core.view.WindowCompat.getInsetsController(w, g); c.isAppearanceLightStatusBars = false; c.isAppearanceLightNavigationBars = false; onDispose { c.isAppearanceLightStatusBars = acik; c.isAppearanceLightNavigationBars = acik } } }

@Composable
fun AnmaEkrani(geri: () -> Unit) { SiyahUst()
    Column(Modifier.fillMaxSize()) { Row(Modifier.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { SeritDugme(Ik.GERI, Color.White, Color(0x22FFFFFF), geri); Yazi("Anma", Modifier.padding(start = 14.dp), Color.White, 24.sp, FontWeight.ExtraBold) }
        Goster(yukle("anma") { Tarih.kisiler().filter { it.olum.isNotEmpty() } to Tarih.kupa() }) { (l, v) -> val c = Calendar.getInstance(); val gun = "-%02d-%02d".format(Locale.ROOT, c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)); val bugun = l.filter { it.olum.endsWith(gun) && gun != "-01-01" }; var tr by rememberSaveable { mutableStateOf(true) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp)) {
                if (bugun.isNotEmpty()) { item { Yazi("Bugün ölüm yıl dönümü", Modifier.padding(top = 6.dp, bottom = 4.dp), Color(0xFF9A9A9A), 14.sp, FontWeight.SemiBold) }; kisiler(bugun, v, true) }
                item { Row(Modifier.padding(top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Unutulmayanlar", Modifier.weight(1f), Color(0xFF9A9A9A), 14.sp, FontWeight.SemiBold); listOf("Türkiye" to true, "Dünya" to false).forEach { (a, x) -> Yazi(a, Modifier.padding(start = 6.dp).clip(CircleShape).background(if (tr == x) Color(0xFF2C2C2C) else Color.Transparent).clickable { tr = x }.padding(13.dp, 7.dp), if (tr == x) Color.White else Color(0xFF9A9A9A), 13.sp, FontWeight.SemiBold) } } }
                kisiler(l.filter { (it.ulke == "Türkiye") == tr && it !in bugun }, v, true) } } } }

@Composable
fun KisiEkrani(q: String, anma: Boolean, geri: () -> Unit) { val r = R_; if (anma) SiyahUst()
    Goster(yukle("kisi$q") { Tarih.kisiler().first { it.q == q } to Tarih.kupa() }) { (k, v) -> if (!anma) UstCubuk(k.ad, geri, null); val ak = if (anma) Color.White else r.yazi; val so = if (anma) Color(0xFFA8A8A8) else r.soluk; val c = androidx.compose.ui.platform.LocalContext.current
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (anma) item { Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) { SeritDugme(Ik.GERI, Color.White, Color(0x22FFFFFF), geri) } }
            item { Spacer(Modifier.height(if (anma) 6.dp else 14.dp)); Box(Modifier.border(1.dp, if (anma) Color(0xFF444444) else Color.Transparent, CircleShape)) { EskiResim(k.q, 190.dp, anma) }
                if (anma) Kurdele(38.dp, Modifier.padding(top = 18.dp)); Text(k.ad, Modifier.fillMaxWidth().padding(top = if (anma) 10.dp else 22.dp), ak, 34.sp, fontFamily = if (anma) FontFamily.Serif else null, fontWeight = if (anma) FontWeight.Normal else FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 40.sp)
                Yazi(k.tarih(k.dogum) + if (k.yer.isNotEmpty()) ", ${k.yer}" else "", Modifier.padding(top = 10.dp), so, 15.sp, hiza = TextAlign.Center, satir = 2); if (anma) Yazi(k.tarih(k.olum), Modifier.padding(top = 5.dp), so, 15.sp)
                if (anma) { Box(Modifier.padding(vertical = 20.dp).width(54.dp).height(1.dp).background(Color(0xFF777777))); k.yas?.let { Yazi("$it yaşında aramızdan ayrıldı", renk = so, boy = 14.sp) } }
                Yazi(listOf(k.mevki.replaceFirstChar { it.titlecase(TR) }, Tarih.bayrak(v.ulke[k.ulke]) + " " + k.ulke).filter { it.isNotBlank() }.joinToString("   "), Modifier.padding(top = 12.dp, bottom = 20.dp), so, 14.sp) }
            if (k.kulup.isNotEmpty()) { item { Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { Spacer(Modifier.weight(1f)); Yazi("Maç", Modifier.width(48.dp), so, 12.sp, hiza = TextAlign.End); Yazi("Gol", Modifier.width(48.dp), so, 12.sp, hiza = TextAlign.End) } }
                items(k.kulup) { x -> Column { Box(Modifier.fillMaxWidth().height(1.dp).background(if (anma) Color(0x22FFFFFF) else r.cizgi)); Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(if (x.bas == x.son || x.son.isEmpty()) x.bas else "${x.bas} - ${x.son}", Modifier.width(98.dp), so, 13.sp); Yazi(x.temiz + if (x.milli) " (milli takım)" else "", Modifier.weight(1f), ak, 14.sp, FontWeight.SemiBold, satir = 2); Yazi(x.mac, Modifier.width(48.dp), so, 14.sp, hiza = TextAlign.End); Yazi(x.gol, Modifier.width(48.dp), ak, 14.sp, FontWeight.Bold, TextAlign.End) } } } }
            item { val d = EskiFoto[k.q].orEmpty(); Yazi("Bilgiler: Wikidata" + if (d.isEmpty()) "" else "\nFotoğraf: Wikimedia Commons, sahibi ve lisansı için dokun", Modifier.fillMaxWidth().clickable(d.isNotEmpty()) { runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://commons.wikimedia.org/wiki/File:" + android.net.Uri.encode(d.replace(' ', '_'))))) } }.padding(top = 20.dp), so.copy(alpha = .7f), 11.sp, hiza = TextAlign.Center, satir = 3) } } } }
