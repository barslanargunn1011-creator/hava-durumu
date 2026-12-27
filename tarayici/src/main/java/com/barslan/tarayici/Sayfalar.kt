package com.barslan.tarayici

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private class Yuk<T>(val v: T?, val bitti: Boolean)
@Composable
private fun <T> yukle(vararg k: Any?, f: suspend () -> T?): Yuk<T> { var y by remember(*k) { mutableStateOf(Yuk<T>(null, false)) }; LaunchedEffect(*k) { y = Yuk(f(), true) }; return y }
/** Bilgi gelene kadar "yükleniyor", gelmezse yeniden deneme. VPN açıkken istekler VPN'den geçmediği için hiç yapılmaz. */
@Composable
private fun <T> ColumnScope.Gelince(m: Motor, k: Any?, f: suspend () -> T?, ic: @Composable ColumnScope.(T) -> Unit) {
    if (m.veri.ayar.vpn != 0) { Text("Bu bölüm VPN'den geçmez ve IP adresini gösterir. Kullanmak için ayarlardan VPN'i \"Yok\" yap.", Modifier.padding(28.dp), color = Soluk, fontSize = 15.sp); return }
    var tur by remember { mutableIntStateOf(0) }; val y = yukle(k, tur, f = f); val v = y.v
    if (v != null) ic(v) else if (!y.bitti) Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Mavi) }
    else Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = Soluk); Text("Bilgi alınamadı. İnternet bağlantını kontrol et.", Modifier.padding(vertical = 14.dp), color = Yazi, fontSize = 16.sp, textAlign = TextAlign.Center); Button({ tur++ }) { Text("Yeniden dene") } }
}
@Composable
private fun Panel(m: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) = Column(m.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Kart).padding(horizontal = 16.dp, vertical = 12.dp), content = ic)
@Composable
private fun Kaynak(t: String) = Text(t, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = Soluk, fontSize = 13.sp, lineHeight = 17.sp)
@Composable
private fun Cipler(l: List<String>, i: Int, sec: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    l.forEachIndexed { k, t -> Text(t, Modifier.clip(CircleShape).background(if (k == i) Color(0xFF1F6FEB) else Kart).border(1.dp, if (k == i) Color.Transparent else Cizgi, CircleShape).clickable { sec(k) }.padding(horizontal = 16.dp, vertical = 10.dp), color = if (k == i) Color.White else Yazi, fontSize = 15.sp) } }

@Composable
fun Haberler(m: Motor, kapat: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }; val c = m.act.applicationContext
    Sayfa("Haberler", kapat) {
        Cipler(Bilgi.KONULAR.map { it.first }, i) { i = it }
        Gelince(m, i, { Bilgi.haberler(c, Bilgi.KONULAR[i].second) }) { l ->
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "ilk") { val h = l.first(); Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Kart).clickable { kapat(); m.git(h.url) }) {
                    if (h.resim.isNotEmpty()) AgResmi(h.resim, Modifier.fillMaxWidth().aspectRatio(16f / 9))
                    Text(h.ad, Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), color = Yazi, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold); Text(once(h.zaman), Modifier.padding(start = 16.dp, bottom = 14.dp), color = Soluk, fontSize = 13.sp) } }
                items(l.drop(1), key = { it.url }) { h -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Kart).clickable { kapat(); m.git(h.url) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (h.resim.isNotEmpty()) AgResmi(h.resim, Modifier.size(104.dp, 76.dp).clip(RoundedCornerShape(14.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text(h.ad, color = Yazi, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis); Text(once(h.zaman), Modifier.padding(top = 3.dp), color = Soluk, fontSize = 13.sp) } } }
                item(key = "kaynak") { Kaynak("Kaynak: TRT Haber") }
            }
        }
    }
}

