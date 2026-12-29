package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.TimeZone

/** Sporun üç boyutlu simgesi (Microsoft Fluent Emoji, MIT; futbol ve voleybol topunun rengi değiştirildi). */
@Composable
fun SporIkon(i: Int, boy: androidx.compose.ui.unit.Dp) = coil.compose.AsyncImage("file:///android_asset/ikon/$i.png", null, Modifier.size(if (i == 3 || i == 4) boy * 1.32f else boy))
/** Her spor ayrı kutuda: üstte simgesi, altında adı. Seçilen kutu görünür yere kayar. */
@Composable
fun SporKutulari(m: Modifier = Modifier, bas: Int = 16, sec: (Int) -> Unit) { val r = R_; val d = androidx.compose.foundation.lazy.rememberLazyListState((Yol.spor - 1).coerceAtLeast(0)); LaunchedEffect(Yol.spor) { val g = d.layoutInfo.visibleItemsInfo.firstOrNull { it.index == Yol.spor }; if (g == null || g.offset < 0 || g.offset + g.size > d.layoutInfo.viewportEndOffset) d.animateScrollToItem((Yol.spor - 1).coerceAtLeast(0)) }
    androidx.compose.foundation.lazy.LazyRow(m, d, PaddingValues(horizontal = bas.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(SPORLAR.size) { i -> val s = Yol.spor == i; val k = RoundedCornerShape(20.dp)
        Column(Modifier.width(82.dp).height(82.dp).clip(k).background(if (s) r.vurgu.copy(alpha = if (r.koyu) .22f else .10f) else r.kart).border(1.5.dp, if (s) r.vurgu else Color.Transparent, k).clickable { sec(i) }.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) { SporIkon(i, 34.dp) }; val iki = ' ' in SPORLAR[i] && SPORLAR[i].length > 9
            androidx.compose.material3.Text(SPORLAR[i], Modifier.padding(top = 4.dp), if (s) (if (r.koyu) Color.White else r.vurgu) else r.yazi, if (iki) 10.5.sp else 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 12.sp) } } } }
val SPORLAR = listOf("Futbol", "Basketbol", "Voleybol", "Formula 1", "MotoGP", "Tenis", "UFC", "Amerikan Futbolu", "At Yarışı")

// ---- Voleybol
data class VLig(val kod: String, val kadin: Boolean, val ad: String, val tablo: Boolean = false) { val id get() = kod + if (kadin) "K" else "E" }
data class VSira(val sira: Int, val takim: Takim, val o: Int, val g: Int, val m: Int, val p: Int, val a: Int, val v: Int, val sayi: String, val setler: List<Int>, val renk: Color?, val grup: String = "")
data class VMac(val lig: VLig, val ts: Long, val saatsiz: Boolean, val ev: Takim, val dep: Takim, val se: Int?, val sd: Int?, val hukmen: Boolean, val salon: String, val yer: String, val tv: String, val hafta: Int, val tur: String, val grup: String) { val bitti get() = se != null }
class VVeri(val sira: Map<String, List<VSira>>, val maclar: List<VMac>)
val VLIGLER = listOf(VLig("VSL", true, "Sultanlar Ligi", true), VLig("SGEL", false, "Efeler Ligi", true), VLig("CL", true, "Kadınlar Şampiyonlar Ligi"), VLig("CL", false, "Erkekler Şampiyonlar Ligi"), VLig("CC", true, "Kadınlar CEV Kupası"), VLig("CC", false, "Erkekler CEV Kupası"),
    VLig("CH", true, "Kadınlar Challenge Kupası"), VLig("CH", false, "Erkekler Challenge Kupası"), VLig("CWC", true, "Kadınlar Dünya Kulüpler Şampiyonası"), VLig("CWC", false, "Erkekler Dünya Kulüpler Şampiyonası"), VLig("EC", true, "Kadınlar Avrupa Şampiyonası"), VLig("EC", false, "Erkekler Avrupa Şampiyonası"),
    VLig("ASKV", true, "Kadınlar Kupa Voley"), VLig("ASKV", false, "Erkekler Kupa Voley"), VLig("ASŞK", true, "Kadınlar Şampiyonlar Kupası"), VLig("ASŞK", false, "Erkekler Şampiyonlar Kupası"), VLig("ACH1", true, "Kadınlar 1. Ligi", true), VLig("ACH1", false, "Erkekler 1. Ligi", true))

