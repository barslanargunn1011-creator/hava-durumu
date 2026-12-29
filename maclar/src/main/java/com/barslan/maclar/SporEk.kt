package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import java.util.Locale

private suspend fun satirlar(ad: String) = Depo.io { Depo.sporDosya(ad, 20 * 60_000L).lineSequence().filter { it.isNotEmpty() }.map { it.split('\t') }.toList() }
private val IOC = mapOf("GER" to "DE", "SUI" to "CH", "NED" to "NL", "CRO" to "HR", "DEN" to "DK", "GRE" to "GR", "POR" to "PT", "RSA" to "ZA", "CHI" to "CL", "SLO" to "SI", "BUL" to "BG", "LAT" to "LV", "TPE" to "TW", "INA" to "ID", "MAS" to "MY", "PHI" to "PH", "PAR" to "PY", "URU" to "UY", "UAE" to "AE", "KSA" to "SA", "ALG" to "DZ", "VIE" to "VN", "PUR" to "PR", "GBR" to "GB")
private val ISO3 by lazy { Locale.getISOCountries().associateBy { runCatching { Locale("", it).isO3Country }.getOrDefault("") } }
private fun bayrak(k: String) = (IOC[k] ?: ISO3[k])?.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }?.joinToString("") ?: "🏳️"
private fun ulke(k: String) = (IOC[k] ?: ISO3[k])?.let { Locale("", it).getDisplayCountry(TR) } ?: k

/** Wikipedia kadrolarındaki ülke kodu (ENG, BRA) ya da İngilizce ülke adı. */
object Ulkeler { private val ada = mapOf("ENG" to ("İngiltere" to "ENG"), "SCO" to ("İskoçya" to "SCT"), "WAL" to ("Galler" to "WLS"), "NIR" to ("Kuzey İrlanda" to ""), "KOS" to ("Kosova" to "XK"), "KVX" to ("Kosova" to "XK"), "IRL" to ("İrlanda" to "IE"), "COD" to ("Demokratik Kongo" to "CD"), "USA" to ("ABD" to "US"),
        "ENGLAND" to ("İngiltere" to "ENG"), "SCOTLAND" to ("İskoçya" to "SCT"), "WALES" to ("Galler" to "WLS"), "NORTHERN IRELAND" to ("Kuzey İrlanda" to ""), "KOSOVO" to ("Kosova" to "XK"), "REPUBLIC OF IRELAND" to ("İrlanda" to "IE"), "UNITED STATES" to ("ABD" to "US"), "DR CONGO" to ("Demokratik Kongo" to "CD"), "IVORY COAST" to ("Fildişi Sahili" to "CI"), "CAPE VERDE" to ("Yeşil Burun Adaları" to "CV"), "CZECH REPUBLIC" to ("Çekya" to "CZ"), "BOSNIA AND HERZEGOVINA" to ("Bosna Hersek" to "BA"), "TURKEY" to ("Türkiye" to "TR"), "SOUTH KOREA" to ("Güney Kore" to "KR"), "CHINA" to ("Çin" to "CN"))
    private val FIFA = mapOf("HAI" to "HT", "HON" to "HN", "GUA" to "GT", "CRC" to "CR", "ANG" to "AO", "CGO" to "CG", "NGA" to "NG", "NIG" to "NE", "GAM" to "GM", "GUI" to "GN", "GNB" to "GW", "EQG" to "GQ", "MAD" to "MG", "MTN" to "MR", "SEY" to "SC", "SUD" to "SD", "TAN" to "TZ", "TOG" to "TG", "ZAM" to "ZM", "ZIM" to "ZW", "BOT" to "BW", "BUR" to "BF", "BFA" to "BF", "CTA" to "CF", "CHA" to "TD", "CPV" to "CV", "LBY" to "LY", "MRI" to "MU", "LES" to "LS", "KUW" to "KW", "OMA" to "OM", "BHR" to "BH", "LIB" to "LB", "PLE" to "PS", "IRN" to "IR", "NEP" to "NP", "SRI" to "LK", "MYA" to "MM", "CAM" to "KH", "FIJ" to "FJ", "SOL" to "SB", "VAN" to "VU", "BAH" to "BS", "BAR" to "BB", "BER" to "BM", "GRN" to "GD", "VIN" to "VC", "SKN" to "KN", "SVN" to "SI", "ESA" to "SV", "NCA" to "NI", "TRI" to "TT", "MKD" to "MK", "MDA" to "MD", "MNE" to "ME", "MSR" to "MS", "ARU" to "AW", "CUW" to "CW", "BRB" to "BB", "ASA" to "AS", "SAM" to "WS", "TGA" to "TO")
    private val EN by lazy { Locale.getISOCountries().associateBy { Locale("", it).getDisplayCountry(Locale.ENGLISH).uppercase(Locale.ENGLISH) } }
    private fun kod(k: String): String? = k.trim().uppercase(Locale.ENGLISH).let { ada[it]?.second ?: IOC[it] ?: FIFA[it] ?: ISO3[it] ?: EN[it] }
    fun ad(k: String): String = ada[k.trim().uppercase(Locale.ENGLISH)]?.first ?: kod(k)?.let { Locale("", it).getDisplayCountry(TR) } ?: k
    fun bayrak(k: String): String = Tarih.bayrak(kod(k)).let { if (it.isEmpty()) "" else Hesap.BAYRAK + it } }

