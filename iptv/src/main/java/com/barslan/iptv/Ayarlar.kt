package com.barslan.iptv

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId

@Composable
fun AyarSatiri(ikon: ImageVector, ad: String, alt: String? = null, deger: String? = null, ilk: Boolean = false, renk: Color = Renk.yazi, tik: () -> Unit) = Kutu(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), RoundedCornerShape(20.dp), Renk.cam, "ay$ad", ilk, 1.01f, tik = tik) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(ikon, null, Modifier.size(26.dp), tint = if (renk == Renk.yazi) Renk.vurgu else renk); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Yazi1(ad, 16.sp, renk, FontWeight.Medium); if (alt != null) Yazi1(alt, 13.sp, Renk.soluk, satir = 3) }; if (deger != null) Yazi1(deger, 14.sp, Renk.vurgu, FontWeight.SemiBold, Modifier.padding(start = 10.dp).widthIn(max = 130.dp), 1) } }
@Composable
fun AyarAnahtar(ikon: ImageVector, ad: String, alt: String?, k: String, ilk: String, sonra: () -> Unit = {}) { val a = Merkez.ayar(k, ilk) == "1"; AyarSatiri(ikon, ad, alt, if (a) "Açık" else "Kapalı") { Merkez.ayarYaz(k, if (a) "0" else "1"); sonra() } }
private fun secim(b: String, k: String, ilk: String, l: List<Pair<String, String>>, yerel: Boolean = false) { val v = if (yerel) Merkez.yerel(k, ilk) else Merkez.ayar(k, ilk); Menu.ac(b, l.map { (x, a) -> Sec(a, secili = x == v) { if (yerel) Merkez.yerelYaz(k, x) else Merkez.ayarYaz(k, x) } }) }