object Voley {
    private val KISALT = listOf("Belediyespor" to "Bld.", "Belediye Spor" to "Bld.", "Belediyesi Spor" to "Bld.", "Büyükşehir" to "BŞ.", "Hotels" to "", "Spor Kulübü" to "")
    private val YABANCI = setOf("MEDICANA", "DAIKIN", "WIND", "VOLLEY", "MAXIPIPE")
    private val BUYUK = setOf("İBB", "PTT", "TED", "DSİ", "TVF", "CV", "VC", "AXA", "THY", "MSK", "ON")
    private fun ad(s: String): String { var a = s.replace(Regex("\\s*\\([A-Z]{3}\\)$"), "").let { t -> t.split(" ").joinToString(" ") { if (it in BUYUK) it else if (t != s || it in YABANCI) it.lowercase(java.util.Locale.ENGLISH).split("-").joinToString("-") { x -> x.replaceFirstChar { c -> c.uppercase() } } else Tff.baslik(it) } }; if (a.length > 24) for ((x, y) in KISALT) a = a.replace(x, y); return a.replace(Regex("\\s+"), " ").trim() }
    private val yok = Regex("[^\\p{L}\\p{N}]")
    suspend fun al(): VVeri = Depo.io { oku(Depo.sporDosya("voleybol.tsv", 20 * 60_000L)) }
    private fun oku(s: String): VVeri {
        val r = s.lineSequence().map { it.split('\t') }.toList(); val logo = HashMap<String, String>(); val tab = LinkedHashMap<String, ArrayList<VSira>>()
        fun an(ad: String, kadin: Boolean) = (if (kadin) "K" else "E") + ad.uppercase(TR).replace(yok, "")
        fun takim(x: String, kadin: Boolean) = ad(x).let { Takim(0, it, it.replace(" ", "").take(3).uppercase(TR), logo[an(x, kadin)] ?: "", "") }
        for (p in r) if (p[0] == "P") { val k = p[1] == "VSL"; logo[an(p[3], k)] = p[4]; fun n(i: Int) = p.getOrNull(i)?.toIntOrNull() ?: 0
            tab.getOrPut(p[1] + if (k) "K" else "E") { ArrayList() } += VSira(n(2), takim(p[3], k), n(6), n(7), n(8), n(9), n(10), n(11), p.getOrElse(15) { "" }, (16..21).map { n(it) }, runCatching { Color(android.graphics.Color.parseColor(p[5])) }.getOrNull()) }
        val m = ArrayList<VMac>()
        for (p in r) if (p[0] == "M" && p.size >= 13) { val k = p[3] == "K"; val l = VLIGLER.firstOrNull { it.kod == p[2] && it.kadin == k } ?: continue
            val g = p[1].take(10).split("-").map { it.toInt() }; val sa = p[1].drop(11).split(":").mapNotNull { it.toIntOrNull() }
            val ts = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).run { clear(); set(g[0], g[1] - 1, g[2], sa.getOrElse(0) { 12 }, sa.getOrElse(1) { 0 }); timeInMillis }
            val sk = Regex("(\\d)\\s*-\\s*(\\d)").find(p[6]); m += VMac(l, ts, sa.size < 2, takim(p[4], k), takim(p[5], k), sk?.groupValues?.get(1)?.toInt(), sk?.groupValues?.get(2)?.toInt(), "H" in p[6].uppercase(TR), Tff.baslik(p[7]).replace("Tvf", "TVF"), Tff.baslik(p[8]), p[9], p[10].toIntOrNull() ?: 0, tur(p[11]), p[12]) }
        // 1. liglerin tablosu federasyonun sayfasında yok; sonuçlardan hesaplanır (3-0 ve 3-1: 3 puan, 3-2: 2-1)
        for (l in VLIGLER.filter { it.kod == "ACH1" }) tab[l.id] = ArrayList(m.filter { it.lig == l && it.bitti }.groupBy { it.grup }.toSortedMap().flatMap { (gr, x) -> hesap(x, gr) })
        return VVeri(tab, m.sortedBy { it.ts })
    }
    private fun tur(s: String) = when (s) { "LE", "" -> ""; "GRUP" -> "Grup"; "ÇEYREK FİNAL" -> "Çeyrek final"; "YARI FİNAL" -> "Yarı final"; "FİNAL" -> "Final"; "3./4." -> "Üçüncülük"; "1/8 FİNAL" -> "Son 16"; "1/16 FİNAL" -> "Son 32"; "1/32 FİNAL" -> "Son 64"; else -> Tff.baslik(s).replace("Raund", "tur") }
    private fun hesap(l: List<VMac>, gr: String): List<VSira> { class H(val t: Takim) { var o = 0; var g = 0; var p = 0; var a = 0; var v = 0; val s = IntArray(6) }
        val h = LinkedHashMap<String, H>()
        for (m in l) for (ev in listOf(true, false)) { val t = if (ev) m.ev else m.dep; val a = (if (ev) m.se else m.sd)!!; val b = (if (ev) m.sd else m.se)!!; val x = h.getOrPut(t.ad) { H(t) }
            x.o++; x.a += a; x.v += b; if (a > b) { x.g++; x.p += if (b == 2) 2 else 3; x.s[b.coerceIn(0, 2)]++ } else { x.p += if (a == 2) 1 else 0; x.s[5 - a.coerceIn(0, 2)]++ } }
        return h.values.sortedWith(compareByDescending<H> { it.g }.thenByDescending { it.p }.thenByDescending { it.a.toFloat() / maxOf(1, it.v) }).mapIndexed { i, x -> VSira(i + 1, x.t, x.o, x.g, x.o - x.g, x.p, x.a, x.v, "", x.s.toList(), null, gr) } }
    private fun sade(s: String) = s.lowercase(TR).replace(yok, "")
    fun favori(t: Takim) = Depo.favoriler.any { val a = sade(it.ad); a.length > 3 && sade(t.ad).startsWith(a) }
}

