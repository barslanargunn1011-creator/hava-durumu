package com.barslan.ev

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

const val LINK = "https://github.com/barslanargunn1011-creator/hava-durumu/releases/latest/download/ev-masraflari.apk"

/** Yeni sürüm var mı diye bakar (yalnızca sürüm listesi indirilir). Arka planda çağrılır. */
fun yeniSurum(c: Context): String? = runCatching {
    val b = java.net.URL(LINK.replace("ev-masraflari.apk", "apps.json")).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }.getInputStream().bufferedReader().use { it.readText() }
    val o = org.json.JSONObject(b).getJSONObject("ev-masraflari.apk"); if (o.getLong("version") > c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode) o.optString("versionName") else null
}.getOrNull()
fun guncelle(c: Context) = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LINK))) }.onFailure { toast(c, "Tarayıcı açılamadı") }.let { }

fun turIkon(t: String) = when (t) { "Market" -> Icons.Outlined.ShoppingCart; "Kira ve aidat" -> Icons.Outlined.Home; "Faturalar" -> Icons.Outlined.ReceiptLong; "Tamirat ve eşya" -> Icons.Outlined.Build; "Yemek" -> Icons.Outlined.Restaurant
    "Bebek" -> Icons.Outlined.ChildFriendly; "Çocuk" -> Icons.Outlined.ChildCare; "Sağlık" -> Icons.Outlined.LocalHospital; "Giyim" -> Icons.Outlined.Checkroom; "Ulaşım" -> Icons.Outlined.DirectionsBus; "Eğlence" -> Icons.Outlined.Movie; else -> Icons.Outlined.MoreHoriz }
private val RENK = listOf(Color(0xFF1F66C9), Color(0xFF5A49C9), Color(0xFFE07A12), Color(0xFF0F8A7B), Color(0xFFE0609A), Color(0xFFD9423B), Color(0xFFC2459B), Color(0xFF2E9A55), Color(0xFF8A6D1D), Color(0xFF3B82A8), Color(0xFF7A5AE0), Color(0xFF5F6E80))
fun turRenk(t: String) = RENK[TURLER.indexOf(t).let { if (it < 0) RENK.lastIndex else it }]