@Composable
fun AyarlarSayfa(git: (Ekran) -> Unit) {
    val s = Merkez.surum; Merkez.katSurum; val k = remember(s) { Merkez.kaynaklar }; var pin by remember { mutableStateOf<String?>(null) }; var takim by remember { mutableStateOf(false) }
    if (takim) Panel({ takim = false }) { var x by remember { mutableStateOf(Merkez.ayar("takim")) }; Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Yazi1("Takımım", 20.sp, kalin = FontWeight.Bold); Yazi1("Birden çoksa virgülle ayır. Yayın akışındaki yazılışını kullan.", 14.sp, Renk.soluk); Alan("ör. Beşiktaş", x, ilk = true) { x = it }; Dugme("Kaydet", Icons.Outlined.Check, true, m = Modifier.fillMaxWidth()) { Merkez.ayarYaz("takim", x.trim()); Merkez.havuz.execute { runCatching { Merkez.takimTara() } }; takim = false } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK)) {
        item { SayfaBasi("Ayarlar", Merkez.durum.ifEmpty { null }) }
        item { Baslik("Listelerim") }
        items(k, key = { it.id }) { x -> KaynakSatiri(x) }
        item { AyarSatiri(Icons.Outlined.Add, "Liste ekle", "Xtream hesabı, M3U adresi" + if (TV) "" else " ya da dosyası") { git(KaynakEkle) } }
        item { Baslik(if (TV) "Telefon" else "Televizyon") }
        item { val e = Ag.esler; AyarSatiri(if (TV) Icons.Outlined.PhoneAndroid else Icons.Outlined.Tv, if (TV) "Telefonu bağla" else "TV'yi bağla", if (e.isNotEmpty()) "Bağlı: " + e.joinToString { it.ad } else if (Ag.bagli) "Eşleşmiş. İki cihazda da $AD açıkken eşitlenir." else "Listeler, favoriler, geçmiş ve kaldığın yer iki cihazda aynı olur") { git(Esles) } }
        if (Ag.bagli && !TV) item { AyarSatiri(Icons.Outlined.SettingsRemote, "TV'yi yönet", "Açılanı değiştir, telefonda sürdür") { git(Kumanda) } }
        if (Ag.bagli) item { AyarSatiri(Icons.Outlined.Sync, "Şimdi eşitle") { Ag.simdiEsitle(); Merkez.ileti("Eşitleniyor…") } }
        item { Baslik("Altyazı ve ses") }
        item { AyarAnahtar(Icons.Outlined.ClosedCaption, "Altyazıyı kendiliğinden aç", null, "altyazi", "1") }
        item { AyarAnahtar(Icons.Outlined.Translate, "Altyazıyı çevir", "Yabancı altyazıyı izlerken çevirir. Dil bir kez indirilir, sonra internetsiz çalışır.", "ceviri", "0") }
        item { AyarAnahtar(Icons.Outlined.ClosedCaption, "Çift altyazı", "Çeviri açıkken özgün satır da görünür", "cift", "0") }
        item { AyarSatiri(Icons.Outlined.Language, "Çeviri dili", deger = DILLER.firstOrNull { it.first == Yazi.hedef }?.second) { secim("Çeviri dili", "cevdil", "tr", DILLER) } }
        item { AyarSatiri(Icons.Outlined.Audiotrack, "Tercih edilen ses", deger = DILLER.firstOrNull { it.first == Merkez.ayar("sesdil", "tr") }?.second) { secim("Tercih edilen ses", "sesdil", "tr", DILLER) } }
        item { AyarSatiri(Icons.Outlined.FormatSize, "Yazı boyutu", deger = mapOf("0.75" to "Küçük", "1" to "Normal", "1.3" to "Büyük", "1.6" to "Çok büyük")[Merkez.ayar("yaziboy", "1")]) { secim("Yazı boyutu", "yaziboy", "1", listOf("0.75" to "Küçük", "1" to "Normal", "1.3" to "Büyük", "1.6" to "Çok büyük")) } }
        item { Baslik("Oynatma") }
        item { AyarAnahtar(Icons.Outlined.LiveTv, "Açılışta son kanal", "Uygulama açılınca son izlediğin kanal başlar", "sonkanal", "0") }
        item { AyarAnahtar(Icons.Outlined.PauseCircle, "Canlı yayını durdur", "Duraklatınca yayın cihaza yazılır, kaldığın yerden sürer (en çok 3 saat)", "durak", "1") }
        item { AyarAnahtar(Icons.Outlined.Cached, "Yedek yayın", "Kanal açılmazsa listendeki aynı kanalın başka kopyasına geçer", "yedek", "1") }
        if (TV) item { val a = Merkez.yerel("onizle", "1") == "1"; AyarSatiri(Icons.Outlined.Preview, "Kanal önizleme", "Listede kanalın üstünde durunca küçük görüntüsü oynar", if (a) "Açık" else "Kapalı") { Merkez.yerelYaz("onizle", if (a) "0" else "1") } }
        if (TV) item { AyarSatiri(Icons.Outlined.Speed, "Görüntü hızını eşle", "Kayan görüntüde takılmayı önler. Kanal değişirken ekran bir an kararabilir.", if (Merkez.yerel("hizesle", "0") == "1") "Açık" else "Kapalı") { Merkez.yerelYaz("hizesle", if (Merkez.yerel("hizesle", "0") == "1") "0" else "1") } }
        item { AyarAnahtar(Icons.Outlined.SkipNext, "Sonraki bölüme geç", "Bölüm bitince sıradaki başlar", "sonraki", "1") }
        if (!TV) item { AyarAnahtar(Icons.Outlined.PictureInPictureAlt, "Küçük pencere", "Uygulamadan çıkınca görüntü köşede sürer", "pencere", "1") }
        if (!TV) item { AyarAnahtar(Icons.Outlined.Headphones, "Arka planda çal", "Ekran kapalıyken ses sürer", "arka", "1") }
        item { AyarSatiri(Icons.Outlined.Speed, "Ön yükleme", "Donma olursa Yüksek seç; kanal geçişi için Düşük", mapOf("0" to "Düşük", "1" to "Normal", "2" to "Yüksek")[Merkez.yerel("tampon", "1")]) { secim("Ön yükleme", "tampon", "1", listOf("0" to "Düşük", "1" to "Normal", "2" to "Yüksek"), true) } }
        item { AyarSatiri(Icons.Outlined.SwapHoriz, "Canlı yayın biçimi", "Xtream hesaplarında", if (Merkez.yerel("hls") == "1") "HLS" else "TS") { secim("Canlı yayın biçimi", "hls", "0", listOf("0" to "TS (hızlı açılır)", "1" to "HLS (zayıf internette daha kararlı)"), true) } }
        if (TV) { item { Baslik("Kumandanın renkli tuşları") }; items(4) { i -> val v = Merkez.yerel("tus$i", TUS_ILK[i]); AyarSatiri(Icons.Outlined.Circle, TUS_ADI[i], TUS_IS.firstOrNull { it.first == v }?.second, renk = TUS_RENK[i]) { Menu.ac(TUS_ADI[i], TUS_IS.map { (k, a) -> Sec(a, secili = k == v) { Merkez.yerelYaz("tus$i", k) } }, "Yayın izlerken çalışır") } } }
        item { Baslik("Takip") }
        item { AyarSatiri(Icons.Outlined.SportsSoccer, "Takımım", "Yayın akışında maçı bulununca önceden haber verir", Merkez.ayar("takim").ifEmpty { "Seç" }) { takim = true } }
        item { Baslik("Görünüm") }
        if (!TV) item { AyarSatiri(Icons.Outlined.DarkMode, "Tema", deger = mapOf("0" to "Sistem", "1" to "Açık", "2" to "Koyu")[Merkez.yerel("tema", "0")]) { secim("Tema", "tema", "0", listOf("0" to "Sistem", "1" to "Açık", "2" to "Koyu"), true) } }
        item { val c = LocalContext.current; var a by remember { mutableStateOf(Simge.acikMi(c)) }; AyarSatiri(Icons.Outlined.Palette, "Uygulama simgesi", if (TV) null else "Değişince simge ana ekranda birkaç saniye kaybolup geri gelebilir", if (a) "Aydınlık" else "Koyu") { Menu.ac("Uygulama simgesi", listOf(Sec("Aydınlık", Icons.Outlined.LightMode, a) { a = true; Simge.sec(c, true) }, Sec("Koyu", Icons.Outlined.DarkMode, !a) { a = false; Simge.sec(c, false) })) } }
        item { AyarAnahtar(Icons.Outlined.CleaningServices, "Kanal adlarını sadeleştir", "\"TR: KANAL FHD\" yerine \"KANAL\" yazar", "temiz", "1") }
        item { AyarSatiri(Icons.Outlined.Tune, "Kanal grupları", "Gizle ya da şifreyle kilitle") { git(Grupla(CANLI)) } }
        item { AyarSatiri(Icons.Outlined.Movie, "Film grupları") { git(Grupla(FILM)) } }; item { AyarSatiri(Icons.Outlined.VideoLibrary, "Dizi grupları") { git(Grupla(DIZI)) } }
        if (Merkez.olu.isNotEmpty()) item { AyarSatiri(Icons.Outlined.HealthAndSafety, "Gizlenen çalışmayan kanallar", "Dokununca hepsi geri gelir", "${Merkez.olu.size}") { Merkez.oluKoy(emptySet()) } }
        item { Baslik("Çocuk kilidi") }
        item { val y = Merkez.yetiskinGizle; AyarSatiri(Icons.Outlined.ChildCare, "Yetişkin gruplarını gizle", null, if (y) "Açık" else "Kapalı") { if (y && Merkez.pinVar && !Merkez.kilitAcik) pin = "yet" else { Merkez.ayarYaz("yetiskin", if (y) "0" else "1"); Merkez.kilitle() } } }
        item { AyarSatiri(Icons.Outlined.Pin, if (Merkez.pinVar) "Şifreyi değiştir ya da kaldır" else "Şifre belirle", "4 rakam; kilitli gruplar için") { pin = if (Merkez.pinVar) "degis" else "yeni" } }
        if (Merkez.pinVar) item { AyarSatiri(if (Merkez.kilitAcik) Icons.Outlined.Lock else Icons.Outlined.LockOpen, if (Merkez.kilitAcik) "Yeniden kilitle" else "Kilitli grupları göster", "Uygulama kapanınca yeniden kilitlenir") { if (Merkez.kilitAcik) Merkez.kilitle() else pin = "ac" } }
        item { Baslik("Veri") }
        item { AyarSatiri(Icons.Outlined.Update, "Listeleri yenile", deger = Merkez.ayar("yenile", "24").let { if (it == "0") "Elle" else if (it == "168") "Haftada bir" else "$it saatte bir" }) { secim("Listeleri yenile", "yenile", "24", listOf("12" to "12 saatte bir", "24" to "Her gün", "168" to "Haftada bir", "0" to "Yalnızca elle")) } }
        item { AyarSatiri(Icons.Outlined.VideoLibrary, "Kitaplığım", "İndirilenler, kayıtlar, hatırlatmalar, geçmiş") { git(Kutuphane) } }
        item { Yazi1("$AD ${BuildConfig.VERSION_NAME.ifEmpty { "" }}\nBu uygulama kanal ya da yayın sağlamaz; yalnızca eklediğin listeyi oynatır.", 13.sp, Renk.soluk, m = Modifier.padding(24.dp), sira = 18.sp) }
    }
    pin?.let { n -> PinPaneli(when (n) { "yeni", "degis2" -> "Yeni şifre"; else -> "Şifre" }, { pin = null }) { p -> when (n) {
        "yeni", "degis2" -> { Merkez.pinKoy(p); pin = null; Merkez.ileti("Şifre kaydedildi"); true }
        "degis" -> if (Merkez.kilitAc(p)) { pin = null; Merkez.kilitle(); Menu.ac("Şifre", listOf(Sec("Şifreyi değiştir", Icons.Outlined.Edit) { pin = "degis2" }, Sec("Şifreyi kaldır", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Merkez.pinKoy("") })); true } else false
        else -> if (Merkez.kilitAc(p)) { if (n == "yet") { Merkez.ayarYaz("yetiskin", "0"); Merkez.kilitle() }; pin = null; true } else false } } }
}