@Composable
private fun VSatir(m: VMac, simdi: Long, bilgi: Boolean = true) { val r = R_
    TekSatir(m.ev, m.dep, m.se, m.sd, if (m.bitti) (if (m.hukmen) "Hükmen" else "MS") else if (m.saatsiz) "Saat ?" else if (simdi > m.ts + 3 * 3_600_000L) "Sonuç bekleniyor" else saat(m.ts), false, m.bitti) { }
    if (bilgi && !m.bitti) listOf(m.tv, m.salon).filter { it.isNotEmpty() }.joinToString("  ·  ").let { if (it.isNotEmpty()) Yazi(it, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 9.dp), r.soluk, 11.sp, hiza = TextAlign.Center) }
}

@Composable
fun VoleyGunu(simdi: Long) { val r = R_
    Goster(yukle("voley") { Voley.al() }) { v -> val gun = v.maclar.filter { gunBasi(it.ts) == Gun.secili }; val fav = gun.filter { Voley.favori(it.ev) || Voley.favori(it.dep) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (fav.isNotEmpty()) item("fav") { Column(Modifier.kart(r)) { LigBasligi("", "Takımların", fav.size, 0, Ik.YILDIZ_DOLU) { }; fav.forEach { VSatir(it, simdi) } } }
            VLIGLER.forEach { l -> val x = gun.filter { it.lig == l } - fav.toSet(); if (x.isNotEmpty()) item(l.id) { Column(Modifier.kart(r)) { LigBasligi("", l.ad, x.size, 0, Ik.ILERI) { Yol.git(Sayfa.VLigS(l)) }; x.forEach { VSatir(it, simdi) } } } }
            if (gun.isEmpty()) item("bos") { val s = v.maclar.firstOrNull { it.ts > Gun.secili && !it.bitti }; Bos("Bu gün için voleybol maçı yok.", dugme = s?.let { "Sıradaki maçlar, " + bic(it.ts, "d MMMM") }) { s?.let { Gun.secili = gunBasi(it.ts) } } }
        } } }

