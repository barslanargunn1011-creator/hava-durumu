package com.barslan.hesap

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val Turuncu = Color(0xFFFF9F0A)
private val Kart = Color(0xFF1C1C1E)
private val Soluk = Color(0xFFA5A5A5)
private val Sayi = TextStyle(fontFeatureSettings = "tnum")
private val BICIM = java.text.DecimalFormat("#,##0.00", java.text.DecimalFormatSymbols(java.util.Locale("tr", "TR")))
private fun tl(v: Double) = BICIM.format(v).removeSuffix(",00") + " TL"
private fun yuzde(v: Double) = "%" + BICIM.format(v).removeSuffix(",00")
private fun oku(t: String) = t.replace(',', '.').toDoubleOrNull()

/** Yazarken binlikleri noktayla ayırır; imleç rakamın yanında kalır. */
private object Binlik : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text; val tam = s.substringBefore(','); val ek = s.substring(tam.length)
        val yer = IntArray(s.length + 1); val b = StringBuilder()
        tam.forEachIndexed { i, c -> if (i > 0 && (tam.length - i) % 3 == 0) b.append('.'); yer[i] = b.length; b.append(c) }
        ek.forEachIndexed { i, c -> yer[tam.length + i] = b.length; b.append(c) }
        yer[s.length] = b.length
        return TransformedText(AnnotatedString(b.toString()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = yer[offset.coerceIn(0, s.length)]
            override fun transformedToOriginal(offset: Int) = yer.indexOfFirst { it >= offset }.let { if (it < 0) s.length else it }
        })
    }
}

@Composable
private fun rememberYazi(ad: String, ilk: String): MutableState<String> {
    val p = LocalContext.current.getSharedPreferences("para", Context.MODE_PRIVATE)
    val s = remember { mutableStateOf(p.getString(ad, null) ?: ilk) }
    LaunchedEffect(s.value) { p.edit().putString(ad, s.value).apply() }
    return s
}

@Composable
private fun Alan(ad: String, birim: String, d: MutableState<String>, tamSayi: Boolean = false, son: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(Kart).padding(horizontal = 16.dp, vertical = 11.dp)) {
        Text(ad, color = Soluk, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(d.value, { y ->
                val t = y.replace('.', if (tamSayi) ' ' else ',').filter { it.isDigit() || it == ',' && !tamSayi }
                if (t.count { it == ',' } <= 1 && t.substringBefore(',').length <= 10 && t.substringAfter(',', "").length <= 4) d.value = t
            }, Modifier.weight(1f).padding(vertical = 4.dp), singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 26.sp, fontFeatureSettings = "tnum"), cursorBrush = SolidColor(Turuncu),
                keyboardOptions = KeyboardOptions(keyboardType = if (tamSayi) KeyboardType.Number else KeyboardType.Decimal, imeAction = if (son) ImeAction.Done else ImeAction.Next), visualTransformation = Binlik,
                decorationBox = { ic -> if (d.value.isEmpty()) Text("0", color = Color(0xFF55555A), fontSize = 26.sp); ic() })
            Text(birim, color = Soluk, fontSize = 16.sp)
        }
    }
}

@Composable
private fun Secim(l: List<String>, i: Int, sec: (Int) -> Unit) { val cam = rememberSiviCam(); Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(50)).background(Kart).padding(4.dp).siviCam(cam, i, Turuncu, true)) {
    l.forEachIndexed { k, t -> Text(t, Modifier.weight(1f).camYer(cam, k).clip(RoundedCornerShape(50)).clickable { sec(k) }.padding(vertical = 10.dp),
        color = if (k == i) Turuncu else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1) }
} }

@Composable
private fun Sonuc(baslik: String, buyuk: String, l: List<Pair<String, String>>, alt: @Composable ColumnScope.() -> Unit = {}) =
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(20.dp)).background(Kart).padding(18.dp)) {
        Text(baslik, color = Soluk, fontSize = 14.sp)
        Text(buyuk, color = Turuncu, fontSize = if (buyuk.length > 16) 26.sp else 36.sp, style = Sayi, maxLines = 2, lineHeight = 42.sp)
        l.forEach { (a, b) -> Row(Modifier.fillMaxWidth().padding(top = 9.dp)) { Text(a, Modifier.weight(1f), color = Soluk, fontSize = 16.sp); Text(b, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = Sayi) } }
        alt()
    }

@Composable
private fun Not(t: String) = Text(t, Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp), color = Color(0xFF8E8E93), fontSize = 13.sp, lineHeight = 18.sp)