@Composable
private fun KaynakSatiri(x: Kaynak) {
    val n by oku(IntArray(4), x.id, Merkez.katSurum) { Merkez.kat.sayi(x.id) }; var bilgi by remember { mutableStateOf<String?>(null) }
    if (x.xtream) LaunchedEffect(x) { bilgi = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { val u = Xtream(x).hesap().getJSONObject("user_info"); val b = u.optString("exp_date").toLongOrNull(); (if (b == null) "Süresiz" else "Bitiş: " + Instant.ofEpochSecond(b).atZone(ZoneId.systemDefault()).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Metin.TR))) + " · bağlantı ${u.optString("active_cons", "0")}/${u.optString("max_connections", "1")}" }.getOrNull() } }
    AyarSatiri(if (x.xtream) Icons.Outlined.Dns else Icons.Outlined.PlaylistPlay, x.ad, (if (x.acik) "%,d kanal · %,d film · %,d dizi".format(Metin.TR, n[0], n[1], n[2]) else "Kapalı") + (bilgi?.let { "\n$it" } ?: "")) {
        Menu.ac(x.ad, listOf(Sec("Şimdi yenile", Icons.Outlined.Refresh) { Merkez.yenile(x) }, Sec(if (x.acik) "Kapat (silmeden gizle)" else "Aç", if (x.acik) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility) { Merkez.kaynakYaz(x.copy(acik = !x.acik)) }, Sec("Düzenle", Icons.Outlined.Edit) { Duzen.acik = x }, Sec("Sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi, kapat = false) { Menu.ac("${x.ad} silinsin mi?", listOf(Sec("Sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Merkez.kaynakSil(x) }, Sec("Vazgeç") {}), "Bağlı cihazlardan da silinir.") })) }
    if (Duzen.acik?.id == x.id) Panel({ Duzen.acik = null }) { var ad by remember { mutableStateOf(x.ad) }; var u by remember { mutableStateOf(x.url) }; var kul by remember { mutableStateOf(x.kullanici) }; var sif by remember { mutableStateOf(x.sifre) }; var epg by remember { mutableStateOf(x.epg) }; var ua by remember { mutableStateOf(x.ua) }
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { Yazi1("Listeyi düzenle", 20.sp, kalin = FontWeight.Bold); Alan("Ad", ad, ilk = TV) { ad = it }; if (!x.url.startsWith("dosya:")) Alan("Adres", u, tur = KeyboardType.Uri) { u = it }; if (x.xtream) { Alan("Kullanıcı adı", kul) { kul = it }; Alan("Şifre", sif, gizli = true, tur = KeyboardType.Password) { sif = it } }; Alan("Yayın akışı adresi (isteğe bağlı)", epg, tur = KeyboardType.Uri) { epg = it }; Alan("User-Agent (isteğe bağlı)", ua) { ua = it }
            Dugme("Kaydet", Icons.Outlined.Check, true, m = Modifier.fillMaxWidth()) { val y = x.copy(ad = ad.trim().ifEmpty { x.ad }, url = u.trim(), kullanici = kul.trim(), sifre = sif.trim(), epg = epg.trim(), ua = ua.trim()); Merkez.kaynakYaz(y); Merkez.yenile(y); Duzen.acik = null } } }
}
private object Duzen { var acik by mutableStateOf<Kaynak?>(null) }