@Composable
fun VLigListesi() { val r = R_
    Column(Modifier.kart(r).padding(vertical = 4.dp)) { VLIGLER.forEachIndexed { i, x -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
        Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.VLigS(x)) }.padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(r.kart2), contentAlignment = Alignment.Center) { Ikon(if (x.tablo) Ik.LIG else Ik.KUPA, r.soluk, 18.dp) }; Spacer(Modifier.width(12.dp)); Yazi(x.ad, Modifier.weight(1f), kalin = FontWeight.SemiBold); Ikon(Ik.ILERI, r.soluk, 16.dp) } } } }

@Composable
fun VLigEkrani(l: VLig, geri: () -> Unit) { val r = R_; var sek by rememberSaveable { mutableIntStateOf(0) }; val simdi = simdiki()
    UstCubuk(l.ad, geri, { SeritSimge(if (l.tablo) Ik.LIG else Ik.KUPA) }, kapak = Kapak("", "Voleybol", renk = Color(0xFF1B4E9B) to Color(0xFFF2C230), simge = if (l.tablo) Ik.LIG else Ik.KUPA))
    Goster(yukle(l) { Voley.al() }) { v -> val mac = v.maclar.filter { it.lig == l }; val tab = v.sira[l.id].orEmpty(); val fik = !l.tablo || sek == 1
        // Maçlar hafta ya da güne göre; liste sıradaki maçtan açılır
        val gr = mac.groupBy { if (it.hafta > 0 && l.kod != "ACH1") "${it.hafta}. hafta" else listOf(bic(it.ts, "d MMMM EEEE"), it.tur).filter { x -> x.isNotEmpty() }.joinToString("  ·  ") }.toList().sortedBy { (_, x) -> x.first().hafta.takeIf { it > 0 && l.kod != "ACH1" }?.toLong() ?: x.first().ts }
        val sirada = mac.firstOrNull { !it.bitti && it.ts > simdi - 6 * 3_600_000L }; val ilk = gr.indexOfFirst { (_, x) -> sirada in x }.let { if (it < 0) (gr.size - 1).coerceAtLeast(0) else it }; val kay = rememberLazyListState()
        LaunchedEffect(fik) { if (fik) kay.scrollToItem(ilk) else kay.scrollToItem(0) }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (l.tablo) Sekmeler(listOf("Puan", "Fikstür"), sek, Modifier.padding(vertical = 8.dp)) { sek = it }
            LazyColumn(Modifier.fillMaxSize(), kay, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!fik) tab.groupBy { it.grup }.forEach { (g, x) -> item("t$g") { if (g.isNotEmpty()) Yazi("$g Grubu", Modifier.padding(start = 6.dp, bottom = 6.dp), kalin = FontWeight.Bold); VTablo(x) } }
                else gr.forEach { (ad, x) -> item(ad) { Column(Modifier.kart(r)) { Yazi(ad, Modifier.padding(14.dp, 11.dp), boy = 14.sp, kalin = FontWeight.Bold); x.groupBy { gunBasi(it.ts) }.forEach { (g, y) -> if (x.first().hafta > 0 && l.kod != "ACH1") Yazi(bic(g, "d MMMM EEEE"), Modifier.padding(start = 14.dp, top = 4.dp, bottom = 2.dp), r.soluk, 12.sp, FontWeight.SemiBold); y.forEach { VSatir(it, simdi) } } } } }
                if (fik && gr.isEmpty()) item { Bos("Maç yok.") }
            } } } }