// ---- Amerikan futbolu
private class NMac(val hafta: Int, val tur: String, val ts: Long, val ev: Takim, val dep: Takim, val se: Int?, val sd: Int?, val uz: Boolean, val stat: String)
private class NTakim(val t: Takim, val konf: String, val grup: String)
private class NVeri(val yil: Int, val takim: Map<String, NTakim>, val mac: List<NMac>)
private suspend fun nfl(): NVeri { val r = satirlar("nfl.tsv"); val t = r.filter { it[0] == "T" }.associate { it[1] to NTakim(Takim(0, it[3], it[1], "file:///android_asset/nfl/${it[1]}.png", ""), it[4], it[5]) }
    return NVeri(r[0][1].toInt(), t, r.filter { it[0] == "M" }.mapNotNull { p -> NMac(p[1].toInt(), p[2], p[3].toLong() * 1000, t[p[6]]?.t ?: return@mapNotNull null, t[p[4]]?.t ?: return@mapNotNull null, p[7].toIntOrNull(), p[5].toIntOrNull(), p[8] == "1", p.getOrElse(9) { "" }) }) }
private fun haftaAd(m: NMac) = when (m.tur) { "WC" -> "Wild Card"; "DIV" -> "Konferans yarı finali"; "CON" -> "Konferans finali"; "SB" -> "Super Bowl"; else -> "${m.hafta}. hafta" }