@Composable
fun Ilk(bitti: (String, String) -> Unit) {
    var ad by rememberSaveable { mutableStateOf("") }; var kod by rememberSaveable { mutableStateOf("") }; var var_ by rememberSaveable { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    Page("Yuva", "Evin harcamaları tek yerde") {
        Glass {
            Field("Adın", ad, number = false) { ad = it }; Hint("Masrafı kimin ödediğini göstermek için.")
            SwitchRow("Aile kodum var", var_) { var_ = it }
            if (var_) { Field("Aile kodu", kod, number = false) { kod = it }; Hint("İlk kuran telefonda Ayarlar › Eşleştir'de yazar. WhatsApp'tan gelen kodu yapıştırabilirsin.") }
        }
        ErrorText(err)
        SaveRow(text = "Başla") { val k = kodBul(kod); err = if (ad.isBlank()) "Adını yaz." else if (var_ && k == null) "Kod 12 harf ve rakamdan oluşur, eksik görünüyor." else null; if (err == null) bitti(ad.trim(), if (var_) k!! else "") }
    }
}
/** Yazılan ya da mesajıyla yapıştırılan koddan aile kodunu ayıklar. */
fun kodBul(t: String): String? = Regex("[A-Za-z2-9]{4}[- ][A-Za-z2-9]{4}[- ][A-Za-z2-9]{4}").find(t)?.value?.takeIf { Kilit.gecerli(it) }?.let { duz(it) } ?: t.trim().takeIf { Kilit.gecerli(it) && it.length <= 16 }?.let { duz(it) }
private fun duz(k: String) = Kilit.sade(k).chunked(4).joinToString("-")

@Composable
fun Ozet(ui: Ui) {
    val ym = YearMonth.now(); val l = ui.d.ay(ym); val t = l.sumOf { it.tutar }; val b = ui.d.o.butce
    val c = LocalContext.current; val yeni by produceState<String?>(null) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { yeniSurum(c) } }
    Page("Yuva", serit = { IsimSeridi("Yuva", ymText(ym) + if (ui.durum.isNotEmpty()) " · ${ui.durum}" else "", 0xFF1857AE, 0xFF3D86E8) { SeritDugme({ ui.ac("esle") }) { Icon(Icons.Outlined.People, "Eşleştir", Modifier.size(21.dp), Color.White) } } }) {
        if (yeni != null) { Glass { Line(Icons.Outlined.SystemUpdate, Accent, "Yeni sürüm var ($yeni)", "İndir, açılan dosyaya dokunup kur. Kayıtların silinmez."); SmallBtn("Güncelle") { guncelle(c) } }; Spacer(Modifier.height(12.dp)) }
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(HeroBrush).clickable { ui.ac("butce") }.padding(20.dp)) {
            val ak = Color.White
            if (b > 0) {
                Text(if (t <= b) "Bütçeden kalan" else "Bütçe aşıldı", color = ak, fontSize = 15.sp); Text(money(kotlin.math.abs(b - t)), color = ak, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp)); Cubuk((t / b).toFloat(), if (t > b) Color(0xFFFFC2B8) else ak, ak.copy(alpha = 0.28f)); Spacer(Modifier.height(10.dp))
                Row { Text("Harcanan ${money(t)}", Modifier.weight(1f), color = ak, fontSize = 15.sp); Text("Bütçe ${money(b)}", color = ak, fontSize = 15.sp) }
                val kalanGun = ym.lengthOfMonth() - LocalDate.now().dayOfMonth + 1
                if (t < b) Text("Günde en çok ${money(Math.floor((b - t) / kalanGun))} harcayabilirsiniz", Modifier.padding(top = 6.dp), color = ak, fontSize = 14.sp)
            } else { Text("Bu ay harcanan", color = ak, fontSize = 15.sp); Text(money(t), color = ak, fontSize = 36.sp, fontWeight = FontWeight.Bold); Text("Bütçe koymak için dokun, ne kadar kaldığını göstereyim", color = ak, fontSize = 14.sp) }
        }
        Spacer(Modifier.height(12.dp))
        Glass(pad = 12) { Line(Icons.Outlined.ChildFriendly, turRenk("Bebek"), "Bebek", "Bez, mama, sağlık…", money(l.filter { it.tur == "Bebek" }.sumOf { it.tutar }), "bu ay") { ui.ac("bebek") } }
        val kim = l.groupBy { it.kim }.mapValues { g -> g.value.sumOf { it.tutar } }.entries.sortedByDescending { it.value }
        if (kim.size > 1) kim.chunked(2).forEach { r -> Row(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (k, v) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.76f)).padding(14.dp)) { Hint("$k ödedi"); Text(money(v), color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { BigBtn("Masraf ekle", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Add) { ui.ac("masraf") } }
        if (l.isNotEmpty()) { Section("Nereye gitti?"); Glass { Turler(l, ui.d.o.turButce) } }
        else Hint("Bu ay henüz masraf yok.", Modifier.padding(24.dp))
        if (l.isNotEmpty()) { Section("Son kayıtlar"); Glass { l.take(5).forEach { SatirH(it, ui) } } }
    }
}
@Composable
fun Cubuk(o: Float, renk: Color, zemin: Color = Color(0x1714202B)) = Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).background(zemin)) { Box(Modifier.fillMaxWidth(o.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(renk)) }

@Composable
fun Turler(l: List<Harcama>, butce: Map<String, Double>) {
    val top = l.sumOf { it.tutar }.coerceAtLeast(0.01)
    l.groupBy { it.tur }.mapValues { g -> g.value.sumOf { it.tutar } }.entries.sortedByDescending { it.value }.forEach { (t, v) ->
        val b = butce[t] ?: 0.0
        Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(turIkon(t), turRenk(t), 44); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row { Text(t, Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(money(v), color = if (b > 0 && v > b) Danger else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                if (b > 0) Hint(if (v <= b) "Bütçe ${money(b)}, ${money(b - v)} kaldı" else "Bütçe ${money(b)}, ${money(v - b)} aşıldı")
                Spacer(Modifier.height(6.dp)); Cubuk((if (b > 0) v / b else v / top).toFloat(), if (b > 0 && v > b) Danger else turRenk(t))
            }
        }
    }
}
@Composable
private fun SatirH(x: Harcama, ui: Ui) = Line(turIkon(x.tur), turRenk(x.tur), x.not.ifEmpty { x.tur }, "${LocalDate.ofEpochDay(x.tarih).format(trShort)} · ${x.kim}" + if (x.not.isNotEmpty()) " · ${x.tur}" else "", money(x.tutar)) { ui.ac("masraf:${x.id}") }

@Composable
private fun aySec(): YearMonth { var off by rememberSaveable { mutableIntStateOf(0) }; val ym = YearMonth.now().plusMonths(off.toLong()); Stepper(ymText(ym), { off-- }) { if (off < 0) off++ }; return ym }

@Composable
fun Kayitlar(ui: Ui) {
    var q by rememberSaveable { mutableStateOf("") }; var tur by rememberSaveable { mutableStateOf("") }
    Page("Kayıtlar", trailing = { Round(Icons.Outlined.Add, "Masraf ekle") { ui.ac("masraf") } }) {
        var ym = YearMonth.now()
        Glass { ym = aySec(); Field("Ara", q, number = false) { q = it } }
        val hepsi = ui.d.ay(ym); val l = hepsi.filter { (tur.isEmpty() || it.tur == tur) && (q.isBlank() || (it.not + " " + it.tur + " " + it.kim).lowercase(TR).contains(q.trim().lowercase(TR))) }
        val ts = hepsi.map { it.tur }.distinct()
        if (ts.size > 1) Box(Modifier.padding(start = 16.dp, top = 12.dp)) { Chips(listOf("Hepsi") + ts, ts.indexOf(tur) + 1) { tur = if (it == 0) "" else ts[it - 1] } }
        if (l.isEmpty()) Hint("Kayıt yok.", Modifier.padding(24.dp)) else Glass { Info("Toplam", money(l.sumOf { it.tutar }), Accent, true); l.forEach { SatirH(it, ui) } }
    }
}

@Composable
fun Aylar(ui: Ui) {
    val c = LocalContext.current
    Page("Aylar") {
        val son = (5 downTo 0).map { YearMonth.now().minusMonths(it.toLong()) }; val v = son.map { m -> ui.d.ay(m).sumOf { it.tutar } }; val top = maxOf(1.0, v.max(), ui.d.o.butce)
        Glass {
            Row(Modifier.fillMaxWidth().height(170.dp), verticalAlignment = Alignment.Bottom) {
                son.forEachIndexed { i, m -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (v[i] > 0) Text(if (v[i] >= 1000) one(v[i] / 1000) + " bin" else "${v[i].toInt()}", color = Ink, fontSize = 11.sp, maxLines = 1)
                    Box(Modifier.padding(horizontal = 7.dp).fillMaxWidth().height((v[i] * 118 / top).dp.coerceAtLeast(3.dp)).clip(RoundedCornerShape(7.dp)).background(if (ui.d.o.butce > 0 && v[i] > ui.d.o.butce) Danger else Accent))
                    Text(m.month.getDisplayName(java.time.format.TextStyle.SHORT, TR), Modifier.padding(top = 4.dp), color = Muted, fontSize = 12.sp) } }
            }
            if (ui.d.o.butce > 0) Hint("Kırmızı: bütçe aşılmış ay", Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))
        Glass {
            val ym = aySec(); val l = ui.d.ay(ym); val t = l.sumOf { it.tutar }; Spacer(Modifier.height(8.dp))
            Info("Toplam", money(t), Accent, true)
            if (ui.d.o.butce > 0) { Info("Bütçe", money(ui.d.o.butce)); Info(if (t <= ui.d.o.butce) "Kalan" else "Aşılan", money(kotlin.math.abs(ui.d.o.butce - t)), if (t <= ui.d.o.butce) Accent else Danger) }
            l.groupBy { it.kim }.forEach { (k, x) -> Info("$k ödedi", money(x.sumOf { it.tutar })) }
            Turler(l, ui.d.o.turButce)
            if (l.isNotEmpty()) { Spacer(Modifier.height(10.dp)); SmallBtn("Excel olarak paylaş") { runCatching { csv(c, ym, l) }.onSuccess { share(c, it, "text/csv") }.onFailure { toast(c, "Hazırlanamadı") } } }
        }
    }
}
private fun csv(c: Context, ym: YearMonth, l: List<Harcama>): File {
    fun q(t: String) = "\"" + t.replace("\"", "\"\"").let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it } + "\""
    return File(File(c.cacheDir, "rapor").apply { mkdirs() }, "Ev masrafları $ym.csv").apply { writeText("\uFEFFTarih;Tür;Açıklama;Kim;Tutar\r\n" + l.sortedBy { it.tarih }.joinToString("") { val g = LocalDate.ofEpochDay(it.tarih); "%02d.%02d.%d;".format(g.dayOfMonth, g.monthValue, g.year) + "${q(it.tur)};${q(it.not)};${q(it.kim)};${String.format(TR, "%.2f", it.tutar)}\r\n" }) }
}