@Composable
fun PinPaneli(baslik: String, kapat: () -> Unit, dene: (String) -> Boolean) = Panel(kapat) { var p by remember { mutableStateOf("") }; var h by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Yazi1(baslik, 20.sp, kalin = FontWeight.Bold, m = Modifier.fillMaxWidth()); Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(4) { Box(Modifier.size(18.dp).clip(RoundedCornerShape(50)).background(if (h) Renk.kirmizi else if (it < p.length) Renk.vurgu else Renk.soluk.copy(alpha = 0.3f))) } }
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2)).forEach { r -> Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { r.forEach { n -> if (n == -1) Spacer(Modifier.size(82.dp, 58.dp)) else Kutu(Modifier.size(82.dp, 58.dp), RoundedCornerShape(20.dp), Renk.cam, ilk = n == 1, tik = { h = false; if (n == -2) p = p.dropLast(1) else if (p.length < 4) { p += n; if (p.length == 4) { val q = p; p = ""; if (!dene(q)) h = true } } }) { if (n == -2) Icon(Icons.Outlined.Backspace, "Sil", Modifier.align(Alignment.Center), tint = Renk.yazi) else Yazi1("$n", 24.sp, kalin = FontWeight.SemiBold, m = Modifier.align(Alignment.Center)) } } } } }
}