@Composable
fun NflEkrani() { val r = R_; val simdi = simdiki(30_000); var sek by rememberSaveable { mutableIntStateOf(0) }; var sec by rememberSaveable { mutableIntStateOf(-1) }
    Goster(yukle("nfl") { nfl() }) { v -> val hf = v.mac.groupBy { it.hafta }.toSortedMap(); val simdiki = hf.entries.firstOrNull { (_, x) -> x.any { it.se == null && it.ts > simdi - 8 * 3_600_000L } }?.key ?: hf.lastKey(); val h = if (sec < 0) simdiki else sec
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("sek") { Sekmeler(listOf("Maçlar", "Puan durumu"), sek) { sek = it } }
            if (sek == 0) { item("hafta") { val l = hf.keys.toList(); LazyRow(state = rememberLazyListState((l.indexOf(h) - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(7.dp)) { itemsIndexed(l) { _, x -> Cip(haftaAd(hf[x]!!.first()), x == h) { sec = x } } } }
                hf[h].orEmpty().sortedBy { it.ts }.groupBy { gunBasi(it.ts) }.forEach { (g, x) -> item("g$g") { Column(Modifier.kart(r)) { Yazi(bic(g, "d MMMM EEEE"), Modifier.padding(14.dp, 11.dp), boy = 14.sp, kalin = FontWeight.Bold); x.forEach { m -> TekSatir(m.ev, m.dep, m.se, m.sd, if (m.se != null) (if (m.uz) "MS (UZ)" else "MS") else if (simdi > m.ts + 5 * 3_600_000L) "Sonuç bekleniyor" else saat(m.ts), false, m.se != null) { } } } } } }
            else { class H(val t: Takim) { var g = 0; var b = 0; var m = 0; var a = 0; var y = 0 }; val h2 = v.takim.mapValues { H(it.value.t) }
                v.mac.filter { it.tur == "REG" && it.se != null && it.sd != null }.forEach { m -> for (ev in listOf(true, false)) { val x = h2[(if (ev) m.ev else m.dep).kisa]!!; val p = (if (ev) m.se else m.sd)!!; val q = (if (ev) m.sd else m.se)!!; x.a += p; x.y += q; if (p > q) x.g++ else if (p == q) x.b++ else x.m++ } }
                v.takim.entries.groupBy { it.value.grup }.toSortedMap().forEach { (g, x) -> item(g) { Column(Modifier.kart(r).padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp, 7.dp)) { Yazi(g.replace("North", "Kuzey").replace("South", "Güney").replace("East", "Doğu").replace("West", "Batı"), Modifier.weight(1f), boy = 13.sp, kalin = FontWeight.Bold); listOf("G", "M", "B", "AV").forEach { Yazi(it, Modifier.width(if (it == "AV") 46.dp else 30.dp), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.Center) } }
                    x.map { h2[it.key]!! }.sortedWith(compareByDescending<H> { (it.g + it.b * .5f) / maxOf(1, it.g + it.b + it.m) }.thenByDescending { it.a - it.y }).forEachIndexed { i, s -> Box(Modifier.padding(horizontal = 12.dp)) { Cizgi() }
                        Row(Modifier.fillMaxWidth().height(43.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("${i + 1}", Modifier.width(22.dp), boy = 13.sp, kalin = FontWeight.Bold); Logo(s.t, 26.dp); Spacer(Modifier.width(9.dp)); Yazi(s.t.ad, Modifier.weight(1f), boy = 14.sp, kalin = FontWeight.Medium)
                            listOf(s.g, s.m, s.b).forEachIndexed { k, n -> Yazi("$n", Modifier.width(30.dp), if (k == 0) r.yazi else r.soluk, 14.sp, if (k == 0) FontWeight.ExtraBold else FontWeight.Normal, TextAlign.Center) }; Yazi(if (s.a > s.y) "+${s.a - s.y}" else "${s.a - s.y}", Modifier.width(46.dp), r.soluk, 13.sp, hiza = TextAlign.Center) } } } } } }
        } } }

// ---- UFC
private class UDovus(val bolum: String, val siklet: String, val a: String, val b: String, val ra: String, val rb: String, val sonuc: String, val raunt: String, val sure: String, val yol: String)
private class UGece(val id: String, val ad: String, val baslik: String, val ts: Long, val salon: String, val sehir: String, val ulke: String, val dovus: List<UDovus>)
private suspend fun ufc(): List<UGece> { val r = satirlar("ufc.tsv"); val f = r.filter { it[0] == "F" && it.size >= 12 }.groupBy({ it[1] }) { UDovus(it[2], siklet(it[3]), it[4], it[5], it[6], it[7], it[8], it[9], it[10], yontem(it[11])) }
    return r.filter { it[0] == "E" }.map { UGece(it[1], it[2], it[3].replace(" vs ", " - "), it[4].toLong() * 1000, it[5], it[6], it.getOrElse(7) { "" }, f[it[1]].orEmpty()) }.sortedBy { it.ts } }
private fun siklet(s: String): String { var a = s.replace(" Bout", ""); val k = "Women" in a; val u = "Title" in a; a = a.replace("Women's ", "").replace(" Title", "").replace("Interim ", "")
    val t = mapOf("Strawweight" to "Saman", "Flyweight" to "Sinek", "Bantamweight" to "Horoz", "Featherweight" to "Tüy", "Lightweight" to "Hafif", "Welterweight" to "Yarı orta", "Middleweight" to "Orta", "Light Heavyweight" to "Yarı ağır", "Heavyweight" to "Ağır")[a.trim()]
    return (if (k) "Kadınlar " else "") + (t?.let { if (k) it.lowercase(TR) + " siklet" else "$it siklet" } ?: if (a.startsWith("Catch")) "Ara siklet" else a) + if (u) ", kemer maçı" else "" }