@Composable
fun MasrafForm(ui: Ui, id: String, geri: () -> Unit) {
    val c = LocalContext.current; val old = ui.d.h[id]
    val hazir = id.takeIf { it.startsWith("+") }?.drop(1)
    var tur by rememberSaveable { mutableStateOf(old?.tur ?: if (hazir != null) "Bebek" else "Market") }; var tutar by rememberSaveable { mutableStateOf(num(old?.tutar ?: 0.0)) }; var tarih by rememberSaveable { mutableLongStateOf(old?.tarih ?: LocalDate.now().toEpochDay()) }
    var kim by rememberSaveable { mutableStateOf(old?.kim ?: ui.ben) }; var not by rememberSaveable { mutableStateOf(old?.not ?: hazir ?: "") }; var ay by rememberSaveable { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }; var okuyor by remember { mutableStateOf(false) }; var bilgi by remember { mutableStateOf("") }
    fun oku(u: Uri) {
        okuyor = true; val yok = { okuyor = false; bilgi = "Fiş okunamadı. Elle yazabilirsin." }
        runCatching { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromFilePath(c, u)).addOnSuccessListener { t ->
            val r = Fis.oku(t.text, LocalDate.now()); okuyor = false
            r.tutar?.let { tutar = num(it) }; r.tarih?.let { tarih = it.toEpochDay() }; if (not.isBlank()) not = r.yer
            bilgi = if (r.tutar == null) "Tutar bulunamadı, elle yaz." else "Fişten okundu. Kaydetmeden önce tutarı kontrol et."
        }.addOnFailureListener { yok() } }.onFailure { yok() }
    }
    Page(if (old == null) "Masraf ekle" else "Masrafı düzenle", onBack = geri) {
        if (old == null) { Glass { Text("Fişten doldur", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Spacer(Modifier.height(10.dp)); PhotoButtons { oku(it) }; if (okuyor || bilgi.isNotEmpty()) Hint(if (okuyor) "Fiş okunuyor…" else bilgi, Modifier.padding(top = 8.dp)) }; Spacer(Modifier.height(12.dp)) }
        Glass {
            Field("Tutar (₺)", tutar) { tutar = it }; Label("Tür"); Chips(TURLER, TURLER.indexOf(tur)) { tur = TURLER[it] }
            Label("Kim ödedi?"); Chips(ui.kisiler, ui.kisiler.indexOf(kim)) { kim = ui.kisiler[it] }
            DateRow("Tarih", tarih) { tarih = it }; Field("Açıklama (ör. BİM)", not, number = false) { not = it }
            if (old == null) { SwitchRow("Her ay tekrarlansın", ay) { ay = it }; if (ay) Hint("Kira ve aidat gibi. Her ayın aynı gününde kendiliğinden yazılır.") }
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({ ui.harcama(old.copy(sil = true)); geri() })) {
            val t = parseNum(tutar)
            if (t == null || t <= 0) err = "Tutarı yaz."
            else { val g = LocalDate.ofEpochDay(tarih)
                if (ay && old == null) ui.tekrar(Tekrar(yeniId(), tur, t, kim, not.trim(), g.dayOfMonth, YearMonth.from(g).toString())) else ui.harcama(Harcama(old?.id ?: yeniId(), tarih, tur, t, kim, not.trim()))
                geri() }
        }
    }
}