@Composable
private fun VTablo(l: List<VSira>) { val r = R_; var genis by rememberSaveable { mutableStateOf(false) }
    val bas = if (genis) listOf("3-0", "3-1", "3-2", "2-3", "1-3", "0-3") else listOf("O", "G", "M", "SET", "P"); fun en(k: String) = if (genis) 30.dp else if (k == "SET") 46.dp else 27.dp
    Column(Modifier.kart(r).padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(if (genis) "Puan durumu" else "Maç skorları", Modifier.weight(1f).clickable { genis = !genis }, r.vurgu, 12.sp, FontWeight.Bold); bas.forEach { Yazi(it, Modifier.width(en(it)), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.Center) } }
        l.forEach { s -> Box(Modifier.padding(horizontal = 12.dp)) { Cizgi() }
            Row(Modifier.fillMaxWidth().background(if (Voley.favori(s.takim)) r.vurgu.copy(alpha = .11f) else Color.Transparent).height(43.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(s.renk ?: Color.Transparent)); Yazi("${s.sira}", Modifier.width(28.dp), boy = 13.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); Logo(s.takim, 24.dp); Spacer(Modifier.width(8.dp)); Yazi(s.takim.ad, Modifier.weight(1f), boy = 14.sp, kalin = FontWeight.Medium)
                if (genis) s.setler.forEach { Yazi("$it", Modifier.width(30.dp), if (it == 0) r.soluk else r.yazi, 13.sp, hiza = TextAlign.Center) }
                else bas.forEach { k -> Yazi(when (k) { "O" -> "${s.o}"; "G" -> "${s.g}"; "M" -> "${s.m}"; "SET" -> "${s.a}-${s.v}"; else -> "${s.p}" }, Modifier.width(en(k)), if (k == "P") r.yazi else r.soluk, if (k == "P") 15.sp else 13.sp, if (k == "P") FontWeight.ExtraBold else FontWeight.Normal, TextAlign.Center) } } }
        if (l.any { it.renk != null }) Yazi("Sıralama önce galibiyet sayısına göre yapılır.", Modifier.padding(14.dp, 9.dp), r.soluk, 12.sp)
    } }

// ---- Formula 1
data class FYaris(val no: Int, val ad: String, val bayrak: String, val sehir: String, val pist: String, val ts: Long, val seans: List<Pair<String, Long>>, val sonuc: List<FSonuc>, val sprint: List<FSonuc> = emptyList())
data class FSonuc(val sira: String, val ad: String, val takim: String, val renk: Color, val sure: String, val puan: String, val grid: Int, val hizli: Boolean)
data class FPilot(val sira: String, val ad: String, val no: String, val takim: String, val renk: Color, val puan: String, val galip: Int)
class FVeri(val yil: Int, val yarislar: List<FYaris>, val pilotlar: List<FPilot>, val takimlar: List<FPilot>)