private fun yontem(s: String) = when { s.startsWith("KO") || s.startsWith("TKO") -> "Nakavt"; s.startsWith("Sub") -> "Pes ettirme"; "Unanimous" in s -> "Oy birliği"; "Split" in s -> "Bölünmüş karar"; "Majority" in s -> "Çoğunluk kararı"; s.startsWith("Dec") -> "Hakem kararı"; s.startsWith("DQ") -> "Diskalifiye"; else -> s }

@Composable
fun UfcEkrani() { val r = R_; val simdi = simdiki(60_000); var sek by rememberSaveable { mutableIntStateOf(0) }; var acik by rememberSaveable { mutableStateOf("") }
    Goster(yukle("ufc") { ufc() }) { v -> val gel = v.filter { it.ts > simdi - 6 * 3_600_000L }; val l = if (sek == 0) gel else (v - gel.toSet()).reversed()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("sek") { Sekmeler(listOf("Yaklaşan", "Sonuçlar"), sek) { sek = it; acik = "" } }
            if (l.isEmpty()) item { Bos("Gece bulunamadı.") }
            l.forEachIndexed { n, g -> item(g.id) { val ac = acik == g.id || acik.isEmpty() && n == 0; val ana = g.dovus.firstOrNull()
                Column(Modifier.kart(r)) {
                    Column(Modifier.fillMaxWidth().clickable { acik = if (ac) "-" else g.id }.background(r.afis).padding(16.dp)) { val ak = Color.White; val so = Color(0xCCFFFFFF)
                        Row { Yazi(g.ad, Modifier.weight(1f), so, 13.sp, FontWeight.SemiBold); Yazi(bic(g.ts, "d MMMM EEE HH:mm"), renk = ak, boy = 13.sp, kalin = FontWeight.Bold) }
                        Yazi(g.baslik, Modifier.padding(top = 5.dp), ak, 21.sp, FontWeight.ExtraBold); Yazi(listOf(g.salon, g.sehir).filter { it.isNotEmpty() }.joinToString(", "), Modifier.padding(top = 3.dp), so, 12.sp)
                        if (!ac && ana != null) Yazi("${g.dovus.size} dövüş", Modifier.padding(top = 3.dp), so, 12.sp) }
                    if (ac) { if (g.dovus.isEmpty()) Yazi("Dövüşler henüz açıklanmadı.", Modifier.padding(16.dp), r.soluk, 14.sp)
                        g.dovus.groupBy { it.bolum }.forEach { (b, x) -> Yazi(b, Modifier.padding(start = 16.dp, top = 13.dp, bottom = 5.dp), r.vurgu, 13.sp, FontWeight.Bold); x.forEachIndexed { i, d -> if (i > 0) Box(Modifier.padding(horizontal = 16.dp)) { Cizgi() }
                            Row(Modifier.fillMaxWidth().padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                @Composable fun RowScope.kisi(ad: String, re: String, kazandi: Boolean, sol: Boolean) { val fo = @Composable { Foto(re, 44.dp, halka = if (kazandi) r.vurgu else null) }; if (sol) { fo(); Spacer(Modifier.width(9.dp)) }
                                    Yazi(ad, Modifier.weight(1f), if (d.sonuc.isEmpty() || kazandi || d.sonuc !in setOf("K", "M")) r.yazi else r.soluk, 14.sp, if (kazandi) FontWeight.Bold else FontWeight.SemiBold, if (sol) TextAlign.Start else TextAlign.End, 2); if (!sol) { Spacer(Modifier.width(9.dp)); fo() } }
                                kisi(d.a, d.ra, d.sonuc == "K", true)
                                Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (d.sonuc.isEmpty()) Yazi("-", renk = r.soluk) else { Yazi(when (d.sonuc) { "B" -> "Berabere"; "N" -> "Geçersiz"; else -> d.yol }, renk = r.yazi, boy = 12.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center, satir = 2); if (d.raunt.isNotEmpty()) Yazi("${d.raunt}. raunt ${d.sure}", renk = r.soluk, boy = 11.sp) }; Yazi(d.siklet, renk = r.soluk, boy = 11.sp, hiza = TextAlign.Center, satir = 2) }
                                kisi(d.b, d.rb, d.sonuc == "M", false) } } }
                        Spacer(Modifier.height(8.dp)) }
                } } }
        } } }