private val BEBEK = listOf("Bez" to Icons.Outlined.BabyChangingStation, "Mama" to Icons.Outlined.Restaurant, "Islak mendil" to Icons.Outlined.CleaningServices, "Doktor ve ilaç" to Icons.Outlined.LocalHospital, "Kıyafet" to Icons.Outlined.Checkroom, "Oyuncak" to Icons.Outlined.Toys, "Eşya" to Icons.Outlined.Stroller, "Diğer" to Icons.Outlined.MoreHoriz)

/** Bebeğin masrafları: tek dokunuşla ekleme, aylık ve toplam döküm. */
@Composable
fun Bebek(ui: Ui, geri: () -> Unit) {
    val l = ui.d.acik.filter { it.tur == "Bebek" }; val ym = YearMonth.now(); fun ay(m: YearMonth) = l.filter { YearMonth.from(LocalDate.ofEpochDay(it.tarih)) == m }
    fun cins(h: Harcama) = BEBEK.firstOrNull { h.not.startsWith(it.first, true) }?.first ?: "Diğer"
    val bu = ay(ym); val top = bu.sumOf { it.tutar }; val gecen = ay(ym.minusMonths(1)).sumOf { it.tutar }
    Page("Bebek", onBack = geri) {
        Glass { Info("Bu ay", money(top), turRenk("Bebek"), true); Info("Geçen ay", money(gecen)); Info("Bugüne kadar", money(l.sumOf { it.tutar })); ui.d.o.turButce["Bebek"]?.let { b -> Info("Bütçeden kalan", money(b - top), if (top > b) Danger else Ink) } }
        Section("Hızlı ekle"); Tiles(BEBEK.map { (ad, ic) -> Tile(ic, turRenk("Bebek"), ad, l.firstOrNull { cins(it) == ad }?.let { "Son: ${money(it.tutar)}" } ?: "Dokun, tutarı yaz", "masraf:+$ad") }, ui.ac)
        if (bu.isNotEmpty()) { Section("Bu ay"); Glass { bu.groupBy { cins(it) }.mapValues { g -> g.value.sumOf { it.tutar } }.entries.sortedByDescending { it.value }.forEach { Info(it.key, money(it.value)) } } }
        if (l.isNotEmpty()) { Section("Son kayıtlar"); Glass { l.take(20).forEach { SatirH(it, ui) } } }
    }
}

