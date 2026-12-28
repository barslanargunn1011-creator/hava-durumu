package com.barslan.harfiyen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

class Tema(val ad: String, val ust: Color, val alt: Color, val yazi: Color, val kart: Color, val kutu: Color, val cizgi: Color, val dogru: Color, val dogruYazi: Color, val yanlis: Color, val yok: Color, val yokYazi: Color, val tus: Color)

val TEMALAR = listOf(
    Tema("Gece", Color(0xFF332957), Color(0xFF17132B), Color.White, Color(0xFF2E2650), Color(0xFF322A56), Color(0xFF55497F), Color(0xFF7C6CFF), Color.White, Color(0xFFFFB454), Color(0xFF231D3E), Color(0xFF8D86A8), Color(0xFF3F3667)),
    Tema("Kâğıt", Color(0xFFF4EDDF), Color(0xFFF4EDDF), Color(0xFF2B2620), Color(0xFFFFFAF0), Color(0xFFFFFAF0), Color(0xFFCFC3AB), Color(0xFF1F5C57), Color.White, Color(0xFFC4582A), Color(0xFFE3D9C4), Color(0xFF7D725D), Color(0xFFFFFAF0)),
    Tema("Aydınlık", Color(0xFFF7F9FD), Color(0xFFDFE6F3), Color(0xFF1A2133), Color(0xFFFBFCFF), Color(0xFFFBFCFF), Color(0xFFC5CFE2), Color(0xFF2458D3), Color.White, Color(0xFFD96A10), Color(0xFFD5DCEB), Color(0xFF6B758C), Color.White),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Kontrol.hazirla(this)
        enableEdgeToEdge()
        setContent {
            val t = TEMALAR[Kontrol.tema]
            LaunchedEffect(Kontrol.tema) { WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = Kontrol.tema != 0; isAppearanceLightNavigationBars = Kontrol.tema != 0 } }
            LaunchedEffect(Kontrol.ekran) { if (Kontrol.ekran == Ekran.YARIS) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(t.ust, t.alt)))) {
                if (Kontrol.ekran in listOf(Ekran.GUN, Ekran.SERBEST, Ekran.CEMBER)) BackHandler { Kontrol.git(Ekran.ANA) }
                when (Kontrol.ekran) {
                    Ekran.ANA -> Ana(t); Ekran.GUN, Ekran.SERBEST -> TahminEkrani(t); Ekran.CEMBER -> CemberEkrani(t); Ekran.YARIS -> YarisEkrani(t); Ekran.KELIMELER -> KelimeEkrani(t); Ekran.AYAR -> Ayarlar(t)
                }
                Kontrol.mesaj?.let { m ->
                    LaunchedEffect(m, Kontrol.salla) { delay(2200); Kontrol.mesaj = null }
                    Text(m, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp, start = 20.dp, end = 20.dp).clip(RoundedCornerShape(18.dp)).background(t.yazi).padding(18.dp, 11.dp), color = t.alt, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
    }
    override fun onStart() { super.onStart(); Kontrol.gunBak() }
}

@Composable
fun Sayfa(t: Tema, baslik: String, geri: (() -> Unit)?, sag: @Composable () -> Unit = {}, ic: @Composable ColumnScope.() -> Unit) {
    if (geri != null) BackHandler { geri() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (geri != null) Text("‹", Modifier.clip(RoundedCornerShape(50)).clickable { geri() }.padding(horizontal = 14.dp), color = t.yazi, fontSize = 32.sp, lineHeight = 40.sp)
            Text(baslik, Modifier.weight(1f), color = t.yazi, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            sag()
        }
        ic(); Spacer(Modifier.height(24.dp))
    }
}