// ---- Tenis (WTA)
@Composable
fun TenisEkrani() { val r = R_; var sek by rememberSaveable { mutableIntStateOf(-1) }; val simdi = simdiki(60_000)
    Goster(yukle("tenis") { satirlar("tenis.tsv") }) { v -> val mac = v.filter { it[0] == "M" && it.size >= 11 }; val tur = v.filter { it[0] == "T" }; val s = if (sek < 0) (if (mac.isEmpty()) 1 else 0) else sek
        fun gun(x: String) = tarihTs(x)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("sek") { Sekmeler(listOf("Maçlar", "Sıralama", "Turnuvalar"), s) { sek = it } }
            when (s) {
                0 -> { if (mac.isEmpty()) item { Bos("Şu an oynanan kadınlar turnuvası yok.", dugme = "Turnuvalar") { sek = 2 } }
                    mac.groupBy { it[1] }.forEach { (t, x) -> val ad = tur.firstOrNull { it[1] == t }; item("m$t") { Column(Modifier.kart(r)) { Yazi(ad?.get(2) ?: "", Modifier.padding(14.dp, 11.dp), kalin = FontWeight.Bold)
                        x.sortedByDescending { it[2] }.groupBy { it[4] }.forEach { (rn, y) -> Yazi(when (rn) { "F" -> "Final"; "S" -> "Yarı final"; "Q" -> "Çeyrek final"; else -> "$rn. tur" }, Modifier.padding(start = 14.dp, top = 6.dp, bottom = 3.dp), r.vurgu, 12.sp, FontWeight.Bold)
                            y.forEach { m -> val set = m[9].split(" ").filter { "-" in it }.map { q -> q.split("-").map { n -> n.toIntOrNull() ?: 0 } }; val a = set.count { it[0] > it[1] }; val bitti = m[3] == "F"; Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                                Column(Modifier.padding(14.dp, 8.dp)) { for (k in 0..1) { val yendi = bitti && (if (k == 0) a > set.size - a else a < set.size - a); Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(bayrak(m[6 + k * 2]), Modifier.width(28.dp), boy = 16.sp); Yazi(m[5 + k * 2], Modifier.weight(1f), if (bitti && !yendi) r.soluk else r.yazi, 14.sp, if (yendi) FontWeight.Bold else FontWeight.Medium); set.forEach { Yazi("${it[k]}", Modifier.width(24.dp), if (it[k] > it[1 - k]) r.yazi else r.soluk, 15.sp, FontWeight.Bold, TextAlign.Center) } } } } } } } } } }
                1 -> item("sira") { Column(Modifier.kart(r).padding(vertical = 6.dp)) { Row(Modifier.fillMaxWidth().padding(14.dp, 7.dp)) { Yazi("Kadınlar dünya sıralaması", Modifier.weight(1f), r.soluk, 12.sp, FontWeight.SemiBold); Yazi("Puan", renk = r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold) }
                    v.filter { it[0] == "R" }.forEach { p -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(p[1], Modifier.width(32.dp), boy = 14.sp, kalin = FontWeight.Bold); Yazi(bayrak(p[3]), Modifier.width(34.dp), boy = 21.sp); Column(Modifier.weight(1f)) { Yazi(p[2], kalin = FontWeight.SemiBold); Yazi(ulke(p[3]), renk = r.soluk, boy = 12.sp) }
                            val d = p[5].toIntOrNull() ?: 0; if (d != 0) Yazi(if (d > 0) "▲$d" else "▼${-d}", Modifier.padding(end = 10.dp), if (d > 0) r.vurgu else Color(0xFFE05252), 12.sp, FontWeight.Bold); Yazi("%,d".format(TR, p[4].toIntOrNull() ?: 0), kalin = FontWeight.ExtraBold) } } } }
                else -> tur.filter { gun(it[7]) > simdi - 2 * 86_400_000L }.sortedBy { it[6] }.forEach { t -> item("t${t[1]}${t[6]}") { Row(Modifier.fillMaxWidth().kart(r).padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(bayrak(t[5]), Modifier.width(40.dp), boy = 25.sp); Column(Modifier.weight(1f)) { Yazi(t[2], kalin = FontWeight.Bold); Yazi(listOf(t[3], ulke(t[5]), when (t[8]) { "Hard" -> "sert kort"; "Clay" -> "toprak kort"; "Grass" -> "çim kort"; else -> "" }).filter { it.isNotEmpty() }.joinToString("  ·  "), renk = r.soluk, boy = 12.sp) }
                    Yazi(if (gun(t[6]) <= simdi) "Oynanıyor" else bic(gun(t[6]), "d MMM"), renk = if (gun(t[6]) <= simdi) r.vurgu else r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold) } } }
            }
        } } }