@Composable
fun Tekrarlar(ui: Ui, geri: () -> Unit) = Page("Her ay tekrarlananlar", onBack = geri) {
    val l = ui.d.t.values.filter { !it.sil }
    Glass { if (l.isEmpty()) Hint("Masraf eklerken “Her ay tekrarlansın”ı açarsan burada görünür."); l.forEach { Line(turIkon(it.tur), turRenk(it.tur), it.not.ifEmpty { it.tur }, "Her ayın ${it.gun}. günü · ${it.kim}", money(it.tutar)) { ui.ac("tekrar:${it.id}") } } }
}
@Composable
fun TekrarForm(ui: Ui, id: String, geri: () -> Unit) {
    val t = ui.d.t[id]; if (t == null) { LaunchedEffect(Unit) { geri() }; return }
    var tutar by rememberSaveable { mutableStateOf(num(t.tutar)) }; var gun by rememberSaveable { mutableIntStateOf(t.gun) }; var err by remember { mutableStateOf<String?>(null) }
    Page(t.not.ifEmpty { t.tur }, onBack = geri) {
        Glass { Field("Tutar (₺)", tutar) { tutar = it }; Label("Ayın kaçında?"); Stepper("$gun", { gun = if (gun <= 1) 31 else gun - 1 }) { gun = if (gun >= 31) 1 else gun + 1 }; Hint("Değişiklik gelecek aylara uygulanır. Yazılmış aylar değişmez.", Modifier.padding(top = 8.dp)) }
        ErrorText(err); SaveRow({ ui.tekrar(t.copy(sil = true)); geri() }) { val v = parseNum(tutar); if (v == null || v <= 0) err = "Tutarı yaz." else { ui.tekrar(t.copy(tutar = v, gun = gun)); geri() } }
    }
}