/** Sayfanın üstünde il adı; dokununca liste açılır. */
@Composable
private fun RowScope.IlSec(m: Motor) { var ac by remember { mutableStateOf(false) }
    Row(Modifier.padding(end = 10.dp).clip(CircleShape).background(AcikMavi).clickable { ac = true }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Place, null, Modifier.size(18.dp), tint = Mavi); Text(m.veri.ayar.il, Modifier.padding(start = 5.dp), color = Yazi, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    if (ac) IlListesi(m) { ac = false } }
@Composable
fun IlListesi(m: Motor, kapat: () -> Unit) = AlertDialog(kapat, { TextButton(kapat) { Text("Kapat") } }, title = { Text("İlini seç") }, text = {
    LazyColumn(Modifier.height(420.dp)) { items(ILLER) { x -> Row(Modifier.fillMaxWidth().clickable { m.ayarla { it.copy(il = x.ad) }; kapat() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(x.ad, Modifier.weight(1f), fontSize = 17.sp); if (x.ad == m.veri.ayar.il) Icon(Icons.Outlined.Check, "Seçili", tint = Mavi) } } } })

@Composable
fun HavaSayfa(m: Motor, kapat: () -> Unit) { val il = ilBul(m.veri.ayar.il); val c = m.act.applicationContext
    Sayfa("Hava durumu", kapat, { IlSec(m) }) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Gelince(m, il.ad, { Bilgi.hava(c, il) }) { h ->
        Panel { Row(verticalAlignment = Alignment.CenterVertically) { Icon(havaIkon(h.kod, h.gunduz), null, Modifier.size(64.dp), tint = Mavi)
            Column(Modifier.padding(start = 20.dp)) { Text("${h.derece}°", color = Yazi, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold); Text(Bilgi.havaAdi(h.kod), color = Yazi, fontSize = 18.sp) } }
            Text("Hissedilen ${h.his}°   Nem %${h.nem}   Rüzgâr ${h.ruzgar} km/sa", Modifier.padding(top = 10.dp), color = Soluk, fontSize = 15.sp) }
        Panel { h.gunler.forEachIndexed { i, g -> Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (i == 0) "Bugün" else g.tarih.dayOfWeek.getDisplayName(TextStyle.FULL, TR), Modifier.weight(1f), color = Yazi, fontSize = 16.sp)
            Icon(havaIkon(g.kod, true), Bilgi.havaAdi(g.kod), Modifier.size(24.dp), tint = Mavi); Text(if (g.yagis >= 10) "%${g.yagis}" else "", Modifier.width(54.dp), color = Mavi, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text("${g.cok}°", Modifier.width(44.dp), color = Yazi, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End); Text("${g.az}°", Modifier.width(44.dp), color = Soluk, fontSize = 16.sp, textAlign = TextAlign.End) } } }
        Kaynak("Kaynak: Open-Meteo (CC BY 4.0)") } } } }

@Composable
fun NamazSayfa(m: Motor, kapat: () -> Unit) { val il = ilBul(m.veri.ayar.il); val c = m.act.applicationContext; val f = DateTimeFormatter.ofPattern("HH:mm")
    Sayfa("Namaz vakitleri", kapat, { IlSec(m) }) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Gelince(m, il.ad, { Bilgi.namaz(c, il) }) { n ->
        var z by remember { mutableStateOf(LocalDateTime.now(ISTANBUL)) }; LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15_000); z = LocalDateTime.now(ISTANBUL) } }
        val s = n.siradaki(z)
        Panel { Text("${s.first} vaktine", color = Soluk, fontSize = 16.sp); Text((if (s.third >= 60) "${s.third / 60} saat " else "") + "${s.third % 60} dakika", color = Yazi, fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold) }
        Panel { n.vakitler.forEach { (ad, t) -> val sec = ad == s.first; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (sec) AcikMavi else Color.Transparent).padding(horizontal = 12.dp, vertical = 13.dp)) { Text(ad, Modifier.weight(1f), color = Yazi, fontSize = 18.sp, fontWeight = if (sec) FontWeight.Bold else FontWeight.Normal); Text((if (sec) s.second else t).format(f), color = Yazi, fontSize = 18.sp, fontWeight = FontWeight.Bold) } } }
        Kaynak("Diyanet yöntemiyle hesaplanır (Aladhan). Diyanet takviminden 1-2 dakika farklı olabilir."); TextButton({ kapat(); m.git("https://namazvakitleri.diyanet.gov.tr") }, Modifier.padding(start = 12.dp)) { Text("Diyanet takvimini aç") } } } } }