@Composable
fun GruplaSayfa(tur: Int, geri: () -> Unit) { val s = Merkez.surum; val l by oku(emptyList<String>(), tur, Merkez.katSurum) { Merkez.kat.tumGruplar(tur) }
    Column(Modifier.fillMaxSize()) { SayfaBasi(when (tur) { CANLI -> "Kanal grupları"; FILM -> "Film grupları"; else -> "Dizi grupları" }, "Gizlemek ya da kilitlemek için seç", geri)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ALT_BOSLUK)) { items(l) { g -> val d = remember(s, g) { Merkez.grupDurum(tur, g) }; if (!(Merkez.yetiskinGizle && Metin.yetiskin(g) && !Merkez.kilitAcik) && !(d == 2 && !Merkez.kilitAcik)) AyarSatiri(when (d) { 1 -> Icons.Outlined.VisibilityOff; 2 -> Icons.Outlined.Lock; else -> Icons.Outlined.Folder }, g, deger = listOf("Görünür", "Gizli", "Kilitli")[d], ilk = g == l.first()) { Menu.ac(g, listOf(Sec("Görünür", Icons.Outlined.Visibility, d == 0) { Merkez.grupYaz(tur, g, 0) }, Sec("Gizli", Icons.Outlined.VisibilityOff, d == 1) { Merkez.grupYaz(tur, g, 1) }, Sec("Kilitli", Icons.Outlined.Lock, d == 2, alt = if (Merkez.pinVar) null else "Önce Ayarlar'dan şifre belirle") { if (Merkez.pinVar) Merkez.grupYaz(tur, g, 2) })) } } } } }