@Composable
fun ParaSayfasi(onBack: () -> Unit) {
    val c = LocalContext.current; val p = remember { c.getSharedPreferences("para", Context.MODE_PRIVATE) }
    var s by remember { mutableIntStateOf(p.getInt("sekme", 0)) }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row { Pill("‹ Geri", onBack) }
        Text("Kredi ve taksit", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
        Secim(listOf("Kredi", "Peşin, taksit", "KDV"), s) { s = it; p.edit().putInt("sekme", it).apply() }
        when (s) { 0 -> KrediSekme(p); 1 -> TaksitSekme(); else -> KdvSekme(p) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun KrediSekme(p: android.content.SharedPreferences) {
    var tur by remember { mutableIntStateOf(p.getInt("tur", 0)) }; var plan by remember { mutableStateOf(false) }
    val tutar = rememberYazi("kTutar", "100000"); val ay = rememberYazi("kAy", "12"); val oran = rememberYazi("kOran", "3,59")
    Secim(Para.Tur.entries.map { it.ad }, tur) { tur = it; p.edit().putInt("tur", it).apply() }
    Alan("Kredi tutarı", "TL", tutar); Alan("Kaç ay", "ay", ay, tamSayi = true); Alan("Aylık faiz, vergiler hariç", "%", oran, son = true)
    val t = oku(tutar.value); val a = ay.value.toIntOrNull(); val o = oku(oran.value)
    if (t == null || t <= 0 || a == null || a !in 1..360 || o == null || o > 100) { Not(if (a != null && a > 360) "En fazla 360 ay yazabilirsin." else "Tutarı, ayı ve faizi yaz."); return }
    val k = remember(t, a, o, tur) { Para.kredi(t, a, o, Para.Tur.entries[tur].vergi) }
    Sonuc("Aylık taksit", tl(k.taksit), buildList {
        add("Toplam geri ödeme" to tl(k.toplam)); add("Toplam faiz" to tl(k.faiz)); if (k.vergi > 0) add("Vergiler (KKDF ve BSMV)" to tl(k.vergi)); add("Kredinin sana maliyeti" to tl(k.toplam - t))
    }) {
        Text(if (plan) "Ödeme planını gizle" else "Ödeme planını göster", Modifier.padding(top = 12.dp).clip(RoundedCornerShape(10.dp)).clickable { plan = !plan }.padding(vertical = 8.dp), color = Turuncu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (plan) {
            @Composable fun satir(l: List<String>, r: Color) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { l.forEachIndexed { i, x -> Text(x, Modifier.weight(if (i == 0) .5f else 1.2f), color = r, fontSize = 13.sp, style = Sayi, textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1) } }
            satir(listOf("Ay", "Anapara", "Faiz+vergi", "Kalan"), Soluk)
            k.plan.forEach { x -> satir(listOf("${x.no}", BICIM.format(x.anapara), BICIM.format(x.faiz + x.vergi), BICIM.format(x.kalan)), Color.White) }
        }
    }
    Not((if (Para.Tur.entries[tur].vergi > 0) "Bankanın söylediği faize %15 KKDF ve %15 BSMV eklenir. " else "Konut kredisinde KKDF ve BSMV yok. ") + "Tahsis ücreti ve sigorta dahil değil, bankanın ödeme planı esastır.")
}

@Composable
private fun TaksitSekme() {
    val pesin = rememberYazi("tPesin", "10000"); val taksit = rememberYazi("tTaksit", "1100"); val ay = rememberYazi("tAy", "12"); val getiri = rememberYazi("tGetiri", "2,5")
    Alan("Peşin fiyat", "TL", pesin); Alan("Aylık taksit", "TL", taksit); Alan("Kaç taksit", "ay", ay, tamSayi = true); Alan("Paranı bankada tutsan aylık net getirisi", "%", getiri, son = true)
    val n = oku(pesin.value); val t = oku(taksit.value); val a = ay.value.toIntOrNull(); val g = oku(getiri.value) ?: 0.0
    if (n == null || n <= 0 || t == null || t <= 0 || a == null || a !in 1..360 || g > 100) { Not("Peşin fiyatı, taksiti ve ay sayısını yaz."); return }
    val bugun = Para.bugunku(t, a, g); val f = Para.gizliFaiz(n, t, a); val fark = n - bugun
    Sonuc("Bu rakamlara göre", if (abs(fark) < n * 0.002) "Neredeyse aynı" else if (fark > 0) "Taksit ${tl(abs(fark))} kârlı" else "Peşin ${tl(abs(fark))} kârlı", buildList {
        add("Taksitlerin toplamı" to tl(t * a)); add((if (t * a >= n) "Peşinden fazlası" else "Peşinden eksiği") to tl(abs(t * a - n))); add("Taksidin gizli aylık faizi" to yuzde(f)); add("Taksitlerin bugünkü değeri" to tl(bugun))
    })
    Not("Gizli faiz, paranın bankadaki getirisinden yüksekse peşin, düşükse taksit kârlı. İlk taksit bir ay sonra ödeniyor sayılır.")
}

@Composable
private fun KdvSekme(p: android.content.SharedPreferences) {
    var yon by remember { mutableIntStateOf(p.getInt("kdvYon", 0)) }; var o by remember { mutableIntStateOf(p.getInt("kdvOran", 2)) }
    val tutar = rememberYazi("vTutar", "1000"); val oran = listOf(1, 10, 20)[o]
    Secim(listOf("KDV ekle", "KDV'yi ayır"), yon) { yon = it; p.edit().putInt("kdvYon", it).apply() }
    Secim(listOf("%1", "%10", "%20"), o) { o = it; p.edit().putInt("kdvOran", it).apply() }
    Alan(if (yon == 0) "KDV hariç tutar" else "KDV dahil tutar", "TL", tutar, son = true)
    val t = oku(tutar.value) ?: run { Not("Tutarı yaz."); return }
    val haric = if (yon == 0) t else t / (1 + oran / 100.0); val kdv = haric * oran / 100
    Sonuc(if (yon == 0) "KDV dahil" else "KDV hariç", tl(if (yon == 0) haric + kdv else haric), listOf("KDV (%$oran)" to tl(kdv), "KDV hariç" to tl(haric), "KDV dahil" to tl(haric + kdv)))
}