@Composable
fun MacSayfa(m: Motor, kapat: () -> Unit) { val c = m.act.applicationContext
    Sayfa("Süper Lig", kapat) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Gelince(m, 0, { Bilgi.maclar(c) }) { l ->
        l.groupBy { it.zaman.toLocalDate() }.forEach { (g, x) ->
            Text(g.format(DateTimeFormatter.ofPattern("d MMMM EEEE", TR)), Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp), color = Mavi, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Panel { x.forEach { k -> val b = "Beşiktaş" in k.ev || "Beşiktaş" in k.dep; val w = if (b) FontWeight.Bold else FontWeight.Normal
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(k.ev, Modifier.weight(1f), color = Yazi, fontSize = 16.sp, fontWeight = w, textAlign = TextAlign.End)
                    Text(k.skor.ifEmpty { if (k.saatli) k.zaman.format(DateTimeFormatter.ofPattern("HH:mm")) else "–" }, Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp)).background(if (b) AcikMavi else Kutu).padding(horizontal = 10.dp, vertical = 5.dp), color = Yazi, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(k.dep, Modifier.weight(1f), color = Yazi, fontSize = 16.sp, fontWeight = w) } } } }
        Kaynak("Kaynak: TFF"); TextButton({ kapat(); m.git("https://www.tff.org/Default.aspx?pageID=198") }, Modifier.padding(start = 12.dp)) { Text("Puan durumu ve diğer haftalar") } } } } }

@Composable
private fun Baglanti(ic: ImageVector, ad: String, alt: String = "", tik: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = tik).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(ic, null, tint = Mavi); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(ad, color = Yazi, fontSize = 16.sp); if (alt.isNotEmpty()) Text(alt, color = Soluk, fontSize = 13.sp, lineHeight = 17.sp) }; Icon(Icons.Outlined.ChevronRight, null, tint = Soluk) }

@Composable
fun Afet(m: Motor, kapat: () -> Unit) { val c = m.act.applicationContext; val git = { u: String -> kapat(); m.git(u) }
    Sayfa("Afet", kapat) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Panel {
            Baglanti(Icons.Outlined.Call, "112'yi ara", "Numara çevirme ekranı açılır") { runCatching { m.act.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) } }
            Baglanti(Icons.Outlined.Place, "Toplanma alanını bul", "e-Devlet sorgulama sayfası") { git("https://www.turkiye.gov.tr/afet-ve-acil-durum-yonetimi-acil-toplanma-alani-sorgulama") }
            Baglanti(Icons.Outlined.MenuBook, "AFAD", "Deprem öncesi, anı ve sonrası") { git("https://www.afad.gov.tr") }
        }
        Text("Son depremler", Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp), color = Mavi, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Gelince(m, 0, { Bilgi.depremler(c) }) { l ->
            if (l.isEmpty()) Text("Son 3 günde 2,5 ve üzeri deprem yok.", Modifier.padding(24.dp), color = Soluk)
            else Panel { l.take(60).forEach { d -> val r = if (d.buyukluk >= 5) Kirmizi else if (d.buyukluk >= 4) Color(0xFFD97A17) else Mavi
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("%.1f".format(TR, d.buyukluk), Modifier.width(56.dp).clip(RoundedCornerShape(12.dp)).background(r.copy(alpha = 0.15f)).padding(vertical = 8.dp), color = r, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Column(Modifier.padding(start = 14.dp)) { Text(d.yer, color = Yazi, fontSize = 16.sp); Text("${once(d.zaman)} · ${d.derinlik} km derinlik", color = Soluk, fontSize = 13.sp) } } } }
            Kaynak("Kaynak: AFAD. Son 3 gün, 2,5 ve üzeri.")
        } } } }