@Composable
fun KaynakEkleSayfa(geri: () -> Unit) {
    var tur by rememberSaveable { mutableIntStateOf(0) }; var ad by rememberSaveable { mutableStateOf("") }; var u by rememberSaveable { mutableStateOf("") }; var kul by rememberSaveable { mutableStateOf("") }; var sif by remember { mutableStateOf("") }; var epg by rememberSaveable { mutableStateOf("") }; var is1 by remember { mutableStateOf(false) }; var hata by remember { mutableStateOf<String?>(null) }
    fun bitti(h: String?) { is1 = false; hata = h; if (h == null) { Merkez.ileti("Liste eklendi"); geri() } }
    val dosya = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { x -> if (x != null) { is1 = true; hata = null; Merkez.dosyaKaynagi(x, ad.trim().ifEmpty { "Dosyadan" }, ::bitti) } }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) { SayfaBasi("Liste ekle", geri = geri)
        Column(Modifier.padding(horizontal = 20.dp).widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Xtream hesabı", "M3U adresi").plus(if (TV) emptyList() else listOf("M3U dosyası")).forEachIndexed { i, a -> Cip(a, i == tur, ilk = i == 0) { tur = i; hata = null } } }
            Yazi1(when (tur) { 0 -> "Sağlayıcının verdiği sunucu adresi, kullanıcı adı ve şifre. Diziler, yayın akışı ve geriye dönük izleme de gelir."; 1 -> "http ile başlayan liste adresi. İçinde kullanıcı adı ve şifre geçiyorsa hesap olarak açılır."; else -> "Telefondaki .m3u dosyası. Dosyadan eklenen liste TV'ye geçmez; TV için adres ya da hesap ekle." }, 14.sp, Renk.soluk, sira = 20.sp)
            Alan("Listenin adı (isteğe bağlı)", ad) { ad = it }
            if (tur < 2) Alan(if (tur == 0) "Sunucu, ör. http://sunucu.com:8080" else "Liste adresi", u, tur = KeyboardType.Uri) { u = it }
            if (tur == 0) { Alan("Kullanıcı adı", kul) { kul = it }; Alan("Şifre", sif, gizli = true, tur = KeyboardType.Password) { sif = it } }
            if (tur == 1) Alan("Yayın akışı adresi, XMLTV (isteğe bağlı)", epg, tur = KeyboardType.Uri) { epg = it }
            hata?.let { Yazi1(it, 15.sp, Renk.kirmizi) }
            if (is1) { Yazi1(Merkez.durum.ifEmpty { "Bağlanılıyor…" }, 15.sp, Renk.vurgu); LinearProgressIndicator(Modifier.fillMaxWidth(), color = Renk.vurgu) }
            else Dugme(if (tur == 2) "Dosya seç" else "Ekle", if (tur == 2) Icons.Outlined.FolderOpen else Icons.Outlined.Check, true, m = Modifier.fillMaxWidth()) { hata = null
                val a = u.trim().let { if (it.isNotEmpty() && "://" !in it) "http://$it" else it }
                when { tur == 2 -> dosya.launch(arrayOf("*/*")); a.isEmpty() -> hata = "Adresi yaz"; tur == 0 && (kul.isBlank() || sif.isBlank()) -> hata = "Kullanıcı adı ve şifreyi yaz"
                    else -> { is1 = true; val h = runCatching { java.net.URI(a).host }.getOrNull().orEmpty(); Merkez.kaynakEkle(Kaynak(Merkez.yeniId(), ad.trim().ifEmpty { h.ifEmpty { "Listem" } }, if (tur == 0) "xtream" else "m3u", a, kul.trim(), sif.trim(), epg.trim()), ::bitti) } } }
            if (TV) Yazi1("Kumandayla yazmak zor geliyorsa telefonu bağla; listeyi oradan ekleyince buraya da gelir.", 14.sp, Renk.soluk); Spacer(Modifier.height(ALT_BOSLUK)) } }
}

fun kareCiz(s: String, n: Int = 520): android.graphics.Bitmap { val m = com.google.zxing.qrcode.QRCodeWriter().encode(s, com.google.zxing.BarcodeFormat.QR_CODE, n, n, mapOf(com.google.zxing.EncodeHintType.MARGIN to 2)); val p = IntArray(n * n) { if (m.get(it % n, it / n)) 0xFF101426.toInt() else -1 }; return android.graphics.Bitmap.createBitmap(p, n, n, android.graphics.Bitmap.Config.ARGB_8888) }