@Composable
fun Butce(ui: Ui, geri: () -> Unit) {
    var b by rememberSaveable { mutableStateOf(num(ui.d.o.butce)) }; val tb = remember { mutableStateMapOf<String, String>().apply { ui.d.o.turButce.forEach { (k, v) -> put(k, num(v)) } } }
    Page("Bütçe", onBack = geri) {
        Glass { Field("Aylık toplam bütçe (₺)", b) { b = it }; Hint("Boş bırakırsan bütçe gösterilmez.") }
        Section("Türlere göre (istersen)"); Glass { TURLER.forEach { t -> Field(t, tb[t] ?: "") { tb[t] = it } } }
        SaveRow { ui.ortak(ui.d.o.copy(butce = parseNum(b) ?: 0.0, turButce = tb.mapValues { parseNum(it.value) ?: 0.0 }.filterValues { it > 0 })); geri() }
    }
}

@Composable
fun Esle(ui: Ui, geri: () -> Unit) {
    val c = LocalContext.current; var kod by remember { mutableStateOf(Depo.kod(c)) }; var yaz by remember { mutableStateOf("") }; var err by remember { mutableStateOf<String?>(null) }; var ayir by remember { mutableStateOf(false) }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) toast(c, runCatching { val b = c.contentResolver.openInputStream(u)!!.use { it.readBytes() }; Depo.kat(c, Kilit(kod).ac(b)); ui.yaz(Depo.oku(c)); "Kayıtlar eklendi" }.getOrDefault("Dosya açılamadı. Bütün telefonlarda aynı aile kodu olmalı."))
    }
    fun mesaj(t: String) = c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))
    Page("Ailenle eşleştir", onBack = geri) {
        if (kod.isEmpty()) {
            Glass { Text("İlk telefon bu mu?", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp); Hint("Bir aile kodu oluştur ve evdekilere gönder.", Modifier.padding(vertical = 8.dp)); BigBtn("Kod oluştur", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Key) { kod = Kilit.yeniKod(); Depo.kodYaz(c, kod); ui.agYenile() } }
            Spacer(Modifier.height(12.dp))
            Glass { Text("Kodum var", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp); Field("Aile kodu", yaz, number = false) { yaz = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SmallBtn("Yapıştır", Blue) { yaz = c.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty().take(400) }
                    SmallBtn("Eşleştir") { val k = kodBul(yaz); if (k == null) err = "Kod 12 harf ve rakamdan oluşur, eksik görünüyor." else { err = null; kod = k; Depo.kodYaz(c, k); ui.agYenile() } } } }
            ErrorText(err)
        } else {
            Glass {
                Hint("Aile kodunuz"); Text(kod, color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                BigBtn("Aileye gönder", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Share) { mesaj("Yuva uygulamasını kur:\n$LINK\n\nAçınca adını yaz, “Aile kodum var”ı aç ve bu kodu yapıştır:\n$kod") }
                Hint("Mesajda indirme linki de var. Kodu başkasıyla paylaşma.", Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            Glass {
                val son = Depo.son(c); Line(Icons.Outlined.Sync, Accent, "Aynı Wi-Fi'da", if (son == 0L) "Henüz eşitlenmedi" else "Son eşitleme: " + java.text.SimpleDateFormat("d MMMM HH:mm", TR).format(java.util.Date(son)))
                Hint("Kaç kişi olursanız olun, telefonlarda uygulama açıkken kayıtlar kendiliğinden birleşir." + if (ui.durum.isNotEmpty()) " Durum: ${ui.durum}" else ""); Spacer(Modifier.height(8.dp)); SmallBtn("Şimdi dene") { ui.agYenile() }
            }
            Spacer(Modifier.height(12.dp))
            Glass {
                Line(Icons.Outlined.Send, Orange, "Uzaktayken", "Kilitli dosyayı WhatsApp'tan gönder; alan “Dosyadan al” ile ekler."); Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallBtn("Dosya gönder", Orange) { runCatching { File(File(c.cacheDir, "rapor").apply { mkdirs() }, "ev-masraflari.evm").apply { writeBytes(Kilit(kod).kapa(Depo.json(Depo.oku(c)).toByteArray())) } }.onSuccess { share(c, it, "application/octet-stream") }.onFailure { toast(c, "Hazırlanamadı") } }
                    SmallBtn("Dosyadan al", Blue) { sec.launch("*/*") }
                }
            }
            Box(Modifier.padding(24.dp)) { SmallBtn("Eşleştirmeyi kaldır", Danger) { ayir = true } }
        }
        if (ayir) Confirm("Bu telefon artık eşitlenmez. Kayıtlar silinmez.", "Kaldır", { ayir = false }) { ayir = false; kod = ""; Depo.kodYaz(c, ""); ui.agYenile() }
    }
}

@Composable
fun Ayarlar(ui: Ui, benDegis: (String) -> Unit) {
    val c = LocalContext.current; var od by remember { mutableStateOf(Depo.odemeler(c)) }; var ad by remember { mutableStateOf(ui.ben) }
    Page("Ayarlar") {
        Tiles(listOf(Tile(Icons.Outlined.Savings, Accent, "Bütçe", if (ui.d.o.butce > 0) money(ui.d.o.butce) else "Henüz yok", "butce"), Tile(Icons.Outlined.People, Violet, "Eşleştir", if (Depo.kod(c).isEmpty()) "Ailece ortak kullan" else "Kod oluşturuldu", "esle"),
            Tile(Icons.Outlined.Repeat, Orange, "Her ay tekrarlanan", "${ui.d.t.values.count { !it.sil }} gider", "tekrarlar")), ui.ac)
        Spacer(Modifier.height(14.dp))
        Glass { SwitchRow("Faturaları Ödemeler'den al", od) { od = it; Depo.odemelerYaz(c, it) }; Hint("Ödemeler'de bu ay “ödendi” dediğin faturalar kendiliğinden yazılır. Ödemeler bu telefonda kurulu olmalı.") }
        Spacer(Modifier.height(12.dp))
        Glass { Field("Adın", ad, number = false) { ad = it }; SmallBtn("Adı kaydet") { val y = ad.trim(); val e = ui.ben; if (y.isNotEmpty() && y != e) { Depo.benYaz(c, y); val z = simdi()
            ui.yaz(ui.d.copy(h = ui.d.h.mapValues { (_, h) -> if (h.kim == e) h.copy(kim = y, degisti = z) else h }, t = ui.d.t.mapValues { (_, t) -> if (t.kim == e) t.copy(kim = y, degisti = z) else t }, o = ui.d.o.copy(kisiler = ui.d.o.kisiler - e + y, degisti = z))); benDegis(y); toast(c, "Kaydedildi") } } }
        Box(Modifier.padding(start = 16.dp, top = 14.dp)) { SmallBtn("Güncellemeyi denetle") { kotlin.concurrent.thread { val y = yeniSurum(c); android.os.Handler(android.os.Looper.getMainLooper()).post { if (y != null) guncelle(c) else toast(c, "Son sürüm kurulu ya da internet yok") } } } }
        Hint("Kayıtlar yalnızca sizin telefonlarınızda durur, hiçbir sunucuya gitmez.", Modifier.padding(24.dp))
    }
}