@Composable
fun GazeteSayfa(m: Motor, kapat: () -> Unit) { val c = m.act.applicationContext; val git = { u: String -> kapat(); m.git(u) }
    Sayfa("Resmî Gazete", kapat) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Gelince(m, 0, { Bilgi.gazete(c) }) { g ->
        Panel { Text(g.baslik, color = Yazi, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold); if (g.pdf.isNotEmpty()) TextButton({ git(g.pdf) }, contentPadding = PaddingValues(0.dp)) { Text("Tamamını PDF olarak indir") } }
        Panel { g.satirlar.forEach { (ad, u) -> if (u == null) Text(ad, Modifier.padding(top = 12.dp, bottom = 2.dp), color = Mavi, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            else Text(ad, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { git(u) }.padding(vertical = 10.dp), color = Yazi, fontSize = 16.sp, lineHeight = 21.sp) } }
        Kaynak("Kaynak: resmigazete.gov.tr. Bu uygulama resmî bir uygulama değildir."); TextButton({ git("https://www.resmigazete.gov.tr") }, Modifier.padding(start = 12.dp)) { Text("Siteyi aç") } } } } }

// ---- Araçlar ----
@Composable
fun Araclar(m: Motor, kapat: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }; val l = listOf("Net maaş", "Kıdem", "Kira artışı", "Döviz", "Birim", "Yüzde", "Devlet işleri")
    Sayfa("Araçlar", kapat) { Cipler(l, i) { i = it }; Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { key(i) { when (i) { 0 -> Maas(); 1 -> Kidem(); 2 -> Kira(); 3 -> Doviz(m); 4 -> BirimCevir(); 5 -> Yuzde(); else -> Devlet(m, kapat) } }; Spacer(Modifier.height(24.dp)) } }
}
@Composable
private fun Alan(ad: String, v: String, tarih: Boolean = false, d: (String) -> Unit) = OutlinedTextField(v, { x -> d(x.filter { it.isDigit() || it in ".," }.take(18)) }, Modifier.fillMaxWidth().padding(vertical = 5.dp), label = { Text(ad) }, placeholder = { if (tarih) Text("gg.aa.yyyy") }, singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = if (tarih) KeyboardType.Phone else KeyboardType.Decimal))
@Composable
private fun Sonuc(ad: String, v: String, buyuk: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(ad, Modifier.weight(1f), color = if (buyuk) Yazi else Soluk, fontSize = 15.sp); Text(v, color = if (buyuk) Mavi else Yazi, fontSize = if (buyuk) 22.sp else 16.sp, fontWeight = if (buyuk) FontWeight.Bold else FontWeight.SemiBold) }
private fun tarih(s: String): LocalDate? = runCatching { s.trim().split('.', '/', ',').map { it.toInt() }.let { LocalDate.of(it[2], it[1], it[0]) } }.getOrNull()?.takeIf { it.year in 1950..2100 }