/** Kareyi okur ve bağlanır: bariptv://esles?kod=…&h=…&p=… */
fun kareIsle(s: String, bitti: (Boolean, String) -> Unit) { val u = android.net.Uri.parse(s); if (u.scheme != "bariptv") { bitti(false, "Bu kare $AD'ye ait değil"); return }; Ag.esles(u.getQueryParameter("kod").orEmpty(), u.getQueryParameter("h").orEmpty(), u.getQueryParameter("p")?.toIntOrNull() ?: 47113, bitti) }

@Composable
fun EslesSayfa(geri: () -> Unit) { val c = LocalContext.current; var kod by remember { mutableStateOf("") }; var is1 by remember { mutableStateOf(false) }; var ileti by remember { mutableStateOf("") }; var tamam by remember { mutableStateOf(false) }; val e = Ag.esler
    fun sonuc(t: Boolean, s: String) { is1 = false; ileti = s; tamam = t }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) { SayfaBasi(if (TV) "Telefonu bağla" else "TV'yi bağla", geri = geri)
        if (TV) Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            val b = remember(Ag.kod, e) { kareCiz(Ag.kare()).asImageBitmap() }; Image(b, "Eşleştirme karesi", Modifier.size(250.dp).clip(RoundedCornerShape(24.dp))); Spacer(Modifier.width(36.dp))
            Column { Yazi1("1. Telefonda $AD uygulamasını aç", 19.sp); Yazi1("2. Ayarlar › TV'yi bağla", 19.sp, m = Modifier.padding(vertical = 8.dp)); Yazi1("3. Bu kareyi okut ya da kodu yaz", 19.sp); Yazi1(Ag.kodum(), 38.sp, Renk.vurgu, FontWeight.Bold, Modifier.padding(vertical = 18.dp)); if (e.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.CheckCircle, null, tint = Renk.canliYesil); Yazi1("Bağlı: " + e.joinToString { it.ad }, 18.sp, m = Modifier.padding(start = 8.dp)) } else Yazi1("İki cihaz aynı Wi-Fi'da olmalı", 15.sp, Renk.soluk); Spacer(Modifier.height(16.dp)); Dugme("Tamam", ilk = true, tik = geri) }
        } else Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (e.isNotEmpty()) Cam(Modifier.fillMaxWidth()) { e.forEach { Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.CheckCircle, null, tint = Renk.canliYesil); Yazi1("${it.ad} bağlı", 17.sp, kalin = FontWeight.SemiBold, m = Modifier.padding(start = 10.dp)) } } }
            Yazi1("TV'de $AD › Ayarlar › Telefonu bağla ekranını aç. İki cihaz aynı Wi-Fi'da olmalı.", 15.sp, Renk.soluk, sira = 21.sp)
            Dugme("TV'deki kareyi okut", Icons.Outlined.QrCodeScanner, true, m = Modifier.fillMaxWidth()) { com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(c, com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()).startScan().addOnSuccessListener { b -> is1 = true; kareIsle(b.rawValue.orEmpty(), ::sonuc) }.addOnFailureListener { ileti = "Kare okuyucu açılamadı. Kodu yaz." } }
            Yazi1("ya da kodu yaz", 14.sp, Renk.soluk); Alan("XXXX-XXXX-XXXX", kod, tamam = { is1 = true; Ag.esles(kod, "", 0, ::sonuc) }) { kod = it.uppercase(java.util.Locale.ROOT) }
            if (is1) { Yazi1("TV aranıyor…", 15.sp, Renk.vurgu); LinearProgressIndicator(Modifier.fillMaxWidth(), color = Renk.vurgu) } else Dugme("Bağlan", m = Modifier.fillMaxWidth()) { is1 = true; ileti = ""; Ag.esles(kod, "", 0, ::sonuc) }
            if (ileti.isNotEmpty()) Yazi1(ileti, 16.sp, if (tamam) Renk.canliYesil else Renk.kirmizi, FontWeight.SemiBold)
            if (Ag.bagli) Dugme("Bağlantıyı kaldır", Icons.Outlined.LinkOff) { Ag.ayir(); ileti = "Bağlantı kaldırıldı"; tamam = false }; Spacer(Modifier.height(ALT_BOSLUK)) } }
}