object Formula {
    private val RENK = mapOf("mercedes" to 0xFF27F4D2, "ferrari" to 0xFFE8002D, "red_bull" to 0xFF3671C6, "mclaren" to 0xFFFF8000, "rb" to 0xFF6692FF, "alpine" to 0xFFFF87BC, "haas" to 0xFFB6BABD, "audi" to 0xFFBB0A30, "williams" to 0xFF64C4FF, "aston_martin" to 0xFF229971, "cadillac" to 0xFFC9A24B, "Ducati" to 0xFFD8001D, "Aprilia" to 0xFF35B27D, "KTM" to 0xFFFF6A00, "Honda" to 0xFFB5121B, "Yamaha" to 0xFF2F62E8)
    private val ULKE = mapOf("Australia" to "AU", "China" to "CN", "Japan" to "JP", "USA" to "US", "Canada" to "CA", "Monaco" to "MC", "Spain" to "ES", "Austria" to "AT", "UK" to "GB", "Belgium" to "BE", "Hungary" to "HU", "Netherlands" to "NL", "Italy" to "IT", "Azerbaijan" to "AZ", "Malaysia" to "MY", "Singapore" to "SG", "Mexico" to "MX", "Brazil" to "BR", "Qatar" to "QA", "UAE" to "AE", "Bahrain" to "BH", "Saudi Arabia" to "SA", "Turkey" to "TR", "Türkiye" to "TR", "Portugal" to "PT", "France" to "FR", "Germany" to "DE", "Thailand" to "TH", "Argentina" to "AR", "Indonesia" to "ID", "United States" to "US", "United Kingdom" to "GB", "Great Britain" to "GB", "Czechia" to "CZ", "Czech Republic" to "CZ", "San Marino" to "SM", "India" to "IN", "Kazakhstan" to "KZ", "Finland" to "FI")
    private val TR_AD = mapOf("AU" to "Avustralya", "CN" to "Çin", "JP" to "Japonya", "US" to "Amerika", "ES" to "İspanya", "AT" to "Avusturya", "GB" to "Britanya", "HU" to "Macaristan", "NL" to "Hollanda", "IT" to "İtalya", "MY" to "Malezya", "BR" to "Brezilya", "QA" to "Katar", "PT" to "Portekiz", "FR" to "Fransa", "DE" to "Almanya", "TH" to "Tayland", "AR" to "Arjantin", "ID" to "Endonezya", "CZ" to "Çekya", "SM" to "San Marino", "IN" to "Hindistan", "KZ" to "Kazakistan", "FI" to "Finlandiya")
    private val BOLGE = mapOf("Catalunya" to "Katalonya", "Catalonia" to "Katalonya", "Aragon" to "Aragon", "Valencia" to "Valensiya", "San Marino" to "San Marino")
    private val AD = mapOf("Australian" to "Avustralya", "Chinese" to "Çin", "Japanese" to "Japonya", "Canadian" to "Kanada", "Monaco" to "Monako", "Barcelona" to "Barselona", "Austrian" to "Avusturya", "British" to "Britanya", "Belgian" to "Belçika", "Hungarian" to "Macaristan", "Dutch" to "Hollanda", "Italian" to "İtalya", "Spanish" to "İspanya", "Azerbaijan" to "Azerbaycan",
        "Singapore" to "Singapur", "United States" to "ABD", "Mexico City" to "Meksika", "Brazilian" to "Brezilya", "São Paulo" to "Brezilya", "Qatar" to "Katar", "Abu Dhabi" to "Abu Dabi", "Bahrain" to "Bahreyn", "Saudi Arabian" to "Suudi Arabistan", "Turkish" to "Türkiye", "Portuguese" to "Portekiz", "French" to "Fransa", "German" to "Almanya", "Emilia Romagna" to "Emilia Romagna")
    private val SEANS = mapOf("FirstPractice" to "1. antrenman", "SecondPractice" to "2. antrenman", "ThirdPractice" to "3. antrenman", "SprintQualifying" to "Sprint sıralama", "Sprint" to "Sprint", "Qualifying" to "Sıralama turları", "PR" to "Antrenman", "Q1" to "1. sıralama", "Q2" to "2. sıralama", "SPR" to "Sprint")
    private fun utc(s: String): Long { val g = s.take(10).split("-").map { it.toInt() }; val sa = s.drop(11).split(":").mapNotNull { it.toIntOrNull() }; return Calendar.getInstance(TimeZone.getTimeZone("UTC")).run { clear(); set(g[0], g[1] - 1, g[2], sa.getOrElse(0) { 12 }, sa.getOrElse(1) { 0 }); timeInMillis } }
    private fun takim(s: String) = s.replace(" F1 Team", "").let { if (it == "RB") "Racing Bulls" else it }
    private fun renk(id: String) = Color(RENK[id] ?: 0xFF8A96A5)
    private fun durum(s: String) = when { s.startsWith("+") && "Lap" in s -> s.substringBefore(" ") + " tur"; s == "Lapped" -> "Tur yedi"; s == "Retired" || s.isEmpty() -> "Yarış dışı"; s == "Disqualified" -> "Diskalifiye"; s == "Did not start" || s == "NOTSTARTED" -> "Başlamadı"; s in setOf("OUTSTND", "NOTFINISHFIRST", "NOTFINISHED") -> "Yarış dışı"; s == "DISQUALIFIED" -> "Diskalifiye"; s == "+0.000" -> ""; else -> s }
    suspend fun al(moto: Boolean): FVeri = Depo.io { val r = Depo.sporDosya(if (moto) "motogp.tsv" else "f1.tsv", 30 * 60_000L).lineSequence().map { it.split('\t') }.toList()
        fun sonuc(h: String) = r.filter { it[0] == h }.groupBy({ it[1].toInt() }) { FSonuc(it[2], it[3], takim(it[4]), renk(it[5]), durum(it[6]), it[7], it[8].toIntOrNull() ?: 0, it.getOrNull(9) == "1") }
        val son = sonuc("R"); val spr = sonuc("S")
        FVeri(r.first { it[0] == "V" }[1].toInt(), r.filter { it[0] == "Y" }.map { p -> val k = p[2].substringBefore(" Grand Prix"); FYaris(p[1].toInt(), (if (moto) BOLGE.entries.firstOrNull { it.key in p[2] }?.value ?: ULKE[p[3]]?.let { TR_AD[it] } ?: p[3] else AD[k] ?: k) + " GP", ULKE[p[3]]?.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }?.joinToString("") ?: "", p[4], p[5], utc(p[6]), p.drop(7).filter { "=" in it }.map { (SEANS[it.substringBefore("=")] ?: "") to utc(it.substringAfter("=").trim()) }.sortedBy { it.second }, son[p[1].toInt()].orEmpty(), spr[p[1].toInt()].orEmpty()) },
            r.filter { it[0] == "D" }.map { FPilot(it[1], it[2], it[4], takim(it[6]), renk(it[7]), it[8], it[9].toInt()) }, r.filter { it[0] == "C" }.map { FPilot(it[1], takim(it[2]), "", "", renk(it[3]), it[4], it[5].toInt()) }) }
}