@Composable
private fun Maas() {
    var t by remember { mutableStateOf("") }; var netten by remember { mutableStateOf(false) }; val yil = LocalDate.now().year; val p = Bordro.DEFAULTS.firstOrNull { it.year == yil } ?: Bordro.DEFAULTS.last()
    Cipler(listOf("Brütten nete", "Netten brüte"), if (netten) 1 else 0) { netten = it == 1 }
    Panel { Alan(if (netten) "Aylık net maaş (₺)" else "Aylık brüt maaş (₺)", t) { t = it }
        val x = Anlik.sayiOku(t) ?: 0.0
        if (x in 1.0..1e8) { val l = remember(x, netten) { if (netten) Bordro.yearFromNet(x, p) else Bordro.yearFromGross(x, p) }; val o = l[0]; val ort = l.sumOf { if (netten) it.gross else it.net } / 12
            Sonuc(if (netten) "Ocak brütü" else "Ocak neti", para(if (netten) o.gross else o.net), true); Sonuc("Yıl ortalaması", para(ort)); HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Cizgi)
            Sonuc("SGK (%14)", para(o.sgk)); Sonuc("İşsizlik (%1)", para(o.unemp)); Sonuc("Gelir vergisi (ocak)", para(o.tax)); Sonuc("Damga vergisi", para(o.stamp)); HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Cizgi)
            l.forEachIndexed { i, a -> Sonuc(java.time.Month.of(i + 1).getDisplayName(TextStyle.FULL_STANDALONE, TR), para(if (netten) a.gross else a.net)) } } }
    Kaynak("${p.year} katsayılarıyla, asgari ücret istisnası dahil. Vergi dilimi yükseldikçe yıl içinde net azalır. " + p.pending + " Bilgi amaçlıdır.")
}
@Composable
private fun Kidem() {
    var b by remember { mutableStateOf("") }; var s by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }
    Panel { Alan("İşe giriş", b, true) { b = it }; Alan("İşten çıkış", s, true) { s = it }; Alan("Aylık brüt (yol, yemek dahil) ₺", u) { u = it }
        val x = tarih(b); val y = tarih(s); val g = Anlik.sayiOku(u) ?: 0.0
        if (x != null && y != null && y > x && g in 1.0..1e8) { val p = Bordro.DEFAULTS.lastOrNull { it.year <= y.year } ?: Bordro.DEFAULTS.first(); val r = Bordro.severance(x, y, g, 0.15, p)
            Sonuc("Çalışma süresi", "${r.period.years} yıl ${r.period.months} ay ${r.period.days} gün"); Sonuc("Kıdem tazminatı (net)", para(r.kidemNet), true); if (r.period.years < 1) Text("Kıdem tazminatı için en az 1 yıl gerekir.", color = Soluk, fontSize = 14.sp); if (g > r.cap) Text("Kıdem tavanı uygulandı: ${para(r.cap)}", color = Soluk, fontSize = 14.sp)
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Cizgi); Sonuc("İhbar süresi", "${r.noticeDays} gün"); Sonuc("İhbar tazminatı (net, %15 dilim)", para(r.ihbarNet))
            if (y.year != p.year || p.pending.isNotEmpty()) Text("${p.year} tavanıyla hesaplandı. ${p.pending}", Modifier.padding(top = 6.dp), color = Soluk, fontSize = 13.sp) }
        else if (b.length >= 8 && s.length >= 8 && u.isNotEmpty()) Text("Tarihleri 15.03.2020 gibi yaz; çıkış girişten sonra olmalı.", color = Soluk, fontSize = 14.sp) }
    Kaynak("Tazminata hak kazanıp kazanmadığın işten çıkış nedenine bağlıdır. Bilgi amaçlıdır.")
}
@Composable
private fun Kira() {
    var k by remember { mutableStateOf("") }; var o by remember { mutableStateOf("") }
    Panel { Alan("Şu anki kira (₺)", k) { k = it }; Alan("Artış oranı (%)", o) { o = it }; val a = Anlik.sayiOku(k); val b = Anlik.sayiOku(o)
        if (a != null && b != null) { Sonuc("Yeni kira", para(a * (1 + b / 100)), true); Sonuc("Aylık artış", para(a * b / 100)); Sonuc("Yıllık fark", para(a * b / 100 * 12)) } }
    Kaynak("Konutta artış, TÜİK'in açıkladığı TÜFE 12 aylık ortalama oranını geçemez. Sözleşmenin yenilendiği ayda geçerli oranı yaz.")
}
@Composable
private fun ColumnScope.Doviz(m: Motor) = Gelince(m, 0, { Bilgi.kurlar(m.act.applicationContext) }) { k ->
    var t by remember { mutableStateOf("1") }; val d = Anlik.sayiOku(t) ?: 0.0
    Panel { Alan("Miktar", t) { t = it }; Anlik.PARALAR.forEach { (kod, ad, _) -> k[kod]?.let { Sonuc(ad, para(d * it)) } } }
    Panel { Text("${yazTl(d)} ₺ ile alınabilen", color = Soluk, fontSize = 14.sp); Anlik.PARALAR.forEach { (kod, ad, _) -> k[kod]?.let { Sonuc(ad, Anlik.yaz(Math.round(d / it * 10000) / 10000.0)) } } }
    Kaynak("Satış fiyatları, kaynak: Truncgil Finans. Bankanın kuru farklı olabilir.") }