/** TV'de ne açıksa telefondan yönetir. */
@Composable
fun KumandaSayfa(git: (Ekran) -> Unit, geri: () -> Unit) { val tvler = Ag.esler.filter { it.tv }; var i by remember { mutableIntStateOf(0) }; val e = tvler.getOrNull(i.coerceIn(0, (tvler.size - 1).coerceAtLeast(0))); var d by remember { mutableStateOf<org.json.JSONObject?>(null) }; val o = d?.optJSONObject("oge")?.let { ogeden(it) }
    LaunchedEffect(e?.adres) { while (true) { if (e != null) Ag.komutGonder(e, org.json.JSONObject().put("t", "durum")) { d = it }; kotlinx.coroutines.delay(2000) } }
    fun tus(k: String) { if (e != null) Ag.komutGonder(e, org.json.JSONObject().put("t", "tus").put("c", k)) { if (it != null) d = it } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { SayfaBasi("TV", e?.ad, geri) { if (tvler.size > 1) Dugme("Değiştir") { Menu.ac("TV seç", tvler.mapIndexed { n, x -> Sec(x.ad, Icons.Outlined.Tv, n == i) { i = n } }) } }
        if (e == null) Bos(Icons.Outlined.Tv, "TV şu an bağlı değil", "TV'de $AD uygulamasını aç; aynı Wi-Fi'daysa birkaç saniyede bağlanır.", "TV'yi bağla") { git(Esles) } else Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Cam(Modifier.fillMaxWidth(), 28.dp, 22.dp) { if (o == null) { Yazi1("TV'de açık bir yayın yok", 18.sp, kalin = FontWeight.SemiBold); Yazi1("Bir kanala ya da filme uzun basıp \"${e.ad} cihazında oynat\" de.", 14.sp, Renk.soluk, m = Modifier.padding(top = 6.dp), sira = 20.sp) } else { Row(verticalAlignment = Alignment.CenterVertically) { Logo(o, Modifier.size(84.dp, 62.dp)); Column(Modifier.padding(start = 14.dp)) { Yazi1(Merkez.ad(o), 19.sp, kalin = FontWeight.Bold, satir = 2); Yazi1(o.grup, 13.sp, Renk.soluk, satir = 1) } }; val su = d!!.optLong("su"); if (su > 0) { Spacer(Modifier.height(16.dp)); Cubuk(d!!.optLong("ko").toFloat() / su, Modifier.fillMaxWidth(), kalinlik = 6.dp); Row(Modifier.fillMaxWidth().padding(top = 5.dp)) { Yazi1(sureYazi(d!!.optLong("ko")), 13.sp, Renk.soluk, m = Modifier.weight(1f)); Yazi1(sureYazi(su), 13.sp, Renk.soluk) } } } }
            if (o != null) { Row(Modifier.padding(vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { YuvarlakDugme(Icons.Outlined.SkipPrevious, "Önceki", 56) { tus("once") }; if (o.tur != CANLI) YuvarlakDugme(Icons.Outlined.Replay10, "10 saniye geri", 56) { tus("geri") }; YuvarlakDugme(if (d!!.optBoolean("oynuyor")) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Oynat ya da duraklat", 76, Color.White, Renk.dolu) { tus("oynat") }; if (o.tur != CANLI) YuvarlakDugme(Icons.Outlined.Forward10, "10 saniye ileri", 56) { tus("ileri") }; YuvarlakDugme(Icons.Outlined.SkipNext, "Sonraki", 56) { tus("sonra") } }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Dugme("Ses −", Icons.Outlined.VolumeDown) { tus("ses-") }; Dugme("Ses +", Icons.Outlined.VolumeUp) { tus("ses+") } }; Spacer(Modifier.height(22.dp))
                Dugme("Telefonda sürdür", Icons.Outlined.PhoneAndroid, true, m = Modifier.fillMaxWidth()) { val k = d!!.optLong("ko"); val p = d!!.optJSONObject("p")?.let { Program(o.epg, it.optLong("b"), it.optLong("s"), it.optString("a")) }; tus("kapat"); Motor.oynat(o, null, k.takeIf { o.tur != CANLI && it > 0 }, p) }; Spacer(Modifier.height(10.dp)); Dugme("TV'de kapat", Icons.Outlined.Close, m = Modifier.fillMaxWidth()) { tus("kapat") } }
            Spacer(Modifier.height(ALT_BOSLUK)) } }
}