@Composable
fun DigerSpor(i: Int) = when (i) { 3 -> FormulaEkrani(); 4 -> FormulaEkrani(true); 5 -> TenisEkrani(); 6 -> UfcEkrani(); 7 -> NflEkrani(); else -> YarisEkrani() }

// ---- At yarışı
private class At(val no: String, val ad: String, val yas: String, val kilo: String, val jokey: String, val antrenor: String, val forma: String, val kulvar: String, val son: String, val sira: Int, val derece: String, val fark: String)
private class Kosu(val gun: String, val il: String, val no: Int, val saat: String, val tur: String, val para: String, val grup: String, val metre: String, val pist: String, val durum: String, val at: List<At>) { val ts = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("Europe/Istanbul") }.parse("$gun $saat")!!.time }.getOrDefault(tarihTs(gun)); val bitti = at.any { it.sira == 1 } }
private suspend fun yaris(): List<Kosu> { val r = satirlar("yaris.tsv"); val a = r.filter { it[0] == "A" && it.size >= 18 }.groupBy { Triple(it[1], it[2], it[3]) }
    return r.filter { it[0] == "K" && it.size >= 10 }.map { k -> Kosu(k[1], k[2], k[3].toInt(), k[4], k[5], k[6], k[7], k[8], k[9], k.getOrElse(10) { "" }, a[Triple(k[1], k[2], k[3])].orEmpty().map { At(it[4], it[5], it[6], it[7], it[8], it[10], it[11], it[12], it[13], it[14].toIntOrNull() ?: 0, it[15], it[17]) }) } }