private fun yazTl(d: Double) = Anlik.yaz(d)
@Composable
private fun BirimCevir() {
    val turler = Anlik.BIRIMLER.map { it.tur }.distinct(); var tur by remember { mutableStateOf(turler[0]) }; val l = Anlik.BIRIMLER.filter { it.tur == tur }; var t by remember { mutableStateOf("1") }; var i by remember(tur) { mutableIntStateOf(0) }
    Cipler(turler, turler.indexOf(tur)) { tur = turler[it] }; Panel { Alan("Miktar", t) { t = it } }; Cipler(l.map { it.ad }, i) { i = it }
    Panel { val d = Anlik.sayiOku(t) ?: 0.0; l.forEachIndexed { k, b -> if (k != i) Sonuc(b.ad, Anlik.yaz(Anlik.cevir(d, l[i], b))) } }
}
@Composable
private fun Yuzde() {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
    Panel { Alan("Sayı", a) { a = it }; Alan("Yüzde (%)", b) { b = it }; val x = Anlik.sayiOku(a); val y = Anlik.sayiOku(b)
        if (x != null && y != null) { Sonuc("%${Anlik.yaz(y)} tutarı", Anlik.yaz(x * y / 100), true); Sonuc("Eklenince (KDV ekle, zam)", Anlik.yaz(x * (1 + y / 100))); Sonuc("Düşülünce (indirim)", Anlik.yaz(x * (1 - y / 100))); Sonuc("İçinden ayrılınca (KDV hariç)", Anlik.yaz(x / (1 + y / 100))) } }
}
@Composable
private fun Devlet(m: Motor, kapat: () -> Unit) = Panel {
    listOf(Triple("e-Devlet Kapısı", "Bütün devlet hizmetleri", "https://www.turkiye.gov.tr"), Triple("Hastane randevusu", "MHRS", "https://www.mhrs.gov.tr"), Triple("e-Nabız", "Tahlil, reçete ve raporlar", "https://enabiz.gov.tr"),
        Triple("Nüfus randevusu", "Kimlik, pasaport, ehliyet", "https://randevu.nvi.gov.tr"), Triple("Dijital Vergi Dairesi", "MTV, vergi ve ceza ödeme", "https://dijital.gib.gov.tr"), Triple("SGK", "Prim, emeklilik ve sağlık", "https://www.sgk.gov.tr"),
        Triple("İŞKUR", "İş ilanı ve işsizlik ödeneği", "https://www.iskur.gov.tr"), Triple("Tapu işlemleri", "Web Tapu", "https://webtapu.tkgm.gov.tr"), Triple("PTT kargo takibi", "Gönderi sorgulama", "https://gonderitakip.ptt.gov.tr"), Triple("CİMER", "Başvuru ve şikâyet", "https://www.cimer.gov.tr"))
        .forEach { (ad, alt, u) -> Baglanti(Icons.Outlined.AccountBalance, ad, alt) { kapat(); m.git(u) } }
    Text("Bu uygulama hiçbir kamu kurumuna bağlı değildir.", Modifier.padding(vertical = 8.dp), color = Soluk, fontSize = 13.sp)
}