@Composable fun Altbaslik(s: String, t: Tema) = Text(s, Modifier.padding(top = 18.dp, bottom = 8.dp), color = t.yazi.copy(alpha = .8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
@Composable fun Metin(s: String, t: Tema, a: Float = 1f, m: Modifier = Modifier) = Text(s, m.padding(vertical = 3.dp), color = t.yazi.copy(alpha = a), fontSize = 15.sp, lineHeight = 21.sp)

@Composable
fun Secenek(l: List<String>, secili: Int, t: Tema, m: Modifier = Modifier, sec: (Int) -> Unit) {
    val cam = rememberSiviCam()
    Row(m.fillMaxWidth().clip(RoundedCornerShape(50)).background(t.yok).padding(4.dp).siviCam(cam, secili, t.dogru, t.yazi.red > .5f)) {
        l.forEachIndexed { i, s -> Text(s, Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(50)).clickable { sec(i) }.padding(vertical = 10.dp), color = if (i == secili) t.dogru else t.yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
fun Dugme(s: String, t: Tema, m: Modifier = Modifier, ana: Boolean = false, bas: () -> Unit) {
    val k = RoundedCornerShape(50)
    Text(s, m.clip(k).background(if (ana) t.dogru else t.kart).border(1.dp, if (ana) t.dogru else t.cizgi, k).clickable { bas() }.padding(vertical = 14.dp, horizontal = 12.dp), color = if (ana) t.dogruYazi else t.yazi, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
fun Yazi(deger: String, ipucu: String, t: Tema, adres: Boolean = false, degis: (String) -> Unit) {
    BasicTextField(deger, degis, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(18.dp)).padding(18.dp, 15.dp), singleLine = true, textStyle = TextStyle(color = t.yazi, fontSize = 16.sp), cursorBrush = SolidColor(t.yazi),
        keyboardOptions = KeyboardOptions(keyboardType = if (adres) KeyboardType.Uri else KeyboardType.Text), decorationBox = { i -> if (deger.isEmpty()) Text(ipucu, color = t.yazi.copy(alpha = .5f), fontSize = 16.sp); i() })
}

@Composable
private fun Kart(ad: String, acik: String, t: Tema, ana: Boolean = false, alt: @Composable ColumnScope.() -> Unit = {}, bas: () -> Unit) {
    val k = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(k).background(if (ana) t.dogru else t.kart).border(1.dp, if (ana) t.dogru else t.cizgi, k).clickable { bas() }.padding(19.dp)) {
        val r = if (ana) t.dogruYazi else t.yazi
        Text(ad, color = r, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text(acik, Modifier.padding(top = 4.dp), color = r.copy(alpha = .85f), fontSize = 14.sp, lineHeight = 19.sp); alt()
    }
}

@Composable
private fun Ana(t: Tema) {
    val c = LocalContext.current
    Sayfa(t, "Harfiyen", null, { Text("Ayarlar", Modifier.clip(RoundedCornerShape(50)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(50)).clickable { Kontrol.git(Ekran.AYAR) }.padding(16.dp, 9.dp), color = t.yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }) {
        val g = Kontrol.gunun
        Kart("Günün kelimesi", when { g.bulundu -> "Bugünkünü ${g.tahminler.size}. denemede buldun"; g.bitti -> "Bugünkü kelime: ${g.gizli.buyuk()}"; g.tahminler.isNotEmpty() -> "Yarım kaldı, ${HAK - g.tahminler.size} hakkın var"; else -> "5 harf, 6 hak. Her gün yeni kelime." }, t, true, {
            val s = Kontrol.seri
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (i in 0 until 7) Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(t.dogruYazi.copy(alpha = if (i < (if (s == 0) 0 else (s - 1) % 7 + 1)) 1f else .25f))) }
            Text(if (s > 0) "$s gündür üst üste buldun" else "Üst üste bulduğun günler burada dolar", Modifier.padding(top = 8.dp), color = t.dogruYazi.copy(alpha = .9f), fontSize = 13.sp)
        }) { Kontrol.git(Ekran.GUN) }
        Kart("Harf çemberi", "Harfleri birleştir, bulmacayı doldur. ${Kontrol.bolum + 1}. bölüm", t) { Kontrol.git(Ekran.CEMBER) }
        Kart("Yarış", "Aynı Wi-Fi'da aynı kelime, ilk bulan kazanır.", t) { Kontrol.git(Ekran.YARIS); Yaris.ara(c) }
        Kart("Serbest", "4, 5, 6 ya da 7 harf, istediğin kadar oyna.", t) { Kontrol.git(Ekran.SERBEST) }
        Kart("Kelimelerim", "Bulduğun ${Kontrol.buldum().size} kelime ve istatistiklerin", t) { Kontrol.git(Ekran.KELIMELER) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KelimeEkrani(t: Tema) = Sayfa(t, "Kelimelerim", { Kontrol.git(Ekran.ANA) }) {
    val a = Kontrol.ayar
    val c = LocalContext.current
    fun s(k: String) = a.getInt(k, 0)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("${s("gun_oyun")}" to "gün", (if (s("gun_oyun") == 0) "–" else "%${s("gun_bul") * 100 / s("gun_oyun")}") to "bulma", "${Kontrol.seri}" to "seri", "${s("en_seri")}" to "en uzun").forEach { (x, y) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(18.dp)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(x, color = t.yazi, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text(y, color = t.yazi.copy(alpha = .75f), fontSize = 12.sp) }
        }
    }
    Altbaslik("Günün kelimesini kaçıncı denemede buldun", t)
    val en = (1..HAK).maxOf { s("dag_$it") }.coerceAtLeast(1)
    for (i in 1..HAK) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$i", Modifier.width(20.dp), color = t.yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth(.08f + .92f * s("dag_$i") / en).clip(RoundedCornerShape(8.dp)).background(if (s("dag_$i") > 0) t.dogru else t.yok).padding(horizontal = 9.dp, vertical = 4.dp), contentAlignment = Alignment.CenterEnd) { Text("${s("dag_$i")}", color = if (s("dag_$i") > 0) t.dogruYazi else t.yokYazi, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }
    Metin("Serbest: ${s("serbest_oyun")} oyun, ${s("serbest_bul")} bulunan", t, .85f, Modifier.padding(top = 8.dp))
    val l = Kontrol.buldum()
    Altbaslik("Bulduğun kelimeler (${l.size})", t)
    if (l.isEmpty()) Metin("Bulduğun kelimeler burada birikir; dokununca TDK'daki anlamı açılır.", t, .75f)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        l.take(400).forEach { k -> Text(k, Modifier.clip(RoundedCornerShape(50)).background(t.kart).border(1.dp, t.cizgi, RoundedCornerShape(50)).clickable { anlam(c, k) }.padding(13.dp, 7.dp), color = t.yazi, fontSize = 14.sp) }
    }
}

@Composable
private fun Ayarlar(t: Tema) = Sayfa(t, "Ayarlar", { Kontrol.git(Ekran.ANA) }) {
    val e = Kontrol.ayar
    Altbaslik("Görünüm", t); Secenek(TEMALAR.map { it.ad }, Kontrol.tema, t) { Kontrol.tema = it; e.edit().putInt("tema", it).apply() }
    Altbaslik("Ses", t); Secenek(listOf("Kapalı", "Açık"), if (Kontrol.sesli) 1 else 0, t) { Kontrol.sesli = it == 1; e.edit().putBoolean("ses", it == 1).apply(); Kontrol.cal() }
    Altbaslik("Titreşim", t); Secenek(listOf("Kapalı", "Açık"), if (Kontrol.titrek) 1 else 0, t) { Kontrol.titrek = it == 1; e.edit().putBoolean("titre", it == 1).apply(); Kontrol.titre(30) }
    Altbaslik("Yarıştaki adın", t); Yazi(Kontrol.ad, "Adın", t) { Kontrol.ad = it.take(14); e.edit().putString("ad", Kontrol.ad).apply() }
    Altbaslik("Nasıl oynanır?", t)
    Metin("Bir kelime yaz ve Gir'e bas. Dolu kutu: harf doğru yerde. Çerçeveli kutu: harf kelimede var ama yeri yanlış. Soluk kutu: harf yok.", t, .9f)
    Metin("Harf çemberinde harflerin üstünden parmağını kaldırmadan geç. Bulmacada olmayan geçerli kelimeler ek kelime sayılır, her 5 tanesi 1 ipucu kazandırır.", t, .9f)
}