@Composable
fun FormulaEkrani(moto: Boolean = false) { val r = R_; var sek by rememberSaveable { mutableIntStateOf(0) }; var acik by rememberSaveable { mutableIntStateOf(-1) }; val simdi = simdiki(30_000)
    Goster(yukle("f1", moto) { Formula.al(moto) }) { v -> val sira = v.yarislar.firstOrNull { it.sonuc.isEmpty() && it.ts > simdi - 3 * 3_600_000L }; val son = v.yarislar.lastOrNull { it.sonuc.isNotEmpty() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("ust") { val ak = Color.White; val so = Color(0xCCFFFFFF)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(r.afis).padding(18.dp)) {
                    if (sira != null) { Yazi("${sira.no}. yarış  ·  ${sira.sehir}", renk = so, boy = 13.sp); Yazi("${sira.bayrak} ${sira.ad}", Modifier.padding(top = 4.dp), ak, 26.sp, FontWeight.ExtraBold); Yazi(bic(sira.ts, if (moto) "d MMMM EEEE" else "d MMMM EEEE, HH:mm"), Modifier.padding(top = 3.dp), so, 14.sp)
                        sira.seans.filter { it.second > simdi - 3_600_000L }.forEach { (a, t) -> Row(Modifier.fillMaxWidth().padding(top = 9.dp)) { Yazi(a, Modifier.weight(1f), so, 14.sp); Yazi(bic(t, if (moto) "d MMM EEE" else "d MMM EEE HH:mm"), renk = ak, boy = 14.sp, kalin = FontWeight.SemiBold) } } }
                    else { Yazi("${v.yil} sezonu bitti", renk = so, boy = 13.sp); v.pilotlar.firstOrNull()?.let { Yazi(it.ad, Modifier.padding(top = 4.dp), ak, 26.sp, FontWeight.ExtraBold); Yazi("Dünya şampiyonu, ${it.puan} puan, ${it.galip} galibiyet", Modifier.padding(top = 3.dp), so, 14.sp) }; v.takimlar.firstOrNull()?.let { Yazi("${if (moto) "Markalar" else "Takımlar"} şampiyonu ${it.ad}, ${it.puan} puan", Modifier.padding(top = 3.dp), so, 14.sp) }; Yazi("Yeni sezon takvimi açıklanınca burada görünecek.", Modifier.padding(top = 9.dp), so, 12.sp) } } }
            item("sek") { Sekmeler(if (moto) listOf("Yarışlar", "Sürücüler", "Markalar") else listOf("Yarışlar", "Pilotlar", "Takımlar"), sek) { sek = it } }
            if (sek == 0) (if (sira == null) v.yarislar.reversed() else v.yarislar).forEach { y -> item("y${y.no}") { val ac = acik == y.no || acik == -1 && y == son
                Column(Modifier.kart(r).clickable { acik = if (ac) 0 else y.no }.padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(y.bayrak, Modifier.width(38.dp), boy = 25.sp); Column(Modifier.weight(1f).padding(start = 6.dp)) { Yazi(y.ad, kalin = FontWeight.Bold); Yazi(y.sonuc.firstOrNull()?.let { "Kazanan ${it.ad}" } ?: y.pist, renk = r.soluk, boy = 12.sp) }
                        Yazi(bic(y.ts, if (y.sonuc.isEmpty() && !moto) "d MMM HH:mm" else "d MMM"), renk = r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold); Spacer(Modifier.width(8.dp)); Ikon(if (ac) Ik.YUKARI else Ik.ASAGI, r.soluk, 16.dp) }
                    if (ac) { if (y.sonuc.isEmpty()) (y.seans + ("Yarış" to y.ts)).forEach { (a, t) -> Row(Modifier.fillMaxWidth().padding(14.dp, 6.dp)) { Yazi(a, Modifier.weight(1f), r.soluk, 14.sp); Yazi(bic(t, if (moto) "d MMM EEE" else "d MMM EEE HH:mm"), boy = 14.sp, kalin = FontWeight.SemiBold) } }
                        listOf("" to y.sonuc, "Sprint" to y.sprint).filter { it.second.isNotEmpty() }.forEach { (bs, ls) -> if (bs.isNotEmpty()) Yazi(bs, Modifier.padding(start = 14.dp, top = 14.dp, bottom = 7.dp), kalin = FontWeight.Bold); ls.forEach { s -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(s.sira, Modifier.width(26.dp), boy = 14.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); Box(Modifier.padding(horizontal = 8.dp).width(4.dp).height(24.dp).clip(CircleShape).background(s.renk))
                                Column(Modifier.weight(1f)) { Yazi(s.ad, boy = 14.sp, kalin = FontWeight.SemiBold); Yazi(s.takim + (if (moto) "" else if (s.grid > 0) ", ${s.grid}. başladı" else ", pitten başladı") + if (s.hizli) ", en hızlı tur" else "", renk = r.soluk, boy = 11.sp) }
                                Yazi(s.sure, renk = r.soluk, boy = 12.sp); Yazi(if (s.puan == "0") "" else s.puan, Modifier.width(32.dp), boy = 14.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.End) } } } }
                } } }
            else item("tab$sek") { val l = if (sek == 1) v.pilotlar else v.takimlar; Column(Modifier.kart(r).padding(vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp, 7.dp)) { Yazi(if (moto) (if (sek == 1) "Sürücü" else "Marka") else if (sek == 1) "Pilot" else "Takım", Modifier.weight(1f), r.soluk, 12.sp, FontWeight.SemiBold); Yazi("Galibiyet", Modifier.width(64.dp), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.Center); Yazi("Puan", Modifier.width(48.dp), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.End) }
                l.forEach { p -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                    Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(p.sira, Modifier.width(26.dp), boy = 14.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); Box(Modifier.padding(horizontal = 8.dp).width(4.dp).height(28.dp).clip(CircleShape).background(p.renk))
                        Column(Modifier.weight(1f)) { Yazi(p.ad, kalin = FontWeight.SemiBold); if (p.takim.isNotEmpty()) Yazi(p.takim + if (p.no.isNotEmpty()) "  ·  ${p.no}" else "", renk = r.soluk, boy = 12.sp) }; Yazi(if (p.galip > 0) "${p.galip}" else "", Modifier.width(64.dp), r.soluk, 14.sp, hiza = TextAlign.Center); Yazi(p.puan, Modifier.width(48.dp), boy = 16.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.End) } } } }
        } } }