@Composable
fun YarisEkrani() { val r = R_; val simdi = simdiki(30_000); var gun by rememberSaveable { mutableStateOf("") }; var il by rememberSaveable { mutableStateOf("") }; var acik by rememberSaveable { mutableStateOf("") }
    Goster(yukle("yaris") { yaris() }) { v -> val bugun = bic(simdi, "yyyy-MM-dd"); val gunler = v.map { it.gun }.distinct().sorted(); val g = gun.ifEmpty { gunler.firstOrNull { it >= bugun } ?: gunler.lastOrNull().orEmpty() }
        val iller = v.filter { it.gun == g }.map { it.il }.distinct(); val s = if (il in iller) il else iller.firstOrNull { x -> v.any { it.gun == g && it.il == x && it.ts > simdi - 30 * 60_000L } } ?: iller.firstOrNull().orEmpty()
        val l = v.filter { it.gun == g && it.il == s }.sortedBy { it.no }; val siradaki = l.firstOrNull { !it.bitti && it.ts > simdi - 5 * 60_000L }?.no ?: -1
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("gun") { LazyRow(state = rememberLazyListState((gunler.indexOf(g) - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(7.dp)) { itemsIndexed(gunler) { _, x -> Cip(when (gunBasi(tarihTs(x))) { gunBasi(simdi) -> "Bugün"; gunBasi(gunBasi(simdi) - 3_600_000L) -> "Dün"; gunBasi(gunBasi(simdi) + 36 * 3_600_000L) -> "Yarın"; else -> bic(tarihTs(x), "d MMM EEE") }, x == g) { gun = x; acik = "" } } } }
            if (iller.size in 2..4) item("il") { Sekmeler(iller, iller.indexOf(s)) { il = iller[it]; acik = "" } } else if (iller.size > 4) item("il") { LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) { itemsIndexed(iller) { _, x -> Cip(x, x == s) { il = x; acik = "" } } } }
            if (l.isEmpty()) item { Bos("Yarış programı bulunamadı.") }
            l.forEach { k -> val kim = "${k.gun}${k.il}${k.no}"; item(kim) { val ac = acik == kim || acik.isEmpty() && k.no == siradaki
                Column(Modifier.kart(r)) {
                    Row(Modifier.fillMaxWidth().clickable { acik = if (ac) "-" else kim }.padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(58.dp)) { Yazi(k.saat, boy = 17.sp, kalin = FontWeight.ExtraBold); Yazi("${k.no}. koşu", renk = r.soluk, boy = 12.sp) }
                        Column(Modifier.weight(1f)) { Yazi("${k.metre} m ${k.pist.lowercase(TR)}", kalin = FontWeight.Bold); Yazi(listOf(k.tur, k.grup).filter { it.isNotEmpty() }.joinToString("  ·  "), renk = r.soluk, boy = 12.sp, satir = 2) }
                        Spacer(Modifier.width(8.dp)); Yazi(when { k.bitti -> "Bitti"; k.ts < simdi - 3 * 60_000L -> "Sonuç bekleniyor"; k.no == siradaki && k.ts - simdi < 3_600_000L -> "${((k.ts - simdi) / 60_000L).coerceAtLeast(0)} dk sonra"; else -> "${k.at.size} at" }, renk = if (k.no == siradaki) r.vurgu else r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp)); Ikon(if (ac) Ik.YUKARI else Ik.ASAGI, r.soluk, 16.dp) }
                    val liste = if (k.bitti) k.at.sortedBy { if (it.sira == 0) 99 else it.sira } else k.at.sortedBy { it.no.toIntOrNull() ?: 99 }
                    (if (ac) liste else if (k.bitti) liste.take(3) else emptyList()).forEach { a -> Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                        Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Yazi(if (!k.bitti) a.no else if (a.sira > 0) "${a.sira}" else "-", Modifier.width(26.dp), if (k.bitti && a.sira == 1) r.vurgu else r.yazi, 16.sp, FontWeight.ExtraBold); Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) { Yazi((if (k.bitti) "${a.ad} (${a.no})" else a.ad), boy = 14.sp, kalin = if (a.sira == 1) FontWeight.ExtraBold else FontWeight.SemiBold); Yazi(adYaz(a.jokey), renk = r.soluk, boy = 12.sp)
                                if (ac) Yazi(listOf(if (a.kilo.isEmpty()) "" else "${a.kilo} kg", if (a.kulvar.isEmpty()) "" else "kulvar ${a.kulvar}", if (a.antrenor.isEmpty()) "" else "antrenör ${adYaz(a.antrenor)}").filter { it.isNotEmpty() }.joinToString("  ·  "), renk = r.soluk, boy = 11.sp, satir = 2) }
                            Spacer(Modifier.width(8.dp)); Column(horizontalAlignment = Alignment.End) { if (k.bitti) { Yazi(a.derece.ifEmpty { "Koşmadı" }, renk = if (a.sira == 0) r.soluk else r.yazi, boy = 14.sp, kalin = FontWeight.Bold); if (ac && a.fark.isNotEmpty()) Yazi(a.fark.replace(" B", " boy"), renk = r.soluk, boy = 11.sp) }
                                else if (a.son.isNotEmpty()) { Yazi(a.son.toList().joinToString(" "), boy = 14.sp, kalin = FontWeight.Bold); Yazi("son yarışlar", renk = r.soluk, boy = 10.sp) } else Yazi("ilk yarışı", renk = r.soluk, boy = 11.sp) } } }
                    if (ac && (k.para.isNotEmpty() || k.durum.isNotEmpty())) { Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }; Yazi(listOf(if (k.para.isEmpty()) "" else "Birincilik ikramiyesi ${k.para.removePrefix("₺")} TL", if (k.durum.isEmpty()) "" else "pist ${k.durum.lowercase(TR)}").filter { it.isNotEmpty() }.joinToString("  ·  "), Modifier.padding(14.dp, 10.dp), r.soluk, 12.sp, satir = 2) } } } }
            item("kaynak") { Yazi("Kaynak: yenibeygir.com", Modifier.fillMaxWidth(), r.soluk, 11.sp, hiza = TextAlign.Center) }
        } } }
private fun adYaz(s: String) = s.lowercase(TR).split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(TR) } }
